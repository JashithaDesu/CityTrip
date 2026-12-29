package se.jashitha.citytrip.persistence;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import se.jashitha.citytrip.core.Category;
import se.jashitha.citytrip.core.GeoPoint;
import se.jashitha.citytrip.core.Place;

/** Stores places in PostgreSQL/PostGIS and finds the ones near a point. */
@Repository
public class PlaceRepository {

    private final JdbcTemplate jdbc;

    public PlaceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Inserts or updates all places of a city; returns how many rows were written. */
    @Transactional
    public int upsertAll(String city, List<Place> places) {
        String sql = """
                INSERT INTO places (id, city, name, category, tags, opening_hours, popularity, lat, lon, geog)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography)
                ON CONFLICT (id) DO UPDATE SET
                  city = EXCLUDED.city, name = EXCLUDED.name, category = EXCLUDED.category,
                  tags = EXCLUDED.tags, opening_hours = EXCLUDED.opening_hours,
                  popularity = EXCLUDED.popularity, lat = EXCLUDED.lat, lon = EXCLUDED.lon,
                  geog = EXCLUDED.geog, imported_at = now()
                """;
        int[][] counts = jdbc.batchUpdate(sql, places, 500, (ps, p) -> {
            ps.setString(1, p.id());
            ps.setString(2, city);
            ps.setString(3, p.name());
            ps.setString(4, p.category().name());
            ps.setArray(5, ps.getConnection().createArrayOf("text", p.tags().toArray()));
            ps.setString(6, p.openingHours());
            ps.setDouble(7, p.popularity());
            ps.setDouble(8, p.lat());
            ps.setDouble(9, p.lon());
            ps.setDouble(10, p.lon());
            ps.setDouble(11, p.lat());
        });
        return Arrays.stream(counts).flatMapToInt(Arrays::stream).map(c -> c < 0 ? 1 : c).sum();
    }

    /** Places within radiusKm of a point, using the PostGIS spatial index. */
    public List<Place> findWithin(GeoPoint origin, double radiusKm) {
        return jdbc.query("""
                SELECT id, name, category, tags, opening_hours, popularity, lat, lon
                FROM places
                WHERE ST_DWithin(geog, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?)
                """, this::map, origin.lon(), origin.lat(), radiusKm * 1000);
    }

    /** Places with the given ids, in the same order as the ids; unknown ids are skipped. */
    public List<Place> findByIds(List<String> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        String marks = String.join(",", Collections.nCopies(ids.size(), "?"));
        Map<String, Place> byId = new HashMap<>();
        jdbc.query("SELECT id, name, category, tags, opening_hours, popularity, lat, lon FROM places WHERE id IN ("
                + marks + ")", this::map, ids.toArray()).forEach(p -> byId.put(p.id(), p));
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Case-insensitive name search, most popular first. */
    public List<Place> searchByName(String query, int limit) {
        String escaped = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return jdbc.query("""
                SELECT id, name, category, tags, opening_hours, popularity, lat, lon
                FROM places WHERE name ILIKE ? ORDER BY popularity DESC, name LIMIT ?
                """, this::map, "%" + escaped + "%", limit);
    }

    public int count(String city) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM places WHERE city = ?", Integer.class, city);
        return n == null ? 0 : n;
    }

    private Place map(ResultSet rs, int row) throws SQLException {
        Array arr = rs.getArray("tags");
        String[] tags = arr == null ? new String[0] : (String[]) arr.getArray();
        return new Place(rs.getString("id"), rs.getString("name"), rs.getDouble("lat"), rs.getDouble("lon"),
                Category.valueOf(rs.getString("category")), new HashSet<>(Arrays.asList(tags)),
                rs.getString("opening_hours"), rs.getDouble("popularity"));
    }
}
