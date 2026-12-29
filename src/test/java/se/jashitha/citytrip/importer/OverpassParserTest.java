package se.jashitha.citytrip.importer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import se.jashitha.citytrip.core.Category;
import se.jashitha.citytrip.core.Place;

class OverpassParserTest {

    private static String sample() throws Exception {
        try (var in = OverpassParserTest.class.getResourceAsStream("/overpass-sample.json")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void keepsNamedVisitablePlacesWithLocation() throws Exception {
        var r = new OverpassParser().parse(sample());
        assertEquals(7, r.total());
        assertEquals(1, r.unnamed());
        assertEquals(1, r.notVisitable());
        assertEquals(1, r.noLocation());
        assertEquals(List.of("node/1", "way/2", "node/3", "node/7"), r.places().stream().map(Place::id).toList());
    }

    @Test
    void mapsFieldsAndUsesWayCenter() throws Exception {
        var places = new OverpassParser().parse(sample()).places();
        Place museum = places.get(0);
        assertEquals(Category.MUSEUM, museum.category());
        assertEquals("Mo-Su 10:00-17:00", museum.openingHours());
        assertTrue(museum.tags().contains("wheelchair"));
        Place park = places.get(1);
        assertEquals(56.1650, park.lat(), 1e-9);
        assertEquals(Category.PARK, park.category());
    }

    @Test
    void tourismWinsOverHistoric() throws Exception {
        assertEquals(Category.ARTWORK, new OverpassParser().parse(sample()).places().get(3).category());
    }

    @Test
    void popularityRewardsWikiLinksAndTranslations() {
        double famous = OsmTagMapper.popularity(Map.of("wikidata", "Q1", "wikipedia", "x", "name:en", "a", "name:de", "b"));
        double plain = OsmTagMapper.popularity(Map.of("name", "x"));
        assertEquals(0.74, famous, 1e-9);
        assertEquals(0.1, plain, 1e-9);
        Map<String, String> veryFamous = new java.util.HashMap<>(Map.of("wikidata", "Q", "wikipedia", "w",
                "tourism", "attraction"));
        for (char c = 'a'; c <= 'z'; c++) {
            veryFamous.put("name:" + c, "x");
        }
        assertEquals(1.0, OsmTagMapper.popularity(veryFamous), 1e-9, "popularity is capped at 1");
    }

    @Test
    void shopsAreNotVisitable() {
        assertEquals(Optional.empty(), OsmTagMapper.category(Map.of("shop", "bakery")));
    }

    @Test
    void boundingBoxRejectsInvertedOrHugeAreas() {
        assertThrows(IllegalArgumentException.class, () -> new BoundingBox(57, 15, 56, 16));
        assertThrows(IllegalArgumentException.class, () -> new BoundingBox(50, 10, 60, 20));
    }

    @Test
    void queryContainsBoundingBoxInSouthWestNorthEastOrder() {
        String q = OverpassClient.query(new BoundingBox(56.1, 15.5, 56.2, 15.6));
        assertTrue(q.contains("(56.10000,15.50000,56.20000,15.60000)"), q);
        assertTrue(q.contains("out center tags;"));
    }

    @Test
    void mapsActivityHikingAndNightlifeTags() {
        assertEquals(Optional.of(Category.NATURE_RESERVE), OsmTagMapper.category(Map.of("leisure", "nature_reserve")));
        assertEquals(Optional.of(Category.PEAK), OsmTagMapper.category(Map.of("natural", "peak")));
        assertEquals(Optional.of(Category.ACTIVITY), OsmTagMapper.category(Map.of("leisure", "escape_game")));
        assertEquals(Optional.of(Category.THEME_PARK), OsmTagMapper.category(Map.of("leisure", "water_park")));
        assertEquals(Optional.of(Category.BAR), OsmTagMapper.category(Map.of("amenity", "pub")));
        assertEquals(Optional.of(Category.MUSEUM), OsmTagMapper.category(Map.of("tourism", "museum", "historic", "fort")),
                "tourism tag wins over historic");
    }
}
