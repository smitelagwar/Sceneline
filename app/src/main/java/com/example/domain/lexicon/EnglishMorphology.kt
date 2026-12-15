package com.example.domain.lexicon

data class LemmaCandidate(
    val lemma: String,
    val inflectionLabel: String?,
    val expectedPos: String? = null,
)

data class ContractionExpansion(
    val surface: String,
    val primaryLemma: String,
    val secondaryLemma: String?,
    val glossTr: String,
    val pos: String,
    val label: String,
)

data class ContextPosBias(
    val preferVerb: Int = 0,
    val preferNoun: Int = 0,
    val preferAdj: Int = 0,
    val preferAdv: Int = 0,
)

/**
 * Ported from smitelagwar/english (`word-lookup.ts`):
 * English irregular verbs/nouns/adjectives, contractions, morphological lemmatizer,
 * and neighbor-token contextual POS disambiguator.
 */
object EnglishMorphology {

    private data class IrregularForm(val lemma: String, val label: String)

    private val IRREGULAR_VERBS: Map<String, IrregularForm> = mapOf(
        "am" to IrregularForm("be", "şimdiki zaman"),
        "is" to IrregularForm("be", "şimdiki zaman"),
        "are" to IrregularForm("be", "şimdiki zaman"),
        "was" to IrregularForm("be", "geçmiş zaman"),
        "were" to IrregularForm("be", "geçmiş zaman"),
        "been" to IrregularForm("be", "3. hâl"),
        "being" to IrregularForm("be", "-ing çekimi"),
        "arose" to IrregularForm("arise", "geçmiş zaman"),
        "arisen" to IrregularForm("arise", "3. hâl"),
        "awoke" to IrregularForm("awake", "geçmiş zaman"),
        "awoken" to IrregularForm("awake", "3. hâl"),
        "bore" to IrregularForm("bear", "geçmiş zaman"),
        "borne" to IrregularForm("bear", "3. hâl"),
        "born" to IrregularForm("bear", "3. hâl"),
        "beaten" to IrregularForm("beat", "3. hâl"),
        "became" to IrregularForm("become", "geçmiş zaman"),
        "began" to IrregularForm("begin", "geçmiş zaman"),
        "begun" to IrregularForm("begin", "3. hâl"),
        "bent" to IrregularForm("bend", "geçmiş zaman"),
        "bound" to IrregularForm("bind", "geçmiş zaman"),
        "bit" to IrregularForm("bite", "geçmiş zaman"),
        "bitten" to IrregularForm("bite", "3. hâl"),
        "bled" to IrregularForm("bleed", "geçmiş zaman"),
        "blew" to IrregularForm("blow", "geçmiş zaman"),
        "blown" to IrregularForm("blow", "3. hâl"),
        "broke" to IrregularForm("break", "geçmiş zaman"),
        "broken" to IrregularForm("break", "3. hâl"),
        "bred" to IrregularForm("breed", "geçmiş zaman"),
        "brought" to IrregularForm("bring", "geçmiş zaman"),
        "built" to IrregularForm("build", "geçmiş zaman"),
        "burnt" to IrregularForm("burn", "geçmiş zaman"),
        "bought" to IrregularForm("buy", "geçmiş zaman"),
        "caught" to IrregularForm("catch", "geçmiş zaman"),
        "chose" to IrregularForm("choose", "geçmiş zaman"),
        "chosen" to IrregularForm("choose", "3. hâl"),
        "clung" to IrregularForm("cling", "geçmiş zaman"),
        "came" to IrregularForm("come", "geçmiş zaman"),
        "crept" to IrregularForm("creep", "geçmiş zaman"),
        "dealt" to IrregularForm("deal", "geçmiş zaman"),
        "dug" to IrregularForm("dig", "geçmiş zaman"),
        "did" to IrregularForm("do", "geçmiş zaman"),
        "done" to IrregularForm("do", "3. hâl"),
        "does" to IrregularForm("do", "3. tekil şahıs"),
        "drew" to IrregularForm("draw", "geçmiş zaman"),
        "drawn" to IrregularForm("draw", "3. hâl"),
        "dreamt" to IrregularForm("dream", "geçmiş zaman"),
        "drank" to IrregularForm("drink", "geçmiş zaman"),
        "drunk" to IrregularForm("drink", "3. hâl"),
        "drove" to IrregularForm("drive", "geçmiş zaman"),
        "driven" to IrregularForm("drive", "3. hâl"),
        "ate" to IrregularForm("eat", "geçmiş zaman"),
        "eaten" to IrregularForm("eat", "3. hâl"),
        "fell" to IrregularForm("fall", "geçmiş zaman"),
        "fallen" to IrregularForm("fall", "3. hâl"),
        "fed" to IrregularForm("feed", "geçmiş zaman"),
        "felt" to IrregularForm("feel", "geçmiş zaman"),
        "fought" to IrregularForm("fight", "geçmiş zaman"),
        "found" to IrregularForm("find", "geçmiş zaman"),
        "fled" to IrregularForm("flee", "geçmiş zaman"),
        "flung" to IrregularForm("fling", "geçmiş zaman"),
        "flew" to IrregularForm("fly", "geçmiş zaman"),
        "flown" to IrregularForm("fly", "3. hâl"),
        "forbade" to IrregularForm("forbid", "geçmiş zaman"),
        "forbidden" to IrregularForm("forbid", "3. hâl"),
        "forgot" to IrregularForm("forget", "geçmiş zaman"),
        "forgotten" to IrregularForm("forget", "3. hâl"),
        "forgave" to IrregularForm("forgive", "geçmiş zaman"),
        "forgiven" to IrregularForm("forgive", "3. hâl"),
        "froze" to IrregularForm("freeze", "geçmiş zaman"),
        "frozen" to IrregularForm("freeze", "3. hâl"),
        "got" to IrregularForm("get", "geçmiş zaman"),
        "gotten" to IrregularForm("get", "3. hâl"),
        "gave" to IrregularForm("give", "geçmiş zaman"),
        "given" to IrregularForm("give", "3. hâl"),
        "went" to IrregularForm("go", "geçmiş zaman"),
        "gone" to IrregularForm("go", "3. hâl"),
        "goes" to IrregularForm("go", "3. tekil şahıs"),
        "ground" to IrregularForm("grind", "geçmiş zaman"),
        "grew" to IrregularForm("grow", "geçmiş zaman"),
        "grown" to IrregularForm("grow", "3. hâl"),
        "hung" to IrregularForm("hang", "geçmiş zaman"),
        "had" to IrregularForm("have", "geçmiş zaman"),
        "has" to IrregularForm("have", "3. tekil şahıs"),
        "heard" to IrregularForm("hear", "geçmiş zaman"),
        "hid" to IrregularForm("hide", "geçmiş zaman"),
        "hidden" to IrregularForm("hide", "3. hâl"),
        "held" to IrregularForm("hold", "geçmiş zaman"),
        "kept" to IrregularForm("keep", "geçmiş zaman"),
        "knelt" to IrregularForm("kneel", "geçmiş zaman"),
        "knew" to IrregularForm("know", "geçmiş zaman"),
        "known" to IrregularForm("know", "3. hâl"),
        "laid" to IrregularForm("lay", "geçmiş zaman"),
        "led" to IrregularForm("lead", "geçmiş zaman"),
        "leant" to IrregularForm("lean", "geçmiş zaman"),
        "leapt" to IrregularForm("leap", "geçmiş zaman"),
        "learnt" to IrregularForm("learn", "geçmiş zaman"),
        "left" to IrregularForm("leave", "geçmiş zaman"),
        "lent" to IrregularForm("lend", "geçmiş zaman"),
        "lit" to IrregularForm("light", "geçmiş zaman"),
        "lost" to IrregularForm("lose", "geçmiş zaman"),
        "made" to IrregularForm("make", "geçmiş zaman"),
        "meant" to IrregularForm("mean", "geçmiş zaman"),
        "met" to IrregularForm("meet", "geçmiş zaman"),
        "misled" to IrregularForm("mislead", "geçmiş zaman"),
        "mistook" to IrregularForm("mistake", "geçmiş zaman"),
        "mistaken" to IrregularForm("mistake", "3. hâl"),
        "misunderstood" to IrregularForm("misunderstand", "geçmiş zaman"),
        "overcame" to IrregularForm("overcome", "geçmiş zaman"),
        "overheard" to IrregularForm("overhear", "geçmiş zaman"),
        "overtook" to IrregularForm("overtake", "geçmiş zaman"),
        "overtaken" to IrregularForm("overtake", "3. hâl"),
        "paid" to IrregularForm("pay", "geçmiş zaman"),
        "proven" to IrregularForm("prove", "3. hâl"),
        "ran" to IrregularForm("run", "geçmiş zaman"),
        "rang" to IrregularForm("ring", "geçmiş zaman"),
        "rung" to IrregularForm("ring", "3. hâl"),
        "rebuilt" to IrregularForm("rebuild", "geçmiş zaman"),
        "rode" to IrregularForm("ride", "geçmiş zaman"),
        "ridden" to IrregularForm("ride", "3. hâl"),
        "rose" to IrregularForm("rise", "geçmiş zaman"),
        "risen" to IrregularForm("rise", "3. hâl"),
        "said" to IrregularForm("say", "geçmiş zaman"),
        "saw" to IrregularForm("see", "geçmiş zaman"),
        "seen" to IrregularForm("see", "3. hâl"),
        "sought" to IrregularForm("seek", "geçmiş zaman"),
        "sold" to IrregularForm("sell", "geçmiş zaman"),
        "sent" to IrregularForm("send", "geçmiş zaman"),
        "shook" to IrregularForm("shake", "geçmiş zaman"),
        "shaken" to IrregularForm("shake", "3. hâl"),
        "shone" to IrregularForm("shine", "geçmiş zaman"),
        "shot" to IrregularForm("shoot", "geçmiş zaman"),
        "shown" to IrregularForm("show", "3. hâl"),
        "shrank" to IrregularForm("shrink", "geçmiş zaman"),
        "shrunk" to IrregularForm("shrink", "3. hâl"),
        "sang" to IrregularForm("sing", "geçmiş zaman"),
        "sung" to IrregularForm("sing", "3. hâl"),
        "sank" to IrregularForm("sink", "geçmiş zaman"),
        "sunk" to IrregularForm("sink", "3. hâl"),
        "sat" to IrregularForm("sit", "geçmiş zaman"),
        "slept" to IrregularForm("sleep", "geçmiş zaman"),
        "slid" to IrregularForm("slide", "geçmiş zaman"),
        "smelt" to IrregularForm("smell", "geçmiş zaman"),
        "spoke" to IrregularForm("speak", "geçmiş zaman"),
        "spoken" to IrregularForm("speak", "3. hâl"),
        "sped" to IrregularForm("speed", "geçmiş zaman"),
        "spent" to IrregularForm("spend", "geçmiş zaman"),
        "spun" to IrregularForm("spin", "geçmiş zaman"),
        "spoilt" to IrregularForm("spoil", "geçmiş zaman"),
        "sprang" to IrregularForm("spring", "geçmiş zaman"),
        "sprung" to IrregularForm("spring", "3. hâl"),
        "stood" to IrregularForm("stand", "geçmiş zaman"),
        "stole" to IrregularForm("steal", "geçmiş zaman"),
        "stolen" to IrregularForm("steal", "3. hâl"),
        "stuck" to IrregularForm("stick", "geçmiş zaman"),
        "stung" to IrregularForm("sting", "geçmiş zaman"),
        "stank" to IrregularForm("stink", "geçmiş zaman"),
        "stunk" to IrregularForm("stink", "3. hâl"),
        "struck" to IrregularForm("strike", "geçmiş zaman"),
        "strove" to IrregularForm("strive", "geçmiş zaman"),
        "striven" to IrregularForm("strive", "3. hâl"),
        "swore" to IrregularForm("swear", "geçmiş zaman"),
        "sworn" to IrregularForm("swear", "3. hâl"),
        "swept" to IrregularForm("sweep", "geçmiş zaman"),
        "swollen" to IrregularForm("swell", "3. hâl"),
        "swam" to IrregularForm("swim", "geçmiş zaman"),
        "swum" to IrregularForm("swim", "3. hâl"),
        "swung" to IrregularForm("swing", "geçmiş zaman"),
        "took" to IrregularForm("take", "geçmiş zaman"),
        "taken" to IrregularForm("take", "3. hâl"),
        "taught" to IrregularForm("teach", "geçmiş zaman"),
        "tore" to IrregularForm("tear", "geçmiş zaman"),
        "torn" to IrregularForm("tear", "3. hâl"),
        "told" to IrregularForm("tell", "geçmiş zaman"),
        "thought" to IrregularForm("think", "geçmiş zaman"),
        "threw" to IrregularForm("throw", "geçmiş zaman"),
        "thrown" to IrregularForm("throw", "3. hâl"),
        "underwent" to IrregularForm("undergo", "geçmiş zaman"),
        "undergone" to IrregularForm("undergo", "3. hâl"),
        "understood" to IrregularForm("understand", "geçmiş zaman"),
        "undertook" to IrregularForm("undertake", "geçmiş zaman"),
        "undertaken" to IrregularForm("undertake", "3. hâl"),
        "undid" to IrregularForm("undo", "geçmiş zaman"),
        "undone" to IrregularForm("undo", "3. hâl"),
        "upheld" to IrregularForm("uphold", "geçmiş zaman"),
        "woke" to IrregularForm("wake", "geçmiş zaman"),
        "woken" to IrregularForm("wake", "3. hâl"),
        "wore" to IrregularForm("wear", "geçmiş zaman"),
        "worn" to IrregularForm("wear", "3. hâl"),
        "wove" to IrregularForm("weave", "geçmiş zaman"),
        "woven" to IrregularForm("weave", "3. hâl"),
        "wept" to IrregularForm("weep", "geçmiş zaman"),
        "won" to IrregularForm("win", "geçmiş zaman"),
        "withdrew" to IrregularForm("withdraw", "geçmiş zaman"),
        "withdrawn" to IrregularForm("withdraw", "3. hâl"),
        "withheld" to IrregularForm("withhold", "geçmiş zaman"),
        "withstood" to IrregularForm("withstand", "geçmiş zaman"),
        "wrote" to IrregularForm("write", "geçmiş zaman"),
        "written" to IrregularForm("write", "3. hâl"),
    )

