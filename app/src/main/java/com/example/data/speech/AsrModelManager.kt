package com.example.data.speech

import android.content.Context
import com.example.core.model.DeviceAsrReadiness
import com.example.core.model.DeviceComputeReadiness
import com.example.core.model.LocalAsrDownloadState
import com.example.core.model.LocalAsrModelSpec
import com.example.core.network.NetworkStatusProvider
import com.example.core.pack.PackIntegrityValidator
import com.example.core.speech.DeviceComputeMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

interface AsrModelHttpClient {
    fun openRange(url: String, rangeStartBytes: Long): AsrHttpResponse
}

data class AsrHttpResponse(
    val statusCode: Int,
    val contentLength: Long,
    val body: InputStream,
    val closeFn: () -> Unit,
)

class DefaultAsrModelHttpClient : AsrModelHttpClient {
    override fun openRange(url: String, rangeStartBytes: Long): AsrHttpResponse {
        var currentUrl = url
        repeat(MAX_REDIRECTS + 1) {
            PackIntegrityValidator.validateDownloadUrl(currentUrl)?.let { err ->
                throw SecurityException(err)
            }
            val lower = currentUrl.lowercase()
            if (BLOCKED_REDIRECT_EXTENSIONS.any { lower.endsWith(it) || lower.contains("$it?") }) {
                throw SecurityException("Çalıştırılabilir ikili dosya yönlendirmesi engellendi.")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "SceneLineAndroid/1.0")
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
            return AsrHttpResponse(
                statusCode = code,
                contentLength = conn.contentLengthLong,
                body = stream,
                closeFn = { conn.disconnect() },
            )
        }
        throw SecurityException("Çok fazla HTTP yönlendirmesi engellendi.")
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        val BLOCKED_REDIRECT_EXTENSIONS = listOf(".so", ".dex", ".jar", ".apk")
    }
}

/**
 * Manages optional open-licensed local ASR model weights (whisper.cpp / sherpa-onnx spike).
 *
 * Security & Honesty Guarantees (05, 07 A6 gate, Play Policy):
 * - NEVER downloads executable native code (.so, .dex, .jar) dynamically (Play Policy DCL ban).
 *   Only immutable data weights (.bin / .onnx) with verified SHA-256 checksums are allowed.
 * - Enforces HTTPS-only allowlist (blocks HTTP & YouTube URLs), Wi-Fi-only policy, disk headroom,
 *   cooperative cancellation retaining `.part` for HTTP 206 resume, and rollback on SHA-256 mismatch.
 * - JNI native runtime (`jniRuntimeCompiled = false`) stays gated until physical-device
 *   arm64/x86_64 WER + thermal/RAM/battery benchmarks pass. Shadowing works 100% without models.
 */
