from fastapi import FastAPI, File, Form, HTTPException, Request, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import HTMLResponse, Response
from fastapi.staticfiles import StaticFiles
from fastapi.templating import Jinja2Templates

from .config import load_settings
from .schemas import UploadMetadata, UploadResponse
from .storage import ReportStore

settings = load_settings()
store = ReportStore(
    reports_path=settings.reports_path,
    upload_dir=settings.upload_dir,
    export_dir=settings.export_dir,
    road_data_dir=settings.road_data_dir,
)

app = FastAPI(title=settings.app_title)
app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.cors_origins if settings.cors_origins else ["*"],
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
)

app.mount("/static", StaticFiles(directory=str(settings.static_dir)), name="static")
templates = Jinja2Templates(directory=str(settings.templates_dir))


@app.get("/", response_class=HTMLResponse)
async def index(request: Request) -> HTMLResponse:
    return templates.TemplateResponse(
        "index.html",
        {
            "request": request,
            "app_title": settings.app_title,
        },
    )


@app.get("/api/health")
async def health() -> dict:
    return {"status": "ok"}


@app.get("/api/dashboard")
async def dashboard() -> dict:
    return store.dashboard()


@app.get("/api/reports")
async def reports() -> list[dict]:
    return store.list_reports()


@app.get("/api/reports/{report_id}")
async def report_detail(report_id: str) -> dict:
    report = store.get_report(report_id)
    if report is None:
        raise HTTPException(status_code=404, detail="Pothole report not found.")
    return report


@app.delete("/api/reports/{report_id}")
async def delete_report(report_id: str) -> dict:
    deleted = store.delete_report(report_id)
    if deleted is None:
        raise HTTPException(status_code=404, detail="Pothole report not found.")
    return {
        "status": "ok",
        "deleted_report_id": report_id,
        "message": "Pothole report deleted successfully.",
    }


@app.get("/api/geojson")
async def geojson() -> dict:
    return store.to_geojson()


@app.get("/api/uploads/{upload_key:path}")
async def upload_asset(upload_key: str) -> Response:
    try:
        payload = store.load_upload_bytes(upload_key)
    except FileNotFoundError as error:
        raise HTTPException(status_code=404, detail=str(error)) from error
    return Response(content=payload, media_type=store.guess_upload_media_type(upload_key))


@app.get("/api/exports")
async def export_reports() -> dict:
    return store.export_reports()


@app.post("/api/reports/upload", response_model=UploadResponse)
async def upload_report(
    metadata: str = Form(...),
    photo: UploadFile = File(...),
) -> UploadResponse:
    try:
        upload_metadata = UploadMetadata.model_validate_json(metadata)
    except Exception as error:  # noqa: BLE001
        raise HTTPException(status_code=400, detail=f"Invalid metadata payload: {error}") from error

    file_bytes = await photo.read()
    if not file_bytes:
        raise HTTPException(status_code=400, detail="Uploaded photo was empty.")

    report = store.upsert_report(
        metadata=upload_metadata,
        original_filename=photo.filename or "upload.jpg",
        file_bytes=file_bytes,
        content_type=photo.content_type,
    )
    return UploadResponse(
        server_record_id=report["id"],
        synced_at=report.get("server_synced_at") or report.get("uploaded_at") or "",
        priority_label=report.get("priority_label", ""),
        severity_score=int(report.get("severity_score", 0)),
        message="Upload saved and the shared website dataset was re-analyzed in Python.",
    )
