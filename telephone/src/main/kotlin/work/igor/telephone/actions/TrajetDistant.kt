package work.igor.telephone.actions

import work.igor.commun.explorer.Socle

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome
import work.igor.commun.Capability
import work.igor.commun.Delivery
import work.igor.commun.PhoneAction
import work.igor.commun.SmsLimit
import work.igor.commun.explorer.SocleTrajets
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.PontGuidage
import work.igor.commun.guidage.Recu
import work.igor.commun.guidage.SuiteGeste
import work.igor.telephone.Explorer
import work.igor.telephone.Site
import work.igor.telephone.socle.SocleLink

/**
 * Le trajet piloté depuis l'autoradio (inventaire du 5 décembre 2026, § 5.3) : les quatre gestes `trajet_*` reçus par
 * la télécommande vont au moteur du guidage d'Explorer, par le pont de `commun` ([PontGuidage]) ; et, dans l'autre
 * sens, ce même pont reçoit de quoi publier le guidage ([branche]).
 *
 * C'est la carte du téléphone qui calcule : si Explorer n'est pas ouvert, « y aller » l'ouvre (comme le socle le
 * fait, et seulement si Android le permet : « Afficher par-dessus les autres applications ») puis attend son moteur ;
 * sinon l'autoradio reçoit un refus qui dit d'ouvrir Igor sur le téléphone. Une étape ou un choix sans Explorer sont
 * refusés (il n'y a ni guidage ni offre) ; arrêter n'a rien à arrêter.
 */
object TrajetDistant {
    /** Le temps laissé à Explorer pour s'ouvrir et lancer son moteur (la télécommande attend 12 s en tout). */
    const val ATTENTE_MS = 8_000L
    const val PAS_MS = 200L
    const val SANS_EXPLORER = "La carte du téléphone ne répond pas : ouvrez Igor sur le téléphone."
    const val HORS_VOITURE = "Le téléphone n'est pas dans la voiture."
    /** Le geste entier, ouverture d'Explorer comprise (le répartiteur en laisse 12). */
    const val BUDGET_MS = 10_000L
    const val GESTES_PAR_MINUTE = 6
    /** Six gestes `trajet_*` par minute au plus (« arrêter » n'est jamais retenu). */
    private val cadence = SmsLimit(GESTES_PAR_MINUTE, 60_000)

    /**
     * À appeler une fois au démarrage de l'application, à côté de SourceGeo : l'envoi signé de la trame, et « le
     * téléphone est dans la voiture » (déclencheur « voiture » connecté, capacité « télécommande » annoncée).
     */
    fun branche(ctx: Context) {
        val app = ctx.applicationContext
        // La carte de l'écran déporté choisie sur l'autoradio, gardée d'une ouverture à l'autre.
        PontGuidage.carteNoire.value = runCatching { prefs(app).getBoolean(CLE_CARTE_NOIRE, false) }.getOrDefault(false)
        PontGuidage.envoie = { t ->
            withContext(Dispatchers.IO) {
                val c = Site.client(app) ?: return@withContext Recu(0, Delivery.Failed("Ce téléphone n'est pas appairé."))
                c.sendGuidage(t).also { Site.keep(app, c) }
            }
        }
        // Croquis 157 : la route du guidage pour les outils de la voiture du cœur ; null la retire.
        PontGuidage.envoieTrace = { tr ->
            withContext(Dispatchers.IO) {
                val c = Site.client(app) ?: return@withContext false
                runCatching { if (tr == null) c.clearTrace() else c.sendTrace(tr) }.getOrDefault(false).also { Site.keep(app, c) }
            }
        }
        var vuA = 0L
        var permis = false
        PontGuidage.ouvreCarte = { ouvreExplorer(app) }
        PontGuidage.enVoiture = {
            // Les réglages ne sont relus que toutes les 5 s (la publication regarde quatre fois par seconde).
            val t = System.currentTimeMillis()
            if (t - vuA > 5_000) {
                vuA = t
                permis = runCatching { Capability.Remote in Abilities.announced(app) }.getOrDefault(false)
            }
            // Croquis 153 : le Bluetooth de la voiture seulement ; le socle ne fait que montrer la carte.
            permis && Socle.guidageEnVoiture(CarLink.connected.value)
        }
    }

    /** Une action `trajet_*` déjà vérifiée (capacité, arguments) : exécutée en moins de 10 s, hors du fil principal. */
    suspend fun run(ctx: Context, a: PhoneAction.Trajet): ActionOutcome =
        traite(a.geste, pont = { PontGuidage.gestes }, ouvre = { ouvreExplorer(ctx.applicationContext) }, enVoiture = { PontGuidage.enVoiture() }, cadence = cadence,
            garde = { noire -> PontGuidage.carteNoire.value = noire; runCatching { prefs(ctx.applicationContext).edit().putBoolean(CLE_CARTE_NOIRE, noire).apply() } })

