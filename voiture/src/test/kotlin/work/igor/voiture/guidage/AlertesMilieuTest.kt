package work.igor.voiture.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.VirageTrame

class AlertesMilieuTest {
    private val t = 1_796_480_000_000
    private fun alerte(m: Int, sorte: String = "accident", autre: Int? = null) =
        PointDevant(SortePoint.Alerte, m, "Accident", sorte = sorte, id = "a1", detail = "voie de droite fermée", a = t - 4 * 60_000, retardMin = 14, autreMin = autre)
    private val aire = PointDevant(SortePoint.Aire, 12_000, "Aire des Tilleuls", prix = 1.789, lat = 48.1, lon = 2.1, restos = 2, cafe = "h24", toilettes = true, autoroute = true)
    private fun trame(vararg p: PointDevant, virage: Int = 3_000) = TrameGuidage(seq = 1, a = t, guide = true, devant = p.toList(), virage = VirageTrame("arrow-right-top", virage, "Tournez à droite"))

    @Test fun `un accident prend le milieu a l'approche, la distance avance avec la voiture`() {
        val a = AlertesMilieu()
        assertNull(a.vue(trame(alerte(5_000)), t, t, 108.0))
        val v = (a.vue(trame(alerte(1_830)), t, t + 1_000, 108.0) as Milieu.Alerte).vue
        assertEquals("Accident dans 1,8 km", v.titre)
        assertEquals("voie de droite fermée · signalé il y a 4 min", v.detail)
        assertEquals("+14 min", v.retard); assertNull(v.autre)
        assertNull("des travaux restent dans la frise", a.vue(trame(alerte(900, "travaux")), t, t, 108.0))
        assertNull("un virage tout près passe avant", a.vue(trame(alerte(900), virage = 300), t, t, 108.0))
        a.ferme(v.id)
        assertNull("« Continuer » : fermée pour de bon", a.vue(trame(alerte(900)), t, t, 108.0))
        assertNull(a.vue(null, t, t, 108.0)); assertNull("une coupure ne la fait pas revenir", a.vue(trame(alerte(900)), t, t, 108.0))
    }

    @Test fun `un detour propose se montre tout de suite, 45 s, puis a l'approche`() {
        val a = AlertesMilieu()
        assertEquals("+5 min", (a.vue(trame(alerte(20_000, autre = 5)), t, t, 108.0) as Milieu.Alerte).vue.autre)
        assertNull(a.vue(trame(alerte(18_500, autre = 5)), t + 46_000, t + 46_000, 108.0))
        assertTrue(a.vue(trame(alerte(1_700, autre = 5)), t + 600_000, t + 600_000, 108.0) is Milieu.Alerte)
    }

    @Test fun `une aire ne vient que touchee dans la frise`() {
        val a = AlertesMilieu()
        assertNull(a.vue(trame(aire), t, t, 108.0))
        assertFalse(a.touche("s|Total", t))
        assertTrue(a.touche("a|Aire des Tilleuls", t))
        val v = (a.vue(trame(aire), t, t, 108.0) as Milieu.Aire).vue
        assertEquals("dans 12 km · sans sortir de l'autoroute", v.detail)
        assertEquals(listOf("1,789 € gazole", "2 restaurants", "24 h/24 café", "sur place toilettes"), v.cases.map { "${it.valeur} ${it.nom}" })
        assertNull(a.vue(trame(aire), t + 21_000, t + 21_000, 108.0))
        a.touche("a|Aire des Tilleuls", t + 30_000); a.touche("a|Aire des Tilleuls", t + 31_000)
        assertNull("touchée deux fois : fermée", a.vue(trame(aire), t + 31_000, t + 31_000, 108.0))
    }

    @Test fun `deux aires du meme nom s'ouvrent chacune`() {
        val a = AlertesMilieu(); val tr = trame(aire, aire.copy(m = 20_000))
        a.touche("a|Aire des Tilleuls'", t)
        assertEquals("dans 20 km · sans sortir de l'autoroute", (a.vue(tr, t, t, 108.0) as Milieu.Aire).vue.detail)
    }

    @Test fun `le milieu - le radar avant l'alerte, l'alerte laisse la place tout de suite`() {
        val m = VueMilieu()
        m.mesure(MesuresMoteur(100.0), t)
        fun vue(tr: TrameGuidage, a: Long) = m.vue(EntreeMilieu(a, tr, a)).milieu
        assertTrue(vue(trame(alerte(900)), t) is Milieu.Alerte)
        assertTrue(vue(trame(alerte(900)).copy(radar = work.igor.commun.guidage.RadarTrame(300, "Radar fixe", 90, false)), t + 1_000) is Milieu.Radar)
        assertTrue(vue(trame(alerte(800)), t + 2_000) is Milieu.Alerte)
        m.alertes.ferme("i|a1")
        assertEquals(Milieu.TrajetEnCours, vue(trame(alerte(700)), t + 3_000))
    }
}
