package se.jashitha.citytrip.importer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import se.jashitha.citytrip.core.Category;
import se.jashitha.citytrip.core.Place;

/** Parses an Overpass API JSON response ("out center tags") into places. */
public final class OverpassParser {

    /** How many elements were kept and why the others were dropped. */
    public record Result(List<Place> places, int total, int unnamed, int notVisitable, int noLocation) {
    }

    private final ObjectMapper mapper = new ObjectMapper();

    public Result parse(String json) throws IOException {
        JsonNode root = mapper.readTree(json);
        List<Place> places = new ArrayList<>();
        int total = 0;
        int unnamed = 0;
        int notVisitable = 0;
        int noLocation = 0;
        for (JsonNode el : root.path("elements")) {
            total++;
            Map<String, String> tags = new HashMap<>();
            el.path("tags").fields().forEachRemaining(e -> tags.put(e.getKey(), e.getValue().asText()));
            String name = tags.get("name");
            if (name == null || name.isBlank()) {
                unnamed++;
                continue;
            }
            Optional<Category> category = OsmTagMapper.category(tags);
            if (category.isEmpty()) {
                notVisitable++;
                continue;
            }
            JsonNode point = el.has("lat") ? el : el.path("center");
            if (!point.has("lat") || !point.has("lon")) {
                noLocation++;
                continue;
            }
            String id = el.path("type").asText() + "/" + el.path("id").asText();
            places.add(new Place(id, name, point.get("lat").asDouble(), point.get("lon").asDouble(),
                    category.get(), OsmTagMapper.descriptiveTags(tags), tags.get("opening_hours"),
                    OsmTagMapper.popularity(tags)));
        }
        return new Result(List.copyOf(places), total, unnamed, notVisitable, noLocation);
    }
}
