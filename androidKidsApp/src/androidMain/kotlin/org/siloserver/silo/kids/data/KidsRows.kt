package org.siloserver.silo.kids.data

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** What one picture on a row stands for, and so what a tap on it does. */
enum class ItemKind {
    /** Opens the show's page. */
    Show,

    /** Plays a film. */
    Film,

    /** Plays one episode. */
    Episode,
    Story,
    Song,
}

/** The section of the app an item belongs to. */
val ItemKind.section: KidsSection
    get() = when (this) {
        ItemKind.Show, ItemKind.Episode -> KidsSection.Shows
        ItemKind.Film -> KidsSection.Films
        ItemKind.Story -> KidsSection.Stories
        ItemKind.Song -> KidsSection.Songs
    }

/** One picture on a row: a show, film, episode, story or song. */
@Serializable
data class KidsItem(
    /** The show's id for a show; otherwise what is played. */
    val id: String,
    val kind: ItemKind,
    /** The show's or film's name. */
    val title: String,
    val artUrl: String?,
    val thumbhash: String?,
    /** A wide picture for a card, when there is one. */
    val wideArtUrl: String? = null,
    val wideThumbhash: String? = null,
    val libraryId: Int? = null,
    val runtimeMinutes: Int? = null,
    /** The show an episode belongs to. */
    val seriesId: String? = null,
    val episodeNumber: Int? = null,
    /** How far through, from 0 to 1. */
    val progress: Float = 0f,
    /** The next episode of a show on the go, not one started. */
    val upNext: Boolean = false,
    /** The title drawn as a picture, when the server has one: shown whole on a round tile. */
    val logoUrl: String? = null,
) {
    /** Short enough for "Quick ones": an episode of about ten minutes or less. */
    val isQuick: Boolean get() = runtimeMinutes != null && runtimeMinutes in 1..QUICK_MINUTES

    companion object {
        const val QUICK_MINUTES = 12
    }
}

/** The pages on the rail: everything together, then one per section. */
enum class KidsPage {
    Home,
    Shows,
    Films,
    Songs,
    Stories,
    ;

    /** The section this page lists, or null for Home. */
    val section: KidsSection?
        get() = when (this) {
            Home -> null
            Shows -> KidsSection.Shows
            Films -> KidsSection.Films
            Songs -> KidsSection.Songs
            Stories -> KidsSection.Stories
        }

    /** Whether an item of [kind] belongs on this page. */
    fun holds(kind: ItemKind): Boolean = section == null || kind.section == section

    companion object {
        fun of(section: KidsSection): KidsPage = when (section) {
            KidsSection.Shows -> Shows
            KidsSection.Films -> Films
            KidsSection.Songs -> Songs
            KidsSection.Stories -> Stories
        }
    }
}

/** Rows Silo Kids makes itself, as opposed to rows that come from the Silo server. */
@Serializable
enum class KidsExtra {
    KeepWatching,
    Favourites,
    Quick,

    /** On Home: one row per section, leading to its page. */
    Shows,
    Films,
    Songs,
    Stories,
    ;

    val key: String get() = "kids:$name"

    /** The section a per-section row leads to. */
    val section: KidsSection?
        get() = when (this) {
            Shows -> KidsSection.Shows
            Films -> KidsSection.Films
            Songs -> KidsSection.Songs
            Stories -> KidsSection.Stories
            else -> null
        }

    companion object {
        fun forSection(section: KidsSection): KidsExtra = when (section) {
            KidsSection.Shows -> Shows
            KidsSection.Films -> Films
            KidsSection.Songs -> Songs
            KidsSection.Stories -> Stories
        }

        fun ofKey(key: String): KidsExtra? = entries.firstOrNull { it.key == key }
    }
}

/** How a row is drawn. */
enum class RowStyle {
    /** Big wide cards with a play button: keep watching. */
    Cards,

    /** Pictures with names underneath. */
    Tiles,
}

