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
 * `tunnel --no-autoupdate --url http://127.0.0.1:8787`. Captura a URL
 * https://*.trycloudflare.com da saída do processo. A URL muda a cada
 * vez que o túnel liga (limitação do quick tunnel gratuito).
 */
final class TunnelManager {

    private static final Pattern URL_PATTERN =
            Pattern.compile("https://[a-z0-9-]+\\.trycloudflare\\.com");

    private static Process process;
    private static volatile String publicUrl = "";
    private static volatile String lastError = "";
    private static volatile boolean starting;
    private static volatile boolean intentionalStop;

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

    /** Liga o túnel em segundo plano; a URL aparece em publicUrl(). */
    static synchronized String start(Context context) {
        if (isRunning()) return null;
        File binary = binary(context);
        if (!binary.exists()) {
            return "Este APK não traz o cloudflared embutido "
                    + "(libcloudflared.so ausente). Compile com "
                    + "bash build-cloudflared.sh antes do build-apk.sh.";
        }
        publicUrl = "";
        lastError = "";
        starting = true;
        intentionalStop = false;
        try {
            ProcessBuilder builder = new ProcessBuilder(
                    binary.getAbsolutePath(), "tunnel", "--no-autoupdate",
                    "--url", "http://127.0.0.1:" + PortalServer.PORT);
            builder.environment().put("HOME", context.getFilesDir().getAbsolutePath());
            builder.environment().put("TMPDIR", context.getCacheDir().getAbsolutePath());
            builder.redirectErrorStream(true);
            process = builder.start();
            process.getOutputStream().close();
            Thread reader = new Thread(() -> readOutput(process), "photohub-tunel");
            reader.setDaemon(true);
            reader.start();
            return null;
        } catch (Exception e) {
            starting = false;
            lastError = "Não consegui iniciar o cloudflared: "
                    + e.getClass().getSimpleName() + " " + e.getMessage();
            return lastError;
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
                }
            }
        } catch (Exception ignored) {
        }
        starting = false;
        if (publicUrl.isEmpty() && !intentionalStop) {
            String detail;
            synchronized (tail) {
                detail = tail.toString().trim();
            }
            if (detail.length() > 800) detail = detail.substring(detail.length() - 800);
            lastError = "O túnel não subiu."
                    + (detail.isEmpty() ? "" : "\n" + detail);
        }
        synchronized (TunnelManager.class) {
            if (process == running) process = null;
        }
    }

    static synchronized void stop() {
        intentionalStop = true;
        starting = false;
        publicUrl = "";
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
