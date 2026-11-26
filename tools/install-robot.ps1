# Installs Toque on the Monsieur Cuisine Connect (rooted, ADB enabled).
# Usage: powershell -ExecutionPolicy Bypass -File tools\install-robot.ps1 [-Apk path.apk] [-Serial <adb-serial>] [-Ip 192.168.1.x]
param(
    [string]$Apk = "app\build\outputs\apk\debug\app-debug.apk",
    [string]$Ip = "",
    [string]$Serial = ""
)
$ErrorActionPreference = "Stop"
if ($Serial -ne "") { $env:ANDROID_SERIAL = $Serial }
$adb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
if (-not (Test-Path $adb)) { $adb = "adb" }
if (-not (Test-Path $Apk)) { Write-Host "APK not found: $Apk (build it with gradlew.bat :app:assembleRelease, or pass -Apk)"; exit 1 }
if ($Ip -ne "") { & $adb connect "${Ip}:5555" | Out-Host; $env:ANDROID_SERIAL = "${Ip}:5555" }
& $adb devices | Out-Host

$root = (& $adb shell "su -c 'id -u'" 2>$null | Out-String).Trim()
if ($root -ne "0") { Write-Host "No root access: install Magisk first (see docs\INSTALLATION.md)."; exit 1 }

Write-Host "Installing Toque..."
& $adb install -r $Apk | Out-Host
& $adb push tools\robot\restore.sh /data/local/tmp/toque-restore.sh | Out-Null
& $adb push tools\robot\setup-root.sh /data/local/tmp/toque-setup-root.sh | Out-Null
& $adb shell "su -c 'sh /data/local/tmp/toque-setup-root.sh'" | Out-Host
& $adb shell "am force-stop app.toque" | Out-Null
& $adb push tools\robot\97-toque-serial.sh /data/local/tmp/97-toque-serial.sh | Out-Null
& $adb shell "su -c 'mkdir -p /data/adb/service.d && cp /data/local/tmp/97-toque-serial.sh /data/adb/service.d/97-toque-serial.sh && chmod 755 /data/adb/service.d/97-toque-serial.sh && chown 0:0 /data/adb/service.d/97-toque-serial.sh; rm -f /data/local/tmp/97-toque-serial.sh; /data/adb/magisk/busybox setsid sh /data/adb/service.d/97-toque-serial.sh start >/dev/null 2>&1 </dev/null &'" | Out-Host
& $adb push tools\robot\99-toque-adb.sh /data/local/tmp/99-toque-adb.sh | Out-Null
& $adb shell "su -c 'mkdir -p /data/adb/service.d && cp /data/local/tmp/99-toque-adb.sh /data/adb/service.d/99-toque-adb.sh && chmod 755 /data/adb/service.d/99-toque-adb.sh && chown 0:0 /data/adb/service.d/99-toque-adb.sh; rm -f /data/local/tmp/99-toque-adb.sh'" | Out-Host
& $adb shell am start -n app.toque/.ui.MainActivity | Out-Null
Write-Host ""
Write-Host "Toque is running. On the robot:"
Write-Host "  1. Settings > Machine > Real machine > Apply (first test: EMPTY bowl)."
Write-Host "  2. Toque now opens by itself when the robot starts (the robot has no Home button)."
Write-Host "  3. Settings > Lidl recipes > Sync."
Write-Host "To undo everything: tools\restore-robot.ps1"
