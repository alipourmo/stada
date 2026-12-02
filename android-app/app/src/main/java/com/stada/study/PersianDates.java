package com.stada.study;

import android.icu.util.ULocale;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public final class PersianDates {
    private static final TimeZone TEHRAN = TimeZone.getTimeZone("Asia/Tehran");
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    private PersianDates() {}

    public static String todayIso() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(TEHRAN);
        return f.format(new Date());
    }

    public static String nowIso() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        f.setTimeZone(UTC);
        return f.format(new Date());
    }

    public static Date parseIso(String iso) {
        if (iso == null || iso.length() < 10) return new Date();
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setLenient(false);
        f.setTimeZone(UTC);
        try { return f.parse(iso.substring(0, 10)); }
        catch (ParseException ignored) { return new Date(); }
    }

    public static String shiftIso(String iso, int days) {
        Calendar c = Calendar.getInstance(UTC, Locale.US);
        c.setTime(parseIso(iso));
        c.add(Calendar.DAY_OF_MONTH, days);
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(UTC);
        return f.format(c.getTime());
    }

    public static String weekStartSaturday(String iso) {
        Calendar c = Calendar.getInstance(UTC, Locale.US);
        c.setTime(parseIso(iso));
        int offset = c.get(Calendar.DAY_OF_WEEK) % 7; // Saturday is zero
        c.add(Calendar.DAY_OF_MONTH, -offset);
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(UTC);
        return f.format(c.getTime());
    }

    public static int daysUntil(String iso) {
        if (iso == null || iso.length() < 10) return 0;
        long delta = parseIso(iso).getTime() - parseIso(todayIso()).getTime();
        return Math.max(0, (int) Math.round(delta / 86400000.0));
    }

    public static String jalali(String iso) {
        Date date = parseIso(iso);
        android.icu.util.TimeZone iran = android.icu.util.TimeZone.getTimeZone("Asia/Tehran");
        android.icu.util.Calendar cal = android.icu.util.Calendar.getInstance(iran, new ULocale("fa_IR@calendar=persian"));
        cal.setTime(date);
        int year = cal.get(android.icu.util.Calendar.YEAR);
        int month = cal.get(android.icu.util.Calendar.MONTH) + 1;
        int day = cal.get(android.icu.util.Calendar.DAY_OF_MONTH);
        return toFa(String.format(Locale.US, "%04d/%02d/%02d", year, month, day));
    }

    public static String weekday(String iso) {
        Calendar c = Calendar.getInstance(UTC, Locale.US);
        c.setTime(parseIso(iso));
        switch (c.get(Calendar.DAY_OF_WEEK)) {
            case Calendar.SATURDAY: return "شنبه";
            case Calendar.SUNDAY: return "یکشنبه";
            case Calendar.MONDAY: return "دوشنبه";
            case Calendar.TUESDAY: return "سه‌شنبه";
            case Calendar.WEDNESDAY: return "چهارشنبه";
            case Calendar.THURSDAY: return "پنج‌شنبه";
            default: return "جمعه";
        }
    }

    public static int minutesBetween(String start, String end) {
        try {
            String[] a = start.split(":");
            String[] b = end.split(":");
            int begin = Integer.parseInt(a[0]) * 60 + Integer.parseInt(a[1]);
            int finish = Integer.parseInt(b[0]) * 60 + Integer.parseInt(b[1]);
            return finish - begin;
        } catch (Exception ignored) { return 0; }
    }

    public static String toFa(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') out.append((char) ('۰' + (c - '0')));
            else out.append(c);
        }
        return out.toString();
    }

    public static String duration(int seconds) {
        int safe = Math.max(0, seconds);
        int h = safe / 3600;
        int m = (safe % 3600) / 60;
        if (h > 0 && m > 0) return toFa(h + " ساعت و " + m + " دقیقه");
        if (h > 0) return toFa(h + " ساعت");
        return toFa(m + " دقیقه");
    }

    public static String clock(int totalSeconds) {
        int s = Math.max(0, totalSeconds);
        return toFa(String.format(Locale.US, "%02d:%02d", s / 60, s % 60));
    }

    public static String monthStart(String iso) { return iso.substring(0, 8) + "01"; }

    public static String monthEnd(String iso) {
        Calendar c = Calendar.getInstance(UTC, Locale.US);
        c.setTime(parseIso(iso));
        c.set(Calendar.DAY_OF_MONTH, c.getActualMaximum(Calendar.DAY_OF_MONTH));
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(UTC);
        return f.format(c.getTime());
    }
}
