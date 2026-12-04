package com.wirdi.daily;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** تخزين محلي بسيط ومتزامن: لا قواعد بيانات ولا انتظار. */
public final class Store {

    private static final String PREFS = "wirdi_v1";
    private static final String K_WIRDS = "wirds";
    private static final String K_DONE = "completions";
    private static final String K_REMINDERS = "reminders";
    private static final String K_DARK = "dark";
    private static final String K_ONGOING = "ongoing";
    private static final String K_MIDNIGHT = "midnight";
    private static final String K_HINT = "hint_seen";
    private static final String K_HIJRI = "hijri_offset";
    private static final String K_ONBOARD = "onboarding_done";
    private static final String K_AUTO = "auto_reminders";
    private static final String K_FLAME = "flame";
    private static final String K_FLAME_DAY = "flame_day";
    private static final String K_SYNC = "sync_enabled";
    private static final String K_SYNC_TOKEN = "sync_token";
    private static final String K_PHONE_ID = "phone_id";
    private static final String K_DESKTOP = "desktop_name";

    private Store() {}

    public static final int TOTAL_PAGES = 604;

    /** أسماء سور القرآن بالترتيب. */
    public static final String[] SURAH_NAMES = {
            "الفاتحة", "البقرة", "آل عمران", "النساء", "المائدة", "الأنعام", "الأعراف",
            "الأنفال", "التوبة", "يونس", "هود", "يوسف", "الرعد", "إبراهيم", "الحجر",
            "النحل", "الإسراء", "الكهف", "مريم", "طه", "الأنبياء", "الحج", "المؤمنون",
            "النور", "الفرقان", "الشعراء", "النمل", "القصص", "العنكبوت", "الروم", "لقمان",
            "السجدة", "الأحزاب", "سبأ", "فاطر", "يس", "الصافات", "ص", "الزمر", "غافر",
            "فصلت", "الشورى", "الزخرف", "الدخان", "الجاثية", "الأحقاف", "محمد", "الفتح",
            "الحجرات", "ق", "الذاريات", "الطور", "النجم", "القمر", "الرحمن", "الواقعة",
            "الحديد", "المجادلة", "الحشر", "الممتحنة", "الصف", "الجمعة", "المنافقون",
            "التغابن", "الطلاق", "التحريم", "الملك", "القلم", "الحاقة", "المعارج", "نوح",
            "الجن", "المزمل", "المدثر", "القيامة", "الإنسان", "المرسلات", "النبأ",
            "النازعات", "عبس", "التكوير", "الانفطار", "المطففين", "الانشقاق", "البروج",
            "الطارق", "الأعلى", "الغاشية", "الفجر", "البلد", "الشمس", "الليل", "الضحى",
            "الشرح", "التين", "العلق", "القدر", "البينة", "الزلزلة", "العاديات", "القارعة",
            "التكاثر", "العصر", "الهمزة", "الفيل", "قريش", "الماعون", "الكوثر",
            "الكافرون", "النصر", "المسد", "الإخلاص", "الفلق", "الناس"
    };

    /** أول صفحة لكل سورة في مصحف المدينة (604 صفحات). */
    public static final int[] SURAH_START = {
            1, 2, 50, 77, 106, 128, 151, 177, 187, 208, 221, 235, 249, 255, 262, 267,
            282, 293, 305, 312, 322, 332, 342, 350, 359, 367, 377, 385, 396, 404, 411,
            415, 418, 428, 434, 440, 446, 453, 458, 467, 477, 483, 489, 496, 499, 502,
            507, 511, 515, 518, 520, 523, 526, 528, 531, 534, 537, 542, 545, 549, 551,
            553, 554, 556, 558, 560, 562, 564, 566, 568, 570, 572, 574, 575, 577, 578,
            580, 582, 583, 585, 586, 587, 587, 589, 590, 591, 591, 592, 593, 594, 595,
            595, 596, 596, 597, 597, 598, 598, 599, 599, 600, 600, 601, 601, 601, 602,
            602, 602, 603, 603, 603, 604, 604, 604
    };

    /** رقم السورة (0..113) التي تقع فيها الصفحة. */
    public static int surahIndexForPage(int page) {
        if (page < 1) page = 1;
        if (page > TOTAL_PAGES) page = TOTAL_PAGES;
        int idx = 0;
        for (int i = 1; i < SURAH_START.length; i++) {
            if (SURAH_START[i] <= page) idx = i;
        }
        return idx;
    }

    public static String surahNameForPage(int page) {
        return SURAH_NAMES[surahIndexForPage(page)];
    }

    public static int pageOfSurah(int index) {
        if (index < 0) index = 0;
        if (index >= SURAH_START.length) index = SURAH_START.length - 1;
        return SURAH_START[index];
    }

    static long epochDayOf(long millis) {
        if (millis <= 0) return LocalDate.now().toEpochDay();
        return java.time.Instant.ofEpochMilli(millis)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay();
    }

