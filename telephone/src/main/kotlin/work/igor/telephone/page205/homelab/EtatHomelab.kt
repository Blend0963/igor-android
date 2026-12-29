package work.igor.telephone.page205.homelab

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.SiteException
import work.igor.commun.homelab.CibleLab
import work.igor.commun.homelab.ClientHomelab
import work.igor.commun.homelab.DemandeLab
import work.igor.commun.homelab.DitsHomelab
import work.igor.commun.homelab.DnsLab
import work.igor.commun.homelab.Homelab
import work.igor.commun.homelab.ReglesLab
import work.igor.commun.homelab.ReponseLab
import work.igor.commun.homelab.ReseauDetail
import work.igor.commun.homelab.TraficLab
import work.igor.commun.homelab.VueLab
import work.igor.telephone.coeur.appelCoeur

/** D'où vient le homelab : le site, par la porte signée ; dans un essai, une réponse inventée. */
internal interface SourceHomelab { suspend fun <T> appel(delaiMs: Int, bloc: suspend (ClientHomelab) -> T): Result<T> }
internal class SourceSite(private val ctx: Context) : SourceHomelab {
    override suspend fun <T> appel(delaiMs: Int, bloc: suspend (ClientHomelab) -> T): Result<T> = appelCoeur(ctx, delaiMs) { bloc(ClientHomelab(it.porte())) }
}

internal enum class OngletLab(val titre: String) { RESEAU("Réseau"), MACHINES("Machines"), CONTENEURS("Conteneurs"), DNS("DNS"), REGLES("Règles") }

/**
 * Le homelab du téléphone du propriétaire. Il vit dans l'écran déverrouillé : le verrou l'emporte avec lui. Ses noms et ses
 * adresses ne vont ni dans un fichier, ni dans un cache, ni dans le journal d'Android : jamais de `rememberSaveable` ici.
 */
internal class EtatHomelab(private val source: SourceHomelab, private val portee: CoroutineScope) {
    var h by mutableStateOf<Homelab?>(null)
    /** Le cœur ne connaît pas cette page : celle d'avant reste. */
    var ancien by mutableStateOf(false)
    var souci by mutableStateOf<String?>(null)
    var trafic by mutableStateOf<TraficLab?>(null)
    var regles by mutableStateOf<ReglesLab?>(null)
    var reseau by mutableStateOf<ReseauDetail?>(null)
    var dns by mutableStateOf<DnsLab?>(null)

    var onglet by mutableStateOf(OngletLab.RESEAU)
    var vue by mutableStateOf(VueLab.ECHANGES)
    var serveur by mutableStateOf<String?>(null)
    var filtre by mutableStateOf(DitsHomelab.Filtre.TOUS)
    var bloquees by mutableStateOf(false)
    /** null : pas de recherche ouverte. */
    var q by mutableStateOf<String?>(null)
    /** Le point de la frise choisi ; null : en direct. */
    var instant by mutableStateOf<Int?>(null)

    var cible by mutableStateOf<CibleLab?>(null)
    var question by mutableStateOf<Pair<DemandeLab, ReponseLab.Question>?>(null)
    var enCours by mutableStateOf<DemandeLab?>(null)
    /** Ce qu'une commande vient de donner ; vrai : un refus. */
    var message by mutableStateOf<Pair<String, Boolean>?>(null)

    private fun mots(e: Throwable) = if (e is SiteException && e.status == 200) "Réponse d'Igor illisible." else ClientHomelab.refus((e as? SiteException)?.status ?: 0)

    suspend fun lis() = source.appel(30_000) { it.lis() }.fold(
        { r -> souci = null; ancien = r == null; h = r },
        { souci = mots(it) },
    )
    suspend fun lisOnglet() {
        when (onglet) {
            OngletLab.RESEAU -> source.appel(30_000) { it.trafic() }.onSuccess { trafic = it; instant?.let { i -> if (i >= it.points.lastIndex) instant = null } }
            OngletLab.DNS -> source.appel(30_000) { it.dns(q.orEmpty(), bloquees) }.onSuccess { dns = it }.onFailure { souci = mots(it) }
            OngletLab.REGLES -> { source.appel(30_000) { it.regles() }.onSuccess { regles = it }.onFailure { souci = mots(it) }; source.appel(30_000) { it.reseau() }.onSuccess { reseau = it } }
            else -> {}
        }
    }

    fun change(o: OngletLab) { onglet = o; q = null; cible = null }
    fun dis(texte: String, refus: Boolean = false) { val m = texte to refus; message = m; portee.launch { delay(6000); if (message === m) message = null } }

    /** Envoie une commande ; ce qui coupe revient avec la question du cœur, et repart avec son jeton une fois confirmé. */
    fun envoie(d: DemandeLab, jeton: String? = null) {
        if (enCours != null) return
        enCours = d
        portee.launch {
            try {
                // Une mise à jour crée d'abord un instantané : elle prend son temps.
                val r = source.appel(if (d.chemin == "maj") 300_000 else 40_000) { it.envoie(d, jeton) }.getOrElse { ReponseLab.Refus(mots(it)) }
                question = (r as? ReponseLab.Question)?.let { d to it }
                when (r) {
                    is ReponseLab.Question -> {}
                    is ReponseLab.Refus -> dis(r.dit, true)
                    is ReponseLab.Faite -> {
                        dis(fait(d, r), r.refusees.isNotEmpty())
                        launch { delay(1200); lis(); lisOnglet() }
                    }
                }
            } finally { enCours = null }
        }
    }
    fun confirme() { val (d, q) = question ?: return; envoie(d, q.jeton) }

    companion object {
        fun fait(d: DemandeLab, r: ReponseLab.Faite): String = when {
            d.chemin == "maj" -> listOfNotNull(when (r.lancees) { null -> "Mise à jour lancée"; 0 -> "Aucune mise à jour lancée"; 1 -> "1 mise à jour lancée"; else -> "${r.lancees} mises à jour lancées" }, r.instantanes.takeIf { it.isNotEmpty() }?.let { "instantané de ${it.joinToString(", ")}" }, r.refusees.takeIf { it.isNotEmpty() }?.let { "refusée pour ${it.joinToString(", ")}" }).joinToString(", ")
            d.chemin == "enregistrer" -> "Enregistré"
            else -> "${d.nom} : commande envoyée"
        }
    }
}

/** Le homelab de ce téléphone ; null : ce n'est pas celui du propriétaire, la page Machines d'avant reste. */
internal val LocalHomelab = compositionLocalOf<EtatHomelab?> { null }

/** Lit le homelab tant que la page est regardée : l'ensemble toutes les quinze secondes, l'onglet toutes les trente. */
@Composable
internal fun LectureHomelab(e: EtatHomelab, visible: Boolean) {
    if (LocalInspectionMode.current) return
    val devant = LocalLifecycleOwner.current
    LaunchedEffect(visible, e) {
        // Un cœur d'avant ne change pas d'avis toutes les quinze secondes.
        if (visible) devant.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { e.lis(); delay(if (e.ancien) 300_000 else 15_000) } }
    }
    val present = e.h != null
    LaunchedEffect(visible, present, e.onglet, e.bloquees, if (e.onglet == OngletLab.DNS) e.q else null) {
        if (visible && present) devant.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (e.onglet == OngletLab.DNS && !e.q.isNullOrEmpty()) delay(400)
            while (true) { e.lisOnglet(); delay(if (e.onglet == OngletLab.RESEAU) 120_000 else 30_000) }
        }
    }
}
