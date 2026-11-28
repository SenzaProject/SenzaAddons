package com.senza.addons;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class SenzaBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(final Context c, Intent i) {
        final Context app = c.getApplicationContext();
        if (SenzaCore.sp(app).getBoolean("sleep", false)) {
            try { app.startService(new Intent(app, SenzaService.class)); } catch (Throwable ignored) {}
        }
        SenzaCore.async(new Runnable() { @Override public void run() { SenzaCore.applyAll(app); } });
    }
}
