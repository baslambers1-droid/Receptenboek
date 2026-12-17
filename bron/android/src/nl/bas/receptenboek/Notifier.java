package nl.bas.receptenboek;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;

/**
 * Notifications: an ongoing one while recipes are being read, and one per shared recipe.
 * Each share has one fixed notification id, so a retry replaces its earlier message instead of
 * stacking a new one on top.
 */
class Notifier {
    static final String CH_BUSY = "busy";
    static final String CH_DONE = "done";
    static final String GROUP = "recipes";
    static final int ID_BUSY = 1;
    static final int ACCENT = 0xFFF2A541;

    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel busy = new NotificationChannel(CH_BUSY, "Bezig met recepten", NotificationManager.IMPORTANCE_LOW);
        busy.setShowBadge(false);
        nm.createNotificationChannel(busy);
        nm.createNotificationChannel(new NotificationChannel(CH_DONE, "Recept toegevoegd", NotificationManager.IMPORTANCE_DEFAULT));
    }

    static PendingIntent open(Context c, String extraKey, String extraValue, int req) {
        Intent i = new Intent(c, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (extraKey != null) i.putExtra(extraKey, extraValue);
        return PendingIntent.getActivity(c, req, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static Notification busy(Context c, String text) {
        channels(c);
        return new Notification.Builder(c, CH_BUSY)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(ACCENT)
                .setContentTitle("Recept toevoegen")
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(0, 0, true)
                .setContentIntent(open(c, null, null, 0))
                .build();
    }

    static void updateBusy(Context c, String text) {
        c.getSystemService(NotificationManager.class).notify(ID_BUSY, busy(c, text));
    }

    static void cancel(Context c, int id) {
        try { c.getSystemService(NotificationManager.class).cancel(id); } catch (Throwable ignored) {}
    }

    static void done(Context c, int id, String recipeId, String title) {
        channels(c);
        c.getSystemService(NotificationManager.class).notify(id, new Notification.Builder(c, CH_DONE)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(ACCENT)
                .setContentTitle("Recept toegevoegd")
                .setContentText(title)
                .setAutoCancel(true)
                .setGroup(GROUP)
                .setContentIntent(open(c, "openRecipe", recipeId, id))
                .build());
    }

    static void failed(Context c, int id, String jobId, String source, String error) {
        channels(c);
        Notification.Action retry = new Notification.Action.Builder(
                Icon.createWithResource(c, R.drawable.ic_stat), "Opnieuw proberen", open(c, "retryJob", jobId, id + 1)).build();
        c.getSystemService(NotificationManager.class).notify(id, new Notification.Builder(c, CH_DONE)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(ACCENT)
                .setContentTitle("Niet gelukt: recept van " + source)
                .setContentText(error)
                .setStyle(new Notification.BigTextStyle().bigText(error))
                .setAutoCancel(true)
                .setGroup(GROUP)
                .addAction(retry)
                .setContentIntent(open(c, "showJobs", "1", id + 2))
                .build());
    }
}
