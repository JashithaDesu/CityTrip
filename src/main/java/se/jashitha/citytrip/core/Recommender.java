package se.jashitha.citytrip.core;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Content-based recommender: scores places by interest match, popularity, distance,
 * weather and opening hours. Every score comes with human-readable reasons.
 */
public final class Recommender {

    /** Weights of the score parts. Kept together so they can be tuned and reported. */
    public record Weights(double interest, double popularity, double distance,
                          double weather, double unknownHours, double company) {
        public static Weights defaults() {
            return new Weights(0.6, 0.3, 0.2, 0.2, 0.05, 0.15);
        }
    }

    private final Weights w;

    public Recommender() {
        this(Weights.defaults());
    }

    public Recommender(Weights weights) {
        this.w = weights;
    }

    /** Scores one place for a request at a given time; null if it must be excluded. */
    public ScoredPlace score(Place p, TripRequest req, LocalDateTime when) {
        return compute(p, req, when, true);
    }

    /**
     * Scores a place the visitor chose themselves: never excluded, but the reasons say what is
     * wrong with it (closed on arrival, outside the radius, not one of their interests).
     */
    public ScoredPlace describe(Place p, TripRequest req, LocalDateTime when) {
        return compute(p, req, when, false);
    }

    private ScoredPlace compute(Place p, TripRequest req, LocalDateTime when, boolean strict) {
        List<String> warnings = new ArrayList<>();
        double distance = req.origin().distanceMetres(p.location());
        double maxMetres = req.maxRadiusKm() * 1000;
        if (distance > maxMetres) {
            if (strict) {
                return null;
            }
            warnings.add("outside your radius");
        }
        Set<Interest> overlap = EnumSet.noneOf(Interest.class);
        overlap.addAll(p.category().interests());
        overlap.retainAll(req.interests());
        if (!req.interests().isEmpty() && overlap.isEmpty()) {
            if (strict) {
                return null; // not what they asked for
            }
            warnings.add("not one of your interests");
        }
        Company company = req.company();
        if (company != null && company.avoids(p.category())) {
            if (strict) {
                return null;
            }
            warnings.add("less suited to this group");
        }
        OpeningHours.Status open = OpeningHours.statusOf(p.openingHours(),
                when.getDayOfWeek(), when.toLocalTime(), p.category().visitMinutes());
        if (open == OpeningHours.Status.CLOSED) {
            if (strict) {
                return null;
            }
            warnings.add("closed when you arrive");
        }

        List<String> reasons = new ArrayList<>(warnings);
        double interestPart = req.interests().isEmpty() ? 0.5
                : (double) overlap.size() / req.interests().size();
        if (!overlap.isEmpty()) {
            reasons.add("matches " + overlap.stream().map(i -> i.name().toLowerCase()).collect(java.util.stream.Collectors.joining(", ")));
        }
        double score = w.interest() * interestPart
                + w.popularity() * p.popularity()
                - w.distance() * Math.min(1.0, distance / maxMetres);
        if (company != null && company.suits(p.category())) {
            score += w.company();
            reasons.add(company.reason());
        }
        if (p.popularity() >= 0.7) {
            reasons.add("well known");
        }
        reasons.add(String.format(java.util.Locale.ROOT, "%.1f km away", distance / 1000));
        if (req.rainy()) {
            if (p.category().indoor()) {
                score += w.weather();
                reasons.add("indoor, good for rain");
            } else {
                score -= w.weather();
            }
        }
        if (open == OpeningHours.Status.UNKNOWN) {
            score -= w.unknownHours();
            reasons.add("opening hours unknown");
        } else if (open == OpeningHours.Status.OPEN) {
            reasons.add("open at this time");
        }
        return new ScoredPlace(p, score, distance, open, List.copyOf(reasons));
    }

    /** Top-k places for the request at its start time, best first. */
    public List<ScoredPlace> recommend(Collection<Place> places, TripRequest req, int k) {
        return places.stream()
                .map(p -> score(p, req, req.start()))
                .filter(s -> s != null)
                .sorted(Comparator.comparingDouble(ScoredPlace::score).reversed()
                        .thenComparing(s -> s.place().id()))
                .limit(k)
                .toList();
    }

    /** Baseline for evaluation: most popular places within the radius, ignoring interests. */
    public static List<Place> popularityBaseline(Collection<Place> places, TripRequest req, int k) {
        double maxMetres = req.maxRadiusKm() * 1000;
        return places.stream()
                .filter(p -> req.origin().distanceMetres(p.location()) <= maxMetres)
                .sorted(Comparator.comparingDouble(Place::popularity).reversed()
                        .thenComparing(Place::id))
                .limit(k)
                .toList();
    }
}
