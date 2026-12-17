package com.example.core.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.domain.youtube.YouTubeUrlValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Bounded ephemeral in-memory poster cache for official YouTube public thumbnails
 * (`https://i.ytimg.com/vi/{videoId}/hqdefault.jpg`).
 *
 * Eliminates the perceived "black box" on cold launch and cold scene switches by rendering the
 * real scene frame at `t = 0 ms` while the official IFrame Player buffers, then dissolving out
 * seamlessly the moment playback reveals.
 *
 * Strict compliance & efficiency guarantees:
 * - Ephemeral RAM-only [LruCache] (max 72 entries, decoded in [Bitmap.Config.RGB_565] for 50% less RAM).
 * - Never writes YouTube assets to disk and never touches video/audio streams.
 * - Validates every `videoId` through [YouTubeUrlValidator.isValidVideoId] before any HTTPS request.
 * - Deduplicates concurrent fetches for the same `videoId`.
 */
object YouTubePosterCache {

    internal const val MAX_CACHED_POSTERS = 72
    private const val CONNECT_TIMEOUT_MS = 2_200
    private const val READ_TIMEOUT_MS = 2_800

    private val cache = LruCache<String, ImageBitmap>(MAX_CACHED_POSTERS)
    private val inFlight: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun getCached(videoId: String): ImageBitmap? {
        if (!YouTubeUrlValidator.isValidVideoId(videoId)) return null
        return synchronized(cache) { cache.get(videoId) }
    }

    /**
     * Fires non-blocking background prefetches for the active scene and immediate neighbors.
     * Safe to call repeatedly; already-cached or in-flight IDs return immediately.
     */
    fun prefetch(videoIds: Collection<String>, maxCount: Int = 6) {
        if (isUnitTestRuntime() || videoIds.isEmpty()) return
        var scheduled = 0
        for (rawId in videoIds) {
            if (scheduled >= maxCount) break
            if (!YouTubeUrlValidator.isValidVideoId(rawId)) continue
            if (getCached(rawId) != null) continue
            if (!inFlight.add(rawId)) continue
            scheduled += 1
            prefetchScope.launch {
                try {
                    fetchAndStore(rawId)
                } finally {
                    inFlight.remove(rawId)
                }
            }
        }
    }

    /**
     * Suspends off the Main Thread to obtain the poster bitmap for [videoId], hitting RAM cache
     * instantly when prewarmed or fetching once over HTTPS otherwise.
     */
    suspend fun getOrFetch(videoId: String): ImageBitmap? {
        if (!YouTubeUrlValidator.isValidVideoId(videoId)) return null
        getCached(videoId)?.let { return it }
        if (isUnitTestRuntime()) return null
        return withContext(Dispatchers.IO) {
            getCached(videoId) ?: fetchAndStore(videoId)
        }
    }

    private fun fetchAndStore(videoId: String): ImageBitmap? {
        val url = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        val connection = runCatching { URL(url).openConnection() as HttpURLConnection }.getOrNull()
            ?: return null
        return try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "image/jpeg,image/webp,image/*")
            if (connection.responseCode !in 200..299) return null
            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bitmap = BufferedInputStream(connection.inputStream, 16 * 1024).use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            } ?: return null
            val imageBitmap = bitmap.asImageBitmap()
            synchronized(cache) {
                cache.put(videoId, imageBitmap)
            }
            imageBitmap
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    internal fun putForTest(videoId: String, bitmap: ImageBitmap) {
        if (!YouTubeUrlValidator.isValidVideoId(videoId)) return
        synchronized(cache) { cache.put(videoId, bitmap) }
    }

    internal fun clearForTest() {
        synchronized(cache) { cache.evictAll() }
        inFlight.clear()
    }

    private fun isUnitTestRuntime(): Boolean =
        Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
}
