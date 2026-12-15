package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.SceneDatabase
import com.example.core.media.CueLoopBounds
import com.example.core.media.PlaybackPhase
import com.example.core.media.PlayerCapabilities
import com.example.core.media.PlayerState
import com.example.core.media.SceneMediaSource
import com.example.core.media.ScenePlayer
import com.example.core.model.SubtitleMode
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.learning.StudyProgressRepository
import com.example.feature.player.PlayerViewModel
import com.example.feature.youtube.SubtitleBackdropStyle
import com.example.feature.youtube.SubtitleTextScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SceneLineRobolectricTest {

    private lateinit var context: Context
    private lateinit var database: SceneDatabase
    private lateinit var progressRepository: StudyProgressRepository
    private lateinit var catalogRepository: PilotCatalogRepository
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        progressRepository = StudyProgressRepository(database.sceneDao())
        catalogRepository = PilotCatalogRepository(context)
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `app label matches brand identity`() {
        assertEquals("SceneLine", context.getString(R.string.app_name))
    }

    @Test
    fun `bundled CC BY 4_0 pilot catalog validates all media, thumbnails, rights, and cues`() {
        kotlinx.coroutines.runBlocking {
            val catalog = catalogRepository.getCatalog()
            assertEquals(1, catalog.schemaVersion)
            assertEquals("CC BY 4.0", catalog.rights.license)
            assertEquals("APPROVED", catalog.rights.state)
            assertEquals(2, catalog.sourcesById.size)
            assertEquals(12, catalog.clips.size)

            for (clip in catalog.clips) {
                assertTrue("Clip ${clip.clipId} must have positive duration", clip.durationMs > 0L)
                assertTrue("Clip ${clip.clipId} must have cues", clip.cues.isNotEmpty())
                assertTrue("Clip ${clip.clipId} SHA-256 must be present", clip.mediaSha256.length >= 32)

                // Verify actual bundled MP4 and JPG assets exist and are non-empty
                val mediaSize = context.assets.open(clip.mediaAssetPath).use { it.readBytes().size }
                assertTrue("Media asset ${clip.mediaAssetPath} must be > 100KB", mediaSize > 100_000)

                val thumbSize = context.assets.open(clip.thumbAssetPath).use { it.readBytes().size }
                assertTrue("Thumb asset ${clip.thumbAssetPath} must be > 1KB", thumbSize > 1_000)

                for (cue in clip.cues) {
                    assertTrue("Cue ${cue.cueId} end > start", cue.endMs > cue.startMs)
                    assertTrue("Cue ${cue.cueId} EN non-blank", cue.textEn.isNotBlank())
                    assertTrue("Cue ${cue.cueId} TR non-blank", cue.textTr.isNotBlank())
                }
            }
        }
    }

    @Test
    fun `Room study progress persists position, replay count, completion, and saved cues`() {
        kotlinx.coroutines.runBlocking {
            val catalog = catalogRepository.getCatalog()
            val firstClip = catalog.clips.first()
            val firstCue = firstClip.cues.first()

            progressRepository.recordPlaybackSnapshot(
                clipId = firstClip.clipId,
                positionMs = 3_200L,
                durationMs = firstClip.durationMs,
                incrementWatchCount = true,
            )
            progressRepository.recordCueReplay(firstClip.clipId, 575L, firstClip.durationMs)
            progressRepository.recordCueReplay(firstClip.clipId, 575L, firstClip.durationMs)

            val saved = progressRepository.getClipProgress(firstClip.clipId)
            assertNotNull(saved)
            assertEquals(2, saved?.replayCount)
            assertEquals(1, saved?.watchCount)
            assertFalse(saved?.completed ?: true)

            // Saving and removing a cue
            progressRepository.toggleSaveCue(firstClip, firstCue, currentlySaved = false)
            assertEquals(1, progressRepository.savedCues.first().size)
            assertEquals(firstCue.cueId, progressRepository.savedCues.first().first().cueId)

            progressRepository.toggleSaveCue(firstClip, firstCue, currentlySaved = true)
            assertTrue(progressRepository.savedCues.first().isEmpty())

            // Completion threshold (>= 88%)
            progressRepository.recordPlaybackSnapshot(
                clipId = firstClip.clipId,
                positionMs = (firstClip.durationMs * 0.92).toLong(),
                durationMs = firstClip.durationMs,
            )
            assertTrue(progressRepository.getClipProgress(firstClip.clipId)?.completed == true)
        }
    }

    @Test
    fun `PlayerViewModel synchronizes active cues, loops, replays, speed, and subtitle modes`() {
        kotlinx.coroutines.runBlocking {
            val prefsFile = File(context.cacheDir, "test_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(
                scope = dsScope,
                produceFile = { prefsFile },
            )
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakePlayer = FakeScenePlayer()

            val vm = PlayerViewModel(
                clipId = "sf_scene_01_snail",
                explicitStartMs = null,
                catalogRepository = catalogRepository,
                progressRepository = progressRepository,
                preferencesRepository = prefsRepo,
                scenePlayer = fakePlayer,
            )

            val loadedState = kotlinx.coroutines.withTimeout(5_000L) {
                vm.uiState.first { !it.isLoading }
            }
            assertFalse(loadedState.isLoading)
            assertEquals("Hello, Mr. Snail!", loadedState.clip?.title)

            // Advance playback into cue 2 (2658..5533 ms)
            fakePlayer.seekTo(3_000L)
            val cue2State = kotlinx.coroutines.withTimeout(5_000L) {
                vm.uiState.first { it.primaryActiveCue?.cueId == "sf_01_c2" }
            }
            assertEquals("sf_01_c2", cue2State.primaryActiveCue?.cueId)

            // Replay cue 2 -> jumps to 2658ms and records replay in Room
            vm.replayCurrentCue()
            val replayedState = kotlinx.coroutines.withTimeout(5_000L) {
                vm.uiState.first { it.replayCount == 1 }
            }
            assertEquals(2_658L, fakePlayer.state.value.positionMs)
            assertEquals(1, replayedState.replayCount)
            assertEquals(1, progressRepository.getClipProgress("sf_scene_01_snail")?.replayCount)

            // Toggle A-B cue loop
            vm.toggleCueLoop()
            val loopedState = kotlinx.coroutines.withTimeout(5_000L) {
                vm.uiState.first { it.isCueLoopActive }
            }
            assertEquals(CueLoopBounds("sf_01_c2", 2_658L, 5_533L), fakePlayer.state.value.loopBounds)
            assertTrue(loopedState.isCueLoopActive)

            // Cycle playback speed 1.0 -> 1.25 -> 0.75
            vm.cyclePlaybackSpeed()
            assertEquals(1.25f, fakePlayer.state.value.playbackSpeed, 0.01f)
            vm.cyclePlaybackSpeed()
            assertEquals(0.75f, fakePlayer.state.value.playbackSpeed, 0.01f)

            // Toggle subtitle modes
            vm.setSubtitleMode(SubtitleMode.OFF)
            val hiddenSubState = kotlinx.coroutines.withTimeout(5_000L) {
                vm.uiState.first { it.subtitleMode == SubtitleMode.OFF }
            }
            assertEquals(SubtitleMode.OFF, hiddenSubState.subtitleMode)

            // Backgrounding pauses and saves position
            vm.onBackgrounded()
            assertFalse(fakePlayer.state.value.isPlaying)

            dsScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
            prefsFile.delete()
        }
    }

    @Test
    fun `PlayerViewModel unified cinema controls handle mute, direct speed, subtitle styling, clip loop, and sentence jumps`() {
        kotlinx.coroutines.runBlocking {
            val prefsFile = File(context.cacheDir, "test_cinema_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(
                scope = dsScope,
                produceFile = { prefsFile },
            )
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakePlayer = FakeScenePlayer()

            val vm = PlayerViewModel(
                clipId = "sf_scene_01_snail",
                explicitStartMs = null,
                catalogRepository = catalogRepository,
                progressRepository = progressRepository,
                preferencesRepository = prefsRepo,
                scenePlayer = fakePlayer,
            )

            val loaded = kotlinx.coroutines.withTimeout(5_000L) {
                vm.uiState.first { !it.isLoading && it.clip != null }
            }
            val clip = checkNotNull(loaded.clip)
            assertTrue(clip.cues.size >= 3)

            // Mute toggle updates unified PlayerState
            assertFalse(loaded.isMuted)
            vm.toggleMute()
            assertTrue(kotlinx.coroutines.withTimeout(5_000L) { vm.uiState.first { it.isMuted } }.isMuted)
            vm.toggleMute()
            assertFalse(kotlinx.coroutines.withTimeout(5_000L) { vm.uiState.first { !it.isMuted } }.isMuted)

            // Direct speed selection (0.5x..1.5x)
            vm.setSpeed(1.5f)
            assertEquals(1.5f, fakePlayer.state.value.playbackSpeed, 0.01f)
            vm.setSpeed(0.5f)
            assertEquals(0.5f, fakePlayer.state.value.playbackSpeed, 0.01f)

            // Subtitle customization menu options
            vm.setSubtitleTextScale(SubtitleTextScale.LARGE)
            vm.setSubtitleBackdropStyle(SubtitleBackdropStyle.MINIMAL)
            val styled = kotlinx.coroutines.withTimeout(5_000L) {
                vm.uiState.first {
                    it.subtitleTextScale == SubtitleTextScale.LARGE &&
                        it.subtitleBackdropStyle == SubtitleBackdropStyle.MINIMAL
                }
            }
            assertEquals(SubtitleTextScale.LARGE, styled.subtitleTextScale)
            assertEquals(SubtitleBackdropStyle.MINIMAL, styled.subtitleBackdropStyle)

            // Clip loop toggle sets loopClip & isAnyLoopActive
            vm.toggleClipLoop()
            val clipLooped = kotlinx.coroutines.withTimeout(5_000L) { vm.uiState.first { it.loopClip } }
            assertTrue(clipLooped.isAnyLoopActive)
            vm.toggleClipLoop()
            assertFalse(kotlinx.coroutines.withTimeout(5_000L) { vm.uiState.first { !it.loopClip } }.isAnyLoopActive)

            // Sentence-to-sentence jumps advance & return cleanly
            fakePlayer.seekTo(clip.cues[0].startMs + 200L)
            kotlinx.coroutines.withTimeout(5_000L) {
                vm.uiState.first { it.playerState.positionMs == clip.cues[0].startMs + 200L }
            }
            assertTrue(vm.jumpNextCue())
            assertEquals(clip.cues[1].startMs, fakePlayer.state.value.positionMs)
            vm.jumpPreviousCue()
            assertEquals(clip.cues[0].startMs, fakePlayer.state.value.positionMs)

            // Direct tap on stacked transcript subtitle cards seeks cleanly to each cue's timestamp & plays
            fakePlayer.pause()
            assertFalse(fakePlayer.state.value.isPlaying)
            vm.seekToCue(clip.cues[2], playImmediately = true)
            assertEquals(clip.cues[2].startMs, fakePlayer.state.value.positionMs)
            assertTrue(fakePlayer.state.value.isPlaying)
            val afterThirdTap = kotlinx.coroutines.withTimeout(5_000L) {
                vm.uiState.first { it.primaryActiveCue?.cueId == clip.cues[2].cueId }
            }
            assertEquals(clip.cues[2].cueId, afterThirdTap.primaryActiveCue?.cueId)

            vm.seekToCue(clip.cues[1], playImmediately = true)
            assertEquals(clip.cues[1].startMs, fakePlayer.state.value.positionMs)
            assertTrue(fakePlayer.state.value.isPlaying)

            dsScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
            prefsFile.delete()
        }
    }
}

