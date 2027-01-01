package com.dutragusta.photohublogin;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Backup próprio automático: vigia uma pasta escolhida pelo usuário
 * (SAF/OpenDocumentTree, permissão persistente) e sobe foto/vídeo novo
 * sozinho pelo gotohp embutido, reutilizando a lógica do backup próprio
 * manual (álbum configurável, confirmação só com prova do JSON).
 *
 * Regras de segurança:
 * - NUNCA apaga o original no modo vigiado (apagar continua manual).
 * - Não reenvia o que já confirmou: registro persistente por arquivo
 *   (documentId + tamanho + modificação) e por hash SHA-256 do conteúdo.
 * - Arquivo modificado há menos de 60s é pulado (pode estar sendo
 *   gravado) e entra na próxima varredura.
 * - Varredura periódica espaçada (15 min) com o serviço ligado, mais
 *   uma ao abrir o app / ativar. Sem loop agressivo.
 */
final class AutoBackup {

    static final String PREF_ON = "backup_auto_ligado";
    static final String PREF_TREE = "backup_auto_pasta_uri";
    static final String PREF_TREE_NAME = "backup_auto_pasta_nome";
    static final String PREF_ALBUM = "backup_auto_album";
    static final String PREF_LAST = "backup_auto_ultimo";
    static final String PREF_PENDING = "backup_auto_pendentes";
    static final String PREF_CONFIRMED = "backup_auto_confirmados";

    private static final long SCAN_INTERVAL_MIN = 15;
    private static final long MIN_AGE_MS = 60_000;
    private static final long MAX_FILE = 4L * 1024 * 1024 * 1024;
    private static final int BATCH = 20;
    private static final int MAX_DEPTH = 6;
    private static final int MAX_FILES_PER_SCAN = 500;

    private static ScheduledExecutorService scheduler;
    private static final AtomicBoolean scanning = new AtomicBoolean(false);

    private AutoBackup() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(HubService.PREFS,
                Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        return prefs(context).getBoolean(PREF_ON, false)
                && !prefs(context).getString(PREF_TREE, "").isEmpty();
    }

    static void setEnabled(Context context, boolean on, Uri tree,
                           String treeName, String album) {
        SharedPreferences.Editor e = prefs(context).edit();
        e.putBoolean(PREF_ON, on);
        if (tree != null) e.putString(PREF_TREE, tree.toString());
        if (treeName != null) e.putString(PREF_TREE_NAME, treeName);
        if (album != null) e.putString(PREF_ALBUM, album);
        e.apply();
        if (on) startScheduler(context);
        else stopScheduler();
    }

    static void setAlbum(Context context, String album) {
        prefs(context).edit().putString(PREF_ALBUM, album).apply();
    }

    static String statusLine(Context context) {
        SharedPreferences p = prefs(context);
        if (!p.getBoolean(PREF_ON, false)) {
            return "Backup automático desligado.";
        }
        String name = p.getString(PREF_TREE_NAME, "pasta escolhida");
        String album = p.getString(PREF_ALBUM, "");
        String last = p.getString(PREF_LAST, "");
        int pending = p.getInt(PREF_PENDING, 0);
        int confirmed = p.getInt(PREF_CONFIRMED, 0);
        return "👁 Vigiando: " + name
                + (album.isEmpty() ? " → biblioteca do Google Fotos"
                        : " → álbum \"" + album + "\"")
                + "\nConfirmados no total: " + confirmed
                + " · Pendentes na última varredura: " + pending
                + (last.isEmpty() ? "" : "\nÚltimo envio: " + last)
                + "\nVarredura a cada " + SCAN_INTERVAL_MIN
                + " min com o serviço ligado e ao abrir o app. "
                + "Originais nunca são apagados automaticamente.";
    }

