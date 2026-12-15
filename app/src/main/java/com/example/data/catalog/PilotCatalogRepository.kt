package com.example.data.catalog

import android.content.Context
import com.example.core.model.MediaProvider
import com.example.core.model.PilotCatalog
import com.example.core.model.RightsRecord
import com.example.core.model.SceneClip
import com.example.core.model.SceneCue
import com.example.core.model.TimingSource
import com.example.core.model.WordTiming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class PilotCatalogRepository(
    private val context: Context,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    private val mutex = Mutex()
    @Volatile
    private var cachedCatalog: PilotCatalog? = null

    suspend fun getCatalog(): PilotCatalog {
        cachedCatalog?.let { return it }
        return mutex.withLock {
            cachedCatalog?.let { return it }
            withContext(Dispatchers.IO) {
                val raw = context.assets.open(SEED_ASSET_PATH).bufferedReader().use { it.readText() }
                val dto = json.decodeFromString(PilotCatalogDto.serializer(), raw)
                mapAndValidate(dto).also { cachedCatalog = it }
            }
        }
    }

    suspend fun getClipById(clipId: String): SceneClip? =
        getCatalog().clips.firstOrNull { it.clipId == clipId }

    private fun mapRights(dto: RightsSummaryDto): RightsRecord {
        val provider = runCatching { MediaProvider.valueOf(dto.provider) }
            .getOrDefault(MediaProvider.LICENSED_MEDIA)
        return RightsRecord(
            sourceId = dto.sourceId,
            sourceTitle = dto.sourceTitle,
            provider = provider,
            license = dto.license,
            licenseUrl = dto.licenseUrl,
            attribution = dto.attribution,
            sourceUrl = dto.sourceUrl,
            sourceSha1 = dto.sourceSha1,
            subtitleSourceUrl = dto.subtitleSourceUrl,
            subtitleRevision = dto.subtitleRevision,
            subtitleSha256 = dto.subtitleSha256,
            checkedAt = dto.checkedAt,
            state = dto.state,
            canDownload = dto.canDownload,
            canAdapt = dto.canAdapt,
            canDistribute = dto.canDistribute,
            canTranslate = dto.canTranslate,
        )
    }

    private fun mapAndValidate(dto: PilotCatalogDto): PilotCatalog {
        val primaryRights = mapRights(dto.rightsSummary)
        val resolvedSources = buildMap<String, RightsRecord> {
            put(primaryRights.sourceId, primaryRights)
            dto.sourcesById.forEach { (id, srcDto) ->
                put(id, mapRights(srcDto))
            }
        }

        val clips = dto.clips
            .filter { clipDto ->
                val clipRights = resolvedSources[clipDto.sourceId] ?: primaryRights
                clipDto.qualityState == "READY" &&
                    clipDto.durationMs > 0L &&
                    clipRights.state == "APPROVED"
            }
            .map { clipDto ->
                val clipRights = resolvedSources[clipDto.sourceId] ?: primaryRights
                val cues = clipDto.cues
                    .filter { it.endMs > it.startMs && it.textEn.isNotBlank() }
                    .sortedBy { it.startMs }
                    .mapIndexed { index, cueDto ->
                        val mappedWordTimings = cueDto.wordTimings.map { wt ->
                            WordTiming(
                                cueId = cueDto.cueId,
                                ordinal = wt.ordinal,
                                display = wt.display,
                                startMs = wt.startMs,
                                endMs = wt.endMs,
                                confidence = wt.confidence,
                            )
                        }
                        SceneCue(
                            cueId = cueDto.cueId,
                            clipId = clipDto.clipId,
                            ordinal = index + 1,
                            startMs = cueDto.startMs,
                            endMs = cueDto.endMs,
                            textEn = cueDto.textEn.trim(),
                            textTr = cueDto.textTr.trim(),
                            speaker = cueDto.speaker,
                            timingSource = runCatching { TimingSource.valueOf(cueDto.timingSource) }
                                .getOrDefault(TimingSource.SRT),
                            noteTr = cueDto.noteTr?.takeIf { it.isNotBlank() },
                            wordTimings = mappedWordTimings,
                        )
                    }

                SceneClip(
                    clipId = clipDto.clipId,
                    sourceId = clipDto.sourceId,
                    provider = clipRights.provider,
                    title = clipDto.title,
                    subtitleTr = clipDto.subtitleTr,
                    topic = clipDto.topic,
                    accent = clipDto.accent,
                    cefrEstimate = clipDto.cefrEstimate,
                    durationMs = clipDto.durationMs,
                    originalStartMs = clipDto.originalStartMs,
                    originalEndMs = clipDto.originalEndMs,
                    mediaAssetPath = clipDto.mediaAssetPath,
                    mediaSha256 = clipDto.mediaSha256,
                    mediaBytes = clipDto.mediaBytes,
                    thumbAssetPath = clipDto.thumbAssetPath,
                    qualityState = clipDto.qualityState,
                    hasWordTiming = clipDto.hasWordTiming,
                    focusExpression = clipDto.focusExpression,
                    focusNoteTr = clipDto.focusNoteTr,
                    cues = cues,
                    rights = clipRights,
                )
            }

        return PilotCatalog(
            schemaVersion = dto.schemaVersion,
            catalogVersion = dto.catalogVersion,
            rights = primaryRights,
            clips = clips,
            sourcesById = resolvedSources,
        )
    }

    companion object {
        const val SEED_ASSET_PATH = "seed/pilot_catalog.v1.json"
    }
}
