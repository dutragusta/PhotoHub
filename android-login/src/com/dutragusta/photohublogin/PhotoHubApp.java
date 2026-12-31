package com.dutragusta.photohublogin;

import android.app.Application;
import android.content.Context;
import android.content.Intent;

import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * Rede de segurança: se algo crashar, mostra a tela de erro com o
 * stack trace (CrashActivity) em vez de "falhas contínuas" sem pista.
 */
public class PhotoHubApp extends Application {

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            StringWriter sw = new StringWriter();
            error.printStackTrace(new PrintWriter(sw));
            String trace = sw.toString();
            if (trace.contains("CrashActivity") && previous != null) {
                previous.uncaughtException(thread, error);
                return;
            }
            try {
                Intent intent = new Intent(this, CrashActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                intent.putExtra(CrashActivity.EXTRA_TRACE, trace);
                startActivity(intent);
            } catch (Throwable ignored) {
                if (previous != null) previous.uncaughtException(thread, error);
            }
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(10);
        });
    }
}
