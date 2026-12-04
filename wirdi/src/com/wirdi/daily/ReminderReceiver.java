package com.wirdi.daily;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** يستقبل موعد التذكير أو منتصف الليل ثم يعيد الجدولة. */
public class ReminderReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (Notifier.ACTION_RESTORE.equals(action)) {
            // المستخدم أزال الإشعار الدائم: نعيده فورًا
            if (Store.isOngoing(context)) {
                WirdService.start(context);
                Notifier.refreshOngoing(context);
                Notifier.scheduleWatchdog(context);
            }
            return;
        }
        if (Notifier.ACTION_WATCHDOG.equals(action)) {
            Notifier.ensureOngoing(context);
            return;
        }
        if (Notifier.ACTION_REMIND.equals(action)) {
            int hour = intent.getIntExtra("hour", 6);
            int minute = intent.getIntExtra("minute", 0);
            Notifier.fireAlarm(context, hour, minute);
        } else if (Notifier.ACTION_AUTO.equals(action)) {
            Notifier.postAutoReminder(context);
        } else if (Notifier.ACTION_MIDNIGHT.equals(action)) {
            Notifier.postMidnight(context);
        }
        Notifier.refreshOngoing(context);
        Notifier.scheduleAll(context);
    }
}
