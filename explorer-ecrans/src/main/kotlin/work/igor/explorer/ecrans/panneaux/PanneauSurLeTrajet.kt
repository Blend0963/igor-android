package work.igor.explorer.ecrans.panneaux

import androidx.compose.ui.layout.layout
import work.igor.theme.Teintes
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.heightIn
import work.igor.explorer.ecrans.ui.*
import work.igor.theme.verre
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
import work.igor.explorer.ecrans.ui.CibleArrondie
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
    TitrePanneau("Sur le trajet", dessous = 12.dp, surLaLigne = true) { Texte("les 150 prochains km", Couleurs.pale, 13.sp, lignes = 1) }
    // Croquis 172 (« f-ps nw ») : les rangées de puces filent jusqu'au bord de l'écran (la marge droite de la feuille, 16 dp, rendue).
    Row(Modifier.jusquAuBord().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GenreLeLong.PUCES.forEach { g -> PuceEtat(g.libelle, if (g == genre) TonPuce.CHOISIE else TonPuce.NEUTRE, picto = pictoLeLong(g)) { s.choisisGenre(g) } }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.jusquAuBord().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Case("Ouvert à mon passage", ouvert, s::basculeOuvert)
        Case("Sans détour", sansDetour, s::basculeSansDetour)
        if (genre == GenreLeLong.CARBURANT) {
            val nom = Carburants.TOUS.firstOrNull { it.first == carburant }?.second ?: "Tous carburants"
            PuceEtat("$nom ▾", if (carburant != null) TonPuce.CHOISIE else TonPuce.NEUTRE) {
                val i = Carburants.TOUS.indexOfFirst { it.first == carburant }
                s.choisisCarburant(if (i + 1 >= Carburants.TOUS.size) null else Carburants.TOUS[i + 1].first)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    if (lieux.isEmpty()) Texte(if (enCours) "Recherche le long du trajet…" else note.orEmpty(), Couleurs.pale, 15.sp, Modifier.padding(vertical = 14.dp))
    Column { lieux.forEachIndexed { i, l -> LigneLeLong(etat, l, carburant, premiere = i == 0) { s.choisi.value = l } } }
    if (lieux.isNotEmpty()) note?.let { Texte(it, Couleurs.sourd, 11.sp, Modifier.padding(top = 10.dp), hauteurLigne = 15.sp) }
}

/** Une case à cocher en puce (« f-p » et « f-cc ») : 30 dp, neutre ; cochée, elle s'éclaire comme une puce choisie. */
@Composable
private fun Case(t: String, coche: Boolean, onClick: () -> Unit) {
    val forme = RoundedCornerShape(50)
    val encre = if (coche) Color(0xFF141516) else Couleurs.pale
    Row(Modifier.height(30.dp).clip(forme).then(if (coche) Modifier.background(Couleurs.texte) else Modifier.border(1.dp, Teintes.lisere, forme))
        .clickable(role = Role.Checkbox, onClick = onClick).semantics { stateDescription = if (coche) "coché" else "non coché" }.padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val case = RoundedCornerShape(4.dp)
        Box(Modifier.size(14.dp).clip(case).then(if (coche) Modifier.background(encre) else Modifier.border(1.5.dp, Couleurs.sourd, case)), contentAlignment = Alignment.Center) {
            if (coche) Picto("check", Couleurs.texte, 11.dp)
        }
        Spacer(Modifier.width(6.dp))
        Texte(t, encre, 12.5.sp, poids = FontWeight.Medium, lignes = 1)
    }
}

/** Une ligne (« f-st ») : les kilomètres en Rubik fin, le nom et le détail, le prix, puis « + » (ajouter comme étape). */
@Composable
private fun LigneLeLong(etat: ExplorerEtat, l: LieuLeLong, carburant: String?, premiere: Boolean, onClick: () -> Unit) {
    if (!premiere) Box(Modifier.fillMaxWidth().height(1.dp).background(Teintes.lisere))
    // 64 dp, filet compris (« box-sizing:border-box »).
    // La ligne est une cible arrondie qui ne rogne rien : le relief du bouton « + » déborde d'elle.
    CibleArrondie(RoundedCornerShape(12.dp), Modifier.fillMaxWidth(), onClick = onClick) {
    Row(Modifier.fillMaxWidth().heightIn(min = if (premiere) 64.dp else 63.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        // Croquis 175 (« f-st ») : les chiffres dans leur ligne (23 et 19 dp), l'unité 4 dp dessous.
        Column(Modifier.width(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Chiffres("${l.km.roundToInt()}", Couleurs.texte, 23.sp, Modifier.ligneDe(23.dp), poids = FontWeight.Light)
            Texte("km", Couleurs.sourd, 10.5.sp, Modifier.padding(top = 4.dp), lignes = 1, hauteurLigne = 13.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Texte(l.nom, Couleurs.texte, 15.5.sp, poids = FontWeight.Medium, lignes = 1, hauteurLigne = 19.375.sp)
            Texte(detailLeLong(l), if (l.ouvert == false) Couleurs.ambre else Couleurs.pale, 12.5.sp, lignes = 2, hauteurLigne = 16.25.sp)
        }
        prixLeLong(l, carburant)?.let { (c, p) ->
            Column(Modifier.padding(start = 12.dp), horizontalAlignment = Alignment.End) {
                Chiffres("%.2f €".format(p).replace('.', ','), if (l.ouvert == false) Couleurs.pale else Couleurs.texte, 16.sp, Modifier.ligneDe(19.dp))
                Texte(c, Couleurs.sourd, 10.5.sp, Modifier.padding(top = 4.dp), lignes = 1, hauteurLigne = 13.sp)
            }
        }
        Spacer(Modifier.width(7.dp))
        BoutonEtape(etat, l, compact = true)
    }
    }
}

@Composable
private fun BoutonEtape(etat: ExplorerEtat, l: LieuLeLong, compact: Boolean) {
    val d by etat.itineraires.destination.collectAsState()
    val plein = (d?.etapes?.size ?: 0) >= 3
    val texte = if (plein) "3 étapes déjà" else "Ajouter comme étape"
    val action = { if (!plein) { etat.itineraires.ajouteEtape(l.position, l.nom); etat.surLeTrajet.choisi.value = null; etat.panneaux.fermeTout() } }
    if (compact) {
        // « f-pl2 » : un rond de 38 dp, dans une cible de 48 dp.
        // Le relief du rond n'est pas rogné par sa cible (CibleArrondie), et le rond s'aligne sur le bord droit de la
        // ligne : la cible, plus large de 5 dp de chaque côté, déborde à droite sans prendre de place.
        CibleArrondie(work.igor.explorer.ecrans.ui.Rond, Modifier.layout { m, c ->
            val p = m.measure(c)
            layout(p.width - 5.dp.roundToPx(), p.height) { p.place(0, 0) }
        }.size(48.dp), actif = !plein, dit = texte, contentAlignment = Alignment.Center, onClick = { action() }) {
            Box(Modifier.size(38.dp).verre(19.dp, matiere = Couleurs.matiere), contentAlignment = Alignment.Center) {
                Picto("plus", if (plein) Couleurs.sourd else Couleurs.texte, 19.dp)
            }
        }
    } else if (plein) Bouton(texte, Modifier.fillMaxWidth().alpha(0.5f)) {}
    else Bouton(texte, Modifier.fillMaxWidth(), picto = "plus", plein = true) { action() }
}

/** La fiche d'un lieu (planche A2) : distance, détour, ouverture à l'heure du passage, prix ; « Ajouter comme étape ». */
@Composable
private fun FicheLeLong(etat: ExplorerEtat, l: LieuLeLong) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(50.dp).tuile(rayon = 16.dp), contentAlignment = Alignment.Center) { Picto(pictoLeLong(l.genre), Couleurs.texte, 24.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Texte(l.nom, Couleurs.texte, 23.sp, lignes = 2, hauteurLigne = 26.sp)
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
    Bouton("Retour à la liste", Modifier.fillMaxWidth()) { etat.surLeTrajet.choisi.value = null }
    Spacer(Modifier.height(8.dp))
    Texte("Horaires d'OpenStreetMap, à vérifier" + (if (l.prix.isNotEmpty()) " · prix du jour" else ""), Couleurs.sourd, 11.sp)
}

/** Déborde de 16 dp à droite, par-dessus la marge de la feuille : une rangée qui défile jusqu'au bord de l'écran. */
private fun Modifier.jusquAuBord(): Modifier = layout { m, c ->
    val plus = 16.dp.roundToPx()
    val p = m.measure(c.copy(maxWidth = if (c.hasBoundedWidth) c.maxWidth + plus else c.maxWidth))
    val l = (p.width - plus).coerceIn(c.minWidth, c.maxWidth)
    layout(l, p.height) { p.place(0, 0) }
}
