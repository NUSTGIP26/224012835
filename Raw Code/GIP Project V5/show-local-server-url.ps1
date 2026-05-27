$ErrorActionPreference = "Stop"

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

$candidates = @(Get-LanCandidates)

if (-not $candidates.Count) {
    Write-Host "Could not detect a local Wi-Fi/LAN IPv4 address automatically." -ForegroundColor Red
    Write-Host "Run ipconfig and look for your IPv4 Address under the active Wi-Fi or Ethernet adapter." -ForegroundColor Yellow
    exit 1
}

Write-Host "Laptop browser URL: http://127.0.0.1:8000" -ForegroundColor Cyan
$primary = $candidates[0]
Write-Host "Same-network phone URL: http://$($primary.IPv4):8000/" -ForegroundColor Green
Write-Host "Most likely correct adapter: $($primary.InterfaceAlias) - $($primary.InterfaceDescription)" -ForegroundColor Green

if ($candidates.Count -gt 1) {
    Write-Host ""
    Write-Host "Other possible LAN URLs:" -ForegroundColor Yellow
    foreach ($candidate in $candidates | Select-Object -Skip 1) {
        Write-Host "  http://$($candidate.IPv4):8000/  ($($candidate.InterfaceAlias) - $($candidate.InterfaceDescription))" -ForegroundColor Yellow
    }
}

Write-Host ""
Write-Host "Use the same-network phone URL inside the Android app sync field." -ForegroundColor Green
Write-Host "The phone and laptop must be on the same Wi-Fi or LAN." -ForegroundColor Yellow
Write-Host "Windows Firewall must allow inbound TCP port 8000." -ForegroundColor Yellow