    /** Liga a varredura periódica (idempotente). */
    static synchronized void startScheduler(Context context) {
        if (scheduler != null && !scheduler.isShutdown()) return;
        final Context app = context.getApplicationContext();
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "photohub-backup-auto");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleWithFixedDelay(() -> scanOnce(app),
                30, SCAN_INTERVAL_MIN * 60, TimeUnit.SECONDS);
    }

    static synchronized void stopScheduler() {
        if (scheduler != null) scheduler.shutdownNow();
        scheduler = null;
    }

    /** Varredura imediata em segundo plano (abrir app / ativar / botão). */
    static void scanSoon(Context context) {
        if (!enabled(context)) return;
        final Context app = context.getApplicationContext();
        startScheduler(app);
        new Thread(() -> scanOnce(app), "photohub-backup-auto-agora")
                .start();
    }

    // ---------- registro persistente ----------

    private static File registryFile(Context context) {
        return new File(context.getFilesDir(), "backup-auto-registro.json");
    }

    private static JSONObject loadRegistry(Context context) {
        try {
            File f = registryFile(context);
            if (!f.exists()) return new JSONObject();
            byte[] bytes = new byte[(int) f.length()];
            try (FileInputStream in = new FileInputStream(f)) {
                int read = 0;
                while (read < bytes.length) {
                    int n = in.read(bytes, read, bytes.length - read);
                    if (n < 0) break;
                    read += n;
                }
            }
            return new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static void saveRegistry(Context context, JSONObject registry) {
        try {
            File tmp = new File(context.getFilesDir(),
                    "backup-auto-registro.json.tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(registry.toString()
                        .getBytes(StandardCharsets.UTF_8));
            }
            tmp.renameTo(registryFile(context));
        } catch (Exception ignored) {
        }
    }

    // ---------- varredura ----------

    private static final class Found {
        Uri uri;
        String docId;
        String name;
        long size;
        long modified;
        File staging;
        String hash;
    }

    private static void collect(Context context, Uri tree, String parentId,
                                int depth, List<Found> out) {
        if (depth > MAX_DEPTH || out.size() >= MAX_FILES_PER_SCAN) return;
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(
                tree, parentId);
        String[] cols = {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        };
        try (Cursor c = context.getContentResolver()
                .query(children, cols, null, null, null)) {
            if (c == null) return;
            while (c.moveToNext()) {
                String docId = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                if (docId == null || name == null) continue;
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    if (!name.startsWith(".")) {
                        collect(context, tree, docId, depth + 1, out);
                    }
                    continue;
                }
                if (name.startsWith(".")
                        || !PortalServer.isSupportedMedia(name)) {
                    continue;
                }
                Found f = new Found();
                f.docId = docId;
                f.name = name;
                f.uri = DocumentsContract
                        .buildDocumentUriUsingTree(tree, docId);
                f.size = c.isNull(3) ? -1 : c.getLong(3);
                f.modified = c.isNull(4) ? 0 : c.getLong(4);
                if (f.size == 0 || f.size > MAX_FILE) continue;
                out.add(f);
                if (out.size() >= MAX_FILES_PER_SCAN) return;
            }
        } catch (Exception ignored) {
            // Sem permissão/pasta removida: próxima varredura tenta de novo;
            // o status continua mostrando a pasta configurada.
        }
    }

    static void scanOnce(Context context) {
        if (!enabled(context)) return;
        if (!scanning.compareAndSet(false, true)) return;
        try {
            runScan(context);
        } catch (Exception ignored) {
        } finally {
            scanning.set(false);
        }
    }

    private static void runScan(Context context) {
        SharedPreferences p = prefs(context);
        Uri tree = Uri.parse(p.getString(PREF_TREE, ""));
        String album = p.getString(PREF_ALBUM, "").trim();
        if (album.length() > 80 || album.equalsIgnoreCase("AUTO")) {
            album = "";
        }
        HubEngine engine = HubEngine.get(context);
        if (engine.activeAccount().isEmpty()) {
            // Sem conta conectada não queima tentativa: espera o login.
            p.edit().putString(PREF_LAST,
                    "aguardando login na conta Google (standalone)")
                    .apply();
            return;
        }
        JSONObject registry = loadRegistry(context);
        JSONObject files = registry.optJSONObject("files");
        if (files == null) {
            files = new JSONObject();
            try { registry.put("files", files); } catch (Exception ignored) {}
        }
        Set<String> confirmedHashes = new HashSet<>();
        JSONArray hashArray = registry.optJSONArray("hashes");
        if (hashArray != null) {
            for (int i = 0; i < hashArray.length(); i++) {
                confirmedHashes.add(hashArray.optString(i));
            }
        }

        List<Found> found = new ArrayList<>();
        collect(context, tree,
                DocumentsContract.getTreeDocumentId(tree), 0, found);

        long now = System.currentTimeMillis();
        List<Found> pending = new ArrayList<>();
        for (Found f : found) {
            JSONObject entry = files.optJSONObject(f.docId);
            if (entry != null
                    && entry.optLong("size", -1) == f.size
                    && entry.optLong("modified", -1) == f.modified
                    && "confirmado".equals(entry.optString("state"))) {
                continue; // já confirmado e não mudou: não reenvia
            }
            if (f.modified > 0 && now - f.modified < MIN_AGE_MS) {
                continue; // pode estar sendo gravado; próxima varredura
            }
            pending.add(f);
        }
        p.edit().putInt(PREF_PENDING, pending.size()).apply();
        if (pending.isEmpty()) return;

        File dir = new File(context.getFilesDir(), "backup-auto");
        if (!dir.exists() && !dir.mkdirs()) return;
        HubDb db = HubDb.get(context);
        int confirmedNow = 0;

        for (int start = 0; start < pending.size(); start += BATCH) {
            if (!enabled(context)) break;
            List<Found> batch = pending.subList(start,
                    Math.min(start + BATCH, pending.size()));
            List<Found> ready = new ArrayList<>();
            for (Found f : batch) {
                if (stage(context, f, dir)) {
                    if (confirmedHashes.contains(f.hash)) {
                        // Mesmo conteúdo já confirmado (ex.: cópia do
                        // arquivo): registra sem subir de novo.
                        markConfirmed(files, f);
                        f.staging.delete();
                        confirmedNow++;
                    } else {
                        ready.add(f);
                    }
                }
            }
            if (!ready.isEmpty()) {
                List<File> paths = new ArrayList<>();
                List<String> names = new ArrayList<>();
                for (Found f : ready) {
                    paths.add(f.staging);
                    names.add(f.staging.getName());
                }
                boolean hasPair = HubEngine.hasLivePhotoPair(names);
                String storedKey = album.isEmpty()
                        ? null : db.albumKeyFor(album);
                HubEngine.UploadOutcome outcome =
                        engine.runUploadCancellable(paths,
                                album.isEmpty() ? null
                                        : storedKey != null
                                                ? storedKey : album,
                                hasPair, null);
                if (!album.isEmpty() && storedKey != null
                        && (outcome.cliError
                                || !outcome.albumError.isEmpty())) {
                    db.deleteAlbumKey(album);
                    outcome = engine.runUploadCancellable(
                            paths, album, hasPair, null);
                }
                if (!album.isEmpty() && outcome.albumError.isEmpty()
                        && outcome.albumKey != null) {
                    db.saveAlbumKey(album, outcome.albumKey);
                }
                JSONArray results = outcome.summary == null ? null
                        : outcome.summary.optJSONArray("results");
                for (Found f : ready) {
                    JSONObject r = engine.resultFor(
                            results, f.staging.getName());
                    boolean ok = outcome.albumError.isEmpty() && r != null
                            && ((r.optBoolean("success", false)
                                    && !r.optString("mediaKey", "")
                                            .isEmpty())
                                || (r.optBoolean("skipped", false)
                                    && "remote-duplicate".equals(
                                            r.optString("skipCode", ""))));
                    if (ok) {
                        // Só com prova do JSON vira confirmado.
                        markConfirmed(files, f);
                        confirmedHashes.add(f.hash);
                        confirmedNow++;
                    }
                    // Sem prova: continua pendente e a próxima
                    // varredura tenta de novo (o gotohp reconhece
                    // duplicado remoto se já tiver subido).
                    f.staging.delete();
                }
            }
            try { registry.put("hashes", new JSONArray(confirmedHashes)); } catch (Exception ignored) {}
            saveRegistry(context, registry);
        }

        int totalConfirmed = p.getInt(PREF_CONFIRMED, 0) + confirmedNow;
        String stamp = new SimpleDateFormat("dd/MM/yyyy HH:mm",
                Locale.forLanguageTag("pt-BR")).format(new Date());
        p.edit()
                .putInt(PREF_CONFIRMED, totalConfirmed)
                .putInt(PREF_PENDING,
                        Math.max(0, pending.size() - confirmedNow))
                .putString(PREF_LAST, stamp + " · " + confirmedNow
                        + " confirmado(s) nesta varredura")
                .apply();
    }

    private static void markConfirmed(JSONObject files, Found f) {
        try {
            JSONObject entry = new JSONObject();
            entry.put("name", f.name);
            entry.put("size", f.size);
            entry.put("modified", f.modified);
            entry.put("hash", f.hash == null ? "" : f.hash);
            entry.put("state", "confirmado");
            files.put(f.docId, entry);
        } catch (Exception ignored) {
        }
    }

    /** Copia para a pasta privada calculando o SHA-256 no caminho. */
    private static boolean stage(Context context, Found f, File dir) {
        String name = HubEngine.safeName(f.name);
        File dest = new File(dir, name);
        int n = 1;
        while (dest.exists()) {
            n++;
            int dot = name.lastIndexOf('.');
            dest = new File(dir, dot > 0
                    ? name.substring(0, dot) + "-" + n + name.substring(dot)
                    : name + "-" + n);
        }
        try (InputStream in = context.getContentResolver()
                .openInputStream(f.uri);
             FileOutputStream out = new FileOutputStream(dest)) {
            if (in == null) return false;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            int read;
            long copied = 0;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                digest.update(buffer, 0, read);
                copied += read;
            }
            if (f.size > 0 && copied != f.size) {
                dest.delete();
                return false;
            }
            if (f.size <= 0) f.size = copied;
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) {
                hex.append(String.format(Locale.US, "%02x", b));
            }
            f.hash = hex.toString();
            f.staging = dest;
            return true;
        } catch (Exception e) {
            dest.delete();
            return false;
        }
    }
}
