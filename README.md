# Clear Home

A clean, ad-free home screen for Google TV, made to look and feel like the Apple TV home screen.

- A full-screen background picture with your 5 main apps along the bottom: Netflix, Prime Video, Disney+, Paramount+, YouTube
- The time and @Chappywashere in the top-right corner, and "ClearHome V1" in the bottom-right
- Press ▼ from the main apps to open a full-screen grid of every other app. Press ▲ from its top row (or Back) to return
- The grid starts with **Live TV, HDMI 2, Hulu, History, ESPN**, then every other app A–Z. Live TV and HDMI tiles switch the TV straight to that input (order set by `GRID_FIRST` in `AppRepository.kt`).
- No ads, no "recommended for you" rows and no sponsored content

## Changing the background picture

Use a wide picture (16:9, ideally 1920 × 1080 or bigger) in JPG, PNG or WEBP format:

```powershell
powershell -ExecutionPolicy Bypass -File .\set-background.ps1 "C:\path\to\picture.jpg"
```

To go back to the built-in background:

```powershell
powershell -ExecutionPolicy Bypass -File .\set-background.ps1 -Remove
```

## Using it

| Remote | What it does |
|---|---|
| **OK** | Opens the app |
| **Hold OK** | Shows a menu: Add to or Remove from Top Row, Move, Hide App, App Info |
| **Move** (in that menu) | The tile wiggles. Press ◀ ▶ to move it along the row, then press OK or Back when it's in place |
| **Back** or **Home** | Goes back to the top row |

