const state = {
    reports: [],
    dashboard: null,
    map: null,
    markerLayer: null,
    markerById: new Map(),
    isDeleting: false,
};

document.addEventListener("DOMContentLoaded", async () => {
    initialiseMap();
    wireToolbar();
    await refreshData();
});

function initialiseMap() {
    state.map = L.map("map", {
        zoomControl: true,
    }).setView([-22.5609, 17.0658], 6);

    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
        maxZoom: 19,
        attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(state.map);

    state.markerLayer = L.layerGroup().addTo(state.map);
}

function wireToolbar() {
    document.getElementById("priorityFilter").addEventListener("change", renderAll);
    document.getElementById("roadTypeFilter").addEventListener("change", renderAll);
    document.getElementById("searchInput").addEventListener("input", renderAll);
    document.getElementById("refreshButton").addEventListener("click", refreshData);
}

async function refreshData() {
    setDatasetStatus("Refreshing shared pothole dataset...");
    try {
        const [dashboardResponse, reportsResponse] = await Promise.all([
            fetch("/api/dashboard"),
            fetch("/api/reports"),
        ]);

        if (!dashboardResponse.ok || !reportsResponse.ok) {
            throw new Error("The website could not load the shared pothole dataset.");
        }

        state.dashboard = await dashboardResponse.json();
        state.reports = await reportsResponse.json();
        populateFilters(state.reports);
        renderAll();
        setDatasetStatus(`Loaded ${state.reports.length} synced potholes from the shared website dataset.`);
    } catch (error) {
        console.error(error);
        setDatasetStatus(error.message || "Unable to load the website dataset.");
    }
}

function populateFilters(reports) {
    const priorityFilter = document.getElementById("priorityFilter");
    const roadTypeFilter = document.getElementById("roadTypeFilter");

    fillSelect(priorityFilter, ["all", ...uniqueSorted(reports.map((report) => report.priority_label || "Unknown"))], "All priorities");
    fillSelect(roadTypeFilter, ["all", ...uniqueSorted(reports.map((report) => report.road_type || "unknown"))], "All road types");
}

function fillSelect(select, values, allLabel) {
    const currentValue = select.value || "all";
    select.innerHTML = "";
    values.forEach((value, index) => {
        const option = document.createElement("option");
        option.value = value;
        option.textContent = index === 0 ? allLabel : value;
        select.appendChild(option);
    });
    select.value = values.includes(currentValue) ? currentValue : "all";
}

function renderAll() {
    renderDashboard(state.dashboard);
    const filteredReports = filterReports(state.reports);
    renderMarkers(filteredReports);
    renderReportList(filteredReports);
    renderTopRoads(state.dashboard?.top_risk_roads || []);
}

function renderDashboard(dashboard) {
    document.getElementById("statTotal").textContent = dashboard?.total_reports ?? 0;
    document.getElementById("statCritical").textContent = dashboard?.critical_reports ?? 0;
    document.getElementById("statUrgent").textContent = dashboard?.urgent_reports ?? 0;
    document.getElementById("statHotspots").textContent = dashboard?.hotspot_reports ?? 0;
}

function filterReports(reports) {
    const priorityValue = document.getElementById("priorityFilter").value;
    const roadTypeValue = document.getElementById("roadTypeFilter").value;
    const searchValue = document.getElementById("searchInput").value.trim().toLowerCase();

    return reports.filter((report) => {
        const matchesPriority = priorityValue === "all" || (report.priority_label || "") === priorityValue;
        const matchesRoadType = roadTypeValue === "all" || (report.road_type || "") === roadTypeValue;
        const searchableText = [
            report.road_name,
            report.road_type,
            report.notes,
            report.priority_label,
        ]
            .filter(Boolean)
            .join(" ")
            .toLowerCase();
        const matchesSearch = !searchValue || searchableText.includes(searchValue);
        return matchesPriority && matchesRoadType && matchesSearch;
    });
}

function renderMarkers(reports) {
    state.markerLayer.clearLayers();
    state.markerById.clear();

    if (!reports.length) {
        return;
    }

    const bounds = [];
    reports.forEach((report) => {
        const marker = L.marker([report.latitude, report.longitude]);
        marker.bindPopup(buildPopup(report));
        marker.addTo(state.markerLayer);
        state.markerById.set(report.id, marker);
        bounds.push([report.latitude, report.longitude]);
    });

    if (bounds.length === 1) {
        state.map.setView(bounds[0], 15);
    } else {
        state.map.fitBounds(bounds, { padding: [32, 32] });
    }
}