/** One row on a page. */
data class KidsRow(
    /** Stable across loads, so a grown-up's order and choices stick. */
    val key: String,
    /** The row's name when it comes from Silo; null for [extra] rows. */
    val title: String?,
    val extra: KidsExtra?,
    val style: RowStyle,
    val items: List<KidsItem>,
    /** For a Silo row: where to read its full list. Null library means a Home row. */
    val libraryId: Int? = null,
    val sectionId: String? = null,
) {
    val fromSilo: Boolean get() = extra == null

    fun info(): RowInfo = RowInfo(key = key, title = title.orEmpty(), extra = extra)

    companion object {
        fun homeKey(sectionId: String) = "silo:home:$sectionId"

        fun libraryKey(libraryId: Int, sectionId: String) = "silo:lib:$libraryId:$sectionId"
    }
}

/** A row as the grown-ups' list remembers it, even when it isn't loaded. */
@Serializable
data class RowInfo(
    val key: String,
    val title: String = "",
    val extra: KidsExtra? = null,
)

/** A grown-up's order and choices for one page's rows. */
@Serializable
data class RowLayout(
    /** Row keys in the order to show them. Rows not listed go last, in their own order. */
    val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    /** Every row seen on this page, so the grown-ups' list can show them all. */
    val known: List<RowInfo> = emptyList(),
) {
    /** [rows] in this order, without the hidden ones. */
    fun arrange(rows: List<KidsRow>): List<KidsRow> = sort(rows) { it.key }.filter { it.key !in hidden }

    /** Every known row in this order, hidden ones included: what the grown-ups' list shows. */
    fun knownInOrder(): List<RowInfo> = sort(known) { it.key }

    private fun <T> sort(items: List<T>, key: (T) -> String): List<T> {
        val rank = order.withIndex().associate { it.value to it.index }
        return items.withIndex()
            .sortedWith(compareBy({ rank[key(it.value)] ?: Int.MAX_VALUE }, { it.index }))
            .map { it.value }
    }

    /** Adds rows not seen before: switched on, after everything already placed. */
    fun remember(rows: List<RowInfo>): RowLayout {
        val knownKeys = known.associateBy { it.key }
        val fresh = rows.filter { it.key !in knownKeys }
        // A Silo row renamed on the server keeps its place under its new name.
        val renamed = rows.filter { row -> knownKeys[row.key]?.let { it != row } == true }.associateBy { it.key }
        if (fresh.isEmpty() && renamed.isEmpty()) return this
        val placed = order.toSet()
        return copy(
            order = order + fresh.map { it.key }.filter { it !in placed },
            known = known.map { renamed[it.key] ?: it } + fresh,
        )
    }

    fun withVisible(key: String, visible: Boolean): RowLayout =
        copy(hidden = if (visible) hidden - key else hidden + key)

    /** Moves [key] one place up or down among the known rows. */
    fun moved(key: String, up: Boolean): RowLayout {
        val keys = knownInOrder().map { it.key }.toMutableList()
        val from = keys.indexOf(key)
        val to = if (up) from - 1 else from + 1
        if (from < 0 || to !in keys.indices) return this
        keys.add(to, keys.removeAt(from))
        return copy(order = keys)
    }
}

/**
 * Which rows each page shows, and in what order, as a grown-up arranged them
 * on this tablet. Silo's own rows come from the server; a grown-up can only
 * hide and reorder them here, as in the phone app.
 */
class KidsRowsStore(private val prefs: SharedPreferences) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val serializer = MapSerializer(String.serializer(), RowLayout.serializer())
    private val state = MutableStateFlow(read())

    val layouts: StateFlow<Map<KidsPage, RowLayout>> = state.asStateFlow()

    fun layout(page: KidsPage): RowLayout = state.value[page] ?: RowLayout()

    fun remember(page: KidsPage, rows: List<RowInfo>) = change(page) { it.remember(rows) }

    fun setVisible(page: KidsPage, key: String, visible: Boolean) = change(page) { it.withVisible(key, visible) }

    fun move(page: KidsPage, key: String, up: Boolean) = change(page) { it.moved(key, up) }

    private fun change(page: KidsPage, change: (RowLayout) -> RowLayout) {
        val next = synchronized(this) {
            val current = state.value
            val before = current[page] ?: RowLayout()
            val after = change(before)
            if (after == before) return
            (current + (page to after)).also { state.value = it }
        }
        val stored = next.mapKeys { it.key.name }
        prefs.edit { putString(KEY, json.encodeToString(serializer, stored)) }
    }

    private fun read(): Map<KidsPage, RowLayout> {
        val stored = prefs.getString(KEY, null) ?: return emptyMap()
        val decoded = runCatching { json.decodeFromString(serializer, stored) }.getOrNull() ?: return emptyMap()
        return decoded.mapNotNull { (name, layout) -> KidsPage.entries.firstOrNull { it.name == name }?.let { it to layout } }.toMap()
    }

    private companion object {
        const val KEY = "rows"
    }
}

