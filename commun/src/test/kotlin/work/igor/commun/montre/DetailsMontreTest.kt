package work.igor.commun.montre

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.SiteException
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Phase
import work.igor.connect.contrat.PointJour
import work.igor.connect.contrat.TypePhase

/** Demande 9 : renommer une séance, la ranger dans une catégorie (les mêmes règles que le site). Valeurs inventées. */
class CategoriesTest {
    @Test fun `une liste courte et fixe, deduite du sport de la montre`() {
        assertEquals(listOf("course", "velo", "randonnee", "marche", "natation", "musculation", "autre"), Categorie.entries.map { it.cle })
        assertEquals(Categorie.Course, Categorie.deSport("trail"))
        assertEquals(Categorie.Velo, Categorie.deSport("vtt"))
        assertEquals(Categorie.Randonnee, Categorie.deSport("randonnee"))
        assertEquals(Categorie.Musculation, Categorie.deSport("salle"))
        assertEquals(Categorie.Natation, Categorie.deSport("natation"))
        assertEquals(Categorie.Autre, Categorie.deSport("inconnu"))
        assertNull(Categorie.de("Vélo"))
    }

    @Test fun `un nom nettoye comme au site, coupe a 60 sans casser un emoji, vide = aucun nom`() {
        assertEquals("Bords du lac", Categorie.nettoyerNom("  Bords​ du\tlac\n "))
        assertEquals("abc", Categorie.nettoyerNom("‮abc‬"))
        assertNull(Categorie.nettoyerNom("   "))
        assertNull(Categorie.nettoyerNom("​﻿"))
        assertNull(Categorie.nettoyerNom(null))
        assertEquals("é".repeat(60), Categorie.nettoyerNom("é".repeat(200)))
        val n = Categorie.nettoyerNom("a".repeat(59) + "🏃x")!!
        assertEquals(60, n.codePointCount(0, n.length))
        assertTrue(n.endsWith("🏃"))
    }

    @Test fun `le resume lit le nom et la categorie, sinon le sport , le titre et le filtre`() {
        val l = LecturesSite.seances("""{"seances":[
            {"id":"s-1","sport":"course","debut":1,"dureeS":10,"nom":" Bords​ du lac ","categorie":"randonnee"},
            {"id":"s-2","sport":"vtt","debut":2,"dureeS":10,"categorie":"ski","nom":12},
            {"id":"s-3","sport":"salle","debut":3,"dureeS":10,"nom":"   "}]}""")!!.seances
        assertEquals(listOf("Bords du lac", null, null), l.map { it.nom })
        assertEquals(listOf(Categorie.Randonnee, Categorie.Velo, Categorie.Musculation), l.map { it.categorie })
        assertEquals(listOf("Bords du lac", "VTT", "Renforcement"), l.map { it.titre() })
        assertEquals(listOf("s-2"), l.de(Categorie.Velo).map { it.id })
        assertEquals(3, l.de(null).size)
    }

    @Test fun `renommer passe par la porte, nom nettoye , la reponse du site fait foi`() = runTest {
        val p = FaussePorte(Answer(200, """{"ok":true,"nom":"Col du Plan","categorie":"velo"}"""), Answer(200, """{"ok":true}"""))
        val c = ClientMontre(p)
        assertEquals("Col du Plan" to Categorie.Velo, c.renomme("s-1-1000", " Col​ du Plan ", Categorie.Velo))
        assertEquals("POST /site/app/montre/seance/s-1-1000/nom", "${p.appels[0].first} ${p.appels[0].second}")
        assertEquals("""{"nom":"Col du Plan","categorie":"velo"}""", String(p.appels[0].third!!))
        // Réponse illisible : ce qui a été demandé ; nom vide : null (le titre du sport revient).
        assertEquals(null to Categorie.Course, c.renomme("s-1-1000", "  ", Categorie.Course))
        assertEquals("""{"nom":null,"categorie":"course"}""", String(p.appels[1].third!!))
    }

