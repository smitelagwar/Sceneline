package com.example.feature.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.TimecodeTextStyle
import com.example.core.design.components.EmptyStatePanel
import com.example.core.model.SavedCue
import com.example.core.model.SelfReportStatus
import com.example.domain.timing.CueTimelineIndex
import com.example.feature.main.CatalogLoadState
import com.example.feature.main.MainAppUiState
import com.example.feature.player.WordLookupBottomSheet
import java.util.Locale

@Composable
fun LibraryScreen(
    uiState: MainAppUiState,
    dictionaryViewModel: DictionaryViewModel,
    onOpenClipAt: (clipId: String, startMs: Long) -> Unit,
    onRemoveSavedCue: (cueId: String) -> Unit,
    onRemoveSavedWord: (targetKey: String) -> Unit,
    onRecordWordReview: (targetKey: String, remembered: Boolean) -> Unit,
    onVerifyPackIntegrity: () -> Unit = {},
    onToggleWifiOnlyDownloads: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val motion = SceneTheme.motion
    val dictState by dictionaryViewModel.uiState.collectAsStateWithLifecycle()
    var selectedSection by rememberSaveable { mutableIntStateOf(0) }

    val catalog = (uiState.catalogState as? CatalogLoadState.Ready)?.catalog
    val bundledManifest = uiState.packOverview.bundledManifest
    val totalMediaBytes = remember(bundledManifest, uiState.clips) {
        bundledManifest?.totalBytes ?: uiState.clips.sumOf { it.mediaBytes }
    }
    val totalUsageBytes = totalMediaBytes + uiState.packOverview.installedExtraBytes
    val totalMb = remember(totalUsageBytes) {
        String.format(Locale.US, "%.1f MB", totalUsageBytes / (1024.0 * 1024.0))
    }
    val quotaMb = uiState.preferences.storageQuotaMb
    val quotaProgress = (totalUsageBytes.toFloat() / (quotaMb * 1024f * 1024f)).coerceIn(0f, 1f)
    val verifiedSources = remember(catalog) {
        catalog?.sourcesById?.values?.toList().orEmpty()
    }
    val savedWordKeys = remember(uiState.savedLexiconItems) {
        uiState.savedLexiconItems.map { it.targetKey }.toSet()
    }

    val detail = dictState.selectedDetail
    if (detail != null) {
        val isSaved = savedWordKeys.contains(detail.entry.id)
        WordLookupBottomSheet(
            result = detail.toWordLookupResult(),
            isSaved = isSaved,
            showInspectSingleWordOption = false,
            onToggleSave = { dictionaryViewModel.toggleSaveEntry(detail.entry, isSaved) },
            onInspectSingleWord = null,
            onReplaySceneCue = null,
            onDismiss = dictionaryViewModel::dismissEntryDetail,
        )
    }

    val sectionTabs = listOf(
        stringResource(R.string.library_tab_dictionary),
        "${stringResource(R.string.library_tab_words)} (${uiState.savedLexiconItems.size})",
        "${stringResource(R.string.library_tab_cues)} (${uiState.savedCues.size})",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("library_list"),
            contentPadding = PaddingValues(
                horizontal = SceneTheme.spacing.screenHorizontal,
                vertical = SceneTheme.spacing.lg,
            ),
            verticalArrangement = Arrangement.spacedBy(SceneTheme.spacing.md),
        ) {
            item(key = "library_header", contentType = "library_header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        sectionTabs.forEachIndexed { idx, label ->
                            SegmentedButton(
                                selected = selectedSection == idx,
                                onClick = { selectedSection = idx },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = sectionTabs.size,
                                ),
                                modifier = Modifier.testTag("library_tab_$idx"),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            when (selectedSection) {
                // TAB 0: 9,452-item Offline Room FTS5/FTS4 Dictionary
                0 -> {
                    item(key = "dictionary_controls", contentType = "dictionary_controls") {
                        val integrity = dictState.integrityInfo
                        val subtitleLabel = if (dictState.query.isBlank() && integrity != null) {
                            "${integrity.totalEntries} kayıt · ${integrity.totalExamples} örnek · ${integrity.ftsEngine}"
                        } else {
                            "${dictState.results.size} sonuç listeleniyor"
                        }
                        DictionarySearchControls(
                            query = dictState.query,
                            selectedTrack = dictState.selectedTrack,
                            totalCountLabel = subtitleLabel,
                            onQueryChange = dictionaryViewModel::updateQuery,
                            onTrackSelect = dictionaryViewModel::selectTrack,
                        )
                    }

                    if (!dictState.isSearching && dictState.results.isEmpty()) {
                        item(key = "dictionary_empty", contentType = "empty_state") {
                            EmptyStatePanel(
                                icon = Icons.Outlined.SearchOff,
                                title = stringResource(R.string.dictionary_empty_title),
                                body = stringResource(R.string.dictionary_empty_body),
                            )
                        }
                    } else {
                        items(
                            items = dictState.results,
                            key = { "dict_${it.id}" },
                            contentType = { "dictionary_entry_card" },
                        ) { entry ->
                            val isSaved = savedWordKeys.contains(entry.id)
                            Box(
                                modifier = if (motion.reducedMotion) {
                                    Modifier
                                } else {
                                    Modifier.animateItem(
                                        fadeInSpec = motion.hudEnterSpec(),
                                        placementSpec = motion.springCrispSettle(),
                                        fadeOutSpec = motion.hudExitSpec(),
                                    )
                                },
                            ) {
                                DictionaryEntryCard(
                                    entry = entry,
                                    isSaved = isSaved,
                                    onClick = { dictionaryViewModel.openEntryDetail(entry.id) },
                                    onToggleSave = { dictionaryViewModel.toggleSaveEntry(entry, isSaved) },
                                )
                            }
                        }
                    }
                }

                // TAB 1: Saved Vocabulary & Quick Self-Report Due Review
                1 -> {
                    val now = System.currentTimeMillis()
                    val dueItems = uiState.savedLexiconItems.filter { item ->
                        val st = uiState.reviewStatesByKey[item.targetKey]
                        st == null || st.nextDueAtEpochMs <= now || st.selfReportStatus != SelfReportStatus.KNOWN
                    }

                    if (dueItems.isNotEmpty()) {
                        item(key = "quick_review_section", contentType = "quick_review_card") {
                            QuickSelfReportReviewCard(
                                dueItems = dueItems,
                                onAnswer = onRecordWordReview,
                            )
                        }
                    }

                    if (uiState.savedLexiconItems.isEmpty()) {
                        item(key = "saved_words_empty", contentType = "empty_state") {
                            EmptyStatePanel(
                                icon = Icons.AutoMirrored.Outlined.MenuBook,
                                title = stringResource(R.string.library_words_empty_title),
                                body = stringResource(R.string.library_words_empty_body),
                            )
                        }
                    } else {
                        items(
                            items = uiState.savedLexiconItems,
                            key = { "saved_word_${it.targetKey}" },
                            contentType = { "saved_word_card" },
                        ) { item ->
                            Box(
                                modifier = if (motion.reducedMotion) {
                                    Modifier
                                } else {
                                    Modifier.animateItem(
                                        fadeInSpec = motion.hudEnterSpec(),
                                        placementSpec = motion.springCrispSettle(),
                                        fadeOutSpec = motion.hudExitSpec(),
                                    )
                                },
                            ) {
                                SavedLexiconItemCard(
                                    item = item,
                                    reviewState = uiState.reviewStatesByKey[item.targetKey],
                                    onOpenDetail = item.lexiconId?.let { id ->
                                        { dictionaryViewModel.openEntryDetail(id) }
                                    },
                                    onOpenScene = if (item.sourceClipId != null && item.sourceCueStartMs != null) {
                                        { onOpenClipAt(item.sourceClipId, item.sourceCueStartMs) }
                                    } else {
                                        null
                                    },
                                    onDelete = { onRemoveSavedWord(item.targetKey) },
                                )
                            }
                        }
                    }
                }

                // TAB 2: Saved Cues + Verified Offline Packs, Multi-Source Rights & SHA-256 Audit
                else -> {
                    if (uiState.savedCues.isEmpty()) {
                        item(key = "saved_cues_empty", contentType = "empty_state") {
                            EmptyStatePanel(
                                icon = Icons.Outlined.BookmarkBorder,
                                title = stringResource(R.string.library_saved_empty_title),
                                body = stringResource(R.string.library_saved_empty_body),
                            )
                        }
                    } else {
                        items(
                            items = uiState.savedCues,
                            key = { it.cueId },
                            contentType = { "saved_cue_card" },
                        ) { savedCue ->
                            Box(
                                modifier = if (motion.reducedMotion) {
                                    Modifier
                                } else {
                                    Modifier.animateItem(
                                        fadeInSpec = motion.hudEnterSpec(),
                                        placementSpec = motion.springCrispSettle(),
                                        fadeOutSpec = motion.hudExitSpec(),
                                    )
                                },
                            ) {
                                SavedCueCard(
                                    cue = savedCue,
                                    onOpen = { onOpenClipAt(savedCue.clipId, savedCue.startMs) },
                                    onDelete = { onRemoveSavedCue(savedCue.cueId) },
                                )
                            }
                        }
                    }

                    item(key = "offline_pack_section", contentType = "offline_pack_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.library_offline_packs_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("offline_pack_card"),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.OfflinePin,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Text(
                                            text = bundledManifest?.let { "${it.title} · v${it.packVersion}" }
                                                ?: "Açık Lisanslı Pilot Paketi (${uiState.clips.size} Sahne)",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }

                                    val integrity = dictState.integrityInfo
                                    Text(
                                        text = "${uiState.clips.size} sahne ($totalMb)" +
                                            if (integrity != null) {
                                                " · ${integrity.totalEntries} sözlük kaydı · ${integrity.totalExamples} örnek"
                                            } else {
                                                ""
                                            },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )

                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = stringResource(R.string.pack_storage_quota_label, totalMb, quotaMb),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        LinearProgressIndicator(
                                            progress = { quotaProgress },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.pack_wifi_only_label),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = stringResource(R.string.pack_wifi_only_desc),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Switch(
                                            checked = uiState.preferences.wifiOnlyDownloads,
                                            onCheckedChange = onToggleWifiOnlyDownloads,
                                            modifier = Modifier.testTag("pack_wifi_only_switch"),
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        OutlinedButton(
                                            onClick = onVerifyPackIntegrity,
                                            enabled = !uiState.packOverview.isAuditing,
                                            modifier = Modifier.testTag("verify_pack_integrity_button"),
                                        ) {
                                            if (uiState.packOverview.isAuditing) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier
                                                        .padding(end = 8.dp)
                                                        .size(16.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                                Text(stringResource(R.string.pack_verifying_label))
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Outlined.Shield,
                                                    contentDescription = null,
                                                    modifier = Modifier
                                                        .padding(end = 6.dp)
                                                        .size(18.dp),
                                                )
                                                Text(stringResource(R.string.pack_verify_integrity_cta))
                                            }
                                        }
                                    }

                                    val audit = uiState.packOverview.lastAudit
                                    if (audit != null) {
                                        Text(
                                            text = if (audit.isHealthy) {
                                                stringResource(
                                                    R.string.pack_audit_healthy,
                                                    audit.verifiedFiles,
                                                    audit.totalFiles,
                                                )
                                            } else {
                                                stringResource(
                                                    R.string.pack_audit_failed,
                                                    audit.mismatchedPaths.size,
                                                )
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (audit.isHealthy) {
                                                SceneTheme.colors.success
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                            modifier = Modifier.testTag("pack_audit_result_text"),
                                        )
                                    }

                                    if (verifiedSources.isNotEmpty()) {
                                        HorizontalDivider(color = SceneTheme.colors.subtleDivider)
                                        Text(
                                            text = stringResource(R.string.pack_sources_title),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        verifiedSources.forEach { source ->
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.VerifiedUser,
                                                        contentDescription = null,
                                                        tint = SceneTheme.colors.success,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Text(
                                                        text = "${source.license} · ${source.sourceTitle}",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                }
                                                Text(
                                                    text = source.attribution,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedCueCard(
    cue: SavedCue,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onOpen)
            .testTag("saved_cue_${cue.cueId}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = cue.clipTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = CueTimelineIndex.formatTimecode(cue.startMs),
                        style = TimecodeTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = cue.textEn,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = cue.textTr,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_saved_cue_${cue.cueId}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.player_unsave_cue_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
