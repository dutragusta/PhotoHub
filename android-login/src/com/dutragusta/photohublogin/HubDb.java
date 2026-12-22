package com.dutragusta.photohublogin;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.File;
import java.net.URI;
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
        String id, title, album, shareUrl;
        long expires, cap;
        int active;
    }

    static final class Job {
        String id, link, name, state, digest, note, mediakey, deviceId, deviceName;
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
                + "album TEXT,expires INTEGER,cap INTEGER,active INTEGER DEFAULT 1,"
                + "share_url TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS jobs(id TEXT PRIMARY KEY,link TEXT,name TEXT,"
                + "size INTEGER,off INTEGER DEFAULT 0,state TEXT DEFAULT 'recebendo',"
                + "updated INTEGER,digest TEXT,tries INTEGER DEFAULT 0,due INTEGER DEFAULT 0,"
                + "note TEXT DEFAULT '',mediakey TEXT)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS dedup ON jobs(digest) "
                + "WHERE digest IS NOT NULL");
        db.execSQL("CREATE INDEX IF NOT EXISTS queue ON jobs(state,due)");
        db.execSQL("CREATE TABLE IF NOT EXISTS devices(id TEXT PRIMARY KEY,"
                + "name TEXT,nickname TEXT DEFAULT '',updated INTEGER)");
        // Nome normalizado do álbum -> album key do Google Fotos. O gotohp
        // com --album <nome> sempre cria álbum novo; reutilizar exige a key.
        db.execSQL("CREATE TABLE IF NOT EXISTS albums(name TEXT PRIMARY KEY,"
                + "album_key TEXT,created INTEGER)");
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
        boolean albumColumnNew = addColumnIfMissing(db, "links", "album");
        // Link do álbum compartilhado (opcional), mesma coluna do server.mjs.
        addColumnIfMissing(db, "links", "share_url");
        addColumnIfMissing(db, "jobs", "mediakey");
        addColumnIfMissing(db, "jobs", "device_id");
        addColumnIfMissing(db, "jobs", "device_name");
        // Só na migração antiga o álbum herdava o título; hoje álbum vazio
        // significa "sem álbum" (biblioteca) e não deve ser preenchido.
        if (albumColumnNew) {
            db.execSQL("UPDATE links SET album=title WHERE album IS NULL");
        }
        db.execSQL("UPDATE links SET album='' WHERE album IS NULL");
        db.execSQL("UPDATE links SET share_url='' WHERE share_url IS NULL");
    }

    /** Retorna true se a coluna foi criada agora (migração antiga). */
    private boolean addColumnIfMissing(SQLiteDatabase db, String table, String column) {
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            while (c.moveToNext()) {
                if (column.equals(c.getString(1))) return false;
            }
        }
        db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " TEXT");
        return true;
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

    /**
     * Normaliza o link do álbum compartilhado: vazio vira "" (sem link);
     * preenchido precisa ser https válida, até 500 caracteres e sem
     * espaços. Retorna null se inválido.
     */
    static String normalizeShareUrl(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) return "";
        if (value.length() > 500) return null;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c <= ' ' || c == 0x7f) return null;
        }
        try {
            URI uri = new URI(value);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null || uri.getHost().isEmpty()
                    || uri.getUserInfo() != null) {
                return null;
            }
        } catch (Exception e) {
            return null;
        }
        return value;
    }

    synchronized Link createLink(String title, String album, int days, int gb) {
        return createLink(title, album, days, gb, "");
    }

    synchronized Link createLink(String title, String album, int days, int gb,
                                 String shareUrl) {
        Link link = new Link();
        link.id = token();
        link.title = title;
        link.album = album;
        link.shareUrl = shareUrl == null ? "" : shareUrl;
        link.expires = now() + 86400L * days;
        link.cap = gb * (1L << 30);
        link.active = 1;
        ContentValues values = new ContentValues();
        values.put("id", link.id);
        values.put("title", link.title);
        values.put("album", link.album);
        values.put("share_url", link.shareUrl);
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
        int shareCol = c.getColumnIndex("share_url");
        link.shareUrl = shareCol >= 0 ? c.getString(shareCol) : "";
        if (link.shareUrl == null) link.shareUrl = "";
        if (link.album == null) link.album = "";
        if (link.title == null || link.title.isEmpty()) link.title = "Envio de fotos";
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

    /**
     * Reativa um link encerrado: se ainda tinha prazo, volta pelo restante;
     * se já expirou, ganha +7 dias a partir de agora.
     */
    synchronized void reactivateLink(String id) {
        Link link = getLink(id);
        if (link == null) return;
        ContentValues values = new ContentValues();
        values.put("active", 1);
        values.put("expires", link.expires > now() ? link.expires : now() + 7 * 86400L);
        getWritableDatabase().update("links", values, "id=?", new String[]{id});
    }

    /** Exclui o link definitivamente; jobs já recebidos são preservados. */
    synchronized void deleteLink(String id) {
        getWritableDatabase().delete("links", "id=?", new String[]{id});
    }

    // ---------- dispositivos ----------

    /** Registra/atualiza o rótulo fixo do dispositivo, preservando o apelido. */
    synchronized void upsertDevice(String id, String name) {
        if (id == null) return;
        getWritableDatabase().execSQL(
                "INSERT INTO devices(id,name,nickname,updated) VALUES(?,?,'',?) "
                        + "ON CONFLICT(id) DO UPDATE SET name=excluded.name,"
                        + "updated=excluded.updated",
                new Object[]{id, name, now()});
    }

    /** Apelidos por device_id (só os preenchidos). */
    synchronized java.util.Map<String, String> deviceNicknames() {
        java.util.Map<String, String> map = new java.util.HashMap<>();
        try (Cursor c = getReadableDatabase().query("devices",
                new String[]{"id", "nickname"}, null, null, null, null, null)) {
            while (c.moveToNext()) {
                String nickname = c.getString(1);
                if (nickname != null && !nickname.isEmpty()) {
                    map.put(c.getString(0), nickname);
                }
            }
        }
        return map;
    }

    synchronized void setDeviceNickname(String id, String nickname) {
        getWritableDatabase().execSQL(
                "INSERT INTO devices(id,name,nickname,updated) VALUES(?,?,?,?) "
                        + "ON CONFLICT(id) DO UPDATE SET nickname=excluded.nickname,"
                        + "updated=excluded.updated",
                new Object[]{id, "Dispositivo desconhecido", nickname, now()});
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
        int deviceIdCol = c.getColumnIndex("device_id");
        int deviceNameCol = c.getColumnIndex("device_name");
        job.deviceId = deviceIdCol >= 0 ? c.getString(deviceIdCol) : null;
        job.deviceName = deviceNameCol >= 0 ? c.getString(deviceNameCol) : null;
        if (job.deviceName == null || job.deviceName.isEmpty()) {
            job.deviceName = "Dispositivo desconhecido";
        }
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

    synchronized void insertJob(String id, String linkId, String name, long size,
                                String deviceId, String deviceName) {
        ContentValues values = new ContentValues();
        values.put("id", id);
        values.put("link", linkId);
        values.put("name", name);
        values.put("size", size);
        values.put("updated", now());
        values.put("device_id", deviceId);
        values.put("device_name", deviceName);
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

    // ---------- álbuns (reuso pela album key) ----------

    static String albumNorm(String name) {
        return (name == null ? "" : name).trim().replaceAll("\\s+", " ")
                .toLowerCase(java.util.Locale.ROOT);
    }

    synchronized String albumKeyFor(String albumName) {
        try (Cursor c = getReadableDatabase().query("albums",
                new String[]{"album_key"}, "name=?",
                new String[]{albumNorm(albumName)}, null, null, null)) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    synchronized void saveAlbumKey(String albumName, String key) {
        if (albumName == null || albumName.trim().isEmpty()
                || key == null || !key.startsWith("AF1Qip")) return;
        getWritableDatabase().execSQL(
                "INSERT INTO albums(name,album_key,created) VALUES(?,?,?) "
                        + "ON CONFLICT(name) DO UPDATE SET album_key=excluded.album_key",
                new Object[]{albumNorm(albumName), key, now()});
    }

    synchronized void deleteAlbumKey(String albumName) {
        getWritableDatabase().delete("albums", "name=?",
                new String[]{albumNorm(albumName)});
    }

    /** Jobs prontos para subir (fila com due vencido), mais antigos primeiro. */
    synchronized List<Job> queuedJobs(int limit) {
        List<Job> jobs = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("jobs", null,
                "state='fila' AND due<=?", new String[]{String.valueOf(now())},
                null, null, "rowid", String.valueOf(limit))) {
            while (c.moveToNext()) jobs.add(readJob(c));
        }
        return jobs;
    }

    synchronized int receivingCount() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT count(*) FROM jobs WHERE state='recebendo'", null)) {
            c.moveToFirst();
            return c.getInt(0);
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
