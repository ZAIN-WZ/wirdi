package com.wirdi.daily;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

/** كل ما يتعلق بالإشعارات والمنبهات والجدولة. */
public final class Notifier {

    public static final String CH_ONGOING = "wirdi_ongoing_v3";
    public static final String CH_REMIND = "wirdi_reminders";
    public static final String CH_DAILY = "wirdi_daily";
    public static final String CH_ALARM = "wirdi_alarm_v1";
    public static final String CH_SYNC = "wirdi_sync_v1";

    public static final int ID_ONGOING = 1001;
    public static final int ID_REMINDER = 2001;
    public static final int ID_MIDNIGHT = 2002;
    public static final int ID_TEST = 2003;
    public static final int ID_ALARM = 2004;
    public static final int ID_SYNC = 1005;

    public static final String ACTION_REMIND = "com.wirdi.daily.REMIND";
    public static final String ACTION_AUTO = "com.wirdi.daily.AUTO_REMIND";
    public static final String ACTION_MIDNIGHT = "com.wirdi.daily.MIDNIGHT";
    public static final String ACTION_RESTORE = "com.wirdi.daily.RESTORE_ONGOING";
    public static final String ACTION_WATCHDOG = "com.wirdi.daily.WATCHDOG";

    private static final int RC_BASE = 7000;
    private static final int RC_MIDNIGHT = 7100;
    private static final int RC_RESTORE = 7200;
    private static final int RC_WATCHDOG = 7300;
    private static final int RC_AUTO = 7500;
    private static final int RC_SNOOZE = 7600;
    private static final long WATCHDOG_MS = 15L * 60L * 1000L;

    private Notifier() {}

    public static void createChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;