private class FakeScenePlayer : ScenePlayer {
    override val capabilities = PlayerCapabilities(
        offlineCapable = true,
        exactClipLoop = true,
        wordTimingAvailable = false,
        supportedSpeeds = listOf(0.75f, 1.0f, 1.25f),
        externalTranscriptAvailable = true,
    )

    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    override fun prepare(source: SceneMediaSource, initialSpeed: Float, autoPlay: Boolean) {
        val asset = source as SceneMediaSource.BundledAsset
        _state.update {
            it.copy(
                phase = if (autoPlay) PlaybackPhase.PLAYING else PlaybackPhase.PAUSED,
                positionMs = asset.startPositionMs,
                durationMs = asset.durationMs,
                playbackSpeed = initialSpeed,
                loopBounds = null,
            )
        }
    }

    override fun play() {
        _state.update { it.copy(phase = PlaybackPhase.PLAYING) }
    }

    override fun pause() {
        _state.update { it.copy(phase = PlaybackPhase.PAUSED) }
    }

    override fun togglePlayPause() {
        if (_state.value.isPlaying) pause() else play()
    }

    override fun seekTo(positionMs: Long) {
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    override fun setSpeed(speed: Float) {
        _state.update { it.copy(playbackSpeed = speed) }
    }

    override fun setMuted(muted: Boolean) {
        _state.update { it.copy(isMuted = muted) }
    }

    override fun setCueLoop(bounds: CueLoopBounds?) {
        _state.update { it.copy(loopBounds = bounds) }
    }

    override fun release() {
        _state.update { it.copy(phase = PlaybackPhase.IDLE) }
    }
}
