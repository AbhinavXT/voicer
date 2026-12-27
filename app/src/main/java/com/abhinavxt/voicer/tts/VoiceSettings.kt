package com.abhinavxt.voicer.tts

import android.content.SharedPreferences

/** Reading preferences. They say nothing about what was read, so unlike browsing data they are kept. */
interface VoiceSettings {
    var speed: Float
    var pitch: Float
    var allowOnline: Boolean
    var highlightWords: Boolean
    var reading: ReadingOptions
    var skipBy: SkipBy

    /** The voice picked for a language, by its code ("en"). */
    fun voiceFor(language: String): String?
    fun setVoiceFor(language: String, voice: String)

    /** The voice for what people in a story say; null to read it like the rest. */
    fun dialogueVoiceFor(language: String): String?
    fun setDialogueVoiceFor(language: String, voice: String?)
}

class StoredVoiceSettings(private val prefs: SharedPreferences) : VoiceSettings {
    override var speed: Float
        get() = prefs.getFloat("speed", 1f)
        set(value) = prefs.edit().putFloat("speed", value).apply()
    override var pitch: Float
        get() = prefs.getFloat("pitch", 1f)
        set(value) = prefs.edit().putFloat("pitch", value).apply()
    override var allowOnline: Boolean
        get() = prefs.getBoolean("allow_online", false)
        set(value) = prefs.edit().putBoolean("allow_online", value).apply()
    override var highlightWords: Boolean
        get() = prefs.getBoolean("highlight_words", true)
        set(value) = prefs.edit().putBoolean("highlight_words", value).apply()

    override var reading: ReadingOptions
        get() = ReadingOptions(
            prefs.getBoolean("skip_links", false), prefs.getBoolean("skip_citations", true),
            prefs.getBoolean("skip_code", false), prefs.getBoolean("describe_images", false),
            prefs.getBoolean("name_columns", true),
        )
        set(value) = prefs.edit()
            .putBoolean("skip_links", value.skipLinks).putBoolean("skip_citations", value.skipCitations)
            .putBoolean("skip_code", value.skipCode).putBoolean("describe_images", value.describeImages)
            .putBoolean("name_columns", value.nameColumns).apply()
    override var skipBy: SkipBy
        get() = prefs.getString("skip_by", null).let { name -> SkipBy.entries.find { it.name == name } } ?: SkipBy.SENTENCE
        set(value) = prefs.edit().putString("skip_by", value.name).apply()

    override fun voiceFor(language: String): String? = prefs.getString("voice_$language", null)
    override fun setVoiceFor(language: String, voice: String) =
        prefs.edit().putString("voice_$language", voice).apply()

    override fun dialogueVoiceFor(language: String): String? = prefs.getString("dialogue_$language", null)
    override fun setDialogueVoiceFor(language: String, voice: String?) =
        prefs.edit().putString("dialogue_$language", voice).apply()
}
