package work.igor.explorer.ecrans.sport.appli

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.Materiel
import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.Palier
import work.igor.commun.montre.PlaceCasier
import work.igor.commun.sport.MarqueProposee
import work.igor.commun.sport.ModelesProposes
import work.igor.commun.sport.ProduitTrouve
import work.igor.explorer.ecrans.ui.Barlow
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Pictos
import work.igor.explorer.ecrans.sport.*
import androidx.compose.ui.unit.em
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.fillMaxHeight

/* ----- Le casier (croquis 148 E, puis 149 E : marque et modèle trouvés pour vous) ----- */

/** Les logos déjà lus (le processus seulement) : une marque sans logo garde null. */
private val logos = java.util.concurrent.ConcurrentHashMap<String, Any>()
private object SansLogo

/** Le logo d'une marque (base de marques d'Igor, logo de Wikidata, par igor-geo) ; sans logo, son nom dans un cadre pointillé, comme sur les planches. */
@Composable
internal fun LogoMarque(ctx: ContexteExplorer, marque: String?, modifier: Modifier) {
    val cle = marque?.trim()?.lowercase()?.takeIf { it.length >= 2 }
    val image by produceState<ImageBitmap?>(null, cle) {
        if (cle == null) return@produceState
        (logos[cle] as? ImageBitmap)?.let { value = it; return@produceState }
        if (logos[cle] === SansLogo) return@produceState
        val octets = try { ctx.igor?.appliSport?.logo(cle) } catch (x: CancellationException) { throw x } catch (_: Exception) { null }
        val b = octets?.let { withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
        logos[cle] = b ?: SansLogo
        value = b
    }
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(if (image != null) Color.White else Color(0x38000000))
        .let { if (image == null) it.border(1.dp, TenueSport.filet, RoundedCornerShape(12.dp)) else it }.padding(4.dp), contentAlignment = Alignment.Center) {
        val i = image
        if (i != null) Image(i, marque, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else Etiquette(marque ?: "—", espace = 0.2.em)
    }
}

private fun teintePalier(p: Palier) = when (p) {
    Palier.COMMUN -> TenueSport.pale
    Palier.RARE -> TenueSport.bleu
    Palier.EPIQUE -> TenueSport.violet
    Palier.LEGENDAIRE -> TenueSport.ambre
}

@Composable
internal fun PageCasier(appli: EtatAppliSport, moteur: MoteurAppliSport, ctx: ContexteExplorer) {
    var ajout by remember { mutableStateOf(false) }
    var fiche by remember { mutableStateOf<String?>(null) }
    // Le set ouvert : null fermé ; un set sans id (« + Set ») pour en faire un.
    var setOuvert by remember { mutableStateOf<work.igor.commun.montre.SetMateriel?>(null) }
    var nouveauSet by remember { mutableStateOf(false) }
    if (ajout) { NouvelObjet(appli, moteur, ctx) { ajout = false }; return }
    fiche?.let { id -> FicheObjet(appli, moteur, ctx, id) { fiche = null }; return }
    if (nouveauSet || setOuvert != null) { FicheSet(appli, moteur, setOuvert) { nouveauSet = false; setOuvert = null }; return }
    val casier by appli.casier.collectAsState()
    Column(Modifier.fillMaxSize()) {
        TitrePage("Casier") {
            BoutonTenue("Ajouter", principal = true, hauteur = 40.dp, picto = "plus") { ajout = true }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Écran ouvert (pliant) : trois cases par ligne.
            val ouvert = maxWidth >= 600.dp
            Row(Modifier.fillMaxSize()) {
                val l = casier
                Column(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 6.dp)) {
                    when {
                        l == null -> TexteCourant("Le casier se lit au cœur d'Igor…")
                        l.isEmpty() -> TexteCourant("Le casier est vide : ajoutez vos chaussures, votre sac, vos bâtons… Igor compte leurs kilomètres avec vos séances.")
                        else -> {
                            val n = if (ouvert) 3 else 2
                            for (ligne in l.filter { !it.retire }.chunked(n)) Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (o in ligne) CaseObjet(ctx, o, Modifier.weight(1f).fillMaxHeight()) { fiche = o.id }
                                repeat(n - ligne.size) { Spacer(Modifier.weight(1f)) }
                            }
                            SetsDuCasier(appli) { s -> if (s == null) nouveauSet = true else setOuvert = s }
                            RetiresDuCasier(appli) { fiche = it }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Une case du casier (planche G) : le palier se lit par un filet de lumière en haut, un halo dans l'angle et
 * l'étiquette (rare en bleu, épique en violet, légendaire en ambre, commun neutre) ; puis la marque, le nom, le
 * compteur et l'usure, neutre, qui passe à l'ambre quand l'objet est bientôt usé.
 */
@Composable
private fun CaseObjet(ctx: ContexteExplorer, o: ObjetCasier, modifier: Modifier, onClick: () -> Unit) {
    val c = teintePalier(o.palier)
    val commun = o.palier == Palier.COMMUN
    Box(modifier.verreSport(22.dp, halo = c.takeUnless { commun }, forceHalo = if (o.palier == Palier.LEGENDAIRE) 0.18f else 0.14f)
        .then(if (commun) Modifier else Modifier.drawWithContent {
            drawContent()
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c.copy(alpha = 0.9f), Color.Transparent), 22.dp.toPx(), size.width - 22.dp.toPx()),
                Offset(22.dp.toPx(), 0f), Size(size.width - 44.dp.toPx(), 1.5.dp.toPx()))
        })
        .clickable(role = Role.Button, onClick = onClick).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 16.dp)) {
        Column {
            Etiquette(o.palier.nom, couleur = c, picto = o.place.picto.takeIf { Pictos.CHEMINS.containsKey(it) || PictosSportTrait.TRACES.containsKey(it) } ?: "tshirt-crew", teintePicto = c)
            LogoMarque(ctx, o.marque, Modifier.padding(vertical = 12.dp).fillMaxWidth().height(44.dp))
            TitreSport(o.nom, TenueSport.texte, 18.sp, lignes = 1)
            Courant(listOfNotNull(o.marque, o.compteur()).joinToString(" · "), TenueSport.pale, 13.sp, Modifier.padding(top = 4.dp), lignes = 1)
            o.usurePct?.let { u ->
                JaugeFine((u / 100).toFloat(), Modifier.padding(top = 11.dp, bottom = 6.dp), if (u >= 80) TenueSport.ambre else TenueSport.texte)
                val fin = when {
                    u >= 80 -> "bientôt usé"
                    u > 0 && o.place != PlaceCasier.MONTRE -> "sur ${(o.km * 100 / u).toInt()} km"
                    else -> null
                }
                fin?.let { Courant(it, if (u >= 80) TenueSport.ambre else TenueSport.sourd, 12.sp) }
            }
        }
    }
}

/** Les places proposées en premier (planche E) ; « Autre » pour le reste. */
private val PLACES = listOf(PlaceCasier.PIEDS, PlaceCasier.SAC, PlaceCasier.TETE, PlaceCasier.HAUT, PlaceCasier.BAS, PlaceCasier.MAINS,
    PlaceCasier.MONTRE, PlaceCasier.BATONS, PlaceCasier.VELO, PlaceCasier.SKI, PlaceCasier.BATEAU, PlaceCasier.AUTRE)
private val SPORTS = listOf(Categorie.Course, Categorie.Randonnee, Categorie.Velo, Categorie.Marche, Categorie.Natation, Categorie.Autre)

/** Le nouvel objet (planche E) : la marque proposée pendant la saisie, puis le modèle ; ou le code-barres lu. */
@Composable
private fun NouvelObjet(appli: EtatAppliSport, moteur: MoteurAppliSport, ctx: ContexteExplorer, onFerme: () -> Unit) {
    val sport = ctx.igor?.appliSport
    val portee = rememberCoroutineScope()
    var marque by remember { mutableStateOf("") }
    var modele by remember { mutableStateOf("") }
    var place by remember { mutableStateOf(PlaceCasier.PIEDS) }
    var categorie by remember { mutableStateOf(Categorie.Course) }
    var marqueChoisie by remember { mutableStateOf(false) }
    var trouve by remember { mutableStateOf<ProduitTrouve?>(null) }
    var produits by remember { mutableStateOf<List<ProduitTrouve>>(emptyList()) }
    var pasTrouve by remember { mutableStateOf(false) }
    var avis by remember { mutableStateOf<String?>(null) }
    var envoi by remember { mutableStateOf(false) }
    var usage by remember { mutableStateOf(false) }
    var depart by remember { mutableStateOf(DepartSaisi()) }
    val materiel by appli.materiel.collectAsState()
    // Les marques de la base d'Igor (selon la place), demandées après une courte pause de la frappe.
    val marques by produceState<List<MarqueProposee>>(emptyList(), marque, marqueChoisie, place) {
        value = emptyList()
        if (marqueChoisie || marque.trim().length < 2 || sport == null) return@produceState
        delay(350)
        value = try { sport.marquesDe(marque, work.igor.commun.montre.GestesCasier.sorte(place)) } catch (x: CancellationException) { throw x } catch (_: Exception) { emptyList() }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TitrePage("Nouvel objet") { TexteSport("✕", TeintesAppli.pale, 24.sp, Modifier.clickable(role = Role.Button, onClick = onFerme).padding(6.dp)) }
        val col = Modifier.padding(horizontal = 20.dp)
        Etiquette("Marque", col)
        Champ(marque, col) { marque = it.take(40); marqueChoisie = false }
        if (marques.isNotEmpty()) Liste(col) {
            for (m in marques.take(5)) Row(Modifier.fillMaxWidth().clickable { marque = m.nom; marqueChoisie = true }.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                LogoMarque(ctx, m.nom, Modifier.size(width = 56.dp, height = 30.dp))
                TexteCourant(m.nom, TeintesAppli.texte, 16.sp, Modifier.weight(1f).padding(start = 12.dp), lignes = 1)
                TexteCourant(m.description?.take(24) ?: "Igor", TeintesAppli.pale, 12.sp, lignes = 1)
            }
        }
        Etiquette("Modèle", col)
        Champ(modele, col) { modele = it.take(40) }
        val modeles = remember(marque, materiel, produits) { ModelesProposes.pour(marque, materiel, produits) }.filter { !it.nom.equals(modele, ignoreCase = true) }
        if (modeles.isNotEmpty()) Liste(col) {
            for (m in modeles) Row(Modifier.fillMaxWidth().clickable { modele = m.nom.take(40) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                TexteCourant(m.nom, TeintesAppli.texte, 16.sp, Modifier.weight(1f), lignes = 1)
                TexteCourant(m.origine, TeintesAppli.pale, 12.sp)
            }
        }
        Etiquette("Où il se porte", col)
        Row(col.horizontalScroll(rememberScrollState())) { for (p in PLACES) PuceSport(p.nom, p == place) { place = p } }
        Etiquette("Pour", col)
        Row(col.horizontalScroll(rememberScrollState())) { for (c in SPORTS) PuceSport(c.nom, c == categorie) { categorie = c } }
        Etiquette("État", col)
        Row(col) { PuceSport("Neuf", !usage) { usage = false }; PuceSport("Déjà utilisé", usage) { usage = true } }
        if (usage) {
            TexteCourant("Ce qu'il a déjà fait avant Igor (facultatif) : Igor l'ajoute à ses séances.", TeintesAppli.pale, 13.sp, col.padding(top = 6.dp))
            Row(col.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChampCasier(depart.km, Modifier.weight(1f), nombre = true, indice = "km") { depart = depart.copy(km = it.take(9)) }
                ChampCasier(depart.seances, Modifier.weight(1f), nombre = true, indice = "séances") { depart = depart.copy(seances = it.take(6)) }
                ChampCasier(depart.heures, Modifier.weight(1f), nombre = true, indice = "heures") { depart = depart.copy(heures = it.take(6)) }
            }
        }
        trouve?.let { p ->
            Panneau(col.fillMaxWidth().padding(top = 14.dp), bord = TeintesAppli.menthe) {
                Column {
                    TexteCourant("Trouvé · ${p.source}", TeintesAppli.pale, 13.sp)
                    TexteSport(listOfNotNull(p.marque, ModelesProposes.modele(p)).joinToString(" · ").uppercase(), TeintesAppli.texte, 20.sp)
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BoutonSport("Corriger", Modifier.weight(1f)) { p.marque?.let { marque = it; marqueChoisie = true }; modele = ModelesProposes.modele(p).take(40); trouve = null }
                        BoutonSport("C'est lui", Modifier.weight(1f), principal = true) {
                            p.marque?.let { marque = it; marqueChoisie = true }; modele = ModelesProposes.modele(p).take(40); trouve = null
                        }
                    }
                }
            }
        }
        if (pasTrouve) Panneau(col.fillMaxWidth().padding(top = 14.dp)) {
            Column {
                TexteSport("PAS TROUVÉ ?", TeintesAppli.pale, 15.sp)
                TexteCourant("Ce code n'est dans aucune base ouverte. La marque et le modèle se tapent à la main, avec les propositions.", TeintesAppli.texte, 14.sp)
            }
        }
        avis?.let { TexteCourant(it, TeintesAppli.rose, 14.sp, col.padding(top = 10.dp)) }
        Row(col.fillMaxWidth().padding(top = 16.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BoutonSport("▦ Scanner", Modifier.weight(1f), actif = sport != null) {
                portee.launch {
                    pasTrouve = false; trouve = null; avis = null
                    val code = ctx.actions.scanne() ?: return@launch
                    val p = try { sport?.produit(code) } catch (x: CancellationException) { throw x } catch (_: Exception) { avis = "La recherche du code ne répond pas pour l'instant."; return@launch }
                    if (p == null) pasTrouve = true else { trouve = p; produits = produits + p }
                }
            }
            BoutonSport(if (envoi) "…" else "Garder", Modifier.weight(1f), principal = true, actif = !envoi && modele.isNotBlank()) {
                portee.launch {
                    envoi = true
                    val neuf = Materiel(Materiel.nouvelId(materiel.map { it.id }.toSet()), modele.trim(), categorie, System.currentTimeMillis(), null, false,
                        marque.trim().takeIf { it.length >= 2 }, place)
                    // Déjà utilisé : son départ (ce qu'il a fait avant), plus les séances d'Igor à partir d'aujourd'hui (pas de double compte).
                    val m = if (usage) depart.applique(neuf) else neuf
                    avis = moteur.ajoute(m)
                    envoi = false
                    if (avis == null) onFerme()
                }
            }
        }
    }
}

@Composable
private fun Etiquette(t: String, modifier: Modifier) = TexteSport(t.uppercase(), TeintesAppli.pale, 14.sp, modifier.padding(top = 14.dp, bottom = 6.dp))

@Composable
private fun Champ(v: String, modifier: Modifier, onV: (String) -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    BasicTextField(v, onV, modifier.fillMaxWidth().clip(forme).background(TeintesAppli.panneau).border(1.5.dp, if (v.isNotEmpty()) TeintesAppli.orange else TeintesAppli.trait, forme)
        .padding(horizontal = 16.dp, vertical = 13.dp), singleLine = true, cursorBrush = SolidColor(TeintesAppli.orange),
        textStyle = TextStyle(fontFamily = Barlow, fontSize = 18.sp, color = TeintesAppli.texte), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
}

@Composable
private fun Liste(modifier: Modifier, contenu: @Composable () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Column(modifier.padding(top = 6.dp).fillMaxWidth().clip(forme).background(TeintesAppli.panneau).border(1.dp, TeintesAppli.trait, forme)) { contenu() }
}
