package com.stada.study;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Native, local-first stada client. It uses only the Android SDK and standard Java APIs. */
public final class MainActivity extends Activity {
    private static final String PREFS = "stada-native";
    private static final String DEFAULT_EXAM = "2027-07-01";
    private static final int TAB_HOME = 0, TAB_LOG = 1, TAB_PLANNER = 2,
            TAB_POMODORO = 3, TAB_REPORTS = 4, TAB_CLASS = 5, TAB_SETTINGS = 6;
    private static final int[] SUBJECT_COLORS = {
            0xFF00D4AA, 0xFF38BDF8, 0xFF818CF8, 0xFFF472B6,
            0xFFFB923C, 0xFFA3E635, 0xFFEAB308, 0xFF2DD4BF
    };
    private static final String[] SUBJECT_COLOR_HEX = {
            "#00D4AA", "#38BDF8", "#818CF8", "#F472B6",
            "#FB923C", "#A3E635", "#EAB308", "#2DD4BF"
    };
    private static final String[] ICON_KEYS = {
            "book", "dna", "flask", "zap", "calculator", "microscope", "globe",
            "brain", "laptop", "chart", "palette", "scale", "languages", "library"
    };
    private static final String[] ICON_LABELS = {
            "کتاب", "زیست‌شناسی", "شیمی", "فیزیک", "ریاضی", "آزمایشگاه", "جغرافیا",
            "علوم شناختی", "فناوری", "نمودار", "هنر", "منطق", "زبان", "کتابخانه"
    };
    private static final String[] DAYS = {"شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنج‌شنبه", "جمعه"};

    private StadaDatabase db;
    private android.content.SharedPreferences prefs;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timerTick = this::tickTimer;

    private String sessionCookie = "";
    private boolean loginVisible;
    private boolean registerMode;
    private int currentTab = TAB_HOME;
    private String profileName = "دانش‌آموز";
    private String profileEmail = "";
    private String studyField = "کنکور سراسری — علوم تجربی";
    private String examDate = DEFAULT_EXAM;
    private int targetHours = 500;
    private int plannerWeekOffset;
    private int selectedDayIndex;
    private boolean plannerReady;
    private String plannerStart = "09:00";
    private String plannerEnd = "11:00";
    private int reportPeriod;
    private volatile JSONObject classData;
    private volatile String cloudMessage = "";

    private long prefillSubjectId;
    private String prefillTopic = "";
    private String prefillSource = "";
    private int prefillMinutes;

    private boolean timerWorkMode = true;
    private boolean timerRunning;
    private int workMinutes = 25;
    private int breakMinutes = 5;
    private long timerEndAt;
    private long timerRemainingMs = 25 * 60 * 1000L;
    private long timerTotalMs = 25 * 60 * 1000L;
    private long pomoSubjectId;
    private String pomoTopic = "";
    private TimerDialView timerDial;

    private interface Work<T> { T run() throws Exception; }
    private static final class Outcome<T> {
        final T value; final Exception error;
        Outcome(T value, Exception error) { this.value = value; this.error = error; }
        boolean ok() { return error == null; }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        db = new StadaDatabase(this);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        sessionCookie = prefs.getString("cookie", "");
        profileName = prefs.getString("name", "دانش‌آموز");
        profileEmail = prefs.getString("email", "");
        studyField = prefs.getString("study_field", studyField);
        examDate = prefs.getString("exam_date", DEFAULT_EXAM);
        targetHours = prefs.getInt("target_hours", 500);
        timerWorkMode = prefs.getBoolean("timer_work", true);
        workMinutes = prefs.getInt("work_minutes", 25);
        breakMinutes = prefs.getInt("break_minutes", 5);
        timerRemainingMs = prefs.getLong("timer_remaining", workMinutes * 60L * 1000L);
        timerTotalMs = prefs.getLong("timer_total", timerRemainingMs);
        timerEndAt = prefs.getLong("timer_end", 0);
        timerRunning = prefs.getBoolean("timer_running", false);
        if (prefs.getBoolean("offline", false)) ensureDefaultSubjects();
        loginVisible = sessionCookie.isEmpty() && !prefs.getBoolean("offline", false);
        render();
        if (!sessionCookie.isEmpty()) syncAllAsync(false);
    }

    @Override protected void onResume() {
        super.onResume();
        if (timerRunning) {
            if (timerEndAt <= 0) timerEndAt = System.currentTimeMillis() + timerRemainingMs;
            handler.removeCallbacks(timerTick);
            handler.post(timerTick);
        }
    }

    @Override protected void onPause() {
        persistTimer();
        handler.removeCallbacks(timerTick);
        super.onPause();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(timerTick);
        io.shutdown();
        if (db != null) db.close();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (loginVisible) { super.onBackPressed(); return; }
        if (currentTab != TAB_HOME) { currentTab = TAB_HOME; render(); return; }
        super.onBackPressed();
    }

    private void ensureDefaultSubjects() {
        if (db.countSubjects() > 0) return;
        String[][] defaults = {
                {"زیست‌شناسی", "#00D4AA", "dna"},
                {"شیمی", "#38BDF8", "flask"},
                {"فیزیک", "#818CF8", "zap"},
                {"ریاضی", "#FB923C", "calculator"},
                {"زمین‌شناسی", "#A3E635", "globe"},
                {"دروس عمومی", "#F472B6", "library"}
        };
        for (String[] subject : defaults) db.createSubject(subject[0], subject[1], subject[2]);
    }

    private void render() {
        if (loginVisible) { renderLogin(); return; }
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(buildHeader(), Ui.lp(this, -1, 64));
        View body;
        switch (currentTab) {
            case TAB_LOG: body = renderLog(); break;
            case TAB_PLANNER: body = renderPlanner(); break;
            case TAB_POMODORO: body = renderPomodoro(); break;
            case TAB_REPORTS: body = renderReports(); break;
            case TAB_CLASS: body = renderClass(); break;
            case TAB_SETTINGS: body = renderSettings(); break;
            default: body = renderHome(); break;
        }
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (currentTab != TAB_SETTINGS) root.addView(buildBottomNav(), Ui.lp(this, -1, 66));
        setContentView(root);
        if (currentTab == TAB_POMODORO) updateTimerView();
    }

