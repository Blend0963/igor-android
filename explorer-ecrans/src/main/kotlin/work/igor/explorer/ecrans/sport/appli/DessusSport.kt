package work.igor.explorer.ecrans.sport.appli

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.sport.OngletSport
import work.igor.explorer.ecrans.sport.Courant
import work.igor.explorer.ecrans.sport.EtatCarteSport
import work.igor.explorer.ecrans.sport.InterrupteurSport
import work.igor.explorer.ecrans.sport.TenueSport
import work.igor.explorer.ecrans.ui.FeuilleDepartPistes
import work.igor.explorer.ecrans.ui.FeuilleLegende
import work.igor.explorer.ecrans.ui.FeuilleListePistes
import work.igor.explorer.ecrans.ui.TeteDeFeuille
import work.igor.theme.animationsReduites
import work.igor.theme.defileSansCouper

/** Ce qui est ouvert devant tout ; [cle] change avec son contenu. */
private class Ouverte(val cle: String, val liste: Boolean = false, val ferme: () -> Unit, val contenu: @Composable () -> Unit)

/**
 * Les feuilles d'Igor Sport (croquis 207) : un voile de nuit, une feuille qui monte du bas (la moitié gauche, déplié). La
 * légende, les options d'une séance, les filtres des sorties, les pistes d'un départ ou d'une station. Et le mot passager.
 */
@Composable
internal fun BoxScope.DessusDeSport(k: OutilsSport, c: CotesCadre, moteurSorties: MoteurSorties, seance: EtatCarteSport?) {
    val g = k.regard; val s = k.explorer.sport
    val onglet by k.appli.onglet.collectAsState(); val filtre by s.filtre.collectAsState(); val choix by s.choix.collectAsState()
    val depart by s.ski.depart.collectAsState(); val liste by s.ski.listeOuverte.collectAsState(); val station by s.ski.choisie.collectAsState()
    val ferme = { g.dessus = DessusSport.RIEN }
    val ici: Ouverte? = when {
        g.dessus == DessusSport.LEGENDE -> Ouverte("legende", ferme = ferme) { FeuilleLegende(filtre, ferme) }
        g.dessus == DessusSport.OPTIONS && seance != null -> Ouverte("options", ferme = ferme) { FeuilleOptions(k, seance, ferme) }
        g.dessus == DessusSport.FILTRES -> Ouverte("filtres", ferme = ferme) { FeuilleReglages(k.appli.sortiesEtat, { f -> k.portee.launch { moteurSorties.filtre(f) } }, ferme) }
        onglet != OngletSport.CARTE || choix != null -> null
        depart != null -> depart!!.let { d -> Ouverte("depart/${d.id}", ferme = { s.ski.fermeFeuille() }) { FeuilleDepartPistes(d, s.ski) { s.choisis(s.ski.choix(it)) } } }
        liste && station != null -> station!!.let { st -> Ouverte("pistes/${st.id}", liste = true, ferme = { s.ski.fermeFeuille() }) { FeuilleListePistes(st, s.ski) { s.choisis(s.ski.choix(it)) } } }
        else -> null
    }
    var gardee by remember { mutableStateOf<Ouverte?>(null) }
    if (ici != null) gardee = ici
    val ms = if (animationsReduites()) 0 else 450
    AnimatedVisibility(ici != null, Modifier.matchParentSize(), enter = fadeIn(tween(ms * 2 / 3)), exit = fadeOut(tween(ms * 2 / 3))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA0A0F1C)).clickable(interactionSource = null, indication = null) { gardee?.ferme?.invoke() }.semantics { contentDescription = "Fermer la feuille" })
    }
    AnimatedVisibility(ici != null, Modifier.align(Alignment.BottomStart), enter = slideInVertically(tween(ms, easing = MONTEE)) { it }, exit = slideOutVertically(tween(ms, easing = MONTEE)) { it }) {
        gardee?.let { o ->
            Box(Modifier.then(if (c.deplie) Modifier.width(c.gauche.dp) else Modifier.fillMaxWidth()).heightIn(max = (c.hauteur * .88f).dp)
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Brush.verticalGradient(0f to Color(0xFF1A2640), 1.3f to Color(0xFF0C1322)))
                .clickable(interactionSource = null, indication = null) {}) {
                val marge = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = (24f + c.nav - 70f).dp)
                if (o.liste) Box(marge) { o.contenu() } else Box(Modifier.defileSansCouper(rememberScrollState()).then(marge)) { o.contenu() }
            }
        }
    }
    // Un mot passager, au-dessus des onglets.
    var mot by remember { mutableStateOf("") }
    LaunchedEffect(g.note) { g.note?.let { mot = it; delay(maxOf(2000L, it.length * 55L)); g.note = null } }
    AnimatedVisibility(g.note != null, Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp).padding(bottom = (c.nav + 22f).dp), enter = fadeIn(tween(ms / 2)), exit = fadeOut(tween(ms / 2))) {
        Box(Modifier.leveSurMontagne(20.dp).padding(horizontal = 18.dp, vertical = 11.dp)) { Courant(mot, TenueSport.texte, 14.sp) }
    }
}
private val MONTEE = CubicBezierEasing(.2f, .85f, .25f, 1f)

/** Ce que la séance montre sur la montagne et sur la carte ; gardé pour les séances suivantes, le temps de l'application. */
@Composable
private fun FeuilleOptions(k: OutilsSport, e: EtatCarteSport, onFerme: () -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    TeteDeFeuille("Options de la carte", onFerme = onFerme)
    val o = e.options
    @Composable fun Ligne(nom: String, oui: Boolean, change: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Courant(nom, TenueSport.texte, 15.sp, Modifier.weight(1f), lignes = 1); InterrupteurSport(oui, nom, change)
    }
    Ligne("Bornes kilométriques", o.bornesKm > 0) { k.moteur.options(o.copy(bornesKm = if (it) 2 else 0)) }
    Ligne("Mes autres passages", o.passages) { k.moteur.options(o.copy(passages = it)) }
    Ligne("Photos de la sortie", k.regard.photos) { k.regard.photos = it }
    Ligne("Portions", o.portions) { v -> if (!v) k.moteur.choisisPortion(null); k.moteur.options(o.copy(portions = v)) }
}
