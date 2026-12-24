package se.jashitha.citytrip.importer;

import java.util.Map;

/** A latitude/longitude rectangle. */
public record BoundingBox(double south, double west, double north, double east) {

    public BoundingBox {
        if (south >= north || west >= east) {
            throw new IllegalArgumentException("south<north and west<east required");
        }
        if ((north - south) * (east - west) > 0.25) {
            throw new IllegalArgumentException("area too large for one Overpass request");
        }
    }

    /** Approximate city-centre boxes so a demo can start without looking up coordinates. */
    public static final Map<String, BoundingBox> PRESETS = Map.of(
            "karlskrona", new BoundingBox(56.145, 15.550, 56.185, 15.620),
            "stockholm", new BoundingBox(59.305, 18.020, 59.345, 18.120),
            "linkoping", new BoundingBox(58.395, 15.590, 58.425, 15.650),
            "gothenburg", new BoundingBox(57.685, 11.940, 57.725, 12.010));
}
