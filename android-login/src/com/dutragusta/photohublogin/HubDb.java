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
final class HubDb extends SQLiteOpenHelper implements AlbumEnsure.Store {

    static final class Link {
        String id, title, album, shareUrl;
        /** Aviso informativo de criação/edição (não vai ao banco). */
        String notice = "";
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
                + "album_key TEXT,created INTEGER,last_error TEXT,"
                + "last_attempt INTEGER)");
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
        // Criação antecipada do álbum: última falha/tentativa por álbum
        // (estado pending/error da API admin + backoff anti-martelada).
        addColumnIfMissing(db, "albums", "last_error");
        addColumnIfMissing(db, "albums", "last_attempt", "INTEGER");
        // Compartilhamento automático: ShareURL gerada pelo gotohp,
        // se os interruptores já foram conferidos no aparelho, e a
        // última tentativa/erro do share (backoff anti-martelada).
        addColumnIfMissing(db, "albums", "share_url");
        addColumnIfMissing(db, "albums", "share_verified", "INTEGER");
        addColumnIfMissing(db, "albums", "share_attempt", "INTEGER");
        addColumnIfMissing(db, "albums", "share_error");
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
        return addColumnIfMissing(db, table, column, "TEXT");
    }

    private boolean addColumnIfMissing(SQLiteDatabase db, String table,
                                       String column, String type) {
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            while (c.moveToNext()) {
                if (column.equals(c.getString(1))) return false;
            }
        }
        db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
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

    /**
     * Extrai a album key (AF1Qip...) da URL longa da página do álbum
     * (photos.google.com/album/AF1Qip... ou /share/AF1Qip...?key=...).
     * Link curto (photos.app.goo.gl) não traz a key: retorna null e nada
     * é resolvido por rede. Mesma regra do server.mjs.
     */
    static String extractAlbumKey(String shareUrl) {
        if (shareUrl == null || shareUrl.isEmpty()) return null;
        try {
            URI uri = new URI(shareUrl);
            if (!"photos.google.com".equalsIgnoreCase(uri.getHost())) {
                return null;
            }
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("/(?:album|share)/(AF1Qip[A-Za-z0-9_-]+)")
                    .matcher(uri.getPath() == null ? "" : uri.getPath());
            return m.find() ? m.group(1) : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Aviso informativo ao salvar o share_url (não bloqueia). Chamar
     * DEPOIS de applyShareMapping, para saber se a key já é conhecida.
     * Regras (31/12/2026): só link PÚBLICO (photos.app.goo.gl ou
     * /share/...?key=) vai para o convidado; URL /album/ é privada,
     * serve só para apontar o álbum existente e nunca vira botão do
     * convite (daria 404 sem login).
     */
    synchronized String shareUrlNotice(String album, String shareUrl) {
        if (shareUrl == null || shareUrl.isEmpty()) return "";
        boolean hasAlbum = album != null && !album.trim().isEmpty();
        if (AlbumEnsure.isPublicShareUrl(shareUrl)) {
            // Público + key identificada (ex.: /share/AF1Qip...?key=)
            // ou álbum já conhecido do PhotoHub: fluxo certo, sem aviso.
            if (!hasAlbum || extractAlbumKey(shareUrl) != null
                    || albumKeyFor(album) != null) {
                return "";
            }
            return "⚠️ Esse link público do álbum não traz a "
                    + "identificação do álbum (AF1Qip...), então, se ele "
                    + "for de um álbum que o PhotoHub ainda não conhece, "
                    + "os envios podem criar OUTRO álbum com o mesmo nome "
                    + "e o compartilhado ficar vazio. Fluxo certo: deixe "
                    + "o PhotoHub criar o álbum ao criar o link, "
                    + "compartilhe ESSE álbum no Google Fotos e cole o link "
                    + "photos.app.goo.gl em “Colar link de "
                    + "compartilhamento” no menu do link.";
        }
        if (AlbumEnsure.isPrivateAlbumUrl(shareUrl)) {
            return "ℹ️ URL privada do álbum guardada"
                    + (hasAlbum && extractAlbumKey(shareUrl) != null
                            ? ": os envios caem nesse álbum existente"
                            : "")
                    + ". Ela só abre para você logado, então NÃO vai "
                    + "para o convidado (daria erro sem login) e o "
                    + "botão de ver o álbum ainda não aparece no "
                    + "convite. Para ele aparecer: abra o álbum no "
                    + "Google Fotos → Compartilhar → criar link, "
                    + "copie o link "
                    + "photos.app.goo.gl e cole em “Colar link de "
                    + "compartilhamento” no menu do link.";
        }
        return "⚠️ Esse endereço não é um link público de "
                + "compartilhamento do Google Fotos "
                + "(photos.app.goo.gl/… ou "
                + "photos.google.com/share/…?key=…), então ele "
                + "não vai para o convidado e o botão de ver o álbum "
                + "não aparece no convite. Compartilhe o álbum no "
                + "Google Fotos e cole o "
                + "link photos.app.goo.gl em “Colar link de "
                + "compartilhamento” no menu do link.";
    }

    /** Se a URL traz a key e há álbum nomeado, mapeia nome→key. */
    private void applyShareMapping(String album, String shareUrl) {
        String key = extractAlbumKey(shareUrl);
        if (album != null && !album.trim().isEmpty() && key != null) {
            saveAlbumKey(album, key);
        }
    }

    /**
     * URL PRIVADA automática do álbum (photos.google.com/album/<key>):
     * com álbum preenchido e key conhecida (criada pelo PhotoHub ao
     * criar o link, no primeiro upload ou mapeada via URL longa
     * colada). Só para o DONO abrir/compartilhar — nunca vai para o
     * convidado (404 sem login). Álbum vazio ou sem key ainda = "".
     * O gotohp NÃO compartilha o álbum (só cria e adiciona itens).
     */
    synchronized String albumUrlFor(String album) {
        if (album == null || album.trim().isEmpty()) return "";
        String key = albumKeyFor(album);
        return key == null ? "" : "https://photos.google.com/album/" + key;
    }

    /**
     * Link do álbum seguro para o CONVIDADO: somente o link público
     * colado manualmente. URL privada (/album/...) salva ou
     * automática nunca sai daqui — sem link público, "".
     */
    synchronized String effectiveShareUrl(Link link) {
        return AlbumEnsure.shareUrl(link.shareUrl, albumUrlFor(link.album));
    }

    /** URL para o dono abrir o álbum e compartilhar (privada). */
    synchronized String ownerAlbumUrl(Link link) {
        return AlbumEnsure.ownerUrl(link.shareUrl, albumUrlFor(link.album));
    }

    /**
     * Salva só o share_url (fluxo "Colar link de compartilhamento"),
     * sem mexer em título/álbum/validade/cota. Retorna o aviso
     * informativo ou null se o link não existe.
     */
    synchronized String updateShareUrl(String id, String shareUrl) {
        Link existing = getLink(id);
        if (existing == null) return null;
        ContentValues values = new ContentValues();
        values.put("share_url", shareUrl == null ? "" : shareUrl);
        int rows = getWritableDatabase().update("links", values, "id=?",
                new String[]{id});
        if (rows == 0) return null;
        applyShareMapping(existing.album, shareUrl);
        return shareUrlNotice(existing.album, shareUrl);
    }

    /**
     * Aviso informativo (não bloqueia): nome de álbum já usado por outro
     * link ou já mapeado = MESMO álbum de destino, reutilizado pela key.
     */
    synchronized String duplicateAlbumNotice(String album, String excludeId) {
        if (album == null || album.trim().isEmpty()) return "";
        String norm = albumNorm(album);
        boolean other = false;
        for (Link l : listLinks()) {
            if (!l.id.equals(excludeId) && albumNorm(l.album).equals(norm)) {
                other = true;
                break;
            }
        }
        if (!other && albumKeyFor(album) == null) return "";
        return "ℹ️ O álbum \"" + album + "\" já existe no PhotoHub: os "
                + "envios deste link vão para o MESMO álbum no Google "
                + "Fotos (reutilizado, não cria outro).";
    }

    /**
     * Renomear o álbum na edição mantém o destino: copia a key do nome
     * antigo para o novo (o mapeamento antigo fica, para outros links que
     * ainda usam o nome antigo não quebrarem). Se o novo nome já tem key
     * própria, ela vence. O título dentro do Google Fotos NÃO muda
     * sozinho (o gotohp não renomeia álbum).
     */
    synchronized String renameAlbumNotice(String oldAlbum, String newAlbum) {
        if (oldAlbum == null || newAlbum == null
                || oldAlbum.trim().isEmpty() || newAlbum.trim().isEmpty()
                || albumNorm(oldAlbum).equals(albumNorm(newAlbum))) {
            return "";
        }
        String oldKey = albumKeyFor(oldAlbum);
        if (oldKey == null) return "";
        String newKey = albumKeyFor(newAlbum);
        if (newKey != null && !newKey.equals(oldKey)) {
            return "ℹ️ Já existe um álbum \"" + newAlbum + "\" conhecido: "
                    + "os próximos envios vão para ESSE álbum, não para o "
                    + "antigo \"" + oldAlbum + "\".";
        }
        if (newKey == null) saveAlbumKey(newAlbum, oldKey);
        return "ℹ️ Álbum renomeado para \"" + newAlbum + "\" mantendo o "
                + "mesmo destino: os próximos envios caem no mesmo álbum "
                + "do Google Fotos. O título lá dentro não muda sozinho — "
                + "renomeie também no Google Fotos, se quiser.";
    }

    static String joinNotices(String... parts) {
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isEmpty()) continue;
            if (out.length() > 0) out.append("\n\n");
            out.append(part);
        }
        return out.toString();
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
        String dupNotice = duplicateAlbumNotice(link.album, link.id);
        getWritableDatabase().insertOrThrow("links", null, values);
        applyShareMapping(link.album, link.shareUrl);
        link.notice = joinNotices(dupNotice,
                shareUrlNotice(link.album, link.shareUrl));
        return link;
    }

    /**
     * Edita um link já criado sem trocar o token (quem já tem o link
     * continua usando) e sem mexer nos jobs recebidos. days null mantém
     * a validade atual; preenchido conta a partir de hoje. Link encerrado
     * pode ser editado, mas continua encerrado (reativar é separado) —
     * salvo se só estava expirado e ganhou dias. Retorna o aviso
     * informativo ("" se nenhum) ou null se o link não existe.
     */
    synchronized String updateLink(String id, String title, String album,
                                    Integer days, int gb, String shareUrl) {
        Link existing = getLink(id);
        if (existing == null) return null;
        String dupNotice = albumNorm(album).equals(albumNorm(existing.album))
                ? "" : duplicateAlbumNotice(album, id);
        // URL longa colada manda no destino: sem aviso/cópia de renomear.
        String renameNotice = extractAlbumKey(shareUrl) != null
                ? "" : renameAlbumNotice(existing.album, album);
        ContentValues values = new ContentValues();
        values.put("title", title);
        values.put("album", album);
        values.put("share_url", shareUrl == null ? "" : shareUrl);
        values.put("expires", days == null
                ? existing.expires : now() + 86400L * days);
        values.put("cap", gb * (1L << 30));
        int rows = getWritableDatabase().update("links", values, "id=?",
                new String[]{id});
        if (rows == 0) return null;
        applyShareMapping(album, shareUrl);
        return joinNotices(dupNotice, renameNotice,
                shareUrlNotice(album, shareUrl));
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

    static final class Device {
        String id, name, nickname;
        long updated;
    }

    /** Todos os dispositivos conhecidos (API admin), recentes primeiro. */
    synchronized List<Device> listDevices() {
        List<Device> devices = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("devices", null, null,
                null, null, null, "updated DESC")) {
            while (c.moveToNext()) {
                Device device = new Device();
                device.id = c.getString(c.getColumnIndexOrThrow("id"));
                device.name = c.getString(c.getColumnIndexOrThrow("name"));
                device.nickname =
                        c.getString(c.getColumnIndexOrThrow("nickname"));
                device.updated =
                        c.getLong(c.getColumnIndexOrThrow("updated"));
                if (device.name == null || device.name.isEmpty()) {
                    device.name = "Dispositivo desconhecido";
                }
                if (device.nickname == null) device.nickname = "";
                devices.add(device);
            }
        }
        return devices;
    }

    synchronized boolean deviceExists(String id) {
        if (id == null) return false;
        try (Cursor c = getReadableDatabase().query("devices",
                new String[]{"id"}, "id=?", new String[]{id},
                null, null, null)) {
            return c.moveToFirst();
        }
    }

    /** Contagem de jobs por estado (resumo da fila na API admin). */
    synchronized java.util.Map<String, Long> jobCountsByState() {
        java.util.Map<String, Long> counts = new java.util.LinkedHashMap<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT state,count(*) FROM jobs GROUP BY state", null)) {
            while (c.moveToNext()) {
                counts.put(c.getString(0), c.getLong(1));
            }
        }
        return counts;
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
                        + "WHERE link=? AND state NOT IN "
                        + "('expirado','duplicado','cópia')",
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

    /** Prova real de duplicada: confirmado com mediakey ou remote-duplicate. */
    synchronized Job proofJob(String digest, long size) {
        try (Cursor c = getReadableDatabase().query("jobs", null,
                "digest=? AND size=? AND state='confirmado' AND "
                        + "((mediakey IS NOT NULL AND mediakey!='') "
                        + "OR note='já estava no Google Fotos')",
                new String[]{digest, String.valueOf(size)}, null, null, null)) {
            return c.moveToFirst() ? readJob(c) : null;
        }
    }

    /** Registra duplicada detectada antes dos bytes (sem consumir cota). */
    synchronized void insertDuplicateJob(String id, String linkId, String name,
                                         long size, String proofId,
                                         String deviceId, String deviceName) {
        ContentValues values = new ContentValues();
        values.put("id", id);
        values.put("link", linkId);
        values.put("name", name);
        values.put("size", size);
        values.put("off", size);
        values.put("state", "duplicado");
        values.put("note", proofId);
        values.put("updated", now());
        values.put("device_id", deviceId);
        values.put("device_name", deviceName);
        getWritableDatabase().insertOrThrow("jobs", null, values);
    }

    /** [confirmados, aparelhos distintos, bytes salvos, último envio]. */
    synchronized long[] linkHistory(String linkId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT "
                        + "(SELECT count(*) FROM jobs WHERE link=? "
                        + "AND state='confirmado'),"
                        + "(SELECT count(DISTINCT device_id) FROM jobs "
                        + "WHERE link=? AND device_id IS NOT NULL "
                        + "AND state!='expirado'),"
                        + "(SELECT coalesce(sum(size),0) FROM jobs WHERE link=? "
                        + "AND state='confirmado'),"
                        + "(SELECT coalesce(max(updated),0) FROM jobs "
                        + "WHERE link=?)",
                new String[]{linkId, linkId, linkId, linkId})) {
            c.moveToFirst();
            return new long[]{c.getLong(0), c.getLong(1), c.getLong(2),
                    c.getLong(3)};
        }
    }

    /** Jobs ainda pendentes de um link (recebendo/fila/enviando). */
    synchronized long pendingCount(String linkId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT count(*) FROM jobs WHERE link=? AND state IN "
                        + "('recebendo','fila','enviando')",
                new String[]{linkId})) {
            c.moveToFirst();
            return c.getLong(0);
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
        String oldKey = albumKeyFor(albumName);
        boolean keyChanged = oldKey != null && !oldKey.equals(key);
        getWritableDatabase().execSQL(
                "INSERT INTO albums(name,album_key,created,last_error) "
                        + "VALUES(?,?,?,'') "
                        + "ON CONFLICT(name) DO UPDATE SET "
                        + "album_key=excluded.album_key,last_error=''"
                        + (keyChanged
                                ? ",share_url=NULL,share_verified=0,"
                                        + "share_attempt=0,share_error=''"
                                : ""),
                new Object[]{albumNorm(albumName), key, now()});
    }

    // ---------- compartilhamento automático do álbum ----------

    /** ShareURL automática salva (pública), ou "" se ainda não há. */
    synchronized String albumAutoShareUrlFor(String albumName) {
        if (albumName == null || albumName.trim().isEmpty()) return "";
        try (Cursor c = getReadableDatabase().query("albums",
                new String[]{"share_url"}, "name=?",
                new String[]{albumNorm(albumName)}, null, null, null)) {
            if (!c.moveToFirst()) return "";
            String url = c.getString(0);
            return url == null ? "" : url;
        } catch (Exception e) {
            return "";
        }
    }

    /** Interruptores do share automático já conferidos no aparelho? */
    synchronized boolean albumShareVerifiedFor(String albumName) {
        if (albumName == null || albumName.trim().isEmpty()) return false;
        try (Cursor c = getReadableDatabase().query("albums",
                new String[]{"share_verified"}, "name=?",
                new String[]{albumNorm(albumName)}, null, null, null)) {
            return c.moveToFirst() && c.getInt(0) == 1;
        } catch (Exception e) {
            return false;
        }
    }

    synchronized long albumShareAttemptFor(String albumName) {
        if (albumName == null || albumName.trim().isEmpty()) return 0;
        try (Cursor c = getReadableDatabase().query("albums",
                new String[]{"share_attempt"}, "name=?",
                new String[]{albumNorm(albumName)}, null, null, null)) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    synchronized String albumShareErrorFor(String albumName) {
        if (albumName == null || albumName.trim().isEmpty()) return "";
        try (Cursor c = getReadableDatabase().query("albums",
                new String[]{"share_error"}, "name=?",
                new String[]{albumNorm(albumName)}, null, null, null)) {
            if (!c.moveToFirst()) return "";
            String error = c.getString(0);
            return error == null ? "" : error;
        } catch (Exception e) {
            return "";
        }
    }

    /** Guarda a ShareURL automática e o estado de conferência. */
    synchronized void saveAlbumAutoShare(String albumName, String shareUrl,
                                         boolean verified) {
        if (albumName == null || albumName.trim().isEmpty()
                || !AlbumEnsure.isPublicShareUrl(shareUrl)) return;
        getWritableDatabase().execSQL(
                "UPDATE albums SET share_url=?,share_verified=?,"
                        + "share_error='',share_attempt=? WHERE name=?",
                new Object[]{shareUrl.trim(), verified ? 1 : 0, now(),
                        albumNorm(albumName)});
    }

    synchronized void recordAlbumShareAttempt(String albumName, String error,
                                              long atSeconds) {
        if (albumName == null || albumName.trim().isEmpty()) return;
        String shortError = error == null ? "" : error;
        if (shortError.length() > 480) {
            shortError = shortError.substring(0, 480);
        }
        getWritableDatabase().execSQL(
                "UPDATE albums SET share_error=?,share_attempt=? WHERE name=?",
                new Object[]{shortError, atSeconds, albumNorm(albumName)});
    }

    /**
     * Esquece a key (álbum apagado no Google): mantém a linha com
     * last_attempt=agora para a criação antecipada não recriar um álbum
     * vazio em paralelo com a nova tentativa de upload pelo nome.
     */
    synchronized void deleteAlbumKey(String albumName) {
        if (albumName == null || albumName.trim().isEmpty()) return;
        getWritableDatabase().execSQL(
                "INSERT INTO albums(name,album_key,created,last_error,"
                        + "last_attempt) VALUES(?,NULL,?,'',?) "
                        + "ON CONFLICT(name) DO UPDATE SET album_key=NULL,"
                        + "last_error='',last_attempt=excluded.last_attempt,"
                        + "share_url=NULL,share_verified=0,share_attempt=0,"
                        + "share_error=''",
                new Object[]{albumNorm(albumName), now(), now()});
    }

    // ---------- AlbumEnsure.Store ----------

    @Override
    public synchronized String keyFor(String album) {
        return albumKeyFor(album);
    }

    @Override
    public synchronized void saveKey(String album, String key) {
        saveAlbumKey(album, key);
    }

    @Override
    public synchronized String errorFor(String album) {
        if (album == null || album.trim().isEmpty()) return "";
        try (Cursor c = getReadableDatabase().query("albums",
                new String[]{"last_error"}, "name=?",
                new String[]{albumNorm(album)}, null, null, null)) {
            if (!c.moveToFirst()) return "";
            String error = c.getString(0);
            return error == null ? "" : error;
        }
    }

    @Override
    public synchronized long lastAttemptFor(String album) {
        if (album == null || album.trim().isEmpty()) return 0;
        try (Cursor c = getReadableDatabase().query("albums",
                new String[]{"last_attempt"}, "name=?",
                new String[]{albumNorm(album)}, null, null, null)) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }

    @Override
    public synchronized void recordAttempt(String album, String error,
                                           long atSeconds) {
        if (album == null || album.trim().isEmpty()) return;
        String shortError = error == null ? "" : error;
        // 480: o erro combinado (criação vazia + imagem inicial) cabe
        // inteiro no albumError da UI/API, sem corte no meio da causa.
        if (shortError.length() > 480) {
            shortError = shortError.substring(0, 480);
        }
        getWritableDatabase().execSQL(
                "INSERT INTO albums(name,album_key,created,last_error,"
                        + "last_attempt) VALUES(?,NULL,?,?,?) "
                        + "ON CONFLICT(name) DO UPDATE SET "
                        + "last_error=excluded.last_error,"
                        + "last_attempt=excluded.last_attempt",
                new Object[]{albumNorm(album), now(), shortError, atSeconds});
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
