package javax.microedition.io;

import java.util.Calendar;
import java.util.StringTokenizer;
import java.util.TimeZone;

final class HttpDate {
    private static final String[] WEEKDAYS = {
        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };
    private static final String[] MONTHS = {
        "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    };

    private HttpDate() {
    }

    static long parse(String value, long fallback) {
        if (value == null)
            return fallback;

        StringTokenizer parts = new StringTokenizer(value, " ");
        if (!parts.hasMoreTokens())
            return fallback;

        String weekday = parts.nextToken();
        int day, month, year;
        String time;
        boolean shortYear = false;

        try {
            if (weekday.endsWith(",")) {
                weekday = weekday.substring(0, weekday.length() - 1);
                shortYear = weekday.length() != 3;
                if (!isWeekday(weekday, shortYear) || parts.countTokens() != (shortYear ? 3 : 5))
                    return fallback;

                if (shortYear) {
                    String date = parts.nextToken();
                    if (date.length() != 9 || date.charAt(2) != '-' || date.charAt(6) != '-')
                        return fallback;
                    day = number(date, 0, 2);
                    month = month(date.substring(3, 6));
                    year = number(date, 7, 2);
                }
                else {
                    day = number(parts.nextToken(), 2);
                    month = month(parts.nextToken());
                    year = number(parts.nextToken(), 4);
                }

                time = parts.nextToken();
                if (!"GMT".equals(parts.nextToken()))
                    return fallback;
            }
            else {
                if (!isWeekday(weekday, false) || parts.countTokens() != 4)
                    return fallback;
                month = month(parts.nextToken());
                String dayText = parts.nextToken();
                if (dayText.length() > 2)
                    return fallback;
                day = number(dayText, dayText.length());
                time = parts.nextToken();
                year = number(parts.nextToken(), 4);
            }

            if (time.length() != 8 || time.charAt(2) != ':' || time.charAt(5) != ':')
                return fallback;
            int hour = number(time, 0, 2);
            int minute = number(time, 3, 2);
            int second = number(time, 6, 2);
            if (second > 60)
                return fallback;

            Calendar date = Calendar.getInstance(TimeZone.getTimeZone("GMT"));
            if (shortYear) {
                // RFC 9110 rolls a two-digit year back if it is more than 50 years ahead.
                date.add(Calendar.YEAR, 50);
                int latestYear = date.get(Calendar.YEAR);
                long limit = date.getTimeInMillis();
                year += latestYear - latestYear % 100;
                if (year > latestYear ||
                    (year == latestYear && millis(date, year, month, day, hour, minute, second, true) > limit))
                    year -= 100;
            }

            return millis(date, year, month, day, hour, minute, second, false);
        }
        catch (IllegalArgumentException invalidDate) {
            return fallback;
        }
    }

    private static long millis(Calendar date, int year, int month, int day, int hour, int minute,
                               int second, boolean lenient) {
        date.clear();
        date.setLenient(lenient);
        date.set(year, month, day, hour, minute, Math.min(second, 59));
        return date.getTimeInMillis() + (second == 60 ? 1_000 : 0);
    }

    private static boolean isWeekday(String token, boolean longForm) {
        for (String weekday : WEEKDAYS) {
            if (longForm ? weekday.equals(token) : token.length() == 3 && weekday.startsWith(token))
                return true;
        }
        return false;
    }

    private static int month(String token) {
        for (int i = 0; i < MONTHS.length; ++i) {
            if (MONTHS[i].equals(token))
                return i;
        }
        throw new IllegalArgumentException("Invalid HTTP date month");
    }

    private static int number(String text, int width) {
        if (text.length() != width)
            throw new IllegalArgumentException("Invalid HTTP date number");
        return number(text, 0, width);
    }

    private static int number(String text, int offset, int width) {
        int value = 0;
        for (int i = offset; i < offset + width; ++i) {
            char c = text.charAt(i);
            if (c < '0' || c > '9')
                throw new IllegalArgumentException("Invalid HTTP date digit");
            value = value * 10 + c - '0';
        }
        return value;
    }
}
