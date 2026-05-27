from collections import Counter, defaultdict
from datetime import datetime, timedelta

from .road_network import is_major_road, normalized_road_type, road_weight
from .spatial_utils import haversine_m

DUPLICATE_THRESHOLD_M = 20
HOTSPOT_THRESHOLD_M = 80
HOTSPOT_MIN_CLUSTER = 2
TIME_FORMAT = "%Y-%m-%d %H:%M:%S"


def analyze_reports(reports):
    normalized = [dict(report) for report in reports]
    if not normalized:
        return []

    duplicate_counts = _duplicate_counts(normalized)
    hotspot_components = _hotspot_components(normalized)

    for index, report in enumerate(normalized):
        report["duplicate_count"] = duplicate_counts.get(index, 0)
        report["possible_duplicate"] = report["duplicate_count"] > 0
        hotspot = hotspot_components.get(index)
        report["hotspot_id"] = hotspot["hotspot_id"] if hotspot else None
        report["hotspot_count"] = hotspot["size"] if hotspot else 0
        report["age_days"] = _age_days(report)

        quality_score, quality_label, validation_flags = assess_quality(report)
        report["confidence_score"] = quality_score
        report["data_quality_label"] = quality_label
        report["validation_flags"] = validation_flags

        severity_score, severity_label, decision_reasons = severity_and_reasons(report)
        report["severity_score"] = severity_score
        report["severity_label"] = severity_label

        priority_label, priority_rank, priority_reasons = priority_from_rules(report, severity_score)
        report["priority_label"] = priority_label
        report["priority_rank"] = priority_rank
        report["decision_reasons"] = decision_reasons + priority_reasons
        report["smart_tags"] = smart_tags(report)
        report["status"] = report.get("status") or "reported"

    normalized.sort(
        key=lambda report: (
            -report["priority_rank"],
            -report["severity_score"],
            -report.get("created_at_epoch", 0),
        )
    )
    return normalized


def build_dashboard(reports):
    if not reports:
        return {
            "total_reports": 0,
            "duplicate_reports": 0,
            "hotspot_reports": 0,
            "critical_reports": 0,
            "urgent_reports": 0,
            "high_priority_reports": 0,
            "unresolved_reports": 0,
            "average_severity_score": 0,
            "new_reports_last_7_days": 0,
            "road_type_counts": [],
            "top_risk_roads": [],
            "daily_trend": [],
        }

    road_counter = Counter(report.get("road_type", "unknown") for report in reports)
    grouped_roads = defaultdict(list)
    for report in reports:
        grouped_roads[(report.get("road_osm_id") or report.get("road_name"), report.get("road_type", "unknown"))].append(report)

    top_risk_roads = []
    for (road_key, road_type), grouped_reports in grouped_roads.items():
        label = grouped_reports[0].get("road_name") or road_key
        average_severity = int(round(sum(item["severity_score"] for item in grouped_reports) / len(grouped_reports)))
        top_risk_roads.append(
            {
                "road_label": label,
                "road_type": road_type,
                "report_count": len(grouped_reports),
                "average_severity": average_severity,
            }
        )
    top_risk_roads.sort(key=lambda item: (-item["report_count"], -item["average_severity"], item["road_label"]))

    today = datetime.now()
    daily_trend = []
    for offset in range(6, -1, -1):
        day = (today - timedelta(days=offset)).date()
        count = sum(1 for report in reports if _safe_datetime(report.get("captured_at")).date() == day)
        daily_trend.append({"label": day.strftime("%d %b"), "count": count})

    return {
        "total_reports": len(reports),
        "duplicate_reports": sum(1 for report in reports if report.get("possible_duplicate")),
        "hotspot_reports": sum(1 for report in reports if report.get("hotspot_count", 0) >= HOTSPOT_MIN_CLUSTER),
        "critical_reports": sum(1 for report in reports if report.get("priority_label") == "Critical"),
        "urgent_reports": sum(1 for report in reports if report.get("priority_label") == "Urgent"),
        "high_priority_reports": sum(1 for report in reports if report.get("priority_rank", 0) >= 3),
        "unresolved_reports": sum(1 for report in reports if report.get("status", "reported") != "repaired"),
        "average_severity_score": int(round(sum(report["severity_score"] for report in reports) / len(reports))),
        "new_reports_last_7_days": sum(1 for report in reports if _age_days(report) <= 7),
        "road_type_counts": [
            {"road_type": road_type, "count": count}
            for road_type, count in sorted(road_counter.items(), key=lambda item: (-item[1], item[0]))
        ],
        "top_risk_roads": top_risk_roads[:5],
        "daily_trend": daily_trend,
    }


def assess_quality(report):
    validation_flags = []
    latitude = float(report.get("latitude", 0.0))
    longitude = float(report.get("longitude", 0.0))
    accuracy = float(report.get("accuracy_meters", 0.0))
    road_distance = float(report.get("road_distance_meters", 9999.0))

    if not (-90 <= latitude <= 90):
        validation_flags.append("invalid_latitude")
    if not (-180 <= longitude <= 180):
        validation_flags.append("invalid_longitude")
    if accuracy <= 0:
        validation_flags.append("invalid_accuracy")
    if not report.get("captured_at"):
        validation_flags.append("missing_timestamp")
    if not report.get("image_path"):
        validation_flags.append("missing_image")

    score = 45
    if accuracy <= 10:
        score += 25
    elif accuracy <= 20:
        score += 18
    elif accuracy <= 40:
        score += 8
    else:
        validation_flags.append("low_location_accuracy")

    if road_distance <= 15:
        score += 20
    elif road_distance <= 35:
        score += 12
    elif road_distance <= 60:
        score += 5
    else:
        validation_flags.append("weak_road_match")

    if report.get("notes"):
        score += 5
    if report.get("near_intersection"):
        score += 5
    if validation_flags:
        score -= len(validation_flags) * 5

    score = max(15, min(100, int(round(score))))
    if score >= 80:
        label = "High"
    elif score >= 60:
        label = "Medium"
    else:
        label = "Low"
    return score, label, validation_flags


