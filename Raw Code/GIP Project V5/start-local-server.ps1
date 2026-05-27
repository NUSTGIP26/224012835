$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

function Get-LanCandidates {
    $blockedPatterns = @(
        "virtual",
        "virtualbox",
        "vmware",
        "hyper-v",
        "vEthernet",
        "host-only",
        "loopback",
        "bluetooth",
        "tunnel",
        "tap",
        "vpn",
        "wireguard",
        "zerotier",
        "tailscale",
        "wsl",
        "npcap"
    )

    $adapters = Get-NetAdapter -Physical -ErrorAction SilentlyContinue |
        Where-Object { $_.Status -eq "Up" }

    $candidates = foreach ($adapter in $adapters) {
        $config = Get-NetIPConfiguration -InterfaceIndex $adapter.ifIndex -ErrorAction SilentlyContinue
        if (-not $config -or -not $config.IPv4Address) {
            continue
        }

        $description = ($adapter.InterfaceDescription + " " + $adapter.Name)
        $lowered = $description.ToLowerInvariant()
        $isBlocked = $false
        foreach ($pattern in $blockedPatterns) {
            if ($lowered -like "*$pattern*") {
                $isBlocked = $true
                break
            }
        }
        if ($isBlocked) {
            continue
        }

        foreach ($ipv4 in $config.IPv4Address) {
            $ip = $ipv4.IPAddress
            if (
                $ip -and
                $ip -ne "127.0.0.1" -and
                $ip -notlike "169.254*" -and
                $ip -notlike "192.168.56.*" -and
                $ip -notlike "10.0.2.*"
            ) {
                [PSCustomObject]@{
                    InterfaceAlias = $adapter.Name
                    InterfaceDescription = $adapter.InterfaceDescription
                    InterfaceMetric = $config.InterfaceMetric
                    IPv4 = $ip
                }
            }
        }
    }

    $defaultRoute = Get-NetRoute -AddressFamily IPv4 -DestinationPrefix "0.0.0.0/0" -ErrorAction SilentlyContinue |
        Sort-Object RouteMetric, InterfaceMetric |
        Select-Object -First 1

    $preferredIndex = if ($defaultRoute) { $defaultRoute.InterfaceIndex } else { $null }

    return $candidates |
        Sort-Object @{ Expression = { if ($preferredIndex -and $_.InterfaceAlias -eq (Get-NetAdapter -InterfaceIndex $preferredIndex -ErrorAction SilentlyContinue).Name) { 0 } else { 1 } } }, InterfaceMetric, IPv4 -Unique
}

Write-Host "Starting local pothole website server on http://0.0.0.0:8000" -ForegroundColor Green
Write-Host "Laptop browser: http://127.0.0.1:8000" -ForegroundColor Cyan

$candidates = @(Get-LanCandidates)

if ($candidates.Count) {
    $primary = $candidates[0]
    Write-Host "Phone app URL: http://$($primary.IPv4):8000/" -ForegroundColor Yellow
    Write-Host "Phone browser test: http://$($primary.IPv4):8000" -ForegroundColor Yellow
    Write-Host "Most likely adapter: $($primary.InterfaceAlias) - $($primary.InterfaceDescription)" -ForegroundColor Yellow
    if ($candidates.Count -gt 1) {
        Write-Host "Other possible LAN URLs:" -ForegroundColor DarkYellow
        foreach ($candidate in $candidates | Select-Object -Skip 1) {
            Write-Host "  http://$($candidate.IPv4):8000/  ($($candidate.InterfaceAlias) - $($candidate.InterfaceDescription))" -ForegroundColor DarkYellow
        }
    }
} else {
    Write-Host "Could not detect a safe LAN IP automatically. Run ipconfig and use the active Wi-Fi/Ethernet IPv4 address." -ForegroundColor Red
}

Write-Host "Keep this PowerShell window open while the server is running." -ForegroundColor Cyan
Write-Host "If the phone cannot connect, Windows Firewall may need to allow inbound TCP port 8000." -ForegroundColor Yellow
Write-Host 'Administrator PowerShell example: New-NetFirewallRule -DisplayName "Pothole Local Server 8000" -Direction Inbound -Protocol TCP -LocalPort 8000 -Action Allow -Profile Private' -ForegroundColor Yellow

python -m uvicorn pothole_web.app.main:app --host 0.0.0.0 --port 8000 --reload
