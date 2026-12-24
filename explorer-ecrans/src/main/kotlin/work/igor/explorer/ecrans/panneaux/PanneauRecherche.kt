package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Categorie
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.ModeSport
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.Genres
import work.igor.commun.explorer.Horaires
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.ModeDeplacement
import work.igor.commun.explorer.PlaceNommee
import work.igor.commun.explorer.PointGeo
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.MoteurChercher
import work.igor.explorer.ecrans.etat.basculeFavoris
import work.igor.explorer.ecrans.etat.chercheMaintenant
import work.igor.explorer.ecrans.etat.deplieRecherche
import work.igor.explorer.ecrans.etat.choisisMode
import work.igor.explorer.ecrans.etat.choisisResultat
import work.igor.explorer.ecrans.etat.demandeAIgor
import work.igor.explorer.ecrans.etat.ecrit
import work.igor.explorer.ecrans.etat.ouvreCategorie
import work.igor.explorer.ecrans.etat.ouvreFiche
import work.igor.explorer.ecrans.etat.annuleMonLieu
import work.igor.explorer.ecrans.etat.appuiLongMonLieu
import work.igor.explorer.ecrans.etat.changeMonLieu
import work.igor.explorer.ecrans.etat.choisisLieu
import work.igor.explorer.ecrans.etat.inviteMonLieu
import work.igor.explorer.ecrans.etat.monLieu
import work.igor.explorer.ecrans.etat.nomMonLieu
import work.igor.explorer.ecrans.etat.retireMonLieu
import work.igor.explorer.ecrans.etat.peutRetirerMonLieu
import work.igor.explorer.ecrans.etat.toucheMonLieu
import work.igor.explorer.ecrans.ui.LienTexte
import work.igor.explorer.ecrans.ui.Barlow
import work.igor.explorer.ecrans.ui.Bloc
import work.igor.explorer.ecrans.ui.CaseMesLieux
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.HeureChercher
import work.igor.explorer.ecrans.ui.LigneLieu
import work.igor.explorer.ecrans.ui.Mot
import work.igor.explorer.ecrans.ui.OeilTrait
import work.igor.explorer.ecrans.ui.PuceEtat
import work.igor.explorer.ecrans.ui.TonPuce
import work.igor.theme.Teintes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.PuceChercher
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.TuileTeintee
import work.igor.explorer.ecrans.ui.hex
import java.time.LocalDateTime

/**
 * La recherche (croquis 59, image 4) : la saisie (en direct après 600 ms dès 3 caractères), l'œil pour la poser à
 * Igor, les modes ; Mes lieux, Autour de vous (douze tuiles teintées par famille), puis les résultats, l'historique.
 */
