package com.example.feature.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.model.LexiconExample
import com.example.core.model.WordLookupResult

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WordLookupBottomSheet(
    result: WordLookupResult,
    isSaved: Boolean,
    showInspectSingleWordOption: Boolean,
    onToggleSave: () -> Unit,
    onInspectSingleWord: (() -> Unit)?,
    onReplaySceneCue: (() -> Unit)?,
    onDismiss: () -> Unit,
    hearInOtherScenesCount: Int = 0,
    onHearInOtherScenes: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cutoutPadding = WindowInsets.displayCutout
        .only(WindowInsetsSides.Horizontal)
        .asPaddingValues()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 560.dp,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("word_lookup_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(cutoutPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header row: lemma + surface/inflection + dismiss
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = result.lemma,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("word_lookup_lemma"),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        result.track?.let { track ->
                            MetadataPill(
                                text = track,
                                highlighted = true,
                            )
                        }
                        result.phraseCategoryLabel?.let { cat ->
                            MetadataPill(
                                text = cat,
                                highlighted = false,
                            )
                        } ?: result.pos?.let { pos ->
                            MetadataPill(
                                text = pos,
                                highlighted = false,
                            )
                        }
                        if (result.isInflected && !result.surface.equals(result.lemma, ignoreCase = true)) {
                            val infLabel = result.inflectionLabel?.let { " · $it" }.orEmpty()
                            MetadataPill(
                                text = "${result.surface}$infLabel",
                                highlighted = false,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("word_lookup_close"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.player_close),
                    )
                }
            }

            // Primary contextual Turkish gloss
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = result.tr,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("word_lookup_tr"),
                    )
                    if (showInspectSingleWordOption && onInspectSingleWord != null) {
                        OutlinedButton(
                            onClick = onInspectSingleWord,
                            modifier = Modifier.testTag("word_lookup_inspect_single"),
                        ) {
                            Text(text = stringResource(R.string.lexicon_inspect_single_word))
                        }
                    }
                }
            }

            // Context Chain ("Aynı Kelimeyi Farklı Sahnelerde Duy") quick launch — only shown when real matches exist
            if (hearInOtherScenesCount >= 1 && onHearInOtherScenes != null) {
                FilledTonalButton(
                    onClick = onHearInOtherScenes,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("word_lookup_hear_in_other_scenes"),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_nav_patterns_filled),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(
                            R.string.lexicon_hear_in_other_scenes,
                            hearInOtherScenesCount,
                        ),
                    )
                }
            }

            // Multi-word component breakdown
            if (result.components.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.lexicon_components_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            result.components.forEachIndexed { idx, comp ->
                                if (idx > 0) {
                                    HorizontalDivider(color = SceneTheme.colors.subtleDivider)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Text(
                                        text = if (comp.isInflected && !comp.surface.equals(comp.lemma, true)) {
                                            "${comp.surface} → ${comp.lemma}"
                                        } else {
                                            comp.lemma
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(0.38f),
                                    )
                                    Text(
                                        text = comp.tr,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(0.62f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Alternative senses (for homographs like "record" noun vs verb)
            if (result.alternatives.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.lexicon_alternatives_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    result.alternatives.forEach { alt ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            val tag = listOfNotNull(alt.pos, alt.track).joinToString(" · ")
                            if (tag.isNotEmpty()) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                text = alt.tr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Learning tip / usage note
            if (!result.phraseNote.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lightbulb,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = result.phraseNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Examples from the 32,768-example offline Room database
            val displayExamples = result.examples.take(4)
            if (displayExamples.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.lexicon_examples_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    displayExamples.forEach { example ->
                        LexiconExampleCard(example = example)
                    }
                }
            }

            // Action Buttons (>= 48dp height)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (result.found) {
                    Button(
                        onClick = onToggleSave,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("word_lookup_save_button"),
                    ) {
                        Icon(
                            imageVector = if (isSaved) Icons.Rounded.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = stringResource(
                                if (isSaved) R.string.lexicon_saved_label else R.string.lexicon_save_cta,
                            ),
                        )
                    }
                }
                if (onReplaySceneCue != null) {
                    FilledTonalButton(
                        onClick = onReplaySceneCue,
                        modifier = Modifier.testTag("word_lookup_replay_cue"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(text = stringResource(R.string.lexicon_replay_scene))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun LexiconExampleCard(
    example: LexiconExample,
    modifier: Modifier = Modifier,
) {
    val isWarning = example.kind == "warn"
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(
            width = 1.dp,
            color = if (isWarning) {
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f)
            } else {
                SceneTheme.colors.subtleDivider
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!example.label.isNullOrBlank() || isWarning) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isWarning) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Text(
                        text = example.label ?: if (isWarning) "Dikkat Notu" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isWarning) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
            }
            Text(
                text = example.en,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = example.tr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!example.bad.isNullOrBlank() && !example.good.isNullOrBlank()) {
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "✗ ${example.bad}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = "✓ ${example.good}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SceneTheme.colors.success,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (!example.note.isNullOrBlank()) {
                Text(
                    text = example.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun MetadataPill(
    text: String,
    highlighted: Boolean,
) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
