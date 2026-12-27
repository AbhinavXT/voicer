package com.abhinavxt.voicer.browser

import android.content.Context
import java.io.File

/**
 * Keeps private browsing off the disk.
 *
 * Gecko's private mode keeps cookies and cache in memory, but backs newer kinds of site storage with encrypted
 * files, next to a plain-text note of the site's name, until the session ends. Local storage is moved to
 * Gecko's in-memory implementation; the kinds that have none are turned off, as private windows long had them.
 */
object MemoryOnly {
    private val PREFS = """
        prefs:
          dom.storage.enable_unsupported_legacy_implementation: true
          dom.indexedDB.privateBrowsing.enabled: false
          dom.cache.privateBrowsing.enabled: false
          dom.serviceWorkers.privateBrowsing.enabled: false
          dom.fs.enabled: false
          browser.privatebrowsing.forceMediaMemoryCache: true
          browser.cache.disk.enable: false
          browser.translations.enable: true
          browser.translations.automaticallyPopup: false
    """.trimIndent()

    /** The settings file Gecko reads as it starts. */
    fun configFile(context: Context): String =
        File(context.noBackupFilesDir, "gecko.yaml").apply { writeText(PREFS) }.path

    /** Removes anything a session that was killed may have left. Only before Gecko starts. */
    fun removeLeftovers(context: Context) {
        File(context.filesDir, "mozilla").listFiles().orEmpty().forEach {
            File(it, "storage/private").deleteRecursively()
        }
    }
}
