package com.nfccard.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.IBinder;

/**
 * Foreground služba pro čtení NFC karet na uzamčené obrazovce.
 * Udržuje appku naživu a umožňuje detekci NFC tagů i při vypnuté obrazovce.
 */
public class LockScreenReaderService extends Service {

    private static final String CHANNEL_ID = "nfc_lock_screen";
    private static final String PREFS_NAME = "nfclock";
    private static final String KEY_ACTIVE = "lock_screen_active";
    private static final int NOTIFICATION_ID = 1001;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Uložíme stav do preferences
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_ACTIVE, true).apply();

        // Intent pro otevření appky z notifikace
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, openIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        // Notifikace
        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("NFC čtení aktivní")
                .setContentText("Čekám na kartu i při zamčené obrazovce")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setPriority(Notification.PRIORITY_MIN);

        Notification notification = builder.build();
        startForeground(NOTIFICATION_ID, notification);

        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_ACTIVE, false).apply();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "NFC čtení na zamčené",
                    NotificationManager.IMPORTANCE_MIN
            );
            channel.setDescription("Notifikace pro čtení NFC na zamčené obrazovce");
            channel.setShowBadge(false);
            channel.setSound(null, null);

            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    /** Zjistí jestli je režim zamčené obrazovky aktivní */
    public static boolean isActive(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        return prefs.getBoolean(KEY_ACTIVE, false);
    }

    /** Spustí službu */
    public static void start(Context context) {
        Intent intent = new Intent(context, LockScreenReaderService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    /** Zastaví službu */
    public static void stop(Context context) {
        context.stopService(new Intent(context, LockScreenReaderService.class));
    }
}