    public static class Wird {
        public String id = "";
        public String name = "";
        public String kind = "dhikr"; // dhikr | quran
        public int count = 1;
        public int fromPage = 0;     // أول صفحة في الخطة
        public int toPage = 0;       // يُحفظ للتوافق مع النسخ القديمة فقط
        public int pagesPerDay = 0;  // عدد الصفحات اليومية
        public long startEpochDay = 0L;
        public long createdAt = 0L;
        public String quranMode = "read"; // read = قراءة | hifz = حفظ
        /** عدد الأيام التي تقدّمت فيها الخطة فعليًا (تُزاد فقط بعد إنجاز الورد). */
        public int advancedDays = -1;
        /** آخر يوم حُسبت إنجازاته في التقدّم (نمنع العدّ المزدوج). */
        public long rolledToEpochDay = 0L;
        /** صفحات زائدة قرأها المستخدم في يوم معيّن؛ تؤثر في الأيام التالية فقط. */
        public final java.util.TreeMap<Long, Integer> extraByDay = new java.util.TreeMap<>();

        public boolean isQuran() { return "quran".equals(kind); }

        public boolean isHifz() { return isQuran() && "hifz".equals(quranMode); }

        public String modeLabel() { return isHifz() ? "حفظ" : "قراءة"; }

        /** مجموع الصفحات الزائدة التي تسبق اليوم المطلوب. */
        public int extraPagesOn(LocalDate d) {
            int sum = 0;
            for (Integer v : extraByDay.headMap(d.toEpochDay(), false).values()) {
                if (v != null) sum += v;
            }
            return sum;
        }

        public int totalExtra() {
            int sum = 0;
            for (Integer v : extraByDay.values()) if (v != null) sum += v;
            return sum;
        }

        /** إضافة صفحات قرأتها زيادة اليوم، فتتقدّم أيام الغد وتختصر الطريق. */
        public void addExtraPages(int n) {
            if (!isQuran() || n <= 0) return;
            long today = LocalDate.now().toEpochDay();
            Integer old = extraByDay.get(today);
            int v = (old == null ? 0 : old) + n;
            extraByDay.put(today, Math.min(TOTAL_PAGES, v));
        }

        public int pages() {
            if (!isQuran()) return 0;
            int a = fromPage <= 0 ? 1 : fromPage;
            if (pagesPerDay > 0) return Math.min(pagesPerDay, TOTAL_PAGES);
            int b = toPage < a ? a : toPage;
            return Math.max(1, Math.min(TOTAL_PAGES, b - a + 1));
        }

        private long baseDay() {
            return startEpochDay > 0 ? startEpochDay : epochDayOf(createdAt);
        }

        public long planDay(LocalDate d) {
            if (advancedDays >= 0) return advancedDays;
            return Math.max(0, d.toEpochDay() - baseDay());
        }

        /** أول صفحة مطلوبة في يوم معيّن (605 تعني أن الخطة انتهت). */
        public int startPageOn(LocalDate d) {
            if (!isQuran()) return 0;
            long first = fromPage <= 0 ? 1 : fromPage;
            long p = first + planDay(d) * pages() + extraPagesOn(d);
            return p > TOTAL_PAGES ? TOTAL_PAGES + 1 : (int) p;
        }

        public int endPageOn(LocalDate d) {
            int s = startPageOn(d);
            if (s > TOTAL_PAGES) return TOTAL_PAGES;
            return Math.min(TOTAL_PAGES, s + pages() - 1);
        }

        public boolean finishedOn(LocalDate d) {
            return isQuran() && startPageOn(d) > TOTAL_PAGES;
        }

        public int khatmahPercentOn(LocalDate d) {
            if (!isQuran()) return 0;
            if (finishedOn(d)) return 100;
            return Math.min(100, Math.round(endPageOn(d) * 100f / TOTAL_PAGES));
        }

        /** «من ص 5 إلى ص 9 • سورة البقرة» */
        public String todayRangeText() {
            LocalDate d = LocalDate.now();
            if (!isQuran()) return "";
            if (finishedOn(d)) return "أتممت الختمة — تقبّل الله منك";
            int s = startPageOn(d), e = endPageOn(d);
            String n1 = surahNameForPage(s), n2 = surahNameForPage(e);
            String where = n1.equals(n2) ? "سورة " + n1 : "من سورة " + n1 + " إلى سورة " + n2;
            return "من ص " + s + " إلى ص " + e + " • " + where;
        }

        public String subtitle() {
            if (isQuran()) {
                return "ورد القرآن • " + modeLabel() + " • " + pages()
                        + (pages() == 1 ? " صفحة يوميًا" : " صفحات يوميًا")
                        + " • اليوم: " + todayRangeText();
            }
            return "العدد المطلوب: " + count + " مرة";
        }
    }

    public static class Reminder {
        public String id = "";
        public int hour = 6;
        public int minute = 0;
        public boolean enabled = true;

        public String label() {
            int h12 = hour % 12;
            if (h12 == 0) h12 = 12;
            String mm = minute < 10 ? "0" + minute : String.valueOf(minute);
            String ap = hour < 12 ? "ص" : "م";
            return h12 + ":" + mm + " " + ap;
        }
    }

