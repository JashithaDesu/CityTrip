package se.jashitha.citytrip.core;

import java.util.List;

/** A place with its score, distance and the reasons behind the score (shown in the UI). */
public record ScoredPlace(Place place, double score, double distanceMetres,
                          OpeningHours.Status openStatus, List<String> reasons) {
}
