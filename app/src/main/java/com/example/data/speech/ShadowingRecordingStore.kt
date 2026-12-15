package com.example.data.speech

import android.content.Context
import com.example.core.model.MediaProvider
import com.example.core.model.SceneClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Architectural boundary enforcing that Shadowing Studio NEVER operates on ONLINE_YOUTUBE
 * streams or captures YouTube audio (02, 03, 05, 07 A6 gate).
 */
object ShadowingMediaPolicy {
    fun isClipAllowedForShadowing(clip: SceneClip): Boolean =
        clip.provider == MediaProvider.LICENSED_MEDIA &&
            clip.rights.state == "APPROVED" &&
            clip.cues.isNotEmpty()

    fun isProviderAllowed(provider: MediaProvider): Boolean =
        provider == MediaProvider.LICENSED_MEDIA
}

data class RecordingStorageStats(
    val fileCount: Int,
    val totalBytes: Long,
)

/**
 * Manages app-private local shadowing WAV recordings under `filesDir/shadowing_recordings/`.
 * - Never writes to shared external storage.
 * - Never uploads user voice recordings.
 * - Enforces short default retention (max 12 files or 24h) and single-tap user deletion.
 */
class ShadowingRecordingStore(
    private val recordingsDir: File,
) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, DIR_NAME))

    private val safeIdRegex = Regex("[^a-zA-Z0-9_-]")

    fun allocateRecordingFile(clipId: String, cueId: String): File {
        recordingsDir.mkdirs()
        val cleanClip = safeIdRegex.replace(clipId, "_").take(32)
        val cleanCue = safeIdRegex.replace(cueId, "_").take(32)
        val suffix = UUID.randomUUID().toString().take(8)
        val target = File(recordingsDir, "rec_${cleanClip}_${cleanCue}_$suffix.wav")
        require(isInsideRecordingsDir(target)) { "Invalid recording path outside private sandbox" }
        return target
    }

    suspend fun deleteRecording(filePath: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!isInsideRecordingsDir(file)) return@withContext false
        if (!file.exists()) return@withContext true
        file.delete()
    }

    suspend fun deleteAllRecordings(): Int = withContext(Dispatchers.IO) {
        if (!recordingsDir.exists()) return@withContext 0
        var deleted = 0
        recordingsDir.listFiles().orEmpty().forEach { file ->
            if (file.isFile && file.delete()) {
                deleted++
            }
        }
        deleted
    }

    suspend fun getStorageStats(): RecordingStorageStats = withContext(Dispatchers.IO) {
        if (!recordingsDir.exists()) return@withContext RecordingStorageStats(0, 0L)
        val files = recordingsDir.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".wav") }
        RecordingStorageStats(
            fileCount = files.size,
            totalBytes = files.sumOf { it.length().coerceAtLeast(0L) },
        )
    }

    suspend fun pruneExpiredRecordings(
        nowEpochMs: Long = System.currentTimeMillis(),
        maxFiles: Int = DEFAULT_MAX_FILES,
        maxAgeMs: Long = DEFAULT_MAX_AGE_MS,
    ): Int = withContext(Dispatchers.IO) {
        if (!recordingsDir.exists()) return@withContext 0
        val allFiles = recordingsDir.listFiles().orEmpty().filter { it.isFile }
        var removed = 0

        allFiles.filter { it.name.endsWith(".tmp") }.forEach { tmpFile ->
            if (tmpFile.delete()) {
                removed++
            }
        }

        val wavFiles = allFiles
            .filter { it.name.endsWith(".wav") }
            .sortedByDescending { it.lastModified() }

        wavFiles.forEachIndexed { index, file ->
            val expired = (nowEpochMs - file.lastModified()) > maxAgeMs
            val exceedsCount = index >= maxFiles
            if ((expired || exceedsCount) && file.delete()) {
                removed++
            }
        }
        removed
    }

    private fun isInsideRecordingsDir(file: File): Boolean {
        val base = recordingsDir.canonicalFile.path
        val target = file.canonicalFile.path
        return target == base || target.startsWith("$base${File.separator}")
    }

    companion object {
        const val DIR_NAME = "shadowing_recordings"
        const val DEFAULT_MAX_FILES = 12
        const val DEFAULT_MAX_AGE_MS = 24L * 60L * 60L * 1000L // 24 hours short retention
    }
}
