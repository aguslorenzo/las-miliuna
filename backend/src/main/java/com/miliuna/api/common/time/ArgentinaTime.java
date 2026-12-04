package com.miliuna.api.common.time;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public final class ArgentinaTime {

    public static final ZoneId AR_ZONE = ZoneId.of("America/Argentina/Buenos_Aires");
    public static final DateTimeFormatter CSV_DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private ArgentinaTime() {
    }

    public static LocalDate todayAr() {
        return LocalDate.now(AR_ZONE);
    }

    public static YearMonth currentYearMonthAr() {
        return YearMonth.now(AR_ZONE);
    }

    public static Instant startOfDayAr(LocalDate date) {
        return date.atStartOfDay(AR_ZONE).toInstant();
    }

    public static Instant startOfNextDayAr(LocalDate date) {
        return date.plusDays(1).atStartOfDay(AR_ZONE).toInstant();
    }

    public static String formatCsvDateTimeAr(Instant instant) {
        if (instant == null) {
            return "";
        }
        return CSV_DATE_TIME_FORMATTER.format(instant.atZone(AR_ZONE));
    }
}
