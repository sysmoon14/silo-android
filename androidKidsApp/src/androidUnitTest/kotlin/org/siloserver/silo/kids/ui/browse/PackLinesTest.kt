package org.siloserver.silo.kids.ui.browse

import androidx.compose.ui.unit.dp
import org.siloserver.silo.kids.data.ItemKind
import org.siloserver.silo.kids.data.KidsItem
import kotlin.test.Test
import kotlin.test.assertEquals

class PackLinesTest {
    private fun item(id: String, kind: ItemKind) = KidsItem(id, kind, id, artUrl = null, thumbhash = null)

    @Test
    fun eachLineTakesAsManyPicturesAsFitInOrder() {
        // At 90dp tall: posters are 60 wide, squares 90, episodes 160.
        val items = listOf(
            item("p1", ItemKind.Film), item("p2", ItemKind.Show), item("e1", ItemKind.Episode),
            item("s1", ItemKind.Song), item("p3", ItemKind.Film),
        )
        val lines = packLines(items, width = 300.dp, height = 90.dp, gap = 10.dp)
        assertEquals(listOf(listOf("p1", "p2", "e1"), listOf("s1", "p3")), lines.map { line -> line.map { it.id } })
    }

    @Test
    fun aPictureWiderThanTheLineStillGetsALine() {
        val lines = packLines(listOf(item("e1", ItemKind.Episode), item("e2", ItemKind.Episode)), width = 100.dp, height = 90.dp, gap = 10.dp)
        assertEquals(2, lines.size)
    }
}