    private val IRREGULAR_NOUNS: Map<String, String> = mapOf(
        "men" to "man",
        "women" to "woman",
        "children" to "child",
        "people" to "person",
        "feet" to "foot",
        "teeth" to "tooth",
        "geese" to "goose",
        "mice" to "mouse",
        "lives" to "life",
        "knives" to "knife",
        "wives" to "wife",
        "leaves" to "leaf",
        "halves" to "half",
        "shelves" to "shelf",
        "wolves" to "wolf",
        "thieves" to "thief",
        "loaves" to "loaf",
        "scarves" to "scarf",
        "phenomena" to "phenomenon",
        "criteria" to "criterion",
        "curricula" to "curriculum",
        "analyses" to "analysis",
        "crises" to "crisis",
        "theses" to "thesis",
        "indices" to "index",
        "appendices" to "appendix",
        "fungi" to "fungus",
        "fungis" to "fungus",
    )

    private val IRREGULAR_ADJS: Map<String, IrregularForm> = mapOf(
        "better" to IrregularForm("good", "karşılaştırma"),
        "best" to IrregularForm("good", "en üstünlük"),
        "worse" to IrregularForm("bad", "karşılaştırma"),
        "worst" to IrregularForm("bad", "en üstünlük"),
        "farther" to IrregularForm("far", "karşılaştırma"),
        "farthest" to IrregularForm("far", "en üstünlük"),
        "further" to IrregularForm("far", "karşılaştırma"),
        "furthest" to IrregularForm("far", "en üstünlük"),
        "less" to IrregularForm("little", "karşılaştırma"),
        "least" to IrregularForm("little", "en üstünlük"),
        "elder" to IrregularForm("old", "karşılaştırma"),
        "eldest" to IrregularForm("old", "en üstünlük"),
    )

