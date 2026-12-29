package se.jashitha.citytrip.core;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * What the visitor asks for.
 *
 * @param origin        where they start (hotel, station, current position)
 * @param interests     what they care about; empty means "anything"
 * @param start         when they start
 * @param budgetMinutes how long they have
 * @param maxRadiusKm   how far from the origin places may be
 * @param rainy         prefer indoor places
 * @param company       who they go with, or null for no preference
 * @param mode          how they travel between places; null means walking
 */
public record TripRequest(GeoPoint origin, Set<Interest> interests, LocalDateTime start,
                          int budgetMinutes, double maxRadiusKm, boolean rainy, Company company,
                          TravelMode mode) {

    public TripRequest(GeoPoint origin, Set<Interest> interests, LocalDateTime start,
                       int budgetMinutes, double maxRadiusKm, boolean rainy, Company company) {
        this(origin, interests, start, budgetMinutes, maxRadiusKm, rainy, company, TravelMode.WALK);
    }

    public TripRequest(GeoPoint origin, Set<Interest> interests, LocalDateTime start,
                       int budgetMinutes, double maxRadiusKm, boolean rainy) {
        this(origin, interests, start, budgetMinutes, maxRadiusKm, rainy, null, TravelMode.WALK);
    }

    public TripRequest {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(start, "start");
        mode = mode == null ? TravelMode.WALK : mode;
        interests = interests == null || interests.isEmpty()
                ? EnumSet.noneOf(Interest.class) : EnumSet.copyOf(interests);
        if (budgetMinutes <= 0) {
            throw new IllegalArgumentException("budgetMinutes must be positive");
        }
        if (maxRadiusKm <= 0) {
            throw new IllegalArgumentException("maxRadiusKm must be positive");
        }
    }
}
