package com.amy.app.ui.kit;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Prices and dates written the same way as on the website. */
public final class Fmt {
    private Fmt() {}

    public static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");
    private static final NumberFormat numbers = NumberFormat.getNumberInstance(Locale.US);

    static {
        numbers.setMinimumFractionDigits(0);
        numbers.setMaximumFractionDigits(2);
    }

    /** Money is stored in cents: 248000 → "2 480 TND" (same as the website's price pipe). */
    public static String price(Long cents, String currency) {
        if (cents == null) return "";
        return numbers.format(cents / 100.0).replace(",", " ") + " " + (currency == null ? "TND" : currency);
    }

    public static String price(long cents) {
        return price(cents, "TND");
    }

    public static Instant instant(String iso) {
        if (iso == null) return null;
        try {
            return Instant.parse(iso);
        } catch (Exception e) {
            return null;
        }
    }

    private static String format(String iso, String pattern) {
        Instant i = instant(iso);
        return i == null ? "" : i.atZone(TUNIS).format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
    }

    /** "28 Nov 2026" */
    public static String day(String iso) { return format(iso, "d MMM yyyy"); }

    /** "Thursday 17 December · 15:30" */
    public static String dayAndTime(String iso) { return format(iso, "EEEE d MMMM · HH:mm"); }

    /** "28 Nov, 14:05" (the bell). */
    public static String shortStamp(String iso) { return format(iso, "d MMM, HH:mm"); }

    /** "9 Dec · 17:52" (the workshop diary). */
    public static String diaryStamp(String iso) { return format(iso, "d MMM · HH:mm"); }

    /** "pending_payment" → "Pending payment" */
    public static String humanize(String code) {
        if (code == null || code.isEmpty()) return "";
        String s = code.replace('_', ' ');
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    public static String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    public static String greeting() {
        int h = LocalTime.now(TUNIS).getHour();
        return h < 12 ? "Good morning" : h < 18 ? "Good afternoon" : "Good evening";
    }

    public static String today() {
        return LocalDate.now(TUNIS).format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH));
    }
}
