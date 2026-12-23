package com.calmtv.app.player

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon as PlatformIcon
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.DefaultTrackNameProvider
import androidx.media3.ui.PlayerView
import com.calmtv.app.CalmApp
import com.calmtv.app.R
import com.calmtv.app.Session
import com.calmtv.app.data.Episode
import com.calmtv.app.data.Labels
import com.calmtv.app.data.Net
import com.calmtv.app.data.Repository
import com.calmtv.app.data.SavedItem
import com.calmtv.app.data.ThemeMode
import com.calmtv.app.ui.FAVORITES
import com.calmtv.app.ui.PrimaryButton
import com.calmtv.app.ui.episodeLabel
import com.calmtv.app.ui.theme.CalmTheme
import com.calmtv.app.ui.theme.Velvet
import com.calmtv.app.ui.theme.VelvetIcons
import com.calmtv.app.ui.theme.isDark
import com.calmtv.app.ui.toSaved
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Full-screen player.
 * - Live channels try each url in turn (HLS, then TS) and reconnect when the server drops them.
 * - Movies and episodes save their position every 10 seconds and when the player closes.
 * - Episodes get previous/next buttons and play on into the next episode; live gets previous/next channel.
 * - The zapper strip lists the channels (or episodes) to jump to.
 * - Swipes: up/down on the left = brightness, on the right = volume, left/right = seek.
 * - Leaving the app while a video plays shrinks it into a picture-in-picture mini player.
 */
