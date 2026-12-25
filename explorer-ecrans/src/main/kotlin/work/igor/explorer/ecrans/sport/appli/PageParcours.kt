package work.igor.explorer.ecrans.sport.appli

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.MagasinTexte
import work.igor.commun.explorer.TraceGpx
import work.igor.commun.sorties.Boucle
import work.igor.commun.sorties.ReglagesParcours
import work.igor.commun.sorties.SportSortie
import work.igor.commun.sorties.TerrainVoulu
import work.igor.commun.sport.LigneSeance
import work.igor.commun.sport.OngletSport
import work.igor.commun.sport.montagne.SceneSport
import work.igor.explorer.ecrans.etat.ChoixSport
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.sport.*
import work.igor.explorer.ecrans.ui.ContexteExplorer

/*
 * « Créer un parcours » (croquis 212) : une distance, une montée, un terrain, et Igor dessine jusqu'à trois boucles qui
 * partent d'ici, colorées par leur sol sur la montagne. Tout reste dans Igor Sport, les parcours gardés aussi.
 */

private val GOUDRON = Color(0xFF62B6EA); private val CHEMIN = Color(0xFFE2A94A); private val SENTIER = Color(0xFFFF6B2C)
private val AUTRE = Color(0xFF5D6B8C)

@Composable
internal fun moteurDesParcours(appli: EtatAppliSport, ctx: ContexteExplorer, explorer: ExplorerEtat): MoteurParcours {
    val apercu = LocalInspectionMode.current; val android = LocalContext.current
    val moteur = remember(appli, ctx) {
        val memoire = if (apercu) null else object : MagasinTexte {
            private val p = android.applicationContext.getSharedPreferences("igor-sport-parcours", 0)
            override fun lis(): String? = p.getString("gardes", null)
            override fun ecris(texte: String) { p.edit().putString("gardes", texte).apply() }
        }
        MoteurParcours(appli.parcours, ctx.igor?.appliSport?.sorties, { appli.seances.value }, memoire, { explorer.carte.position.value?.point })
    }
    LaunchedEffect(moteur) { moteur.init() }
    return moteur
}

private fun pictoDe(s: SportSortie) = (if (s == SportSortie.RANDONNEE) FamilleSport.RANDO else FamilleSport.COURSE).picto

private fun epingleDuDepart(s: SportSortie, lieu: work.igor.commun.explorer.PointGeo) =
    Repere("depart-parcours", lieu, 50.dp, HAUT_EPINGLE * 1.16f) { Epingle(pictoDe(s), TenueSport.orange, "Départ et arrivée", true) {} }

