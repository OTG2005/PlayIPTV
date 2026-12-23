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
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.calmtv.app.CalmApp
import com.calmtv.app.R
import com.calmtv.app.Session
import com.calmtv.app.data.Episode
import com.calmtv.app.data.Net
import com.calmtv.app.data.Repository
import com.calmtv.app.data.SavedItem
import com.calmtv.app.ui.episodeLabel
import com.calmtv.app.ui.theme.CalmTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

/**
 * Full-screen player.
 * - Live channels try each url in turn (HLS, then TS) and reconnect when the server drops them.
 * - Movies and episodes save their position every 10 seconds and when the player closes.
 * - Episodes get previous/next buttons and play on into the next episode.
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
    private var live = false
    private var accountId: String? = null
    private var item: SavedItem? = null
    private var resumeAt = 0L
    private var saveJob: Job? = null
    private var preferSoftwareDecoders = false

    // Episodes of the series being watched, in viewing order (empty for live and movies).
    private var episodes: List<Episode> = emptyList()
    private var episodeIndex = -1
    private var episodesJob: Job? = null
    private val hasPrevious get() = episodeIndex > 0
    private val hasNext get() = episodeIndex in 0 until episodes.lastIndex

    private lateinit var audio: AudioManager
    private var maxVolume = 15
    private var gestureBase = 0f
    private var seekBase = 0L
    private var levelHideJob: Job? = null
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

    @SuppressLint("SourceLockedOrientationActivity")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readIntent(intent)
        savedInstanceState?.getLong("pos")?.let { resumeAt = it }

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
            playerView?.useController = !inPip
            gestureLayout?.gesturesEnabled = !inPip
            if (inPip) { activeLevel = null; seekPreview = null }
            // Closing the mini player stops the activity first; then it should go away for good.
            if (!inPip && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) finish()
        }
        updatePip()

        setContent {
            CalmTheme(dark = true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx -> createPlayerViews(ctx) },
                    )

                    if (buffering && error == null) {
                        CircularProgressIndicator(
                            Modifier.align(Alignment.Center),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp,
                        )
                    }

                    if (!inPip) {
                        TopBar(Modifier.align(Alignment.TopCenter))
                        LevelSliders()
                        seekPreview?.let { SeekBubble(it, Modifier.align(Alignment.Center)) }
                        error?.let { msg ->
                            Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(msg, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                                TextButton(onClick = { error = null; urlIndex = 0; startPlayer() }) { Text("Try again") }
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------------- UI ----------------

    private fun createPlayerViews(ctx: Context): GestureLayout {
        val pv = PlayerView(ctx).apply {
            setShowSubtitleButton(true)
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            controllerShowTimeoutMs = 3500
            setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
                controlsVisible = v == android.view.View.VISIBLE
                gestureLayout?.bottomExclusionPx = dp(if (controlsVisible) 96 else 32)
                if (controlsVisible) refreshVolume()
            })
            player = this@PlayerActivity.player?.let(::EpisodePlayer)
        }
        playerView = pv
        refreshNavigation()
        return GestureLayout(ctx).apply {
            addView(pv)
            listener = gestureListener
            bottomExclusionPx = dp(96)
            gestureLayout = this
        }
    }

    @androidx.compose.runtime.Composable
    private fun TopBar(modifier: Modifier) {
        AnimatedVisibility(controlsVisible || error != null, modifier, enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                    .safeDrawingPadding()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { finish() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                }
                Column(Modifier.padding(start = 4.dp).weight(1f)) {
                    Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    subtitle?.let {
                        Text(it, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (pipSupported) {
                    IconButton(onClick = { enterPip() }) {
                        Icon(Icons.Rounded.PictureInPictureAlt, "Mini player", tint = Color.White)
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun androidx.compose.foundation.layout.BoxScope.LevelSliders() {
        val idle = activeLevel == null && controlsVisible && error == null
        val sliderStart = { g: Gesture -> levelHideJob?.cancel(); activeLevel = g }
        val sliderEnd: () -> Unit = { hideLevelSoon(); playerView?.showController() }
        AnimatedVisibility(
            idle || activeLevel == Gesture.BRIGHTNESS,
            Modifier.align(Alignment.CenterStart).safeDrawingPadding().padding(start = 20.dp),
            enter = fadeIn(), exit = fadeOut(),
        ) {
            VerticalLevel(
                Icons.Rounded.BrightnessMedium, "Brightness", brightness, activeLevel == Gesture.BRIGHTNESS,
                onChange = ::changeBrightness, onDragStart = { sliderStart(Gesture.BRIGHTNESS) }, onDragEnd = sliderEnd,
            )
        }
        AnimatedVisibility(
            idle || activeLevel == Gesture.VOLUME,
            Modifier.align(Alignment.CenterEnd).safeDrawingPadding().padding(end = 20.dp),
            enter = fadeIn(), exit = fadeOut(),
        ) {
            VerticalLevel(
                if (volume < 0.01f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, "Volume", volume, activeLevel == Gesture.VOLUME,
                onChange = ::changeVolume, onDragStart = { sliderStart(Gesture.VOLUME) }, onDragEnd = sliderEnd,
            )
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
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val handled = super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_UP &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) window.decorView.postDelayed({ refreshVolume() }, 50)
        return handled
    }

    // ---------------- intent & episodes ----------------

    private fun readIntent(intent: Intent) {
        urls = intent.getStringArrayListExtra(EXTRA_URLS).orEmpty()
        urlIndex = 0
        live = intent.getBooleanExtra(EXTRA_LIVE, false)
        accountId = intent.getStringExtra(EXTRA_ACCOUNT)
        item = intent.getStringExtra(EXTRA_ITEM)?.let { runCatching { Json.decodeFromString(SavedItem.serializer(), it) }.getOrNull() }
        title = item?.name.orEmpty()
        subtitle = item?.subtitle
        resumeAt = intent.getLongExtra(EXTRA_START, 0L)
        preferSoftwareDecoders = false
        error = null
        loadEpisodes()
    }

    /** Another channel or video was opened while this player was alive (usually in the mini player). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        saveProgress()
        releasePlayer()
        readIntent(intent)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) startPlayer()
    }

    private suspend fun repository(): Repository? {
        val s = CalmApp.instance.session.first { it !is Session.Loading }
        return (s as? Session.Ready)?.repo?.takeIf { it.account.id == accountId }
    }

    /** Fetches the whole series so the player can step between episodes. */
    private fun loadEpisodes() {
        episodesJob?.cancel()
        episodes = emptyList()
        episodeIndex = -1
        refreshNavigation()
        val current = item ?: return
        val seriesId = current.seriesId ?: return
        if (current.type != "episode") return
        episodesJob = lifecycleScope.launch {
            val repo = repository() ?: return@launch
            val info = runCatching { repo.api.seriesInfo(seriesId, current.name) }.getOrNull() ?: return@launch
            val list = info.seasons.toSortedMap().values.flatMap { eps -> eps.sortedBy { it.number } }
            episodes = list
            episodeIndex = list.indexOfFirst { it.id == item?.id }
            refreshNavigation()
            updatePip()
        }
    }

    private fun switchEpisode(index: Int) {
        val ep = episodes.getOrNull(index) ?: return
        val current = item ?: return
        saveProgress()
        releasePlayer()
        episodeIndex = index
        val next = current.copy(id = ep.id, ext = ep.ext, subtitle = ep.episodeLabel(), position = 0, duration = 0)
        item = next
        title = next.name
        subtitle = next.subtitle
        error = null
        buffering = true
        refreshNavigation()
        lifecycleScope.launch {
            val repo = repository() ?: return@launch
            urls = listOf(repo.api.episodeUrl(ep.id, ep.ext))
            urlIndex = 0
            // Pick up where this episode was left, if it was started before.
            resumeAt = accountId?.let { acc ->
                CalmApp.instance.store.progress(acc).first().firstOrNull { it.key == next.key }?.position
            } ?: 0L
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && item?.id == ep.id) {
                startPlayer()
                // Briefly show the controls so the new episode's title is visible.
                if (!inPip) playerView?.showController()
            }
        }
    }

    /** Shows the previous/next buttons for episodes and re-reads whether each is available. */
    private fun refreshNavigation() {
        val pv = playerView ?: return
        val isEpisode = item?.type == "episode"
        // Both calls make the controller re-check the commands EpisodePlayer reports.
        pv.setShowPreviousButton(isEpisode)
        pv.setShowNextButton(isEpisode)
    }

    /** Makes the controller's previous/next buttons (and the mini player's) switch episodes. */
    private inner class EpisodePlayer(p: Player) : ForwardingPlayer(p) {
        private val navCommands = intArrayOf(
            COMMAND_SEEK_TO_PREVIOUS, COMMAND_SEEK_TO_NEXT,
            COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        )

        override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
            .removeAll(*navCommands)
            .addIf(COMMAND_SEEK_TO_PREVIOUS, hasPrevious)
            .addIf(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, hasPrevious)
            .addIf(COMMAND_SEEK_TO_NEXT, hasNext)
            .addIf(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, hasNext)
            .build()

        override fun isCommandAvailable(command: Int) = availableCommands.contains(command)
        override fun hasPreviousMediaItem() = hasPrevious
        override fun hasNextMediaItem() = hasNext
        override fun seekToPrevious() = goTo(episodeIndex - 1)
        override fun seekToPreviousMediaItem() = goTo(episodeIndex - 1)
        override fun seekToNext() = goTo(episodeIndex + 1)
        override fun seekToNextMediaItem() = goTo(episodeIndex + 1)

        // Post, so the player isn't released while it is still handling the button press.
        private fun goTo(index: Int) {
            if (index in episodes.indices) window.decorView.post { switchEpisode(index) }
        }
    }

    // ---------------- picture-in-picture (mini player) ----------------

    private fun pipParams(): PictureInPictureParams {
        val b = PictureInPictureParams.Builder()
            .setAspectRatio(videoAspect)
            .setActions(pipActions())
        if (Build.VERSION.SDK_INT >= 31) {
            b.setAutoEnterEnabled(player?.playWhenReady == true && error == null)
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
        if (Build.VERSION.SDK_INT < 31 && player?.playWhenReady == true && error == null) enterPip()
    }

    private fun pipActions(): List<RemoteAction> {
        val isEpisode = item?.type == "episode" && episodes.isNotEmpty()
        val list = mutableListOf<RemoteAction>()
        if (isEpisode) list += remoteAction(R.drawable.ic_pip_previous, "Previous episode", CMD_PREVIOUS, hasPrevious)
        list += if (player?.playWhenReady == true) remoteAction(R.drawable.ic_pip_pause, "Pause", CMD_PAUSE)
        else remoteAction(R.drawable.ic_pip_play, "Play", CMD_PLAY)
        if (isEpisode) list += remoteAction(R.drawable.ic_pip_next, "Next episode", CMD_NEXT, hasNext)
        return list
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
                CMD_PLAY -> player?.play()
                CMD_PAUSE -> player?.pause()
                CMD_PREVIOUS -> if (hasPrevious) switchEpisode(episodeIndex - 1)
                CMD_NEXT -> if (hasNext) switchEpisode(episodeIndex + 1)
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
        player?.let { if (!live) outState.putLong("pos", it.currentPosition) }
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

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = updatePip()

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width <= 0 || videoSize.height <= 0) return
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
        exo.playWhenReady = true
        exo.prepare()
        player = exo
        playerView?.player = EpisodePlayer(exo)
        refreshNavigation()
        updatePip()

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

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val EXTRA_URLS = "urls"
        private const val EXTRA_LIVE = "live"
        private const val EXTRA_ACCOUNT = "account"
        private const val EXTRA_ITEM = "item"
        private const val EXTRA_START = "start"
        private const val ACTION_PIP = "com.calmtv.app.PIP_CONTROL"
        private const val EXTRA_CMD = "cmd"
        private const val CMD_PLAY = 1
        private const val CMD_PAUSE = 2
        private const val CMD_PREVIOUS = 3
        private const val CMD_NEXT = 4

        fun start(context: Context, urls: List<String>, live: Boolean, accountId: String, item: SavedItem, startMs: Long = 0) {
            context.startActivity(
                Intent(context, PlayerActivity::class.java)
                    .putStringArrayListExtra(EXTRA_URLS, ArrayList(urls))
                    .putExtra(EXTRA_LIVE, live)
                    .putExtra(EXTRA_ACCOUNT, accountId)
                    .putExtra(EXTRA_ITEM, Json.encodeToString(SavedItem.serializer(), item))
                    .putExtra(EXTRA_START, startMs),
            )
        }
    }
}
