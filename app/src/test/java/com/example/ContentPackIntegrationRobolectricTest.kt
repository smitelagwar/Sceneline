package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.SceneDatabase
import com.example.core.model.ContentPackManifest
import com.example.core.model.EvidenceSource
import com.example.core.model.ExerciseTaskType
import com.example.core.model.LearningSkill
import com.example.core.model.PackAttribution
import com.example.core.model.PackClipEntry
import com.example.core.model.PackDownloadPolicy
import com.example.core.model.PackFileEntry
import com.example.core.model.PackInstallResult
import com.example.core.network.NetworkStatusProvider
import com.example.core.pack.PackIntegrityValidator
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.learning.LearningEngineRepository
import com.example.data.learning.StudyProgressRepository
import com.example.data.pack.ContentPackManager
import com.example.data.pack.DiskSpaceProvider
import com.example.data.pack.PackHttpResponse
import com.example.data.pack.PackHttpTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ContentPackIntegrationRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: SceneDatabase
    private lateinit var packsRoot: File

    private val json = Json { prettyPrint = true }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        packsRoot = File(context.cacheDir, "test_packs_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
        packsRoot.deleteRecursively()
    }

    @Test
    fun `bundled 12-clip multi-source catalog resolves per-source CC BY 4_0 and CC BY 3_0 rights`() = runBlocking {
        val catalog = PilotCatalogRepository(context).getCatalog()
        assertEquals(12, catalog.clips.size)
        assertEquals(2, catalog.sourcesById.size)

        val sfClips = catalog.clips.filter { it.sourceId == "blender_sprite_fright_2021" }
        val tosClips = catalog.clips.filter { it.sourceId == "blender_tears_of_steel_2012" }
        assertEquals(8, sfClips.size)
        assertEquals(4, tosClips.size)

        assertTrue(sfClips.all { it.rights.license == "CC BY 4.0" && it.accent == "EN-GB" })
        assertTrue(tosClips.all { it.rights.license == "CC BY 3.0" && it.accent == "EN-US" })
    }

    @Test
    fun `verifyBundledPackIntegrity validates live SHA-256 of all 25 bundled pilot files`() = runBlocking {
        val manager = ContentPackManager(
            context = context,
            networkStatusProvider = ConfigurableNetworkProvider(online = false, wifi = false),
            packsRootDir = packsRoot,
        )
        val manifest = manager.loadBundledPackManifest()
        assertEquals("sceneline_open_pilot_v1", manifest.packId)
        assertEquals(12, manifest.clipCount)
        assertEquals(25, manifest.files.size)

        val audit = manager.verifyBundledPackIntegrity()
        assertTrue("Expected all bundled files healthy, mismatches=${audit.mismatchedPaths}", audit.isHealthy)
        assertEquals(25, audit.verifiedFiles)
        assertEquals(25, audit.totalFiles)
        assertTrue(audit.mismatchedPaths.isEmpty())
    }

    @Test
    fun `pack download enforces offline, wifi-only, disk-full, quota, cancel-resume, corruption rollback, and delete`() = runBlocking {
        val (zipBytes, zipSha) = buildSyntheticPackZipBytes(packId = "extra_pack_v1")
        val net = ConfigurableNetworkProvider(online = false, wifi = false)
        var availableDisk = 500L * 1024L * 1024L
        val transport = FakeRangePackTransport(zipBytes)

        val manager = ContentPackManager(
            context = context,
            networkStatusProvider = net,
            packsRootDir = packsRoot,
            httpTransport = transport,
            diskSpaceProvider = DiskSpaceProvider { availableDisk },
        )

        val url = "https://cdn.example.org/packs/extra_pack_v1.zip"

        // 1. Offline rejected
        val offlineRes = manager.downloadAndInstallPack("extra_pack_v1", url, zipSha, zipBytes.size.toLong())
        assertEquals(PackInstallResult.Offline, offlineRes)

        // 2. Cellular blocked when wifiOnly = true
        net.setState(online = true, wifi = false)
        val cellularRes = manager.downloadAndInstallPack(
            packId = "extra_pack_v1",
            downloadUrl = url,
            expectedZipSha256 = zipSha,
            expectedBytes = zipBytes.size.toLong(),
            policy = PackDownloadPolicy(wifiOnly = true),
        )
        assertEquals(PackInstallResult.BlockedByWifiOnlyPolicy, cellularRes)

        // 3. Full disk blocked
        net.setState(online = true, wifi = true)
        availableDisk = 1_000L
        val fullDiskRes = manager.downloadAndInstallPack("extra_pack_v1", url, zipSha, zipBytes.size.toLong())
        assertTrue(fullDiskRes is PackInstallResult.InsufficientStorage)

        // 4. Quota exceeded blocked
        availableDisk = 500L * 1024L * 1024L
        val quotaRes = manager.downloadAndInstallPack(
            packId = "extra_pack_v1",
            downloadUrl = url,
            expectedZipSha256 = zipSha,
            expectedBytes = zipBytes.size.toLong(),
            policy = PackDownloadPolicy(wifiOnly = true, maxStorageQuotaBytes = 10L),
        )
        assertTrue(quotaRes is PackInstallResult.QuotaExceeded)

        // 5. Partial download + cooperative cancellation retains .part, then resumes with HTTP 206 Range
        transport.throwCancelAfterBytes = zipBytes.size / 2
        val cancelRes = manager.downloadAndInstallPack("extra_pack_v1", url, zipSha, zipBytes.size.toLong())
        assertTrue("Expected Cancelled result, got $cancelRes", cancelRes is PackInstallResult.Cancelled)
        val retained = (cancelRes as PackInstallResult.Cancelled).partialBytesRetained
        assertTrue("Expected partial bytes retained > 0, got $retained", retained > 0L)

        transport.throwCancelAfterBytes = null
        val resumedRes = manager.downloadAndInstallPack("extra_pack_v1", url, zipSha, zipBytes.size.toLong())
        assertTrue("Expected Installed after resume, got $resumedRes", resumedRes is PackInstallResult.Installed)
        val installed = resumedRes as PackInstallResult.Installed
        assertEquals(retained, installed.resumedFromBytes)
        assertEquals(2, installed.clipCount)
        assertEquals(1, manager.listInstalledPacks().size)

        // 6. Corrupted SHA-256 rolls back cleanly without corrupting existing pack
        val badShaRes = manager.downloadAndInstallPack("bad_pack", url, "0".repeat(64), zipBytes.size.toLong())
        assertTrue(badShaRes is PackInstallResult.IntegrityFailed)
        assertFalse(File(packsRoot, "bad_pack").exists())
        assertFalse(File(packsRoot, "bad_pack.staging").exists())

        // 7. Clean delete removes installed pack
        assertTrue(manager.deleteInstalledPack("extra_pack_v1"))
        assertTrue(manager.listInstalledPacks().isEmpty())
    }

    @Test
    fun `rights revocation deletes local media files while preserving Room progress and FSRS history`() = runBlocking {
        val (zipBytes, zipSha) = buildSyntheticPackZipBytes(packId = "revoke_pack_v1")
        val manager = ContentPackManager(
            context = context,
            networkStatusProvider = ConfigurableNetworkProvider(online = true, wifi = true),
            packsRootDir = packsRoot,
            httpTransport = FakeRangePackTransport(zipBytes),
            diskSpaceProvider = DiskSpaceProvider { 500L * 1024L * 1024L },
        )

        val installRes = manager.downloadAndInstallPack(
            packId = "revoke_pack_v1",
            downloadUrl = "https://cdn.example.org/packs/revoke_pack_v1.zip",
            expectedZipSha256 = zipSha,
            expectedBytes = zipBytes.size.toLong(),
        )
        assertTrue(installRes is PackInstallResult.Installed)

        // Record real Room playback progress, saved cue, and FSRS-6 review history for clip_rev_1
        val progressRepo = StudyProgressRepository(db.sceneDao())
        val learningRepo = LearningEngineRepository(db)
        progressRepo.recordPlaybackSnapshot(
            clipId = "clip_rev_1",
            positionMs = 4200L,
            durationMs = 8000L,
            markCompleted = true,
            incrementWatchCount = true,
        )
        learningRepo.recordMeasuredAttempt(
            eventId = "evt_revoke_test_1",
            targetKey = "phrase:revoke_target",
            skill = LearningSkill.DICTATION,
            taskType = ExerciseTaskType.DICTATION,
            evidenceSource = EvidenceSource.CLIP_LESSON,
            targetLabel = "follow our passions",
            targetMeaningTr = "tutkularımızın peşinden gitmek",
            sampleSentenceEn = "We have to follow our passions.",
            sampleSentenceTr = "Tutkularımızın peşinden gitmeliyiz.",
            isCorrect = true,
            hintLevel = 0,
            latencyMs = 2400L,
            clipId = "clip_rev_1",
            contentVersion = "1.0.0",
        )

        // Revoke source_revoked -> local media & thumb deleted, second source untouched
        val revocation = manager.revokePackRights(
            packId = "revoke_pack_v1",
            revokedSourceIds = setOf("source_revoked"),
        )
        assertEquals(setOf("clip_rev_1"), revocation.revokedClipIds)
        assertEquals(2, revocation.removedFileCount)

        val packDir = File(packsRoot, "revoke_pack_v1")
        assertFalse(File(packDir, "media/clip_rev_1.mp4").exists())
        assertFalse(File(packDir, "thumbs/clip_rev_1.jpg").exists())
        assertTrue(File(packDir, "media/clip_keep_2.mp4").exists())

        val reloadedManifest = manager.listInstalledPacks().single()
        val activeAfter = PackIntegrityValidator.filterActiveClips(reloadedManifest)
        assertEquals(listOf("clip_keep_2"), activeAfter.map { it.clipId })

        // Verify Room user learning history was NOT deleted!
        val progress = progressRepo.allProgress.first()
        assertEquals(1, progress.size)
        assertEquals("clip_rev_1", progress.first().clipId)
        assertTrue(progress.first().completed)

        val fsrs = learningRepo.allFsrsStates.first()
        assertEquals(1, fsrs.size)
        assertEquals("phrase:revoke_target", fsrs.first().targetKey)
    }

    private fun buildSyntheticPackZipBytes(packId: String): Pair<ByteArray, String> {
        val mp4One = ByteArray(1024) { (it % 251).toByte() }
        val jpgOne = ByteArray(512) { ((it + 7) % 251).toByte() }
        val mp4Two = ByteArray(1024) { ((it + 33) % 251).toByte() }
        val jpgTwo = ByteArray(512) { ((it + 55) % 251).toByte() }

        val shaM1 = PackIntegrityValidator.sha256Hex(ByteArrayInputStream(mp4One))
        val shaT1 = PackIntegrityValidator.sha256Hex(ByteArrayInputStream(jpgOne))
        val shaM2 = PackIntegrityValidator.sha256Hex(ByteArrayInputStream(mp4Two))
        val shaT2 = PackIntegrityValidator.sha256Hex(ByteArrayInputStream(jpgTwo))

        val manifest = ContentPackManifest(
            schemaVersion = 1,
            packId = packId,
            packVersion = "1.0.0",
            title = "Synthetic Verified Pack",
            descriptionTr = "Test paketi",
            generatedAt = "2026-12-11T00:00:00Z",
            clipCount = 2,
            totalBytes = (mp4One.size + jpgOne.size + mp4Two.size + jpgTwo.size).toLong(),
            catalogRelativePath = "catalog.json",
            attributions = listOf(
                PackAttribution("source_revoked", "Source A", "CC BY 4.0", "https://creativecommons.org/licenses/by/4.0/", "Studio A", "https://example.org/a"),
                PackAttribution("source_kept", "Source B", "CC BY 3.0", "https://creativecommons.org/licenses/by/3.0/", "Studio B", "https://example.org/b"),
            ),
            clips = listOf(
                PackClipEntry("clip_rev_1", "source_revoked", "Clip 1", "A2", "EN-GB", 6000L, "media/clip_rev_1.mp4", shaM1, mp4One.size.toLong(), "thumbs/clip_rev_1.jpg", shaT1, "CC BY 4.0"),
                PackClipEntry("clip_keep_2", "source_kept", "Clip 2", "B1", "EN-US", 7000L, "media/clip_keep_2.mp4", shaM2, mp4Two.size.toLong(), "thumbs/clip_keep_2.jpg", shaT2, "CC BY 3.0"),
            ),
            files = listOf(
                PackFileEntry("media/clip_rev_1.mp4", shaM1, mp4One.size.toLong(), "MEDIA_MP4"),
                PackFileEntry("thumbs/clip_rev_1.jpg", shaT1, jpgOne.size.toLong(), "THUMB_JPG"),
                PackFileEntry("media/clip_keep_2.mp4", shaM2, mp4Two.size.toLong(), "MEDIA_MP4"),
                PackFileEntry("thumbs/clip_keep_2.jpg", shaT2, jpgTwo.size.toLong(), "THUMB_JPG"),
            ),
        )

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun add(name: String, data: ByteArray) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
            add("pack_manifest.json", json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
            add("media/clip_rev_1.mp4", mp4One)
            add("thumbs/clip_rev_1.jpg", jpgOne)
            add("media/clip_keep_2.mp4", mp4Two)
            add("thumbs/clip_keep_2.jpg", jpgTwo)
        }
        val zipBytes = baos.toByteArray()
        val zipSha = PackIntegrityValidator.sha256Hex(ByteArrayInputStream(zipBytes))
        return zipBytes to zipSha
    }
}

