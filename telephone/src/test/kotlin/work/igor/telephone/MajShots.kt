package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.LanceIgor
import work.igor.commun.LanceMaison
import work.igor.commun.LigneMaison
import work.igor.commun.MajApplication
import work.igor.commun.MajEtat
import work.igor.commun.MajIgor
import work.igor.commun.MajLigneJournal
import work.igor.commun.MajMaison
import work.igor.commun.MajMaisonResume
import work.igor.commun.MajMaisonVue
import work.igor.commun.MajRegles
import work.igor.commun.MajTout
import work.igor.commun.PretIgor
import work.igor.commun.PretMaison
import work.igor.commun.RefusMaison
import java.time.ZoneId

/** « Mises à jour » (croquis 66) : chaque état de l'écran, valeurs inventées. Aucun jeton, aucune adresse dans les captures. */
class MajShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    private val zone = ZoneId.of("Europe/Paris")
    /** Le 5 décembre 2026 à 21:56, heure de Paris. */
    private val h = 1_796_504_160_000L
    private val min = 60_000L
    private val jeton = "0".repeat(32)
    private val id = "0123456789abcdef"

    private val journal = listOf(
        MajLigneJournal(h - (24 * 60 + 16) * min, "ok", "0.66.0", "0.66.1", "Téléphone d'essai"),
        MajLigneJournal(h - (3 * 24 * 60 - 69) * min, "ok", "0.65.2", "0.66.0", null),
    )
    private fun igor(installee: String? = "0.66.1", disponible: String? = "0.67.0", service: String = "pret", etat: MajEtat? = null, lignes: List<MajLigneJournal> = journal) =
        MajIgor(installee, disponible, h - 4 * min, installee != null && installee == disponible, service, etat, lignes)
    private val apk = MajApplication("1.0.8", h - 600 * min, "https://github.com/Blend0963/igor-android/releases/tag/v1.0.8")
    private fun tout(igor: MajIgor = igor(), application: MajApplication? = apk, maison: MajMaisonResume = MajMaisonResume(true, 4, 1)) = MajTout(h, igor, application, maison)

    private fun ligne(id: String, nom: String, genre: String, de: String, vers: String, enCours: Boolean = false, sauvegarde: Boolean = false, notes: Boolean = true, resume: String? = null) =
        MajMaison("update.$id", nom, genre, de, vers, enCours, if (enCours) 62 else null, resume, null, !enCours, sauvegarde, genre == "coeur" || genre == "systeme", notes, false)
    private val lignes = listOf(
        ligne("module_courtier", "Module · courtier MQTT", "module", "6.5.1", "6.5.2", enCours = true, sauvegarde = true),
        ligne("coeur", "Home Assistant Core", "coeur", "2026.11.3", "2026.12.0", sauvegarde = true),
        ligne("systeme", "Home Assistant OS", "systeme", "16.3", "16.4"),
        ligne("carte_pieces", "HACS · carte des pièces", "integration", "3.1.4", "3.2.0", resume = "Corrige l'affichage des pièces sans capteur."),
        ligne("prise_bureau", "Prise du bureau", "appareil", "1.4.0", "1.4.2", notes = false),
    )
    private val maison = MajMaisonVue(h, 31, lignes)
    private val depart = MajUi(lockSet = true, surCeTelephone = "1.0.7").lu(tout(), 0).maisonLue(maison)
    private fun etat(phase: String, code: String = "ok", retour: String = "aucun", depuis: Long = h - 40_000) = MajEtat(id, phase, code, "0.66.1", "0.67.0", depuis, retour)
    private val lance = depart.igorLance(LanceIgor(id, "0.67.0"), MajGeste.LanceIgor(jeton, "0.66.1", "0.67.0"), 0)

    private fun capture(ui: MajUi) = paparazzi.snapshot { MajView(ui, MajActions(), zone) }

    /** Écran 1 : Igor (installée, disponible, bouton), l'application (nouvel APK), Home Assistant. */
    @Test fun majEnsemble() = capture(depart)

    /** Écran 2 : la feuille montre ce que le site a rendu ; le verrou vient après. */
    @Test fun majConfirmerIgor() = capture(depart.igorPret(PretIgor(jeton, "0.66.1", "0.67.0", 120)))

    @Test fun majDemandee() = capture(lance)

    @Test fun majTelechargement() = capture(lance.suit(igor(etat = etat("telechargement")), 0, 6_000, h))

    /** Écran 3 : le site ne répond plus, l'écran attend. */
    @Test fun majEnCours() = capture(lance.suit(igor(etat = etat("telechargement")), 0, 6_000, h).suit(null, 40_000, 60_000))

    @Test fun majControle() = capture(lance.suit(igor(etat = etat("verification")), 0, 120_000, h))

    @Test fun majRetourEnCours() = capture(lance.suit(igor(etat = etat("retour", "sante")), 0, 200_000, h))

    @Test fun majFait() = capture(lance.suit(igor(installee = "0.67.0", etat = etat("fait")), 0, 150_000, h))

    /** Écran 4 : l'ancienne version est revenue seule ; le journal. */
    @Test fun majEchecRetour() {
        val rate = igor(etat = etat("echec", "retour-fait", "fait", h - 1 * min), lignes = listOf(MajLigneJournal(h - 1 * min, "retour-fait", "0.66.1", "0.67.0", "Téléphone d'essai")) + journal)
        capture(MajUi(lockSet = true, surCeTelephone = "1.0.8", journalOuvert = true).lu(tout(rate, maison = MajMaisonResume(true, 0, 0)), 0))
    }

    /** Le même échec, vu en direct par l'écran qui a lancé. */
    @Test fun majEchecSuivi() = capture(lance.suit(igor(etat = etat("echec", "retour-fait", "fait")), 0, 240_000, h))

    @Test fun majPanne() = capture(lance.suit(igor(etat = etat("panne", "retour-echoue", "echoue")), 0, 400_000, h))

    @Test fun majRefusAvantChangement() = capture(lance.suit(igor(etat = etat("echec", "image-absente")), 0, 9_000, h))

    @Test fun majSansReponse() = capture(lance.suit(null, MajRegles.MUET_MAX_MS, MajRegles.MUET_MAX_MS))

    @Test fun majSansNouvelles() = capture(lance.suit(igor(etat = etat("verification", depuis = h - 25 * min)), 0, 25 * min, h))

    /** Écran 7 : tout est à jour. */
    @Test fun majAJour() = capture(MajUi(lockSet = true, surCeTelephone = "1.0.8")
        .lu(tout(igor(installee = "0.67.0", disponible = "0.67.0"), maison = MajMaisonResume(true, 0, 0)), 0).maisonLue(MajMaisonVue(h, 35, emptyList())))

    /** Écran 7 : la version change aussi la machine (409 `intervention`). */
    @Test fun majIntervention() = capture(depart.lu(tout(igor(disponible = "0.68.0")), 0).demandeIgor().first.refuse(MajRegles.refus(409, "intervention"), "intervention"))

    @Test fun majServiceAbsent() = capture(depart.lu(tout(igor(installee = null, service = "absent", lignes = emptyList())), 0))

    /** Un refus qui se dit en une phrase (ici 429). */
    @Test fun majRefus() = capture(depart.demandeIgor().first.refuse(MajRegles.refus(429, "too soon"), "too soon"))

    @Test fun majVersionInconnue() = capture(depart.lu(tout(igor(disponible = null, lignes = emptyList()).copy(verifieeA = null), application = null, maison = MajMaisonResume(false, 0, 0)), 0))

    /** Écran 7 : pas de verrou réglé (il est un choix) : l'écran est le même, la feuille est la confirmation. */
    @Test fun majSansVerrou() = capture(depart.copy(lockSet = false).igorPret(PretIgor(jeton, "0.66.1", "0.67.0", 120)))

    /** Le site n'a pas encore les mises à jour (404). */
    @Test fun majSiteTropAncien() = capture(MajUi(lockSet = true).illisible(MajRegles.refus(404, null)))

    @Test fun majLecture() = capture(MajUi(lockSet = true))

    /** Écran 5 : un bouton par ligne, la progression, « Tout installer ». */
    @Test fun majMaison() = capture(depart.ouvreMaison().first)

    /** Écran 6 : la liste dans l'ordre du site, sans le cœur ni le système. */
    @Test fun majConfirmerMaison() = capture(depart.ouvreMaison().first.demandeTout().first.maisonPrete(PretMaison(jeton, 120, listOf(
        LigneMaison("update.carte_pieces", "HACS · carte des pièces", "3.1.4", "3.2.0", false, false),
        LigneMaison("update.prise_bureau", "Prise du bureau", "1.4.0", "1.4.2", false, false),
    ), emptyList())))

    /** Le cœur, seul : la sauvegarde d'abord, et la maison redémarre. */
    @Test fun majConfirmerCoeur() = capture(depart.ouvreMaison().first.demandeUne("update.coeur").first.maisonPrete(PretMaison(jeton, 120, listOf(
        LigneMaison("update.coeur", "Home Assistant Core", "2026.11.3", "2026.12.0", true, true),
    ), listOf(RefusMaison("update.module_courtier", "en cours")))))

    @Test fun majMaisonLancee() = capture(depart.ouvreMaison().first.maisonLancee(
        LanceMaison(listOf("update.carte_pieces"), listOf(RefusMaison("update.prise_bureau", "version changée"))), 0))

    @Test fun majMaisonRefus() = capture(depart.ouvreMaison().first.demandeTout().first.refuse(MajRegles.refus(409, "rien à installer"), "rien à installer"))

    @Test fun majMaisonSansSauvegarde() = capture(depart.ouvreMaison().first.basculeSauvegarde())

    @Test fun majMaisonAJour() = capture(depart.ouvreMaison().first.maisonLue(MajMaisonVue(h, 35, emptyList())))

    @Test fun majMaisonInjoignable() = capture(MajUi(lockSet = true).lu(tout(), 0).ouvreMaison().first.maisonIllisible(MajRegles.refus(502, "maison injoignable")))

    /** Les notes : du texte, tel quel. */
    @Test fun majNotes() = capture(depart.ouvreMaison().first.demandeNotes("update.carte_pieces").first
        .notesLues("update.carte_pieces", "## 3.2.0\n\n- Corrige l'affichage des pièces sans capteur.\n- [Lien](https://exemple.invalid) et <b>balises</b> restent du texte.\n\n## 3.1.5\n\n- Traductions."))
}
