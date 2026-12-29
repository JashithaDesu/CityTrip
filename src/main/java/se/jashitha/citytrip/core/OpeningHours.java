package se.jashitha.citytrip.core;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Parser for the common subset of the OpenStreetMap opening_hours syntax.
 *
 * <p>Supported: {@code 24/7}; rules separated by {@code ;}; day lists and ranges such as
 * {@code Mo-Fr}, {@code Mo,We,Sa}, {@code Mo-Fr,Su}; time ranges such as
 * {@code 10:00-17:00,18:00-22:00} (end may be {@code 24:00}); {@code off}/{@code closed}.
 * A rule without days applies to every day. Later rules replace earlier ones for the days
 * they name, and days the rules never mention are closed, as in OSM.
 *
 * <p>Everything else (public holidays, months, week numbers, ranges past midnight, comments)
 * is not interpreted: {@link #parse(String)} then returns empty, and callers treat the
 * hours as unknown rather than guessing.
 */
public final class OpeningHours {

    /** Result of asking whether a place is open. */
    public enum Status { OPEN, CLOSED, UNKNOWN }

    private record Range(int startMin, int endMin) {
        boolean covers(int fromMin, int toMin) {
            return startMin <= fromMin && toMin <= endMin;
        }
    }

    private static final List<DayOfWeek> WEEK = List.of(DayOfWeek.values());
    private static final Map<String, DayOfWeek> DAY_CODES = Map.of(
            "mo", DayOfWeek.MONDAY, "tu", DayOfWeek.TUESDAY, "we", DayOfWeek.WEDNESDAY,
            "th", DayOfWeek.THURSDAY, "fr", DayOfWeek.FRIDAY, "sa", DayOfWeek.SATURDAY,
            "su", DayOfWeek.SUNDAY);

    private final Map<DayOfWeek, List<Range>> week;

    private OpeningHours(Map<DayOfWeek, List<Range>> week) {
        this.week = week;
    }

    /** Parses a raw opening_hours value; empty if missing or outside the supported subset. */
    public static Optional<OpeningHours> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String text = raw.trim().toLowerCase(Locale.ROOT);
        Map<DayOfWeek, List<Range>> week = new EnumMap<>(DayOfWeek.class);
        if (text.equals("24/7")) {
            for (DayOfWeek d : WEEK) {
                week.put(d, List.of(new Range(0, 24 * 60)));
            }
            return Optional.of(new OpeningHours(week));
        }
        try {
            for (String rule : text.split(";")) {
                String r = rule.trim();
                if (r.isEmpty()) {
                    continue;
                }
                applyRule(r, week);
            }
        } catch (IllegalArgumentException unsupported) {
            return Optional.empty();
        }
        return week.isEmpty() ? Optional.empty() : Optional.of(new OpeningHours(week));
    }

    private static void applyRule(String rule, Map<DayOfWeek, List<Range>> week) {
        String[] parts = rule.split("\\s+", 2);
        List<DayOfWeek> days;
        String times;
        if (Character.isDigit(parts[0].charAt(0))) {
            days = WEEK;
            times = rule;
        } else {
            if (parts.length < 2) {
                throw new IllegalArgumentException("rule without times: " + rule);
            }
            days = parseDays(parts[0]);
            times = parts[1].trim();
        }
        List<Range> ranges = times.equals("off") || times.equals("closed")
                ? List.of() : parseRanges(times);
        for (DayOfWeek d : days) {
            week.put(d, ranges);
        }
    }

    private static List<DayOfWeek> parseDays(String spec) {
        List<DayOfWeek> days = new ArrayList<>();
        for (String piece : spec.split(",")) {
            String[] ends = piece.split("-");
            DayOfWeek from = day(ends[0]);
            if (ends.length == 1) {
                days.add(from);
            } else if (ends.length == 2) {
                DayOfWeek to = day(ends[1]);
                for (int i = from.ordinal(); ; i = (i + 1) % 7) {
                    days.add(WEEK.get(i));
                    if (i == to.ordinal()) {
                        break;
                    }
                }
            } else {
                throw new IllegalArgumentException("bad day range: " + piece);
            }
        }
        return days;
    }

    private static DayOfWeek day(String code) {
        DayOfWeek d = DAY_CODES.get(code.trim());
        if (d == null) {
            throw new IllegalArgumentException("unknown day: " + code);
        }
        return d;
    }

    private static List<Range> parseRanges(String spec) {
        List<Range> ranges = new ArrayList<>();
        for (String piece : spec.split(",")) {
            String[] ends = piece.trim().split("-");
            if (ends.length != 2) {
                throw new IllegalArgumentException("bad time range: " + piece);
            }
            int start = minutes(ends[0]);
            int end = minutes(ends[1]);
            if (end <= start) {
                throw new IllegalArgumentException("range past midnight not supported: " + piece);
            }
            ranges.add(new Range(start, end));
        }
        return ranges;
    }

    private static int minutes(String hhmm) {
        String[] p = hhmm.trim().split(":");
        if (p.length != 2) {
            throw new IllegalArgumentException("bad time: " + hhmm);
        }
        int h = Integer.parseInt(p[0]);
        int m = Integer.parseInt(p[1]);
        if (h < 0 || h > 24 || m < 0 || m > 59 || (h == 24 && m != 0)) {
            throw new IllegalArgumentException("bad time: " + hhmm);
        }
        return h * 60 + m;
    }

    /** Whether the place is open for the whole visit [start, start + minutes] on that day. */
    public Status openDuring(DayOfWeek day, LocalTime start, int minutes) {
        List<Range> ranges = week.get(day);
        if (ranges == null) {
            return Status.CLOSED; // as in OSM: times the rules do not mention are closed
        }
        int from = start.getHour() * 60 + start.getMinute();
        int to = from + minutes;
        for (Range r : ranges) {
            if (r.covers(from, to)) {
                return Status.OPEN;
            }
        }
        return Status.CLOSED;
    }

    /**
     * When the opening interval that contains {@code time} ends, as "HH:mm" ("24:00" for midnight).
     * Empty if the place is closed at that time.
     */
    public Optional<String> closesAt(DayOfWeek day, LocalTime time) {
        int t = time.getHour() * 60 + time.getMinute();
        for (Range r : week.getOrDefault(day, List.of())) {
            if (r.startMin() <= t && t < r.endMin()) {
                return Optional.of(String.format("%02d:%02d", r.endMin() / 60, r.endMin() % 60));
            }
        }
        return Optional.empty();
    }

    /** Convenience: closing time for a raw string; empty when unknown, unparseable or closed. */
    public static Optional<String> closesAt(String raw, DayOfWeek day, LocalTime time) {
        return parse(raw).flatMap(h -> h.closesAt(day, time));
    }

    /** Convenience: status for a raw string, UNKNOWN when it cannot be parsed. */
    public static Status statusOf(String raw, DayOfWeek day, LocalTime start, int minutes) {
        return parse(raw).map(h -> h.openDuring(day, start, minutes)).orElse(Status.UNKNOWN);
    }
}
