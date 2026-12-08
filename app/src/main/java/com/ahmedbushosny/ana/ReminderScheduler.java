package com.ahmedbushosny.ana;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Owns the daily reminders: stores the times the page sends over the bridge,
 * arms one alarm per reminder, and puts the next one back after each fire.
 * State lives in SharedPreferences so it survives the app being killed.
 */
final class ReminderScheduler {

    static final String ACTION_ALARM = "com.ahmedbushosny.ana.ALARM";
    static final String EXTRA_KIND = "kind";

    static final String KIND_MORNING = "morning";
    static final String KIND_AFTER_WORK = "afterWork";
    static final String KIND_NIGHT = "night";
    static final String KIND_HABIT = "habit";

    private static final String PREFS = "ana";
    private static final String KEY_MORNING = "time_morning";
    private static final String KEY_AFTER_WORK = "time_after_work";
    private static final String KEY_NIGHT = "time_night";
    private static final String KEY_HABIT = "time_habit";
    private static final String KEY_PROGRESS_DATE = "progress_date";
    private static final String KEY_PROGRESS_DONE = "progress_done";
    private static final String KEY_PROGRESS_TOTAL = "progress_total";

    private ReminderScheduler() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Accepts {"morning":"08:00","afterWork":"18:00","night":"22:00","habit":""} */
    static void saveRemindersJson(Context c, String json) {
        try {
            JSONObject o = new JSONObject(json == null ? "{}" : json);
            prefs(c).edit()
                    .putString(KEY_MORNING, clean(o.optString("morning", "")))
                    .putString(KEY_AFTER_WORK, clean(o.optString("afterWork", "")))
                    .putString(KEY_NIGHT, clean(o.optString("night", "")))
                    .putString(KEY_HABIT, clean(o.optString("habit", "")))
                    .apply();
        } catch (Exception ignored) {
        }
    }

    private static String clean(String hm) {
        if (hm == null) {
            return "";
        }
        hm = hm.trim();
        return hm.matches("([01]\\d|2[0-3]):[0-5]\\d") ? hm : "";
    }

    static String timeFor(Context c, String kind) {
        SharedPreferences p = prefs(c);
        if (KIND_MORNING.equals(kind)) {
            return p.getString(KEY_MORNING, "");
        }
        if (KIND_AFTER_WORK.equals(kind)) {
            return p.getString(KEY_AFTER_WORK, "");
        }
        if (KIND_NIGHT.equals(kind)) {
            return p.getString(KEY_NIGHT, "");
        }
        if (KIND_HABIT.equals(kind)) {
            return p.getString(KEY_HABIT, "");
        }
        return "";
    }

    static boolean hasAny(Context c) {
        return !timeFor(c, KIND_MORNING).isEmpty()
                || !timeFor(c, KIND_AFTER_WORK).isEmpty()
                || !timeFor(c, KIND_NIGHT).isEmpty()
                || !timeFor(c, KIND_HABIT).isEmpty();
    }

    static void saveProgress(Context c, String date, int done, int total) {
        prefs(c).edit()
                .putString(KEY_PROGRESS_DATE, date == null ? "" : date)
                .putInt(KEY_PROGRESS_DONE, Math.max(0, done))
                .putInt(KEY_PROGRESS_TOTAL, total > 0 ? total : 7)
                .apply();
    }

    /** Habits ticked today, as last reported by the page. 0 if the app was not used today. */
    static int doneToday(Context c) {
        SharedPreferences p = prefs(c);
        if (!todayKey().equals(p.getString(KEY_PROGRESS_DATE, ""))) {
            return 0;
        }
        return p.getInt(KEY_PROGRESS_DONE, 0);
    }

    static int totalHabits(Context c) {
        int t = prefs(c).getInt(KEY_PROGRESS_TOTAL, 7);
        return t > 0 ? t : 7;
    }

    static String todayKey() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    static void syncAll(Context c) {
        schedule(c, KIND_MORNING);
        schedule(c, KIND_AFTER_WORK);
        schedule(c, KIND_NIGHT);
        schedule(c, KIND_HABIT);
    }

    private static int requestCode(String kind) {
        if (KIND_MORNING.equals(kind)) {
            return 1;
        }
        if (KIND_AFTER_WORK.equals(kind)) {
            return 2;
        }
        if (KIND_NIGHT.equals(kind)) {
            return 3;
        }
        return 4;
    }

    private static PendingIntent alarmIntent(Context c, String kind) {
        Intent i = new Intent(c, ReminderReceiver.class);
        i.setAction(ACTION_ALARM);
        i.putExtra(EXTRA_KIND, kind);
        return PendingIntent.getBroadcast(c, requestCode(kind), i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static boolean canScheduleExact(Context c) {
        if (Build.VERSION.SDK_INT < 31) {
            return true;
        }
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    static void schedule(Context c, String kind) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        PendingIntent pi = alarmIntent(c, kind);
        am.cancel(pi);
        String hm = timeFor(c, kind);
        if (hm.isEmpty()) {
            return;
        }
        long at = nextOccurrence(hm);
        try {
            if (canScheduleExact(c)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (SecurityException e) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } catch (Exception ignored) {
            }
        }
    }

    static long nextOccurrence(String hm) {
        String[] parts = hm.split(":");
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, Integer.parseInt(parts[0]));
        cal.set(Calendar.MINUTE, Integer.parseInt(parts[1]));
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return cal.getTimeInMillis();
    }

    /** Posts the reminder for this kind, then arms tomorrow's. */
    static void fire(Context c, String kind) {
        if (KIND_MORNING.equals(kind)) {
            Notifier.show(c, 1001, Notifier.TITLE, Notifier.MORNING, "home");
        } else if (KIND_AFTER_WORK.equals(kind)) {
            Notifier.show(c, 1002, Notifier.TITLE, Notifier.AFTER_WORK, "home");
        } else if (KIND_NIGHT.equals(kind)) {
            StringBuilder body = new StringBuilder(Notifier.NIGHT);
            String screen = "me";
            if (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY) {
                body.append("\n").append(Notifier.FRIDAY_REVIEW);
                screen = "review";
            }
            if (doneToday(c) == 0) {
                body.append("\n").append(Notifier.NIGHT_EMPTY);
            }
            Notifier.show(c, 1003, Notifier.TITLE, body.toString(), screen);
        } else if (KIND_HABIT.equals(kind)) {
            int done = doneToday(c);
            int total = totalHabits(c);
            if (done == 0) {
                Notifier.show(c, 1004, Notifier.TITLE, Notifier.HABIT_ZERO, "home");
            } else if (done < total) {
                Notifier.show(c, 1004, Notifier.TITLE,
                        String.format(Locale.getDefault(), Notifier.HABIT_SOME, done, total),
                        "home");
            }
        }
        schedule(c, kind);
    }
}
