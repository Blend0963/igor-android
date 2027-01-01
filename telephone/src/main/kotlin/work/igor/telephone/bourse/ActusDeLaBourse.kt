package work.igor.telephone.bourse

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import work.igor.commun.bourse.ActuBourse
import work.igor.commun.bourse.ClientBourse
import work.igor.commun.bourse.LigneBourse
import work.igor.commun.bourse.MarchesExpliques
import work.igor.commun.bourse.MotsActus
import work.igor.commun.bourse.ValeurExpliquee
import work.igor.telephone.AskActivity
import work.igor.telephone.cards.LocalCardsShown
import work.igor.telephone.coeur.appelCoeur
import work.igor.telephone.page205.ActusDeBourse
import work.igor.telephone.page205.EtatArticle
import work.igor.telephone.page205.PageArticle

/*
 * L'actualité financière de la page Bourse (croquis 246), lue sur le site : les titres tout de suite, ce qu'Igor en dit
 * ensuite (il lit les articles : vingt à trente secondes la première fois, puis le site le garde). Un site d'avant la
 * 0.140.0, un refus ou une panne : la carte n'apparaît pas, le reste de la page ne change pas.
 */

/** Igor lit plusieurs articles avant de répondre. */
private const val DELAI_MS = 60_000
private const val FRAIS_MS = 20 * 60_000L
/** Igor n'a rien pu dire cette fois : redemandé en revenant sur la page, passé ce délai (le site attend autant). */
private const val REESSAI_MS = 2 * 60_000L
/** Les périodes qu'Igor explique ; au-delà, trop de nouvelles pour dire laquelle a compté. */
private val EXPLIQUEES = setOf("jour", "3jours", "semaine", "mois")

/** [valeur] : celle qu'on regarde (null : le portefeuille) ; [anciennes] : ses titres, tels qu'un site plus ancien les donne aussi. */
@Composable
internal fun LisActusDeBourse(valeur: LigneBourse?, periode: String, anciennes: List<ActuBourse>, onChange: (ActusDeBourse) -> Unit) {
    val ctx = LocalContext.current; val vie = LocalLifecycleOwner.current; val vue = LocalCardsShown.current
    var titres by remember { mutableStateOf<List<ActuBourse>?>(null) }
    var marches by remember { mutableStateOf<MarchesExpliques?>(null) }
    var lireApres by remember { mutableStateOf(0L) }
    var enLecture by remember { mutableStateOf(false) }
    // Relu en revenant sur la page, toutes les vingt minutes au plus.
    LaunchedEffect(vue) {
        if (vue) vie.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (System.currentTimeMillis() < lireApres) return@repeatOnLifecycle
            val t = appelCoeur(ctx) { c -> ClientBourse(c.porte()).marches() }.getOrNull() ?: return@repeatOnLifecycle
            titres = t; enLecture = marches == null
            try { appelCoeur(ctx, DELAI_MS) { c -> ClientBourse(c.porte()).marchesExpliques() }.getOrNull()?.let { marches = it; lireApres = prochain(it.explication != null) } } finally { enLecture = false }
        }
    }
    val qui = valeur?.let { it.symbole.ifEmpty { it.nom } }
    var dite by remember { mutableStateOf<Pair<String, ValeurExpliquee>?>(null) }
    var diteJusqua by remember { mutableStateOf(0L) }
    var valeurEnLecture by remember { mutableStateOf(false) }
    val cle = "$qui $periode"
    LaunchedEffect(cle, titres != null, vue) {
        valeurEnLecture = false
        if (qui == null || titres == null || !vue) return@LaunchedEffect
        // Le temps de passer d'une période à l'autre : seule celle où l'on s'arrête est demandée.
        delay(700)
        vie.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val deja = dite?.first == cle
            if (deja && System.currentTimeMillis() < diteJusqua) return@repeatOnLifecycle
            valeurEnLecture = !deja && periode in EXPLIQUEES
            try {
                appelCoeur(ctx, DELAI_MS) { c -> ClientBourse(c.porte()).explique(qui, periode) }.getOrNull()?.let { dite = cle to it; diteJusqua = prochain(it.explication != null || periode !in EXPLIQUEES) }
            } finally { valeurEnLecture = false }
        }
    }
    val change by rememberUpdatedState(onChange)
    val ici = dite?.takeIf { it.first == cle }?.second
    val etat = ActusDeBourse(
        titres.orEmpty(), marches?.explication, enLecture, marches?.mots.orEmpty(),
        ici?.explication, valeurEnLecture, if (valeur == null) emptyList() else ici?.actus?.ifEmpty { null } ?: anciennes,
    )
    LaunchedEffect(etat) { change(etat) }
}

private fun prochain(dit: Boolean): Long = System.currentTimeMillis() + if (dit) FRAIS_MS else REESSAI_MS

/** Un titre ouvert, par-dessus la page. */
@Composable
internal fun ArticlePage(a: ActuBourse, valeurs: List<LigneBourse>) {
    val ctx = LocalContext.current
    var e by remember(a.lien) { mutableStateOf<EtatArticle>(EtatArticle.Lecture) }
    LaunchedEffect(a.lien) {
        e = appelCoeur(ctx, DELAI_MS) { c -> ClientBourse(c.porte()).article(a.lien) }.getOrNull()?.let { EtatArticle.Lu(it) } ?: EtatArticle.Absent
    }
    PageArticle(a, e, valeurs, onDemander = { demande(ctx, a) }, onLire = { ouvre(ctx, a.lien) })
}

private fun ouvre(ctx: Context, lien: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lien)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
/** La question s'écrit d'avance dans « Demander » ; elle ne part que si la personne l'envoie. */
private fun demande(ctx: Context, a: ActuBourse) = ctx.startActivity(Intent(ctx, AskActivity::class.java).putExtra(AskActivity.EXTRA_SHARED, MotsActus.question(a)))
