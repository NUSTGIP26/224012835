import csv
import json
import os
from datetime import datetime


def export_report_set(reports, export_dir):
    os.makedirs(export_dir, exist_ok=True)
    timestamp = datetime.now().strftime("%Y%m%d_%H%M%S")
    json_path = os.path.join(export_dir, f"potholes_{timestamp}.json")
    csv_path = os.path.join(export_dir, f"potholes_{timestamp}.csv")
    geojson_path = os.path.join(export_dir, f"potholes_{timestamp}.geojson")

    with open(json_path, "w", encoding="utf-8") as json_file:
        json.dump(reports, json_file, ensure_ascii=True, indent=2)

    csv_headers = [
        "id",
        "captured_at",
        "latitude",
        "longitude",
        "road_name",
        "road_type",
        "road_osm_id",
        "road_distance_meters",
        "severity_score",
        "severity_label",
        "priority_label",
        "duplicate_count",
        "hotspot_count",
        "age_days",
        "confidence_score",
        "data_quality_label",
        "notes",
        "status",
        "device_install_id",
        "local_report_id",
    ]
    with open(csv_path, "w", encoding="utf-8", newline="") as csv_file:
        writer = csv.DictWriter(csv_file, fieldnames=csv_headers)
        writer.writeheader()
        for report in reports:
            writer.writerow({header: report.get(header, "") for header in csv_headers})

    features = []
    for report in reports:
        properties = dict(report)
        properties.pop("image_path", None)
        features.append(
            {
                "type": "Feature",
                "geometry": {
                    "type": "Point",
                    "coordinates": [report["longitude"], report["latitude"]],
                },
                "properties": properties,
            }
        )
    with open(geojson_path, "w", encoding="utf-8") as geojson_file:
        json.dump({"type": "FeatureCollection", "features": features}, geojson_file, ensure_ascii=True, indent=2)

    return {
        "csv_path": csv_path,
        "json_path": json_path,
        "geojson_path": geojson_path,
        "record_count": len(reports),
        "exported_at": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
    }
