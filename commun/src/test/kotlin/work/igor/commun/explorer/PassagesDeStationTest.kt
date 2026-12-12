package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Test

/** 12 décembre : la fiche d'un arrêt ne montre que les passages de cet arrêt (la zone Navitia mêle métro et bus). */
class PassagesDeStationTest {
    private fun dep(mode: String, ligne: String, min: Int = 3) = Depart(mode, ligne, "#000000", "", "Direction $ligne", "", min, true, 0, "")
    private val zone = listOf(dep("Métro", "3", 3), dep("Bus", "94", 6), dep("Bus", "274", 9), dep("Bus", "275", 11), dep("Bus", "238", 12), dep("RER", "A", 4))
    private fun station(mode: String, vararg lignes: Pair<String, String>) =
        Station(PointGeo(48.9, 2.28), mode, "#000000", lignes.firstOrNull()?.second.orEmpty(), lignes.joinToString(" ") { it.second }, lignes.map { LigneDeStation(it.first, it.second, "#000000") })

    @Test fun `une station de metro ne montre que le metro`() {
        assertEquals(listOf("3"), Gares.pourStation(zone, station("subway", "subway" to "3")).map { it.ligne })
    }

    @Test fun `un arret de bus ne montre que ses lignes, pas celles de l'arret voisin`() {
        val s = station("bus", "bus" to "94", "bus" to "167", "bus" to "238", "bus" to "274")
        assertEquals(listOf("94", "274", "238"), Gares.pourStation(zone, s).map { it.ligne })
    }

    @Test fun `un arret de bus sans numero connu garde tous les bus`() {
        assertEquals(listOf("94", "274", "275", "238"), Gares.pourStation(zone, station("bus")).map { it.ligne })
    }

    @Test fun `les numeros se comparent sans prefixe ni casse`() {
        val d = listOf(dep("Métro", "M3"), dep("Tram", "T2"), dep("Tram", "T3a"))
        assertEquals(listOf("M3"), Gares.pourStation(d, station("subway", "subway" to "3")).map { it.ligne })
        assertEquals(listOf("T3a"), Gares.pourStation(d, station("tram", "tram" to "T3A")).map { it.ligne })
    }

    @Test fun `une gare garde ses trains, RER et Transilien`() {
        val d = zone + dep("Transilien", "L") + dep("TER", "") + dep("Grandes lignes", "")
        val s = station("rer", "rer" to "A", "transilien" to "L", "train" to "")
        assertEquals(listOf("A", "L", "", ""), Gares.pourStation(d, s).map { it.ligne })
    }

    @Test fun `relecture - un tram ecrit Tramway reste sur sa station`() {
        val d = listOf(dep("Tramway", "T2"), dep("Métro", "1"), dep("Bus", "4"))
        assertEquals(listOf("T2"), Gares.pourStation(d, station("tram", "tram" to "T2")).map { it.ligne })
    }

    @Test fun `relecture - les numeros se comparent par mode`() {
        // Métro 4 et bus 38 : le bus « 4 » voisin n'est pas celui de la station.
        val d = listOf(dep("Métro", "4"), dep("Bus", "4"), dep("Bus", "38"))
        assertEquals(listOf("4", "38"), Gares.pourStation(d, station("subway", "subway" to "4", "bus" to "38")).map { it.mode + it.ligne }.map { it.filter(Char::isDigit) })
        assertEquals(listOf("Métro", "Bus"), Gares.pourStation(d, station("subway", "subway" to "4", "bus" to "38")).map { it.mode })
    }

    @Test fun `sans station connue, ou sans aucun mode reconnu, rien n'est retire`() {
        assertEquals(zone, Gares.pourStation(zone, null))
        val inconnus = listOf(dep("Transport", "X"), dep("Câble", "Y"))
        assertEquals(inconnus, Gares.pourStation(inconnus, station("subway", "subway" to "3")))
    }
}

/** Croquis 108 : sous la fiche d'un arrêt, les autres arrêts à moins de 300 m. */
class CorrespondancesTest {
    private fun st(mode: String, refs: String, dLat: Double) = Station(PointGeo(48.9 + dLat, 2.28), mode, "#000000", refs, refs, emptyList())
    private val metro = st("subway", "3", 0.0)

    @Test fun `the nearest first, within 300 m, never the stop itself nor a twin`() {
        val bus = st("bus", "94 167", 0.00036)        // ~40 m
        val busFace = st("bus", "275", 0.0011)        // ~120 m
        val loin = st("rer", "L", 0.006)              // ~670 m
        val jumeau = st("subway", "3", 0.0002)        // l'autre quai du même métro
        val r = Gares.correspondances(metro, listOf(loin, busFace, metro, jumeau, bus))
        assertEquals(listOf("94 167", "275"), r.map { it.first.refs })
        assertEquals(40.0, r[0].second, 2.0)
    }

    @Test fun `relecture - two stops without line numbers are both offered`() {
        val s = st("subway", "1", 0.0)
        val r = Gares.correspondances(s, listOf(st("bus", "", 0.001), st("bus", "", 0.002)))
        assertEquals(2, r.size)
    }

    @Test fun `four at most`() {
        val autour = (1..9).map { st("bus", "$it", it * 0.0001) }
        assertEquals(4, Gares.correspondances(metro, autour).size)
    }
}
