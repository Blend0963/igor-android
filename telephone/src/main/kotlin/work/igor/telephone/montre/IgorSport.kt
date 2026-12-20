package work.igor.telephone.montre

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.explorer.SportCourse
import work.igor.commun.montre.Categorie
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import work.igor.commun.montre.ClientSport
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.Materiel
import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.Palier
import work.igor.commun.montre.PlaceCasier
import work.igor.commun.montre.Territoire
import work.igor.telephone.IgorColors
import work.igor.telephone.R
import work.igor.telephone.Site
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.Champ
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Igor Sport (croquis 148) dans l'onglet Sport : le casier (le matériel, sa marque et son logo, ses km, son palier),
 * les sommets atteints et le territoire autour de la maison. Lu au cœur (ClientSport) à chaque ouverture ; rien n'est
 * gardé sur le téléphone. Règle de la santé : ces écrans ne montrent que vos données, à vous.
 */

enum class PageSport(val titre: String) { CASIER("Casier"), SOMMETS("Sommets"), TERRITOIRE("Territoire"), BILAN("Bilan de l'année") }

/** La police du mode Sport (Barlow Condensed italique, licence OFL). */
internal val BarlowSport = FontFamily(Font(R.font.barlow_condensed_semibold_italic, FontWeight.SemiBold, FontStyle.Italic))
private val sport = TextStyle(fontFamily = BarlowSport, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic, color = IgorColors.texte)

/** La couleur d'un palier (la palette d'Igor). */
internal fun couleur(p: Palier): Color = when (p) {
    Palier.COMMUN -> IgorColors.pale
    Palier.RARE -> IgorColors.cyan
    Palier.EPIQUE -> IgorColors.orange
    Palier.LEGENDAIRE -> IgorColors.ambre
}

/** Les trois entrées d'Igor Sport, en tête de l'onglet Sport. */
@Composable
fun EntreesIgorSport(onPage: (PageSport) -> Unit) {
    Tuile(null, Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) {
        Text("IGOR SPORT", style = sport.copy(fontSize = 18.sp, color = IgorColors.rouge, letterSpacing = 1.sp))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PageSport.entries.filter { it != PageSport.BILAN }.forEach { p ->
                Text(p.titre, style = sport.copy(fontSize = 17.sp), maxLines = 1,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(IgorColors.carte2)
                        .clickable(role = Role.Button) { onPage(p) }.padding(horizontal = 10.dp, vertical = 12.dp))
            }
        }
    }
}

/** Une page d'Igor Sport. */
@Composable
fun PageIgorSport(page: PageSport, onRetour: () -> Unit) {
    val ctx = LocalContext.current
    val client = remember { Site.client(ctx)?.porte()?.let(::ClientSport) }
    Column(Modifier.fillMaxWidth()) {
        TitrePage(page.titre, onRetour)
        if (client == null) { Sous("    Ce téléphone n'est pas appairé à Igor."); return@Column }
        when (page) {
            PageSport.CASIER -> Casier(client)
            PageSport.SOMMETS -> Sommets(client)
            PageSport.TERRITOIRE -> TerritoireVue(client)
            PageSport.BILAN -> BilanPage(client)
        }
    }
}

private fun probleme(e: Exception) = e.message?.takeIf { it.isNotBlank() } ?: "Le site ne répond pas."

// ---------- le casier ----------

