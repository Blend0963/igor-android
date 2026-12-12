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

    @Test fun `sans station connue, ou sans aucun mode reconnu, rien n'est retire`() {
        assertEquals(zone, Gares.pourStation(zone, null))
        val inconnus = listOf(dep("Transport", "X"), dep("Navette", "Y"))
        assertEquals(inconnus, Gares.pourStation(inconnus, station("subway", "subway" to "3")))
    }
}
