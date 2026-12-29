package se.jashitha.citytrip.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TravelModeTest {

    @Test
    void walkingTimeMatchesSpeedAndDetour() {
        // 1000 m straight * 1.3 = 1300 m at 75 m/min = 17.3 -> 18 min
        assertEquals(18, TravelMode.WALK.minutes(1000));
        assertEquals(0, TravelMode.WALK.minutes(0));
    }

    @Test
    void carIsSlowerForShortHopsBecauseOfParkingButFasterFarAway() {
        assertTrue(TravelMode.CAR.minutes(200) > TravelMode.WALK.minutes(200));
        assertTrue(TravelMode.CAR.minutes(5000) < TravelMode.WALK.minutes(5000));
    }

    @Test
    void cyclingBeatsWalkingBeyondAFewHundredMetres() {
        assertTrue(TravelMode.BIKE.minutes(2000) < TravelMode.WALK.minutes(2000));
    }

    @Test
    void publicTransportIsNeverSlowerThanWalking() {
        for (int m = 0; m <= 10_000; m += 250) {
            assertTrue(TravelMode.TRANSIT.minutes(m) <= TravelMode.WALK.minutes(m), "at " + m + " m");
        }
        assertTrue(TravelMode.TRANSIT.minutes(6000) < TravelMode.WALK.minutes(6000));
    }

    @Test
    void parsesCommonNames() {
        assertEquals(TravelMode.BIKE, TravelMode.parse("cycle"));
        assertEquals(TravelMode.TRANSIT, TravelMode.parse("bus"));
        assertEquals(TravelMode.WALK, TravelMode.parse(""));
        assertThrows(IllegalArgumentException.class, () -> TravelMode.parse("helicopter"));
    }
}
