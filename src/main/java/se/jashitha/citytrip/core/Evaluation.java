package se.jashitha.citytrip.core;

import java.util.List;
import java.util.Set;

/** Offline evaluation helpers. */
public final class Evaluation {

    private Evaluation() {
    }

    /**
     * Precision@k: share of the first k recommended ids that a person judged relevant.
     * Divides by k even when fewer than k were recommended, so returning less is not rewarded.
     */
    public static double precisionAtK(List<String> recommendedIds, Set<String> relevantIds, int k) {
        if (k <= 0) {
            throw new IllegalArgumentException("k must be positive");
        }
        long hits = recommendedIds.stream().limit(k).filter(relevantIds::contains).count();
        return (double) hits / k;
    }
}
