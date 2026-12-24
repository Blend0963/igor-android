package work.igor.theme

import androidx.compose.animation.VectorConverter
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.theme.LueursFond

/** Croquis 177 : les lueurs du fond ne changent qu'en fondu, et rien ne se montre sans information. */
class LueursTest {
    private val ambre = LueursFond.maison(true, 3, false, false, false).haut!!.voulue()
    private val violet = LueursFond.maison(true, 0, true, false, false).bas!!.voulue()
    private val rouge = LueursFond.maison(true, 0, false, false, true).haut!!.voulue()

    /** La couleur peinte à [ms] du début du fondu de [enCours] vers [voulue]. */
    private fun fondu(enCours: Color, voulue: LueurVoulue?, ms: Int): Color {
        val (depart, arrivee) = departEtArrivee(enCours, voulue)
        return TargetBasedAnimation(fonduLueur(voulue?.dureeMs ?: LueursFond.FONDU_MS), Color.VectorConverter(ColorSpaces.Srgb), depart, arrivee)
            .getValueFromNanos(ms * 1_000_000L)
    }
    private fun proche(a: Float, b: Float) = assertEquals(a, b, 0.004f)

    @Test fun `sans information, le fond est nu`() {
        assertEquals(0f, Lueurs.AUCUNE.haut.teinte.alpha); assertEquals(0f, Lueurs.AUCUNE.bas.teinte.alpha)
        assertEquals(0f, EtatFondVivant().lueurs().haut.teinte.alpha)   // à l'ouverture : rien, la lueur montera
    }

    @Test fun `l'intensite module la force d'une lueur, bornee entre 0 et 1`() {
        val c = Color(0x80B9762A)
        proche(c.alpha, Lueur(c).teinte.alpha); proche(c.alpha / 2, Lueur(c, 0.5f).teinte.alpha)
        assertEquals(0f, Lueur(c, -1f).teinte.alpha); proche(c.alpha, Lueur(c, 3f).teinte.alpha)
    }

    @Test fun `aucun changement n'est instantane, a l'instant zero la lueur est encore l'ancienne`() {
        val cas = listOf(Color.Transparent to ambre, ambre.couleur to null, ambre.couleur to rouge, violet.couleur to ambre,
            rouge.couleur to null, Color.Transparent to rouge, ambre.couleur.copy(alpha = 0.1f) to violet)
        for ((avant, apres) in cas) {
            val t0 = fondu(avant, apres, 0)
            proche(avant.alpha, t0.alpha)
            if (avant.alpha > 0f) { proche(avant.red, t0.red); proche(avant.green, t0.green); proche(avant.blue, t0.blue) }
            // À mi-chemin : ni l'ancienne ni la nouvelle ; à la fin : la nouvelle.
            val duree = apres?.dureeMs ?: 2_000
            val mi = fondu(avant, apres, duree / 4).alpha; val fin = fondu(avant, apres, duree)
            val cible = apres?.couleur?.alpha ?: 0f
            if (avant.alpha != cible) assertTrue("à mi-chemin", mi > minOf(avant.alpha, cible) && mi < maxOf(avant.alpha, cible))
            proche(cible, fin.alpha)
        }
    }

    @Test fun `une lueur qui nait part de sa teinte, une lueur qui s'eteint la garde`() {
        // Naître : pas de passage par le noir ni par une autre couleur.
        val naissance = fondu(Color.Transparent, ambre, 500)
        proche(ambre.couleur.red, naissance.red); proche(ambre.couleur.blue, naissance.blue)
        val extinction = fondu(violet.couleur, null, 1_000)
        proche(violet.couleur.red, extinction.red); proche(violet.couleur.blue, extinction.blue)
        assertTrue(extinction.alpha > 0f && extinction.alpha < violet.couleur.alpha)
    }

    @Test fun `deux changements rapproches, le fondu repart de la valeur en cours`() {
        // L'ambre monte ; à 300 ms une alerte arrive : le rouge part de la force atteinte, pas de zéro ni du plein ambre.
        val enCours = fondu(Color.Transparent, ambre, 300)
        proche(enCours.alpha, fondu(enCours, rouge, 0).alpha)
        // Puis l'alerte cesse aussitôt : on repart encore de là où l'on est.
        val enAlerte = fondu(enCours, rouge, 200)
        proche(enAlerte.alpha, fondu(enAlerte, null, 0).alpha)
    }

    @Test fun `2 s pour tout, 0,6 s pour l'arrivee d'une alerte, 2 s pour son depart`() {
        assertEquals(2_000, ambre.dureeMs); assertEquals(2_000, violet.dureeMs); assertEquals(600, rouge.dureeMs)
        proche(rouge.couleur.alpha, fondu(Color.Transparent, rouge, 600).alpha)
        assertTrue(fondu(rouge.couleur, null, 600).alpha > 0.02f)          // à 0,6 s, elle n'est pas encore partie
        proche(0f, fondu(rouge.couleur, null, 2_000).alpha)
        assertTrue(fondu(Color.Transparent, ambre, 600).alpha < ambre.couleur.alpha - 0.02f)
    }

    @Test fun `la place des lueurs suit l'ecran`() {
        assertEquals(PlaceLueurs.TELEPHONE, PlaceLueurs.de(false, 1080f, 2364f))
        assertEquals(PlaceLueurs.TABLETTE, PlaceLueurs.de(false, 2560f, 1600f))
        assertEquals(PlaceLueurs.AUTORADIO, PlaceLueurs.de(true, 1024f, 600f))
    }

    @Test fun `la planche de l'autoradio suit l'ecran`() {
        assertEquals(1280f to 720f, PlancheAutoradio.taille(853.3f, 480f))
        assertEquals(1190f to 698f, PlancheAutoradio.taille(1024f, 600f))
        assertEquals(480f / 720f, PlancheAutoradio.echelle(853.3f, 480f), 0.001f)
        assertEquals(600f / 698f, PlancheAutoradio.echelle(1024f, 600f), 0.001f)
    }

    @Test fun `une couleur au milieu, deux de chaque cote, trois partout et moins fortes`() {
        fun v(vararg c: Long) = LueursFond.maison(true, 3, false, false, false, c.toList()).haut!!.voulue()
        v(0xFF0000FFL).let { assertEquals(0f, it.milieu!!.couleur.red, 0f); assertEquals(null, it.gauche); assertEquals(null, it.droite) }
        v(0xFFFF0000L, 0xFF0000FFL).let { assertEquals(null, it.milieu); assertEquals(0f, it.gauche!!.couleur.blue, 0f); assertEquals(0f, it.droite!!.couleur.red, 0f) }
        v(0xFFFF0000L, 0xFF00FF00L, 0xFF0000FFL).let {
            assertEquals(LueursFond.LAMPES_MOYEN * 0.7f, it.milieu!!.couleur.alpha, 0.01f)
            assertEquals(0f, it.milieu!!.couleur.red, 0f); assertEquals(0f, it.gauche!!.couleur.green, 0f); assertEquals(0f, it.droite!!.couleur.green, 0f)
        }
    }
}