@Composable
private fun Casier(client: ClientSport) {
    var objets by remember { mutableStateOf<List<ObjetCasier>?>(null) }
    var materiel by remember { mutableStateOf<List<Materiel>>(emptyList()) }
    var erreur by remember { mutableStateOf<String?>(null) }
    var edite by remember { mutableStateOf<Materiel?>(null) }
    var rang by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(rang) {
        try { objets = client.casier(); materiel = client.materiel(); erreur = null } catch (e: Exception) { erreur = probleme(e) }
    }
    edite?.let { m ->
        FicheMateriel(m, nouveau = materiel.none { it.id == m.id }, onAnnule = { edite = null }) { garde ->
            scope.launch {
                val l = if (garde == null) materiel.filter { it.id != m.id }
                else if (materiel.any { it.id == garde.id }) materiel.map { if (it.id == garde.id) garde else it } else materiel + garde
                try { client.ecrisMateriel(l); edite = null; rang++ } catch (e: Exception) { erreur = probleme(e) }
            }
        }
        erreur?.let { Sous("    $it", IgorColors.ambre) }
        return
    }
    var onglet by remember { mutableStateOf<SportCourse?>(SportCourse.TRAIL) }
    val ajoute = {
        edite = Materiel(Materiel.nouvelId(materiel.map { it.id }.toSet()), "", Categorie.Course, System.currentTimeMillis(), null, false, null,
            onglet?.places?.firstOrNull() ?: PlaceCasier.PIEDS)
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        // La planche E : CASIER et « + AJOUTER », les onglets par sport, la silhouette, la grille, « prêt pour… ».
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("CASIER", style = sport.copy(fontSize = 30.sp), modifier = Modifier.weight(1f))
            if (materiel.size < Materiel.MAX) Text("+ AJOUTER", style = sport.copy(fontSize = 16.sp, color = IgorColors.fond),
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(IgorColors.orange).clickable(role = Role.Button, onClick = ajoute)
                    .padding(horizontal = 12.dp, vertical = 7.dp))
        }
        erreur?.let { Sous("    $it", IgorColors.ambre) }
        val l = objets
        if (l == null) { Sous("    Chargement…"); return@Column }
        Puces(ONGLETS, onglet, { it?.let(::nomOnglet) ?: "TOUT" }) { onglet = it }
        if (l.isEmpty()) { work.igor.telephone.coeur.Vide("Le casier est vide", "Ajoutez vos chaussures, votre vélo, votre montre : Igor compte leurs kilomètres d'après vos séances."); return@Column }
        val o = onglet
        val ici = (if (o == null) l else l.filter { it.place in o.places }).sortedWith(compareBy({ it.retire }, { -(it.km + it.heures) }))
        Silhouette(l.filter { !it.retire }, o, Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().height(230.dp))
        if (ici.isEmpty()) Sous("    Rien pour ce sport dans le casier.")
        ici.chunked(2).forEach { rangee ->
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rangee.forEach { x -> CaseObjet(client, x, Modifier.weight(1f)) { edite = materiel.firstOrNull { it.id == x.id } } }
                if (rangee.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        o?.let { sp -> PretPour(sp, work.igor.commun.explorer.CarteSport.conseils(sp, l)) }
        Sous("    Les logos viennent de Wikidata ; sans logo connu, le nom de la marque.", IgorColors.sourd)
    }
}

/** Les onglets de la planche E : les sports des courses, puis tout le casier. */
private val ONGLETS: List<SportCourse?> = listOf(SportCourse.TRAIL, SportCourse.RANDONNEE, SportCourse.SKI, SportCourse.VTT, SportCourse.KAYAK, null)
private fun nomOnglet(s: SportCourse) = when (s) { SportCourse.RANDONNEE -> "RANDO"; SportCourse.SKI -> "SKI"; else -> s.nom.uppercase() }

/** Les places de la silhouette (planche E), à gauche puis à droite. */
private val GAUCHE = listOf(PlaceCasier.TETE, PlaceCasier.HAUT, PlaceCasier.MONTRE)
private val DROITE = listOf(PlaceCasier.SAC, PlaceCasier.BATONS, PlaceCasier.PIEDS)

/** La silhouette : chaque place porte la marque de l'objet le plus utilisé ; vide, un tiret (rose si le sport le demande). */
@Composable
private fun Silhouette(actifs: List<ObjetCasier>, onglet: SportCourse?, m: Modifier) {
    val trait = IgorColors.pale
    Row(m.clip(RoundedCornerShape(18.dp)).background(IgorColors.carte).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun Colonne(places: List<PlaceCasier>, fin: Boolean) = Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = if (fin) Alignment.End else Alignment.Start) {
            places.forEach { p ->
                val x = actifs.filter { it.place == p }.maxByOrNull { it.km + it.heures }
                val demande = onglet?.places?.contains(p) == true
                Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = if (fin) Alignment.End else Alignment.Start) {
                    Text(p.nom.uppercase(), style = txt.copy(fontSize = 10.sp, color = IgorColors.sourd, letterSpacing = 0.8.sp))
                    Text(x?.let { (it.marque ?: it.nom).uppercase() } ?: "—", maxLines = 1,
                        style = sport.copy(fontSize = 16.sp, color = when { x != null -> couleur(x.palier); demande -> IgorColors.rouge; else -> IgorColors.sourd }))
                }
            }
        }
        Colonne(GAUCHE, fin = false)
        Canvas(Modifier.width(90.dp).height(200.dp)) {
            val w = size.width; val h = size.height; val e = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(trait, radius = w * 0.13f, center = Offset(w / 2, h * 0.1f), style = e)
            drawLine(trait, Offset(w / 2, h * 0.2f), Offset(w / 2, h * 0.55f), 3.dp.toPx(), StrokeCap.Round)
            drawLine(trait, Offset(w / 2, h * 0.26f), Offset(w * 0.12f, h * 0.45f), 3.dp.toPx(), StrokeCap.Round)
            drawLine(trait, Offset(w / 2, h * 0.26f), Offset(w * 0.88f, h * 0.45f), 3.dp.toPx(), StrokeCap.Round)
            drawLine(trait, Offset(w / 2, h * 0.55f), Offset(w * 0.25f, h * 0.95f), 3.dp.toPx(), StrokeCap.Round)
            drawLine(trait, Offset(w / 2, h * 0.55f), Offset(w * 0.75f, h * 0.95f), 3.dp.toPx(), StrokeCap.Round)
            drawRoundRect(trait, topLeft = Offset(w * 0.58f, h * 0.24f), size = Size(w * 0.2f, h * 0.2f), style = e)
        }
        Colonne(DROITE, fin = true)
    }
}

