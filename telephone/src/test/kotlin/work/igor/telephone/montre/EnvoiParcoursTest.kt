package work.igor.telephone.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.montre.parcours.LectureGpx
import work.igor.commun.montre.parcours.PointsParcours
import work.igor.commun.montre.parcours.RaisonGpx
import work.igor.commun.montre.parcours.Simplification
import work.igor.connect.contrat.EnvoyerParcours
import work.igor.connect.contrat.EtapeParcours
import work.igor.connect.contrat.ParcoursEtat
import work.igor.connect.contrat.PointsFichier
import work.igor.connect.contrat.RaisonParcours

class EnvoiParcoursTest {
    private val M = 1.0 / 111_195.0
    private var t = 1_000_000L
    private val envoyes = mutableListOf<Pair<EnvoyerParcours, ByteArray>>()
    private var accepte = true
    private var n = 0
    private val envoi = EnvoiParcours(
        envoyer = { m, o -> envoyes += m to o; accepte },
        nouvelId = { "0f8fad5b-d9cb-469f-a165-7086772895%02d".format(n++) },
        horloge = { t },
    )

    /** Un zigzag : chaque point compte après simplification. */
    private fun zigzag(n: Int) = PointsParcours(
        DoubleArray(n) { 45.0 + it * 20 * M },
        DoubleArray(n) { 6.0 + (if (it % 2 == 0) 0.0 else 30 * M) },
        DoubleArray(n) { 1000.0 + it % 7 },
    )

    private fun petit() = LectureGpx.Ok("Tour du lac Blanc", zigzag(50), 1)

    @Test fun lecturePuisApercu() {
        assertEquals(EtatEnvoi.Lecture, envoi.etat.value)
        envoi.lu(petit())
        val a = envoi.etat.value as EtatEnvoi.Apercu
        assertEquals("Tour du lac Bla", a.nom)
        assertEquals(50, a.resume.points)
        assertTrue(a.virages)
        assertEquals(1, a.traces)
        assertFalse(a.choixEtapes)
    }

    @Test fun gpxRefuseDitPourquoi() {
        envoi.lu(LectureGpx.Refus(RaisonGpx.SANS_TRACE))
        assertEquals(EtatEnvoi.Refus(RaisonGpx.SANS_TRACE.texte, false), envoi.etat.value)
    }

    @Test fun plusieursTracesDit1erSurN() {
        envoi.lu(LectureGpx.Ok("x", zigzag(10), 3))
        assertEquals("1er tracé sur 3", (envoi.etat.value as EtatEnvoi.Apercu).texteTraces)
        envoi.lu(petit())
        assertEquals(null, (envoi.etat.value as EtatEnvoi.Apercu).texteTraces)
    }

    @Test fun longParcoursProposeEtapes() {
        envoi.lu(LectureGpx.Ok("Long", zigzag(45_000), 1))
        val a = envoi.etat.value as EtatEnvoi.Apercu
        assertTrue(a.choixEtapes)
        assertEquals(3, a.etapes.size)
        assertTrue(a.couper)
        assertEquals("Ce parcours est très long (45 000 points). Le couper en 3 étapes ?", a.texteEtapes)
    }

    @Test fun envoyerEnEntierIgnoreLesEtapes() {
        envoi.lu(LectureGpx.Ok("Long", zigzag(45_000), 1))
        envoi.couper(false)
        envoi.envoyer()
        assertEquals(1, envoyes.size)
        assertEquals(45_000, envoyes[0].first.points)
        assertEquals(45_000 * PointsFichier.OCTETS, envoyes[0].second.size)
        assertEquals(EtatEnvoi.Envoi(0, 1, 1), envoi.etat.value)
    }

    @Test fun etapesEnvoyeesLUneApresLAutre() {
        envoi.lu(LectureGpx.Ok("Long", zigzag(45_000), 1))
        envoi.envoyer()
        assertEquals(1, envoyes.size)
        assertEquals("Long 1", envoyes[0].first.nom)
        envoi.recu(ParcoursEtat(envoyes[0].first.id, EtapeParcours.Envoi, 40))
        assertEquals(EtatEnvoi.Envoi(40, 1, 3), envoi.etat.value)
        envoi.recu(ParcoursEtat(envoyes[0].first.id, EtapeParcours.Envoye, 100))
        assertEquals(2, envoyes.size)
        assertEquals("Long 2", envoyes[1].first.nom)
        assertEquals(EtatEnvoi.Envoi(0, 2, 3), envoi.etat.value)
        // Les étapes se touchent : le dernier point de l'une est le premier de la suivante.
        val fin1 = PointsFichier.lis(envoyes[0].second, envoyes[0].first.points)!!
        val debut2 = PointsFichier.lis(envoyes[1].second, envoyes[1].first.points)!!
        assertEquals(fin1.first.last(), debut2.first.first(), 1e-7)
        envoi.recu(ParcoursEtat(envoyes[1].first.id, EtapeParcours.Envoye, 100))
        envoi.recu(ParcoursEtat(envoyes[2].first.id, EtapeParcours.Envoye, 100))
        assertEquals(EtatEnvoi.Fini, envoi.etat.value)
        assertEquals(3, envoyes.map { it.first.id }.toSet().size)
    }

    @Test fun unEtatDUnAutreEnvoiEstIgnore() {
        envoi.lu(petit())
        envoi.envoyer()
        envoi.recu(ParcoursEtat("1f8fad5b-d9cb-469f-a165-708677289500", EtapeParcours.Envoye, 100))
        assertEquals(EtatEnvoi.Envoi(0, 1, 1), envoi.etat.value)
    }

