package com.example.feature.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.ThemePreference
import com.example.core.model.SubtitleMode
import com.example.core.model.UserPreferences
import com.example.data.speech.RecordingStorageStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    preferences: UserPreferences,
    onSelectTheme: (ThemePreference) -> Unit,
    onSelectDefaultSpeed: (Float) -> Unit,
    onSelectSubtitleMode: (SubtitleMode) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onToggleWifiOnly: ((Boolean) -> Unit)? = null,
    onSelectStorageQuotaMb: ((Int) -> Unit)? = null,
    bundledPackBytes: Long = 0L,
    recordingStats: RecordingStorageStats = RecordingStorageStats(0, 0L),
    onDeleteAllRecordings: (() -> Unit)? = null,
    onBuildExportJson: (suspend () -> String)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportStatusTr by remember { mutableStateOf<String?>(null) }
    var showAttributionsDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri == null || onBuildExportJson == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val payload = onBuildExportJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    } ?: error("Hedef dosya açılamadı.")
                }
            }.onSuccess {
                exportStatusTr = "Öğrenme ilerlemesi yerel JSON dosyasına kaydedildi."
            }.onFailure { err ->
                exportStatusTr = "Dışa aktarma başarısız: ${err.localizedMessage ?: "Bilinmeyen hata"}"
            }
        }
    }

    if (showAttributionsDialog) {
        AttributionsAndPrivacyDialog(onDismiss = { showAttributionsDialog = false })
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("settings_sheet_content"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Theme preference
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_theme_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ThemePreference.SYSTEM to R.string.settings_theme_system,
                        ThemePreference.DARK to R.string.settings_theme_dark,
                        ThemePreference.LIGHT to R.string.settings_theme_light,
                    ).forEach { (pref, labelRes) ->
                        FilterChip(
                            selected = preferences.themePreference == pref,
                            onClick = { onSelectTheme(pref) },
                            label = { Text(text = stringResource(labelRes)) },
                            modifier = Modifier.testTag("settings_theme_${pref.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }

            // Default playback speed
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_default_speed),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.75f to "0.75×", 1.0f to "1.0×", 1.25f to "1.25×").forEach { (speed, label) ->
                        FilterChip(
                            selected = preferences.defaultSpeed == speed,
                            onClick = { onSelectDefaultSpeed(speed) },
                            label = { Text(text = label) },
                            modifier = Modifier.testTag("settings_speed_$label"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }

            // Default subtitle mode
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_default_subtitles),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        SubtitleMode.EN_TR to R.string.player_sub_mode_both,
                        SubtitleMode.EN_ONLY to R.string.player_sub_mode_en,
                        SubtitleMode.OFF to R.string.player_sub_mode_off,
                    ).forEach { (mode, labelRes) ->
                        FilterChip(
                            selected = preferences.defaultSubtitleMode == mode,
                            onClick = { onSelectSubtitleMode(mode) },
                            label = { Text(text = stringResource(labelRes)) },
                            modifier = Modifier.testTag("settings_sub_${mode.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }

            HorizontalDivider(color = SceneTheme.colors.subtleDivider)

            // Reduced motion toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_reduced_motion),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.settings_reduced_motion_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = preferences.reducedMotion,
                    onCheckedChange = onToggleReducedMotion,
                    modifier = Modifier.testTag("settings_reduced_motion_switch"),
                )
            }

            // A7: Storage & Download Policy
            if (onToggleWifiOnly != null || onSelectStorageQuotaMb != null || onDeleteAllRecordings != null) {
                HorizontalDivider(color = SceneTheme.colors.subtleDivider)

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.settings_storage_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    if (onToggleWifiOnly != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_wifi_only_label),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.settings_wifi_only_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = preferences.wifiOnlyDownloads,
                                onCheckedChange = onToggleWifiOnly,
                                modifier = Modifier.testTag("settings_wifi_only_switch"),
                            )
                        }
                    }

                    if (onSelectStorageQuotaMb != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.settings_quota_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(100, 250, 500).forEach { mb ->
                                    FilterChip(
                                        selected = preferences.storageQuotaMb == mb,
                                        onClick = { onSelectStorageQuotaMb(mb) },
                                        label = { Text(text = "$mb MB") },
                                        modifier = Modifier.testTag("settings_quota_$mb"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val packMb = if (bundledPackBytes > 0L) {
                                String.format(java.util.Locale.US, "%.2f MB", bundledPackBytes / (1024.0 * 1024.0))
                            } else {
                                "13.28 MB"
                            }
                            val recKb = (recordingStats.totalBytes / 1024L).coerceAtLeast(0L)
                            Text(
                                text = "Gömülü doğrulanmış pilot: $packMb · Çevrimdışı sözlük: 13.77 MB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Özel gölgeleme ses kayıtları: ${recordingStats.fileCount} dosya ($recKb KB) — buluta yedeklenmez.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (onDeleteAllRecordings != null && recordingStats.fileCount > 0) {
                        OutlinedButton(
                            onClick = onDeleteAllRecordings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_delete_all_recordings_button"),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.settings_clear_recordings_cta))
                        }
                    }
                }
            }

            // A7: User-Controlled Local SAF Progress Export
            if (onBuildExportJson != null) {
                HorizontalDivider(color = SceneTheme.colors.subtleDivider)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_export_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.settings_export_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { exportLauncher.launch("sceneline-progress-export.json") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_export_progress_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.settings_export_cta))
                    }
                    exportStatusTr?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // A7: Content Rights, Privacy & Open-Source Attributions
            HorizontalDivider(color = SceneTheme.colors.subtleDivider)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_attributions_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                OutlinedButton(
                    onClick = { showAttributionsDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_attributions_button"),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Gavel,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.settings_attributions_cta))
                }
            }
        }
    }
}