    private val CONTRACTIONS: Map<String, ContractionExpansion> = mapOf(
        "i'm" to ContractionExpansion("I'm", "i am", "be", "ben (...im)", "kısaltma", "I + am"),
        "you're" to ContractionExpansion("you're", "you are", "be", "sen / siz (...sin/siniz)", "kısaltma", "you + are"),
        "he's" to ContractionExpansion("he's", "he is", "be", "o (...dir / sahip)", "kısaltma", "he + is/has"),
        "she's" to ContractionExpansion("she's", "she is", "be", "o (...dir / sahip)", "kısaltma", "she + is/has"),
        "it's" to ContractionExpansion("it's", "it is", "be", "o / bu (...dir)", "kısaltma", "it + is/has"),
        "we're" to ContractionExpansion("we're", "we are", "be", "biz (...iz)", "kısaltma", "we + are"),
        "they're" to ContractionExpansion("they're", "they are", "be", "onlar (...dirler)", "kısaltma", "they + are"),
        "that's" to ContractionExpansion("that's", "that is", "that", "şu / bu (...dir)", "kısaltma", "that + is"),
        "there's" to ContractionExpansion("there's", "there is", "there", "var, orada ... var", "kısaltma", "there + is"),
        "here's" to ContractionExpansion("here's", "here is", "here", "işte, burada", "kısaltma", "here + is"),
        "what's" to ContractionExpansion("what's", "what is", "what", "nedir, ne var", "kısaltma", "what + is"),
        "who's" to ContractionExpansion("who's", "who is", "who", "kimdir, kim", "kısaltma", "who + is/has"),
        "where's" to ContractionExpansion("where's", "where is", "where", "nerededir", "kısaltma", "where + is"),
        "don't" to ContractionExpansion("don't", "do not", "do", "...me / ...ma (geniş zaman olumsuz)", "yardımcı fiil", "do + not"),
        "doesn't" to ContractionExpansion("doesn't", "does not", "do", "...mez / ...maz (3. tekil olumsuz)", "yardımcı fiil", "does + not"),
        "didn't" to ContractionExpansion("didn't", "did not", "do", "...medi / ...madı (geçmiş zaman olumsuz)", "yardımcı fiil", "did + not"),
        "isn't" to ContractionExpansion("isn't", "is not", "be", "değildir", "yardımcı fiil", "is + not"),
        "aren't" to ContractionExpansion("aren't", "are not", "be", "değildir / değiller", "yardımcı fiil", "are + not"),
        "wasn't" to ContractionExpansion("wasn't", "was not", "be", "değildi", "yardımcı fiil", "was + not"),
        "weren't" to ContractionExpansion("weren't", "were not", "be", "değildi / değillerdi", "yardımcı fiil", "were + not"),
        "haven't" to ContractionExpansion("haven't", "have not", "have", "...medim / ...madık", "yardımcı fiil", "have + not"),
        "hasn't" to ContractionExpansion("hasn't", "has not", "have", "...medi / ...madı", "yardımcı fiil", "has + not"),
        "hadn't" to ContractionExpansion("hadn't", "had not", "have", "...memişti", "yardımcı fiil", "had + not"),
        "won't" to ContractionExpansion("won't", "will not", "will", "...meyecek / ...mayacak", "yardımcı fiil", "will + not"),
        "wouldn't" to ContractionExpansion("wouldn't", "would not", "would", "...mezdi / istemezdi", "yardımcı fiil", "would + not"),
        "can't" to ContractionExpansion("can't", "cannot", "can", "...emez / yapamaz", "yardımcı fiil", "can + not"),
        "couldn't" to ContractionExpansion("couldn't", "could not", "could", "...emedi / yapamadı", "yardımcı fiil", "could + not"),
        "shouldn't" to ContractionExpansion("shouldn't", "should not", "should", "...memeli / yapmamalı", "yardımcı fiil", "should + not"),
        "mustn't" to ContractionExpansion("mustn't", "must not", "must", "kesinlikle ...memeli (yasak)", "yardımcı fiil", "must + not"),
        "mightn't" to ContractionExpansion("mightn't", "might not", "might", "...meyebilir", "yardımcı fiil", "might + not"),
        "let's" to ContractionExpansion("let's", "let us", "let", "hadi ...alım / ...elim", "kalıp", "let + us"),
        "c'mon" to ContractionExpansion("c'mon", "come on", "come on", "hadi, gel bakalım", "ünlem / kalıp", "come + on"),
        "i'll" to ContractionExpansion("I'll", "i will", "will", "...eceğim / ...acağım", "kısaltma", "I + will"),
        "you'll" to ContractionExpansion("you'll", "you will", "will", "...eceksin / ...acaksınız", "kısaltma", "you + will"),
        "he'll" to ContractionExpansion("he'll", "he will", "will", "o ...ecek", "kısaltma", "he + will"),
        "she'll" to ContractionExpansion("she'll", "she will", "will", "o ...ecek", "kısaltma", "she + will"),
        "we'll" to ContractionExpansion("we'll", "we will", "will", "...eceğiz", "kısaltma", "we + will"),
        "they'll" to ContractionExpansion("they'll", "they will", "will", "...ecekler", "kısaltma", "they + will"),
        "i've" to ContractionExpansion("I've", "i have", "have", "...dim / sahip oldum", "kısaltma", "I + have"),
        "you've" to ContractionExpansion("you've", "you have", "have", "...din / sahipsin", "kısaltma", "you + have"),
        "we've" to ContractionExpansion("we've", "we have", "have", "...dik / sahibiz", "kısaltma", "we + have"),
        "they've" to ContractionExpansion("they've", "they have", "have", "...diler / sahipler", "kısaltma", "they + have"),
        "i'd" to ContractionExpansion("I'd", "i would", "would", "...erdim / isterdim", "kısaltma", "I + would/had"),
        "you'd" to ContractionExpansion("you'd", "you would", "would", "...erdin / ...sen iyi olur", "kısaltma", "you + would/had"),
        "he'd" to ContractionExpansion("he'd", "he would", "would", "o ...erdi", "kısaltma", "he + would/had"),
        "she'd" to ContractionExpansion("she'd", "she would", "would", "o ...erdi", "kısaltma", "she + would/had"),
        "we'd" to ContractionExpansion("we'd", "we would", "would", "...erdik", "kısaltma", "we + would/had"),
        "they'd" to ContractionExpansion("they'd", "they would", "would", "...erlerdi", "kısaltma", "they + would/had"),
        "gonna" to ContractionExpansion("gonna", "going to", "going to", "...ecek / ...acak (günlük)", "konuşma kısaltması", "going + to"),
        "wanna" to ContractionExpansion("wanna", "want to", "want", "...mek istemek (günlük)", "konuşma kısaltması", "want + to"),
        "gotta" to ContractionExpansion("gotta", "got to", "have to", "...mek zorunda (günlük)", "konuşma kısaltması", "got + to"),
    )

