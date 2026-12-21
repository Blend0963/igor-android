package work.igor.explorer.ecrans.panneaux

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import work.igor.commun.explorer.Carburants
import work.igor.commun.explorer.ClientLeLong
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.GenreLeLong
import work.igor.commun.explorer.LieuLeLong
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Texte
import kotlin.math.roundToInt

/** Le pictogramme d'un genre (pictogrammes déjà dessinés d'Explorer). */
internal fun pictoLeLong(g: GenreLeLong): String = when (g) {
    GenreLeLong.CARBURANT -> "gas-station"
    GenreLeLong.BORNES -> "ev-station"
    GenreLeLong.RESTOS -> "silverware-fork-knife"
    GenreLeLong.CAFES -> "coffee"
    GenreLeLong.TOILETTES -> "toilet"
    else -> "map-marker"
}

/** La ligne de détail d'un lieu : ouverture au passage, autoroute, détour. */
internal fun detailLeLong(l: LieuLeLong): String = listOfNotNull(
    l.passage.ifEmpty { "horaires inconnus" }.replaceFirstChar { it.uppercase() },
    l.aire?.takeIf { it != l.nom } ?: "sur l'autoroute".takeIf { l.autoroute },
    if (l.surLaRoute) "sans détour" else "+${l.detourMin.roundToInt().coerceAtLeast(1)} min",
).joinToString(" · ")

/** Le prix à montrer : celui du carburant choisi, sinon le gazole, sinon le moins cher. */
internal fun prixLeLong(l: LieuLeLong, carburant: String?): Pair<String, Double>? =
    (carburant?.let { c -> l.prix[c]?.let { c to it } } ?: l.prix["gazole"]?.let { "gazole" to it } ?: l.prix.minByOrNull { it.value }?.toPair())

/**
 * Croquis 157, planche A : « Sur le trajet ». Les genres (le dernier gardé), « Ouvert à mon passage », « Sans détour »,
 * le carburant ; la liste par distance à venir ; un lieu touché ouvre sa fiche avec « Ajouter comme étape ».
 */
@Composable
fun PanneauSurLeTrajet(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val s = etat.surLeTrajet
    val genre by s.genre.collectAsState()
    val ouvert by s.ouvertAuPassage.collectAsState()
    val sansDetour by s.sansDetour.collectAsState()
    val carburant by s.carburant.collectAsState()
    val lieux by s.lieux.collectAsState()
    val enCours by s.enCours.collectAsState()
    val note by s.note.collectAsState()
    val choisi by s.choisi.collectAsState()
    LaunchedEffect(Unit) {
        val r = etat.carte.reglages.value
        s.reprends(GenreLeLong.de(r.genreLeLong) ?: GenreLeLong.CARBURANT, r.carburantLeLong)
        ctx.geo?.let { g -> s.cherche = ClientLeLong(g)::cherche }
        s.ouvre()
        while (true) {
            val p = etat.carte.position.value
            s.tic(etat.guidage.trace.value, p?.point, p?.vitesse ?: 0.0)
            delay(2_000)
        }
    }
    LaunchedEffect(genre, carburant) { etat.carte.leLong(genre.cle, carburant) }
    choisi?.let { FicheLeLong(etat, it); return }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TitrePanneau("Sur le trajet")
        Spacer(Modifier.weight(1f))
        Texte("les 150 prochains km", Couleurs.sourd, 13.sp)
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GenreLeLong.PUCES.forEach { g -> Puce(g.libelle, pictoLeLong(g), g == genre, Couleurs.accent) { s.choisisGenre(g) } }
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Case("Ouvert à mon passage", ouvert, s::basculeOuvert)
        Case("Sans détour", sansDetour, s::basculeSansDetour)
        if (genre == GenreLeLong.CARBURANT) {
            val nom = Carburants.TOUS.firstOrNull { it.first == carburant }?.second ?: "Tous carburants"
            Puce("$nom ▾", null, carburant != null, Couleurs.vert) {
                val i = Carburants.TOUS.indexOfFirst { it.first == carburant }
                s.choisisCarburant(if (i + 1 >= Carburants.TOUS.size) null else Carburants.TOUS[i + 1].first)
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    if (lieux.isEmpty()) Texte(if (enCours) "Recherche le long du trajet…" else note.orEmpty(), Couleurs.pale, 15.sp, Modifier.padding(vertical = 14.dp))
    Column { lieux.forEach { l -> LigneLeLong(etat, l, carburant) { s.choisi.value = l } } }
    if (lieux.isNotEmpty()) note?.let { Texte(it, Couleurs.sourd, 12.sp, Modifier.padding(top = 8.dp)) }
}

@Composable
private fun Case(t: String, coche: Boolean, onClick: () -> Unit) =
    Row(Modifier.height(36.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, if (coche) Couleurs.accent else Couleurs.carte2, RoundedCornerShape(10.dp))
        .clickable(role = Role.Checkbox, onClick = onClick).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(if (coche) Couleurs.accent else Color.Transparent).border(1.5.dp, Couleurs.pale, RoundedCornerShape(3.dp)))
        Spacer(Modifier.width(8.dp))
        Texte(t, Couleurs.texte, 14.sp, lignes = 1)
    }

@Composable
private fun LigneLeLong(etat: ExplorerEtat, l: LieuLeLong, carburant: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Texte("${l.km.roundToInt()}", Couleurs.texte, 20.sp, poids = FontWeight.Medium)
            Texte("km", Couleurs.sourd, 11.sp)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Texte(l.nom, Couleurs.texte, 16.sp, lignes = 1)
            Texte(detailLeLong(l), if (l.ouvert == false) Couleurs.ambre else Couleurs.pale, 13.sp, lignes = 2)
        }
        prixLeLong(l, carburant)?.let { (c, p) ->
            Column(horizontalAlignment = Alignment.End) {
                Texte("%.2f €".format(p).replace('.', ','), if (l.ouvert == false) Couleurs.sourd else Couleurs.texte, 16.sp, poids = FontWeight.Medium)
                Texte(c, Couleurs.sourd, 11.sp)
            }
        }
        Spacer(Modifier.width(8.dp))
        BoutonEtape(etat, l, compact = true)
    }
}

