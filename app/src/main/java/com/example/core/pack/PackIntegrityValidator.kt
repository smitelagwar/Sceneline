package com.example.core.pack

import com.example.core.model.ContentPackManifest
import com.example.core.model.PackClipEntry
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Pure JVM security & integrity engine for SceneLine A5 Content Packs (03 §5, 07 §A5):
 * - Streaming SHA-256 verification
 * - Zip-Slip path-traversal protection
 * - Zip-bomb entry count & extracted byte-size ceilings
 * - Rights/quarantine/duplicate manifest gating
 * - Atomic staging & rollback
 * - Revocation filtering
 */
object PackIntegrityValidator {

    const val MAX_ZIP_ENTRIES = 256
    const val MAX_PACK_EXTRACTED_BYTES = 250L * 1024L * 1024L
    const val MAX_SINGLE_FILE_BYTES = 80L * 1024L * 1024L
    const val DEFAULT_FREE_DISK_BUFFER_BYTES = 25L * 1024L * 1024L

    private val YOUTUBE_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "youtu.be",
        "youtube-nocookie.com",
        "www.youtube-nocookie.com",
    )

    private val manifestJson = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    fun parseManifest(rawJson: String): ContentPackManifest =
        manifestJson.decodeFromString(ContentPackManifest.serializer(), rawJson)

    fun sha256Hex(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString(separator = "") { b -> "%02x".format(b) }
    }

    fun sha256Hex(file: File): String = FileInputStream(file).use { sha256Hex(it) }

    /**
     * Enforces HTTPS-only public pack downloads: blocks YouTube hosts, embedded URL credentials,
     * loopback, private RFC1918, and link-local/metadata IP addresses.
     */
    fun validateDownloadUrl(url: String): String? {
        val parsed = runCatching { URI(url.trim()) }.getOrNull()
            ?: return "Geçersiz paket URL biçimi."
        if (!parsed.scheme.equals("https", ignoreCase = true)) {
            return "Yalnız HTTPS paket indirme adreslerine izin verilir."
        }
        if (!parsed.userInfo.isNullOrEmpty()) {
            return "Kimlik bilgisi gömülü URL adreslerine izin verilmez."
        }
        val rawHost = parsed.host?.lowercase(Locale.US)?.trim().orEmpty()
        if (rawHost.isBlank()) {
            return "Paket URL sunucu adı eksik."
        }
        val host = rawHost.removePrefix("[").removeSuffix("]")
        if (YOUTUBE_HOSTS.contains(host) || host.endsWith(".youtube.com")) {
            return "YouTube adresleri çevrimdışı medya paket motoruna kesinlikle kabul edilmez."
        }
        if (isPrivateOrLoopbackHost(host)) {
            return "Yerel ağ veya loopback adreslerinden paket indirme engellendi."
        }
        return null
    }

    private fun isPrivateOrLoopbackHost(host: String): Boolean {
        if (host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host == "::1" ||
            host == "0:0:0:0:0:0:0:1" ||
            host == "0.0.0.0" ||
            host.startsWith("fe80:") ||
            host.startsWith("fc") ||
            host.startsWith("fd")
        ) {
            return true
        }
        val parts = host.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            return when {
                a == 127 -> true // loopback
                a == 10 -> true // RFC1918
                a == 172 && b in 16..31 -> true // RFC1918
                a == 192 && b == 168 -> true // RFC1918
                a == 169 && b == 254 -> true // link-local / metadata
                a == 100 && b in 64..127 -> true // CGNAT
                a == 0 -> true
                else -> false
            }
        }
        return false
    }

    fun hasSufficientDiskSpace(
        requiredBytes: Long,
        availableBytes: Long,
        safetyBufferBytes: Long = DEFAULT_FREE_DISK_BUFFER_BYTES,
    ): Boolean = requiredBytes >= 0L && availableBytes >= (requiredBytes + safetyBufferBytes)

    /**
     * Resolves a ZIP entry path safely inside [destinationDir], blocking Zip-Slip path traversal
     * (`../`, absolute paths, Windows separators, null bytes).
     */
    fun resolveSafeEntryPath(destinationDir: File, rawEntryName: String): File {
        if (rawEntryName.isBlank() ||
            rawEntryName.contains('\u0000') ||
            rawEntryName.startsWith("/") ||
            rawEntryName.startsWith("\\") ||
            rawEntryName.contains('\\')
        ) {
            throw SecurityException("Unsafe archive entry path blocked: '$rawEntryName'")
        }
        val normalizedSegments = rawEntryName.split('/').filter { it.isNotEmpty() }
        if (normalizedSegments.any { it == ".." || it == "." }) {
            throw SecurityException("Path traversal entry blocked: '$rawEntryName'")
        }
        val destCanonical = destinationDir.canonicalFile
        val target = File(destCanonical, rawEntryName).canonicalFile
        val destPrefix = destCanonical.path + File.separator
        if (!target.path.startsWith(destPrefix)) {
            throw SecurityException("Archive entry escapes target directory: '$rawEntryName'")
        }
        return target
    }

    /**
     * Validates manifest metadata before trusting a pack:
     * - Rejects duplicate clipIds / mediaSha256s
     * - Rejects non-APPROVED or QUARANTINED clips
     * - Rejects unsafe relative paths
     */
    fun validateManifestPolicy(manifest: ContentPackManifest): List<String> {
        val errors = mutableListOf<String>()
        if (manifest.packId.isBlank() || manifest.packVersion.isBlank()) {
            errors.add("Paket kimliği veya sürümü eksik.")
        }
        if (manifest.clips.isEmpty()) {
            errors.add("Pakette geçerli sahne bulunamadı.")
        }
        val seenClipIds = mutableSetOf<String>()
        val seenHashes = mutableSetOf<String>()
        val revokedSources = manifest.revokedSourceIds.toSet()
        val revokedClips = manifest.revokedClipIds.toSet()

        for (clip in manifest.clips) {
            if (!seenClipIds.add(clip.clipId)) {
                errors.add("Yinelenen klip kimliği tespit edildi: ${clip.clipId}")
            }
            if (clip.mediaSha256.isBlank() || !seenHashes.add(clip.mediaSha256)) {
                errors.add("Yinelenen veya eksik medya SHA-256: ${clip.clipId}")
            }
            if (clip.qualityState != "READY") {
                errors.add("Karantina/hazır olmayan klip yayınlanamaz: ${clip.clipId} (${clip.qualityState})")
            }
            val isRevoked = clip.rightsState == "REVOKED" ||
                clip.sourceId in revokedSources ||
                clip.clipId in revokedClips
            if (!isRevoked && clip.rightsState != "APPROVED") {
                errors.add("Onaylanmamış hak durumu engellendi: ${clip.clipId} (${clip.rightsState})")
            }
        }

        for (entry in manifest.files) {
            if (entry.relativePath.startsWith("/") || entry.relativePath.contains("..") || entry.relativePath.contains('\\')) {
                errors.add("Güvensiz dosya yolu engellendi: ${entry.relativePath}")
            }
            if (entry.sha256.length != 64) {
                errors.add("Geçersiz SHA-256 biçimi: ${entry.relativePath}")
            }
        }
        return errors
    }

    /**
     * Filters out revoked or non-APPROVED clips cleanly.
     */
    fun filterActiveClips(
        manifest: ContentPackManifest,
        extraRevokedSourceIds: Set<String> = emptySet(),
        extraRevokedClipIds: Set<String> = emptySet(),
    ): List<PackClipEntry> {
        val allRevokedSources = manifest.revokedSourceIds.toSet() + extraRevokedSourceIds
        val allRevokedClips = manifest.revokedClipIds.toSet() + extraRevokedClipIds
        return manifest.clips.filter { clip ->
            clip.qualityState == "READY" &&
                clip.rightsState == "APPROVED" &&
                clip.sourceId !in allRevokedSources &&
                clip.clipId !in allRevokedClips
        }
    }

    /**
     * Extracts [zipFile] into a fresh staging folder with Zip-Slip & Zip-bomb protection,
     * validates `pack_manifest.json` policy and every listed file's SHA-256, and returns the
     * verified [ContentPackManifest] on success. Deletes [stagingDir] automatically on any error.
     */
    fun extractAndVerifyPackZip(
        zipFile: File,
        stagingDir: File,
        expectedZipSha256: String? = null,
        maxEntries: Int = MAX_ZIP_ENTRIES,
        maxTotalBytes: Long = MAX_PACK_EXTRACTED_BYTES,
    ): Result<ContentPackManifest> {
        return runCatching {
            if (!zipFile.exists()) {
                throw IllegalArgumentException("Paket arşivi bulunamadı: ${zipFile.name}")
            }
            if (!expectedZipSha256.isNullOrBlank()) {
                val actualZipHash = sha256Hex(zipFile)
                if (!actualZipHash.equals(expectedZipSha256, ignoreCase = true)) {
                    throw SecurityException(
                        "Paket ZIP SHA-256 uyuşmazlığı: beklenen=${expectedZipSha256.take(12)}, gerçek=${actualZipHash.take(12)}",
                    )
                }
            }

            if (stagingDir.exists()) stagingDir.deleteRecursively()
            stagingDir.mkdirs()

            var entryCount = 0
            var totalExtractedBytes = 0L
            val buffer = ByteArray(16 * 1024)

            ZipInputStream(FileInputStream(zipFile).buffered()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryCount += 1
                    if (entryCount > maxEntries) {
                        throw SecurityException("Zip-bomb koruması: arşiv dosya sayısı sınırı ($maxEntries) aşıldı.")
                    }
                    val target = resolveSafeEntryPath(stagingDir, entry.name)
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        var entryBytes = 0L
                        FileOutputStream(target).use { fos ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                entryBytes += read
                                totalExtractedBytes += read
                                if (entryBytes > MAX_SINGLE_FILE_BYTES || totalExtractedBytes > maxTotalBytes) {
                                    throw SecurityException(
                                        "Zip-bomb koruması: toplam açılan boyut sınırı ($maxTotalBytes bayt) aşıldı.",
                                    )
                                }
                                fos.write(buffer, 0, read)
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }

            val manifestFile = File(stagingDir, "pack_manifest.json")
            if (!manifestFile.exists()) {
                throw IllegalStateException("Paket arşivi içinde pack_manifest.json bulunamadı.")
            }
            val manifest = parseManifest(manifestFile.readText(Charsets.UTF_8))
            val policyErrors = validateManifestPolicy(manifest)
            if (policyErrors.isNotEmpty()) {
                throw SecurityException(policyErrors.joinToString("; "))
            }

            // Verify every file declared in manifest ledger
            for (fileEntry in manifest.files) {
                val extracted = resolveSafeEntryPath(stagingDir, fileEntry.relativePath)
                if (!extracted.exists()) {
                    throw IllegalStateException("Eksik paket dosyası: ${fileEntry.relativePath}")
                }
                val actualSha = sha256Hex(extracted)
                if (!actualSha.equals(fileEntry.sha256, ignoreCase = true)) {
                    throw SecurityException(
                        "Dosya SHA-256 uyuşmazlığı (${fileEntry.relativePath}): beklenen=${fileEntry.sha256.take(12)}, gerçek=${actualSha.take(12)}",
                    )
                }
            }
            manifest
        }.onFailure {
            stagingDir.deleteRecursively()
        }
    }

    /**
     * Atomically promotes [stagingDir] to [targetDir] with backup & rollback if rename fails.
     */
    fun promoteAtomically(stagingDir: File, targetDir: File): Boolean {
        val backupDir = File(targetDir.parentFile, "${targetDir.name}.bak_${System.currentTimeMillis()}")
        var backedUp = false
        return try {
            if (targetDir.exists()) {
                backedUp = targetDir.renameTo(backupDir)
                if (!backedUp) {
                    targetDir.deleteRecursively()
                }
            }
            val promoted = stagingDir.renameTo(targetDir)
            if (!promoted) {
                if (backedUp && backupDir.exists()) {
                    backupDir.renameTo(targetDir)
                }
                stagingDir.deleteRecursively()
                false
            } else {
                if (backedUp && backupDir.exists()) {
                    backupDir.deleteRecursively()
                }
                true
            }
        } catch (_: Exception) {
            if (backedUp && backupDir.exists() && !targetDir.exists()) {
                backupDir.renameTo(targetDir)
            }
            stagingDir.deleteRecursively()
            false
        }
    }
}
