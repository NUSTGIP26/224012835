from pydantic import BaseModel, Field


class ClientAnalysisPayload(BaseModel):
    road_name: str = ""
    road_type: str = "unknown"
    severity_score: int = 0
    severity_label: str = ""
    priority_label: str = ""
    duplicate_count: int = 0
    hotspot_count: int = 0
    confidence_score: int = 0
    smart_tags: list[str] = []


class UploadMetadata(BaseModel):
    local_report_id: str = Field(..., min_length=1)
    device_install_id: str = Field(..., min_length=1)
    captured_at: str
    latitude: float
    longitude: float
    accuracy_meters: float = Field(..., gt=0)
    notes: str = ""
    created_at_epoch: int | None = None
    status: str = "reported"
    client_analysis: ClientAnalysisPayload | None = None


class UploadResponse(BaseModel):
    server_record_id: str
    synced_at: str
    priority_label: str
    severity_score: int
    message: str
