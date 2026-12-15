package com.example.core.media

import androidx.compose.runtime.Immutable
import com.example.core.model.MediaProvider
import kotlinx.coroutines.flow.StateFlow

@Immutable
data class PlayerCapabilities(
    val offlineCapable: Boolean,
    val exactClipLoop: Boolean,
    val wordTimingAvailable: Boolean,
    val supportedSpeeds: List<Float>,
    val externalTranscriptAvailable: Boolean,
)

enum class PlaybackPhase {
    IDLE,
    LOADING,
    READY,
    PLAYING,
    PAUSED,
    BUFFERING,
    ENDED,
    ERROR,
}

@Immutable
data class CueLoopBounds(
    val cueId: String,
    val startMs: Long,
    val endMs: Long,
)

@Immutable
data class PlayerState(
    val phase: PlaybackPhase = PlaybackPhase.IDLE,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val loopBounds: CueLoopBounds? = null,
    val errorMessage: String? = null,
    val isMuted: Boolean = false,
) {
    val isPlaying: Boolean get() = phase == PlaybackPhase.PLAYING
}

sealed interface SceneMediaSource {
    val clipId: String
    val provider: MediaProvider

    data class BundledAsset(
        override val clipId: String,
        val assetPath: String,
        val durationMs: Long,
        val startPositionMs: Long = 0L,
    ) : SceneMediaSource {
        override val provider: MediaProvider = MediaProvider.LICENSED_MEDIA
    }

    /**
     * Online-only official YouTube IFrame reference (A3).
     * Never carries a local/remote video stream URL or offline download flag.
     */
    data class YouTubeReference(
        override val clipId: String,
        val videoId: String,
        val startSeconds: Int,
        val endSeconds: Int,
        val hasLicensedTranscript: Boolean,
    ) : SceneMediaSource {
        override val provider: MediaProvider = MediaProvider.ONLINE_YOUTUBE
    }
}

/**
 * Unified player abstraction (05_ANDROID_MIMARI_VE_VERI.md).
 * Media3ScenePlayer handles offline LICENSED_MEDIA; YouTubeScenePlayer handles online-only
 * ONLINE_YOUTUBE via the official IFrame Player API without conflating capabilities.
 */
interface ScenePlayer {
    val state: StateFlow<PlayerState>
    val capabilities: PlayerCapabilities
    fun prepare(source: SceneMediaSource, initialSpeed: Float = 1.0f, autoPlay: Boolean = false)
    fun play()
    fun pause()
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun setSpeed(speed: Float)
    fun setMuted(muted: Boolean) {}
    fun setCueLoop(bounds: CueLoopBounds?)
    fun release()
}
