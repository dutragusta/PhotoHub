package com.dutragusta.photohublogin;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * Serviço em primeiro plano do PhotoHub standalone: mantém portal (8787),
 * fila de upload e WakeLock parcial enquanto ligado, com notificação fixa.
 * A preferência "servidor ligado" permite ao BootReceiver religar após
 * reiniciar o aparelho.
 */
public class HubService extends Service {

    static final String PREFS = "photohub";
    static final String PREF_SERVER_ON = "servidor_ligado";
    static final String ACTION_STOP = "com.dutragusta.photohublogin.PARAR";
    private static final String CHANNEL = "photohub-servidor";
    private static final int NOTIFICATION_ID = 1;

    private PortalServer portal;
    private PowerManager.WakeLock wakeLock;

    private static volatile boolean running;
    private static volatile String portalError = "";

    /** Serviço vivo de verdade (não é a preferência salva). */
    static boolean isRunning() {
        return running;
    }

    static String portalError() {
        return portalError;
    }

    static boolean preferenceOn(Context context) {
        return context.getSharedPreferences(PREFS, MODE_PRIVATE)
                .getBoolean(PREF_SERVER_ON, false);
    }

    static void setPreferenceOn(Context context, boolean on) {
        SharedPreferences.Editor editor =
                context.getSharedPreferences(PREFS, MODE_PRIVATE).edit();
        editor.putBoolean(PREF_SERVER_ON, on);
        editor.apply();
    }

    static void start(Context context) {
        setPreferenceOn(context, true);
        Intent intent = new Intent(context, HubService.class);
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
        else context.startService(intent);
    }

    static void stop(Context context) {
        setPreferenceOn(context, false);
        TunnelManager.stop();
        context.stopService(new Intent(context, HubService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        running = true;
        portalError = "";
        // Sobe portal e fila ANTES da notificação, para o texto dela já
        // refletir a porta real (ou o erro de bind).
        HubEngine.get(this).start();
        if (AutoBackup.enabled(this)) AutoBackup.startScheduler(this);
        portal = new PortalServer(this);
        try {
            portal.start();
        } catch (Exception e) {
            portalError = PortalServer.bindError();
            if (portalError.isEmpty()) {
                portalError = "Portal não abriu: "
                        + e.getClass().getSimpleName() + " " + e.getMessage();
            }
        }
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 34) {
            // specialUse: sem o limite de horas do tipo dataSync, o servidor
            // pessoal pode ficar ligado continuamente.
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, 0);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,
                "photohub:servidor");
        wakeLock.setReferenceCounted(false);
        wakeLock.acquire();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stop(this);
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (portal != null) portal.stop();
        AutoBackup.stopScheduler();
        HubEngine.get(this).stop();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                    "Servidor PhotoHub", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Portal de envio e fila do PhotoHub standalone");
            manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openIntent = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, HubService.class).setAction(ACTION_STOP);
        PendingIntent stopIntent = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        return builder
                .setContentTitle("PhotoHub rodando")
                .setContentText(PortalServer.isPortalRunning()
                        ? "Portal na porta " + PortalServer.port()
                                + " · fila de envio ativa"
                        : "⚠️ Portal não abriu — abra o app para ver o erro")
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentIntent(openIntent)
                .setOngoing(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel,
                        "Desligar", stopIntent)
                .build();
    }
}