    @Test fun nomDEtapeDans15() {
        assertEquals("Tour du lac B 2", EnvoiParcours.nomEtape("Tour du lac Bla", 2, 3))
        assertEquals("Tour du lac 12", EnvoiParcours.nomEtape("Tour du lac Bla", 12, 12))
        assertEquals("Lac", EnvoiParcours.nomEtape("Lac", 1, 1))
    }

    @Test fun nomModifie() {
        envoi.lu(petit())
        envoi.nom("  Mon tour du Mont Aiguille  ")
        assertEquals("Mon tour du Mon", (envoi.etat.value as EtatEnvoi.Apercu).nom)
        envoi.nom("")
        envoi.envoyer()
        assertEquals("Parcours", envoyes.single().first.nom)
    }

    @Test fun viragesTransmis() {
        envoi.lu(petit())
        envoi.virages(false)
        envoi.envoyer()
        assertFalse(envoyes.single().first.virages)
    }

    @Test fun silenceDeConnect60s() {
        envoi.lu(petit())
        envoi.envoyer()
        t += 59_000; envoi.tic()
        assertTrue(envoi.etat.value is EtatEnvoi.Envoi)
        envoi.recu(ParcoursEtat(envoyes[0].first.id, EtapeParcours.Envoi, 10))
        t += 59_000; envoi.tic()
        assertTrue(envoi.etat.value is EtatEnvoi.Envoi)
        t += 2_000; envoi.tic()
        assertEquals(EtatEnvoi.Refus("Igor Connect ne répond pas : mettez-le à jour.", true), envoi.etat.value)
    }

    @Test fun connectInjoignable() {
        accepte = false
        envoi.lu(petit())
        envoi.envoyer()
        assertEquals(EtatEnvoi.Refus(EnvoiParcours.INJOIGNABLE, true), envoi.etat.value)
    }

    @Test fun coupureReessayable() {
        envoi.lu(LectureGpx.Ok("Long", zigzag(45_000), 1))
        envoi.envoyer()
        envoi.recu(ParcoursEtat(envoyes[0].first.id, EtapeParcours.Envoye, 100))
        envoi.recu(ParcoursEtat(envoyes[1].first.id, EtapeParcours.Refuse, raison = RaisonParcours.COUPURE))
        assertEquals(EtatEnvoi.Refus("La liaison a été coupée : rien n'est abîmé, réessayez.", true), envoi.etat.value)
        envoi.reessayer()
        // L'étape coupée repart du début, sous un nouvel id ; la première, déjà arrivée, ne repart pas.
        assertEquals(3, envoyes.size)
        assertEquals("Long 2", envoyes[2].first.nom)
        assertTrue(envoyes[2].first.id != envoyes[1].first.id)
        assertEquals(EtatEnvoi.Envoi(0, 2, 3), envoi.etat.value)
    }

    @Test fun refusDefinitifNonReessayable() {
        envoi.lu(petit())
        envoi.envoyer()
        envoi.recu(ParcoursEtat(envoyes[0].first.id, EtapeParcours.Refuse, raison = RaisonParcours.NON_PRIS))
        assertEquals(EtatEnvoi.Refus("Votre montre n'accepte pas les parcours.", false), envoi.etat.value)
    }

    @Test fun tropDePointsPourUnSeulEnvoi() {
        envoi.lu(LectureGpx.Ok("Enorme", zigzag(EnvoyerParcours.POINTS_MAX + 10), 1))
        val a = envoi.etat.value as EtatEnvoi.Apercu
        assertFalse(a.enEntierPossible)
        envoi.couper(false)
        assertTrue((envoi.etat.value as EtatEnvoi.Apercu).couper)
    }

    @Test fun chaqueRaisonASonTexte() {
        assertEquals("La montre n'est pas connectée.", EnvoiParcours.texteRaison(RaisonParcours.MONTRE_ABSENTE))
        assertEquals("Votre montre n'accepte pas les parcours.", EnvoiParcours.texteRaison(RaisonParcours.NON_PRIS))
        assertEquals("Un envoi est déjà en cours.", EnvoiParcours.texteRaison(RaisonParcours.OCCUPE))
        assertEquals("Ce parcours n'a pas pu être préparé.", EnvoiParcours.texteRaison(RaisonParcours.INVALIDE))
        assertEquals("La liaison a été coupée : rien n'est abîmé, réessayez.", EnvoiParcours.texteRaison(RaisonParcours.COUPURE))
        assertEquals("La montre a refusé ce parcours.", EnvoiParcours.texteRaison(RaisonParcours.MONTRE_REFUSE))
        for (r in RaisonParcours.TOUTES) assertTrue(r, EnvoiParcours.texteRaison(r).isNotBlank())
        assertEquals("Ce parcours n'a pas pu être préparé.", EnvoiParcours.texteRaison("autre"))
    }

    @Test fun tropDEtapesRefuse() {
        envoi.lu(LectureGpx.Ok("Infini", zigzag(EnvoiParcours.ETAPES_MAX * Simplification.ETAPE_MAX * 2), 1))
        assertEquals(EtatEnvoi.Refus("Ce parcours est trop long pour la montre (plus de ${EnvoiParcours.ETAPES_MAX} étapes).", false), envoi.etat.value)
    }
}
