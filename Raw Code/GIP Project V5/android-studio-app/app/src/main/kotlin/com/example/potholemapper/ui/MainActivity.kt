package com.example.potholemapper.ui

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.potholemapper.R
import com.example.potholemapper.data.DashboardSummary
import com.example.potholemapper.data.ExportResult
import com.example.potholemapper.data.PotholeRecord
import com.example.potholemapper.data.PotholeRepository
import com.example.potholemapper.databinding.ActivityMainBinding
import com.example.potholemapper.util.CameraPhotoManager
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker
import java.io.File

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: PotholeAdapter

    private val fusedLocationClient by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private val viewModel: PotholeViewModel by viewModels {
        PotholeViewModelFactory(PotholeRepository(applicationContext))
    }

    private var pendingPhotoFile: File? = null
    private var latestLocation: Location? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val cameraGranted = grants[Manifest.permission.CAMERA] == true
        val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (cameraGranted && (fineGranted || coarseGranted)) {
            refreshLocation(showMessage = false) { launchCameraCapture() }
        } else {
            binding.statusText.text = getString(R.string.permission_denied_message)
        }
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val photoFile = pendingPhotoFile
        if (!success || photoFile == null) {
            binding.statusText.text = getString(R.string.capture_cancelled)
            pendingPhotoFile = null
            return@registerForActivityResult
        }

        refreshLocation(showMessage = false) {
            val location = latestLocation
            if (location == null) {
                binding.statusText.text = getString(R.string.location_unavailable)
                pendingPhotoFile = null
                return@refreshLocation
            }
            viewModel.saveReport(photoFile, location, binding.notesInput.text?.toString().orEmpty())
            binding.notesInput.setText("")
            pendingPhotoFile = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupList()
        setupMap()
        bindButtons()
        observeState()
        viewModel.loadAnalysis()
        refreshLocation(showMessage = true)
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
    }

    override fun onPause() {
        binding.mapView.onPause()
        super.onPause()
    }

    private fun setupList() {
        adapter = PotholeAdapter(
            onSelect = { report ->
                viewModel.selectReport(report.id)
                focusReport(report)
                showDetailsDialog(report)
            },
            onDelete = { report -> confirmDelete(report) }
        )
        binding.reportList.layoutManager = LinearLayoutManager(this)
        binding.reportList.adapter = adapter
    }

    private fun setupMap() {
        binding.mapView.setTileSource(TileSourceFactory.MAPNIK)
        binding.mapView.setMultiTouchControls(true)
        binding.mapView.setUseDataConnection(true)
        binding.mapView.isTilesScaledToDpi = true
        binding.mapView.controller.setZoom(15.0)
        binding.mapView.controller.setCenter(GeoPoint(DEFAULT_LATITUDE, DEFAULT_LONGITUDE))
    }

    private fun bindButtons() {
        binding.captureButton.setOnClickListener {
            if (hasRequiredPermissions()) {
                refreshLocation(showMessage = false) { launchCameraCapture() }
            } else {
                requestRuntimePermissions()
            }
        }
        binding.refreshLocationButton.setOnClickListener {
            refreshLocation(showMessage = true)
        }
        binding.exportButton.setOnClickListener {
            viewModel.exportReports()
        }
        binding.saveServerUrlButton.setOnClickListener {
            viewModel.saveServerBaseUrl(binding.serverUrlInput.text?.toString().orEmpty())
        }
        binding.syncReportsButton.setOnClickListener {
            viewModel.syncPendingReports(binding.serverUrlInput.text?.toString().orEmpty())
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            viewModel.uiState.collectLatest { state ->
                adapter.submitList(state.reports)
                binding.statusText.text = state.message
                binding.reportCountText.text = resources.getQuantityString(
                    R.plurals.report_count,
                    state.reports.size,
                    state.reports.size
                )
                if (!binding.serverUrlInput.hasFocus()) {
                    val currentInput = binding.serverUrlInput.text?.toString().orEmpty()
                    if (currentInput != state.serverBaseUrl) {
                        binding.serverUrlInput.setText(state.serverBaseUrl)
                        binding.serverUrlInput.setSelection(binding.serverUrlInput.text?.length ?: 0)
                    }
                }
                bindDashboard(state.dashboard)
                bindSyncSection(
                    serverBaseUrl = state.serverBaseUrl,
                    pendingSyncCount = state.pendingSyncCount,
                    syncedCount = state.syncedCount,
                    failedSyncCount = state.failedSyncCount
                )
                renderMarkers(state.reports)
                binding.captureButton.isEnabled = !state.isSaving
                binding.exportButton.isEnabled = state.reports.isNotEmpty()
                binding.syncReportsButton.isEnabled = !state.isSaving && !state.isSyncing && state.reports.isNotEmpty()
                binding.saveServerUrlButton.isEnabled = !state.isSyncing
                state.lastExport?.let {
                    showExportDialog(it)
                    viewModel.clearLastExport()
                }
            }
        }
    }

    private fun bindDashboard(dashboard: DashboardSummary) {
        binding.dashboardSummaryText.text = getString(
            R.string.dashboard_summary_format,
            dashboard.totalReports,
            dashboard.criticalReports,
            dashboard.urgentReports,
            dashboard.duplicateReports,
            dashboard.hotspotReports,
            dashboard.newReportsLast7Days
        )
        binding.roadBreakdownText.text = if (dashboard.roadTypeCounts.isEmpty()) {
            getString(R.string.dashboard_road_breakdown_empty)
        } else {
            dashboard.roadTypeCounts.joinToString(separator = "\n") {
                "${it.roadType}: ${it.count}"
            }
        }
        binding.topRiskRoadsText.text = if (dashboard.topRiskRoads.isEmpty()) {
            getString(R.string.dashboard_top_roads_empty)
        } else {
            dashboard.topRiskRoads.joinToString(separator = "\n") {
                "${it.roadLabel} (${it.roadType}) - ${it.reportCount} reports, avg severity ${it.averageSeverity}"
            }
        }
    }

    private fun bindSyncSection(
        serverBaseUrl: String,
        pendingSyncCount: Int,
        syncedCount: Int,
        failedSyncCount: Int
    ) {
        binding.syncStatusText.text = getString(
            R.string.sync_status_format,
            if (serverBaseUrl.isBlank()) getString(R.string.sync_server_not_configured) else serverBaseUrl,
            pendingSyncCount,
            syncedCount,
            failedSyncCount
        )
    }

    private fun renderMarkers(reports: List<PotholeRecord>) {
        binding.mapView.overlays.removeAll { it is Marker }
        reports.forEach { report ->
            val marker = Marker(binding.mapView).apply {
                position = GeoPoint(report.latitude, report.longitude)
                title = "${report.priorityLabel} | ${report.roadType}"
                subDescription = "${report.displayRoadLabel} | severity ${report.severityScore} | ${report.syncStateLabel}"
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                relatedObject = report
                setOnMarkerClickListener { selectedMarker, _ ->
                    (selectedMarker.relatedObject as? PotholeRecord)?.let {
                        viewModel.selectReport(it.id)
                        focusReport(it)
                        showDetailsDialog(it)
                    }
                    true
                }
            }
            binding.mapView.overlays.add(marker)
        }
        binding.mapView.invalidate()
    }

    private fun focusReport(report: PotholeRecord) {
        binding.mapView.controller.animateTo(GeoPoint(report.latitude, report.longitude))
        binding.mapView.controller.setZoom(18.0)
    }

    private fun refreshLocation(showMessage: Boolean, onReady: (() -> Unit)? = null) {
        if (!hasLocationPermission()) {
            if (showMessage) {
                binding.locationText.text = getString(R.string.location_permission_needed)
            }
            onReady?.invoke()
            return
        }

        if (showMessage) {
            binding.statusText.text = getString(R.string.location_refreshing)
        }

        fusedLocationClient.getCurrentLocation(
            Priority.PRIORITY_HIGH_ACCURACY,
            CancellationTokenSource().token
        ).addOnSuccessListener { location ->
            latestLocation = location
            if (location != null) {
                binding.locationText.text = getString(
                    R.string.current_location_format,
                    location.latitude,
                    location.longitude,
                    location.accuracy
                )
                if (adapter.currentList.isEmpty()) {
                    binding.mapView.controller.setCenter(GeoPoint(location.latitude, location.longitude))
                }
            } else if (showMessage) {
                binding.locationText.text = getString(R.string.location_unavailable)
            }
            onReady?.invoke()
        }.addOnFailureListener {
            if (showMessage) {
                binding.locationText.text = getString(R.string.location_unavailable)
            }
            onReady?.invoke()
        }
    }

    private fun launchCameraCapture() {
        if (!hasRequiredPermissions()) {
            requestRuntimePermissions()
            return
        }
        val file = CameraPhotoManager.createPendingPhotoFile(this)
        val uri: Uri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            file
        )
        pendingPhotoFile = file
        takePictureLauncher.launch(uri)
    }

    private fun showDetailsDialog(report: PotholeRecord) {
        val view = layoutInflater.inflate(R.layout.dialog_pothole_details, null)
        view.findViewById<ImageView>(R.id.previewImage).setImageURI(Uri.fromFile(File(report.imagePath)))
        view.findViewById<TextView>(R.id.previewCoordinates).text =
            getString(R.string.coordinates_pair, report.latitudeText, report.longitudeText)
        view.findViewById<TextView>(R.id.previewAccuracy).text =
            getString(R.string.accuracy_format, report.accuracyMeters)
        view.findViewById<TextView>(R.id.previewTimestamp).text = report.capturedAt
        view.findViewById<TextView>(R.id.previewRoad).text =
            getString(
                R.string.preview_road_format,
                report.displayRoadLabel,
                report.roadType,
                report.roadDistanceMeters
            )
        view.findViewById<TextView>(R.id.previewSeverity).text =
            getString(R.string.preview_severity_format, report.severityLabel, report.severityScore)
        view.findViewById<TextView>(R.id.previewPriority).text =
            getString(R.string.preview_priority_format, report.priorityLabel, report.ageDays)
        view.findViewById<TextView>(R.id.previewDuplicates).text =
            getString(R.string.preview_duplicates_format, report.duplicateCount, report.possibleDuplicate)
        view.findViewById<TextView>(R.id.previewHotspot).text =
            getString(R.string.preview_hotspot_format, report.hotspotCount, report.nearIntersection)
        view.findViewById<TextView>(R.id.previewQuality).text =
            getString(R.string.preview_quality_format, report.dataQualityLabel, report.confidenceScore)
        view.findViewById<TextView>(R.id.previewSync).text =
            getString(
                R.string.preview_sync_format,
                report.syncStateLabel,
                report.serverRecordId ?: getString(R.string.not_available_label),
                report.syncedAt ?: getString(R.string.not_synced_yet_label),
                report.lastSyncError?.ifBlank { getString(R.string.no_sync_error) } ?: getString(R.string.no_sync_error)
            )
        view.findViewById<TextView>(R.id.previewNotes).text =
            if (report.notes.isBlank()) getString(R.string.no_notes) else report.notes
        view.findViewById<TextView>(R.id.previewTags).text =
            report.smartTags.joinToString(separator = ", ").ifBlank { getString(R.string.no_tags) }
        view.findViewById<TextView>(R.id.previewReasons).text =
            report.decisionReasons.joinToString(separator = "\n").ifBlank { getString(R.string.no_reasons) }

        AlertDialog.Builder(this)
            .setTitle(R.string.details_title)
            .setView(view)
            .setPositiveButton(R.string.close_action, null)
            .setNegativeButton(R.string.delete_action) { _, _ -> confirmDelete(report) }
            .show()
    }

    private fun showExportDialog(exportResult: ExportResult) {
        AlertDialog.Builder(this)
            .setTitle(R.string.export_complete_title)
            .setMessage(
                getString(
                    R.string.export_complete_message,
                    exportResult.recordCount,
                    exportResult.csvPath,
                    exportResult.jsonPath,
                    exportResult.geoJsonPath
                )
            )
            .setPositiveButton(R.string.close_action, null)
            .show()
    }

    private fun confirmDelete(report: PotholeRecord) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_title)
            .setMessage(getString(R.string.delete_message, report.id.take(8)))
            .setPositiveButton(R.string.delete_action) { _, _ -> viewModel.deleteReport(report) }
            .setNegativeButton(R.string.cancel_action, null)
            .show()
    }

    private fun hasRequiredPermissions(): Boolean {
        val cameraGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        return cameraGranted && hasLocationPermission()
    }

    private fun hasLocationPermission(): Boolean {
        val fineGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fineGranted || coarseGranted
    }

    private fun requestRuntimePermissions() {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.CAMERA,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    companion object {
        private const val DEFAULT_LATITUDE = -22.5609
        private const val DEFAULT_LONGITUDE = 17.0658
    }
}
