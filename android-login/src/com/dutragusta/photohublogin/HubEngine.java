package com.dutragusta.photohublogin;

import android.content.ContentValues;
import android.content.Context;
import android.system.Os;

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
     * Botão "Limpar recebimentos": apaga registro e arquivo local dos jobs
     * que não estão ativos (recebendo travado, falha, revisar, confirmado e
     * terminais), preservando "fila" e "enviando". Cada job é reservado em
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
            return new ExecResult(-1, false, "");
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
            UploadOutcome outcome = runUpload(paths,
                    album.isEmpty() ? null : storedKey != null ? storedKey : album,
                    hasPair);
            if (!album.isEmpty() && storedKey != null
                    && (outcome.cliError || !outcome.albumError.isEmpty())) {
                // Key pode apontar para álbum apagado no Google: limpa e
                // tenta uma vez pelo nome (cria novo e devolve key nova).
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

    /**
     * Upload em lote pelo gotohp (threads 4, --no-tui, álbum por key ou
     * nome, --pair-live-photos se hasPair). Compartilhado entre a fila do
     * servidor e o backup próprio; cancelFlag mata o processo.
     */
    UploadOutcome runUploadCancellable(List<File> paths, String albumArg,
                                       boolean hasPair,
                                       AtomicBoolean cancelFlag) {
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
        ExecResult result = execGotohpCancellable(args, 3600, cancelFlag);
        UploadOutcome outcome = new UploadOutcome();
        outcome.summary = parseSummary(result.output);
        outcome.exitCode = result.exitCode;
        outcome.cancelled = result.cancelled;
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
