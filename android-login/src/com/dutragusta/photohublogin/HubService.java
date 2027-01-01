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
 * Serviço em primeiro plano do PhotoHub standalone: mantém a API admin
 * (8798, controle pelo iPhone), a fila de upload, o WakeLock parcial e —
 * quando a preferência "servidor ligado" está ativa — o portal de
 * convidados (8787). Desligar o portal NÃO derruba o serviço nem o
 * admin: é pelo admin que o iPhone religa portal e túnel. O botão
 * "Desligar" da notificação encerra tudo (portal, túnel, admin e
 * serviço); o admin volta ao abrir o app ou religar o servidor.
 * A preferência permite ao BootReceiver religar após reiniciar.
 */
public class HubService extends Service {

    static final String PREFS = "photohub";
    static final String PREF_SERVER_ON = "servidor_ligado";
    static final String ACTION_STOP = "com.dutragusta.photohublogin.PARAR";
    static final String ACTION_PORTAL_ON =
            "com.dutragusta.photohublogin.PORTAL_LIGAR";
    static final String ACTION_PORTAL_OFF =
            "com.dutragusta.photohublogin.PORTAL_DESLIGAR";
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

    private static void send(Context context, String action) {
        Intent intent = new Intent(context, HubService.class);
        if (action != null) intent.setAction(action);
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
        else context.startService(intent);
    }

    /** Sobe o serviço (admin + fila) sem mudar a preferência do portal. */
    static void ensureRunning(Context context) {
        send(context, null);
    }

    /** Liga/desliga só o portal; admin e serviço continuam de pé. */
    static void setPortal(Context context, boolean on) {
        setPreferenceOn(context, on);
        if (!on) TunnelManager.stop();
        send(context, on ? ACTION_PORTAL_ON : ACTION_PORTAL_OFF);
    }

    /** Compatível com os chamadores antigos: ligar = portal ligado. */
    static void start(Context context) {
        setPortal(context, true);
    }

    /** Desligar o servidor = portal desligado (admin continua). */
    static void stop(Context context) {
        setPortal(context, false);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        running = true;
        portalError = "";
        // Admin e fila sobem antes da notificação, para o texto dela já
        // refletir o estado real. O portal só sobe se a preferência
        // estiver ligada.
        AdminServer.ensureStarted(this);
        HubEngine.get(this).start();
        if (AutoBackup.enabled(this)) AutoBackup.startScheduler(this);
        if (preferenceOn(this)) startPortal();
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
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            // Desligar tudo pela notificação: portal, túnel, admin, serviço.
            setPreferenceOn(this, false);
            TunnelManager.stop();
            stopPortal();
            AdminServer.stop();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_PORTAL_ON.equals(action)) {
            startPortal();
        } else if (ACTION_PORTAL_OFF.equals(action)) {
            TunnelManager.stop();
            stopPortal();
        }
        refreshNotification();
        return START_STICKY;
    }

    private synchronized void startPortal() {
        if (portal != null && portal.isRunning()) return;
        portalError = "";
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
    }

    private synchronized void stopPortal() {
        if (portal != null) portal.stop();
        portal = null;
        portalError = "";
    }

    private void refreshNotification() {
        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildNotification());
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        stopPortal();
        AdminServer.stop();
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
        String text;
        if (PortalServer.isPortalRunning()) {
            text = "Portal na porta " + PortalServer.port()
                    + " · fila de envio ativa";
        } else if (!portalError.isEmpty()) {
            text = "⚠️ Portal não abriu — abra o app para ver o erro";
        } else {
            text = "Portal desligado · controle pelo iPhone ativo";
        }
        return builder
                .setContentTitle("PhotoHub rodando")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentIntent(openIntent)
                .setOngoing(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel,
                        "Desligar", stopIntent)
                .build();
    }
}
