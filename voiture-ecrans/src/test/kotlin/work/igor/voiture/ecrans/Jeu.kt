package work.igor.voiture.ecrans

import work.igor.voiture.CodeDefaut
import work.igor.voiture.Defauts
import work.igor.voiture.Effacement
import work.igor.voiture.EtatFile
import work.igor.voiture.EtatLiaison
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Mesure
import work.igor.voiture.Moniteur
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps
import work.igor.voiture.Trajet
import java.util.TimeZone

/** Les états inventés des essais et des captures : aucune valeur de la maison. */
object Jeu {
    /** Un jeudi à 17:00 (UTC), l'heure des croquis. */
    const val MAINTENANT = 1_765_472_400_000L
    val ZONE: TimeZone = TimeZone.getTimeZone("UTC")

    private fun m(pid: Int, v: Double, il: Long = 1_000) = pid to Mesure(pid, v, MAINTENANT - il)

    val MESURES = mapOf(
        m(Pids.REGIME, 2150.0), m(Pids.VITESSE, 87.0), m(Pids.CHARGE, 46.0), m(Pids.COLLECTEUR, 162.0), m(Pids.DEBIT_AIR, 38.4),
        m(Pids.RAMPE, 84_000.0), m(Pids.EAU, 88.0), m(Pids.ADMISSION, 31.0), m(Pids.TENSION, 14.1), m(Pids.LAMBDA, 1.52),
    )
    val RALENTI = MESURES + mapOf(m(Pids.REGIME, 0.0), m(Pids.VITESSE, 0.0), m(Pids.CHARGE, 0.0), m(Pids.COLLECTEUR, 101.0), m(Pids.TENSION, 12.4))

    val MONITEURS = listOf("Système carburant", "Composants", "Sonde lambda", "Chauffage sonde", "EGR").map { Moniteur(it, true) }
    val SAIN = Defauts(false, listOf(CodeDefaut("P1351", "préchauffage (bougies)")), emptyList(), MONITEURS, MAINTENANT - 20_000, null)
    val EN_DEFAUT = Defauts(
        true, listOf(CodeDefaut("P0401", "recirculation des gaz : débit insuffisant"), CodeDefaut("P1351", "préchauffage (bougies)")),
        listOf(CodeDefaut("P0299", "suralimentation : pression trop basse")),
        MONITEURS.mapIndexed { i, x -> x.copy(complet = i < 3) }, MAINTENANT - 20_000, null,
    )

    fun trajet(debut: Long, fin: Long, actif: Boolean, km: Double = 55.9) = Trajet(
        id = debut, active = actif, startMs = debut, endMs = fin, distanceKm = km, drivingSeconds = (fin - debut) / 1000.0 * 0.9,
        idleSeconds = (fin - debut) / 1000.0 * 0.1, maxSpeedKmh = 131.0, maxRpm = 3400.0, maxCoolantC = 91.0, fuelLitres = km * 0.061,
        harshAccelerations = 1, harshBrakings = 0, overRevs = 0, coldOverRevs = 0, crankVoltage = 10.8,
        zeroTo100Seconds = null, eightyTo120Seconds = 47.1, fuelRateLh = 5.2, fuelL100 = 6.1,
    )
    val DERNIER = trajet(MAINTENANT - 30 * 3_600_000L, MAINTENANT - 30 * 3_600_000L + 97 * 60_000L, false)
    val EN_COURS = trajet(MAINTENANT - 24 * 60_000L, MAINTENANT, true, 31.4)

    val FILE_VIDE = EtatFile(0, 0, MAINTENANT - 4_000, false)
    val FILE_HORS_LIGNE = EtatFile(3, 0, MAINTENANT - 42 * 60_000L, true)

