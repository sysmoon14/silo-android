package org.siloserver.silo.kids.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.siloserver.silo.model.catalog.ItemDetail
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.network.SiloOkHttp
import org.siloserver.silo.playback.trickplay.TrickplayManifest
import org.siloserver.silo.playback.trickplay.TrickplayManifestSource
import org.siloserver.silo.playback.trickplay.TrickplayTarget
import java.io.IOException

/** One picture to look at, and its shape, width over height. */
data class KidsPicture(val url: String, val thumbhash: String?, val aspect: Float)

/** What an item's own page shows before it plays. */
data class KidsInfo(
    val id: String,
    val kind: ItemKind,
    val title: String,
    /** The show an episode belongs to. */
    val showTitle: String? = null,
    val episodeNumber: Int? = null,
    val overview: String? = null,
    val runtimeMinutes: Int? = null,
    /** The title drawn as a picture, when the server has one. */
    val logoUrl: String? = null,
    /** The big picture behind the page. */
    val backdrop: KidsPicture? = null,
    /** The tall (or square) cover. */
    val cover: KidsPicture? = null,
    /** Everything worth a look, the backdrop and cover first. */
    val pictures: List<KidsPicture> = emptyList(),
    /** Where film stills come from: the file and how long it runs. */
    val stillsFrom: TrickplayTarget? = null,
)

/** Turns a server item into its page, gathering every picture the server has for it. */
internal fun ItemDetail.toInfo(kind: ItemKind): KidsInfo {
    val coverAspect = if (kind == ItemKind.Story || kind == ItemKind.Song) 1f else 2f / 3f
    val wide = 16f / 9f
    val backdrop = picture(backdropUrl, backdropThumbhash, wide) ?: picture(seriesBackdropUrl, seriesBackdropThumbhash, wide)
    val cover = picture(posterUrl, posterThumbhash, if (posterIsEpisodeStill == true) wide else coverAspect)
        ?: picture(seasonPosterUrl, seasonPosterThumbhash, 2f / 3f)
        ?: picture(seriesPosterUrl, seriesPosterThumbhash, 2f / 3f)
    val chapters = versions.firstOrNull()?.chapters.orEmpty()
        .mapNotNull { picture(it.thumbnailUrl, it.thumbnailThumbhash, wide) }
    val extras = extras.orEmpty().mapNotNull { picture(it.stillUrl, it.stillThumbhash, wide) }
    val more = listOfNotNull(
        picture(seriesBackdropUrl, seriesBackdropThumbhash, wide),
        picture(seasonPosterUrl, seasonPosterThumbhash, 2f / 3f),
        picture(seriesPosterUrl, seriesPosterThumbhash, 2f / 3f),
    )
    val pictures = (listOfNotNull(backdrop, cover) + chapters.take(MAX_CHAPTER_PICTURES) + extras + more).distinctBy { it.url }
    val version = versions.firstOrNull()
    val watchable = kind == ItemKind.Film || kind == ItemKind.Episode
    return KidsInfo(
        id = contentId,
        kind = kind,
        title = title,
        showTitle = seriesTitle?.takeIf { kind == ItemKind.Episode },
        episodeNumber = episodeNumber?.takeIf { kind == ItemKind.Episode },
        overview = (overview ?: tagline)?.trim()?.takeIf { it.isNotEmpty() },
        runtimeMinutes = runtime.takeIf { it > 0 } ?: version?.duration?.takeIf { it > 0 }?.let { (it / 60).toInt() },
        logoUrl = logoUrl?.takeIf { it.isNotBlank() && kind == ItemKind.Film },
        backdrop = backdrop,
        cover = cover,
        pictures = pictures,
        // Stills are cut from the seek-bar previews; chapters with their own pictures make them unneeded.
        stillsFrom = version?.takeIf { watchable && chapters.size < MAX_CHAPTER_PICTURES / 2 }
            ?.let { TrickplayTarget(contentId, it.fileId) },
    )
}

private fun picture(url: String?, thumbhash: String?, aspect: Float): KidsPicture? =
    url?.takeIf { it.isNotBlank() }?.let { KidsPicture(it, thumbhash, aspect) }

private const val MAX_CHAPTER_PICTURES = 16

/**
 * Pictures from inside a film or episode, cut from the seek-bar previews the
 * server makes for it: a dozen moments spread through it, missing the opening
 * and the credits. Nothing when the server has no previews for the file.
 */
class KidsStills(private val manifests: TrickplayManifestSource) {
    suspend fun stills(target: TrickplayTarget, count: Int = STILLS): List<ImageBitmap> {
        val manifest = (manifests.manifest(target) as? ApiResult.Success)?.data ?: return emptyList()
        val perSheet = manifest.columns * manifest.rows
        val wanted = momentsIn(manifest.count, count).groupBy { it / perSheet }
        val stills = mutableListOf<ImageBitmap>()
        for ((sheet, indices) in wanted.toSortedMap()) {
            val bytes = manifest.sheetUrls.getOrNull(sheet)?.let { download(it) } ?: continue
            stills += cut(bytes, indices, manifest)
        }
        return stills
    }

    private suspend fun download(url: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            // The sheet URL carries its own authorization: no Silo credentials go with it.
            SiloOkHttp.imageClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
                val body = response.body?.takeIf { response.isSuccessful && it.contentLength() <= MAX_SHEET_BYTES }
                val source = body?.source() ?: return@use null
                if (source.request(MAX_SHEET_BYTES + 1)) null else source.readByteArray()
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private suspend fun cut(sheet: ByteArray, indices: List<Int>, manifest: TrickplayManifest): List<ImageBitmap> =
        withContext(Dispatchers.Default) {
            val region = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    BitmapRegionDecoder.newInstance(sheet, 0, sheet.size)
                } else {
                    @Suppress("DEPRECATION")
                    BitmapRegionDecoder.newInstance(sheet, 0, sheet.size, false)
                }
            }.getOrNull() ?: return@withContext emptyList()
            try {
                // A sheet is laid out at the manifest's size; scale the cut when the image is not.
                val scale = region.width.toDouble() / (manifest.columns * manifest.thumbnailWidth)
                val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                indices.mapNotNull { index ->
                    val tile = manifest.tileAt((index + 0.5) * manifest.intervalMs / 1000.0) ?: return@mapNotNull null
                    val rect = Rect(
                        (tile.x * scale).toInt(),
                        (tile.y * scale).toInt(),
                        ((tile.x + tile.width) * scale).toInt().coerceAtMost(region.width),
                        ((tile.y + tile.height) * scale).toInt().coerceAtMost(region.height),
                    )
                    if (rect.isEmpty) null else runCatching { region.decodeRegion(rect, options) }.getOrNull()?.asImageBitmap()
                }
            } finally {
                region.recycle()
            }
        }

    companion object {
        private const val STILLS = 12
        private const val MAX_SHEET_BYTES = 16L * 1024 * 1024

        /** [count] thumbnail indices spread evenly from a tenth of the way in to just before the credits. */
        fun momentsIn(total: Int, count: Int): List<Int> {
            if (total <= 0 || count <= 0) return emptyList()
            val first = total / 10
            val last = (total * 85 / 100).coerceAtLeast(first)
            if (count == 1 || last == first) return listOf(first)
            return (0 until count).map { first + (last - first) * it / (count - 1) }.distinct()
        }
    }
}
