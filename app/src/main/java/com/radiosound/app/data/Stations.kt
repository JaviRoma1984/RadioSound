package com.radiosound.app.data

import android.content.Context
import org.json.JSONObject
import java.text.Normalizer

/** Tipo de emisora (los filtros «Noticias», «Música» y «Deportes» de la lista). */
enum class Kind(val key: String, val label: String) {
    NOTICIAS("noticias", "Noticias"),
    MUSICA("musica", "Música"),
    DEPORTES("deportes", "Deportes");

    companion object {
        fun of(key: String): Kind = entries.firstOrNull { it.key == key } ?: MUSICA
    }
}

/**
 * Una emisora. [id] es también el nombre de su logo (assets/logos/<id>.png).
 * [streams]: direcciones de emision por orden de preferencia; si una falla se prueba la siguiente.
 */
data class Station(
    val id: String,
    val name: String,
    val kind: Kind,
    val region: String,
    val web: String,
    val streams: List<String>,
) {
    val national: Boolean get() = region == NACIONAL

    /** «Cataluña · Música». */
    val subtitle: String get() = "$region · ${kind.label}"

    /** Letras para el logo de reserva si faltara la imagen. */
    val initials: String
        get() = name.split(' ', '-').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

    companion object {
        const val NACIONAL = "Nacional"
    }
}

/** El catalogo de emisoras, leido de assets/emisoras.json. */
object StationCatalog {
    fun parse(json: String): List<Station> {
        val arr = JSONObject(json).getJSONArray("emisoras")
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val streams = o.getJSONArray("streams")
            Station(
                id = o.getString("id"),
                name = o.getString("nombre"),
                kind = Kind.of(o.optString("tipo")),
                region = o.optString("ambito", Station.NACIONAL),
                web = o.optString("web"),
                streams = List(streams.length()) { streams.getString(it) },
            )
        }
    }

    @Volatile
    private var cached: List<Station>? = null

    fun get(context: Context): List<Station> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val text = context.applicationContext.assets.open("emisoras.json").use { it.readBytes().toString(Charsets.UTF_8) }
            return parse(text).also { cached = it }
        }
    }

    fun byId(context: Context, id: String?): Station? = if (id == null) null else get(context).firstOrNull { it.id == id }
}

/** Filtros de la lista de emisoras. */
enum class Chip(val label: String) {
    TODAS("Todas"),
    FAVORITAS("Favoritas"),
    NOTICIAS("Noticias"),
    MUSICA("Música"),
    DEPORTES("Deportes"),
    AUTONOMICAS("Autonómicas"),
}

/** Quita mayusculas y tildes: «Música» se encuentra buscando «musica». */
fun normalizeText(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase().trim()

object StationList {
    /** ¿Entra la emisora en este filtro? */
    fun matches(s: Station, chip: Chip, favs: Set<String>): Boolean = when (chip) {
        Chip.TODAS -> true
        Chip.FAVORITAS -> s.id in favs
        Chip.NOTICIAS -> s.kind == Kind.NOTICIAS
        Chip.MUSICA -> s.kind == Kind.MUSICA
        Chip.DEPORTES -> s.kind == Kind.DEPORTES
        Chip.AUTONOMICAS -> !s.national
    }

    /**
     * Lo que se ve en la lista. Las favoritas van a la cabeza, por orden alfabetico; el resto, en el orden del
     * catalogo (las mas conocidas primero). [query] busca en el nombre y en el ambito, sin tildes ni mayusculas.
     */
    fun visible(all: List<Station>, favs: Set<String>, chip: Chip, query: String): List<Station> {
        val q = normalizeText(query)
        val filtered = all.filter { s ->
            matches(s, chip, favs) && (q.isEmpty() || normalizeText(s.name).contains(q) || normalizeText(s.region).contains(q))
        }
        val (fav, rest) = filtered.partition { it.id in favs }
        return fav.sortedBy { normalizeText(it.name) } + rest
    }
}
