package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.LegendeSport
import work.igor.commun.explorer.MotifTrace
import work.igor.commun.explorer.Piste
import work.igor.commun.explorer.Pistes
import work.igor.commun.explorer.StationSki
import work.igor.commun.explorer.StationsSki
import work.igor.commun.explorer.TraceChoisi
import work.igor.explorer.ecrans.etat.EtatStationsSki
import work.igor.explorer.ecrans.sport.*
import work.igor.theme.defileEnLigne

/* Les pièces du croquis 188 : choisir sa station, son domaine trié par couleur, sa barre, et la légende du sport affiché. */

internal fun teinteDe(c: String): Color = if (c.startsWith("#")) Color(android.graphics.Color.parseColor(c))
    else c.substringAfter('(').removeSuffix(")").split(",").map { it.trim().toFloat() }.let { (r, g, b, a) -> Color(r / 255, g / 255, b / 255, a) }

/** La pastille ronde d'une couleur de piste, cernée d'un filet clair. */
@Composable
internal fun PastillePiste(couleur: String, taille: Dp = 14.dp, modifier: Modifier = Modifier) =
    Box(modifier.size(taille + 2.4.dp).border(1.2.dp, Color.White.copy(alpha = 0.65f), CircleShape).padding(1.2.dp).clip(CircleShape).background(teinteDe(couleur)))

@Composable
private fun PuceCarte(nom: String, choisie: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, marge: Dp = 13.dp, pleine: Boolean = choisie, contenu: @Composable () -> Unit) =
    Box(modifier.cibleDebordante(34.dp).clickable(role = Role.Checkbox, onClick = onClick).semantics { contentDescription = nom; selected = choisie }, contentAlignment = Alignment.Center) {
        Row(Modifier.height(34.dp).flottant(17.dp).then(if (pleine) Modifier.clip(RoundedCornerShape(17.dp)).background(TenueSport.texte) else Modifier).padding(horizontal = marge),
            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) { contenu() }
    }

/** « Ma station », « À moins de 2 h », « Fond » : seulement celles qui peuvent servir (une station déjà ouverte, une position connue). */
@Composable
internal fun PucesStations(s: EtatStationsSki, position: Boolean, modifier: Modifier = Modifier) {
    val liste by s.liste.collectAsState(); val mienne by s.mienne.collectAsState()
    val proche by s.proche.collectAsState(); val fond by s.fond.collectAsState()
    Row(modifier.defileEnLigne(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        @Composable fun Puce(t: String, on: Boolean, f: () -> Unit) = PuceCarte(t, on, f, marge = 10.dp) { TitreSport(t, if (on) Color(0xFF0B1020) else TenueSport.texte, 12.sp, lignes = 1, espace = 0.05.em) }
        liste.firstOrNull { it.id == mienne }?.let { m -> Puce("Ma station", false) { s.choisis(m) } }
        if (position) Puce("À moins de 2 h", proche) { s.proche.value = !proche }
        Puce("Fond", fond) { s.fond.value = !fond }
    }
}

/** Les couleurs du domaine et leur nombre ; touchées, elles seules restent en couleur. */
@Composable
internal fun PucesCouleurs(s: EtatStationsSki, modifier: Modifier = Modifier) {
    Row(modifier.defileEnLigne(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { PucesDuDomaine(s) }
}

/** Les pastilles elles-mêmes, en ligne sur la carte ou sur plusieurs rangs dans la liste des pistes. */
@Composable
internal fun PucesDuDomaine(s: EtatStationsSki) {
    val domaine by s.domaine.collectAsState(); val couleurs by s.couleurs.collectAsState()
    val comptes = androidx.compose.runtime.remember(domaine) { StationsSki.comptes(domaine.orEmpty()) }
    for ((n, k) in comptes) {
        val on = n in couleurs
        PuceCarte("Pistes ${n.mot}s, $k", on, { s.bascule(n) }, Modifier.alpha(if (couleurs.isEmpty() || on) 1f else 0.42f), marge = 8.dp, pleine = false) {
            PastillePiste(Pistes.couleur(Piste.Sorte.ALPIN, n))
            TitreSport("${n.mot}s", TenueSport.texte, 12.sp, lignes = 1, espace = 0.05.em)
            Chiffre("$k", 12.sp, TenueSport.pale, poids = FontWeight.Medium)
        }
    }
}

/**
 * La barre du bas : l'étoile qui en fait « Ma station », son nom, ce qu'elle a ou ce qui est montré, la liste de ses pistes,
 * et la croix qui rend toutes les stations.
 */
@Composable
internal fun BarreStation(st: StationSki, s: EtatStationsSki, modifier: Modifier = Modifier) {
    val domaine by s.domaine.collectAsState(); val couleurs by s.couleurs.collectAsState(); val muet by s.muet.collectAsState(); val mienne by s.mienne.collectAsState()
    val mot = when { domaine != null -> StationsSki.resume(domaine.orEmpty(), couleurs).substringBefore(" · "); muet -> "pistes illisibles"; else -> "lecture des pistes…" }
    Row(modifier.padding(start = 16.dp, end = 16.dp, bottom = 22.dp).fillMaxWidth().height(56.dp).flottant(28.dp).padding(start = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val amienne = mienne == st.id
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Checkbox) { s.etoile() }.semantics { contentDescription = if (amienne) "Ma station, l'enlever" else "En faire ma station"; selected = amienne }, contentAlignment = Alignment.Center) {
            PictoSport("star", if (amienne) TenueSport.ambre else TenueSport.sourd, 21.dp)
        }
        TitreSport(st.nom, TenueSport.texte, 17.sp, Modifier.padding(start = 2.dp).weight(1f), lignes = 1, espace = 0.03.em)
        Courant(mot, TenueSport.pale, 12.5.sp, Modifier.padding(start = 10.dp), lignes = 1)
        if (domaine?.any { it.sorte != Piste.Sorte.REMONTEE } == true) Box(Modifier.padding(start = 12.dp).cibleDebordante(34.dp).clickable(role = Role.Button) { s.ouvreListe() }.semantics { contentDescription = "La liste des pistes" }, contentAlignment = Alignment.Center) {
            Box(Modifier.height(34.dp).creuxSport(17.dp).padding(horizontal = 13.dp), contentAlignment = Alignment.Center) { TitreSport("Liste", TenueSport.orangeClair, 13.sp, lignes = 1, espace = 0.05.em) }
        }
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { s.choisis(null) }.semantics { contentDescription = "Toutes les stations" }, contentAlignment = Alignment.Center) {
            PictoSport("x", TenueSport.texte.copy(alpha = 0.7f), 16.dp)
        }
    }
}

/** La légende du sport affiché : chaque tracé tel que la carte le dessine. */
@Composable
internal fun FeuilleLegende(f: FamilleSport?, hauteurMax: Dp, modifier: Modifier, onFerme: () -> Unit) =
    Feuille(onFerme = onFerme, hauteurMax = hauteurMax, modifier = modifier, fond = FOND_FEUILLE, filet = Color.Transparent,
        marge = 20.dp, surPoignee = 10.dp, sousPoignee = 12.dp, rayon = 30.dp, ombre = 0.5f, ombreHaut = 24.dp, ombreFlou = 50.dp) {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                TitreSport("Légende", TenueSport.texte, 30.sp, lignes = 1, espace = 0.012.em)
                Courant(LegendeSport.sousTitre(f), TenueSport.pale, 13.sp, Modifier.padding(top = 5.dp, end = 34.dp), lignes = 1)
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LegendeSport.lignes(f).forEach { l ->
                        Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                            Canvas(Modifier.size(74.dp, 20.dp)) { if (l.remontee) traitRemontee() else traitLegende(l.trace, l.fait) }
                            Courant(l.nom, TenueSport.texte, 15.sp, Modifier.padding(start = 14.dp).weight(1f), lignes = 1, poids = FontWeight.Medium)
                            l.pastille?.let { PastillePiste(it, modifier = Modifier.padding(end = 6.dp)) }
                            if (l.texte.isNotEmpty()) Courant(l.texte, TenueSport.pale, 13.sp, lignes = 1)
                            l.marque?.let { m -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { m.bandes.forEach { b -> Box(Modifier.size(26.dp, 7.dp).clip(RoundedCornerShape(2.dp)).background(teinteDe(b))) } } }
                        }
                    }
                    // Le crédit que demande OpenStreetMap, là où l'on lit ce que la carte montre.
                    Courant("Tracés © OpenStreetMap", TenueSport.sourd, 11.sp, lignes = 1)
                }
            }
            Croix(Modifier.align(Alignment.TopEnd).offset(x = 11.dp, y = (-14).dp), onFerme)
        }
    }

