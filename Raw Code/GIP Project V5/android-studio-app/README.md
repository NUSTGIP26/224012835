# Pothole Mapper GIS Android Studio Project

This V5 Android app is built from the working V4 project and keeps the full offline-first pothole workflow. It now adds optional website sync, so the same phone app can upload analyzed potholes to a hosted public website whenever internet is available.

## What the app still does locally

- capture pothole photos
- capture GPS coordinates
- run Python GIS analysis on-device
- match potholes to the Namibia road shapefile
- assign road type, severity, priority, duplicates, and hotspot information
- store images and pothole data locally on the phone

## New V5 sync features

- save a hosted website URL inside the app
- keep every new pothole in a `pending sync` state until uploaded
- upload potholes and images to the website using a manual sync button
- preserve local sync status, sync timestamps, and sync error messages
- allow the hosted website to re-run the same Python GIS analysis across reports from many phones

## Open in Android Studio

Open the `android-studio-app` folder in Android Studio, allow Gradle sync to complete, then run on a physical device or emulator.

Before syncing, deploy the website backend from the `pothole_web` folder and paste the hosted website URL into the app’s sync section.
