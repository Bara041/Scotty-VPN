package com.scotty.provpn;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

/** The "Connected" notification with a Disconnect button. */
final class Notif {
    static final String CHANNEL = "vpn_status";
    static final String ACTION_DISCONNECT = "com.scotty.provpn.DISCONNECT";
    private static final int ID = 1;

    private Notif() {}

    static void createChannel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "VPN status", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
    }

    static void show(Context c, String text) {
        try {
            Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent openPi = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Intent dis = new Intent(c, NotifReceiver.class).setAction(ACTION_DISCONNECT);
            PendingIntent disPi = PendingIntent.getBroadcast(c, 1, dis, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notif)
                    .setContentTitle("Scotty Pro VPN")
                    .setContentText(text)
                    .setContentIntent(openPi)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .addAction(0, "Disconnect", disPi);
            NotificationManagerCompat.from(c).notify(ID, b.build());
        } catch (SecurityException ignored) {
            // notification permission not granted: the VPN still works
        }
    }

    static void cancel(Context c) {
        NotificationManagerCompat.from(c).cancel(ID);
    }
}