private fun DrawScope.onde() = Path().apply {
    val k = 1.dp.toPx()
    // « M5 13c18-10 40 8 64-6 » (la planche).
    moveTo(5 * k, 13 * k); cubicTo(23 * k, 3 * k, 45 * k, 21 * k, 69 * k, 7 * k)
}

/** Un tracé de 5 dp, trait par trait comme les calques « sport-choisi-… » de la carte. */
private fun DrawScope.traitLegende(t: TraceChoisi, fait: Boolean) {
    val d = 1.dp.toPx(); val l = 5f * d; val p = onde()
    fun trait(c: Color, w: Float, bout: StrokeCap = StrokeCap.Round, tirets: FloatArray? = null) =
        drawPath(p, c, style = Stroke(w, cap = bout, join = StrokeJoin.Round, pathEffect = tirets?.let { PathEffect.dashPathEffect(it) }))
    val c = teinteDe(t.couleur)
    if (t.lueur) for (i in 1..5) trait(c.copy(alpha = 0.05f), l + 2.4f * i * d)
    if (fait) trait(teinteDe(FamilleSport.OR), l + 5.5f * d)
    trait(teinteDe(t.lisere), l + t.lisereDp.toFloat() * d)
    t.fond?.let { trait(teinteDe(it), l) }
    when (t.motif) {
        MotifTrace.PLEIN -> trait(c, l)
        MotifTrace.TIRETS -> trait(c, l, StrokeCap.Butt, floatArrayOf(1.5f * l, l))
        MotifTrace.POINTS -> trait(c, l, tirets = floatArrayOf(0.2f * l, 1.4f * l))
    }
}

private fun DrawScope.traitRemontee() {
    val d = 1.dp.toPx()
    drawLine(Color(0x99ECE7DE), androidx.compose.ui.geometry.Offset(5 * d, 15 * d), androidx.compose.ui.geometry.Offset(69 * d, 5 * d), 1.8f * d, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(2 * d, 5 * d)))
}
