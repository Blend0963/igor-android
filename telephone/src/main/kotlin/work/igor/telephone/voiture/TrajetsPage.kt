package work.igor.telephone.voiture

import work.igor.theme.clavier.auDessusDuClavier
import work.igor.theme.ListeSansCouper
import work.igor.theme.fondIgor
import work.igor.theme.verre
import work.igor.telephone.margeBas
import work.igor.telephone.margeHaut
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.explorer.PointGeo
import work.igor.commun.voiture.ClientTrajets
import work.igor.commun.voiture.Envoi
import work.igor.commun.voiture.PleinTelephone
import work.igor.commun.voiture.TrajetDetail
import work.igor.commun.voiture.TrajetVu
import work.igor.telephone.IgorColors
import work.igor.telephone.READING
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.Champ
import work.igor.telephone.coeur.EnteteCoeur
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.appelCoeur
import work.igor.telephone.coeur.enMots
import work.igor.telephone.coeur.txt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/*
 * « Trajets en voiture » (croquis 147, C et D) : le carnet des trajets lu sur le site (la part de l'autoradio et celle
 * du téléphone réunies), la fiche d'un trajet avec son tracé, l'effacer ; et « Plein fait » : litres, prix au litre,
 * compteur, noté par le script de la maison. Le téléphone du propriétaire seulement.
 */

private val FR = Locale.FRENCH
private fun eur(v: Double) = String.format(FR, "%.2f €", v)
private fun quand(ms: Long) = SimpleDateFormat("EEE d MMM · HH:mm", FR).format(Date(ms))
private fun duree(ms: Long) = work.igor.commun.voiture.ResumeTrajet.duree(ms)

/** Les chiffres d'un trajet sur une ligne : « 312 km · 3 h 05 · éco 84 ». */
internal fun chiffres(t: TrajetVu): String = listOfNotNull(
    t.km?.let { "${it.roundToInt()} km" }, duree(t.fin - t.debut), t.eco?.takeIf { it.isFinite() }?.let { "éco ${it.roundToInt()}" },
).joinToString(" · ")

/** « Péages 24,60 € · gazole ≈ 29,00 € » ; null : aucun montant. */
internal fun argent(t: TrajetVu): String? = listOfNotNull(
    t.peagesEur?.let { "Péages ${if (t.peagesEstime) "≈ " else ""}${eur(it)}" },
    t.carburantEur?.let { "gazole ≈ ${eur(it)}" },
    t.totalEur?.takeIf { t.peagesEur != null && t.carburantEur != null }?.let { "total ≈ ${eur(it)}" },
).joinToString(" · ").ifEmpty { null }

/** Un nombre tapé à la française (« 42,57 ») ; null : illisible. */
internal fun decimal(s: String): Double? = s.trim().replace(',', '.').replace(" ", "").toDoubleOrNull()?.takeIf { it.isFinite() }

