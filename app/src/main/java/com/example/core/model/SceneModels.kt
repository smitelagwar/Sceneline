package com.example.core.model

import androidx.compose.runtime.Immutable
import com.example.core.design.ThemePreference

enum class MediaProvider {
    LICENSED_MEDIA,
    ONLINE_YOUTUBE, // Reserved for A3 official IFrame adapter; never mixed with offline assets
}

enum class TimingSource {
    SRT,
    VTT,
    ASR,
    FORCED_ALIGNMENT,
    MANUAL,
}

enum class SubtitleMode {
    EN_TR,
    EN_ONLY,
    OFF,
}

@Immutable
data class RightsRecord(
    val sourceId: String,
    val sourceTitle: String,
    val provider: MediaProvider,
    val license: String,
    val licenseUrl: String,
    val attribution: String,
    val sourceUrl: String,
    val sourceSha1: String,
    val subtitleSourceUrl: String,
    val subtitleRevision: String,
    val subtitleSha256: String,
    val checkedAt: String,
    val state: String,
    val canDownload: Boolean,
    val canAdapt: Boolean,
    val canDistribute: Boolean,
    val canTranslate: Boolean,
)

/**
 * Verified per-word timestamp contract (04_ALTYAZI_SENKRON_CEVIRI.md).
 * startMs/endMs are nullable: if forced alignment or manual timestamps are unavailable,
 * they stay null and UI strictly remains at cue-level (never evenly divided fake karaoke).
 */
@Immutable
data class WordTiming(
    val cueId: String,
    val ordinal: Int,
    val display: String,
    val startMs: Long?,
    val endMs: Long?,
    val confidence: Float? = null,
) {
    val hasValidRange: Boolean
        get() = startMs != null && endMs != null && endMs > startMs && startMs >= 0L
}

@Immutable
data class SceneCue(
    val cueId: String,
    val clipId: String,
    val ordinal: Int,
    val startMs: Long,
    val endMs: Long,
    val textEn: String,
    val textTr: String,
    val speaker: String?,
    val timingSource: TimingSource,
    val noteTr: String?,
    val wordTimings: List<WordTiming> = emptyList(),
) {
    val hasVerifiedWordTimings: Boolean
        get() = (timingSource == TimingSource.FORCED_ALIGNMENT || timingSource == TimingSource.MANUAL) &&
            wordTimings.isNotEmpty() &&
            wordTimings.any { it.hasValidRange }
}

@Immutable
data class SceneClip(
    val clipId: String,
    val sourceId: String,
    val provider: MediaProvider,
    val title: String,
    val subtitleTr: String,
    val topic: String,
    val accent: String,
    val cefrEstimate: String,
    val durationMs: Long,
    val originalStartMs: Long,
    val originalEndMs: Long,
    val mediaAssetPath: String,
    val mediaSha256: String,
    val mediaBytes: Long,
    val thumbAssetPath: String,
    val qualityState: String,
    val hasWordTiming: Boolean,
    val focusExpression: String,
    val focusNoteTr: String,
    val cues: List<SceneCue>,
    val rights: RightsRecord,
)

@Immutable
data class PlaybackProgress(
    val clipId: String,
    val lastPositionMs: Long,
    val durationMs: Long,
    val replayCount: Int,
    val watchCount: Int,
    val completed: Boolean,
    val lastWatchedAtEpochMs: Long,
)

@Immutable
data class SavedCue(
    val cueId: String,
    val clipId: String,
    val clipTitle: String,
    val startMs: Long,
    val endMs: Long,
    val textEn: String,
    val textTr: String,
    val noteTr: String?,
    val savedAtEpochMs: Long,
)

@Immutable
data class UserPreferences(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val defaultSpeed: Float = 1.0f,
    val reducedMotion: Boolean = false,
    val defaultSubtitleMode: SubtitleMode = SubtitleMode.EN_TR,
    val wifiOnlyDownloads: Boolean = true,
    val storageQuotaMb: Int = 250,
)

@Immutable
data class PilotCatalog(
    val schemaVersion: Int,
    val catalogVersion: String,
    val rights: RightsRecord,
    val clips: List<SceneClip>,
    val sourcesById: Map<String, RightsRecord> = mapOf(rights.sourceId to rights),
)