@Composable
fun PanneauRecherche(etat: ExplorerEtat, ctx: ContexteExplorer, maintenant: LocalDateTime = HeureChercher.current ?: LocalDateTime.now()) {
    val r = etat.recherche
    val texte by r.texte.collectAsState()
    val mode by r.mode.collectAsState()
    val resultats by r.resultats.collectAsState()
    val message by r.message.collectAsState()
    val categorie by r.categorie.collectAsState()
    val genre by r.genre.collectAsState()
    val lieuxCat by r.lieuxCategorie.collectAsState()
    val origine by r.origine.collectAsState()
    val historique by r.historique.collectAsState()
    val favoris by r.favorisOuverts.collectAsState()
    val mes by etat.chercher.mesLieux.collectAsState()
    val position by etat.carte.position.collectAsState()
    val ici = position?.point

    val repliee by r.repliee.collectAsState()
    ChampRecherche(texte, onTexte = etat::ecrit, onChercher = etat::chercheMaintenant, onIgor = { etat.demandeAIgor(texte) })
    // Repliée sur ses résultats (Entrée sur un genre de lieu, 22 décembre) : la saisie et la liste seulement, la carte
    // montre les épingles au-dessus ; « Déplier » rend toute la recherche.
    val g0 = genre
    if (repliee && g0 != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Section("Résultats · ${g0.nom}", Modifier.weight(1f))
            Box(Modifier.padding(top = 7.dp)) { LienTexte("Déplier", Couleurs.pale) { etat.deplieRecherche() } }
        }
        message?.let { Mot(it) }
        if (lieuxCat.isNotEmpty()) ListeLieux(lieuxCat, origine ?: ici, maintenant) { etat.choisisLieu(it) }
        return
    }
    Spacer(Modifier.height(12.dp))
    // Le mode retenu est une puce pleine (croquis 172).
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (m in ModeDeplacement.entries) PuceEtat(m.nom, if (m == mode) TonPuce.CHOISIE else TonPuce.NEUTRE, Modifier.semantics { selected = m == mode }, m.picto, onClick = { etat.choisisMode(m) })
    }
    SectionMesLieux(etat, ici, mode)
    Section("Autour de vous")
    val modeCarte by etat.carte.mode.collectAsState()
    GrilleCategories(categorie, modeCarte) { etat.ouvreCategorie(it) }

    val g = genre
    when {
        favoris -> {
            Section("Favoris")
            if (mes.lieux.isEmpty()) Mot("Aucun lieu gardé : ouvrez un lieu, puis « Garder ».")
            else Bloc { mes.lieux.forEachIndexed { i, g ->
                LigneLieu(g.nom, g.adresse.ifBlank { null }, ici?.let { Formats.distance(Distance.metres(it, g.position)) }, "heart", Couleurs.pale,
                    derniere = i == mes.lieux.lastIndex) { etat.choisisLieu(MoteurChercher.lieuDe(g)) }
            } }
        }
        g != null -> {
            // Les lieux de la zone regardée : les distances depuis le centre de l'écran, ou depuis vous si vous y êtes.
            Section("Résultats · ${g.nom}")
            message?.let { Mot(it) }
            if (lieuxCat.isNotEmpty()) ListeLieux(lieuxCat, origine ?: ici, maintenant) { etat.choisisLieu(it) }
        }
        texte.isNotBlank() -> {
            Section("Résultats")
            message?.let { Mot(it) }
            if (resultats.isNotEmpty()) Bloc { resultats.forEachIndexed { i, x ->
                LigneLieu(x.nom, x.adresse.ifBlank { null }, ici?.let { Formats.distance(Distance.metres(it, x.position)) }, "map-marker-outline", Couleurs.pale,
                    derniere = i == resultats.lastIndex) { etat.choisisResultat(x) }
            } }
        }
        historique.isNotEmpty() -> {
            Section("Récemment")
            Bloc { historique.forEachIndexed { i, x ->
                LigneLieu(x.nom, x.adresse.ifBlank { null }, ici?.let { Formats.distance(Distance.metres(it, x.position)) }, "history", Couleurs.pale,
                    derniere = i == historique.lastIndex) { etat.choisisResultat(x) }
            } }
        }
    }
}

/** La saisie : la loupe, le texte, l'effacement, l'œil (« Demander à Igor »). */
@Composable
fun ChampRecherche(texte: String, onTexte: (String) -> Unit, onChercher: () -> Unit, onIgor: () -> Unit) {
    // Croquis 175, « e-champ » : une pilule sombre de 52 dp, son filet (la même qu'au croquis 172), le curseur rouge, l'œil au trait.
    val forme = RoundedCornerShape(26.dp)
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(forme).background(Color.Black.copy(alpha = 0.28f)).border(1.dp, Teintes.lisere, forme).padding(start = 16.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Picto("magnify", Couleurs.pale, 20.dp)
        Spacer(Modifier.width(11.dp))
        Box(Modifier.weight(1f)) {
            if (texte.isEmpty()) Texte("Adresse, ville, lieu… ou une question", Couleurs.sourd, 17.sp, lignes = 1)
            BasicTextField(
                texte, onTexte, Modifier.fillMaxWidth().semantics { contentDescription = "Où allez-vous ?" }, singleLine = true,
                textStyle = TextStyle(fontFamily = Barlow, color = Couleurs.texte, fontSize = 17.sp), cursorBrush = SolidColor(Couleurs.rouge),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onChercher() }),
            )
        }
        if (texte.isNotEmpty()) Box(Modifier.size(40.dp, 48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { onTexte("") }
            .semantics { contentDescription = "Effacer" }, contentAlignment = Alignment.Center) { Picto("close", Couleurs.pale, 18.dp) }
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onIgor)
            .semantics { contentDescription = "Demander à Igor" }, contentAlignment = Alignment.Center) { OeilTrait(36.dp, pupille = 12.dp) }
    }
}

/**
 * Maison, Travail, Favoris (croquis 59, image 4). Une case Maison ou Travail non définie, touchée, met la recherche en
 * attente de ce lieu (l'invite le dit) ; définie, elle ouvre sa fiche, et appuyée longtemps propose « Changer » ou « Retirer ».
 */
