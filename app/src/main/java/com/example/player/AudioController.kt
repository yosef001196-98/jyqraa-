package com.example.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.util.CrashLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlayerPlaybackState(
    val isConnected: Boolean = false,
    val hasMedia: Boolean = false,
    val isPlaying: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val currentLoadedPath: String? = null,
)

class AudioController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: ExoPlayer? = null
    private var tickerJob: Job? = null

    private val _state = MutableStateFlow(PlayerPlaybackState())
    val state: StateFlow<PlayerPlaybackState> = _state.asStateFlow()

    private val _playbackEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val playbackEnded: SharedFlow<Unit> = _playbackEnded.asSharedFlow()

    private var desiredSpeed: Float = 1.0f

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncStateFromPlayer()
            if (isPlaying) startTicker() else stopTicker()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncStateFromPlayer()
            if (playbackState == Player.STATE_ENDED) {
                _playbackEnded.tryEmit(Unit)
            }
        }

        override fun onEvents(player: Player, events: Player.Events) {
            syncStateFromPlayer()
        }
    }

    private fun getOrCreatePlayer(): ExoPlayer {
        player?.let { return it }
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()

        return ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .also { exo ->
                exo.addListener(playerListener)
                exo.playbackParameters = PlaybackParameters(desiredSpeed, 1.0f)
                player = exo
                _state.value = _state.value.copy(isConnected = true, playbackSpeed = desiredSpeed)
            }
    }

    fun loadAudio(
        audioPath: String?,
        chapterTitle: String,
        storyTitle: String,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = false,
    ) {
        // A missing, moved or corrupt audio file must leave the reader usable, not kill the app.
        try {
            loadAudioUnsafe(audioPath, chapterTitle, storyTitle, startPositionMs, autoPlay)
        } catch (e: Exception) {
            CrashLog.crumb("loadAudio failed for ${audioPath ?: "null"}: ${e.message}")
            clearMedia()
        }
    }

    private fun loadAudioUnsafe(
        audioPath: String?,
        chapterTitle: String,
        storyTitle: String,
        startPositionMs: Long,
        autoPlay: Boolean,
    ) {
        if (audioPath.isNullOrBlank() || !File(audioPath).exists()) {
            clearMedia()
            return
        }

        val exo = getOrCreatePlayer()
        val safeStartMs = startPositionMs.coerceAtLeast(0L)
        val currentPath = _state.value.currentLoadedPath
        if (currentPath == audioPath && exo.mediaItemCount > 0) {
            if (safeStartMs > 0L) {
                exo.seekTo(safeStartMs)
            }
            if (autoPlay && !exo.isPlaying) {
                exo.play()
            }
            syncStateFromPlayer()
            return
        }

        val uri = Uri.fromFile(File(audioPath))
        val metadata = MediaMetadata.Builder()
            .setTitle(chapterTitle)
            .setArtist(storyTitle)
            .setAlbumTitle(storyTitle)
            .build()
        val item = MediaItem.Builder()
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()

        exo.setMediaItem(item, safeStartMs)
        exo.playbackParameters = PlaybackParameters(desiredSpeed, 1.0f)
        exo.prepare()
        if (autoPlay) {
            exo.play()
        }
        _state.value = _state.value.copy(
            hasMedia = true,
            currentLoadedPath = audioPath,
            currentPositionMs = safeStartMs,
        )
        syncStateFromPlayer()
    }

    fun clearMedia() {
        stopTicker()
        player?.run {
            pause()
            clearMediaItems()
        }
        _state.value = _state.value.copy(
            hasMedia = false,
            isPlaying = false,
            currentPositionMs = 0L,
            durationMs = 0L,
            currentLoadedPath = null,
        )
    }

    fun togglePlayPause() {
        val exo = player ?: return
        if (!_state.value.hasMedia) return
        if (exo.isPlaying) {
            exo.pause()
        } else {
            if (exo.playbackState == Player.STATE_ENDED) {
                exo.seekTo(0L)
            }
            exo.play()
        }
    }

    fun play() {
        val exo = player ?: return
        if (_state.value.hasMedia) {
            if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0L)
            exo.play()
        }
    }

    fun pause() {
        player?.pause()
    }

    fun seekTo(positionMs: Long) {
        val exo = player ?: return
        val dur = exo.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, dur)
        exo.seekTo(target)
        _state.value = _state.value.copy(currentPositionMs = target)
    }

    fun seekBy(deltaMs: Long) {
        val exo = player ?: return
        val current = exo.currentPosition.coerceAtLeast(0L)
        seekTo(current + deltaMs)
    }

    fun setSpeed(speed: Float) {
        val safe = speed.coerceIn(0.5f, 2.0f)
        desiredSpeed = safe
        player?.playbackParameters = PlaybackParameters(safe, 1.0f)
        _state.value = _state.value.copy(playbackSpeed = safe)
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                syncStateFromPlayer()
                // Four updates a second is plenty for a seek bar and a sentence highlight, and
                // every one of these wakes the whole screen to redraw. It used to be twenty.
                delay(250L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun syncStateFromPlayer() {
        val exo = player ?: return
        val dur = exo.duration.takeIf { it > 0L } ?: 0L
        val pos = exo.currentPosition.coerceAtLeast(0L)
        _state.value = _state.value.copy(
            hasMedia = exo.mediaItemCount > 0,
            isPlaying = exo.isPlaying,
            currentPositionMs = pos,
            durationMs = dur,
            playbackSpeed = exo.playbackParameters.speed,
        )
    }

    fun release() {
        stopTicker()
        player?.removeListener(playerListener)
        player?.release()
        player = null
    }
}
