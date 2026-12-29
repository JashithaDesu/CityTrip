package se.jashitha.citytrip.core;

import java.util.Locale;

/**
 * How the visitor gets between places, with a simple time estimate per mode.
 *
 * <p>Estimates use straight-line distance times a detour factor (streets are not straight),
 * a typical city speed, and a fixed overhead: unlocking a bike, parking a car, or walking to a
 * stop and waiting for public transport. They are rough, not timetable or traffic based.
 */
public enum TravelMode {
    WALK("walk", 4.5, 1.3, 0),
    BIKE("cycle", 15.0, 1.3, 2),
    TRANSIT("public transport", 18.0, 1.4, 8),
    CAR("car", 30.0, 1.4, 5);

    private final String label;
    private final double speedKmh;
    private final double detourFactor;
    private final int overheadMinutes;

    TravelMode(String label, double speedKmh, double detourFactor, int overheadMinutes) {
        this.label = label;
        this.speedKmh = speedKmh;
        this.detourFactor = detourFactor;
        this.overheadMinutes = overheadMinutes;
    }

    public String label() {
        return label;
    }

    /** Route distance in metres for a straight-line distance. */
    public double routeMetres(double straightMetres) {
        return straightMetres * detourFactor;
    }

    /**
     * Travel time in whole minutes (rounded up) for a straight-line distance. For public transport,
     * walking is used instead when it is quicker, as nobody waits for a bus to go 300 m.
     */
    public int minutes(double straightMetres) {
        int own = overheadMinutes + (int) Math.ceil(routeMetres(straightMetres) / (speedKmh * 1000.0 / 60.0));
        return this == TRANSIT ? Math.min(own, WALK.minutes(straightMetres)) : own;
    }

    /** Parses "walk", "bike"/"cycle", "transit"/"bus", "car"; blank means walking. */
    public static TravelMode parse(String s) {
        if (s == null || s.isBlank()) {
            return WALK;
        }
        return switch (s.trim().toLowerCase(Locale.ROOT)) {
            case "walk", "walking" -> WALK;
            case "bike", "cycle", "bicycle" -> BIKE;
            case "transit", "bus", "public", "public_transport" -> TRANSIT;
            case "car", "drive" -> CAR;
            default -> throw new IllegalArgumentException("unknown travel mode: " + s);
        };
    }
}
