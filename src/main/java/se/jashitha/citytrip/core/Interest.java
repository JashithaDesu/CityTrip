package se.jashitha.citytrip.core;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** What a visitor cares about. */
public enum Interest {
    HISTORY, ART, NATURE, VIEWS, FOOD, FAMILY, SIGHTSEEING, HIKING, ADVENTURE, ACTIVITIES, NIGHTLIFE;

    /** Parses "history,nature" (case-insensitive, blanks ignored). Unknown names fail loudly. */
    public static Set<Interest> parseList(String csv) {
        Set<Interest> result = EnumSet.noneOf(Interest.class);
        if (csv == null || csv.isBlank()) {
            return result;
        }
        for (String part : csv.split(",")) {
            String p = part.trim();
            if (!p.isEmpty()) {
                result.add(Interest.valueOf(p.toUpperCase(Locale.ROOT)));
            }
        }
        return result;
    }
}
