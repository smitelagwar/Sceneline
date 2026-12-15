package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.design.SceneLineTheme
import com.example.core.design.components.CinematicLaunchHost
import com.example.core.design.components.LaunchIntroPhase
import com.example.feature.main.MainAppViewModel
import com.example.feature.navigation.SceneLineApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        // Instant zero-flash handoff from Android's #0E1116 system stage into our 3.1s Compose intro
        splashScreen.setOnExitAnimationListener { splashScreenView ->
            splashScreenView.remove()
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as SceneLineApplication).container

        setContent {
            val mainViewModel: MainAppViewModel = viewModel(
                factory = MainAppViewModel.factory(
                    catalogRepository = container.catalogRepository,
                    youtubeCatalogRepository = container.youtubeCatalogRepository,
                    networkStatusProvider = container.networkStatusProvider,
                    progressRepository = container.progressRepository,
                    savedLexiconRepository = container.savedLexiconRepository,
                    learningEngineRepository = container.learningEngineRepository,
                    contentPackManager = container.contentPackManager,
                    personalCoverageAnalyzer = container.personalCoverageAnalyzer,
                    shadowingRecordingStore = container.shadowingRecordingStore,
                    progressExportService = container.progressExportService,
                    preferencesRepository = container.preferencesRepository,
                    onIdleWarmup = { container.lexiconRepository.warmupSearchIndex() },
                ),
            )
            val shellChrome by mainViewModel.appShellChromeState.collectAsStateWithLifecycle()
            val launchIntroPhase by mainViewModel.launchIntroPhase.collectAsStateWithLifecycle()

            // Signals Time To Full Display (TTFD) for Android ART & Macrobenchmark once initial catalog loads
            ReportDrawnWhen { shellChrome.catalogLoaded }

            SceneLineTheme(
                themePreference = shellChrome.themePreference,
                reducedMotion = shellChrome.reducedMotion,
            ) {
                CinematicLaunchHost(
                    phase = launchIntroPhase,
                    isContentReady = shellChrome.feedCatalogReady,
                    onPoisedHoldReached = mainViewModel::onLaunchIntroPoisedHold,
                    onEnterDissolving = mainViewModel::onLaunchIntroDissolving,
                    onCompleted = mainViewModel::onLaunchIntroCompleted,
                ) {
                    val introFinished = launchIntroPhase == LaunchIntroPhase.COMPLETED
                    SceneLineApp(
                        container = container,
                        mainViewModel = mainViewModel,
                        canAutoPlayFeed = introFinished,
                        canMountWebView = introFinished,
                    )
                }
            }
        }
    }
}