    private const val CLE_CARTE_NOIRE = "carte-deportee-noire"
    private fun prefs(c: Context) = c.getSharedPreferences("explorer", Context.MODE_PRIVATE)

    /**
     * La logique, sans Android : [pont] rend le moteur d'Explorer s'il tourne, [ouvre] tente d'ouvrir Explorer et dit
     * s'il a pu le demander, [enVoiture] dit si le téléphone est dans la voiture (sinon seul « arrêter » passe),
     * [cadence] retient les gestes au-delà de six par minute. Le tout tient en [BUDGET_MS]. La couleur de la carte de
     * l'écran déporté ([GesteTrajet.Carte]) est seulement gardée ([garde]) : ni Explorer, ni voiture, ni cadence.
     */
    internal suspend fun traite(
        g: GesteTrajet,
        pont: () -> (suspend (GesteTrajet) -> SuiteGeste)?,
        ouvre: () -> Boolean,
        attenteMs: Long = ATTENTE_MS,
        enVoiture: () -> Boolean = { true },
        cadence: SmsLimit? = null,
        garde: (Boolean) -> Unit = {},
    ): ActionOutcome {
        if (g is GesteTrajet.Carte) { garde(g.noire); return ok() }
        if (g != GesteTrajet.Arreter) {
            if (!runCatching(enVoiture).getOrDefault(false)) return ActionOutcome.Err(ActionError.Refused, HORS_VOITURE)
            if (cadence != null && cadence.take() == null) return ActionOutcome.Err(ActionError.Limit, "Six demandes de trajet par minute : c'est la limite.")
        }
        return withTimeoutOrNull(BUDGET_MS) { traiteDans(g, pont, ouvre, attenteMs) } ?: ActionOutcome.Err(ActionError.Failed, SANS_EXPLORER)
    }

    private suspend fun traiteDans(
        g: GesteTrajet,
        pont: () -> (suspend (GesteTrajet) -> SuiteGeste)?,
        ouvre: () -> Boolean,
        attenteMs: Long,
    ): ActionOutcome {
        // Rouvrir la carte : seulement ouvrir Explorer (le guidage continue de tourner en fond).
        if (g == GesteTrajet.Ouvrir) return if (runCatching(ouvre).getOrDefault(false)) ok() else ActionOutcome.Err(ActionError.Failed, SANS_EXPLORER)
        var moteur = pont()
        if (moteur == null) when (g) {
            is GesteTrajet.Aller -> {
                if (!ouvre()) return ActionOutcome.Err(ActionError.Failed, SANS_EXPLORER)
                moteur = withTimeoutOrNull(attenteMs) { var m = pont(); while (m == null) { delay(PAS_MS); m = pont() }; m }
                    ?: return ActionOutcome.Err(ActionError.Failed, SANS_EXPLORER)
            }
            is GesteTrajet.Etape, is GesteTrajet.Etapes -> return ActionOutcome.Err(ActionError.Refused, "Pas de guidage en cours : choisissez d'abord une destination.")
            is GesteTrajet.Choisir -> return ActionOutcome.Err(ActionError.Refused, "Ces itinéraires ne sont plus proposés.")
            GesteTrajet.Arreter, GesteTrajet.Ouvrir, is GesteTrajet.Carte -> return ok()
        }
        val suite = withTimeoutOrNull(attenteMs) { runCatching { moteur(g) }.getOrNull() }
        return when (suite) {
            SuiteGeste.Fait -> ok()
            is SuiteGeste.Refuse -> ActionOutcome.Err(ActionError.Refused, suite.raison)
            null -> ActionOutcome.Err(ActionError.Failed, SANS_EXPLORER)
        }
    }

    /**
     * Explorer, en mode trajet si un trajet s'enregistre (le socle). Depuis l'arrière-plan, Android ne laisse ouvrir un
     * écran qu'avec « Afficher par-dessus les autres applications » ; sans elle, on ne tente rien.
     */
    private fun ouvreExplorer(c: Context): Boolean {
        if (!Explorer.present(c) || !Settings.canDrawOverlays(c)) return false
        val i = Intent().setComponent(ComponentName(c.packageName, "work.igor.explorer.ExplorerActivity"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (SocleTrajets.enCours.value != null) i.putExtra(SocleLink.EXTRA_MODE, SocleLink.MODE_TRAJET)
        return runCatching { c.startActivity(i) }.isSuccess
    }
}
