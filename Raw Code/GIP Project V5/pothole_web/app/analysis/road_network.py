import codecs
import os
from collections import defaultdict

import shapefile

from .spatial_utils import bbox_distance_m, polyline_distance_m

ROAD_BASENAME = "hotosm_nam_roads_lines_shp"
MAJOR_ROADS = {"motorway", "trunk", "primary", "secondary"}
LINK_SUFFIX = "_link"
_ROAD_CACHE = {}


def get_road_network(road_dir):
    cache_key = os.path.abspath(road_dir)
    network = _ROAD_CACHE.get(cache_key)
    if network is None:
        network = RoadNetwork(cache_key)
        _ROAD_CACHE[cache_key] = network
    return network


class RoadNetwork:
    def __init__(self, road_dir):
        self.road_dir = road_dir
        shp_path = os.path.join(road_dir, f"{ROAD_BASENAME}.shp")
        encoding = _read_encoding(os.path.join(road_dir, f"{ROAD_BASENAME}.cpg"))
        self.reader = shapefile.Reader(shp_path, encoding=encoding)
        self.field_index = {field[0]: index for index, field in enumerate(self.reader.fields[1:])}
        self.cell_size = 0.2
        self.metadata = [None] * self.reader.numRecords
        self.grid = defaultdict(list)
        self._build_index()

    def _build_index(self):
        for record_index in range(self.reader.numRecords):
            shape = self.reader.shape(record_index)
            if not shape.points:
                continue
            record = self.reader.record(record_index)
            bbox = shape.bbox if getattr(shape, "bbox", None) else _bbox_from_points(shape.points)
            highway = _clean(record[self.field_index.get("highway")]) or "unknown"
            name = _clean(record[self.field_index.get("name")]) or _clean(record[self.field_index.get("name_en")])
            osm_id = _clean(record[self.field_index.get("osm_id")])
            metadata = {
                "road_index": record_index,
                "bbox": bbox,
                "road_type": highway.lower(),
                "road_name": name or f"Unnamed {highway} road",
                "road_surface": _clean(record[self.field_index.get("surface")]) or "unknown",
                "road_lanes": _clean(record[self.field_index.get("lanes")]) or "unknown",
                "road_osm_id": osm_id or str(record_index),
            }
            self.metadata[record_index] = metadata
            for cell_key in _bbox_cells(bbox, self.cell_size):
                self.grid[cell_key].append(record_index)

    def match(self, latitude, longitude):
        point_lat = float(latitude)
        point_lon = float(longitude)
        best = None
        second_best = None
        base_cell = _cell_key(point_lat, point_lon, self.cell_size)
        candidate_ids = set()

        for radius in range(0, 7):
            candidate_ids.update(_ring_candidates(base_cell, radius, self.grid))
            if candidate_ids:
                best, second_best = self._evaluate_candidates(point_lat, point_lon, candidate_ids)
                if best and best["road_distance_meters"] <= 20:
                    break

        if best is None:
            populated_ids = [index for index, meta in enumerate(self.metadata) if meta is not None]
            best, second_best = self._evaluate_candidates(point_lat, point_lon, populated_ids, top_bbox=120)

        if best is None:
            return {
                "road_name": "Unmatched road",
                "road_type": "unknown",
                "road_surface": "unknown",
                "road_lanes": "unknown",
                "road_osm_id": "",
                "road_distance_meters": 9999.0,
                "near_intersection": False,
            }

        best["near_intersection"] = bool(
            second_best
            and second_best["road_distance_meters"] <= 25
            and second_best["road_osm_id"] != best["road_osm_id"]
        )
        return best

    def _evaluate_candidates(self, latitude, longitude, candidate_ids, top_bbox=80):
        best = None
        second_best = None
        bbox_ranked = []
        for candidate_id in candidate_ids:
            metadata = self.metadata[candidate_id]
            if metadata is None:
                continue
            bbox_ranked.append((bbox_distance_m(latitude, longitude, metadata["bbox"]), candidate_id))
        bbox_ranked.sort(key=lambda item: item[0])

        for _, candidate_id in bbox_ranked[:top_bbox]:
            metadata = self.metadata[candidate_id]
            shape = self.reader.shape(candidate_id)
            distance = polyline_distance_m(latitude, longitude, shape.points)
            candidate = {
                **metadata,
                "road_distance_meters": round(distance, 1),
            }
            if best is None or candidate["road_distance_meters"] < best["road_distance_meters"]:
                second_best = best
                best = candidate
            elif second_best is None or candidate["road_distance_meters"] < second_best["road_distance_meters"]:
                second_best = candidate
        return best, second_best


def normalized_road_type(road_type):
    value = (road_type or "unknown").lower().strip()
    if value.endswith(LINK_SUFFIX):
        return value[: -len(LINK_SUFFIX)]
    return value


def road_weight(road_type):
    normalized = normalized_road_type(road_type)
    weights = {
        "motorway": 50,
        "trunk": 46,
        "primary": 40,
        "secondary": 33,
        "tertiary": 25,
        "unclassified": 19,
        "residential": 14,
        "service": 10,
        "track": 8,
        "footway": 5,
        "path": 4,
    }
    return weights.get(normalized, 12)


def is_major_road(road_type):
    return normalized_road_type(road_type) in MAJOR_ROADS


def _read_encoding(cpg_path):
    if not os.path.exists(cpg_path):
        return "utf-8"

    with open(cpg_path, "r", encoding="utf-8", errors="ignore") as handle:
        raw_value = handle.read().strip()

    if not raw_value:
        return "utf-8"

    primary_token = raw_value.split(",", 1)[0].split(";", 1)[0].strip()
    normalized = primary_token.replace("_", "-") or "utf-8"

    common_aliases = {
        "UTF8": "utf-8",
        "UTF-8": "utf-8",
        "ANSI 1252": "cp1252",
        "WINDOWS-1252": "cp1252",
        "1252": "cp1252",
    }
    candidate = common_aliases.get(normalized.upper(), normalized)

    try:
        codecs.lookup(candidate)
        return candidate
    except LookupError:
        return "utf-8"


def _clean(value):
    if value is None:
        return ""
    return str(value).strip()


def _bbox_from_points(points):
    xs = [point[0] for point in points]
    ys = [point[1] for point in points]
    return [min(xs), min(ys), max(xs), max(ys)]


def _cell_key(latitude, longitude, cell_size):
    return int(latitude // cell_size), int(longitude // cell_size)


def _bbox_cells(bbox, cell_size):
    min_lon, min_lat, max_lon, max_lat = bbox
    min_row, min_col = _cell_key(min_lat, min_lon, cell_size)
    max_row, max_col = _cell_key(max_lat, max_lon, cell_size)
    for row in range(min_row, max_row + 1):
        for col in range(min_col, max_col + 1):
            yield row, col


def _ring_candidates(base_cell, radius, grid):
    row, col = base_cell
    if radius == 0:
        return grid.get((row, col), [])
    candidate_ids = []
    for current_row in range(row - radius, row + radius + 1):
        for current_col in range(col - radius, col + radius + 1):
            if current_row in (row - radius, row + radius) or current_col in (col - radius, col + radius):
                candidate_ids.extend(grid.get((current_row, current_col), []))
    return candidate_ids
