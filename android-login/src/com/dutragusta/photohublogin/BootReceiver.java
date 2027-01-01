package com.dutragusta.photohublogin;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Religa após o boot: portal se estava ligado, backup automático se
 * estava ativo e o controle pelo iPhone se há pareamento (o serviço
 * sobe sem forçar o portal — HubService respeita a preferência).
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                && (HubService.preferenceOn(context)
                        || AutoBackup.enabled(context)
                        || AdminServer.isPaired(context))) {
            HubService.ensureRunning(context);
        }
    }
}