    val LECTURE = EtatVoiture(
        EtatLiaison.Lecture, "ELM327 mini", "KWP2000 rapide (5)", 82, MESURES, SAIN, EN_COURS, DERNIER,
        PositionVoiture(SourceGps.Telephone, 48.8566, 2.3522, MAINTENANT - 3_000, null), FILE_VIDE, null,
    )
    val CONTACT = LECTURE.copy(mesures = RALENTI, trajet = null)
    val ARRET = EtatVoiture.ARRET
    val RECHERCHE = ARRET.copy(liaison = EtatLiaison.Recherche, adaptateur = "ELM327 mini", dernierTrajet = DERNIER)
    val MOTEUR_COUPE = CONTACT.copy(liaison = EtatLiaison.AttenteMoteur, cycleMs = null, position = null)
    val COUPEE = LECTURE.copy(liaison = EtatLiaison.Coupee, cycleMs = null, trajet = null, position = null, message = "L'adaptateur ne répond plus.")
    val HORS_LIGNE = LECTURE.copy(file = FILE_HORS_LIGNE)
    val DEFAUTS = CONTACT.copy(defauts = EN_DEFAUT)
    fun efface(reussi: Boolean, message: String, a: Long = MAINTENANT) =
        CONTACT.copy(defauts = SAIN.copy(codes = emptyList(), effacement = Effacement(reussi, message, a)))

    /** Les derniers trajets du carnet : avec le téléphone (lieux, péages), puis l'autoradio seule. */
    val TRAJETS = TrajetsCarnet(MAINTENANT - 120_000, listOf(
        work.igor.commun.voiture.TrajetVu("t1", MAINTENANT - 5 * 3_600_000L, MAINTENANT - 5 * 3_600_000L + 11_100_000, 312.4, "Maison", "Lyon · Part-Dieu", 24.6, false, 17.2, 29.0, 84.0, true),
        work.igor.commun.voiture.TrajetVu("t2", MAINTENANT - 30 * 3_600_000L, MAINTENANT - 30 * 3_600_000L + 1_500_000, 18.2, "Bureau", "Maison", null, false, 1.1, 2.0, 91.0, true),
        work.igor.commun.voiture.TrajetVu("t3", MAINTENANT - 52 * 3_600_000L, MAINTENANT - 52 * 3_600_000L + 2_520_000, 41.0, null, null, 8.4, true, 2.6, null, 63.0, false),
        work.igor.commun.voiture.TrajetVu("t4", MAINTENANT - 75 * 3_600_000L, MAINTENANT - 75 * 3_600_000L + 600_000, 6.3, null, null, null, false, 0.5, null, 100.0, false),
    ))

    val CARNET = CarnetVu(
        a = MAINTENANT - 3_600_000L, km = 123_456,
        echeances = listOf(
            EcheanceVue("Vidange", 8_800, null, EtatEcheance.Ok), EcheanceVue("CT", null, 593, EtatEcheance.Ok),
            EcheanceVue("Filtre à air", 38_800, null, EtatEcheance.Ok), EcheanceVue("Filtre gasoil", 59_000, null, EtatEcheance.Ok),
            EcheanceVue("Distribution", 157_122, null, EtatEcheance.Ok),
        ),
        moisEur = 0.0,
        mois = listOf("2026-07" to 0.0, "2026-08" to 0.0, "2026-09" to 0.0, "2026-10" to 14.0, "2026-11" to 164.0, "2026-12" to 0.0).map { MoisVu(it.first, it.second) },
        pleins = listOf(PleinVu("2026-11-25", 59.0, 117.41), PleinVu("2026-11-02", 31.2, 46.80)),
        dernierTrajet = DernierTrajetVu(DERNIER.endMs, 55.9, 97, 8.7, 9.67),
        gestes = listOf(GesteCarnet.Plein, GesteCarnet.Vidange, GesteCarnet.FiltreGasoil, GesteCarnet.FiltreAir, GesteCarnet.Distribution, GesteCarnet.Controle),
    )
    val CARNET_PROCHE = CARNET.copy(echeances = CARNET.echeances.mapIndexed { i, e ->
        when (i) { 0 -> e.copy(resteKm = -200, etat = EtatEcheance.Depasse); 1 -> e.copy(resteJours = 21, etat = EtatEcheance.Bientot); else -> e }
    })

