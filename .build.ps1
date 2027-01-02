param(
    [switch]$Debug,
    [switch]$Install,
    [switch]$Launch,
    [switch]$Run,
    [string]$Device = "",
    [switch]$Help
)

if ($Help) {
    Write-Host @'
Usage: .\.build.ps1 [options]
  Build/deploy script for The-Unseen

  -Debug                           Build Debug instead of Release
  -Install                         Install after building
  -Launch                          Launch after install
  -Run                             Install/launch after build
  -Device <string>                 Target ADB device serial
  -Help                            Show this help
'@
    return
}

Clear-Host
$ErrorActionPreference = "Stop"

$Configuration = if ($Debug) { "Debug" } else { "Release" }
$gradleBat = Get-ChildItem "$env:USERPROFILE\.gradle\wrapper\dists\gradle-9.3.1-bin" -Filter "gradle.bat" -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
if (-not $gradleBat) {
    throw "Gradle 9.3.1 not found in user cache."
}

$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$task = if ($Debug) { "assembleDebug" } else { "assembleRelease" }

Write-Host "Building THE UNSEEN ($Configuration)..." -ForegroundColor Cyan
& $gradleBat $task --console=plain --no-watch-fs
if ($LASTEXITCODE -ne 0) { throw "Gradle build failed." }

$variantDir = $Configuration.ToLowerInvariant()
$apkFile = Get-ChildItem -Path (Join-Path $PSScriptRoot "app\build\outputs\apk\$variantDir") -Filter "*.apk" -ErrorAction SilentlyContinue |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $apkFile) { throw "APK not found in app\build\outputs\apk\$variantDir" }

Write-Host "APK built: $($apkFile.FullName)" -ForegroundColor Green

$adb = Get-Command adb -ErrorAction SilentlyContinue
$adbPath = if ($adb) { $adb.Source } else { Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe" }
$explicit = $Install -or $Launch -or $Run -or [bool]$Device

$targetSerial = $null
if (Test-Path $adbPath) {
    $devices = @(& $adbPath devices | Where-Object { $_ -match "^\s*(\S+)\s+device\b" } | ForEach-Object { ($_ -split "\s+")[0] })
    if ($Device) {
        if ($devices -contains $Device) { $targetSerial = $Device }
        elseif ($explicit) { throw "Requested device '$Device' not connected." }
    } elseif ($devices.Count -gt 0) {
        $targetSerial = $devices[0]
    }
}

if (-not $targetSerial) {
    if ($explicit) { throw "No connected Android device detected via ADB." }
    Write-Host "No Android device attached - skipping install/launch." -ForegroundColor Yellow
    exit 0
}

$doInstall = $Install -or $Run -or (-not $explicit)
$doLaunch  = $Launch -or $Run -or (-not $explicit)

if ($doInstall) {
    Write-Host "Installing ($Configuration) on $targetSerial..." -ForegroundColor Cyan
    & $adbPath -s $targetSerial install -r $apkFile.FullName
    if ($LASTEXITCODE -ne 0) { throw "adb install failed." }
}

if ($doLaunch) {
    Write-Host "Launching THE UNSEEN on $targetSerial..." -ForegroundColor Cyan
    & $adbPath -s $targetSerial shell am start -n "com.burrowbound.theunseen/.MainActivity"
    if ($LASTEXITCODE -ne 0) { throw "Failed to launch app." }
}