        NotificationChannel ongoing = new NotificationChannel(CH_ONGOING,
                "الإشعار الدائم", NotificationManager.IMPORTANCE_DEFAULT);
        ongoing.setDescription("يعرض النسبة المئوية والسلسلة، ويعود تلقائيًا إن أُزيل");
        ongoing.setShowBadge(false);
        ongoing.setSound(null, null);
        ongoing.enableVibration(false);
        ongoing.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ongoing);

        NotificationChannel rem = new NotificationChannel(CH_REMIND,
                "تذكيرات متزايدة", NotificationManager.IMPORTANCE_HIGH);
        rem.setDescription("تذكيرات تلقائية تتزايد مع تقدم اليوم");
        rem.enableVibration(true);
        rem.setShowBadge(true);
        nm.createNotificationChannel(rem);

        NotificationChannel daily = new NotificationChannel(CH_DAILY,
                "بداية يوم جديد", NotificationManager.IMPORTANCE_DEFAULT);
        daily.setDescription("تذكير عند بداية كل يوم");
        nm.createNotificationChannel(daily);

        NotificationChannel alarm = new NotificationChannel(CH_ALARM,
                "منبه الأوراد", NotificationManager.IMPORTANCE_HIGH);
        alarm.setDescription("منبه كامل الشاشة في أوقات التذكير التي تختارها");
        alarm.enableVibration(true);
        alarm.setVibrationPattern(new long[]{0, 600, 300, 600, 300, 900});
        try {
            Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (sound != null) {
                alarm.setSound(sound, new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
            }
        } catch (Exception ignored) {}
        alarm.setBypassDnd(true);
        alarm.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(alarm);

        NotificationChannel sync = new NotificationChannel(CH_SYNC,
                "المزامنة مع الكمبيوتر", NotificationManager.IMPORTANCE_LOW);
        sync.setDescription("تُظهر أن الهاتف متصل بالكمبيوتر على نفس الشبكة");
        sync.setShowBadge(false);
        sync.setSound(null, null);
        sync.enableVibration(false);
        nm.createNotificationChannel(sync);
    }

    // ------------------------------------------------------- الإشعار الدائم

    public static String titleOf(int done, int total) {
        return "أنجزت " + done + " من " + total + (total == 1 ? " ورد" : " أوراد");
    }

    public static Notification buildOngoing(Context c) {
        int total = Store.total(c);
        int done = Store.doneToday(c);
        int pct = total == 0 ? 0 : Math.min(100, Math.round(done * 100f / total));
        int flame = Store.flame(c);

        Notification.Builder b = new Notification.Builder(c, CH_ONGOING)
                .setSmallIcon(R.drawable.ic_status)
                .setContentTitle(pct + "%")
                .setColor(0xFF1A7D4D)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openApp(c))
                .setDeleteIntent(restoreIntent(c));

        if (total == 0) {
            b.setContentText(flame > 0
                    ? "أضف أول ورد • 🔥 " + flame
                    : "أضف أول ورد • ابدأ سلسلتك");
        } else {
            int left = Math.max(0, total - done);
            String remaining = left == 0 ? "أتممت أوراد اليوم"
                    : left == 1 ? "بقي ورد واحد"
                    : left == 2 ? "بقي وردان"
                    : "بقي " + left + " أوراد";
            String flameText = flame > 0
                    ? "🔥 " + flame
                    : "🔥 ابدأ سلسلتك";
            b.setContentText(remaining + " • " + flameText);
            b.setStyle(new Notification.BigTextStyle().bigText(remaining + "\n" + flameText));
        }
        return b.build();
    }

    public static void refreshOngoing(Context c) {
        if (!Store.isOngoing(c)) {
            cancelOngoing(c);
            return;
        }
        createChannels(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        try {
            nm.notify(ID_ONGOING, buildOngoing(c));
        } catch (Exception ignored) {}
    }

    public static void cancelOngoing(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(ID_ONGOING);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            try { am.cancel(watchdogIntent(c)); } catch (Exception ignored) {}
        }
    }

    // ------------------------------------------------------ إشعار المزامنة

    public static Notification buildSync(Context c) {
        boolean running = SyncServer.isRunning();
        int clients = SyncServer.connectedCount();
        String ip = SyncServer.localIpAddress();
        String text;
        if (!running) text = "المزامنة المحلية متوقفة";
        else if (clients > 0) text = "متصل بالكمبيوتر — البيانات متطابقة ✓";
        else text = "المزامنة المحلية مفعّلة";

        Notification.Builder b = new Notification.Builder(c, CH_SYNC)
                .setSmallIcon(R.drawable.ic_status)
                .setContentTitle("المزامنة مع الكمبيوتر")
                .setContentText(text)
                .setColor(0xFF1A7D4D)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(openApp(c));
        if (!ip.isEmpty()) {
            b.setStyle(new Notification.BigTextStyle()
                    .bigText(text + "\nعنوان الهاتف على الشبكة: " + ip + ":" + SyncServer.TCP_PORT));
        }
        return b.build();
    }

    public static void refreshSync(Context c) {
        if (!Store.isSyncEnabled(c)) {
            cancelSync(c);
            return;
        }
        createChannels(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        try { nm.notify(ID_SYNC, buildSync(c)); } catch (Exception ignored) {}
    }

    public static void cancelSync(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(ID_SYNC);
    }

    /** عند إتمام كل أوراد اليوم: إيقاف كل التذكيرات المعلّقة والظاهرة. */
    public static void markAllDone(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try { nm.cancel(ID_REMINDER); } catch (Exception ignored) {}
            try { nm.cancel(ID_ALARM); } catch (Exception ignored) {}
        }
        scheduleAll(c);
    }

    /** يعيد الإشعار الدائم إن اختفى، ويحدّث نسبته. */
    public static void ensureOngoing(Context c) {
        if (!Store.isOngoing(c)) {
            cancelOngoing(c);
            return;
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        boolean visible = false;
        if (nm != null && Build.VERSION.SDK_INT >= 23) {
            try {
                for (android.service.notification.StatusBarNotification s : nm.getActiveNotifications()) {
                    if (s.getId() == ID_ONGOING) { visible = true; break; }
                }
            } catch (Exception ignored) {}
        }
        WirdService.start(c);
        // تحديث النسبة، وإعادة الظهور إن كان الإشعار قد أُزيل
        refreshOngoing(c);
        if (!visible) scheduleWatchdog(c);
    }

    private static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent restoreIntent(Context c) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ACTION_RESTORE);
        return PendingIntent.getBroadcast(c, RC_RESTORE, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent watchdogIntent(Context c) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ACTION_WATCHDOG);
        return PendingIntent.getBroadcast(c, RC_WATCHDOG, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** فحص دوري خفيف يعيد الإشعار الدائم إن أزاله النظام أو المستخدم. */
    public static void scheduleWatchdog(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = watchdogIntent(c);
        try {
            am.cancel(pi);
            if (!Store.isOngoing(c)) return;
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + WATCHDOG_MS, WATCHDOG_MS, pi);
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------ التذكيرات

    /** منبه كامل الشاشة في الأوقات التي يختارها المستخدم. */
    public static void postAlarm(Context c, int hour, int minute) {
        if (Store.allDoneToday(c)) return;
        createChannels(c);
        int total = Store.total(c);
        int done = Store.doneToday(c);
        Store.Quote q = Store.quoteOfDay();

        String summary;
        if (total == 0) {
            summary = "لم تُضف أي ورد بعد — ابدأ الآن.";
        } else {
            int left = total - done;
            summary = "أنجزت " + done + " من " + total + " — بقي "
                    + (left == 1 ? "ورد واحد" : left == 2 ? "وردان" : left + " أوراد");
        }

        String body = summary;
        Store.Wird quran = Store.quranToday(c);
        if (quran != null) body += "\nورد القرآن (" + quran.modeLabel() + "): " + quran.todayRangeText();
        body += "\n" + q.text + " (" + q.ref + ")";

        Intent ai = new Intent(c, AlarmActivity.class);
        ai.putExtra("hour", hour);
        ai.putExtra("minute", minute);
        ai.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent full = PendingIntent.getActivity(c, 2, ai,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = new Notification.Builder(c, CH_ALARM)
                .setSmallIcon(R.drawable.ic_status)
                .setContentTitle("منبه وردي • " + timeLabel(hour, minute))
                .setContentText(summary)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setColor(0xFF1A7D4D)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setFullScreenIntent(full, true)
                .setContentIntent(full);

        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try { nm.notify(ID_ALARM, b.build()); } catch (Exception ignored) {}
        }
    }

    /** إطلاق المنبه: إشعار كامل الشاشة + فتح شاشة المنبه مباشرة. */
    public static void fireAlarm(Context c, int hour, int minute) {
        if (Store.allDoneToday(c)) return;
        postAlarm(c, hour, minute);
        try {
            Intent ai = new Intent(c, AlarmActivity.class);
            ai.putExtra("hour", hour);
            ai.putExtra("minute", minute);
            ai.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            c.startActivity(ai);
        } catch (Exception ignored) {
            // إن منع النظام فتح الشاشة، يبقى الإشعار كامل الشاشة كبديل.
        }
    }

    /** تذكير تلقائي متزايد (لا يعمل إذا أُنجزت أوراد اليوم). */
    public static void postAutoReminder(Context c) {
        if (Store.allDoneToday(c)) return;
        createChannels(c);
        int total = Store.total(c);
        int done = Store.doneToday(c);
        Store.Quote q = Store.quoteOfDay();

        String summary = total == 0
                ? "أضف وردك الأول وابدأ اليوم بذكر."
                : "أنجزت " + done + " من " + total
                + " — بقي " + (total - done == 1 ? "ورد واحد" : total - done == 2 ? "وردان" : (total - done) + " أوراد");

        String body = summary;
        Store.Wird quran = Store.quranToday(c);
        if (quran != null) body += "\nورد القرآن (" + quran.modeLabel() + "): " + quran.todayRangeText();
        body += "\n" + q.text + " (" + q.ref + ")";

        Notification.Builder b = new Notification.Builder(c, CH_REMIND)
                .setSmallIcon(R.drawable.ic_status)
                .setContentTitle("تذكير بوردك اليومي")
                .setContentText(summary)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setColor(0xFF1A7D4D)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openApp(c));

        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try { nm.notify(ID_REMINDER, b.build()); } catch (Exception ignored) {}
        }
    }

    public static void postMidnight(Context c) {
        createChannels(c);
        int total = Store.total(c);
        Store.Quote q = Store.quoteOfDay();
        String body = total == 0
                ? "أضف وردك الأول وابدأ يومك بذكر."
                : "لديك " + total + " أوراد اليوم. ابدأ بواحد فقط.";

        Store.Wird quran = Store.quranToday(c);
        if (quran != null) {
            body += "\nورد القرآن (" + quran.modeLabel() + "): " + quran.todayRangeText();
        }
        body += "\n" + q.text + "\n(" + q.ref + ")";

        Notification.Builder b = new Notification.Builder(c, CH_DAILY)
                .setSmallIcon(R.drawable.ic_status)
                .setContentTitle("يوم جديد، ورد جديد")
                .setContentText(q.text)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setColor(0xFF1A7D4D)
                .setAutoCancel(true)
                .setContentIntent(openApp(c));
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try { nm.notify(ID_MIDNIGHT, b.build()); } catch (Exception ignored) {}
        }
    }

    public static void postTest(Context c) {
        createChannels(c);
        int total = Store.total(c);
        int done = Store.doneToday(c);
        Notification.Builder b = new Notification.Builder(c, CH_REMIND)
                .setSmallIcon(R.drawable.ic_status)
                .setContentTitle("إشعار تجريبي من وردي")
                .setContentText("التنبيهات تعمل ✓ — أنجزت " + done + " من " + total + " أوراد")
                .setColor(0xFF1A7D4D)
                .setAutoCancel(true)
                .setContentIntent(openApp(c));
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try { nm.notify(ID_TEST, b.build()); } catch (Exception ignored) {}
        }
    }

    private static String timeLabel(int hour, int minute) {
        int h = hour % 12;
        if (h == 0) h = 12;
        String mm = minute < 10 ? "0" + minute : String.valueOf(minute);
        return h + ":" + mm + (hour < 12 ? " ص" : " م");
    }

    // ------------------------------------------------------------- الجدولة

    public static void scheduleAll(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        boolean doneToday = Store.allDoneToday(c);
        java.util.List<Store.Reminder> list = Store.reminders(c);
        for (int i = 0; i < list.size(); i++) {
            Store.Reminder r = list.get(i);
            PendingIntent pi = reminderIntent(c, i, r.hour, r.minute);
            try { am.cancel(pi); } catch (Exception ignored) {}
            if (r.enabled) {
                // إذا أُنجزت أوراد اليوم فلا منبه اليوم؛ يُؤجَّل إلى الغد.
                setAlarmClock(am, nextOccurrence(r.hour, r.minute, doneToday), pi, openApp(c));
            }
        }
        // إلغاء مواعيد قديمة زائدة عن العدد الحالي
        for (int i = list.size(); i < list.size() + 12; i++) {
            try { am.cancel(reminderIntent(c, i, 0, 0)); } catch (Exception ignored) {}
        }
        scheduleAuto(c, am);
        scheduleMidnight(c);
        scheduleWatchdog(c);
    }

    /** تذكيرات تلقائية متزايدة: 4 ساعات ثم 3 ثم 2 ثم كل ساعة. */
    private static void scheduleAuto(Context c, AlarmManager am) {
        boolean doneToday = Store.allDoneToday(c);
        for (int i = 0; i < Store.AUTO_SLOTS.length; i++) {
            PendingIntent pi = autoIntent(c, i);
            try { am.cancel(pi); } catch (Exception ignored) {}
            if (!Store.isAutoReminders(c)) continue;
            long at = nextAutoOccurrence(Store.AUTO_SLOTS[i][0], Store.AUTO_SLOTS[i][1], doneToday);
            setAlarm(am, at, pi);
        }
    }

    private static void setAlarmClock(AlarmManager am, long at, PendingIntent pi, PendingIntent show) {
        try {
            if (canExact(am)) {
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, show), pi);
            } else {
                setAlarm(am, at, pi);
            }
        } catch (Exception e) {
            setAlarm(am, at, pi);
        }
    }

    private static void scheduleMidnight(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = midnightIntent(c);
        am.cancel(pi);
        if (!Store.isMidnight(c)) return;
        LocalDateTime next = LocalDate.now().plusDays(1).atStartOfDay().plusSeconds(5);
        setAlarm(am, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi);
    }

    private static void setAlarm(AlarmManager am, long at, PendingIntent pi) {
        try {
            if (canExact(am)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (SecurityException e) {
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); } catch (Exception ignored) {}
        }
    }

    public static boolean canExact(AlarmManager am) {
        if (Build.VERSION.SDK_INT < 31) return true;
        try { return am.canScheduleExactAlarms(); } catch (Exception e) { return false; }
    }

    public static boolean canExact(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        return am != null && canExact(am);
    }

    private static long nextOccurrence(int hour, int minute, boolean skipToday) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime at = LocalDateTime.of(now.toLocalDate(), LocalTime.of(hour, minute));
        if (!at.isAfter(now) || skipToday) at = at.plusDays(1);
        return at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /** تأجيل المنبه عدة دقائق ثم إطلاقه مرة أخرى. */
    public static void snooze(Context c, int minutes, int hour, int minute) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ACTION_REMIND);
        i.putExtra("hour", hour);
        i.putExtra("minute", minute);
        PendingIntent pi = PendingIntent.getBroadcast(c, RC_SNOOZE, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long at = System.currentTimeMillis() + Math.max(1, minutes) * 60_000L;
        setAlarm(am, at, pi);
    }

    private static long nextAutoOccurrence(int hour, int minute, boolean doneToday) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime at = LocalDateTime.of(now.toLocalDate(), LocalTime.of(hour, minute));
        if (!at.isAfter(now) || doneToday) at = at.plusDays(1);
        return at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private static PendingIntent reminderIntent(Context c, int index, int hour, int minute) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ACTION_REMIND);
        i.putExtra("hour", hour);
        i.putExtra("minute", minute);
        return PendingIntent.getBroadcast(c, RC_BASE + index, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent autoIntent(Context c, int index) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ACTION_AUTO);
        i.putExtra("slot", index);
        return PendingIntent.getBroadcast(c, RC_AUTO + index, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent midnightIntent(Context c) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ACTION_MIDNIGHT);
        return PendingIntent.getBroadcast(c, RC_MIDNIGHT, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
