package com.example.data.catalog

import kotlinx.serialization.Serializable

@Serializable
data class PilotCatalogDto(
    val schemaVersion: Int,
    val catalogVersion: String,
    val rightsSummary: RightsSummaryDto,
    val sourcesById: Map<String, RightsSummaryDto> = emptyMap(),
    val clips: List<PilotClipDto>,
)

@Serializable
data class RightsSummaryDto(
    val sourceId: String,
    val sourceTitle: String,
    val provider: String,
    val license: String,
    val licenseUrl: String,
    val attribution: String,
    val sourceUrl: String,
    val evidenceUrl: String = "",
    val sourceSha1: String = "",
    val subtitleSourceUrl: String = "",
    val subtitleRevision: String = "",
    val subtitleSha256: String = "",
    val checkedAt: String = "",
    val state: String,
    val canDownload: Boolean = false,
    val canAdapt: Boolean = false,
    val canDistribute: Boolean = false,
    val canTranslate: Boolean = false,
)

@Serializable
data class PilotClipDto(
    val clipId: String,
    val sourceId: String,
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
    val cues: List<PilotCueDto>,
)

@Serializable
data class PilotWordTimingDto(
    val ordinal: Int,
    val display: String,
    val startMs: Long? = null,
    val endMs: Long? = null,
    val confidence: Float? = null,
)

@Serializable
data class PilotCueDto(
    val cueId: String,
    val ordinal: Int,
    val startMs: Long,
    val endMs: Long,
    val textEn: String,
    val textTr: String,
    val speaker: String? = null,
    val timingSource: String = "SRT",
    val noteTr: String? = null,
    val wordTimings: List<PilotWordTimingDto> = emptyList(),
)
