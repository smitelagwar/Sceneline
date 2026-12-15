package com.example.core.speech

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.example.core.model.DeviceAsrReadiness
import com.example.core.model.DeviceComputeReadiness
import com.example.core.model.LocalAsrAvailability
import com.example.core.model.ShadowingAsrComparison
import com.example.domain.learning.AnswerEvaluator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Pure Kotlin comparator aligning local ASR recognized text against the reference cue
 * using Levenshtein token alignment.
 *
 * CRITICAL HONESTY CONTRACT:
 * Never presents token match ratio as a pronunciation or fluency percentage.
 */
object ShadowingTranscriptComparator {
    fun compare(
        recognizedTranscript: String,
        referenceTranscript: String,
        engineLabel: String,
        isOfflineEngine: Boolean = true,
    ): ShadowingAsrComparison {
        val eval = AnswerEvaluator.evaluateDictation(
            userInput = recognizedTranscript,
            expected = referenceTranscript,
        )
        return ShadowingAsrComparison(
            recognizedTranscript = recognizedTranscript.trim(),
            referenceTranscript = referenceTranscript.trim(),
            evaluation = eval,
            engineLabel = engineLabel,
            isOfflineEngine = isOfflineEngine,
        )
    }
}

/**
 * Evaluates device ABI, total RAM, and thermal state before enabling optional local ASR.
 * Protects low-end or overheated devices from OOM/ANR or thermal runaway (05, 07 A6 gate).
 */
interface DeviceComputeMonitor {
    fun inspectReadiness(minRamMb: Int = MIN_RECOMMENDED_RAM_MB): DeviceAsrReadiness

    companion object {
        const val MIN_RECOMMENDED_RAM_MB = 3072
        val SUPPORTED_LOCAL_ASR_ABIS = setOf("arm64-v8a", "x86_64")
    }
}

class AndroidDeviceComputeMonitor(
    private val context: Context,
) : DeviceComputeMonitor {

    override fun inspectReadiness(minRamMb: Int): DeviceAsrReadiness {
        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val hasSupportedAbi = abis.any { it in DeviceComputeMonitor.SUPPORTED_LOCAL_ASR_ABIS }

        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).toInt()

        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
        } else {
            0
        }

        val thermalLabel = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> "Bilinmiyor (API < 29)"
            thermalStatus <= PowerManager.THERMAL_STATUS_LIGHT -> "Normal"
            thermalStatus == PowerManager.THERMAL_STATUS_MODERATE -> "Orta Isı"
            else -> "Yüksek Isı (Kısıtlı)"
        }

        val isThrottled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE

        return when {
            !hasSupportedAbi -> DeviceAsrReadiness(
                readiness = DeviceComputeReadiness.UNSUPPORTED_ABI,
                supportedAbis = abis,
                totalRamMb = totalRamMb,
                thermalStatusLabelTr = thermalLabel,
                explanationTr = "Yerel ASR yalnızca arm64-v8a veya x86_64 mimarisinde desteklenir. Gölgeleme stüdyosu tam çalışır.",
            )
            isThrottled -> DeviceAsrReadiness(
                readiness = DeviceComputeReadiness.THERMAL_THROTTLED,
                supportedAbis = abis,
                totalRamMb = totalRamMb,
                thermalStatusLabelTr = thermalLabel,
                explanationTr = "Cihaz ısısı yüksek olduğu için yerel ASR geçici olarak kapalıdır. Mikrofonla gölgeleme çalışmaya devam eder.",
            )
            totalRamMb in 1 until minRamMb -> DeviceAsrReadiness(
                readiness = DeviceComputeReadiness.LOW_RAM,
                supportedAbis = abis,
                totalRamMb = totalRamMb,
                thermalStatusLabelTr = thermalLabel,
                explanationTr = "Yerel ASR modeli için en az $minRamMb MB RAM önerilir (mevcut: $totalRamMb MB). Gölgeleme kaydı modelsiz çalışır.",
            )
            else -> DeviceAsrReadiness(
                readiness = DeviceComputeReadiness.READY,
                supportedAbis = abis,
                totalRamMb = totalRamMb,
                thermalStatusLabelTr = thermalLabel,
                explanationTr = "Cihaz donanımı isteğe bağlı yerel ASR için uygun (${abis.firstOrNull() ?: "bilinmiyor"}, $totalRamMb MB RAM, ısı: $thermalLabel).",
            )
        }
    }
}

sealed interface LocalAsrResult {
    data class Recognized(val comparison: ShadowingAsrComparison) : LocalAsrResult
    data class Unavailable(val reasonTr: String) : LocalAsrResult
    data class Error(val reasonTr: String) : LocalAsrResult
    data object Cancelled : LocalAsrResult
}

/**
 * Optional strictly offline / on-device speech recognition engine.
 * Never falls back silently to cloud speech upload.
 */
interface LocalAsrEngine {
    val engineLabel: String
    fun checkAvailability(): LocalAsrAvailability
    suspend fun recognizeOfflineEnglishCue(referenceTextEn: String): LocalAsrResult
    fun cancel()
}

