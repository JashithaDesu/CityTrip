package se.jashitha.citytrip.core;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/** Small, made-up places on a grid near Karlskrona so distances are easy to reason about. */
final class Fixtures {

    static final GeoPoint ORIGIN = new GeoPoint(56.1612, 15.5869);
    /** A Wednesday morning. */
    static final LocalDateTime WED_10 = LocalDateTime.of(2027, 6, 16, 10, 0);

    private Fixtures() {
    }

    /** About 111 m per 0.001 degree latitude. */
    static Place place(String id, Category c, double dLat, double dLon, String hours, double pop) {
        return new Place(id, id, ORIGIN.lat() + dLat, ORIGIN.lon() + dLon, c, Set.of(), hours, pop);
    }

    static List<Place> city() {
        return List.of(
                place("museum", Category.MUSEUM, 0.004, 0.0, "Mo-Su 10:00-17:00", 0.9),
                place("church", Category.HISTORIC, 0.002, 0.002, null, 0.6),
                place("park", Category.PARK, -0.003, 0.0, "24/7", 0.4),
                place("viewpoint", Category.VIEWPOINT, 0.0, 0.006, null, 0.5),
                place("cafe1", Category.CAFE, 0.001, 0.0, "Mo-Su 08:00-18:00", 0.3),
                place("cafe2", Category.CAFE, 0.002, 0.0, "Mo-Su 08:00-18:00", 0.3),
                place("gallery_closed", Category.GALLERY, 0.001, 0.001, "Sa-Su 11:00-16:00", 0.8),
                place("far_castle", Category.HISTORIC, 0.2, 0.0, null, 1.0));
    }

    static TripRequest request(Set<Interest> interests, int minutes, boolean rainy) {
        return new TripRequest(ORIGIN, interests, WED_10, minutes, 3.0, rainy);
    }
}
