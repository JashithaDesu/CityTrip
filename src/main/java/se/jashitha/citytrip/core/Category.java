package se.jashitha.citytrip.core;

import java.util.EnumSet;
import java.util.Set;

/** Place categories with a typical visit length and the interests they serve. */
public enum Category {
    MUSEUM(90, true, EnumSet.of(Interest.HISTORY, Interest.ART)),
    GALLERY(60, true, EnumSet.of(Interest.ART)),
    HISTORIC(30, false, EnumSet.of(Interest.HISTORY)),
    ATTRACTION(45, false, EnumSet.of(Interest.SIGHTSEEING)),
    VIEWPOINT(20, false, EnumSet.of(Interest.VIEWS, Interest.NATURE)),
    PARK(45, false, EnumSet.of(Interest.NATURE)),
    BEACH(60, false, EnumSet.of(Interest.NATURE)),
    ARTWORK(10, false, EnumSet.of(Interest.ART)),
    CAFE(40, true, EnumSet.of(Interest.FOOD)),
    RESTAURANT(60, true, EnumSet.of(Interest.FOOD)),
    ZOO(120, false, EnumSet.of(Interest.FAMILY, Interest.NATURE)),
    NATURE_RESERVE(90, false, EnumSet.of(Interest.NATURE, Interest.HIKING)),
    PEAK(60, false, EnumSet.of(Interest.HIKING, Interest.VIEWS, Interest.ADVENTURE)),
    ACTIVITY(90, true, EnumSet.of(Interest.ACTIVITIES, Interest.ADVENTURE)),
    THEME_PARK(180, false, EnumSet.of(Interest.ADVENTURE, Interest.ACTIVITIES, Interest.FAMILY)),
    BAR(60, true, EnumSet.of(Interest.NIGHTLIFE)),
    OTHER(30, false, EnumSet.noneOf(Interest.class));

    private final int visitMinutes;
    private final boolean indoor;
    private final Set<Interest> interests;

    Category(int visitMinutes, boolean indoor, Set<Interest> interests) {
        this.visitMinutes = visitMinutes;
        this.indoor = indoor;
        this.interests = interests;
    }

    public int visitMinutes() {
        return visitMinutes;
    }

    public boolean indoor() {
        return indoor;
    }

    public Set<Interest> interests() {
        return interests;
    }
}
