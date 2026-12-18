package com.kmcc.karumbil;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

public final class NotifHelper {
    public static final String CH_NOTICE = "kmcc_notices";
    public static final String CH_APPROVE = "kmcc_approvals";

    private NotifHelper() {}

    public static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        AudioAttributes aa = new AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION).build();
        NotificationChannel n = new NotificationChannel(CH_NOTICE, "Notices / അറിയിപ്പുകൾ", NotificationManager.IMPORTANCE_HIGH);
        n.setSound(sound, aa);
        n.enableVibration(true);
        NotificationChannel a = new NotificationChannel(CH_APPROVE, "Approvals / അംഗീകാരം", NotificationManager.IMPORTANCE_HIGH);
        a.setSound(sound, aa);
        a.enableVibration(true);
        nm.createNotificationChannel(n);
        nm.createNotificationChannel(a);
    }

    public static void show(Context c, String channel, int id, String title, String text) {
        Intent i = new Intent(c, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, channel)
                .setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL);
        try {
            NotificationManagerCompat.from(c).notify(id, b.build());
        } catch (SecurityException ignored) {
        }
    }

    public static void schedule(Context c) {
        Constraints cons = new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
        PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(NotifWorker.class, 15, TimeUnit.MINUTES)
                .setConstraints(cons).build();
        WorkManager.getInstance(c).enqueueUniquePeriodicWork("kmcc_notif", ExistingPeriodicWorkPolicy.KEEP, req);
    }
}
