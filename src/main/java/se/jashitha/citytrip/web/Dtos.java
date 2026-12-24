package se.jashitha.citytrip.web;

import java.time.LocalDateTime;
import java.util.List;
import se.jashitha.citytrip.core.ItineraryPlanner;
import se.jashitha.citytrip.core.ScoredPlace;

/** JSON shapes returned by the API. */
public final class Dtos {

    private Dtos() {
    }

    public record PlaceDto(String id, String name, double lat, double lon, String category,
                           double score, int distanceMetres, String openStatus, List<String> reasons) {
        static PlaceDto of(ScoredPlace s) {
            var p = s.place();
            return new PlaceDto(p.id(), p.name(), p.lat(), p.lon(), p.category().name().toLowerCase(),
                    Math.round(s.score() * 1000) / 1000.0, (int) Math.round(s.distanceMetres()),
                    s.openStatus().name().toLowerCase(), s.reasons());
        }
    }

    public record StopDto(int order, PlaceDto place, int walkMinutes, LocalDateTime arrive, LocalDateTime leave) {
    }

    public record ItineraryDto(List<StopDto> stops, int totalWalkMinutes, int totalWalkMetres,
                               LocalDateTime start, LocalDateTime end) {
        static ItineraryDto of(ItineraryPlanner.Itinerary it, LocalDateTime start) {
            List<StopDto> stops = new java.util.ArrayList<>();
            for (int i = 0; i < it.stops().size(); i++) {
                var s = it.stops().get(i);
                stops.add(new StopDto(i + 1, PlaceDto.of(s.place()), s.walkMinutes(), s.arrive(), s.leave()));
            }
            return new ItineraryDto(stops, it.totalWalkMinutes(), (int) Math.round(it.totalWalkMetres()), start, it.end());
        }
    }

    public record ErrorDto(String error) {
    }
}