def severity_and_reasons(report):
    reasons = []
    raw_road_type = report.get("road_type", "unknown")
    normalized_type = normalized_road_type(raw_road_type)
    score = road_weight(raw_road_type)
    reasons.append(f"Road type weighting from highway='{raw_road_type}' (normalized as '{normalized_type}')")

    if report.get("hotspot_count", 0) >= 3:
        score += 18
        reasons.append("Hotspot cluster with 3 or more nearby potholes")
    elif report.get("hotspot_count", 0) == 2:
        score += 10
        reasons.append("Hotspot cluster with 2 nearby potholes")

    if report.get("duplicate_count", 0) >= 1:
        score += 12
        reasons.append("Repeated reporting near the same location")

    age_days = report.get("age_days", 0)
    if age_days >= 30:
        score += 15
        reasons.append("Open for at least 30 days")
    elif age_days >= 14:
        score += 8
        reasons.append("Open for at least 14 days")
    elif age_days >= 7:
        score += 4
        reasons.append("Open for at least 7 days")

    if report.get("near_intersection"):
        score += 6
        reasons.append("Near an intersection")

    if report.get("confidence_score", 0) >= 80:
        score += 5
        reasons.append("High confidence report quality")
    elif report.get("confidence_score", 0) < 60:
        score -= 4
        reasons.append("Reduced for lower confidence report quality")

    if report.get("notes"):
        score += 2
        reasons.append("Manual note supplied")

    score = max(0, min(100, int(round(score))))
    if score >= 80:
        label = "Severe"
    elif score >= 60:
        label = "High"
    elif score >= 40:
        label = "Moderate"
    else:
        label = "Low"
    return score, label, reasons


def priority_from_rules(report, severity_score):
    reasons = []
    road_type = normalized_road_type(report.get("road_type", "unknown"))
    hotspot_count = report.get("hotspot_count", 0)
    duplicate_count = report.get("duplicate_count", 0)
    age_days = report.get("age_days", 0)

    if road_type in {"motorway", "trunk", "primary"} and hotspot_count >= 2:
        reasons.append("Major road plus hotspot cluster triggers critical priority")
        return "Critical", 5, reasons
    if road_type in {"motorway", "trunk", "primary"} and duplicate_count >= 1:
        reasons.append("Major road plus repeated reports triggers urgent priority")
        return "Urgent", 4, reasons
    if road_type == "secondary" and duplicate_count >= 1:
        reasons.append("Secondary road plus repeated reports triggers high priority")
        return "High", 3, reasons
    if severity_score >= 85:
        reasons.append("Severity score above 85")
        return "Critical", 5, reasons
    if severity_score >= 70 or (is_major_road(road_type) and age_days >= 21):
        reasons.append("High severity or aged major-road report")
        return "Urgent", 4, reasons
    if severity_score >= 55 or age_days >= 14:
        reasons.append("Moderate-high severity or unresolved aging")
        return "High", 3, reasons
    if severity_score >= 35:
        reasons.append("Moderate severity")
        return "Medium", 2, reasons
    reasons.append("Lower severity and lower escalation conditions")
    return "Low", 1, reasons


def smart_tags(report):
    tags = []
    if is_major_road(report.get("road_type")):
        tags.append("major_route")
    if report.get("possible_duplicate"):
        tags.append("possible_duplicate")
    if report.get("hotspot_count", 0) >= HOTSPOT_MIN_CLUSTER:
        tags.append("clustered_issue")
    if report.get("near_intersection"):
        tags.append("near_intersection")
    if report.get("age_days", 0) >= 30:
        tags.append("aging_issue")
    if report.get("road_distance_meters", 0) > 50:
        tags.append("weak_match")
    return tags


def _duplicate_counts(reports):
    counts = Counter()
    for index, report in enumerate(reports):
        for other_index in range(index + 1, len(reports)):
            other = reports[other_index]
            distance = haversine_m(
                report["latitude"],
                report["longitude"],
                other["latitude"],
                other["longitude"],
            )
            if distance <= DUPLICATE_THRESHOLD_M:
                counts[index] += 1
                counts[other_index] += 1
    return counts


def _hotspot_components(reports):
    adjacency = defaultdict(set)
    for index, report in enumerate(reports):
        for other_index in range(index + 1, len(reports)):
            other = reports[other_index]
            distance = haversine_m(
                report["latitude"],
                report["longitude"],
                other["latitude"],
                other["longitude"],
            )
            if distance <= HOTSPOT_THRESHOLD_M:
                adjacency[index].add(other_index)
                adjacency[other_index].add(index)

    visited = set()
    components = {}
    cluster_number = 1
    for index in range(len(reports)):
        if index in visited:
            continue
        stack = [index]
        component = []
        while stack:
            node = stack.pop()
            if node in visited:
                continue
            visited.add(node)
            component.append(node)
            stack.extend(adjacency[node] - visited)
        if len(component) >= HOTSPOT_MIN_CLUSTER:
            cluster_id = f"cluster-{cluster_number}"
            cluster_number += 1
            for node in component:
                components[node] = {"hotspot_id": cluster_id, "size": len(component)}
    return components


def _age_days(report):
    captured_at = _safe_datetime(report.get("captured_at"))
    return max(0, (datetime.now() - captured_at).days)


def _safe_datetime(value):
    if isinstance(value, datetime):
        return value
    try:
        return datetime.strptime(value or "", TIME_FORMAT)
    except ValueError:
        return datetime.now()