    public static class Rating {
        public final int stars;
        public final String label;
        public final String phrase;
        public final String ref;

        Rating(int stars, String label, String phrase, String ref) {
            this.stars = stars;
            this.label = label;
            this.phrase = phrase;
            this.ref = ref;
        }
    }

    /** اقتباس تحفيزي مع مرجعه: آية (سورة: رقم) أو حديث (الكتاب ورقمه). */
    public static class Quote {
        public final String text;
        public final String ref;

        Quote(String text, String ref) {
            this.text = text;
            this.ref = ref;
        }
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------- الأوراد

    public static List<Wird> wirds(Context c) {
        rollQuran(c);
        return loadWirds(c);
    }

    /** يقرأ الأوراد من التخزين دون تشغيل ترحيل اليوم (لتجنّب الاستدعاء المتكرر). */
    private static List<Wird> loadWirds(Context c) {
        List<Wird> out = new ArrayList<>();
        boolean dirty = false;
        String raw = sp(c).getString(K_WIRDS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Wird w = new Wird();
                w.id = o.optString("id");
                w.name = o.optString("name");
                w.kind = o.optString("kind", "dhikr");
                w.count = o.optInt("count", 1);
                w.fromPage = o.optInt("fromPage", 0);
                w.toPage = o.optInt("toPage", 0);
                w.pagesPerDay = o.optInt("pagesPerDay", 0);
                w.startEpochDay = o.optLong("startEpochDay", 0L);
                w.createdAt = o.optLong("createdAt", 0L);
                w.quranMode = o.optString("quranMode", "read");
                w.advancedDays = o.optInt("advancedDays", -1);
                w.rolledToEpochDay = o.optLong("rolledToEpochDay", 0L);
                w.extraByDay.clear();
                JSONObject ex = o.optJSONObject("extraByDay");
                if (ex != null) {
                    Iterator<String> ekeys = ex.keys();
                    while (ekeys.hasNext()) {
                        String k = ekeys.next();
                        try {
                            long day = Long.parseLong(k);
                            int v = Math.max(0, ex.optInt(k, 0));
                            if (v > 0) w.extraByDay.put(day, v);
                        } catch (Exception ignored) {}
                    }
                } else {
                    int legacy = o.optInt("extraPages", 0);
                    if (legacy > 0) {
                        long day = o.optLong("extraFromDay", 0L);
                        if (day <= 0) day = LocalDate.now().toEpochDay();
                        w.extraByDay.put(day, legacy);
                    }
                }
                if (w.id.length() > 0) {
                    if (w.isQuran()) {
                        if (w.pagesPerDay <= 0) {
                            // ترقية الورد القديم (من/إلى) إلى خطة يومية
                            int old = w.pages();
                            w.pagesPerDay = Math.max(1, Math.min(20, old));
                            w.startEpochDay = LocalDate.now().toEpochDay();
                            dirty = true;
                        }
                        if (w.startEpochDay <= 0L) {
                            w.startEpochDay = LocalDate.now().toEpochDay();
                            dirty = true;
                        }
                        if (w.fromPage <= 0) {
                            w.fromPage = 1;
                            dirty = true;
                        }
                    }
                    if (w.isQuran() && w.advancedDays < 0) {
                        long today = LocalDate.now().toEpochDay();
                        long base = w.startEpochDay > 0 ? w.startEpochDay
                                : (w.createdAt > 0 ? epochDayOf(w.createdAt) : today);
                        // ترحيل: نحافظ على موضع المستخدم الحالي، ونتقدّم لاحقًا بالإنجاز فقط.
                        w.advancedDays = (int) Math.max(0, today - base);
                        w.rolledToEpochDay = base >= today ? today : today - 1;
                        dirty = true;
                    }
                    out.add(w);
                }
            }
        } catch (Exception ignored) {}
        if (dirty) saveWirds(c, out);
        return out;
    }

