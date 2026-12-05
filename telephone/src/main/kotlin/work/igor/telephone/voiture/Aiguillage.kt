package work.igor.telephone.voiture

import work.igor.voiture.ecrans.ChampMoteur
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.ecrans.EcranSysteme
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.Interrupteur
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
    data object Envoyer : Suite
    data object Telephone : Suite
    data object Oublier : Suite
    data class Adaptateur(val id: String) : Suite
    /** [nom] : celui de `ObdProtocol` ; null : automatique. */
    data class Protocole(val nom: String?) : Suite
    data class Mesures(val rapides: Set<Int>, val lentes: Set<Int>) : Suite
    data class Ignorer(val code: String, val ignore: Boolean) : Suite
    data class Regler(val interrupteur: Interrupteur, val allume: Boolean) : Suite
    data class Carnet(val geste: Geste) : Suite
    data class Musique(val commande: CommandeMusique) : Suite
    data class Application(val id: String) : Suite
    data class Systeme(val ecran: EcranSysteme) : Suite
    /** Un chiffre d'usine réglé ici (null : effacé), et l'oubli de tous ceux réglés ici. */
    data class ChiffreMoteur(val champ: ChampMoteur, val valeur: Int?) : Suite
    data object ReprendreChiffres : Suite
    /** Le lanceur d'origine de l'autoradio (la sortie quand Igor est l'écran d'accueil). */
    data object AncienAccueil : Suite
    data class SansEffet(val raison: String) : Suite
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
        is GesteAutoradio.OuvrirApplication -> if (g.id in c.applications) Suite.Application(g.id) else Suite.SansEffet("Cette application n'est pas dans la liste.")
        GesteAutoradio.OuvrirTelephone -> if (c.appaire) Suite.Telephone else Suite.SansEffet(NON_APPAIRE)
        is GesteAutoradio.Systeme -> Suite.Systeme(g.ecran)
        GesteAutoradio.OublierAppareil -> if (c.appaire) Suite.Oublier else Suite.SansEffet(NON_APPAIRE)
        GesteAutoradio.AncienAccueil -> Suite.AncienAccueil
        is GesteAutoradio.ChiffreMoteur ->
            if (g.valeur?.let(g.champ::valide) == false) Suite.SansEffet("${g.champ.nom} : ${g.champ.bornes}.") else Suite.ChiffreMoteur(g.champ, g.valeur)
        GesteAutoradio.ReprendreChiffresIgor -> Suite.ReprendreChiffres
    }
}
