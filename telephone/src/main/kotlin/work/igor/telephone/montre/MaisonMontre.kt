package work.igor.telephone.montre

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.igor.commun.Board
import work.igor.commun.EntityState
import work.igor.commun.Landing
import work.igor.commun.Outcome
import work.igor.commun.TileSpec
import work.igor.commun.montre.MaisonPoignet
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.Retirer
import work.igor.connect.contrat.SorteDemande
import work.igor.telephone.House
import work.igor.telephone.Site

/**
 * La maison au poignet (éteinte par défaut) : la notification « La maison » (l'état court des tuiles choisies et leurs
 * actions en réponses), envoyée à la connexion de la montre et au changement des réglages, renvoyée après chaque
 * action. Une réponse de la montre fait exactement ce que ferait le toucher de la tuile ([MaisonPoignet], `tapOf`),
 * par le même chemin (le site, `/site/app/service`, signé et vérifié selon le rôle du téléphone) ; une réponse qui ne
 * correspond plus, ou refusée, devient « Confirmez sur le téléphone ». Jamais l'alarme ni une serrure.
 */
object MaisonMontre {
    /** Le temps laissé à la maison pour changer avant de relire les états (une lampe répond en moins d'une seconde). */
    private const val APRES_ACTION_MS = 2_000L
    /** Le refus montré, puis la notification ordinaire revient (avec ses réponses). */
    private const val APRES_REFUS_MS = 30_000L
    private val verrou = Mutex()
    private var portee: CoroutineScope? = null

    fun branche(ctx: Context, p: CoroutineScope) {
        portee = p
        p.launch {
            combine(Montre.etat.map { it.connectee }, Montre.reglagesFlux.map { it.maisonPoignet to it.maisonTuiles }) { c, r -> c to r }
                .distinctUntilChanged()
                .collect { (connectee, r) ->
                    val (voulue, tuiles) = r
                    if (!voulue || tuiles.isEmpty()) Montre.ordre(Retirer(MaisonPoignet.ID))
                    else if (connectee) envoie(ctx)
                }
        }
    }

    /** Les tuiles qu'on peut choisir dans les options (le tableau du téléphone) ; vide sans site. */
    suspend fun choisissables(ctx: Context): List<TileSpec> = runCatching { tableau(ctx)?.let(MaisonPoignet::tuiles) }.getOrNull().orEmpty()

    /** Le tableau du téléphone : celui de l'écran s'il est lu, sinon lu au site. */
    private suspend fun tableau(ctx: Context): Board? {
        House.board.value?.let { return it }
        val c = Site.client(ctx) ?: return null
        try {
            val me = c.me() ?: return null
            val l = Landing.of(me) ?: return null
            return Board.of(c.tableau(l.board))
        } finally { Site.keep(ctx, c) }
    }

    /** Les états : ceux de l'écran s'ils portent les tuiles choisies, sinon relus au site ([frais] : toujours relus). */
    private suspend fun etats(ctx: Context, choisies: List<String>, frais: Boolean): Map<String, EntityState> {
        val vus = House.store.states.value
        if (!frais && choisies.all { it in vus }) return vus
        val c = Site.client(ctx) ?: return vus
        return try { c.states().associateBy { it.entityId } } finally { Site.keep(ctx, c) }
    }

    private suspend fun envoie(ctx: Context, frais: Boolean = false) {
        val r = Montre.reglages(ctx)
        if (!r.maisonPoignet || r.maisonTuiles.isEmpty()) return
        try {
            verrou.withLock {
                val t = tableau(ctx)?.let(MaisonPoignet::tuiles) ?: return
                Montre.ordre(MaisonPoignet.notification(t, r.maisonTuiles, etats(ctx, r.maisonTuiles, frais), System.currentTimeMillis()))
            }
        } catch (_: Exception) {
            Log.i("IgorMontre", "maison non lue")
        }
    }

    /** Une réponse choisie sur la notification « La maison ». */
    fun reponse(ctx: Context, d: Demande) {
        if (d.sorte != SorteDemande.Reponse) return
        val c = ctx.applicationContext
        portee?.launch {
            val r = Montre.reglages(c)
            val fait = try {
                if (!r.maisonPoignet) false else {
                    val t = tableau(c)?.let(MaisonPoignet::tuiles) ?: emptyList()
                    val actions = MaisonPoignet.actions(t, r.maisonTuiles, etats(c, r.maisonTuiles, frais = true))
                    when (val s = MaisonPoignet.suite(d.texte ?: d.action, actions)) {
                        is MaisonPoignet.Suite.Agir -> agit(c, s.action.appel) == Outcome.Done
                        MaisonPoignet.Suite.Refuser -> false
                    }
                }
            } catch (_: Exception) { false }
            if (!fait) {
                Montre.ordre(MaisonPoignet.refus(System.currentTimeMillis()))
                // Le refus reste lisible un moment, puis la maison revient avec ses réponses.
                delay(APRES_REFUS_MS)
            } else delay(APRES_ACTION_MS)
            envoie(c, frais = true)
        }
    }

    /** Le même chemin que le toucher de la tuile : par le magasin de l'écran s'il connaît l'entité, sinon droit au site. */
    private suspend fun agit(ctx: Context, appel: work.igor.commun.ServiceCall): Outcome {
        if (MaisonPoignet.interdite(appel.entityId)) return Outcome.Failed(MaisonPoignet.REFUS)
        if (House.store.states.value.containsKey(appel.entityId)) return House.run(ctx, appel)
        val c = Site.client(ctx) ?: return Outcome.Failed("Ce téléphone n'est pas appairé.")
        return try { c.service(appel.service, listOf(appel.entityId), appel.data) } finally { Site.keep(ctx, c) }
    }
}
