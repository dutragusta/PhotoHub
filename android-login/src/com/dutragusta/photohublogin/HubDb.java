package com.dutragusta.photohublogin;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.File;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/**
 * Banco do PhotoHub standalone: mesmo esquema links/jobs do servidor Node
 * (server.mjs), incluindo album e mediakey. Fica na pasta privada do app.
 * Todos os métodos são sincronizados: portal, fila e UI compartilham a
 * mesma instância.
 */
final class HubDb extends SQLiteOpenHelper {

    static final class Link {
        String id, title, album;
        long expires, cap;
        int active;
    }

    static final class Job {
        String id, link, name, state, digest, note, mediakey;
        long size, off, updated, due;
        int tries;
    }

    private static HubDb instance;
    private final SecureRandom random = new SecureRandom();

    static synchronized HubDb get(Context context) {
        if (instance == null) instance = new HubDb(context.getApplicationContext());
        return instance;
    }

    private HubDb(Context context) {
        super(context, new File(HubEngine.rootDir(context), "hub.sqlite").getAbsolutePath(),
                null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS links(id TEXT PRIMARY KEY,title TEXT,"
                + "album TEXT,expires INTEGER,cap INTEGER,active INTEGER DEFAULT 1)");
        db.execSQL("CREATE TABLE IF NOT EXISTS jobs(id TEXT PRIMARY KEY,link TEXT,name TEXT,"
                + "size INTEGER,off INTEGER DEFAULT 0,state TEXT DEFAULT 'recebendo',"
                + "updated INTEGER,digest TEXT,tries INTEGER DEFAULT 0,due INTEGER DEFAULT 0,"
                + "note TEXT DEFAULT '',mediakey TEXT)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS dedup ON jobs(digest) "
                + "WHERE digest IS NOT NULL");
        db.execSQL("CREATE INDEX IF NOT EXISTS queue ON jobs(state,due)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        onCreate(db);
    }

    @Override
    public void onOpen(SQLiteDatabase db) {
        super.onOpen(db);
        try (Cursor c = db.rawQuery("PRAGMA journal_mode=WAL", null)) {
            c.moveToFirst();
        }
        onCreate(db);
        // Migrações equivalentes às do server.mjs, por segurança.
        addColumnIfMissing(db, "links", "album");
        addColumnIfMissing(db, "jobs", "mediakey");
        db.execSQL("UPDATE links SET album=title WHERE album IS NULL OR album=''");
    }

    private void addColumnIfMissing(SQLiteDatabase db, String table, String column) {
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            while (c.moveToNext()) {
                if (column.equals(c.getString(1))) return;
            }
        }
        db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " TEXT");
    }

    static long now() {
        return System.currentTimeMillis() / 1000;
    }

