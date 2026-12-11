package work.igor.connect.contrat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WireTest {
    private val flux = Flux(
        t = listOf(0, 1, 2),
        lat = listOf(45.1, 45.2, null),
        lon = listOf(5.1, 5.2, null),
        alt = listOf(200.0, 201.5, 203.0),
        bpm = listOf(120, 130, 140),
        cadence = listOf(80, 82, 84),
        vitesse = listOf(2.5, 2.6, 2.7),
        temp = emptyList(),
    )
    private val seance = Seance(
        id = "s-1-2", sport = "course", debut = 1_000L, dureeS = 3, distanceM = 10.0, dPlus = 3.0, dMoins = 0.0,
        calories = 1, poulsMoy = 130, poulsMax = 140, cadenceMoy = 82,
        tours = listOf(Tour(1_000L, 3, 10.0)), flux = flux, fitId = "f-1",
    )

    @Test fun allerRetourDeConnect() {
        val messages = listOf(
            Etat(connectee = true, batterie = 80, derniereSynchro = 5L, nom = "Instinct 2", direct = false),
            Pouls(t = 1L, bpm = 60, repos = 52),
            Disponible(id = "a", sorte = Sorte.Seance, taille = 42L),
            Demande(sorte = SorteDemande.Reponse, notification = "n1", action = "r1", texte = "J'arrive"),
        )
        for (m in messages) assertEquals(m, Wire.decodeDeConnect(Wire.encode(m)))
    }

    @Test fun allerRetourVersConnect() {
        val ordres = listOf(
            Notifier("n1", "SMS", "Paul", "Tu viens ?", listOf("Oui", "Non"), 3L),
            Retirer("n1"), Appel(EtatAppel.Sonne, "Paul"), Direct(true), Synchroniser, Oublier, Lire("a"), Accuser("a"),
            Appairer, Reglages(15), Annoncer,
        )
        for (o in ordres) assertEquals(o, Wire.decodeVersConnect(Wire.encode(o)))
    }

    @Test fun allerRetourDesDonnees() {
        val jour = Jour("2026-12-07", listOf(PointJour(1L, 60, 20, 80, 97, 14.5, 100)), repos = 52, pas = 100, calories = 2000)
        val nuit = Nuit("n-1", 0L, 10L, listOf(Phase(0L, 10L, TypePhase.Profond)), score = 80)
        assertEquals(jour, Wire.decodeJour(Wire.encode(jour)))
        assertEquals(nuit, Wire.decodeNuit(Wire.encode(nuit)))
        assertEquals(seance, Wire.decodeSeance(Wire.encode(seance)))
    }

    @Test fun uneVersionPlusRecenteEstIgnoree() {
        assertNull(Wire.decodeDeConnect("""{"v":2,"type":"pouls","t":1,"bpm":60}"""))
    }

    @Test fun unTypeInconnuEstIgnore() {
        assertNull(Wire.decodeDeConnect("""{"v":1,"type":"bonjour"}"""))
        assertNull(Wire.decodeVersConnect("""{"v":1,"type":"pouls","t":1,"bpm":60}"""))
    }

    @Test fun unJsonCasseEstIgnore() {
        assertNull(Wire.decodeDeConnect("{"))
        assertNull(Wire.decodeDeConnect("[]"))
        assertNull(Wire.decodeSeance("""{"v":1}"""))
    }

    @Test fun lesTextesSontBornes() {
        val n = Notifier("n", "a".repeat(500), "t".repeat(300), "x".repeat(5_000), List(9) { "r".repeat(100) }, 0L)
        val lu = Wire.decodeVersConnect(Wire.encode(n)) as Notifier
        assertEquals(1_000, lu.texte.length)
        assertEquals(200, lu.titre.length)
        assertEquals(8, lu.reponses.size)
        assertTrue(lu.reponses.all { it.length == 60 })
    }

    @Test fun unFluxBoiteuxEstRefuse() {
        val boiteux = seance.copy(flux = flux.copy(bpm = listOf(1)))
        assertNull(Wire.decodeSeance(Wire.encode(boiteux)))
    }

    @Test fun uneColonneVideEstPermise() {
        assertEquals(seance, Wire.decodeSeance(Wire.encode(seance)))
        assertTrue(Wire.decodeSeance(Wire.encode(seance))!!.flux.temp.isEmpty())
    }

    @Test fun unSportInconnuDevientAutre() {
        assertEquals("autre", Wire.decodeSeance(Wire.encode(seance.copy(sport = "curling")))!!.sport)
    }

    @Test fun tropDePointsEstRefuse() {
        val n = Flux.MAX_POINTS + 1
        val gros = Flux(t = List(n) { it }, lat = emptyList(), lon = emptyList(), alt = emptyList(), bpm = List(n) { 60 },
            cadence = emptyList(), vitesse = emptyList(), temp = emptyList())
        assertNull(Wire.decodeSeance(Wire.encode(seance.copy(flux = gros))))
    }

    @Test fun leFichierAnnonceSonIdentifiant() {
        val f = Fichier("a", Sorte.Fit)
        assertEquals(f, Wire.decodeFichier(Wire.encode(f)))
    }

    // ---------- M2 : météo, musique, trouver le téléphone ----------

    private val meteo = Meteo(
        lieu = "Ici", t = 1_000L,
        maintenant = Temps(1_000L, 12.5, 3, ventKmh = 10.0, ventDir = 270, humidite = 80, pluieProba = 20, ressentie = 11.0),
        heures = listOf(Temps(4_600_000L, 13.0, 61)),
        jours = listOf(JourMeteo("2026-12-08", 4.0, 14.0, 2, 30)),
    )

    @Test fun laMeteoFaitLAllerRetour() {
        assertEquals(meteo, Wire.decodeVersConnect(Wire.encode(meteo)))
    }

    @Test fun laMeteoEstBornee() {
        val longue = meteo.copy(lieu = "x".repeat(500), heures = List(100) { Temps(it.toLong(), 1.0, 0) }, jours = List(30) { JourMeteo("2026-12-08", 0.0, 1.0, 0) })
        val lu = Wire.decodeVersConnect(Wire.encode(longue)) as Meteo
        assertEquals(Wire.TITRE_MAX, lu.lieu.length)
        assertEquals(Meteo.HEURES_MAX, lu.heures.size)
        assertEquals(Meteo.JOURS_MAX, lu.jours.size)
    }

    @Test fun laMusiqueFaitLAllerRetourEtEstBornee() {
        val m = Musique(lecture = true, titre = "Un titre", artiste = "Quelqu'un", album = "Un album", dureeS = 200, positionS = 12, volume = 40)
        assertEquals(m, Wire.decodeVersConnect(Wire.encode(m)))
        val lu = Wire.decodeVersConnect(Wire.encode(m.copy(titre = "t".repeat(900), volume = 150))) as Musique
        assertEquals(Wire.TITRE_MAX, lu.titre!!.length)
        assertEquals(100, lu.volume)
    }

    @Test fun lesNouvellesDemandesFontLAllerRetour() {
        for (d in listOf(
            Demande(SorteDemande.TrouverTelephone),
            Demande(SorteDemande.TrouverTelephoneFin),
            Demande(SorteDemande.Musique, action = CommandeMusique.SUIVANT),
            Demande(SorteDemande.Meteo),
        )) assertEquals(d, Wire.decodeDeConnect(Wire.encode(d)))
    }

    @Test fun uneSorteDeDemandeInconnueEstIgnoree() {
        assertNull(Wire.decodeDeConnect("""{"v":1,"type":"demande","sorte":"Voler"}"""))
    }

    @Test fun `un pouls valide est entre 25 et 240, 255 (aucune mesure) ne l est pas`() {
        assertTrue(Pouls.valide(72))
        assertTrue(Pouls.valide(25))
        assertTrue(Pouls.valide(240))
        assertFalse(Pouls.valide(255))
        assertFalse(Pouls.valide(0))
        assertFalse(Pouls.valide(null))
    }
}

