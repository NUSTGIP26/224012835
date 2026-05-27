import json
import mimetypes
import threading
import time
import uuid
from pathlib import Path

from .analysis.analysis_engine import analyze_reports, build_dashboard
from .analysis.exports import export_report_set
from .analysis.road_network import get_road_network
from .analysis.spatial_utils import format_coordinate
from .schemas import UploadMetadata


class ReportStore:
    def __init__(
        self,
        reports_path: Path,
        upload_dir: Path,
        export_dir: Path,
        road_data_dir: Path,
    ) -> None:
        self.reports_path = reports_path
        self.upload_dir = upload_dir
        self.export_dir = export_dir
        self.road_data_dir = road_data_dir
        self.lock = threading.Lock()
        self._ensure_store()

    def _ensure_store(self) -> None:
        self.reports_path.parent.mkdir(parents=True, exist_ok=True)
        self.upload_dir.mkdir(parents=True, exist_ok=True)
        self.export_dir.mkdir(parents=True, exist_ok=True)
        if not self.reports_path.exists():
            self.reports_path.write_text("[]", encoding="utf-8")

    def _read_reports(self) -> list[dict]:
        self._ensure_store()
        with self.reports_path.open("r", encoding="utf-8") as handle:
            data = json.load(handle)

        if not isinstance(data, list):
            raise ValueError("Server report store is invalid.")

        normalized = []
        for report in data:
            if isinstance(report, dict):
                normalized.append(self._normalize_report_asset_fields(report))
        return normalized

    def _write_reports(self, reports: list[dict]) -> None:
        payload = json.dumps(reports, ensure_ascii=True, indent=2)
        with self.reports_path.open("w", encoding="utf-8") as handle:
            handle.write(payload)

    def _analysis_payload(self) -> dict:
        reports = analyze_reports(self._read_reports())
        reports = [self._normalize_report_asset_fields(report) for report in reports]
        self._write_reports(reports)
        return {
            "reports": reports,
            "dashboard": build_dashboard(reports),
        }

    def load_analysis(self) -> dict:
        with self.lock:
            return self._analysis_payload()

    def list_reports(self) -> list[dict]:
        return self.load_analysis()["reports"]

    def dashboard(self) -> dict:
        return self.load_analysis()["dashboard"]

    def get_report(self, report_id: str) -> dict | None:
        payload = self.load_analysis()
        for report in payload["reports"]:
            if report.get("id") == report_id:
                return report
        return None

    def delete_report(self, report_id: str) -> dict | None:
        with self.lock:
            reports = self._read_reports()
            target = next((report for report in reports if report.get("id") == report_id), None)
            if target is None:
                return None

            remaining = [report for report in reports if report.get("id") != report_id]
            self._delete_report_assets(target, remaining)
            analyzed = analyze_reports(remaining)
            analyzed = [self._normalize_report_asset_fields(item) for item in analyzed]
            self._write_reports(analyzed)
            return target

    def upsert_report(
        self,
        metadata: UploadMetadata,
        original_filename: str,
        file_bytes: bytes,
        content_type: str | None,
    ) -> dict:
        with self.lock:
            reports = self._read_reports()
            existing = next(
                (
                    report
                    for report in reports
                    if report.get("device_install_id") == metadata.device_install_id
                    and report.get("local_report_id") == metadata.local_report_id
                ),
                None,
            )

            server_record_id = existing.get("id") if existing else str(uuid.uuid4())
            extension = self._guess_extension(original_filename, content_type)
            image_storage_key, image_path, image_url = self._save_image(
                server_record_id=server_record_id,
                extension=extension,
                file_bytes=file_bytes,
                existing=existing,
            )

            road_match = get_road_network(str(self.road_data_dir)).match(metadata.latitude, metadata.longitude)
            synced_at = self._now_string()
            created_at_epoch = metadata.created_at_epoch or (existing.get("created_at_epoch") if existing else None) or int(time.time() * 1000)
            status = metadata.status or (existing.get("status") if existing else "") or "reported"

            report = {
                "id": server_record_id,
                "local_report_id": metadata.local_report_id,
                "device_install_id": metadata.device_install_id,
                "latitude": float(metadata.latitude),
                "longitude": float(metadata.longitude),
                "latitude_text": format_coordinate(metadata.latitude),
                "longitude_text": format_coordinate(metadata.longitude),
                "captured_at": metadata.captured_at,
                "accuracy_meters": float(metadata.accuracy_meters),
                "image_storage_key": image_storage_key,
                "image_path": image_path,
                "image_url": image_url,
                "notes": metadata.notes.strip(),
                "created_at_epoch": int(created_at_epoch),
                "road_name": road_match["road_name"],
                "road_type": road_match["road_type"],
                "road_surface": road_match["road_surface"],
                "road_lanes": road_match["road_lanes"],
                "road_osm_id": str(road_match["road_osm_id"]),
                "road_distance_meters": float(road_match["road_distance_meters"]),
                "near_intersection": bool(road_match["near_intersection"]),
                "status": status,
                "source": "android_app",
                "server_synced_at": synced_at,
                "uploaded_at": synced_at,
                "client_analysis": metadata.client_analysis.model_dump(mode="json") if metadata.client_analysis else None,
                "sync_state": "synced",
            }

            reports = [
                item
                for item in reports
                if not (
                    item.get("device_install_id") == metadata.device_install_id
                    and item.get("local_report_id") == metadata.local_report_id
                )
            ]
            reports.append(report)
            analyzed = analyze_reports(reports)
            analyzed = [self._normalize_report_asset_fields(item) for item in analyzed]
            self._write_reports(analyzed)
            for item in analyzed:
                if item.get("id") == server_record_id:
                    return item
            return report

    def to_geojson(self) -> dict:
        payload = self.load_analysis()
        features = []
        for report in payload["reports"]:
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
        return {"type": "FeatureCollection", "features": features}

    def export_reports(self) -> dict:
        with self.lock:
            payload = self._analysis_payload()
            return export_report_set(payload["reports"], str(self.export_dir))

    def load_upload_bytes(self, upload_key: str) -> bytes:
        normalized_key = (upload_key or "").strip().strip("/")
        if not normalized_key:
            raise FileNotFoundError("Missing upload key.")

        path = self.upload_dir / Path(normalized_key).name
        if not path.exists():
            raise FileNotFoundError(f"Upload not found: {normalized_key}")
        return path.read_bytes()

    def guess_upload_media_type(self, upload_key: str) -> str:
        guessed, _ = mimetypes.guess_type(upload_key)
        return guessed or "image/jpeg"

    def _guess_extension(self, original_filename: str, content_type: str | None) -> str:
        extension = Path(original_filename or "").suffix.lower()
        if extension in {".jpg", ".jpeg", ".png", ".webp"}:
            return extension
        content_type = (content_type or "").lower()
        if "png" in content_type:
            return ".png"
        if "webp" in content_type:
            return ".webp"
        return ".jpg"

    def _save_image(
        self,
        server_record_id: str,
        extension: str,
        file_bytes: bytes,
        existing: dict | None,
    ) -> tuple[str, str, str]:
        saved_name = f"report_{server_record_id}{extension}"
        saved_path = self.upload_dir / saved_name
        saved_path.write_bytes(file_bytes)

        previous_path = (existing or {}).get("image_path")
        if previous_path and previous_path != str(saved_path):
            old_file = Path(previous_path)
            if old_file.exists():
                old_file.unlink()

        return saved_name, str(saved_path), f"/api/uploads/{saved_name}"

    def _normalize_report_asset_fields(self, report: dict) -> dict:
        normalized = dict(report)
        image_storage_key = str(normalized.get("image_storage_key") or "").strip()
        image_path = str(normalized.get("image_path") or "").strip()
        image_url = str(normalized.get("image_url") or "").strip()

        if not image_storage_key:
            if image_url.startswith("/uploads/"):
                image_storage_key = image_url.split("/uploads/", 1)[1]
            elif image_url.startswith("/api/uploads/"):
                image_storage_key = image_url.split("/api/uploads/", 1)[1]
            elif image_path:
                image_storage_key = Path(image_path).name

        if image_storage_key:
            normalized["image_storage_key"] = image_storage_key
            normalized["image_url"] = f"/api/uploads/{image_storage_key}"

        return normalized

    def _delete_report_assets(self, target: dict, remaining_reports: list[dict]) -> None:
        image_storage_key = str(target.get("image_storage_key") or "").strip()
        image_path = str(target.get("image_path") or "").strip()

        still_referenced = any(
            str(report.get("image_storage_key") or "").strip() == image_storage_key
            or str(report.get("image_path") or "").strip() == image_path
            for report in remaining_reports
        )
        if still_referenced:
            return

        if image_path:
            candidate = Path(image_path)
        elif image_storage_key:
            candidate = self.upload_dir / Path(image_storage_key).name
        else:
            candidate = None

        if candidate and candidate.exists() and candidate.is_file():
            try:
                candidate.unlink()
            except OSError:
                pass

    def _now_string(self) -> str:
        return time.strftime("%Y-%m-%d %H:%M:%S", time.localtime())
