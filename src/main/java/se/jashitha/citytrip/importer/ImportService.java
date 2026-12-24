package se.jashitha.citytrip.importer;

import java.io.IOException;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.jashitha.citytrip.persistence.PlaceRepository;

/** Downloads a city's places from OpenStreetMap and stores them. */
@Service
public class ImportService {

    /** What an import did, returned to the caller and logged. */
    public record Report(String city, int downloaded, int stored, int unnamed, int notVisitable, int noLocation) {
    }

    private static final Logger log = LoggerFactory.getLogger(ImportService.class);

    private final OverpassClient client;
    private final OverpassParser parser = new OverpassParser();
    private final PlaceRepository repository;

    public ImportService(OverpassClient client, PlaceRepository repository) {
        this.client = client;
        this.repository = repository;
    }

    public Report importCity(String city) throws IOException, InterruptedException {
        String key = city.toLowerCase(Locale.ROOT);
        BoundingBox box = BoundingBox.PRESETS.get(key);
        if (box == null) {
            throw new IllegalArgumentException("unknown city '" + city + "', known: " + BoundingBox.PRESETS.keySet());
        }
        return importBox(key, box);
    }

    public Report importBox(String city, BoundingBox box) throws IOException, InterruptedException {
        OverpassParser.Result parsed = parser.parse(client.fetch(box));
        int stored = repository.upsertAll(city, parsed.places());
        Report r = new Report(city, parsed.total(), stored, parsed.unnamed(), parsed.notVisitable(), parsed.noLocation());
        log.info("import {}", r);
        return r;
    }
}
