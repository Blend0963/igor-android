package work.igor.telephone

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ComposeView
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.theme.SocleIgor
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.max

/**
 * Les preuves chiffrées des retours du vrai téléphone (23 décembre 2026), mesurées sur les images rendues (aucune
 * référence enregistrée ici) : l'appui ne peint aucun rectangle, et deux pages glissées partagent un seul fond.
 */
class RetoursAppareilPreuvesTest {
    /** Garde les images au lieu de les enregistrer. */
    private class Garde : SnapshotHandler {
        val images = mutableListOf<BufferedImage>()
        override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler {
            // (Une copie : Paparazzi peut réemployer la même image d'une vue à la suivante.)
            override fun handle(image: BufferedImage) {
                images += BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_ARGB).also { it.createGraphics().apply { drawImage(image, 0, 0, null); dispose() } }
            }
            override fun close() {}
        }
        override fun close() {}
    }
    private val garde = Garde()
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.EXTERIEUR, snapshotHandler = garde)

    /** La dernière image d'une courte suite (les mouvements ont eu le temps de finir). */
    /**
     * La dernière image d'une courte suite. L'horloge de Paparazzi est commune à tous les essais et ne recule pas : rien
     * ici ne dépend d'elle (les animations sont supprimées, comme par le réglage d'Android : la pièce est enfoncée ou non).
     */
    private fun image(contenu: @Composable () -> Unit): BufferedImage {
        garde.images.clear()
        val vue = ComposeView(paparazzi.context).apply {
            setContent { androidx.compose.runtime.CompositionLocalProvider(work.igor.theme.LocalAnimationsReduites provides true, content = contenu) }
        }
        paparazzi.gif(vue, "preuve", start = 0, end = 500, fps = 10)
        return garde.images.last()
    }
    private fun ecart(a: BufferedImage, b: BufferedImage, x: Int, y: Int): Int {
        val p = a.getRGB(x, y); val q = b.getRGB(x, y)
        return max(abs((p shr 16 and 255) - (q shr 16 and 255)), max(abs((p shr 8 and 255) - (q shr 8 and 255)), abs((p and 255) - (q and 255))))
    }
    /** La part des points de [r] qui ont changé entre [a] et [b] (de plus de [seuil] sur 255). */
    private fun change(a: BufferedImage, b: BufferedImage, r: Rect, seuil: Int = 3): Float {
        var n = 0; var t = 0
        for (y in r.top.toInt() until r.bottom.toInt()) for (x in r.left.toInt() until r.right.toInt()) { t++; if (ecart(a, b, x, y) > seuil) n++ }
        return n.toFloat() / t
    }
    /** Paparazzi rend ses images réduites (1000 points au plus) : les bornes relevées sur l'écran sont ramenées à l'image. */
    private fun Bornes.aLEchelle(image: BufferedImage) {
        val k = image.width / LARGEUR
        fun Rect.reduit() = Rect((left * k).toInt() + 1f, (top * k).toInt() + 1f, (right * k).toInt().toFloat(), (bottom * k).toInt().toFloat())
        bouton = bouton.reduit(); onglet = onglet.reduit()
    }
    private companion object {
        const val LARGEUR = 1080f
    }

    /** Les quatre coins de [r], hors de la forme arrondie : un carré de [c] points dans chacun. */
    private fun coins(r: Rect, c: Float) = listOf(Rect(r.left, r.top, r.left + c, r.top + c), Rect(r.right - c, r.top, r.right, r.top + c),
        Rect(r.left, r.bottom - c, r.left + c, r.bottom), Rect(r.right - c, r.bottom - c, r.right, r.bottom))

    @Test fun `l'appui d'Igor ne peint aucun rectangle, ni sur un bouton arrondi ni sur un onglet de barre`() {
        val b = Bornes()
        val repos = image { SocleIgor { PiecesAppui(false, b) } }
        val presse = image { SocleIgor { PiecesAppui(true, b) } }
        b.aLEchelle(repos)
        // La pièce s'enfonce : quelque chose a bougé dans le bouton et dans l'onglet…
        assertTrue("le bouton s'enfonce", change(repos, presse, b.bouton) > 0.01f)
        assertTrue("l'onglet s'enfonce", change(repos, presse, b.onglet) > 0.005f)
        // … mais pas un point hors des deux pièces et de leur relief (24 points autour) …
        val autour = 24 * 2.625f * repos.width / LARGEUR
        for (y in 0 until repos.height) for (x in 0 until repos.width) {
            val dedans = listOf(b.bouton, b.onglet).any { x >= it.left - autour && x <= it.right + autour && y >= it.top - autour && y <= it.bottom + autour }
            if (!dedans) assertEquals("un point a changé hors des pièces, en $x, $y", 0, ecart(repos, presse, x, y))
        }
        // … ni dans les coins du bouton, hors de son arrondi (un voile rectangulaire les assombrirait tous)…
        for (c in coins(b.bouton, 5f)) assertTrue("un coin du bouton a changé", change(repos, presse, c, seuil = 6) < 0.05f)
        // … et l'onglet n'est pas voilé : seuls son icône et son nom ont bougé.
        assertTrue("l'onglet est voilé", change(repos, presse, b.onglet) < 0.3f)
        for (c in coins(b.onglet, 5f)) assertEquals("un coin de l'onglet a changé", 0f, change(repos, presse, c, seuil = 0))
    }

    /** Le bord gauche de [r] (son liseré), sur le tiers du milieu de sa hauteur, ramené à l'image. */
    private fun bordGauche(r: Rect, image: BufferedImage): Rect {
        val k = image.width / LARGEUR
        return Rect((r.left * k).toInt().toFloat(), (r.top + r.height / 3) * k, (r.left * k).toInt() + 2f, (r.bottom - r.height / 3) * k)
    }

    @Test fun `la matiere s'enfonce avec le doigt meme quand le toucher est pose apres elle, et jamais celle du parent`() {
        // Dans le vrai code, la matière vient avant le `clickable` (une tuile : `.verre(…).combinedClickable(…)`) : sans la
        // pièce du socle, seules les lettres rétrécissaient, la plaque ne bougeait pas.
        val b = BornesPieces()
        val repos = image { SocleIgor { PiecesMatierePuisToucher(false, b) } }
        val presse = image { SocleIgor { PiecesMatierePuisToucher(true, b) } }
        // La plaque touchée rétrécit : son liseré quitte son bord.
        assertTrue("la plaque ne s'enfonce pas", change(repos, presse, bordGauche(b.seule, repos)) > 0.5f)
        assertTrue("le bouton dans la carte ne s'enfonce pas", change(repos, presse, bordGauche(b.enfant, repos)) > 0.5f)
        // La carte qui contient le bouton touché ne bouge pas.
        assertEquals("la carte du parent a bougé", 0f, change(repos, presse, bordGauche(b.parent, repos), seuil = 0))
    }

    /** La clarté moyenne (0 à 255) d'un carré de 6 points autour de ([x], [y]). */
    private fun clarte(i: BufferedImage, x: Float, y: Float): Float {
        var n = 0; var t = 0f
        for (dx in -3..2) for (dy in -3..2) { val p = i.getRGB((x + dx).toInt(), (y + dy).toInt()); t += ((p shr 16 and 255) + (p shr 8 and 255) + (p and 255)) / 3f; n++ }
        return t / n
    }

    @Test fun `sous le doigt, une piece en relief se creuse, ses ombres du dehors s'effacent`() {
        val b = PiecesAppuyees.Bornes()
        val repos = image { SocleIgor { PiecesAppuyees.Vue(false, b) } }
        val presse = image { SocleIgor { PiecesAppuyees.Vue(true, b) } }
        System.getenv("IGOR_PLANCHE")?.let { d -> // Pour la planche seulement, à la demande.
            javax.imageio.ImageIO.write(repos, "png", java.io.File(d, "repos.png")); javax.imageio.ImageIO.write(presse, "png", java.io.File(d, "presse.png"))
        }
        val k = repos.width / LARGEUR; val dp = 2.75f * k
        for ((nom, r0) in b.pieces) {
            val r = Rect(r0.left * k, r0.top * k, r0.right * k, r0.bottom * k); val c = r.center
            // Dehors, en bas à droite : l'ombre portée s'efface (plus clair).
            val dehors = clarte(presse, c.x + 4 * dp, r.bottom + 4 * dp) - clarte(repos, c.x + 4 * dp, r.bottom + 4 * dp)
            // (Le bouton plein perd en même temps sa lueur ambre, claire : sur le gris neutre du croquis 182, la différence nette est petite.)
            assertTrue("$nom : l'ombre du dehors reste ($dehors)", dehors > if (nom == "bouton plein") 1f else 4f)
            // Dedans, sous le bord du haut : l'ombre intérieure monte (plus sombre que le milieu ne change).
            val dedans = clarte(repos, c.x, r.top + 5 * dp) - clarte(presse, c.x, r.top + 5 * dp)
            assertTrue("$nom : pas de creux ($dedans)", dedans > 3f)
        }
    }

    @Test fun `l'essai sait voir le rectangle d'avant, celui de Compose sans le socle`() {
        val b = Bornes()
        val repos = image { PiecesAppui(false, b) }
        val presse = image { PiecesAppui(true, b) }
        b.aLEchelle(repos)
        assertTrue(change(repos, presse, b.onglet) > 0.9f)
        assertTrue(coins(b.bouton, 5f).all { change(repos, presse, it, seuil = 6) > 0.9f })
    }

    @Test fun `deux pages glissees partagent un seul fond, sans couture ni bande sous les onglets`() {
        // À mi-glissement entre Agenda et Notes (deux pages vides sous leur titre) : la même image que la page au repos,
        // partout où il n'y a que le fond.
        val repos = image { MaquetteGlisse.Vue(ONGLET_AGENDA, 0f) }
        val glisse = image { MaquetteGlisse.Vue(ONGLET_AGENDA, 0.48f) }
        // Sous les titres, au-dessus de la barre du bas : aucun point ne diffère, sur toute la largeur (la couture était là).
        val zone = Rect(0f, repos.height * 0.2f, repos.width.toFloat(), repos.height * 0.85f)
        assertEquals(0f, change(repos, glisse, zone, seuil = 0))
        // Sous la rangée d'onglets : le fond continue, sans marche d'une ligne à la suivante (ni liseré, ni bande).
        for (image in listOf(repos, glisse)) for (x in listOf(12, image.width / 2, image.width - 12)) for (y in (image.height * 0.06f).toInt() until (image.height * 0.13f).toInt()) {
            val p = image.getRGB(x, y); val q = image.getRGB(x, y + 1)
            val pas = max(abs((p shr 16 and 255) - (q shr 16 and 255)), max(abs((p shr 8 and 255) - (q shr 8 and 255)), abs((p and 255) - (q and 255))))
            assertTrue("une marche sous les onglets en $x, $y", pas <= 2)
        }
    }
}
