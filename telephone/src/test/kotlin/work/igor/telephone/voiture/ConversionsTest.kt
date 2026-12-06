package work.igor.telephone.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.ButtonAction
import work.igor.commun.ButtonSpec
import work.igor.commun.CallInfo
import work.igor.commun.CallStatus
import work.igor.commun.LinkStatus
import work.igor.commun.MediaCommand
import work.igor.commun.MediaInfo
import work.igor.commun.PhoneState
import work.igor.voiture.android.Adaptateur
import work.igor.voiture.android.Lien
import work.igor.voiture.ecrans.ChampMoteur
import work.igor.voiture.ecrans.CodeIgnore
import work.igor.voiture.ecrans.MusiqueVue
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.ecrans.EtatLien
import work.igor.voiture.ecrans.GenreApplication
import work.igor.voiture.ecrans.GesteCarnet
import work.igor.voiture.ecrans.MoteurUsine
import work.igor.voiture.envoi.Carburant
import work.igor.voiture.envoi.Carnet
import work.igor.voiture.envoi.DernierTrajet
import work.igor.voiture.envoi.Echeance
import work.igor.voiture.envoi.EtatEcheance
import work.igor.voiture.envoi.Geste
import work.igor.voiture.envoi.Meteo
import work.igor.voiture.envoi.MoisCarburant
import work.igor.voiture.envoi.Plein
import work.igor.voiture.envoi.Vehicule
import work.igor.voiture.ecrans.EtatEcheance as EtatVu

/** Les conversions entre ce que l'application garde et ce que les écrans de l'autoradio lisent. Valeurs inventées. */
class ConversionsTest {
    private val carnet = Carnet(
        a = 1_765_000_000_000, km = 123_456.6,
        echeances = listOf(Echeance("Vidange", 8_800.4, null, EtatEcheance.Ok), Echeance("Contrôle", null, -3.0, EtatEcheance.Depasse)),
        carburant = Carburant(
            moisEur = 42.5,
            mois = listOf(MoisCarburant("2026-11", 164.0), MoisCarburant("2026-10", null)),
            pleins = listOf(Plein("2026-11-25", 59.0, 117.41), Plein(null, 40.0, 70.0)),
        ),
        dernierTrajet = DernierTrajet(1_765_000_000_000, 55.9, 97.4, 8.7, 9.67),
        gestes = listOf(Geste.Plein, Geste.Vidange),
    )

    @Test fun `the logbook keeps its fields, rounded, and dates the copy by its reception`() {
        val vu = Conversions.carnet(carnet, recu = 1_765_000_123_000)
        assertEquals(1_765_000_123_000, vu.a)
        assertEquals(123_457, vu.km)
        assertEquals(listOf("Vidange" to 8_800, "Contrôle" to null), vu.echeances.map { it.nom to it.resteKm })
        assertEquals(listOf(null, -3), vu.echeances.map { it.resteJours })
        assertEquals(listOf(EtatVu.Ok, EtatVu.Depasse), vu.echeances.map { it.etat })
        assertEquals(42.5, vu.moisEur!!, 0.0)
        assertEquals(listOf(GesteCarnet.Plein, GesteCarnet.Vidange), vu.gestes)
        assertEquals(97, vu.dernierTrajet!!.dureeMin)
        assertEquals(55.9, vu.dernierTrajet!!.distanceKm!!, 0.0)
    }

    @Test fun `what the screens cannot draw is left out, never invented`() {
        val vu = Conversions.carnet(carnet, recu = 1)
        // Un mois sans montant, un plein sans date : pas de ligne
        assertEquals(listOf("2026-11"), vu.mois.map { it.mois })
        assertEquals(listOf("2026-11-25"), vu.pleins.map { it.date })
        // Un dernier trajet sans heure de fin : pas de trajet
        assertNull(Conversions.carnet(carnet.copy(dernierTrajet = carnet.dernierTrajet!!.copy(fin = null)), 1).dernierTrajet)
        assertNull(Conversions.carnet(carnet.copy(km = null, dernierTrajet = null), 1).km)
    }

