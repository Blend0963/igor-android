package work.igor.telephone.voiture

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text as TexteLu
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import work.igor.commun.voiture.LectureTicket
import work.igor.commun.voiture.PleinAttendu
import work.igor.commun.voiture.PleinPropose
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.Photos
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.chiffres
import work.igor.telephone.coeur.txt
import work.igor.theme.creux
import work.igor.theme.verre

/** Le plein à la station (croquis 242, B) : le montant suffit, les litres en découlent. [ticket] : l'appareil photo s'ouvre d'abord. */
@Composable
internal fun FichePlein(p: PleinAttendu, ticket: Boolean, onFini: (String?) -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val scope = rememberCoroutineScope()
    var montant by remember(p.id, p.montant) { mutableStateOf(p.montant?.let { PleinPropose.nombre(it, 2) }.orEmpty()) }
    var prix by remember(p.id) { mutableStateOf(p.station.prix?.let { PleinPropose.nombre(it, 3) }.orEmpty()) }
    var km by remember(p.id, p.km) { mutableStateOf(p.km?.toString().orEmpty()) }
    var enCours by remember { mutableStateOf(false) }
    var dit by remember { mutableStateOf<String?>(null) }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var ouvert by rememberSaveable { mutableStateOf(false) }
    val appareil = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = photo?.let(::File); photo = null
        if (!ok || f == null) { f?.delete(); return@rememberLauncherForActivityResult }
        enCours = true; dit = "Lecture du ticket"
        scope.launch {
            val lu = try { TicketPhoto.lit(app, Uri.fromFile(f)) } finally { f.delete() }
            enCours = false
            val m = lu?.montant
            if (m == null) dit = "Montant illisible sur la photo"
            else {
                dit = null; montant = PleinPropose.nombre(m, 2)
                lu.prix?.let { prix = PleinPropose.nombre(it, 3) }
            }
        }
    }
    fun prend() {
        runCatching { val (f, uri) = Photos.nouvellePhoto(ctx); photo = f.path; appareil.launch(uri) }.onFailure { dit = "Aucun appareil photo sur ce téléphone" }
    }
    // Une photo restée d'une fiche quittée pendant la prise de vue.
    LaunchedEffect(Unit) { if (photo == null) withContext(Dispatchers.IO) { Photos.vide(app) } }
    LaunchedEffect(p.id) { if (ticket && !ouvert) { ouvert = true; prend() } }
    val vu = p.copy(montant = PleinPropose.tape(montant), km = km.filter(Char::isDigit).toIntOrNull(), station = p.station.copy(prix = decimal(prix)?.takeIf { it in 0.3..4.0 }))
    VuePlein(
        "Plein à ${PleinPropose.lieu(p.station.nom)}", PleinStation.sous(app, p), montant, { montant = it }, vu.litres, prix.takeIf { p.station.prix == null || PleinPropose.nombre(p.station.prix!!, 3) != prix }, { prix = it }, km, { km = it },
        dit, noter = vu.plein() != null && !enCours, onTicket = ::prend,
    ) {
        enCours = true; dit = null
        scope.launch {
            PleinStation.corrige(app, p.id, vu.station.prix, vu.km)
            if (vu.montant != p.montant) PleinStation.montant(app, p.id, vu.montant!!)
            val refus = PleinStation.note(app, p.id)
            enCours = false
            if (refus == null) onFini("Plein noté · ${PleinStation.resume(vu)}") else dit = refus
        }
    }
}

