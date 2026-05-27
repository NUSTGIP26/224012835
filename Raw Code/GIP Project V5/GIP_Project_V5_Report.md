# Title

**Pothole Mapper V5: A Python-Driven GIS Mobile and Local Web System for Pothole Reporting, Road Matching, and Maintenance Prioritisation in Namibia**

# Executive Abstract

This project developed a GIS-based pothole reporting and prioritisation system consisting of an Android mobile application and a local web dashboard. The mobile application allows a user to capture a pothole photograph, obtain GPS coordinates, store the report locally, and synchronise it to a laptop-hosted website over a local area network. The main analytical component of the project is implemented in Python through Chaquopy on Android and through FastAPI on the web backend.

The system uses a Namibia road shapefile to match each pothole location to the nearest road segment and to extract the road category from the `highway` attribute. Python then performs automated spatial analysis, including nearest-road matching, duplicate detection, hotspot clustering, road-based severity scoring, priority ranking, validation, dashboard statistics, export generation, and deletion handling on the website. The final system demonstrates a practical GIS automation tool for field data collection and maintenance support, while meeting the requirement that Python forms the major part of the analytical development.

# Study/Project Background

Road surface deterioration is a common urban and transport management problem because potholes reduce traffic safety, damage vehicles, and increase maintenance costs. In many cases, pothole reporting is informal, slow, and not spatially organised, which makes it difficult for authorities to identify where defects are concentrated and which potholes should be repaired first.

This project addresses that problem by building a location-aware pothole reporting tool with a substantial GIS component. Instead of merely collecting photos and coordinates, the system performs automated spatial reasoning using the Namibia road network. Each pothole is linked to a specific road segment and road type, after which the system applies rule-based Python analysis to estimate severity and maintenance priority. The result is a more useful decision-support tool than a basic reporting form.

The developed solution is relevant to GIS programming because it integrates spatial data capture, spatial querying, topology-aware proximity analysis, geospatial classification, and local web-based data visualisation into one workflow. The project also demonstrates how mobile data collection can be connected to GIS analysis and local dashboard monitoring.

# Objectives and Justification of the Project

The main objective of the project was to develop a GIS-enabled pothole reporting system that automates the capture, storage, analysis, prioritisation, and display of pothole records.

The specific objectives were:

1. To develop an Android application for capturing pothole photographs, GPS coordinates, timestamps, and notes.
2. To use Python to match each pothole to the nearest road segment in a Namibia road shapefile.
3. To extract the road type from the `highway` field and use it as a key factor in pothole analysis.
4. To automate duplicate detection, hotspot clustering, severity scoring, and priority ranking.
5. To synchronise pothole records from the mobile application to a laptop-hosted web dashboard.
6. To provide dashboard summaries, map visualisation, deletion support, and export functionality for decision support.

The project is justified because potholes are a real spatial infrastructure management problem and their assessment depends strongly on location context. A pothole on a trunk or primary road has greater operational importance than one on a minor service road. Therefore, combining field data collection with GIS-based road matching and Python automation produces a more meaningful maintenance support tool than simple photo capture alone.

# Materials and Methods

## Study materials

The following materials and software components were used:

- Namibia roads shapefile stored in the `Road Data` folder.
- Android Studio for mobile application development.
- Kotlin for the Android user interface, camera workflow, GPS capture, and synchronisation logic.
- Python 3.13 through Chaquopy for mobile-side spatial analysis.
- FastAPI for the local web backend.
- HTML, CSS, and JavaScript for the web dashboard.
- osmdroid for map display in the Android application.
- PyShp for reading the shapefile.

## System architecture

The system has two cooperating components:

1. **Android mobile application**
   - Captures a pothole image.
   - Obtains device location and accuracy.
   - Stores reports locally on the phone.
   - Calls Python modules through Chaquopy for GIS analysis.
   - Displays potholes on a mobile map and in a ranked list.
   - Uploads reports to the local website backend over the same Wi-Fi network.

