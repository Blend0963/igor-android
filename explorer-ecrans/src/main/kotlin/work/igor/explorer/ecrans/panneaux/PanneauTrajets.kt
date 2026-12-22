package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

    TitrePanneau("Mes trajets")
    Texte(Carnet.semaine(tous, maintenant, t.zone), Couleurs.pale, 13.sp, Modifier.padding(top = 3.dp))
    if (chargement && tous.isEmpty()) Mot("Lecture des trajets…")
    mot?.let { Mot(it) }
    for ((jour, trajets) in Carnet.jours(tous, maintenant, t.zone)) {
        Section(jour)
        Groupe {
            trajets.forEachIndexed { i, x ->
                // Croquis 172, « e-tj » : la vignette du tracé, les deux heures en Rubik, les mesures, l'origine.
                LigneGroupe(i == 0, Modifier.clickable(role = Role.Button) {
                    portee.launch { t.choisis(ctx.geo, x) }
                    t.trace(x).takeIf { it.size >= 2 }?.let { ctx.carte.cadre(it) }
                    etat.panneaux.ouvre(Panneau.TRAJET)
                }, hauteur = 62.dp) {
                    MiniTrace(traces[x.cle] ?: t.trace(x))
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        val titre = Carnet.titre(x, t.zone)
                        val heures = titre.split(" → ")
                        if (heures.size == 2) Row(Modifier.semantics(mergeDescendants = true) { contentDescription = titre }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chiffres(heures[0], Couleurs.texte, 16.5.sp)
                            Picto("arrow-right", Couleurs.pale, 14.dp)
                            Chiffres(heures[1], Couleurs.texte, 16.5.sp)
                        } else Chiffres(titre, Couleurs.texte, 16.5.sp)
                        // L'heure de départ est déjà dans le titre : le détail commence aux kilomètres (croquis 172).
                        Chiffres(Carnet.sousTitre(x, t.zone).removePrefix(heures[0] + " · "), Couleurs.pale, 12.5.sp, Modifier.padding(top = 3.dp), lignes = 2)
                    }
                    PuceSource(t.estEnAttente(x), x.source)
                }
            }
        }
    }
    // Les tracés de randonnée sont du sport : pas en Ville.
    if (modeCarte == work.igor.commun.explorer.ModeCarte.SPORT) {
        Section("Randonnée")
        Groupe {
            LigneGroupe(true, Modifier.clickable(role = Role.Button) { etat.sentiers.oublie(); etat.panneaux.ouvre(Panneau.SENTIER) }) {
                Picto("hiking", Couleurs.pale, 21.dp)
                NomEtDetail("Tracés de randonnée", "vos fichiers GPX et les sentiers gardés", Modifier.weight(1f).padding(vertical = 9.dp), lignesDetail = 2)
                Picto("chevron-right", Couleurs.pale, 18.dp)
            }
        }
    }
}

/** « en attente » (ambre : le trajet n'est pas encore envoyé) ; l'origine (« autoradio », « téléphone ») est neutre. */
@Composable
internal fun PuceSource(enAttente: Boolean, source: String) = when {
    enAttente -> Puce("en attente", Couleurs.ambre)
    source == "autoradio" -> Puce("autoradio", Couleurs.pale)
    else -> Puce(Carnet.source(source), Couleurs.pale)
}

/** Le petit tracé (croquis 172 : 52 × 44, la sarcelle du système, un point au départ) ; un cadre vide tant qu'il n'est pas lu. */
@Composable
internal fun MiniTrace(trace: List<PointGeo>, couleur: Color = Couleurs.cyan) {
    val pts = Carnet.mini(trace)
    Canvas(Modifier.size(52.dp, 44.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.3f))) {
        if (pts.size < 2) return@Canvas
        val m = 8.dp.toPx()
        val w = size.width - 2 * m; val h = size.height - 2 * m
        val c = minOf(w, h)
        val ox = m + (w - c) / 2; val oy = m + (h - c) / 2
        fun o(p: Pair<Float, Float>) = Offset(ox + p.first * c, oy + p.second * c)
        val chemin = Path().apply { o(pts[0]).let { moveTo(it.x, it.y) }; pts.drop(1).forEach { o(it).let { q -> lineTo(q.x, q.y) } } }
        drawPath(chemin, couleur, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(couleur, 2.5.dp.toPx(), o(pts[0]))
    }
}