    @Test fun `renommer , identifiant bizarre jamais envoye, refus du site en phrase`() = runTest {
        val p = FaussePorte(Answer(404, """{"ok":false,"error":"introuvable"}"""))
        try { ClientMontre(p).renomme("../reglages", "x", Categorie.Autre); fail() } catch (e: SiteException) { assertEquals(400, e.status) }
        assertTrue(p.appels.isEmpty())
        try { ClientMontre(p).renomme("s-1", "x", Categorie.Autre); fail() } catch (e: SiteException) { assertEquals(404, e.status) }
    }
}

/** Demande 8 : choisir la nuit et en voir le détail. */
class SommeilTest {
    private val h = 3_600_000L
    private fun nuit(id: String, debut: Long, phases: List<Phase> = emptyList(), dureeMin: Int? = null) =
        NuitResume(Nuit(id, debut, debut + 8 * h, phases), dureeMin)

    @Test fun `les nuits, la plus recente d'abord , la choisie , les voisines`() {
        val l = listOf(nuit("a", 0), nuit("c", 48 * h), nuit("b", 24 * h), nuit("b", 24 * h))
        assertEquals(listOf("c", "b", "a"), Sommeil.triees(l).map { it.nuit.id })
        assertEquals("b", Sommeil.choisie(l, "b")!!.nuit.id)
        assertEquals("c", Sommeil.choisie(l, "partie")!!.nuit.id)
        assertEquals("c", Sommeil.choisie(l, null)!!.nuit.id)
        assertNull(Sommeil.choisie(emptyList(), null))
        assertEquals("a", Sommeil.voisine(l, "b", plusAncienne = true)!!.nuit.id)
        assertEquals("c", Sommeil.voisine(l, "b", plusAncienne = false)!!.nuit.id)
        assertNull(Sommeil.voisine(l, "a", plusAncienne = true))
        assertNull(Sommeil.voisine(l, "c", plusAncienne = false))
        assertNull(Sommeil.voisine(l, "inconnue", plusAncienne = true))
    }

    @Test fun `le detail , endormissement, reveils, parts, pouls et oxygene de la nuit seulement`() {
        val d0 = 100 * h
        val phases = listOf(
            Phase(d0, d0 + h / 4, TypePhase.Eveil),               // s'endormir : pas un réveil
            Phase(d0 + h / 4, d0 + 2 * h, TypePhase.Leger),
            Phase(d0 + 2 * h, d0 + 2 * h + h / 6, TypePhase.Eveil), // un réveil
            Phase(d0 + 2 * h + h / 6, d0 + 4 * h, TypePhase.Profond),
            Phase(d0 + 4 * h, d0 + 6 * h, TypePhase.Paradoxal),
            Phase(d0 + 6 * h, d0 + 7 * h + h / 2, TypePhase.Leger),
            Phase(d0 + 7 * h + h / 2, d0 + 8 * h, TypePhase.Eveil), // le lever : pas un réveil
        )
        val r = nuit("n", d0, phases)
        val points = listOf(
            PointJour(d0 - h, bpm = 90, spo2 = 99),                  // avant : ignoré
            PointJour(d0 + h, bpm = 52, spo2 = 95, respiration = 14.0),
            PointJour(d0 + 3 * h, bpm = 48, spo2 = 91, respiration = 13.0),
            PointJour(d0 + 5 * h, bpm = 255, spo2 = 0),              // pas une mesure
            PointJour(d0 + 9 * h, bpm = 100),                         // après : ignoré
        )
        val d = Sommeil.detail(r, points)
        assertEquals(d0, d.couche); assertEquals(d0 + 8 * h, d.leve)
        assertEquals(d0 + h / 4, d.endormi)
        assertEquals(1, d.reveils)
        assertEquals(8 * 3600, d.auLitS)
        assertEquals(8 * 3600 - (15 + 10 + 30) * 60, d.dortS)
        assertEquals(100, d.parts.values.sum())
        assertEquals(25, d.parts[TypePhase.Paradoxal])
        assertEquals(48, d.poulsMin); assertEquals(50, d.poulsMoy); assertEquals(52, d.poulsMax)
        assertEquals(91, d.spo2Min); assertEquals(93, d.spo2Moy)
        assertEquals(13.5, d.respiration!!, 0.0)
        assertEquals(3, d.points.size)
        assertEquals(TypePhase.Profond, Sommeil.phaseA(r.nuit, d0 + 3 * h)!!.type)
        assertEquals(TypePhase.Eveil, Sommeil.phaseA(r.nuit, d0 + 8 * h)!!.type)
        assertNull(Sommeil.phaseA(r.nuit, d0 - 1))
    }

