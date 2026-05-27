import math

EARTH_RADIUS_M = 6371000.0


def haversine_m(lat1, lon1, lat2, lon2):
    lat1_rad = math.radians(lat1)
    lat2_rad = math.radians(lat2)
    dlat = lat2_rad - lat1_rad
    dlon = math.radians(lon2 - lon1)
    a = math.sin(dlat / 2) ** 2 + math.cos(lat1_rad) * math.cos(lat2_rad) * math.sin(dlon / 2) ** 2
    return 2 * EARTH_RADIUS_M * math.atan2(math.sqrt(a), math.sqrt(1 - a))


def bbox_distance_m(lat, lon, bbox):
    min_lon, min_lat, max_lon, max_lat = bbox
    clamped_lon = min(max(lon, min_lon), max_lon)
    clamped_lat = min(max(lat, min_lat), max_lat)
    return haversine_m(lat, lon, clamped_lat, clamped_lon)


def point_to_segment_distance_m(lat, lon, start, end):
    lon0 = lon
    lat0 = lat
    mean_lat = math.radians((lat0 + start[1] + end[1]) / 3.0)
    scale_x = math.cos(mean_lat) * 111320.0
    scale_y = 110540.0

    px = 0.0
    py = 0.0
    ax = (start[0] - lon0) * scale_x
    ay = (start[1] - lat0) * scale_y
    bx = (end[0] - lon0) * scale_x
    by = (end[1] - lat0) * scale_y

    abx = bx - ax
    aby = by - ay
    ab_len_sq = abx * abx + aby * aby
    if ab_len_sq == 0:
        return math.hypot(ax - px, ay - py)

    t = ((px - ax) * abx + (py - ay) * aby) / ab_len_sq
    t = max(0.0, min(1.0, t))
    closest_x = ax + t * abx
    closest_y = ay + t * aby
    return math.hypot(closest_x - px, closest_y - py)


def polyline_distance_m(lat, lon, points):
    if not points:
        return float("inf")
    if len(points) == 1:
        point_lon, point_lat = points[0]
        return haversine_m(lat, lon, point_lat, point_lon)
    best = float("inf")
    for start, end in zip(points, points[1:]):
        distance = point_to_segment_distance_m(lat, lon, start, end)
        if distance < best:
            best = distance
    return best


def format_coordinate(value):
    return f"{float(value):.6f}"
