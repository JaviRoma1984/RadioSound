package com.radiosound.app.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import com.radiosound.app.art.LogoProvider
import com.radiosound.app.data.Chip
import com.radiosound.app.data.Kind
import com.radiosound.app.data.Station
import com.radiosound.app.data.StationList

/**
 * Elementos de Media3. Una emisora que suena es «station:<id>». En el arbol de Android Auto cada emisora lleva
 * ademas la categoria de la que sale, «station:<id>@<categoria>»: al elegirla suena esa emisora y su categoria
 * queda como lista (siguiente / anterior pasan de emisora en emisora).
 */
object Items {
    const val ROOT_ID = "root"

    /** Una categoria del arbol del coche: que emisoras entran y como se llama. */
    private class Category(val key: String, val title: String, val matches: (Station, Set<String>) -> Boolean)

    private val categories = listOf(
        Category("favoritas", "Favoritas") { s, favs -> s.id in favs },
        Category("todas", "Todas las emisoras") { _, _ -> true },
        Category("noticias", "Noticias y deportes") { s, _ -> s.kind != Kind.MUSICA },
        Category("musica", "Música") { s, _ -> s.kind == Kind.MUSICA },
        Category("autonomicas", "Autonómicas") { s, _ -> !s.national },
    )

    /**
     * Las pestañas de la raiz. Android Auto solo muestra CUATRO: la primera es «Favoritas» si hay alguna (si no, «Todas las
     * emisoras») y las otras tres son «Noticias y deportes», «Música» y «Autonómicas»: asi cada emisora es alcanzable.
     */
    fun rootCategoryKeys(favs: Set<String>): List<String> =
        listOf(if (favs.isNotEmpty()) "favoritas" else "todas", "noticias", "musica", "autonomicas")

    fun categoryTitle(key: String): String? = categories.firstOrNull { it.key == key }?.title

    fun stationId(id: String) = "station:$id"
    fun browseStationId(id: String, cat: String) = "station:$id@$cat"

    /** («id», categoria o null) de un identificador de emisora; null si no lo es. */
    fun parseStation(mediaId: String?): Pair<String, String?>? {
        if (mediaId == null || !mediaId.startsWith("station:")) return null
        val rest = mediaId.substring(8)
        val at = rest.indexOf('@')
        return if (at < 0) rest to null else rest.substring(0, at) to rest.substring(at + 1)
    }

    fun categoryId(key: String) = "cat:$key"
    fun parseCategory(mediaId: String?): String? = mediaId?.takeIf { it.startsWith("cat:") }?.substring(4)

    /** Las emisoras de una categoria, con las favoritas a la cabeza (igual que la lista de la app). */
    fun stationsOfCategory(all: List<Station>, favs: Set<String>, key: String): List<Station> {
        val cat = categories.firstOrNull { it.key == key }
        val inCategory = if (cat == null) all else all.filter { cat.matches(it, favs) }
        return StationList.visible(inCategory, favs, Chip.TODAS, "")
    }

    fun root(): MediaItem = MediaItem.Builder()
        .setMediaId(ROOT_ID)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("RadioSound")
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build(),
        )
        .build()

    fun category(key: String, title: String): MediaItem = MediaItem.Builder()
        .setMediaId(categoryId(key))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS)
                .build(),
        )
        .build()

    /** La emisora lista para sonar con su direccion numero [streamIndex] (la 0 es la preferida). */
    fun station(context: Context, s: Station, streamIndex: Int = 0, category: String? = null): MediaItem {
        val url = s.streams[streamIndex.coerceIn(0, s.streams.lastIndex)]
        val b = MediaItem.Builder()
            .setMediaId(if (category == null) stationId(s.id) else browseStationId(s.id, category))
            .setUri(url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(s.name)
                    .setSubtitle(s.subtitle)
                    .setArtworkUri(LogoProvider.uriFor(context, s.id))
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                    .build(),
            )
        // HLS: se dice el tipo porque la direccion no siempre lo deja claro.
        if (url.contains(".m3u8")) b.setMimeType(MimeTypes.APPLICATION_M3U8)
        return b.build()
    }

    /** Hijos de un nodo del arbol de Android Auto. */
    fun children(context: Context, all: List<Station>, parentId: String, favs: Set<String>): List<MediaItem>? {
        if (parentId == ROOT_ID) return rootCategoryKeys(favs).map { category(it, categoryTitle(it).orEmpty()) }
        val key = parseCategory(parentId) ?: return null
        return stationsOfCategory(all, favs, key).map { station(context, it, 0, key) }
    }

    fun item(context: Context, all: List<Station>, mediaId: String): MediaItem? {
        if (mediaId == ROOT_ID) return root()
        parseCategory(mediaId)?.let { key -> return categoryTitle(key)?.let { category(key, it) } }
        parseStation(mediaId)?.let { (id, cat) -> return all.firstOrNull { it.id == id }?.let { station(context, it, 0, cat) } }
        return null
    }
}