/**
 * Uses Android 13+ (API 33) [SpeechRecognizer.createOnDeviceSpeechRecognizer] with
 * `EXTRA_PREFER_OFFLINE = true`. Strictly refuses cloud fallback on unsupported devices.
 */
class AndroidOnDeviceAsrEngine(
    private val context: Context,
    private val computeMonitor: DeviceComputeMonitor,
) : LocalAsrEngine {

    override val engineLabel: String = "Android Cihaz İçi Konuşma Tanıma (Çevrimdışı)"

    @Volatile
    private var activeRecognizer: SpeechRecognizer? = null

    override fun checkAvailability(): LocalAsrAvailability {
        val readiness = computeMonitor.inspectReadiness()
        if (readiness.readiness == DeviceComputeReadiness.THERMAL_THROTTLED ||
            readiness.readiness == DeviceComputeReadiness.LOW_RAM
        ) {
            return LocalAsrAvailability.DISABLED_THERMAL_OR_RAM_GUARD
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val available = runCatching {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context.applicationContext)
            }.getOrDefault(false)
            return if (available) {
                LocalAsrAvailability.ON_DEVICE_ANDROID_READY
            } else {
                LocalAsrAvailability.UNAVAILABLE_ON_DEVICE
            }
        }
        return LocalAsrAvailability.UNAVAILABLE_ON_DEVICE
    }

    override suspend fun recognizeOfflineEnglishCue(referenceTextEn: String): LocalAsrResult {
        val availability = checkAvailability()
        if (availability != LocalAsrAvailability.ON_DEVICE_ANDROID_READY) {
            return LocalAsrResult.Unavailable(
                when (availability) {
                    LocalAsrAvailability.DISABLED_THERMAL_OR_RAM_GUARD ->
                        "Cihaz ısısı veya RAM sınırı nedeniyle yerel tanıma kapalı. Mikrofonla gölgeleme tam çalışır."
                    else ->
                        "Bu cihazda Android çevrimdışı konuşma paketi yüklü değil. Buluta ses gönderilmez; gölgeleme stüdyosu tam çalışır."
                },
            )
        }

        val hasPermission = ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            return LocalAsrResult.Unavailable("Yerel konuşma tanıma için mikrofon izni gereklidir.")
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return LocalAsrResult.Unavailable("Cihaz içi SpeechRecognizer Android 13+ gerektirir.")
        }

        return withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { cont ->
                val resumed = AtomicBoolean(false)
                val recognizer = runCatching {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
                }.getOrNull()

                if (recognizer == null) {
                    if (resumed.compareAndSet(false, true)) {
                        cont.resume(LocalAsrResult.Unavailable("Cihaz içi tanıyıcı başlatılamadı."))
                    }
                    return@suspendCancellableCoroutine
                }

                activeRecognizer = recognizer

                fun cleanup() {
                    runCatching { recognizer.destroy() }
                    if (activeRecognizer === recognizer) {
                        activeRecognizer = null
                    }
                }

                recognizer.setRecognitionListener(
                    object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) = Unit
                        override fun onBeginningOfSpeech() = Unit
                        override fun onRmsChanged(rmsdB: Float) = Unit
                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                        override fun onEndOfSpeech() = Unit
                        override fun onPartialResults(partialResults: Bundle?) = Unit
                        override fun onEvent(eventType: Int, params: Bundle?) = Unit

                        override fun onError(error: Int) {
                            cleanup()
                            if (resumed.compareAndSet(false, true)) {
                                val msg = when (error) {
                                    SpeechRecognizer.ERROR_NO_MATCH,
                                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                                    -> "Anlaşılır konuşma algılanamadı. Tekrar deneyin."
                                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                                    -> "Cihazda çevrimdışı İngilizce (en-US) dil paketi bulunamadı."
                                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                        "Mikrofon izni eksik."
                                    else -> "Yerel konuşma tanıma hatası (kod: $error)."
                                }
                                cont.resume(LocalAsrResult.Error(msg))
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val topText = matches?.firstOrNull().orEmpty().trim()
                            cleanup()
                            if (resumed.compareAndSet(false, true)) {
                                if (topText.isBlank()) {
                                    cont.resume(LocalAsrResult.Error("Konuşma metne çevrilemedi."))
                                } else {
                                    val comparison = ShadowingTranscriptComparator.compare(
                                        recognizedTranscript = topText,
                                        referenceTranscript = referenceTextEn,
                                        engineLabel = engineLabel,
                                        isOfflineEngine = true,
                                    )
                                    cont.resume(LocalAsrResult.Recognized(comparison))
                                }
                            }
                        }
                    },
                )

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }

                cont.invokeOnCancellation {
                    runCatching { recognizer.cancel() }
                    cleanup()
                }

                runCatching { recognizer.startListening(intent) }
                    .onFailure { err ->
                        cleanup()
                        if (resumed.compareAndSet(false, true)) {
                            cont.resume(
                                LocalAsrResult.Error(
                                    err.localizedMessage ?: "Yerel konuşma tanıma başlatılamadı.",
                                ),
                            )
                        }
                    }
            }
        }
    }

    override fun cancel() {
        runCatching { activeRecognizer?.cancel() }
        runCatching { activeRecognizer?.destroy() }
        activeRecognizer = null
    }
}
