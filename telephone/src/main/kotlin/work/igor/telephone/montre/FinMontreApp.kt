package work.igor.telephone.montre

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import work.igor.commun.coeur.ClientAgenda
import work.igor.commun.explorer.LieuGarde
import work.igor.commun.explorer.LieuxGardesGeo
import work.igor.commun.explorer.LieuxGardesLocaux
import work.igor.commun.explorer.MagasinEnMemoire
import work.igor.commun.explorer.MesLieux
import work.igor.commun.montre.FonctionsTelephone
import work.igor.commun.montre.OubliMontre
import work.igor.commun.montre.ReglagesFonctions
import work.igor.connect.contrat.ChercherMontre
import work.igor.connect.contrat.EnvoiMontreEtat
import work.igor.connect.contrat.EnvoyerAlarmes
import work.igor.connect.contrat.EnvoyerPoints
import work.igor.connect.contrat.OublierPosition
import work.igor.connect.contrat.PositionTelephone
import work.igor.telephone.Site
import java.time.LocalDate
import java.util.UUID

/**
 * montre-fin § 4 dans l'application : l'agenda d'Igor et la position du téléphone donnés à Igor Connect (qui les sert à
 * la montre quand elle les demande), les points (maison et lieux choisis) et les alarmes envoyés à la demande, et
 * « Trouver la montre ». Les réglages ([ReglagesFonctions], profil compris) sont gardés dans les préférences « montre »
 * du téléphone : rien de ceci ne part au site. Le journal d'Android ne reçoit jamais ni position, ni titre, ni lieu.
 */
object FinMontreApp {
    private const val PREFS = "montre"
    private const val CLE = "fonctions"
    /**
     * L'agenda est relu au site toutes les 30 min tant que la montre est connectée et que son dernier diagnostic annonce
     * `CALENDAR` (et à sa demande).
     */
    const val PERIODE_AGENDA_MS = 30 * 60_000L
    private const val DEMANDE_MIN_MS = 60_000L

    private val _reglages = MutableStateFlow(ReglagesFonctions())
    val reglages: StateFlow<ReglagesFonctions> = _reglages.asStateFlow()

    /** Le dernier état d'un envoi (points, alarmes, trouver), pour l'écran. */
    private val _envoi = MutableStateFlow<EnvoiMontreEtat?>(null)
    val envoi: StateFlow<EnvoiMontreEtat?> = _envoi.asStateFlow()

    private val verrouAgenda = Mutex()
    @Volatile private var derniereDemandeAgenda = 0L
    private var portee: CoroutineScope? = null
    private var branche = false

