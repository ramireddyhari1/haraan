# Pull fresh screen captures for the YouTube thumbnails off a connected phone.
#
#   .\capture.ps1 profile        # one
#   .\capture.ps1                # lists what each key should show
#
# Put the phone on the screen you want, run it, and the capture lands in .\src\<key>.png,
# where build.py picks it up automatically in place of the stale default.

param([string]$Key)

$Wanted = [ordered]@{
  actionboard = 'ActionBoard, Live tab, All sports, scrolled to the top so "Matches near you" and 2-3 live cards show. Needs real live matches.'
  profile     = 'Your own player profile, scrolled to the top: avatar, @username, the matches/followers/following row, runs and wickets.'
  scorer      = 'The SCORER, mid-over: keypad visible, 3-4 balls in the over strip, a real score on the bug. Not the match-detail screen.'
  balltrack   = 'The camera phone just after a ball: the tracked path drawn on the pitch and the speed / pitched / line card up.'
}

if (-not $Key) {
  Write-Host "`nScreens build.py uses:`n"
  $Wanted.GetEnumerator() | ForEach-Object { Write-Host ("  {0,-12} {1}" -f $_.Key, $_.Value) }
  Write-Host "`nUsage: .\capture.ps1 <key>`n"
  exit 0
}

if (-not $Wanted.Contains($Key)) {
  Write-Error "Unknown key '$Key'. Run .\capture.ps1 with no argument to see the list."
  exit 1
}

$adb = (Get-Command adb -ErrorAction SilentlyContinue).Source
if (-not $adb) { $adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe' }
if (-not (Test-Path $adb)) { Write-Error 'adb not found. Install platform-tools or put adb on PATH.'; exit 1 }

$devices = & $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\sdevice$' }
if (-not $devices) { Write-Error 'No device attached. Plug the phone in and allow USB debugging.'; exit 1 }

Write-Host "Put the phone on: $($Wanted[$Key])"
Write-Host 'Press Enter when it is on screen.' -ForegroundColor Yellow
[void](Read-Host)

New-Item -ItemType Directory -Force -Path (Join-Path $PSScriptRoot 'src') | Out-Null
$dest = Join-Path $PSScriptRoot "src\$Key.png"
# Capture on the device and pull it. PowerShell's `>` re-encodes the stream, so
# `adb exec-out screencap -p > file` writes a corrupt PNG here.
& $adb shell screencap -p /sdcard/_haraan_thumb.png
& $adb pull /sdcard/_haraan_thumb.png "$dest" | Out-Null
& $adb shell rm -f /sdcard/_haraan_thumb.png
if (-not (Test-Path $dest) -or (Get-Item $dest).Length -lt 20000) { Write-Error "Capture failed or is empty - $dest"; exit 1 }
Write-Host "Saved $dest" -ForegroundColor Green
Write-Host 'Now run: python build.py'
