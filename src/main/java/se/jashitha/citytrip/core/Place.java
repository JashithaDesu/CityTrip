package se.jashitha.citytrip.core;

import java.util.Objects;
import java.util.Set;

/**
 * A place someone could visit.
 *
 * @param id           stable id, e.g. "node/123456" from OpenStreetMap
 * @param name         display name
 * @param lat          latitude in degrees
 * @param lon          longitude in degrees
 * @param category     main category, decides visit duration and interests
 * @param tags         extra descriptive tags (e.g. "castle", "indoor")
 * @param openingHours raw OSM opening_hours string, may be null
 * @param popularity   0..1, a proxy for how well known the place is
 */
public record Place(String id, String name, double lat, double lon, Category category,
                    Set<String> tags, String openingHours, double popularity) {

    public Place {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(category, "category");
        tags = tags == null ? Set.of() : Set.copyOf(tags);
        if (popularity < 0 || popularity > 1) {
            throw new IllegalArgumentException("popularity must be in [0,1]: " + popularity);
        }
    }

    public GeoPoint location() {
        return new GeoPoint(lat, lon);
    }
}
