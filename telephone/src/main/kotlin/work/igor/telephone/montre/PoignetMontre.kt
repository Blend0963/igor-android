package work.igor.telephone.montre

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import work.igor.commun.guidage.GuidageEnCours
import work.igor.commun.montre.ClientMontre
import work.igor.commun.montre.FlechesMontre
import work.igor.commun.montre.MaisonPoignet
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.Notifier
import work.igor.connect.contrat.Retirer
import work.igor.connect.contrat.SorteDemande
import work.igor.telephone.Site

/**
 * Ce que la montre fait de plus en M2, branché une fois par processus avec la montre ([Montre.branche]) : la météo,
 * la musique, les flèches du guidage et la maison au poignet suivent l'état de la montre et ses réglages ;
 * [demande] reçoit les appuis de la montre qui ne sont pas des réponses à une notification du téléphone.
 */
object PoignetMontre {
    private var branche = false

    @Synchronized fun branche(ctx: Context, portee: CoroutineScope) {
        if (branche) return
        branche = true
        val c = ctx.applicationContext
        MeteoMontre.branche(c, portee)
        MusiqueMontre.branche(c, portee)
        GuidageMontre.branche(portee)
        MaisonMontre.branche(c, portee)
        QuestionsMontre.branche(c, portee)
        FinMontreApp.branche(c, portee)
    }

    /** Un appui de la montre (M2). Rien ne lève : une erreur ne fait rien. */
    fun demande(ctx: Context, d: Demande) {
        when (d.sorte) {
            SorteDemande.TrouverTelephone, SorteDemande.TrouverTelephoneFin -> TrouverMontre.demande(ctx, d.sorte)
            SorteDemande.Musique -> MusiqueMontre.commande(ctx, d.action)
            SorteDemande.Meteo -> MeteoMontre.demande(ctx)
            SorteDemande.Agenda -> FinMontreApp.demandeAgenda(ctx)
            SorteDemande.Position -> FinMontreApp.demandePosition(ctx)
            else -> {}
        }
    }
}

/**
 * La météo de la montre : demandée au site (igor-geo), à la position du téléphone arrondie à 0,01° si elle est connue
 * et permise (la dernière connue, jamais une recherche), sinon sans position (la maison). Envoyée à Connect à chaque
 * connexion de la montre, toutes les 30 minutes tant qu'elle est connectée, et quand elle la demande. Les erreurs ne
 * disent rien : la montre garde la précédente. Jamais de position dans le journal.
 */
object MeteoMontre {
    const val PERIODE_MS = 30 * 60_000L
    /** Une demande de la montre au plus par minute vers le site. */
    private const val DEMANDE_MIN_MS = 60_000L
    /** Une position plus vieille ne sert pas (le téléphone a sans doute bougé). */
    private const val POSITION_MAX_MS = 6 * 60 * 60_000L

    private val verrou = Mutex()
    @Volatile private var derniere = 0L
    private var portee: CoroutineScope? = null
    private var appli: Context? = null

    fun branche(ctx: Context, p: CoroutineScope) {
        portee = p; appli = ctx
        p.launch {
            combine(Montre.etat.map { it.connectee }, Montre.reglagesFlux.map { it.meteo }) { connectee, voulue -> connectee && voulue }
                .distinctUntilChanged()
                .collectLatest { actif ->
                    if (!actif) return@collectLatest
                    while (true) { envoie(ctx); delay(PERIODE_MS) }
                }
        }
    }

    fun demande(ctx: Context) {
        if (System.currentTimeMillis() - derniere < DEMANDE_MIN_MS) return
        portee?.launch { envoie(ctx.applicationContext) }
    }

    private suspend fun envoie(ctx: Context) {
        if (!Montre.reglages(ctx).meteo) return
        if (!verrou.tryLock()) return
        try {
            derniere = System.currentTimeMillis()
            val c = Site.client(ctx) ?: return
            try {
                val p = position(ctx)
                Montre.ordre(ClientMontre(c.porte()).meteo(p?.latitude, p?.longitude))
            } finally { Site.keep(ctx, c) }
        } catch (_: Exception) {
            Log.i("IgorMontre", "météo non obtenue")
        } finally { verrou.unlock() }
    }

    /** La dernière position connue d'Android, si Igor a le droit de la lire et qu'elle est récente ; sinon null. */
    internal fun position(ctx: Context): Location? {
        val fine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val grossiere = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !grossiere) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        return runCatching {
            lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
                .filter { System.currentTimeMillis() - it.time <= POSITION_MAX_MS }
                .maxByOrNull { it.time }
        }.getOrNull()?.also { work.igor.telephone.meteo.DernierePosition.garde(ctx, it) }
    }
}

/**
 * Les flèches du guidage d'Explorer sur la montre : le guidage publié dans `commun` ([GuidageEnCours]) donne une
 * notification par manœuvre (id fixe « guidage »), retirée à l'arrivée, à l'arrêt, ou quand le réglage s'éteint.
 * Le guidage tourne dans Explorer (module à part, Mapbox) : il passe par `commun`, sans dépendance de l'un à l'autre.
 */
object GuidageMontre {
    private val suivi = FlechesMontre.Suivi()

    fun branche(p: CoroutineScope) {
        p.launch {
            combine(GuidageEnCours.resume, Montre.reglagesFlux.map { it.flechesGuidage }.distinctUntilChanged()) { r, voulu -> r to voulu }
                .collect { (r, voulu) -> synchronized(suivi) { suit(if (voulu) r else null) } }
        }
    }

    private fun suit(r: work.igor.commun.guidage.ResumeGuidage?) {
        when (val o = suivi.suit(r)) {
            is FlechesMontre.Ordre.Montrer -> Montre.ordre(Notifier(FlechesMontre.ID, FlechesMontre.APP, o.titre, o.texte, emptyList(), System.currentTimeMillis()))
            FlechesMontre.Ordre.Retirer -> Montre.ordre(Retirer(FlechesMontre.ID))
            FlechesMontre.Ordre.Rien -> {}
        }
    }
}