    @Test fun `la meteo du bandeau - la temperature, la condition en francais, puis ce qui vient`() {
        val t = 1_765_000_000_000
        assertEquals("12 °C · couvert", Conversions.meteo(Meteo(12, "cloudy", ""), t, t))
        assertEquals("12 °C · couvert · pluie vers 15 h", Conversions.meteo(Meteo(12, "cloudy", "pluie vers 15 h"), t, t))
        assertEquals("-3 °C · neige", Conversions.meteo(Meteo(-3, "snowy", "  "), t, t))
        val mots = mapOf(
            "clear-night" to "dégagé", "sunny" to "ensoleillé", "partlycloudy" to "éclaircies", "cloudy" to "couvert", "fog" to "brouillard",
            "rainy" to "pluie", "pouring" to "forte pluie", "snowy" to "neige", "snowy-rainy" to "pluie et neige",
            "lightning" to "orage", "lightning-rainy" to "orage", "windy" to "vent", "hail" to "grêle",
        )
        for ((condition, mot) in mots) assertEquals("0 °C · $mot", Conversions.meteo(Meteo(0, condition, ""), t, t))
        // Une condition inconnue ou absente : la température seule (et ce qui vient, s'il y en a).
        assertEquals("12 °C", Conversions.meteo(Meteo(12, "exceptional", ""), t, t))
        assertEquals("12 °C", Conversions.meteo(Meteo(12, null, ""), t, t))
        assertEquals("12 °C · pluie vers 15 h", Conversions.meteo(Meteo(12, "tornade", "pluie vers 15 h"), t, t))
        // Sans température : la condition seule ; rien de connu : rien, plutôt qu'un « bientôt » sans le présent.
        assertEquals("brouillard", Conversions.meteo(Meteo(null, "fog", ""), t, t))
        assertNull(Conversions.meteo(Meteo(null, "tornade", "pluie vers 15 h"), t, t))
        assertNull(Conversions.meteo(null, t, t))
    }

    @Test fun `la meteo gardee de plus de trente minutes n'est plus montree`() {
        val t = 1_765_000_000_000
        val m = Meteo(12, "cloudy", "")
        assertEquals("12 °C · couvert", Conversions.meteo(m, recu = t, maintenant = t + 30 * 60_000))
        assertNull(Conversions.meteo(m, recu = t, maintenant = t + 30 * 60_000 + 1))
        // Une horloge remise à l'heure en arrière : la copie n'est pas « du futur » pour autant, mais elle n'est pas montrée au-delà.
        assertEquals("12 °C · couvert", Conversions.meteo(m, recu = t, maintenant = t - 60_000))
        assertNull(Conversions.meteo(m, recu = t, maintenant = t - 31 * 60_000))
    }

    @Test fun `le vehicule du site - son nom, et le moteur seulement avec ses quatre chiffres`() {
        val v = Vehicule("La Brouette", 90, 5000, 150, 2500)
        assertEquals("La Brouette", Conversions.vehicule(v, regle = ""))
        assertEquals(MoteurUsine(90, 5000, 150, 2500), Conversions.moteur(v))
        // Un chiffre manque : rien n'est estimé.
        assertNull(Conversions.moteur(v.copy(coupleNm = null)))
        assertNull(Conversions.moteur(v.copy(chevaux = null)))
        assertNull(Conversions.moteur(null))
        // Les chiffres du carnet, champ par champ (pour ne remplir que les champs vides de l'autoradio), dans leurs bornes
        assertEquals(mapOf(ChampMoteur.Chevaux to 90, ChampMoteur.RegimePuissance to 5000, ChampMoteur.RegimeCouple to 2500), Conversions.chiffresIgor(v.copy(coupleNm = 9_999)))
        assertEquals(emptyMap<ChampMoteur, Int>(), Conversions.chiffresIgor(null))
        // Sans nom donné par le site : celui réglé sur l'appareil, s'il y en a un.
        assertEquals("Ma voiture", Conversions.vehicule(v.copy(nom = null), regle = "Ma voiture"))
        assertEquals("", Conversions.vehicule(null, regle = ""))
        // Le carnet les porte jusqu'ici.
        val c = carnet.copy(meteo = Meteo(12, "cloudy", ""), vehicule = v)
        assertEquals("La Brouette", Conversions.vehicule(c.vehicule, ""))
    }