/** Les réglages, la montagne en grand autour de vous. */
@Composable
internal fun pageCreer(k: OutilsSport, moteur: MoteurParcours): PageSport {
    val e = k.appli.parcours
    val r by e.reglages.collectAsState(); val enCours by e.enCours.collectAsState(); val avis by e.avis.collectAsState(); val gardees by e.gardees.collectAsState()
    val position by k.explorer.carte.position.collectAsState()
    // La place prise en entrant : un GPS qui tremble ne fait pas bouger la montagne.
    val ici = remember(position != null) { position?.point }
    val scene = remember(ici, r.km) { ici?.let { SceneSport(centre = it, grand = (.75f + r.km * .035f).coerceIn(.9f, 2.1f)) } }
    fun regle(n: ReglagesParcours) { e.reglages.value = n; e.avis.value = null }
    return PageSport("creer", 286f, scene, haut = { TitreAvecRetour("Créer un parcours") { k.regard.change(); moteur.abandonne(); e.recule() } },
        reperes = listOfNotNull(ici?.let { epingleDuDepart(r.sport, it) }), corps = {
            Row(Modifier.debordeDuVolet().defilePilules(), Arrangement.spacedBy(9.dp)) { for (s in ReglagesParcours.SPORTS) Pilule(s.nom, choisie = s == r.sport, onClick = { regle(r.copy(sport = s)) }) }
            CarteMontagne(Modifier.fillMaxWidth()) { Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) { Surtitre("Distance"); GrandNombre("${r.km}", "km") }
                    BoutonMontagne("Un kilomètre de moins", "minus") { regle(r.avecKm(r.km - 1)) }
                    BoutonMontagne("Un kilomètre de plus", "plus") { regle(r.avecKm(r.km + 1)) }
                }
                CurseurSport("Distance", r.km, ReglagesParcours.KM_MIN..ReglagesParcours.KM_MAX, 1, Modifier.padding(top = 6.dp)) { regle(r.avecKm(it)) }
            } }
            CarteMontagne(Modifier.fillMaxWidth()) { Column {
                val libre = r.monteeM == null
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Surtitre("Montée")
                        Row { Chiffre(r.monteeM?.let { "≈ ${LigneSeance.milliers(it)}" } ?: "Peu importe", 24.sp, poids = FontWeight.Light, interligne = 1.3f, modifier = Modifier.alignByBaseline())
                            if (!libre) Courant(" m", TenueSport.pale, 15.sp, Modifier.alignByBaseline()) }
                    }
                    Pilule("Peu importe", choisie = libre, onClick = { regle(r.avecMontee(if (libre) ReglagesParcours.MONTEE_DEPART else null)) })
                }
                CurseurSport("Montée", r.monteeM ?: ReglagesParcours.MONTEE_DEPART, 0..ReglagesParcours.MONTEE_MAX, ReglagesParcours.MONTEE_PAS, Modifier.padding(top = 6.dp).alpha(if (libre) .35f else 1f)) { regle(r.avecMontee(it)) }
            } }
            CarteMontagne(Modifier.fillMaxWidth()) { Column {
                Surtitre("Terrain")
                SegmentsSport(TerrainVoulu.entries.map { it.nom }, r.terrain.ordinal, Modifier.padding(top = 9.dp), etendu = true) { regle(r.copy(terrain = TerrainVoulu.entries[it])) }
            } }
            val mot = avis ?: if (!k.positionPermise) "Igor Sport a besoin de votre position pour partir d'ici." else if (ici == null) MoteurParcours.SANS_POSITION else null
            mot?.let { Courant(it, TenueSport.pale, 14.sp) }
            if (!k.positionPermise) BoutonTenue("Autoriser la position", Modifier.fillMaxWidth(), principal = true) { k.ctx.actions.demandePosition() }
            else BoutonTenue(if (enCours) "Igor dessine vos boucles…" else "Dessiner mon parcours", Modifier.fillMaxWidth(), principal = true, actif = ici != null && !enCours, picto = if (enCours) null else "tour") {
                k.regard.arrete(); k.portee.launch { moteur.dessine() }
            }
            if (gardees.isNotEmpty()) {
                Surtitre("Gardés")
                for (b in gardees) CarteParcours(b.points, TenueSport.orange, b.titre, listOfNotNull(b.nom, "${LigneSeance.nombre(b.distanceKm)} km", b.monteeM?.let { "D+ ${LigneSeance.milliers(it)} m" }).joinToString(" · "),
                    apres = { PictoSport("chevron-right", TenueSport.sourd, 20.dp) }) { k.regard.change(); moteur.ouvre(b) }
            }
        })
}

