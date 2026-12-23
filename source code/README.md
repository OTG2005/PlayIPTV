# Calm TV

A calm, simple IPTV player for Android phones and tablets. It signs in to an **Xtream Codes** panel (server link, username, password) and shows Live TV, Movies and Series.

## Features
- **Playlists**: save several Xtream accounts and switch between them. You can paste a full M3U link (`get.php?username=…&password=…`) into the server field.
- **Live TV**: channels by category, with now/next from the TV guide and a progress bar for the current show.
- **Movies & Series**: poster grids by category, a details page, season chips and an episode list.
- **Continue watching**: movies and episodes resume where you stopped.
- **Favorites**: star channels, movies and series.
- **Search**: across all channels, movies and series.
- **Player**: built-in Media3/ExoPlayer, fullscreen, with audio and subtitle track picker.
  - Live streams try HLS, then TS.
  - If a hardware decoder fails, the player retries with software decoders.
  - Episodes have previous/next buttons and play on into the next episode.
  - Swipe up/down on the left half for brightness, on the right half for volume. Swipe left/right to seek. Both levels also have sliders at the screen edges while the controls are showing.
  - Mini player: leaving the app while a video plays (Home, or the button at the top right) shrinks it into a floating picture-in-picture window. It has play/pause and, for episodes, previous/next. Opening another channel while it's up reuses the same player.
- **Theme**: soft dark and soft light that follow the system setting.

## Install the APK
Copy `CalmTV-debug.apk` to your phone and open it. Android will ask you to allow installs from that source (Files or Chrome) once.

## Build it yourself
Open this folder in Android Studio and press Run, or build from a terminal:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug
```

The APK appears in `app/build/outputs/apk/debug/`. Run the parser tests with `.\gradlew.bat testDebugUnitTest`.

Toolchain: AGP 9.5, Gradle 9.9, Kotlin 2.5, Compose BOM 2026.12, Media3 1.11, compileSdk 37.1, minSdk 26 (Android 8.0).

## Code map
- `data/XtreamParser.kt` reads the panels' messy JSON leniently and normalizes server links.
- `data/XtreamApi.kt` holds the `player_api.php` calls and the stream URLs.
- `data/Repository.kt` holds per-account caches, the TV guide and the search index.
- `data/Store.kt` uses DataStore for accounts, favorites and watch progress.
- `ui/` holds the Compose screens. `ui/theme/Theme.kt` has the calm palettes.
- `player/PlayerActivity.kt` is the fullscreen player: episodes, brightness/volume, picture-in-picture.
- `player/GestureLayout.kt` turns swipes on the video into brightness, volume and seek gestures.
- `player/PlayerOverlays.kt` holds the edge sliders and the seek bubble.