    private val DETERMINERS = setOf(
        "a", "an", "the", "this", "that", "these", "those",
        "my", "your", "his", "her", "its", "our", "their",
        "some", "any", "no", "every", "each", "either", "neither",
        "many", "much", "few", "several", "both", "all", "another", "other",
        "one", "two", "three", "four", "five", "new", "old", "good", "bad", "big", "small",
    )

    private val MODAL_OR_DO_AUX = setOf(
        "can", "could", "will", "would", "shall", "should", "may", "might", "must",
        "do", "does", "did", "don't", "doesn't", "didn't", "won't", "wouldn't",
        "can't", "couldn't", "shouldn't", "mustn't", "please",
    )

    private val BE_AUX = setOf(
        "am", "is", "are", "was", "were", "be", "been", "being",
        "i'm", "you're", "he's", "she's", "it's", "we're", "they're",
        "isn't", "aren't", "wasn't", "weren't",
    )

    private val HAVE_AUX = setOf(
        "have", "has", "had", "i've", "you've", "we've", "they've", "haven't", "hasn't", "hadn't",
    )

    private val SUBJECT_PRONOUNS = setOf("i", "you", "he", "she", "it", "we", "they", "who")

    private val LINKING_VERBS = setOf(
        "seem", "seems", "seemed", "feel", "feels", "felt", "become", "becomes", "became",
        "appear", "appears", "sound", "sounds", "smell", "taste", "remain", "stay", "get",
    )

