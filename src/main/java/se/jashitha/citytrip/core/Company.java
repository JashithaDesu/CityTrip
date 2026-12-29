package se.jashitha.citytrip.core;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** Who the visitor is going with. Raises places that suit the group and leaves out ones that don't. */
public enum Company {
    SOLO("good on your own",
            EnumSet.of(Category.MUSEUM, Category.GALLERY, Category.VIEWPOINT, Category.NATURE_RESERVE,
                    Category.PEAK, Category.CAFE),
            EnumSet.noneOf(Category.class)),
    DATE("good for a date",
            EnumSet.of(Category.VIEWPOINT, Category.CAFE, Category.RESTAURANT, Category.GALLERY,
                    Category.PARK, Category.BEACH, Category.BAR),
            EnumSet.of(Category.ZOO, Category.THEME_PARK)),
    FRIENDS("good with friends",
            EnumSet.of(Category.ACTIVITY, Category.THEME_PARK, Category.RESTAURANT, Category.BAR,
                    Category.BEACH, Category.PEAK),
            EnumSet.noneOf(Category.class)),
    FAMILY("good for families",
            EnumSet.of(Category.ZOO, Category.THEME_PARK, Category.PARK, Category.BEACH,
                    Category.ACTIVITY, Category.MUSEUM),
            EnumSet.of(Category.BAR));

    private final String reason;
    private final Set<Category> suits;
    private final Set<Category> avoid;

    Company(String reason, Set<Category> suits, Set<Category> avoid) {
        this.reason = reason;
        this.suits = suits;
        this.avoid = avoid;
    }

    public String reason() {
        return reason;
    }

    public boolean suits(Category c) {
        return suits.contains(c);
    }

    public boolean avoids(Category c) {
        return avoid.contains(c);
    }

    /** Parses "date", "family" etc.; blank means no preference (null). */
    public static Company parse(String s) {
        return s == null || s.isBlank() ? null : Company.valueOf(s.trim().toUpperCase(Locale.ROOT));
    }
}
