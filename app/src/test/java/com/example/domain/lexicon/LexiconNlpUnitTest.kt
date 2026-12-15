package com.example.domain.lexicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LexiconNlpUnitTest {

    @Test
    fun `Turkish casing and ASCII folding preserve dotted and dotless I`() {
        assertEquals("istanbul", TextNormalizer.normalizeTurkish("İSTANBUL"))
        assertEquals("ışık", TextNormalizer.normalizeTurkish("IŞIK"))
        assertEquals("ozgur", TextNormalizer.foldTurkishAscii("Özgür"))
        assertEquals("isik", TextNormalizer.foldTurkishAscii("IŞIK"))
        assertEquals("cicek", TextNormalizer.foldTurkishAscii("ÇİÇEK"))
    }

    @Test
    fun `FTS query builder neutralizes operators and SQL injection payloads`() {
        assertEquals("project*", TextNormalizer.buildSafeFtsPrefixQuery("project"))
        assertEquals("ozgur*", TextNormalizer.buildSafeFtsPrefixQuery("Özgür"))
        assertEquals("drop* table* lexicon*", TextNormalizer.buildSafeFtsPrefixQuery("'; DROP TABLE lexicon --"))
        assertNull(TextNormalizer.buildSafeFtsPrefixQuery("   *** \"\"\" OR AND NEAR  "))
        assertEquals("hata* yapmak*", TextNormalizer.buildSafeFtsPrefixQuery("hata %_ yapmak"))
    }

    @Test
    fun `English morphology resolves irregular verbs, nouns, contractions, and possessives`() {
        assertTrue("hold" in EnglishMorphology.getVerbBaseCandidates("held"))
        assertTrue("think" in EnglishMorphology.getVerbBaseCandidates("thought"))
        assertTrue("go" in EnglishMorphology.getVerbBaseCandidates("went"))
        assertTrue("stop" in EnglishMorphology.getVerbBaseCandidates("stopped"))
        assertTrue("make" in EnglishMorphology.getVerbBaseCandidates("making"))
        assertTrue("study" in EnglishMorphology.getVerbBaseCandidates("studied"))

        assertTrue("child" in EnglishMorphology.getNounBaseCandidates("children"))
        assertTrue("fungus" in EnglishMorphology.getNounBaseCandidates("fungi"))
        assertTrue("life" in EnglishMorphology.getNounBaseCandidates("lives"))

        val didnt = EnglishMorphology.expandContraction("didn’t")
        assertNotNull(didnt)
        assertEquals("did not", didnt?.primaryLemma)

        val im = EnglishMorphology.expandContraction("I'm")
        assertNotNull(im)
        assertEquals("i am", im?.primaryLemma)

        val possessive = EnglishMorphology.generateMorphologicalLemmas("brother's")
        assertTrue(possessive.any { it.lemma == "brother" })
    }

    @Test
    fun `contextual POS disambiguator separates noun vs verb for homographs like record`() {
        val verbBias = EnglishMorphology.inferContextPosBias(listOf("we", "want", "to", "record", "this"), 3)
        assertTrue(
            EnglishMorphology.scoreContextFit("fiil", verbBias) >
                EnglishMorphology.scoreContextFit("isim", verbBias),
        )

        val nounBias = EnglishMorphology.inferContextPosBias(listOf("she", "broke", "a", "record", "today"), 3)
        assertTrue(
            EnglishMorphology.scoreContextFit("isim", nounBias) >
                EnglishMorphology.scoreContextFit("fiil", nounBias),
        )
    }

    @Test
    fun `Turkish suffix chain validator and alignment engine match inflected Turkish words accurately`() {
        assertTrue(TurkishAlignmentEngine.isValidTurkishSuffixChain("orman", "daki"))
        assertTrue(TurkishAlignmentEngine.isValidTurkishSuffixChain("proje", "mizin"))
        assertTrue(TurkishAlignmentEngine.isValidTurkishSuffixChain("mantar", "lar"))
        assertFalse(TurkishAlignmentEngine.isValidTurkishSuffixChain("ev", "xyz1234567890123"))

        val alignProject = TurkishAlignmentEngine.alignSelectionToTurkish(
            englishSurface = "project",
            englishLemma = "project",
            turkishGlosses = listOf("proje, tasarı"),
            turkishSentence = "Sınıf projemizin adını Ormandaki Mantarlar koysak diye düşünüyordum!",
        )
        assertTrue(alignProject.matchedWordIndices.isNotEmpty())
        val matchedWords = alignProject.tokens
            .filter { it.isWord && it.wordIndex in alignProject.matchedWordIndices }
            .map { it.normalized }
        assertTrue("Expected 'projemizin' to align, got $matchedWords", matchedWords.contains("projemizin"))

        // Unrelated gloss must NOT produce a false highlight
        val noMatch = TurkishAlignmentEngine.alignSelectionToTurkish(
            englishSurface = "umbrella",
            englishLemma = "umbrella",
            turkishGlosses = listOf("şemsiye"),
            turkishSentence = "Merhaba, Bay Salyangoz!",
        )
        assertTrue(noMatch.matchedWordIndices.isEmpty())
    }
}
