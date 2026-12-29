package se.jashitha.citytrip.core;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Builds a walking route that fits a time budget.
 *
 * <p>Greedy: from the current position, pick the reachable place with the best
 * score per unit of walking (a place 15 minutes away counts half as much as one next door),
 * check it is open on arrival and fits in the remaining time, then move there. At most one
 * food stop is added so the day is not all cafes. This is a heuristic, not an optimal
 * solution to the underlying orienteering problem; it is fast and easy to explain.
 */
public final class ItineraryPlanner {

    /** One stop on the route; {@code legMetres} is the walking distance from the previous stop (or the start). */
    public record Stop(ScoredPlace place, int walkMinutes, double legMetres, LocalDateTime arrive, LocalDateTime leave) {
    }

    /** The whole route. */
    public record Itinerary(List<Stop> stops, int totalWalkMinutes, double totalWalkMetres,
                            LocalDateTime end) {
    }

    private final Recommender recommender;
    private final double speedKmh;
    private final double detourFactor;

    public ItineraryPlanner(Recommender recommender) {
        this(recommender, 4.5, 1.3);
    }

    public ItineraryPlanner(Recommender recommender, double speedKmh, double detourFactor) {
        this.recommender = recommender;
        this.speedKmh = speedKmh;
        this.detourFactor = detourFactor;
    }

    public Itinerary plan(Collection<Place> places, TripRequest req) {
        List<Place> remaining = new ArrayList<>(places);
        List<Stop> stops = new ArrayList<>();
        GeoPoint here = req.origin();
        LocalDateTime now = req.start();
        LocalDateTime end = req.start().plusMinutes(req.budgetMinutes());
        boolean hadFood = false;
        int walkTotal = 0;
        double metresTotal = 0;

        while (true) {
            Stop best = null;
            double bestValue = Double.NEGATIVE_INFINITY;
            for (Place p : remaining) {
                if (hadFood && p.category().interests().contains(Interest.FOOD)) {
                    continue;
                }
                int walk = here.walkingMinutes(p.location(), speedKmh, detourFactor);
                LocalDateTime arrive = now.plusMinutes(walk);
                LocalDateTime leave = arrive.plusMinutes(p.category().visitMinutes());
                if (leave.isAfter(end)) {
                    continue;
                }
                ScoredPlace scored = recommender.score(p, req, arrive);
                if (scored == null) {
                    continue; // out of radius, wrong interest or closed on arrival
                }
                double value = scored.score() / (1.0 + walk / 15.0);
                if (value > bestValue
                        || (value == bestValue && best != null
                            && p.id().compareTo(best.place().place().id()) < 0)) {
                    bestValue = value;
                    best = new Stop(scored, walk, here.distanceMetres(p.location()) * detourFactor, arrive, leave);
                }
            }
            if (best == null || bestValue <= 0) {
                break;
            }
            stops.add(best);
            Place chosen = best.place().place();
            remaining.remove(chosen);
            metresTotal += best.legMetres();
            walkTotal += best.walkMinutes();
            here = chosen.location();
            now = best.leave();
            hadFood |= chosen.category().interests().contains(Interest.FOOD);
        }
        return new Itinerary(List.copyOf(stops), walkTotal, metresTotal, now);
    }

    /**
     * Times a route the visitor arranged themselves, in their order. Nothing is dropped:
     * a stop that is closed on arrival or runs past the budget is kept and flagged in its reasons.
     */
    public Itinerary timeRoute(List<Place> order, TripRequest req) {
        List<Stop> stops = new ArrayList<>();
        GeoPoint here = req.origin();
        LocalDateTime now = req.start();
        LocalDateTime end = req.start().plusMinutes(req.budgetMinutes());
        int walkTotal = 0;
        double metresTotal = 0;
        for (Place p : order) {
            int walk = here.walkingMinutes(p.location(), speedKmh, detourFactor);
            double leg = here.distanceMetres(p.location()) * detourFactor;
            LocalDateTime arrive = now.plusMinutes(walk);
            LocalDateTime leave = arrive.plusMinutes(p.category().visitMinutes());
            ScoredPlace described = recommender.describe(p, req, arrive);
            if (leave.isAfter(end)) {
                List<String> reasons = new ArrayList<>(described.reasons());
                reasons.add(0, "runs past your time budget");
                described = new ScoredPlace(described.place(), described.score(), described.distanceMetres(),
                        described.openStatus(), List.copyOf(reasons));
            }
            stops.add(new Stop(described, walk, leg, arrive, leave));
            walkTotal += walk;
            metresTotal += leg;
            here = p.location();
            now = leave;
        }
        return new Itinerary(List.copyOf(stops), walkTotal, metresTotal, now);
    }

    /** Walking metres for visiting the given places in the given order from an origin. */
    public double routeMetres(GeoPoint origin, List<Place> order) {
        double total = 0;
        GeoPoint here = origin;
        for (Place p : order) {
            total += here.distanceMetres(p.location()) * detourFactor;
            here = p.location();
        }
        return total;
    }
}
