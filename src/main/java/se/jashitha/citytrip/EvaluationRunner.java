package se.jashitha.citytrip;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;
import se.jashitha.citytrip.core.Evaluation;
import se.jashitha.citytrip.core.GeoPoint;
import se.jashitha.citytrip.core.Interest;
import se.jashitha.citytrip.core.ItineraryPlanner;
import se.jashitha.citytrip.core.Place;
import se.jashitha.citytrip.core.Recommender;
import se.jashitha.citytrip.core.TripRequest;
import se.jashitha.citytrip.persistence.PlaceRepository;

/**
 * Offline evaluation, run with {@code --citytrip.eval.personas=eval/personas.json}.
 *
 * <p>For each persona it compares precision@k of the recommender with a most-popular baseline
 * against the places a person marked as relevant, and compares the planned route's walking
 * distance with the same stops in random order. Prints a Markdown table and exits.
 */
@Component
@ConditionalOnProperty("citytrip.eval.personas")
public class EvaluationRunner implements ApplicationRunner {

    /** One test visitor, with the place ids a person judged relevant for them. */
    public record Persona(String name, double lat, double lon, String interests, double hours,
                          double radiusKm, boolean rainy, String start, Set<String> relevant) {
    }

    private static final int K = 5;

    private final PlaceRepository repository;
    private final ConfigurableApplicationContext context;

    public EvaluationRunner(PlaceRepository repository, ConfigurableApplicationContext context) {
        this.repository = repository;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        String file = context.getEnvironment().getProperty("citytrip.eval.personas");
        List<Persona> personas = new ObjectMapper().readValue(Files.readString(Path.of(file)), new TypeReference<>() { });
        Recommender recommender = new Recommender();
        ItineraryPlanner planner = new ItineraryPlanner(recommender);
        Random rnd = new Random(42);

        StringBuilder out = new StringBuilder();
        out.append(String.format("| persona | precision@%d recommender | precision@%d popularity | route m | random order m (mean of 200) |%n", K, K));
        out.append("|---|---|---|---|---|\n");
        double sumRec = 0;
        double sumBase = 0;
        for (Persona p : personas) {
            TripRequest req = new TripRequest(new GeoPoint(p.lat(), p.lon()), Interest.parseList(p.interests()),
                    LocalDateTime.parse(p.start()), (int) Math.round(p.hours() * 60), p.radiusKm(), p.rainy());
            List<Place> nearby = repository.findWithin(req.origin(), p.radiusKm());
            List<String> rec = recommender.recommend(nearby, req, K).stream().map(s -> s.place().id()).toList();
            List<String> base = Recommender.popularityBaseline(nearby, req, K).stream().map(Place::id).toList();
            double pr = Evaluation.precisionAtK(rec, p.relevant(), K);
            double pb = Evaluation.precisionAtK(base, p.relevant(), K);
            sumRec += pr;
            sumBase += pb;

            List<Place> stops = planner.plan(nearby, req).stops().stream().map(s -> s.place().place()).toList();
            double planned = planner.routeMetres(req.origin(), stops);
            double randomMean = 0;
            for (int i = 0; i < 200; i++) {
                List<Place> shuffled = new ArrayList<>(stops);
                Collections.shuffle(shuffled, rnd);
                randomMean += planner.routeMetres(req.origin(), shuffled) / 200;
            }
            out.append(String.format(Locale.ROOT, "| %s | %.2f | %.2f | %.0f | %.0f |%n", p.name(), pr, pb, planned, randomMean));
        }
        out.append(String.format(Locale.ROOT, "| **mean** | **%.2f** | **%.2f** | | |%n",
                sumRec / personas.size(), sumBase / personas.size()));
        System.out.println(out);
        context.close();
    }
}
