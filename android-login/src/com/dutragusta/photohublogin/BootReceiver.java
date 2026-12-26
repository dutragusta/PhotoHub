package com.dutragusta.photohublogin;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Religa o servidor após o boot, se ele (ou o backup automático) estava ligado. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                && (HubService.preferenceOn(context)
                        || AutoBackup.enabled(context))) {
            HubService.start(context);
        }
    }
}