**Move Apps** (at the very bottom) lets you rearrange the grid: pick a tile with OK, move it with the arrows, OK to put it down, Back when done. The order is saved. **Settings**, **All Inputs** (Clear Home's own Inputs panel) and **Hidden Apps** are at the end of the app grid. The remote's Input button opens Clear Home's Inputs menu (Live TV, Hub, USB Player) once **Settings → System → Accessibility → Clear Home Input button** is on. Turn that off to get the TV's own Input bar back.

## 1. Build it

In PowerShell, in this folder:

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Install
```

This builds the optimised version, installs it on the TV, pre-compiles it on the TV so it's fast from the first launch, and restarts the home screen. Leave out `-Install` to only build it. The APK is at `app\build\outputs\apk\release\app-release.apk`.

(`-ExecutionPolicy Bypass` is needed because Windows blocks `.ps1` scripts by default.)

The script keeps Gradle's downloads, temp files and the signing key in `.gradle-home` on Z:, because the C: drive is often full.

Opening the folder in Android Studio works too, but Studio keeps its Gradle cache on C:.

## 2. Put it on the TV

On the TV:
1. Go to **Settings → System → About**, then click **Android TV OS build** 7 times.
2. Go to **Settings → System → Developer options** and turn on **USB debugging**.
3. Find the TV's IP address under **Settings → Network & Internet → (your Wi-Fi)**.

On the PC, ADB is at `Z:\Games and shit\platform-tools\adb.exe`. Put the TV's IP address in place of `192.168.1.50`:

```powershell
& "Z:\Games and shit\platform-tools\adb.exe" connect 192.168.1.50
```
On the TV, choose **Allow** when it asks. Then:
```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Install
```

The commands below use plain `adb`. Either type the full path above instead, or run this first in the same window:
```powershell
Set-Alias adb "Z:\Games and shit\platform-tools\adb.exe"
```

## 3. Make it the Home button

Google TV doesn't let you pick another home screen in Settings, so you turn off the built-in one with ADB. This doesn't delete anything, and it can be undone.

```powershell
adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
```
```powershell
adb shell pm disable-user --user 0 com.google.android.tungsten.setupwraith
```

Press Home. If the TV asks which app to use, choose **Clear Home** and then **Always**.

**To undo it**, turn the original home screen back on:

```powershell
adb shell pm enable com.google.android.apps.tv.launcherx
```
```powershell
adb shell pm enable com.google.android.tungsten.setupwraith
```

Note: with the stock home screen turned off, Google TV extras such as profiles, the watchlist and the "For you" tab are gone. Voice search on the remote still works.

## Edit folder, Junk and inputs (Dec 2026)

- **Clear Home Edit** (bottom of the grid) holds **Settings**, **Edit Inputs** (tick which inputs are in the Inputs menu; ▶ to pick one up and ▲▼ to reorder) and **Move Apps**.
- **Move Apps** moves grid tiles and the main five (go ▲ from the grid's top row). Carry a tile onto the **Junk** trash can and press OK to put it in Junk. Open Junk and hold OK on a tile to take it out.
- The TV's inputs are tiles in the grid like apps. Only Live TV and Hub start in the grid; the others start in Junk. TCL's Media Player shows as a **USB** tile.
- TCL's duplicate "TV Settings" app is left out (`NEVER_SHOW` in `AppRepository.kt`).

## Updates

Clear Home can update itself from GitHub. **Edit → Check for Updates** checks now, and it also checks
quietly once a day; when a new version is waiting the Edit tile shows a red **UPDATE** badge and the
button says **Install Update**. It downloads the new version and the TV asks you to confirm. The
first time, Google TV may ask you to allow Clear Home to install apps: say yes.

Every build is numbered by the minute it was made, so a newer build always counts as an update.

### One-time setup

1. Make a **public** GitHub repository (e.g. `yourname/ClearHome`) and push this folder to it.
   `.gradle-home` is in `.gitignore`, so the signing key and caches stay on this PC.
2. In the repository: **Settings → Secrets and variables → Actions → New repository secret**.
   Name it `DEBUG_KEYSTORE_BASE64` and paste the contents of `.gradle-home\keystore-base64.txt`
   (your signing key as text; remake it with `base64 -w0 .gradle-home/android/debug.keystore`).
   Updates must be signed with the same key as the copy on the TV, or Android refuses them.
3. Put the repository name in `gradle.properties` (`clearHomeRepo=yourname/ClearHome`) and run
   `.\build.ps1 -Install` once, so the copy on the TV knows where to look.

After that, every push to `main` builds Clear Home on GitHub (`.github/workflows/release.yml`) and
publishes it as a Release with `ClearHome.apk`. The TV picks it up within a day, or straight away
with Check for Updates.

## Screensaver

After 15 minutes with no button pressed, the TV shows just your background picture (no apps).
Press any button and you're straight back where you were. Videos keep the screen awake, so it
doesn't start while something is playing. It's the TV's own screensaver setting, pointed at
Clear Home's "Clear Home picture" screensaver, and it was switched on with:

    adb shell settings put secure screensaver_components com.clearhome.launcher/.PictureDream
    adb shell settings put system screen_off_timeout 900000

To go back to Google's screensaver: Settings → System → Ambient mode / Screen saver, or
`adb shell settings put secure screensaver_components com.google.android.apps.tv.dreamx/.service.Backdrop`.

## Screen Mirror (iPhone)

Clear Home has its own AirPlay receiver, so no extra app is needed. On the iPhone, open
Control Center, tap Screen Mirroring and choose **Clear Home**. The TV switches to the iPhone's
screen by itself, whatever it was showing, and goes back when you stop mirroring on the phone
(or press Back on the remote). The orange **Screen Mirror** tile shows these instructions.

- The picture is decoded by the TV's hardware decoder; the sound plays through the TV.
- The iPhone and TV have to be on the same Wi-Fi network.
- The receiver is built on [java-airplay](https://github.com/serezhka/java-airplay) by
  serezhka (MIT licence, in `airplay/LICENSE`), changed to run on Android.

## Roku version

A Roku TV version is in [`roku/`](roku/README.md): same idea (picture, clock, five channels,
Down for everything), installed through Roku's developer mode.
