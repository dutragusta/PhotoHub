package com.dutragusta.photohublogin;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Túnel público via cloudflared embutido (quick tunnel, sem conta):
 * `tunnel --no-autoupdate --url http://127.0.0.1:<porta real do portal>`.
 * Captura a URL https://*.trycloudflare.com da saída do processo. A URL
 * muda a cada vez que o túnel liga (limitação do quick tunnel gratuito).
 * As últimas linhas de saída ficam em outputTail() para diagnóstico na UI;
 * 60s sem URL vira erro visível e o processo é encerrado.
 */
final class TunnelManager {

    private static final long START_TIMEOUT_MS = 60000;

    private static Process process;
    private static volatile String publicUrl = "";
    private static volatile String lastError = "";
    private static volatile String outputTail = "";
    private static volatile boolean starting;
    /** Conexão registrada com a borda (URL impressa não basta: pode
     *  nunca resolver no DNS se o registro falhar). */
    private static volatile boolean registered;
    private static volatile boolean intentionalStop;
    /** Watchdog já agendou o retry deste processo (leitor não reagenda). */
    private static volatile boolean timeoutRetryScheduled;
    /** Túnel estava no ar (com URL) e o processo morreu sem ser desligado. */
    private static volatile boolean dropped;
    private static volatile long startedAtMs;
    // Auto-reconexão: túnel desejado ligado religa sozinho com backoff
    // 5s/15s/30s/60s (teto), até 10 tentativas; desligar manual cancela.
    private static final long[] BACKOFF_MS = {5000, 15000, 30000, 60000};
    private static final int MAX_RETRIES = 10;
    private static volatile boolean desired;
    private static volatile int retryAttempt;
    private static volatile long nextRetryAtMs;
    private static volatile String reconnectNote = "";
    private static Context appContext;
    private static Thread retryThread;

    private TunnelManager() {
    }

    static File binary(Context context) {
        return new File(context.getApplicationInfo().nativeLibraryDir,
                "libcloudflared.so");
    }

    static synchronized boolean isRunning() {
        return process != null && process.isAlive();
    }

    /** URL pública só quando a conexão está registrada de verdade. */
    static String publicUrl() {
        return isRunning() && registered ? publicUrl : "";
    }

    /** Processo vivo E conexão registrada com a borda. */
    static boolean isReady() {
        return isRunning() && registered;
    }

    static String lastError() {
        return lastError;
    }

    static boolean isStarting() {
        return starting;
    }

    /** Esperando para religar sozinho após queda/falha. */
    static boolean isReconnecting() {
        return desired && !isRunning() && !starting && retryAttempt > 0
                && retryAttempt <= MAX_RETRIES;
    }

    static int retryAttempt() {
        return retryAttempt;
    }

    static long reconnectInSeconds() {
        long left = nextRetryAtMs - System.currentTimeMillis();
        return left > 0 ? (left + 999) / 1000 : 0;
    }

    /** Último evento de reconexão (queda, religado com URL nova...). */
    static String reconnectNote() {
        return reconnectNote;
    }

    /** Caiu depois de estar ligado (diferente de nem ter subido). */
    static boolean hasDropped() {
        return dropped;
    }

    /** Últimas linhas da saída do cloudflared (diagnóstico na UI). */
    static String outputTail() {
        return outputTail;
    }

    static long startingSeconds() {
        return starting ? (System.currentTimeMillis() - startedAtMs) / 1000 : 0;
    }

    /** Liga o túnel em segundo plano; a URL aparece em publicUrl(). */
    static synchronized String start(Context context) {
        desired = true;
        appContext = context.getApplicationContext();
        retryAttempt = 0;
        reconnectNote = "";
        String error = startInternal(context);
        if (error != null && !isRunning() && !starting) {
            scheduleRetryLocked();
        }
        return error;
    }

    private static synchronized String startInternal(Context context) {
        if (isRunning() || starting) return null;
        if (!PortalServer.isPortalRunning()) {
            return "O portal ainda não está aberto"
                    + (PortalServer.bindError().isEmpty() ? "."
                            : ": " + PortalServer.bindError())
                    + " Ligue o servidor, espere o portal abrir e só então "
                    + "ligue o túnel.";
        }
        File binary = binary(context);
        if (!binary.exists()) {
            return "Este APK não traz o cloudflared embutido "
                    + "(libcloudflared.so ausente). Compile com "
                    + "bash build-cloudflared.sh antes do build-apk.sh.";
        }
        publicUrl = "";
        lastError = "";
        outputTail = "";
        starting = true;
        registered = false;
        intentionalStop = false;
        timeoutRetryScheduled = false;
        dropped = false;
        startedAtMs = System.currentTimeMillis();
        try {
            // Retry vai de http2: se o QUIC (UDP) estiver quebrado na
            // rede, TCP/TLS costuma passar.
            ProcessBuilder builder = new ProcessBuilder(TunnelLog.command(
                    binary.getAbsolutePath(), PortalServer.port(),
                    retryAttempt > 0));
            builder.environment().put("HOME", context.getFilesDir().getAbsolutePath());
            builder.environment().put("TMPDIR", context.getCacheDir().getAbsolutePath());
            builder.redirectErrorStream(true);
            process = builder.start();
            process.getOutputStream().close();
            Thread reader = new Thread(() -> readOutput(process), "photohub-tunel");
            reader.setDaemon(true);
            reader.start();
            Thread watchdog = new Thread(() -> watchTimeout(process),
                    "photohub-tunel-timeout");
            watchdog.setDaemon(true);
            watchdog.start();
            return null;
        } catch (Exception e) {
            starting = false;
            lastError = "Não consegui iniciar o cloudflared: "
                    + e.getClass().getSimpleName() + " " + e.getMessage();
            return lastError;
        }
    }

