package com.ahmedbushosny.ana;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/** Builds and posts ANA's notifications. All notification copy lives here. */
final class Notifier {

    static final String CHANNEL_ID = "ana-reminders";
    static final String TITLE = "ANA | أنا";

    // The three messages from the prototype, unchanged.
    static final String MORNING = "صباح الخير. ابدأ بهدوء، وخطوة واحدة كفاية.";
    static final String AFTER_WORK = "انتهى وقت الشغل. خُد نفس، وادي لنفسك حقها في الراحة.";
    static final String NIGHT = "قبل النوم، سامح نفسك على اللي ما اكتملش. بكرة فرصة جديدة.";

    // Added in 1.1.
    static final String FRIDAY_REVIEW = "النهارده الجمعة. خد ٥ دقايق لمراجعة الأسبوع، ولو سطر واحد.";
    static final String NIGHT_EMPTY = "ولو النهارده عدّى من غير خطوة، مفيش لوم. اختار خطوة واحدة صغيرة قبل النوم.";
    static final String HABIT_ZERO = "لسه محددتش خطوة النهارده. خطوة واحدة صغيرة كفاية.";
    static final String HABIT_SOME = "خلّصت %1$d من %2$d. فاضل خطوة أو اتنين لو تقدر.";

    private Notifier() {
    }

    static void ensureChannel(Context c) {
        NotificationManager nm =
                (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "تذكيرات ANA", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("تذكيرات الصباح وبعد الشغل وقبل النوم");
        nm.createNotificationChannel(channel);
    }

    static boolean canPost(Context c) {
        if (Build.VERSION.SDK_INT >= 33) {
            return c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    == PackageManager.PERMISSION_GRANTED;
        }
        NotificationManager nm =
                (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm == null || nm.areNotificationsEnabled();
    }

    /** "granted", "denied" or "default", reported to the page as Notification.permission. */
    static String permissionState(Context c) {
        if (Build.VERSION.SDK_INT >= 33) {
            return canPost(c) ? "granted" : "default";
        }
        return canPost(c) ? "granted" : "denied";
    }

    static void show(Context c, int id, String title, String body, String screen) {
        if (!canPost(c)) {
            return;
        }
        NotificationManager nm =
                (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        if (screen != null) {
            open.putExtra(MainActivity.EXTRA_SCREEN, screen);
        }
        int requestCode = screen == null ? 0 : screen.hashCode();
        PendingIntent pending = PendingIntent.getActivity(c, requestCode, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification n = new Notification.Builder(c, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_ana)
                .setContentTitle(title == null ? TITLE : title)
                .setContentText(body == null ? "" : body)
                .setStyle(new Notification.BigTextStyle().bigText(body == null ? "" : body))
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build();

        nm.notify(id, n);
    }
}
