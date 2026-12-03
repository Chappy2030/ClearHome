# Builds Clear Home without writing anything to the C: drive.
# Usage:  .\build.ps1                       -> builds the APK
#         .\build.ps1 -Install              -> builds it and installs it on the TV
#         .\build.ps1 -Install -Tv 1.2.3.4  -> same, for a TV at another address

param(
    [switch]$Install,
    [string]$Tv = "192.168.6.181"
)

$root = $PSScriptRoot
$cache = Join-Path $root ".gradle-home"

$env:JAVA_HOME = "Z:\Games and shit\Tv Ui\jbr"            # Java that comes with Android Studio
$env:GRADLE_USER_HOME = $cache                             # Gradle downloads and cache
$env:ANDROID_USER_HOME = Join-Path $cache "android"        # signing key and adb key
$env:TEMP = Join-Path $cache "tmp"; $env:TMP = $env:TEMP
New-Item -ItemType Directory -Force $env:ANDROID_USER_HOME, $env:TEMP | Out-Null

$gradle = Join-Path $cache "dist\gradle-9.9.3\bin\gradle.bat"
if (-not (Test-Path $gradle)) { $gradle = Join-Path $root "gradlew.bat" }
$adb = "Z:\Games and shit\platform-tools\adb.exe"

Push-Location $root
try {
    & $gradle assembleRelease --console=plain "-Dorg.gradle.jvmargs=-Xmx2048m -Djava.io.tmpdir=$env:TEMP"
    if ($LASTEXITCODE -ne 0) { throw "Build failed" }
    $apk = Join-Path $root "app\build\outputs\apk\release\app-release.apk"
    Write-Host "`nBuilt: $apk" -ForegroundColor Green

    if ($Install) {
        $device = "${Tv}:5555"
        & $adb connect $device | Out-Null
        & $adb -s $device install -r $apk
        if ($LASTEXITCODE -ne 0) { throw "Install failed. Is the TV on, with USB debugging allowed?" }
        # Compile the whole app ahead of time so it is fast from the first launch.
        Write-Host "Optimising on the TV..."
        & $adb -s $device shell cmd package compile -m speed -f com.clearhome.launcher | Out-Null
        # Installing already restarts the app. Don't force-stop it: Android switches off a
        # force-stopped app's accessibility service, which is what catches the Input button.
        # Turn that service back on in case anything switched it off. Clearing the setting first
        # makes Android notice the change and restart the service.
        & $adb -s $device shell settings put secure enabled_accessibility_services '""'
        Start-Sleep -Seconds 1
        & $adb -s $device shell settings put secure enabled_accessibility_services com.clearhome.launcher/.InputKeyService
        & $adb -s $device shell settings put secure accessibility_enabled 1
        & $adb -s $device shell input keyevent KEYCODE_HOME
        Write-Host "Installed on $Tv" -ForegroundColor Green
    }
}
finally { Pop-Location }
