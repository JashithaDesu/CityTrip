package se.jashitha.citytrip.core;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Builds a route that fits a time budget, using the visitor's travel mode.
 *
 * <p>Greedy: from the current position, pick the reachable place with the best score per
 * minute of travel (a place 15 minutes away counts half as much as one next door), check it
 * is open on arrival and fits in the remaining time, then move there. At most one food stop
 * is added so the day is not all cafes. This is a heuristic, not an optimal solution to the
 * underlying orienteering problem; it is fast and easy to explain.
 *
 * <p>Every leg also carries the estimated time for all travel modes, so the visitor can
 * compare walking, cycling, public transport and car for each step.
 */
public final class ItineraryPlanner {

    /**
     * One stop on the route.
     *
     * @param travelMinutes  time to get here from the previous stop (or the start) with the chosen mode
     * @param legMetres      route distance of that leg with the chosen mode
     * @param minutesByMode  the same leg's estimated time for every travel mode
     */
    public record Stop(ScoredPlace place, int travelMinutes, double legMetres,
                       Map<TravelMode, Integer> minutesByMode, LocalDateTime arrive, LocalDateTime leave) {
    }

    /**
     * The whole route.
     *
     * @param totalMinutesByMode total travel time of the same stops, in the same order, per mode
     */
    public record Itinerary(TravelMode mode, List<Stop> stops, int totalTravelMinutes, double totalMetres,
                            Map<TravelMode, Integer> totalMinutesByMode, LocalDateTime end) {
    }

    private final Recommender recommender;

    public ItineraryPlanner(Recommender recommender) {
        this.recommender = recommender;
    }

    public Itinerary plan(Collection<Place> places, TripRequest req) {
        TravelMode mode = req.mode();
        List<Place> remaining = new ArrayList<>(places);
        List<Place> chosen = new ArrayList<>();
        GeoPoint here = req.origin();
        LocalDateTime now = req.start();
        LocalDateTime end = req.start().plusMinutes(req.budgetMinutes());
        boolean hadFood = false;

        while (true) {
            Place best = null;
            LocalDateTime bestLeave = null;
            double bestValue = Double.NEGATIVE_INFINITY;
            for (Place p : remaining) {
                if (hadFood && p.category().interests().contains(Interest.FOOD)) {
                    continue;
                }
                int travel = mode.minutes(here.distanceMetres(p.location()));
                LocalDateTime arrive = now.plusMinutes(travel);
                LocalDateTime leave = arrive.plusMinutes(p.category().visitMinutes());
                if (leave.isAfter(end)) {
                    continue;
                }
                ScoredPlace scored = recommender.score(p, req, arrive);
                if (scored == null) {
                    continue; // out of radius, wrong interest, unsuitable or closed on arrival
                }
                double value = scored.score() / (1.0 + travel / 15.0);
                if (value > bestValue || (value == bestValue && best != null && p.id().compareTo(best.id()) < 0)) {
                    bestValue = value;
                    best = p;
                    bestLeave = leave;
                }
            }
            if (best == null || bestValue <= 0) {
                break;
            }
            chosen.add(best);
            remaining.remove(best);
            here = best.location();
            now = bestLeave;
            hadFood |= best.category().interests().contains(Interest.FOOD);
        }
        return build(chosen, req, true);
    }

    /**
     * Times a route the visitor arranged themselves, in their order. Nothing is dropped:
     * a stop that is closed on arrival or runs past the budget is kept and flagged in its reasons.
     */
    public Itinerary timeRoute(List<Place> order, TripRequest req) {
        return build(order, req, false);
    }

    private Itinerary build(List<Place> order, TripRequest req, boolean planned) {
        TravelMode mode = req.mode();
        List<Stop> stops = new ArrayList<>();
        Map<TravelMode, Integer> totals = new EnumMap<>(TravelMode.class);
        for (TravelMode m : TravelMode.values()) {
            totals.put(m, 0);
        }
        GeoPoint here = req.origin();
        LocalDateTime now = req.start();
        LocalDateTime end = req.start().plusMinutes(req.budgetMinutes());
        int travelTotal = 0;
        double metresTotal = 0;
        for (Place p : order) {
            double straight = here.distanceMetres(p.location());
            Map<TravelMode, Integer> byMode = new EnumMap<>(TravelMode.class);
            for (TravelMode m : TravelMode.values()) {
                byMode.put(m, m.minutes(straight));
                totals.merge(m, m.minutes(straight), Integer::sum);
            }
            int travel = byMode.get(mode);
            LocalDateTime arrive = now.plusMinutes(travel);
            LocalDateTime leave = arrive.plusMinutes(p.category().visitMinutes());
            ScoredPlace scored = planned ? recommender.score(p, req, arrive) : null;
            if (scored == null) {
                scored = recommender.describe(p, req, arrive);
            }
            if (leave.isAfter(end)) {
                List<String> reasons = new ArrayList<>(scored.reasons());
                reasons.add(0, "runs past your time budget");
                scored = new ScoredPlace(scored.place(), scored.score(), scored.distanceMetres(),
                        scored.openStatus(), List.copyOf(reasons));
            }
            double leg = mode.routeMetres(straight);
            stops.add(new Stop(scored, travel, leg, Map.copyOf(byMode), arrive, leave));
            travelTotal += travel;
            metresTotal += leg;
            here = p.location();
            now = leave;
        }
        return new Itinerary(mode, List.copyOf(stops), travelTotal, metresTotal, Map.copyOf(totals), now);
    }

    /** Route metres for visiting the given places in the given order from an origin, for one mode. */
    public double routeMetres(GeoPoint origin, List<Place> order, TravelMode mode) {
        double total = 0;
        GeoPoint here = origin;
        for (Place p : order) {
            total += mode.routeMetres(here.distanceMetres(p.location()));
            here = p.location();
        }
        return total;
    }

    /** Walking route metres (kept for the evaluation runner). */
    public double routeMetres(GeoPoint origin, List<Place> order) {
        return routeMetres(origin, order, TravelMode.WALK);
    }
}
