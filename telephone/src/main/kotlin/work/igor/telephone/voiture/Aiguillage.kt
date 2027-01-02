package work.igor.telephone.voiture

import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.guidage.GesteTrajet
import work.igor.voiture.conduite.Boite
import work.igor.voiture.ecrans.ChampMoteur
import work.igor.voiture.ecrans.lanceurs.BarreLanceurs
import work.igor.voiture.igor.ReglagesIgor
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.ecrans.EcranSysteme
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.Interrupteur
import work.igor.voiture.envoi.Elements
import work.igor.voiture.envoi.Geste
import work.igor.voiture.obd.ChoixMesures

/** Ce que l'aiguillage sait au moment d'un geste. */
data class Contexte(
    val appaire: Boolean,
    /** Les identifiants des adaptateurs montrés. */
    val adaptateurs: Set<String>,
    val adaptateurChoisi: Boolean,
    /** Les mesures que la voiture connaît, et celles gardées « rapides ». */
    val connues: Set<Int>,
    val rapides: Set<Int>,
    /** Les identifiants des applications montrées. */
    val applications: Set<String>,
)

/** Ce qu'un geste devient : une action précise, ou rien, avec la raison (dite à l'écran et notée au journal). */
sealed interface Suite {
    data object Demarrer : Suite
    data object Arreter : Suite
    data object Effacer : Suite
    data object Relire : Suite
    data object Rescanner : Suite
    data object Chercher : Suite
    data object Essayer : Suite
    /** L'essai des sources du micro (Réglages → Igor → Tester le micro). */
    data object EssaiMicro : Suite
    data class EssaiCan(val marche: Boolean) : Suite
    data class Sonde(val marche: Boolean) : Suite
    data object Bord : Suite
    data object Envoyer : Suite
    data object Oublier : Suite
    data class Adaptateur(val id: String) : Suite
    /** [nom] : celui de `ObdProtocol` ; null : automatique. */
    data class Protocole(val nom: String?) : Suite
    data class Mesures(val rapides: Set<Int>, val lentes: Set<Int>) : Suite
    data class Ignorer(val code: String, val ignore: Boolean) : Suite
    data class Regler(val interrupteur: Interrupteur, val allume: Boolean) : Suite
    data class Carnet(val geste: Geste) : Suite
    /** Le kilométrage recalé : mis dans la file, il part quand Igor répond. */
    data class Kilometrage(val km: Int) : Suite
    data class Plein(val litres: Double, val prixLitre: Double?, val km: Int) : Suite
    data class Musique(val commande: CommandeMusique) : Suite
    data class Application(val id: String) : Suite
    /** Un portail du boîtier branché sur l'USB de l'autoradio. */
    data class Portail(val numero: Int) : Suite
    /** Le portail de l'interphone, par le site. */
    data object PortailInterphone : Suite
    data class Systeme(val ecran: EcranSysteme) : Suite
    /** Un chiffre d'usine réglé ici (null : effacé), et l'oubli de tous ceux réglés ici. */
    data class ChiffreMoteur(val champ: ChampMoteur, val valeur: Int?) : Suite
    data object ReprendreChiffres : Suite
    /** Le lanceur d'origine de l'autoradio (la sortie quand Igor est l'écran d'accueil). */
    data object AncienAccueil : Suite
    data class SansEffet(val raison: String) : Suite
    /** Le tunnel vers la maison (TunnelAutoradio). */
    data class Tunnel(val geste: work.igor.voiture.ecrans.GesteTunnel) : Suite

    // ── La route guidée (bloc p8) ──
    /** Un geste de trajet pour le téléphone, par la télécommande du site. */
    data class Trajet(val geste: GesteTrajet) : Suite
    /** Le cran de la voix du guidage (réglage de l'autoradio). */
    data class Voix(val mode: ModeVoix) : Suite
    /** « Voix du guidage » : Igor ou Android. */
    data class VoixGuidage(val choix: work.igor.commun.explorer.guidage.ChoixVoix) : Suite
    /** Waze, avec ce lien (vérifié : celui de Waze). */
    data class Waze(val lien: String) : Suite
    /** Un geste de l'écran Route que le pilote fait lui-même (frise, vignette, itinéraire, Igor). */
    data class Route(val geste: GesteAutoradio) : Suite
    /** « Reprendre le trajet ? » : oui, nouveau trajet, ou null (la croix). */
    data class Reprise(val oui: Boolean?) : Suite
    data class Lanceurs(val barre: BarreLanceurs) : Suite
    /** Le nom d'un portail, gardé dans l'autoradio ; null : celui d'origine. */
    data class NomPortail(val numero: Int, val nom: String?) : Suite
    data class PlacePortail(val numero: Int, val lieu: work.igor.voiture.portail.LieuPortail?) : Suite
    data class Sensibilite(val sensibilite: work.igor.voiture.ecrans.parler.Sensibilite) : Suite
    /** « Micro de Parler à Igor » : la source et la méthode, gardées dans la mémoire de l'autoradio. */
    data class Micro(val reglage: work.igor.voiture.ecrans.parler.ReglageMicro) : Suite
    data class ReglesIgor(val reglages: ReglagesIgor) : Suite
    /** « Musique entendue », gardée avec les réglages de l'application (le volet de la voix la lit aussi). */
    data class MusiqueEntendue(val detection: work.igor.voiture.ecrans.parler.DetectionMusique) : Suite
    /** Les rapports saisis (null : revenir à l'apprentissage). */
    data class Rapports(val k: List<Double>?) : Suite
    data object OublierRapports : Suite
    data class Carburant(val carburant: work.igor.voiture.ecrans.route.Carburant) : Suite

