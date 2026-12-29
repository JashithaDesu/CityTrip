package se.jashitha.citytrip.importer;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Downloads visitable places in a bounding box from the public Overpass API. */
@Component
public class OverpassClient {

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    private final String endpoint;

    public OverpassClient(@Value("${citytrip.overpass.url:https://overpass-api.de/api/interpreter}") String endpoint) {
        this.endpoint = endpoint;
    }

    /** Overpass QL for named places to visit inside south,west,north,east. */
    public static String query(BoundingBox b) {
        String bbox = String.format(Locale.ROOT, "%.5f,%.5f,%.5f,%.5f", b.south(), b.west(), b.north(), b.east());
        return """
                [out:json][timeout:90];
                (
                  nwr["tourism"~"^(museum|gallery|viewpoint|artwork|zoo|aquarium|attraction|theme_park)$"]["name"](%1$s);
                  nwr["historic"]["name"](%1$s);
                  nwr["leisure"~"^(park|garden|nature_reserve|water_park|bowling_alley|escape_game|miniature_golf|sports_centre|amusement_arcade|trampoline_park|ice_rink)$"]["name"](%1$s);
                  nwr["amenity"~"^(cafe|restaurant|bar|pub)$"]["name"](%1$s);
                  nwr["natural"~"^(beach|peak)$"]["name"](%1$s);
                );
                out center tags;
                """.formatted(bbox);
    }

    public String fetch(BoundingBox box) throws IOException, InterruptedException {
        String body = "data=" + URLEncoder.encode(query(box), StandardCharsets.UTF_8);
        HttpRequest req = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(120))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("User-Agent", "citytrip-student-project (github.com/JashithaDesu)")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            throw new IOException("Overpass returned HTTP " + resp.statusCode());
        }
        return resp.body();
    }
}
