package work.igor.explorer.ecrans.panneaux

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.explorer.Carnet
import work.igor.commun.explorer.PointGeo
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Texte

/**
 * Mes trajets (croquis 59, image 9) : ceux du téléphone et de l'autoradio réunis, par jour, chacun avec son petit
 * tracé ; « en attente » en ambre quand Igor ne l'a pas encore reçu. Un trajet touché : son tracé sur la carte.
 */
@Composable
fun PanneauTrajets(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val t = etat.trajets
    val modeCarte by etat.carte.mode.collectAsState()
    val liste by t.liste.collectAsState()
    val attente by t.enAttente.collectAsState()
    val traces by t.traces.collectAsState()
    val mot by t.mot.collectAsState()
    val chargement by t.chargement.collectAsState()
    val portee = rememberCoroutineScope()
    val tous = remember(liste, attente) { t.tous() }
    val maintenant = t.maintenant()

    Texte("Mes trajets", Couleurs.texte, 26.sp)
    Texte(Carnet.semaine(tous, maintenant, t.zone), Couleurs.pale, 14.sp)
    if (chargement && tous.isEmpty()) Mot("Lecture des trajets…")
    mot?.let { Mot(it) }
    for ((jour, trajets) in Carnet.jours(tous, maintenant, t.zone)) {
        Section(jour)
        Bloc(Couleurs.carte) {
            trajets.forEachIndexed { i, x ->
                Rangee(derniere = i == trajets.lastIndex, onClick = {
                    portee.launch { t.choisis(ctx.geo, x) }
                    t.trace(x).takeIf { it.size >= 2 }?.let { ctx.carte.cadre(it) }
                    etat.panneaux.ouvre(Panneau.TRAJET)
                }) {
                    MiniTrace(traces[x.cle] ?: t.trace(x))
                    Column(Modifier.weight(1f)) {
                        Texte(Carnet.titre(x, t.zone), Couleurs.texte, 15.5.sp, lignes = 1)
                        Texte(Carnet.sousTitre(x, t.zone), Couleurs.pale, 12.5.sp, lignes = 2)
                    }
                    PuceSource(t.estEnAttente(x), x.source)
                }
            }
        }
    }
    // Les tracés de randonnée sont du sport : pas en Ville.
    if (modeCarte == work.igor.commun.explorer.ModeCarte.SPORT) {
        Section("Randonnée")
        Bloc(Couleurs.carte) {
            Rangee(derniere = true, onClick = { etat.sentiers.oublie(); etat.panneaux.ouvre(Panneau.SENTIER) }) {
                Picto("hiking", Couleurs.vert, 22.dp)
                Column(Modifier.weight(1f)) {
                    Texte("Tracés de randonnée", Couleurs.texte, 15.5.sp)
                    Texte("vos fichiers GPX et les sentiers gardés", Couleurs.pale, 12.5.sp)
                }
                Picto("chevron-right", Couleurs.sourd, 20.dp)
            }
        }
    }
}

/** « en attente » (ambre), « autoradio » (bleu), « téléphone » (pâle). */
@Composable
internal fun PuceSource(enAttente: Boolean, source: String) = when {
    enAttente -> Puce("en attente", Couleurs.ambre)
    source == "autoradio" -> Puce("autoradio", Couleurs.bleu)
    else -> Puce(Carnet.source(source), Couleurs.pale)
}

/** Le petit tracé (80 × 58, rouge, départ en vert) ; un cadre vide tant qu'il n'est pas lu. */
@Composable
internal fun MiniTrace(trace: List<PointGeo>, couleur: Color = Couleurs.rouge) {
    val pts = Carnet.mini(trace)
    Canvas(Modifier.size(80.dp, 58.dp).clip(RoundedCornerShape(10.dp)).background(Couleurs.fond)) {
        if (pts.size < 2) return@Canvas
        val m = 8.dp.toPx()
        val w = size.width - 2 * m; val h = size.height - 2 * m
        val c = minOf(w, h)
        val ox = m + (w - c) / 2; val oy = m + (h - c) / 2
        fun o(p: Pair<Float, Float>) = Offset(ox + p.first * c, oy + p.second * c)
        val chemin = Path().apply { o(pts[0]).let { moveTo(it.x, it.y) }; pts.drop(1).forEach { o(it).let { q -> lineTo(q.x, q.y) } } }
        drawPath(chemin, couleur, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(Couleurs.vert, 4.dp.toPx(), o(pts[0]))
    }
}
