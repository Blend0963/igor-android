package work.igor.telephone.bourse

import work.igor.theme.clavier.auDessusDuClavier
import work.igor.telephone.coeur.fondDePage
import work.igor.theme.defileSansCouper
import work.igor.theme.fondIgor
import work.igor.theme.verre
import work.igor.telephone.margeBas
import work.igor.telephone.margeHaut
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.glance.appwidget.updateAll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import work.igor.theme.defileEnLigne
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.bourse.ActuBourse
import work.igor.commun.bourse.ClientBourse
import work.igor.commun.bourse.LectureBourse
import work.igor.commun.bourse.LigneBourse
import work.igor.commun.bourse.ListeBourse
import work.igor.commun.bourse.SerieBourse
import work.igor.commun.bourse.ValeurTrouvee
import work.igor.telephone.IgorColors
import work.igor.telephone.READING
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.Champ
import work.igor.telephone.coeur.EnteteCoeur
import work.igor.telephone.coeur.Feuille
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.TitreFeuille
import work.igor.telephone.coeur.appelCoeur
import work.igor.telephone.coeur.enMots
import work.igor.telephone.coeur.txt
import java.text.NumberFormat
import java.util.Locale

/*
 * L'écran Bourse (croquis 138, site 0.95.0) : vos valeurs (la liste du mur, la même que le widget fait défiler), sept
 * périodes, la courbe de la valeur touchée (ou ses bougies : de vraies bougies de Yahoo, une par intervalle, dont la
 * durée est écrite), ses actualités, et « Mes valeurs » : chercher par un nom simple, ajouter, ranger (↑ ↓), retirer.
 * Des cours indicatifs, jamais un conseil.
 */

private val FR = Locale.FRENCH

internal fun prix(v: Double): String = NumberFormat.getNumberInstance(FR).apply {
    minimumFractionDigits = if (v >= 1000) 0 else 2; maximumFractionDigits = if (v >= 1000) 0 else 2
}.format(v)

internal fun variation(v: Double?): String = v?.let { (if (it >= 0) "+" else "−") + String.format(FR, "%.2f", kotlin.math.abs(it)) + " %" } ?: "—"

internal fun couleurVariation(v: Double?): Color = when {
    v == null -> IgorColors.pale
    v >= 0 -> IgorColors.vert
    else -> IgorColors.rouge
}

private sealed interface Etat {
    data object Chargement : Etat
    data class Erreur(val raison: String) : Etat
    data class Pret(val l: ListeBourse) : Etat
}

private data class Edition(
    val favoris: List<String>, val q: String = "", val trouves: List<ValeurTrouvee> = emptyList(),
    val enCours: Boolean = false, val erreur: String? = null, val enregistre: Boolean = false,
)

