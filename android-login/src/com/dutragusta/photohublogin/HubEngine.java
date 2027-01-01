package com.dutragusta.photohublogin;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.system.Os;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Motor do PhotoHub standalone: fila, dedup, pareamento Live Photo e upload
 * pelo gotohp embutido. Replica o comportamento do worker do server.mjs
 * (branch feature/album-standalone): confirmação automática só com prova no
 * JSON do gotohp (success+mediaKey ou remote-duplicate); erro de álbum ou
 * JSON ilegível deixa o job em "revisar" com a cópia local guardada.
 */
final class HubEngine {

    static final long CHUNK = 2L << 20;          // 2 MiB
    static final long GIB = 1L << 30;
    private static final long PAIR_WAIT_SECONDS = 60;
    private static final long RETRY_BASE_SECONDS = 30;

    private static HubEngine instance;

    private final Context context;
    private final HubDb db;
    private final File root;
    private final Set<String> busy = new HashSet<>();
    private volatile boolean running;
    private Thread workerThread;
    private long lastClean;

    static synchronized HubEngine get(Context context) {
        if (instance == null) instance = new HubEngine(context.getApplicationContext());
        return instance;
    }

    /** Pasta privada com banco e arquivos recebidos (equivalente a ~/.photohub). */
    static File rootDir(Context context) {
        File root = new File(context.getFilesDir(), "photohub");
        if (!root.exists()) root.mkdirs();
        return root;
    }

    private HubEngine(Context context) {
        this.context = context;
        this.root = rootDir(context);
        this.db = HubDb.get(context);
    }

    File root() {
        return root;
    }

    HubDb db() {
        return db;
    }

    File file(String id) {
        return new File(root, id);
    }

    File gotohpBinary() {
        return new File(context.getApplicationInfo().nativeLibraryDir, "libgotohp.so");
    }

    // ---------- criação antecipada do álbum ----------

    private volatile AlbumEnsure.Coordinator albumCoordinator;

    /**
     * Coordenador da criação antecipada: executor de uma thread só
     * (daemon), runner = criação vazia via gotohp com fallback da
     * imagem inicial (createAlbumViaGotohp). Ver AlbumEnsure para
     * idempotência/backoff.
     */
    AlbumEnsure.Coordinator albumCoordinator() {
        AlbumEnsure.Coordinator coordinator = albumCoordinator;
        if (coordinator == null) {
            synchronized (this) {
                coordinator = albumCoordinator;
                if (coordinator == null) {
                    java.util.concurrent.ExecutorService executor =
                            java.util.concurrent.Executors
                                    .newSingleThreadExecutor(runnable -> {
                                        Thread thread = new Thread(runnable,
                                                "photohub-album");
                                        thread.setDaemon(true);
                                        return thread;
                                    });
                    coordinator = new AlbumEnsure.Coordinator(db,
                            this::createAlbumViaGotohp, executor,
                            HubDb::now);
                    albumCoordinator = coordinator;
                }
            }
        }
        return coordinator;
    }

    // Criação vazia = auth + 1 POST; se passar disso, ou o endpoint
    // pendurou (o gotohp não põe timeout no HTTP) ou a rede está ruim
    // — nos dois casos o fallback pelo upload assume. Na 2.10.3 eram
    // 90s e o estado ficava "criando…" por ~1–2 min antes do erro.
    private static final long ALBUM_CREATE_TIMEOUT_SECONDS = 45;
    // Imagem inicial é um PNG pequeno: auth + hash check + upload +
    // commit + criar álbum. Teto generoso, mas finito — nunca os
    // 3600s da fila, para não travar o coordenador/worker.
    private static final long PLACEHOLDER_TIMEOUT_SECONDS = 240;

    /**
     * Cria o álbum e devolve a key: primeiro vazio
     * (`gotohp album create`); se falhar, fallback subindo a imagem
     * inicial determinística com `--album <nome>` (caminho de upload
     * já provado no aparelho), capturando a album key do summary.
     * Falha dos dois vira mensagem curta com as duas causas (sem
     * despejar saída crua/corpo de resposta no erro nem no log).
     */
    private String createAlbumViaGotohp(String album) throws Exception {
        if (!gotohpBinary().exists()) {
            throw new IllegalStateException(
                    "O gotohp não está neste aparelho; o álbum nasce no "
                            + "primeiro envio.");
        }
        ExecResult result = execGotohp(
                Arrays.asList("album", "create", album),
                ALBUM_CREATE_TIMEOUT_SECONDS);
        String key = result.exitCode == 0 && !result.timedOut
                ? AlbumEnsure.parseAlbumKey(result.output) : null;
        if (key != null) return key;
        String createError = AlbumEnsure.shortError(result.output,
                result.exitCode, result.timedOut,
                ALBUM_CREATE_TIMEOUT_SECONDS);
        Log.w("PhotoHubAlbum", "album create falhou: " + createError);
        if (!AlbumEnsure.shouldFallbackToPlaceholder(result.output,
                result.timedOut)) {
            throw new IllegalStateException(
                    "Não foi possível criar o álbum: " + createError
                            + ". O link continua válido para enviar fotos.");
        }
        try {
            String placeholderKey = createAlbumWithPlaceholder(album);
            Log.i("PhotoHubAlbum",
                    "álbum criado pela imagem inicial (fallback)");
            return placeholderKey;
        } catch (Exception e) {
            String placeholderError = e.getMessage() == null
                    || e.getMessage().isEmpty()
                    ? "falha inesperada" : e.getMessage();
            Log.w("PhotoHubAlbum",
                    "fallback da imagem inicial falhou: " + placeholderError);
            throw new IllegalStateException(AlbumEnsure.combinedError(
                    createError, placeholderError));
        }
    }

