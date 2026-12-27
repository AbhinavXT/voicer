package com.abhinavxt.voicer.document

import com.abhinavxt.voicer.tts.Block

/** Guesses a text's language by itself: Android's own detector is another app, which would be given the text. */
internal object Languages {
    private val COMMON = mapOf(
        "en" to "the and of to in that was is it for with his as you",
        "es" to "el la de que y en los se del las un por con una para",
        "fr" to "le la de et les des en un une du que est dans pour qui",
        "de" to "der die und das den von zu mit ist des im dem nicht ein eine",
        "it" to "il di che la e un per non sono con del della una gli",
        "pt" to "o de que e do da em um para com não uma os no se",
        "nl" to "de het een van en in is dat op te zijn met voor niet",
        "pl" to "i w nie na się że z do to jest jak o ale",
        "sv" to "och att det som en på är av för med den inte ett",
        "tr" to "ve bir bu da de için ile çok ne gibi daha",
    ).mapValues { it.value.split(' ').toSet() }

    /** A language tag, or blank if there is no telling. */
    fun guess(blocks: List<Block>): String {
        val sample = blocks.asSequence().map { it.text }.joinToString(" ").take(5000)
        val letters = sample.filter { it.isLetter() }
        if (letters.isEmpty()) return ""
        fun share(range: CharRange) = letters.count { it in range }.toFloat() / letters.length
        when {
            share('\u3040'..'\u30ff') > 0.1f -> return "ja"
            share('\uac00'..'\ud7af') > 0.3f -> return "ko"
            share('\u4e00'..'\u9fff') > 0.3f -> return "zh"
            share('\u0400'..'\u04ff') > 0.5f -> return if (letters.any { it in "іїєґІЇЄҐ" }) "uk" else "ru"
            share('\u0370'..'\u03ff') > 0.5f -> return "el"
            share('\u0590'..'\u05ff') > 0.5f -> return "he"
            share('\u0600'..'\u06ff') > 0.5f -> return "ar"
            share('\u0900'..'\u097f') > 0.3f -> return "hi"
        }
        val words = sample.lowercase().split(Regex("""[^\p{L}]+""")).filter { it.isNotEmpty() }
        val scores = COMMON.mapValues { (_, common) -> words.count { it in common } }.entries.sortedByDescending { it.value }
        val (best, second) = scores
        return if (best.value * 10 >= words.size && best.value > second.value) best.key else ""
    }
}
