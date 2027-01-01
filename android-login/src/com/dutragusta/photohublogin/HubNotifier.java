package com.dutragusta.photohublogin;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.HashMap;
import java.util.Map;

/**
 * Notificações do PhotoHub (só app Android; modo Termux não notifica).
 * Anti-spam: "começou a enviar" no máximo 1x por link+aparelho a cada
 * 10 min; conclusão/falha agrupadas por link com janela de 2 min e ID
 * estável (atualiza a mesma notificação em vez de empilhar).
 * Sem permissão POST_NOTIFICATIONS: silêncio, sem erro.
 */
final class HubNotifier {

    private static final String CHANNEL = "photohub-envios";
    private static final long START_WINDOW_MS = 10 * 60 * 1000L;
    private static final long RESULT_WINDOW_MS = 2 * 60 * 1000L;
    private static final Map<String, Long> lastSent = new HashMap<>();

    private HubNotifier() {
    }

    private static boolean allowed(Context context, String key, long windowMs) {
        long now = System.currentTimeMillis();
        synchronized (lastSent) {
            Long last = lastSent.get(key);
            if (last != null && now - last < windowMs) return false;
            lastSent.put(key, now);
            return true;
        }
    }

    static void uploadStarted(Context context, String linkId, String linkTitle,
                              String deviceName) {
        if (!allowed(context, "start:" + linkId + ":" + deviceName,
                START_WINDOW_MS)) return;
        notify(context, 1000 + Math.abs(linkId.hashCode() % 500),
                "PhotoHub: envio começou",
                (deviceName == null || deviceName.isEmpty()
                        ? "Alguém" : deviceName)
                        + " começou a enviar para \"" + linkTitle + "\".");
    }

    static void linkFinished(Context context, String linkId, String linkTitle,
                             long confirmedFiles, long savedBytes) {
        if (!allowed(context, "done:" + linkId, RESULT_WINDOW_MS)) return;
        notify(context, 2000 + Math.abs(linkId.hashCode() % 500),
                "PhotoHub: tudo salvo ✅",
                "\"" + linkTitle + "\": " + confirmedFiles
                        + " arquivo(s) confirmado(s) no Google Fotos.");
    }

    static void linkProblem(Context context, String linkId, String linkTitle,
                            String detail) {
        if (!allowed(context, "problem:" + linkId, RESULT_WINDOW_MS)) return;
        notify(context, 3000 + Math.abs(linkId.hashCode() % 500),
                "PhotoHub: precisa de atenção ⚠️",
                "\"" + linkTitle + "\": " + detail);
    }

    private static void notify(Context context, int id, String title,
                               String text) {
        try {
            Context app = context.getApplicationContext();
            if (Build.VERSION.SDK_INT >= 33 && app.checkSelfPermission(
                    android.Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            NotificationManager manager = (NotificationManager)
                    app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL, "Envios do PhotoHub",
                        NotificationManager.IMPORTANCE_DEFAULT);
                channel.setDescription(
                        "Início, conclusão e problemas dos envios recebidos");
                manager.createNotificationChannel(channel);
            }
            Intent open = new Intent(app, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pending = PendingIntent.getActivity(app, id, open,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(app, CHANNEL)
                    : new Notification.Builder(app);
            Notification notification = builder
                    .setSmallIcon(android.R.drawable.stat_sys_upload_done)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setContentIntent(pending)
                    .setAutoCancel(true)
                    .build();
            manager.notify(id, notification);
        } catch (Exception ignored) {
            // Notificação é acessório: nunca pode derrubar envio/fila.
        }
    }
}
