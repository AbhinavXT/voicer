package com.abhinavxt.voicer.tts

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException

/**
 * The neural voices kept on the phone, and their downloads. Like the other voice settings they stay when
 * browsing data goes: they say nothing about what was read. Main thread only, apart from the file helpers.
 */
class VoiceStore(
    private val folder: File,
    private val scope: CoroutineScope,
    private val files: CoroutineDispatcher = Dispatchers.IO,
    private val open: (url: String) -> InputStream = ::openUrl,
) {
    sealed interface Download {
        /** [percent] of the archive; it is unpacked as it arrives. */
        data class Running(val percent: Int) : Download
        data class Failed(val message: String) : Download
    }

    /** Word pronunciations. Every archive has the same copy, so one is kept for all. */
    val pronunciation = File(folder, PRONUNCIATION)

    private val _installed = MutableStateFlow(NeuralCatalog.models.filter { isComplete(it) })
    val installed: StateFlow<List<NeuralModel>> = _installed.asStateFlow()

    private val _downloads = MutableStateFlow<Map<String, Download>>(emptyMap())
    /** By model id. */
    val downloads: StateFlow<Map<String, Download>> = _downloads.asStateFlow()

    private val jobs = mutableMapOf<String, Job>()

    init {
        // What a download or removal left when the app was killed.
        val leftovers = folder.listFiles { file -> file.name.startsWith(UNFINISHED) }.orEmpty()
        if (leftovers.isNotEmpty()) scope.launch(files) { leftovers.forEach { it.deleteRecursively() } }
    }

    fun folder(model: NeuralModel) = File(folder, model.id)

    /** A model's folder gets its name only once everything is in it. */
    fun isComplete(model: NeuralModel) = folder(model).isDirectory && pronunciation.isDirectory

    fun download(model: NeuralModel) {
        if (jobs[model.id]?.isActive == true || model in _installed.value) return
        show(model, Download.Running(0))
        jobs[model.id] = scope.launch {
            val partial = File(folder, "$UNFINISHED${model.id}-${System.nanoTime()}")
            try {
                withContext(files) {
                    if (folder.apply { mkdirs() }.usableSpace < model.megabytes * 2_500_000L) {
                        throw Problem("There is not enough free space for this voice")
                    }
                    unpack(model, partial)
                }
                finish(model, partial)
                show(model, null)
                _installed.value = NeuralCatalog.models.filter { it in _installed.value || it == model }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                show(model, Download.Failed(reason(e)))
            } finally {
                scope.launch(files) { partial.deleteRecursively() }
            }
        }
    }

    fun cancel(model: NeuralModel) {
        jobs.remove(model.id)?.cancel()
        show(model, null)
    }

    fun remove(model: NeuralModel) {
        discard(folder(model))
        _installed.value = _installed.value.filter { isComplete(it) }
        if (_installed.value.isEmpty()) discard(pronunciation)
    }

    private fun show(model: NeuralModel, download: Download?) =
        _downloads.update { if (download == null) it - model.id else it + (model.id to download) }

    private suspend fun unpack(model: NeuralModel, into: File) {
        val context = currentCoroutineContext()
        val total = model.megabytes * 1_000_000L
        var shown = 0
        val source = Counting(open(model.url)) { read ->
            // Reached between any two reads, so cancelling never waits for the whole archive.
            context.ensureActive()
            val percent = (read * 100 / total).toInt().coerceAtMost(99)
            if (percent > shown) {
                shown = percent
                // Not after cancel(), which has just taken this download off the list.
                _downloads.update { if (context.isActive) it + (model.id to Download.Running(percent)) else it }
            }
        }
        TarArchiveInputStream(BZip2CompressorInputStream(source.buffered(), true)).use { archive ->
            val root = into.canonicalFile
            while (true) {
                val entry = archive.nextEntry ?: break
                // Everything is inside one folder named after the model.
                val name = entry.name.removePrefix("./").substringAfter('/', "")
                if (!entry.isFile || name.isEmpty()) continue
                val file = File(root, name).canonicalFile
                if (!file.startsWith(root)) throw Problem("The voice's archive is damaged")
                file.parentFile!!.mkdirs()
                file.outputStream().use { archive.copyTo(it) }
            }
        }
        val needed = model.files + PRONUNCIATION
        if (needed.any { !File(into, it).exists() }) throw Problem("The voice's archive is incomplete")
    }

    /** On the main thread, so that two downloads never do this at once. Only renames, so it is quick. */
    private fun finish(model: NeuralModel, partial: File) {
        val copy = File(partial, PRONUNCIATION)
        if (pronunciation.isDirectory) discard(copy) else move(copy, pronunciation)
        move(partial, folder(model))
    }

    private fun move(from: File, to: File) {
        if (!from.renameTo(to)) throw Problem("The voice could not be saved")
    }

    /** Out of the way at once, deleted in the background. */
    private fun discard(file: File) {
        val gone = File(folder, "$UNFINISHED${file.name}-${System.nanoTime()}")
        file.renameTo(gone)
        scope.launch(files) { gone.deleteRecursively() }
    }

    private class Problem(override val message: String) : IOException(message)

    private fun reason(e: Exception) = when (e) {
        is Problem -> e.message
        is UnknownHostException -> "No internet connection"
        else -> "The download was interrupted. Try again."
    }

    private class Counting(source: InputStream, private val onRead: (total: Long) -> Unit) : FilterInputStream(source) {
        private var total = 0L

        override fun read(): Int = super.read().also { if (it >= 0) onRead(++total) }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            super.read(buffer, offset, length).also {
                if (it > 0) {
                    total += it
                    onRead(total)
                }
            }
    }

    companion object {
        const val TOKENS = "tokens.txt"
        const val PRONUNCIATION = "espeak-ng-data"
        private const val UNFINISHED = ".unfinished-"
    }
}

private fun openUrl(url: String): InputStream {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 30_000
    connection.readTimeout = 30_000
    if (connection.responseCode != HttpURLConnection.HTTP_OK) {
        val code = connection.responseCode
        connection.disconnect()
        throw IOException("The download server answered with an error ($code)")
    }
    return connection.inputStream
}
