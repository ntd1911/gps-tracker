import json
import logging
import sqlite3
import time
import urllib.request
import xml.etree.ElementTree as ET
from contextlib import closing
from pathlib import Path

from config import settings
from model import FEATURE_NAMES
from pipeline import (
    clean_and_parse_points, extract_trip_features, haversine_distance_meters,
    parse_single_point, segment_trips,
)

logger = logging.getLogger(__name__)
DATA_DIR = Path(__file__).resolve().parents[1] / "data"


def fetch_feeds():
    url = f"https://api.thingspeak.com/channels/{settings.DEFAULT_CHANNEL_ID}/feeds.json?results=8000"
    with urllib.request.urlopen(url, timeout=10) as response:
        return json.load(response)["feeds"]


def gpx_segments(path):
    for segment in ET.parse(path).iterfind(".//{*}trkseg"):
        nodes = segment.findall("{*}trkpt")
        timed = any(node.find("{*}time") is not None for node in nodes)
        points = []
        for node in nodes:
            lat, lon = float(node.attrib["lat"]), float(node.attrib["lon"])
            if timed:
                point = parse_single_point(dict(latitude=lat, longitude=lon,
                                                timestamp=node.findtext("{*}time")))
                if point is None:
                    continue
                stamp = point["timestamp"]
            else:
                stamp = 946684800.0
            speed = 0.0
            if points:
                prev = points[-1]
                distance = haversine_distance_meters(prev["latitude"], prev["longitude"], lat, lon)
                if not timed:
                    # Untimed route templates use the project's reference walking speed.
                    stamp = prev["timestamp"] + distance * 3.6 / 4.2
                elapsed = stamp - prev["timestamp"]
                if elapsed <= 0:
                    continue
                speed = distance * 3.6 / elapsed
            points.append(dict(latitude=lat, longitude=lon, timestamp=stamp, speed=speed))
        yield clean_and_parse_points(points)


def training_samples(data_dir=DATA_DIR, journeys=None):
    samples = {}
    def add(key, trip):
        if len(trip) >= settings.MIN_POINTS_PER_TRIP:
            if journeys is not None:
                journeys[key] = trip
            features = extract_trip_features(trip)
            samples[key] = {name: features[name] for name in FEATURE_NAMES}

    # The two bundled routes already have timed journeys in the simulator export.
    represented_routes = set()
    export = data_dir / "simulated_trips.json"
    templates = {"HOME_TO_SCHOOL": "Home_to_school.gpx", "SCHOOL_TO_HOME": "School_to_home.gpx"}
    if export.exists():
        for entry in json.loads(export.read_text(encoding="utf-8")):
            key = f"gpx/{entry['id']}"
            add(key, clean_and_parse_points(entry["points"]))
            if key in samples and entry.get("trip_type") in templates:
                represented_routes.add(templates[entry["trip_type"]])

    for path in sorted((data_dir / "gpx").glob("*.gpx")):
        if path.name in represented_routes:
            continue
        try:
            for index, trip in enumerate(gpx_segments(path)):
                add(f"gpx/{path.name}/{index}", trip)
        except (ET.ParseError, ValueError, KeyError, OSError):
            logger.exception("Cannot read GPX track %s", path.name)

    try:
        feeds = fetch_feeds()
    except (OSError, ValueError, KeyError) as exc:
        logger.warning("ThingSpeak unavailable, using local history: %s", exc)
        feeds = []

    with closing(sqlite3.connect(data_dir / "thingspeak_training.sqlite3")) as db, db:
        db.execute("CREATE TABLE IF NOT EXISTS feeds(channel TEXT, id INTEGER, payload TEXT, PRIMARY KEY(channel,id))")
        channel = settings.DEFAULT_CHANNEL_ID
        db.executemany("INSERT OR IGNORE INTO feeds VALUES(?,?,?)", (
            (channel, row["entry_id"], json.dumps(row)) for row in feeds if row.get("entry_id") is not None
        ))
        rows = db.execute("SELECT payload FROM feeds WHERE channel=? ORDER BY id", (channel,))
        points = clean_and_parse_points([json.loads(row[0]) for row in rows])
    cutoff = time.time() - settings.MAX_GAP_SECONDS
    for trip in segment_trips(points, settings.MAX_GAP_SECONDS, settings.MIN_POINTS_PER_TRIP):
        if trip[-1]["timestamp"] < cutoff:
            add(f"thingspeak/{channel}/{trip[0]['timestamp']}", trip)
    return samples
