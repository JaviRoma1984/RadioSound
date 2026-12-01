package com.radiosound.app

import com.radiosound.app.data.Chip
import com.radiosound.app.data.Kind
import com.radiosound.app.data.Station
import com.radiosound.app.data.StationCatalog
import com.radiosound.app.data.StationList
import com.radiosound.app.data.normalizeText
import com.radiosound.app.playback.Items
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StationsTest {
    /** El catalogo real, tal cual va en la app. */
    private val catalog: List<Station> by lazy {
        StationCatalog.parse(File("src/main/assets/emisoras.json").readText(Charsets.UTF_8))
    }

    private fun station(id: String, name: String, kind: Kind = Kind.MUSICA, region: String = Station.NACIONAL) =
        Station(id, name, kind, region, "", listOf("https://x/$id"))

    @Test
    fun `el catalogo se lee y no esta vacio`() {
        assertTrue("hay pocas emisoras: ${catalog.size}", catalog.size >= 40)
    }

    @Test
    fun `los ids son unicos y sin caracteres raros`() {
        assertEquals(catalog.size, catalog.map { it.id }.toSet().size)
        catalog.forEach { assertTrue(it.id, it.id.all { c -> c.isLetterOrDigit() || c == '-' }) }
    }

    @Test
    fun `cada emisora tiene al menos una direccion y todas son http o https`() {
        catalog.forEach { s ->
            assertTrue("${s.id} sin direcciones", s.streams.isNotEmpty())
            s.streams.forEach { assertTrue("${s.id}: $it", it.startsWith("https://") || it.startsWith("http://")) }
        }
    }

    @Test
    fun `cada emisora tiene su logo`() {
        catalog.forEach { s ->
            val f = File("src/main/assets/logos/${s.id}.png")
            assertTrue("falta el logo de ${s.id}", f.exists() && f.length() > 1000)
        }
    }

    @Test
    fun `estan las emisoras mas conocidas`() {
        val nombres = catalog.map { it.name }
        listOf("Cadena SER", "COPE", "Onda Cero", "LOS40", "Cadena Dial", "Dial Latino", "Cadena 100", "Europa FM", "Kiss FM", "Hit FM", "Rock FM", "M80 Radio", "Melodía FM", "Radio Marca", "RAC1", "Catalunya Ràdio", "Canal Sur Radio")
            .forEach { assertTrue("falta $it", it in nombres) }
    }

    @Test
    fun `los tres tipos y las autonomicas tienen emisoras`() {
        Kind.entries.forEach { k -> assertTrue(k.name, catalog.any { it.kind == k }) }
        assertTrue(catalog.any { !it.national })
        assertTrue(catalog.any { it.national })
    }

    @Test
    fun `normalizar quita tildes y mayusculas`() {
        assertEquals("musica", normalizeText("  Música "))
        assertEquals("cataluna", normalizeText("Cataluña"))
    }

    @Test
    fun `las favoritas van a la cabeza por orden alfabetico y el resto en el orden del catalogo`() {
        val all = listOf(station("a", "Zeta"), station("b", "Beta"), station("c", "Gamma"), station("d", "Alfa"))
        val out = StationList.visible(all, setOf("c", "a"), Chip.TODAS, "").map { it.id }
        assertEquals(listOf("c", "a", "b", "d"), out) // Gamma, Zeta (alfabetico); luego Beta, Alfa como estaban
    }

    @Test
    fun `el filtro de favoritas solo deja las favoritas`() {
        val all = listOf(station("a", "A"), station("b", "B"))
        assertEquals(listOf("b"), StationList.visible(all, setOf("b"), Chip.FAVORITAS, "").map { it.id })
        assertTrue(StationList.visible(all, emptySet(), Chip.FAVORITAS, "").isEmpty())
    }

    @Test
    fun `los filtros por tipo y autonomicas`() {
        val all = listOf(
            station("n", "Noti", Kind.NOTICIAS),
            station("m", "Musi", Kind.MUSICA),
            station("d", "Depo", Kind.DEPORTES),
            station("c", "Cat", Kind.MUSICA, "Cataluña"),
        )
        fun ids(chip: Chip) = StationList.visible(all, emptySet(), chip, "").map { it.id }
        assertEquals(listOf("n"), ids(Chip.NOTICIAS))
        assertEquals(listOf("m", "c"), ids(Chip.MUSICA))
        assertEquals(listOf("d"), ids(Chip.DEPORTES))
        assertEquals(listOf("c"), ids(Chip.AUTONOMICAS))
        assertEquals(4, ids(Chip.TODAS).size)
    }

    @Test
    fun `la busqueda ignora tildes y mayusculas y mira tambien el ambito`() {
        assertEquals(listOf("melodia-fm"), StationList.visible(catalog, emptySet(), Chip.TODAS, "MELODIA").map { it.id })
        assertTrue(StationList.visible(catalog, emptySet(), Chip.TODAS, "cataluna").all { it.region == "Cataluña" })
        assertTrue(StationList.visible(catalog, emptySet(), Chip.TODAS, "zzzzz").isEmpty())
        // «dial» encuentra Cadena Dial y Dial Latino
        val dial = StationList.visible(catalog, emptySet(), Chip.TODAS, "dial").map { it.id }
        assertTrue("cadena-dial" in dial && "dial-latino" in dial)
    }

    @Test
    fun `los identificadores de emisora se leen y escriben bien`() {
        assertEquals("cope" to null, Items.parseStation(Items.stationId("cope")))
        assertEquals("cope" to "musica", Items.parseStation(Items.browseStationId("cope", "musica")))
        assertNull(Items.parseStation("song:3"))
        assertNull(Items.parseStation(null))
        assertEquals("favoritas", Items.parseCategory(Items.categoryId("favoritas")))
        assertNull(Items.parseCategory("station:x"))
    }

    @Test
    fun `la raiz de Android Auto tiene cuatro pestanas como mucho y todas las emisoras se alcanzan`() {
        for (favs in listOf(emptySet(), setOf("cope"))) {
            val keys = Items.rootCategoryKeys(favs)
            assertTrue("Android Auto solo admite 4 pestanas: $keys", keys.size <= 4)
            keys.forEach { assertNotNull("sin titulo: $it", Items.categoryTitle(it)) }
            val reachable = keys.flatMap { Items.stationsOfCategory(catalog, favs, it) }.map { it.id }.toSet()
            assertEquals("emisoras inalcanzables desde el coche", catalog.map { it.id }.toSet(), reachable)
        }
        assertEquals("favoritas", Items.rootCategoryKeys(setOf("cope")).first())
        assertEquals("todas", Items.rootCategoryKeys(emptySet()).first())
    }

    @Test
    fun `Noticias y deportes del coche incluye Radio Marca`() {
        val ids = Items.stationsOfCategory(catalog, emptySet(), "noticias").map { it.id }
        assertTrue("radio-marca" in ids && "cadena-ser" in ids && "los40" !in ids)
    }

    @Test
    fun `las categorias del coche salen del mismo filtro que la lista`() {
        val favs = setOf("cope")
        val fav = Items.stationsOfCategory(catalog, favs, "favoritas").map { it.id }
        assertEquals(listOf("cope"), fav)
        assertNotNull(Items.stationsOfCategory(catalog, favs, "todas").firstOrNull())
        assertEquals("cope", Items.stationsOfCategory(catalog, favs, "todas").first().id) // la favorita, a la cabeza
    }
}
