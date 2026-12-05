package com.wirdi.daily;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends Activity {

    private static final int REQ_NOTIF = 11;
    private static final int REQ_EXPORT = 21;
    private static final int REQ_IMPORT = 22;

    private static final int MP = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WC = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Palette p;
    private boolean dark;
    private LinearLayout content;
    private LinearLayout rootView;
    private LinearLayout navBar;
    private FrameLayout body;
    private ImageView fab;
    private int tab = 0;
    private int period = 0; // 0 أسبوع 1 شهر 2 سنة
    private boolean celebratePending = false;
    private MediaPlayer celebrationSound;
    private BroadcastReceiver syncReceiver;

    private interface OnToggle { void onChange(boolean checked); }

    // ================================================================ دورة الحياة

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dark = Store.isDark(this);
        p = Palette.of(dark);
        Notifier.createChannels(this);
        buildShell();
        applyChrome();
        refresh();

        Notifier.scheduleAll(this);
        if (Store.isOngoing(this)) WirdService.start(this);
        if (Store.isSyncEnabled(this) && !Store.desktopName(this).isEmpty()) SyncService.start(this);
        Notifier.refreshOngoing(this);
        registerSyncReceiver();
        askNotificationPermission();
        maybeShowOnboarding();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (p != null) {
            refresh();
            Notifier.refreshOngoing(this);
            if (Store.isOngoing(this)) WirdService.start(this);
            if (Store.isSyncEnabled(this) && !Store.desktopName(this).isEmpty()) SyncService.start(this);
            Notifier.scheduleAll(this);
        }
    }

    @Override
    public void onBackPressed() {
        if (tab != 0) {
            switchTab(0);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        releaseCelebrationSound();
        if (syncReceiver != null) {
            try { unregisterReceiver(syncReceiver); } catch (Exception ignored) {}
            syncReceiver = null;
        }
        super.onDestroy();
    }

    private void registerSyncReceiver() {
        if (syncReceiver != null) return;
        syncReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                refresh();
                Notifier.refreshSync(MainActivity.this);
            }
        };
        IntentFilter f = new IntentFilter(SyncServer.ACTION_STATE_CHANGED);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(syncReceiver, f, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(syncReceiver, f);
            }
        } catch (Exception ignored) {}
    }

    private void pairNow(String host, int port, String code, Dialog dialog) {
        toast("جارٍ الربط بالكمبيوتر...");
        PairingClient.pair(this, host, port, code, (ok, message, desktopName) -> {
            if (ok) {
                Store.setDesktopName(this, desktopName);
                Store.setSyncEnabled(this, true);
                SyncService.start(this);
                Notifier.refreshSync(this);
                if (dialog != null) { try { dialog.dismiss(); } catch (Exception ignored) {} }
                refresh();
            }
            toast(message);
        });
    }

    private void playCelebrationSound() {
        releaseCelebrationSound();
        try {
            celebrationSound = MediaPlayer.create(this, R.raw.celebrate);
            if (celebrationSound != null) {
                celebrationSound.setVolume(1f, 1f);
                celebrationSound.setOnCompletionListener(mp -> releaseCelebrationSound());
                celebrationSound.start();
            }
        } catch (Exception ignored) {}
    }

    private void releaseCelebrationSound() {
        try {
            if (celebrationSound != null) {
                if (celebrationSound.isPlaying()) celebrationSound.stop();
                celebrationSound.release();
            }
        } catch (Exception ignored) {}
        celebrationSound = null;
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            try {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
            } catch (Exception ignored) {}
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_NOTIF) {
            refresh();
            if (Store.isOngoing(this)) WirdService.start(this);
            Notifier.refreshOngoing(this);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_EXPORT) {
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os != null) {
                    os.write(Store.exportJson(this).getBytes(StandardCharsets.UTF_8));
                    toast("تم حفظ النسخة الاحتياطية ✓");
                }
            } catch (Exception e) {
                toast("تعذر الحفظ");
            }
        } else if (req == REQ_IMPORT) {
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                if (is == null) throw new Exception();
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
                String raw = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                if (Store.importJson(this, raw)) {
                    dark = Store.isDark(this);
                    p = Palette.of(dark);
                    applyChrome();
                    Notifier.scheduleAll(this);
                    if (Store.isOngoing(this)) WirdService.start(this);
                    Notifier.refreshOngoing(this);
                    refresh();
                    toast("تم استيراد البيانات ✓");
                } else {
                    toast("الملف غير صالح");
                }
            } catch (Exception e) {
                toast("تعذر قراءة الملف");
            }
        }
    }

    private void applyChrome() {
        getWindow().setStatusBarColor(p.bg);
        getWindow().setNavigationBarColor(p.navBg);
        View decor = getWindow().getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (dark) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    private void buildShell() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(p.bg);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(root);
        rootView = root;

        body = new FrameLayout(this);
        root.addView(body, new LinearLayout.LayoutParams(MP, 0, 1f));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        sv.addView(content, new ScrollView.LayoutParams(MP, WC));
        body.addView(sv, new FrameLayout.LayoutParams(MP, MP));

        fab = new ImageView(this);
        fab.setImageResource(R.drawable.ic_add);
        fab.setColorFilter(Color.WHITE);
        fab.setBackground(bg(p.primary, 30));
        fab.setPadding(dp(16), dp(16), dp(16), dp(16));
        fab.setElevation(dp(8));
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(dp(60), dp(60));
        fp.gravity = Gravity.BOTTOM | Gravity.END;
        fp.setMargins(0, 0, dp(18), dp(18));
        fab.setLayoutParams(fp);
        fab.setOnClickListener(v -> showWirdDialog(null));
        body.addView(fab);

        navBar = new LinearLayout(this);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.setBackgroundColor(p.card);
        navBar.setElevation(dp(12));
        navBar.setPadding(dp(8), dp(4), dp(8), dp(4));
        root.addView(navBar, new LinearLayout.LayoutParams(MP, dp(66)));

        buildNav();
    }

    private void buildNav() {
        navBar.removeAllViews();
        int[] icons = {R.drawable.ic_book, R.drawable.ic_settings, R.drawable.ic_stats};
        String[] labels = {"وردي", "الإعدادات", "الإحصاء"};
        for (int i = 0; i < icons.length; i++) {
            final int index = i;
            boolean sel = tab == i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, dp(7), 0, dp(5));
            if (sel) item.setBackground(bg(p.primarySoft, 16));

            ImageView ic = new ImageView(this);
            ic.setImageResource(icons[i]);
            ic.setColorFilter(sel ? p.primary : p.textSec);
            item.addView(ic, lp(dp(22), dp(22)));

            TextView l = tv(labels[i], 11, sel ? p.primary : p.textSec, sel);
            LinearLayout.LayoutParams llp = lp(WC, WC);
            llp.topMargin = dp(3);
            item.addView(l, llp);

            item.setOnClickListener(v -> switchTab(index));
            LinearLayout.LayoutParams ilp = lp(0, MP, 1f);
            ilp.setMargins(dp(4), dp(2), dp(4), dp(2));
            navBar.addView(item, ilp);
        }
    }

    private void switchTab(int t) {
        tab = t;
        buildNav();
        refresh();
        try { ((ScrollView) content.getParent()).scrollTo(0, 0); } catch (Exception ignored) {}
    }

    private void refresh() {
        if (content == null) return;
        content.removeAllViews();
        View v;
        if (tab == 0) v = homeScreen();
        else if (tab == 1) v = settingsScreen();
        else v = statsScreen();
        content.addView(v, new LinearLayout.LayoutParams(MP, WC));
        fab.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
    }

    private void afterChange() {
        refresh();
        Notifier.refreshOngoing(this);
        if (Store.isOngoing(this)) WirdService.start(this);
        if (SyncServer.isRunning()) SyncServer.broadcast();
        if (Store.allDoneToday(this)) Notifier.markAllDone(this);
        else Notifier.scheduleAll(this);
        if (celebratePending) {
            celebratePending = false;
            if (Store.allDoneToday(this)) showCelebration();
        }
    }

    // ================================================================ الشاشة الرئيسية

    private View homeScreen() {
        LinearLayout col = page();

        // الرأس
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(tv("وردي", 27, p.textPri, true));
        TextView g = tv(Store.gregorian(LocalDate.now()), 12, p.textSec, false);
        g.setPadding(0, dp(4), 0, 0);
        titles.addView(g);

        LinearLayout hijriRow = new LinearLayout(this);
        hijriRow.setOrientation(LinearLayout.HORIZONTAL);
        hijriRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView h = tv(Store.hijri(LocalDate.now(), Store.hijriOffset(this)), 12, p.accent, true);
        hijriRow.addView(h);
        titles.addView(hijriRow, lpm(WC, WC, 0, 3, 0, 0));
        head.addView(titles, lp(0, WC, 1f));

        col.addView(head, lpm(MP, WC, 0, 0, 0, 18));

        int total = Store.total(this);
        int done = Store.doneToday(this);
        boolean allDone = total > 0 && done >= total;

        // بطاقة التقدم
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{p.primary, p.primaryDeep});
        grad.setCornerRadius(dp(22));
        hero.setBackground(grad);
        hero.setElevation(dp(4));

        hero.addView(tv(total == 0 ? "ابدأ وردك اليوم"
                        : "أنجزت " + done + " من " + total + (total == 1 ? " ورد" : " أوراد"),
                20, Color.WHITE, true));
        int remaining = total - done;
        TextView heroSub = tv(
                total == 0 ? "أضف أول ورد من الزر +" :
                        (allDone ? "ما شاء الله، أتممت أوراد اليوم — تقبّل الله منك"
                                : "بقي " + (remaining == 1 ? "ورد واحد" : remaining == 2 ? "وردان" : remaining + " أوراد") + " — واصل بهدوء"),
                12, 0xE6FFFFFF, false);
        heroSub.setPadding(0, dp(6), 0, dp(14));
        hero.addView(heroSub);

        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(bg(0x40FFFFFF, 6));
        track.setClipToOutline(true);
        if (total > 0) {
            View fill = new View(this);
            fill.setBackground(bg(p.accent, 6));
            track.addView(fill, lp(0, dp(10), done));
            if (total - done > 0) {
                View rest = new View(this);
                track.addView(rest, lp(0, dp(10), total - done));
            }
        } else {
            track.addView(new View(this), lp(MP, dp(10)));
        }
        hero.addView(track, new LinearLayout.LayoutParams(MP, dp(10)));

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setPadding(0, dp(16), 0, 0);
        stats.addView(heroStat("متبقي", String.valueOf(Math.max(0, total - done))), lp(0, WC, 1f));
        stats.addView(heroStat("النسبة", (total == 0 ? 0 : Math.round(done * 100f / total)) + "%"), lp(0, WC, 1f));
        stats.addView(heroStat("السلسلة", "🔥 " + Store.flame(this)), lp(0, WC, 1f));
        hero.addView(stats);

        col.addView(hero, lpm(MP, WC, 0, 0, 0, 16));

        // التقييم اليومي
        if (total > 0) {
            Store.Rating rating = Store.rating(done, total);
            LinearLayout rc = card(p.card, 16);
            TextView rl = tv(rating.label, 15, p.textPri, true);
            rl.setPadding(0, 0, 0, 0);
            rc.addView(rl);

            TextView phrase = tv(rating.phrase, 16, p.textPri, true);
            phrase.setLineSpacing(dp(5), 1f);
            phrase.setPadding(0, dp(10), 0, 0);
            rc.addView(phrase);

            TextView ref = tv(rating.ref, 10.5f, p.textSec, false);
            ref.setPadding(0, dp(9), 0, 0);
            rc.addView(ref);
            col.addView(rc, lpm(MP, WC, 0, 0, 0, 16));
        }

        // ورد القرآن (دائمًا أولًا) ثم بقية الأوراد بترتيب عشوائي يومي
        List<Store.Wird> ordered = Store.orderedWirds(this);
        for (Store.Wird w : ordered) {
            if (w.isQuran()) {
                col.addView(quranCard(w), lpm(MP, WC, 0, 0, 0, 12));
                break;
            }
        }

        // قائمة الأوراد
        col.addView(sectionTitle("أورادي اليوم", total == 0 ? "" : done + "/" + total));

        List<Store.Wird> list = ordered;
        if (list.isEmpty()) {
            col.addView(emptyState());
        } else {
            Set<String> doneSet = Store.doneSet(this, Store.today());
            for (Store.Wird w : list) {
                col.addView(wirdItem(w, doneSet.contains(w.id)), lpm(MP, WC, 0, 0, 0, 10));
            }
            TextView hint = tv("اضغط المربع عند الانتهاء • اضغط مطوّلًا للتعديل أو الحذف",
                    10.5f, p.textSec, false);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(0, dp(8), 0, 0);
            col.addView(hint);
        }

        return col;
    }

    private void buildShellContentColors() {
        rootView.setBackgroundColor(p.bg);
        navBar.setBackgroundColor(p.card);
        fab.setBackground(bg(p.primary, 30));
        buildNav();
    }

    private LinearLayout heroStat(String label, String value) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.addView(tv(value, 16, Color.WHITE, true));
        TextView l = tv(label, 10.5f, 0xCCFFFFFF, false);
        l.setPadding(0, dp(2), 0, 0);
        c.addView(l);
        return c;
    }

    private View quranCard(Store.Wird w) {
        LocalDate today = LocalDate.now();
        final boolean done = Store.isDone(this, Store.today(), w.id);
        final int ppd = w.pages();
        final int khatmah = w.khatmahPercentOn(today);

        LinearLayout c = card(p.card, 14);
        c.setBackground(bgStroke(p.card, 2, done ? p.success : 0x40D9A72E, 18));
        c.setClickable(true);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout chip = new FrameLayout(this);
        chip.setBackground(bg(p.primarySoft, 12));
        ImageView ic = new ImageView(this);
        ic.setImageResource(R.drawable.ic_book);
        ic.setColorFilter(p.primary);
        chip.addView(ic, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        row.addView(chip, lpm(dp(40), dp(40), 0, 0, dp(10), 0));

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(tv("ورد القرآن", 14, p.textPri, true), lp(0, WC, 1f));
        TextView mode = tv(w.modeLabel(), 10.5f, w.isHifz() ? p.accent : p.primary, true);
        mode.setBackground(bg(w.isHifz() ? 0x22D9A72E : p.primarySoft, 9));
        mode.setPadding(dp(8), dp(3), dp(8), dp(3));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(WC, WC);
        mlp.setMargins(0, 0, dp(6), 0);
        titleRow.addView(mode, mlp);
        TextView perDay = tv(ppd + (ppd == 1 ? " صفحة" : " صفحات"), 10.5f, p.accent, true);
        perDay.setBackground(bg(p.primarySoft, 9));
        perDay.setPadding(dp(8), dp(3), dp(8), dp(3));
        titleRow.addView(perDay);
        txt.addView(titleRow);

        TextView range = tv(w.todayRangeText(), 12, p.textSec, false);
        range.setLineSpacing(dp(2), 1f);
        range.setPadding(0, dp(5), 0, 0);
        txt.addView(range);
        row.addView(txt, lp(0, WC, 1f));

        FrameLayout box = new FrameLayout(this);
        box.setBackground(bgStroke(done ? p.success : 0x00000000, 2,
                done ? p.success : p.border, 9));
        if (done) {
            ImageView check = new ImageView(this);
            check.setImageResource(R.drawable.ic_check);
            check.setColorFilter(Color.WHITE);
            box.addView(check, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        }
        row.addView(box, lpm(dp(30), dp(30), dp(6), 0, 0, 0));
        c.addView(row);

        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(bg(p.bgAlt, 4));
        track.setClipToOutline(true);
        if (khatmah > 0) {
            View fill = new View(this);
            fill.setBackground(bg(p.primary, 4));
            track.addView(fill, lp(0, dp(7), khatmah));
        }
        if (khatmah < 100) track.addView(new View(this), lp(0, dp(7), 100 - khatmah));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(MP, dp(7));
        tlp.topMargin = dp(13);
        c.addView(track, tlp);

        String planText = w.finishedOn(today)
                ? "أتممت الختمة — تقبّل الله منك 🌟"
                : "خطة الختمة: " + khatmah + "٪ من المصحف";
        if (!w.finishedOn(today) && w.totalExtra() > 0) {
            planText += " • أضفت " + w.totalExtra() + (w.totalExtra() == 1 ? " صفحة زائدة" : " صفحات زائدة");
        }
        TextView plan = tv(planText, 10.5f, p.textSec, false);
        plan.setPadding(0, dp(7), 0, 0);
        c.addView(plan);

        if (!done && !w.finishedOn(today)) {
            TextView paused = tv("لن تتقدّم الصفحات حتى تُعلّم ورد اليوم منجزًا — وإن لم تُنجزه يبقى لك غدًا.",
                    10, p.accent, false);
            paused.setLineSpacing(dp(2), 1f);
            paused.setPadding(0, dp(5), 0, 0);
            c.addView(paused);
        }

        if (!w.finishedOn(today)) {
            LinearLayout extraRow = new LinearLayout(this);
            extraRow.setOrientation(LinearLayout.HORIZONTAL);
            extraRow.setGravity(Gravity.CENTER_VERTICAL);
            extraRow.setPadding(0, dp(10), 0, 0);
            TextView extra = tv("＋  أضفت صفحات زائدة", 10.5f, p.primary, true);
            extra.setBackground(bg(p.primarySoft, 9));
            extra.setPadding(dp(10), dp(5), dp(10), dp(5));
            extra.setOnClickListener(v -> showExtraPagesDialog(w));
            extraRow.addView(extra);
            TextView extraHint = tv("لتكمل غدًا أبكر", 10, p.textSec, false);
            LinearLayout.LayoutParams ehlp = new LinearLayout.LayoutParams(WC, WC);
            ehlp.setMargins(dp(7), 0, 0, 0);
            extraRow.addView(extraHint, ehlp);
            c.addView(extraRow);
        }

        c.setOnClickListener(v -> {
            Store.setDone(MainActivity.this, Store.today(), w.id, !done);
            if (!done) {
                if (Store.allDoneToday(MainActivity.this)) celebratePending = true;
                else toast("أحسنت، أُنجز " + w.name + " ✓");
            }
            afterChange();
        });
        return c;
    }

    private View wirdItem(Store.Wird w, boolean isDone) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(14), dp(14), dp(14), dp(14));
        item.setBackground(bgStroke(p.card, isDone ? 2 : 1, isDone ? p.success : p.border, 16));
        item.setElevation(dp(1));

        FrameLayout box = new FrameLayout(this);
        box.setBackground(bgStroke(isDone ? p.success : 0x00000000, 2,
                isDone ? p.success : p.border, 9));
        if (isDone) {
            ImageView check = new ImageView(this);
            check.setImageResource(R.drawable.ic_check);
            check.setColorFilter(Color.WHITE);
            box.addView(check, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        }
        item.addView(box, lpm(dp(30), dp(30), 0, 0, dp(12), 0));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = tv(w.name, 16, isDone ? p.textSec : p.textPri, true);
        if (isDone) name.setPaintFlags(name.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        texts.addView(name);
        TextView sub = tv(w.subtitle(), 11.5f, p.textSec, false);
        sub.setPadding(0, dp(4), 0, 0);
        texts.addView(sub);
        item.addView(texts, lp(0, WC, 1f));

        item.setOnClickListener(v -> {
            boolean now = !Store.isDone(MainActivity.this, Store.today(), w.id);
            Store.setDone(MainActivity.this, Store.today(), w.id, now);
            if (now) {
                if (Store.allDoneToday(MainActivity.this)) celebratePending = true;
                else toast("أحسنت، أُنجز " + w.name + " ✓");
            }
            afterChange();
        });
        item.setOnLongClickListener(v -> {
            showWirdMenu(w);
            return true;
        });
        return item;
    }

    private View emptyState() {
        LinearLayout c = card(p.card, 20);
        c.setGravity(Gravity.CENTER);
        ImageView ic = new ImageView(this);
        ic.setImageResource(R.mipmap.ic_launcher);
        c.addView(ic, lpm(dp(84), dp(84), 0, 0, 0, dp(12)));
        TextView t = tv("لا توجد أوراد بعد", 16, p.textPri, true);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        TextView s = tv("أضف وردك الأول: ذكر، أو ورد قرآن بصفحات محددة.", 12, p.textSec, false);
        s.setGravity(Gravity.CENTER);
        s.setPadding(dp(10), dp(8), dp(10), dp(16));
        c.addView(s);
        TextView b = primaryButton("أضف أول ورد");
        b.setOnClickListener(v -> showWirdDialog(null));
        c.addView(b, new LinearLayout.LayoutParams(MP, dp(46)));
        return c;
    }

    // ================================================================ الإعدادات

    private View settingsScreen() {
        LinearLayout col = page();
        col.addView(headerBlock("الإعدادات", "المنبهات والثيم والاستقرار — كل شيء في مكان واحد"),
                lpm(MP, WC, 0, 0, 0, 16));

        boolean notifOk = notificationsAllowed();
        if (!notifOk) {
            LinearLayout warn = card(0x22D64545, 14);
            warn.addView(tv("الإشعارات غير مسموحة", 14, p.danger, true));
            TextView d = tv("لن يظهر الإشعار الدائم ولا التذكيرات حتى تسمح بالإشعارات.", 12, p.textSec, false);
            d.setPadding(0, dp(4), 0, dp(10));
            warn.addView(d);
            TextView b = ghostButton("السماح بالإشعارات");
            b.setOnClickListener(v -> askNotificationPermission());
            warn.addView(b);
            col.addView(warn, lpm(MP, WC, 0, 0, 0, 12));
        }

        // ------------------------------------------------ أوقات المنبه (أولًا)
        col.addView(sectionTitle("أوقات المنبه", "منبه حقيقي"));

        LinearLayout alarmHint = card(p.primarySoft, 14);
        TextView ah = tv("⏰  هذه الأوقات منبه كامل الشاشة بصوت واهتزاز — لا إشعار صامت. " +
                "يتوقف المنبه تلقائيًا إذا أتممت أوراد اليوم، ويعود في الغد.", 11.5f, p.textPri, false);
        ah.setLineSpacing(dp(3), 1f);
        alarmHint.addView(ah);
        col.addView(alarmHint, lpm(MP, WC, 0, 0, 0, 10));

        List<Store.Reminder> reminders = Store.reminders(this);
        if (reminders.isEmpty()) {
            LinearLayout e = card(p.card, 16);
            e.setGravity(Gravity.CENTER);
            TextView t = tv("لا توجد أوقات بعد", 14, p.textPri, true);
            t.setGravity(Gravity.CENTER);
            e.addView(t);
            TextView s = tv("أضف وقتًا واحدًا على الأقل ليصلك المنبه.", 12, p.textSec, false);
            s.setGravity(Gravity.CENTER);
            s.setPadding(0, dp(6), 0, 0);
            e.addView(s);
            col.addView(e, lpm(MP, WC, 0, 0, 0, 10));
        } else {
            for (Store.Reminder r : reminders) {
                col.addView(reminderItem(r), lpm(MP, WC, 0, 0, 0, 10));
            }
        }

        TextView addTime = primaryButton("+  إضافة وقت منبه");
        addTime.setOnClickListener(v -> showTimeDialog());
        col.addView(addTime, lpm(MP, dp(48), 0, 0, 0, 18));

        // ------------------------------------------------ الإشعارات
        col.addView(sectionTitle("الإشعارات", ""));

        LinearLayout notifs = card(p.card, 14);
        notifs.addView(rowWithSwitch("الإشعار الدائم",
                "يعرض النسبة المئوية وعدّاد السلسلة 🔥، ويعود فورًا إن أزلته",
                Store.isOngoing(this), checked -> {
                    Store.setOngoing(MainActivity.this, checked);
                    if (checked) {
                        WirdService.start(MainActivity.this);
                        Notifier.refreshOngoing(MainActivity.this);
                    } else {
                        WirdService.stop(MainActivity.this);
                        Notifier.cancelOngoing(MainActivity.this);
                    }
                    refresh();
                }));

        notifs.addView(divider());

        notifs.addView(rowWithSwitch("تذكيرات متزايدة تلقائيًا",
                "٤ ساعات ← ٣ ← ٢ ← كل ساعة، وتتوقف تمامًا عند إتمام أوراد اليوم",
                Store.isAutoReminders(this), checked -> {
                    Store.setAutoReminders(MainActivity.this, checked);
                    Notifier.scheduleAll(MainActivity.this);
                    refresh();
                }));

        notifs.addView(divider());

        notifs.addView(rowWithSwitch("تذكير بداية اليوم",
                "إشعار خفيف عند منتصف الليل: «يوم جديد، ورد جديد»",
                Store.isMidnight(this), checked -> {
                    Store.setMidnight(MainActivity.this, checked);
                    Notifier.scheduleAll(MainActivity.this);
                    refresh();
                }));
        col.addView(notifs, lpm(MP, WC, 0, 0, 0, 14));

        // ------------------------------------------------ المزامنة
        col.addView(sectionTitle("المزامنة مع الكمبيوتر", "محلي"));
        col.addView(syncSection(), lpm(MP, WC, 0, 0, 0, 14));

        // ------------------------------------------------ المظهر
        col.addView(sectionTitle("المظهر", ""));
        col.addView(themeCard(), lpm(MP, WC, 0, 0, 0, 14));

        // ------------------------------------------------ التاريخ
        col.addView(sectionTitle("التاريخ", ""));
        LinearLayout hijriCard = card(p.card, 14);
        hijriCard.addView(settingRow("التاريخ الهجري",
                Store.hijri(LocalDate.now(), Store.hijriOffset(this)),
                "تعديل", this::showHijriDialog));
        col.addView(hijriCard, lpm(MP, WC, 0, 0, 0, 14));

        // ------------------------------------------------ الاستقرار
        col.addView(sectionTitle("الاستقرار على هاتفك", ""));
        LinearLayout stable = card(p.card, 14);

        stable.addView(settingRow("التنبيهات الدقيقة",
                Notifier.canExact(this) ? "ممنوحة ✓" : "غير ممنوحة — قد يتأخر المنبه",
                Notifier.canExact(this) ? null : "السماح",
                () -> openExactAlarmSettings()));
        stable.addView(divider());
        boolean batteryOk = isBatteryExempt();
        stable.addView(settingRow("العمل في الخلفية",
                batteryOk ? "غير مقيّد ✓" : "قد يوقفه النظام",
                batteryOk ? null : "إلغاء القيود",
                () -> openBatterySettings()));
        stable.addView(divider());
        stable.addView(settingRow("التشغيل التلقائي",
                "مهم على شاومي وأوبو وفيفو وسامسونج", "فتح",
                () -> openAutostartSettings()));
        stable.addView(divider());
        stable.addView(settingRow("إعادة خطوات الاستقرار",
                "عرض المعالج خطوة بخطوة من جديد", "عرض",
                () -> showOnboarding(false)));
        stable.addView(divider());
        stable.addView(settingRow("إشعار تجريبي", "للتأكد أن كل شيء يعمل", "إرسال",
                () -> {
                    Notifier.postTest(this);
                    toast("أُرسل إشعار تجريبي");
                }));
        col.addView(stable, lpm(MP, WC, 0, 0, 0, 14));

        // ------------------------------------------------ حول
        col.addView(sectionTitle("حول", ""));
        String ver;
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            ver = "1.7";
        }
        LinearLayout about = card(p.card, 14);
        about.addView(settingRow("وردي", "الإصدار " + ver + " • خفيف وسريع بلا إنترنت", null, null));
        about.addView(divider());
        about.addView(settingRow("السلسلة",
                "🔥 " + Store.flame(this) + " — تزيد بإتمام كل الأوراد، وتنقص بيوم بلا ورد", null, null));
        col.addView(about, lpm(MP, WC, 0, 0, 0, 18));

        // ------------------------------------------------ النسخة الاحتياطية
        col.addView(sectionTitle("النسخة الاحتياطية", "JSON"));

        LinearLayout backup = card(p.card, 14);
        TextView bh = tv("احفظ كل أورادك وسجلك وإعداداتك في ملف واحد، أو استعدها على هاتف جديد.",
                11.5f, p.textSec, false);
        bh.setLineSpacing(dp(3), 1f);
        backup.addView(bh);

        TextView exp = primaryButton("تصدير نسخة احتياطية");
        exp.setOnClickListener(v -> exportData());
        backup.addView(exp, lpm(MP, dp(46), 0, 14, 0, 0));

        TextView imp = ghostButton("استيراد نسخة احتياطية");
        imp.setOnClickListener(v -> confirm("استيراد نسخة احتياطية",
                "سيُستبدل كل ما في وردي حاليًا ببيانات الملف. هل تريد المتابعة؟",
                "استيراد", this::importData));
        backup.addView(imp, lpm(MP, dp(44), 0, 8, 0, 0));
        col.addView(backup, lpm(MP, WC, 0, 0, 0, 18));

        return col;
    }

    /** قسم المزامنة المحلية مع الكمبيوتر. */
    private View syncSection() {
        LinearLayout c = card(p.card, 14);
        c.addView(rowWithSwitch("المزامنة المحلية",
                "تطابق فوري مع تطبيق الكمبيوتر على نفس شبكة Wi‑Fi — بدون إنترنت",
                Store.isSyncEnabled(this), checked -> {
                    Store.setSyncEnabled(this, checked);
                    if (checked) {
                        if (Store.desktopName(this).isEmpty()) {
                            showPairDialog();
                        } else {
                            SyncService.start(this);
                            Notifier.refreshSync(this);
                        }
                    } else {
                        SyncService.stop(this);
                        Notifier.cancelSync(this);
                    }
                    refresh();
                }));

        if (Store.isSyncEnabled(this)) {
            c.addView(divider());
            boolean paired = !Store.desktopName(this).isEmpty();
            boolean running = SyncServer.isRunning();
            int clients = SyncServer.connectedCount();
            String status = !paired ? "غير مرتبط"
                    : !running ? "الخدمة تبدأ..."
                    : clients > 0 ? "متصل بالكمبيوتر ✓"
                    : "المزامنة مفعّلة";
            c.addView(settingRow("الحالة", status, null, null));

            String ip = SyncServer.localIpAddress();
            if (!ip.isEmpty()) {
                c.addView(divider());
                c.addView(settingRow("عنوان الهاتف",
                        ip + ":" + SyncServer.TCP_PORT, null, null));
            }

            String desk = Store.desktopName(this);
            if (!desk.isEmpty()) {
                c.addView(divider());
                c.addView(settingRow("الكمبيوتر المرتبط", desk, "فصل", () ->
                        confirm("فصل الكمبيوتر",
                                "سيُلغى الربط وتتوقف المزامنة حتى تربط من جديد. هل تريد المتابعة؟",
                                "فصل", () -> {
                                    Store.resetSyncToken(this);
                                    Store.setSyncEnabled(this, false);
                                    SyncService.stop(this);
                                    Notifier.cancelSync(this);
                                    refresh();
                                    toast("تم فصل الكمبيوتر");
                                })));
            } else {
                c.addView(divider());
                TextView pair = primaryButton("ربط الكمبيوتر");
                pair.setOnClickListener(v -> showPairDialog());
                c.addView(pair, lpm(MP, dp(44), 0, 6, 0, 0));
                TextView tip = tv("افتح تطبيق وردي على الكمبيوتر، واضغط «ربط الكمبيوتر» هنا، ثم اختر الكمبيوتر وأدخل الرمز الظاهر عليه.",
                        10.5f, p.textSec, false);
                tip.setLineSpacing(dp(2), 1f);
                tip.setPadding(0, dp(8), 0, 0);
                c.addView(tip);
            }
        }
        return c;
    }

    /** حوار الربط: بحث تلقائي عن الكمبيوتر + رمز من ٦ أرقام. */
    private void showPairDialog() {
        final Dialog d = baseDialog();
        LinearLayout card = dialogCard();
        card.addView(tv("ربط الكمبيوتر", 17, p.textPri, true));
        TextView sub = tv("١) افتح تطبيق وردي على الكمبيوتر.\n"
                + "٢) سيظهر عليه رمز من ٦ أرقام.\n"
                + "٣) ابحث عن الكمبيوتر هنا، ثم أدخل الرمز.",
                11.5f, p.textSec, false);
        sub.setLineSpacing(dp(3), 1f);
        sub.setPadding(0, dp(8), 0, dp(10));
        card.addView(sub);

        final String[] host = {""};
        final int[] port = {PairingClient.PAIR_PORT};
        final TextView found = tv("لم يتم البحث بعد", 11, p.textSec, false);
        found.setPadding(0, dp(2), 0, dp(8));
        card.addView(found);

        TextView search = ghostButton("ابحث عن الكمبيوتر");
        search.setOnClickListener(v -> {
            found.setTextColor(p.textSec);
            found.setText("جارٍ البحث على الشبكة...");
            PairingClient.discover(this, (peers, error) -> {
                if (peers == null || peers.isEmpty()) {
                    found.setTextColor(p.danger);
                    found.setText(error != null ? error
                            : "لم أجد الكمبيوتر — تأكد أن تطبيق الكمبيوتر مفتوح على نفس الشبكة");
                    return;
                }
                PairingClient.Peer peer = peers.get(0);
                host[0] = peer.host;
                port[0] = peer.port;
                found.setTextColor(p.success);
                found.setText("وُجد: " + peer.name + " — " + peer.host);
            });
        });
        card.addView(search, lpm(MP, dp(42), 0, 0, 0, 10));

        cards_label(card, "رمز الربط (٦ أرقام)", 6);
        final EditText code = input("مثل: 123456", "");
        code.setInputType(InputType.TYPE_CLASS_NUMBER);
        card.addView(code);

        cards_label(card, "عنوان الكمبيوتر (اختياري)", 2);
        final EditText manualHost = input("يُملأ تلقائيًا عند البحث", "");
        manualHost.setInputType(InputType.TYPE_CLASS_TEXT);
        card.addView(manualHost);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(10), 0, 0);

        TextView cancel = ghostButton("إلغاء");
        cancel.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams c1 = lp(0, dp(44), 1f);
        c1.setMargins(0, 0, dp(5), 0);
        buttons.addView(cancel, c1);

        TextView connect = primaryButton("ربط");
        connect.setOnClickListener(v -> {
            String h = host[0].isEmpty()
                    ? manualHost.getText().toString().trim() : host[0];
            String c = code.getText().toString().trim();
            if (h.isEmpty()) {
                toast("ابحث عن الكمبيوتر أولًا أو اكتب عنوانه");
                return;
            }
            if (c.length() < 4) {
                toast("أدخل رمز الربط الظاهر على الكمبيوتر");
                return;
            }
            pairNow(h, port[0], c, d);
        });
        LinearLayout.LayoutParams c2 = lp(0, dp(44), 1f);
        c2.setMargins(dp(5), 0, 0, 0);
        buttons.addView(connect, c2);
        card.addView(buttons);

        showDialog(d, card);
    }

    /** اختيار الثيم الفاتح أو الغامق بشكل واضح. */
    private View themeCard() {
        LinearLayout card = card(p.card, 14);
        card.addView(tv("اختر مظهر التطبيق", 13, p.textPri, true));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, 0);

        String[] names = {"☀️  فاتح", "🌙  غامق"};
        for (int i = 0; i < 2; i++) {
            final boolean targetDark = i == 1;
            boolean sel = dark == targetDark;
            TextView b = tv(names[i], 13.5f, sel ? Color.WHITE : p.textPri, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, dp(13), 0, dp(13));
            b.setBackground(bg(sel ? p.primary : p.bgAlt, 13));
            b.setOnClickListener(v -> {
                if (dark != targetDark) {
                    dark = targetDark;
                    Store.setDark(this, dark);
                    p = Palette.of(dark);
                    applyChrome();
                    buildShellContentColors();
                    refresh();
                    Notifier.refreshOngoing(this);
                }
            });
            LinearLayout.LayoutParams blp = lp(0, WC, 1f);
            blp.setMargins(i == 0 ? 0 : dp(5), 0, i == 0 ? dp(5) : 0, 0);
            row.addView(b, blp);
        }
        card.addView(row);
        return card;
    }


    private View reminderItem(Store.Reminder r) {
        LinearLayout item = card(p.card, 14);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(tv(r.label(), 21, r.enabled ? p.textPri : p.textSec, true));
        TextView s = tv(r.enabled ? "منبه مفعّل — صوت واهتزاز يوميًا" : "معطل", 11.5f, p.textSec, false);
        s.setPadding(0, dp(3), 0, 0);
        texts.addView(s);
        row.addView(texts, lp(0, WC, 1f));

        ImageView del = iconButton(R.drawable.ic_delete, p.danger, 0x00000000);
        del.setOnClickListener(v -> confirm("حذف التنبيه", "هل تريد حذف هذا الوقت؟", "حذف", () -> {
            List<Store.Reminder> list = Store.reminders(this);
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).id.equals(r.id)) { list.remove(i); break; }
            }
            Store.saveReminders(this, list);
            Notifier.scheduleAll(this);
            refresh();
        }));
        row.addView(del, lpm(dp(38), dp(38), dp(6), 0, 0, 0));

        View sw = toggleSwitch(r.enabled, checked -> {
            List<Store.Reminder> list = Store.reminders(this);
            for (Store.Reminder x : list) if (x.id.equals(r.id)) x.enabled = checked;
            Store.saveReminders(this, list);
            Notifier.scheduleAll(this);
            refresh();
        });
        LinearLayout.LayoutParams swlp = lp(dp(50), dp(28));
        swlp.setMargins(dp(8), 0, 0, 0);
        row.addView(sw, swlp);

        item.addView(row);
        return item;
    }

    // ================================================================ الإحصائيات

    private View statsScreen() {
        LinearLayout col = page();
        col.addView(headerBlock("الإحصاء", "آخر ٧ أيام"), lpm(MP, WC, 0, 0, 0, 14));

        List<Store.Wird> ws = Store.wirds(this);
        Map<String, Set<String>> snap = Store.snapshot(this);
        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(6);

        int totalDone = 0;
        int totalPages = 0;
        for (int i = 0; i < 7; i++) {
            LocalDate d = start.plusDays(i);
            Set<String> s = snap.get(d.toString());
            if (s == null) s = new HashSet<>();
            for (Store.Wird w : ws) {
                if (s.contains(w.id)) {
                    totalDone++;
                    totalPages += w.pages();
                }
            }
        }

        LinearLayout sum = card(p.card, 14);
        TextView s1 = tv(totalDone == 0
                ? "لا إنجاز في آخر ٧ أيام"
                : "أنجزت " + totalDone + " وردًا"
                  + (totalPages > 0 ? " • قرأت " + totalPages + " صفحة قرآن" : ""),
                13.5f, p.textPri, true);
        s1.setGravity(Gravity.CENTER);
        sum.addView(s1);
        TextView s2 = tv("🔥 السلسلة " + Store.flame(this), 12, p.textSec, false);
        s2.setGravity(Gravity.CENTER);
        s2.setPadding(0, dp(4), 0, 0);
        sum.addView(s2);
        col.addView(sum, lpm(MP, WC, 0, 0, 0, 14));

        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            Set<String> set = snap.get(d.toString());
            if (set == null) set = new HashSet<>();
            int c = 0;
            int pages = 0;
            for (Store.Wird w : ws) {
                if (set.contains(w.id)) {
                    c++;
                    pages += w.pages();
                }
            }
            col.addView(statsDayRow(d, c, ws.size(), pages), lpm(MP, WC, 0, 0, 0, 8));
        }
        return col;
    }

    private View statsDayRow(LocalDate d, int done, int total, int pages) {
        LinearLayout row = card(p.card, 12);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(tv(Store.dayLabel(d), 12, p.textPri, false), lp(0, WC, 1f));
        String val = done + "/" + total + (pages > 0 ? " • " + pages + " ص" : "");
        top.addView(tv(val, 11.5f, p.primary, true));
        row.addView(top);

        int h = dp(8);
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(bg(p.border, 4));
        int dd = Math.max(0, Math.min(done, total));
        if (dd > 0) {
            View fill = new View(this);
            fill.setBackground(bg(p.primary, 4));
            track.addView(fill, new LinearLayout.LayoutParams(0, h, dd));
        }
        if (total - dd > 0) {
            View rest = new View(this);
            track.addView(rest, new LinearLayout.LayoutParams(0, h, total - dd));
        }
        row.addView(track, lpm(MP, h, 0, dp(8), 0, 0));
        return row;
    }

    private View chartCardSub() {
        TextView t = tv(period == 0 ? "آخر 7 أيام" : period == 1 ? "آخر 30 يومًا" : "آخر 12 شهرًا",
                11, p.textSec, false);
        t.setPadding(0, dp(3), 0, 0);
        return t;
    }

    private View wirdStatRow(Store.Wird w, int count, int rate) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(0, dp(10), 0, dp(10));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(tv(w.name, 14, p.textPri, true), lp(0, WC, 1f));
        TextView val = tv(rate + "٪", 13,
                rate >= 70 ? p.success : rate >= 40 ? p.warning : p.danger, true);
        top.addView(val);
        c.addView(top);

        TextView cnt = tv("تكرار " + count + (count == 1 ? " مرة" : " مرات"), 11, p.textSec, false);
        cnt.setPadding(0, dp(3), 0, 0);
        c.addView(cnt);

        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(bg(p.bgAlt, 4));
        track.setClipToOutline(true);
        View fill = new View(this);
        fill.setBackground(bg(rate >= 70 ? p.success : rate >= 40 ? p.warning : p.danger, 4));
        track.addView(fill, lp(0, dp(7), Math.max(rate, 0)));
        if (rate < 100) track.addView(new View(this), lp(0, dp(7), 100 - rate));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(MP, dp(7));
        tlp.topMargin = dp(8);
        c.addView(track, tlp);
        return c;
    }

    private View barChart(int[] values, String[] labels) {
        int max = 1;
        for (int v : values) max = Math.max(max, v);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setMinimumHeight(dp(118));

        int bars = values.length;
        int height = dp(92);
        for (int i = 0; i < bars; i++) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);

            View bar = new View(this);
            int h = 3 + Math.round((height - 3) * (max == 0 ? 0 : values[i] / (float) max));
            bar.setBackground(bg(values[i] > 0 ? p.primary : p.border, 4));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(MP, h);
            blp.setMargins(dp(bars > 15 ? 1 : 3), 0, dp(bars > 15 ? 1 : 3), 0);
            col.addView(bar, blp);

            boolean showLabel = bars <= 12 || i % 5 == 0 || i == bars - 1;
            TextView l = tv(showLabel ? labels[i] : "", 9, p.textSec, false);
            l.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams llp = lp(MP, WC);
            llp.topMargin = dp(5);
            col.addView(l, llp);

            row.addView(col, lp(0, WC, 1f));
        }
        return row;
    }

    // ================================================================ حوارات

    private void showWirdDialog(Store.Wird editing) {
        final Dialog d = baseDialog();
        LinearLayout card = dialogCard();

        card.addView(tv(editing == null ? "إضافة ورد" : "تعديل الورد", 18, p.textPri, true));

        cards_label(card, "اسم الورد", 14);
        EditText nameInput = input("مثل: أذكار الصباح، سورة الملك", editing == null ? "" : editing.name);
        card.addView(nameInput);

        cards_label(card, "نوع الورد", 14);
        final String[] kind = {editing == null ? "dhikr" : editing.kind};
        final String[] mode = {editing != null && "hifz".equals(editing.quranMode) ? "hifz" : "read"};

        LinearLayout typeRow = new LinearLayout(this);
        typeRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView bDhikr = tv("ذكر", 13, p.textPri, true);
        TextView bQuran = tv("ورد قرآن", 13, p.textPri, true);
        for (TextView b : new TextView[]{bDhikr, bQuran}) {
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, dp(10), 0, dp(10));
        }
        LinearLayout.LayoutParams t1 = lp(0, WC, 1f);
        t1.setMargins(0, 0, dp(4), 0);
        typeRow.addView(bDhikr, t1);
        LinearLayout.LayoutParams t2 = lp(0, WC, 1f);
        t2.setMargins(dp(4), 0, 0, 0);
        typeRow.addView(bQuran, t2);
        card.addView(typeRow);

        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(0, dp(14), 0, 0);
        card.addView(fields);

        final EditText countInput = input("مثل: 100", editing != null && !editing.isQuran()
                ? String.valueOf(editing.count) : "");
        countInput.setInputType(InputType.TYPE_CLASS_NUMBER);

        final EditText fromInput = input("رقم الصفحة، مثل 562", editing != null && editing.isQuran()
                && editing.fromPage > 0 ? String.valueOf(editing.fromPage) : "1");
        fromInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        final EditText pagesInput = input("مثل: 5", editing != null && editing.isQuran()
                ? String.valueOf(editing.pages()) : "5");
        pagesInput.setInputType(InputType.TYPE_CLASS_NUMBER);

        final TextView surahLabel = tv("", 11.5f, p.accent, true);
        final Runnable updateSurah = () -> {
            int pg = Math.max(1, Math.min(Store.TOTAL_PAGES, parseInt(fromInput, 1)));
            surahLabel.setText("ستبدأ من ص " + pg + " • سورة " + Store.surahNameForPage(pg));
        };
        fromInput.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) {
                if ("quran".equals(kind[0])) updateSurah.run();
            }
        });

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            styleSeg(bDhikr, "dhikr".equals(kind[0]));
            styleSeg(bQuran, "quran".equals(kind[0]));
            for (View reused : new View[]{fromInput, pagesInput, countInput, surahLabel}) {
                if (reused.getParent() instanceof ViewGroup) {
                    ((ViewGroup) reused.getParent()).removeView(reused);
                }
            }
            fields.removeAllViews();
            if ("quran".equals(kind[0])) {
                fields.addView(tv("نوع الختمة", 12, p.textSec, false));

                LinearLayout modeRow = new LinearLayout(this);
                modeRow.setOrientation(LinearLayout.HORIZONTAL);
                final TextView bRead = tv("قراءة", 12.5f, p.textPri, true);
                final TextView bHifz = tv("حفظ", 12.5f, p.textPri, true);
                for (TextView b : new TextView[]{bRead, bHifz}) {
                    b.setGravity(Gravity.CENTER);
                    b.setPadding(0, dp(9), 0, dp(9));
                }
                LinearLayout.LayoutParams m1 = lp(0, WC, 1f);
                m1.setMargins(0, dp(6), dp(4), 0);
                modeRow.addView(bRead, m1);
                LinearLayout.LayoutParams m2 = lp(0, WC, 1f);
                m2.setMargins(dp(4), dp(6), 0, 0);
                modeRow.addView(bHifz, m2);
                final Runnable paintMode = () -> {
                    styleSeg(bRead, "read".equals(mode[0]));
                    styleSeg(bHifz, "hifz".equals(mode[0]));
                };
                bRead.setOnClickListener(v -> { mode[0] = "read"; render[0].run(); });
                bHifz.setOnClickListener(v -> { mode[0] = "hifz"; render[0].run(); });
                paintMode.run();
                fields.addView(modeRow);

                TextView modeHint = tv("read".equals(mode[0])
                                ? "قراءة: تمشي في المصحف صفحةً صفحة"
                                : "حفظ: تثبّت الصفحات الجديدة وتُراجعها",
                        10.5f, p.textSec, false);
                modeHint.setPadding(0, dp(6), 0, dp(10));
                fields.addView(modeHint);

                fields.addView(tv("بداية الورد", 12, p.textSec, false));

                LinearLayout startRow = new LinearLayout(this);
                startRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams flp = lp(0, WC, 1f);
                flp.setMargins(0, dp(6), dp(6), 0);
                startRow.addView(fromInput, flp);

                TextView pickSurah = ghostButton("اختر سورة");
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(108), dp(44));
                plp.setMargins(dp(6), dp(6), 0, 0);
                startRow.addView(pickSurah, plp);
                fields.addView(startRow);

                surahLabel.setPadding(0, dp(7), 0, dp(4));
                fields.addView(surahLabel);
                updateSurah.run();

                pickSurah.setOnClickListener(v -> showSurahPicker(idx -> {
                    int page = Store.pageOfSurah(idx);
                    fromInput.setText(String.valueOf(page));
                    fromInput.setSelection(fromInput.getText().length());
                }));

                fields.addView(tv("عدد الصفحات يوميًا", 12, p.textSec, false));
                LinearLayout.LayoutParams plp2 = new LinearLayout.LayoutParams(MP, WC);
                plp2.topMargin = dp(6);
                fields.addView(pagesInput, plp2);

                TextView hint = tv("لا يتقدّم النطاق إلا بعد تعليم ورد اليوم منجزًا؛ وإن لم تُنجزه يبقى كما هو للغد.",
                        11, p.textSec, false);
                hint.setLineSpacing(dp(2), 1f);
                hint.setPadding(0, dp(10), 0, 0);
                fields.addView(hint);
            } else {
                fields.addView(tv("العدد المطلوب", 12, p.textSec, false));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(MP, WC);
                clp.topMargin = dp(6);
                fields.addView(countInput, clp);
            }
        };
        bDhikr.setOnClickListener(v -> { kind[0] = "dhikr"; render[0].run(); });
        bQuran.setOnClickListener(v -> { kind[0] = "quran"; render[0].run(); });
        render[0].run();

        TextView note = tv("اضغط المربع في القائمة عند انتهاء الورد. الورد يُصفَّر تلقائيًا كل يوم.",
                10.5f, p.textSec, false);
        note.setLineSpacing(dp(3), 1f);
        note.setPadding(0, dp(12), 0, 0);
        card.addView(note);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(18), 0, 0);

        TextView cancel = ghostButton("إلغاء");
        cancel.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams c1 = lp(0, dp(46), 1f);
        c1.setMargins(0, 0, dp(5), 0);
        buttons.addView(cancel, c1);

        TextView save = primaryButton(editing == null ? "إضافة" : "حفظ");
        save.setOnClickListener(v -> {
            String name = nameInput.getText().toString().trim();
            if (name.isEmpty() && "quran".equals(kind[0])) name = "ورد القرآن";
            if (name.isEmpty()) { toast("اكتب اسم الورد"); return; }
            Store.Wird w = editing == null ? new Store.Wird() : editing;
            w.name = name;
            w.kind = kind[0];
            if (w.isQuran()) {
                int from = parseInt(fromInput, 1);
                int ppd = parseInt(pagesInput, 5);
                if (from < 1) from = 1;
                if (from > Store.TOTAL_PAGES) from = Store.TOTAL_PAGES;
                if (ppd < 1) ppd = 1;
                if (ppd > Store.TOTAL_PAGES) ppd = Store.TOTAL_PAGES;

                int oldFrom = editing == null ? -1 : editing.fromPage;
                int oldPpd = editing == null ? -1 : editing.pages();

                w.fromPage = from;
                w.pagesPerDay = ppd;
                w.toPage = 0;
                w.count = 0;
                w.quranMode = mode[0];
                if (from != oldFrom || ppd != oldPpd) {
                    w.extraByDay.clear();
                }
                if (from != oldFrom || ppd != oldPpd || w.startEpochDay <= 0) {
                    // بداية جديدة: لا تتقدّم الصفحات إلا بعد إنجاز اليوم.
                    LocalDate now = LocalDate.now();
                    w.startEpochDay = now.toEpochDay();
                    w.advancedDays = 0;
                    w.rolledToEpochDay = now.toEpochDay() - 1;
                }
            } else {
                int c = parseInt(countInput, 1);
                if (c < 1) c = 1;
                w.count = c;
                w.fromPage = 0;
                w.toPage = 0;
                w.pagesPerDay = 0;
                w.startEpochDay = 0;
                w.quranMode = "read";
                w.extraByDay.clear();
            }
            if (editing == null) {
                w.id = UUID.randomUUID().toString();
                w.createdAt = System.currentTimeMillis();
                if (w.isQuran() && w.startEpochDay <= 0) {
                    w.startEpochDay = LocalDate.now().toEpochDay();
                }
            }
            Store.upsertWird(MainActivity.this, w);
            d.dismiss();
            afterChange();
            toast(editing == null ? "أُضيف الورد ✓" : "تم التعديل ✓");
        });
        LinearLayout.LayoutParams c2 = lp(0, dp(46), 1f);
        c2.setMargins(dp(5), 0, 0, 0);
        buttons.addView(save, c2);
        card.addView(buttons);

        ScrollView sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        sc.addView(card);
        showDialog(d, sc);
        nameInput.requestFocus();
    }

    private void showWirdMenu(Store.Wird w) {
        final Dialog d = baseDialog();
        LinearLayout card = dialogCard();
        TextView title = tv(w.name, 16, p.textPri, true);
        title.setGravity(Gravity.CENTER);
        card.addView(title);
        TextView sub = tv(w.subtitle(), 11.5f, p.textSec, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(6), 0, dp(16));
        card.addView(sub);

        TextView edit = menuRow("تعديل الورد", R.drawable.ic_edit, p.textPri);
        edit.setOnClickListener(v -> { d.dismiss(); showWirdDialog(w); });
        card.addView(edit);

        TextView del = menuRow("حذف الورد", R.drawable.ic_delete, p.danger);
        del.setOnClickListener(v -> {
            d.dismiss();
            confirm("حذف الورد", "سيُحذف «" + w.name + "» وكل سجلات إنجازه.", "حذف", () -> {
                Store.removeWird(this, w.id);
                afterChange();
                toast("تم الحذف");
            });
        });
        card.addView(del);

        TextView cancel = tv("إلغاء", 13, p.textSec, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, dp(14), 0, dp(4));
        cancel.setOnClickListener(v -> d.dismiss());
        card.addView(cancel);

        showDialog(d, card);
    }

    private void showExtraPagesDialog(Store.Wird w) {
        final Dialog d = baseDialog();
        LinearLayout card = dialogCard();
        final LocalDate today = LocalDate.now();

        card.addView(tv("أضفت صفحات زائدة", 17, p.textPri, true));
        TextView sub = tv("أضف عدد الصفحات التي قرأتها فوق ورد اليوم، فيتقدّم ورد الغد تلقائيًا وتُكمل من موضع أبعد.",
                11.5f, p.textSec, false);
        sub.setLineSpacing(dp(3), 1f);
        sub.setPadding(0, dp(6), 0, dp(12));
        card.addView(sub);

        LinearLayout nowCard = new LinearLayout(this);
        nowCard.setOrientation(LinearLayout.VERTICAL);
        nowCard.setBackground(bg(p.primarySoft, 12));
        nowCard.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView now = tv("ورد اليوم: " + w.todayRangeText(), 11.5f, p.textPri, false);
        now.setLineSpacing(dp(2), 1f);
        nowCard.addView(now);
        final boolean doneToday = Store.isDone(this, Store.today(), w.id);
        final int baseTomorrow = Math.min(Store.TOTAL_PAGES + 1,
                w.startPageOn(today.plusDays(1)) + (doneToday ? w.pages() : 0));
        TextView next = tv("ورد الغد يبدأ من ص " + baseTomorrow, 11, p.accent, true);
        next.setPadding(0, dp(5), 0, 0);
        nowCard.addView(next);
        if (!doneToday) {
            TextView pause = tv("لم تُعلّم ورد اليوم منجزًا بعد؛ لذلك يبقى نطاق الغد كما هو حتى تُنجزه.",
                    10, p.textSec, false);
            pause.setLineSpacing(dp(2), 1f);
            pause.setPadding(0, dp(4), 0, 0);
            nowCard.addView(pause);
        }
        card.addView(nowCard);

        cards_label(card, "عدد الصفحات الزائدة", 14);
        final EditText extraInput = input("مثل: 2", "");
        extraInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        card.addView(extraInput);

        final TextView preview = tv("", 11.5f, p.primary, true);
        preview.setPadding(0, dp(10), 0, 0);
        preview.setLineSpacing(dp(3), 1f);
        card.addView(preview);

        Runnable update = () -> {
            int n = Math.max(0, parseInt(extraInput, 0));
            if (n <= 0) {
                preview.setText("اكتب عددًا أكبر من صفر.");
                return;
            }
            int newEnd = Math.min(Store.TOTAL_PAGES, w.endPageOn(today) + n);
            int tomorrow = Math.min(Store.TOTAL_PAGES + 1, baseTomorrow + n);
            preview.setText("ستكون قد قرأت حتى ص " + newEnd
                    + "، ويبدأ ورد الغد من ص " + tomorrow + " بدلًا من ص "
                    + baseTomorrow + ".");
        };
        extraInput.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) { update.run(); }
        });
        update.run();

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(18), 0, 0);

        TextView cancel = ghostButton("إلغاء");
        cancel.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams c1 = lp(0, dp(46), 1f);
        c1.setMargins(0, 0, dp(5), 0);
        buttons.addView(cancel, c1);

        TextView save = primaryButton("إضافة");
        save.setOnClickListener(v -> {
            int n = parseInt(extraInput, 0);
            if (n < 1) { toast("اكتب عدد الصفحات"); return; }
            if (n > Store.TOTAL_PAGES) n = Store.TOTAL_PAGES;
            w.addExtraPages(n);
            Store.upsertWird(MainActivity.this, w);
            d.dismiss();
            afterChange();
            String word = n == 1 ? "صفحة واحدة" : n == 2 ? "صفحتان" : (n <= 10 ? n + " صفحات" : n + " صفحة");
            toast("تمت إضافة " + word + " إلى تقدمك ✓");
        });
        LinearLayout.LayoutParams c2 = lp(0, dp(46), 1f);
        c2.setMargins(dp(5), 0, 0, 0);
        buttons.addView(save, c2);
        card.addView(buttons);

        showDialog(d, card);
        extraInput.requestFocus();
    }

    private void showTimeDialog() {
        final Dialog d = baseDialog();
        LinearLayout card = dialogCard();
        card.addView(tv("وقت التذكير", 18, p.textPri, true));
        TextView sub = tv("سيُطلق منبه كامل الشاشة بصوت واهتزاز يوميًا في هذا الوقت.", 12, p.textSec, false);
        sub.setPadding(0, dp(6), 0, dp(16));
        card.addView(sub);

        LinearLayout pickers = new LinearLayout(this);
        pickers.setOrientation(LinearLayout.HORIZONTAL);
        pickers.setGravity(Gravity.CENTER);

        final NumberPicker hourPicker = picker(1, 12, 6, null);
        final NumberPicker minPicker = picker(0, 59, 0, v -> (v < 10 ? "0" : "") + v);
        final NumberPicker ampmPicker = picker(0, 1, 0, null);
        ampmPicker.setDisplayedValues(new String[]{"ص", "م"});

        pickers.addView(pickerColumn("الساعة", hourPicker), lp(0, WC, 1f));
        pickers.addView(pickerColumn("الدقيقة", minPicker), lp(0, WC, 1f));
        pickers.addView(pickerColumn("ص/م", ampmPicker), lp(0, WC, 1f));
        card.addView(pickers);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(18), 0, 0);

        TextView cancel = ghostButton("إلغاء");
        cancel.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams c1 = lp(0, dp(46), 1f);
        c1.setMargins(0, 0, dp(5), 0);
        buttons.addView(cancel, c1);

        TextView save = primaryButton("حفظ");
        save.setOnClickListener(v -> {
            int h12 = hourPicker.getValue();
            int hour = (h12 % 12) + (ampmPicker.getValue() == 1 ? 12 : 0);
            int minute = minPicker.getValue();
            List<Store.Reminder> list = Store.reminders(this);
            for (Store.Reminder r : list) {
                if (r.hour == hour && r.minute == minute) {
                    toast("هذا الوقت مضاف مسبقًا");
                    return;
                }
            }
            Store.Reminder r = new Store.Reminder();
            r.id = UUID.randomUUID().toString();
            r.hour = hour;
            r.minute = minute;
            r.enabled = true;
            list.add(r);
            Store.saveReminders(this, list);
            Notifier.scheduleAll(this);
            d.dismiss();
            refresh();
            toast("أُضيف التذكير ✓");
        });
        LinearLayout.LayoutParams c2 = lp(0, dp(46), 1f);
        c2.setMargins(dp(5), 0, 0, 0);
        buttons.addView(save, c2);
        card.addView(buttons);

        showDialog(d, card);
    }

    private void showSurahPicker(java.util.function.IntConsumer onPick) {
        final Dialog d = baseDialog();
        LinearLayout card = dialogCard();
        card.addView(tv("اختر السورة", 17, p.textPri, true));
        TextView sub = tv("سيُضبط بداية الورد على أول صفحة من السورة.", 11, p.textSec, false);
        sub.setPadding(0, dp(4), 0, dp(10));
        card.addView(sub);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < Store.SURAH_NAMES.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(10), dp(10), dp(10));
            row.setBackground(bg(i % 2 == 0 ? p.bgAlt : p.card, 10));

            TextView n = tv((i + 1) + ". " + Store.SURAH_NAMES[i], 13.5f, p.textPri, false);
            row.addView(n, lp(0, WC, 1f));
            row.addView(tv("ص " + Store.SURAH_START[i], 11, p.textSec, false));

            row.setOnClickListener(v -> { d.dismiss(); onPick.accept(idx); });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(MP, WC);
            rlp.bottomMargin = dp(3);
            list.addView(row, rlp);
        }
        sv.addView(list);
        card.addView(sv, new LinearLayout.LayoutParams(MP, dp(380)));
        showDialog(d, card);
    }

    private void showHijriDialog() {
        final Dialog d = baseDialog();
        LinearLayout card = dialogCard();
        card.addView(tv("تعديل التاريخ الهجري", 17, p.textPri, true));
        TextView sub = tv("التاريخ الهجري حسابي وقد يفرق يومًا أو يومين عن تقويم أم القرى. اختر التعديل الذي يوافق تقويمك.",
                11.5f, p.textSec, false);
        sub.setLineSpacing(dp(3), 1f);
        sub.setPadding(0, dp(6), 0, dp(10));
        card.addView(sub);

        final int[] off = {Store.hijriOffset(this)};

        LinearLayout previewCard = new LinearLayout(this);
        previewCard.setOrientation(LinearLayout.VERTICAL);
        previewCard.setGravity(Gravity.CENTER);
        previewCard.setBackground(bg(p.primarySoft, 12));
        previewCard.setPadding(dp(10), dp(10), dp(10), dp(10));

        final TextView preview = tv("", 15, p.primary, true);
        preview.setGravity(Gravity.CENTER);
        previewCard.addView(preview);
        final TextView previewGreg = tv("", 10.5f, p.textSec, false);
        previewGreg.setGravity(Gravity.CENTER);
        previewGreg.setPadding(0, dp(4), 0, 0);
        previewCard.addView(previewGreg);

        LinearLayout stepper = new LinearLayout(this);
        stepper.setOrientation(LinearLayout.HORIZONTAL);
        stepper.setGravity(Gravity.CENTER_VERTICAL);

        final TextView minus = tv("−", 26, p.primary, true);
        minus.setGravity(Gravity.CENTER);
        minus.setBackground(bg(p.primarySoft, 14));
        final TextView plus = tv("+", 26, p.primary, true);
        plus.setGravity(Gravity.CENTER);
        plus.setBackground(bg(p.primarySoft, 14));
        final TextView valueLabel = tv("", 14, p.textPri, true);
        valueLabel.setGravity(Gravity.CENTER);

        stepper.addView(minus, lp(dp(52), dp(52)));
        stepper.addView(valueLabel, lp(0, WC, 1f));
        stepper.addView(plus, lp(dp(52), dp(52)));

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            int v = off[0];
            String label;
            if (v == 0) {
                label = "بدون تعديل";
            } else {
                int n = Math.abs(v);
                label = (v > 0 ? "تقديم " : "تأخير ")
                        + (n == 1 ? "يوم واحد" : n == 2 ? "يومين" : n + " أيام");
            }
            valueLabel.setText(label);
            preview.setText(Store.hijri(LocalDate.now(), v));
            previewGreg.setText(Store.gregorian(LocalDate.now())
                    + (v == 0 ? "" : "  (بفارق " + v + " يوم)"));
            minus.setAlpha(v > -3 ? 1f : 0.35f);
            plus.setAlpha(v < 3 ? 1f : 0.35f);
        };
        minus.setOnClickListener(v -> { if (off[0] > -3) { off[0]--; render[0].run(); } });
        plus.setOnClickListener(v -> { if (off[0] < 3) { off[0]++; render[0].run(); } });
        render[0].run();

        card.addView(stepper, lpm(MP, WC, 0, dp(14), 0, 0));
        card.addView(previewCard, lpm(MP, WC, 0, dp(14), 0, 0));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(16), 0, 0);

        TextView cancel = ghostButton("إلغاء");
        cancel.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams c1 = lp(0, dp(44), 1f);
        c1.setMargins(0, 0, dp(5), 0);
        buttons.addView(cancel, c1);

        TextView save = primaryButton("حفظ");
        save.setOnClickListener(v -> {
            Store.setHijriOffset(this, off[0]);
            d.dismiss();
            refresh();
            toast("تم تعديل التاريخ الهجري");
        });
        LinearLayout.LayoutParams c2 = lp(0, dp(44), 1f);
        c2.setMargins(dp(5), 0, 0, 0);
        buttons.addView(save, c2);
        card.addView(buttons);

        showDialog(d, card);
    }

    // ================================================================ الاحتفال بالسلسلة

    private void showCelebration() {
        final Dialog d = baseDialog();
        d.setCanceledOnTouchOutside(true);

        FrameLayout wrap = new FrameLayout(this);
        ConfettiView confetti = new ConfettiView(this);
        wrap.addView(confetti, new FrameLayout.LayoutParams(MP, MP));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(24), dp(30), dp(24), dp(24));
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1A7D4D, 0xFF0A4A2E});
        grad.setCornerRadius(dp(28));
        card.setBackground(grad);
        card.setElevation(dp(12));

        TextView fire = tv("🔥", 64, Color.WHITE, false);
        fire.setGravity(Gravity.CENTER);
        card.addView(fire);

        int flame = Math.max(0, Store.flame(this));
        TextView num = tv(String.valueOf(flame), 52, 0xFFFFD166, true);
        num.setGravity(Gravity.CENTER);
        num.setPadding(0, dp(2), 0, 0);
        card.addView(num);

        TextView streakLabel = tv("السلسلة", 15, Color.WHITE, true);
        streakLabel.setGravity(Gravity.CENTER);
        card.addView(streakLabel);

        TextView done = tv("ما شاء الله! أتممت أوراد اليوم كاملة", 17, Color.WHITE, true);
        done.setGravity(Gravity.CENTER);
        done.setPadding(0, dp(22), 0, 0);
        card.addView(done);

        int total = Store.total(this);
        TextView sub = tv("أنجزت " + total + " من " + total + " — " +
                "حافظ على السلسلة، فهي تزيد بإتمامك كل يوم.", 12, 0xD9FFFFFF, false);
        sub.setGravity(Gravity.CENTER);
        sub.setLineSpacing(dp(3), 1f);
        sub.setPadding(dp(6), dp(8), dp(6), 0);
        card.addView(sub);

        // شريط مكتمل
        LinearLayout track = new LinearLayout(this);
        track.setBackground(bg(0x40FFFFFF, 6));
        View fill = new View(this);
        fill.setBackground(bg(0xFFFFD166, 6));
        track.addView(fill, lp(MP, dp(9)));
        card.addView(track, lpm(MP, dp(9), 0, dp(22), 0, 0));

        TextView btn = tv("الحمد لله، واصل غدًا", 14.5f, 0xFF0A4A2E, true);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(bg(Color.WHITE, 15));
        btn.setOnClickListener(v -> d.dismiss());
        card.addView(btn, lpm(MP, dp(50), 0, dp(24), 0, 0));

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(MP, WC, Gravity.CENTER);
        clp.setMargins(dp(22), 0, dp(22), 0);
        wrap.addView(card, clp);

        d.setContentView(wrap);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.45f);
        }
        d.setOnDismissListener(x -> {
            confetti.stop();
            releaseCelebrationSound();
        });
        d.show();
        if (w != null) {
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels),
                    (int) (getResources().getDisplayMetrics().heightPixels));
        }
        Notifier.refreshOngoing(this);
        if (Store.isOngoing(this)) WirdService.start(this);
        playCelebrationSound();
        try {
            android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                long[] pattern = {0, 45, 60, 45, 60, 140};
                if (Build.VERSION.SDK_INT >= 26) {
                    v.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1));
                } else {
                    v.vibrate(pattern, -1);
                }
            }
        } catch (Exception ignored) {}
    }

    // ================================================================ خطوات الاستقرار

    private void maybeShowOnboarding() {
        if (Store.onboardingDone(this)) return;
        showOnboarding(true);
    }

    private void showOnboarding(boolean firstTime) {
        final Dialog d = baseDialog();
        d.setCanceledOnTouchOutside(!firstTime);
        LinearLayout card = dialogCard();

        card.addView(tv("خطوات الاستقرار على هاتفك", 18, p.textPri, true));
        TextView sub = tv("دقيقة واحدة تضمن أن تصلك المنبهات ولا يوقفها النظام — " +
                "خصوصًا على شاومي وأوبو وفيفو وسامسونج.", 11.5f, p.textSec, false);
        sub.setLineSpacing(dp(3), 1f);
        sub.setPadding(0, dp(6), 0, dp(12));
        card.addView(sub);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout steps = new LinearLayout(this);
        steps.setOrientation(LinearLayout.VERTICAL);

        boolean notifOk = notificationsAllowed();
        steps.addView(onboardRow("🔔", "السماح بالإشعارات",
                notifOk ? "ممنوح ✓ — الإشعار الدائم سيعمل" : "ضروري لظهور الإشعار الدائم والتذكيرات",
                notifOk ? null : "السماح",
                notifOk ? null : this::askNotificationPermission));

        boolean batteryOk = isBatteryExempt();
        steps.addView(onboardRow("🔋", "إلغاء قيود البطارية",
                batteryOk ? "غير مقيّد ✓" : "حتى لا يوقف النظام المنبهات في الخلفية",
                batteryOk ? null : "فتح",
                batteryOk ? null : this::openBatterySettings));

        steps.addView(onboardRow("🚀", "التشغيل التلقائي",
                "افتح إعدادات الشركة المصنّعة واسمح لـ«وردي» بالعمل تلقائيًا",
                "فتح", this::openAutostartSettings));

        boolean exactOk = Notifier.canExact(this);
        steps.addView(onboardRow("⏰", "التنبيهات الدقيقة",
                exactOk ? "ممنوحة ✓ — المنبه يصل في وقته" : "لضمان وصول المنبه في الدقيقة المحددة",
                exactOk ? null : "السماح",
                exactOk ? null : this::openExactAlarmSettings));

        steps.addView(onboardRow("🔥", "الإشعار الدائم",
                Store.isOngoing(this) ? "مفعّل ✓ — النسبة والسلسلة تظهر دائمًا"
                        : "نسبة الإنجاز وعدّاد السلسلة يظهران دائمًا",
                Store.isOngoing(this) ? null : "تفعيل",
                Store.isOngoing(this) ? null : () -> {
                    Store.setOngoing(this, true);
                    WirdService.start(this);
                    Notifier.refreshOngoing(this);
                    toast("فُعّل الإشعار الدائم ✓");
                }));

        steps.addView(onboardRow("🔁", "تذكيرات متزايدة",
                Store.isAutoReminders(this) ? "مفعّلة ✓ — ٤س ← ٣ ← ٢ ← كل ساعة"
                        : "تذكيرات تلقائية تتزايد خلال اليوم",
                Store.isAutoReminders(this) ? null : "تفعيل",
                Store.isAutoReminders(this) ? null : () -> {
                    Store.setAutoReminders(this, true);
                    Notifier.scheduleAll(this);
                    toast("فُعّلت التذكيرات المتزايدة ✓");
                }));

        sv.addView(steps);
        card.addView(sv, new LinearLayout.LayoutParams(MP, dp(330)));

        TextView start = primaryButton(firstTime ? "تم، ابدأ وردي" : "إغلاق");
        start.setOnClickListener(v -> {
            Store.setOnboardingDone(this);
            d.dismiss();
            refresh();
        });
        card.addView(start, lpm(MP, dp(48), 0, dp(16), 0, 0));

        if (firstTime) {
            TextView later = tv("سأفعلها لاحقًا", 11.5f, p.textSec, false);
            later.setGravity(Gravity.CENTER);
            later.setPadding(0, dp(12), 0, 0);
            later.setOnClickListener(v -> {
                Store.setOnboardingDone(this);
                d.dismiss();
            });
            card.addView(later);
        }

        showDialog(d, card);
        if (firstTime) Store.setOnboardingDone(this);
    }

    private View onboardRow(String emoji, String title, String desc,
                            String action, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
        row.setBackground(bg(p.bgAlt, 12));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(MP, WC);
        rlp.bottomMargin = dp(8);
        row.setLayoutParams(rlp);

        TextView ic = tv(emoji, 19, p.textPri, false);
        ic.setGravity(Gravity.CENTER);
        row.addView(ic, lpm(dp(34), dp(34), 0, 0, dp(8), 0));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(tv(title, 12.5f, p.textPri, true));
        TextView dd = tv(desc, 10.5f, p.textSec, false);
        dd.setLineSpacing(dp(2), 1f);
        dd.setPadding(0, dp(3), 0, 0);
        texts.addView(dd);
        row.addView(texts, lp(0, WC, 1f));

        if (action != null && onClick != null) {
            TextView b = tv(action, 10.5f, p.primary, true);
            b.setPadding(dp(9), dp(6), dp(9), dp(6));
            b.setBackground(bg(p.primarySoft, 9));
            b.setOnClickListener(v -> {
                onClick.run();
                try { dRefreshLater(); } catch (Exception ignored) {}
            });
            LinearLayout.LayoutParams blp = lp(WC, WC);
            blp.setMargins(dp(6), 0, 0, 0);
            row.addView(b, blp);
        }
        return row;
    }

    /** تأخير بسيط لإعادة رسم شاشة الإعدادات بعد تغيير الإعداد. */
    private void dRefreshLater() {
        content.postDelayed(() -> {
            if (tab == 1) refresh();
        }, 400);
    }

    private void confirm(String title, String msg, String positive, Runnable onYes) {
        final Dialog d = baseDialog();
        LinearLayout card = dialogCard();
        card.addView(tv(title, 17, p.textPri, true));
        TextView m = tv(msg, 12.5f, p.textSec, false);
        m.setLineSpacing(dp(3), 1f);
        m.setPadding(0, dp(8), 0, dp(18));
        card.addView(m);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);

        TextView cancel = ghostButton("إلغاء");
        cancel.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams c1 = lp(0, dp(44), 1f);
        c1.setMargins(0, 0, dp(5), 0);
        buttons.addView(cancel, c1);

        TextView ok = new TextView(this);
        ok.setText(positive);
        ok.setTextSize(13);
        ok.setTypeface(Typeface.DEFAULT_BOLD);
        ok.setTextColor(Color.WHITE);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(bg(p.danger, 12));
        ok.setOnClickListener(v -> { d.dismiss(); onYes.run(); });
        LinearLayout.LayoutParams c2 = lp(0, dp(44), 1f);
        c2.setMargins(dp(5), 0, 0, 0);
        buttons.addView(ok, c2);

        card.addView(buttons);
        showDialog(d, card);
    }

    // ================================================================ أدوات الواجهة

    private LinearLayout page() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        col.setPadding(dp(16), dp(10), dp(16), dp(28));
        return col;
    }

    private View headerBlock(String title, String sub) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(0, dp(8), 0, 0);
        c.addView(tv(title, 26, p.textPri, true));
        TextView s = tv(sub, 12, p.textSec, false);
        s.setPadding(0, dp(4), 0, 0);
        c.addView(s);
        return c;
    }

    private View sectionTitle(String title, String trailing) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(10));
        row.addView(tv(title, 15, p.textPri, true), lp(0, WC, 1f));
        if (trailing != null && !trailing.isEmpty()) {
            TextView t = tv(trailing, 12, p.primary, true);
            t.setBackground(bg(p.primarySoft, 10));
            t.setPadding(dp(9), dp(3), dp(9), dp(3));
            row.addView(t);
        }
        return row;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(p.border);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(MP, Math.max(1, dp(0.7f)));
        vp.topMargin = dp(10);
        vp.bottomMargin = dp(10);
        v.setLayoutParams(vp);
        return v;
    }

    private View settingRow(String title, String status, String action, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(tv(title, 13, p.textPri, true));
        TextView s = tv(status, 11, p.textSec, false);
        s.setPadding(0, dp(3), 0, 0);
        texts.addView(s);
        row.addView(texts, lp(0, WC, 1f));
        if (action != null) {
            TextView b = tv(action, 11.5f, p.primary, true);
            b.setPadding(dp(12), dp(7), dp(12), dp(7));
            b.setBackground(bg(p.primarySoft, 10));
            b.setOnClickListener(v -> onClick.run());
            row.addView(b);
        }
        return row;
    }

    private LinearLayout rowWithSwitch(String title, String sub, boolean checked,
                                       OnToggle listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(tv(title, 14, p.textPri, true));
        TextView s = tv(sub, 11, p.textSec, false);
        s.setPadding(0, dp(4), 0, 0);
        s.setLineSpacing(dp(2), 1f);
        texts.addView(s);
        row.addView(texts, lp(0, WC, 1f));
        LinearLayout.LayoutParams slp = lp(dp(50), dp(28));
        slp.setMargins(dp(10), 0, 0, 0);
        row.addView(toggleSwitch(checked, listener), slp);
        return row;
    }

    private View toggleSwitch(boolean checked, OnToggle listener) {
        final boolean[] state = {checked};
        final FrameLayout track = new FrameLayout(this);
        track.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        track.setLayoutParams(new LinearLayout.LayoutParams(dp(50), dp(28)));

        final View thumb = new View(this);
        FrameLayout.LayoutParams thp = new FrameLayout.LayoutParams(dp(22), dp(22));
        thp.gravity = Gravity.CENTER_VERTICAL | (checked ? Gravity.END : Gravity.START);
        thp.setMargins(dp(3), 0, dp(3), 0);
        thumb.setLayoutParams(thp);
        thumb.setBackground(bg(Color.WHITE, 11));
        track.addView(thumb);

        final Runnable render = () -> {
            track.setBackground(bg(state[0] ? p.primary : p.border, 14));
            FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) thumb.getLayoutParams();
            flp.gravity = Gravity.CENTER_VERTICAL | (state[0] ? Gravity.END : Gravity.START);
            thumb.setLayoutParams(flp);
        };
        render.run();
        track.setOnClickListener(v -> {
            state[0] = !state[0];
            render.run();
            listener.onChange(state[0]);
        });
        return track;
    }

    private TextView menuRow(String label, int icon, int color) {
        TextView t = tv("  " + label, 13.5f, color, true);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        t.setCompoundDrawableTintList(ColorStateList.valueOf(color));
        t.setPadding(dp(14), dp(13), dp(14), dp(13));
        t.setBackground(bg(p.bgAlt, 12));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(MP, WC);
        mlp.bottomMargin = dp(8);
        t.setLayoutParams(mlp);
        return t;
    }

    private void styleSeg(TextView v, boolean sel) {
        v.setBackground(bg(sel ? p.primary : p.bgAlt, 12));
        v.setTextColor(sel ? Color.WHITE : p.textPri);
        v.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    private void cards_label(LinearLayout parent, String text, float top) {
        TextView t = tv(text, 12, p.textSec, false);
        t.setPadding(0, dp(top), 0, dp(6));
        parent.addView(t);
    }

    private EditText input(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(15);
        e.setTextColor(p.textPri);
        e.setHintTextColor(0x99807F75);
        e.setBackground(bg(p.inputBg, 13));
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        e.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        e.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        e.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MP, WC);
        lp.topMargin = dp(2);
        lp.bottomMargin = dp(12);
        e.setLayoutParams(lp);
        return e;
    }

    private TextView primaryButton(String text) {
        TextView b = tv(text, 14, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(bg(p.primary, 13));
        b.setPadding(0, dp(12), 0, dp(12));
        return b;
    }

    private TextView ghostButton(String text) {
        TextView b = tv(text, 12.5f, p.primary, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(bg(p.primarySoft, 12));
        b.setPadding(0, dp(11), 0, dp(11));
        return b;
    }

    private ImageView iconButton(int res, int tint, int bgColor) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(res);
        iv.setColorFilter(tint);
        if (bgColor != 0) iv.setBackground(bg(bgColor, 13));
        iv.setPadding(dp(9), dp(9), dp(9), dp(9));
        return iv;
    }

    private LinearLayout card(int color, int pad) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(bg(color, 18));
        l.setPadding(dp(pad), dp(pad), dp(pad), dp(pad));
        l.setElevation(dp(1));
        return l;
    }

    private NumberPicker picker(int min, int max, int value, NumberPicker.Formatter formatter) {
        NumberPicker np = new NumberPicker(this);
        np.setMinValue(min);
        np.setMaxValue(max);
        np.setValue(value);
        np.setWrapSelectorWheel(true);
        if (formatter != null) np.setFormatter(formatter);
        np.setBackgroundColor(Color.TRANSPARENT);
        for (int i = 0; i < np.getChildCount(); i++) {
            View ch = np.getChildAt(i);
            if (ch instanceof EditText) {
                EditText et = (EditText) ch;
                et.setTextColor(p.textPri);
                et.setTextSize(17);
                et.setBackgroundColor(Color.TRANSPARENT);
            }
        }
        return np;
    }

    private View pickerColumn(String label, NumberPicker np) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        TextView t = tv(label, 11, p.textSec, false);
        t.setGravity(Gravity.CENTER);
        col.addView(t);
        col.addView(np, new LinearLayout.LayoutParams(MP, dp(130)));
        return col;
    }

    private Dialog baseDialog() {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setCanceledOnTouchOutside(true);
        return d;
    }

    private LinearLayout dialogCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(bg(p.card, 22));
        card.setPadding(dp(20), dp(20), dp(20), dp(18));
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return card;
    }

    private void showDialog(Dialog d, View contentView) {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
        wrap.addView(contentView, new FrameLayout.LayoutParams(MP, WC));
        d.setContentView(wrap);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.55f);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        d.show();
        if (w != null) {
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.93f), WC);
        }
    }

    // ================================================================ أدوات عامة

    private int dp(float v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    private GradientDrawable bg(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private GradientDrawable bgStroke(int color, int strokeWidth, int strokeColor, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (strokeWidth > 0) g.setStroke(dp(strokeWidth), strokeColor);
        return g;
    }

    private TextView tv(CharSequence text, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        t.setIncludeFontPadding(false);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        return t;
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    private LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    private LinearLayout.LayoutParams lpm(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams x = new LinearLayout.LayoutParams(w, h);
        x.setMargins(dp(l), dp(t), dp(r), dp(b));
        return x;
    }

    private int parseInt(EditText e, int def) {
        try {
            String s = e.getText().toString().replaceAll("[^0-9]", "");
            if (s.isEmpty()) return def;
            return Integer.parseInt(s);
        } catch (Exception ex) {
            return def;
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ================================================================ الصلاحيات والبيانات

    private boolean notificationsAllowed() {
        if (Build.VERSION.SDK_INT < 33) return true;
        return checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isBatteryExempt() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Exception e) {
            return true;
        }
    }

    private void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
                return;
            } catch (Exception ignored) {}
        }
        toast("غير مطلوب على هذا الإصدار");
    }

    private void openBatterySettings() {
        // نفتح قائمة تحسين البطارية مباشرة بدل طلب الإعفاء التلقائي،
        // كي لا نطلب صلاحية REQUEST_IGNORE_BATTERY_OPTIMIZATIONS.
        try {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            toast("اختر «وردي» ثم «غير مقيّد»");
        } catch (Exception e) {
            toast("افتح إعدادات البطارية واختر «بدون قيود»");
        }
    }

    /** فتح شاشة التشغيل التلقائي حسب الشركة المصنّعة، مع بدائل آمنة. */
    private void openAutostartSettings() {
        String[][] candidates = {
                {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
                {"com.oplus.safecenter", "com.oplus.safecenter.startupapp.StartupAppListActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"},
                {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
                {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"},
                {"com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"},
                {"com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
                {"com.letv.android.letvsafe", "com.letv.android.letvsafe.AutobootManageActivity"}
        };
        for (String[] c : candidates) {
            try {
                Intent i = new Intent();
                i.setComponent(new android.content.ComponentName(c[0], c[1]));
                startActivity(i);
                return;
            } catch (Exception ignored) {}
        }
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
            toast("ابحث عن «التشغيل التلقائي» أو «البدء التلقائي» وفعّله");
        } catch (Exception e) {
            toast("افتح إعدادات النظام واسمح لوردي بالتشغيل التلقائي");
        }
    }

    private void exportData() {
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, "wirdi-backup.json");
            startActivityForResult(i, REQ_EXPORT);
        } catch (Exception e) {
            toast("تعذر فتح مدير الملفات");
        }
    }

    private void importData() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_IMPORT);
        } catch (Exception e) {
            toast("تعذر فتح مدير الملفات");
        }
    }
}
