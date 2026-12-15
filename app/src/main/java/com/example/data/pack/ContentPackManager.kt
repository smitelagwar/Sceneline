package com.example.data.pack

import android.content.Context
import android.os.StatFs
import com.example.core.model.ContentPackManifest
import com.example.core.model.PackAuditResult
import com.example.core.model.PackDownloadPolicy
import com.example.core.model.PackInstallResult
import com.example.core.model.PackRevocationResult
import com.example.core.network.NetworkStatusProvider
import com.example.core.pack.PackIntegrityValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

data class PackHttpResponse(
    val statusCode: Int,
    val contentLength: Long,
    val body: InputStream,
    val closeAction: () -> Unit = {},
)

interface PackHttpTransport {
    fun openRangeStream(url: String, rangeStartBytes: Long): PackHttpResponse
}

class HttpsPackHttpTransport : PackHttpTransport {
    override fun openRangeStream(url: String, rangeStartBytes: Long): PackHttpResponse {
        var currentUrl = url
        repeat(MAX_REDIRECTS + 1) {
            PackIntegrityValidator.validateDownloadUrl(currentUrl)?.let { err ->
                throw SecurityException(err)
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "SceneLineAndroid/1.1 (open-license content pack client)")
                if (rangeStartBytes > 0L) {
                    setRequestProperty("Range", "bytes=$rangeStartBytes-")
                }
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw SecurityException("Yönlendirme hedefi eksik.")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                return@repeat
            }
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: InputStream.nullInputStream())
            return PackHttpResponse(
                statusCode = code,
                contentLength = conn.contentLengthLong,
                body = stream,
                closeAction = { conn.disconnect() },
            )
        }
        throw SecurityException("Çok fazla HTTP yönlendirmesi engellendi.")
    }

    private companion object {
        const val MAX_REDIRECTS = 5
    }
}

fun interface DiskSpaceProvider {
    fun availableBytes(path: File): Long
}

class AndroidDiskSpaceProvider : DiskSpaceProvider {
    override fun availableBytes(path: File): Long {
        if (!path.exists()) path.mkdirs()
        return runCatching { StatFs(path.absolutePath).availableBytes }.getOrDefault(0L)
    }
}

/**
 * Manages bundled and downloadable offline content packs for SceneLine (03 §5, 07 §A5):
 * - Loads & audits the bundled 12-clip open-licensed pilot manifest (`seed/pack_manifest.v1.json`)
 * - Downloads external verified HTTPS packs with resumable HTTP Range, Wi-Fi-only policy,
 *   storage quota, free-disk preflight, SHA-256 verification, atomic promotion, and rollback
 * - Revokes compromised sources/clips by deleting local media/cues while leaving Room
 *   learning progress (`playback_progress`, `review_events`, `fsrs_review_states`) completely intact.
 */
