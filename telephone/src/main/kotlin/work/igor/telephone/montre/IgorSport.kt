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
import work.igor.commun.montre.Categorie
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

enum class PageSport(val titre: String) { CASIER("Casier"), SOMMETS("Sommets"), TERRITOIRE("Territoire") }

/** La police du mode Sport (Barlow Condensed italique, licence OFL). */
private val BarlowSport = FontFamily(Font(R.font.barlow_condensed_semibold_italic, FontWeight.SemiBold, FontStyle.Italic))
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
            PageSport.entries.forEach { p ->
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
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        erreur?.let { Sous("    $it", IgorColors.ambre) }
        val l = objets
        if (l == null) { Sous("    Chargement…"); return@Column }
        if (l.isEmpty()) work.igor.telephone.coeur.Vide("Le casier est vide", "Ajoutez vos chaussures, votre vélo, votre montre : Igor compte leurs kilomètres d'après vos séances.")
        PlaceCasier.entries.forEach { place ->
            val ici = l.filter { it.place == place }.sortedBy { it.retire }
            if (ici.isEmpty()) return@forEach
            Text(place.nom.uppercase(), style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd, letterSpacing = 0.8.sp), modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp))
            ici.forEach { o -> CaseObjet(client, o) { edite = materiel.firstOrNull { it.id == o.id } } }
        }
        if (materiel.size < Materiel.MAX) Bouton("Ajouter un objet", {
            edite = Materiel(Materiel.nouvelId(materiel.map { it.id }.toSet()), "", Categorie.Course, System.currentTimeMillis(), null, false, null, PlaceCasier.PIEDS)
        }, Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
        Sous("    Les logos viennent de Wikidata ; sans logo connu, le nom de la marque.", IgorColors.sourd)
    }
}

@Composable
private fun CaseObjet(client: ClientSport, o: ObjetCasier, onClick: () -> Unit) {
    val c = couleur(o.palier)
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(IgorColors.carte)
        .border(1.dp, c.copy(alpha = if (o.retire) 0.15f else 0.55f), RoundedCornerShape(16.dp))
        .clickable(role = Role.Button, onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(client, o.marque, Modifier.size(52.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(o.nom, style = txt.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (o.retire) IgorColors.pale else IgorColors.texte), maxLines = 1)
            Sous(listOfNotNull(o.marque, o.sport.nom, "retiré".takeIf { o.retire }).joinToString(" · "), lignes = 1)
            o.usurePct?.let { u ->
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.trait)) {
                    Box(Modifier.fillMaxWidth((u / 100).toFloat().coerceIn(0f, 1f)).height(4.dp).background(if (u >= 90) IgorColors.rouge else c))
                }
            }
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
            Text(o.compteur(), style = sport.copy(fontSize = 22.sp))
            Text(o.palier.nom.uppercase(), style = sport.copy(fontSize = 12.sp, color = c, letterSpacing = 0.8.sp))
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
        Champ(nom, { nom = it.take(40) }, "Nom (Speedgoat 5, vélo de route…)")
        Spacer(Modifier.height(8.dp))
        Champ(marque, { marque = it.take(40) }, "Marque (facultatif)")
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