2. **Laptop-hosted web backend and dashboard**
   - Runs as a FastAPI application.
   - Receives uploaded pothole reports and photos.
   - Re-runs Python analysis on the shared dataset.
   - Displays all synced potholes on a dashboard map and report list.
   - Supports deletion of records through the website interface.

## Python analytical workflow

Python is the main analysis engine of the project. The mobile and website components both use Python modules to perform:

- nearest-road matching
- extraction of road name and road type
- duplicate detection within a spatial threshold
- hotspot clustering for nearby potholes
- validation and confidence scoring
- severity scoring
- priority ranking
- dashboard summary calculation
- export generation

The `road_network.py` module loads the Namibia road shapefile, reads the geometry and attributes, and builds a spatial grid index to reduce the number of candidate roads checked for each pothole. A pothole point is then matched to the closest road polyline using distance calculations. The matched feature provides:

- road name
- road type from the `highway` field
- surface type
- number of lanes
- road identifier

The `analysis_engine.py` module evaluates all pothole reports and applies rule-based logic. Duplicate detection is based on proximity between pothole points. Hotspots are identified by grouping nearby potholes into clusters. Severity is increased for major roads, repeated reports, hotspots, near-intersection locations, and unresolved aging. Priority labels such as `Critical`, `Urgent`, `High`, `Medium`, and `Low` are then assigned according to explicit decision rules.

## Python contribution

The project meets the Python requirement strongly. The current source code contains approximately:

- **Python:** 1,700 lines
- **Kotlin:** 1,163 lines

This means Python accounts for roughly **59%** of the main source-code footprint when comparing the Python analysis/backend components to the Kotlin Android components. More importantly, Python owns the main analytical logic of the system, while Kotlin mainly handles the Android user interface and device integration.

# Description of Results / Model Application

The final system successfully performs the intended pothole reporting workflow. On the mobile side, the user can capture a pothole image, collect coordinates, and save a local report. The application then runs Python analysis to determine the nearest road, derive the road type from the shapefile, estimate the report quality, detect whether the pothole is close to other existing reports, assign a severity score, and classify the pothole into a repair-priority category.

The project uses the Namibia road layer meaningfully. Each pothole is matched to the closest road segment and inherits the road information stored in that feature. In particular, the `highway` attribute is used to distinguish road classes such as `residential`, `tertiary`, `secondary`, `primary`, and `trunk`. These road classes influence the final severity and priority logic. For example, a pothole on a major road such as `trunk` or `primary` receives a higher weighting than a pothole on a minor local road.

The website backend also works correctly in the local network environment. After the Android application uploads a pothole to the laptop server, the pothole appears on the dashboard and map. The dashboard provides:

- total pothole count
- duplicate report count
- hotspot count
- high-priority and urgent pothole counts
- potholes by road type
- top-risk roads
- report list with images and metadata

The website also supports deleting a pothole directly from the dashboard without editing any JSON files manually. This improved the usability of the final prototype and made the system easier to demonstrate.

The model therefore functions not only as a data collection application, but also as a spatial decision-support tool for road maintenance prioritisation.

# Concluding Remarks

This project successfully developed a GIS-based pothole reporting and prioritisation system with a substantial automation component and a substantial Python component. The solution demonstrates that Python can be used not only for backend scripting but also as the core analytical engine in a mobile GIS application. By combining Android data capture, shapefile-based road matching, rule-based Python analysis, and a local dashboard for synchronisation and review, the project provides a practical prototype for pothole monitoring and maintenance planning.

Although the current implementation is designed for local demonstration and same-network synchronisation rather than public internet deployment, the architecture is sound and scalable. Future improvements could include public hosting, administrative boundary analysis, additional contextual datasets, and user authentication. Even in its current form, the project satisfies the course requirement for an executable, GIS-driven, automated, and Python-dominant tool.

# References

1. OpenStreetMap Humanitarian OpenStreetMap Team (HOT). Namibia roads dataset used in the project shapefile.
2. Chaquopy documentation. Python SDK for Android integration.
3. FastAPI documentation. Python framework used for the web backend.
4. PyShp documentation. Python library used for reading the shapefile.
5. osmdroid documentation. Android map library used for mobile map display.
