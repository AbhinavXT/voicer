package com.abhinavxt.voicer.tts

/** What is said of a page, and what is passed over. */
data class ReadingOptions(
    /** Lines that are only links, and web addresses written out. A linked word in a sentence is always read. */
    val skipLinks: Boolean = false,
    /** Marks such as [12]. */
    val skipCitations: Boolean = true,
    val skipCode: Boolean = false,
    /** Reads what a page says its pictures show. A web page is asked for it only when its text is taken. */
    val describeImages: Boolean = false,
    /** Says the heading of a table's column before what is in it. */
    val nameColumns: Boolean = true,
)

/** How far the buttons of headphones and of the notification go. The names are saved, so they must not change. */
enum class SkipBy(val label: String, val back: String, val on: String) {
    SENTENCE("A sentence", "Previous sentence", "Next sentence"),
    PARAGRAPH("A paragraph", "Previous paragraph", "Next paragraph"),
    PAGE("The page", "Start of the page", "Next page"),
}

/** The speed and voices for one site only. */
data class SiteVoice(val speed: Float, val voices: Map<String, String> = emptyMap())

/** The remembered site that a page being read belongs to. [voice] is null while it is read like all others. */
interface ReadingSite {
    val name: String
    var voice: SiteVoice?
}