/** Les boucles dessinées : la choisie dans les couleurs de son sol, les autres en gris autour d'elle. */
@Composable
internal fun pageBoucles(k: OutilsSport, moteur: MoteurParcours): PageSport {
    val e = k.appli.parcours; val g = k.regard
    val l by e.boucles.collectAsState(); val id by e.choisie.collectAsState(); val enCours by e.enCours.collectAsState(); val avis by e.avis.collectAsState()
    val gardees by e.gardees.collectAsState(); val dejaGardee by e.dejaGardee.collectAsState()
    val b = l.firstOrNull { it.id == id } ?: l.first()
    val scene = remember(l, b.id) {
        SceneSport(traceVue(b.id, b.points, TenueSport.orange), "Sol", b.couleurs.takeIf { c -> c.any { it != null } }, l.filter { it.id != b.id }.mapNotNull { traceVue(it.id, it.points, AUTRE) }, part = .495f, dessin = 1900f)
    }
    return PageSport("boucles", 400f, scene, haut = {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { TitreAvecRetour(b.titre, taille = 20, sous = "Départ et arrivée ici · ${b.voulu.sport.nom}".takeIf { !dejaGardee } ?: "Départ et arrivée au même endroit · ${b.voulu.sport.nom}") { g.change(); moteur.abandonne(); e.recule() } }
            if (!dejaGardee) BoutonMontagne("D'autres boucles", "recents", actif = enCours) { g.arrete(); k.portee.launch { moteur.autres() } }
        }
    }, reperes = listOf(epingleDuDepart(b.voulu.sport, b.points.first())), point = g.point, bulle = g.bulle, corps = {
        Row(Modifier.debordeDuVolet().defilePilules(), Arrangement.spacedBy(9.dp)) { for (x in l) Pilule("${x.nom} · ${LigneSeance.nombre(x.distanceKm)}", choisie = x.id == b.id, onClick = { g.arrete(); e.choisie.value = x.id }) }
        (if (enCours) "Igor dessine d'autres boucles…" else avis)?.let { Courant(it, TenueSport.pale, 14.sp) }
        val sols = listOf(Triple("Goudron", b.goudron, GOUDRON), Triple("Chemin", b.chemin, CHEMIN), Triple("Sentier", b.sentier, SENTIER)).filter { it.second > 0 }
        Cases(listOf(
            Quatre("Distance", LigneSeance.nombre(b.distanceKm), "km"), b.monteeM.let { Quatre("D+", it?.let(LigneSeance::milliers) ?: "—", if (it != null) "m" else null) },
            Quatre("Estimé", b.tempsMin?.let { if (it < 60) "$it min" else "%d h %02d".format(it / 60, it % 60) } ?: "—"),
            if (sols.isEmpty()) Quatre("Hors route", "—") else Quatre("Hors route", "${b.horsRoute}", "%", CHEMIN)), 4)
        if (sols.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth().height(9.dp), Arrangement.spacedBy(3.dp)) { for ((_, v, c) in sols) Box(Modifier.weight(v.toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(c)) }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { for ((n, v, c) in sols) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(c)); Courant("$n $v %", TenueSport.pale, 13.5.sp, lignes = 1)
            } }
        }
        val bulle = bulleDe(b.distanceKm * 1000, k)
        ProfilDeBoucle(b.profil, g.point) { u -> g.point = u; g.bulle = bulle(u) }
        val garde = gardees.any { it.id == b.id }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BoutonTenue(if (k.ctx.actions.montrePossible()) "Démarrer → montre" else "Démarrer", Modifier.weight(1f), principal = true) { k.demarre(b) }
            BoutonTenue(if (garde) "Retirer" else "Garder", Modifier.weight(1f)) {
                if (garde) moteur.retire(b) else moteur.garde(b)
                g.note = if (garde) "Retiré de vos parcours" else "Gardé dans « Créer un parcours »"
            }
        }
        Courant(if (sols.isEmpty()) "© OpenStreetMap" else "Terrain connu sur ${b.connu} % du parcours. © OpenStreetMap", TenueSport.sourd, 13.5.sp)
    })
}

/** Comme « Démarrer » ailleurs : à la montre si elle est là ; le tracé est choisi sur la vraie carte, et le fantôme se cherche. */
private fun OutilsSport.demarre(b: Boucle) {
    val (d, f) = b.enDepart()
    if (ctx.actions.montrePossible()) ctx.actions.envoieMontre(TraceGpx(d.nom, listOf(b.points), emptyList(), b.distanceKm, b.monteeM?.toDouble() ?: 0.0))
    va(OngletSport.CARTE); regard.carteSur(d.id); appli.sortieVue.value = d.id
    explorer.sport.connue(f); explorer.sport.montre(ChoixSport.Depart(d))
    portee.launch { explorer.course.lance(b.points, ctx.carte) { ctx.igor?.fantome(it) } }
}

/** Le profil d'une boucle : le trait orange et son fondu ; le doigt y promène le point de la montagne. */
@Composable
private fun ProfilDeBoucle(p: List<Double?>, point: Float?, onTouche: (Float) -> Unit) {
    if (p.count { it != null } < 2) return
    val touche by rememberUpdatedState(onTouche)
    Canvas(Modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = "Le profil du parcours" }
        .pointerInput(p) { detectTapGestures { o -> touche((o.x / size.width).coerceIn(0f, 1f)) } }
        .pointerInput(p) { detectHorizontalDragGestures { ch, _ -> ch.consume(); touche((ch.position.x / size.width).coerceIn(0f, 1f)) } }) {
        val v = p.filterNotNull(); val bas = v.min(); val ecart = (v.max() - bas).coerceAtLeast(1.0)
        val pts = p.mapIndexedNotNull { i, a -> a?.let { Offset(size.width * i / (p.size - 1), (90f - 80f * ((it - bas) / ecart).toFloat()).dp.toPx()) } }
        val trait = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
        val aire = Path().apply { addPath(trait); lineTo(pts.last().x, size.height); lineTo(pts[0].x, size.height); close() }
        drawPath(aire, Brush.verticalGradient(listOf(SENTIER.copy(alpha = .5f), SENTIER.copy(alpha = 0f))))
        drawPath(trait, SENTIER, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        point?.let { val x = it * size.width; drawLine(TenueSport.texte.copy(alpha = .6f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()) }
    }
}
