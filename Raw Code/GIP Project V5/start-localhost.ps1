$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

Write-Host "Starting pothole website on laptop localhost only." -ForegroundColor Green
Write-Host "Open this on the laptop browser: http://127.0.0.1:8000" -ForegroundColor Cyan
Write-Host "Note: a physical phone cannot reach this laptop through 127.0.0.1." -ForegroundColor Yellow

python -m uvicorn pothole_web.app.main:app --host 127.0.0.1 --port 8000 --reload