function renderReportList(reports) {
    const reportList = document.getElementById("reportList");
    reportList.innerHTML = "";

    if (!reports.length) {
        reportList.textContent = "No reports match the current filters.";
        reportList.classList.add("empty-state");
        return;
    }

    reportList.classList.remove("empty-state");
    reports.forEach((report) => {
        const card = document.createElement("article");
        card.className = "report-row";
        const deleteDisabled = state.isDeleting ? "disabled" : "";
        card.innerHTML = `
            <strong>${escapeHtml(report.road_name || report.road_type || "Unnamed road")}</strong>
            <span>${escapeHtml(report.priority_label || "Unknown")} priority | Severity ${report.severity_score ?? 0}</span>
            <span>${escapeHtml(report.captured_at || "Unknown time")} | ${escapeHtml(report.road_type || "unknown")}</span>
            <div class="report-meta">
                <span class="pill ${priorityClass(report.priority_label)}">${escapeHtml(report.priority_label || "Unknown")}</span>
                <span class="pill">${escapeHtml(report.road_type || "unknown")}</span>
                <span class="pill">Hotspot ${report.hotspot_count ?? 0}</span>
            </div>
            <div class="report-actions">
                <button class="delete-button" type="button" data-report-id="${escapeHtml(report.id)}" ${deleteDisabled}>Delete</button>
            </div>
            ${report.image_url ? `<img class="report-image" src="${report.image_url}" alt="Pothole photo for ${escapeHtml(report.road_name || report.id)}">` : ""}
        `;
        card.addEventListener("click", () => focusReport(report.id));
        const deleteButton = card.querySelector(".delete-button");
        deleteButton?.addEventListener("click", async (event) => {
            event.stopPropagation();
            await deleteReport(report);
        });
        reportList.appendChild(card);
    });
}

function renderTopRoads(topRoads) {
    const topRoadsContainer = document.getElementById("topRoads");
    topRoadsContainer.innerHTML = "";

    if (!topRoads.length) {
        topRoadsContainer.textContent = "No road-level hotspot patterns are available yet.";
        topRoadsContainer.classList.add("empty-state");
        return;
    }

    topRoadsContainer.classList.remove("empty-state");
    topRoads.forEach((road) => {
        const row = document.createElement("article");
        row.className = "road-row";
        row.innerHTML = `
            <strong>${escapeHtml(road.road_label || "Unnamed road")}</strong>
            <span>${escapeHtml(road.road_type || "unknown")} | ${road.report_count ?? 0} reports</span>
            <span>Average severity ${road.average_severity ?? 0}</span>
        `;
        topRoadsContainer.appendChild(row);
    });
}

function buildPopup(report) {
    return `
        <div class="popup-card">
            <h3>${escapeHtml(report.road_name || report.road_type || "Unnamed road")}</h3>
            <p><strong>Priority:</strong> ${escapeHtml(report.priority_label || "Unknown")}</p>
            <p><strong>Severity:</strong> ${report.severity_score ?? 0} (${escapeHtml(report.severity_label || "Unknown")})</p>
            <p><strong>Road type:</strong> ${escapeHtml(report.road_type || "unknown")}</p>
            <p><strong>Reported:</strong> ${escapeHtml(report.captured_at || "Unknown")}</p>
            <p><strong>Duplicates:</strong> ${report.duplicate_count ?? 0} | <strong>Hotspot:</strong> ${report.hotspot_count ?? 0}</p>
            ${report.notes ? `<p><strong>Notes:</strong> ${escapeHtml(report.notes)}</p>` : ""}
            ${report.image_url ? `<img class="report-image" src="${report.image_url}" alt="Pothole photo">` : ""}
        </div>
    `;
}

function focusReport(reportId) {
    const report = state.reports.find((item) => item.id === reportId);
    const marker = state.markerById.get(reportId);
    if (!report || !marker) {
        return;
    }
    state.map.setView([report.latitude, report.longitude], 17, { animate: true });
    marker.openPopup();
}

function setDatasetStatus(message) {
    document.getElementById("datasetStatus").textContent = message;
}

function setActionStatus(message, isError = false) {
    const element = document.getElementById("actionStatus");
    element.textContent = message || "";
    element.classList.toggle("error-text", Boolean(message) && isError);
    element.classList.toggle("success-text", Boolean(message) && !isError);
}

async function deleteReport(report) {
    if (!report?.id || state.isDeleting) {
        return;
    }

    const reportLabel = report.road_name || report.road_type || report.id;
    const confirmed = window.confirm(`Delete pothole "${reportLabel}" from the website dashboard?`);
    if (!confirmed) {
        return;
    }

    state.isDeleting = true;
    setActionStatus(`Deleting ${reportLabel}...`);
    renderAll();

    try {
        const response = await fetch(`/api/reports/${encodeURIComponent(report.id)}`, {
            method: "DELETE",
        });
        const payload = await response.json().catch(() => ({}));
        if (!response.ok) {
            throw new Error(payload.detail || "Delete failed.");
        }
        setActionStatus(payload.message || "Pothole deleted from the website dashboard.");
        await refreshData();
    } catch (error) {
        console.error(error);
        setActionStatus(error.message || "Delete failed.", true);
    } finally {
        state.isDeleting = false;
        renderAll();
    }
}

function uniqueSorted(values) {
    return [...new Set(values.filter(Boolean))].sort((left, right) => left.localeCompare(right));
}

function escapeHtml(value) {
    return String(value)
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;")
        .replaceAll("'", "&#039;");
}

function priorityClass(label) {
    const value = (label || "").toLowerCase();
    if (value === "critical") return "critical";
    if (value === "urgent") return "urgent";
    return "";
}
