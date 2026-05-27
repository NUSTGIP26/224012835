package com.example.potholemapper.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PotholeRecord(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    @SerialName("latitude_text") val latitudeText: String,
    @SerialName("longitude_text") val longitudeText: String,
    @SerialName("captured_at") val capturedAt: String,
    @SerialName("accuracy_meters") val accuracyMeters: Float,
    @SerialName("image_path") val imagePath: String,
    val notes: String = "",
    @SerialName("created_at_epoch") val createdAtEpoch: Long,
    @SerialName("road_name") val roadName: String = "Unnamed road",
    @SerialName("road_type") val roadType: String = "unknown",
    @SerialName("road_surface") val roadSurface: String = "unknown",
    @SerialName("road_lanes") val roadLanes: String = "unknown",
    @SerialName("road_osm_id") val roadOsmId: String = "",
    @SerialName("road_distance_meters") val roadDistanceMeters: Double = 0.0,
    @SerialName("near_intersection") val nearIntersection: Boolean = false,
    @SerialName("duplicate_count") val duplicateCount: Int = 0,
    @SerialName("possible_duplicate") val possibleDuplicate: Boolean = false,
    @SerialName("hotspot_id") val hotspotId: String? = null,
    @SerialName("hotspot_count") val hotspotCount: Int = 0,
    @SerialName("severity_score") val severityScore: Int = 0,
    @SerialName("severity_label") val severityLabel: String = "Unrated",
    @SerialName("priority_rank") val priorityRank: Int = 1,
    @SerialName("priority_label") val priorityLabel: String = "Low",
    @SerialName("age_days") val ageDays: Int = 0,
    val status: String = "reported",
    @SerialName("confidence_score") val confidenceScore: Int = 0,
    @SerialName("data_quality_label") val dataQualityLabel: String = "Unknown",
    @SerialName("smart_tags") val smartTags: List<String> = emptyList(),
    @SerialName("decision_reasons") val decisionReasons: List<String> = emptyList(),
    @SerialName("validation_flags") val validationFlags: List<String> = emptyList(),
    @SerialName("device_install_id") val deviceInstallId: String = "",
    @SerialName("sync_state") val syncState: String = "pending",
    @SerialName("server_record_id") val serverRecordId: String? = null,
    @SerialName("synced_at") val syncedAt: String? = null,
    @SerialName("last_sync_error") val lastSyncError: String? = null
) {
    val displayRoadLabel: String
        get() = if (roadName.isBlank() || roadName == "Unnamed road") {
            roadType.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        } else {
            roadName
        }

    val syncStateLabel: String
        get() = when (syncState.lowercase()) {
            "synced" -> "Synced"
            "failed" -> "Sync failed"
            else -> "Pending sync"
        }
}