class AsrModelManager(
    private val modelsDir: File,
    private val networkStatusProvider: NetworkStatusProvider,
    private val computeMonitor: DeviceComputeMonitor,
    private val httpClient: AsrModelHttpClient = DefaultAsrModelHttpClient(),
    private val availableBytesProvider: (File) -> Long = { dir ->
        dir.mkdirs()
        dir.usableSpace
    },
) {
    constructor(
        context: Context,
        networkStatusProvider: NetworkStatusProvider,
        computeMonitor: DeviceComputeMonitor,
    ) : this(
        modelsDir = File(context.applicationContext.filesDir, "asr_models"),
        networkStatusProvider = networkStatusProvider,
        computeMonitor = computeMonitor,
    )

    val catalog: List<LocalAsrModelSpec> = listOf(
        LocalAsrModelSpec(
            modelId = "whisper_tiny_en_q5_1",
            engineFamily = "whisper.cpp",
            displayName = "Whisper Tiny EN (Q5_1)",
            license = "MIT",
            licenseUrl = "https://github.com/ggml-org/whisper.cpp/blob/master/LICENSE",
            supportedAbis = listOf("arm64-v8a", "x86_64"),
            downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.en-q5_1.bin",
            sha256 = "c7d09c469092796a13582c81674d793310a569a7f34b44b1963c27d70e07528c",
            sizeBytes = 32_200_000L,
            minTotalRamMb = 3072,
            jniRuntimeCompiled = false,
            statusNoteTr = "Spike hazır (MIT, ~31 MB ağırlık). JNI çıkarım motoru fiziksel cihaz termal/RAM/WER ölçümü tamamlanana kadar kapalıdır.",
        ),
        LocalAsrModelSpec(
            modelId = "sherpa_onnx_zipformer_en_int8",
            engineFamily = "sherpa-onnx",
            displayName = "Sherpa-ONNX Streaming Zipformer EN (INT8)",
            license = "Apache-2.0",
            licenseUrl = "https://github.com/k2-fsa/sherpa-onnx/blob/master/LICENSE",
            supportedAbis = listOf("arm64-v8a", "x86_64"),
            downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases",
            sha256 = "0000000000000000000000000000000000000000000000000000000000000000",
            sizeBytes = 68_000_000L,
            minTotalRamMb = 4096,
            jniRuntimeCompiled = false,
            statusNoteTr = "Alternatif akışlı aday (Apache-2.0, ~65 MB). Çift paket boyutu nedeniyle ilk spike adayı whisper.cpp tiny.en olarak seçildi.",
        ),
    )

    fun inspectDeviceReadiness(spec: LocalAsrModelSpec = catalog.first()): DeviceAsrReadiness =
        computeMonitor.inspectReadiness(minRamMb = spec.minTotalRamMb)

    fun getModelState(spec: LocalAsrModelSpec): LocalAsrDownloadState {
        val target = modelFile(spec.modelId)
        return if (target.exists() && target.length() > 0L) {
            LocalAsrDownloadState.Installed(
                modelId = spec.modelId,
                filePath = target.absolutePath,
                sha256 = spec.sha256,
            )
        } else {
            LocalAsrDownloadState.NotInstalled
        }
    }

    /**
     * Resumable HTTPS model weight downloader with SHA-256 verification, cancel safety,
     * Wi-Fi/disk/thermal/RAM guards, and automatic rollback on corruption.
     */
    suspend fun downloadModelWeights(
        spec: LocalAsrModelSpec,
        wifiOnly: Boolean = true,
        isCancelled: () -> Boolean = { false },
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): LocalAsrDownloadState = withContext(Dispatchers.IO) {
        // Play Policy DCL guard: never download executable code extensions
        val lowerUrl = spec.downloadUrl.lowercase()
        if (lowerUrl.endsWith(".so") || lowerUrl.endsWith(".dex") || lowerUrl.endsWith(".jar") || lowerUrl.endsWith(".apk")) {
            return@withContext LocalAsrDownloadState.Failed("Güvenlik politikası: çalıştırılabilir kod dosyası indirilemez.")
        }

        val urlError = PackIntegrityValidator.validateDownloadUrl(spec.downloadUrl)
        if (urlError != null) {
            return@withContext LocalAsrDownloadState.Failed(urlError)
        }

        val readiness = inspectDeviceReadiness(spec)
        if (readiness.readiness != DeviceComputeReadiness.READY) {
            return@withContext LocalAsrDownloadState.Failed(readiness.explanationTr)
        }

        if (!networkStatusProvider.isOnline.value) {
            return@withContext LocalAsrDownloadState.Failed("İnternet bağlantısı yok. Gölgeleme stüdyosu modelsiz çalışmaya devam eder.")
        }
        if (wifiOnly && !networkStatusProvider.isUnmeteredWifiNow()) {
            return@withContext LocalAsrDownloadState.Failed("Yalnız Wi-Fi ile indirme açık. Mobil veride model indirme engellendi.")
        }

        modelsDir.mkdirs()
        val available = availableBytesProvider(modelsDir)
        if (!PackIntegrityValidator.hasSufficientDiskSpace(
                requiredBytes = spec.sizeBytes,
                availableBytes = available,
            )
        ) {
            return@withContext LocalAsrDownloadState.Failed("Yetersiz depolama alanı. Model indirilemedi.")
        }

        val partFile = File(modelsDir, "${spec.modelId}.part")
        val finalFile = modelFile(spec.modelId)
        val existingBytes = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L

        var response: AsrHttpResponse? = null
        try {
            response = httpClient.openRange(spec.downloadUrl, existingBytes)
            val append = existingBytes > 0L && response.statusCode == 206
            if (response.statusCode != 200 && response.statusCode != 206) {
                return@withContext LocalAsrDownloadState.Failed("Model indirme HTTP hatası: ${response.statusCode}")
            }

            var downloaded = if (append) existingBytes else 0L
            val expectedTotal = if (spec.sizeBytes > 0L) spec.sizeBytes else downloaded + response.contentLength.coerceAtLeast(0L)
            onProgress(downloaded, expectedTotal)

            FileOutputStream(partFile, append).use { out ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    if (!isActive || isCancelled()) {
                        return@withContext LocalAsrDownloadState.Cancelled
                    }
                    val read = response.body.read(buf)
                    if (read < 0) break
                    out.write(buf, 0, read)
                    downloaded += read
                    onProgress(downloaded, expectedTotal)
                }
                out.flush()
            }

            val actualSha = PackIntegrityValidator.sha256Hex(partFile)
            if (!actualSha.equals(spec.sha256, ignoreCase = true)) {
                partFile.delete()
                return@withContext LocalAsrDownloadState.Failed(
                    "Model SHA-256 doğrulaması başarısız oldu; bozuk dosya güvenlik gereği silindi.",
                )
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            LocalAsrDownloadState.Installed(
                modelId = spec.modelId,
                filePath = finalFile.absolutePath,
                sha256 = actualSha,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            LocalAsrDownloadState.Failed(t.localizedMessage ?: "Model indirilemedi.")
        } finally {
            runCatching { response?.closeFn?.invoke() }
        }
    }

    suspend fun deleteModel(modelId: String): Boolean = withContext(Dispatchers.IO) {
        val target = modelFile(modelId)
        val part = File(modelsDir, "$modelId.part")
        var ok = true
        if (target.exists()) ok = target.delete() && ok
        if (part.exists()) ok = part.delete() && ok
        ok
    }

    private fun modelFile(modelId: String): File {
        val safeId = modelId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(modelsDir, "$safeId.bin")
    }
}
