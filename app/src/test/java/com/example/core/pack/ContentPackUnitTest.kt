package com.example.core.pack

import com.example.core.model.ContentPackManifest
import com.example.core.model.PackClipEntry
import com.example.core.model.PackFileEntry
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ContentPackUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { prettyPrint = true }

    @Test
    fun `download URL validator enforces HTTPS and strictly blocks YouTube hosts`() {
        assertNull(PackIntegrityValidator.validateDownloadUrl("https://cdn.example.org/packs/pilot.zip"))
        assertNotNull(PackIntegrityValidator.validateDownloadUrl("http://cdn.example.org/packs/pilot.zip"))
        assertNotNull(PackIntegrityValidator.validateDownloadUrl("https://www.youtube.com/watch?v=abc12345678"))
        assertNotNull(PackIntegrityValidator.validateDownloadUrl("https://youtu.be/abc12345678"))
        assertNotNull(PackIntegrityValidator.validateDownloadUrl("https://m.youtube.com/shorts/xyz"))
    }

    @Test
    fun `resolveSafeEntryPath blocks Zip-Slip traversal and absolute paths`() {
        val dest = tempFolder.newFolder("dest")
        val valid = PackIntegrityValidator.resolveSafeEntryPath(dest, "seed/media/clip.mp4")
        assertTrue(valid.canonicalPath.startsWith(dest.canonicalPath + File.separator))

        val attacks = listOf("../escape.mp4", "seed/../../escape.mp4", "/etc/passwd", "seed\\evil.mp4", "a\u0000b.mp4")
        for (attack in attacks) {
            val thrown = runCatching { PackIntegrityValidator.resolveSafeEntryPath(dest, attack) }.exceptionOrNull()
            assertTrue("Expected SecurityException for '$attack'", thrown is SecurityException)
        }
    }

    @Test
    fun `extractAndVerifyPackZip blocks Zip-Slip archive and cleans staging dir`() {
        val zipFile = tempFolder.newFile("zipslip.zip")
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("../escaped.txt"))
            zos.write("malicious".toByteArray())
            zos.closeEntry()
        }
        val staging = File(tempFolder.root, "staging_slip")
        val result = PackIntegrityValidator.extractAndVerifyPackZip(zipFile, staging)
        assertTrue(result.isFailure)
        assertFalse("Staging dir must be cleaned on failure", staging.exists())
    }

    @Test
    fun `extractAndVerifyPackZip blocks zip-bomb entry count and byte limits`() {
        val zipFile = tempFolder.newFile("bomb.zip")
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("big.bin"))
            zos.write(ByteArray(4096) { 0x41 })
            zos.closeEntry()
        }
        val staging = File(tempFolder.root, "staging_bomb")
        val result = PackIntegrityValidator.extractAndVerifyPackZip(
            zipFile = zipFile,
            stagingDir = staging,
            maxEntries = 10,
            maxTotalBytes = 1024L,
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        assertFalse(staging.exists())
    }

    @Test
    fun `extractAndVerifyPackZip succeeds on valid manifest and fails on tampered file hash`() {
        val mediaBytes = "FAKE_VERIFIED_MP4_PAYLOAD".toByteArray()
        val mediaSha = PackIntegrityValidator.sha256Hex(ByteArrayInputStream(mediaBytes))
        val manifest = ContentPackManifest(
            schemaVersion = 1,
            packId = "unit_pack",
            packVersion = "1.0.0",
            title = "Unit Pack",
            descriptionTr = "Test",
            generatedAt = "2026-12-11T00:00:00Z",
            clipCount = 1,
            totalBytes = mediaBytes.size.toLong(),
            catalogRelativePath = "catalog.json",
            clips = listOf(
                PackClipEntry(
                    clipId = "c1",
                    sourceId = "s1",
                    title = "Clip 1",
                    cefrEstimate = "A2",
                    accent = "EN-GB",
                    durationMs = 5000L,
                    mediaRelativePath = "media/c1.mp4",
                    mediaSha256 = mediaSha,
                    mediaBytes = mediaBytes.size.toLong(),
                    thumbRelativePath = "thumbs/c1.jpg",
                    thumbSha256 = mediaSha,
                    license = "CC BY 4.0",
                    rightsState = "APPROVED",
                    qualityState = "READY",
                ),
            ),
            files = listOf(
                PackFileEntry(
                    relativePath = "media/c1.mp4",
                    sha256 = mediaSha,
                    bytes = mediaBytes.size.toLong(),
                    kind = "MEDIA_MP4",
                ),
            ),
        )

        val validZip = tempFolder.newFile("valid.zip")
        ZipOutputStream(FileOutputStream(validZip)).use { zos ->
            zos.putNextEntry(ZipEntry("pack_manifest.json"))
            zos.write(json.encodeToString(manifest).toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("media/c1.mp4"))
            zos.write(mediaBytes)
            zos.closeEntry()
        }

        val stagingOk = File(tempFolder.root, "staging_ok")
        val okRes = PackIntegrityValidator.extractAndVerifyPackZip(
            zipFile = validZip,
            stagingDir = stagingOk,
            expectedZipSha256 = PackIntegrityValidator.sha256Hex(validZip),
        )
        assertTrue(okRes.isSuccess)
        assertEquals("unit_pack", okRes.getOrThrow().packId)

        // Tamper inner file while keeping manifest expecting original hash
        val tamperedZip = tempFolder.newFile("tampered.zip")
        ZipOutputStream(FileOutputStream(tamperedZip)).use { zos ->
            zos.putNextEntry(ZipEntry("pack_manifest.json"))
            zos.write(json.encodeToString(manifest).toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("media/c1.mp4"))
            zos.write("TAMPERED_BYTES".toByteArray())
            zos.closeEntry()
        }

        val stagingBad = File(tempFolder.root, "staging_bad")
        val badRes = PackIntegrityValidator.extractAndVerifyPackZip(tamperedZip, stagingBad)
        assertTrue(badRes.isFailure)
        assertFalse(stagingBad.exists())
    }

    @Test
    fun `manifest policy rejects duplicate clips, quarantined clips, and revocations filter cleanly`() {
        val hashA = "a".repeat(64)
        val hashB = "b".repeat(64)
        val clipA = PackClipEntry(
            clipId = "c1",
            sourceId = "src_a",
            title = "A",
            cefrEstimate = "A2",
            accent = "EN-GB",
            durationMs = 6000L,
            mediaRelativePath = "media/a.mp4",
            mediaSha256 = hashA,
            mediaBytes = 100L,
            thumbRelativePath = "thumbs/a.jpg",
            thumbSha256 = hashA,
            license = "CC BY 4.0",
            rightsState = "APPROVED",
            qualityState = "READY",
        )
        val clipB = clipA.copy(clipId = "c2", sourceId = "src_b", mediaSha256 = hashB)

        val dupManifest = ContentPackManifest(
            schemaVersion = 1,
            packId = "dup",
            packVersion = "1.0.0",
            title = "Dup",
            descriptionTr = "Dup",
            generatedAt = "2026-12-11T00:00:00Z",
            clipCount = 2,
            totalBytes = 200L,
            catalogRelativePath = "c.json",
            clips = listOf(clipA, clipA),
        )
        assertTrue(PackIntegrityValidator.validateManifestPolicy(dupManifest).isNotEmpty())

        val quarantinedManifest = dupManifest.copy(clips = listOf(clipA.copy(qualityState = "QUARANTINED")))
        assertTrue(PackIntegrityValidator.validateManifestPolicy(quarantinedManifest).isNotEmpty())

        val validTwoSource = dupManifest.copy(clips = listOf(clipA, clipB))
        assertTrue(PackIntegrityValidator.validateManifestPolicy(validTwoSource).isEmpty())

        val activeAfterRevoke = PackIntegrityValidator.filterActiveClips(
            manifest = validTwoSource,
            extraRevokedSourceIds = setOf("src_a"),
        )
        assertEquals(listOf("c2"), activeAfterRevoke.map { it.clipId })

        assertTrue(PackIntegrityValidator.hasSufficientDiskSpace(10_000L, 50_000_000L))
        assertFalse(PackIntegrityValidator.hasSufficientDiskSpace(10_000L, 1_000_000L))
    }

    @Test
    fun `download url validator blocks private networks, loopback, metadata ips, and embedded credentials`() {
        val blockedUrls = listOf(
            "http://cdn.example.org/pack.zip",
            "https://localhost/pack.zip",
            "https://127.0.0.1/pack.zip",
            "https://[::1]/pack.zip",
            "https://169.254.169.254/latest/meta-data",
            "https://10.0.0.5/pack.zip",
            "https://172.16.0.10/pack.zip",
            "https://192.168.1.50/pack.zip",
            "https://user:secret@cdn.example.org/pack.zip",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        )
        for (url in blockedUrls) {
            val error = PackIntegrityValidator.validateDownloadUrl(url)
            assertTrue("Expected URL to be blocked: $url", error != null)
        }
        assertEquals(
            null,
            PackIntegrityValidator.validateDownloadUrl("https://upload.wikimedia.org/wikipedia/commons/pack.zip"),
        )
    }
}
