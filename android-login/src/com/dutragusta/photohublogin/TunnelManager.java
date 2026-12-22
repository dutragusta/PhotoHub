package com.dutragusta.photohublogin;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Túnel público via cloudflared embutido (quick tunnel, sem conta):
 * `tunnel --no-autoupdate --url http://127.0.0.1:<porta real do portal>`.
 * Captura a URL https://*.trycloudflare.com da saída do processo. A URL
 * muda a cada vez que o túnel liga (limitação do quick tunnel gratuito).
 * As últimas linhas de saída ficam em outputTail() para diagnóstico na UI;
 * 60s sem URL vira erro visível e o processo é encerrado.
 */
final class TunnelManager {

    private static final Pattern URL_PATTERN =
            Pattern.compile("https://[a-z0-9-]+\\.trycloudflare\\.com");

    private static final long START_TIMEOUT_MS = 60000;

    private static Process process;
    private static volatile String publicUrl = "";
    private static volatile String lastError = "";
    private static volatile String outputTail = "";
    private static volatile boolean starting;
    private static volatile boolean intentionalStop;
    /** Túnel estava no ar (com URL) e o processo morreu sem ser desligado. */
    private static volatile boolean dropped;
    private static volatile long startedAtMs;

    private TunnelManager() {
    }

    static File binary(Context context) {
        return new File(context.getApplicationInfo().nativeLibraryDir,
                "libcloudflared.so");
    }

    static synchronized boolean isRunning() {
        return process != null && process.isAlive();
    }

    static String publicUrl() {
        return isRunning() ? publicUrl : "";
    }

    static String lastError() {
        return lastError;
    }

    static boolean isStarting() {
        return starting;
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
        if (isRunning()) return null;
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
        intentionalStop = false;
        dropped = false;
        startedAtMs = System.currentTimeMillis();
        try {
            ProcessBuilder builder = new ProcessBuilder(
                    binary.getAbsolutePath(), "tunnel", "--no-autoupdate",
                    "--url", "http://127.0.0.1:" + PortalServer.port());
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
            if (process != running || !starting || !publicUrl.isEmpty()
                    || intentionalStop) {
                return;
            }
            starting = false;
            String detail = outputTail.trim();
            if (detail.length() > 800) {
                detail = detail.substring(detail.length() - 800);
            }
            lastError = "O túnel não subiu em 60s (sem URL do "
                    + "trycloudflare.com). Última saída do cloudflared:"
                    + (detail.isEmpty() ? " (nenhuma)" : "\n" + detail);
            process = null;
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
                Matcher matcher = URL_PATTERN.matcher(line);
                if (matcher.find()) {
                    publicUrl = matcher.group();
                    starting = false;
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
        boolean wasUp = !publicUrl.isEmpty();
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
            if (!superseded) publicUrl = "";
        }
    }

    static synchronized void stop() {
        intentionalStop = true;
        starting = false;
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