    private View buildHeader() {
        LinearLayout header = Ui.row(this);
        header.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));
        header.setBackgroundColor(Ui.BG);
        LinearLayout menu = Ui.row(this);
        menu.setGravity(Gravity.CENTER);
        menu.setBackground(Ui.shape(Ui.SURFACE, Ui.BORDER, 14));
        VectorIconView menuIcon = new VectorIconView(this, "menu", Ui.TEXT);
        menu.addView(menuIcon, Ui.lp(this, 23, 23));
        menu.setOnClickListener(v -> showAccountMenu());
        menu.setContentDescription("منوی حساب کاربری و تنظیمات");
        menu.setClickable(true);
        header.addView(menu, Ui.lp(this, 44, 44));

        LinearLayout countChip = Ui.row(this);
        countChip.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        countChip.setBackground(Ui.shape(0xFF102533, 0xFF1C4750, 13));
        VectorIconView target = new VectorIconView(this, "target", Ui.CYAN);
        countChip.addView(target, Ui.lp(this, 20, 20));
        TextView days = Ui.text(this, countdownText(), 12, Ui.CYAN, true);
        days.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        countChip.addView(days, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams countLp = new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1f);
        countLp.setMargins(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        header.addView(countChip, countLp);

        LinearLayout streakChip = Ui.row(this);
        streakChip.setGravity(Gravity.CENTER);
        streakChip.setPadding(Ui.dp(this, 9), 0, Ui.dp(this, 9), 0);
        streakChip.setBackground(Ui.shape(0xFF2B2119, 0xFF674223, 13));
        VectorIconView flame = new VectorIconView(this, "flame", Ui.ORANGE);
        streakChip.addView(flame, Ui.lp(this, 18, 18));
        TextView streak = Ui.text(this, PersianDates.toFa(String.valueOf(currentStreak())) + " روز", 11, Ui.ORANGE, true);
        streak.setPadding(Ui.dp(this, 5), 0, 0, 0);
        streakChip.addView(streak, Ui.lp(this, -2, -1));
        header.addView(streakChip, Ui.lp(this, -2, 44));
        return header;
    }

    private String countdownText() {
        if (examDate == null || examDate.isEmpty()) return "روزشمار آزمون: تنظیم نشده";
        return "روزشمار آزمون · " + PersianDates.toFa(String.valueOf(PersianDates.daysUntil(examDate))) + " روز";
    }

    private LinearLayout buildBottomNav() {
        LinearLayout nav = Ui.row(this);
        nav.setGravity(Gravity.CENTER);
        nav.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 5));
        nav.setBackgroundColor(0xFF0D1725);
        String[] labels = {"خانه", "ثبت", "برنامه", "پومودورو", "گزارش", "لیدربورد"};
        String[] icons = {"home", "log", "planner", "pomo", "reports", "class"};
        for (int i = 0; i < labels.length; i++) {
            final int tab = i;
            boolean active = currentTab == i;
            LinearLayout item = Ui.column(this);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, Ui.dp(this, 2), 0, 0);
            int tint = active ? Ui.GREEN : Ui.MUTED;
            VectorIconView icon = new VectorIconView(this, icons[i], tint);
            item.addView(icon, Ui.lp(this, 21, 21));
            TextView label = Ui.centerText(this, labels[i], 9, tint, active);
            label.setPadding(0, Ui.dp(this, 4), 0, 0);
            item.addView(label, Ui.lp(this, -1, 17));
            item.setContentDescription(labels[i]);
            item.setClickable(true);
            item.setOnClickListener(v -> { currentTab = tab; render(); });
            nav.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
        }
        return nav;
    }

    private void showAccountMenu() {
        String[] options = {"پروفایل و تنظیمات", "مدیریت کلاس رقابتی", sessionCookie.isEmpty() ? "بازگشت به صفحه ورود" : "خروج از حساب"};
        new AlertDialog.Builder(this)
                .setTitle("stada")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) { currentTab = TAB_SETTINGS; render(); }
                    else if (which == 1) { currentTab = TAB_CLASS; render(); }
                    else logoutOrExitOffline();
                }).show();
    }

    private void logoutOrExitOffline() {
        String oldCookie = sessionCookie;
        if (oldCookie.isEmpty()) {
            prefs.edit().putBoolean("offline", false).apply();
            loginVisible = true;
            registerMode = false;
            render();
            return;
        }
        async(() -> {
            try { StadaApi.request("POST", "/api/auth/logout", oldCookie, new JSONObject()); }
            catch (Exception ignored) { }
            return true;
        }, result -> {
            sessionCookie = "";
            prefs.edit().remove("cookie").putBoolean("offline", false).apply();
            loginVisible = true;
            registerMode = false;
            render();
        });
    }

    private void renderLogin() {
        LinearLayout page = Ui.column(this);
        page.setPadding(Ui.dp(this, 22), Ui.dp(this, 28), Ui.dp(this, 22), Ui.dp(this, 24));
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout inner = Ui.column(this);
        inner.setGravity(Gravity.CENTER_HORIZONTAL);
        inner.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 24));
        VectorIconView logo = new VectorIconView(this, "target", Ui.GREEN);
        LinearLayout logoBox = Ui.row(this);
        logoBox.setGravity(Gravity.CENTER);
        logoBox.setBackground(Ui.shape(0xFF0D302D, 0xFF1E5C51, 22));
        logoBox.addView(logo, Ui.lp(this, 44, 44));
        inner.addView(logoBox, Ui.lp(this, 78, 78));
        TextView brand = Ui.centerText(this, "stada", 30, Ui.TEXT, true);
        brand.setPadding(0, Ui.dp(this, 13), 0, Ui.dp(this, 4));
        inner.addView(brand);
        inner.addView(Ui.centerText(this, "برنامه‌ریزی، ثبت مطالعه و تحلیل آزمون", 13, Ui.MUTED, false));
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18));
        TextView title = Ui.text(this, registerMode ? "ساخت حساب stada" : "ورود به حساب", 18, Ui.TEXT, true);
        card.addView(title);
        card.addView(Ui.text(this, registerMode ? "برای همگام‌سازی اطلاعات بین دستگاه‌ها ثبت‌نام کنید." : "با حساب stada اطلاعات خود را همگام‌سازی کنید.", 12, Ui.MUTED, false), Ui.lp(this, -1, -2));
        EditText name = null;
        if (registerMode) {
            name = Ui.input(this, "نام و نام خانوادگی", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS, false);
            addField(card, "نام", name);
        }
        EditText email = Ui.input(this, "name@example.com", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, false);
        email.setTextDirection(View.TEXT_DIRECTION_LTR);
        email.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        addField(card, "ایمیل", email);
        EditText password = Ui.input(this, "حداقل ۶ نویسه", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, false);
        password.setTextDirection(View.TEXT_DIRECTION_LTR);
        password.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        addField(card, "رمز عبور", password);
        LinearLayout.LayoutParams cardLp = Ui.lp(this, -1, -2);
        cardLp.setMargins(0, Ui.dp(this, 24), 0, Ui.dp(this, 16));
        inner.addView(card, cardLp);
        if (!cloudMessage.isEmpty()) {
            TextView error = Ui.text(this, cloudMessage, 12, Ui.RED, false);
            inner.addView(error, Ui.lp(this, -1, -2));
        }
        final EditText finalName = name;
        TextView submit = Ui.button(this, registerMode ? "ساخت حساب" : "ورود", Ui.GREEN, Ui.BG, () -> {
            String e = email.getText().toString().trim();
            String p = password.getText().toString();
            String n = finalName == null ? "" : finalName.getText().toString().trim();
            if (e.isEmpty() || p.isEmpty() || (registerMode && n.isEmpty())) {
                cloudMessage = "لطفاً همه فیلدهای لازم را پر کنید"; renderLogin(); return;
            }
            final boolean createAccount = registerMode;
            cloudMessage = "";
            async(() -> {
                JSONObject body = createAccount
                        ? StadaApi.json("name", n, "email", e, "password", p, "study_field", studyField)
                        : StadaApi.json("email", e, "password", p);
                StadaApi.Response response = StadaApi.request("POST", createAccount ? "/api/auth/register" : "/api/auth/login", "", body);
                if (!response.ok()) throw new IOException(response.errorMessage());
                if (response.sessionCookie == null || response.sessionCookie.isEmpty()) throw new IOException("ورود انجام شد، اما نشست امن دریافت نشد.");
                return new Object[]{response.sessionCookie, response.json, e, n};
            }, result -> {
                if (!result.ok()) { cloudMessage = message(result.error); renderLogin(); return; }
                Object[] values = (Object[]) result.value;
                sessionCookie = (String) values[0];
                JSONObject response = (JSONObject) values[1];
                profileEmail = String.valueOf(values[2]);
                JSONObject user = response.optJSONObject("user");
                profileName = user == null ? String.valueOf(values[3]) : user.optString("name", String.valueOf(values[3]));
                if (profileName.isEmpty()) profileName = "دانش‌آموز";
                if (user != null) studyField = user.optString("study_field", studyField);
                prefs.edit().putString("cookie", sessionCookie).putBoolean("offline", false)
                        .putString("name", profileName).putString("email", profileEmail)
                        .putString("study_field", studyField).apply();
                loginVisible = false;
                currentTab = TAB_HOME;
                render();
                syncAllAsync(true);
            });
        });
        inner.addView(submit, Ui.lp(this, -1, 50));
        TextView toggle = Ui.centerText(this, registerMode ? "حساب دارید؟ ورود" : "حساب ندارید؟ ثبت‌نام", 13, Ui.CYAN, true);
        toggle.setPadding(0, Ui.dp(this, 17), 0, Ui.dp(this, 10));
        toggle.setClickable(true);
        toggle.setOnClickListener(v -> { registerMode = !registerMode; cloudMessage = ""; renderLogin(); });
        inner.addView(toggle);
        TextView offline = Ui.button(this, "ادامه به‌صورت آفلاین", Ui.SURFACE_2, Ui.TEXT, () -> {
            prefs.edit().putBoolean("offline", true).apply();
            sessionCookie = "";
            loginVisible = false;
            cloudMessage = "";
            ensureDefaultSubjects();
            currentTab = TAB_HOME;
            render();
        });
        LinearLayout.LayoutParams offLp = Ui.lp(this, -1, 48);
        offLp.setMargins(0, Ui.dp(this, 14), 0, 0);
        inner.addView(offline, offLp);
        TextView hint = Ui.centerText(this, "بدون حساب هم می‌توانید همه امکانات مطالعه را روی همین دستگاه استفاده کنید.", 11, Ui.MUTED, false);
        hint.setPadding(Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10), 0);
        inner.addView(hint, Ui.lp(this, -1, -2));
        page.addView(inner, Ui.lp(this, -1, -2));
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
        setContentView(scroll);
    }

    private ScrollView scrollPage(LinearLayout content) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(Ui.BG);
        content.setPadding(Ui.dp(this, 15), Ui.dp(this, 12), Ui.dp(this, 15), Ui.dp(this, 22));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        return scroll;
    }

    private View renderHome() {
        LinearLayout page = Ui.column(this);
        page.addView(buildCountdownCard(), Ui.lp(this, -1, -2));
        LinearLayout.LayoutParams next = Ui.lp(this, -1, -2); next.setMargins(0, Ui.dp(this, 13), 0, 0);
        page.addView(buildTodaySchedule(), next);

        List<StadaDatabase.LogEntry> todayLogs = db.logs(PersianDates.todayIso(), PersianDates.todayIso(), 0);
        long seconds = 0; int tests = 0; int pages = 0;
        for (StadaDatabase.LogEntry log : todayLogs) { seconds += log.durationSeconds; tests += log.testsTotal; pages += log.pagesCount; }
        LinearLayout stats = Ui.row(this);
        stats.addView(statCard("مطالعه امروز", PersianDates.duration((int) seconds), "clock", Ui.GREEN), new LinearLayout.LayoutParams(0, Ui.dp(this, 100), 1));
        TextView gap = Ui.text(this, "", 1, Ui.TEXT, false); stats.addView(gap, Ui.lp(this, 8, 1));
        stats.addView(statCard("تست‌های امروز", PersianDates.toFa(String.valueOf(tests)), "log", Ui.CYAN), new LinearLayout.LayoutParams(0, Ui.dp(this, 100), 1));
        LinearLayout.LayoutParams statsLp = Ui.lp(this, -1, -2); statsLp.setMargins(0, Ui.dp(this, 13), 0, 0); page.addView(stats, statsLp);
        LinearLayout stats2 = Ui.row(this);
        stats2.addView(statCard("صفحه‌های امروز", PersianDates.toFa(String.valueOf(pages)), "book", Ui.PURPLE), new LinearLayout.LayoutParams(0, Ui.dp(this, 100), 1));
        TextView gap2 = Ui.text(this, "", 1, Ui.TEXT, false); stats2.addView(gap2, Ui.lp(this, 8, 1));
        int streak = currentStreak();
        stats2.addView(statCard("استریک فعلی", PersianDates.toFa(String.valueOf(streak)) + " روز", "flame", Ui.ORANGE), new LinearLayout.LayoutParams(0, Ui.dp(this, 100), 1));
        LinearLayout.LayoutParams stats2Lp = Ui.lp(this, -1, -2); stats2Lp.setMargins(0, Ui.dp(this, 8), 0, 0); page.addView(stats2, stats2Lp);

        LinearLayout progress = Ui.card(this);
        addSectionTitle(progress, "پیشرفت هدف مطالعه", "target", Ui.CYAN);
        List<StadaDatabase.LogEntry> all = db.logs(null, null, 0);
        long overallSeconds = 0; for (StadaDatabase.LogEntry log : all) overallSeconds += log.durationSeconds;
        int goalSeconds = Math.max(1, targetHours * 3600);
        int pct = Math.min(100, (int) (overallSeconds * 100 / goalSeconds));
        progress.addView(Ui.text(this, PersianDates.duration((int) overallSeconds) + " از " + PersianDates.toFa(String.valueOf(targetHours)) + " ساعت", 13, Ui.TEXT, true));
        android.widget.ProgressBar bar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100); bar.setProgress(pct); bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.GREEN));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF26364A));
        LinearLayout.LayoutParams barLp = Ui.lp(this, -1, 8); barLp.setMargins(0, Ui.dp(this, 12), 0, Ui.dp(this, 5)); progress.addView(bar, barLp);
        progress.addView(Ui.text(this, PersianDates.toFa(String.valueOf(pct)) + "٪ از هدف کلی", 11, Ui.MUTED, false));
        LinearLayout.LayoutParams pLp = Ui.lp(this, -1, -2); pLp.setMargins(0, Ui.dp(this, 13), 0, 0); page.addView(progress, pLp);

        LinearLayout recent = Ui.card(this);
        addSectionTitle(recent, "آخرین گزارش‌ها", "reports", Ui.PURPLE);
        List<StadaDatabase.LogEntry> logs = db.logs(null, null, 5);
        if (logs.isEmpty()) recent.addView(Ui.text(this, "هنوز گزارشی ثبت نشده است. اولین جلسه مطالعه‌تان را ثبت کنید.", 12, Ui.MUTED, false));
        else for (StadaDatabase.LogEntry log : logs) addLogSummary(recent, log, false);
        LinearLayout.LayoutParams rLp = Ui.lp(this, -1, -2); rLp.setMargins(0, Ui.dp(this, 13), 0, 0); page.addView(recent, rLp);
        return scrollPage(page);
    }

    private View buildCountdownCard() {
        LinearLayout card = Ui.column(this);
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 17), Ui.dp(this, 18), Ui.dp(this, 18));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF0E3841, 0xFF102333, 0xFF142235});
        bg.setCornerRadius(Ui.dp(this, 22)); bg.setStroke(Ui.dp(this, 1), 0xFF22515A); card.setBackground(bg);
        LinearLayout title = Ui.row(this);
        VectorIconView icon = new VectorIconView(this, "target", Ui.GREEN);
        title.addView(icon, Ui.lp(this, 21, 21));
        TextView label = Ui.text(this, "روزشمار آزمون", 14, Ui.GREEN, true);
        label.setPadding(Ui.dp(this, 7), 0, 0, 0); title.addView(label);
        TextView edit = Ui.text(this, "تنظیم", 11, Ui.CYAN, true);
        edit.setGravity(Gravity.CENTER); edit.setPadding(Ui.dp(this, 10), Ui.dp(this, 7), Ui.dp(this, 10), Ui.dp(this, 7));
        edit.setBackground(Ui.shape(0xFF102D39, 0xFF24505E, 10)); edit.setClickable(true);
        edit.setOnClickListener(v -> { currentTab = TAB_SETTINGS; render(); });
        title.addView(edit, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(title);
        int days = PersianDates.daysUntil(examDate);
        TextView number = Ui.text(this, PersianDates.toFa(String.valueOf(days)), 52, Ui.TEXT, true);
        number.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        number.setPadding(0, Ui.dp(this, 10), 0, 0);
        card.addView(number);
        card.addView(Ui.text(this, "روز تا آزمون هدف", 13, Ui.MUTED, false));
        String dateLine = (examDate == null || examDate.isEmpty()) ? "تاریخ آزمون را در تنظیمات تعیین کنید" : "تاریخ آزمون: " + PersianDates.jalali(examDate) + "  ·  " + studyField;
        TextView sub = Ui.text(this, dateLine, 11, 0xFFB8C8D8, false);
        sub.setPadding(0, Ui.dp(this, 8), 0, 0); card.addView(sub);
        return card;
    }

    private View buildTodaySchedule() {
        LinearLayout card = Ui.card(this);
        addSectionTitle(card, "برنامه روز", "planner", Ui.CYAN);
        String today = PersianDates.todayIso();
        List<StadaDatabase.PlanEntry> plans = db.plans(today, today);
        if (plans.isEmpty()) {
            card.addView(Ui.text(this, "برای امروز هنوز برنامه‌ای ندارید.", 12, Ui.MUTED, false));
            TextView add = Ui.button(this, "افزودن برنامه امروز", 0xFF0E3038, Ui.GREEN, () -> { plannerWeekOffset = 0; selectedDayIndex = iranianDayIndex(today); currentTab = TAB_PLANNER; render(); });
            LinearLayout.LayoutParams a = Ui.lp(this, -1, 42); a.setMargins(0, Ui.dp(this, 11), 0, 0); card.addView(add, a);
        } else {
            for (StadaDatabase.PlanEntry p : plans) addPlanSummary(card, p, true);
            TextView open = Ui.outlinedButton(this, "مشاهده برنامه کامل", Ui.CYAN, () -> { plannerWeekOffset = 0; selectedDayIndex = iranianDayIndex(today); currentTab = TAB_PLANNER; render(); });
            LinearLayout.LayoutParams o = Ui.lp(this, -1, 40); o.setMargins(0, Ui.dp(this, 8), 0, 0); card.addView(open, o);
        }
        return card;
    }

    private View statCard(String title, String value, String icon, int accent) {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 11), Ui.dp(this, 12), Ui.dp(this, 11));
        LinearLayout top = Ui.row(this);
        VectorIconView iv = new VectorIconView(this, icon, accent); top.addView(iv, Ui.lp(this, 17, 17));
        TextView t = Ui.text(this, title, 10, Ui.MUTED, true); t.setPadding(Ui.dp(this, 5), 0, 0, 0); top.addView(t);
        card.addView(top);
        TextView v = Ui.text(this, value, 16, accent, true); v.setPadding(0, Ui.dp(this, 9), 0, 0); card.addView(v);
        return card;
    }

    private void addSectionTitle(LinearLayout parent, String title, String icon, int accent) {
        LinearLayout row = Ui.row(this);
        VectorIconView iv = new VectorIconView(this, icon, accent); row.addView(iv, Ui.lp(this, 19, 19));
        TextView tv = Ui.text(this, title, 14, Ui.TEXT, true); tv.setPadding(Ui.dp(this, 7), 0, 0, 0); row.addView(tv);
        LinearLayout.LayoutParams p = Ui.lp(this, -1, 30); p.setMargins(0, 0, 0, Ui.dp(this, 8)); parent.addView(row, p);
    }

    private void addLogSummary(LinearLayout parent, StadaDatabase.LogEntry log, boolean compact) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        row.setBackground(Ui.shape(0xFF121F30, 0xFF1E2C3E, 13));
        LinearLayout content = Ui.column(this);
        LinearLayout heading = Ui.row(this);
        View dot = new View(this); dot.setBackground(Ui.shape(parseColor(log.subjectColor), parseColor(log.subjectColor), 8));
        heading.addView(dot, Ui.lp(this, 8, 8));
        TextView subject = Ui.text(this, log.subjectName, 12, Ui.TEXT, true); subject.setPadding(Ui.dp(this, 7), 0, 0, 0); heading.addView(subject);
        TextView date = Ui.text(this, PersianDates.jalali(log.date), 10, Ui.MUTED, false);
        LinearLayout.LayoutParams dateLp = new LinearLayout.LayoutParams(0, -2, 1); date.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL); heading.addView(date, dateLp);
        content.addView(heading);
        if (!log.topic.isEmpty()) content.addView(Ui.text(this, log.topic, 11, 0xFFCDD6E1, false), Ui.lp(this, -1, -2));
        String summary = PersianDates.duration(log.durationSeconds);
        if (log.pagesCount > 0) summary += "  ·  " + PersianDates.toFa(String.valueOf(log.pagesCount)) + " صفحه";
        if (log.testsTotal > 0) summary += "  ·  " + PersianDates.toFa(String.valueOf(log.testsTotal)) + " تست";
        content.addView(Ui.text(this, summary, 10, Ui.MUTED, false));
        row.addView(content, new LinearLayout.LayoutParams(0, -2, 1));
        if (!compact) {
            LinearLayout action = Ui.row(this); action.setGravity(Gravity.CENTER);
            VectorIconView del = new VectorIconView(this, "delete", Ui.RED); action.addView(del, Ui.lp(this, 18, 18));
            action.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
            action.setOnClickListener(v -> confirmDeleteLog(log)); row.addView(action, Ui.lp(this, 34, 36));
        }
        LinearLayout.LayoutParams lp = Ui.lp(this, -1, -2); lp.setMargins(0, 0, 0, Ui.dp(this, 7)); parent.addView(row, lp);
    }

    private void addPlanSummary(LinearLayout parent, StadaDatabase.PlanEntry p, boolean compact) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        row.setBackground(Ui.shape(0xFF121F30, 0xFF22364A, 12));
        View stripe = new View(this); stripe.setBackground(Ui.shape(parseColor(p.subjectColor), parseColor(p.subjectColor), 4));
        row.addView(stripe, Ui.lp(this, 3, 43));
        LinearLayout body = Ui.column(this); body.setPadding(Ui.dp(this, 9), 0, 0, 0);
        body.addView(Ui.text(this, p.startTime + " تا " + p.endTime + "  ·  " + p.subjectName, 11, Ui.CYAN, true));
        body.addView(Ui.text(this, p.topic, 12, Ui.TEXT, true));
        if (!p.source.isEmpty()) body.addView(Ui.text(this, p.source, 10, Ui.MUTED, false));
        row.addView(body, new LinearLayout.LayoutParams(0, -2, 1));
        if (p.completed) {
            TextView done = Ui.centerText(this, "انجام شد", 9, Ui.GREEN, true); done.setPadding(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4)); done.setBackground(Ui.shape(0xFF10352F, 0xFF1D5A4E, 9)); row.addView(done, Ui.lp(this, -2, -2));
        }
        LinearLayout.LayoutParams lp = Ui.lp(this, -1, -2); lp.setMargins(0, 0, 0, Ui.dp(this, 7)); parent.addView(row, lp);
    }

    private void addField(LinearLayout parent, String label, View field) {
        parent.addView(Ui.label(this, label));
        parent.addView(field, Ui.lp(this, -1, -2));
    }

    private View renderLog() {
        LinearLayout page = Ui.column(this);
        screenHeading(page, "ثبت گزارش مطالعه و تست", "ثبت ساعت، مبحث، منبع، صفحه و نتیجه تست در یک فرم", "log", Ui.GREEN);
        LinearLayout form = Ui.card(this);
        addSectionTitle(form, "گزارش جدید", "edit", Ui.GREEN);
        List<StadaDatabase.Subject> subjects = db.subjects();
        Spinner subject = subjectSpinner(subjects, prefillSubjectId);
        addField(form, "درس", subject);

        final String[] date = {PersianDates.todayIso()};
        TextView dateButton = Ui.outlinedButton(this, "تاریخ: " + PersianDates.jalali(date[0]), Ui.CYAN, null);
        dateButton.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        dateButton.setOnClickListener(v -> showDatePicker(date[0], selected -> {
            date[0] = selected; dateButton.setText("تاریخ: " + PersianDates.jalali(selected));
        }));
        addField(form, "روز مطالعه", dateButton);

        LinearLayout duration = Ui.row(this);
        EditText hours = Ui.input(this, "ساعت", InputType.TYPE_CLASS_NUMBER, false);
        EditText mins = Ui.input(this, "دقیقه", InputType.TYPE_CLASS_NUMBER, false);
        int initial = prefillMinutes > 0 ? prefillMinutes : 0;
        hours.setText(String.valueOf(initial / 60)); mins.setText(String.valueOf(initial % 60));
        duration.addView(hours, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1));
        TextView gap = Ui.text(this, "", 1, Ui.TEXT, false); duration.addView(gap, Ui.lp(this, 8, 1));
        duration.addView(mins, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1));
        addField(form, "مدت مطالعه", duration);
        LinearLayout quick = Ui.row(this);
        for (int value : new int[]{25, 45, 90}) {
            TextView pill = Ui.outlinedButton(this, PersianDates.toFa(String.valueOf(value)) + " دقیقه", Ui.CYAN,
                    () -> { hours.setText(String.valueOf(value / 60)); mins.setText(String.valueOf(value % 60)); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 38), 1); p.setMargins(0, 0, Ui.dp(this, 5), 0); quick.addView(pill, p);
        }
        LinearLayout.LayoutParams qlp = Ui.lp(this, -1, -2); qlp.setMargins(0, Ui.dp(this, 8), 0, 0); form.addView(quick, qlp);

        EditText topic = Ui.input(this, "مثلاً: فصل دوم، حرکت‌شناسی", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, false);
        topic.setText(prefillTopic); addField(form, "مبحث", topic);
        EditText source = Ui.input(this, "نام کتاب یا منبع", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, false);
        source.setText(prefillSource); addField(form, "منبع مطالعه", source);

        LinearLayout pagesRow = Ui.row(this);
        EditText pageFrom = Ui.input(this, "از صفحه", InputType.TYPE_CLASS_NUMBER, false);
        EditText pageTo = Ui.input(this, "تا صفحه", InputType.TYPE_CLASS_NUMBER, false);
        pagesRow.addView(pageFrom, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1));
        TextView pageGap = Ui.text(this, "", 1, Ui.TEXT, false); pagesRow.addView(pageGap, Ui.lp(this, 8, 1));
        pagesRow.addView(pageTo, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1));
        addField(form, "بازه صفحات (اختیاری)", pagesRow);
        TextView pageHint = Ui.text(this, "تعداد صفحه به‌صورت خودکار محاسبه می‌شود.", 10, Ui.MUTED, false);
        pageHint.setPadding(0, Ui.dp(this, 5), 0, 0); form.addView(pageHint);

        LinearLayout tests = Ui.row(this);
        EditText total = Ui.input(this, "کل تست", InputType.TYPE_CLASS_NUMBER, false);
        EditText wrong = Ui.input(this, "غلط", InputType.TYPE_CLASS_NUMBER, false);
        EditText blank = Ui.input(this, "نزده", InputType.TYPE_CLASS_NUMBER, false);
        for (EditText e : new EditText[]{total, wrong, blank}) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1); p.setMargins(0, 0, Ui.dp(this, 5), 0); tests.addView(e, p);
        }
        addField(form, "نتیجه تست‌زنی", tests);
        TextView preview = Ui.text(this, "درصد دقت و نمره کنکور پس از ثبت محاسبه می‌شود.", 11, Ui.CYAN, true);
        preview.setPadding(0, Ui.dp(this, 7), 0, 0); form.addView(preview);
        TextWatcher tester = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                preview.setText(testPreviewText(total.getText().toString(), wrong.getText().toString(), blank.getText().toString()));
            }
            public void afterTextChanged(Editable s) {}
        };
        total.addTextChangedListener(tester); wrong.addTextChangedListener(tester); blank.addTextChangedListener(tester);

        EditText note = Ui.input(this, "یادداشت جلسه (اختیاری)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, true);
        addField(form, "یادداشت", note);
        TextView save = Ui.button(this, "ذخیره گزارش", Ui.GREEN, Ui.BG, () -> submitLog(subject, date[0], hours, mins, topic, source, pageFrom, pageTo, total, wrong, blank, note));
        LinearLayout.LayoutParams saveLp = Ui.lp(this, -1, 50); saveLp.setMargins(0, Ui.dp(this, 15), 0, 0); form.addView(save, saveLp);
        page.addView(form);

        LinearLayout recent = Ui.card(this);
        addSectionTitle(recent, "گزارش‌های اخیر", "reports", Ui.PURPLE);
        List<StadaDatabase.LogEntry> logs = db.logs(null, null, 30);
        if (logs.isEmpty()) recent.addView(Ui.text(this, "هنوز گزارشی ثبت نشده است.", 12, Ui.MUTED, false));
        else for (StadaDatabase.LogEntry log : logs) addLogSummary(recent, log, false);
        LinearLayout.LayoutParams r = Ui.lp(this, -1, -2); r.setMargins(0, Ui.dp(this, 13), 0, 0); page.addView(recent, r);
        return scrollPage(page);
    }

    private String testPreviewText(String totalText, String wrongText, String blankText) {
        int total = parseInt(totalText, 0), wrong = parseInt(wrongText, 0), blank = parseInt(blankText, 0);
        if (total <= 0) return "درصد دقت و نمره کنکور پس از ثبت محاسبه می‌شود.";
        if (wrong + blank > total) return "مجموع غلط و نزده نباید از تعداد کل بیشتر باشد.";
        double accuracy = (total - wrong - blank) * 100.0 / total;
        double konkur = Math.max(0, (total - wrong - blank - wrong / 3.0) * 100.0 / total);
        return "دقت: " + PersianDates.toFa(String.format(Locale.US, "%.1f", accuracy)) + "٪   ·   نمره کنکور: " + PersianDates.toFa(String.format(Locale.US, "%.1f", konkur)) + "٪";
    }

    private void submitLog(Spinner subjectSpinner, String date, EditText hours, EditText mins, EditText topic,
                           EditText source, EditText pageFrom, EditText pageTo, EditText total, EditText wrong,
                           EditText blank, EditText note) {
        long subjectId = selectedSubjectId(subjectSpinner);
        int h = parseInt(hours.getText().toString(), 0), m = parseInt(mins.getText().toString(), 0);
        int seconds = Math.max(0, h * 3600 + m * 60);
        int from = pageFrom.getText().length() == 0 ? -1 : parseInt(pageFrom.getText().toString(), -1);
        int to = pageTo.getText().length() == 0 ? -1 : parseInt(pageTo.getText().toString(), -1);
        int pages = from >= 0 && to >= from ? to - from + 1 : 0;
        int tests = parseInt(total.getText().toString(), 0);
        int wrongCount = wrong.getText().length() == 0 ? -1 : parseInt(wrong.getText().toString(), -1);
        int blankCount = blank.getText().length() == 0 ? -1 : parseInt(blank.getText().toString(), -1);
        if (seconds <= 0 && pages <= 0 && tests <= 0) { toast("حداقل زمان، صفحه یا تعداد تست را وارد کنید"); return; }
        if (from >= 0 && to >= 0 && to < from) { toast("صفحه پایان نباید کمتر از صفحه شروع باشد"); return; }
        if (tests > 0 && wrongCount >= 0 && wrongCount + Math.max(0, blankCount) > tests) { toast("مجموع غلط و نزده از تعداد تست بیشتر است"); return; }
        long id = db.createLog(subjectId, date, seconds, topic.getText().toString(), source.getText().toString(), from, to, pages,
                tests, wrongCount, blankCount, note.getText().toString());
        prefillSubjectId = 0; prefillTopic = ""; prefillSource = ""; prefillMinutes = 0;
        toast("گزارش با موفقیت ذخیره شد");
        if (!sessionCookie.isEmpty()) syncAllAsync(false);
        currentTab = TAB_LOG; render();
    }

    private View renderPlanner() {
        LinearLayout page = Ui.column(this);
        screenHeading(page, "برنامه‌ریزی هفتگی", "برنامه باکس‌های مطالعه از شنبه تا جمعه", "planner", Ui.CYAN);
        String today = PersianDates.todayIso();
        if (!plannerReady) { selectedDayIndex = iranianDayIndex(today); plannerReady = true; }
        LinearLayout week = Ui.row(this);
        TextView thisWeek = Ui.outlinedButton(this, "هفته جاری", plannerWeekOffset == 0 ? Ui.CYAN : Ui.MUTED, () -> { plannerWeekOffset = 0; selectedDayIndex = iranianDayIndex(today); render(); });
        TextView nextWeek = Ui.outlinedButton(this, "هفته بعد", plannerWeekOffset == 1 ? Ui.CYAN : Ui.MUTED, () -> { plannerWeekOffset = 1; selectedDayIndex = 0; render(); });
        week.addView(thisWeek, new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1));
        TextView gap = Ui.text(this, "", 1, Ui.TEXT, false); week.addView(gap, Ui.lp(this, 7, 1));
        week.addView(nextWeek, new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1));
        LinearLayout.LayoutParams w = Ui.lp(this, -1, -2); w.setMargins(0, 0, 0, Ui.dp(this, 11)); page.addView(week, w);

        String weekStart = PersianDates.shiftIso(PersianDates.weekStartSaturday(today), plannerWeekOffset * 7);
        LinearLayout days = Ui.row(this); days.setGravity(Gravity.CENTER);
        for (int i = 0; i < 7; i++) {
            final int day = i;
            String date = PersianDates.shiftIso(weekStart, i);
            LinearLayout chip = Ui.column(this); chip.setGravity(Gravity.CENTER);
            boolean selected = i == selectedDayIndex;
            chip.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            chip.setBackground(Ui.shape(selected ? 0xFF10352F : Ui.SURFACE, selected ? 0xFF227060 : Ui.BORDER, 13));
            chip.addView(Ui.centerText(this, DAYS[i], 9, selected ? Ui.GREEN : Ui.MUTED, selected));
            TextView dayNum = Ui.centerText(this, PersianDates.jalali(date).substring(8), 12, selected ? Ui.TEXT : Ui.MUTED, true);
            dayNum.setPadding(0, Ui.dp(this, 3), 0, 0); chip.addView(dayNum);
            chip.setOnClickListener(v -> { selectedDayIndex = day; render(); });
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(0, Ui.dp(this, 53), 1); dp.setMargins(0, 0, Ui.dp(this, 3), 0); days.addView(chip, dp);
        }
        page.addView(days, Ui.lp(this, -1, -2));
        String selectedDate = PersianDates.shiftIso(weekStart, selectedDayIndex);
        TextView dateLabel = Ui.text(this, DAYS[selectedDayIndex] + "  ·  " + PersianDates.jalali(selectedDate), 12, Ui.TEXT, true);
        dateLabel.setPadding(Ui.dp(this, 3), Ui.dp(this, 11), 0, Ui.dp(this, 8)); page.addView(dateLabel);

        LinearLayout form = Ui.card(this);
        addSectionTitle(form, "افزودن باکس مطالعه", "plus", Ui.GREEN);
        Spinner subject = subjectSpinner(db.subjects(), 0); addField(form, "درس", subject);
        EditText topic = Ui.input(this, "مبحث مورد مطالعه", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, false); addField(form, "مبحث", topic);
        EditText source = Ui.input(this, "کتاب یا توضیح منبع (اختیاری)", InputType.TYPE_CLASS_TEXT, false); addField(form, "منبع", source);
        LinearLayout timeRow = Ui.row(this);
        TextView start = Ui.outlinedButton(this, "شروع  " + plannerStart, Ui.CYAN, null);
        TextView end = Ui.outlinedButton(this, "پایان  " + plannerEnd, Ui.CYAN, null);
        start.setOnClickListener(v -> showTimePicker(plannerStart, value -> { plannerStart = value; start.setText("شروع  " + value); }));
        end.setOnClickListener(v -> showTimePicker(plannerEnd, value -> { plannerEnd = value; end.setText("پایان  " + value); }));
        timeRow.addView(start, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));
        TextView tg = Ui.text(this, "", 1, Ui.TEXT, false); timeRow.addView(tg, Ui.lp(this, 8, 1));
        timeRow.addView(end, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));
        addField(form, "بازه زمانی", timeRow);
        TextView save = Ui.button(this, "ثبت در برنامه", Ui.GREEN, Ui.BG, () -> {
            String t = topic.getText().toString().trim();
            int minutes = PersianDates.minutesBetween(plannerStart, plannerEnd);
            if (t.isEmpty()) { toast("مبحث برنامه را وارد کنید"); return; }
            if (minutes <= 0) { toast("زمان پایان باید بعد از زمان شروع باشد"); return; }
            db.createPlan(selectedSubjectId(subject), selectedDate, plannerStart, plannerEnd, minutes, t, source.getText().toString());
            toast("باکس برنامه ثبت شد");
            if (!sessionCookie.isEmpty()) syncAllAsync(false);
            render();
        });
        LinearLayout.LayoutParams saveLp = Ui.lp(this, -1, 47); saveLp.setMargins(0, Ui.dp(this, 13), 0, 0); form.addView(save, saveLp);
        LinearLayout.LayoutParams formLp = Ui.lp(this, -1, -2); formLp.setMargins(0, Ui.dp(this, 11), 0, 0); page.addView(form, formLp);

        LinearLayout list = Ui.card(this);
        addSectionTitle(list, "برنامه این روز", "calendar", Ui.CYAN);
        List<StadaDatabase.PlanEntry> plans = db.plans(selectedDate, selectedDate);
        if (plans.isEmpty()) list.addView(Ui.text(this, "برای این روز باکسی ثبت نشده است.", 12, Ui.MUTED, false));
        else for (StadaDatabase.PlanEntry p : plans) addPlannerCard(list, p);
        LinearLayout.LayoutParams listLp = Ui.lp(this, -1, -2); listLp.setMargins(0, Ui.dp(this, 12), 0, 0); page.addView(list, listLp);
        return scrollPage(page);
    }

    private void addPlannerCard(LinearLayout parent, StadaDatabase.PlanEntry p) {
        LinearLayout card = Ui.row(this);
        card.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        card.setBackground(Ui.shape(p.completed ? 0xFF10241F : 0xFF121F30, p.completed ? 0xFF245044 : Ui.BORDER, 13));
        LinearLayout check = Ui.row(this); check.setGravity(Gravity.CENTER);
        VectorIconView icon = new VectorIconView(this, p.completed ? "check" : "clock", p.completed ? Ui.GREEN : Ui.MUTED);
        check.addView(icon, Ui.lp(this, 20, 20)); check.setOnClickListener(v -> togglePlan(p));
        card.addView(check, Ui.lp(this, 34, 38));
        LinearLayout body = Ui.column(this); body.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 5), 0);
        body.addView(Ui.text(this, p.startTime + " تا " + p.endTime + "  ·  " + p.subjectName, 11, Ui.CYAN, true));
        body.addView(Ui.text(this, p.topic, 12, p.completed ? Ui.MUTED : Ui.TEXT, true));
        body.addView(Ui.text(this, PersianDates.toFa(String.valueOf(p.minutes)) + " دقیقه", 10, Ui.MUTED, false));
        card.addView(body, new LinearLayout.LayoutParams(0, -2, 1));
        TextView toLog = Ui.outlinedButton(this, "ثبت", Ui.GREEN, () -> openPlanAsLog(p));
        card.addView(toLog, Ui.lp(this, -2, 36));
        LinearLayout.LayoutParams lp = Ui.lp(this, -1, -2); lp.setMargins(0, 0, 0, Ui.dp(this, 7)); parent.addView(card, lp);
        card.setOnLongClickListener(v -> { confirmDeletePlan(p); return true; });
    }

    private void togglePlan(StadaDatabase.PlanEntry plan) {
        boolean next = !plan.completed;
        db.setPlanCompleted(plan.id, next);
        if (!sessionCookie.isEmpty() && plan.remoteId > 0) {
            async(() -> {
                StadaApi.Response r = StadaApi.request("PATCH", "/api/planner/" + plan.remoteId, sessionCookie,
                        StadaApi.json("is_completed", next));
                if (!r.ok()) throw new IOException(r.errorMessage()); return true;
            }, result -> { if (!result.ok()) toast("تغییر به سرور همگام نشد؛ بعداً دوباره تلاش می‌کنیم."); render(); });
        } else render();
    }

    private void openPlanAsLog(StadaDatabase.PlanEntry plan) {
        prefillSubjectId = plan.subjectId;
        prefillTopic = plan.topic;
        prefillSource = plan.source;
        prefillMinutes = plan.minutes;
        currentTab = TAB_LOG;
        render();
    }

    private View renderPomodoro() {
        LinearLayout page = Ui.column(this);
        screenHeading(page, "تایمر پومودورو", "جلسه‌های تمرکز با ثبت خودکار زمان مطالعه", "pomo", Ui.PURPLE);
        LinearLayout card = Ui.card(this);
        addSectionTitle(card, timerWorkMode ? "زمان تمرکز" : "زمان استراحت", "timer", timerWorkMode ? Ui.GREEN : Ui.CYAN);
        timerDial = new TimerDialView(this);
        LinearLayout dialWrap = Ui.row(this); dialWrap.setGravity(Gravity.CENTER);
        dialWrap.addView(timerDial, Ui.lp(this, 224, 224));
        LinearLayout.LayoutParams d = Ui.lp(this, -1, 236); d.setMargins(0, Ui.dp(this, 4), 0, Ui.dp(this, 6)); card.addView(dialWrap, d);

        LinearLayout modes = Ui.row(this);
        TextView workMode = Ui.outlinedButton(this, "مطالعه", timerWorkMode ? Ui.GREEN : Ui.MUTED, () -> selectTimerMode(true));
        TextView breakMode = Ui.outlinedButton(this, "استراحت", !timerWorkMode ? Ui.CYAN : Ui.MUTED, () -> selectTimerMode(false));
        modes.addView(workMode, new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1));
        TextView mg = Ui.text(this, "", 1, Ui.TEXT, false); modes.addView(mg, Ui.lp(this, 8, 1));
        modes.addView(breakMode, new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1));
        LinearLayout.LayoutParams ml = Ui.lp(this, -1, -2); ml.setMargins(0, 0, 0, Ui.dp(this, 8)); card.addView(modes, ml);
        int[] values = timerWorkMode ? new int[]{25, 45, 90} : new int[]{5, 15, 30};
        int selected = timerWorkMode ? workMinutes : breakMinutes;
        LinearLayout choices = Ui.row(this);
        for (int value : values) {
            TextView choice = Ui.outlinedButton(this, PersianDates.toFa(String.valueOf(value)) + " دقیقه", value == selected ? Ui.GREEN : Ui.MUTED, () -> selectTimerLength(value));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1); cp.setMargins(0, 0, Ui.dp(this, 5), 0); choices.addView(choice, cp);
        }
        card.addView(choices);

        Spinner subject = subjectSpinner(db.subjects(), pomoSubjectId);
        addField(card, "درس جلسه", subject);
        EditText topic = Ui.input(this, "مبحثی که روی آن تمرکز می‌کنید", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, false);
        topic.setText(pomoTopic);
        topic.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { pomoTopic = s.toString(); }
            public void afterTextChanged(Editable s) {}
        });
        addField(card, "مبحث (اختیاری)", topic);
        subject.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < db.subjects().size()) pomoSubjectId = db.subjects().get(position).id;
            }
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        LinearLayout controls = Ui.row(this);
        TextView startPause = Ui.button(this, timerRunning ? "توقف موقت" : "شروع تمرکز", Ui.GREEN, Ui.BG, () -> {
            if (timerRunning) pauseTimer(); else startTimer();
        });
        TextView reset = Ui.outlinedButton(this, "بازنشانی", Ui.TEXT, this::resetTimer);
        controls.addView(startPause, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1));
        TextView cg = Ui.text(this, "", 1, Ui.TEXT, false); controls.addView(cg, Ui.lp(this, 8, 1));
        controls.addView(reset, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1));
        LinearLayout.LayoutParams cl = Ui.lp(this, -1, -2); cl.setMargins(0, Ui.dp(this, 15), 0, 0); card.addView(controls, cl);
        TextView hint = Ui.text(this, "پس از پایان بازه مطالعه، زمان جلسه به گزارش‌های شما اضافه می‌شود.", 10, Ui.MUTED, false);
        hint.setGravity(Gravity.CENTER); hint.setPadding(0, Ui.dp(this, 11), 0, 0); card.addView(hint);
        page.addView(card);
        return scrollPage(page);
    }

    private void selectTimerMode(boolean work) {
        if (timerRunning) pauseTimer();
        timerWorkMode = work;
        setTimerLength(work ? workMinutes : breakMinutes);
        render();
    }

    private void selectTimerLength(int minutes) {
        if (timerRunning) pauseTimer();
        if (timerWorkMode) workMinutes = minutes; else breakMinutes = minutes;
        setTimerLength(minutes);
        persistTimer();
        render();
    }

    private void setTimerLength(int minutes) {
        timerTotalMs = Math.max(1, minutes) * 60L * 1000L;
        timerRemainingMs = timerTotalMs;
        timerEndAt = 0;
        persistTimer();
    }

    private void startTimer() {
        if (timerRemainingMs <= 0) setTimerLength(timerWorkMode ? workMinutes : breakMinutes);
        timerEndAt = System.currentTimeMillis() + timerRemainingMs;
        timerRunning = true;
        persistTimer();
        if (currentTab == TAB_POMODORO) render();
        handler.removeCallbacks(timerTick);
        handler.post(timerTick);
    }

    private void pauseTimer() {
        if (timerRunning) timerRemainingMs = Math.max(0, timerEndAt - System.currentTimeMillis());
        timerRunning = false;
        timerEndAt = 0;
        persistTimer();
        handler.removeCallbacks(timerTick);
        if (currentTab == TAB_POMODORO) render();
    }

    private void resetTimer() {
        timerRunning = false; timerEndAt = 0;
        setTimerLength(timerWorkMode ? workMinutes : breakMinutes);
        handler.removeCallbacks(timerTick);
        if (currentTab == TAB_POMODORO) render();
    }

    private void tickTimer() {
        if (!timerRunning) return;
        timerRemainingMs = Math.max(0, timerEndAt - System.currentTimeMillis());
        if (timerRemainingMs <= 0) { finishTimer(); return; }
        updateTimerView();
        persistTimer();
        handler.removeCallbacks(timerTick);
        handler.postDelayed(timerTick, 1000);
    }

    private void updateTimerView() {
        if (timerDial == null) return;
        long left = timerRunning ? Math.max(0, timerEndAt - System.currentTimeMillis()) : timerRemainingMs;
        int seconds = (int) Math.ceil(left / 1000.0);
        timerDial.update(seconds, (int) Math.max(1, timerTotalMs / 1000L), timerWorkMode ? Ui.GREEN : Ui.CYAN,
                timerRunning ? (timerWorkMode ? "در حال مطالعه" : "در حال استراحت") : (timerWorkMode ? "آماده تمرکز" : "آماده استراحت"));
    }

    private void finishTimer() {
        timerRunning = false; timerRemainingMs = 0; timerEndAt = 0;
        handler.removeCallbacks(timerTick);
        persistTimer();
        try { new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70).startTone(ToneGenerator.TONE_PROP_BEEP, 500); } catch (Exception ignored) { }
        try { ((Vibrator) getSystemService(VIBRATOR_SERVICE)).vibrate(250); } catch (Exception ignored) { }
        if (timerWorkMode) {
            List<StadaDatabase.Subject> subjects = db.subjects();
            if (pomoSubjectId <= 0 && !subjects.isEmpty()) pomoSubjectId = subjects.get(0).id;
            db.createLog(pomoSubjectId, PersianDates.todayIso(), workMinutes * 60, pomoTopic, "پومودورو", -1, -1, 0, 0, -1, -1, "");
            toast("جلسه تمرکز ثبت شد. زمان استراحت رسیده است.");
            timerWorkMode = false;
            timerTotalMs = breakMinutes * 60L * 1000L;
            timerRemainingMs = timerTotalMs;
            if (!sessionCookie.isEmpty()) syncAllAsync(false);
        } else {
            toast("استراحت تمام شد؛ آماده شروع جلسه بعدی هستید.");
            timerWorkMode = true;
            timerTotalMs = workMinutes * 60L * 1000L;
            timerRemainingMs = timerTotalMs;
        }
        persistTimer();
        if (currentTab == TAB_POMODORO) render();
    }

    private void persistTimer() {
        if (prefs == null) return;
        prefs.edit().putBoolean("timer_work", timerWorkMode).putBoolean("timer_running", timerRunning)
                .putInt("work_minutes", workMinutes).putInt("break_minutes", breakMinutes)
                .putLong("timer_remaining", timerRemainingMs).putLong("timer_total", timerTotalMs)
                .putLong("timer_end", timerEndAt).apply();
    }

    private View renderReports() {
        LinearLayout page = Ui.column(this);
        screenHeading(page, "گزارش‌ها و تحلیل مطالعه", "نمای روزانه، هفتگی، ماهانه و کلی با تفکیک رنگی درس‌ها", "reports", Ui.PURPLE);
        LinearLayout periods = Ui.row(this);
        String[] labels = {"روزانه", "هفتگی", "ماهانه", "کلی"};
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView item = Ui.outlinedButton(this, labels[i], reportPeriod == i ? Ui.GREEN : Ui.MUTED, () -> { reportPeriod = index; render(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 39), 1); p.setMargins(0, 0, Ui.dp(this, 4), 0); periods.addView(item, p);
        }
        LinearLayout.LayoutParams periodLp = Ui.lp(this, -1, -2); periodLp.setMargins(0, 0, 0, Ui.dp(this, 11)); page.addView(periods, periodLp);
        String today = PersianDates.todayIso();
        String from, to;
        if (reportPeriod == 0) { from = today; to = today; }
        else if (reportPeriod == 1) { from = PersianDates.weekStartSaturday(today); to = PersianDates.shiftIso(from, 6); }
        else if (reportPeriod == 2) { from = PersianDates.monthStart(today); to = PersianDates.monthEnd(today); }
        else { from = null; to = null; }
        List<StadaDatabase.LogEntry> logs = db.logs(from, to, 0);
        long seconds = 0; int pages = 0, tests = 0, correct = 0, graded = 0;
        HashMap<Long, Long> bySubject = new HashMap<>();
        for (StadaDatabase.LogEntry log : logs) {
            seconds += log.durationSeconds; pages += log.pagesCount; tests += log.testsTotal;
            if (log.testsTotal > 0 && log.testsWrong >= 0) {
                correct += Math.max(0, log.testsTotal - log.testsWrong - Math.max(0, log.testsBlank));
                graded += log.testsTotal;
            }
            bySubject.put(log.subjectId, bySubject.getOrDefault(log.subjectId, 0L) + log.durationSeconds);
        }
        double accuracy = graded == 0 ? 0 : correct * 100.0 / graded;
        LinearLayout stats = Ui.card(this);
        addSectionTitle(stats, "خلاصه دوره", "chart", Ui.PURPLE);
        addMetricRow(stats, "زمان مطالعه", PersianDates.duration((int) seconds), Ui.GREEN);
        addMetricRow(stats, "تست حل‌شده", PersianDates.toFa(String.valueOf(tests)), Ui.CYAN);
        addMetricRow(stats, "صفحه مطالعه‌شده", PersianDates.toFa(String.valueOf(pages)), Ui.PURPLE);
        addMetricRow(stats, "میانگین دقت", graded == 0 ? "—" : PersianDates.toFa(String.format(Locale.US, "%.1f%%", accuracy)), Ui.ORANGE);
        page.addView(stats);

        LinearLayout charts = Ui.card(this);
        addSectionTitle(charts, "زمان مطالعه به تفکیک درس", "reports", Ui.CYAN);
        ArrayList<SubjectBarsView.Bar> bars = new ArrayList<>();
        List<StadaDatabase.Subject> subjects = db.subjects();
        for (StadaDatabase.Subject s : subjects) {
            long value = bySubject.getOrDefault(s.id, 0L);
            if (value > 0) bars.add(new SubjectBarsView.Bar(s.name, parseColor(s.color), value));
        }
        bars.sort((a, b) -> Long.compare(b.seconds, a.seconds));
        if (bars.isEmpty()) charts.addView(Ui.text(this, "در این بازه گزارشی برای نمایش وجود ندارد.", 12, Ui.MUTED, false));
        else {
            SubjectBarsView chart = new SubjectBarsView(this); chart.setBars(bars);
            charts.addView(chart, Ui.lp(this, -1, 64 * bars.size()));
        }
        LinearLayout.LayoutParams chartLp = Ui.lp(this, -1, -2); chartLp.setMargins(0, Ui.dp(this, 11), 0, 0); page.addView(charts, chartLp);

        LinearLayout actions = Ui.card(this);
        addSectionTitle(actions, "خروجی و جزئیات", "share", Ui.GREEN);
        TextView export = Ui.button(this, "اشتراک‌گذاری فایل CSV", 0xFF0E302D, Ui.GREEN, () -> exportCsv(logs));
        actions.addView(export, Ui.lp(this, -1, 46));
        TextView details = Ui.text(this, PersianDates.toFa(String.valueOf(logs.size())) + " گزارش در این دوره", 11, Ui.MUTED, false);
        details.setPadding(0, Ui.dp(this, 9), 0, 0); actions.addView(details);
        LinearLayout.LayoutParams a = Ui.lp(this, -1, -2); a.setMargins(0, Ui.dp(this, 11), 0, 0); page.addView(actions, a);
        return scrollPage(page);
    }

    private void addMetricRow(LinearLayout parent, String title, String value, int color) {
        LinearLayout row = Ui.row(this);
        TextView left = Ui.text(this, title, 12, Ui.MUTED, false); row.addView(left, new LinearLayout.LayoutParams(0, Ui.dp(this, 33), 1));
        TextView right = Ui.text(this, value, 12, color, true); right.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL); row.addView(right);
        parent.addView(row);
    }

    private void exportCsv(List<StadaDatabase.LogEntry> logs) {
        StringBuilder csv = new StringBuilder("\uFEFFتاریخ,درس,مبحث,مدت ثانیه,منبع,صفحه شروع,صفحه پایان,تعداد صفحات,کل تست,غلط,نزده,دقت,نمره کنکور,یادداشت\n");
        for (StadaDatabase.LogEntry l : logs) {
            csv.append(csv(l.date)).append(',').append(csv(l.subjectName)).append(',').append(csv(l.topic)).append(',')
                    .append(l.durationSeconds).append(',').append(csv(l.source)).append(',')
                    .append(l.pageFrom < 0 ? "" : l.pageFrom).append(',').append(l.pageTo < 0 ? "" : l.pageTo).append(',')
                    .append(l.pagesCount).append(',').append(l.testsTotal).append(',')
                    .append(l.testsWrong < 0 ? "" : l.testsWrong).append(',').append(l.testsBlank < 0 ? "" : l.testsBlank).append(',')
                    .append(l.accuracy() < 0 ? "" : String.format(Locale.US, "%.1f", l.accuracy())).append(',')
                    .append(l.konkurScore() < 0 ? "" : String.format(Locale.US, "%.1f", l.konkurScore())).append(',')
                    .append(csv(l.note)).append('\n');
        }
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/csv"); send.putExtra(Intent.EXTRA_SUBJECT, "گزارش مطالعه stada"); send.putExtra(Intent.EXTRA_TEXT, csv.toString());
        startActivity(Intent.createChooser(send, "اشتراک‌گذاری گزارش CSV"));
    }

    private String csv(String value) {
        String v = value == null ? "" : value.replace("\"", "\"\"").replace("\n", " ");
        return "\"" + v + "\"";
    }

    private View renderSettings() {
        LinearLayout page = Ui.column(this);
        screenHeading(page, "پروفایل و تنظیمات", "اطلاعات آزمون هدف و مدیریت درس‌ها", "settings", Ui.GREEN);
        LinearLayout profile = Ui.card(this);
        addSectionTitle(profile, "مشخصات و هدف مطالعه", "user", Ui.GREEN);
        EditText name = Ui.input(this, "نام شما", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS, false);
        name.setText(profileName); addField(profile, "نام", name);
        TextView email = Ui.text(this, profileEmail.isEmpty() ? "حالت آفلاین روی این دستگاه" : profileEmail, 11, Ui.MUTED, false);
        email.setPadding(0, Ui.dp(this, 7), 0, 0); profile.addView(email);
        EditText field = Ui.input(this, "رشته یا آزمون", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, false);
        field.setText(studyField); addField(profile, "رشته تحصیلی", field);
        EditText hours = Ui.input(this, "مثلاً ۵۰۰", InputType.TYPE_CLASS_NUMBER, false);
        hours.setText(String.valueOf(targetHours)); addField(profile, "هدف کل ساعت مطالعه", hours);
        TextView date = Ui.outlinedButton(this, "تاریخ آزمون: " + (examDate.isEmpty() ? "تنظیم نشده" : PersianDates.jalali(examDate)), Ui.CYAN, null);
        date.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        date.setOnClickListener(v -> showDatePicker(examDate.isEmpty() ? PersianDates.todayIso() : examDate, value -> {
            examDate = value; date.setText("تاریخ آزمون: " + PersianDates.jalali(value));
        }));
        addField(profile, "تاریخ آزمون هدف", date);
        TextView save = Ui.button(this, "ذخیره تنظیمات", Ui.GREEN, Ui.BG, () -> {
            String newName = name.getText().toString().trim();
            String newField = field.getText().toString().trim();
            int newHours = parseInt(hours.getText().toString(), targetHours);
            if (newName.isEmpty() || newField.isEmpty()) { toast("نام و رشته را وارد کنید"); return; }
            if (newHours < 10 || newHours > 5000) { toast("هدف باید بین ۱۰ تا ۵۰۰۰ ساعت باشد"); return; }
            profileName = newName; studyField = newField; targetHours = newHours;
            prefs.edit().putString("name", profileName).putString("study_field", studyField)
                    .putString("exam_date", examDate).putInt("target_hours", targetHours).apply();
            toast("تنظیمات ذخیره شد");
            if (!sessionCookie.isEmpty()) {
                async(() -> {
                    StadaApi.Response r = StadaApi.request("PATCH", "/api/profile", sessionCookie,
                            StadaApi.json("name", profileName, "study_field", studyField,
                                    "target_exam_date", examDate.isEmpty() ? JSONObject.NULL : examDate,
                                    "target_hours", targetHours));
                    if (!r.ok()) throw new IOException(r.errorMessage()); return true;
                }, result -> { if (!result.ok()) toast("تغییرات این دستگاه ذخیره شد؛ همگام‌سازی سرور ناموفق بود."); render(); });
            } else render();
        });
        LinearLayout.LayoutParams saveLp = Ui.lp(this, -1, 47); saveLp.setMargins(0, Ui.dp(this, 14), 0, 0); profile.addView(save, saveLp);
        page.addView(profile);

        LinearLayout subjectCard = Ui.card(this);
        addSectionTitle(subjectCard, "درس‌ها و رنگ نمودار", "palette", Ui.CYAN);
        TextView explain = Ui.text(this, "هر درس رنگ و آیکون اختصاصی دارد؛ اطلاعات در این دستگاه ذخیره می‌شود و با ورود به حساب همگام خواهد شد.", 11, Ui.MUTED, false);
        explain.setPadding(0, 0, 0, Ui.dp(this, 8)); subjectCard.addView(explain);
        List<StadaDatabase.Subject> subjects = db.subjects();
        for (StadaDatabase.Subject s : subjects) {
            LinearLayout row = Ui.row(this);
            row.setPadding(Ui.dp(this, 10), Ui.dp(this, 9), Ui.dp(this, 10), Ui.dp(this, 9));
            row.setBackground(Ui.shape(0xFF121F30, 0xFF223247, 12));
            LinearLayout iconBox = Ui.row(this); iconBox.setGravity(Gravity.CENTER); iconBox.setBackground(Ui.shape(0xFF1C2938, 0xFF29384B, 10));
            iconBox.addView(new VectorIconView(this, s.icon, parseColor(s.color)), Ui.lp(this, 19, 19));
            row.addView(iconBox, Ui.lp(this, 36, 36));
            TextView label = Ui.text(this, s.name, 12, Ui.TEXT, true); label.setPadding(Ui.dp(this, 8), 0, 0, 0); row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout edit = Ui.row(this); edit.setGravity(Gravity.CENTER);
            edit.addView(new VectorIconView(this, "edit", Ui.CYAN), Ui.lp(this, 17, 17)); edit.setPadding(Ui.dp(this, 7), Ui.dp(this, 6), Ui.dp(this, 7), Ui.dp(this, 6));
            edit.setOnClickListener(v -> showSubjectDialog(s)); row.addView(edit, Ui.lp(this, 31, 34));
            LinearLayout del = Ui.row(this); del.setGravity(Gravity.CENTER);
            del.addView(new VectorIconView(this, "delete", Ui.RED), Ui.lp(this, 17, 17)); del.setPadding(Ui.dp(this, 7), Ui.dp(this, 6), Ui.dp(this, 7), Ui.dp(this, 6));
            del.setOnClickListener(v -> confirmDeleteSubject(s)); row.addView(del, Ui.lp(this, 31, 34));
            LinearLayout.LayoutParams r = Ui.lp(this, -1, -2); r.setMargins(0, 0, 0, Ui.dp(this, 6)); subjectCard.addView(row, r);
        }
        TextView addSubject = Ui.button(this, "افزودن درس", 0xFF0F302D, Ui.GREEN, () -> showSubjectDialog(null));
        LinearLayout.LayoutParams addLp = Ui.lp(this, -1, 44); addLp.setMargins(0, Ui.dp(this, 6), 0, 0); subjectCard.addView(addSubject, addLp);
        LinearLayout.LayoutParams subLp = Ui.lp(this, -1, -2); subLp.setMargins(0, Ui.dp(this, 12), 0, 0); page.addView(subjectCard, subLp);

        LinearLayout sync = Ui.card(this);
        addSectionTitle(sync, "همگام‌سازی", "refresh", Ui.CYAN);
        sync.addView(Ui.text(this, sessionCookie.isEmpty() ? "حالت آفلاین فعال است. برای همگام‌سازی میان دستگاه‌ها وارد حساب شوید." : "حساب شما به stada متصل است. همگام‌سازی داده‌ها با سرور را انجام دهید.", 11, Ui.MUTED, false));
        TextView syncButton = Ui.button(this, sessionCookie.isEmpty() ? "ورود به حساب" : "همگام‌سازی اکنون", Ui.SURFACE_2, Ui.CYAN, () -> {
            if (sessionCookie.isEmpty()) { prefs.edit().putBoolean("offline", false).apply(); loginVisible = true; render(); }
            else syncAllAsync(true);
        });
        LinearLayout.LayoutParams sy = Ui.lp(this, -1, 44); sy.setMargins(0, Ui.dp(this, 10), 0, 0); sync.addView(syncButton, sy);
        LinearLayout.LayoutParams syLp = Ui.lp(this, -1, -2); syLp.setMargins(0, Ui.dp(this, 12), 0, 0); page.addView(sync, syLp);
        return scrollPage(page);
    }

    private void showSubjectDialog(StadaDatabase.Subject existing) {
        LinearLayout layout = Ui.column(this);
        layout.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 4));
        EditText name = Ui.input(this, "نام درس", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, false);
        if (existing != null) name.setText(existing.name);
        addField(layout, "نام درس", name);
        Spinner icon = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, ICON_LABELS);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); icon.setAdapter(adapter);
        String selectedIcon = existing == null ? "book" : existing.icon;
        for (int i = 0; i < ICON_KEYS.length; i++) if (ICON_KEYS[i].equals(selectedIcon)) icon.setSelection(i);
        addField(layout, "آیکون برداری", icon);
        final String[] color = {existing == null ? SUBJECT_COLOR_HEX[0] : existing.color};
        TextView colorLabel = Ui.text(this, "رنگ انتخابی: " + color[0], 11, Ui.MUTED, false); colorLabel.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 5)); layout.addView(colorLabel);
        LinearLayout swatches = Ui.row(this); swatches.setGravity(Gravity.CENTER);
        for (String hex : SUBJECT_COLOR_HEX) {
            View swatch = new View(this);
            int fill = parseColor(hex); swatch.setBackground(Ui.shape(fill, hex.equals(color[0]) ? Ui.TEXT : fill, 20));
            swatch.setClickable(true); swatch.setContentDescription(hex);
            swatch.setOnClickListener(v -> {
                color[0] = hex; colorLabel.setText("رنگ انتخابی: " + color[0]);
                for (int j = 0; j < swatches.getChildCount(); j++) {
                    View child = swatches.getChildAt(j); String value = String.valueOf(child.getContentDescription());
                    child.setBackground(Ui.shape(parseColor(value), value.equals(color[0]) ? Ui.TEXT : parseColor(value), 20));
                }
            });
            LinearLayout.LayoutParams p = Ui.lp(this, 29, 29); p.setMargins(Ui.dp(this, 4), Ui.dp(this, 5), Ui.dp(this, 4), Ui.dp(this, 5)); swatches.addView(swatch, p);
        }
        layout.addView(swatches);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing == null ? "درس جدید" : "ویرایش درس")
                .setView(layout)
                .setNegativeButton("انصراف", null)
                .setPositiveButton("ذخیره", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) { name.setError("نام درس را وارد کنید"); return; }
            String key = ICON_KEYS[Math.max(0, icon.getSelectedItemPosition())];
            if (existing == null) {
                long id = db.createSubject(n, color[0], key);
                StadaDatabase.Subject created = db.subject(id);
                dialog.dismiss(); render();
                if (!sessionCookie.isEmpty() && created != null) syncSubjectAsync(created);
            } else {
                db.updateSubject(existing.id, n, color[0], key);
                StadaDatabase.Subject updated = db.subject(existing.id);
                dialog.dismiss(); render();
                if (!sessionCookie.isEmpty() && updated != null) syncSubjectAsync(updated);
            }
        }));
        dialog.show();
    }

    private void syncSubjectAsync(StadaDatabase.Subject subject) {
        async(() -> {
            String method = subject.remoteId > 0 ? "PATCH" : "POST";
            String path = subject.remoteId > 0 ? "/api/subjects/" + subject.remoteId : "/api/subjects";
            StadaApi.Response r = StadaApi.request(method, path, sessionCookie,
                    StadaApi.json("name", subject.name, "color", subject.color, "icon", subject.icon));
            if (!r.ok()) throw new IOException(r.errorMessage());
            JSONObject remote = r.json.optJSONObject("subject");
            return remote == null ? subject.remoteId : remote.optLong("id", subject.remoteId);
        }, result -> {
            if (result.ok() && result.value != null && result.value > 0) db.setSubjectRemoteId(subject.id, result.value);
            else if (!result.ok()) toast("درس ذخیره شد؛ همگام‌سازی آن بعداً انجام می‌شود.");
        });
    }

    private void confirmDeleteSubject(StadaDatabase.Subject subject) {
        if (db.subjects().size() <= 1) { toast("حداقل یک درس باید باقی بماند"); return; }
        new AlertDialog.Builder(this).setTitle("حذف درس")
                .setMessage("درس «" + subject.name + "» از فهرست شما حذف شود؟ گزارش‌های قبلی حفظ می‌شوند.")
                .setNegativeButton("انصراف", null)
                .setPositiveButton("حذف", (d, w) -> {
                    db.archiveSubject(subject.id); render();
                    if (!sessionCookie.isEmpty() && subject.remoteId > 0) async(() -> {
                        StadaApi.Response r = StadaApi.request("DELETE", "/api/subjects/" + subject.remoteId, sessionCookie, null);
                        if (!r.ok()) throw new IOException(r.errorMessage()); return true;
                    }, result -> { if (!result.ok()) toast("حذف محلی شد؛ حذف سرور ناموفق بود."); });
                }).show();
    }

    private View renderClass() {
        LinearLayout page = Ui.column(this);
        screenHeading(page, "کلاس رقابتی", "رقابت دوستانه بر اساس مطالعه، تست و پیوستگی", "class", Ui.ORANGE);
        if (sessionCookie.isEmpty()) {
            LinearLayout offline = Ui.card(this);
            addSectionTitle(offline, "برای رقابت، اتصال حساب لازم است", "class", Ui.ORANGE);
            offline.addView(Ui.text(this, "ثبت مطالعه، برنامه‌ریزی و گزارش‌ها بدون اینترنت هم کار می‌کنند؛ عضویت کلاس و لیدربورد آنلاین هستند.", 12, Ui.MUTED, false));
            TextView login = Ui.button(this, "ورود یا ساخت حساب", 0xFF302615, Ui.ORANGE, () -> {
                prefs.edit().putBoolean("offline", false).apply(); loginVisible = true; registerMode = false; render();
            });
            LinearLayout.LayoutParams lp = Ui.lp(this, -1, 45); lp.setMargins(0, Ui.dp(this, 12), 0, 0); offline.addView(login, lp);
            page.addView(offline); return scrollPage(page);
        }

        JSONObject info = classData == null ? null : classData.optJSONObject("classInfo");
        if (info != null && !info.isNull("code")) {
            LinearLayout summary = Ui.card(this);
            addSectionTitle(summary, info.optString("name", "کلاس شما"), "trophy", Ui.ORANGE);
            LinearLayout codeRow = Ui.row(this);
            TextView code = Ui.text(this, info.optString("code", ""), 20, Ui.GREEN, true);
            code.setTextDirection(View.TEXT_DIRECTION_LTR); code.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
            codeRow.addView(code, new LinearLayout.LayoutParams(0, Ui.dp(this, 39), 1));
            TextView copy = Ui.outlinedButton(this, "کپی کد", Ui.CYAN, () -> copyCode(info.optString("code", "")));
            codeRow.addView(copy, Ui.lp(this, -2, 38)); summary.addView(codeRow);
            JSONArray members = classData.optJSONArray("members");
            int count = members == null ? 0 : members.length();
            summary.addView(Ui.text(this, PersianDates.toFa(String.valueOf(count)) + " عضو در کلاس", 11, Ui.MUTED, false));
            TextView leave = Ui.outlinedButton(this, "خروج از کلاس", Ui.RED, this::leaveClass);
            LinearLayout.LayoutParams leaveLp = Ui.lp(this, -1, 41); leaveLp.setMargins(0, Ui.dp(this, 10), 0, 0); summary.addView(leave, leaveLp);
            page.addView(summary);

            LinearLayout board = Ui.card(this);
            addSectionTitle(board, "رتبه‌بندی کلاس", "trophy", Ui.ORANGE);
            if (members == null || members.length() == 0) board.addView(Ui.text(this, "هنوز عضوی در کلاس نیست.", 12, Ui.MUTED, false));
            else {
                ArrayList<JSONObject> ranked = new ArrayList<>();
                for (int i = 0; i < members.length(); i++) { JSONObject m = members.optJSONObject(i); if (m != null) ranked.add(m); }
                ranked.sort((a, b) -> Double.compare(b.optDouble("score", 0), a.optDouble("score", 0)));
                long currentUserId = classData.optLong("currentUserId", -1);
                for (int i = 0; i < ranked.size(); i++) {
                    JSONObject member = ranked.get(i);
                    LinearLayout row = Ui.row(this);
                    row.setPadding(Ui.dp(this, 10), Ui.dp(this, 9), Ui.dp(this, 10), Ui.dp(this, 9));
                    row.setBackground(Ui.shape(member.optLong("id", -2) == currentUserId ? 0xFF10352F : 0xFF121F30, Ui.BORDER, 12));
                    TextView rank = Ui.centerText(this, PersianDates.toFa(String.valueOf(i + 1)), 12, i == 0 ? Ui.ORANGE : Ui.MUTED, true);
                    row.addView(rank, Ui.lp(this, 30, 32));
                    LinearLayout details = Ui.column(this); details.setPadding(Ui.dp(this, 8), 0, 0, 0);
                    details.addView(Ui.text(this, member.optString("name", "دانش‌آموز") + (member.optLong("id", -2) == currentUserId ? " (شما)" : ""), 12, Ui.TEXT, true));
                    details.addView(Ui.text(this, member.optString("study_field", ""), 10, Ui.MUTED, false));
                    row.addView(details, new LinearLayout.LayoutParams(0, -2, 1));
                    TextView score = Ui.text(this, PersianDates.toFa(String.valueOf((int) member.optDouble("score", 0))) + " امتیاز", 11, Ui.GREEN, true);
                    row.addView(score);
                    LinearLayout.LayoutParams r = Ui.lp(this, -1, -2); r.setMargins(0, 0, 0, Ui.dp(this, 6)); board.addView(row, r);
                }
            }
            LinearLayout.LayoutParams b = Ui.lp(this, -1, -2); b.setMargins(0, Ui.dp(this, 11), 0, 0); page.addView(board, b);
        } else {
            LinearLayout manage = Ui.card(this);
            addSectionTitle(manage, "ساخت کلاس یا پیوستن", "class", Ui.CYAN);
            manage.addView(Ui.text(this, "یک کلاس بسازید و کد دعوت را با هم‌کلاسی‌ها به‌اشتراک بگذارید، یا کد دعوت آن‌ها را وارد کنید.", 12, Ui.MUTED, false));
            TextView create = Ui.button(this, "ساخت کلاس جدید", 0xFF0F302D, Ui.GREEN, () -> showClassDialog(true));
            LinearLayout.LayoutParams c = Ui.lp(this, -1, 46); c.setMargins(0, Ui.dp(this, 12), 0, 0); manage.addView(create, c);
            TextView join = Ui.outlinedButton(this, "پیوستن با کد دعوت", Ui.CYAN, () -> showClassDialog(false));
            LinearLayout.LayoutParams j = Ui.lp(this, -1, 44); j.setMargins(0, Ui.dp(this, 8), 0, 0); manage.addView(join, j);
            TextView refresh = Ui.text(this, cloudMessage.isEmpty() ? "تازه‌سازی وضعیت کلاس" : cloudMessage, 11, Ui.MUTED, false);
            refresh.setGravity(Gravity.CENTER); refresh.setPadding(0, Ui.dp(this, 11), 0, 0); refresh.setClickable(true); refresh.setOnClickListener(v -> refreshClass()); manage.addView(refresh);
            page.addView(manage);
        }
        return scrollPage(page);
    }

    private void showClassDialog(boolean create) {
        EditText input = Ui.input(this, create ? "نام کلاس یا گروه" : "کد دعوت", create ? InputType.TYPE_CLASS_TEXT : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS, false);
        if (!create) { input.setTextDirection(View.TEXT_DIRECTION_LTR); input.setGravity(Gravity.CENTER); }
        new AlertDialog.Builder(this).setTitle(create ? "ساخت کلاس" : "پیوستن به کلاس")
                .setView(input).setNegativeButton("انصراف", null)
                .setPositiveButton(create ? "ساختن" : "پیوستن", (d, w) -> {
                    String value = input.getText().toString().trim();
                    if (value.isEmpty()) { toast("مقدار را وارد کنید"); return; }
                    async(() -> {
                        StadaApi.Response r = StadaApi.request("POST", "/api/classes", sessionCookie,
                                create ? StadaApi.json("action", "create", "class_name", value) : StadaApi.json("action", "join", "code", value.toUpperCase(Locale.ROOT)));
                        if (!r.ok()) throw new IOException(r.errorMessage());
                        classData = new JSONObject().put("classInfo", r.json.optJSONObject("classInfo"));
                        return true;
                    }, result -> {
                        if (!result.ok()) { toast(message(result.error)); return; }
                        cloudMessage = ""; toast(create ? "کلاس ساخته شد" : "به کلاس پیوستید"); refreshClass();
                    });
                }).show();
    }

    private void leaveClass() {
        new AlertDialog.Builder(this).setTitle("خروج از کلاس")
                .setMessage("از کلاس فعلی خارج شوید؟")
                .setNegativeButton("انصراف", null)
                .setPositiveButton("خروج", (d, w) -> async(() -> {
                    StadaApi.Response r = StadaApi.request("POST", "/api/classes", sessionCookie, StadaApi.json("action", "leave"));
                    if (!r.ok()) throw new IOException(r.errorMessage()); return true;
                }, result -> {
                    if (!result.ok()) toast(message(result.error)); else { classData = null; toast("از کلاس خارج شدید"); refreshClass(); }
                })).show();
    }

    private void refreshClass() {
        async(() -> {
            StadaApi.Response r = StadaApi.request("GET", "/api/classes", sessionCookie, null);
            if (r.status == 401) throw new IOException("نشست شما منقضی شده است؛ دوباره وارد شوید.");
            if (r.ok()) { classData = r.json; return true; }
            if (r.status == 404 || r.status == 405) { cloudMessage = "برای لیدربورد، سرور باید نسخه Native API را دریافت کند."; return false; }
            throw new IOException(r.errorMessage());
        }, result -> {
            if (!result.ok()) cloudMessage = message(result.error);
            render();
        });
    }

    private void copyCode(String code) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("کد کلاس stada", code));
        toast("کد کلاس کپی شد");
    }

    private void screenHeading(LinearLayout page, String title, String subtitle, String icon, int color) {
        LinearLayout row = Ui.row(this);
        LinearLayout iconBox = Ui.row(this); iconBox.setGravity(Gravity.CENTER);
        iconBox.setBackground(Ui.shape(0xFF14283A, 0xFF26384B, 13));
        iconBox.addView(new VectorIconView(this, icon, color), Ui.lp(this, 22, 22));
        row.addView(iconBox, Ui.lp(this, 42, 42));
        LinearLayout labels = Ui.column(this); labels.setPadding(Ui.dp(this, 9), 0, 0, 0);
        labels.addView(Ui.text(this, title, 16, Ui.TEXT, true));
        labels.addView(Ui.text(this, subtitle, 10, Ui.MUTED, false));
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams lp = Ui.lp(this, -1, -2); lp.setMargins(0, Ui.dp(this, 2), 0, Ui.dp(this, 13)); page.addView(row, lp);
    }

    private Spinner subjectSpinner(List<StadaDatabase.Subject> subjects, long selectedId) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<StadaDatabase.Subject> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, subjects == null ? new ArrayList<>() : subjects);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setBackground(Ui.shape(Ui.SURFACE_2, Ui.BORDER, 12));
        spinner.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        if (subjects != null) {
            for (int i = 0; i < subjects.size(); i++) if (subjects.get(i).id == selectedId) { spinner.setSelection(i); break; }
        }
        return spinner;
    }

    private long selectedSubjectId(Spinner spinner) {
        Object selected = spinner == null ? null : spinner.getSelectedItem();
        return selected instanceof StadaDatabase.Subject ? ((StadaDatabase.Subject) selected).id : 0;
    }

    private void showDatePicker(String initial, Consumer<String> onSelected) {
        Calendar c = Calendar.getInstance(Locale.US);
        c.setTime(PersianDates.parseIso(initial));
        DatePickerDialog dialog = new DatePickerDialog(this, (picker, year, month, day) -> {
            String value = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day);
            onSelected.accept(value);
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        dialog.show();
    }

    private void showTimePicker(String initial, Consumer<String> onSelected) {
        int hour = 9, minute = 0;
        try { String[] t = initial.split(":"); hour = Integer.parseInt(t[0]); minute = Integer.parseInt(t[1]); }
        catch (Exception ignored) { }
        new TimePickerDialog(this, (view, h, m) -> onSelected.accept(String.format(Locale.US, "%02d:%02d", h, m)), hour, minute, true).show();
    }

    private int currentStreak() {
        List<StadaDatabase.LogEntry> logs = db.logs(null, null, 0);
        java.util.HashSet<String> dates = new java.util.HashSet<>();
        for (StadaDatabase.LogEntry log : logs) dates.add(log.date);
        String day = PersianDates.todayIso();
        if (!dates.contains(day)) day = PersianDates.shiftIso(day, -1);
        int count = 0;
        while (dates.contains(day) && count < 3660) { count++; day = PersianDates.shiftIso(day, -1); }
        return count;
    }

    private int iranianDayIndex(String iso) {
        Calendar c = Calendar.getInstance(Locale.US);
        c.setTime(PersianDates.parseIso(iso));
        return c.get(Calendar.DAY_OF_WEEK) % 7;
    }

    private int parseInt(String value, int fallback) {
        try { return Integer.parseInt(value == null ? "" : value.trim()); }
        catch (Exception ignored) { return fallback; }
    }

    private int parseColor(String color) {
        try { return Color.parseColor(color); }
        catch (Exception ignored) { return Ui.GREEN; }
    }

    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }

    private String message(Exception e) {
        String value = e == null ? null : e.getMessage();
        return value == null || value.trim().isEmpty() ? "خطا در ارتباط با سرور" : value;
    }

    private <T> void async(Work<T> work, Consumer<Outcome<T>> callback) {
        io.execute(() -> {
            Outcome<T> result;
            try { result = new Outcome<>(work.run(), null); }
            catch (Exception e) { result = new Outcome<>(null, e); }
            Outcome<T> finalResult = result;
            if (!isFinishing()) runOnUiThread(() -> callback.accept(finalResult));
        });
    }

    private void syncAllAsync(boolean showToast) {
        if (sessionCookie.isEmpty()) return;
        async(() -> { syncAllOnWorker(); return true; }, result -> {
            if (!result.ok()) {
                if (showToast) toast("همگام‌سازی انجام نشد: " + message(result.error));
            } else if (showToast) toast("اطلاعات با حساب stada همگام شد");
            if (currentTab == TAB_HOME || currentTab == TAB_CLASS || currentTab == TAB_SETTINGS) render();
        });
    }

    private void syncAllOnWorker() throws Exception {
        String cookie = sessionCookie;
        if (cookie == null || cookie.isEmpty()) return;

        try {
            StadaApi.Response profile = StadaApi.request("GET", "/api/profile", cookie, null);
            if (profile.ok()) {
                JSONObject u = profile.json.optJSONObject("user");
                if (u != null) {
                    profileName = u.optString("name", profileName);
                    profileEmail = u.optString("email", profileEmail);
                    studyField = u.optString("study_field", studyField);
                    examDate = u.isNull("target_exam_date") ? "" : u.optString("target_exam_date", examDate);
                    targetHours = u.optInt("target_hours", targetHours);
                    prefs.edit().putString("name", profileName).putString("email", profileEmail)
                            .putString("study_field", studyField).putString("exam_date", examDate)
                            .putInt("target_hours", targetHours).apply();
                }
            }
        } catch (IOException ignored) { }

        try {
            StadaApi.Response subjects = StadaApi.request("GET", "/api/subjects", cookie, null);
            if (subjects.ok()) {
                JSONArray rows = subjects.json.optJSONArray("subjects");
                if (rows != null) for (int i = 0; i < rows.length(); i++) {
                    JSONObject row = rows.optJSONObject(i); if (row != null) db.upsertRemoteSubject(row);
                }
            }
        } catch (IOException ignored) { }

        for (StadaDatabase.Subject subject : db.localOnlySubjects()) {
            StadaApi.Response r = StadaApi.request("POST", "/api/subjects", cookie,
                    StadaApi.json("name", subject.name, "color", subject.color, "icon", subject.icon));
            if (r.ok()) {
                JSONObject remote = r.json.optJSONObject("subject");
                if (remote != null) db.setSubjectRemoteId(subject.id, remote.optLong("id", 0));
            }
        }

        for (StadaDatabase.LogEntry log : db.pendingLogs()) {
            StadaDatabase.Subject subject = db.subject(log.subjectId);
            long remoteSubjectId = subject == null ? log.subjectRemoteId : subject.remoteId;
            if (remoteSubjectId <= 0) continue;
            JSONObject body = StadaApi.json(
                    "subject_id", remoteSubjectId,
                    "log_date", log.date,
                    "duration_seconds", log.durationSeconds,
                    "topic", log.topic,
                    "source_book", log.source,
                    "page_from", log.pageFrom < 0 ? JSONObject.NULL : log.pageFrom,
                    "page_to", log.pageTo < 0 ? JSONObject.NULL : log.pageTo,
                    "pages_count", log.pagesCount,
                    "tests_total", log.testsTotal,
                    "tests_wrong", log.testsWrong < 0 ? JSONObject.NULL : log.testsWrong,
                    "tests_blank", log.testsBlank < 0 ? JSONObject.NULL : log.testsBlank,
                    "note", log.note);
            StadaApi.Response r = StadaApi.request("POST", "/api/logs", cookie, body);
            if (r.ok()) {
                JSONObject remote = r.json.optJSONObject("log");
                if (remote != null) db.markLogSynced(log.id, remote.optLong("id", 0));
            }
        }

        for (StadaDatabase.PlanEntry plan : db.pendingPlans()) {
            StadaDatabase.Subject subject = db.subject(plan.subjectId);
            long remoteSubjectId = subject == null ? plan.subjectRemoteId : subject.remoteId;
            if (remoteSubjectId <= 0) continue;
            StadaApi.Response r = StadaApi.request("POST", "/api/planner", cookie,
                    StadaApi.json("subject_id", remoteSubjectId, "plan_date", plan.date,
                            "start_time", plan.startTime, "end_time", plan.endTime,
                            "topic", plan.topic, "source_note", plan.source));
            if (r.ok()) {
                JSONObject remote = r.json.optJSONObject("plan");
                if (remote != null) db.setPlanRemoteId(plan.id, remote.optLong("id", 0));
            }
        }

        try {
            StadaApi.Response logs = StadaApi.request("GET", "/api/logs?limit=2000", cookie, null);
            if (logs.ok()) {
                JSONArray rows = logs.json.optJSONArray("logs");
                if (rows != null) for (int i = 0; i < rows.length(); i++) {
                    JSONObject row = rows.optJSONObject(i); if (row != null) db.upsertRemoteLog(row);
                }
            }
        } catch (IOException ignored) { }

        try {
            StadaApi.Response plans = StadaApi.request("GET", "/api/planner?from=2000-01-01&to=2100-12-31", cookie, null);
            if (plans.ok()) {
                JSONArray rows = plans.json.optJSONArray("plans");
                if (rows != null) for (int i = 0; i < rows.length(); i++) {
                    JSONObject row = rows.optJSONObject(i); if (row != null) db.upsertRemotePlan(row);
                }
            }
        } catch (IOException ignored) { }

        try {
            StadaApi.Response cls = StadaApi.request("GET", "/api/classes", cookie, null);
            if (cls.ok()) classData = cls.json;
            else if (cls.status == 404 || cls.status == 405) cloudMessage = "لیدربورد در نسخه فعلی سرور در دسترس نیست.";
        } catch (IOException ignored) { }
    }

    private void confirmDeleteLog(StadaDatabase.LogEntry log) {
        new AlertDialog.Builder(this).setTitle("حذف گزارش")
                .setMessage("گزارش «" + log.subjectName + (log.topic.isEmpty() ? "" : " · " + log.topic) + "» حذف شود؟")
                .setNegativeButton("انصراف", null)
                .setPositiveButton("حذف", (dialog, which) -> {
                    db.deleteLog(log.id); render();
                    if (!sessionCookie.isEmpty() && log.remoteId > 0) async(() -> {
                        StadaApi.Response r = StadaApi.request("DELETE", "/api/logs/" + log.remoteId, sessionCookie, null);
                        if (!r.ok()) throw new IOException(r.errorMessage()); return true;
                    }, result -> { if (!result.ok()) toast("حذف محلی شد؛ حذف سرور همگام نشد."); });
                }).show();
    }

    private void confirmDeletePlan(StadaDatabase.PlanEntry plan) {
        new AlertDialog.Builder(this).setTitle("حذف باکس برنامه")
                .setMessage("باکس «" + plan.topic + "» حذف شود؟")
                .setNegativeButton("انصراف", null)
                .setPositiveButton("حذف", (dialog, which) -> {
                    db.deletePlan(plan.id); render();
                    if (!sessionCookie.isEmpty() && plan.remoteId > 0) async(() -> {
                        StadaApi.Response r = StadaApi.request("DELETE", "/api/planner/" + plan.remoteId, sessionCookie, null);
                        if (!r.ok()) throw new IOException(r.errorMessage()); return true;
                    }, result -> { if (!result.ok()) toast("حذف محلی شد؛ حذف سرور همگام نشد."); });
                }).show();
    }
}
