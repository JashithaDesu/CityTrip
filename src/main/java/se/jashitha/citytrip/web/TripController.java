package se.jashitha.citytrip.web;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import se.jashitha.citytrip.core.GeoPoint;
import se.jashitha.citytrip.core.Interest;
import se.jashitha.citytrip.core.ItineraryPlanner;
import se.jashitha.citytrip.core.Place;
import se.jashitha.citytrip.core.Recommender;
import se.jashitha.citytrip.core.TripRequest;
import se.jashitha.citytrip.importer.BoundingBox;
import se.jashitha.citytrip.importer.ImportService;
import se.jashitha.citytrip.persistence.PlaceRepository;
import se.jashitha.citytrip.web.Dtos.ErrorDto;
import se.jashitha.citytrip.web.Dtos.ItineraryDto;
import se.jashitha.citytrip.web.Dtos.PlaceDto;

@RestController
@RequestMapping("/api")
public class TripController {

    private static final ZoneId ZONE = ZoneId.of("Europe/Stockholm");

    private final PlaceRepository repository;
    private final ImportService importer;
    private final Recommender recommender = new Recommender();
    private final ItineraryPlanner planner = new ItineraryPlanner(recommender);

    public TripController(PlaceRepository repository, ImportService importer) {
        this.repository = repository;
        this.importer = importer;
    }

    /** Known cities, their map boxes and how many places are stored for each. */
    @GetMapping("/cities")
    public Map<String, Object> cities() {
        Map<String, Object> out = new TreeMap<>();
        BoundingBox.PRESETS.forEach((name, b) -> out.put(name, Map.of(
                "center", List.of((b.south() + b.north()) / 2, (b.west() + b.east()) / 2),
                "places", repository.count(name))));
        return out;
    }

    /** Downloads a preset city from OpenStreetMap. Takes 10 to 60 seconds. */
    @PostMapping("/import/{city}")
    public ImportService.Report importCity(@PathVariable String city) throws IOException, InterruptedException {
        return importer.importCity(city);
    }

    @GetMapping("/places")
    public List<PlaceDto> places(@RequestParam double lat, @RequestParam double lon,
                                 @RequestParam(defaultValue = "") String interests,
                                 @RequestParam(defaultValue = "3") double radiusKm,
                                 @RequestParam(defaultValue = "false") boolean rainy,
                                 @RequestParam(required = false)
                                 @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime at,
                                 @RequestParam(defaultValue = "10") int limit) {
        TripRequest req = request(lat, lon, interests, radiusKm, rainy, at, 240);
        List<Place> nearby = repository.findWithin(req.origin(), radiusKm);
        return recommender.recommend(nearby, req, Math.min(limit, 50)).stream()
                .map(s -> PlaceDto.of(s, req.start())).toList();
    }

    @GetMapping("/itinerary")
    public ItineraryDto itinerary(@RequestParam double lat, @RequestParam double lon,
                                  @RequestParam(defaultValue = "") String interests,
                                  @RequestParam(defaultValue = "4") double hours,
                                  @RequestParam(defaultValue = "3") double radiusKm,
                                  @RequestParam(defaultValue = "false") boolean rainy,
                                  @RequestParam(required = false)
                                  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start) {
        if (hours <= 0 || hours > 14) {
            throw new IllegalArgumentException("hours must be between 0 and 14");
        }
        TripRequest req = request(lat, lon, interests, radiusKm, rainy, start, (int) Math.round(hours * 60));
        List<Place> nearby = repository.findWithin(req.origin(), radiusKm);
        return ItineraryDto.of(planner.plan(nearby, req), req.start());
    }

    private static TripRequest request(double lat, double lon, String interests, double radiusKm,
                                       boolean rainy, LocalDateTime when, int minutes) {
        if (radiusKm <= 0 || radiusKm > 20) {
            throw new IllegalArgumentException("radiusKm must be between 0 and 20");
        }
        LocalDateTime start = when != null ? when : LocalDateTime.now(ZONE).withSecond(0).withNano(0);
        return new TripRequest(new GeoPoint(lat, lon), Interest.parseList(interests), start, minutes, radiusKm, rainy);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorDto> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new ErrorDto(e.getMessage()));
    }

    @ExceptionHandler(IOException.class)
    public ResponseEntity<ErrorDto> upstream(IOException e) {
        return ResponseEntity.status(502).body(new ErrorDto("OpenStreetMap download failed: " + e.getMessage()));
    }
}