@Composable
private fun BoutonEtape(etat: ExplorerEtat, l: LieuLeLong, compact: Boolean) {
    val d by etat.itineraires.destination.collectAsState()
    val plein = (d?.etapes?.size ?: 0) >= 3
    val texte = if (plein) "3 étapes déjà" else "Ajouter comme étape"
    val action = { if (!plein) { etat.itineraires.ajouteEtape(l.position, l.nom); etat.surLeTrajet.choisi.value = null; etat.panneaux.fermeTout() } }
    if (compact) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Couleurs.carte2).clickable(enabled = !plein, role = Role.Button, onClickLabel = texte) { action() },
            contentAlignment = Alignment.Center) { Picto("plus", if (plein) Couleurs.sourd else Couleurs.accent, 22.dp) }
    } else {
        Row(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).background(if (plein) Couleurs.carte2 else Couleurs.accent)
            .clickable(enabled = !plein, role = Role.Button) { action() }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (!plein) { Picto("plus", Couleurs.fond, 22.dp); Spacer(Modifier.width(8.dp)) }
            Texte(texte, if (plein) Couleurs.sourd else Couleurs.fond, 17.sp, poids = FontWeight.Medium)
        }
    }
}

/** La fiche d'un lieu (planche A2) : distance, détour, ouverture à l'heure du passage, prix ; « Ajouter comme étape ». */
@Composable
private fun FicheLeLong(etat: ExplorerEtat, l: LieuLeLong) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Couleurs.teinte(Couleurs.ambre, 0.9f)), contentAlignment = Alignment.Center) {
            Picto(pictoLeLong(l.genre), Couleurs.fond, 26.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Texte(l.nom, Couleurs.texte, 20.sp, poids = FontWeight.Medium, lignes = 2)
            Texte(listOfNotNull("dans ${l.km.roundToInt()} km", l.aire, if (l.surLaRoute) "sans détour" else "détour +${l.detourMin.roundToInt().coerceAtLeast(1)} min").joinToString(" · "), Couleurs.pale, 14.sp)
        }
    }
    Spacer(Modifier.height(12.dp))
    val passage = l.passageMs?.let { " (${Formats.heure(it)})" }.orEmpty()
    Texte(when (l.ouvert) {
        true -> "Ouvert à votre passage$passage" + (l.fermeA?.let { " · ferme à $it" } ?: "")
        false -> (l.ouvreA?.let { "Peut-être fermé à votre passage$passage · ouvre à $it" } ?: "Peut-être fermé à votre passage$passage")
        null -> "Horaires inconnus"
    }, if (l.ouvert == false) Couleurs.ambre else Couleurs.pale, 14.sp)
    if (l.prix.isNotEmpty()) Texte(Carburants.TOUS.mapNotNull { (k, n) -> l.prix[k]?.let { "$n ${"%.2f".format(it).replace('.', ',')} €" } }.joinToString(" · "),
        Couleurs.pale, 14.sp, Modifier.padding(top = 4.dp))
    Spacer(Modifier.height(16.dp))
    BoutonEtape(etat, l, compact = false)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp)).background(Couleurs.carte2).clickable(role = Role.Button) { etat.surLeTrajet.choisi.value = null },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { Texte("Retour à la liste", Couleurs.texte, 16.sp) }
    Spacer(Modifier.height(8.dp))
    Texte("Horaires d'OpenStreetMap, à vérifier" + (if (l.prix.isNotEmpty()) " · prix du jour" else ""), Couleurs.sourd, 12.sp)
}