/**
 * The full lists behind the rows Silo Kids makes itself, kept while the app
 * runs so a row's own page and the "too long" screen can show them.
 */
class KidsRowCache {
    private val rows = MutableStateFlow<Map<String, List<KidsItem>>>(emptyMap())
    private val items = MutableStateFlow<Map<String, KidsItem>>(emptyMap())

    fun put(key: String, items: List<KidsItem>) = rows.update { it + (key to items) }

    fun get(key: String): List<KidsItem>? = rows.value[key]

    /** Holds the item whose page is opening, so the page has its name and picture before the server answers. */
    fun keep(item: KidsItem) = items.update { it + (item.id to item) }

    fun item(id: String): KidsItem? = items.value[id]

    private val art = MutableStateFlow<Map<String, Art>>(emptyMap())

    private data class Art(val wide: String?, val wideHash: String?, val logo: String?)

    /**
     * Remembers each item's wide picture and logo. Some lists the server
     * sends (favourites, A to Z, search) leave them out; [fill] puts them
     * back from wherever the same show or film turned up with them.
     */
    fun learn(items: Iterable<KidsItem>) {
        val found = items.filter { it.wideArtUrl != null || it.logoUrl != null }
        if (found.isEmpty()) return
        art.update { known ->
            known + found.map { item ->
                val before = known[item.id]
                item.id to Art(
                    wide = item.wideArtUrl ?: before?.wide,
                    wideHash = if (item.wideArtUrl != null) item.wideThumbhash else before?.wideHash,
                    logo = item.logoUrl ?: before?.logo,
                )
            }
        }
    }

    fun fill(item: KidsItem): KidsItem {
        if (item.wideArtUrl != null && item.logoUrl != null) return item
        val known = art.value[item.id] ?: return item
        return item.copy(
            wideArtUrl = item.wideArtUrl ?: known.wide,
            wideThumbhash = if (item.wideArtUrl != null) item.wideThumbhash else known.wideHash,
            logoUrl = item.logoUrl ?: known.logo,
        )
    }

    fun fill(items: List<KidsItem>): List<KidsItem> = items.map(::fill)
}

/** What this tablet has opened most, for the Favourites row. */
class KidsFavourites(private val prefs: SharedPreferences) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val serializer = kotlinx.serialization.builtins.ListSerializer(Opened.serializer())
    private val state = MutableStateFlow(read())

    @Serializable
    data class Opened(val item: KidsItem, val count: Int)

    /** Opened at least twice, most opened first. */
    fun mostOpened(): List<KidsItem> =
        state.value.filter { it.count >= OPENED_ENOUGH }.sortedByDescending { it.count }.map { it.item }

    fun opened(item: KidsItem) {
        // An episode counts towards its show: the show is what they love.
        val keep = if (item.kind == ItemKind.Episode && item.seriesId != null) {
            item.copy(id = item.seriesId, kind = ItemKind.Show, episodeNumber = null, progress = 0f, upNext = false)
        } else {
            item.copy(progress = 0f, upNext = false)
        }
        val next = synchronized(this) {
            val current = state.value
            val found = current.firstOrNull { it.item.id == keep.id }
            val updated = if (found == null) {
                current + Opened(keep, 1)
            } else {
                current.map { if (it.item.id == keep.id) Opened(keep, it.count + 1) else it }
            }
            updated.sortedByDescending { it.count }.take(MAX_REMEMBERED).also { state.value = it }
        }
        prefs.edit { putString(KEY, json.encodeToString(serializer, next)) }
    }

    private fun read(): List<Opened> {
        val stored = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching { json.decodeFromString(serializer, stored) }.getOrDefault(emptyList())
    }

    private companion object {
        const val KEY = "opened"
        const val OPENED_ENOUGH = 2
        const val MAX_REMEMBERED = 60
    }
}
