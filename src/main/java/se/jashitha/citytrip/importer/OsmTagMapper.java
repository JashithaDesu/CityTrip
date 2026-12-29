package se.jashitha.citytrip.importer;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import se.jashitha.citytrip.core.Category;

/**
 * Turns OpenStreetMap tags into a category, descriptive tags and a popularity estimate.
 *
 * <p>OSM has no ratings, so popularity is a proxy built from signals that famous places
 * tend to have: a Wikidata or Wikipedia link, and names translated into many languages.
 * It is a rough estimate and is reported as such.
 */
public final class OsmTagMapper {

    private OsmTagMapper() {
    }

    /** Category for a tag set, or empty if the place is not something to visit. */
    public static Optional<Category> category(Map<String, String> t) {
        String tourism = t.getOrDefault("tourism", "");
        String leisure = t.getOrDefault("leisure", "");
        String amenity = t.getOrDefault("amenity", "");
        String natural = t.getOrDefault("natural", "");
        Category c = switch (tourism) {
            case "museum" -> Category.MUSEUM;
            case "gallery" -> Category.GALLERY;
            case "viewpoint" -> Category.VIEWPOINT;
            case "artwork" -> Category.ARTWORK;
            case "zoo", "aquarium" -> Category.ZOO;
            case "theme_park" -> Category.THEME_PARK;
            case "attraction" -> Category.ATTRACTION;
            default -> null;
        };
        if (c == null && t.containsKey("historic")) {
            c = Category.HISTORIC;
        }
        if (c == null) {
            c = switch (leisure) {
                case "park", "garden" -> Category.PARK;
                case "nature_reserve" -> Category.NATURE_RESERVE;
                case "water_park" -> Category.THEME_PARK;
                case "bowling_alley", "escape_game", "miniature_golf", "sports_centre",
                     "amusement_arcade", "trampoline_park", "ice_rink" -> Category.ACTIVITY;
                default -> null;
            };
        }
        if (c == null) {
            c = switch (amenity) {
                case "cafe" -> Category.CAFE;
                case "restaurant" -> Category.RESTAURANT;
                case "bar", "pub" -> Category.BAR;
                default -> null;
            };
        }
        if (c == null) {
            c = switch (natural) {
                case "beach" -> Category.BEACH;
                case "peak" -> Category.PEAK;
                default -> null;
            };
        }
        return Optional.ofNullable(c);
    }

    /** Short descriptive tags kept for display and future filtering. */
    public static Set<String> descriptiveTags(Map<String, String> t) {
        Set<String> tags = new LinkedHashSet<>();
        for (String key : new String[] {"tourism", "historic", "leisure", "amenity", "natural", "cuisine", "sport"}) {
            String v = t.get(key);
            if (v != null && !v.isBlank() && !"yes".equals(v)) {
                tags.add(v);
            }
        }
        if ("yes".equals(t.get("wheelchair"))) {
            tags.add("wheelchair");
        }
        if ("yes".equals(t.get("fee"))) {
            tags.add("fee");
        }
        return tags;
    }

    /** Popularity proxy in [0,1]. */
    public static double popularity(Map<String, String> t) {
        double p = 0.1;
        if (t.containsKey("wikidata")) {
            p += 0.4;
        }
        if (t.containsKey("wikipedia")) {
            p += 0.2;
        }
        if ("attraction".equals(t.get("tourism"))) {
            p += 0.1;
        }
        long translations = t.keySet().stream().filter(k -> k.startsWith("name:")).count();
        p += Math.min(0.2, translations * 0.02);
        return Math.min(1.0, p);
    }
}