@Composable
fun BoursePage(onRetour: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var etat by remember { mutableStateOf<Etat>(Etat.Chargement) }
    var choisi by remember { mutableStateOf<String?>(null) }
    var periode by remember { mutableStateOf("jour") }
    var bougies by remember { mutableStateOf(false) }
    var serie by remember { mutableStateOf<SerieBourse?>(null) }
    var serieErreur by remember { mutableStateOf<String?>(null) }
    var actus by remember { mutableStateOf<List<ActuBourse>>(emptyList()) }
    var edition by remember { mutableStateOf<Edition?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    // Le portefeuille (croquis 145 E) : null tant qu'il n'est pas lu, ou pour un téléphone qui n'est pas au propriétaire.
    var portefeuilleLu by remember { mutableStateOf(false) }
    var portefeuille by remember { mutableStateOf<work.igor.commun.bourse.Portefeuille?>(null) }
    var masque by remember { mutableStateOf(work.igor.telephone.widgets.DonneesBourse.masque(ctx)) }
    var saisies by remember { mutableStateOf<Map<String, SaisieLigne>?>(null) }
    var saisieEnCours by remember { mutableStateOf(false) }
    var saisieErreur by remember { mutableStateOf<String?>(null) }

    fun dit(t: String) { message = t; scope.launch { delay(3_500); if (message == t) message = null } }

    suspend fun relis() {
        appelCoeur(ctx) { c -> ClientBourse(c.porte()).liste() }.fold({ l ->
            etat = Etat.Pret(l)
            if (choisi == null || l.valeurs.none { it.nom == choisi }) choisi = l.valeurs.firstOrNull()?.nom
            if (l.valeurs.isEmpty() && l.favoris.isEmpty()) edition = Edition(emptyList())
        }, { if (etat !is Etat.Pret) etat = Etat.Erreur(it.enMots()) else dit(it.enMots()) })
        // Un refus (pas le propriétaire) ou une panne : la carte n'apparaît pas, sans message.
        portefeuille = appelCoeur(ctx) { c -> ClientBourse(c.porte()).portefeuille() }.getOrNull()
        portefeuilleLu = true
    }

    fun redessineWidget() {
        work.igor.telephone.widgets.DonneesBourse.oublie(ctx)
        scope.launch { runCatching { work.igor.telephone.widgets.VivantWidget.relis(ctx) } }
    }

    LaunchedEffect(Unit) { relis() }
    LaunchedEffect(choisi, periode) {
        val nom = choisi ?: return@LaunchedEffect
        serieErreur = null
        appelCoeur(ctx) { c -> ClientBourse(c.porte()).serie(nom, periode) }.fold({ serie = it }, { serie = null; serieErreur = it.enMots() })
    }
    LaunchedEffect(choisi) {
        val nom = choisi ?: return@LaunchedEffect
        actus = appelCoeur(ctx) { c -> ClientBourse(c.porte()).actus(nom) }.getOrDefault(emptyList())
    }
    // Le téléphone (croquis 205) : le portefeuille d'abord, et sa courbe (vos parts, aux cours de chaque instant).
    val socle = work.igor.telephone.page205.dansLeSocle
    var enTout by remember { mutableStateOf(true) }
    val suivi = (etat as? Etat.Pret)?.l?.valeurs?.firstOrNull { it.nom == choisi }
    var actusDites by remember { mutableStateOf(work.igor.telephone.page205.ActusDeBourse()) }
    var titre by remember { mutableStateOf<ActuBourse?>(null) }
    var courbeTout by remember { mutableStateOf<Pair<String, List<work.igor.commun.bourse.PointBourse>>?>(null) }
    var courbeToutErreur by remember { mutableStateOf<String?>(null) }
    val surTout = socle && enTout && portefeuille?.total != null
    if (socle) {
        LisActusDeBourse(suivi.takeIf { portefeuilleLu && !surTout }, periode, actus) { actusDites = it }
        LaunchedEffect(surTout, periode, portefeuille) {
            val p = portefeuille
            if (!surTout || p == null) return@LaunchedEffect
            courbeToutErreur = null
            val series = mutableMapOf<String, SerieBourse>()
            work.igor.telephone.page205.CourbePortefeuille.valeurs(p).forEach { l -> appelCoeur(ctx) { c -> ClientBourse(c.porte()).serie(l.valeur, periode) }.getOrNull()?.let { series[l.valeur] = it } }
            val pts = work.igor.telephone.page205.CourbePortefeuille.calcule(p, series)
            courbeTout = pts?.let { periode to it }
            if (pts == null) courbeToutErreur = "Touchez une valeur pour voir sa courbe."
        }
        BackHandler(enabled = titre != null || (!enTout && portefeuille?.total != null && edition == null && saisies == null)) { if (titre != null) titre = null else enTout = true }
    }
    // Dans un onglet du tableau, le retour ferme seulement « Mes valeurs » (sinon il revient à l'accueil).
    BackHandler(enabled = edition != null || saisies != null || !work.igor.telephone.coeur.LocalPageTableau.current) {
        when { saisies != null -> saisies = null; edition != null -> edition = null; else -> onRetour() }
    }

    // Les marges du système (16 décembre : « ← Igor » et « Mes valeurs » passaient sous la barre d'Android).
    // Dans un onglet du tableau, c'est le tableau qui porte ces marges.
    val marges = if (socle || work.igor.telephone.coeur.LocalPageTableau.current) Modifier else Modifier.margeHaut().margeBas().auDessusDuClavier()
    Box(Modifier.fillMaxSize().then(if (socle) Modifier else Modifier.fondDePage()).then(marges)) {
        if (socle) {
            val l = (etat as? Etat.Pret)?.l
            val valeur = if (surTout) null else choisi
            val points = if (surTout) courbeTout?.takeIf { it.first == periode }?.second else serie?.takeIf { it.nom == choisi && it.periode == periode }?.points
            work.igor.telephone.page205.PageBourse(
                work.igor.telephone.page205.EtatPageBourse(l, (etat as? Etat.Erreur)?.raison, portefeuille, valeur, periode, points.orEmpty(), if (surTout) courbeToutErreur else serieErreur, bougies, masque, actusDites, message),
                work.igor.telephone.page205.GestesBourse(
                    onValeur = { if (it == null) enTout = portefeuille?.total != null else { choisi = it; enTout = false } },
                    onPeriode = { periode = it }, onBougies = { bougies = it },
                    onMasque = { masque = it; work.igor.telephone.widgets.DonneesBourse.masque(ctx, it); redessineWidget() },
                    onSuivre = { edition = Edition(l?.favoris.orEmpty()) }, onParts = { saisieErreur = null; saisies = SaisiePortefeuille.depuis(portefeuille) },
                    onTitre = { titre = it }, onReessayer = { scope.launch { etat = Etat.Chargement; relis() } },
                ),
            )
            titre?.let { a -> work.igor.telephone.page205.ParDessus(plein = true) { Box(Modifier.fillMaxSize().margeHaut().margeBas()) { ArticlePage(a, l?.valeurs.orEmpty()) } } }
        } else Column(Modifier.fillMaxSize()) {
            EnteteCoeur("Bourse", onRetour) {
                Text("Mes valeurs", style = txt.copy(fontSize = 14.sp, color = IgorColors.texte), maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, IgorColors.trait, RoundedCornerShape(16.dp))
                        .clickable(role = Role.Button) { (etat as? Etat.Pret)?.let { edition = Edition(it.l.favoris) } ?: run { edition = Edition(emptyList()) } }
                        .padding(horizontal = 14.dp, vertical = 7.dp))
            }
            when (val e = etat) {
                Etat.Chargement -> Text("Lecture des cours…", style = txt.copy(color = IgorColors.pale), modifier = Modifier.padding(18.dp))
                is Etat.Erreur -> Column(Modifier.padding(18.dp)) {
                    Text(e.raison, style = txt.copy(color = IgorColors.pale))
                    Bouton("Réessayer", { scope.launch { etat = Etat.Chargement; relis() } }, Modifier.padding(top = 12.dp))
                }
                is Etat.Pret -> Column(Modifier.fillMaxSize().defileSansCouper().padding(horizontal = 16.dp).padding(bottom = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    // Écran large (pliant ouvert, tablette) : tout dans la même colonne centrée, à la largeur de lecture.
                    Periodes(e.l.periodes, periode) { periode = it }
                    val ligne = e.l.valeurs.firstOrNull { it.nom == choisi }
                    if (ligne != null) Graphique(ligne, serie?.takeIf { it.nom == ligne.nom && it.periode == periode }, serieErreur, periode, bougies) { bougies = it }
                    Section("Vos valeurs", if (e.l.valeurs.isEmpty()) null else "touchez pour la courbe") {
                        if (e.l.valeurs.isEmpty()) Text("Aucune valeur suivie pour l'instant.", style = txt.copy(color = IgorColors.pale))
                        e.l.valeurs.forEach { v -> LigneValeur(v, v.nom == choisi) { choisi = v.nom } }
                        // Toujours visible au bas de la liste (16 décembre : « Mes valeurs » restait introuvable).
                        if (e.l.favoris.size < LectureBourse.FAVORIS_MAX)
                            Text("+ Ajouter une valeur", style = txt.copy(fontSize = 15.sp, color = IgorColors.texte),
                                modifier = Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, IgorColors.trait, RoundedCornerShape(12.dp))
                                    .clickable(role = Role.Button) { edition = Edition(e.l.favoris) }.padding(horizontal = 14.dp, vertical = 12.dp))
                    }
                    portefeuille?.let { p ->
                        CartePortefeuille(p, masque, { masque = it; work.igor.telephone.widgets.DonneesBourse.masque(ctx, it); redessineWidget() }) {
                            saisieErreur = null; saisies = SaisiePortefeuille.depuis(p)
                        }
                    }
                    if (actus.isNotEmpty()) Section("Actualités · ${choisi ?: ""}") {
                        actus.forEach { a ->
                            LigneActu(a)
                        }
                    }
                    Text(e.l.note.ifEmpty { "Cours indicatifs, en différé ; pas un conseil." }, style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.widthIn(max = READING).fillMaxWidth().padding(top = 12.dp))
                }
            }
        }
        if (!socle) message?.let { Text(it, style = txt.copy(fontSize = 13.sp), modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).verre(12.dp).padding(12.dp)) }
        saisies?.let { sa ->
            val favoris = (etat as? Etat.Pret)?.l?.favoris.orEmpty()
            FeuillePortefeuille(favoris, sa, saisieEnCours, saisieErreur, { saisies = it; saisieErreur = null }, {
                val lignes = SaisiePortefeuille.lignes(favoris, sa)
                if (lignes != null) {
                    saisieEnCours = true
                    scope.launch {
                        appelCoeur(ctx) { c -> ClientBourse(c.porte()).enregistrePortefeuille(lignes) }.fold(
                            { portefeuille = it; saisies = null; dit("Portefeuille enregistré."); redessineWidget() },
                            { x -> saisieErreur = x.enMots() },
                        )
                        saisieEnCours = false
                    }
                }
            }, { saisies = null })
        }
        edition?.let { ed ->
            val suivies = (etat as? Etat.Pret)?.l?.plusSuivis ?: emptyList()
            MesValeurs(ed, suivies,
                onChange = { edition = it },
                onChercher = {
                    val q = ed.q.trim()
                    if (q.isNotEmpty()) {
                        edition = ed.copy(enCours = true, erreur = null)
                        scope.launch {
                            appelCoeur(ctx) { c -> ClientBourse(c.porte()).cherche(q) }.fold(
                                { r -> edition = edition?.copy(trouves = r, enCours = false, erreur = if (r.isEmpty()) "Rien trouvé : essayez un autre nom." else null) },
                                { x -> edition = edition?.copy(enCours = false, erreur = x.enMots()) },
                            )
                        }
                    }
                },
                onEnregistrer = {
                    edition = ed.copy(enregistre = true, erreur = null)
                    scope.launch {
                        appelCoeur(ctx) { c -> ClientBourse(c.porte()).enregistre(ed.favoris) }.fold(
                            {
                                edition = null; dit("Valeurs enregistrées : le mur et le widget suivent."); relis()
                                // Le widget relit tout de suite la nouvelle liste.
                                work.igor.telephone.widgets.DonneesBourse.oublie(ctx)
                                runCatching { work.igor.telephone.widgets.VivantWidget.relis(ctx) }
                            },
                            { x -> edition = edition?.copy(enregistre = false, erreur = x.enMots()) },
                        )
                    }
                },
                onFerme = { edition = null },
            )
        }
    }
}

