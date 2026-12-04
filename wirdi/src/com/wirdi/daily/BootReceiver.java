package com.wirdi.daily;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** بعد إعادة التشغيل أو تغيير الوقت: نعيد الجدولة ونشغّل الخدمة. */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Notifier.createChannels(context);
        Notifier.scheduleAll(context);
        if (Store.isOngoing(context)) WirdService.start(context);
        if (Store.isSyncEnabled(context) && !Store.desktopName(context).isEmpty()) SyncService.start(context);
        Notifier.refreshOngoing(context);
    }
}
