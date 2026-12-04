package com.wirdi.daily;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

/** خدمة أمامية تُبقي خادم المزامنة المحلي حيًّا وتحدّث حالة الاتصال. */
public class SyncService extends Service {

    private static final String TAG = "WirdiSync";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int lastClients = -1;
    private WifiManager.WifiLock wifiLock;
    private PowerManager.WakeLock wakeLock;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!Store.isSyncEnabled(SyncService.this) || Store.desktopName(SyncService.this).isEmpty()) {
                stopSelf();
                return;
            }
            Notifier.refreshSync(SyncService.this);
            int clients = SyncServer.connectedCount();
            if (clients != lastClients) {
                Log.i(TAG, "clients=" + clients);
                lastClients = clients;
                notifyUi();
            }
            handler.postDelayed(this, 4000);
        }
    };

    private void notifyUi() {
        try {
            sendBroadcast(new Intent(SyncServer.ACTION_STATE_CHANGED)
                    .setPackage(getPackageName()));
        } catch (Exception ignored) {}
    }

    public static void start(Context c) {
        Intent i = new Intent(c, SyncService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Exception ignored) {}
    }

    public static void stop(Context c) {
        try { c.stopService(new Intent(c, SyncService.class)); } catch (Exception ignored) {}
    }

    private void acquireLocks() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            if (wm != null && wifiLock == null) {
                wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "wirdi:sync");
                wifiLock.setReferenceCounted(false);
                wifiLock.acquire();
                Log.i(TAG, "wifi lock acquired");
            }
        } catch (Exception e) {
            Log.w(TAG, "wifi lock: " + e);
        }
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null && wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wirdi:sync");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire();
                Log.i(TAG, "wake lock acquired");
            }
        } catch (Exception e) {
            Log.w(TAG, "wake lock: " + e);
        }
    }

    private void releaseLocks() {
        try {
            if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        } catch (Exception ignored) {}
        wifiLock = null;
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Exception ignored) {}
        wakeLock = null;
    }

    @Override public void onCreate() {
        super.onCreate();
        Notifier.createChannels(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (!Store.isSyncEnabled(this) || Store.desktopName(this).isEmpty()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        Log.i(TAG, "service onStartCommand");
        acquireLocks();
        SyncServer.start(this);
        Notification n = Notifier.buildSync(this);
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(Notifier.ID_SYNC, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(Notifier.ID_SYNC, n);
            }
        } catch (Exception e) {
            try { startForeground(Notifier.ID_SYNC, n); } catch (Exception ignored) {}
        }
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 4000);
        notifyUi();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        Log.i(TAG, "service onDestroy");
        handler.removeCallbacks(tick);
        SyncServer.stop();
        releaseLocks();
        try {
            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
            else stopForeground(true);
        } catch (Exception ignored) {}
        notifyUi();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
