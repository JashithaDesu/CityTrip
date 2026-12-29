package se.jashitha.citytrip.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import se.jashitha.citytrip.core.OpeningHours.Status;

class OpeningHoursTest {

    private static Status at(String raw, DayOfWeek day, String time, int minutes) {
        return OpeningHours.statusOf(raw, day, LocalTime.parse(time), minutes);
    }

    @Test
    void alwaysOpen() {
        assertEquals(Status.OPEN, at("24/7", DayOfWeek.SUNDAY, "03:00", 60));
    }

    @Test
    void weekdayRange() {
        String h = "Mo-Fr 10:00-17:00";
        assertEquals(Status.OPEN, at(h, DayOfWeek.WEDNESDAY, "10:00", 90));
        assertEquals(Status.CLOSED, at(h, DayOfWeek.WEDNESDAY, "09:30", 60));
        assertEquals(Status.CLOSED, at(h, DayOfWeek.SATURDAY, "12:00", 60),
                "days the rules never mention are closed, as in OSM");
    }

    @Test
    void visitMustFitBeforeClosing() {
        assertEquals(Status.CLOSED, at("Mo-Su 10:00-17:00", DayOfWeek.MONDAY, "16:00", 90));
        assertEquals(Status.OPEN, at("Mo-Su 10:00-17:00", DayOfWeek.MONDAY, "15:30", 90));
    }

    @Test
    void laterRuleOverridesAndOffCloses() {
        String h = "Mo-Su 10:00-18:00; Su off";
        assertEquals(Status.OPEN, at(h, DayOfWeek.SATURDAY, "11:00", 60));
        assertEquals(Status.CLOSED, at(h, DayOfWeek.SUNDAY, "11:00", 60));
    }

    @Test
    void splitDaysAndSplitTimes() {
        String h = "Mo,We 09:00-12:00,13:00-17:00; Sa 11:00-15:00";
        assertEquals(Status.OPEN, at(h, DayOfWeek.MONDAY, "13:30", 60));
        assertEquals(Status.CLOSED, at(h, DayOfWeek.MONDAY, "11:30", 60), "lunch gap");
        assertEquals(Status.OPEN, at(h, DayOfWeek.SATURDAY, "11:00", 60));
    }

    @Test
    void wrappingDayRange() {
        String h = "Fr-Mo 12:00-16:00";
        assertEquals(Status.OPEN, at(h, DayOfWeek.SUNDAY, "12:00", 60));
        assertEquals(Status.CLOSED, at(h, DayOfWeek.WEDNESDAY, "12:00", 60));
    }

    @Test
    void ruleWithoutDaysAppliesEveryDay() {
        assertEquals(Status.OPEN, at("08:00-20:00", DayOfWeek.THURSDAY, "09:00", 30));
    }

    @Test
    void closingTimeOfTheCurrentInterval() {
        String h = "Mo-Fr 09:00-12:00,13:00-17:00";
        assertEquals(java.util.Optional.of("12:00"),
                OpeningHours.closesAt(h, DayOfWeek.MONDAY, LocalTime.parse("10:30")));
        assertEquals(java.util.Optional.of("17:00"),
                OpeningHours.closesAt(h, DayOfWeek.MONDAY, LocalTime.parse("13:00")));
        assertTrue(OpeningHours.closesAt(h, DayOfWeek.MONDAY, LocalTime.parse("12:30")).isEmpty(), "lunch gap");
        assertTrue(OpeningHours.closesAt(h, DayOfWeek.SUNDAY, LocalTime.parse("10:00")).isEmpty());
        assertEquals(java.util.Optional.of("24:00"),
                OpeningHours.closesAt("24/7", DayOfWeek.SUNDAY, LocalTime.parse("23:00")));
        assertTrue(OpeningHours.closesAt("sunrise-sunset", DayOfWeek.MONDAY, LocalTime.NOON).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "Mo-Fr 22:00-02:00", "PH off", "Jan-Mar Mo 10:00-12:00",
            "sunrise-sunset", "Mo-Fr 10-17", "by appointment"})
    void unsupportedOrMissingIsUnknown(String raw) {
        assertTrue(OpeningHours.parse(raw).isEmpty(), raw);
        assertEquals(Status.UNKNOWN, at(raw, DayOfWeek.MONDAY, "10:00", 30));
    }
}
