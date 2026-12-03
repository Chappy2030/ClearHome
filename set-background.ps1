# Sets the home screen's background picture.
#
# Usage:  powershell -ExecutionPolicy Bypass -File .\set-background.ps1 "C:\Pictures\mountains.jpg"
#         powershell -ExecutionPolicy Bypass -File .\set-background.ps1 -Remove   (back to the built-in one)
#
# Use a wide picture (16:9, ideally 1920 x 1080 or bigger). JPG, PNG or WEBP.

param(
    [string]$Image,
    [switch]$Remove,
    [string]$Tv = "192.168.6.181"
)

$env:ANDROID_USER_HOME = Join-Path $PSScriptRoot ".gradle-home\android"
$adb = "Z:\Games and shit\platform-tools\adb.exe"
$device = "${Tv}:5555"
$dir = "/sdcard/Android/data/com.clearhome.launcher/files"

& $adb connect $device | Out-Null
& $adb -s $device shell "mkdir -p $dir && rm -f $dir/background.*"

if (-not $Remove) {
    if (-not $Image -or -not (Test-Path $Image)) { throw "Picture not found: $Image" }
    $ext = [IO.Path]::GetExtension($Image).ToLower()
    & $adb -s $device push $Image "$dir/background$ext"
    if ($LASTEXITCODE -ne 0) { throw "Couldn't copy the picture to the TV. Is it on?" }
}

# Restart the home screen so it picks up the change.
& $adb -s $device shell am force-stop com.clearhome.launcher
& $adb -s $device shell input keyevent KEYCODE_HOME
Write-Host "Background updated" -ForegroundColor Green
