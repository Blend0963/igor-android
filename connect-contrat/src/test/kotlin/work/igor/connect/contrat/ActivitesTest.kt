package work.igor.connect.contrat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivitesTest {
    private val c = Activites.catalogue

    @Test fun `le catalogue se lit et se tient`() {
        assertTrue("${c.types.size} types", c.types.size >= 60)
        assertEquals("autre", Activites.repli.cle)
        assertEquals("Activité", Activites.repli.nom)
        val cles = c.types.map { it.cle }
        assertEquals("des clés en double", cles.size, cles.toSet().size)
        assertTrue(cles.all { Activites.CLE.matches(it) })
        // Chaque type a son pictogramme, son sport du contrat ; chaque règle mène à un type connu.
        assertTrue(c.types.all { it.picto in c.pictos && it.sport in SPORTS && it.groupe in setOf("sport", "sante") })
        assertTrue(c.fit.all { Activites.connu(it.type) })
        assertTrue(c.detections.values.all { Activites.connu(it) })
        // Un chemin SVG simple : des commandes et des nombres, rien d'autre.
        assertTrue(c.pictos.values.all { Regex("^[MmLlHhVvCcSsQqTtAaZz0-9 .,-]+$").matches(it) })
    }

    @Test fun `les activites de l Instinct 2 Tactical ont leur type`() {
        assertEquals("course", Activites.deFit(1, 0))
        assertEquals("course_tapis", Activites.deFit(1, 1))
        assertEquals("trail", Activites.deFit(1, 3))
        assertEquals("randonnee", Activites.deFit(17, 0))
        assertEquals("bateau", Activites.deFit(23, 0))
        assertEquals("tactique", Activites.deFit(45, 0))
        assertEquals("jumpmaster", Activites.deFit(46, 0))
        // Les numéros du profil FIT public : 63 jeux vidéo, 77 esport.
        assertEquals("jeux", Activites.deFit(63, 77))
        // Ceux que la montre écrit sans qu'ils soient dans le profil public : 60 (aperçu santé), sous-sport 64.
        assertEquals("apercu_sante", Activites.deFit(60, 0))
        assertEquals("sante", Activites.type("apercu_sante").groupe)
        assertEquals("calcul_zone", Activites.deFit(0, 64))
        // « Naviguer » puis une autre activité : le sous-sport 50.
        assertEquals("naviguer", Activites.deFit(0, 50))
        assertEquals("musculation", Activites.deFit(10, 20))
        assertEquals("squash", Activites.deFit(64, 94))
        // D'autres activités citées pour la montre (numéros du profil FIT public).
        assertEquals("course_virtuelle", Activites.deFit(1, 58))
        assertEquals("obstacles", Activites.deFit(1, 59))
        assertEquals("triathlon", Activites.deFit(18, 78))
        assertEquals("multisport", Activites.deFit(18, 0))
        assertEquals("snowboard_rando", Activites.deFit(14, 37))
        assertEquals("planche_voile", Activites.deFit(43, 0))
        assertEquals("escalade_salle", Activites.deFit(31, 68))
        assertEquals("bloc", Activites.deFit(31, 69))
        assertEquals("hiit", Activites.deFit(62, 0))
        assertEquals("respiration", Activites.deFit(10, 62))
        assertEquals("expedition", Activites.deFit(0, 66))
        // Le swimrun n'a pas de numéro à lui : son profil le nomme.
        assertEquals("swimrun", Activites.deFit(18, 0, "Swimrun"))
    }

    @Test fun `le nom du profil departage seulement les sports de raquette`() {
        // Le squash de l'Instinct 2 s'écrit « tennis / match » ; son profil dit « Squash ».
        assertEquals("squash", Activites.deFit(8, 22, "Squash match - Player 1"))
        assertEquals("tennis", Activites.deFit(8, 22, null))
        assertEquals("squash", Activites.deFit(8, 0, "Squash"))
        assertEquals("tennis", Activites.deFit(8, 0, "Tennis"))
        // Le nom ne fait jamais d'une course autre chose.
        assertEquals("course", Activites.deFit(1, 0, "Squash"))
    }

    @Test fun `un profil inconnu donne le repli`() {
        assertEquals("autre", Activites.deFit(250, 3))
        assertEquals("autre", Activites.deFit(null, null))
        assertEquals("autre", Activites.deFit(0, 0))
        assertEquals("Activité", Activites.type("un_type_de_demain").nom)
        assertEquals(Activites.picto("activite"), Activites.picto("inconnu"))
        assertFalse(Activites.connu("un_type_de_demain"))
    }

    @Test fun `les detections de la montre`() {
        assertEquals("marche", Activites.deDetection(6))
        assertEquals("course", Activites.deDetection(1))
        assertEquals("velo", Activites.deDetection(2))
        assertEquals("natation", Activites.deDetection(5))
        // Sédentaire, générique, inconnu : rien.
        assertNull(Activites.deDetection(8))
        assertNull(Activites.deDetection(0))
        assertNull(Activites.deDetection(null))
    }

    @Test fun `le sport du contrat d un type`() {
        assertEquals("course", Activites.sportDe("course_tapis"))
        assertEquals("trail", Activites.sportDe("ultra"))
        assertEquals("autre", Activites.sportDe("tactique"))
        assertEquals("salle", Activites.sportDe("musculation"))
        assertEquals("autre", Activites.sportDe("inconnu"))
    }
}
