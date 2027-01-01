package work.igor.commun.explorer

import work.igor.commun.liaison.OrdreLiaison
import work.igor.commun.liaison.ResultatLiaison

/*
 * La montée en voiture (validée par l'utilisateur) : l'autoradio est démarré OU la voiture est démarrée, ET le téléphone
 * est posé sur le socle (charge sans fil) → le téléphone allume tout seul son Bluetooth et se connecte à l'appareil
 * Bluetooth de la voiture (par Igor Liaison) ; c'est la connexion qui dit « dans la voiture » (Socle.dansLaVoiture).
 * Sans Liaison, ou si elle échoue : la demande d'Android (une notification à toucher) et, faute de connexion, la
 * notification « Téléphone non connecté à la voiture ». La logique est ici, en Kotlin pur ; le téléphone (module
 * telephone, socle/MonteeLink) n'y met qu'Android.
 *
 * Pas de boucle : une seule chaîne par montée sur le socle (quitté moins de [MonteeVoiture.QUITTE_MS], il n'a pas été
 * quitté) ; rien si le téléphone est déjà connecté à la voiture ; un Bluetooth éteint par la personne n'est pas rallumé
 * avant la prochaine montée.
 */

/** Ce que le téléphone sait à un instant. */
data class EntreesMontee(
    /** Le réglage allumé, sur un téléphone, l'appareil de la voiture choisi et le Bluetooth permis. */
    val voulu: Boolean,
    /** Posé sur un chargeur sans fil. */
    val surSocle: Boolean,
    /** Le site dit que la voiture du même propriétaire tourne (`event: voiture`). */
    val voitureEnMarche: Boolean,
    /** Le site dit que l'autoradio du même propriétaire est en ligne (`event: autoradio` ; un site ancien ne le dit pas). */
    val autoradioEnLigne: Boolean,
    /** Le Bluetooth du téléphone est allumé. */
    val bluetooth: Boolean,
    /** Connecté à l'appareil Bluetooth de la voiture. */
    val connecte: Boolean,
    /** Igor Liaison est installée et répond (permission accordée). */
    val liaison: Boolean,
)

/** Ce que le téléphone doit faire. */
sealed interface GesteMontee {
    /** Liaison : ALLUME. */
    data object Allume : GesteMontee
    /** Liaison : CONNECTE avec l'adresse de la voiture. */
    data object Connecte : GesteMontee
    /** La notification qui ouvre la demande d'Android d'allumer le Bluetooth. */
    data object DemandeAllumage : GesteMontee
    /** La notification « Téléphone non connecté à la voiture » (elle ouvre les réglages Bluetooth). */
    data object NonConnecte : GesteMontee
    /** Retirer ces deux notifications. */
    data object Efface : GesteMontee
}

enum class PhaseMontee {
    /** Rien en cours. */
    Repos,
    /** Liaison allume le Bluetooth. */
    Allumage,
    /** La personne est priée de l'allumer (notification). */
    DemandeUtilisateur,
    /** Liaison a demandé la connexion : on attend celle de la voiture. */
    Connexion,
    /** Entre deux essais. */
    Pause,
    /** Sans Liaison : on attend qu'Android se connecte lui-même à la voiture. */
    Attente,
    /** Connecté à la voiture. */
    Connecte,
    /** Abandonné pour cette montée (notification montrée, ou Bluetooth éteint par la personne). */
    Echec,
}