/** « PRÊT POUR TRAIL » ou ce qui manque. */
@Composable
private fun PretPour(s: SportCourse, conseils: List<work.igor.commun.explorer.Conseil>) {
    val manque = conseils.filter { it.objet == null }
    val c = if (manque.isEmpty()) IgorColors.vert else IgorColors.rouge
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = 0.12f))
        .border(1.dp, c.copy(alpha = 0.6f), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (manque.isEmpty()) "PRÊT POUR ${nomOnglet(s)}" else "PAS ENCORE PRÊT POUR ${nomOnglet(s)}", style = sport.copy(fontSize = 18.sp, color = c), modifier = Modifier.weight(1f))
        if (manque.isNotEmpty()) Text("${manque.size} objet${if (manque.size > 1) "s manquent" else " manque"} : " + manque.joinToString(", ") { it.place.nom.lowercase() },
            style = txt.copy(fontSize = 12.sp, color = IgorColors.pale), modifier = Modifier.padding(start = 8.dp).weight(1f))
    }
}

@Composable
private fun CaseObjet(client: ClientSport, o: ObjetCasier, m: Modifier, onClick: () -> Unit) {
    val c = couleur(o.palier)
    val forme = RoundedCornerShape(16.dp)
    Column(m.clip(forme).background(IgorColors.carte).border(1.5.dp, c.copy(alpha = if (o.retire) 0.15f else 0.7f), forme)
        .clickable(role = Role.Button, onClick = onClick).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text((o.marque ?: o.sport.nom).uppercase(), style = txt.copy(fontSize = 11.sp, color = IgorColors.pale, letterSpacing = 0.8.sp), maxLines = 1, modifier = Modifier.weight(1f))
            Text(o.palier.nom.uppercase(), style = sport.copy(fontSize = 11.sp, color = c, letterSpacing = 0.6.sp),
                modifier = Modifier.border(1.dp, c, RoundedCornerShape(6.dp)).padding(horizontal = 5.dp, vertical = 1.dp))
        }
        Logo(client, o.marque, Modifier.padding(top = 8.dp).size(48.dp))
        Text(o.nom, style = txt.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (o.retire) IgorColors.pale else IgorColors.texte), maxLines = 1,
            modifier = Modifier.padding(top = 6.dp))
        // L'usure : du cyan au rouge, la part déjà faite.
        o.usurePct?.let { u ->
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(IgorColors.trait)) {
                Box(Modifier.fillMaxWidth((u / 100).toFloat().coerceIn(0f, 1f)).height(5.dp)
                    .background(Brush.horizontalGradient(listOf(IgorColors.cyan, IgorColors.ambre, IgorColors.rouge))))
            }
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text(o.compteur(), style = sport.copy(fontSize = 20.sp))
            val fin = when {
                o.retire -> "retiré"
                o.usurePct != null && o.usurePct!! >= 80 -> "bientôt usé"
                o.usurePct != null && o.usurePct!! > 0 && o.place != PlaceCasier.MONTRE -> "sur ${(o.km * 100 / o.usurePct!!).toInt()} km"
                else -> null
            }
            fin?.let { Text("  $it", style = txt.copy(fontSize = 12.sp, color = if (it == "bientôt usé") IgorColors.rouge else IgorColors.pale), maxLines = 1) }
        }
    }
}

