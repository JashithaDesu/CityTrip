CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE places (
    id            TEXT PRIMARY KEY,           -- OSM id, e.g. 'node/123'
    city          TEXT NOT NULL,
    name          TEXT NOT NULL,
    category      TEXT NOT NULL,
    tags          TEXT[] NOT NULL DEFAULT '{}',
    opening_hours TEXT,
    popularity    DOUBLE PRECISION NOT NULL CHECK (popularity BETWEEN 0 AND 1),
    lat           DOUBLE PRECISION NOT NULL,
    lon           DOUBLE PRECISION NOT NULL,
    geog          GEOGRAPHY(POINT, 4326) NOT NULL,
    imported_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX places_geog_idx ON places USING GIST (geog);
CREATE INDEX places_city_idx ON places (city);