class MonteeVoiture(
    private val attenteMs: Long = ATTENTE_MS,
    private val essais: Int = ESSAIS,
    private val entreEssaisMs: Long = ENTRE_ESSAIS_MS,
    private val allumageMs: Long = ALLUMAGE_MS,
    private val demandeMs: Long = DEMANDE_MS,
    private val quitteMs: Long = QUITTE_MS,
) {
    var phase = PhaseMontee.Repos
        private set
    private var e: EntreesMontee? = null
    /** Sur le socle (montée en cours) ; depuis quand il est quitté ; la chaîne déjà lancée pour cette montée. */
    private var monte = false
    private var quitteDepuis: Long? = null
    private var faite = false
    private var depuis = 0L
    private var essai = 0
    /** Une de nos notifications est montrée. */
    private var alerte = false

    private val enCours get() = phase in setOf(PhaseMontee.Allumage, PhaseMontee.DemandeUtilisateur, PhaseMontee.Connexion, PhaseMontee.Pause, PhaseMontee.Attente)

    fun etat(entrees: EntreesMontee, t: Long): List<GesteMontee> {
        e = entrees
        return avance(t)
    }

    /** À appeler régulièrement (toutes les quelques secondes) : les délais. */
    fun tic(t: Long): List<GesteMontee> = avance(t)

    /** La réponse de Liaison à un ordre. */
    fun resultat(ordre: OrdreLiaison, r: ResultatLiaison, t: Long): List<GesteMontee> {
        val g = mutableListOf<GesteMontee>()
        when {
            ordre == OrdreLiaison.Allume && phase == PhaseMontee.Allumage && r != ResultatLiaison.Ok -> demande(g, t)
            ordre == OrdreLiaison.Connecte && phase == PhaseMontee.Connexion && (r == ResultatLiaison.NonAppaire || r == ResultatLiaison.Inconnu) -> echec(g)
            // Refusée ou en erreur : Android peut encore se connecter de lui-même ; le délai tranche.
            else -> {}
        }
        return g
    }

    private fun avance(t: Long): List<GesteMontee> {
        val e = e ?: return emptyList()
        val g = mutableListOf<GesteMontee>()
        // Le socle : quitté moins de QUITTE_MS, il n'a pas été quitté (le téléphone a glissé).
        if (e.surSocle) quitteDepuis = null else if (monte && quitteDepuis == null) quitteDepuis = t
        quitteDepuis?.let { q ->
            if (t - q >= quitteMs) {
                monte = false; faite = false; quitteDepuis = null; phase = PhaseMontee.Repos
                efface(g)
            }
        }
        if (e.surSocle) monte = true
        if (!e.voulu) {
            phase = PhaseMontee.Repos; faite = false
            efface(g)
            return g
        }
        // Retiré du socle pendant la chaîne : abandonnée ; reposé, elle reprend du début.
        if (!e.surSocle && enCours) {
            phase = PhaseMontee.Repos; faite = false
            efface(g)
            return g
        }
        if (e.connecte) {
            if (e.surSocle) faite = true
            if (phase != PhaseMontee.Repos || e.surSocle) phase = PhaseMontee.Connecte
            efface(g)
            return g
        }
        when (phase) {
            PhaseMontee.Repos -> if (e.surSocle && !faite && (e.voitureEnMarche || e.autoradioEnLigne)) {
                faite = true
                essai = 0
                when {
                    e.bluetooth -> connecte(g, e, t)
                    e.liaison -> { phase = PhaseMontee.Allumage; depuis = t; g += GesteMontee.Allume }
                    else -> demande(g, t)
                }
            }
            PhaseMontee.Allumage -> when {
                e.bluetooth -> connecte(g, e, t)
                t - depuis >= allumageMs -> demande(g, t)
            }
            PhaseMontee.DemandeUtilisateur -> when {
                e.bluetooth -> { efface(g); connecte(g, e, t) }
                t - depuis >= demandeMs -> { phase = PhaseMontee.Echec; efface(g) }
            }
            PhaseMontee.Connexion, PhaseMontee.Attente, PhaseMontee.Pause -> when {
                // Éteint par la personne pendant la chaîne : respecté, sans notification.
                !e.bluetooth -> phase = PhaseMontee.Echec
                phase == PhaseMontee.Pause -> if (t - depuis >= entreEssaisMs) connecte(g, e, t)
                t - depuis >= attenteMs -> if (essai < essais) { phase = PhaseMontee.Pause; depuis = t } else echec(g)
            }
            PhaseMontee.Connecte, PhaseMontee.Echec -> {}
        }
        return g
    }

    /** Un essai de connexion : Liaison la demande ; sans elle, on attend celle d'Android. */
    private fun connecte(g: MutableList<GesteMontee>, e: EntreesMontee, t: Long) {
        essai++
        depuis = t
        if (e.liaison) { phase = PhaseMontee.Connexion; g += GesteMontee.Connecte } else phase = PhaseMontee.Attente
    }

    private fun demande(g: MutableList<GesteMontee>, t: Long) {
        phase = PhaseMontee.DemandeUtilisateur
        depuis = t
        alerte = true
        g += GesteMontee.DemandeAllumage
    }

    private fun echec(g: MutableList<GesteMontee>) {
        phase = PhaseMontee.Echec
        alerte = true
        g += GesteMontee.NonConnecte
    }

    private fun efface(g: MutableList<GesteMontee>) {
        if (!alerte) return
        alerte = false
        g += GesteMontee.Efface
    }

    companion object {
        /** L'instant présent en une ligne : sans le socle, sans Igor ou sans la voiture, rien ne part. */
        fun resume(surSocle: Boolean, voiture: Boolean, autoradio: Boolean, lienIgor: Boolean): String =
            (if (surSocle) "sur le socle" else "hors du socle") + " · " + when {
                !lienIgor -> "Igor hors ligne"
                autoradio -> "autoradio en ligne"
                voiture -> "voiture démarrée"
                else -> "autoradio hors ligne"
            }

        /** L'attente de la connexion de la voiture, à chaque essai. */
        const val ATTENTE_MS = 30_000L
        const val ESSAIS = 2
        const val ENTRE_ESSAIS_MS = 10_000L
        /** L'attente du Bluetooth allumé par Liaison. */
        const val ALLUMAGE_MS = 15_000L
        /** La demande faite à la personne : abandonnée sans bruit après 5 minutes. */
        const val DEMANDE_MS = 5 * 60_000L
        /** Hors du socle moins longtemps que cela : la même montée. */
        const val QUITTE_MS = 60_000L
    }
}
