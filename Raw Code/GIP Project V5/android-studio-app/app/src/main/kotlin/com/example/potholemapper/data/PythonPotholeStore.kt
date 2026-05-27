package com.example.potholemapper.data

import android.content.Context
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import kotlinx.serialization.json.Json
import java.io.File

class PythonPotholeStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val module = Python.getInstance().getModule("pothole_core")
    private val dataDirectory = File(context.filesDir, "pothole_data").apply { mkdirs() }
    private val exportDirectory = File(context.filesDir, "exports").apply { mkdirs() }
    private val databaseFile = File(dataDirectory, "reports.json").apply {
        if (!exists()) writeText("[]")
    }

    fun loadAnalysis(): AnalysisSnapshot {
        val payload = module.callAttr("load_analysis", databaseFile.absolutePath).toSafeString("{}")
        return json.decodeFromString(AnalysisSnapshot.serializer(), payload)
    }

    fun addReport(
        id: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float,
        capturedAt: String,
        imagePath: String,
        notes: String,
        deviceInstallId: String
    ): PotholeRecord {
        val roadDirectory = RoadDataInstaller.ensureInstalled(context)
        val payload = module.callAttr(
            "add_report",
            databaseFile.absolutePath,
            roadDirectory.absolutePath,
            id,
            latitude,
            longitude,
            accuracyMeters.toDouble(),
            capturedAt,
            imagePath,
            notes,
            deviceInstallId
        ).toSafeString("{}")
        return json.decodeFromString(PotholeRecord.serializer(), payload)
    }

    fun updateSyncState(
        id: String,
        syncState: String,
        serverRecordId: String?,
        syncedAt: String?,
        lastSyncError: String?
    ) {
        module.callAttr(
            "update_sync_state",
            databaseFile.absolutePath,
            id,
            syncState,
            serverRecordId ?: "",
            syncedAt ?: "",
            lastSyncError ?: ""
        )
    }

    fun deleteReport(id: String) {
        module.callAttr("delete_report", databaseFile.absolutePath, id)
    }

    fun exportReports(): ExportResult {
        val payload = module.callAttr(
            "export_reports",
            databaseFile.absolutePath,
            exportDirectory.absolutePath
        ).toSafeString("{}")
        return json.decodeFromString(ExportResult.serializer(), payload)
    }

    private fun PyObject?.toSafeString(defaultValue: String): String = this?.toString() ?: defaultValue
}