@Composable
private fun AttributionsAndPrivacyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.settings_attributions_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("attributions_dialog_body"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Açık Lisanslı Sahne Medyaları",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "• Sprite Fright — Blender Studio (CC BY 4.0, Wikimedia Commons)\n" +
                        "• Tears of Steel — Blender Foundation (CC BY 3.0, Wikimedia Commons)\n" +
                        "• YouTube Referansları — Yalnızca resmî YouTube IFrame Player API üzerinden çevrimiçi oynatılır; indirme/ses ayırma yapılmaz.",
                    style = MaterialTheme.typography.bodySmall,
                )
                HorizontalDivider(color = SceneTheme.colors.subtleDivider)
                Text(
                    text = "Sözlük ve Açık Kaynak Kütüphaneler",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "• Çevrimdışı Sözlük (9.452 kayıt) — smitelagwar/english (hak sahibi birinci taraf izni)\n" +
                        "• FSRS-6 Tekrar Algoritması — Open Spaced Repetition (MIT)\n" +
                        "• AndroidX Jetpack Compose, Material 3, Media3/ExoPlayer, Room, DataStore, Navigation (Apache 2.0)\n" +
                        "• Kotlin Coroutines & Serialization (Apache 2.0)\n" +
                        "• Yazı Tipleri: Plus Jakarta Sans, Inter, JetBrains Mono (SIL OFL 1.1)",
                    style = MaterialTheme.typography.bodySmall,
                )
                HorizontalDivider(color = SceneTheme.colors.subtleDivider)
                Text(
                    text = "Gizlilik ve Veri Kontrolü",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "• Temel öğrenme ve sözlük tamamen çevrimdışı çalışır; zorunlu hesap, reklam ağı veya telemetri yoktur.\n" +
                        "• Mikrofon izni yalnızca Gölgeleme Stüdyosunda Kayıt dokunuşunda istenir. Kayıtlar cihazda uygulama-özel dizinde tutulur, bulut yedeklemesinden hariçtir ve tek dokunuşla silinebilir.\n" +
                        "• Çevrimiçi YouTube sekmesini açtığınızda YouTube/Google kendi gizlilik politikasına göre oynatıcı verisi işleyebilir.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("attributions_dialog_close"),
            ) {
                Text(text = "Kapat")
            }
        },
    )
}
