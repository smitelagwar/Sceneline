package com.example.feature.progress

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.TimecodeTextStyle
import com.example.core.design.components.EmptyStatePanel
import com.example.domain.timing.CueTimelineIndex
import com.example.feature.main.MainAppUiState
import com.example.core.design.components.CompactSceneRow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.example.core.model.DailyStudyPoint
import com.example.core.model.FsrsDistributionSummary
import com.example.core.model.LearningSkill
import com.example.core.model.SkillEvidenceSummary

private val MEASURED_SKILLS_ORDER = listOf(
    LearningSkill.CONTEXT,
    LearningSkill.READ_RECOGNITION,
    LearningSkill.DICTATION,
    LearningSkill.LISTEN_RECOGNITION,
    LearningSkill.PRODUCTION,
)

@Composable
fun ProgressScreen(
    uiState: MainAppUiState,
    onOpenClip: (clipId: String, startMs: Long?) -> Unit,
    onOpenFsrsReview: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val clipsById = remember(uiState.clips) { uiState.clips.associateBy { it.clipId } }
    val measuredSkillsOrder = MEASURED_SKILLS_ORDER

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
                .testTag("progress_list"),
            contentPadding = PaddingValues(
                horizontal = SceneTheme.spacing.screenHorizontal,
                vertical = SceneTheme.spacing.lg,
            ),
            verticalArrangement = Arrangement.spacedBy(SceneTheme.spacing.lg),
        ) {
            item(key = "progress_header", contentType = "progress_header") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.progress_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.progress_honest_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Card 1: Real Measured Learning Evidence (A4 — strictly separated from watch count & self-report)
            item(key = "measured_skills_card", contentType = "measured_skills_card") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("progress_measured_skills_card"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.progress_measured_section_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${uiState.totalMeasuredAttempts} ölçüm · ${uiState.fsrsStates.size} FSRS",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        measuredSkillsOrder.forEachIndexed { idx, skill ->
                            if (idx > 0) {
                                HorizontalDivider(color = SceneTheme.colors.subtleDivider)
                            }
                            val summary: SkillEvidenceSummary? = uiState.skillSummaries[skill]
                            val isMeasured = summary?.isMeasured == true
                            val detailText = if (summary != null && summary.isMeasured) {
                                val pct = summary.accuracyPercent ?: 0
                                "%$pct doğruluk · ${summary.correctCount}/${summary.attemptCount} deneme · ${summary.noHintCorrectCount} ipuçsuz"
                            } else {
                                stringResource(R.string.progress_skill_unmeasured_honest)
                            }
                            SkillStatusRow(
                                title = skill.labelTr,
                                statusText = detailText,
                                measured = isMeasured,
                            )
                        }

                        if (uiState.fsrsDistribution.totalCards > 0) {
                            HorizontalDivider(color = SceneTheme.colors.subtleDivider)
                            FsrsDistributionStrip(dist = uiState.fsrsDistribution)
                        }

                        if (onOpenFsrsReview != null) {
                            OutlinedButton(
                                onClick = onOpenFsrsReview,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("progress_open_fsrs_button"),
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                val due = uiState.dueFsrsCount()
                                Text(
                                    text = if (due > 0) {
                                        stringResource(R.string.progress_fsrs_cta_due, due)
                                    } else {
                                        stringResource(R.string.progress_fsrs_cta_default)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Card 1B: 7-day measured activity bar chart (A7 — zero fabricated bars)
            item(key = "weekly_measured_chart", contentType = "weekly_chart_card") {
                WeeklyActivityCard(points = uiState.weeklyMeasuredActivity)
            }

            // Card 1C: Personal catalog lexicon coverage summary (A7 — token vs lemma vs proper nouns)
            if (uiState.coverageByClipId.isNotEmpty()) {
                item(key = "personal_coverage_card", contentType = "coverage_card") {
                    val reports = uiState.coverageByClipId.values
                    val totalLemmas = reports.sumOf { it.uniqueContentLemmas }
                    val studiedLemmas = reports.sumOf { it.studiedLemmaCount }
                    val totalTokens = reports.sumOf { it.totalWordTokens }
                    val properNouns = reports.sumOf { it.properNounCount }
                    val oov = reports.sumOf { it.outOfLexiconCount }
                    val avgPct = if (totalLemmas > 0) (studiedLemmas * 100) / totalLemmas else null

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("progress_personal_coverage_card"),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.progress_coverage_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = avgPct?.let { "%$it" } ?: "Ölçülmedi",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                text = "$studiedLemmas / $totalLemmas benzersiz içerik kökü çalışıldı · ${reports.size} sahne ($totalTokens sözcük)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Özel ad: $properNouns · Sözlük dışı: $oov · CEFR tahminleri resmî sınav sonucu değildir.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Card 2: Exposure & Self-Report (explicitly NOT counted as measured skill mastery)
            item(key = "skill_evidence_card", contentType = "exposure_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.progress_exposure_section_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        SkillStatusRow(
                            title = stringResource(R.string.progress_skill_listening),
                            statusText = if (uiState.watchedClipCount == 0) {
                                "Henüz izleme kaydı yok"
                            } else {
                                "${uiState.watchedClipCount} sahne · ${uiState.totalReplays} replik tekrarı · ${uiState.completedClipCount} tamamlandı"
                            },
                            measured = uiState.watchedClipCount > 0,
                        )
                        HorizontalDivider(color = SceneTheme.colors.subtleDivider)
                        SkillStatusRow(
                            title = stringResource(R.string.progress_skill_vocabulary),
                            statusText = if (uiState.savedWordCount == 0) {
                                "Henüz kaydedilen kelime yok"
                            } else {
                                "${uiState.savedWordCount} kayıtlı · ${uiState.selfReportedKnownWordCount} hatırlandı (öz beyan)"
                            },
                            measured = uiState.savedWordCount > 0,
                        )
                        HorizontalDivider(color = SceneTheme.colors.subtleDivider)
                        SkillStatusRow(
                            title = stringResource(R.string.progress_skill_shadowing_self),
                            statusText = if (uiState.shadowingSelfEvalCount == 0) {
                                stringResource(R.string.progress_shadowing_empty)
                            } else {
                                stringResource(R.string.progress_shadowing_count, uiState.shadowingSelfEvalCount)
                            },
                            measured = uiState.shadowingSelfEvalCount > 0,
                        )
                    }
                }
            }

            item(key = "history_heading", contentType = "section_heading") {
                Text(
                    text = stringResource(R.string.progress_recent_history),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            if (uiState.progressHistory.isEmpty()) {
                item(key = "history_empty", contentType = "empty_state") {
                    EmptyStatePanel(
                        icon = Icons.Outlined.History,
                        title = "Henüz izleme kaydı yok",
                        body = stringResource(R.string.progress_no_history),
                    )
                }
            } else {
                items(
                    items = uiState.progressHistory,
                    key = { it.clipId },
                    contentType = { "history_scene_row" },
                ) { record ->
                    val clip = clipsById[record.clipId]
                    if (clip != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            CompactSceneRow(
                                clip = clip,
                                progress = record,
                                onClick = { onOpenClip(clip.clipId, record.lastPositionMs) },
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Son konum: ${CueTimelineIndex.formatTimecode(record.lastPositionMs)}",
                                    style = TimecodeTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "${record.replayCount} tekrar · ${record.watchCount} oturum",
                                    style = MaterialTheme.typography.labelMedium,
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

@Composable
private fun SkillStatusRow(
    title: String,
    statusText: String,
    measured: Boolean,
) {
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
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (measured) {
                    MaterialTheme.colorScheme.primary
                } else {
                    SceneTheme.colors.unmeasured
                },
            )
        }
        Surface(
            shape = MaterialTheme.shapes.extraSmall,
            color = if (measured) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ) {
            Text(
                text = if (measured) "Aktif" else "Ölçülmedi",
                style = MaterialTheme.typography.labelMedium,
                color = if (measured) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    SceneTheme.colors.unmeasured
                },
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun FsrsDistributionStrip(dist: FsrsDistributionSummary) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("progress_fsrs_distribution"),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        DistMetric(label = "Vadesi gelen", value = dist.dueNowCount, highlight = dist.dueNowCount > 0)
        DistMetric(label = "Öğrenme", value = dist.learningCount, highlight = false)
        DistMetric(label = "Tekrar", value = dist.reviewCount, highlight = false)
        DistMetric(label = "Olgun (21g+)", value = dist.matureCount, highlight = dist.matureCount > 0)
    }
}

@Composable
private fun DistMetric(label: String, value: Int, highlight: Boolean) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WeeklyActivityCard(points: List<DailyStudyPoint>) {
    val totalLast7 = points.sumOf { it.measuredAttempts }
    val maxVal = points.maxOfOrNull { it.measuredAttempts }?.coerceAtLeast(1) ?: 1
    val primaryColor = MaterialTheme.colorScheme.primary
    val correctColor = SceneTheme.colors.success
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("progress_weekly_chart_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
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
                Text(
                    text = stringResource(R.string.progress_weekly_chart_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "$totalLast7 ölçüm",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (totalLast7 == 0) {
                Text(
                    text = stringResource(R.string.progress_weekly_chart_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .testTag("progress_weekly_canvas"),
                ) {
                    val count = points.size.coerceAtLeast(1)
                    val slotWidth = size.width / count
                    val barWidth = (slotWidth * 0.42f).coerceIn(10f, 36f)
                    val maxBarHeight = (size.height - 8f).coerceAtLeast(8f)

                    points.forEachIndexed { idx, pt ->
                        val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                        // Background track
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(left, 4f),
                            size = Size(barWidth, maxBarHeight),
                            cornerRadius = CornerRadius(6f, 6f),
                        )
                        if (pt.measuredAttempts > 0) {
                            val totalH = (pt.measuredAttempts.toFloat() / maxVal.toFloat()) * maxBarHeight
                            drawRoundRect(
                                color = primaryColor.copy(alpha = 0.45f),
                                topLeft = Offset(left, 4f + maxBarHeight - totalH),
                                size = Size(barWidth, totalH),
                                cornerRadius = CornerRadius(6f, 6f),
                            )
                            val correctH = (pt.correctAttempts.toFloat() / maxVal.toFloat()) * maxBarHeight
                            if (correctH > 0f) {
                                drawRoundRect(
                                    color = correctColor,
                                    topLeft = Offset(left, 4f + maxBarHeight - correctH),
                                    size = Size(barWidth, correctH),
                                    cornerRadius = CornerRadius(6f, 6f),
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                ) {
                    points.forEach { pt ->
                        Text(
                            text = pt.dayLabelTr,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
