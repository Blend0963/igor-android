package work.igor.telephone.voiture

import work.igor.theme.clavier.auDessusDuClavier
import work.igor.theme.ListeSansCouper
import work.igor.theme.fondIgor
import work.igor.theme.verre
import work.igor.theme.defileSansCouper
import work.igor.commun.voiture.ClientDepenses
import work.igor.commun.voiture.ClientSante
import work.igor.commun.voiture.ConsoTrajet
import work.igor.commun.voiture.CourbesTrajet
import work.igor.commun.voiture.MotsSante
import work.igor.commun.voiture.ReleveTrajet
import work.igor.commun.voiture.SanteVoiture
import work.igor.telephone.coeur.Feuille
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import work.igor.commun.voiture.DepensesRoute
import work.igor.commun.voiture.MoisDepenses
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
 * « Dépenses de route » (croquis 244 ; « Trajets en voiture » du croquis 147) : le mois, péages et carburant, puis le carnet des trajets lu sur le site (la part de l'autoradio et celle
 * du téléphone réunies), la fiche d'un trajet avec son tracé, l'effacer ; et « Plein fait » : litres, prix au litre,
 * compteur, noté par le script de la maison. Le téléphone du propriétaire seulement.
 */

private val FR = Locale.FRENCH
private fun eur(v: Double) = String.format(FR, "%.2f €", v)

/** Un nombre tapé à la française (« 42,57 ») ; null : illisible. */
internal fun decimal(s: String): Double? = s.trim().replace(',', '.').replace(" ", "").toDoubleOrNull()?.takeIf { it.isFinite() }