/** Un titre de presse sur une valeur : le toucher l'ouvre dans le navigateur. */
@Composable
private fun LigneActu(a: ActuBourse) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).verre(12.dp)
        .clickable(role = Role.Button) {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.lien)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }.padding(12.dp)) {
        Text(a.titre, style = txt.copy(fontSize = 15.sp))
        val quand = work.igor.commun.bourse.QuandActu.texte(a.quand, System.currentTimeMillis(), java.time.ZoneId.systemDefault())
        val sous = listOfNotNull(a.source.takeIf { it.isNotEmpty() }, quand).joinToString(" · ")
        if (sous.isNotEmpty()) Text(sous, style = txt.copy(fontSize = 12.sp, color = IgorColors.pale))
    }
}

@Composable
private fun Periodes(periodes: List<Pair<String, String>>, choisie: String, onChoix: (String) -> Unit) {
    Row(Modifier.widthIn(max = READING).fillMaxWidth().defileEnLigne().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        periodes.forEach { (k, l) ->
            val oui = k == choisie
            Text(l, style = txt.copy(fontSize = 13.sp, color = if (oui) IgorColors.fond else IgorColors.pale, fontWeight = if (oui) FontWeight.Medium else FontWeight.Normal),
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (oui) IgorColors.texte else IgorColors.carte)
                    .clickable(role = Role.Tab) { onChoix(k) }.padding(horizontal = 14.dp, vertical = 7.dp))
        }
    }
}

