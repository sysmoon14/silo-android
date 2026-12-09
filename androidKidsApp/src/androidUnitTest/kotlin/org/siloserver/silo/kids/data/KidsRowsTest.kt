package org.siloserver.silo.kids.data

import org.siloserver.silo.kids.ui.home.KidsRowBuilder
import kotlin.test.Test
import kotlin.test.assertEquals

class KidsRowsTest {
    private fun row(key: String) = KidsRow(key = key, title = key, extra = null, style = RowStyle.Tiles, items = emptyList())

    private fun info(key: String) = RowInfo(key = key, title = key)

    @Test
    fun rowsKeepTheServersOrderUntilAGrownUpMovesThem() {
        val rows = listOf(row("a"), row("b"), row("c"))
        val layout = RowLayout().remember(rows.map { it.info() })
        assertEquals(listOf("a", "b", "c"), layout.arrange(rows).map { it.key })

        val moved = layout.moved("c", up = true).moved("c", up = true)
        assertEquals(listOf("c", "a", "b"), moved.arrange(rows).map { it.key })
    }

    @Test
    fun aNewSiloRowIsAddedAtTheBottomSwitchedOn() {
        val layout = RowLayout().remember(listOf(info("a"), info("b"))).moved("b", up = true)
        // The server adds "n" between them; on the tablet it goes last.
        val withNew = layout.remember(listOf(info("a"), info("n"), info("b")))
        val rows = listOf(row("a"), row("n"), row("b"))
        assertEquals(listOf("b", "a", "n"), withNew.arrange(rows).map { it.key })
        assertEquals(listOf("b", "a", "n"), withNew.knownInOrder().map { it.key })
    }

    @Test
    fun aHiddenRowStaysInTheGrownUpsListButNotOnHome() {
        val layout = RowLayout().remember(listOf(info("a"), info("b"))).withVisible("a", visible = false)
        assertEquals(listOf("b"), layout.arrange(listOf(row("a"), row("b"))).map { it.key })
        assertEquals(listOf("a", "b"), layout.knownInOrder().map { it.key })
    }

    @Test
    fun aRenamedSiloRowKeepsItsPlace() {
        val layout = RowLayout().remember(listOf(info("a"), info("b"))).moved("b", up = true)
        val renamed = layout.remember(listOf(RowInfo("a", "New name"), info("b")))
        assertEquals(listOf("b", "a"), renamed.knownInOrder().map { it.key })
        assertEquals("New name", renamed.knownInOrder().last().title)
    }

    @Test
    fun aSectionPageHasOnlyItsOwnKindAndHomeHasARowPerSection() {
        val show = KidsItem("s1", ItemKind.Show, "Bluey", null, null, runtimeMinutes = 7)
        val film = KidsItem("f1", ItemKind.Film, "Frozen", null, null, runtimeMinutes = 102)
        val episode = KidsItem("e1", ItemKind.Episode, "Bluey", null, null, seriesId = "s1", episodeNumber = 3)
        val all = mapOf(KidsSection.Shows to listOf(show), KidsSection.Films to listOf(film))
        val builder = KidsRowBuilder(KidsSettings())

        val home = builder.build(KidsPage.Home, listOf(episode), emptyList(), emptyList(), all)
        assertEquals(
            listOf(KidsExtra.KeepWatching.key, KidsExtra.Quick.key, KidsExtra.Shows.key, KidsExtra.Films.key),
            home.map { it.key },
        )

        val films = builder.build(KidsPage.Films, listOf(episode), listOf(show, film), emptyList(), all)
        assertEquals(listOf(KidsExtra.Favourites.key), films.map { it.key })
        assertEquals(listOf("f1"), films.single().items.map { it.id })
    }

    @Test
    fun filmsSwitchedOffLeaveNoFilmRows() {
        val film = KidsItem("f1", ItemKind.Film, "Short film", null, null, runtimeMinutes = 8)
        val rows = KidsRowBuilder(KidsSettings(showFilms = false))
            .build(KidsPage.Home, emptyList(), listOf(film), emptyList(), mapOf(KidsSection.Films to listOf(film)))
        assertEquals(emptyList(), rows)
    }
}