    private val DEGREE_ADVERBS = setOf("very", "really", "quite", "too", "so", "pretty", "extremely", "totally")

    private val OBJECT_STARTERS = setOf(
        "me", "him", "her", "us", "them", "it", "this", "that", "the", "a", "an",
        "my", "your", "his", "our", "their", "up", "down", "out", "off", "back", "away", "on", "in",
    )

    fun expandContraction(rawWord: String): ContractionExpansion? {
        val norm = TextNormalizer.cleanWordToken(rawWord)
        return CONTRACTIONS[norm]
    }

    fun getVerbBaseCandidates(rawWord: String): List<String> {
        val lower = TextNormalizer.cleanWordToken(rawWord)
        if (lower.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        out.add(lower)

        IRREGULAR_VERBS[lower]?.let { out.add(it.lemma) }

        if (lower.endsWith("ing") && lower.length > 4) {
            val stem = lower.dropLast(3)
            out.add(stem)
            out.add("${stem}e")
            if (stem.endsWith("y")) {
                out.add(stem.dropLast(1) + "ie")
            }
            if (stem.length >= 2 && stem.last() == stem[stem.length - 2]) {
                out.add(stem.dropLast(1))
            }
            if (stem.endsWith("ck")) {
                out.add(stem.dropLast(1))
            }
        }

        if (lower.endsWith("ed") && lower.length > 3) {
            val stem = lower.dropLast(2)
            out.add(stem)
            out.add("${stem}e")
            if (stem.endsWith("i")) {
                out.add(stem.dropLast(1) + "y")
            }
            if (stem.length >= 2 && stem.last() == stem[stem.length - 2]) {
                out.add(stem.dropLast(1))
            }
            if (stem.endsWith("ck")) {
                out.add(stem.dropLast(1))
            }
        }

        if (lower.endsWith("ies") && lower.length > 4) {
            out.add(lower.dropLast(3) + "y")
        } else if (lower.endsWith("es") && lower.length > 3) {
            out.add(lower.dropLast(2))
            out.add(lower.dropLast(1))
        } else if (lower.endsWith("s") && !lower.endsWith("ss") && lower.length > 2) {
            out.add(lower.dropLast(1))
        }

        return out.toList()
    }

    fun getNounBaseCandidates(rawWord: String): List<String> {
        val lower = TextNormalizer.cleanWordToken(rawWord)
        if (lower.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        out.add(lower)

        IRREGULAR_NOUNS[lower]?.let { out.add(it) }

        if (lower.endsWith("'s") && lower.length > 2) {
            out.add(lower.dropLast(2))
        } else if (lower.endsWith("s'") && lower.length > 2) {
            out.add(lower.dropLast(1))
            out.add(lower.dropLast(2))
        }

        if (lower.endsWith("ies") && lower.length > 4) {
            out.add(lower.dropLast(3) + "y")
        } else if (lower.endsWith("ves") && lower.length > 4) {
            out.add(lower.dropLast(3) + "f")
            out.add(lower.dropLast(3) + "fe")
        } else if (lower.endsWith("es") && lower.length > 3) {
            out.add(lower.dropLast(2))
            out.add(lower.dropLast(1))
        } else if (lower.endsWith("s") && !lower.endsWith("ss") && !lower.endsWith("us") && lower.length > 2) {
            out.add(lower.dropLast(1))
        }

        return out.toList()
    }

    fun generateMorphologicalLemmas(rawWord: String): List<LemmaCandidate> {
        val lower = TextNormalizer.cleanWordToken(rawWord)
        if (lower.isEmpty()) return emptyList()

        val seen = HashSet<String>()
        val results = mutableListOf<LemmaCandidate>()

        fun add(lemma: String, label: String?, pos: String? = null) {
            if (lemma.isNotEmpty() && seen.add(lemma)) {
                results.add(LemmaCandidate(lemma, label, pos))
            }
        }

        // Possessive 's handling first (e.g. "brother's" -> "brother")
        if (lower.endsWith("'s") && lower.length > 3 && CONTRACTIONS[lower] == null) {
            val base = lower.dropLast(2)
            add(base, "iyelik ('s)", "isim")
        } else if (lower.endsWith("s'") && lower.length > 3) {
            add(lower.dropLast(2), "çoğul iyelik (s')", "isim")
            add(lower.dropLast(1), "iyelik (')", "isim")
        }

        IRREGULAR_VERBS[lower]?.let { add(it.lemma, it.label, "fiil") }
        IRREGULAR_NOUNS[lower]?.let { add(it, "düzensiz çoğul", "isim") }
        IRREGULAR_ADJS[lower]?.let { add(it.lemma, it.label, "sıfat") }

        // -ing
        if (lower.endsWith("ing") && lower.length > 4) {
            val stem = lower.dropLast(3)
            if (stem.endsWith("y")) add(stem.dropLast(1) + "ie", "-ing çekimi", "fiil")
            if (stem.length >= 2 && stem.last() == stem[stem.length - 2]) {
                add(stem.dropLast(1), "-ing çekimi", "fiil")
            }
            add("${stem}e", "-ing çekimi", "fiil")
            add(stem, "-ing çekimi", "fiil")
        }

        // -ed
        if (lower.endsWith("ed") && lower.length > 3) {
            val stem = lower.dropLast(2)
            if (stem.endsWith("i")) add(stem.dropLast(1) + "y", "geçmiş zaman", "fiil")
            if (stem.length >= 2 && stem.last() == stem[stem.length - 2]) {
                add(stem.dropLast(1), "geçmiş zaman", "fiil")
            }
            add("${stem}e", "geçmiş zaman", "fiil")
            add(stem, "geçmiş zaman", "fiil")
        }

        // -ies / -ves / -es / -s
        if (lower.endsWith("ies") && lower.length > 4) {
            add(lower.dropLast(3) + "y", "çoğul / 3. tekil", null)
        } else if (lower.endsWith("ves") && lower.length > 4) {
            add(lower.dropLast(3) + "fe", "çoğul", "isim")
            add(lower.dropLast(3) + "f", "çoğul", "isim")
        } else if (lower.endsWith("es") && lower.length > 3) {
            add(lower.dropLast(2), "çoğul / 3. tekil", null)
            add(lower.dropLast(1), "çoğul / 3. tekil", null)
        } else if (lower.endsWith("s") && !lower.endsWith("ss") && !lower.endsWith("us") && lower.length > 2) {
            add(lower.dropLast(1), "çoğul / 3. tekil", null)
        }

        // -er / -est (comparative / superlative)
        if (lower.endsWith("ier") && lower.length > 4) {
            add(lower.dropLast(3) + "y", "karşılaştırma", "sıfat")
        } else if (lower.endsWith("er") && lower.length > 4) {
            val stem = lower.dropLast(2)
            if (stem.length >= 2 && stem.last() == stem[stem.length - 2]) {
                add(stem.dropLast(1), "karşılaştırma", "sıfat")
            }
            add("${stem}e", "karşılaştırma", "sıfat")
            add(stem, "karşılaştırma", "sıfat")
        }
        if (lower.endsWith("iest") && lower.length > 5) {
            add(lower.dropLast(4) + "y", "en üstünlük", "sıfat")
        } else if (lower.endsWith("est") && lower.length > 4) {
            val stem = lower.dropLast(3)
            if (stem.length >= 2 && stem.last() == stem[stem.length - 2]) {
                add(stem.dropLast(1), "en üstünlük", "sıfat")
            }
            add("${stem}e", "en üstünlük", "sıfat")
            add(stem, "en üstünlük", "sıfat")
        }

        // -ly adverb
        if (lower.endsWith("ily") && lower.length > 4) {
            add(lower.dropLast(3) + "y", "zarf türetimi", "sıfat")
        } else if (lower.endsWith("ly") && lower.length > 4) {
            add(lower.dropLast(2), "zarf türetimi", "sıfat")
            add(lower.dropLast(2) + "le", "zarf türetimi", "sıfat")
        }

        return results
    }

    /**
     * Infers contextual POS preference from surrounding English words so homographs
     * like "record" (noun vs verb), "call", "project", "point" choose the right sense first.
     */
    fun inferContextPosBias(
        words: List<String>,
        wordIndex: Int,
    ): ContextPosBias {
        val prev = words.getOrNull(wordIndex - 1)
        val prev2 = words.getOrNull(wordIndex - 2)
        val next = words.getOrNull(wordIndex + 1)

        var verb = 0
        var noun = 0
        var adj = 0
        var adv = 0

        if (prev != null) {
            when {
                prev == "to" -> {
                    // "to record" -> verb; unless preceded by preposition/article phrase like "went to the..."
                    verb += 4
                }
                prev in MODAL_OR_DO_AUX -> verb += 5
                prev in SUBJECT_PRONOUNS -> verb += 3
                prev in HAVE_AUX -> verb += 3
                prev in BE_AUX -> {
                    adj += 2
                    verb += 2
                }
                prev in DETERMINERS -> {
                    noun += 4
                    adj += 2
                }
                prev in DEGREE_ADVERBS -> {
                    adj += 4
                    adv += 2
                }
                prev in LINKING_VERBS -> adj += 3
                prev == "of" || prev == "in" || prev == "for" || prev == "with" || prev == "about" -> {
                    noun += 2
                }
            }
        }

        if (prev2 == "to" && prev != null && prev in DEGREE_ADVERBS) {
            verb += 2
        }

        if (next != null) {
            when {
                next in OBJECT_STARTERS && prev !in DETERMINERS -> verb += 2
                next == "of" && prev in DETERMINERS -> noun += 3
            }
        }

        return ContextPosBias(preferVerb = verb, preferNoun = noun, preferAdj = adj, preferAdv = adv)
    }

    fun scoreContextFit(pos: String?, bias: ContextPosBias): Int {
        if (pos.isNullOrBlank()) return 0
        val p = TextNormalizer.normalizeTurkish(pos)
        var score = 0
        if ("fiil" in p) score += bias.preferVerb
        if ("isim" in p) score += bias.preferNoun
        if ("sıfat" in p || "sifat" in p) score += bias.preferAdj
        if ("zarf" in p) score += bias.preferAdv
        return score
    }
}
