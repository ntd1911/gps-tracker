import os
import math
import json
import random
import xml.etree.ElementTree as ET
from datetime import datetime, date, timedelta, timezone

VN_TZ = timezone(timedelta(hours=7))

def haversine(lat1, lon1, lat2, lon2):
    R = 6371000.0  # meters
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp, dl = math.radians(lat2 - lat1), math.radians(lon2 - lon1)
    a = math.sin(dp / 2.0) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2.0) ** 2
    return 2.0 * R * math.atan2(math.sqrt(a), math.sqrt(max(0.0, 1.0 - a)))

def parse_gpx_track(gpx_path):
    tree = ET.parse(gpx_path)
    root = tree.getroot()
    ns = {'gpx': 'http://www.topografix.com/GPX/1/1'}
    points = []
    for trkpt in root.findall('.//gpx:trkpt', ns):
        lat = float(trkpt.attrib['lat'])
        lon = float(trkpt.attrib['lon'])
        ele = float(trkpt.find('gpx:ele', ns).text) if trkpt.find('gpx:ele', ns) is not None else 0.0
        points.append((lat, lon, ele))
    return points

def compute_cumulative_distances(points):
    cum = [0.0]
    for i in range(len(points) - 1):
        d = haversine(points[i][0], points[i][1], points[i+1][0], points[i+1][1])
        cum.append(cum[-1] + d)
    return cum

def interpolate_at_distance(points, cum_dist, target_d, jitter=True):
    total_d = cum_dist[-1]
    if target_d <= 0.0:
        return points[0][0], points[0][1], points[0][2]
    if target_d >= total_d:
        return points[-1][0], points[-1][1], points[-1][2]
        
    # Find segment
    idx = 0
    for i in range(len(cum_dist) - 1):
        if cum_dist[i] <= target_d <= cum_dist[i+1]:
            idx = i
            break
            
    seg_len = cum_dist[idx+1] - cum_dist[idx]
    if seg_len <= 1e-6:
        ratio = 0.0
    else:
        ratio = (target_d - cum_dist[idx]) / seg_len
        
    p1 = points[idx]
    p2 = points[idx+1]
    
    lat = p1[0] + ratio * (p2[0] - p1[0])
    lon = p1[1] + ratio * (p2[1] - p1[1])
    ele = p1[2] + ratio * (p2[2] - p1[2])
    
    # Small natural GPS jitter (+/- 0.8m) if not at exact start/end
    if jitter and 10.0 < target_d < total_d - 10.0:
        lat += random.uniform(-0.000008, 0.000008)
        lon += random.uniform(-0.000008, 0.000008)
        
    return lat, lon, ele

