# Send a CyberR41nHUD configuration (city, teams, cameras) to the TV and make it the screensaver.
# The JSON format is in README.md. Keep your own file outside this repository: it can hold a camera
# password.
#
# Needs Google's adb (Android SDK platform-tools) and network debugging on the TV.
#
# Usage:
#   ./configure.ps1 -TvHost 192.168.1.50 -Config C:\path\to\config.json
#   ./configure.ps1 -TvHost 192.168.1.50 -Config C:\path\to\config.json -NoScreensaver
#   ./configure.ps1 -TvHost 192.168.1.50:5555 -Config ./my.json -Adb C:\platform-tools\adb.exe
param(
    [Parameter(Mandatory = $true)][string]$TvHost,
    [Parameter(Mandatory = $true)][string]$Config,
    [string]$Adb = 'adb',
    [switch]$NoScreensaver
)
$ErrorActionPreference = 'Stop'
$pkg = 'io.github.scottbatemanaz.cyberr41nhud'
$target = if ($TvHost -match ':\d+$') { $TvHost } else { "${TvHost}:5555" }
if (-not (Get-Command $Adb -ErrorAction SilentlyContinue)) { throw "adb not found ('$Adb'): install Android SDK platform-tools or pass -Adb <path to adb>" }

$json = Get-Content -LiteralPath $Config -Raw -Encoding UTF8
try { $null = $json | ConvertFrom-Json } catch { throw "$Config is not valid JSON: $($_.Exception.Message)" }
$b64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($json))

$connect = & $Adb connect $target 2>&1
if ("$connect" -notmatch 'connected') { throw "adb could not connect to ${target}: $connect (accept the debugging prompt on the TV, then run again)" }

# ImportActivity only accepts starts from the ADB shell (it requires WRITE_SECURE_SETTINGS).
$out = & $Adb -s $target shell "am start -W -n $pkg/.ImportActivity --es cfg $b64" 2>&1
if ("$out" -notmatch 'Status: ok') { throw "the TV did not open the import screen (is CyberR41nHUD installed?): $out" }
Write-Host 'Configuration sent; the TV shows CONFIG LOADED or the reason it was rejected.'

if (-not $NoScreensaver) {
    & $Adb -s $target shell "settings put secure screensaver_components $pkg/.HudDream" | Out-Null
    $now = "$(& $Adb -s $target shell 'settings get secure screensaver_components')".Trim()
    if ($now -notmatch 'cyberr41nhud') { throw "screensaver_components is '$now', not CyberR41nHUD" }
    Write-Host "Screensaver set: $now"
    Write-Host "See it now: $Adb -s $target shell am start -n com.android.systemui/.Somnambulator"
}
