package work.igor.explorer.ecrans.panneaux

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.Genres
import work.igor.commun.explorer.PlaceNommee
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.BoutTrajet
import work.igor.commun.explorer.guidage.DepartTrajet
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.fermeBout
import work.igor.explorer.ecrans.etat.monLieu
import work.igor.explorer.ecrans.etat.poseBout
import work.igor.explorer.ecrans.etat.poseBoutIci
import work.igor.explorer.ecrans.etat.poseBoutNomme
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.LienTexte
import work.igor.explorer.ecrans.ui.Mot
import work.igor.explorer.ecrans.ui.NomEtDetail
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Texte
import work.igor.theme.Teintes
import work.igor.theme.verre

/**
 * Choisir un bout du trajet (croquis 180, écran 2) : « Votre position », Maison, Travail, un point de la carte, puis les
 * lieux trouvés par la saisie de l'en-tête (ou, tant que rien n'est écrit, les lieux gardés).
 */
@Composable
fun PanneauBout(etat: ExplorerEtat) {
    val it = etat.itineraires
    val r = etat.recherche
    val bout by it.bout.collectAsState()
    val surCarte by it.boutSurCarte.collectAsState()
    val texte by r.texte.collectAsState()
    val resultats by r.resultats.collectAsState()
    val message by r.message.collectAsState()
    val genre by r.genre.collectAsState()
    val lieuxCat by r.lieuxCategorie.collectAsState()
    val mes by etat.chercher.mesLieux.collectAsState()
    val maisonHA by etat.chercher.maison.collectAsState()
    val position by etat.carte.position.collectAsState()
    val depart by it.depart.collectAsState()
    val ici = position?.point
    val focus = LocalFocusManager.current
    val duDepart = bout == BoutTrajet.DEPART
    if (surCarte) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CarrePicto("map-marker-plus")
            Spacer(Modifier.width(13.dp))
            NomEtDetail(if (duDepart) "Un appui long pose le départ" else "Un appui long pose l'arrivée", "déplacez la carte, puis gardez le doigt sur le point", Modifier.weight(1f))
            LienTexte("Annuler", Couleurs.pale) { etat.fermeBout() }
        }
        return
    }
    fun distance(p: PointGeo) = ici?.let { i -> Formats.distance(Distance.metres(i, p)) }
    fun detail(adresse: String, p: PointGeo) = listOfNotNull(adresse.ifBlank { null }, distance(p)).joinToString(" · ").ifEmpty { null }
    val maison = remember(mes, maisonHA) { etat.monLieu(PlaceNommee.MAISON) }
    val travail = remember(mes) { etat.monLieu(PlaceNommee.TRAVAIL) }

    // On écrit, le clavier ouvert prend la moitié de l'écran : ce qui est trouvé d'abord, seul.
    val ecrit = texte.isNotBlank() && WindowInsets.ime.getBottom(LocalDensity.current) > 0
    if (!ecrit) {
        Section(if (duDepart) "Partir de" else "Aller à", haut = 6.dp, bas = 2.dp)
        // À l'arrivée, « Votre position » n'a de sens que si le trajet part d'ailleurs.
        if (duDepart || (depart != null && ici != null)) LigneBout("crosshairs-gps", if (duDepart) DepartTrajet.VOTRE_POSITION else DepartTrajet.POSITION_FIGEE) { etat.poseBoutIci() }
        if (maison != null) LigneBout("home-outline", "Maison") { etat.poseBoutNomme(PlaceNommee.MAISON) }
        if (travail != null) LigneBout("briefcase", "Travail") { etat.poseBoutNomme(PlaceNommee.TRAVAIL) }
        LigneBout("map-marker-plus", "Choisir sur la carte", if (duDepart) "un appui long pose le départ" else "un appui long pose l'arrivée", derniere = true) {
            focus.clearFocus(); it.boutSurCarte.value = true
        }
    }
    when {
        texte.isNotBlank() -> {
            Section("Trouvés", bas = 2.dp)
            message?.let { m -> Mot(m) }
            if (genre != null) lieuxCat.forEachIndexed { i, l ->
                val g = Genres.de(l)
                LigneBout(g.picto, l.nom.ifBlank { g.nom }, detail(g.nom, l.position), i == lieuxCat.lastIndex) { etat.poseBout(l) }
            } else resultats.forEachIndexed { i, x -> LigneBout("flag-variant", x.nom, detail(x.adresse, x.position), i == resultats.lastIndex) { etat.poseBout(x.position, x.nom) } }
        }
        mes.lieux.isNotEmpty() -> {
            Section("Lieux gardés", bas = 2.dp)
            mes.lieux.forEachIndexed { i, g -> LigneBout("heart-outline", g.nom, detail(g.adresse, g.position), i == mes.lieux.lastIndex) { etat.poseBout(g.position, g.nom) } }
        }
    }
}

/** Le carré en relief d'une icône (croquis 180 : 36 dp, coins de 12). */
@Composable
private fun CarrePicto(picto: String) = Box(Modifier.size(36.dp).verre(12.dp, matiere = Couleurs.matiere), contentAlignment = Alignment.Center) { Picto(picto, Couleurs.texte, 18.dp) }

@Composable
private fun LigneBout(picto: String, nom: String, detail: String? = null, derniere: Boolean = false, onClick: () -> Unit) {
    val filet = Teintes.lisere
    Row(Modifier.fillMaxWidth().heightIn(min = 57.dp).clickable(role = Role.Button, onClick = onClick)
        .drawBehind { if (!derniere) drawLine(filet, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically) {
        CarrePicto(picto)
        Spacer(Modifier.width(13.dp))
        NomEtDetail(nom, detail, Modifier.weight(1f).padding(vertical = 9.dp))
    }
}

/** La phrase d'un départ choisi (croquis 180, écrans 3 et 4) : « i » cerclé, au-dessus des boutons. */
@Composable
internal fun PhraseDepart(t: String) = Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 12.dp)) {
    Box(Modifier.padding(top = 1.dp).size(16.dp).border(1.2.dp, Couleurs.pale, CircleShape), contentAlignment = Alignment.Center) { Picto("information-variant", Couleurs.pale, 11.dp) }
    Spacer(Modifier.width(9.dp))
    Texte(t, Couleurs.pale, 13.5.sp, Modifier.weight(1f), hauteurLigne = 19.sp)
}
