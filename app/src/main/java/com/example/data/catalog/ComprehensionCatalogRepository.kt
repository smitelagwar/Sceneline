package com.example.data.catalog

import android.content.Context
import com.example.core.model.SceneCue
import com.example.core.model.TimingSource
import com.example.domain.youtube.YouTubeUrlValidator
import com.example.feature.comprehension.ComprehensionCategory
import com.example.feature.comprehension.ComprehensionChallenge
import com.example.feature.comprehension.ComprehensionOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Loads and caches SceneLine's curated multi-sentence Cinema Listening Comprehension catalog
 * (`assets/seed/comprehension_challenges.v1.json`) lazily on [Dispatchers.IO].
 */
class ComprehensionCatalogRepository(
    private val context: Context,
    private val assetPath: String = DEFAULT_ASSET_PATH,
) {
    @Volatile
    private var cachedChallenges: List<ComprehensionChallenge>? = null

    suspend fun loadChallenges(): List<ComprehensionChallenge> {
        cachedChallenges?.let { return it }
        return withContext(Dispatchers.IO) {
            cachedChallenges?.let { return@withContext it }
            val parsed = parseAsset(context.applicationContext, assetPath)
            cachedChallenges = parsed
            parsed
        }
    }

    suspend fun findById(challengeId: String): ComprehensionChallenge? {
        if (challengeId.isBlank()) return null
        return loadChallenges().firstOrNull { it.challengeId == challengeId }
    }

    internal fun parseJsonString(rawJson: String): List<ComprehensionChallenge> {
        val root = JSONObject(rawJson)
        val items = root.optJSONArray("challenges") ?: return emptyList()
        val result = ArrayList<ComprehensionChallenge>(items.length())
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val challengeId = obj.optString("challengeId").trim()
            val videoId = obj.optString("videoId").trim()
            if (challengeId.isEmpty() || !YouTubeUrlValidator.isValidVideoId(videoId)) continue

            val startSeconds = obj.optInt("startSeconds", 0).coerceAtLeast(0)
            val endSeconds = obj.optInt("endSeconds", startSeconds + 10)
            if (endSeconds <= startSeconds) continue

            val optionsJson = obj.optJSONArray("options") ?: continue
            val options = ArrayList<ComprehensionOption>(3)
            for (oIdx in 0 until optionsJson.length()) {
                val optObj = optionsJson.optJSONObject(oIdx) ?: continue
                val optionId = optObj.optString("optionId").trim()
                val textEn = optObj.optString("textEn").trim()
                if (optionId.isNotEmpty() && textEn.isNotEmpty()) {
                    options.add(ComprehensionOption(optionId = optionId, textEn = textEn))
                }
            }
            val correctOptionId = obj.optString("correctOptionId").trim()
            if (options.size != 3 || options.none { it.optionId == correctOptionId }) continue

            val cuesJson = obj.optJSONArray("cues") ?: continue
            val cues = ArrayList<SceneCue>(cuesJson.length())
            for (cIdx in 0 until cuesJson.length()) {
                val cueObj = cuesJson.optJSONObject(cIdx) ?: continue
                val startMs = cueObj.optLong("startMs", -1L)
                val endMs = cueObj.optLong("endMs", -1L)
                val textEn = cueObj.optString("textEn").trim()
                val textTr = cueObj.optString("textTr").trim()
                if (startMs >= 0L && endMs > startMs && textEn.isNotEmpty() && textTr.isNotEmpty()) {
                    cues.add(
                        SceneCue(
                            cueId = "${challengeId}_cue_$cIdx",
                            clipId = challengeId,
                            ordinal = cIdx,
                            startMs = startMs,
                            endMs = endMs,
                            textEn = textEn,
                            textTr = textTr,
                            speaker = null,
                            timingSource = TimingSource.MANUAL,
                            noteTr = null,
                        ),
                    )
                }
            }
            if (cues.isEmpty()) continue

            result.add(
                ComprehensionChallenge(
                    challengeId = challengeId,
                    videoId = videoId,
                    franchise = obj.optString("franchise").trim(),
                    category = ComprehensionCategory.fromRaw(obj.optString("category")),
                    cefrLevel = obj.optString("cefrLevel", "B1").trim().uppercase(),
                    accent = obj.optString("accent", "EN-US").trim(),
                    startSeconds = startSeconds,
                    endSeconds = endSeconds,
                    sentenceCount = obj.optInt("sentenceCount", cues.size).coerceAtLeast(1),
                    correctOptionId = correctOptionId,
                    options = options,
                    cues = cues,
                ),
            )
        }
        return result
    }

    private fun parseAsset(appContext: Context, path: String): List<ComprehensionChallenge> {
        val raw = runCatching {
            appContext.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return emptyList()
        return runCatching { parseJsonString(raw) }.getOrDefault(emptyList())
    }

    companion object {
        const val DEFAULT_ASSET_PATH = "seed/comprehension_challenges.v1.json"
    }
}
