package se.jashitha.citytrip.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static se.jashitha.citytrip.core.Fixtures.city;
import static se.jashitha.citytrip.core.Fixtures.request;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ItineraryPlannerTest {

    private final ItineraryPlanner planner = new ItineraryPlanner(new Recommender());

    @Test
    void routeFitsTheTimeBudget() {
        var req = request(Set.of(), 180, false);
        var it = planner.plan(city(), req);
        assertFalse(it.stops().isEmpty());
        assertFalse(it.end().isAfter(req.start().plusMinutes(180)));
    }

    @Test
    void stopsFollowEachOtherInTime() {
        var it = planner.plan(city(), request(Set.of(), 300, false));
        for (int i = 1; i < it.stops().size(); i++) {
            var prev = it.stops().get(i - 1);
            var cur = it.stops().get(i);
            assertEquals(prev.leave().plusMinutes(cur.walkMinutes()), cur.arrive());
        }
    }

    @Test
    void atMostOneFoodStop() {
        var it = planner.plan(city(), request(EnumSet.of(Interest.FOOD, Interest.NATURE), 480, false));
        long food = it.stops().stream()
                .filter(s -> s.place().place().category().interests().contains(Interest.FOOD)).count();
        assertEquals(1, food);
    }

    @Test
    void noStopIsClosedOnArrival() {
        var it = planner.plan(city(), request(Set.of(), 480, false));
        assertTrue(it.stops().stream()
                .noneMatch(s -> s.place().openStatus() == OpeningHours.Status.CLOSED));
        assertTrue(it.stops().stream().noneMatch(s -> s.place().place().id().equals("gallery_closed")));
    }

    @Test
    void tinyBudgetGivesEmptyRoute() {
        assertTrue(planner.plan(city(), request(Set.of(), 5, false)).stops().isEmpty());
    }

    @Test
    void plannedOrderWalksLessThanRandomOrders() {
        var req = request(Set.of(), 480, false);
        var it = planner.plan(city(), req);
        List<Place> chosen = it.stops().stream().map(s -> s.place().place()).toList();
        double planned = planner.routeMetres(req.origin(), chosen);
        Random rnd = new Random(42);
        double randomTotal = 0;
        int trials = 200;
        for (int i = 0; i < trials; i++) {
            List<Place> shuffled = new ArrayList<>(chosen);
            Collections.shuffle(shuffled, rnd);
            randomTotal += planner.routeMetres(req.origin(), shuffled);
        }
        assertTrue(planned < randomTotal / trials,
                "planned " + planned + " vs random mean " + randomTotal / trials);
    }

    @Test
    void legDistancesAddUpToTheTotal() {
        var it = planner.plan(city(), request(Set.of(), 480, false));
        double sum = it.stops().stream().mapToDouble(ItineraryPlanner.Stop::legMetres).sum();
        assertEquals(it.totalWalkMetres(), sum, 1e-6);
        assertTrue(it.stops().stream().allMatch(s -> s.legMetres() > 0));
    }

    @Test
    void userOrderIsKeptAndProblemsAreFlagged() {
        var req = request(Set.of(), 60, false);
        var byId = new java.util.HashMap<String, Place>();
        city().forEach(p -> byId.put(p.id(), p));
        List<Place> order = List.of(byId.get("park"), byId.get("gallery_closed"), byId.get("museum"));
        var it = planner.timeRoute(order, req);
        assertEquals(List.of("park", "gallery_closed", "museum"),
                it.stops().stream().map(s -> s.place().place().id()).toList());
        var gallery = it.stops().get(1).place();
        assertTrue(gallery.reasons().contains("closed when you arrive"));
        var museum = it.stops().get(2).place();
        assertTrue(museum.reasons().get(0).equals("runs past your time budget"), museum.reasons().toString());
        for (int i = 1; i < it.stops().size(); i++) {
            assertEquals(it.stops().get(i - 1).leave().plusMinutes(it.stops().get(i).walkMinutes()),
                    it.stops().get(i).arrive());
        }
    }
}
