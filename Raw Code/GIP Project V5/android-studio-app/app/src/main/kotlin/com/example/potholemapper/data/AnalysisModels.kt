package com.example.potholemapper.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AnalysisSnapshot(
    val reports: List<PotholeRecord> = emptyList(),
    val dashboard: DashboardSummary = DashboardSummary()
)

data class SyncSettings(
    val serverBaseUrl: String = "",
    val deviceInstallId: String = ""
)

data class SyncSummary(
    val attemptedCount: Int,
    val uploadedCount: Int,
    val failedCount: Int,
    val snapshot: AnalysisSnapshot,
    val serverBaseUrl: String
)

@Serializable
data class ClientAnalysisSummary(
    @SerialName("road_name") val roadName: String,
    @SerialName("road_type") val roadType: String,
    @SerialName("severity_score") val severityScore: Int,
    @SerialName("severity_label") val severityLabel: String,
    @SerialName("priority_label") val priorityLabel: String,
    @SerialName("duplicate_count") val duplicateCount: Int,
    @SerialName("hotspot_count") val hotspotCount: Int,
    @SerialName("confidence_score") val confidenceScore: Int,
    @SerialName("smart_tags") val smartTags: List<String>
)

@Serializable
data class ServerUploadMetadata(
    @SerialName("local_report_id") val localReportId: String,
    @SerialName("device_install_id") val deviceInstallId: String,
    @SerialName("captured_at") val capturedAt: String,
    val latitude: Double,
    val longitude: Double,
    @SerialName("accuracy_meters") val accuracyMeters: Float,
    val notes: String,
    @SerialName("created_at_epoch") val createdAtEpoch: Long,
    val status: String,
    @SerialName("client_analysis") val clientAnalysis: ClientAnalysisSummary
)

@Serializable
data class ServerUploadResponse(
    @SerialName("server_record_id") val serverRecordId: String,
    @SerialName("synced_at") val syncedAt: String,
    @SerialName("priority_label") val priorityLabel: String = "",
    @SerialName("severity_score") val severityScore: Int = 0,
    val message: String = ""
)

@Serializable
data class DashboardSummary(
    @SerialName("total_reports") val totalReports: Int = 0,
    @SerialName("duplicate_reports") val duplicateReports: Int = 0,
    @SerialName("hotspot_reports") val hotspotReports: Int = 0,
    @SerialName("critical_reports") val criticalReports: Int = 0,
    @SerialName("urgent_reports") val urgentReports: Int = 0,
    @SerialName("high_priority_reports") val highPriorityReports: Int = 0,
    @SerialName("unresolved_reports") val unresolvedReports: Int = 0,
    @SerialName("average_severity_score") val averageSeverityScore: Int = 0,
    @SerialName("new_reports_last_7_days") val newReportsLast7Days: Int = 0,
    @SerialName("road_type_counts") val roadTypeCounts: List<RoadTypeCount> = emptyList(),
    @SerialName("top_risk_roads") val topRiskRoads: List<TopRiskRoad> = emptyList(),
    @SerialName("daily_trend") val dailyTrend: List<TimeBucketStat> = emptyList()
)

@Serializable
data class RoadTypeCount(
    @SerialName("road_type") val roadType: String,
    val count: Int
)

@Serializable
data class TopRiskRoad(
    @SerialName("road_label") val roadLabel: String,
    @SerialName("road_type") val roadType: String,
    @SerialName("report_count") val reportCount: Int,
    @SerialName("average_severity") val averageSeverity: Int
)

@Serializable
data class TimeBucketStat(
    val label: String,
    val count: Int
)

@Serializable
data class ExportResult(
    @SerialName("csv_path") val csvPath: String,
    @SerialName("json_path") val jsonPath: String,
    @SerialName("geojson_path") val geoJsonPath: String,
    @SerialName("record_count") val recordCount: Int,
    @SerialName("exported_at") val exportedAt: String
)