    val APPLICATIONS = listOf(
        ApplicationVue("nav", "Navigation", GenreApplication.Navigation, true), ApplicationVue("musique", "Musique", GenreApplication.Musique, true),
        ApplicationVue("radio", "Radio", GenreApplication.Radio, true), ApplicationVue("video", "Vidéos", GenreApplication.Video, true),
        ApplicationVue("son", "Son", GenreApplication.Son, true), ApplicationVue("cartes", "Cartes", GenreApplication.Navigation),
        ApplicationVue("direct", "Directs", GenreApplication.Video), ApplicationVue("web", "Navigateur", GenreApplication.Navigateur),
        ApplicationVue("boutique", "Applications", GenreApplication.Boutique), ApplicationVue("vehicule", "Véhicule", GenreApplication.Vehicule),
        ApplicationVue("android", "Réglages d'Android", GenreApplication.Reglages),
    )
    const val METEO_BIENTOT = "12 °C · couvert · pluie vers 15 h"
    val MOTEUR = MoteurUsine(150, 4000, 340, 1750)
    val REGLAGES = ReglagesAutoradio(
        vehicule = "Ma voiture",
        quiParleGuidage = "La voix d'Android parle : Igor n'a pas de voix réglée.",
        adaptateurs = listOf(
            AdaptateurVu("a", "ELM327 mini", "Classique · 00:1D:…", true), AdaptateurVu("b", "OBDII", "BLE", false),
            AdaptateurVu("c", "Téléphone", "pas un adaptateur", false),
        ),
        protocole = null,
        mesures = listOf(
            MesureReglee(Pids.REGIME, "Régime moteur", "tr/min", true), MesureReglee(Pids.VITESSE, "Vitesse", "km/h", true),
            MesureReglee(Pids.CHARGE, "Charge moteur", "%", true), MesureReglee(Pids.COLLECTEUR, "Pression collecteur admission", "kPa", true),
            MesureReglee(Pids.DEBIT_AIR, "Débit air", "g/s", true), MesureReglee(Pids.RAMPE, "Pression rampe injection", "kPa", true),
            MesureReglee(Pids.EAU, "Température liquide de refroidissement", "°C", false), MesureReglee(Pids.ADMISSION, "Température air admission", "°C", false),
            MesureReglee(Pids.TENSION, "Tension batterie", "V", false), MesureReglee(Pids.LAMBDA, "Lambda sonde 1", "λ", false),
            MesureReglee(0x21, "Distance avec voyant défaut", "km", false), MesureReglee(0x5E, "Consommation instantanée", "L/h", false),
        ),
        ignores = listOf(CodeIgnore("P1351", MAINTENANT - 16 * 86_400_000L)),
        allumes = setOf(
            Interrupteur.DemarrerAvecAutoradio, Interrupteur.Trajets, Interrupteur.ProposerReprendre, Interrupteur.ConnexionPermanente,
            Interrupteur.Notifications, Interrupteur.DemarrerSeul, Interrupteur.FiletDeSecurite, Interrupteur.EcranAccueil, Interrupteur.EcranAllume,
        ),
        positionFictive = true, gpsUsb = null, batterieIgnoree = false,
        site = "igor.exemple", appareil = "Autoradio", role = "autoradio",
        journal = listOf(
            "16:58:02 démarrage avec l'autoradio", "16:58:03 adaptateur trouvé (00:1D:…)", "16:58:05 protocole : KWP2000 rapide (5)",
            "16:58:09 12 mesures, 6 rapides", "16:58:10 lecture", "16:59:10 défauts lus : aucun nouveau",
        ),
        applications = APPLICATIONS, version = "1.1.0", moteur = MOTEUR,
        // L'ancien « micro des appels » allumé, migré : VC choisi à la main.
        micro = work.igor.voiture.ecrans.parler.ReglageMicro(work.igor.voiture.ecrans.parler.SourceMicro.Vc),
    )
    val TELEPHONE = TelephoneVu(true, 2, "Deux messages non lus", false, MusiqueVue("Musique", "Un morceau inventé", "Une artiste inventée", true))
}
