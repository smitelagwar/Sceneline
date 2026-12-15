package com.example.feature.discover

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.model.PreClipDeck
import com.example.core.model.PreClipDeckItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreClipDeckSheet(
    deck: PreClipDeck,
    onSaveItem: (PreClipDeckItem) -> Unit,
    onStartScene: (clipId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("pre_clip_deck_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.pre_clip_deck_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = deck.clipTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            // Honest personal coverage strip (token vs lemma, proper nouns & OOV kept distinct)
            val cov = deck.coverage
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pre_clip_coverage_summary"),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val pctText = cov.lemmaCoveragePercent?.let { "%$it" } ?: "Ölçülmedi"
                    Text(
                        text = "Kişisel kök kapsaması: $pctText (${cov.studiedLemmaCount}/${cov.uniqueContentLemmas} benzersiz kök · ${cov.totalWordTokens} sözcük)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Yeni kök: ${cov.newLemmaCount} · Özel ad: ${cov.properNounCount} · Sözlük dışı: ${cov.outOfLexiconCount} · Tahmini seviye: ${cov.cefrEstimate} (resmî sınav sonucu değildir)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (deck.items.isEmpty()) {
                Text(
                    text = stringResource(R.string.pre_clip_deck_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(deck.items, key = { it.targetKey }, contentType = { "pre_clip_deck_item" }) { item ->
                        PreClipItemCard(
                            item = item,
                            onSave = { onSaveItem(item) },
                        )
                    }
                }
            }

            HorizontalDivider(color = SceneTheme.colors.subtleDivider)

            Button(
                onClick = {
                    onDismiss()
                    onStartScene(deck.clipId)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pre_clip_start_scene_button"),
                shape = MaterialTheme.shapes.medium,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.pre_clip_start_scene),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun PreClipItemCard(
    item: PreClipDeckItem,
    onSave: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pre_clip_item_${item.targetKey}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = item.termEn,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                    if (item.isPhrase) {
                        Text(
                            text = "Kalıp",
                            style = MaterialTheme.typography.labelSmall,
                            color = SceneTheme.colors.activeCueAccent,
                        )
                    }
                }
                Text(
                    text = item.meaningTr,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "“${item.cueTextEn}”",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onSave,
                enabled = !item.alreadyStudied,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("pre_clip_save_${item.targetKey}"),
            ) {
                Icon(
                    imageVector = if (item.alreadyStudied) Icons.Rounded.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                    contentDescription = if (item.alreadyStudied) {
                        stringResource(R.string.pre_clip_saved_cd)
                    } else {
                        stringResource(R.string.pre_clip_save_cd)
                    },
                    tint = if (item.alreadyStudied) {
                        SceneTheme.colors.success
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
        }
    }
}