@Composable
fun TrajetsPage(pleinDemande: Boolean, onRetour: () -> Unit, finA: Long? = null, ticket: Boolean = false) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var trajets by remember { mutableStateOf<List<TrajetVu>?>(null) }
    var suite by remember { mutableStateOf<Long?>(null) }
    var erreur by remember { mutableStateOf<String?>(null) }
    var fiche by remember { mutableStateOf<TrajetVu?>(null) }
    val attendu by PleinStation.attendu.collectAsState()
    LaunchedEffect(Unit) { PleinStation.lit(ctx.applicationContext) }
    var plein by remember { mutableStateOf(pleinDemande) }
    var message by remember { mutableStateOf<String?>(null) }
    // La fiche de la station ouverte, et le plein noté ailleurs entre-temps : elle se ferme, sans ouvrir une saisie vide.
    var station by remember { mutableStateOf(false) }
    LaunchedEffect(plein, attendu?.id) {
        if (!plein) station = false
        else if (attendu != null) station = true
        else if (station) { station = false; plein = false; message = "Ce plein est déjà noté, ou trop ancien" }
    }

    suspend fun lis(avant: Long?) {
        appelCoeur(ctx) { c -> ClientTrajets(c.porte()).page(avant, 30) }.fold({ p ->
            trajets = if (avant == null) p.trajets else trajets.orEmpty() + p.trajets
            suite = p.suite; erreur = null
        }, { erreur = it.enMots() })
    }
    LaunchedEffect(Unit) { lis(null) }
    // « Fin de trajet » (croquis 154) : la fiche du trajet tout juste fini, dès qu'il est au carnet (la part part
    // au site quelques secondes après le geste ; le carnet se relit à chaque envoi reçu, 2 min au plus).
    if (finA != null) LaunchedEffect(finA) {
        var montree = false
        fun cherche() { if (!montree) work.igor.commun.voiture.ficheFinie(trajets.orEmpty(), finA)?.let { fiche = it; montree = true } }
        cherche()
        kotlinx.coroutines.withTimeoutOrNull(120_000) {
            TrajetsTelephone.envoyes.collect { if (!montree) { lis(null); cherche() } }
        }
    }
    BackHandler { when { plein -> plein = false; fiche != null -> fiche = null; else -> onRetour() } }

    Box(Modifier.fillMaxSize().fondIgor().margeHaut().margeBas().auDessusDuClavier()) {
        Column(Modifier.fillMaxSize().widthIn(max = READING).align(Alignment.TopCenter)) {
            EnteteCoeur("Trajets en voiture", onRetour) {
                Text("Plein fait", style = txt.copy(fontSize = 14.sp, color = IgorColors.vert), maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { plein = true }.padding(horizontal = 14.dp, vertical = 7.dp))
            }
            message?.let { Text(it, style = txt.copy(color = IgorColors.pale, fontSize = 14.sp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            when {
                // La voiture était à une station : le montant suffit. Sinon, la saisie complète.
                plein && attendu != null -> FichePlein(attendu!!, ticket) { m -> plein = false; message = m }
                plein && station -> Unit
                plein -> SaisiePlein(onFini = { m -> plein = false; message = m })
                fiche != null -> FicheTrajet(fiche!!, onEfface = { id ->
                    scope.launch {
                        appelCoeur(ctx) { c -> ClientTrajets(c.porte()).efface(id) }.fold({
                            trajets = trajets?.filterNot { it.id == id }; fiche = null; message = "Trajet effacé."
                        }, { message = it.enMots() })
                    }
                })
                trajets == null -> Text(erreur ?: "Lecture…", style = txt.copy(color = if (erreur != null) IgorColors.ambre else IgorColors.sourd), modifier = Modifier.padding(16.dp))
                trajets!!.isEmpty() -> Text(
                    "Aucun trajet dans le carnet. Chaque trajet de la voiture y entre ; avec un guidage sur ce téléphone, il a aussi son tracé et ses péages.",
                    style = txt.copy(color = IgorColors.pale), modifier = Modifier.padding(16.dp),
                )
                else -> ListeSansCouper(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    erreur?.let { e -> item { Text(e, style = txt.copy(color = IgorColors.ambre, fontSize = 14.sp), modifier = Modifier.padding(horizontal = 16.dp)) } }
                    items(trajets!!, key = { it.id }) { t -> LigneTrajet(t) { fiche = t } }
                    suite?.let { s -> item { Bouton("Plus anciens", { scope.launch { lis(s) } }, Modifier.padding(16.dp).fillMaxWidth()) } }
                }
            }
        }
    }
}

@Composable
private fun LigneTrajet(t: TrajetVu, onClick: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().verre(14.dp)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp)) {
        Text(quand(t.debut), style = txt.copy(color = IgorColors.sourd, fontSize = 13.sp))
        Text(listOfNotNull(t.depart, t.arrivee).joinToString(" → ").ifEmpty { "Trajet" }, style = txt.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        Text(chiffres(t), style = txt.copy(color = IgorColors.pale, fontSize = 14.sp))
        argent(t)?.let { Text(it, style = txt.copy(color = IgorColors.vert, fontSize = 14.sp)) }
    }
}

@Composable
private fun FicheTrajet(t: TrajetVu, onEfface: (String) -> Unit) {
    val ctx = LocalContext.current
    var detail by remember(t.id) { mutableStateOf<TrajetDetail?>(null) }
    var confirme by remember(t.id) { mutableStateOf(false) }
    LaunchedEffect(t.id) { if (t.trace) detail = appelCoeur(ctx) { c -> ClientTrajets(c.porte()).detail(t.id) }.getOrNull() }
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
        Text(quand(t.debut), style = txt.copy(color = IgorColors.sourd, fontSize = 13.sp))
        Text(listOfNotNull(t.depart, t.arrivee).joinToString(" → ").ifEmpty { "Trajet" }, style = txt.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium))
        Text(chiffres(t), style = txt.copy(color = IgorColors.pale))
        t.litres?.let { Text("Gazole ≈ ${String.format(FR, "%.1f", it)} L", style = txt.copy(color = IgorColors.pale)) }
        argent(t)?.let { Text(it, style = txt.copy(color = IgorColors.vert)) }
        Spacer(Modifier.height(12.dp))
        val pts = detail?.points.orEmpty()
        if (pts.size >= 2) Trace(pts, Modifier.fillMaxWidth().height(240.dp).verre(14.dp))
        else if (!t.trace) Text("Sans tracé : le téléphone ne guidait pas ce trajet.", style = txt.copy(color = IgorColors.sourd, fontSize = 13.sp))
        Spacer(Modifier.height(18.dp))
        if (!confirme) Bouton("Effacer ce trajet", { confirme = true }, Modifier.fillMaxWidth())
        else Bouton("Effacer pour de bon", { onEfface(t.id) }, Modifier.fillMaxWidth(), SorteBouton.DANGER)
    }
}