    synchronized String token() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        StringBuilder hex = new StringBuilder(48);
        for (byte b : bytes) hex.append(String.format("%02x", b));
        return hex.toString();
    }

    // ---------- links ----------

    synchronized Link createLink(String title, String album, int days, int gb) {
        Link link = new Link();
        link.id = token();
        link.title = title;
        link.album = album;
        link.expires = now() + 86400L * days;
        link.cap = gb * (1L << 30);
        link.active = 1;
        ContentValues values = new ContentValues();
        values.put("id", link.id);
        values.put("title", link.title);
        values.put("album", link.album);
        values.put("expires", link.expires);
        values.put("cap", link.cap);
        values.put("active", 1);
        getWritableDatabase().insertOrThrow("links", null, values);
        return link;
    }

    private Link readLink(Cursor c) {
        Link link = new Link();
        link.id = c.getString(c.getColumnIndexOrThrow("id"));
        link.title = c.getString(c.getColumnIndexOrThrow("title"));
        link.album = c.getString(c.getColumnIndexOrThrow("album"));
        link.expires = c.getLong(c.getColumnIndexOrThrow("expires"));
        link.cap = c.getLong(c.getColumnIndexOrThrow("cap"));
        link.active = c.getInt(c.getColumnIndexOrThrow("active"));
        if (link.album == null || link.album.isEmpty()) link.album = link.title;
        return link;
    }

    synchronized Link getLink(String id) {
        if (id == null) return null;
        try (Cursor c = getReadableDatabase().query("links", null, "id=?",
                new String[]{id}, null, null, null)) {
            return c.moveToFirst() ? readLink(c) : null;
        }
    }

    /** Link válido para o portal: existe, ativo e não expirado. */
    synchronized Link validLink(String id) {
        Link link = getLink(id);
        if (link == null || link.active != 1 || link.expires <= now()) return null;
        return link;
    }

    synchronized List<Link> listLinks() {
        List<Link> links = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("links", null, null, null,
                null, null, "rowid DESC")) {
            while (c.moveToNext()) links.add(readLink(c));
        }
        return links;
    }

    synchronized void revokeLink(String id) {
        ContentValues values = new ContentValues();
        values.put("active", 0);
        getWritableDatabase().update("links", values, "id=?", new String[]{id});
    }

    // ---------- jobs ----------

    private Job readJob(Cursor c) {
        Job job = new Job();
        job.id = c.getString(c.getColumnIndexOrThrow("id"));
        job.link = c.getString(c.getColumnIndexOrThrow("link"));
        job.name = c.getString(c.getColumnIndexOrThrow("name"));
        job.size = c.getLong(c.getColumnIndexOrThrow("size"));
        job.off = c.getLong(c.getColumnIndexOrThrow("off"));
        job.state = c.getString(c.getColumnIndexOrThrow("state"));
        job.updated = c.getLong(c.getColumnIndexOrThrow("updated"));
        job.digest = c.getString(c.getColumnIndexOrThrow("digest"));
        job.tries = c.getInt(c.getColumnIndexOrThrow("tries"));
        job.due = c.getLong(c.getColumnIndexOrThrow("due"));
        job.note = c.getString(c.getColumnIndexOrThrow("note"));
        job.mediakey = c.getString(c.getColumnIndexOrThrow("mediakey"));
        if (job.note == null) job.note = "";
        return job;
    }

    synchronized Job getJob(String id) {
        if (id == null) return null;
        try (Cursor c = getReadableDatabase().query("jobs", null, "id=?",
                new String[]{id}, null, null, null)) {
            return c.moveToFirst() ? readJob(c) : null;
        }
    }

    synchronized List<Job> listJobs(int limit) {
        List<Job> jobs = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("jobs", null, null, null,
                null, null, "rowid DESC", String.valueOf(limit))) {
            while (c.moveToNext()) jobs.add(readJob(c));
        }
        return jobs;
    }

    synchronized List<Job> jobsByState(String... states) {
        StringBuilder marks = new StringBuilder();
        for (int i = 0; i < states.length; i++) marks.append(i == 0 ? "?" : ",?");
        List<Job> jobs = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("jobs", null,
                "state IN (" + marks + ")", states, null, null, "rowid")) {
            while (c.moveToNext()) jobs.add(readJob(c));
        }
        return jobs;
    }

    synchronized void insertJob(String id, String linkId, String name, long size) {
        ContentValues values = new ContentValues();
        values.put("id", id);
        values.put("link", linkId);
        values.put("name", name);
        values.put("size", size);
        values.put("updated", now());
        getWritableDatabase().insertOrThrow("jobs", null, values);
    }

    synchronized void updateJob(String id, ContentValues values) {
        getWritableDatabase().update("jobs", values, "id=?", new String[]{id});
    }

    synchronized int deleteJob(String id) {
        return getWritableDatabase().delete("jobs", "id=?", new String[]{id});
    }

    synchronized void exec(String sql, Object... args) {
        getWritableDatabase().execSQL(sql, args);
    }

    /** [quantidade, bytes] já usados por um link (sem expirados). */
    synchronized long[] linkUsage(String linkId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT count(*),coalesce(sum(size),0) FROM jobs "
                        + "WHERE link=? AND state!='expirado'",
                new String[]{linkId})) {
            c.moveToFirst();
            return new long[]{c.getLong(0), c.getLong(1)};
        }
    }

    synchronized long reservedBytes() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT coalesce(sum(size-off),0) FROM jobs WHERE state='recebendo'",
                null)) {
            c.moveToFirst();
            return c.getLong(0);
        }
    }

    synchronized Job firstQueued() {
        try (Cursor c = getReadableDatabase().query("jobs", null,
                "state='fila' AND due<=?", new String[]{String.valueOf(now())},
                null, null, "rowid", "1")) {
            return c.moveToFirst() ? readJob(c) : null;
        }
    }

    synchronized Job jobByDigest(String digest) {
        try (Cursor c = getReadableDatabase().query("jobs", null, "digest=?",
                new String[]{digest}, null, null, null)) {
            return c.moveToFirst() ? readJob(c) : null;
        }
    }

    synchronized List<Job> linkJobsInStates(String linkId, String... states) {
        StringBuilder marks = new StringBuilder();
        for (int i = 0; i < states.length; i++) marks.append(i == 0 ? "?" : ",?");
        String[] args = new String[states.length + 1];
        args[0] = linkId;
        System.arraycopy(states, 0, args, 1, states.length);
        List<Job> jobs = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("jobs", null,
                "link=? AND state IN (" + marks + ")", args, null, null, "rowid")) {
            while (c.moveToNext()) jobs.add(readJob(c));
        }
        return jobs;
    }
}
