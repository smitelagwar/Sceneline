package com.example.core.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * Native AndroidX Media3 ExoPlayer implementation for LICENSED_MEDIA offline clips.
 * - Handles audio focus & headset disconnect (handleAudioBecomingNoisy)
 * - Runs a single 40ms tick coroutine ONLY while actively playing
 * - Guards seeks and A-B cue loops with a generation token to prevent stale callback races
 */
class Media3ScenePlayer(
    context: Context,
    private val scope: CoroutineScope,
    hasWordTiming: Boolean = false,
) : ScenePlayer {

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
        .build()

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
        .setHandleAudioBecomingNoisy(true)
        .build()

    override val capabilities: PlayerCapabilities = PlayerCapabilities(
        offlineCapable = true,
        exactClipLoop = true,
        wordTimingAvailable = hasWordTiming,
        supportedSpeeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f),
        externalTranscriptAvailable = true,
    )

    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val generation = AtomicLong(0L)
    private var tickerJob: Job? = null
    private var released = false
    private var hasExplicitSeekPending = false

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState != Player.STATE_ENDED) {
                hasExplicitSeekPending = false
            }
            syncFromExoPlayer(playbackState = playbackState, isPlaying = exoPlayer.isPlaying)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncFromExoPlayer(playbackState = exoPlayer.playbackState, isPlaying = isPlaying)
            if (isPlaying) {
                startTicker()
            } else {
                stopTicker()
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            _state.update { it.copy(positionMs = newPosition.positionMs.coerceAtLeast(0L)) }
        }

        override fun onPlayerError(error: PlaybackException) {
            stopTicker()
            _state.update {
                it.copy(
                    phase = PlaybackPhase.ERROR,
                    errorMessage = error.localizedMessage ?: "Oynatma hatası (${error.errorCodeName})",
                )
            }
        }
    }

    init {
        exoPlayer.addListener(listener)
    }

    override fun prepare(source: SceneMediaSource, initialSpeed: Float, autoPlay: Boolean) {
        if (released) return
        generation.incrementAndGet()
        stopTicker()

        when (source) {
            is SceneMediaSource.BundledAsset -> {
                val uri = Uri.parse("asset:///${source.assetPath}")
                _state.update {
                    it.copy(
                        phase = PlaybackPhase.LOADING,
                        positionMs = source.startPositionMs.coerceAtLeast(0L),
                        durationMs = source.durationMs.coerceAtLeast(0L),
                        playbackSpeed = initialSpeed,
                        loopBounds = null,
                        errorMessage = null,
                    )
                }
                exoPlayer.setMediaItem(MediaItem.fromUri(uri))
                exoPlayer.playbackParameters = PlaybackParameters(initialSpeed)
                exoPlayer.prepare()
                if (source.startPositionMs > 0L) {
                    exoPlayer.seekTo(source.startPositionMs)
                }
                exoPlayer.playWhenReady = autoPlay
            }

            is SceneMediaSource.YouTubeReference -> {
                // Hard architectural boundary (ADR-02): YouTube streams NEVER enter ExoPlayer.
                throw IllegalArgumentException(
                    "Media3ScenePlayer only handles LICENSED_MEDIA; use YouTubeScenePlayer for ONLINE_YOUTUBE.",
                )
            }
        }
    }

    override fun play() {
        if (released) return
        if (exoPlayer.playbackState == Player.STATE_ENDED && !hasExplicitSeekPending) {
            exoPlayer.seekTo(0L)
        }
        hasExplicitSeekPending = false
        exoPlayer.play()
    }

    override fun pause() {
        if (released) return
        exoPlayer.pause()
    }

    override fun togglePlayPause() {
        if (released) return
        if (exoPlayer.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    override fun seekTo(positionMs: Long) {
        if (released) return
        generation.incrementAndGet()
        val maxDuration = currentDurationMs()
        val clamped = if (maxDuration > 0L) positionMs.coerceIn(0L, maxDuration) else positionMs.coerceAtLeast(0L)
        hasExplicitSeekPending = true
        exoPlayer.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
        if (exoPlayer.isPlaying) {
            startTicker()
        }
    }

    override fun setSpeed(speed: Float) {
        if (released) return
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        exoPlayer.playbackParameters = PlaybackParameters(safeSpeed)
        _state.update { it.copy(playbackSpeed = safeSpeed) }
    }

    override fun setMuted(muted: Boolean) {
        if (released) return
        exoPlayer.volume = if (muted) 0f else 1f
        _state.update { it.copy(isMuted = muted) }
    }

    override fun setCueLoop(bounds: CueLoopBounds?) {
        if (released) return
        generation.incrementAndGet()
        _state.update { it.copy(loopBounds = bounds) }
        if (bounds != null) {
            val pos = exoPlayer.currentPosition
            if (pos < bounds.startMs || pos >= bounds.endMs) {
                exoPlayer.seekTo(bounds.startMs)
                _state.update { it.copy(positionMs = bounds.startMs) }
            }
        }
        if (exoPlayer.isPlaying) {
            startTicker()
        }
    }

    override fun release() {
        if (released) return
        released = true
        generation.incrementAndGet()
        stopTicker()
        exoPlayer.removeListener(listener)
        exoPlayer.release()
    }

    private fun currentDurationMs(): Long {
        val reported = exoPlayer.duration
        return if (reported != C.TIME_UNSET && reported > 0L) reported else _state.value.durationMs
    }

    private fun syncFromExoPlayer(playbackState: Int, isPlaying: Boolean) {
        if (released) return
        val duration = currentDurationMs()
        val position = exoPlayer.currentPosition.coerceAtLeast(0L)
        val phase = when {
            playbackState == Player.STATE_BUFFERING -> PlaybackPhase.BUFFERING
            playbackState == Player.STATE_ENDED -> PlaybackPhase.ENDED
            playbackState == Player.STATE_IDLE -> PlaybackPhase.IDLE
            isPlaying -> PlaybackPhase.PLAYING
            playbackState == Player.STATE_READY -> PlaybackPhase.PAUSED
            else -> PlaybackPhase.READY
        }
        _state.update {
            it.copy(
                phase = phase,
                positionMs = position,
                durationMs = duration,
                errorMessage = if (phase == PlaybackPhase.ERROR) it.errorMessage else null,
            )
        }
    }

    private fun startTicker() {
        stopTicker()
        val activeGen = generation.get()
        tickerJob = scope.launch {
            while (isActive && !released && exoPlayer.isPlaying) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val loop = _state.value.loopBounds
                if (loop != null && pos >= loop.endMs && generation.get() == activeGen) {
                    exoPlayer.seekTo(loop.startMs)
                    _state.update { it.copy(positionMs = loop.startMs) }
                } else {
                    _state.update { current ->
                        if (current.positionMs == pos) current else current.copy(positionMs = pos)
                    }
                }
                delay(ACTIVE_TICK_INTERVAL_MS)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    companion object {
        private const val ACTIVE_TICK_INTERVAL_MS = 40L
    }
}