/** Le logo d'une marque (igor-geo), sinon ses initiales. */
@Composable
private fun Logo(client: ClientSport, marque: String?, m: Modifier) {
    val image by produceState<ImageBitmap?>(null, marque) {
        value = marque?.let { n -> withContext(Dispatchers.IO) { runCatching { client.logo(n)?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }.getOrNull() } }
    }
    Box(m.clip(RoundedCornerShape(12.dp)).background(if (image != null) Color.White else IgorColors.carte2), contentAlignment = Alignment.Center) {
        val i = image
        if (i != null) Image(i, marque, Modifier.padding(6.dp).aspectRatio(1f))
        else Text((marque ?: "?").take(2).uppercase(), style = sport.copy(fontSize = 18.sp, color = IgorColors.pale))
    }
}

@Composable
private fun FicheMateriel(m: Materiel, nouveau: Boolean, onAnnule: () -> Unit, onGarde: (Materiel?) -> Unit) {
    var nom by remember { mutableStateOf(m.nom) }
    var marque by remember { mutableStateOf(m.marque.orEmpty()) }
    var place by remember { mutableStateOf(m.place) }
    var cat by remember { mutableStateOf(m.sport) }
    var kmMax by remember { mutableStateOf(m.kmMax?.toInt()?.toString().orEmpty()) }
    var retire by remember { mutableStateOf(m.retire) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(if (nouveau) "Nouvel objet" else "Modifier", style = sport.copy(fontSize = 22.sp))
        Spacer(Modifier.height(8.dp))
        Champ(marque, { marque = it.take(40) }, "Marque (Hoka, Salomon… facultatif)")
        Spacer(Modifier.height(8.dp))
        Champ(nom, { nom = it.take(40) }, "Modèle (Speedgoat 5, vélo de route…)")
        Sous("Où il se porte")
        Puces(PlaceCasier.entries, place, { it.nom }) { place = it }
        Sous("Pour quel sport (ses séances comptent pour lui)")
        Puces(Categorie.entries, cat, { it.nom }) { cat = it }
        Spacer(Modifier.height(8.dp))
        Champ(kmMax, { v -> kmMax = v.filter(Char::isDigit).take(7) }, if (place == PlaceCasier.MONTRE) "Durée de vie : sans objet" else "Kilomètres avant usure (facultatif)", clavier = KeyboardType.Number)
        if (!nouveau) work.igor.telephone.coeur.Case("Retiré (gardé dans le casier, plus compté pour les nouvelles séances)", retire) { retire = !retire }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Bouton("Annuler", onAnnule, Modifier.weight(1f))
            Bouton("Garder", {
                onGarde(m.copy(nom = nom.trim(), marque = marque.trim().takeIf { it.isNotEmpty() }, place = place, sport = cat,
                    kmMax = kmMax.toIntOrNull()?.takeIf { it >= 1 }?.toDouble(), retire = retire))
            }, Modifier.weight(1f), SorteBouton.PRINCIPAL, actif = nom.isNotBlank())
        }
        if (!nouveau) BoutonConfirme("Retirer du casier", "Retirer « ${m.nom} » du casier ?") { onGarde(null) }
    }
}

