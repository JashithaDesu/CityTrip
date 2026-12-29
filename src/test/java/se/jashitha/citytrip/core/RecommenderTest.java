package se.jashitha.citytrip.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static se.jashitha.citytrip.core.Fixtures.city;
import static se.jashitha.citytrip.core.Fixtures.request;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RecommenderTest {

    private final Recommender recommender = new Recommender();

    private static List<String> ids(List<ScoredPlace> list) {
        return list.stream().map(s -> s.place().id()).toList();
    }

    @Test
    void onlyMatchingInterestsAreReturned() {
        var result = recommender.recommend(city(), request(EnumSet.of(Interest.HISTORY), 240, false), 10);
        assertEquals(List.of("museum", "church"), ids(result));
    }

    @Test
    void placesOutsideRadiusAreExcluded() {
        var result = recommender.recommend(city(), request(Set.of(), 240, false), 20);
        assertFalse(ids(result).contains("far_castle"));
    }

    @Test
    void closedPlacesAreExcludedButUnknownHoursAreKept() {
        var result = recommender.recommend(city(), request(EnumSet.of(Interest.ART), 240, false), 10);
        assertEquals(List.of("museum"), ids(result), "the gallery opens only at weekends");

        var history = recommender.recommend(city(), request(EnumSet.of(Interest.HISTORY), 240, false), 10);
        ScoredPlace church = history.get(1);
        assertEquals(OpeningHours.Status.UNKNOWN, church.openStatus());
        assertTrue(church.reasons().contains("opening hours unknown"));
    }

    @Test
    void rainFavoursIndoorPlaces() {
        var interests = EnumSet.of(Interest.NATURE, Interest.FOOD);
        var dry = recommender.recommend(city(), request(interests, 240, false), 10);
        var wet = recommender.recommend(city(), request(interests, 240, true), 10);
        assertEquals("cafe1", wet.get(0).place().id());
        assertTrue(ids(dry).indexOf("cafe1") > ids(wet).indexOf("cafe1"));
    }

    @Test
    void scoreDropsWithDistance() {
        var req = request(Set.of(), 240, false);
        Place near = Fixtures.place("near", Category.PARK, 0.001, 0, "24/7", 0.5);
        Place far = Fixtures.place("far", Category.PARK, 0.02, 0, "24/7", 0.5);
        assertTrue(recommender.score(near, req, req.start()).score()
                > recommender.score(far, req, req.start()).score());
    }

    @Test
    void scoreIsNullOutsideRadius() {
        var req = request(Set.of(), 240, false);
        assertNull(recommender.score(Fixtures.place("x", Category.PARK, 0.1, 0, null, 0.5), req, req.start()));
    }

    @Test
    void popularityBaselineIgnoresInterests() {
        var base = Recommender.popularityBaseline(city(), request(EnumSet.of(Interest.FOOD), 240, false), 2);
        assertEquals(List.of("museum", "gallery_closed"), base.stream().map(Place::id).toList());
    }

    @Test
    void precisionAtK() {
        assertEquals(0.4, Evaluation.precisionAtK(List.of("a", "b", "c"), Set.of("a", "c", "z"), 5), 1e-9);
        assertEquals(1.0, Evaluation.precisionAtK(List.of("a", "b"), Set.of("a", "b"), 2), 1e-9);
    }

    @Test
    void companyBoostsSuitablePlacesAndDropsUnsuitableOnes() {
        var base = new TripRequest(Fixtures.ORIGIN, Set.of(), Fixtures.WED_10, 240, 3.0, false, null);
        var date = new TripRequest(Fixtures.ORIGIN, Set.of(), Fixtures.WED_10, 240, 3.0, false, Company.DATE);
        Place view = Fixtures.place("view", Category.VIEWPOINT, 0.001, 0, "24/7", 0.5);
        Place zoo = Fixtures.place("zoo", Category.ZOO, 0.001, 0, "24/7", 0.5);
        Place bar = Fixtures.place("bar", Category.BAR, 0.001, 0, "24/7", 0.5);
        assertEquals(0.15, recommender.score(view, date, date.start()).score()
                - recommender.score(view, base, base.start()).score(), 1e-9);
        assertTrue(recommender.score(view, date, date.start()).reasons().contains("good for a date"));
        assertNull(recommender.score(zoo, date, date.start()), "zoos are left out for a date");
        var family = new TripRequest(Fixtures.ORIGIN, Set.of(), Fixtures.WED_10, 240, 3.0, false, Company.FAMILY);
        assertNull(recommender.score(bar, family, family.start()), "bars are left out for families");
    }

    @Test
    void describeNeverExcludesButExplainsWhy() {
        var req = request(EnumSet.of(Interest.FOOD), 240, false);
        Place closedGallery = city().stream().filter(p -> p.id().equals("gallery_closed")).findFirst().orElseThrow();
        assertNull(recommender.score(closedGallery, req, req.start()));
        ScoredPlace d = recommender.describe(closedGallery, req, req.start());
        assertTrue(d.reasons().contains("closed when you arrive"));
        assertTrue(d.reasons().contains("not one of your interests"));
        Place far = city().stream().filter(p -> p.id().equals("far_castle")).findFirst().orElseThrow();
        assertTrue(recommender.describe(far, req, req.start()).reasons().contains("outside your radius"));
    }

    @Test
    void newInterestsAreParsed() {
        assertEquals(EnumSet.of(Interest.HIKING, Interest.ADVENTURE, Interest.NIGHTLIFE),
                Interest.parseList("hiking, Adventure,NIGHTLIFE"));
        assertEquals(Company.FRIENDS, Company.parse("friends"));
        assertNull(Company.parse(" "));
    }
}