    fun lis(ctx: Context): ReglagesFonctions =
        FonctionsTelephone.lis(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CLE, null))

    fun garde(ctx: Context, r: ReglagesFonctions) {
        val avant = _reglages.value
        val b = FonctionsTelephone.borne(r)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLE, FonctionsTelephone.json(b)).apply()
        _reglages.value = b
        if (avant.position != b.position) donnePosition(ctx)
        if (avant.agenda != b.agenda) portee?.launch { donneAgenda(ctx, demandee = false) }
    }

    /** Branché une fois par processus, avec la montre ([PoignetMontre.branche]). */
    @Synchronized fun branche(ctx: Context, p: CoroutineScope) {
        if (branche) return
        branche = true
        portee = p
        _reglages.value = lis(ctx)
        p.launch {
            // À chaque connexion : la position (ou son oubli), puis l'agenda toutes les 30 min tant qu'elle est là, seulement
            // si la montre annonce CALENDAR (sinon, l'agenda n'est lu au site que sur sa demande).
            val calendrier = Montre.diagnostic.map { d -> FonctionsTelephone.lireAgenda(true, d?.capacites, demandee = false) }
            combine(Montre.etat.map { it.connectee }, _reglages.map { it.agenda }, calendrier) { connectee, agenda, cal -> Triple(connectee, agenda, cal) }
                .distinctUntilChanged()
                .collectLatest { (connectee, agenda, cal) ->
                    if (!connectee) return@collectLatest
                    donnePosition(ctx)
                    if (!agenda || !cal) return@collectLatest
                    while (true) { donneAgenda(ctx, demandee = false); delay(PERIODE_AGENDA_MS) }
                }
        }
    }

    /** La montre a demandé l'agenda et Connect n'en a pas de récent (Demande Agenda). */
    fun demandeAgenda(ctx: Context) {
        if (System.currentTimeMillis() - derniereDemandeAgenda < DEMANDE_MIN_MS) return
        portee?.launch { donneAgenda(ctx.applicationContext, demandee = true) }
    }

    /** La montre a demandé la position et Connect n'en a pas de fraîche (Demande Position). */
    fun demandePosition(ctx: Context) = donnePosition(ctx.applicationContext)

    /**
     * L'agenda des 7 prochains jours, lu au site d'Igor, donné à Connect. Agenda éteint : une liste vide. Lu seulement
     * à la demande de la montre ([demandee]) ou si elle annonce `CALENDAR` ([FonctionsTelephone.lireAgenda]).
     */
    private suspend fun donneAgenda(ctx: Context, demandee: Boolean) {
        if (!verrouAgenda.tryLock()) return
        try {
            derniereDemandeAgenda = System.currentTimeMillis()
            val maintenant = System.currentTimeMillis()
            if (!_reglages.value.agenda) { Montre.ordre(FonctionsTelephone.agenda(emptyList(), maintenant)); return }
            if (!FonctionsTelephone.lireAgenda(true, Montre.diagnostic.value?.capacites, demandee)) return
            val c = Site.client(ctx) ?: return
            try {
                val auj = LocalDate.now()
                val l = ClientAgenda(c.porte()).evenements(auj, auj.plusDays(work.igor.connect.contrat.FonctionsMontre.AGENDA_JOURS.toLong()))
                Montre.ordre(FonctionsTelephone.agenda(l, maintenant))
            } finally { Site.keep(ctx, c) }
        } catch (_: Exception) {
            Log.i("IgorMontre", "agenda non obtenu")
        } finally { verrouAgenda.unlock() }
    }

    /**
     * Réglage éteint : Connect oublie la position et répond « pas de position » à la montre. Allumé : la dernière
     * position connue (jamais une recherche) ; sans position récente, rien (Connect répond « plus tard » et redemande).
     */
    private fun donnePosition(ctx: Context) {
        if (!_reglages.value.position) { Montre.ordre(OublierPosition); return }
        val p = MeteoMontre.position(ctx) ?: return
        Montre.ordre(PositionTelephone(p.time, p.latitude, p.longitude, p.altitude.takeIf { p.hasAltitude() }, p.accuracy.toDouble().takeIf { p.hasAccuracy() }))
    }

    /** Les lieux gardés d'igor-geo (maison, travail, les autres) ; rien sans site ou sans réseau. */
    suspend fun lieux(ctx: Context): MesLieux {
        val c = Site.client(ctx) ?: return MesLieux.VIDE
        return try {
            LieuxGardesGeo(c.geo(), LieuxGardesLocaux(MagasinEnMemoire())).liste()
        } catch (_: Exception) {
            MesLieux.VIDE
        } finally { Site.keep(ctx, c) }
    }

    /** Envoie les points (maison et lieux choisis) ; faux si rien à envoyer. */
    fun envoiePoints(maison: LieuGarde?, lieux: List<LieuGarde>): Boolean {
        val pts = FonctionsTelephone.points(_reglages.value, maison, lieux)
        if (pts.isEmpty()) return false
        _envoi.value = null
        Montre.ordre(EnvoyerPoints(UUID.randomUUID().toString(), pts))
        return true
    }

    /** Envoie les alarmes gardées ; faux s'il n'y en a pas. */
    fun envoieAlarmes(): Boolean {
        val a = _reglages.value.alarmes
        if (a.isEmpty()) return false
        _envoi.value = null
        Montre.ordre(EnvoyerAlarmes(UUID.randomUUID().toString(), a))
        return true
    }

    fun chercher(actif: Boolean) {
        _envoi.value = null
        Montre.ordre(ChercherMontre(UUID.randomUUID().toString(), actif))
    }

    fun recu(m: EnvoiMontreEtat) { _envoi.value = m }

    /**
     * « Oublier cet appareil » : Connect oublie l'agenda et la position donnés par le téléphone, et les réglages des
     * fonctions (lieux, alarmes, profil) s'en vont des préférences. Ils reviennent aux réglages par défaut.
     */
    fun oublieAppareil(ctx: Context) {
        OubliMontre.versConnect(System.currentTimeMillis()).forEach(Montre::ordre)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(CLE).apply()
        _reglages.value = ReglagesFonctions()
        _envoi.value = null
    }
}
