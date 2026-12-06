package work.igor.commun.musique

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * « C'est quoi cette chanson ? » : le corpus commun de la conception (§ 3.0), le même que `ear/tests/test_music.py`.
 * Toute phrase « oui » est prise par l'appareil ; toute phrase « non » part à Igor comme avant.
 */
class DemandeMusiqueTest {
    private val oui = listOf(
        "c'est quoi cette chanson", "c'est quoi cette musique", "c'est quoi ce morceau", "c'est quoi ce titre",
        "c'est quoi le titre de cette chanson",
        "c'est quoi la musique qui passe",
        "quelle est cette chanson",
        "quel est ce morceau",
        "c'est quelle chanson",
        "qu'est-ce que c'est comme chanson",
        "comment s'appelle cette chanson", "comment s'appelle ce morceau",
        "qui chante",
        "qui chante ça",
        "c'est qui qui chante",
        "tu connais cette chanson",
        "tu reconnais cette musique",
        "shazam",
        "Igor, c'est quoi cette chanson ?",
        "c'est quoi cette chanson Igor",
    )

    private val non = listOf(
        "mets de la musique",
        "joue la chanson de Stromae",
        "qui chante la marseillaise",
        "qui a chanté à l'Eurovision",
        "arrête la musique",
        "monte le son",
        "c'est quoi la météo",
        "c'est quoi ce bruit",
        "chante-moi une chanson",
        "quelle chanson tu préfères",
        "lance shazam",
        "lis mes messages",
    )

    @Test fun `le corpus oui est pris`() {
        for (p in oui) assertTrue("devrait être pris : $p", DemandeMusique.est(p))
    }

    @Test fun `le corpus non part a Igor`() {
        for (p in non) assertFalse("ne devrait pas être pris : $p", DemandeMusique.est(p))
    }

    @Test fun `majuscules, accents, apostrophes typographiques et ponctuation ne comptent pas`() {
        assertTrue(DemandeMusique.est("C’EST QUOI CETTE CHANSON ?!"))
        assertTrue(DemandeMusique.est("Qu’est-ce que c’est comme chanson ?"))
        assertTrue(DemandeMusique.est("  qui   chante… ça ? "))
        assertTrue(DemandeMusique.est("Quelle est cette chanson, s'il te plaît ?"))
        assertTrue(DemandeMusique.est("Mado, dis-moi, c'est quoi cette chanson"))
        assertTrue(DemandeMusique.est("c'est quoi ce morceau en ce moment à la radio"))
        assertTrue(DemandeMusique.est("Igor, qui chante maintenant ?"))
    }

    @Test fun `ancree sur toute la phrase - rien avant, rien d'autre apres que le remplissage`() {
        assertFalse(DemandeMusique.est(""))
        assertFalse(DemandeMusique.est("Igor"))
        assertFalse(DemandeMusique.est("c'est quoi cette chanson et mets la météo"))
        assertFalse(DemandeMusique.est("dis-moi c'est quoi cette chanson de Noël que chantait ma grand-mère"))
        assertFalse(DemandeMusique.est("je sais pas qui chante"))
        assertFalse(DemandeMusique.est("qui chante le mieux"))
    }

    @Test fun `les noms donnes s'ajoutent a Igor et Mado`() {
        assertTrue(DemandeMusique.est("Jarvis, c'est quoi cette chanson", noms = listOf("jarvis")))
        assertFalse(DemandeMusique.est("Jarvis, c'est quoi cette chanson"))
    }
}
