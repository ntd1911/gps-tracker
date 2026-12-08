"""Build live route references from the same completed journeys used for training."""
import math
from datetime import datetime, timezone, timedelta

from pipeline import extract_trip_features, haversine_distance_meters

HOME = (21.004869, 105.840545)
SCHOOL = (21.007500, 105.842647)
PLACE_RADIUS = 45


def segment_distance(p, a, b):
    scale = math.cos(math.radians(p[0]))
    ax, ay = (a[1] - p[1]) * scale, a[0] - p[0]
    dx, dy = (b[1] - a[1]) * scale, b[0] - a[0]
    length = dx * dx + dy * dy
    u = max(0, min(1, -(ax * dx + ay * dy) / length)) if length else 0
    return 111195 * math.hypot(ax + u * dx, ay + u * dy)


def follows(track, route):
    return all(min(segment_distance(p, a, b) for a, b in zip(route, route[1:])) <= 15 for p in track)


def references(detector, journeys):
    groups = []
    for key, points in journeys.items():
        if len(points) < 3:
            continue
        points4 = [[p["latitude"], p["longitude"], p["timestamp"], p["speed"]] for p in points]
        for origin, destination in ((HOME, SCHOOL), (SCHOOL, HOME)):
            if (haversine_distance_meters(*origin, *points4[0][:2]) <= PLACE_RADIUS and
                    haversine_distance_meters(*destination, *points4[-1][:2]) <= PLACE_RADIUS):
                break
        else:
            continue
        prediction = detector.predict_trip(extract_trip_features(points))
        if prediction["status"] != "NORMAL":
            continue
        day = datetime.fromtimestamp(points4[0][2], timezone(timedelta(hours=7))).date()
        for group in groups:
            if group["origin"] == origin and follows(points4, group["route"]) and follows(group["route"], points4):
                break
        else:
            group = dict(origin=origin, destination=destination, route=points4, score=1, history=[], days=set())
            groups.append(group)
        group["days"].add(day)
        group["history"].append(points4)
        if prediction["anomaly_score"] < group["score"]:
            group.update(route=points4, score=prediction["anomaly_score"], representative=key)
    return [{k: v for k, v in g.items() if k != "days"} for g in groups if len(g["days"]) >= 2]
