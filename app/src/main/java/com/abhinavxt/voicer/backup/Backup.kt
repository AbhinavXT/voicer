package com.abhinavxt.voicer.backup

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.abhinavxt.voicer.browser.RememberedSite
import com.abhinavxt.voicer.browser.RememberedSites
import com.abhinavxt.voicer.document.DocumentReader
import com.abhinavxt.voicer.document.UnreadableFile
import com.abhinavxt.voicer.tts.Word
import com.abhinavxt.voicer.tts.Words
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream

/**
 * Moves what the user has made of the app to another phone, in a file only its password opens. The app lock and the
 * downloaded voices stay behind. Main thread only.
 *
 * What is under way is held here, as the screen is taken down when the app lock closes behind Android's file picker.
 */
class Backup(
    private val sites: RememberedSites,
    private val words: Words,
    /** By the names they have in the file. */
    private val settings: Map<String, SharedPreferences>,
    private val scope: CoroutineScope,
    /** Ends the private session: it does not know the sites that are about to be added. */
    private val beforeRestoring: () -> Unit,
    /** Has the settings looked up anew. */
    private val afterRestoring: () -> Unit,
    private val slow: CoroutineDispatcher = Dispatchers.IO,
    private val say: (String) -> Unit,
) {
    /** Encrypted, and waiting for a place to be saved in. */
    var made by mutableStateOf<ByteArray?>(null)
        private set
    /** A backup that waits for its password. */
    var opened by mutableStateOf<ByteArray?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set

    fun make(password: String) = work {
        sites.load()
        words.load()
        val content = encode().toByteArray()
        made = withContext(slow) { PasswordFile.seal(content, password) }
    }

    /** [open] and [discard] are called off the main thread. */
    fun save(open: () -> OutputStream, discard: () -> Unit) {
        val file = made ?: return
        made = null
        scope.launch {
            val failed = withContext(slow) {
                runCatching { open().use { it.write(file) } }.isFailure.also { if (it) runCatching(discard) }
            }
            say(if (failed) "The backup could not be saved" else "Backup saved")
        }
    }

    fun open(read: () -> InputStream) = work {
        val file = withContext(slow) { runCatching { read().use { DocumentReader.readAll(it, MOST_BYTES) } } }
        val bytes = file.getOrNull()
        when {
            bytes != null && PasswordFile.isOne(bytes) -> opened = bytes
            file.exceptionOrNull().let { it != null && it !is UnreadableFile } -> say("This file could not be opened")
            else -> say("This is not a backup made by Voicer")
        }
    }

    /** What is in the backup takes the place of what is here; sites and words that only this phone has stay. */
    fun restore(password: String) = work {
        val file = opened ?: return@work
        try {
            val content = withContext(slow) { decode(String(PasswordFile.open(file, password))) }
            beforeRestoring()
            sites.add(content.sites)
            words.add(content.words)
            for ((name, values) in content.settings) settings[name]?.let { put(it, values) }
            afterRestoring()
            opened = null
            say("Backup restored")
        } catch (_: PasswordFile.WrongPassword) {
            problem = "Wrong password, or the file is damaged"
        } catch (_: JSONException) {
            problem = "This backup is from a version of Voicer that this one does not understand"
        }
    }

    fun forget() {
        made = null
        opened = null
        problem = null
    }

    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        problem = null
        scope.launch {
            try {
                block()
            } finally {
                busy = false
            }
        }
    }

    private class Content(val sites: List<RememberedSite>, val words: List<Word>, val settings: Map<String, Map<String, Any>>)

    private fun encode(): String = JSONObject()
        .put("version", 1)
        .put("sites", RememberedSites.encode(sites.all))
        .put("words", Words.encode(words.all))
        .put("settings", JSONObject().apply {
            for ((name, prefs) in settings) {
                put(name, JSONObject().apply { for ((key, value) in prefs.all) if (fits(name, key, value)) put(key, saved(value!!)) })
            }
        })
        .toString()

    private fun decode(text: String): Content {
        val all = JSONObject(text)
        if (all.getInt("version") != 1) throw JSONException("A later version")
        val saved = all.getJSONObject("settings")
        return Content(
            RememberedSites.decode(all.getString("sites")), Words.decode(all.getString("words")),
            settings.keys.associateWith { name ->
                val values = saved.optJSONObject(name) ?: JSONObject()
                values.keys().asSequence().mapNotNull { key -> restored(values.get(key))?.let { key to it } }
                    .filter { (key, value) -> fits(name, key, value) }.toMap()
            },
        )
    }

    /** JSON has but one kind of number, and the settings insist on theirs. */
    private fun saved(value: Any): Any = when (value) {
        is Float -> JSONObject().put("float", value.toDouble())
        is Int -> JSONObject().put("int", value)
        else -> value
    }

    private fun restored(value: Any): Any? = when {
        value is Boolean || value is String -> value
        value !is JSONObject -> null
        value.has("float") -> value.getDouble("float").toFloat()
        value.has("int") -> value.getInt("int")
        else -> null
    }

    private fun put(prefs: SharedPreferences, values: Map<String, Any>) = prefs.edit().apply {
        clear()
        for ((key, value) in values) when (value) {
            is Boolean -> putBoolean(key, value)
            is String -> putString(key, value)
            is Float -> putFloat(key, value)
            is Int -> putInt(key, value)
        }
    }.apply()

    companion object {
        private const val MOST_BYTES = 50 shl 20

        private val KINDS: Map<String, Map<String, Class<*>>> = mapOf(
            "gestures" to mapOf("on" to BOOLEAN, "all" to STRING),
            "look" to mapOf(
                "theme" to STRING, "mode" to STRING, "accent" to STRING, "seed" to INT, "background" to INT, "text" to INT,
            ),
            "browsing" to mapOf(
                "search" to STRING, "own_search" to STRING, "block_ads" to BOOLEAN, "go_on" to BOOLEAN,
                "text_size" to FLOAT, "dns" to STRING, "own_dns" to STRING,
            ),
            "voice" to mapOf(
                "speed" to FLOAT, "pitch" to FLOAT, "allow_online" to BOOLEAN, "highlight_words" to BOOLEAN,
                "skip_links" to BOOLEAN, "skip_citations" to BOOLEAN, "skip_code" to BOOLEAN,
                "describe_images" to BOOLEAN, "name_columns" to BOOLEAN, "skip_by" to STRING,
            ),
        )
        private val BOOLEAN get() = Boolean::class.javaObjectType
        private val STRING get() = String::class.java
        private val INT get() = Int::class.javaObjectType
        private val FLOAT get() = Float::class.javaObjectType
        private val BY_LANGUAGE = Regex("(voice|dialogue)_[a-z]{2,8}")

        /** One setting of a kind that the app does not expect would stop it from ever starting again. */
        internal fun fits(name: String, key: String, value: Any?): Boolean {
            val kind = KINDS[name]?.get(key) ?: STRING.takeIf { name == "voice" && BY_LANGUAGE.matches(key) } ?: return false
            return kind.isInstance(value) && (value !is Float || value in 0.4f..5f)
        }
    }
}