    @Test fun `the owner's phone - nothing received is null, and only what the site says is shown`() {
        assertNull(Conversions.telephone(null))
        val t = Conversions.telephone(PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo("Lecteur", "Un titre", "Quelqu'un", true)))!!
        assertTrue(t.present)
        assertEquals(0, t.messages)
        assertNull(t.dernierMessage)
        assertFalse(t.lectureAuto)
        assertEquals("Un titre", t.musique!!.titre)
        assertTrue(t.musique!!.joue)
        // Rien ne joue et rien n'est connu : pas de bloc musique
        assertNull(Conversions.telephone(PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo(null, null, null, false)))!!.musique)
    }

    @Test fun `the phone's messages - the count, who and which app for the card, never the text`() {
        val vieux = work.igor.commun.MessageVoiture("00000000-0000-4000-8000-000000000001", "Messagerie", "Camille", "Le texte secret A", 1_000, true)
        val recent = work.igor.commun.MessageVoiture("00000000-0000-4000-8000-000000000002", "SMS", "Dominique", "Le texte secret B", 2_000, false)
        val s = PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo(null, null, null, false), work.igor.commun.MessagesTelephone(7, listOf(recent, vieux)))
        val t = Conversions.telephone(s, lectureAuto = true)!!
        assertEquals(7, t.messages)
        assertEquals("Dominique · SMS", t.dernierMessage)
        assertTrue(t.lectureAuto)
        assertFalse(t.toString().contains("secret"))
        // Sans bloc (réglage éteint sur le téléphone, ou hors voiture) : zéro, rien d'inventé
        val sans = Conversions.telephone(PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo(null, null, null, false)), lectureAuto = false)!!
        assertEquals(0, sans.messages)
        assertNull(sans.dernierMessage)
        // Des non-lus sans liste (tous trop longs, laissés) : le nombre, pas de ligne
        val vide = Conversions.telephone(s.copy(messages = work.igor.commun.MessagesTelephone(2, emptyList())))!!
        assertEquals(2, vide.messages)
        assertNull(vide.dernierMessage)
        assertFalse(vide.lectureAuto)
    }

    @Test fun `the link - unpaired first, live when the stream or the last sending says so`() {
        assertEquals(EtatLien.NonAppaire, Conversions.lien(appaire = false, connexion = LinkStatus.Connected, joint = true))
        assertEquals(EtatLien.EnDirect, Conversions.lien(true, LinkStatus.Connected, null))
        assertEquals(EtatLien.EnDirect, Conversions.lien(true, LinkStatus.Off, true))
        assertEquals(EtatLien.HorsLigne, Conversions.lien(true, LinkStatus.Off, null))
        assertEquals(EtatLien.HorsLigne, Conversions.lien(true, LinkStatus.Connecting, false))
        // Le dernier envoi a échoué : hors ligne, même si le flux se croit encore ouvert
        assertEquals(EtatLien.HorsLigne, Conversions.lien(true, LinkStatus.Connected, false))
    }

    @Test fun `the protocol goes by its ELM327 number, and an unknown one is refused`() {
        assertNull(Conversions.numeroProtocole(null))
        assertNull(Conversions.numeroProtocole("AUTO"))
        assertEquals(5, Conversions.numeroProtocole("ISO_14230_KWP_FAST"))
        assertNull(Conversions.numeroProtocole("N_IMPORTE_QUOI"))
        assertEquals("ISO_15765_CAN_11_500", Conversions.nomProtocole(6))
        assertNull(Conversions.nomProtocole(99))
        assertNull(Conversions.nomProtocole(0))
    }

    @Test fun `the measures carry their French name and their pace`() {
        val m = Conversions.mesures(connues = setOf(0x0C, 0x0D, 0x05), rapides = setOf(0x0C, 0x42))
        assertEquals(listOf(0x05, 0x0C, 0x0D), m.map { it.pid })
        assertEquals(listOf(false, true, false), m.map { it.rapide })
        assertTrue(m.all { it.nom.isNotBlank() })
    }

    @Test fun `ignored codes are kept by code, with the day they were set aside`() {
        var l = Conversions.ignore(emptyList(), "P0101", true, 1_000)
        l = Conversions.ignore(l, "P0420", true, 2_000)
        l = Conversions.ignore(l, "P0101", true, 3_000)  // déjà ignoré : sa date reste
        assertEquals(listOf(CodeIgnore("P0101", 1_000), CodeIgnore("P0420", 2_000)), l)
        assertEquals(l, Conversions.ignores(Conversions.ecritIgnores(l)))
        assertEquals(listOf(CodeIgnore("P0420", 2_000)), Conversions.ignore(l, "P0101", false, 4_000))
        assertNull(Conversions.ecritIgnores(emptyList()))
        // Une mémoire abîmée ne rend que ce qui a la forme d'un code
        assertEquals(listOf(CodeIgnore("U0123", null)), Conversions.ignores("U0123:,<script>:1,P01:2,"))
        assertTrue(Conversions.codeValide("B1A2F"))
        assertFalse(Conversions.codeValide("p0101"))
    }

    @Test fun `the music command follows what plays`() {
        assertEquals(MediaCommand.Previous, Conversions.commande(CommandeMusique.Precedent))
        assertEquals(MediaCommand.Next, Conversions.commande(CommandeMusique.Suivant))
        assertEquals(MediaCommand.Toggle, Conversions.commande(CommandeMusique.LecturePause))
    }

    @Test fun `adapters are shown without their address`() {
        val a = Adaptateur("00:11:22:33:44:55", "Adaptateur d'essai", ble = false)
        val b = Adaptateur("66:77:88:99:AA:BB", null, ble = true, associe = false, lien = Lien.BLE)
        val vus = Conversions.adaptateurs(listOf(a, b), choisi = a.copy(nom = "Autre nom"))
        assertEquals(listOf(true, false), vus.map { it.choisi })
        assertEquals(listOf("Adaptateur d'essai", "Appareil sans nom"), vus.map { it.nom })
        assertTrue(vus.none { v -> listOf(v.nom, v.detail).any { it.contains("00:11") || it.contains("66:77") } })
        // L'adaptateur choisi n'est plus dans la liste (Bluetooth éteint) : il reste montré, choisi
        assertEquals(listOf(true), Conversions.adaptateurs(emptyList(), choisi = a).map { it.choisi })
    }

    @Test fun `applications get a pictogram by their kind, never a logo`() {
        assertEquals(GenreApplication.Navigation, Conversions.genre(Conversions.CATEGORIE_CARTES, "com.exemple.app", "Peu importe"))
        assertEquals(GenreApplication.Musique, Conversions.genre(Conversions.CATEGORIE_AUDIO, "com.exemple.app", "Peu importe"))
        assertEquals(GenreApplication.Video, Conversions.genre(Conversions.CATEGORIE_VIDEO, "com.exemple.app", "Peu importe"))
        assertEquals(GenreApplication.Radio, Conversions.genre(-1, "com.exemple.fmradio", "Radio FM"))
        assertEquals(GenreApplication.Reglages, Conversions.genre(-1, "com.android.settings", "Paramètres"))
        assertEquals(GenreApplication.Autre, Conversions.genre(-1, "com.exemple.truc", "Truc"))
    }

    @Test fun `Bluetooth is asked at run time from Android 12 only - a head unit that lies about its version is judged by its level`() {
        // Android 10 et 11 (les autoradios qui affichent « Android 13 ») : rien à demander pour lire
        assertEquals(emptyList<String>(), Permissions.lecture(29))
        assertEquals(emptyList<String>(), Permissions.lecture(30))
        assertEquals(listOf("android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH_SCAN"), Permissions.lecture(31))
        // Chercher : la localisation avant Android 12 (la recherche classique l'exige), le Bluetooth ensuite
        assertEquals(listOf("android.permission.ACCESS_FINE_LOCATION"), Permissions.recherche(30))
        assertEquals(listOf("android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH_SCAN"), Permissions.recherche(33))
        assertEquals(listOf("b"), Permissions.manquantes(listOf("a", "b")) { it == "a" })
    }

    @Test fun `the Updates tile opens the native screen for the administrator's phone only`() {
        val tuile = ButtonSpec("Mises à jour", "mdi:update", ButtonAction.Elsewhere)
        assertTrue(Tuiles.ouvreMaj(tuile, permis = true))
        assertFalse(Tuiles.ouvreMaj(tuile, permis = false))
        assertFalse(Tuiles.ouvreMaj(ButtonSpec("Sauvegardes", "mdi:backup-restore", ButtonAction.Elsewhere), permis = true))
        // Un bouton qui appelle un service reste un bouton de service, quelle que soit son icône
        assertFalse(Tuiles.ouvreMaj(ButtonSpec("Mises à jour", "mdi:update", ButtonAction.Service("script.turn_on", emptyList(), null)), permis = true))
    }

    @Test fun `the Discussions tile opens the threads, never a service button`() {
        assertTrue(Tuiles.ouvreFils(ButtonSpec("Discussions", "mdi:message-text", ButtonAction.Elsewhere)))
        assertFalse(Tuiles.ouvreFils(ButtonSpec("Discussions", "mdi:message-text", ButtonAction.Service("script.turn_on", emptyList(), null))))
        assertFalse(Tuiles.ouvreFils(ButtonSpec("Mises à jour", "mdi:update", ButtonAction.Elsewhere)))
    }

    @Test fun `l'ancien ecran d'accueil est le lanceur d'origine, jamais Igor ni l'ecran de secours d'Android`() {
        val nous = "work.igor.telephone"
        assertEquals(
            "org.exemple.lanceur" to "org.exemple.lanceur.Accueil",
            Conversions.ancienAccueil(listOf(nous to "$nous.Accueil", "com.android.settings" to "com.android.settings.FallbackHome", "org.exemple.lanceur" to "org.exemple.lanceur.Accueil"), nous),
        )
        assertNull(Conversions.ancienAccueil(listOf(nous to "$nous.Accueil", "com.android.settings" to "com.android.settings.FallbackHome"), nous))
        assertNull(Conversions.ancienAccueil(emptyList(), nous))
    }

    @Test fun `la musique se commande la ou elle est montree - sur l'autoradio, sinon sur le telephone`() {
        val locale = MusiqueVue("Lecteur", "Morceau d'ici", null, true)
        val tel = MusiqueVue("Musique", "Morceau du téléphone", null, true)
        assertEquals(CibleMusique.Locale, Conversions.cibleMusique(locale, tel, appaire = true))
        assertEquals(CibleMusique.Telephone, Conversions.cibleMusique(locale.copy(joue = false), tel, appaire = true))
        assertEquals(CibleMusique.Locale, Conversions.cibleMusique(locale.copy(joue = false), null, appaire = false))
        assertEquals(CibleMusique.Locale, Conversions.cibleMusique(locale.copy(joue = false), tel.copy(joue = false), appaire = true))
        assertEquals(CibleMusique.Telephone, Conversions.cibleMusique(null, null, appaire = true))
        assertEquals(CibleMusique.Aucune, Conversions.cibleMusique(null, tel, appaire = false))
    }

    @Test
    fun `le carnet donne les échéances d'Igor et le prix du litre du dernier plein complet`() {
        val c = work.igor.voiture.ecrans.CarnetVu(
            a = 0, km = 1000,
            echeances = listOf(work.igor.voiture.ecrans.EcheanceVue("Vidange", 800, null, work.igor.voiture.ecrans.EtatEcheance.Bientot)),
            moisEur = null, mois = emptyList(),
            pleins = listOf(
                work.igor.voiture.ecrans.PleinVu("2026-11-25", 40.0, null),
                work.igor.voiture.ecrans.PleinVu("2026-11-02", 50.0, 90.0),
            ),
            dernierTrajet = null, gestes = emptyList(),
        )
        assertEquals(listOf(work.igor.voiture.igor.EcheanceIgor("Vidange", 800.0, null)), Conversions.echeancesIgor(c))
        assertEquals(1.8, Conversions.prixLitre(c)!!, 1e-9)
        assertEquals(emptyList<Any>(), Conversions.echeancesIgor(null))
        assertNull(Conversions.prixLitre(c.copy(pleins = listOf(work.igor.voiture.ecrans.PleinVu("2026-11-25", 0.0, 10.0)))))
    }

    @Test fun `a phone gone from the car is shown absent, with nothing of what it said`() {
        val parti = Conversions.telephone(work.igor.commun.CarReport.EMPTY)!!
        assertEquals(false, parti.present); assertNull(parti.musique); assertEquals(0, parti.messages)
        val muet = Conversions.telephone(PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo("Lecteur", "Un titre", "Quelqu'un", true)), present = false)!!
        assertEquals(false, muet.present); assertNull(muet.musique)
        assertEquals(true, Conversions.telephone(PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo(null, null, null, false)))!!.present)
    }
}