    /** 60s sem URL: erro visível com a saída e processo encerrado. */
    private static void watchTimeout(Process running) {
        try {
            Thread.sleep(START_TIMEOUT_MS);
        } catch (InterruptedException ignored) {
            return;
        }
        synchronized (TunnelManager.class) {
            if (process != running || !starting || registered
                    || intentionalStop) {
                return;
            }
            starting = false;
            String detail = outputTail.trim();
            if (detail.length() > 800) {
                detail = detail.substring(detail.length() - 800);
            }
            lastError = "O túnel não subiu em 60s (sem conexão "
                    + "registrada com a Cloudflare; a URL impressa pode "
                    + "não resolver). Última saída do cloudflared:"
                    + (detail.isEmpty() ? " (nenhuma)" : "\n" + detail);
            process = null;
            timeoutRetryScheduled = true;
            scheduleRetryLocked();
        }
        running.destroy();
        try {
            if (!running.waitFor(3, TimeUnit.SECONDS)) running.destroyForcibly();
        } catch (Exception ignored) {
        }
    }

    private static void readOutput(Process running) {
        StringBuilder tail = new StringBuilder();
        try (BufferedReader lines = new BufferedReader(new InputStreamReader(
                running.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = lines.readLine()) != null) {
                String url = TunnelLog.urlInLine(line);
                if (url != null) {
                    // Só guarda: pronto de verdade é no registro da
                    // conexão (a URL pode nem resolver no DNS antes).
                    publicUrl = url;
                }
                if (TunnelLog.isRegisteredLine(line) && !registered) {
                    boolean wasRetry = retryAttempt > 0;
                    registered = true;
                    starting = false;
                    retryAttempt = 0;
                    nextRetryAtMs = 0;
                    if (wasRetry) {
                        reconnectNote = "Túnel religado automaticamente. "
                                + "URL nova: " + publicUrl
                                + " (links antigos com a URL anterior "
                                + "param de abrir; copie/compartilhe de novo).";
                    }
                }
                synchronized (tail) {
                    tail.append(line).append("\n");
                    if (tail.length() > 4000) {
                        tail.delete(0, tail.length() - 4000);
                    }
                    outputTail = tail.toString();
                }
            }
        } catch (Exception ignored) {
        }
        boolean wasUp = registered;
        synchronized (TunnelManager.class) {
            // Se outro túnel já foi iniciado, este leitor antigo não pode
            // sobrescrever o estado dele.
            boolean superseded = process != null && process != running;
            if (!superseded) starting = false;
            if (process == running) process = null;
            if (!superseded && !intentionalStop
                    && (wasUp || lastError.isEmpty())) {
                String detail;
                synchronized (tail) {
                    detail = tail.toString().trim();
                }
                if (detail.length() > 800) {
                    detail = detail.substring(detail.length() - 800);
                }
                if (wasUp) {
                    dropped = true;
                    lastError = "O túnel público caiu (o cloudflared "
                            + "encerrou). Os links públicos pararam de "
                            + "abrir; religue o túnel para gerar uma URL "
                            + "nova."
                            + (detail.isEmpty() ? "" : "\n" + detail);
                } else {
                    lastError = "O túnel não subiu."
                            + (detail.isEmpty() ? "" : "\n" + detail);
                }
            }
            if (!superseded) {
                publicUrl = "";
                registered = false;
            }
            if (!superseded && !intentionalStop && desired
                    && !timeoutRetryScheduled
                    && (wasUp || !lastError.isEmpty())) {
                scheduleRetryLocked();
            }
        }
    }

    /** Agenda religamento com backoff; chamador segura o lock da classe. */
    private static void scheduleRetryLocked() {
        if (!desired || intentionalStop || appContext == null) return;
        if (retryAttempt >= MAX_RETRIES) {
            reconnectNote = "";
            lastError = "O túnel caiu e não religou após " + MAX_RETRIES
                    + " tentativas automáticas. Confira a internet do "
                    + "aparelho e religue o túnel manualmente.\n"
                    + lastError;
            desired = false;
            return;
        }
        retryAttempt++;
        long delay = BACKOFF_MS[Math.min(retryAttempt - 1,
                BACKOFF_MS.length - 1)];
        nextRetryAtMs = System.currentTimeMillis() + delay;
        reconnectNote = "Túnel caiu. Religando sozinho em "
                + (delay / 1000) + "s (tentativa " + retryAttempt
                + " de " + MAX_RETRIES + ")…";
        if (retryThread != null) retryThread.interrupt();
        final int attempt = retryAttempt;
        retryThread = new Thread(() -> {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                return;
            }
            synchronized (TunnelManager.class) {
                if (!desired || intentionalStop || isRunning() || starting
                        || retryAttempt != attempt) {
                    return;
                }
                nextRetryAtMs = 0;
                String error = startInternal(appContext);
                if (error != null && !isRunning() && !starting) {
                    lastError = error;
                    scheduleRetryLocked();
                }
            }
        }, "photohub-tunel-retry");
        retryThread.setDaemon(true);
        retryThread.start();
    }

    static synchronized void stop() {
        desired = false;
        retryAttempt = 0;
        nextRetryAtMs = 0;
        reconnectNote = "";
        if (retryThread != null) retryThread.interrupt();
        intentionalStop = true;
        starting = false;
        registered = false;
        publicUrl = "";
        lastError = "";
        dropped = false;
        if (process != null) {
            process.destroy();
            try {
                if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroyForcibly();
            } catch (Exception ignored) {
            }
            process = null;
        }
    }
}
