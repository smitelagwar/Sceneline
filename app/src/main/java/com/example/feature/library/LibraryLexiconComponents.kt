package com.example.feature.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.model.LexiconEntry
import com.example.core.model.LexiconEntryDetail
import com.example.core.model.LexiconReviewState
import com.example.core.model.SavedLexiconItem
import com.example.core.model.SelfReportStatus
import com.example.core.model.WordLookupResult

val LEXICON_TRACK_FILTERS = listOf("ALL", "A1", "A2", "B1", "B2", "C1", "C2", "PV", "GK", "ED")

@Composable
fun DictionarySearchControls(
    query: String,
    selectedTrack: String,
    totalCountLabel: String?,
    onQueryChange: (String) -> Unit,
    onTrackSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dictionary_search_input"),
            singleLine = true,
            placeholder = {
                Text(text = stringResource(R.string.dictionary_search_placeholder))
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.testTag("dictionary_search_clear"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.discover_clear_filter),
                        )
                    }
                }
            },
            shape = MaterialTheme.shapes.medium,
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 8.dp),
        ) {
            items(LEXICON_TRACK_FILTERS, key = { it }, contentType = { "track_filter_chip" }) { track ->
                FilterChip(
                    selected = selectedTrack == track,
                    onClick = { onTrackSelect(track) },
                    label = {
                        Text(
                            text = if (track == "ALL") stringResource(R.string.discover_filter_all) else track,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    modifier = Modifier.testTag("dictionary_track_$track"),
                )
            }
        }

        if (totalCountLabel != null) {
            Text(
                text = totalCountLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun DictionaryEntryCard(
    entry: LexiconEntry,
    isSaved: Boolean,
    onClick: () -> Unit,
    onToggleSave: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("dictionary_entry_${entry.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = entry.word,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = entry.track,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    entry.pos?.let { pos ->
                        Text(
                            text = pos,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = entry.tr,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onToggleSave,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("dictionary_save_${entry.id}"),
            ) {
                Icon(
                    imageVector = if (isSaved) Icons.Rounded.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                    contentDescription = stringResource(
                        if (isSaved) R.string.lexicon_saved_label else R.string.lexicon_save_cta,
                    ),
                    tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun QuickSelfReportReviewCard(
    dueItems: List<SavedLexiconItem>,
    onAnswer: (targetKey: String, remembered: Boolean) -> Unit,
) {
    val current = dueItems.firstOrNull() ?: return
    var revealed by remember(current.targetKey) { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quick_review_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Style,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.review_quick_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = "${dueItems.size} kart",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = current.lemma,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            current.sourceSentenceEn?.let { ctxEn ->
                Text(
                    text = ctxEn,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = revealed) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = SceneTheme.colors.subtleDivider)
                    Text(
                        text = current.tr,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    current.sourceSentenceTr?.let { ctxTr ->
                        Text(
                            text = ctxTr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!revealed) {
                Button(
                    onClick = { revealed = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_review_reveal"),
                ) {
                    Text(text = stringResource(R.string.review_reveal_cta))
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            revealed = false
                            onAnswer(current.targetKey, false)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_review_repeat"),
                    ) {
                        Text(text = stringResource(R.string.review_needs_repeat))
                    }
                    Button(
                        onClick = {
                            revealed = false
                            onAnswer(current.targetKey, true)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_review_remembered"),
                    ) {
                        Text(text = stringResource(R.string.review_remembered))
                    }
                }
            }

            Text(
                text = stringResource(R.string.review_self_report_note),
                style = MaterialTheme.typography.labelSmall,
                color = SceneTheme.colors.unmeasured,
            )
        }
    }
}

@Composable
fun SavedLexiconItemCard(
    item: SavedLexiconItem,
    reviewState: LexiconReviewState?,
    onOpenDetail: (() -> Unit)?,
    onOpenScene: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = onOpenDetail != null, onClick = { onOpenDetail?.invoke() })
            .testTag("saved_word_${item.targetKey}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 10.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.lemma,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        item.track?.let { trk ->
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = trk,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        val status = reviewState?.selfReportStatus ?: SelfReportStatus.NEW
                        Text(
                            text = status.labelTr,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (status == SelfReportStatus.KNOWN) {
                                SceneTheme.colors.success
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Text(
                        text = item.tr,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    item.sourceSentenceEn?.let { sent ->
                        Text(
                            text = sent,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_saved_word_${item.targetKey}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.player_unsave_cue_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (onOpenScene != null && item.sourceClipTitle != null) {
                OutlinedButton(
                    onClick = onOpenScene,
                    modifier = Modifier.height(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlayCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = "Sahnede Aç · ${item.sourceClipTitle}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

fun LexiconEntryDetail.toWordLookupResult(): WordLookupResult = WordLookupResult(
    targetKey = entry.id,
    lexiconId = entry.id,
    surface = entry.word,
    lemma = entry.word,
    tr = entry.tr,
    pos = entry.pos,
    track = entry.track,
    isInflected = false,
    inflectionLabel = null,
    isPhrase = entry.track in setOf("PV", "GK", "ED") || entry.wordClean.contains(' '),
    phraseCategoryLabel = when (entry.track) {
        "PV" -> "deyimsel fiil"
        "GK" -> "gündelik kalıp"
        "ED" -> "doğal eşdizim"
        else -> null
    },
    phraseNote = entry.tip,
    alternatives = emptyList(),
    components = emptyList(),
    examples = examples,
    selectedEnglishWordIndices = emptySet(),
    alignedTurkishWordIndices = emptySet(),
    found = true,
)
