package com.ashkanrafiee.balance;

import android.content.Context;

import java.util.TimeZone;

/** Shared formatting/parsing for the planning screens: amounts go through
 *  CurrencyHelper (display unit follows the user's settings), and user-typed
 *  amounts are interpreted in the display unit, then stored as rials. */
final class PlanningFormats {
    private static final char[] FA_DIGITS = {'۰','۱','۲','۳','۴','۵','۶','۷','۸','۹'};

    private PlanningFormats() {}

    static String amount(Context context, long rials) {
        return CurrencyHelper.amount(context, rials);
    }

    /** Parses a user-typed amount in the display unit to rials; -1 when invalid. */
    static long parseAmountRials(Context context, String text) {
        if (text == null) return -1;
        String s = Digits.ascii(text).replace(",", "").replace("٬", "")
                .replace(" ", "").trim();
        if (s.isEmpty()) return -1;
        try {
            long value = Long.parseLong(s);
            if (value <= 0) return -1;
            return CurrencyHelper.CURRENCY_TOMAN.equals(CurrencyHelper.currency(context))
                    ? value * 10 : value;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static CalendarSystem displayCalendar(Context context) {
        return RegionHelper.isIran(context) ? CalendarSystem.JALALI : CalendarSystem.GREGORIAN;
    }

    /** "1405/09/07" in the display calendar; Persian digits on Persian locales. */
    static String dateLabel(Context context, long millis) {
        int[] ymd;
        if (displayCalendar(context) == CalendarSystem.JALALI) {
            ymd = MonthBuckets.jalaliOf(millis, TimeZone.getDefault());
        } else {
            int[] c = Commitment.civilDay(millis, CalendarSystem.GREGORIAN);
            ymd = c;
        }
        String s = String.format("%d/%02d/%02d", ymd[0], ymd[1], ymd[2]);
        return LocaleHelper.isPersian(context) ? toPersianDigits(s) : s;
    }

    /** "آذر ۱۴۰۵" style month label for the display calendar. */
    static String monthLabel(Context context, int year, int month) {
        String[] months = displayCalendar(context) == CalendarSystem.JALALI
                ? context.getResources().getStringArray(R.array.planning_jalali_months)
                : context.getResources().getStringArray(R.array.planning_gregorian_months);
        String name = month >= 1 && month <= months.length ? months[month - 1] : String.valueOf(month);
        String s = name + " " + year;
        return LocaleHelper.isPersian(context) ? toPersianDigits(s) : s;
    }

    static int[] currentMonth(Context context) {
        long now = System.currentTimeMillis();
        if (displayCalendar(context) == CalendarSystem.JALALI) {
            int[] ymd = MonthBuckets.jalaliOf(now, TimeZone.getDefault());
            return new int[]{ymd[0], ymd[1]};
        }
        int[] c = Commitment.civilDay(now, CalendarSystem.GREGORIAN);
        return new int[]{c[0], c[1]};
    }

    static String toPersianDigits(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            out.append(c >= '0' && c <= '9' ? FA_DIGITS[c - '0'] : c);
        }
        return out.toString();
    }
}
