package com.jnu.campus.mutual.common;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * 时间工具：SQLite 中同时存在 "2026-10-30 18:40:04.819757"（旧数据）与
 * "2026-12-02 18:40:04"（新写入）两种格式，统一输出 ISO-8601（秒级）。
 */
public final class TimeUtil {

    private static final DateTimeFormatter DB_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DB_FMT_MS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSS");
    private static final DateTimeFormatter ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private TimeUtil() {
    }

    public static String nowDb() {
        return LocalDateTime.now().format(DB_FMT);
    }

    public static String nowIso() {
        return LocalDateTime.now().format(ISO_FMT);
    }

    public static String today() {
        return LocalDate.now().toString();
    }

    /** N 天前的数据库时间字符串，用于列表按时间窗口过滤。 */
    public static String dbDaysAgo(int days) {
        return LocalDateTime.now().minusDays(Math.max(days, 0)).format(DB_FMT);
    }

    /** DB 时间 → ISO；无法解析时原样返回，避免因为历史脏数据导致接口 500。 */
    public static String toIso(String dbValue) {
        if (dbValue == null || dbValue.trim().isEmpty()) {
            return null;
        }
        String v = dbValue.trim().replace('T', ' ');
        int dot = v.indexOf('.');
        if (dot > 0) {
            v = v.substring(0, dot);
        }
        try {
            return LocalDateTime.parse(v, DB_FMT).format(ISO_FMT);
        } catch (DateTimeParseException e) {
            return dbValue;
        }
    }

    /** 取日期部分（yyyy-MM-dd），用于看板趋势聚合。 */
    public static String datePart(String dbValue) {
        if (dbValue == null || dbValue.length() < 10) {
            return "";
        }
        return dbValue.substring(0, 10);
    }

    public static LocalDateTime parseDb(String dbValue) {
        if (dbValue == null || dbValue.trim().isEmpty()) {
            return null;
        }
        String v = dbValue.trim().replace('T', ' ');
        int dot = v.indexOf('.');
        if (dot > 0) {
            v = v.substring(0, dot);
        }
        try {
            return LocalDateTime.parse(v, DB_FMT);
        } catch (DateTimeParseException e) {
            try {
                return LocalDateTime.parse(dbValue, DB_FMT_MS);
            } catch (DateTimeParseException ignored) {
                return null;
            }
        }
    }
}