@Composable
internal fun Section(titre: String, droite: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.widthIn(max = READING).fillMaxWidth().padding(top = 10.dp).verre(18.dp)
        .border(1.dp, IgorColors.trait, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Text(titre.uppercase(FR), style = txt.copy(fontSize = 11.5.sp, color = IgorColors.pale, letterSpacing = 0.4.sp, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
            droite?.let { Text(it, style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd)) }
        }
        content()
    }
}

@Composable
private fun Graphique(v: LigneBourse, s: SerieBourse?, erreur: String?, periode: String, bougies: Boolean, onBougies: (Boolean) -> Unit) {
    Section(v.nom, v.etat) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${prix(v.cours)} ${v.devise}", style = txt.copy(fontSize = 26.sp, fontWeight = FontWeight.Medium))
            Spacer(Modifier.width(10.dp))
            Text(variation(v.variation), style = txt.copy(fontSize = 15.sp, color = couleurVariation(v.variation)), modifier = Modifier.padding(bottom = 4.dp))
        }
        Spacer(Modifier.height(8.dp))
        when {
            s != null && s.points.size >= 2 -> androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                // La hauteur suit la largeur (pliant ouvert : la courbe ne s'aplatit pas) : 45 %, entre 160 et 300 dp.
                Courbe(s, bougies, Modifier.fillMaxWidth().height(BourseMesures.hauteurCourbe(maxWidth.value).dp))
            }
            erreur != null -> Text(erreur, style = txt.copy(color = IgorColors.pale), modifier = Modifier.padding(vertical = 40.dp))
            else -> Text("Lecture de la courbe…", style = txt.copy(color = IgorColors.pale), modifier = Modifier.padding(vertical = 40.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (bougies) "Une bougie = ${LectureBourse.UNITE_BOUGIE[periode] ?: "un intervalle"}" else "Cours de clôture de chaque intervalle",
                style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.weight(1f))
            Text(if (bougies) "Courbe" else "Bougies", style = txt.copy(fontSize = 12.5.sp, color = IgorColors.pale),
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, IgorColors.trait, RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { onBougies(!bougies) }.padding(horizontal = 10.dp, vertical = 5.dp))
        }
    }
}