/** La vue seule (captures). [prix] null : le prix de la station est connu, il est déjà dans [sous]. */
@Composable
internal fun VuePlein(
    titre: String, sous: String, montant: String, onMontant: (String) -> Unit, litres: Double?, prix: String?, onPrix: (String) -> Unit,
    km: String, onKm: (String) -> Unit, dit: String?, noter: Boolean, onTicket: () -> Unit, onNoter: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().verre(28.dp).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).creux(26.dp), Alignment.Center) { MdiIcon("mdi:pompe", IgorColors.vert, 26.dp) }
            Column(Modifier.weight(1f)) {
                Text(titre, style = txt.copy(fontSize = 18.sp), maxLines = 2)
                Text(sous, style = txt.copy(fontSize = 14.sp, color = IgorColors.sourd))
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).creux(18.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Montant payé", style = txt.copy(color = IgorColors.pale))
            Nombre(montant, onMontant, "Montant payé, en euros", "0,00", " €", 34.sp, KeyboardType.Decimal, Modifier.weight(1f))
        }
        Ligne("Litres") { Text(litres?.let { PleinPropose.nombre(it, 2) } ?: "—", style = chiffres.copy(fontSize = 24.sp, textAlign = TextAlign.End), modifier = Modifier.weight(1f)) }
        if (prix != null) Ligne("Prix au litre") { Nombre(prix, onPrix, "Prix au litre, en euros", "1,000", " €", 24.sp, KeyboardType.Decimal, Modifier.weight(1f)) }
        Ligne("Compteur") { Nombre(km, { onKm(it.filter(Char::isDigit).take(6)) }, "Compteur, en kilomètres", "0", " km", 24.sp, KeyboardType.Number, Modifier.weight(1f), Milliers) }
        dit?.let { Text(it, style = txt.copy(color = IgorColors.ambre, fontSize = 14.sp)) }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Bouton("Ticket", onTicket, Modifier.weight(1f), picto = "mdi:ticket-photo")
            Bouton("Noter", onNoter, Modifier.weight(1f), SorteBouton.VALIDER, actif = noter)
        }
    }
}

@Composable
private fun Ligne(nom: String, valeur: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(nom, style = txt.copy(color = IgorColors.sourd)); valeur()
    }

/** « 84 512 » pour 84512, seulement à l'écran. */
private val Milliers = VisualTransformation { t ->
    val coupe = t.text.length - 3
    if (coupe <= 0) TransformedText(t, OffsetMapping.Identity)
    else TransformedText(AnnotatedString(t.text.take(coupe) + "\u202f" + t.text.drop(coupe)), object : OffsetMapping {
        override fun originalToTransformed(offset: Int) = if (offset > coupe) offset + 1 else offset
        override fun transformedToOriginal(offset: Int) = if (offset > coupe) offset - 1 else offset
    })
}

/** Un nombre qui se tape (le clavier d'Android), son unité à droite. */
@Composable
private fun Nombre(v: String, onChange: (String) -> Unit, nom: String, vide: String, unite: String, taille: TextUnit, clavier: KeyboardType, modifier: Modifier, vue: VisualTransformation = VisualTransformation.None) {
    val style = chiffres.copy(fontSize = taille, textAlign = TextAlign.End)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            v, { onChange(it.take(8)) }, Modifier.weight(1f).semantics { contentDescription = nom }, singleLine = true, textStyle = style,
            cursorBrush = SolidColor(IgorColors.texte), keyboardOptions = KeyboardOptions(keyboardType = clavier), visualTransformation = vue,
            decorationBox = { champ -> Box(Modifier.fillMaxWidth(), Alignment.CenterEnd) { if (v.isEmpty()) Text(vide, style = style.copy(color = IgorColors.sourd)); champ() } },
        )
        Text(unite, style = style)
    }
}

/** Le texte du ticket, reconnu sur le téléphone (services Google Play) : la photo n'en sort pas. */
internal object TicketPhoto {
    suspend fun lit(c: android.content.Context, photo: Uri): work.igor.commun.voiture.TicketPlein? {
        val texte = runCatching {
            val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(c, photo) }
            val lecteur = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                suspendCancellableCoroutine<TexteLu?> { s ->
                    lecteur.process(image).addOnSuccessListener { s.resume(it) }.addOnFailureListener { s.resume(null) }
                }
            } finally { lecteur.close() }
        }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it; null } ?: return null
        return LectureTicket.lit(rangees(texte.textBlocks.flatMap { b -> b.lines }.mapNotNull { l -> l.boundingBox?.let { Morceau(it.left, it.exactCenterY(), it.height(), l.text) } }))
    }

    internal class Morceau(val x: Int, val y: Float, val h: Int, val t: String)

    /** « TOTAL » à gauche et « 77,69 » à droite sont lus à part : remis sur la même ligne. */
    internal fun rangees(l: List<Morceau>): String {
        val r = ArrayList<MutableList<Morceau>>()
        for (m in l.sortedBy { it.y }) r.lastOrNull()?.takeIf { kotlin.math.abs(it.last().y - m.y) < minOf(it.last().h, m.h) * 0.5f }?.add(m) ?: r.add(mutableListOf(m))
        return r.joinToString("\n") { g -> g.sortedBy { it.x }.joinToString("  ") { it.t } }
    }
}
