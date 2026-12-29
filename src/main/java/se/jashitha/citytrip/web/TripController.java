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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import se.jashitha.citytrip.core.Company;
import se.jashitha.citytrip.core.GeoPoint;
import se.jashitha.citytrip.core.Interest;
import se.jashitha.citytrip.core.ItineraryPlanner;
import se.jashitha.citytrip.core.Place;
import se.jashitha.citytrip.core.Recommender;
import se.jashitha.citytrip.core.TravelMode;
import se.jashitha.citytrip.core.TripRequest;
import se.jashitha.citytrip.importer.BoundingBox;
import se.jashitha.citytrip.importer.ImportService;
import se.jashitha.citytrip.persistence.PlaceRepository;
import se.jashitha.citytrip.web.Dtos.ErrorDto;
import se.jashitha.citytrip.web.Dtos.ItineraryDto;
import se.jashitha.citytrip.web.Dtos.PlaceDto;
import se.jashitha.citytrip.web.Dtos.RouteRequest;
import se.jashitha.citytrip.web.Dtos.SearchHit;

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
                                 @RequestParam(defaultValue = "10") int limit,
                                 @RequestParam(defaultValue = "") String company) {
        TripRequest req = request(lat, lon, interests, radiusKm, rainy, at, 240, company);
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
                                  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
                                  @RequestParam(defaultValue = "") String company,
                                  @RequestParam(defaultValue = "walk") String mode) {
        TripRequest req = withMode(request(lat, lon, interests, radiusKm, rainy, start, minutes(hours), company), mode);
        List<Place> nearby = repository.findWithin(req.origin(), radiusKm);
        return ItineraryDto.of(planner.plan(nearby, req), req.start());
    }

    /**
     * Times the visitor's own route: their stops, in their order. Used when they add, remove or
     * reorder stops. Stops that are closed on arrival or run past the budget are kept and flagged.
     */
    @PostMapping("/route")
    public ItineraryDto route(@RequestBody RouteRequest body) {
        if (body.placeIds() == null || body.placeIds().size() > 30) {
            throw new IllegalArgumentException("placeIds must be a list of at most 30 ids");
        }
        LocalDateTime start = body.start() == null || body.start().isBlank() ? null : LocalDateTime.parse(body.start());
        TripRequest req = request(body.lat(), body.lon(), body.interests(),
                body.radiusKm() == null ? 3 : body.radiusKm(), body.rainy(), start,
                minutes(body.hours() == null ? 4 : body.hours()), body.company());
        req = withMode(req, body.mode());
        List<Place> order = repository.findByIds(body.placeIds());
        return ItineraryDto.of(planner.timeRoute(order, req), req.start());
    }

    /** Finds stored places by name, for the search box. */
    @GetMapping("/search")
    public List<SearchHit> search(@RequestParam String q) {
        if (q.isBlank() || q.length() > 100) {
            throw new IllegalArgumentException("q must be 1 to 100 characters");
        }
        return repository.searchByName(q.trim(), 8).stream()
                .map(p -> new SearchHit(p.id(), p.name(), p.category().name().toLowerCase(), p.lat(), p.lon()))
                .toList();
    }

    private static TripRequest withMode(TripRequest r, String mode) {
        return new TripRequest(r.origin(), r.interests(), r.start(), r.budgetMinutes(), r.maxRadiusKm(), r.rainy(),
                r.company(), TravelMode.parse(mode));
    }

    private static int minutes(double hours) {
        if (hours <= 0 || hours > 14) {
            throw new IllegalArgumentException("hours must be between 0 and 14");
        }
        return (int) Math.round(hours * 60);
    }

    private static TripRequest request(double lat, double lon, String interests, double radiusKm,
                                       boolean rainy, LocalDateTime when, int minutes, String company) {
        if (radiusKm <= 0 || radiusKm > 20) {
            throw new IllegalArgumentException("radiusKm must be between 0 and 20");
        }
        LocalDateTime start = when != null ? when : LocalDateTime.now(ZONE).withSecond(0).withNano(0);
        return new TripRequest(new GeoPoint(lat, lon), Interest.parseList(interests), start, minutes, radiusKm,
                rainy, Company.parse(company));
    }

    @ExceptionHandler(java.time.format.DateTimeParseException.class)
    public ResponseEntity<ErrorDto> badDate(java.time.format.DateTimeParseException e) {
        return ResponseEntity.badRequest().body(new ErrorDto("start must look like 2027-06-16T10:00:00"));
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
