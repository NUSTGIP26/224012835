package com.example.potholemapper.data

import android.content.Context
import android.location.Location
import com.example.potholemapper.util.CameraPhotoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

class PotholeRepository(context: Context) {
    private val appContext = context.applicationContext
    private val pythonStore = PythonPotholeStore(appContext)
    private val syncSettingsStore = SyncSettingsStore(appContext)
    private val serverSyncClient = ServerSyncClient()
    private val displayFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        .withZone(ZoneId.systemDefault())

    suspend fun loadAnalysis(): AnalysisSnapshot = withContext(Dispatchers.IO) {
        pythonStore.loadAnalysis()
    }

    suspend fun loadSyncSettings(): SyncSettings = withContext(Dispatchers.IO) {
        syncSettingsStore.load()
    }

    suspend fun saveServerBaseUrl(serverBaseUrl: String): SyncSettings = withContext(Dispatchers.IO) {
        syncSettingsStore.saveServerBaseUrl(serverBaseUrl)
        syncSettingsStore.load()
    }

    suspend fun saveReport(
        photoFile: File,
        location: Location,
        notes: String
    ): AnalysisSnapshot = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val capturedAt = displayFormatter.format(Instant.now())
        val permanentPhoto = CameraPhotoManager.promoteCapturedPhoto(appContext, photoFile, id)
        val deviceInstallId = syncSettingsStore.load().deviceInstallId
        pythonStore.addReport(
            id = id,
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = location.accuracy,
            capturedAt = capturedAt,
            imagePath = permanentPhoto.absolutePath,
            notes = notes.trim(),
            deviceInstallId = deviceInstallId
        )
        pythonStore.loadAnalysis()
    }

    suspend fun deleteReport(report: PotholeRecord): AnalysisSnapshot = withContext(Dispatchers.IO) {
        pythonStore.deleteReport(report.id)
        val imageFile = File(report.imagePath)
        if (imageFile.exists()) {
            imageFile.delete()
        }
        pythonStore.loadAnalysis()
    }

    suspend fun exportReports(): ExportResult = withContext(Dispatchers.IO) {
        pythonStore.exportReports()
    }

    suspend fun syncPendingReports(serverBaseUrl: String): SyncSummary = withContext(Dispatchers.IO) {
        val savedSettings = saveServerBaseUrl(serverBaseUrl)
        if (savedSettings.serverBaseUrl.isBlank()) {
            throw IllegalArgumentException("Set the website URL first before syncing.")
        }

        val snapshot = pythonStore.loadAnalysis()
        val pendingReports = snapshot.reports.filter { it.syncState.lowercase() != "synced" }
        if (pendingReports.isEmpty()) {
            return@withContext SyncSummary(
                attemptedCount = 0,
                uploadedCount = 0,
                failedCount = 0,
                snapshot = snapshot,
                serverBaseUrl = savedSettings.serverBaseUrl
            )
        }

        var uploadedCount = 0
        var failedCount = 0

        pendingReports.forEach { report ->
            runCatching {
                serverSyncClient.uploadReport(
                    baseUrl = savedSettings.serverBaseUrl,
                    report = report,
                    deviceInstallId = savedSettings.deviceInstallId
                )
            }.onSuccess { response ->
                pythonStore.updateSyncState(
                    id = report.id,
                    syncState = "synced",
                    serverRecordId = response.serverRecordId,
                    syncedAt = response.syncedAt,
                    lastSyncError = ""
                )
                uploadedCount += 1
            }.onFailure { error ->
                pythonStore.updateSyncState(
                    id = report.id,
                    syncState = "failed",
                    serverRecordId = report.serverRecordId,
                    syncedAt = report.syncedAt,
                    lastSyncError = (error.localizedMessage ?: "Sync failed").take(200)
                )
                failedCount += 1
            }
        }

        SyncSummary(
            attemptedCount = pendingReports.size,
            uploadedCount = uploadedCount,
            failedCount = failedCount,
            snapshot = pythonStore.loadAnalysis(),
            serverBaseUrl = savedSettings.serverBaseUrl
        )
    }
}
