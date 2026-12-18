package com.tagtracker.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** A single, low-priority notification that reports the latest background check / Drive sync. */
final class Notify {
    private static final String CHANNEL = "sync";
    private static final String CHANNEL_ALERT = "theft";
    private static final String CHANNEL_UPDATE = "updates";
    private static final int ID = 1;
    private static final int ID_UPDATE = 2;

    private Notify() {}

    private static NotificationManager mgr(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
            if (nm.getNotificationChannel(CHANNEL) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "同期状況",
                        NotificationManager.IMPORTANCE_LOW); // low = no sound, minimal battery
                ch.setDescription("Find Hub の確認や Google ドライブへの同期状況を表示します");
                nm.createNotificationChannel(ch);
            }
            if (nm.getNotificationChannel(CHANNEL_ALERT) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL_ALERT, "盗難・移動アラート",
                        NotificationManager.IMPORTANCE_HIGH); // loud: this is the important one
                ch.setDescription("ガードモードの対象のタグが移動すると通知します");
                nm.createNotificationChannel(ch);
            }
            // Retain the existing channel ID and user preferences across the rename.
            NotificationChannel updates = nm.getNotificationChannel(CHANNEL_UPDATE);
            String description = ctx.getString(R.string.app_name) + " の更新があるときに通知します";
            if (updates == null || !description.equals(updates.getDescription())) {
                if (updates == null) {
                    updates = new NotificationChannel(CHANNEL_UPDATE, "アプリの更新",
                            NotificationManager.IMPORTANCE_DEFAULT);
                }
                updates.setDescription(description);
                nm.createNotificationChannel(updates);
            }
        }
        return nm;
    }

    /** Once-a-day "a new version is available" notice. Tapping it opens the app and shows the full
     *  install dialog (with the release notes). */
    static void updateAvailable(Context ctx, String tag) {
        NotificationManager nm = mgr(ctx);
        if (nm == null) return;
        Intent open = new Intent(ctx, MainActivity.class)
                .putExtra(MainActivity.EXTRA_CHECK_UPDATE, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap = PendingIntent.getActivity(ctx, 2, open, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(ctx, CHANNEL_UPDATE)
                : new Notification.Builder(ctx);
        Notification n = b.setContentTitle(ctx.getString(R.string.app_name) + " の更新があります（" + tag + "）")
                .setContentText("タップして変更内容を確認し、ダウンロードできます。")
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build();
        try {
            nm.notify(ID_UPDATE, n);
        } catch (SecurityException ignored) {
        }
    }

    /** Loud alert when a guarded tag moves. Actions: open the map, open Maps, or ring the tag. */
    static void theftAlert(Context ctx, String deviceId, String name, int movedM, double lat, double lon) {
        NotificationManager nm = mgr(ctx);
        if (nm == null) return;
        int rc = Math.abs(name.hashCode());
        PendingIntent open = PendingIntent.getActivity(ctx, rc, new Intent(ctx, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        Intent maps = new Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse("https://www.google.com/maps?q=" + lat + "," + lon));
        PendingIntent mapsPi = PendingIntent.getActivity(ctx, rc + 1, maps, PendingIntent.FLAG_IMMUTABLE);
        Intent ring = new Intent(ctx, RingReceiver.class).putExtra(RingReceiver.EXTRA_DEVICE, deviceId);
        PendingIntent ringPi = PendingIntent.getBroadcast(ctx, rc + 2, ring,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(ctx, CHANNEL_ALERT)
                : new Notification.Builder(ctx).setPriority(Notification.PRIORITY_HIGH);
        Notification n = b.setContentTitle("⚠ " + name + " が移動しています")
                .setContentText("移動距離は " + movedM + " m です。タップして地図を表示します。")
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(R.drawable.ic_launcher, "タグを鳴らす", ringPi).build())
                .addAction(new Notification.Action.Builder(R.drawable.ic_launcher, "Google マップで開く", mapsPi).build())
                .setAutoCancel(true)
                .build();
        try {
            nm.notify(1000 + rc % 1000, n);
        } catch (SecurityException ignored) {
        }
    }

    static void syncStatus(Context ctx, String text, boolean ongoing) {
        NotificationManager nm = mgr(ctx);
        if (nm == null) return;
        PendingIntent tap = PendingIntent.getActivity(ctx, 0, new Intent(ctx, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(ctx, CHANNEL)
                : new Notification.Builder(ctx);
        Notification n = b.setContentTitle(ctx.getString(R.string.app_name) + " が動作中です")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentIntent(tap)
                .setOnlyAlertOnce(true)
                .setOngoing(ongoing)   // ongoing = a persistent "active in background" indicator
                .build();
        try {
            nm.notify(ID, n);
        } catch (SecurityException ignored) {
            // POST_NOTIFICATIONS not granted (Android 13+); silently skip.
        }
    }
}
