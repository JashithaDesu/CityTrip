package se.jashitha.citytrip.core;

/** A point on Earth with great-circle distance and walking time. */
public record GeoPoint(double lat, double lon) {

    private static final double EARTH_RADIUS_M = 6_371_000.0;

    public GeoPoint {
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
            throw new IllegalArgumentException("invalid coordinate: " + lat + "," + lon);
        }
    }

    /** Haversine distance in metres. */
    public double distanceMetres(GeoPoint other) {
        double dLat = Math.toRadians(other.lat - lat);
        double dLon = Math.toRadians(other.lon - lon);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(other.lat))
                * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(a));
    }

    /**
     * Walking time in whole minutes, rounded up. Straight-line distance is multiplied by a
     * detour factor because streets are rarely straight.
     */
    public int walkingMinutes(GeoPoint other, double speedKmh, double detourFactor) {
        double metres = distanceMetres(other) * detourFactor;
        return (int) Math.ceil(metres / (speedKmh * 1000.0 / 60.0));
    }
}
