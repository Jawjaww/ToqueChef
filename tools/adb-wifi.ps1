# Trouve le robot ToqueChef sur le réseau local et connecte ADB en Wi-Fi.
# Usage:
#   powershell -ExecutionPolicy Bypass -File tools\adb-wifi.ps1
#   ... [-Serial <serial>] [-Ip 10.0.0.42] [-Port 5555] [-NoScan] [-Watch]
#
# L'IP du robot change avec le DHCP : ce script ne la code pas en dur.
# Il vérifie le modèle spm188a et la présence de app.toquechef avant de retenir
# une adresse.
param(
    [string]$Serial = "",
    [string]$Ip = "",
    [int]$Port = 5555,
    [switch]$NoScan,
    [switch]$Watch
)
$ErrorActionPreference = "Stop"
$cacheDir = Join-Path $env:LOCALAPPDATA "ToqueChef"
$cacheFile = Join-Path $cacheDir "robot-ip.txt"
$adb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
if (-not (Test-Path $adb)) { $adb = "adb" }
if ($Serial -ne "") { $env:ANDROID_SERIAL = $Serial }
if ($Ip -ne "") { $env:ANDROID_SERIAL = "$Ip`:$Port" }

function Adb-Device([string]$target) {
    & $adb -s $target get-state 2>$null | Out-String | ForEach-Object { $_.Trim() } | Where-Object { $_ -eq "device" }
}

function Is-Robot([string]$target) {
    $model = (& $adb -s $target shell getprop ro.product.model 2>$null | Out-String).Trim()
    if ($model -ne "spm188a") { return $false }
    $pkg = (& $adb -s $target shell pm path app.toquechef 2>$null | Out-String).Trim()
    return $pkg.StartsWith("package:")
}

function Remember([string]$hostIp) {
    New-Item -ItemType Directory -Force -Path $cacheDir | Out-Null
    Set-Content -Path $cacheFile -Value $hostIp -Encoding ASCII
}

function Connect-Ip([string]$hostIp) {
    if ($hostIp -eq "") { return $false }
    $target = "$hostIp`:$Port"
    & $adb connect $target 2>$null | Out-Null
    if ((Adb-Device $target) -and (Is-Robot $target)) {
        Remember $hostIp
        return $true
    }
    return $false
}

function Usb-Serial {
    if ($Serial -ne "") { return $Serial }
    $lines = (& $adb devices 2>$null) -split "`r?`n"
    foreach ($line in $lines) {
        $f = $line.Trim() -split "\s+"
        if ($f.Count -lt 2 -or $f[1] -ne "device" -or $f[0].Contains(":")) { continue }
        $model = (& $adb -s $f[0] shell getprop ro.product.model 2>$null | Out-String).Trim()
        if ($model -eq "spm188a") { return $f[0] }
    }
    return ""
}

function Usb-WifiIp([string]$serial) {
    $text = (& $adb -s $serial shell "ip -4 addr show wlan0" 2>$null) -join "`n"
    $m = [regex]::Match($text, "inet\s+([0-9.]+)/")
    if ($m.Success) { return $m.Groups[1].Value }
    return (& $adb -s $serial shell getprop dhcp.wlan0.ipaddress 2>$null | Out-String).Trim()
}

function Host-Prefix {
    $addr = Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
        Where-Object { $_.IPAddress -notmatch "^(127\.|169\.254\.)" } |
        Sort-Object InterfaceMetric |
        Select-Object -First 1
    if ($null -eq $addr) { return "" }
    return ($addr.IPAddress -replace "\.[0-9]+$", "")
}

function Scan-Lan([string]$prefix) {
    if ($prefix -eq "") { return @() }
    Write-Host "Scan de $prefix.0/24 sur le port $Port..."
    $found = [System.Collections.Concurrent.ConcurrentBag[string]]::new()
    $tasks = @()
    for ($i = 1; $i -le 254; $i++) {
        $hostIp = "$prefix.$i"
        $client = New-Object System.Net.Sockets.TcpClient
        $task = $client.BeginConnect($hostIp, $Port, $null, $null)
        $tasks += [pscustomobject]@{ Client = $client; Task = $task; Ip = $hostIp }
    }
    foreach ($t in $tasks) {
        if ($t.Task.AsyncWaitHandle.WaitOne(400)) {
            try {
                $t.Client.EndConnect($t.Task)
                $found.Add($t.Ip)
            } catch { }
        }
        $t.Client.Close()
    }
    return @($found)
}

function Discover {
    $serial = Usb-Serial
    if ($serial -ne "") {
        $ip = Usb-WifiIp $serial
        if (Connect-Ip $ip) { return "$ip`:$Port" }
    }
    if (Test-Path $cacheFile) {
        $cached = (Get-Content $cacheFile -ErrorAction SilentlyContinue | Select-Object -First 1).Trim()
        if (Connect-Ip $cached) { return "$cached`:$Port" }
    }
    if (-not $NoScan) {
        foreach ($candidate in (Scan-Lan (Host-Prefix))) {
            if (Connect-Ip $candidate) { return "$candidate`:$Port" }
        }
    }
    return ""
}

if ($Ip -ne "") {
    if (-not (Connect-Ip $Ip)) { Write-Host "Pas de robot ToqueChef sur $Ip`:$Port (spm188a/app.toquechef attendu)."; exit 1 }
    exit 0
}

$target = Discover
if ($target -eq "") { Write-Host "Robot ToqueChef introuvable sur le réseau. Vérifiez que le robot et le PC sont sur le même Wi-Fi."; exit 1 }
Write-Host "Robot : $target"

if ($Watch) {
    while ($true) {
        Start-Sleep -Seconds 30
        if (-not (Adb-Device $target)) {
            Write-Host "Connexion perdue, recherche du robot..."
            $target = Discover
            if ($target -eq "") { Write-Host "Robot toujours introuvable."; continue }
            Write-Host "Robot : $target"
        }
    }
}
