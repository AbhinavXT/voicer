package com.abhinavxt.voicer.browser

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** A page of a remembered site, and how far down it was read. */
data class Place(val url: String, val title: String, val scroll: Int)

/** What can be kept of a site. The names are saved, so they must not change. */
enum class Keep { SIGN_IN, DATA, PAGES }

/** What is kept of one site. [name] is its registrable domain, so "blog.example.com" is under "example.com". */
data class RememberedSite(
    val name: String,
    val keeps: Set<Keep> = Keep.entries.toSet(),
    /** As the extension's cookies API describes them. */
    val cookies: JSONArray = JSONArray(),
    /** Local storage, by origin. */
    val storage: Map<String, JSONObject> = emptyMap(),
    /** Latest last. */
    val places: List<Place> = emptyList(),
) {
    fun covers(host: String) = host == name || host.endsWith(".$name")

    fun only(keeps: Set<Keep>) = RememberedSite(
        name, keeps,
        if (Keep.SIGN_IN in keeps) cookies else JSONArray(),
        if (Keep.DATA in keeps) storage else emptyMap(),
        if (Keep.PAGES in keeps) places else emptyList(),
    )

    /** Where to go on: the last page that was read some way down, else the last one opened. */
    val latest: Place? get() = places.lastOrNull { it.scroll > 0 } ?: places.lastOrNull()
}

/**
 * The sites that the user asked to be remembered: the one exception to the private session. All else about
 * browsing stays in memory. Main thread only, apart from the file itself.
 */
class RememberedSites(
    private val file: SealedFile,
    private val scope: CoroutineScope,
    /** Must run one task at a time, or an older copy could overwrite a newer one. */
    private val files: CoroutineDispatcher,
    private val onErased: () -> Unit = {},
    private val onProblem: (String) -> Unit,
) {
    var all by mutableStateOf<List<RememberedSite>>(emptyList())
        private set

    private val loading: Job = scope.launch {
        val read = withContext(files) { file.read()?.let { runCatching { decode(String(it)) }.getOrNull() } }
        // Not over a site that was added in the meantime.
        if (!cleared) all = read.orEmpty().filter { old -> all.none { it.name == old.name } } + all
    }
    private var saving: Job? = null
    private var cleared = false

    suspend fun load() = loading.join()

    fun siteFor(host: String): RememberedSite? = all.firstOrNull { it.covers(host) }

    /** Remembers a site, or changes what is kept of it: the rest is deleted. */
    fun set(name: String, keeps: Set<Keep>) {
        if (all.none { it.name == name }) all = all + RememberedSite(name, keeps)
        else all = all.map { if (it.name == name) it.only(keeps) else it }
        save()
    }

    fun remove(name: String) {
        all = all.filter { it.name != name }
        if (all.isEmpty()) erase() else save()
    }

    fun clear() {
        cleared = true
        all = emptyList()
        erase()
    }

    fun setCookies(name: String, cookies: JSONArray) = change(name, Keep.SIGN_IN) { it.copy(cookies = cookies) }

    fun setStorage(name: String, origin: String, data: JSONObject) = change(name, Keep.DATA) {
        it.copy(storage = if (data.length() == 0) it.storage - origin else it.storage + (origin to data))
    }

    /** [scroll] is null while the page has not been moved: then the place saved for it stands. */
    fun setPlace(name: String, url: String, title: String, scroll: Int?) = change(name, Keep.PAGES) { site ->
        val before = site.places.firstOrNull { it.url == url }
        val place = Place(url, title.take(200), scroll ?: before?.scroll ?: 0)
        if (place == site.places.lastOrNull()) return@change site
        site.copy(places = (site.places.filter { it.url != url } + place).takeLast(MOST_PLACES))
    }

    private fun change(name: String, part: Keep, edit: (RememberedSite) -> RememberedSite) {
        val before = all.firstOrNull { it.name == name && part in it.keeps } ?: return
        val after = edit(before)
        if (after === before) return
        all = all.map { if (it === before) after else it }
        save()
    }

    private fun save() {
        // One save is enough for the changes that come together; but none waits long, as the app may be killed.
        if (saving?.isActive == true) return
        saving = scope.launch {
            loading.join()
            delay(SAVE_DELAY)
            saving = null
            val sites = all
            if (sites.isEmpty()) return@launch
            val failed = withContext(files) { runCatching { file.write(encode(sites).toByteArray()) }.isFailure }
            if (failed) onProblem("Remembered sites could not be saved")
        }
    }

    private fun erase() {
        scope.launch {
            // Were it still being read, the sites would come back.
            loading.join()
            if (all.isNotEmpty()) return@launch save()
            withContext(files) {
                file.delete()
                onErased()
            }
        }
    }

    companion object {
        private const val MOST_PLACES = 30
        private const val SAVE_DELAY = 300L

        internal fun encode(sites: List<RememberedSite>): String = JSONObject().put("sites", JSONArray().apply {
            for (site in sites) put(
                JSONObject()
                    .put("name", site.name)
                    .put("keeps", JSONArray(site.keeps.map { it.name }))
                    .put("cookies", site.cookies)
                    .put("storage", JSONObject().apply { site.storage.forEach { (origin, data) -> put(origin, data) } })
                    .put("places", JSONArray().apply {
                        for (p in site.places) {
                            put(JSONObject().put("url", p.url).put("title", p.title).put("scroll", p.scroll))
                        }
                    })
            )
        }).toString()

        internal fun decode(text: String): List<RememberedSite> = objects(JSONObject(text).getJSONArray("sites")).map { site ->
            val storage = site.getJSONObject("storage")
            RememberedSite(
                site.getString("name"),
                // Files from before there was a choice lack it, and hold everything.
                site.optJSONArray("keeps")?.let { list ->
                    val names = List(list.length()) { list.getString(it) }
                    Keep.entries.filter { it.name in names }.toSet()
                }
                    ?: Keep.entries.toSet(),
                site.getJSONArray("cookies"),
                storage.keys().asSequence().associateWith { storage.getJSONObject(it) },
                objects(site.getJSONArray("places")).map {
                    Place(it.getString("url"), it.getString("title"), it.getInt("scroll"))
                },
            )
        }

        private fun objects(array: JSONArray) = List(array.length()) { array.getJSONObject(it) }
    }
}