@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private var gestureLayout: GestureLayout? = null
    private var urls: List<String> = emptyList()
    private var urlIndex = 0
    private var live by mutableStateOf(false)
    private var accountId: String? = null
    private var item by mutableStateOf<SavedItem?>(null)
    private var resumeAt = 0L
    private var saveJob: Job? = null
    private var preferSoftwareDecoders = false

    // Episodes of the series being watched, in viewing order (empty for live and movies).
    private var episodes by mutableStateOf<List<Episode>>(emptyList())
    private var episodeIndex by mutableIntStateOf(-1)

    // Channels of the list the current channel was opened from (live only).
    private var listId: String? = null
    private var channels by mutableStateOf<List<SavedItem>>(emptyList())
    private var channelIndex by mutableIntStateOf(-1)
    private var listJob: Job? = null
    private var guideJob: Job? = null
    private var switchJob: Job? = null

    private val hasPrevious get() = if (live) channels.size > 1 else episodeIndex > 0
    private val hasNext get() = if (live) channels.size > 1 else episodeIndex in 0 until episodes.lastIndex

    private lateinit var audio: AudioManager
    private var maxVolume = 15
    private var gestureBase = 0f
    private var seekBase = 0L
    private var levelHideJob: Job? = null
    private var hideJob: Job? = null
    private var videoAspect = Rational(16, 9)
    private val pipSupported by lazy { packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }

    private var title by mutableStateOf("")
    private var subtitle by mutableStateOf<String?>(null)
    private var controlsVisible by mutableStateOf(true)
    private var buffering by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)
    private var inPip by mutableStateOf(false)
    private var brightness by mutableFloatStateOf(0.5f)
    private var volume by mutableFloatStateOf(0.5f)
    private var activeLevel by mutableStateOf<Gesture?>(null)
    private var seekPreview by mutableStateOf<SeekPreview?>(null)
    private var quality by mutableStateOf<String?>(null)
    private var playing by mutableStateOf(true) // false when paused and at the end
    private var position by mutableLongStateOf(0L)
    private var buffered by mutableLongStateOf(0L)
    private var duration by mutableLongStateOf(0L)
    private var scrubbing = false
    private var zapperOpen by mutableStateOf(false)
    private var tracksOpen by mutableStateOf(false)
    private var tracks by mutableStateOf(Tracks.EMPTY)
    private var speed by mutableFloatStateOf(1f)

    @SuppressLint("SourceLockedOrientationActivity")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readIntent(intent, savedInstanceState)

        audio = getSystemService(AUDIO_SERVICE) as AudioManager
        maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        volumeControlStream = AudioManager.STREAM_MUSIC
        refreshVolume()
        brightness = window.attributes.screenBrightness.takeIf { it >= 0f }
            ?: (Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        ContextCompat.registerReceiver(this, pipReceiver, IntentFilter(ACTION_PIP), ContextCompat.RECEIVER_NOT_EXPORTED)
        addOnPictureInPictureModeChangedListener { info ->
            inPip = info.isInPictureInPictureMode
            gestureLayout?.gesturesEnabled = !inPip
            playerView?.subtitleView?.translationY = 0f
            if (inPip) { activeLevel = null; seekPreview = null; tracksOpen = false } else showControls()
            // Closing the mini player stops the activity first; then it should go away for good.
            if (!inPip && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) finish()
        }
        updatePip()

        setContent {
            val look by CalmApp.instance.look.collectAsStateWithLifecycle()
            CalmTheme(dark = (look?.mode ?: ThemeMode.SYSTEM).isDark()) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx -> createPlayerViews(ctx) },
                    )
                    if (buffering && error == null) {
                        CircularProgressIndicator(
                            Modifier.align(Alignment.Center).size(40.dp),
                            color = Velvet.colors.accent, trackColor = Color.White.copy(alpha = 0.2f), strokeWidth = 3.dp,
                        )
                    }
                    // Media controls keep their order in every language: time runs left to right, and
                    // the brightness slider stays on the side where the brightness swipe is.
                    if (!inPip) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Overlay() }
                }
            }
        }
    }

    // ---------------- UI ----------------

    private fun createPlayerViews(ctx: Context): GestureLayout {
        val pv = PlayerView(ctx).apply {
            useController = false // the controls are drawn by Overlay()
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            player = this@PlayerActivity.player
        }
        playerView = pv
        return GestureLayout(ctx).apply {
            contentDescription = "Video. Tap to show or hide the controls."
            addView(pv)
            listener = gestureListener
            gestureLayout = this
        }
    }

    @Composable
    private fun Overlay() {
        val visible = controlsVisible || error != null
        // Heights of the bars, kept while they are hidden so that the sliders stay in place.
        var topHeight by remember { mutableStateOf(0.dp) }
        var bottomHeight by remember { mutableStateOf(0.dp) }
        val density = LocalDensity.current

        LaunchedEffect(visible) { while (visible) { readPosition(); delay(500) } }
        // Subtitles move up while the bottom bar covers their place.
        LaunchedEffect(visible, bottomHeight) {
            playerView?.subtitleView?.animate()?.translationY(if (visible) -with(density) { bottomHeight.toPx() } else 0f)?.setDuration(150)
        }
        BackHandler(tracksOpen) { tracksOpen = false; scheduleHide() }

        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 14.dp, vertical = 10.dp)) {
            AnimatedVisibility(visible, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.onSizeChanged { topHeight = with(density) { it.height.toDp() } }) {
                    PlayerTopBar(title, subtitle, quality, onBack = { finish() }, onPip = if (pipSupported) ::enterPip else null, onTouch = ::showControls)
                }
            }
            Box(Modifier.fillMaxSize().padding(top = topHeight + 8.dp, bottom = bottomHeight + 8.dp)) {
                LevelSliders()
                seekPreview?.let { SeekBubble(it, Modifier.align(Alignment.Center)) }
                error?.let { msg ->
                    Column(
                        Modifier.align(Alignment.Center).widthIn(max = 420.dp).glassPanel(MaterialTheme.shapes.large).padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(msg, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        PrimaryButton("Try again", { error = null; urlIndex = 0; startPlayer() }, icon = VelvetIcons.Restart, large = true)
                    }
                }
                if (tracksOpen && visible) TracksPanel(trackSections(), Modifier.align(Alignment.BottomEnd))
            }
            AnimatedVisibility(visible, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                Column(
                    Modifier.onSizeChanged { bottomHeight = with(density) { it.height.toDp() } },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val labels = zapperLabels()
                    if (zapperOpen && labels.isNotEmpty()) {
                        ZapperStrip(labels, if (live) channelIndex else episodeIndex, onPick = ::zapTo, onTouch = ::scheduleHide)
                    }
                    TransportBar(transport(labels.isNotEmpty()))
                }
            }
        }
    }

    private fun zapperLabels(): List<String> =
        if (live) channels.mapIndexed { i, ch -> "%02d %s".format(Locale.US, i + 1, ch.name) }
        else episodes.mapIndexed { i, ep ->
            val label = "S${ep.season}:E${ep.number} ${ep.title}"
            if (i == episodeIndex + 1) "Next: $label" else label
        }

    private fun transport(canZap: Boolean): Transport {
        val seekable = !live && duration > 0
        return Transport(
            playing = playing, position = position, buffered = buffered, duration = if (seekable) duration else 0,
            zapper = if (canZap) zapperOpen else null, tracksOpen = tracksOpen,
            onPlayPause = ::togglePlay,
            onBack10 = if (live) null else ({ skip(-10_000) }),
            onForward10 = if (live) null else ({ skip(10_000) }),
            stepLabel = if (live) "channel" else "episode",
            onPrevious = if (hasPrevious) ({ step(-1) }) else null,
            onNext = if (hasNext) ({ step(1) }) else null,
            showSteps = item?.type == "episode" || (live && channels.size > 1),
            onZapper = { zapperOpen = !zapperOpen; showControls() },
            onTracks = { tracksOpen = !tracksOpen; showControls() },
            onDrag = { scrubbing = it; showControls() },
            onSeek = { player?.seekTo(it); position = it },
            onTouch = ::showControls,
        )
    }

    @Composable
    private fun androidx.compose.foundation.layout.BoxScope.LevelSliders() {
        val c = Velvet.colors
        val idle = activeLevel == null && controlsVisible && error == null
        val sliderStart = { g: Gesture -> levelHideJob?.cancel(); hideJob?.cancel(); activeLevel = g }
        val sliderEnd: () -> Unit = { hideLevelSoon(); showControls() }
        AnimatedVisibility(
            idle || activeLevel == Gesture.BRIGHTNESS, Modifier.align(Alignment.CenterStart), enter = fadeIn(), exit = fadeOut(),
        ) {
            VerticalLevel(
                VelvetIcons.Sun, "Brightness", brightness, c.cta, activeLevel == Gesture.BRIGHTNESS,
                onChange = ::changeBrightness, onDragStart = { sliderStart(Gesture.BRIGHTNESS) }, onDragEnd = sliderEnd,
            )
        }
        AnimatedVisibility(
            (idle || activeLevel == Gesture.VOLUME) && !tracksOpen, Modifier.align(Alignment.CenterEnd), enter = fadeIn(), exit = fadeOut(),
        ) {
            VerticalLevel(
                if (volume < 0.01f) VelvetIcons.VolumeOff else VelvetIcons.Volume, "Volume", volume, c.accent, activeLevel == Gesture.VOLUME,
                onChange = ::changeVolume, onDragStart = { sliderStart(Gesture.VOLUME) }, onDragEnd = sliderEnd,
            )
        }
    }

    // ---------------- showing and hiding the controls ----------------

    private fun showControls() {
        if (inPip) return
        controlsVisible = true
        refreshVolume()
        scheduleHide()
    }

    /** Hides the controls after a moment, but not while paused, scrubbing or choosing a track. */
    private fun scheduleHide() {
        hideJob?.cancel()
        if (!playing || scrubbing || tracksOpen) return
        var timeout = 3500
        if (Build.VERSION.SDK_INT >= 29) {
            timeout = getSystemService(AccessibilityManager::class.java).getRecommendedTimeoutMillis(timeout, AccessibilityManager.FLAG_CONTENT_CONTROLS)
        }
        hideJob = lifecycleScope.launch { delay(timeout.toLong()); controlsVisible = false }
    }

    private fun onVideoTapped() {
        when {
            inPip -> {}
            tracksOpen -> { tracksOpen = false; scheduleHide() }
            controlsVisible -> { hideJob?.cancel(); controlsVisible = false }
            else -> showControls()
        }
    }

    private fun readPosition() {
        val p = player ?: return
        position = p.currentPosition
        buffered = p.bufferedPosition
        duration = if (p.isCurrentMediaItemSeekable) p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L else 0L
    }

    private fun togglePlay() {
        val p = player ?: return
        if (playing) p.pause() else play()
        showControls()
    }

    private fun play() {
        val p = player ?: return
        if (p.playbackState == Player.STATE_ENDED) p.seekTo(0) // watch again
        p.play()
    }

    private fun readPlaying(p: Player) {
        val now = p.playWhenReady && p.playbackState != Player.STATE_ENDED
        if (now == playing) return
        playing = now
        updatePip()
        if (now) scheduleHide() else showControls()
    }

    private fun skip(ms: Long) {
        val p = player ?: return
        if (!p.isCurrentMediaItemSeekable) return
        val end = p.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        p.seekTo((p.currentPosition + ms).coerceIn(0L, end))
        readPosition()
        showControls()
    }

    /** Previous or next episode; for live, the neighbouring channel (going round at the ends). */
    private fun step(by: Int) {
        if (live) { if (channels.size > 1) zapTo(Math.floorMod(channelIndex + by, channels.size)) }
        else if (episodeIndex >= 0) switchEpisode(episodeIndex + by)
    }

    private fun zapTo(index: Int) {
        if (live) switchChannel(index) else if (index != episodeIndex) switchEpisode(index)
    }

    // ---------------- subtitles, audio, speed ----------------

    private fun trackSections(): List<Pair<String, List<TrackOption>>> {
        val p = player ?: return emptyList()
        val names = DefaultTrackNameProvider(resources)
        fun options(type: Int) = tracks.groups.filter { it.type == type }.flatMap { g ->
            (0 until g.length).filter { g.isTrackSupported(it) }.map { i ->
                TrackOption(names.getTrackName(g.getTrackFormat(i)), g.isTrackSelected(i)) {
                    p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(type, false)
                        .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
                }
            }
        }
        val texts = options(C.TRACK_TYPE_TEXT)
        val off = TrackOption(if (texts.isEmpty()) "None in this video" else "Off", texts.none { it.selected }) {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        }
        return buildList {
            add("Subtitles" to listOf(off) + texts)
            options(C.TRACK_TYPE_AUDIO).takeIf { it.isNotEmpty() }?.let { add("Audio" to it) }
            if (!live) add("Speed" to listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).map { v ->
                TrackOption(if (v == 1f) "Normal" else "${v.toString().removeSuffix(".0")}×", v == speed) { speed = v; p.setPlaybackSpeed(v) }
            })
        }
    }

    // ---------------- brightness, volume, seek ----------------

    private fun changeBrightness(v: Float) {
        brightness = v.coerceIn(0f, 1f)
        window.attributes = window.attributes.apply { screenBrightness = brightness.coerceAtLeast(0.01f) }
    }

    private fun changeVolume(v: Float) {
        // Keep the exact value: the stream only has ~15 steps, so small swipes still add up.
        volume = v.coerceIn(0f, 1f)
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (volume * maxVolume).roundToInt(), 0) }
    }

    private fun refreshVolume() {
        if (activeLevel == Gesture.VOLUME || !::audio.isInitialized) return
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC) / maxVolume.toFloat()
    }

    private fun hideLevelSoon() {
        levelHideJob?.cancel()
        levelHideJob = lifecycleScope.launch { delay(700); activeLevel = null }
    }

    private fun seekRange(duration: Long) = (duration / 10).coerceIn(60_000L, 300_000L)

    private val gestureListener = object : GestureLayout.Listener {
        override fun onGestureStart(gesture: Gesture): Boolean {
            if (error != null || inPip) return false
            when (gesture) {
                Gesture.BRIGHTNESS -> gestureBase = brightness
                Gesture.VOLUME -> { refreshVolume(); gestureBase = volume }
                Gesture.SEEK -> {
                    val p = player ?: return false
                    if (live || !p.isCurrentMediaItemSeekable || p.duration == C.TIME_UNSET) return false
                    seekBase = p.currentPosition
                    seekPreview = SeekPreview(seekBase, 0, p.duration)
                    return true
                }
            }
            levelHideJob?.cancel()
            activeLevel = gesture
            return true
        }

        override fun onGestureMove(gesture: Gesture, dx: Float, dy: Float, width: Int, height: Int) {
            when (gesture) {
                // Swiping up across ~70% of the screen goes from 0 to 100%.
                Gesture.BRIGHTNESS -> changeBrightness(gestureBase - dy / (height * 0.7f))
                Gesture.VOLUME -> changeVolume(gestureBase - dy / (height * 0.7f))
                Gesture.SEEK -> {
                    val p = player ?: return
                    val dur = p.duration.takeIf { it > 0 } ?: return
                    val target = (seekBase + (dx / width * seekRange(dur)).toLong()).coerceIn(0L, dur)
                    seekPreview = SeekPreview(target, target - seekBase, dur)
                }
            }
        }

        override fun onGestureEnd(gesture: Gesture, cancelled: Boolean) {
            if (gesture == Gesture.SEEK) {
                val target = seekPreview?.target
                seekPreview = null
                if (!cancelled && target != null) player?.seekTo(target)
            } else {
                hideLevelSoon()
            }
        }

        override fun onTap() = onVideoTapped()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> { togglePlay(); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { play(); showControls(); return true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { player?.pause(); showControls(); return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { if (!live) skip(-10_000); return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (!live) skip(10_000); return true }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { if (hasPrevious) step(-1); return true }
            KeyEvent.KEYCODE_MEDIA_NEXT -> { if (hasNext) step(1); return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_SPACE -> {
                val hidden = !controlsVisible
                showControls()
                if (hidden) return true
            }
        }
        val handled = super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_UP &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) window.decorView.postDelayed({ refreshVolume() }, 50)
        return handled
    }

    // ---------------- intent, episodes & channels ----------------

    /** [saved] wins over the intent after a restart, as the user may have moved on to another video. */
    private fun readIntent(intent: Intent, saved: Bundle? = null) {
        urls = saved?.getStringArrayList("urls") ?: intent.getStringArrayListExtra(EXTRA_URLS).orEmpty()
        urlIndex = 0
        live = saved?.getBoolean(EXTRA_LIVE) ?: intent.getBooleanExtra(EXTRA_LIVE, false)
        listId = if (saved != null) saved.getString(EXTRA_LIST) else intent.getStringExtra(EXTRA_LIST)
        accountId = if (saved != null) saved.getString(EXTRA_ACCOUNT) else intent.getStringExtra(EXTRA_ACCOUNT)
        val json = saved?.getString("item") ?: intent.getStringExtra(EXTRA_ITEM)
        item = json?.let { runCatching { Json.decodeFromString(SavedItem.serializer(), it) }.getOrNull() }
        resumeAt = saved?.getLong("pos") ?: intent.getLongExtra(EXTRA_START, 0L)
        switchJob?.cancel()
        zapperOpen = live
        tracksOpen = false
        speed = 1f
        resetForItem()
        listJob?.cancel()
        episodes = emptyList(); episodeIndex = -1
        channels = emptyList(); channelIndex = -1
        if (live) loadChannels() else loadEpisodes()
    }

    /** Clears what belonged to the previous video. */
    private fun resetForItem() {
        title = item?.name.orEmpty()
        subtitle = item?.subtitle
        preferSoftwareDecoders = false
        error = null
        buffering = true
        quality = null
        position = 0; buffered = 0; duration = 0
        scrubbing = false
        tracks = Tracks.EMPTY
        guideJob?.cancel()
        if (live) followGuide()
    }

    /** Another channel or video was opened while this player was alive (usually in the mini player). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        saveProgress()
        releasePlayer()
        readIntent(intent)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) startPlayer()
        showControls()
    }

    private suspend fun repository(): Repository? {
        val s = CalmApp.instance.session.first { it !is Session.Loading }
        return (s as? Session.Ready)?.repo?.takeIf { it.account.id == accountId }
    }

    /** Fetches the whole series so the player can step between episodes. */
    private fun loadEpisodes() {
        val current = item ?: return
        val seriesId = current.seriesId ?: return
        if (current.type != "episode") return
        listJob = lifecycleScope.launch {
            val repo = repository() ?: return@launch
            val info = try {
                repo.seriesInfo(seriesId, current.name)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch // no previous/next then, but this episode still plays
            }
            val list = info.seasons.toSortedMap().values.flatMap { eps -> eps.sortedBy { it.number } }
            episodes = list
            episodeIndex = list.indexOfFirst { it.id == item?.id }
            updatePip()
        }
    }

    /** Fetches the list this channel was opened from, for the zapper and the previous/next buttons. */
    private fun loadChannels() {
        val acc = accountId ?: return
        listJob = lifecycleScope.launch {
            val repo = repository() ?: return@launch
            val from = listId
            val list = try {
                if (from == null || from == FAVORITES) CalmApp.instance.store.favorites(acc).first().filter { it.type == "live" }
                else repo.live(from).map { it.toSaved() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            channelIndex = list.indexOfFirst { it.id == item?.id }
            // A channel that isn't in the list (opened from search) still gets neighbours, but no highlight.
            channels = list
            updatePip()
        }
    }

    private fun switchChannel(index: Int) {
        val next = channels.getOrNull(index) ?: return
        channelIndex = index
        switchJob?.cancel()
        if (next.id == item?.id) return
        switchJob = lifecycleScope.launch {
            // Everything needed comes first. If the playlist was switched meanwhile, this channel stays on.
            val repo = repository()
            if (repo == null) { channelIndex = channels.indexOfFirst { it.id == item?.id }; return@launch }
            releasePlayer()
            item = next
            urls = repo.liveUrls(next.id)
            urlIndex = 0
            resetForItem()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) startPlayer()
            showControls()
        }
    }

    /** Shows the running programme under the channel name and remembers the channel. */
    private fun followGuide() {
        val ch = item ?: return
        val acc = accountId ?: return
        CalmApp.instance.appScope.launch { CalmApp.instance.store.setLastLive(acc, ch) }
        guideJob = lifecycleScope.launch {
            val repo = repository() ?: return@launch
            while (true) {
                val now = System.currentTimeMillis() / 1000
                val entry = repo.epg(ch.id).firstOrNull { it.start <= now && it.end > now }
                subtitle = entry?.let { e -> listOf(e.title, "${Labels.short((e.end - now) * 1000)} left").filter { it.isNotBlank() }.joinToString(" · ") }
                delay(30_000)
            }
        }
    }

    private fun switchEpisode(index: Int) {
        val ep = episodes.getOrNull(index) ?: return
        val current = item ?: return
        val next = current.copy(
            id = ep.id, ext = ep.ext, subtitle = ep.episodeLabel(), position = 0, duration = 0,
            backdrop = ep.image ?: current.backdrop,
        )
        switchJob?.cancel()
        switchJob = lifecycleScope.launch {
            val repo = repository() ?: return@launch
            // Pick up where this episode was left, if it was started before.
            val from = accountId?.let { acc ->
                CalmApp.instance.store.progress(acc).first().firstOrNull { it.key == next.key }?.position
            } ?: 0L
            saveProgress() // of the episode that was playing
            releasePlayer()
            item = next
            episodeIndex = index
            urls = listOf(repo.api.episodeUrl(ep.id, ep.ext))
            urlIndex = 0
            resumeAt = from
            resetForItem()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) startPlayer()
            // Briefly show the controls so the new episode's title is visible.
            showControls()
        }
    }

    // ---------------- picture-in-picture (mini player) ----------------

    private fun pipParams(): PictureInPictureParams {
        val b = PictureInPictureParams.Builder()
            .setAspectRatio(videoAspect)
            .setActions(pipActions())
        if (Build.VERSION.SDK_INT >= 31) {
            b.setAutoEnterEnabled(player != null && playing && error == null)
            b.setSeamlessResizeEnabled(true)
        }
        return b.build()
    }

    private fun updatePip() {
        if (pipSupported) runCatching { setPictureInPictureParams(pipParams()) }
    }

    private fun enterPip() {
        if (pipSupported) runCatching { enterPictureInPictureMode(pipParams()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 12+ enters the mini player by itself (setAutoEnterEnabled).
        if (Build.VERSION.SDK_INT < 31 && player != null && playing && error == null) enterPip()
    }

    /** The system draws these and usually has room for three. */
    private fun pipActions(): List<RemoteAction> {
        val pause = if (playing) remoteAction(R.drawable.ic_pip_pause, "Pause", CMD_PAUSE)
        else remoteAction(R.drawable.ic_pip_play, "Play", CMD_PLAY)
        return when {
            live && channels.size > 1 -> listOf(
                remoteAction(R.drawable.ic_pip_previous, "Previous channel", CMD_PREVIOUS), pause,
                remoteAction(R.drawable.ic_pip_next, "Next channel", CMD_NEXT),
            )
            live -> listOf(pause)
            item?.type == "episode" && episodes.isNotEmpty() -> listOf(
                remoteAction(R.drawable.ic_pip_previous, "Previous episode", CMD_PREVIOUS, hasPrevious), pause,
                remoteAction(R.drawable.ic_pip_next, "Next episode", CMD_NEXT, hasNext),
            )
            else -> listOf(
                remoteAction(R.drawable.ic_pip_rewind, "Back 10 seconds", CMD_REWIND), pause,
                remoteAction(R.drawable.ic_pip_forward, "Forward 10 seconds", CMD_FORWARD),
            )
        }
    }

    private fun remoteAction(icon: Int, label: String, cmd: Int, enabled: Boolean = true): RemoteAction {
        val pi = PendingIntent.getBroadcast(
            this, cmd,
            Intent(ACTION_PIP).setPackage(packageName).putExtra(EXTRA_CMD, cmd),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return RemoteAction(PlatformIcon.createWithResource(this, icon), label, label, pi).apply { isEnabled = enabled }
    }

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(EXTRA_CMD, 0)) {
                CMD_PLAY -> play()
                CMD_PAUSE -> player?.pause()
                CMD_PREVIOUS -> if (hasPrevious) step(-1)
                CMD_NEXT -> if (hasNext) step(1)
                CMD_REWIND -> skip(-10_000)
                CMD_FORWARD -> skip(10_000)
            }
        }
    }

    // ---------------- playback ----------------

    override fun onStart() {
        super.onStart()
        startPlayer()
    }

    override fun onStop() {
        super.onStop()
        saveProgress()
        releasePlayer()
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(pipReceiver) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("pos", if (live) 0L else player?.currentPosition ?: resumeAt)
        outState.putStringArrayList("urls", ArrayList(urls))
        outState.putBoolean(EXTRA_LIVE, live)
        outState.putString(EXTRA_LIST, listId)
        outState.putString(EXTRA_ACCOUNT, accountId)
        item?.let { outState.putString("item", Json.encodeToString(SavedItem.serializer(), it)) }
    }

    private fun startPlayer() {
        if (urls.isEmpty()) { if (item?.type != "episode") error = "Nothing to play."; return }
        releasePlayer()
        val http = OkHttpDataSource.Factory(Net.client).setUserAgent(Net.USER_AGENT)
        val renderers = DefaultRenderersFactory(this)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        if (preferSoftwareDecoders) {
            // Some devices (and emulators) have hardware decoders that fail mid-stream.
            renderers.setMediaCodecSelector { mime, secure, tunneling ->
                MediaCodecUtil.getDecoderInfos(mime, secure, tunneling)
                    .sortedBy { if (it.softwareOnly) 0 else 1 }
            }
        }
        val exo = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http)))
            .setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE
                if (!live) readPlaying(exo)
                if (state == Player.STATE_READY) error = null
                if (state == Player.STATE_ENDED && !live) {
                    saveProgress()
                    // Play on into the next episode.
                    if (hasNext) window.decorView.post { if (player === exo) switchEpisode(episodeIndex + 1) }
                }
                if (state == Player.STATE_ENDED && live) {
                    // The server closed the live connection: reconnect after a short pause.
                    lifecycleScope.launch {
                        delay(1500)
                        if (player === exo) { exo.setMediaItem(mediaItem(urls[urlIndex])); exo.prepare() }
                    }
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = readPlaying(exo)

            override fun onTracksChanged(t: Tracks) { tracks = t }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width <= 0 || videoSize.height <= 0) return
                quality = Labels.quality(videoSize.width, videoSize.height)
                // The mini player only accepts ratios between 1:2.39 and 2.39:1.
                val ratio = (videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height).coerceIn(0.42f, 2.38f)
                videoAspect = Rational((ratio * 1000).roundToInt(), 1000)
                updatePip()
            }

            override fun onPlayerError(e: PlaybackException) {
                if (e.errorCode in 4000..4999 && !preferSoftwareDecoders) {
                    preferSoftwareDecoders = true
                    if (!live) resumeAt = exo.currentPosition
                    window.decorView.post { startPlayer() }
                    return
                }
                if (live && e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    exo.seekToDefaultPosition(); exo.prepare(); return
                }
                if (urlIndex < urls.lastIndex) {
                    urlIndex++
                    exo.setMediaItem(mediaItem(urls[urlIndex]))
                    exo.prepare()
                    return
                }
                buffering = false
                error = when (e.errorCode) {
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "The server refused this stream. Your account may be at its connection limit."
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Can't reach the stream. Check your connection."
                    else -> "This stream can't be played right now."
                }
                updatePip()
            }
        })
        exo.setMediaItem(mediaItem(urls[urlIndex]), if (live) C.TIME_UNSET else resumeAt)
        if (!live && speed != 1f) exo.setPlaybackSpeed(speed)
        exo.playWhenReady = true
        exo.prepare()
        player = exo
        playing = true
        playerView?.player = exo
        updatePip()
        scheduleHide()

        if (!live) {
            saveJob = lifecycleScope.launch {
                while (true) { delay(10_000); saveProgress() }
            }
        }
    }

    private fun mediaItem(url: String): MediaItem {
        val b = MediaItem.Builder().setUri(url)
        if (url.substringBefore('?').endsWith(".m3u8", true)) b.setMimeType(MimeTypes.APPLICATION_M3U8)
        return b.build()
    }

    private fun saveProgress() {
        val p = player ?: return
        val acc = accountId ?: return
        val it = item ?: return
        if (live) return
        val pos = p.currentPosition
        val dur = p.duration.takeIf { d -> d != C.TIME_UNSET && d > 0 } ?: return
        resumeAt = pos
        val ended = p.playbackState == Player.STATE_ENDED
        CalmApp.instance.appScope.launch {
            CalmApp.instance.store.saveProgress(acc, it.copy(position = if (ended) dur else pos, duration = dur))
        }
    }

    private fun releasePlayer() {
        saveJob?.cancel(); saveJob = null
        player?.let { if (!live) resumeAt = it.currentPosition; it.release() }
        player = null
        playerView?.player = null
    }

    companion object {
        private const val EXTRA_URLS = "urls"
        private const val EXTRA_LIVE = "live"
        private const val EXTRA_ACCOUNT = "account"
        private const val EXTRA_ITEM = "item"
        private const val EXTRA_START = "start"
        private const val EXTRA_LIST = "list"
        private const val ACTION_PIP = "com.calmtv.app.PIP_CONTROL"
        private const val EXTRA_CMD = "cmd"
        private const val CMD_PLAY = 1
        private const val CMD_PAUSE = 2
        private const val CMD_PREVIOUS = 3
        private const val CMD_NEXT = 4
        private const val CMD_REWIND = 5
        private const val CMD_FORWARD = 6

        fun start(
            context: Context, urls: List<String>, live: Boolean, accountId: String, item: SavedItem, startMs: Long = 0, list: String? = null,
        ) {
            context.startActivity(
                Intent(context, PlayerActivity::class.java)
                    .putStringArrayListExtra(EXTRA_URLS, ArrayList(urls))
                    .putExtra(EXTRA_LIVE, live)
                    .putExtra(EXTRA_ACCOUNT, accountId)
                    .putExtra(EXTRA_ITEM, Json.encodeToString(SavedItem.serializer(), item))
                    .putExtra(EXTRA_START, startMs)
                    .putExtra(EXTRA_LIST, list),
            )
        }
    }
}
