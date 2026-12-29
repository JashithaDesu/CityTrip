package se.jashitha.citytrip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import se.jashitha.citytrip.core.Category;
import se.jashitha.citytrip.core.GeoPoint;
import se.jashitha.citytrip.core.Place;
import se.jashitha.citytrip.persistence.PlaceRepository;

/** Runs the real app against PostgreSQL + PostGIS in Docker. Needs Docker; runs in "mvn verify". */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CityTripIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"));

    @Autowired
    PlaceRepository repository;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    MockMvc mvc;

    static final GeoPoint ORIGIN = new GeoPoint(56.1612, 15.5869);

    static Place place(String id, Category c, double dLat, String hours, double pop) {
        return new Place(id, id, ORIGIN.lat() + dLat, ORIGIN.lon(), c, Set.of("t1", "t2"), hours, pop);
    }

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM places");
        repository.upsertAll("testcity", List.of(
                place("node/1", Category.MUSEUM, 0.004, "Mo-Su 10:00-17:00", 0.9),
                place("node/2", Category.PARK, -0.003, "24/7", 0.4),
                place("node/3", Category.HISTORIC, 0.05, null, 0.8)));   // about 5.6 km away
    }

    @Test
    void upsertIsIdempotentAndKeepsTags() {
        repository.upsertAll("testcity", List.of(place("node/1", Category.MUSEUM, 0.004, null, 0.5)));
        assertThat(repository.count("testcity")).isEqualTo(3);
        Place museum = repository.findWithin(ORIGIN, 1).stream()
                .filter(p -> p.id().equals("node/1")).findFirst().orElseThrow();
        assertThat(museum.popularity()).isEqualTo(0.5);
        assertThat(museum.tags()).containsExactlyInAnyOrder("t1", "t2");
    }

    @Test
    void spatialQueryRespectsRadius() {
        assertThat(repository.findWithin(ORIGIN, 1)).extracting(Place::id)
                .containsExactlyInAnyOrder("node/1", "node/2");
        assertThat(repository.findWithin(ORIGIN, 10)).hasSize(3);
    }

    @Test
    void itineraryEndpointReturnsTimedStops() throws Exception {
        mvc.perform(get("/api/itinerary")
                        .param("lat", "56.1612").param("lon", "15.5869")
                        .param("hours", "4").param("start", "2027-06-16T10:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stops.length()").value(2))
                .andExpect(jsonPath("$.stops[0].order").value(1))
                .andExpect(jsonPath("$.stops[0].place.reasons").isArray());
    }

    @Test
    void unknownInterestIsABadRequest() throws Exception {
        mvc.perform(get("/api/places").param("lat", "56.16").param("lon", "15.58").param("interests", "shopping"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void customRouteKeepsTheVisitorsOrderAndReportsLegDistances() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/route")
                        .contentType("application/json")
                        .content("""
                                {"lat":56.1612,"lon":15.5869,"start":"2027-06-16T10:00:00","hours":4,
                                 "placeIds":["node/2","node/1","node/unknown"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stops.length()").value(2))
                .andExpect(jsonPath("$.stops[0].place.id").value("node/2"))
                .andExpect(jsonPath("$.stops[1].place.id").value("node/1"))
                .andExpect(jsonPath("$.stops[1].legMetres").isNumber());
    }

    @Test
    void searchFindsStoredPlacesByName() throws Exception {
        mvc.perform(get("/api/search").param("q", "NODE/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("node/1"));
    }

    @Test
    void companyLeavesOutUnsuitablePlaces() throws Exception {
        mvc.perform(get("/api/places").param("lat", "56.1612").param("lon", "15.5869")
                        .param("company", "date").param("at", "2027-06-16T10:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }
}