def generate_single_trip(
    trip_id,
    trip_type,
    gpx_points,
    start_dt,
    avg_walking_speed_kmh=4.2,
    has_stop=False
):
    cum_dist = compute_cumulative_distances(gpx_points)
    total_dist = cum_dist[-1]
    
    points = []
    curr_d = 0.0
    curr_dt = start_dt
    step_sec = 20  # 20s per GPS sample
    
    # Stop location around 40-60% of route if has_stop
    stop_d = random.uniform(total_dist * 0.35, total_dist * 0.65) if has_stop else -999.0
    stop_done = False
    
    # First point at exact origin
    lat, lon, ele = interpolate_at_distance(gpx_points, cum_dist, 0.0, jitter=False)
    p_dict = {
        "field1": f"{lat:.6f}",
        "field2": f"{lon:.6f}",
        "field3": "0.0",
        "field4": str(random.randint(9, 11)),
        "created_at": curr_dt.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "latitude": round(lat, 6),
        "longitude": round(lon, 6),
        "speed": 0.0,
        "satellites": random.randint(9, 11),
        "timestamp": curr_dt.timestamp(),
        "timestampMillis": int(curr_dt.timestamp() * 1000),
        "formattedTime": curr_dt.strftime("%d/%m/%Y %H:%M:%S"),
        "is_simulated": True,
        "trip_id": trip_id,
        "trip_type": trip_type,
        "activity_type": "WALKING"
    }
    points.append(p_dict)
    
    while curr_d < total_dist:
        curr_dt += timedelta(seconds=step_sec)
        
        # Check if we should simulate a short stop (e.g. waiting at intersection)
        if has_stop and not stop_done and curr_d >= stop_d:
            # Stop for 1 sample (20s)
            spd = round(random.uniform(0.0, 0.5), 1)
            dist_inc = (spd / 3.6) * step_sec
            curr_d = min(total_dist, curr_d + dist_inc)
            stop_done = True
        else:
            # Normal walking speed 3.2 - 5.5 km/h
            spd = round(random.uniform(avg_walking_speed_kmh - 0.7, avg_walking_speed_kmh + 0.7), 1)
            spd = max(3.0, min(5.8, spd))
            dist_inc = (spd / 3.6) * step_sec
            curr_d = min(total_dist, curr_d + dist_inc)
            
        is_last = (curr_d >= total_dist)
        lat, lon, ele = interpolate_at_distance(gpx_points, cum_dist, curr_d, jitter=not is_last)
        
        point_data = {
            "field1": f"{lat:.6f}",
            "field2": f"{lon:.6f}",
            "field3": f"{spd:.1f}",
            "field4": str(random.randint(8, 12)),
            "created_at": curr_dt.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "latitude": round(lat, 6),
            "longitude": round(lon, 6),
            "speed": spd,
            "satellites": random.randint(8, 12),
            "timestamp": curr_dt.timestamp(),
            "timestampMillis": int(curr_dt.timestamp() * 1000),
            "formattedTime": curr_dt.strftime("%d/%m/%Y %H:%M:%S"),
            "is_simulated": True,
            "trip_id": trip_id,
            "trip_type": trip_type,
            "activity_type": "WALKING"
        }
        points.append(point_data)
        
        if is_last:
            break
            
    # Calculate trip metrics
    start_millis = points[0]["timestampMillis"]
    end_millis = points[-1]["timestampMillis"]
    duration_min = max(1, round((end_millis - start_millis) / 60000))
    
    # Distance sum
    tot_m = 0.0
    speeds = []
    stop_count = 0
    for i in range(len(points) - 1):
        d = haversine(points[i]["latitude"], points[i]["longitude"], points[i+1]["latitude"], points[i+1]["longitude"])
        tot_m += d
        speeds.append(points[i+1]["speed"])
        if points[i+1]["speed"] < 1.0:
            stop_count += 1
            
    dist_km = round(tot_m / 1000.0, 3)
    avg_speed = round(sum(speeds) / len(speeds), 1) if speeds else 0.0
    max_speed = round(max(speeds), 1) if speeds else 0.0
    
    trip_summary = {
        "id": trip_id,
        "trip_type": trip_type,
        "trip_name": "Nhà → Trường" if trip_type == "HOME_TO_SCHOOL" else "Trường → Nhà",
        "activity_type": "WALKING",
        "activity_label": "Đi bộ",
        "is_simulated": True,
        "startTimeMillis": start_millis,
        "endTimeMillis": end_millis,
        "startTimeFormatted": points[0]["formattedTime"][:16],
        "endTimeFormatted": points[-1]["formattedTime"][:16],
        "dateFormatted": points[0]["formattedTime"][:10],
        "durationMinutes": duration_min,
        "distanceKm": round(dist_km, 2),
        "avgSpeedKmH": avg_speed,
        "maxSpeedKmH": max_speed,
        "stopCount": stop_count,
        "pointCount": len(points),
        "startPoint": points[0],
        "endPoint": points[-1],
        "points": points
    }
    
    return trip_summary, points

