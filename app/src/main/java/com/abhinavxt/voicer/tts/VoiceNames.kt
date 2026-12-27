package com.abhinavxt.voicer.tts

/**
 * First names for voices that come with only a code or a number, so that all are called alike:
 * "United States Blake". The names suit anyone, because engines do not say whose voice it is.
 */
object VoiceNames {
    private val NAMES = (
        "Blake Avery Quinn Rowan Casey Morgan Riley Jordan Taylor Jamie Reese Parker Hayden Emerson Finley Harper " +
            "Skyler Sage Charlie Drew Ellis Frankie Gray Hollis Jules Kendall Lane Marlow Nico Oakley Peyton Remy " +
            "Shay Tatum Wren Arden Bailey Cameron Dakota Eden"
        ).split(" ")

    /** A different name for every [index]; past the last name they start over as "Blake 2". */
    fun at(index: Int): String {
        val round = index / NAMES.size
        return NAMES[index % NAMES.size] + if (round == 0) "" else " ${round + 1}"
    }

    /** A different name for each of [codes], whatever their order. New codes seldom change the others' names. */
    fun forCodes(codes: Collection<String>): Map<String, String> {
        val taken = mutableSetOf<Int>()
        return codes.distinct().sorted().associateWith { code ->
            val first = Math.floorMod(code.hashCode(), NAMES.size)
            val sameRound = (0 until NAMES.size).map { (first + it) % NAMES.size }
            val index = (sameRound.asSequence() + generateSequence(NAMES.size) { it + 1 }).first { it !in taken }
            taken += index
            at(index)
        }
    }

    /** For a list: the name, then what else is known. The screens split it at the dot. */
    fun label(place: String, name: String, vararg details: String?): String =
        "$place $name · ${details.filterNotNull().joinToString(", ")}"
}