/** Le tracé sur un fond uni (pas de fond de carte ici) : le départ en pâle, l'arrivée en vert. */
@Composable
private fun Trace(pts: List<PointGeo>, modifier: Modifier) {
    Canvas(modifier.padding(14.dp)) {
        val minLat = pts.minOf { it.lat }; val maxLat = pts.maxOf { it.lat }
        val minLon = pts.minOf { it.lon }; val maxLon = pts.maxOf { it.lon }
        val kx = kotlin.math.cos(Math.toRadians((minLat + maxLat) / 2))
        val l = ((maxLon - minLon) * kx).coerceAtLeast(1e-6); val h = (maxLat - minLat).coerceAtLeast(1e-6)
        val e = minOf(size.width / l, size.height / h).toFloat()
        val ox = (size.width - (l * e).toFloat()) / 2; val oy = (size.height - (h * e).toFloat()) / 2
        fun o(p: PointGeo) = Offset(ox + ((p.lon - minLon) * kx * e).toFloat(), oy + ((maxLat - p.lat) * e).toFloat())
        val chemin = Path().apply { pts.forEachIndexed { i, p -> val q = o(p); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }
        drawPath(chemin, IgorColors.cyan, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(IgorColors.pale, 6.dp.toPx(), o(pts.first()))
        drawCircle(IgorColors.vert, 7.dp.toPx(), o(pts.last()))
    }
}

/** « Plein fait » : litres, prix au litre (facultatif), compteur ; noté par le script de la maison (croquis 147, D). */
@Composable
private fun SaisiePlein(onFini: (String?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var litres by remember { mutableStateOf("") }
    var prix by remember { mutableStateOf("") }
    var km by remember { mutableStateOf("") }
    var enCours by remember { mutableStateOf(false) }
    var dit by remember { mutableStateOf<String?>(null) }
    val id = remember { PleinTelephone.nouvelId() }
    val l = decimal(litres); val p = prix.takeIf { it.isNotBlank() }?.let(::decimal); val k = km.filter { it.isDigit() }.toIntOrNull()
    val plein = l?.let { PleinTelephone(id, it, p, k ?: -1) }?.takeIf { it.json() != null && (prix.isBlank() || p != null) }
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Plein fait", style = txt.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium))
        Champ(litres, { litres = it }, "Litres (ex. 42,57)", clavier = KeyboardType.Decimal)
        Champ(prix, { prix = it }, "Prix au litre (facultatif, ex. 1,849)", clavier = KeyboardType.Decimal)
        Champ(km, { km = it }, "Compteur (km)", clavier = KeyboardType.Number)
        if (l != null && p != null) Text("Total : ${eur(l * p)}", style = txt.copy(color = IgorColors.pale))
        dit?.let { Text(it, style = txt.copy(color = IgorColors.ambre, fontSize = 14.sp)) }
        Bouton(if (enCours) "Envoi…" else "Noter le plein", {
            val q = plein ?: return@Bouton
            enCours = true
            scope.launch {
                val r = appelCoeur(ctx) { c -> ClientTrajets(c.porte()).plein(q) }
                enCours = false
                when (val e = r.getOrNull()) {
                    Envoi.Fait -> onFini("Plein noté par la maison.")
                    is Envoi.Refuse -> dit = e.raison
                    is Envoi.Plustard -> dit = e.raison + " Réessayez dans un instant."
                    null -> dit = r.exceptionOrNull()?.enMots()
                }
            }
        }, Modifier.fillMaxWidth(), SorteBouton.PRINCIPAL, actif = plein != null && !enCours)
        Bouton("Annuler", { onFini(null) }, Modifier.fillMaxWidth())
    }
}
