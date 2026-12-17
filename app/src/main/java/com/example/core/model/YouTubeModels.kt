package com.example.core.model

import androidx.compose.runtime.Immutable

/**
 * Policy state governing whether an online YouTube reference may show a full EN/TR transcript.
 * Per 03_MEDYA_TELIF_ICERIK_HATTI.md: YouTube captions are NEVER scraped. Full lines are shown
 * ONLY when a separately verified open/owner-licensed transcript exists; otherwise only
 * SceneLine's original study guide and focus vocabulary are displayed.
 */
enum class TranscriptLicenseState {
    VERIFIED_OPEN_LICENSE,
    REFERENCE_ONLY_NO_TRANSCRIPT,
}

@Immutable
data class YouTubeFocusVocab(
    val term: String,
    val contextSentenceEn: String,
    val contextSentenceTr: String,
    val cefrHint: String,
    val noteTr: String,
)

@Immutable
data class YouTubeReferenceClip(
    val referenceId: String,
    val videoId: String,
    val title: String,
    val subtitleTr: String,
    val channelName: String,
    val channelUrl: String,
    val watchUrl: String,
    val oEmbedVerifiedAt: String,
    val startSeconds: Int,
    val endSeconds: Int,
    val cefrEstimate: String,
    val topic: String,
    val accent: String,
    val transcriptLicenseState: TranscriptLicenseState,
    val transcriptLicenseLabel: String?,
    val transcriptAttribution: String?,
    val transcriptSourceUrl: String?,
    val linkedOfflineClipId: String?,
    val originalStudyGuideTr: String,
    val listeningTipsTr: List<String>,
    val focusVocab: List<YouTubeFocusVocab>,
    val licensedCues: List<SceneCue>,
) {
    val provider: MediaProvider get() = MediaProvider.ONLINE_YOUTUBE
    val hasLicensedTranscript: Boolean
        get() = transcriptLicenseState == TranscriptLicenseState.VERIFIED_OPEN_LICENSE && licensedCues.isNotEmpty()
    val segmentDurationSeconds: Int get() = (endSeconds - startSeconds).coerceAtLeast(1)
    val isVerticalShort: Boolean get() = watchUrl.contains("/shorts/")
}

@Immutable
data class YouTubeReferenceCatalog(
    val schemaVersion: Int,
    val catalogVersion: String,
    val verifiedAt: String,
    val clips: List<YouTubeReferenceClip>,
)