@Composable
fun SectionMesLieux(etat: ExplorerEtat, ici: PointGeo?, mode: ModeDeplacement) {
    val mes by etat.chercher.mesLieux.collectAsState()
    val maisonHA by etat.chercher.maison.collectAsState()
    val favoris by etat.recherche.favorisOuverts.collectAsState()
    val aDefinir by etat.recherche.aDefinir.collectAsState()
    // Relus à chaque changement des lieux gardés et de la maison de Home Assistant.
    val maison = remember(mes, maisonHA) { etat.monLieu(PlaceNommee.MAISON) }
    val travail = remember(mes) { etat.monLieu(PlaceNommee.TRAVAIL) }
    fun temps(l: Lieu?) = when {
        l == null -> "à définir"
        ici == null -> "—"
        Distance.metres(ici, l.position) < 80 -> "vous y êtes"
        else -> Distance.temps(Distance.metres(ici, l.position), mode)
    }
    Section("Mes lieux")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CaseMesLieux("Maison", temps(maison), "home", Modifier.weight(1f), actif = aDefinir == PlaceNommee.MAISON,
            onLongClick = { etat.appuiLongMonLieu(PlaceNommee.MAISON) }) { etat.toucheMonLieu(PlaceNommee.MAISON) }
        CaseMesLieux("Travail", temps(travail), "briefcase", Modifier.weight(1f), actif = aDefinir == PlaceNommee.TRAVAIL,
            onLongClick = { etat.appuiLongMonLieu(PlaceNommee.TRAVAIL) }) { etat.toucheMonLieu(PlaceNommee.TRAVAIL) }
        CaseMesLieux("Favoris", mes.lieux.size.toString(), "heart-outline", Modifier.weight(1f), actif = favoris) { etat.basculeFavoris() }
    }
    SuiteMesLieux(etat)
}

/** Ce qui suit les cases : le lieu attendu (« Votre travail : cherchez une adresse… »), « Changer » et « Retirer ». */
@Composable
internal fun SuiteMesLieux(etat: ExplorerEtat) {
    val mes by etat.chercher.mesLieux.collectAsState()
    val aDefinir by etat.recherche.aDefinir.collectAsState()
    val menu by etat.recherche.menuMonLieu.collectAsState()
    aDefinir?.let { p ->
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Picto(if (p == PlaceNommee.MAISON) "home" else "briefcase", Couleurs.texte, 16.dp)
            Spacer(Modifier.width(8.dp))
            Texte(inviteMonLieu(p), Couleurs.texte, 13.5.sp, Modifier.weight(1f), lignes = 2)
            LienTexte("Annuler", Couleurs.pale) { etat.annuleMonLieu() }
        }
    }
    menu?.let { p ->
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte(nomMonLieu(p), Couleurs.sourd, 13.sp)
            LienTexte("Changer") { etat.changeMonLieu(p) }
            // « Retirer » seulement pour une place gardée (la maison de Home Assistant ne se retire pas d'ici).
            if (remember(mes, p) { etat.peutRetirerMonLieu(p) }) LienTexte("Retirer", Couleurs.rougeMot) { etat.retireMonLieu(p) }
            LienTexte("Annuler", Couleurs.pale) { etat.annuleMonLieu() }
        }
    }
}

/** Les tuiles, quatre par rang : onze en Ville, douze en Sport (Randos). */
@Composable
fun GrilleCategories(choisie: Categorie?, mode: ModeCarte, onClick: (Categorie) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ModeSport.categoriesOffertes(mode).chunked(4).forEach { rang ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rang.forEach { c -> TuileTeintee(c.nom, c.picto, hex(c.couleur), Modifier.weight(1f), choisie = c == choisie) { onClick(c) } }
                // Le rang incomplet garde la largeur des autres tuiles.
                repeat(4 - rang.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Des lieux avec, si on les connaît, leurs horaires (ouvert en vert, fermé en sourd) et leur distance. */
@Composable
fun ListeLieux(lieux: List<Lieu>, ici: PointGeo?, maintenant: LocalDateTime, onClick: (Lieu) -> Unit) {
    Bloc {
        lieux.forEachIndexed { i, l ->
            val g = Genres.de(l)
            val o = Horaires.maintenant(l.infos["opening_hours"], maintenant)
            val k = if (o == null) Couleurs.pale else if (o.ouvert) Couleurs.vert else Couleurs.sourd
            val dist = ici?.let { Distance.metres(it, l.position) } ?: l.distanceM?.toDouble()
            LigneLieu(l.nom.ifBlank { g.nom }, o?.texte?.lowercase() ?: g.nom, dist?.let(Formats::distance), g.picto,
                if (o?.ouvert == false) Couleurs.sourd else Couleurs.pale, k, derniere = i == lieux.lastIndex) { onClick(l) }
        }
    }
}
