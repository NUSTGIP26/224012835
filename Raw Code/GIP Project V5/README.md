# GIP Project V5

This version contains both:

- `android-studio-app`
  - the Android app based on the working V4 project
  - still works offline
  - still runs Python GIS analysis on the phone
  - can sync potholes to the local laptop backend

- `pothole_web`
  - the FastAPI backend and website
  - reruns the same Python GIS analysis on the shared dataset
  - serves the map, dashboard, and delete-enabled report list

## Local laptop-only test

1. Open PowerShell.
2. Change into the V5 folder:

```powershell
cd "C:\Users\user\Documents\Adrian NUST\NUST 3RD YEAR\GIP\GIP Project\GIP Project\GIP Project V5"
```

3. Activate the virtual environment:

```powershell
.venv\Scripts\Activate.ps1
```

If `.venv` does not exist yet:

```powershell
python -m venv .venv
.venv\Scripts\Activate.ps1
```

4. Install requirements:

```powershell
python -m pip install -r requirements.txt
```

5. Run the localhost script:

```powershell
.\start-localhost.ps1
```

6. Open the laptop browser:

```text
http://127.0.0.1:8000
```

7. Test the health endpoint:

```text
http://127.0.0.1:8000/api/health
```

Expected health response:

```json
{"status":"ok"}
```

## Phone-to-laptop LAN sync

1. Make sure the phone and laptop are on the same Wi-Fi.
2. Make sure the Wi-Fi network profile in Windows is `Private`, not `Public`.
3. Run:

```powershell
.\show-local-server-url.ps1
```

4. Use the real Wi-Fi/LAN IP shown by the script, for example:

```text
http://192.168.178.26:8000/
```

5. Ignore virtual adapter addresses such as:

```text
http://192.168.56.1:8000/
```

if they appear in other tools or old outputs. Those are usually not reachable from a real phone.

6. Start the LAN server:

```powershell
.\start-local-server.ps1
```

7. Test the same URL in the phone browser first.
8. Enter that same URL into the Android app sync/server URL field.
9. Sync one pothole.
10. Confirm it appears on the website dashboard.

## Windows Firewall fix

If the phone cannot open the LAN URL even though the laptop can, allow inbound TCP port `8000` in an Administrator PowerShell window:

```powershell
New-NetFirewallRule -DisplayName "Pothole Local Server 8000" -Direction Inbound -Protocol TCP -LocalPort 8000 -Action Allow -Profile Private
```

## Important note

`http://127.0.0.1:8000` only works on the laptop itself. On a physical phone, `127.0.0.1` means the phone, not the laptop.

## Android app

Open [android-studio-app](C:/Users/user/Documents/Adrian%20NUST/NUST%203RD%20YEAR/GIP/GIP%20Project/GIP%20Project/GIP%20Project%20V5/android-studio-app) in Android Studio and reinstall the latest V5 build before testing sync changes.