    // ── Les messages du téléphone, lus à voix haute ──
    data object LireMessages : Suite
    data class ReponseMessage(val oui: Boolean) : Suite
    data object ArreterMessage : Suite
}

/**
 * L'aiguillage des gestes de l'autoradio (liste fermée, `GesteAutoradio`) : chacun aboutit ou est sans effet avec sa
 * raison. Sans Android : essayé geste par geste (AiguillageTest). Rien de ce qui touche la voiture ne dépend de
 * l'appairage ; seul ce qui passe par le site le demande.
 */
object Aiguillage {
    private const val NON_APPAIRE = "Cet autoradio n'est pas appairé à Igor."

    fun suit(g: GesteAutoradio, c: Contexte): Suite = when (g) {
        GesteAutoradio.DemarrerLecture -> Suite.Demarrer
        GesteAutoradio.ArreterLecture -> Suite.Arreter
        GesteAutoradio.EffacerDefauts -> Suite.Effacer
        GesteAutoradio.RelireDefauts -> Suite.Relire
        GesteAutoradio.Rescanner -> Suite.Rescanner
        GesteAutoradio.RechercherAdaptateurs -> Suite.Chercher
        GesteAutoradio.EssayerLiaison -> if (c.adaptateurChoisi) Suite.Essayer else Suite.SansEffet("Choisissez d'abord un adaptateur.")
        GesteAutoradio.EssayerMicro -> Suite.EssaiMicro
        is GesteAutoradio.EssayerCan -> Suite.EssaiCan(g.marche)
        is GesteAutoradio.EssayerSonde -> Suite.Sonde(g.marche)
        GesteAutoradio.OuvrirBord -> Suite.Bord
        GesteAutoradio.EnvoyerMaintenant -> if (c.appaire) Suite.Envoyer else Suite.SansEffet("$NON_APPAIRE Ce qui attend partira après l'appairage.")
        is GesteAutoradio.ChoisirAdaptateur -> if (g.id in c.adaptateurs) Suite.Adaptateur(g.id) else Suite.SansEffet("Cet adaptateur n'est plus dans la liste : relancez la recherche.")
        is GesteAutoradio.ChoisirProtocole -> {
            val numero = g.numero
            val nom = numero?.let(Conversions::nomProtocole)
            if (numero != null && nom == null) Suite.SansEffet("Protocole inconnu.") else Suite.Protocole(nom)
        }
        is GesteAutoradio.MesureRapide -> {
            val rapides = c.rapides intersect c.connues
            when {
                g.pid !in c.connues -> Suite.SansEffet("La voiture ne connaît pas cette mesure.")
                g.rapide && g.pid !in rapides && rapides.size >= ChoixMesures.RAPIDES_MAX ->
                    Suite.SansEffet("${ChoixMesures.RAPIDES_MAX} mesures rapides au plus : retirez-en une d'abord.")
                else -> (if (g.rapide) rapides + g.pid else rapides - g.pid).let { Suite.Mesures(it, c.connues - it) }
            }
        }
        is GesteAutoradio.IgnorerCode -> if (Conversions.codeValide(g.code)) Suite.Ignorer(g.code, g.ignore) else Suite.SansEffet("Ce n'est pas un code défaut.")
        // L'écran d'accueil compris (`DeviceRules.homeScreen`) : la sortie vers le lanceur d'origine reste dans « Plus ».
        is GesteAutoradio.Regler -> Suite.Regler(g.interrupteur, g.allume)
        is GesteAutoradio.Carnet -> Geste.de(g.geste.mot)?.let { Suite.Carnet(it) } ?: Suite.SansEffet("Ce geste n'existe pas dans le carnet.")
        // La musique peut jouer sur l'autoradio même : l'appairage n'est demandé que pour celle du téléphone (Autoradio).
        is GesteAutoradio.Musique -> Suite.Musique(g.commande)
        // Comme un geste du carnet : il attend dans la file, appairé ou non.
        is GesteAutoradio.RecalerKm ->
            if (g.km in 0..Elements.KM_MAX) Suite.Kilometrage(g.km) else Suite.SansEffet("Le kilométrage va de 0 à 2 000 000 km.")
        is GesteAutoradio.Plein ->
            if (g.litres in 0.1..100.0 && g.km in 0..999_999 && g.prixLitre.let { it == null || it in 0.0..4.0 }) Suite.Plein(g.litres, g.prixLitre, g.km)
            else Suite.SansEffet("Ce plein est hors des bornes.")
        // Tout se passe sur l'autoradio : ni appairage, ni site.
        // Celui de l'interphone passe par le site.
        is GesteAutoradio.OuvrirPortail -> when {
            g.numero != work.igor.voiture.portail.PortailVu.INTERPHONE -> Suite.Portail(g.numero)
            c.appaire -> Suite.PortailInterphone
            else -> Suite.SansEffet(NON_APPAIRE)
        }
        is GesteAutoradio.OuvrirApplication -> if (g.id in c.applications) Suite.Application(g.id) else Suite.SansEffet("Cette application n'est pas dans la liste.")
        is GesteAutoradio.Systeme -> Suite.Systeme(g.ecran)
        GesteAutoradio.OublierAppareil -> if (c.appaire) Suite.Oublier else Suite.SansEffet(NON_APPAIRE)
        GesteAutoradio.AncienAccueil -> Suite.AncienAccueil
        is GesteAutoradio.ChiffreMoteur ->
            if (g.valeur?.let(g.champ::valide) == false) Suite.SansEffet("${g.champ.nom} : ${g.champ.bornes}.") else Suite.ChiffreMoteur(g.champ, g.valeur)
        GesteAutoradio.ReprendreChiffresIgor -> Suite.ReprendreChiffres
        // La route guidée : le trajet part au téléphone par le site ; le reste se fait sur l'autoradio.
        is GesteAutoradio.Trajet -> if (c.appaire) Suite.Trajet(g.geste) else Suite.SansEffet(NON_APPAIRE)
        is GesteAutoradio.Voix -> Suite.Voix(g.mode)
        is GesteAutoradio.VoixGuidage -> Suite.VoixGuidage(g.choix)
        is GesteAutoradio.Waze -> if (lienWaze(g.lien)) Suite.Waze(g.lien) else Suite.SansEffet("Ce lien n'est pas celui de Waze.")
        is GesteAutoradio.PointFrise, GesteAutoradio.ToucheVignette, is GesteAutoradio.FermerAlerte, is GesteAutoradio.Itineraire, GesteAutoradio.BulleIgor, GesteAutoradio.OeilIgor,
        is GesteAutoradio.ActionEncart, GesteAutoradio.EffacerHistorique -> Suite.Route(g)
        is GesteAutoradio.Reprise -> Suite.Reprise(g.oui)
        is GesteAutoradio.NommerPortail -> Suite.NomPortail(g.numero, work.igor.voiture.portail.PortailVu.nomPropre(g.nom))
        is GesteAutoradio.PlacerPortail -> if (g.lieu?.valide == false) Suite.SansEffet("Position inconnue.") else Suite.PlacePortail(g.numero, g.lieu)
        is GesteAutoradio.Lanceurs -> Suite.Lanceurs(g.barre)
        is GesteAutoradio.ReglerSensibilite -> Suite.Sensibilite(g.sensibilite)
        is GesteAutoradio.ReglerMicro -> Suite.Micro(g.reglage)
        is GesteAutoradio.ReglerIgor -> Suite.ReglesIgor(g.reglages)
        is GesteAutoradio.ReglerMusique -> Suite.MusiqueEntendue(g.detection)
        is GesteAutoradio.Rapports -> if (g.k == null || Boite.valide(g.k) != null) Suite.Rapports(g.k) else Suite.SansEffet("Rapports : 1 à ${Boite.RAPPORTS_MAX} nombres croissants.")
        GesteAutoradio.OublierRapports -> Suite.OublierRapports
        is GesteAutoradio.ChoisirCarburant -> Suite.Carburant(g.carburant)
        // Les messages viennent du téléphone par le site : rien à lire sans appairage.
        GesteAutoradio.LireMessages -> if (c.appaire) Suite.LireMessages else Suite.SansEffet(NON_APPAIRE)
        is GesteAutoradio.ReponseMessage -> Suite.ReponseMessage(g.oui)
        GesteAutoradio.ArreterMessage -> Suite.ArreterMessage
        // Un geste sans effet ne coupe pas le tunnel pour rien.
        is work.igor.voiture.ecrans.GesteTunnel.EnDirect -> when (val s = suit(g.geste, c)) {
            is Suite.Application, is Suite.Waze -> Suite.Tunnel(g)
            is Suite.SansEffet -> s
            else -> Suite.SansEffet("Ce geste n'a pas besoin de quitter le tunnel.")
        }
        is work.igor.voiture.ecrans.GesteTunnel -> Suite.Tunnel(g)
    }

    /** Un lien de Waze, et rien d'autre : `https://waze.com/ul`, avec ou sans paramètres. */
    fun lienWaze(l: String): Boolean = l == "https://waze.com/ul" || l.startsWith("https://waze.com/ul?")
}