    @Test fun `une nuit sans phases ni points , la duree de la nuit, aucune mesure inventee`() {
        val d = Sommeil.detail(nuit("n", 0, dureeMin = 420), emptyList())
        assertEquals(420 * 60, d.dortS)
        assertNull(d.endormi); assertEquals(0, d.reveils)
        assertNull(d.poulsMoy); assertNull(d.spo2Min); assertNull(d.respiration)
        assertEquals(0, d.parts.values.sum())
    }
}

/** Demande 10 : la séance ouverte dans Explorer. */
class SeanceExplorerTest {
    private fun detail(s: work.igor.connect.contrat.Seance) = SeanceDetail(s, SeanceResume(s.id, s.sport, s.debut, s.dureeS, distanceM = s.distanceM, dPlus = s.dPlus))

    @Test fun `l'effort quand le pouls est mesure, l'allure sinon, rien sans GPS`() {
        val avecPouls = SeanceExplorer.de(detail(Fabrique.seance(Fabrique.flux(600, bpm = { 100 + it / 10 }))), "Bords du lac", 190)!!
        assertEquals(ModeCouleur.Effort, avecPouls.mode)
        assertEquals("Bords du lac", avecPouls.titre)
        assertTrue(avecPouls.sousTitre.contains("coloré selon l'effort"))
        assertTrue(avecPouls.sousTitre.startsWith("3,0 km"))
        assertEquals(600, avecPouls.points.size)
        assertTrue(avecPouls.degrade.size >= 2)
        assertTrue(avecPouls.degrade.zipWithNext().all { (a, b) -> b.first > a.first })
        assertEquals(0.0, avecPouls.degrade.first().first, 0.0); assertEquals(1.0, avecPouls.degrade.last().first, 0.0)
        assertTrue(avecPouls.degrade.all { Regex("^#[0-9A-F]{6}$").matches(it.second) })

        val sansPouls = SeanceExplorer.de(detail(Fabrique.seance(Fabrique.flux(600, bpm = { null }))), "Course", null)!!
        assertEquals(ModeCouleur.Allure, sansPouls.mode)
        assertTrue(sansPouls.sousTitre.contains("allure"))

        assertNull(SeanceExplorer.de(detail(Fabrique.seance(Fabrique.flux(600, positions = false))), "Salle", null))
    }

    @Test fun `un tres long trace est eclairci, le dernier point garde`() {
        val t = SeanceExplorer.de(detail(Fabrique.seance(Fabrique.flux(12_001))), "Long", null)!!
        assertTrue(t.points.size <= SeanceExplorer.POINTS_MAX + 1)
        assertEquals(Fabrique.LAT0 + 12_000 * 3.0 / Fabrique.M_PAR_DEGRE, t.points.last().lat, 1e-9)
    }

    @Test fun `posee une fois, prise une fois`() {
        val t = SeanceExplorer.de(detail(Fabrique.seance(Fabrique.flux(60))), "x", null)!!
        SeanceExplorer.pose(t)
        assertEquals(t, SeanceExplorer.prends())
        assertNull(SeanceExplorer.prends())
    }
}
