package com.example.core.model

import kotlinx.serialization.Serializable

@Serializable
data class ContentPackManifest(
    val schemaVersion: Int,
    val packId: String,
    val packVersion: String,
    val title: String,
    val descriptionTr: String,
    val generatedAt: String,
    val clipCount: Int,
    val totalBytes: Long,
    val catalogRelativePath: String,
    val revokedSourceIds: List<String> = emptyList(),
    val revokedClipIds: List<String> = emptyList(),
    val attributions: List<PackAttribution> = emptyList(),
    val clips: List<PackClipEntry> = emptyList(),
    val files: List<PackFileEntry> = emptyList(),
)

@Serializable
data class PackAttribution(
    val sourceId: String,
    val sourceTitle: String,
    val license: String,
    val licenseUrl: String,
    val attribution: String,
    val sourceUrl: String,
    val evidenceUrl: String = "",
    val checkedAt: String = "",
    val state: String = "APPROVED",
)

@Serializable
data class PackClipEntry(
    val clipId: String,
    val sourceId: String,
    val title: String,
    val cefrEstimate: String,
    val accent: String,
    val durationMs: Long,
    val mediaRelativePath: String,
    val mediaSha256: String,
    val mediaBytes: Long,
    val thumbRelativePath: String,
    val thumbSha256: String,
    val license: String,
    val rightsState: String = "APPROVED",
    val qualityState: String = "READY",
)

@Serializable
data class PackFileEntry(
    val relativePath: String,
    val sha256: String,
    val bytes: Long,
    val kind: String,
)

data class PackAuditResult(
    val packId: String,
    val packVersion: String,
    val verifiedFiles: Int,
    val totalFiles: Int,
    val verifiedBytes: Long,
    val mismatchedPaths: List<String>,
    val checkedAtEpochMs: Long,
) {
    val isHealthy: Boolean
        get() = verifiedFiles == totalFiles && mismatchedPaths.isEmpty() && totalFiles > 0
}

data class PackDownloadPolicy(
    val wifiOnly: Boolean = true,
    val maxStorageQuotaBytes: Long = 250L * 1024L * 1024L,
    val minFreeDiskBufferBytes: Long = 25L * 1024L * 1024L,
)

sealed class PackInstallResult {
    data class Installed(
        val packId: String,
        val packVersion: String,
        val clipCount: Int,
        val totalBytes: Long,
        val resumedFromBytes: Long,
    ) : PackInstallResult()

    data object Offline : PackInstallResult()
    data object BlockedByWifiOnlyPolicy : PackInstallResult()
    data class InsufficientStorage(val requiredBytes: Long, val availableBytes: Long) : PackInstallResult()
    data class QuotaExceeded(val projectedBytes: Long, val quotaBytes: Long) : PackInstallResult()
    data class InvalidUrl(val reason: String) : PackInstallResult()
    data class IntegrityFailed(val reasons: List<String>) : PackInstallResult()
    data class Cancelled(val partialBytesRetained: Long) : PackInstallResult()
    data class IoError(val message: String) : PackInstallResult()
}

data class PackRevocationResult(
    val packId: String,
    val revokedClipIds: Set<String>,
    val removedFileCount: Int,
    val freedBytes: Long,
)