@Composable
private fun <T> Puces(l: List<T>, choisi: T, nom: (T) -> String, onChoix: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        l.forEach { x ->
            val oui = x == choisi
            Text(nom(x), style = txt.copy(fontSize = 14.sp, color = if (oui) IgorColors.fond else IgorColors.texte),
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (oui) IgorColors.texte else IgorColors.carte2)
                    .clickable(role = Role.RadioButton) { onChoix(x) }.padding(horizontal = 12.dp, vertical = 7.dp))
        }
    }
}

// ---------- les sommets ----------

@Composable
private fun Sommets(client: ClientSport) {
    var c by remember { mutableStateOf<CollectionSommets?>(null) }
    var erreur by remember { mutableStateOf<String?>(null) }
    // Le cœur lit quelques séances à chaque demande : tant qu'il en reste, on redemande (6 par minute au plus).
    LaunchedEffect(Unit) {
        repeat(5) {
            try { c = client.collection(); erreur = null } catch (e: Exception) { erreur = probleme(e); return@LaunchedEffect }
            val x = c ?: return@LaunchedEffect
            if (x.aTraiter == 0 && !x.enCours) return@LaunchedEffect
            delay(12_000)
        }
    }
    val jour = remember { DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRENCH) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        erreur?.let { Sous("    $it", IgorColors.ambre) }
        val x = c ?: run { if (erreur == null) Sous("    Chargement…"); return@Column }
        Tuile(null, Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.Bottom) {
                Column { Text("${x.total}", style = sport.copy(fontSize = 40.sp)); Sous("sommets atteints") }
                Column { Text("${x.saison}", style = sport.copy(fontSize = 40.sp, color = IgorColors.ambre)); Sous("cette année") }
                x.sommets.maxByOrNull { it.alt }?.let { h -> Column { Text("${h.alt} m", style = sport.copy(fontSize = 40.sp, color = IgorColors.cyan)); Sous("le plus haut") } }
            }
            ObjectifSaison(client, x) { n -> c = x.copy(objectif = n) }
            if (x.aTraiter > 0 || x.enCours) Sous("Igor relit encore vos traces (${x.aTraiter} séance${if (x.aTraiter > 1) "s" else ""}) : la collection grandit.", IgorColors.sourd)
        }
        if (x.sommets.isEmpty()) work.igor.telephone.coeur.Vide("Aucun sommet pour l'instant", "Un sommet compte quand une de vos traces passe à moins de 60 m de lui (sommets d'OpenStreetMap dont l'altitude est connue).")
        x.sommets.forEach { s ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 3.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(IgorColors.carte).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("▲", style = txt.copy(fontSize = 16.sp, color = IgorColors.ambre))
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(s.nom, style = txt.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                    Sous("atteint le " + jour.format(Instant.ofEpochMilli(s.debut).atZone(ZoneId.systemDefault())), lignes = 1)
                }
                Text("${s.alt} m", style = sport.copy(fontSize = 20.sp))
            }
        }
    }
}