def generate_10_days_simulation(h2s_gpx_path, s2h_gpx_path):
    random.seed(42)  # For reproducible realistic data
    
    h2s_points = parse_gpx_track(h2s_gpx_path)
    s2h_points = parse_gpx_track(s2h_gpx_path)
    
    print(f"Loaded Home_to_school: {len(h2s_points)} waypoints")
    print(f"Loaded School_to_home: {len(s2h_points)} waypoints")
    
    # 10 consecutive days: 2026-10-30 to 2026-11-08
    start_date = date(2026, 10, 30)
    days = [start_date + timedelta(days=i) for i in range(10)]
    
    # Realistic morning start hours/mins (06:30 - 08:00)
    morning_times = [
        (6, 45, 10), (7, 12, 30), (6, 52, 15), (7, 5, 0), (6, 38, 45),
        (7, 18, 20), (6, 48, 0),  (7, 2, 40),  (7, 22, 10), (6, 42, 50)
    ]
    
    # Realistic afternoon start hours/mins (16:30 - 18:30)
    afternoon_times = [
        (16, 42, 0), (17, 15, 30), (16, 55, 10), (17, 28, 45), (16, 38, 20),
        (17, 10, 0), (16, 48, 15), (17, 22, 40), (17, 5, 30),  (16, 50, 10)
    ]
    
    all_trips = []
    all_feeds = []
    
    for i, d in enumerate(days):
        date_str = d.strftime("%Y%m%d")
        
        # 1. Morning: Home -> School
        m_h, m_m, m_s = morning_times[i]
        start_morn = datetime(d.year, d.month, d.day, m_h, m_m, m_s, tzinfo=VN_TZ)
        trip_id_m = f"SIM_{date_str}_01_MORN"
        
        trip_m, feeds_m = generate_single_trip(
            trip_id=trip_id_m,
            trip_type="HOME_TO_SCHOOL",
            gpx_points=h2s_points,
            start_dt=start_morn,
            avg_walking_speed_kmh=random.uniform(3.9, 4.4),
            has_stop=(i % 3 == 0)  # Stop occasionally at intersection
        )
        all_trips.append(trip_m)
        all_feeds.extend(feeds_m)
        
        # 2. Afternoon: School -> Home
        a_h, a_m, a_s = afternoon_times[i]
        start_aft = datetime(d.year, d.month, d.day, a_h, a_m, a_s, tzinfo=VN_TZ)
        trip_id_a = f"SIM_{date_str}_02_AFT"
        
        trip_a, feeds_a = generate_single_trip(
            trip_id=trip_id_a,
            trip_type="SCHOOL_TO_HOME",
            gpx_points=s2h_points,
            start_dt=start_aft,
            avg_walking_speed_kmh=random.uniform(3.8, 4.3),
            has_stop=(i % 2 == 1)
        )
        all_trips.append(trip_a)
        all_feeds.extend(feeds_a)
        
    print(f"\nSuccessfully generated {len(all_trips)} trips across {len(days)} days.")
    print(f"Total simulated GPS points: {len(all_feeds)}")
    
    return all_trips, all_feeds

if __name__ == "__main__":
    h2s_path = r"D:\gpstracker - Copy\data\gpx\Home_to_school.gpx"
    s2h_path = r"D:\gpstracker - Copy\data\gpx\School_to_home.gpx"
    
    trips, feeds = generate_10_days_simulation(h2s_path, s2h_path)
    
    # Save output
    out_dir_data = r"D:\gpstracker - Copy\data"
    out_dir_backend = r"D:\gpstracker - Copy\backend\data"
    out_dir_android = r"D:\gpstracker - Copy\Android App\app\src\main\assets"
    
    for folder in [out_dir_data, out_dir_backend, out_dir_android]:
        os.makedirs(folder, exist_ok=True)
        
    with open(os.path.join(out_dir_data, "simulated_trips.json"), "w", encoding="utf-8") as f:
        json.dump(trips, f, ensure_ascii=False, indent=2)
        
    with open(os.path.join(out_dir_data, "simulated_feeds.json"), "w", encoding="utf-8") as f:
        json.dump(feeds, f, ensure_ascii=False, indent=2)
        
    with open(os.path.join(out_dir_backend, "simulated_trips.json"), "w", encoding="utf-8") as f:
        json.dump(trips, f, ensure_ascii=False, indent=2)
        
    with open(os.path.join(out_dir_android, "simulated_trips.json"), "w", encoding="utf-8") as f:
        json.dump(trips, f, ensure_ascii=False, indent=2)
        
    print("Files saved to data/, backend/data/, and Android assets!")