/** La courbe (clôtures) ou les bougies (ouverture, plus haut, plus bas, clôture de chaque intervalle). */
@Composable
private fun Courbe(s: SerieBourse, bougies: Boolean, modifier: Modifier) {
    val pts = s.points
    val couleur = couleurVariation(pts.last().c - pts.first().c)
    Canvas(modifier) {
        val bas = if (bougies) pts.minOf { it.l } else pts.minOf { it.c }
        val haut = if (bougies) pts.maxOf { it.h } else pts.maxOf { it.c }
        val ecart = (haut - bas).takeIf { it > 0 } ?: 1.0
        fun y(v: Double) = (size.height * (1 - (v - bas) / ecart)).toFloat()
        if (!bougies) {
            val dx = size.width / (pts.size - 1)
            val p = Path()
            pts.forEachIndexed { i, q -> if (i == 0) p.moveTo(0f, y(q.c)) else p.lineTo(i * dx, y(q.c)) }
            drawPath(p, couleur, style = Stroke(width = 2.dp.toPx()))
        } else {
            val pas = size.width / pts.size
            val corps = (pas * 0.6f).coerceAtLeast(1f)
            pts.forEachIndexed { i, q ->
                val x = i * pas + pas / 2
                val c = if (q.c >= q.o) IgorColors.vert else IgorColors.rouge
                drawLine(c, Offset(x, y(q.h)), Offset(x, y(q.l)), strokeWidth = 1f)
                val t = minOf(y(q.o), y(q.c)); val b = maxOf(y(q.o), y(q.c))
                drawRect(c, Offset(x - corps / 2, t), Size(corps, (b - t).coerceAtLeast(1f)))
            }
        }
    }
}

@Composable
private fun LigneValeur(v: LigneBourse, choisie: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp))
        .background(if (choisie) IgorColors.carte2 else Color.Transparent).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(v.nom, style = txt.copy(fontSize = 15.sp), maxLines = 1, modifier = Modifier.weight(1f))
        if (v.mini.size >= 2) {
            val c = couleurVariation(v.variation)
            Canvas(Modifier.width(64.dp).height(22.dp)) {
                val bas = v.mini.min(); val ecart = (v.mini.max() - bas).takeIf { it > 0 } ?: 1.0
                val dx = size.width / (v.mini.size - 1)
                val p = Path()
                v.mini.forEachIndexed { i, m -> val y = (size.height * (1 - (m - bas) / ecart)).toFloat(); if (i == 0) p.moveTo(0f, y) else p.lineTo(i * dx, y) }
                drawPath(p, c, style = Stroke(width = 1.5.dp.toPx()))
            }
        }
        Column(Modifier.widthIn(min = 92.dp).padding(start = 10.dp), horizontalAlignment = Alignment.End) {
            Text(prix(v.cours), style = txt.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium))
            Text(variation(v.variation), style = txt.copy(fontSize = 12.sp, color = couleurVariation(v.variation)))
        }
    }
}