private class ConfigurableNetworkProvider(
    online: Boolean,
    private var wifi: Boolean,
) : NetworkStatusProvider {
    private val _isOnline = MutableStateFlow(online)
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    fun setState(online: Boolean, wifi: Boolean) {
        _isOnline.value = online
        this.wifi = wifi
    }

    override fun checkNow(): Boolean = _isOnline.value
    override fun isUnmeteredWifiNow(): Boolean = _isOnline.value && wifi
}

private class FakeRangePackTransport(
    private val payload: ByteArray,
) : PackHttpTransport {
    var throwCancelAfterBytes: Int? = null

    override fun openRangeStream(url: String, rangeStartBytes: Long): PackHttpResponse {
        val offset = rangeStartBytes.toInt().coerceIn(0, payload.size)
        val slice = payload.copyOfRange(offset, payload.size)
        val status = if (offset > 0) 206 else 200
        val cancelLimit = throwCancelAfterBytes
        val stream: InputStream = if (cancelLimit != null) {
            object : InputStream() {
                private var pos = 0
                override fun read(): Int {
                    if (pos >= cancelLimit) throw CancellationException("Simulated user cancel")
                    return if (pos < slice.size) slice[pos++].toInt() and 0xFF else -1
                }

                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (pos >= cancelLimit) throw CancellationException("Simulated user cancel")
                    if (pos >= slice.size) return -1
                    val toRead = minOf(len, cancelLimit - pos, slice.size - pos)
                    System.arraycopy(slice, pos, b, off, toRead)
                    pos += toRead
                    return toRead
                }
            }
        } else {
            ByteArrayInputStream(slice)
        }
        return PackHttpResponse(
            statusCode = status,
            contentLength = slice.size.toLong(),
            body = stream,
        )
    }
}
