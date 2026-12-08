package com.ahmedbushosny.ana;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Receives the daily alarms, and the system broadcasts that wipe them
 * (reboot, app update, clock or timezone change).
 */
public class ReminderReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (!ReminderScheduler.ACTION_ALARM.equals(action)) {
            ReminderScheduler.syncAll(context);
            return;
        }
        String kind = intent.getStringExtra(ReminderScheduler.EXTRA_KIND);
        if (kind == null) {
            ReminderScheduler.syncAll(context);
            return;
        }
        ReminderScheduler.fire(context, kind);
    }
}
