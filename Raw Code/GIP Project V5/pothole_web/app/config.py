from dataclasses import dataclass
from pathlib import Path
import os


@dataclass(frozen=True)
class AppSettings:
    app_title: str
    project_root: Path
    runtime_dir: Path
    road_data_dir: Path
    static_dir: Path
    templates_dir: Path
    upload_dir: Path
    export_dir: Path
    reports_path: Path
    cors_origins: list[str]


def load_settings() -> AppSettings:
    project_root = Path(__file__).resolve().parents[2]
    runtime_dir = Path(os.getenv("APP_DATA_DIR", str(project_root / "runtime_data")))
    road_data_dir = Path(os.getenv("ROAD_DATA_DIR", str(project_root / "Road Data")))
    static_dir = Path(__file__).resolve().parent / "static"
    templates_dir = Path(__file__).resolve().parent / "templates"
    upload_dir = runtime_dir / "uploads"
    export_dir = runtime_dir / "exports"
    reports_path = runtime_dir / "reports.json"
    cors_origins = [item.strip() for item in os.getenv("CORS_ORIGINS", "*").split(",") if item.strip()]

    runtime_dir.mkdir(parents=True, exist_ok=True)
    upload_dir.mkdir(parents=True, exist_ok=True)
    export_dir.mkdir(parents=True, exist_ok=True)

    return AppSettings(
        app_title=os.getenv("APP_TITLE", "Pothole Mapper GIS Website"),
        project_root=project_root,
        runtime_dir=runtime_dir,
        road_data_dir=road_data_dir,
        static_dir=static_dir,
        templates_dir=templates_dir,
        upload_dir=upload_dir,
        export_dir=export_dir,
        reports_path=reports_path,
        cors_origins=cors_origins or ["*"],
    )
