# CityTrip

A web app that recommends places to visit in a city and plans a walking route that fits your time.
Pick your interests (history, art, nature, views, food, family, sightseeing), how many hours you have and
where you start. CityTrip suggests open places that match and orders them into a route on a map.
Each suggestion comes with its reasons, for example "matches history, 0.8 km away, open at this time".

**Status:** in progress. The recommender, route planner, OpenStreetMap import, API and map page are built
and the core logic is covered by unit tests. The evaluation on real personas is not yet done (see below).

## How it works

```
Browser (Leaflet map, plain JS)
   │  REST/JSON
Spring Boot API  ── /api/places, /api/itinerary, /api/route, /api/search, /api/import/{city}, /api/cities
   │  core (plain Java, no framework):  Recommender · ItineraryPlanner · OpeningHours
   │
PostgreSQL + PostGIS  (places, spatial index, ST_DWithin radius queries)
   ▲
OpenStreetMap Overpass API  (import of museums, sights, parks, viewpoints, cafes ...)
```

- **Data:** places come from OpenStreetMap through the Overpass API. OSM has no ratings, so *popularity*
  is a proxy: a Wikidata or Wikipedia link and names translated into many languages. It is a rough estimate.
- **Recommender** (content-based): score = 0.6 × interest match + 0.3 × popularity − 0.2 × distance
  share of the radius, ±0.2 for indoor/outdoor on rainy days, −0.05 when opening hours are unknown.
  Places that don't match any chosen interest, are outside the radius, or are closed are left out.
- **Opening hours:** a parser for the common subset of the OSM `opening_hours` format
  (`Mo-Fr 10:00-17:00; Sa 11:00-16:00`, `24/7`, `Su off`). Unsupported formats count as *unknown*,
  never as open or closed by guesswork. A visit must fit inside one opening interval.
- **Route planner:** greedy. From the current position, pick the open place with the best score per unit
  of walking (a place 15 minutes away counts half as much as one next door), that fits in the remaining time.
  Walking speed 4.5 km/h with a 1.3 detour factor on straight-line distance. At most one food stop.
  This is a heuristic for an orienteering-type problem, not an optimal solution.

## Run it

You need Java 21, Maven 3.9 and Docker.

```bash
docker compose up -d db                 # PostgreSQL + PostGIS on localhost:5432
mvn spring-boot:run                     # app on http://localhost:8080
```

Open http://localhost:8080, choose a city, click **Download places for this city** (Karlskrona,
Stockholm, Linköping or Gothenburg; it takes up to a minute), click the map to set your start, and
press **Plan my day**.

Using the page:
- **Start from:** search a place, street or hotel (stored places first, then addresses from OpenStreetMap
  Nominatim), use your location, or click the map.
- **Travel by:** walk, cycle, public transport or car. The plan is timed with your choice, and every leg and the
  whole route also show the estimated time for all four modes, so you can compare. Estimates use straight-line
  distance × a detour factor, typical city speeds (walk 4.5, cycle 15, public transport 18, car 30 km/h) and a fixed
  overhead (bike 2 min, car parking 5 min, walking to a stop and waiting 8 min; public transport never counts as
  slower than walking). They are not live timetables or traffic.
- **Going with:** solo, date, friends or family. Suitable places get a bonus (e.g. viewpoints and cafes for a
  date) and unsuitable ones are left out (no bars for families, no zoo for a date).
- **Interests:** history, art, nature, views, food, family fun, sightseeing, hiking, adventure, activities,
  nightlife. Each has a colour, and places on the map use the colour of the interest they match.
- **Your day:** a timeline of visits and walking, and each stop with the distance and walking time from the
  previous one. Stops can be moved up or down or removed; times and distances are recalculated on the server.
  Stops that are closed on arrival or run past your hours stay in and are flagged.
- **More places:** every match, sortable by best match, nearest, or *closing soonest*, with **+ Add** to put a
  place on your route.

Hiking, adventure, activities and nightlife need places the first version did not import (nature reserves,
peaks, escape rooms, bowling, water parks, bars). Click **Download** again for a city to get them.

Or everything in Docker: `docker compose up --build`.

API examples:

```bash
curl -X POST localhost:8080/api/import/karlskrona
curl "localhost:8080/api/places?lat=56.1612&lon=15.5869&interests=history,views&radiusKm=3"
curl "localhost:8080/api/itinerary?lat=56.1612&lon=15.5869&interests=history,nature&hours=4&start=2027-06-16T10:00:00"
```

## Tests

```bash
mvn test                                              # unit tests (no Docker needed)
mvn verify                                            # + integration tests against PostGIS in Docker (Testcontainers)
mvn test-compile org.pitest:pitest-maven:mutationCoverage   # mutation testing of the core
```

Reports: `target/site/jacoco/index.html` (coverage), `target/pit-reports/index.html` (mutation score).

| Test class | What it checks |
|---|---|
| `OpeningHoursTest` | weekday ranges, split days and lunch gaps, overrides and `off`, wrap-around day ranges, unsupported formats are unknown |
| `RecommenderTest` | interest filtering, radius, closed vs unknown hours, rain favours indoor, distance lowers the score, popularity baseline, precision@k |
| `ItineraryPlannerTest` | route fits the budget, stop times chain correctly, one food stop at most, nothing closed on arrival, planned order walks less than random orders |
| `OverpassParserTest` | OSM JSON parsing, unnamed/unvisitable/unlocated elements dropped, way centres, category priority, popularity cap, bounding box checks |
| `CityTripIT` | Flyway + PostGIS schema, idempotent upsert, spatial radius query, `/api/itinerary` JSON, 400 on bad input |

## Evaluation (to do)

The question: does the recommender pick places a person would actually want, better than simply
showing the most popular ones? And does the planned order save walking?

1. Import a city, then copy `eval/personas.example.json` to `eval/personas.json`.
2. For each persona, look at the places near the start and write down the ids you judge relevant
   (before looking at what the recommender returns, to avoid bias).
3. Run:
   ```bash
   mvn spring-boot:run -Dspring-boot.run.arguments="--citytrip.eval.personas=eval/personas.json --spring.main.web-application-type=none"
   ```
   It prints precision@5 for the recommender and the popularity baseline, and the planned route's
   walking distance against the mean of 200 random orders of the same stops.

Known limits: relevance judgements by one person are subjective; walking time uses straight-line
distance times a detour factor rather than real street routing; popularity is a proxy.

## Next steps

- Real travel times from a routing API (OSRM/OpenRouteService for walk, bike and car; Trafiklab ResRobot for Swedish public transport)
- Learn from likes and skips once there are users
- Better route search (insertion heuristics or a small integer program) compared with the greedy planner
