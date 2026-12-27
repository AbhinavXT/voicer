package com.abhinavxt.voicer.tts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.abhinavxt.voicer.browser.SealedFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * How the listener wants words said. Names can tell what someone reads, so they are kept encrypted, and go when
 * everything is cleared. Main thread only, apart from the file itself.
 */
class Words(
    private val file: SealedFile,
    private val scope: CoroutineScope,
    /** Must run one task at a time, or an older copy could overwrite a newer one. */
    private val files: CoroutineDispatcher,
    private val onErased: () -> Unit = {},
    private val onProblem: (String) -> Unit,
) {
    var all by mutableStateOf<List<Word>>(emptyList())
        private set
    private var changed = false

    private val loading = scope.launch {
        val read = withContext(files) { file.read()?.let { runCatching { decode(String(it)) }.getOrNull() } }
        if (!changed) all = read.orEmpty()
        else if (all.isNotEmpty() && read != null) {
            all = read.filter { old -> all.none { it.written.equals(old.written, true) } } + all
            save()
        }
    }

    fun set(word: Word) {
        changed = true
        all = all.filterNot { it.written.equals(word.written, ignoreCase = true) } + word
        save()
    }

    suspend fun load() = loading.join()

    /** Adds words from a backup, in place of those written the same. */
    suspend fun add(words: List<Word>) {
        load()
        if (words.isEmpty()) return
        all = all.filter { old -> words.none { it.written.equals(old.written, ignoreCase = true) } } + words
        save()
    }

    fun remove(word: Word) {
        // Were they still being read, the file would lack the others.
        scope.launch {
            loading.join()
            all = all - word
            if (all.isEmpty()) erase() else save()
        }
    }

    fun clear() {
        changed = true
        all = emptyList()
        erase()
    }

    private fun save() {
        scope.launch {
            loading.join()
            val words = all
            if (words.isEmpty()) return@launch
            val failed = withContext(files) { runCatching { file.write(encode(words).toByteArray()) }.isFailure }
            if (failed) onProblem("Your words could not be saved")
        }
    }

    private fun erase() {
        scope.launch {
            loading.join()
            if (all.isNotEmpty()) return@launch
            withContext(files) {
                file.delete()
                onErased()
            }
        }
    }

    internal companion object {
        fun encode(words: List<Word>) = JSONArray().apply {
            for (word in words) put(JSONObject().put("written", word.written).put("said", word.said))
        }.toString()

        fun decode(text: String): List<Word> = JSONArray(text).let { array ->
            List(array.length()) { array.getJSONObject(it).run { Word(getString("written"), getString("said")) } }
        }
    }
}
