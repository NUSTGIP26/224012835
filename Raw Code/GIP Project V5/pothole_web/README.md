# Pothole Mapper Web

This FastAPI project is the website and sync backend for `GIP Project V5`.

It supports:

- localhost-only testing on the laptop
- LAN access from a phone on the same Wi-Fi
- synced pothole display on the dashboard
- deleting potholes from the website without editing JSON manually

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

4. Install requirements:

```powershell
python -m pip install -r requirements.txt
```

5. Run:

```powershell
.\start-localhost.ps1
```

6. Open:

```text
http://127.0.0.1:8000
```

7. Test:

```text
http://127.0.0.1:8000/api/health
```

Expected response:

```json
{"status":"ok"}
```

## Phone-to-laptop LAN sync

1. Make sure the phone and laptop are on the same Wi-Fi.
2. Make sure the Windows network profile is `Private`.
3. Run:

```powershell
.\show-local-server-url.ps1
```

4. Use the real Wi-Fi/LAN IP, for example:

```text
http://192.168.178.26:8000/
```

5. Ignore virtual adapter addresses like:

```text
http://192.168.56.1:8000/
```

if they appear anywhere. A real phone usually cannot reach them.

6. Start the LAN server:

```powershell
.\start-local-server.ps1
```

7. Test the LAN URL in the phone browser first.
8. Put the same URL into the Android app sync/server URL field.
9. Sync one pothole from the phone.
10. Confirm it appears on the website.

## Windows Firewall fix

If the phone still cannot connect, run this in an Administrator PowerShell window:

```powershell
New-NetFirewallRule -DisplayName "Pothole Local Server 8000" -Direction Inbound -Protocol TCP -LocalPort 8000 -Action Allow -Profile Private
```

## Delete support

The website now supports deleting potholes through:

```text
DELETE /api/reports/{report_id}
```

The dashboard includes a `Delete` button for each pothole card. Deleting a report also removes its stored image file when that image is not referenced by any other report.

## Important limitation

A physical phone cannot use:

```text
http://127.0.0.1:8000
```

to reach the laptop website. That address only works on the laptop itself.
