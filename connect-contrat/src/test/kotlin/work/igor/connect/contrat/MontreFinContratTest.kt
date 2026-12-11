package work.igor.connect.contrat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MontreFinContratTest {
    private val id = "0f8fad5b-d9cb-469f-a165-70867728950e"

    @Test fun allersRetours() {
        val l = listOf<VersConnect>(
            EnvoyerPoints(id, listOf(PointMontre("Maison", 45.1, 5.7, 230.0), PointMontre("Lac", 45.2, 5.8))),
            ChercherMontre(id, true),
            EnvoyerAlarmes(id, listOf(AlarmeMontre(7, 30, true, 31, SonAlarme.VIBRE))),
            AgendaMontre(1_796_500_000_000L, listOf(EvenementMontre("Dentiste", 1_796_500_000_000L, 1_796_503_600_000L, lieu = "Grenoble"))),
            PositionTelephone(1_796_500_000_000L, 45.1, 5.7, 230.0, 12.0),
            OublierPosition,
        )
        for (m in l) assertEquals(m, Wire.decodeVersConnect(Wire.encode(m)))
        val e = EnvoiMontreEtat(id, QuoiEnvoi.POINTS, false, RaisonParcours.NON_PRIS)
        assertEquals(e, Wire.decodeDeConnect(Wire.encode(e)))
        assertTrue(Wire.encode(ChercherMontre(id, false)).contains("\"type\":\"trouverMontre\""))
    }

    @Test fun nouvellesSortesDeDemandeEnFin() {
        val s = SorteDemande.entries
        assertEquals(SorteDemande.Meteo, s[7]) // rien n'est renuméroté
        assertEquals(listOf(SorteDemande.Agenda, SorteDemande.Position), s.drop(8))
        val d = Demande(SorteDemande.Agenda)
        assertEquals(d, Wire.decodeDeConnect(Wire.encode(d)))
    }

    @Test fun idNonUuidIgnore() {
        assertNull(Wire.decodeVersConnect(Wire.encode(EnvoyerPoints("x", emptyList()))))
        assertNull(Wire.decodeVersConnect(Wire.encode(ChercherMontre("../x", true))))
        assertNull(Wire.decodeVersConnect(Wire.encode(EnvoyerAlarmes("1", emptyList()))))
        assertNull(Wire.decodeDeConnect(Wire.encode(EnvoiMontreEtat("x", QuoiEnvoi.POINTS, true))))
        assertNull(Wire.decodeDeConnect(Wire.encode(EnvoiMontreEtat(id, "autre", true))))
    }

    @Test fun pointsBornes() {
        val beaucoup = List(80) { PointMontre("P$it", 45.0, 5.0) } + PointMontre("faux", 91.0, 5.0)
        val m = Wire.decodeVersConnect(Wire.encode(EnvoyerPoints(id, beaucoup))) as EnvoyerPoints
        assertEquals(FonctionsMontre.POINTS_MAX, m.points.size)
        assertTrue(m.points.all { it.lat in -90.0..90.0 })
        val nom = (Wire.decodeVersConnect(Wire.encode(EnvoyerPoints(id, listOf(PointMontre("Été\u0007 à la Grande Traversée des Écrins", 45.0, 5.0, 20_000.0)))))
            as EnvoyerPoints).points.single()
        assertTrue(nom.nom.toByteArray(Charsets.UTF_8).size <= FonctionsMontre.NOM_POINT_OCTETS)
        assertTrue(nom.nom.startsWith("Été à la"))
        assertEquals(9_000.0, nom.alt!!, 0.0)
        val vide = (Wire.decodeVersConnect(Wire.encode(EnvoyerPoints(id, listOf(PointMontre("  ", 45.0, 5.0))))) as EnvoyerPoints).points.single()
        assertEquals("Point", vide.nom)
    }

    @Test fun alarmesBornees() {
        val l = List(12) { AlarmeMontre(6, it) } + AlarmeMontre(24, 0) + AlarmeMontre(7, 60)
        val m = Wire.decodeVersConnect(Wire.encode(EnvoyerAlarmes(id, l))) as EnvoyerAlarmes
        assertEquals(FonctionsMontre.ALARMES_MAX, m.alarmes.size)
        val une = (Wire.decodeVersConnect(Wire.encode(EnvoyerAlarmes(id, listOf(AlarmeMontre(7, 0, jours = 0xFF, son = "fanfare"))))) as EnvoyerAlarmes).alarmes.single()
        assertEquals(0x7F, une.jours)
        assertEquals(SonAlarme.SONNE_ET_VIBRE, une.son)
    }

    @Test fun agendaBorne() {
        val t = 1_796_500_000_000L
        val l = List(120) { EvenementMontre("É$it", t, t + 1) } + EvenementMontre("à l'envers", t, t - 1) + EvenementMontre("   ", t, t)
        val m = Wire.decodeVersConnect(Wire.encode(AgendaMontre(t, l))) as AgendaMontre
        assertEquals(FonctionsMontre.AGENDA_MAX, m.evenements.size)
        val long = (Wire.decodeVersConnect(Wire.encode(AgendaMontre(t, listOf(EvenementMontre("x".repeat(500) + "\n", t, t, lieu = " ")))))
            as AgendaMontre).evenements.single()
        assertEquals(FonctionsMontre.TITRE_MAX, long.titre.length)
        assertNull(long.lieu)
    }

    @Test fun positionHorsBornesIgnoree() {
        assertNull(Wire.decodeVersConnect(Wire.encode(PositionTelephone(1L, 95.0, 5.0))))
        assertNull(Wire.decodeVersConnect(Wire.encode(PositionTelephone(-1L, 45.0, 5.0))))
        val p = Wire.decodeVersConnect(Wire.encode(PositionTelephone(1L, 45.0, 5.0, precision = -3.0))) as PositionTelephone
        assertNull(p.precision)
    }

    @Test fun capacites() {
        assertTrue(FonctionsMontre.points(listOf("WAYPOINT_TRANSFER")))
        assertFalse(FonctionsMontre.points(listOf("COURSE_DOWNLOAD")))
        assertTrue(FonctionsMontre.trouver(listOf("FIND_MY_WATCH")))
        assertTrue(FonctionsMontre.agenda(listOf("CALENDAR")))
        assertTrue(FonctionsMontre.position(listOf("LOCATION_UPDATE")))
        assertFalse(FonctionsMontre.position(emptyList()))
        assertFalse(FonctionsMontre.alarmes(emptyList()))
        assertTrue(FonctionsMontre.alarmes(listOf("SYNC")))
        assertFalse(FonctionsMontre.alarmes(listOf("SYNC", "REALTIME_SETTINGS")))
        assertFalse(FonctionsMontre.PROFIL_VERS_MONTRE)
    }
}
