package work.igor.commun.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.commun.explorer.LieuGarde
import work.igor.commun.explorer.PointGeo
import work.igor.connect.contrat.AlarmeMontre
import work.igor.connect.contrat.EnvoiMontreEtat
import work.igor.connect.contrat.QuoiEnvoi
import work.igor.connect.contrat.RaisonParcours
import work.igor.connect.contrat.FonctionsMontre
import work.igor.connect.contrat.SonAlarme

class FonctionsMontreTelTest {
    private val maintenant = 1_796_500_000_000L
    private val heure = 3_600_000L

    private fun occ(titre: String, debut: Long, fin: Long = debut + heure, lieu: String? = null) =
        OccurrenceAgenda("o-$titre", "e-$titre", "cal", titre, debut, fin, false, lieu, notes = "secret")

    @Test fun parDefaut() {
        val r = FonctionsTelephone.lis(null)
        assertTrue(r.agenda)
        assertFalse("la position est éteinte par défaut", r.position)
        assertTrue(r.maison)
        assertEquals(ReglagesFonctions(), FonctionsTelephone.lis("pas du json"))
    }

    @Test fun allerRetourEtBornes() {
        val r = ReglagesFonctions(
            agenda = false, position = true, lieux = List(60) { "l$it" } + "l1" + "",
            alarmes = List(12) { AlarmeMontre(it, 30, jours = 0xFF, son = "fanfare") } + AlarmeMontre(25, 0),
            profil = ProfilMontre(age = 42, tailleCm = 180, poidsKg = 75.5, sexe = "homme", objectifPas = 8_000, objectifSommeilMin = 480),
        )
        val lu = FonctionsTelephone.lis(FonctionsTelephone.json(r))
        assertFalse(lu.agenda); assertTrue(lu.position)
        assertEquals(FonctionsMontre.POINTS_MAX, lu.lieux.size)
        assertEquals(FonctionsMontre.ALARMES_MAX, lu.alarmes.size)
        assertTrue(lu.alarmes.all { it.jours == 0x7F && it.son == SonAlarme.SONNE_ET_VIBRE })
        assertEquals(r.profil, lu.profil)
    }

    @Test fun profilHorsBornes() {
        val p = FonctionsTelephone.borne(ProfilMontre(age = 200, tailleCm = 20, poidsKg = Double.NaN, sexe = "autre", objectifPas = 10, objectifEtages = 10))
        assertNull(p.age); assertNull(p.tailleCm); assertNull(p.poidsKg); assertNull(p.sexe); assertNull(p.objectifPas)
        assertEquals(10, p.objectifEtages)
        // Un champ inconnu ne casse pas la lecture ; un champ d'un mauvais type rend les réglages par défaut.
        assertEquals(175, FonctionsTelephone.lis("""{"profil":{"tailleCm":175},"inconnu":1}""").profil.tailleCm)
        assertEquals(ReglagesFonctions(), FonctionsTelephone.lis("""{"profil":{"age":"quarante"}}"""))
    }

    @Test fun annonce() {
        assertEquals(Annonce.INCONNUE, FonctionsTelephone.annonce(null, FonctionsMontre::agenda))
        assertEquals(Annonce.NON, FonctionsTelephone.annonce(listOf("SYNC"), FonctionsMontre::agenda))
        assertEquals(Annonce.OUI, FonctionsTelephone.annonce(listOf("CALENDAR"), FonctionsMontre::agenda))
    }

    @Test fun agendaLuAuSiteSeulementSiLaMontreLAnnonce() {
        // Relecture périodique : seulement réglage allumé et CALENDAR annoncé par le dernier diagnostic.
        assertTrue(FonctionsTelephone.lireAgenda(true, listOf("CALENDAR"), demandee = false))
        assertFalse(FonctionsTelephone.lireAgenda(true, listOf("SYNC"), demandee = false))
        assertFalse(FonctionsTelephone.lireAgenda(true, null, demandee = false))
        assertFalse(FonctionsTelephone.lireAgenda(false, listOf("CALENDAR"), demandee = false))
        // La montre l'a demandé (Demande Agenda) : lu, sauf réglage éteint.
        assertTrue(FonctionsTelephone.lireAgenda(true, null, demandee = true))
        assertFalse(FonctionsTelephone.lireAgenda(false, null, demandee = true))
    }

    @Test fun agendaSeptJoursTrieSansNotes() {
        val l = listOf(
            occ("Plus tard", maintenant + 8 * 24 * heure),
            occ("Demain", maintenant + 24 * heure, lieu = "Grenoble"),
            occ("Fini", maintenant - 3 * heure),
            occ("En cours", maintenant - heure, maintenant + heure),
        )
        val a = FonctionsTelephone.agenda(l, maintenant)
        assertEquals(maintenant, a.t)
        assertEquals(listOf("En cours", "Demain"), a.evenements.map { it.titre })
        assertEquals("Grenoble", a.evenements[1].lieu)
        assertFalse(a.toString().contains("secret"))
        val beaucoup = FonctionsTelephone.agenda(List(150) { occ("n$it", maintenant + it * 60_000L) }, maintenant)
        assertEquals(FonctionsMontre.AGENDA_MAX, beaucoup.evenements.size)
    }

    @Test fun pointsMaisonPuisLieuxChoisis() {
        val maison = LieuGarde("m", "Maison", PointGeo(45.19, 5.72))
        val lieux = listOf(LieuGarde("a", "Lac Blanc", PointGeo(45.13, 6.11)), LieuGarde("b", "Refuge", PointGeo(45.2, 6.0)), maison)
        val r = ReglagesFonctions(lieux = listOf("b", "disparu", "m", "a"))
        assertEquals(listOf("Maison", "Refuge", "Lac Blanc"), FonctionsTelephone.points(r, maison, lieux).map { it.nom })
        assertEquals(listOf("Refuge", "Lac Blanc"), FonctionsTelephone.points(r.copy(maison = false), maison, lieux).map { it.nom })
        val beaucoup = List(80) { LieuGarde("x$it", "P$it", PointGeo(45.0, 5.0 + it / 100.0)) }
        assertEquals(FonctionsMontre.POINTS_MAX, FonctionsTelephone.points(ReglagesFonctions(lieux = beaucoup.map { it.id }), maison, beaucoup).size)
    }

    @Test fun phrases() {
        val id = "0f8fad5b-d9cb-469f-a165-70867728950e"
        assertEquals("Points envoyés à la montre.", FonctionsTelephone.phrase(EnvoiMontreEtat(id, QuoiEnvoi.POINTS, true)))
        assertEquals("Alarmes : la montre ne l'annonce pas.", FonctionsTelephone.phrase(EnvoiMontreEtat(id, QuoiEnvoi.ALARMES, false, RaisonParcours.NON_PRIS)))
        assertEquals("Trouver la montre : la montre n'est pas connectée.", FonctionsTelephone.phrase(EnvoiMontreEtat(id, QuoiEnvoi.TROUVER, false, RaisonParcours.MONTRE_ABSENTE)))
    }
}
