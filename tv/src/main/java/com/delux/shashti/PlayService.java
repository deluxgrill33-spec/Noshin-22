package com.delux.shashti;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** Keeps the TV sound alive while the screen is off: a notification with the
 *  station name and a stop button, plus wake and Wi-Fi locks. */
public class PlayService extends Service {
    static final String CH = "tv";
    static final String ACTION_STOP = "com.delux.shashti.STOP";
    static final int ID = 7;
    static PlayService instance;
    static Runnable onStopPressed;

    private PowerManager.WakeLock wake;
    private WifiManager.WifiLock wifi;
    private String title = "شاشتي TV";
    private String sub = "شاشتي TV شغّال";

    static void start(Context c, String name) {
        if (instance != null) { instance.update(name); return; }
        Intent i = new Intent(c, PlayService.class).putExtra("name", name);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception ignored) { }
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, PlayService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "تشغيل التلفزيون", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "shashti:play");
        wake.setReferenceCounted(false);
        wake.acquire();
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
            wifi = wm.createWifiLock(Build.VERSION.SDK_INT >= 29 ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY : WifiManager.WIFI_MODE_FULL_HIGH_PERF, "shashti:wifi");
            wifi.setReferenceCounted(false);
            wifi.acquire();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            if (onStopPressed != null) onStopPressed.run();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && intent.getStringExtra("name") != null) title = intent.getStringExtra("name");
        Notification n = build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(ID, n);
        return START_NOT_STICKY;
    }

    static void setSub(String text) { if (instance != null) { instance.sub = text; instance.update(null); } }

    void update(String name) {
        if (name != null) title = name;
        getSystemService(NotificationManager.class).notify(ID, build());
    }

    @SuppressWarnings("deprecation")
    private Notification build() {
        int f = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), f);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, PlayService.class).setAction(ACTION_STOP), f);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_media_play)
         .setContentTitle("📺 " + title)
         .setContentText(sub)
         .setContentIntent(open)
         .setOngoing(true)
         .setShowWhen(false)
         .addAction(android.R.drawable.ic_media_pause, "⏸ إيقاف", stop);
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    @Override
    public void onDestroy() {
        instance = null;
        if (wake != null && wake.isHeld()) wake.release();
        if (wifi != null && wifi.isHeld()) wifi.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) { return null; }
}
