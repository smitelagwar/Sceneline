package com.example.feature.player

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import com.example.core.design.SceneTheme
import com.example.core.model.AnalyzedSentence
import com.example.domain.lexicon.PhraseChunkAnalyzer
import com.example.domain.lexicon.TurkishAlignmentEngine
import com.example.feature.patterns.ContextChainMatcher

/**
 * Renders an English subtitle line with tap-to-lookup support on every word and
 * subtle phrase underlines for detected multi-word expressions (phrasal verbs, idioms, collocations).
 * Preserves natural editorial typography and kerning with zero layout thrash.
 */
@Composable
fun InteractiveEnglishSubtitleText(
    textEn: String,
    analyzed: AnalyzedSentence?,
    selectedWordIndices: Set<Int>,
    style: TextStyle,
    color: Color,
    onWordTap: ((wordIndex: Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
    activeWordOrdinal: Int? = null,
    highlightedPhrase: String? = null,
) {
    val sentence = remember(textEn, analyzed) {
        analyzed ?: AnalyzedSentence(
            sentence = textEn,
            tokens = PhraseChunkAnalyzer.tokenize(textEn),
            chunks = emptyList(),
        )
    }

    val chunkWordIndices = remember(sentence) {
        sentence.chunks.flatMap { it.wordIndices }.toSet()
    }
    val phraseWordIndices = remember(sentence, highlightedPhrase) {
        if (highlightedPhrase.isNullOrBlank()) {
            emptySet()
        } else {
            ContextChainMatcher.findHighlightedWordIndices(sentence.tokens, highlightedPhrase)
        }
    }

    val accentColor = SceneTheme.colors.activeCueAccent
    val selectedBg = accentColor.copy(alpha = 0.24f)
    val spokenWordBg = accentColor.copy(alpha = 0.16f)
    val phraseBg = accentColor.copy(alpha = 0.22f)

    val annotated = remember(sentence, selectedWordIndices, activeWordOrdinal, phraseWordIndices, color, accentColor) {
        buildAnnotatedString {
            for (token in sentence.tokens) {
                val isSelected = token.isWord && token.wordIndex in selectedWordIndices
                val isActivelySpoken = token.isWord && activeWordOrdinal != null && token.wordIndex == activeWordOrdinal
                val isPhraseHit = token.isWord && token.wordIndex in phraseWordIndices
                val isInChunk = token.isWord && token.wordIndex in chunkWordIndices

                when {
                    isSelected -> {
                        withStyle(
                            SpanStyle(
                                color = color,
                                background = selectedBg,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = if (isInChunk) TextDecoration.Underline else TextDecoration.None,
                            ),
                        ) {
                            append(token.text)
                        }
                    }

                    isPhraseHit -> {
                        withStyle(
                            SpanStyle(
                                color = accentColor,
                                background = phraseBg,
                                fontWeight = FontWeight.Bold,
                            ),
                        ) {
                            append(token.text)
                        }
                    }

                    isActivelySpoken -> {
                        withStyle(
                            SpanStyle(
                                color = accentColor,
                                background = spokenWordBg,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = if (isInChunk) TextDecoration.Underline else TextDecoration.None,
                            ),
                        ) {
                            append(token.text)
                        }
                    }

                    isInChunk -> {
                        withStyle(
                            SpanStyle(
                                color = color,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ) {
                            append(token.text)
                        }
                    }

                    else -> {
                        withStyle(SpanStyle(color = color)) {
                            append(token.text)
                        }
                    }
                }
            }
        }
    }

    if (onWordTap == null) {
        Text(
            text = annotated,
            style = style,
            color = color,
            modifier = modifier,
        )
        return
    }

    var layoutResult by remember(textEn) { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = annotated,
        style = style,
        color = color,
        onTextLayout = { layoutResult = it },
        modifier = modifier.pointerInput(sentence, onWordTap) {
            detectTapGestures { offset ->
                val layout = layoutResult ?: return@detectTapGestures
                val charIndex = layout.getOffsetForPosition(offset)
                val hitToken = sentence.tokens.firstOrNull { token ->
                    token.isWord && charIndex in token.startChar until token.endChar
                } ?: sentence.tokens.minByOrNull { token ->
                    if (!token.isWord) Int.MAX_VALUE
                    else when {
                        charIndex < token.startChar -> token.startChar - charIndex
                        charIndex >= token.endChar -> charIndex - token.endChar + 1
                        else -> 0
                    }
                }?.takeIf { token ->
                    token.isWord && kotlin.math.abs(charIndex - token.startChar) <= 2
                }
                if (hitToken != null && hitToken.wordIndex >= 0) {
                    onWordTap(hitToken.wordIndex)
                }
            }
        },
    )
}

/**
 * Renders the Turkish subtitle line, highlighting aligned Turkish words when the user
 * selects an English word or expression above (high-confidence alignment only).
 */
@Composable
fun AlignedTurkishSubtitleText(
    textTr: String,
    alignedWordIndices: Set<Int>,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    if (alignedWordIndices.isEmpty()) {
        Text(
            text = textTr,
            style = style,
            color = color,
            modifier = modifier,
        )
        return
    }

    val tokens = remember(textTr) { TurkishAlignmentEngine.tokenizeTurkishSentence(textTr) }
    val highlightColor = SceneTheme.colors.activeCueAccent
    val highlightBg = highlightColor.copy(alpha = 0.20f)

    val annotated = remember(tokens, alignedWordIndices, color, highlightColor) {
        buildAnnotatedString {
            for (tok in tokens) {
                if (tok.isWord && tok.wordIndex in alignedWordIndices) {
                    withStyle(
                        SpanStyle(
                            color = highlightColor,
                            background = highlightBg,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    ) {
                        append(tok.text)
                    }
                } else {
                    withStyle(SpanStyle(color = color)) {
                        append(tok.text)
                    }
                }
            }
        }
    }

    Text(
        text = annotated,
        style = style,
        color = color,
        modifier = modifier,
    )
}
