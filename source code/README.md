# PlayIPTV

A calm, simple IPTV player for Android phones and tablets. It signs in to an **Xtream Codes** panel (server link, username, password) and shows Live TV, Movies and Series.

## Features
- **Playlists**: save several Xtream accounts and switch between them. You can paste a full M3U link (`get.php?username=…&password=…`) into the server field.
- **Live TV**: a banner with the last channel you watched, categories as chips with their size, numbered channel cards with now/next, and a programme timeline. The EPG button turns the whole list into a guide.
- **Movies & Series**: a banner with the best rated title of the category, poster grids, a details page, season chips and an episode list that marks what you've watched.
- **Continue watching**: movies and episodes resume where you stopped.
- **Search & My List**: search across all channels, movies and series. With nothing typed it shows your starred channels and titles.
- **Hub**: switch, add, edit and remove playlists, see whether the server answers and how much it holds, and pick the background and theme.
- **Player**: built-in Media3/ExoPlayer, fullscreen, with subtitles, audio tracks and speed behind the CC button.
  - Live streams try HLS, then TS.
  - If a hardware decoder fails, the player retries with software decoders.
  - Episodes have previous/next buttons and play on into the next episode. Live has previous/next channel.
  - The Zapper strip lists the channels (or episodes) to jump to without leaving the video.
  - Swipe up/down on the left half for brightness, on the right half for volume. Swipe left/right to seek. Both levels also have sliders at the screen edges while the controls are showing.
  - Mini player: leaving the app while a video plays (Home, or the button at the top right) shrinks it into a floating picture-in-picture window. Android draws its buttons: play/pause with previous/next for episodes and channels, or 10 seconds back/forward for movies. Opening another channel while it's up reuses the same player.
- **Look**: Cinema Velvet, in dark and light. It follows the phone's setting unless you pick one, and has four backgrounds: Silk Waves, Acoustic Weave, Prism Grid and Velvet Spotlight.

## Install the APK
Copy `PlayIPTV-debug.apk` to your phone and open it. Android will ask you to allow installs from that source (Files or Chrome) once.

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
- `data/Labels.kt` makes the short labels: quality, "1h 54m", channel initials.
- `ui/HomeScreen.kt` holds the dock and the pages behind it: `LiveScreen.kt`, `LibraryScreen.kt` (Movies and Series), `SearchScreen.kt` and the Hub in `AccountScreens.kt`. `DetailScreens.kt` has the movie and series pages, `Components.kt` the shared cards, chips and buttons.
- `ui/theme/Theme.kt` has every colour of both themes, `Wallpaper.kt` draws the four backgrounds, `VelvetIcons.kt` is the icon set.
- `player/PlayerActivity.kt` is the fullscreen player: episodes, channels, brightness/volume, picture-in-picture.
- `player/GestureLayout.kt` turns swipes on the video into brightness, volume and seek gestures.
- `player/PlayerOverlays.kt` holds everything drawn over the video: bars, sliders, seek bubble, zapper and track list.

## Credits
The Inter typeface by The Inter Project Authors is bundled under the SIL Open Font License (`licenses/Inter-OFL.txt`).
