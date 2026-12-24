package work.igor.voiture.ecrans.route

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.frise.Frise
import work.igor.voiture.ecrans.Jeu
import work.igor.voiture.ecrans.JeuRoute
import work.igor.voiture.ecrans.LueurAutoradio
import work.igor.voiture.ecrans.Onglet
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.Milieu
import java.time.ZoneOffset

/** Bleu vers la destination, violet vers une étape : la tuile, sa lueur, le tracé, la lueur du haut et la frise suivent la même règle. */
class CouleursTrajetAutoradioTest {
    private fun contraste(a: Color, b: Color): Float { val x = a.luminance(); val y = b.luminance(); return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f) }

    @Test fun `violet tant qu'une etape reste, bleu ensuite, ambre sans telephone`() {
        assertEquals(TeinteTuile.Etape, TeinteTuile.de(true, false, "arrow-right-top")); assertEquals(TeinteTuile.Arrivee, TeinteTuile.de(false, false, "arrow-right-top"))
        assertEquals(TeinteTuile.Degrade, TeinteTuile.de(true, true, "arrow-right-top"))
        // La manœuvre d'arrivée garde sa couleur, comme sur le téléphone.
        assertEquals(TeinteTuile.Arrivee, TeinteTuile.de(true, false, work.igor.commun.guidage.Pictos.ARRIVEE))
        fun lueur(etape: Boolean, etat: EtatColonne = EtatColonne.Guide, m: Milieu = Milieu.TrajetEnCours) = LueurAutoradio.couleur(Onglet.Route, false, m, etat, etape)
        assertEquals(CouleursRoute.etape, lueur(true)); assertEquals(CouleursRoute.arrivee, lueur(false)); assertEquals(Tons.or, lueur(true, EtatColonne.Degrade))
        // Le tracé : les teintes communes de CouleursTrajet, celles du croquis et d'Explorer.
        assertEquals(Color(0xFFB48CE0), TracesVirage.etape.vif); assertEquals(Color(0xFF8BEBFA), TracesVirage.arrivee.vif)
    }

    @Test fun `la trame decide, au moment ou elle change`() {
        val avec = JeuRoute.route(JeuRoute.GUIDEE); val sans = JeuRoute.route(JeuRoute.GUIDEE.copy(reste = JeuRoute.GUIDEE.reste!!.copy(etape = null), devant = emptyList()))
        assertNotNull(avec.guidage.etape); assertEquals(null, sans.guidage.etape)
        assertTrue(avec.frise!!.versEtape); assertTrue(!sans.frise!!.versEtape)
    }

    @Test fun `le pictogramme blanc se lit sur les trois tuiles`() {
        for (t in TeinteTuile.entries) { val milieu = androidx.compose.ui.graphics.lerp(t.haut, t.bas, 0.5f); assertTrue("$t : ${contraste(Color.White, milieu)}", contraste(Color.White, milieu) >= 3f) }
    }
}

/** Les points trop proches de la frise se regroupent, à la taille des nouvelles pastilles, dans les deux largeurs. */
class FriseSerreeTest {
    private val serres = listOf(
        PointDevant(SortePoint.Radar, 8_000, "Radar fixe 90"), PointDevant(SortePoint.Station, 8_050, "Station A", prix = 1.689), PointDevant(SortePoint.Bouchon, 8_100, "+6 min", long = 3_000, niveau = 2),
        PointDevant(SortePoint.Radar, 9_200, "Radar fixe 80"), PointDevant(SortePoint.Peage, 10_400, "péage"), PointDevant(SortePoint.Station, 11_500, "Station B", prix = 1.7),
        PointDevant(SortePoint.Radar, 13_000, "Radar fixe 110"), PointDevant(SortePoint.Etape, 15_100, "Boulangerie"), PointDevant(SortePoint.Station, 21_000, "Station C", prix = 1.7),
    )

    @Test fun `aucune pastille n'en chevauche une autre, aucun point ne se perd`() {
        for (largeur in listOf(1024, 1280)) {
            val piste = PlaceFrise.pisteDp(largeur)
            val v = Frise.vue(JeuRoute.GUIDEE.copy(devant = serres), Jeu.MAINTENANT, Jeu.MAINTENANT, 92.0, ZoneOffset.UTC, pisteDp = piste, groupeDp = PlaceFrise.GROUPE_DP)!!
            // Le radar, la station et le bouchon du même endroit ne font qu'un.
            val premier = v.groupes.first()
            assertTrue("$largeur : ${premier.points.size}", premier.points.size >= 3); assertTrue(!premier.seul); assertNotNull(premier.second)
            assertEquals(serres.size, v.groupes.sumOf { g -> g.points.count { it.sorte != work.igor.commun.guidage.frise.SorteFrise.Arrivee } })
            for ((a, b) in v.groupes.zipWithNext()) assertTrue("$largeur : ${(b.x - a.x) * piste} entre deux pastilles", (b.x - a.x) * piste >= PlaceFrise.RAYON + PlaceFrise.SECOND_DX + PlaceFrise.RAYON_SECOND)
        }
    }
}
