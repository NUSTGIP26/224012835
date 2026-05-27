import json
import os
import time

from analysis_engine import analyze_reports, build_dashboard
from exports import export_report_set
from road_network import get_road_network
from spatial_utils import format_coordinate


def _ensure_store(path):
    directory = os.path.dirname(path)
    if directory:
        os.makedirs(directory, exist_ok=True)
    if not os.path.exists(path):
        with open(path, "w", encoding="utf-8") as handle:
            json.dump([], handle)


def _read_reports(path):
    _ensure_store(path)
    with open(path, "r", encoding="utf-8") as handle:
        data = json.load(handle)
    if not isinstance(data, list):
        raise ValueError("Report store is invalid.")
    return data


def _write_reports(path, reports):
    with open(path, "w", encoding="utf-8") as handle:
        json.dump(reports, handle, ensure_ascii=True, indent=2)


def _analysis_payload(path):
    reports = analyze_reports(_read_reports(path))
    _write_reports(path, reports)
    return {
        "reports": reports,
        "dashboard": build_dashboard(reports),
    }


def load_analysis(path):
    return json.dumps(_analysis_payload(path), ensure_ascii=True)


def add_report(
    path,
    road_dir,
    report_id,
    latitude,
    longitude,
    accuracy_meters,
    captured_at,
    image_path,
    notes,
    device_install_id,
):
    latitude = float(latitude)
    longitude = float(longitude)
    accuracy_meters = float(accuracy_meters)
    if not (-90 <= latitude <= 90):
        raise ValueError("Latitude is out of range.")
    if not (-180 <= longitude <= 180):
        raise ValueError("Longitude is out of range.")
    if accuracy_meters <= 0:
        raise ValueError("Accuracy must be positive.")

    road_match = get_road_network(road_dir).match(latitude, longitude)

    reports = _read_reports(path)
    report = {
        "id": str(report_id),
        "latitude": latitude,
        "longitude": longitude,
        "latitude_text": format_coordinate(latitude),
        "longitude_text": format_coordinate(longitude),
        "captured_at": str(captured_at),
        "accuracy_meters": accuracy_meters,
        "image_path": str(image_path),
        "notes": str(notes).strip(),
        "created_at_epoch": int(time.time() * 1000),
        "road_name": road_match["road_name"],
        "road_type": road_match["road_type"],
        "road_surface": road_match["road_surface"],
        "road_lanes": road_match["road_lanes"],
        "road_osm_id": str(road_match["road_osm_id"]),
        "road_distance_meters": float(road_match["road_distance_meters"]),
        "near_intersection": bool(road_match["near_intersection"]),
        "status": "reported",
        "device_install_id": str(device_install_id),
        "sync_state": "pending",
        "server_record_id": None,
        "synced_at": None,
        "last_sync_error": None,
    }

    reports = [item for item in reports if item.get("id") != report["id"]]
    reports.append(report)
    analyzed = analyze_reports(reports)
    _write_reports(path, analyzed)
    for item in analyzed:
        if item.get("id") == report["id"]:
            return json.dumps(item, ensure_ascii=True)
    return json.dumps(report, ensure_ascii=True)


def update_sync_state(path, report_id, sync_state, server_record_id, synced_at, last_sync_error):
    reports = _read_reports(path)
    updated = False
    for report in reports:
        if report.get("id") == str(report_id):
            report["sync_state"] = str(sync_state or "pending")
            report["server_record_id"] = str(server_record_id).strip() or None
            report["synced_at"] = str(synced_at).strip() or None
            report["last_sync_error"] = str(last_sync_error).strip() or None
            updated = True
            break

    if not updated:
        raise ValueError("Pothole report could not be found for sync update.")

    analyzed = analyze_reports(reports)
    _write_reports(path, analyzed)
    return json.dumps({"updated": str(report_id)}, ensure_ascii=True)


def delete_report(path, report_id):
    reports = [item for item in _read_reports(path) if item.get("id") != str(report_id)]
    analyzed = analyze_reports(reports)
    _write_reports(path, analyzed)
    return json.dumps({"deleted": str(report_id)}, ensure_ascii=True)


def export_reports(path, export_dir):
    payload = _analysis_payload(path)
    export_result = export_report_set(payload["reports"], export_dir)
    return json.dumps(export_result, ensure_ascii=True)