class WireActivitesTest {
    private val flux = Flux(t = listOf(0, 1))
    private val seance = Seance(id = "s-1-2", sport = "autre", debut = 1_000L, dureeS = 1, flux = flux)

    @Test fun `une seance d avant, sans type, se lit encore`() {
        val vieux = """{"v":1,"type":"seance","id":"s-1-2","sport":"course","debut":1000,"dureeS":1,"flux":{"t":[0,1]}}"""
        val s = Wire.decodeSeance(vieux)!!
        assertNull(s.activite); assertNull(s.sportFit); assertNull(s.sousSportFit); assertNull(s.nomProfil)
    }

    @Test fun `le type et le profil brut font l aller et retour`() {
        val s = seance.copy(activite = "tactique", sportFit = 45, sousSportFit = 0, nomProfil = "Tactique")
        assertEquals(s, Wire.decodeSeance(Wire.encode(s)))
    }

    @Test fun `les champs facultatifs sont bornes`() {
        val s = Wire.decodeSeance(Wire.encode(seance.copy(activite = "Pas une clé!", sportFit = 900, sousSportFit = -1,
            nomProfil = "  Un​ nom\n" + "x".repeat(100))))!!
        assertNull(s.activite); assertNull(s.sportFit); assertNull(s.sousSportFit)
        assertEquals(Seance.NOM_PROFIL_MAX, s.nomProfil!!.length)
        assertTrue(s.nomProfil!!.startsWith("Un nom x"))
        assertNull(Wire.decodeSeance(Wire.encode(seance.copy(nomProfil = " ​ ")))!!.nomProfil)
    }

    @Test fun `un jour d avant n a pas de detection, un jour recent les garde bornees`() {
        val vieux = """{"v":1,"type":"jour","date":"2026-12-07","points":[]}"""
        assertEquals(emptyList<Detection>(), Wire.decodeJour(vieux)!!.detections)
        val j = Jour("2026-12-07", emptyList(), detections = listOf(
            Detection(1_000L, 1_200, "marche"), Detection(-1L, 600, "marche"), Detection(1L, 0, "marche"), Detection(1L, 600, "Mauvais"),
        ))
        assertEquals(listOf(Detection(1_000L, 1_200, "marche")), Wire.decodeJour(Wire.encode(j))!!.detections)
        val trop = Jour("2026-12-07", emptyList(), detections = List(150) { Detection(it * 1_000L, 900, "marche") })
        assertEquals(Jour.MAX_DETECTIONS, Wire.decodeJour(Wire.encode(trop))!!.detections.size)
    }
}
