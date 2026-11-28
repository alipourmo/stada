package com.stada.study;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Local-first persistence. All study data remains usable without an account or network. */
public final class StadaDatabase extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "stada-local.db";
    private static final int DATABASE_VERSION = 1;

    public static final class Subject {
        public long id;
        public long remoteId;
        public String name;
        public String color;
        public String icon;
        public int sortOrder;
        public boolean archived;

        @Override public String toString() { return name; }
    }

    public static final class LogEntry {
        public long id;
        public long remoteId;
        public long subjectId;
        public long subjectRemoteId;
        public String subjectName;
        public String subjectColor;
        public String subjectIcon;
        public String date;
        public int durationSeconds;
        public String topic;
        public String source;
        public int pageFrom = -1;
        public int pageTo = -1;
        public int pagesCount;
        public int testsTotal;
        public int testsWrong = -1;
        public int testsBlank = -1;
        public String note;
        public String createdAt;

        public double accuracy() {
            if (testsTotal <= 0 || testsWrong < 0) return -1;
            int blank = Math.max(0, testsBlank);
            return Math.max(0, (testsTotal - testsWrong - blank) * 100.0 / testsTotal);
        }

        public double konkurScore() {
            if (testsTotal <= 0 || testsWrong < 0) return -1;
            int blank = Math.max(0, testsBlank);
            return Math.max(0, (testsTotal - testsWrong - blank - testsWrong / 3.0) * 100.0 / testsTotal);
        }
    }

    public static final class PlanEntry {
        public long id;
        public long remoteId;
        public long subjectId;
        public long subjectRemoteId;
        public String subjectName;
        public String subjectColor;
        public String subjectIcon;
        public String date;
        public String startTime;
        public String endTime;
        public int minutes;
        public String topic;
        public String source;
        public boolean completed;
    }

    public StadaDatabase(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE subjects (" +
                "_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "remote_id INTEGER UNIQUE," +
                "name TEXT NOT NULL," +
                "color TEXT NOT NULL DEFAULT '#00D4AA'," +
                "icon TEXT NOT NULL DEFAULT 'book'," +
                "sort_order INTEGER NOT NULL DEFAULT 0," +
                "archived INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE logs (" +
                "_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "remote_id INTEGER UNIQUE," +
                "subject_id INTEGER NOT NULL DEFAULT 0," +
                "subject_remote_id INTEGER NOT NULL DEFAULT 0," +
                "subject_name TEXT NOT NULL DEFAULT 'عمومی'," +
                "subject_color TEXT NOT NULL DEFAULT '#00D4AA'," +
                "subject_icon TEXT NOT NULL DEFAULT 'book'," +
                "log_date TEXT NOT NULL," +
                "duration_seconds INTEGER NOT NULL DEFAULT 0," +
                "topic TEXT NOT NULL DEFAULT ''," +
                "source_book TEXT NOT NULL DEFAULT ''," +
                "page_from INTEGER NOT NULL DEFAULT -1," +
                "page_to INTEGER NOT NULL DEFAULT -1," +
                "pages_count INTEGER NOT NULL DEFAULT 0," +
                "tests_total INTEGER NOT NULL DEFAULT 0," +
                "tests_wrong INTEGER NOT NULL DEFAULT -1," +
                "tests_blank INTEGER NOT NULL DEFAULT -1," +
                "note TEXT NOT NULL DEFAULT ''," +
                "created_at TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX logs_date_idx ON logs(log_date DESC)");
        db.execSQL("CREATE TABLE plans (" +
                "_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "remote_id INTEGER UNIQUE," +
                "subject_id INTEGER NOT NULL DEFAULT 0," +
                "subject_remote_id INTEGER NOT NULL DEFAULT 0," +
                "subject_name TEXT NOT NULL DEFAULT 'عمومی'," +
                "subject_color TEXT NOT NULL DEFAULT '#00D4AA'," +
                "subject_icon TEXT NOT NULL DEFAULT 'book'," +
                "plan_date TEXT NOT NULL," +
                "start_time TEXT NOT NULL," +
                "end_time TEXT NOT NULL," +
                "planned_minutes INTEGER NOT NULL DEFAULT 0," +
                "topic TEXT NOT NULL DEFAULT ''," +
                "source_note TEXT NOT NULL DEFAULT ''," +
                "is_completed INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX plans_date_idx ON plans(plan_date, start_time)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Version one is the first native schema; future versions add explicit migrations here.
    }

    public int countSubjects() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM subjects WHERE archived=0", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public List<Subject> subjects() {
        ArrayList<Subject> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("subjects", null, "archived=0", null, null, null, "sort_order ASC, _id ASC")) {
            while (c.moveToNext()) out.add(readSubject(c));
        }
        return out;
    }

    public Subject subject(long id) {
        try (Cursor c = getReadableDatabase().query("subjects", null, "_id=? AND archived=0", new String[]{String.valueOf(id)}, null, null, null)) {
            return c.moveToFirst() ? readSubject(c) : null;
        }
    }

    public Subject subjectByRemoteId(long remoteId) {
        try (Cursor c = getReadableDatabase().query("subjects", null, "remote_id=? AND archived=0", new String[]{String.valueOf(remoteId)}, null, null, null)) {
            return c.moveToFirst() ? readSubject(c) : null;
        }
    }

    public long createSubject(String name, String color, String icon) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("color", color);
        v.put("icon", icon);
        v.put("sort_order", countSubjects());
        return getWritableDatabase().insertOrThrow("subjects", null, v);
    }

    public void updateSubject(long id, String name, String color, String icon) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("color", color);
        v.put("icon", icon);
        getWritableDatabase().update("subjects", v, "_id=?", new String[]{String.valueOf(id)});
    }

    public void setSubjectRemoteId(long localId, long remoteId) {
        ContentValues v = new ContentValues();
        v.put("remote_id", remoteId);
        getWritableDatabase().update("subjects", v, "_id=?", new String[]{String.valueOf(localId)});
    }

    public void upsertRemoteSubject(JSONObject row) {
        long remoteId = row.optLong("id", 0);
        if (remoteId <= 0) return;
        SQLiteDatabase db = getWritableDatabase();
        Subject existing = subjectByRemoteId(remoteId);
        if (existing == null) {
            try (Cursor c = db.query("subjects", new String[]{"_id"}, "name=? AND remote_id IS NULL AND archived=0", new String[]{row.optString("name", "")}, null, null, null, "1")) {
                if (c.moveToFirst()) {
                    ContentValues v = subjectValues(row, remoteId);
                    db.update("subjects", v, "_id=?", new String[]{String.valueOf(c.getLong(0))});
                    return;
                }
            }
        }
        ContentValues v = subjectValues(row, remoteId);
        if (existing != null) db.update("subjects", v, "_id=?", new String[]{String.valueOf(existing.id)});
        else db.insertWithOnConflict("subjects", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    private ContentValues subjectValues(JSONObject row, long remoteId) {
        ContentValues v = new ContentValues();
        v.put("remote_id", remoteId);
        v.put("name", row.optString("name", "درس"));
        v.put("color", row.optString("color", "#00D4AA"));
        v.put("icon", row.optString("icon", "book"));
        v.put("sort_order", row.optInt("sort_order", 0));
        v.put("archived", row.optBoolean("is_archived", false) ? 1 : 0);
        return v;
    }

    public List<Subject> localOnlySubjects() {
        ArrayList<Subject> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("subjects", null, "remote_id IS NULL AND archived=0", null, null, null, "sort_order ASC, _id ASC")) {
            while (c.moveToNext()) out.add(readSubject(c));
        }
        return out;
    }

    public void archiveSubject(long id) {
        ContentValues v = new ContentValues();
        v.put("archived", 1);
        getWritableDatabase().update("subjects", v, "_id=?", new String[]{String.valueOf(id)});
    }

    public long createLog(long subjectId, String date, int seconds, String topic, String source,
                          int pageFrom, int pageTo, int pagesCount, int total, int wrong, int blank, String note) {
        Subject s = subject(subjectId);
        ContentValues v = new ContentValues();
        v.put("subject_id", s == null ? 0 : s.id);
        v.put("subject_remote_id", s == null ? 0 : s.remoteId);
        v.put("subject_name", s == null ? "عمومی" : s.name);
        v.put("subject_color", s == null ? "#00D4AA" : s.color);
        v.put("subject_icon", s == null ? "book" : s.icon);
        v.put("log_date", date);
        v.put("duration_seconds", Math.max(0, seconds));
        v.put("topic", clean(topic));
        v.put("source_book", clean(source));
        v.put("page_from", pageFrom);
        v.put("page_to", pageTo);
        v.put("pages_count", Math.max(0, pagesCount));
        v.put("tests_total", Math.max(0, total));
        v.put("tests_wrong", wrong);
        v.put("tests_blank", blank);
        v.put("note", clean(note));
        v.put("created_at", PersianDates.nowIso());
        return getWritableDatabase().insertOrThrow("logs", null, v);
    }

    public List<LogEntry> logs(String from, String to, int limit) {
        ArrayList<LogEntry> out = new ArrayList<>();
        StringBuilder where = new StringBuilder("1=1");
        ArrayList<String> args = new ArrayList<>();
        if (from != null) { where.append(" AND log_date>=?"); args.add(from); }
        if (to != null) { where.append(" AND log_date<=?"); args.add(to); }
        String lim = limit > 0 ? String.valueOf(limit) : null;
        try (Cursor c = getReadableDatabase().query("logs", null, where.toString(), args.toArray(new String[0]), null, null, "log_date DESC, _id DESC", lim)) {
            while (c.moveToNext()) out.add(readLog(c));
        }
        return out;
    }

    public List<LogEntry> pendingLogs() {
        ArrayList<LogEntry> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("logs", null, "remote_id IS NULL", null, null, null, "_id ASC")) {
            while (c.moveToNext()) out.add(readLog(c));
        }
        return out;
    }

    public LogEntry log(long id) {
        try (Cursor c = getReadableDatabase().query("logs", null, "_id=?", new String[]{String.valueOf(id)}, null, null, null)) {
            return c.moveToFirst() ? readLog(c) : null;
        }
    }

    public void markLogSynced(long localId, long remoteId) {
        ContentValues v = new ContentValues(); v.put("remote_id", remoteId);
        getWritableDatabase().update("logs", v, "_id=?", new String[]{String.valueOf(localId)});
    }

    public void upsertRemoteLog(JSONObject row) {
        long remoteId = row.optLong("id", 0);
        if (remoteId <= 0) return;
        long remoteSubjectId = nullableLong(row, "subject_id", 0);
        Subject subject = remoteSubjectId > 0 ? subjectByRemoteId(remoteSubjectId) : null;
        if (subject == null) subject = findSubjectByName(row.optString("subject_name", ""));
        ContentValues v = new ContentValues();
        v.put("remote_id", remoteId);
        v.put("subject_id", subject == null ? 0 : subject.id);
        v.put("subject_remote_id", remoteSubjectId);
        v.put("subject_name", row.optString("subject_name", subject == null ? "عمومی" : subject.name));
        v.put("subject_color", row.optString("subject_color", subject == null ? "#00D4AA" : subject.color));
        v.put("subject_icon", row.optString("subject_icon", subject == null ? "book" : subject.icon));
        v.put("log_date", row.optString("log_date", PersianDates.todayIso()));
        v.put("duration_seconds", row.optInt("duration_seconds", 0));
        v.put("topic", row.optString("topic", ""));
        v.put("source_book", row.optString("source_book", ""));
        v.put("page_from", nullableLong(row, "page_from", -1));
        v.put("page_to", nullableLong(row, "page_to", -1));
        v.put("pages_count", row.optInt("pages_count", 0));
        v.put("tests_total", row.optInt("tests_total", 0));
        v.put("tests_wrong", nullableLong(row, "tests_wrong", -1));
        v.put("tests_blank", nullableLong(row, "tests_blank", -1));
        v.put("note", row.optString("note", ""));
        v.put("created_at", row.optString("created_at", ""));
        getWritableDatabase().insertWithOnConflict("logs", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void deleteLog(long id) { getWritableDatabase().delete("logs", "_id=?", new String[]{String.valueOf(id)}); }

    public long createPlan(long subjectId, String date, String start, String end, int minutes, String topic, String source) {
        Subject s = subject(subjectId);
        ContentValues v = new ContentValues();
        v.put("subject_id", s == null ? 0 : s.id);
        v.put("subject_remote_id", s == null ? 0 : s.remoteId);
        v.put("subject_name", s == null ? "عمومی" : s.name);
        v.put("subject_color", s == null ? "#00D4AA" : s.color);
        v.put("subject_icon", s == null ? "book" : s.icon);
        v.put("plan_date", date);
        v.put("start_time", start);
        v.put("end_time", end);
        v.put("planned_minutes", minutes);
        v.put("topic", clean(topic));
        v.put("source_note", clean(source));
        v.put("is_completed", 0);
        return getWritableDatabase().insertOrThrow("plans", null, v);
    }

    public List<PlanEntry> plans(String from, String to) {
        ArrayList<PlanEntry> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("plans", null, "plan_date>=? AND plan_date<=?", new String[]{from, to}, null, null, "plan_date ASC, start_time ASC")) {
            while (c.moveToNext()) out.add(readPlan(c));
        }
        return out;
    }

    public List<PlanEntry> pendingPlans() {
        ArrayList<PlanEntry> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("plans", null, "remote_id IS NULL", null, null, null, "_id ASC")) {
            while (c.moveToNext()) out.add(readPlan(c));
        }
        return out;
    }

    public PlanEntry plan(long id) {
        try (Cursor c = getReadableDatabase().query("plans", null, "_id=?", new String[]{String.valueOf(id)}, null, null, null)) {
            return c.moveToFirst() ? readPlan(c) : null;
        }
    }

    public void setPlanRemoteId(long localId, long remoteId) {
        ContentValues v = new ContentValues(); v.put("remote_id", remoteId);
        getWritableDatabase().update("plans", v, "_id=?", new String[]{String.valueOf(localId)});
    }

    public void upsertRemotePlan(JSONObject row) {
        long remoteId = row.optLong("id", 0);
        if (remoteId <= 0) return;
        long remoteSubjectId = nullableLong(row, "subject_id", 0);
        Subject subject = remoteSubjectId > 0 ? subjectByRemoteId(remoteSubjectId) : null;
        if (subject == null) subject = findSubjectByName(row.optString("subject_name", ""));
        ContentValues v = new ContentValues();
        v.put("remote_id", remoteId);
        v.put("subject_id", subject == null ? 0 : subject.id);
        v.put("subject_remote_id", remoteSubjectId);
        v.put("subject_name", row.optString("subject_name", subject == null ? "عمومی" : subject.name));
        v.put("subject_color", row.optString("subject_color", subject == null ? "#00D4AA" : subject.color));
        v.put("subject_icon", row.optString("subject_icon", subject == null ? "book" : subject.icon));
        v.put("plan_date", row.optString("plan_date", PersianDates.todayIso()));
        v.put("start_time", row.optString("start_time", "09:00"));
        v.put("end_time", row.optString("end_time", "10:00"));
        v.put("planned_minutes", row.optInt("planned_minutes", 60));
        v.put("topic", row.optString("topic", ""));
        v.put("source_note", row.optString("source_note", ""));
        v.put("is_completed", row.optBoolean("is_completed", false) ? 1 : 0);
        getWritableDatabase().insertWithOnConflict("plans", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void setPlanCompleted(long id, boolean completed) {
        ContentValues v = new ContentValues(); v.put("is_completed", completed ? 1 : 0);
        getWritableDatabase().update("plans", v, "_id=?", new String[]{String.valueOf(id)});
    }

    public void deletePlan(long id) { getWritableDatabase().delete("plans", "_id=?", new String[]{String.valueOf(id)}); }

    private Subject findSubjectByName(String name) {
        if (name == null || name.isEmpty()) return null;
        try (Cursor c = getReadableDatabase().query("subjects", null, "name=? AND archived=0", new String[]{name}, null, null, "remote_id IS NOT NULL DESC, _id ASC", "1")) {
            return c.moveToFirst() ? readSubject(c) : null;
        }
    }

    private static Subject readSubject(Cursor c) {
        Subject s = new Subject();
        s.id = c.getLong(c.getColumnIndexOrThrow("_id"));
        s.remoteId = c.isNull(c.getColumnIndexOrThrow("remote_id")) ? 0 : c.getLong(c.getColumnIndexOrThrow("remote_id"));
        s.name = c.getString(c.getColumnIndexOrThrow("name"));
        s.color = c.getString(c.getColumnIndexOrThrow("color"));
        s.icon = c.getString(c.getColumnIndexOrThrow("icon"));
        s.sortOrder = c.getInt(c.getColumnIndexOrThrow("sort_order"));
        s.archived = c.getInt(c.getColumnIndexOrThrow("archived")) != 0;
        return s;
    }

    private static LogEntry readLog(Cursor c) {
        LogEntry l = new LogEntry();
        l.id = c.getLong(c.getColumnIndexOrThrow("_id"));
        l.remoteId = c.isNull(c.getColumnIndexOrThrow("remote_id")) ? 0 : c.getLong(c.getColumnIndexOrThrow("remote_id"));
        l.subjectId = c.getLong(c.getColumnIndexOrThrow("subject_id"));
        l.subjectRemoteId = c.getLong(c.getColumnIndexOrThrow("subject_remote_id"));
        l.subjectName = c.getString(c.getColumnIndexOrThrow("subject_name"));
        l.subjectColor = c.getString(c.getColumnIndexOrThrow("subject_color"));
        l.subjectIcon = c.getString(c.getColumnIndexOrThrow("subject_icon"));
        l.date = c.getString(c.getColumnIndexOrThrow("log_date"));
        l.durationSeconds = c.getInt(c.getColumnIndexOrThrow("duration_seconds"));
        l.topic = c.getString(c.getColumnIndexOrThrow("topic"));
        l.source = c.getString(c.getColumnIndexOrThrow("source_book"));
        l.pageFrom = c.getInt(c.getColumnIndexOrThrow("page_from"));
        l.pageTo = c.getInt(c.getColumnIndexOrThrow("page_to"));
        l.pagesCount = c.getInt(c.getColumnIndexOrThrow("pages_count"));
        l.testsTotal = c.getInt(c.getColumnIndexOrThrow("tests_total"));
        l.testsWrong = c.getInt(c.getColumnIndexOrThrow("tests_wrong"));
        l.testsBlank = c.getInt(c.getColumnIndexOrThrow("tests_blank"));
        l.note = c.getString(c.getColumnIndexOrThrow("note"));
        l.createdAt = c.getString(c.getColumnIndexOrThrow("created_at"));
        return l;
    }

    private static PlanEntry readPlan(Cursor c) {
        PlanEntry p = new PlanEntry();
        p.id = c.getLong(c.getColumnIndexOrThrow("_id"));
        p.remoteId = c.isNull(c.getColumnIndexOrThrow("remote_id")) ? 0 : c.getLong(c.getColumnIndexOrThrow("remote_id"));
        p.subjectId = c.getLong(c.getColumnIndexOrThrow("subject_id"));
        p.subjectRemoteId = c.getLong(c.getColumnIndexOrThrow("subject_remote_id"));
        p.subjectName = c.getString(c.getColumnIndexOrThrow("subject_name"));
        p.subjectColor = c.getString(c.getColumnIndexOrThrow("subject_color"));
        p.subjectIcon = c.getString(c.getColumnIndexOrThrow("subject_icon"));
        p.date = c.getString(c.getColumnIndexOrThrow("plan_date"));
        p.startTime = c.getString(c.getColumnIndexOrThrow("start_time"));
        p.endTime = c.getString(c.getColumnIndexOrThrow("end_time"));
        p.minutes = c.getInt(c.getColumnIndexOrThrow("planned_minutes"));
        p.topic = c.getString(c.getColumnIndexOrThrow("topic"));
        p.source = c.getString(c.getColumnIndexOrThrow("source_note"));
        p.completed = c.getInt(c.getColumnIndexOrThrow("is_completed")) != 0;
        return p;
    }

    private static long nullableLong(JSONObject o, String key, long fallback) {
        if (o.isNull(key)) return fallback;
        Object value = o.opt(key);
        if (value == null || value == JSONObject.NULL) return fallback;
        if (value instanceof Number) return ((Number) value).longValue();
        try { return Long.parseLong(String.valueOf(value)); } catch (Exception ignored) { return fallback; }
    }

    private static String clean(String value) { return value == null ? "" : value.trim(); }
}
