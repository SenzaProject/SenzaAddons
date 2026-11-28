package com.senza.addons;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** Mode Tidur: saat layar mati, hentikan semua app latar belakang kecuali whitelist. */
public class SenzaService extends Service {
    private final Handler h = new Handler(Looper.getMainLooper());
    private BroadcastReceiver rcv;
    private final Runnable killTask = new Runnable() {
        @Override public void run() {
            SenzaCore.async(new Runnable() {
                @Override public void run() { SenzaCore.killBackground(getApplicationContext()); }
            });
        }
    };

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (rcv == null) {
            rcv = new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent in) {
                    if (!SenzaCore.sp(c).getBoolean("sleep", false)) return;
                    if (Intent.ACTION_SCREEN_OFF.equals(in.getAction())) h.postDelayed(killTask, 3000);
                    else if (Intent.ACTION_SCREEN_ON.equals(in.getAction())) h.removeCallbacks(killTask);
                }
            };
            IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            f.addAction(Intent.ACTION_SCREEN_ON);
            registerReceiver(rcv, f);
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        if (rcv != null) { try { unregisterReceiver(rcv); } catch (Throwable ignored) {} rcv = null; }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