    /**
     * Fallback: gera o PNG inicial (conteúdo determinístico por álbum)
     * e sobe com `--album <nome>`, o que cria o álbum com essa imagem
     * e devolve a album key no summary. Idempotência: o coordenador
     * serializa por álbum e não repete com key salva; se um retry
     * acontecer sem key (ex.: imagem confirmada mas key não veio), o
     * mesmo conteúdo cai no hash check do gotohp e reaproveita a
     * mídia, sem duplicar a imagem. A cópia local é apagada sempre; a
     * imagem no Google Fotos pode ser apagada manualmente depois.
     */
    private String createAlbumWithPlaceholder(String album) throws Exception {
        String existing = db.albumKeyFor(album);
        if (existing != null) return existing;
        File dir = new File(root, ".album-placeholder-"
                + sha256Bytes(AlbumEnsure.norm(album)
                        .getBytes(StandardCharsets.UTF_8)).substring(0, 16));
        File placeholder = new File(dir, AlbumEnsure.PLACEHOLDER_FILE_NAME);
        try {
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IllegalStateException(
                        "não consegui preparar a imagem inicial no aparelho");
            }
            writePlaceholderPng(placeholder, album);
            // Data fixa: a imagem inicial não finge ser foto de hoje e
            // o upload fica reprodutível entre retries.
            placeholder.setLastModified(1700000000000L);
            UploadOutcome outcome = runUpload(
                    java.util.Collections.singletonList(placeholder),
                    album, false, PLACEHOLDER_TIMEOUT_SECONDS);
            boolean mediaConfirmed = false;
            if (outcome.summary != null) {
                JSONObject item = resultFor(
                        outcome.summary.optJSONArray("results"),
                        placeholder.getName());
                mediaConfirmed = item != null
                        && ((item.optBoolean("success", false)
                                && !item.optString("mediaKey", "").isEmpty())
                        || (item.optBoolean("skipped", false)
                                && "remote-duplicate".equals(
                                        item.optString("skipCode", ""))));
            }
            String error = AlbumEnsure.placeholderError(
                    outcome.summary != null, outcome.cliError,
                    outcome.exitCode, outcome.timedOut,
                    PLACEHOLDER_TIMEOUT_SECONDS, outcome.albumError,
                    outcome.albumKey, mediaConfirmed);
            if (error == null) return outcome.albumKey;
            // Outro caminho (upload/backup) pode ter salvo a key
            // enquanto o fallback rodava: ela vale, sem novo álbum.
            String saved = db.albumKeyFor(album);
            if (saved != null) return saved;
            throw new IllegalStateException(error);
        } finally {
            placeholder.delete();
            dir.delete();
        }
    }

    /** PNG inicial 1200×800 com texto neutro (ver placeholderLines). */
    private void writePlaceholderPng(File dest, String album)
            throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(1200, 800,
                Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.rgb(18, 61, 43));
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            List<String> lines = AlbumEnsure.placeholderLines(album);
            float[] sizes = {64f, 52f, 44f, 40f};
            float y = 250f;
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                if (line.isEmpty()) continue;
                paint.setTextSize(sizes[Math.min(i, sizes.length - 1)]);
                paint.setFakeBoldText(i == 0);
                // Encolhe até caber (nome de álbum longo).
                while (paint.measureText(line) > 1080f
                        && paint.getTextSize() > 24f) {
                    paint.setTextSize(paint.getTextSize() - 4f);
                }
                canvas.drawText(line, 600f, y, paint);
                y += paint.getTextSize() + 44f;
            }
            try (FileOutputStream out = new FileOutputStream(dest)) {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw new IllegalStateException(
                            "não consegui gerar a imagem inicial");
                }
            }
        } finally {
            bitmap.recycle();
        }
    }

    private static String sha256Bytes(byte[] data) throws Exception {
        StringBuilder hex = new StringBuilder(64);
        for (byte b : MessageDigest.getInstance("SHA-256").digest(data)) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }

    /**
     * Agenda a criação do álbum vazio em segundo plano (não bloqueia
     * criação/edição/listagem do link). force=true na criação/edição
     * explícita; false na listagem (respeita o backoff após falha).
     */
    void ensureAlbumAsync(String album, boolean force) {
        albumCoordinator().ensureAsync(album, force);
        ensureShareAsync(album, force);
    }

    // ---------- compartilhamento automático do álbum ----------

    /**
     * Interruptores do ShareAlbum conferidos no aparelho em
     * 31/12/2026 (álbum de teste do Gustavo): Colaborações,
     * comentários/reações e localização nascem LIGADOS com o
     * template original. Gustavo aceitou Colaborações ligado
     * em 31/12/2026 ("não tem problema o botão de colaborar
     * ficar ativo"), então a ShareURL automática é exposta na
     * página do convite; o fluxo manual de colar o link continua
     * valendo como fallback e tem prioridade.
     */
    static final boolean SHARE_TOGGLES_VERIFIED = true;

    private static final long ALBUM_SHARE_TIMEOUT_SECONDS = 45;
    private final Set<String> shareInFlight = new HashSet<>();
    private volatile java.util.concurrent.ExecutorService shareExecutor;

    private java.util.concurrent.ExecutorService shareExecutor() {
        java.util.concurrent.ExecutorService executor = shareExecutor;
        if (executor == null) {
            synchronized (this) {
                executor = shareExecutor;
                if (executor == null) {
                    executor = java.util.concurrent.Executors
                            .newSingleThreadExecutor(runnable -> {
                                Thread thread = new Thread(runnable,
                                        "photohub-album-share");
                                thread.setDaemon(true);
                                return thread;
                            });
                    shareExecutor = executor;
                }
            }
        }
        return executor;
    }

    /**
     * Agenda o compartilhamento automático em segundo plano: se o
     * álbum ainda não tem key, espera/cria pelo coordenador antes
     * (ensureSync serializa por álbum); com key e sem ShareURL
     * automática, roda `gotohp album share <key>`. Falha registra
     * erro curto + backoff e mantém o estado unshared (manual).
     */
    void ensureShareAsync(String album, boolean force) {
        if (album == null || album.trim().isEmpty()) return;
        String name = album.trim();
        synchronized (shareInFlight) {
            if (shareInFlight.contains(AlbumEnsure.norm(name))) return;
            boolean hasKey = db.albumKeyFor(name) != null;
            boolean hasShare = !db.albumAutoShareUrlFor(name).isEmpty();
            if (hasShare) return;
            if (hasKey && !AlbumEnsure.shouldShareAttempt(true, false,
                    false, db.albumShareAttemptFor(name), HubDb.now(),
                    force)) {
                return;
            }
            shareInFlight.add(AlbumEnsure.norm(name));
        }
        shareExecutor().execute(() -> {
            try {
                String key = db.albumKeyFor(name);
                if (key == null) {
                    key = albumCoordinator().ensureSync(name, force);
                }
                if (key == null) return;
                if (!db.albumAutoShareUrlFor(name).isEmpty()) return;
                if (!AlbumEnsure.shouldShareAttempt(true, false, false,
                        db.albumShareAttemptFor(name), HubDb.now(),
                        force)) {
                    return;
                }
                shareAlbumViaGotohp(name, key);
            } finally {
                synchronized (shareInFlight) {
                    shareInFlight.remove(AlbumEnsure.norm(name));
                }
            }
        });
    }

    private void shareAlbumViaGotohp(String album, String albumKey) {
        long at = HubDb.now();
        if (!gotohpBinary().exists()) {
            db.recordAlbumShareAttempt(album,
                    "o gotohp não está neste aparelho", at);
            return;
        }
        ExecResult result = execGotohp(
                Arrays.asList("album", "share", albumKey),
                ALBUM_SHARE_TIMEOUT_SECONDS);
        String shareUrl = result.exitCode == 0 && !result.timedOut
                ? AlbumEnsure.parseShareUrl(result.output) : null;
        if (shareUrl != null) {
            db.saveAlbumAutoShare(album, shareUrl,
                    SHARE_TOGGLES_VERIFIED);
            Log.i("PhotoHubAlbum", "álbum compartilhado automaticamente"
                    + (SHARE_TOGGLES_VERIFIED
                            ? " (interruptores conferidos)"
                            : " (aguardando conferência dos interruptores)"));
            return;
        }
        String error = AlbumEnsure.shortError(result.output,
                result.exitCode, result.timedOut,
                ALBUM_SHARE_TIMEOUT_SECONDS);
        Log.w("PhotoHubAlbum", "album share falhou: " + error);
        db.recordAlbumShareAttempt(album,
                "compartilhamento automático falhou: " + error, at);
    }

    /** Links existentes: garante álbum dos ativos ainda sem key. */
    void ensureAlbumsForLinks(List<HubDb.Link> links) {
        for (HubDb.Link link : links) {
            if (link.active == 1 && link.expires > HubDb.now()
                    && link.album != null && !link.album.trim().isEmpty()) {
                ensureAlbumAsync(link.album, false);
            }
        }
    }

    /**
     * "none"|"pending"|"error"|"unshared"|"ready" para a API
     * admin/UI. ready = álbum criado E link público disponível;
     * unshared = álbum criado, ainda sem link público (convidado
     * não vê botão de álbum). Link antigo com URL privada salva
     * (ex.: "maceió") cai em unshared automaticamente.
     */
    String albumState(HubDb.Link link) {
        String base = albumCoordinator().stateFor(link.album);
        if ("unshared".equals(base)
                && !albumShareUrl(link).isEmpty()) {
            return "ready";
        }
        return base;
    }

    /** Mensagem curta da última falha (também durante um retry). */
    String albumError(HubDb.Link link) {
        return albumCoordinator().errorFor(link.album);
    }

    /**
     * Link do álbum para o convidado / "copiar link do álbum":
     * link público colado manualmente (prioridade) ou a ShareURL
     * automática do ShareAlbum, cujos interruptores já foram
     * conferidos no aparelho e aceitos pelo Gustavo. A URL
     * privada do álbum nunca é exposta (404 para o convidado).
     */
    String albumShareUrl(HubDb.Link link) {
        return AlbumEnsure.effectiveShareUrl(link.shareUrl,
                db.albumAutoShareUrlFor(link.album),
                SHARE_TOGGLES_VERIFIED
                        || db.albumShareVerifiedFor(link.album));
    }

    /** URL privada para o dono abrir o álbum e compartilhar. */
    String ownerAlbumUrl(HubDb.Link link) {
        return db.ownerAlbumUrl(link);
    }

    // ---------- ciclo de vida ----------

    synchronized void start() {
        if (running) return;
        // Interrupção durante envio: volta para revisão, como no Node.
        db.exec("UPDATE jobs SET state='revisar',note='Interrupção durante o envio' "
                + "WHERE state='enviando'");
        for (HubDb.Job job : db.jobsByState("recebendo")) {
            if (job.off == job.size) finish(job.id);
        }
        clean();
        running = true;
        workerThread = new Thread(this::loop, "photohub-fila");
        workerThread.setDaemon(true);
        workerThread.start();
    }

    synchronized void stop() {
        running = false;
        if (workerThread != null) workerThread.interrupt();
        workerThread = null;
    }

    boolean isRunning() {
        return running;
    }

    private void loop() {
        while (running) {
            try {
                workOnce();
                if (System.currentTimeMillis() - lastClean > 60000) clean();
            } catch (Exception ignored) {
                // A fila não pode morrer por um erro pontual.
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                if (!running) return;
            }
        }
    }

    // ---------- recebimento / dedup / pareamento ----------

    static String extOf(String name) {
        String lower = name == null ? "" : name.toLowerCase();
        int dot = lower.lastIndexOf('.');
        return dot >= 0 ? lower.substring(dot + 1) : lower;
    }

    static String stemOf(String name) {
        return (name == null ? "" : name).replaceFirst("\\.[^.]*$", "").toLowerCase();
    }

    private static final Set<String> PAIR_PHOTO =
            new HashSet<>(Arrays.asList("heic", "heif", "jpg", "jpeg"));
    private static final Set<String> PAIR_VIDEO =
            new HashSet<>(Arrays.asList("mov", "mp4"));

    static boolean pairable(String name) {
        return PAIR_PHOTO.contains(extOf(name)) || PAIR_VIDEO.contains(extOf(name));
    }

    private HubDb.Job pairOf(HubDb.Job job, String... states) {
        for (HubDb.Job other : db.linkJobsInStates(job.link, states)) {
            if (other.id.equals(job.id)) continue;
            if (!stemOf(other.name).equals(stemOf(job.name))) continue;
            boolean minePhoto = PAIR_PHOTO.contains(extOf(job.name));
            boolean otherPhoto = PAIR_PHOTO.contains(extOf(other.name));
            boolean mineVideo = PAIR_VIDEO.contains(extOf(job.name));
            boolean otherVideo = PAIR_VIDEO.contains(extOf(other.name));
            if ((minePhoto && otherVideo) || (mineVideo && otherPhoto)) return other;
        }
        return null;
    }

    String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte b : digest.digest()) hex.append(String.format("%02x", b));
        return hex.toString();
    }

    /** Arquivo completo recebido: dedup por SHA-256 e entrada na fila. */
    void finish(String jobId) {
        synchronized (busy) {
            if (busy.contains(jobId)) return;
            busy.add(jobId);
        }
        try {
            HubDb.Job job = db.getJob(jobId);
            if (job == null || !"recebendo".equals(job.state) || job.off != job.size) return;
            String digest = sha256(file(job.id));
            HubDb.Job prior = db.jobByDigest(digest);
            ContentValues values = new ContentValues();
            if (prior != null && !prior.id.equals(job.id)) {
                values.put("state", "duplicado");
                values.put("note", prior.id);
                db.updateJob(job.id, values);
                file(job.id).delete();
            } else {
                HubDb.Job partner = pairable(job.name) ? pairOf(job, "fila") : null;
                if (partner != null) {
                    ContentValues due = new ContentValues();
                    due.put("due", 0);
                    db.updateJob(partner.id, due);
                }
                values.put("state", "fila");
                values.put("digest", digest);
                values.put("due", pairable(job.name) && partner == null
                        ? HubDb.now() + PAIR_WAIT_SECONDS : 0);
                db.updateJob(job.id, values);
            }
        } catch (Exception ignored) {
            // Sem hash não entra na fila; o job fica "recebendo" para retomada.
        } finally {
            synchronized (busy) {
                busy.remove(jobId);
            }
        }
    }

    boolean isBusy(String jobId) {
        synchronized (busy) {
            return busy.contains(jobId);
        }
    }

    /** Reserva o job (escrita de chunk, limpeza); false se já estiver em uso. */
    boolean tryClaim(String jobId) {
        synchronized (busy) {
            return busy.add(jobId);
        }
    }

    void release(String jobId) {
        synchronized (busy) {
            busy.remove(jobId);
        }
    }

    /**
     * Botão "Limpar histórico": apaga registro e arquivo local só dos jobs
     * confirmados/duplicados. Sem confirmação (recebendo, fila, enviando,
     * falha, revisar, expirado) nada é apagado. Cada job é reservado em
     * busy e o estado é reconferido antes de apagar, para nunca remover
     * arquivo de envio em andamento. Retorna quantos foram apagados.
     */
    int clearRecebimentos() {
        int removed = 0;
        for (HubDb.Job job : db.jobsByState("recebendo", "falha", "revisar",
                "confirmado", "duplicado", "cópia", "expirado")) {
            if (!tryClaim(job.id)) continue;
            try {
                HubDb.Job fresh = db.getJob(job.id);
                if (fresh == null || "fila".equals(fresh.state)
                        || "enviando".equals(fresh.state)) continue;
                file(fresh.id).delete();
                removed += db.deleteJob(fresh.id);
            } finally {
                release(job.id);
            }
        }
        return removed;
    }

    /**
     * Cancelamento pedido pelo convidado no portal: só enquanto o arquivo
     * ainda não foi enviado ao Google (recebendo/fila). Remove registro e
     * arquivo parcial. Retorna "cancelado", "conflito" (já enviando ou
     * confirmado) ou "inexistente".
     */
    String cancelJob(String jobId) {
        if (!tryClaim(jobId)) return "conflito";
        try {
            HubDb.Job job = db.getJob(jobId);
            if (job == null) return "inexistente";
            if (!"recebendo".equals(job.state) && !"fila".equals(job.state)) {
                return "conflito";
            }
            file(job.id).delete();
            db.deleteJob(job.id);
            return "cancelado";
        } finally {
            release(jobId);
        }
    }

    void clean() {
        lastClean = System.currentTimeMillis();
        db.exec("UPDATE jobs SET state='expirado' WHERE state='recebendo' "
                + "AND off<size AND updated<?", HubDb.now() - 86400);
        for (HubDb.Job job : db.jobsByState("confirmado", "expirado", "duplicado")) {
            File local = file(job.id);
            if (!"duplicado".equals(job.state) && !local.exists()) continue;
            local.delete();
            ContentValues values = new ContentValues();
            if ("duplicado".equals(job.state)) {
                values.put("note", "limpo");
                values.put("state", "cópia");
                db.updateJob(job.id, values);
            } else if ("expirado".equals(job.state)) {
                values.put("note", "limpo");
                db.updateJob(job.id, values);
            }
        }
    }

    // ---------- conta standalone ----------

    static final class ExecResult {
        final int exitCode;
        final boolean timedOut;
        final boolean cancelled;
        final String output;

        ExecResult(int exitCode, boolean timedOut, String output) {
            this(exitCode, timedOut, false, output);
        }

        ExecResult(int exitCode, boolean timedOut, boolean cancelled,
                   String output) {
            this.exitCode = exitCode;
            this.timedOut = timedOut;
            this.cancelled = cancelled;
            this.output = output;
        }
    }

    ExecResult execGotohp(List<String> args, long timeoutSeconds) {
        return execGotohpCancellable(args, timeoutSeconds, null);
    }

    /**
     * Igual a execGotohp, mas se cancelFlag virar true o processo é morto
     * na hora e o resultado vem com cancelled=true (sem confirmação).
     */
    ExecResult execGotohpCancellable(List<String> args, long timeoutSeconds,
                                     AtomicBoolean cancelFlag) {
        StringBuilder output = new StringBuilder();
        try {
            List<String> command = new ArrayList<>();
            command.add(gotohpBinary().getAbsolutePath());
            command.addAll(args);
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.environment().put("HOME", context.getFilesDir().getAbsolutePath());
            builder.environment().put("TMPDIR", context.getCacheDir().getAbsolutePath());
            builder.redirectErrorStream(true);
            Process process = builder.start();
            process.getOutputStream().close();
            Thread reader = new Thread(() -> {
                try (BufferedReader lines = new BufferedReader(new InputStreamReader(
                        process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = lines.readLine()) != null) {
                        synchronized (output) {
                            if (output.length() < 16 * 1024 * 1024) {
                                output.append(line).append("\n");
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            });
            reader.start();
            long deadline = System.currentTimeMillis()
                    + timeoutSeconds * 1000;
            boolean finished = false;
            boolean cancelled = false;
            while (true) {
                if (cancelFlag != null && cancelFlag.get()) {
                    cancelled = true;
                    break;
                }
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0) break;
                if (process.waitFor(Math.min(remaining, 200),
                        TimeUnit.MILLISECONDS)) {
                    finished = true;
                    break;
                }
            }
            if (!finished) process.destroyForcibly();
            reader.join(2000);
            synchronized (output) {
                return new ExecResult(finished ? process.exitValue() : -1,
                        !finished && !cancelled, cancelled,
                        output.toString());
            }
        } catch (Exception e) {
            // Marcador seguro (só a classe da exceção): sem ele, falha
            // ao executar o binário virava erro genérico sem causa.
            return new ExecResult(-1, false,
                    "photohp-exec-failed: "
                            + e.getClass().getSimpleName());
        }
    }

    /** Conta ativa do gotohp embutido, ou "" se nenhuma. */
    String activeAccount() {
        if (!gotohpBinary().exists()) return "";
        ExecResult list = execGotohp(Arrays.asList("creds", "list"), 60);
        for (String line : list.output.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("*")) {
                String account = trimmed.substring(1).trim();
                if (!account.isEmpty()) return account.split("\\s+")[0];
            }
        }
        return "";
    }

    // ---------- worker de upload ----------

    static String safeName(String name) {
        String base = new File(name == null ? "" : name).getName()
                .replaceAll("[\\u0000-\\u001f/\\\\]", "_").trim();
        return base.isEmpty() || base.equals(".") || base.equals("..") ? "arquivo" : base;
    }

    JSONObject parseSummary(String out) {
        if (out == null) return null;
        for (int i = out.lastIndexOf('{'); i >= 0; i = out.lastIndexOf('{', i - 1)) {
            try {
                JSONObject json = new JSONObject(out.substring(i));
                if (json.optJSONArray("results") != null) return json;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    // Uploads em paralelo dentro do gotohp e lote por álbum: uma invocação
    // só para vários arquivos prontos do mesmo álbum corta o custo fixo por
    // arquivo (processo, autenticação, descoberta de álbum).
    private static final int UPLOAD_THREADS = 4;
    private static final int BATCH_MAX = 20;
    private static final long BATCH_WAIT_MS = 5000;

    private String albumOf(HubDb.Job job) {
        HubDb.Link link = db.getLink(job.link);
        return link != null && link.album != null ? link.album.trim() : "";
    }

    private void workOnce() {
        HubDb.Job first = db.firstQueued();
        if (first == null) return;
        if (!gotohpBinary().exists()) return;
        // Sem conta conectada a fila espera, sem queimar tentativas.
        if (activeAccount().isEmpty()) return;

        String album = albumOf(first);
        String norm = HubDb.albumNorm(album);
        List<HubDb.Job> batch = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        batch.add(first);
        seen.add(first.id);
        HubDb.Job partner = pairable(first.name) ? pairOf(first, "fila") : null;
        if (partner != null && seen.add(partner.id)) batch.add(partner);
        gatherBatch(batch, seen, norm);
        // Janela curta de coleta: só espera se ainda há arquivos chegando
        // que podem entrar no lote; arquivo sozinho não paga o atraso.
        long deadline = System.currentTimeMillis() + BATCH_WAIT_MS;
        while (batch.size() < BATCH_MAX && System.currentTimeMillis() < deadline
                && db.receivingCount() > 0) {
            try {
                Thread.sleep(250);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            gatherBatch(batch, seen, norm);
        }
        // Reconfere estado (cancelamento pode ter removido job da fila).
        List<HubDb.Job> claimed = new ArrayList<>();
        for (HubDb.Job job : batch) {
            HubDb.Job fresh = db.getJob(job.id);
            if (fresh != null && "fila".equals(fresh.state)) claimed.add(fresh);
        }
        batch = claimed;
        if (batch.isEmpty()) return;

        File stage = new File(root, ".upload-" + db.token());
        try {
            for (HubDb.Job job : batch) {
                ContentValues values = new ContentValues();
                values.put("state", "enviando");
                values.put("tries", job.tries + 1);
                db.updateJob(job.id, values);
            }
            List<HubDb.Job> ready = new ArrayList<>();
            for (HubDb.Job job : batch) {
                if (sha256(file(job.id)).equals(job.digest)) {
                    ready.add(job);
                } else {
                    ContentValues values = new ContentValues();
                    values.put("state", "falha");
                    values.put("note", "Integridade divergente");
                    db.updateJob(job.id, values);
                }
            }
            batch = ready;
            if (batch.isEmpty()) return;
            if (!stage.mkdirs()) throw new IllegalStateException("staging");
            List<File> paths = new ArrayList<>();
            for (HubDb.Job job : batch) {
                String name = safeName(job.name);
                File dest = new File(stage, name);
                int n = 1;
                while (dest.exists()) {
                    dest = new File(stage, name.replaceFirst("(\\.[^.]*)$",
                            "-" + (++n) + "$1"));
                }
                try {
                    Os.link(file(job.id).getAbsolutePath(), dest.getAbsolutePath());
                } catch (Exception e) {
                    copy(file(job.id), dest);
                }
                paths.add(dest);
            }
            boolean hasPair = false;
            for (HubDb.Job job : batch) {
                if (!pairable(job.name)) continue;
                for (HubDb.Job other : batch) {
                    if (!other.id.equals(job.id) && other.link.equals(job.link)
                            && stemOf(other.name).equals(stemOf(job.name))
                            && PAIR_VIDEO.contains(extOf(other.name))
                                    != PAIR_VIDEO.contains(extOf(job.name))) {
                        hasPair = true;
                    }
                }
            }
            // --album com NOME sempre cria álbum novo no gotohp; reutilizar
            // exige a album key (AF1Qip...) devolvida no JSON da 1ª vez.
            // Álbum vazio: sem --album, vai para a biblioteca.
            String storedKey = album.isEmpty() ? null : db.albumKeyFor(album);
            if (!album.isEmpty() && storedKey == null) {
                // Espera/cria o álbum vazio antes de subir pelo nome:
                // sem isso, um upload rápido durante a criação
                // antecipada criaria um SEGUNDO álbum com o mesmo nome.
                // Falha aqui não bloqueia: segue o caminho antigo
                // (--album <nome> cria o álbum com as mídias).
                storedKey = albumCoordinator().ensureSync(album, false);
            }
            UploadOutcome outcome = runUpload(paths,
                    album.isEmpty() ? null : storedKey != null ? storedKey : album,
                    hasPair);
            if (!album.isEmpty() && storedKey != null
                    && !outcome.albumError.isEmpty()) {
                // Key pode apontar para álbum apagado no Google: limpa e
                // tenta uma vez pelo nome (cria novo e devolve key nova).
                // Erro de CLI sem erro de álbum não entra: com o álbum
                // criado na criação do link, retry pelo nome duplicaria
                // o álbum a cada falha transitória; a fila tenta de novo
                // com a mesma key.
                db.deleteAlbumKey(album);
                outcome = runUpload(paths, album, hasPair);
            }
            if (outcome.summary == null) {
                if (outcome.cliError) throw new CliFailure(outcome.exitCode);
                for (HubDb.Job job : batch) {
                    ContentValues values = new ContentValues();
                    values.put("state", "revisar");
                    values.put("note",
                            "CLI retornou 0 sem confirmação. Confira no Google Fotos.");
                    db.updateJob(job.id, values);
                }
                return;
            }
            if (!album.isEmpty() && outcome.albumError.isEmpty()
                    && outcome.albumKey != null) {
                db.saveAlbumKey(album, outcome.albumKey);
            }
            JSONArray results = outcome.summary.optJSONArray("results");
            for (int i = 0; i < batch.size(); i++) {
                HubDb.Job job = batch.get(i);
                JSONObject r = resultFor(results, paths.get(i).getName());
                ContentValues values = new ContentValues();
                if (!outcome.albumError.isEmpty()) {
                    values.put("state", "revisar");
                    values.put("note",
                            "Enviado, mas o álbum falhou: confira no Google Fotos");
                    if (r != null && !r.optString("mediaKey", "").isEmpty()) {
                        values.put("mediakey", r.optString("mediaKey"));
                    }
                } else if (r != null && r.optBoolean("success", false)
                        && !r.optString("mediaKey", "").isEmpty()) {
                    values.put("state", "confirmado");
                    values.put("note", album.isEmpty()
                            ? "salvo no Google Fotos" : "salvo no álbum");
                    values.put("mediakey", r.optString("mediaKey"));
                } else if (r != null && r.optBoolean("skipped", false)
                        && "remote-duplicate".equals(r.optString("skipCode", ""))) {
                    values.put("state", "confirmado");
                    values.put("note", "já estava no Google Fotos");
                    if (!r.optString("mediaKey", "").isEmpty()) {
                        values.put("mediakey", r.optString("mediaKey"));
                    }
                } else {
                    boolean again = job.tries < 4;
                    values.put("state", again ? "fila" : "falha");
                    values.put("note", "Falha no CLI");
                    values.put("due", HubDb.now() + RETRY_BASE_SECONDS * (1L << job.tries));
                }
                db.updateJob(job.id, values);
            }
            clean();
            notifyBatchResult(batch);
        } catch (Exception e) {
            for (HubDb.Job job : batch) {
                HubDb.Job current = db.getJob(job.id);
                if (current == null || !"enviando".equals(current.state)) continue;
                boolean again = job.tries < 4 && e instanceof CliFailure;
                ContentValues values = new ContentValues();
                values.put("state", again ? "fila" : "falha");
                values.put("note", "Falha no CLI " + (e instanceof CliFailure
                        ? String.valueOf(((CliFailure) e).code)
                        : "ou interrupção"));
                values.put("due", HubDb.now() + RETRY_BASE_SECONDS * (1L << job.tries));
                db.updateJob(job.id, values);
            }
        } finally {
            deleteRecursively(stage);
        }
    }

    /** Notifica conclusão total do link ou problema novo (anti-spam). */
    private void notifyBatchResult(List<HubDb.Job> batch) {
        java.util.Set<String> links = new HashSet<>();
        for (HubDb.Job job : batch) links.add(job.link);
        for (String linkId : links) {
            HubDb.Link link = db.getLink(linkId);
            String title = link == null ? "Envio de fotos" : link.title;
            boolean problem = false;
            for (HubDb.Job job : batch) {
                if (!job.link.equals(linkId)) continue;
                HubDb.Job fresh = db.getJob(job.id);
                if (fresh != null && ("falha".equals(fresh.state)
                        || "revisar".equals(fresh.state))) {
                    problem = true;
                }
            }
            if (problem) {
                HubNotifier.linkProblem(context, linkId, title,
                        "um arquivo falhou ou precisa de revisão no app.");
            } else if (db.pendingCount(linkId) == 0) {
                long[] history = db.linkHistory(linkId);
                if (history[0] > 0) {
                    HubNotifier.linkFinished(context, linkId, title,
                            history[0], history[2]);
                }
            }
        }
    }

    private void gatherBatch(List<HubDb.Job> batch, Set<String> seen, String norm) {
        for (HubDb.Job job : db.queuedJobs(100)) {
            if (batch.size() >= BATCH_MAX) return;
            if (seen.contains(job.id)) continue;
            if (!HubDb.albumNorm(albumOf(job)).equals(norm)) continue;
            seen.add(job.id);
            batch.add(job);
            HubDb.Job partner = pairable(job.name) ? pairOf(job, "fila") : null;
            if (partner != null && batch.size() < BATCH_MAX && seen.add(partner.id)) {
                batch.add(partner);
            }
        }
    }

    static final class UploadOutcome {
        JSONObject summary;
        boolean cliError;
        boolean cancelled;
        boolean timedOut;
        int exitCode;
        String albumError = "";
        String albumKey;
    }

    /** Há par Live Photo (foto HEIC/JPG + vídeo MOV/MP4, mesmo nome)? */
    static boolean hasLivePhotoPair(List<String> names) {
        for (String name : names) {
            if (!pairable(name)) continue;
            for (String other : names) {
                if (other == name) continue;
                if (stemOf(other).equals(stemOf(name))
                        && PAIR_VIDEO.contains(extOf(other))
                                != PAIR_VIDEO.contains(extOf(name))) {
                    return true;
                }
            }
        }
        return false;
    }

    private UploadOutcome runUpload(List<File> paths, String albumArg,
                                    boolean hasPair) {
        return runUploadCancellable(paths, albumArg, hasPair, null);
    }

    private UploadOutcome runUpload(List<File> paths, String albumArg,
                                    boolean hasPair, long timeoutSeconds) {
        return runUploadCancellable(paths, albumArg, hasPair, null,
                timeoutSeconds);
    }

    /**
     * Upload em lote pelo gotohp (threads 4, --no-tui, álbum por key ou
     * nome, --pair-live-photos se hasPair). Compartilhado entre a fila do
     * servidor e o backup próprio; cancelFlag mata o processo.
     */
    UploadOutcome runUploadCancellable(List<File> paths, String albumArg,
                                       boolean hasPair,
                                       AtomicBoolean cancelFlag) {
        return runUploadCancellable(paths, albumArg, hasPair, cancelFlag,
                3600);
    }

    UploadOutcome runUploadCancellable(List<File> paths, String albumArg,
                                       boolean hasPair,
                                       AtomicBoolean cancelFlag,
                                       long timeoutSeconds) {
        List<String> args = new ArrayList<>();
        args.add("upload");
        for (File path : paths) args.add(path.getAbsolutePath());
        args.addAll(Arrays.asList("--threads", String.valueOf(UPLOAD_THREADS),
                "--no-tui"));
        if (albumArg != null) {
            args.add("--album");
            args.add(albumArg);
        }
        if (hasPair) args.add("--pair-live-photos");
        ExecResult result = execGotohpCancellable(args, timeoutSeconds,
                cancelFlag);
        UploadOutcome outcome = new UploadOutcome();
        outcome.summary = parseSummary(result.output);
        outcome.exitCode = result.exitCode;
        outcome.cancelled = result.cancelled;
        outcome.timedOut = result.timedOut;
        outcome.cliError = !result.cancelled
                && (result.exitCode != 0 || result.timedOut);
        if (outcome.summary != null) {
            JSONObject albumJson = outcome.summary.optJSONObject("album");
            if (albumJson != null) {
                outcome.albumError = albumJson.optString("error", "");
                JSONArray keys = albumJson.optJSONArray("albumKeys");
                if (keys != null && keys.length() > 0) {
                    outcome.albumKey = keys.optString(0, null);
                }
            }
        }
        return outcome;
    }

    JSONObject resultFor(JSONArray results, String fileName) {
        if (results == null) return null;
        for (int i = 0; i < results.length(); i++) {
            JSONObject r = results.optJSONObject(i);
            if (r == null) continue;
            JSONArray paths = r.optJSONArray("paths");
            if (paths != null) {
                for (int j = 0; j < paths.length(); j++) {
                    if (fileName.equals(new File(paths.optString(j, "")).getName())) return r;
                }
            } else if (fileName.equals(new File(r.optString("path", "")).getName())) {
                return r;
            }
        }
        return null;
    }

    private static void copy(File from, File to) throws Exception {
        try (FileInputStream in = new FileInputStream(from);
             FileOutputStream out = new FileOutputStream(to)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        file.delete();
    }

    private static final class CliFailure extends Exception {
        final int code;

        CliFailure(int code) {
            super("cli " + code);
            this.code = code;
        }
    }
}