class ContentPackManager(
    private val context: Context,
    private val networkStatusProvider: NetworkStatusProvider,
    private val packsRootDir: File = File(context.filesDir, "content_packs"),
    private val httpTransport: PackHttpTransport = HttpsPackHttpTransport(),
    private val diskSpaceProvider: DiskSpaceProvider = AndroidDiskSpaceProvider(),
) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    suspend fun loadBundledPackManifest(): ContentPackManifest = withContext(Dispatchers.IO) {
        val raw = context.assets.open(BUNDLED_MANIFEST_ASSET_PATH).bufferedReader().use { it.readText() }
        PackIntegrityValidator.parseManifest(raw)
    }

    /**
     * Performs a real streaming SHA-256 verification across every file listed in
     * `seed/pack_manifest.v1.json` inside the APK assets.
     */
    suspend fun verifyBundledPackIntegrity(): PackAuditResult = withContext(Dispatchers.IO) {
        val manifest = loadBundledPackManifest()
        val mismatched = mutableListOf<String>()
        var verifiedFiles = 0
        var verifiedBytes = 0L

        for (entry in manifest.files) {
            val actualHash = runCatching {
                context.assets.open(entry.relativePath).use { input ->
                    PackIntegrityValidator.sha256Hex(input)
                }
            }.getOrNull()

            if (actualHash != null && actualHash.equals(entry.sha256, ignoreCase = true)) {
                verifiedFiles += 1
                verifiedBytes += entry.bytes
            } else {
                mismatched.add(entry.relativePath)
            }
        }

        PackAuditResult(
            packId = manifest.packId,
            packVersion = manifest.packVersion,
            verifiedFiles = verifiedFiles,
            totalFiles = manifest.files.size,
            verifiedBytes = verifiedBytes,
            mismatchedPaths = mismatched,
            checkedAtEpochMs = System.currentTimeMillis(),
        )
    }

    fun calculateInstalledPackBytes(): Long {
        if (!packsRootDir.exists()) return 0L
        return packsRootDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun listInstalledPacks(): List<ContentPackManifest> {
        if (!packsRootDir.exists()) return emptyList()
        return packsRootDir.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") && !it.name.endsWith(".staging") }
            ?.mapNotNull { dir ->
                val mf = File(dir, "pack_manifest.json")
                if (!mf.exists()) return@mapNotNull null
                runCatching { PackIntegrityValidator.parseManifest(mf.readText(Charsets.UTF_8)) }.getOrNull()
            }
            .orEmpty()
    }

    /**
     * Downloads, verifies, and atomically installs a content pack ZIP via HTTPS with HTTP Range
     * resume support. Cooperative cancellation preserves the `.part` file for instant resume.
     */
    suspend fun downloadAndInstallPack(
        packId: String,
        downloadUrl: String,
        expectedZipSha256: String,
        expectedBytes: Long,
        policy: PackDownloadPolicy = PackDownloadPolicy(),
        onProgress: ((downloadedBytes: Long, totalBytes: Long) -> Unit)? = null,
    ): PackInstallResult = withContext(Dispatchers.IO) {
        PackIntegrityValidator.validateDownloadUrl(downloadUrl)?.let { reason ->
            return@withContext PackInstallResult.InvalidUrl(reason)
        }
        if (!networkStatusProvider.checkNow()) {
            return@withContext PackInstallResult.Offline
        }
        if (policy.wifiOnly && !networkStatusProvider.isUnmeteredWifiNow()) {
            return@withContext PackInstallResult.BlockedByWifiOnlyPolicy
        }

        val safePackId = sanitizePackId(packId)
        packsRootDir.mkdirs()

        val currentUsage = calculateInstalledPackBytes()
        val projectedUsage = currentUsage + (expectedBytes * 2L) // ZIP + extracted files peak
        if (currentUsage + expectedBytes > policy.maxStorageQuotaBytes) {
            return@withContext PackInstallResult.QuotaExceeded(
                projectedBytes = currentUsage + expectedBytes,
                quotaBytes = policy.maxStorageQuotaBytes,
            )
        }

        val availableDisk = diskSpaceProvider.availableBytes(packsRootDir)
        if (!PackIntegrityValidator.hasSufficientDiskSpace(projectedUsage, availableDisk, policy.minFreeDiskBufferBytes)) {
            return@withContext PackInstallResult.InsufficientStorage(
                requiredBytes = projectedUsage + policy.minFreeDiskBufferBytes,
                availableBytes = availableDisk,
            )
        }

        val downloadsDir = File(packsRootDir, ".downloads").apply { mkdirs() }
        val partFile = File(downloadsDir, "$safePackId.zip.part")
        val existingOffset = if (partFile.exists()) partFile.length() else 0L
        var resumedFrom = 0L

        var response: PackHttpResponse? = null
        try {
            response = httpTransport.openRangeStream(downloadUrl, existingOffset)
            val appendMode = when {
                existingOffset > 0L && response.statusCode == 206 -> {
                    resumedFrom = existingOffset
                    true
                }
                response.statusCode == 200 -> {
                    resumedFrom = 0L
                    false
                }
                else -> {
                    return@withContext PackInstallResult.IoError("Sunucu yanıtı geçersiz: HTTP ${response.statusCode}")
                }
            }

            var written = if (appendMode) existingOffset else 0L
            val totalExpected = if (expectedBytes > 0L) expectedBytes else (written + response.contentLength.coerceAtLeast(0L))
            val buffer = ByteArray(16 * 1024)

            FileOutputStream(partFile, appendMode).use { fos ->
                response.body.use { input ->
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        fos.write(buffer, 0, read)
                        written += read
                        onProgress?.invoke(written, totalExpected)
                    }
                }
            }

            val stagingDir = File(packsRootDir, "$safePackId.staging")
            val verifyResult = PackIntegrityValidator.extractAndVerifyPackZip(
                zipFile = partFile,
                stagingDir = stagingDir,
                expectedZipSha256 = expectedZipSha256,
            )

            if (verifyResult.isFailure) {
                // Corrupt download -> discard corrupted .part so retry starts clean
                partFile.delete()
                stagingDir.deleteRecursively()
                val msg = verifyResult.exceptionOrNull()?.message ?: "Paket bütünlük doğrulaması başarısız."
                return@withContext PackInstallResult.IntegrityFailed(listOf(msg))
            }

            val manifest = verifyResult.getOrThrow()
            val targetDir = File(packsRootDir, safePackId)
            val promoted = PackIntegrityValidator.promoteAtomically(stagingDir, targetDir)
            partFile.delete()
            if (!promoted) {
                return@withContext PackInstallResult.IoError("Paket dizini atomik olarak etkinleştirilemedi.")
            }

            PackInstallResult.Installed(
                packId = manifest.packId,
                packVersion = manifest.packVersion,
                clipCount = manifest.clipCount,
                totalBytes = manifest.totalBytes,
                resumedFromBytes = resumedFrom,
            )
        } catch (ce: CancellationException) {
            // Preserve .part file so subsequent call resumes seamlessly via HTTP Range!
            return@withContext PackInstallResult.Cancelled(partialBytesRetained = if (partFile.exists()) partFile.length() else 0L)
        } catch (ex: Exception) {
            return@withContext PackInstallResult.IoError(ex.message ?: "Paket indirme hatası")
        } finally {
            runCatching { response?.closeAction?.invoke() }
        }
    }

    /**
     * Safely deletes an installed pack directory and any lingering partial download.
     * Never modifies Room learning history.
     */
    suspend fun deleteInstalledPack(packId: String): Boolean = withContext(Dispatchers.IO) {
        val safePackId = sanitizePackId(packId)
        val targetDir = File(packsRootDir, safePackId)
        val partFile = File(File(packsRootDir, ".downloads"), "$safePackId.zip.part")
        partFile.delete()
        if (targetDir.exists()) targetDir.deleteRecursively() else true
    }

    /**
     * Applies a rights revocation to an installed pack: deletes revoked clips' local MP4/JPG files
     * and rewrites `pack_manifest.json` marking those clips/sources REVOKED.
     * Room learning progress (`playback_progress`, `review_events`, `fsrs_review_states`) is NEVER deleted.
     */
    suspend fun revokePackRights(
        packId: String,
        revokedSourceIds: Set<String> = emptySet(),
        revokedClipIds: Set<String> = emptySet(),
    ): PackRevocationResult = withContext(Dispatchers.IO) {
        val safePackId = sanitizePackId(packId)
        val packDir = File(packsRootDir, safePackId)
        val manifestFile = File(packDir, "pack_manifest.json")
        if (!manifestFile.exists()) {
            return@withContext PackRevocationResult(packId, emptySet(), 0, 0L)
        }

        val current = PackIntegrityValidator.parseManifest(manifestFile.readText(Charsets.UTF_8))
        val mergedSources = (current.revokedSourceIds + revokedSourceIds).distinct().sorted()
        val mergedClips = (current.revokedClipIds + revokedClipIds).distinct().sorted()

        val newlyRevokedClipIds = mutableSetOf<String>()
        var removedCount = 0
        var freedBytes = 0L

        val updatedClips = current.clips.map { clip ->
            val shouldRevoke = clip.sourceId in mergedSources || clip.clipId in mergedClips
            if (shouldRevoke) {
                newlyRevokedClipIds.add(clip.clipId)
                listOf(clip.mediaRelativePath, clip.thumbRelativePath).forEach { rel ->
                    runCatching {
                        val file = PackIntegrityValidator.resolveSafeEntryPath(packDir, rel)
                        if (file.exists()) {
                            val len = file.length()
                            if (file.delete()) {
                                removedCount += 1
                                freedBytes += len
                            }
                        }
                    }
                }
                clip.copy(rightsState = "REVOKED")
            } else {
                clip
            }
        }

        val updatedAttributions = current.attributions.map { attr ->
            if (attr.sourceId in mergedSources) attr.copy(state = "REVOKED") else attr
        }

        val updatedManifest = current.copy(
            revokedSourceIds = mergedSources,
            revokedClipIds = mergedClips,
            attributions = updatedAttributions,
            clips = updatedClips,
        )

        val tmpManifest = File(packDir, "pack_manifest.json.tmp")
        tmpManifest.writeText(json.encodeToString(updatedManifest), Charsets.UTF_8)
        if (!tmpManifest.renameTo(manifestFile)) {
            manifestFile.writeText(tmpManifest.readText(Charsets.UTF_8), Charsets.UTF_8)
            tmpManifest.delete()
        }

        PackRevocationResult(
            packId = current.packId,
            revokedClipIds = newlyRevokedClipIds,
            removedFileCount = removedCount,
            freedBytes = freedBytes,
        )
    }

    private fun sanitizePackId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "pack" }

    companion object {
        const val BUNDLED_MANIFEST_ASSET_PATH = "seed/pack_manifest.v1.json"
    }
}