/** L'objectif de sommets de la saison (gardé au cœur, montré sur la carte Sport : « 23 / 50 SOMMETS »). */
@Composable
private fun ObjectifSaison(client: ClientSport, x: CollectionSommets, onGarde: (Int?) -> Unit) {
    var texte by remember(x.objectif) { mutableStateOf(x.objectif?.toString().orEmpty()) }
    var mot by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    x.objectif?.let { o ->
        Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(IgorColors.trait)) {
            Box(Modifier.fillMaxWidth((x.saison.toFloat() / o).coerceIn(0f, 1f)).height(6.dp).background(Brush.horizontalGradient(listOf(IgorColors.orange, IgorColors.ambre))))
        }
        Sous("${x.saison} / $o sommets cette saison")
    }
    Row(Modifier.padding(top = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { Champ(texte, { v -> texte = v.filter(Char::isDigit).take(4) }, "Objectif de la saison (sommets)", clavier = KeyboardType.Number) }
        val n = texte.toIntOrNull()?.takeIf { it in 1..1000 }
        Bouton(if (texte.isEmpty() && x.objectif != null) "Retirer" else "Garder", {
            scope.launch {
                try { client.ecrisObjectif(n); onGarde(n); mot = null } catch (e: Exception) { mot = probleme(e) }
            }
        }, actif = n != x.objectif && (n != null || texte.isEmpty()))
    }
    mot?.let { Sous(it, IgorColors.ambre) }
}

// ---------- le territoire ----------

@Composable
private fun TerritoireVue(client: ClientSport) {
    var t by remember { mutableStateOf<Territoire?>(null) }
    var sansMaison by remember { mutableStateOf(false) }
    var erreur by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        repeat(5) {
            try { val r = client.territoire(); if (r == null) { sansMaison = true; return@LaunchedEffect }; t = r; erreur = null }
            catch (e: Exception) { erreur = probleme(e); return@LaunchedEffect }
            if (t?.enCours != true) return@LaunchedEffect
            delay(12_000)
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        erreur?.let { Sous("    $it", IgorColors.ambre) }
        if (sansMaison) { Sous("    La maison n'a pas de position dans Home Assistant (zone.home) : pas de territoire."); return@Column }
        val x = t ?: run { if (erreur == null) Sous("    Chargement…"); return@Column }
        Tuile(null, Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) {
            Text("${"%.1f".format(Locale.FRENCH, x.pct)} %", style = sport.copy(fontSize = 52.sp, color = IgorColors.vert))
            Sous("des sentiers balisés à moins de ${x.rayonKm} km de la maison parcourus par vos traces (${x.parcourues} cases de ${x.celluleM} m sur ${x.sentiers}).")
            if (x.enCours) Sous("igor-geo télécharge encore des sentiers : le compte peut changer.", IgorColors.sourd)
        }
        if (x.cellules.isNotEmpty()) Tuile("Vos cases", Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) {
            val iMin = x.cellules.minOf { it.first }; val iMax = x.cellules.maxOf { it.first }
            val jMin = x.cellules.minOf { it.second }; val jMax = x.cellules.maxOf { it.second }
            val haut = (iMax - iMin + 1).coerceAtLeast(1); val large = (jMax - jMin + 1).coerceAtLeast(1)
            Canvas(Modifier.fillMaxWidth().aspectRatio((large.toFloat() / haut).coerceIn(0.5f, 2f)).padding(top = 8.dp)) {
                val k = minOf(size.width / large, size.height / haut)
                val c = maxOf(k, 1.5f)
                for ((i, j) in x.cellules) drawRect(IgorColors.vert, Offset((j - jMin) * k, (iMax - i) * k), Size(c, c))
            }
            Sous("Le nord en haut ; une case : ${x.celluleM} m.", IgorColors.sourd)
        }
    }
}