    public static void saveWirds(Context c, List<Wird> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Wird w : list) {
                JSONObject o = new JSONObject();
                o.put("id", w.id);
                o.put("name", w.name);
                o.put("kind", w.kind);
                o.put("count", w.count);
                o.put("fromPage", w.fromPage);
                o.put("toPage", w.toPage);
                o.put("pagesPerDay", w.pagesPerDay);
                o.put("startEpochDay", w.startEpochDay);
                o.put("createdAt", w.createdAt);
                o.put("quranMode", w.quranMode);
                o.put("advancedDays", w.advancedDays);
                o.put("rolledToEpochDay", w.rolledToEpochDay);
                JSONObject ex = new JSONObject();
                for (java.util.Map.Entry<Long, Integer> e : w.extraByDay.entrySet()) {
                    if (e.getValue() != null && e.getValue() > 0) {
                        ex.put(String.valueOf(e.getKey()), e.getValue());
                    }
                }
                o.put("extraByDay", ex);
                arr.put(o);
            }
        } catch (Exception ignored) {}
        sp(c).edit().putString(K_WIRDS, arr.toString()).apply();
    }

    public static void upsertWird(Context c, Wird w) {
        List<Wird> list = wirds(c);
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(w.id)) { list.set(i, w); replaced = true; break; }
        }
        if (!replaced) list.add(0, w);
        saveWirds(c, list);
    }

    private static long quranRolledDay = Long.MIN_VALUE;

    /**
     * ترحيل خطة القرآن مرة كل يوم: تتقدّم الصفحات فقط إذا كان ورد اليوم السابق
     * مُعلَّمًا منجزًا. إن لم يُنجز يبقى النطاق نفسه لليوم التالي (لا يتقدّم تلقائيًا).
     */
    public static synchronized void rollQuran(Context c) {
        long today = LocalDate.now().toEpochDay();
        if (quranRolledDay == today) return;
        List<Wird> list = loadWirds(c);
        boolean dirty = false;
        long yesterday = today - 1;
        for (Wird w : list) {
            if (!w.isQuran() || w.advancedDays < 0) continue;
            long last = w.rolledToEpochDay;
            if (last <= 0) last = yesterday;
            if (last >= yesterday) {
                if (last > yesterday) { w.rolledToEpochDay = yesterday; dirty = true; }
                continue;
            }
            long day = last + 1;
            while (day <= yesterday) {
                if (isDone(c, LocalDate.ofEpochDay(day).toString(), w.id)) {
                    w.advancedDays++;
                }
                day++;
            }
            w.rolledToEpochDay = yesterday;
            dirty = true;
        }
        if (dirty) saveWirds(c, list);
        quranRolledDay = today;
    }

    public static void removeWird(Context c, String id) {
        List<Wird> list = wirds(c);
        for (Iterator<Wird> it = list.iterator(); it.hasNext(); ) {
            if (it.next().id.equals(id)) it.remove();
        }
        saveWirds(c, list);
        // تنظيف سجلات الإنجاز المرتبطة به
        JSONObject all = allCompletions(c);
        Iterator<String> keys = all.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONArray day = all.optJSONArray(key);
            if (day == null) continue;
            JSONArray kept = new JSONArray();
            for (int i = 0; i < day.length(); i++) {
                if (!id.equals(day.optString(i))) kept.put(day.optString(i));
            }
            try { all.put(key, kept); } catch (Exception ignored) {}
        }
        sp(c).edit().putString(K_DONE, all.toString()).apply();
    }

    // ------------------------------------------------------------ الإنجازات

    public static String today() {
        return LocalDate.now().toString();
    }

    private static JSONObject allCompletions(Context c) {
        try {
            return new JSONObject(sp(c).getString(K_DONE, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    /** نسخة كاملة من سجل الإنجاز لتفادي قراءة متكررة في الإحصائيات. */
    public static java.util.Map<String, Set<String>> snapshot(Context c) {
        java.util.Map<String, Set<String>> out = new java.util.HashMap<>();
        JSONObject all = allCompletions(c);
        Iterator<String> keys = all.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            JSONArray arr = all.optJSONArray(k);
            Set<String> set = new LinkedHashSet<>();
            if (arr != null) for (int i = 0; i < arr.length(); i++) set.add(arr.optString(i));
            out.put(k, set);
        }
        return out;
    }

    public static Set<String> doneSet(Context c, String date) {
        Set<String> out = new LinkedHashSet<>();
        JSONArray arr = allCompletions(c).optJSONArray(date);
        if (arr != null) for (int i = 0; i < arr.length(); i++) out.add(arr.optString(i));
        return out;
    }

    public static void setDone(Context c, String date, String wirdId, boolean done) {
        JSONObject all = allCompletions(c);
        Set<String> set = new LinkedHashSet<>();
        JSONArray arr = all.optJSONArray(date);
        if (arr != null) for (int i = 0; i < arr.length(); i++) set.add(arr.optString(i));
        if (done) set.add(wirdId); else set.remove(wirdId);
        JSONArray out = new JSONArray();
        for (String s : set) out.put(s);
        try { all.put(date, out); } catch (Exception ignored) {}
        prune(all);
        sp(c).edit().putString(K_DONE, all.toString()).apply();
    }

    private static void prune(JSONObject all) {
        try {
            LocalDate cut = LocalDate.now().minusDays(730);
            List<String> stale = new ArrayList<>();
            Iterator<String> keys = all.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                try {
                    if (LocalDate.parse(k).isBefore(cut)) stale.add(k);
                } catch (Exception ignored) {}
            }
            for (String k : stale) all.remove(k);
        } catch (Exception ignored) {}
    }

    public static boolean isDone(Context c, String date, String wirdId) {
        return doneSet(c, date).contains(wirdId);
    }

    /** عدد الأوراد المنجزة في يوم معيّن (بعد تجاهل الأوراد المحذوفة). */
    public static int doneOn(Context c, String date) {
        Set<String> done = doneSet(c, date);
        int n = 0;
        for (Wird w : wirds(c)) if (done.contains(w.id)) n++;
        return n;
    }

    public static int doneToday(Context c) {
        return doneOn(c, today());
    }

    public static int total(Context c) {
        return wirds(c).size();
    }

    /**
     * ترتيب عرض الأوراد: ورد القرآن دائمًا أولًا، والباقي يُخلط عشوائيًا
     * بترتيب ثابت طوال اليوم (يتغيّر كل يوم).
     */
    public static List<Wird> orderedWirds(Context c) {
        List<Wird> all = wirds(c);
        List<Wird> quran = new ArrayList<>();
        List<Wird> rest = new ArrayList<>();
        for (Wird w : all) {
            if (w.isQuran()) quran.add(w);
            else rest.add(w);
        }
        Collections.shuffle(rest, new java.util.Random(LocalDate.now().toEpochDay() * 7919L + 17L));
        List<Wird> out = new ArrayList<>(quran);
        out.addAll(rest);
        return out;
    }

    public static boolean allDoneToday(Context c) {
        int t = total(c);
        return t > 0 && doneToday(c) >= t;
    }

    public static int percent(Context c) {
        int t = total(c);
        return t == 0 ? 0 : Math.round(doneToday(c) * 100f / t);
    }

    public static int streak(Context c) {
        LocalDate d = LocalDate.now();
        if (doneOn(c, d.toString()) == 0) d = d.minusDays(1);
        int s = 0;
        while (s < 4000 && doneOn(c, d.toString()) > 0) {
            s++;
            d = d.minusDays(1);
        }
        return s;
    }

    /**
     * السلسلة: تُزاد واحدًا عند إتمام كل أوراد اليوم،
     * وتبقى كما هي عند إنجاز بعضها فقط، وتنقص واحدًا عند يوم بلا أي ورد.
     * لا تنزل أبدًا تحت الصفر.
     */
    public static int flame(Context c) {
        rollFlame(c);
        int f = Math.max(0, sp(c).getInt(K_FLAME, 0));
        if (allDoneToday(c)) f++;
        return Math.max(0, f);
    }

    /** يحسب نتيجة الأيام المنقضية مرة واحدة كل يوم (حتى الأمس). */
    public static synchronized void rollFlame(Context c) {
        long today = LocalDate.now().toEpochDay();
        long yesterday = today - 1;
        SharedPreferences prefs = sp(c);
        long last = prefs.getLong(K_FLAME_DAY, Long.MIN_VALUE);
        if (last == Long.MIN_VALUE) {
            // ترحيل: نبدأ من عدد الأيام المتصلة الحالي (حتى الأمس) بلا تصفير مفاجئ.
            int legacy = 0;
            LocalDate d = LocalDate.now().minusDays(1);
            while (legacy < 4000 && doneOn(c, d.toString()) > 0) {
                legacy++;
                d = d.minusDays(1);
            }
            prefs.edit().putInt(K_FLAME, Math.max(0, legacy))
                    .putLong(K_FLAME_DAY, yesterday).apply();
            return;
        }
        if (last >= yesterday) {
            if (last > yesterday) prefs.edit().putLong(K_FLAME_DAY, yesterday).apply();
            return;
        }
        int f = Math.max(0, prefs.getInt(K_FLAME, 0));
        int total = total(c);
        long day = last + 1;
        while (day <= yesterday) {
            int done = doneOn(c, LocalDate.ofEpochDay(day).toString());
            if (total > 0 && done >= total) f++;
            else if (done == 0) f = Math.max(0, f - 1);
            day++;
        }
        prefs.edit().putInt(K_FLAME, Math.max(0, f))
                .putLong(K_FLAME_DAY, yesterday).apply();
    }

    public static int pagesForWird(Wird w) {
        return w.pages();
    }

    /** مجموع صفحات القرآن المقروءة في نطاق زمني. */
    public static int quranPagesBetween(Context c, LocalDate from, LocalDate to) {
        List<Wird> all = wirds(c);
        int pages = 0;
        LocalDate d = from;
        while (!d.isAfter(to)) {
            Set<String> done = doneSet(c, d.toString());
            for (Wird w : all) {
                if (done.contains(w.id)) pages += w.pages();
            }
            d = d.plusDays(1);
        }
        return pages;
    }

    // -------------------------------------------------------------- التذكيرات

    public static List<Reminder> reminders(Context c) {
        List<Reminder> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString(K_REMINDERS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Reminder r = new Reminder();
                r.id = o.optString("id");
                r.hour = o.optInt("hour", 6);
                r.minute = o.optInt("minute", 0);
                r.enabled = o.optBoolean("enabled", true);
                out.add(r);
            }
        } catch (Exception ignored) {}
        Collections.sort(out, (a, b) -> (a.hour * 60 + a.minute) - (b.hour * 60 + b.minute));
        return out;
    }

    public static void saveReminders(Context c, List<Reminder> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Reminder r : list) {
                JSONObject o = new JSONObject();
                o.put("id", r.id);
                o.put("hour", r.hour);
                o.put("minute", r.minute);
                o.put("enabled", r.enabled);
                arr.put(o);
            }
        } catch (Exception ignored) {}
        sp(c).edit().putString(K_REMINDERS, arr.toString()).apply();
    }

    // -------------------------------------------------------------- الإعدادات

    public static boolean isDark(Context c) { return sp(c).getBoolean(K_DARK, false); }
    public static void setDark(Context c, boolean v) { sp(c).edit().putBoolean(K_DARK, v).apply(); }

    public static boolean isOngoing(Context c) { return sp(c).getBoolean(K_ONGOING, true); }
    public static void setOngoing(Context c, boolean v) { sp(c).edit().putBoolean(K_ONGOING, v).apply(); }

    public static boolean isMidnight(Context c) { return sp(c).getBoolean(K_MIDNIGHT, true); }
    public static void setMidnight(Context c, boolean v) { sp(c).edit().putBoolean(K_MIDNIGHT, v).apply(); }

    public static boolean hintSeen(Context c) { return sp(c).getBoolean(K_HINT, false); }
    public static void setHintSeen(Context c) { sp(c).edit().putBoolean(K_HINT, true).apply(); }

    public static boolean onboardingDone(Context c) { return sp(c).getBoolean(K_ONBOARD, false); }
    public static void setOnboardingDone(Context c) { sp(c).edit().putBoolean(K_ONBOARD, true).apply(); }

    public static boolean isAutoReminders(Context c) { return sp(c).getBoolean(K_AUTO, true); }
    public static void setAutoReminders(Context c, boolean v) { sp(c).edit().putBoolean(K_AUTO, v).apply(); }

    // ------------------------------------------------------- المزامنة المحلية

    public static boolean isSyncEnabled(Context c) { return sp(c).getBoolean(K_SYNC, false); }
    public static void setSyncEnabled(Context c, boolean v) { sp(c).edit().putBoolean(K_SYNC, v).apply(); }

    /** توكن سري للاقتران مع الكمبيوتر، يُنشأ مرة واحدة. */
    public static String syncToken(Context c) {
        String t = sp(c).getString(K_SYNC_TOKEN, "");
        if (t == null || t.length() < 24) {
            byte[] b = new byte[16];
            new SecureRandom().nextBytes(b);
            StringBuilder sb = new StringBuilder(b.length * 2);
            for (byte x : b) sb.append(String.format("%02x", x));
            t = sb.toString();
            sp(c).edit().putString(K_SYNC_TOKEN, t).apply();
        }
        return t;
    }

    public static String resetSyncToken(Context c) {
        sp(c).edit().remove(K_SYNC_TOKEN).remove(K_DESKTOP).apply();
        return syncToken(c);
    }

    /** معرّف ثابت للهاتف يُستخدم في الاكتشاف والاقتران. */
    public static String phoneId(Context c) {
        String id = sp(c).getString(K_PHONE_ID, "");
        if (id == null || id.length() < 8) {
            id = java.util.UUID.randomUUID().toString();
            sp(c).edit().putString(K_PHONE_ID, id).apply();
        }
        return id;
    }

    public static String desktopName(Context c) { return sp(c).getString(K_DESKTOP, ""); }
    public static void setDesktopName(Context c, String name) {
        sp(c).edit().putString(K_DESKTOP, name == null ? "" : name).apply();
    }

    /** أوقات التذكيرات المتزايدة تلقائيًا (بينها 4 ثم 3 ثم 2 ثم ساعة). */
    public static final int[][] AUTO_SLOTS = {
            {8, 0}, {12, 0}, {15, 0}, {17, 0}, {18, 0}, {19, 0}, {20, 0}, {21, 0}
    };

    /** تعديل التاريخ الهجري يدويًا (−3 إلى +3 أيام). */
    public static int hijriOffset(Context c) { return sp(c).getInt(K_HIJRI, 0); }
    public static void setHijriOffset(Context c, int days) {
        int v = Math.max(-3, Math.min(3, days));
        sp(c).edit().putInt(K_HIJRI, v).apply();
    }

    // --------------------------------------------------------- التقييم اليومي

    private static final Quote[] Q_100 = {
            new Quote("«مَن قال: سبحان الله وبحمده، في يومٍ مائةَ مرة، حُطَّت خطاياه وإن كانت مثل زبد البحر»",
                    "صحيح البخاري 6405، وصحيح مسلم 2691"),
            new Quote("«اقْرَؤُوا الْقُرْآنَ فَإِنَّهُ يَأْتِي يَوْمَ الْقِيَامَةِ شَفِيعًا لِأَصْحَابِهِ»",
                    "صحيح مسلم 804"),
            new Quote("«مثل الذي يذكر ربه والذي لا يذكر ربه كمثل الحي والميت»",
                    "صحيح البخاري 6407")
    };

    private static final Quote[] Q_75 = {
            new Quote("«كلمتان خفيفتان على اللسان، ثقيلتان في الميزان، حبيبتان إلى الرحمن: سبحان الله وبحمده، سبحان الله العظيم»",
                    "صحيح البخاري 6682، وصحيح مسلم 2694"),
            new Quote("«وَلَذِكْرُ اللَّهِ أَكْبَرُ»",
                    "سورة العنكبوت: 45"),
            new Quote("«خيركم من تعلم القرآن وعلمه»",
                    "صحيح البخاري 5027")
    };

    private static final Quote[] Q_50 = {
            new Quote("«أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ»",
                    "سورة الرعد: 28"),
            new Quote("«يَا أَيُّهَا الَّذِينَ آمَنُوا اذْكُرُوا اللَّهَ ذِكْرًا كَثِيرًا»",
                    "سورة الأحزاب: 41"),
            new Quote("«لأَن أقول سبحان الله والحمد لله ولا إله إلا الله والله أكبر أحب إلي مما طلعت عليه الشمس»",
                    "صحيح مسلم 2695")
    };

    private static final Quote[] Q_25 = {
            new Quote("«وَاذْكُر رَّبَّكَ إِذَا نَسِيتَ»",
                    "سورة الكهف: 24"),
            new Quote("«فَاذْكُرُونِي أَذْكُرْكُمْ وَاشْكُرُوا لِي وَلَا تَكْفُرُونِ»",
                    "سورة البقرة: 152"),
            new Quote("«من ذكرني في نفسه ذكرته في نفسي، ومن ذكرني في ملأ ذكرته في ملأ خير منهم»",
                    "صحيح البخاري 7405، وصحيح مسلم 2675")
    };

    private static final Quote[] Q_1 = {
            new Quote("«وَاذْكُرُوا اللَّهَ كَثِيرًا لَّعَلَّكُمْ تُفْلِحُونَ»",
                    "سورة الجمعة: 10"),
            new Quote("«وَرَتِّلِ الْقُرْآنَ تَرْتِيلًا»",
                    "سورة المزمل: 4"),
            new Quote("«سبعة يظلهم الله في ظله يوم لا ظل إلا ظله... ورجل ذكر الله خاليًا ففاضت عيناه»",
                    "صحيح البخاري 660، وصحيح مسلم 1031")
    };

    private static final Quote[] Q_EMPTY = {
            new Quote("«فَاقْرَءُوا مَا تَيَسَّرَ مِنَ الْقُرْآنِ»", "سورة المزمل: 20"),
            new Quote("«فَاذْكُرُونِي أَذْكُرْكُمْ»", "سورة البقرة: 152")
    };

    private static final Quote[] GENERAL = {
            new Quote("«أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ»", "سورة الرعد: 28"),
            new Quote("«يَا أَيُّهَا الَّذِينَ آمَنُوا اذْكُرُوا اللَّهَ ذِكْرًا كَثِيرًا»", "سورة الأحزاب: 41"),
            new Quote("«وَاذْكُر رَّبَّكَ إِذَا نَسِيتَ»", "سورة الكهف: 24"),
            new Quote("«وَلَذِكْرُ اللَّهِ أَكْبَرُ»", "سورة العنكبوت: 45"),
            new Quote("«مثل الذي يذكر ربه والذي لا يذكر ربه كمثل الحي والميت»",
                    "صحيح البخاري 6407"),
            new Quote("«اقْرَؤُوا الْقُرْآنَ فَإِنَّهُ يَأْتِي يَوْمَ الْقِيَامَةِ شَفِيعًا لِأَصْحَابِهِ»",
                    "صحيح مسلم 804"),
            new Quote("«من ذكرني في نفسه ذكرته في نفسي، ومن ذكرني في ملأ ذكرته في ملأ خير منهم»",
                    "صحيح البخاري 7405، وصحيح مسلم 2675"),
            new Quote("«خيركم من تعلم القرآن وعلمه»",
                    "صحيح البخاري 5027")
    };

    private static Quote pick(Quote[] pool) {
        int day = LocalDate.now().getDayOfYear();
        return pool[Math.abs(day) % pool.length];
    }

    /** اقتباس اليوم لاستخدامه في التذكيرات. */
    public static Quote quoteOfDay() {
        return pick(GENERAL);
    }

    /** أول ورد قرآن في القائمة (لعرض نطاق اليوم في التذكيرات). */
    public static Wird quranToday(Context c) {
        for (Wird w : wirds(c)) {
            if (w.isQuran() && !w.finishedOn(LocalDate.now())) return w;
        }
        return null;
    }

    public static Rating rating(int done, int total) {
        int pct = total == 0 ? 0 : Math.round(done * 100f / total);
        if (total == 0) {
            Quote q = pick(Q_EMPTY);
            return new Rating(0, "لا توجد أوراد بعد", q.text, q.ref);
        }
        if (pct >= 100) {
            Quote q = pick(Q_100);
            return new Rating(5, "ممتاز — أتممت وردك", q.text, q.ref);
        }
        if (pct >= 75) {
            Quote q = pick(Q_75);
            return new Rating(4, "ما شاء الله، اقتربت", q.text, q.ref);
        }
        if (pct >= 50) {
            Quote q = pick(Q_50);
            return new Rating(3, "منتصف الطريق", q.text, q.ref);
        }
        if (pct >= 25) {
            Quote q = pick(Q_25);
            return new Rating(2, "بداية موفقة", q.text, q.ref);
        }
        Quote q = pick(Q_1);
        return new Rating(1, "خطوة في الطريق", q.text, q.ref);
    }

    // ------------------------------------------------------------ نسخ احتياطي

    public static String exportJson(Context c) {
        try {
            JSONObject root = new JSONObject();
            root.put("app", "wirdi");
            root.put("version", 1);
            root.put("wirds", new JSONArray(sp(c).getString(K_WIRDS, "[]")));
            root.put("completions", allCompletions(c));
            root.put("reminders", new JSONArray(sp(c).getString(K_REMINDERS, "[]")));
            JSONObject settings = new JSONObject();
            settings.put("dark", isDark(c));
            settings.put("ongoing", isOngoing(c));
            settings.put("midnight", isMidnight(c));
            settings.put("hijriOffset", hijriOffset(c));
            settings.put("flame", flame(c));
            root.put("settings", settings);
            return root.toString(2);
        } catch (Exception e) {
            return "{}";
        }
    }

    public static boolean importJson(Context c, String raw) {
        try {
            JSONObject root = new JSONObject(raw);
            if (!"wirdi".equals(root.optString("app"))) return false;
            JSONArray w = root.optJSONArray("wirds");
            JSONObject comp = root.optJSONObject("completions");
            JSONArray rem = root.optJSONArray("reminders");
            if (w == null || comp == null) return false;
            sp(c).edit()
                    .putString(K_WIRDS, w.toString())
                    .putString(K_DONE, comp.toString())
                    .putString(K_REMINDERS, rem == null ? "[]" : rem.toString())
                    .apply();
            JSONObject s = root.optJSONObject("settings");
            if (s != null) {
                if (s.has("dark")) setDark(c, s.optBoolean("dark"));
                if (s.has("ongoing")) setOngoing(c, s.optBoolean("ongoing"));
                if (s.has("midnight")) setMidnight(c, s.optBoolean("midnight"));
                if (s.has("hijriOffset")) setHijriOffset(c, s.optInt("hijriOffset", 0));
                if (s.has("flame")) {
                    sp(c).edit().putInt(K_FLAME, Math.max(0, s.optInt("flame", 0)))
                            .putLong(K_FLAME_DAY, LocalDate.now().minusDays(1).toEpochDay()).apply();
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void clearAll(Context c) {
        sp(c).edit()
                .remove(K_WIRDS).remove(K_DONE).remove(K_REMINDERS)
                .remove(K_DARK).remove(K_ONGOING).remove(K_MIDNIGHT)
                .remove(K_HIJRI).remove(K_ONBOARD).remove(K_AUTO)
                .remove(K_FLAME).remove(K_FLAME_DAY)
                .remove(K_SYNC).remove(K_SYNC_TOKEN).remove(K_PHONE_ID).remove(K_DESKTOP)
                .apply();
    }

    // --------------------------------------------------------------- التاريخ

    private static final String[] GREG = {"يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"};
    private static final String[] HIJRI = {"محرم", "صفر", "ربيع الأول", "ربيع الآخر",
            "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"};
    private static final String[] WEEK = {"الاثنين", "الثلاثاء", "الأربعاء", "الخميس",
            "الجمعة", "السبت", "الأحد"};

    public static String monthShort(int m) {
        String[] s = {"ينا", "فبر", "مار", "أبر", "ماي", "يون", "يول", "أغس", "سبت", "أكت", "نوف", "ديس"};
        return s[Math.max(0, Math.min(11, m - 1))];
    }

    public static String gregorian(LocalDate d) {
        return WEEK[d.getDayOfWeek().getValue() - 1] + " " + d.getDayOfMonth() + " "
                + GREG[d.getMonthValue() - 1] + " " + d.getYear();
    }

    /** اسم اليوم والشهر بلا سنة، لصفوف الإحصاء. */
    public static String dayLabel(LocalDate d) {
        return WEEK[d.getDayOfWeek().getValue() - 1] + " " + d.getDayOfMonth() + " "
                + GREG[d.getMonthValue() - 1];
    }

    /** تحويل ميلادي إلى هجري (حساب تقريبي، يمكن تعديله يدويًا من الإعدادات). */
    public static String hijri(LocalDate g) {
        return hijri(g, 0);
    }

    public static String hijri(LocalDate g, int offsetDays) {
        g = g.plusDays(offsetDays);
        int y = g.getYear(), m = g.getMonthValue(), d = g.getDayOfMonth();
        if (m < 3) { y -= 1; m += 12; }
        int a = y / 100;
        int b = 2 - a + a / 4;
        long jd = (long) Math.floor(365.25 * (y + 4716)) + (long) Math.floor(30.6001 * (m + 1)) + d + b - 1524;
        long l = jd - 1948440 + 10632;
        long n = (l - 1) / 10631;
        l = l - 10631 * n + 354;
        long j = ((10985 - l) / 5316) * ((50 * l) / 17719) + (l / 5670) * ((43 * l) / 15238);
        l = l - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29;
        int month = (int) ((24 * l) / 709);
        int day = (int) (l - (709 * month) / 24);
        int year = (int) (30 * n + j - 30);
        if (month < 1) month = 1;
        if (month > 12) month = 12;
        return day + " " + HIJRI[month - 1] + " " + year + " هـ";
    }
}