/** [demande] : ce que la page Voiture ouvre directement ; « retour » y ramène, sans passer par la liste. */
@Composable
fun TrajetsPage(pleinDemande: Boolean, onRetour: () -> Unit, finA: Long? = null, ticket: Boolean = false, demande: DemandeVoiture? = null) {
    if (demande?.sante != null) {
        var s by remember { mutableStateOf(demande.sante) }
        SantePage(s, { s = it }, dossier = demande.quoi == DemandeVoiture.Quoi.GARAGE, onRetour = onRetour)
        return
    }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var trajets by remember { mutableStateOf<List<TrajetVu>?>(null) }
    var suite by remember { mutableStateOf<Long?>(null) }
    var erreur by remember { mutableStateOf<String?>(null) }
    var fiche by remember { mutableStateOf(demande?.trajet) }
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
    // Ce que coûte la route chaque mois ; un site d'avant la 0.138 n'en dit rien : la liste seule.
    var mois by remember { mutableStateOf<List<MoisDepenses>?>(null) }
    LaunchedEffect(Unit) { TrajetsTelephone.envoyes.collect { appelCoeur(ctx) { c -> ClientDepenses(c.porte()).mois() }.getOrNull()?.let { mois = it } } }
    // La santé de la voiture (croquis 245) ; un site plus ancien n'en dit rien : la ligne n'apparaît pas.
    var sante by remember { mutableStateOf<SanteVoiture?>(null) }
    var santeOuverte by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { sante = appelCoeur(ctx) { c -> ClientSante(c.porte()).sante() }.getOrNull() }
    // « Moyenne de la voiture » : la feuille ouverte sur la consommation de la fiche ; [etalonnages] fait relire la fiche.
    var moyenne by remember { mutableStateOf<ConsoTrajet?>(null) }
    var moyenneDit by remember { mutableStateOf<String?>(null) }
    var moyenneEnCours by remember { mutableStateOf(false) }
    var etalonnages by remember { mutableStateOf(0) }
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
    // « Plein fait » ouvert depuis la page Voiture, puis « Annuler » : retour à cette page. Ouvert depuis la liste ou une fiche : il se ferme seul.
    val pleinSeul = demande?.quoi == DemandeVoiture.Quoi.PLEIN
    var pleinIci by remember { mutableStateOf(false) }
    fun pleinFini(m: String?) { plein = false; pleinIci = false; message = m; if (m == null && pleinSeul) onRetour() }
    fun recule() { when { moyenne != null -> moyenne = null; plein && (pleinIci || !pleinSeul) -> { plein = false; pleinIci = false }; fiche != null && fiche?.id != demande?.trajet?.id -> fiche = null; else -> onRetour() } }
    BackHandler { recule() }

    sante?.takeIf { santeOuverte }?.let { s -> SantePage(s, { sante = it }, onRetour = { santeOuverte = false }); return }

    Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().fondIgor().margeHaut().margeBas().auDessusDuClavier()) {
        Column(Modifier.fillMaxSize().widthIn(max = READING).align(Alignment.TopCenter)) {
            EnteteCoeur("Dépenses de route", { if (demande == null) onRetour() else recule() }) {
                Text("Plein fait", style = txt.copy(fontSize = 14.sp, color = IgorColors.vert), maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { plein = true; pleinIci = true }.padding(horizontal = 14.dp, vertical = 7.dp))
            }
            message?.let { Text(it, style = txt.copy(color = IgorColors.pale, fontSize = 14.sp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            when {
                // La voiture était à une station : le montant suffit. Sinon, la saisie complète.
                plein && attendu != null -> FichePlein(attendu!!, ticket) { m -> pleinFini(m) }
                plein && station -> Unit
                plein -> SaisiePlein(onFini = { m -> pleinFini(m) })
                fiche != null -> FicheTrajet(fiche!!, etalonnages, onConso = { moyenneDit = null; moyenne = it }, onEfface = { id ->
                    scope.launch {
                        appelCoeur(ctx) { c -> ClientTrajets(c.porte()).efface(id, paiements = true) }.fold({
                            trajets = trajets?.filterNot { it.id == id }; VoitureLue.efface(id); fiche = null; message = "Trajet effacé."
                        }, { message = it.enMots() })
                    }
                })
                trajets == null -> Text(erreur ?: "Lecture…", style = txt.copy(color = if (erreur != null) IgorColors.ambre else IgorColors.sourd), modifier = Modifier.padding(16.dp))
                trajets!!.isEmpty() -> Text(
                    "Aucun trajet dans le carnet. Chaque trajet de la voiture y entre ; avec un guidage sur ce téléphone, il a aussi son tracé et ses péages.",
                    style = txt.copy(color = IgorColors.pale), modifier = Modifier.padding(16.dp),
                )
                else -> ListeSansCouper(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    mois?.let { m -> item(key = "mois") { CarteMois(DepensesRoute.derniers(m, System.currentTimeMillis(), java.time.ZoneId.systemDefault()), Modifier.padding(horizontal = 16.dp)) } }
                    sante?.let { s -> item(key = "sante") { LigneSante(s, Modifier.padding(horizontal = 16.dp)) { santeOuverte = true } } }
                    erreur?.let { e -> item { Text(e, style = txt.copy(color = IgorColors.ambre, fontSize = 14.sp), modifier = Modifier.padding(horizontal = 16.dp)) } }
                    items(trajets!!, key = { it.id }) { t -> Box(Modifier.padding(horizontal = 16.dp)) { LigneTrajet(t, System.currentTimeMillis(), java.time.ZoneId.systemDefault()) { fiche = t } } }
                    suite?.let { s -> item { Bouton("Plus anciens", { scope.launch { lis(s) } }, Modifier.padding(16.dp).fillMaxWidth()) } }
                }
            }
        }
    }
    val t = fiche; val conso = moyenne
    if (t != null && conso != null) Feuille({ moyenne = null }) {
        SaisieMoyenne(conso, moyenneDit, moyenneEnCours) { l ->
            moyenneEnCours = true
            scope.launch {
                appelCoeur(ctx) { c -> ClientSante(c.porte()).etalonne(t.id, l) }.fold({ moyenne = null; etalonnages++; message = "Moyenne enregistrée"; lis(null) }, { moyenneDit = it.motVoiture() })
                moyenneEnCours = false
            }
        }
    }
    }
}

/** Les comparaisons déjà demandées : rouvrir une fiche ne redemande pas l'itinéraire. */
private val SANS_PEAGE = java.util.concurrent.ConcurrentHashMap<String, work.igor.commun.voiture.SansPeage>()

@Composable
private fun FicheTrajet(t: TrajetVu, etalonnages: Int, onConso: (ConsoTrajet) -> Unit, onEfface: (String) -> Unit) {
    val ctx = LocalContext.current
    var detail by remember(t.id) { mutableStateOf<TrajetDetail?>(null) }
    var confirme by remember(t.id) { mutableStateOf(false) }
    LaunchedEffect(t.id) { if (t.trace) detail = appelCoeur(ctx) { c -> ClientTrajets(c.porte()).detail(t.id) }.getOrNull() }
    val pts = detail?.points.orEmpty()
    var sans by remember(t.id) { mutableStateOf<work.igor.commun.voiture.SansPeage?>(null) }
    LaunchedEffect(t.id, pts.size) {
        if (pts.size >= 2) sans = SANS_PEAGE[t.id] ?: runCatching { work.igor.telephone.Site.client(ctx)?.geo() }.getOrNull()?.let { DepensesRoute.sansPeage(it, t, pts) }?.also { SANS_PEAGE[t.id] = it }
    }
    // Ce que la voiture a dit du trajet ; sans relevé, ou sur un site plus ancien, ses cartes n'apparaissent pas.
    var releve by remember(t.id) { mutableStateOf<ReleveTrajet?>(null) }
    var courbes by remember(t.id) { mutableStateOf<CourbesTrajet?>(null) }
    LaunchedEffect(t.id, etalonnages) {
        withContext(Dispatchers.Default) {
            val r = appelCoeur(ctx) { c -> ClientSante(c.porte()).releve(t.id) }
                // Des courbes trop lourdes ou coupées en route : les chiffres seuls.
                .recoverCatching { appelCoeur(ctx) { c -> ClientSante(c.porte()).releve(t.id, courbes = false) }.getOrThrow() }.getOrNull() ?: return@withContext
            courbes = CourbesTrajet.de(r.parts, r.codes, r.moments); releve = r
        }
    }
    Column(Modifier.fillMaxSize().defileSansCouper().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        DetailDepenses(t, sans, System.currentTimeMillis(), java.time.ZoneId.systemDefault())
        Spacer(Modifier.height(14.dp))
        releve?.let { r -> CartesDuTrajet(r, courbes, java.time.ZoneId.systemDefault(), onConso) }
        if (pts.size >= 2) Trace(pts, Modifier.fillMaxWidth().height(240.dp).verre(22.dp))
        else if (!t.trace) Text("Sans tracé : aucun relevé du téléphone pour ce trajet", style = txt.copy(color = IgorColors.sourd, fontSize = 13.sp))
        Spacer(Modifier.height(18.dp))
        if (!confirme) Bouton("Effacer ce trajet", { confirme = true }, Modifier.fillMaxWidth())
        else Bouton("Effacer pour de bon", { onEfface(t.id) }, Modifier.fillMaxWidth(), SorteBouton.DANGER)
    }
}

/** « Voiture » et « Courbes », sous les dépenses ; chacune seulement si la voiture l'a donnée. */
@Composable
internal fun CartesDuTrajet(r: ReleveTrajet, courbes: CourbesTrajet?, zone: java.time.ZoneId, onConso: (ConsoTrajet) -> Unit) {
    val lignes = remember(r) { MotsSante.lignes(r) }
    if (lignes.isNotEmpty() || r.conso != null) { CarteVoiture(lignes, r.conso) { r.conso?.let(onConso) }; Spacer(Modifier.height(14.dp)) }
    courbes?.let { CarteCourbes(it, zone); Spacer(Modifier.height(14.dp)) }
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