@Composable
private fun MesValeurs(ed: Edition, plusSuivies: List<String>, onChange: (Edition) -> Unit, onChercher: () -> Unit, onEnregistrer: () -> Unit, onFerme: () -> Unit) {
    val plein = ed.favoris.size >= LectureBourse.FAVORIS_MAX
    fun ajoute(v: String) { if (!plein && ed.favoris.none { it.equals(v, ignoreCase = true) }) onChange(ed.copy(favoris = ed.favoris + v)) }
    Feuille(onFerme) {
        TitreFeuille("Mes valeurs", "Huit au plus ; les mêmes au mur et dans le widget, qui les fait défiler dans cet ordre.")
        Spacer(Modifier.height(10.dp))
        ed.favoris.forEachIndexed { i, f ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).verre(12.dp).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(f, style = txt.copy(fontSize = 15.sp), maxLines = 1, modifier = Modifier.weight(1f))
                Petit("↑", i > 0) { onChange(ed.copy(favoris = ed.favoris.toMutableList().apply { add(i - 1, removeAt(i)) })) }
                Petit("↓", i < ed.favoris.lastIndex) { onChange(ed.copy(favoris = ed.favoris.toMutableList().apply { add(i + 1, removeAt(i)) })) }
                Petit("✕", true) { onChange(ed.copy(favoris = ed.favoris - f)) }
            }
        }
        if (ed.favoris.isEmpty()) Text("Aucune valeur pour l'instant.", style = txt.copy(color = IgorColors.pale))
        Spacer(Modifier.height(12.dp))
        Champ(ed.q, { onChange(ed.copy(q = it.take(40), erreur = null)) }, "Un nom : Airbus, or, Nasdaq, bitcoin…")
        Bouton(if (ed.enCours) "Recherche…" else "Chercher", onChercher, Modifier.padding(top = 8.dp).fillMaxWidth(), actif = !ed.enCours && ed.q.isNotBlank())
        ed.trouves.forEach { t ->
            val deja = ed.favoris.any { it.equals(t.valeur, ignoreCase = true) }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).verre(12.dp)
                .clickable(role = Role.Button, enabled = !deja && !plein) { ajoute(t.valeur) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.nom, style = txt.copy(fontSize = 15.sp))
                    val sous = listOf(t.type, t.place).filter { it.isNotEmpty() }.joinToString(" · ")
                    if (sous.isNotEmpty()) Text(sous, style = txt.copy(fontSize = 12.sp, color = IgorColors.pale))
                }
                Text(if (deja) "✓" else "+", style = txt.copy(fontSize = 20.sp, color = if (deja || plein) IgorColors.sourd else IgorColors.texte))
            }
        }
        if (plusSuivies.isNotEmpty()) {
            Text("LES PLUS SUIVIES", style = txt.copy(fontSize = 11.sp, color = IgorColors.pale, letterSpacing = 0.4.sp), modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
            Row(Modifier.fillMaxWidth().defileEnLigne(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                plusSuivies.forEach { p ->
                    val deja = ed.favoris.any { it.equals(p, ignoreCase = true) }
                    Text(p, style = txt.copy(fontSize = 13.sp, color = if (deja) IgorColors.sourd else IgorColors.pale), maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, IgorColors.trait, RoundedCornerShape(16.dp))
                            .clickable(role = Role.Button, enabled = !deja && !plein) { ajoute(p) }.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
        }
        ed.erreur?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.ambre), modifier = Modifier.padding(top = 10.dp)) }
        Bouton(if (ed.enregistre) "Enregistrement…" else "Enregistrer", onEnregistrer, Modifier.padding(top = 14.dp).fillMaxWidth(), SorteBouton.PRINCIPAL, actif = !ed.enregistre)
    }
}

@Composable
private fun Petit(t: String, actif: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clickable(role = Role.Button, enabled = actif, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, style = txt.copy(fontSize = 17.sp, color = if (actif) IgorColors.texte else IgorColors.sourd))
    }
}

/** Les mesures de l'écran Bourse qui suivent la taille de l'écran (19 décembre : pliant ouvert et écran partagé). */
object BourseMesures {
    fun hauteurCourbe(largeur: Float): Float = (largeur * 0.45f).coerceIn(160f, 300f)
}
