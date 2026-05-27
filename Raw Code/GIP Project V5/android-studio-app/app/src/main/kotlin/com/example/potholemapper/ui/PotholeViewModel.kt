package com.example.potholemapper.ui

import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.potholemapper.data.AnalysisSnapshot
import com.example.potholemapper.data.DashboardSummary
import com.example.potholemapper.data.ExportResult
import com.example.potholemapper.data.PotholeRecord
import com.example.potholemapper.data.PotholeRepository
import com.example.potholemapper.data.SyncSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class PotholeUiState(
    val reports: List<PotholeRecord> = emptyList(),
    val dashboard: DashboardSummary = DashboardSummary(),
    val isSaving: Boolean = false,
    val isSyncing: Boolean = false,
    val message: String = "Capture a pothole to begin.",
    val selectedReportId: String? = null,
    val lastExport: ExportResult? = null,
    val serverBaseUrl: String = "",
    val pendingSyncCount: Int = 0,
    val syncedCount: Int = 0,
    val failedSyncCount: Int = 0
)

class PotholeViewModel(
    private val repository: PotholeRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(PotholeUiState())
    val uiState: StateFlow<PotholeUiState> = _uiState.asStateFlow()

    fun loadAnalysis() {
        viewModelScope.launch {
            runCatching {
                Pair(repository.loadAnalysis(), repository.loadSyncSettings())
            }.onSuccess { (snapshot, settings) ->
                applySnapshot(
                    snapshot = snapshot,
                    message = if (snapshot.reports.isEmpty()) {
                        "No potholes saved yet."
                    } else {
                        "Loaded ${snapshot.reports.size} analyzed pothole reports."
                    },
                    serverBaseUrl = settings.serverBaseUrl,
                    isSaving = false,
                    isSyncing = false
                )
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    isSyncing = false,
                    message = error.localizedMessage ?: "Unable to load pothole analysis."
                )
            }
        }
    }

    fun selectReport(reportId: String?) {
        _uiState.value = _uiState.value.copy(selectedReportId = reportId)
    }

    fun saveServerBaseUrl(serverBaseUrl: String) {
        viewModelScope.launch {
            runCatching { repository.saveServerBaseUrl(serverBaseUrl) }
                .onSuccess { settings ->
                    _uiState.value = _uiState.value.copy(
                        serverBaseUrl = settings.serverBaseUrl,
                        message = if (settings.serverBaseUrl.isBlank()) {
                            "Website sync URL cleared. Local pothole collection still works offline."
                        } else {
                            "Website sync URL saved. You can now upload pending potholes to the website."
                        }
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        message = error.localizedMessage ?: "Unable to save the website URL."
                    )
                }
        }
    }

    fun saveReport(photoFile: File, location: Location, notes: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSaving = true,
                message = "Saving pothole and running Python GIS analysis. The first report may take longer while the Namibia road layer is prepared."
            )
            runCatching {
                repository.saveReport(photoFile, location, notes)
            }.onSuccess { snapshot ->
                applySnapshot(
                    snapshot = snapshot,
                    message = "Pothole saved locally. It is now pending website sync until you upload it.",
                    isSaving = false,
                    isSyncing = false
                )
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    message = error.localizedMessage ?: "Unable to save pothole."
                )
            }
        }
    }

    fun syncPendingReports(serverBaseUrl: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSyncing = true,
                message = "Uploading pending potholes to the website and waiting for shared Python analysis..."
            )
            runCatching {
                repository.syncPendingReports(serverBaseUrl)
            }.onSuccess { summary ->
                applySnapshot(
                    snapshot = summary.snapshot,
                    message = syncMessage(summary),
                    serverBaseUrl = summary.serverBaseUrl,
                    isSaving = false,
                    isSyncing = false
                )
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    isSyncing = false,
                    message = error.localizedMessage ?: "Unable to sync potholes to the website."
                )
            }
        }
    }

    fun deleteReport(report: PotholeRecord) {
        viewModelScope.launch {
            runCatching {
                repository.deleteReport(report)
            }.onSuccess { snapshot ->
                applySnapshot(snapshot, "Pothole deleted locally and analytics refreshed.")
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    message = error.localizedMessage ?: "Unable to delete pothole."
                )
            }
        }
    }

    fun exportReports() {
        viewModelScope.launch {
            runCatching {
                repository.exportReports()
            }.onSuccess { export ->
                _uiState.value = _uiState.value.copy(
                    lastExport = export,
                    message = "Exports created: CSV, JSON, and GeoJSON."
                )
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    message = error.localizedMessage ?: "Unable to export pothole reports."
                )
            }
        }
    }

    fun clearLastExport() {
        _uiState.value = _uiState.value.copy(lastExport = null)
    }

    private fun applySnapshot(
        snapshot: AnalysisSnapshot,
        message: String,
        serverBaseUrl: String = _uiState.value.serverBaseUrl,
        isSaving: Boolean = false,
        isSyncing: Boolean = false
    ) {
        val pendingSyncCount = snapshot.reports.count { it.syncState.lowercase() != "synced" }
        val syncedCount = snapshot.reports.count { it.syncState.lowercase() == "synced" }
        val failedCount = snapshot.reports.count { it.syncState.lowercase() == "failed" }
        _uiState.value = _uiState.value.copy(
            reports = snapshot.reports,
            dashboard = snapshot.dashboard,
            isSaving = isSaving,
            isSyncing = isSyncing,
            selectedReportId = snapshot.reports.firstOrNull()?.id,
            message = message,
            serverBaseUrl = serverBaseUrl,
            pendingSyncCount = pendingSyncCount,
            syncedCount = syncedCount,
            failedSyncCount = failedCount
        )
    }

    private fun syncMessage(summary: SyncSummary): String {
        if (summary.attemptedCount == 0) {
            return "No pending potholes needed syncing."
        }
        return if (summary.failedCount == 0) {
            "Uploaded ${summary.uploadedCount} potholes to the website. The shared website dataset has been re-analyzed in Python."
        } else {
            "Uploaded ${summary.uploadedCount} potholes, but ${summary.failedCount} failed. Local records remain safe and can be retried later."
        }
    }
}
