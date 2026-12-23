package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.ArretTrajet
import work.igor.commun.explorer.DetailTransports
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.guidage.ItineraireTransports
import work.igor.commun.explorer.guidage.Maillon
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.commun.explorer.guidage.PasFrise
import work.igor.explorer.ecrans.etat.ChoixVu
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.hex

/*
 * Les itinéraires en transports (croquis 122) : le choix du mode (écrans 1 et 2), la liste des options (écran 2), le
 * détail d'une option et la frise du trajet (écrans 3 et 4). Les textes viennent de commun (ItineraireTransports).
 */

/** Les modes, dans l'ordre du croquis 122. */
internal val MODES_AFFICHES = listOf(ModeTrajet.VOITURE, ModeTrajet.TRANSPORTS, ModeTrajet.A_PIED, ModeTrajet.VELO)

internal fun nomMode(m: ModeTrajet): String = when (m) { ModeTrajet.VELO -> "Vélo"; else -> m.nom }

internal fun pictoMode(m: ModeTrajet): String = when (m) { ModeTrajet.TRANSPORTS -> "subway-variant"; else -> m.picto }

/** « Y aller en transports », « Y aller à pied »… */
internal fun yAller(m: ModeTrajet): String = when (m) {
    ModeTrajet.VOITURE -> "Y aller en voiture"
    ModeTrajet.TRANSPORTS -> "Y aller en transports"
    ModeTrajet.A_PIED -> "Y aller à pied"
    ModeTrajet.VELO -> "Y aller à vélo"
}

/** Comment y aller : quatre tuiles, le mode choisi plein (croquis 122, écrans 1 et 2). */
@Composable
internal fun ModesDeTrajet(mode: ModeTrajet, hauteur: androidx.compose.ui.unit.Dp = 58.dp, onMode: (ModeTrajet) -> Unit) {
    // Croquis 172 (« e-modes ») : quatre tuiles de verre ; celle du mode retenu s'éclaire.
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MODES_AFFICHES.forEach { m -> work.igor.explorer.ecrans.ui.Tuile(nomMode(m), pictoMode(m), Modifier.weight(1f), choisie = m == mode, hauteur = hauteur) { onMode(m) } }
    }
}

/** La chaîne d'une option : « 🚶4 › 7 › 🚶3 › E › A › 🚶6 ». */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChaineTransports(d: DetailTransports) {
    val m = ItineraireTransports.maillons(d)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        m.forEachIndexed { i, x ->
            if (i > 0) Texte("›", Couleurs.sourd, 14.sp, Modifier.padding(horizontal = 1.dp))
            when (x) {
                is Maillon.Marche -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Picto("walk", Couleurs.pale, 16.dp)
                    Texte("${x.minutes}", Couleurs.pale, 12.sp)
                }
                is Maillon.Ligne -> PastilleLigne(x.pastille)
            }
        }
    }
}

/** Une option dans la liste (croquis 122, écran 2) : les heures, la durée, la chaîne, la marche et les correspondances. */
@Composable
internal fun CarteOptionTransports(r: Itineraire, d: DetailTransports, choisi: Boolean, onClick: () -> Unit) {
    // Croquis 172 : la même carte de verre que les itinéraires en voiture (« e-rt ») ; les heures en Rubik.
    Column(Modifier.fillMaxWidth().tuile(choisi, 20.dp)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Heures(d, 19.sp, Modifier.weight(1f))
            Mesure(ItineraireTransports.duree(d, r), 24.sp)
        }
        Spacer(Modifier.height(8.dp))
        ChaineTransports(d)
        Spacer(Modifier.height(6.dp))
        Texte(ItineraireTransports.resume(d), Couleurs.pale, 13.sp, lignes = 2)
    }
}

/** La liste des options en transports. */
@Composable
internal fun ListeTransports(choix: List<ChoixVu>, choisi: Int, onDetail: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choix.forEachIndexed { i, c ->
            val d = c.option.route.transports
            if (d != null) CarteOptionTransports(c.option.route, d, i == choisi) { onDetail(i) }
        }
    }
    Texte("Les heures sont celles des horaires prévus (HERE).", Couleurs.sourd, 12.sp, Modifier.padding(top = 10.dp))
}

/** L'en-tête du détail (croquis 122, écran 3) : « 14:02 → 14:44 · 42 min », les pastilles des lignes, le résumé. */
@Composable
internal fun EnTeteDetailTransports(r: Itineraire, d: DetailTransports) {
    // Croquis 172, « e-tete tc » : les deux heures en grand Rubik léger, la durée et le résumé dessous, les lignes à droite.
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Heures(d, 25.sp)
            // Croquis 175 : le prochain départ (« métro 7 à 14:06 », le dernier mot du résumé) a sa ligne, sans « · » en bout de la première.
            val resume = ItineraireTransports.resume(d)
            val coupe = resume.lastIndexOf(" · ")
            Texte("${ItineraireTransports.duree(d, r)} · ${if (coupe > 0) resume.substring(0, coupe) else resume}", Couleurs.pale, 13.sp, Modifier.padding(top = 3.dp), lignes = 2, hauteurLigne = 17.55.sp)
            if (coupe > 0) Texte(resume.substring(coupe + 3), Couleurs.pale, 13.sp, lignes = 1, hauteurLigne = 17.55.sp)
        }
        Row(Modifier.padding(start = 8.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) { d.lignes.take(4).forEach { PastilleLigne(ItineraireTransports.pastille(it)) } }
    }
    Spacer(Modifier.height(12.dp))
}

/** « 14:02 → 14:44 » : les deux heures en Rubik léger, la flèche au trait entre les deux. */
@Composable
internal fun Heures(d: DetailTransports, taille: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier) {
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = ItineraireTransports.horaires(d) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chiffres(d.dep, Couleurs.texte, taille, poids = FontWeight.Light)
        Picto("arrow-right", Couleurs.pale, 17.dp)
        Chiffres(d.arr, Couleurs.texte, taille, poids = FontWeight.Light)
    }
}

/**
 * La frise du trajet (croquis 122, écran 4) : chaque arrêt avec son heure, la pastille de la ligne, la direction et le
 * quai, les arrêts traversés à déplier (« 5 arrêts · 11 min »), les correspondances à pied et leurs minutes. Le rail
 * à gauche : la couleur de la ligne, la marche en pointillé.
 */
@Composable
internal fun FriseTransports(pas: List<PasFrise>, deplies: Set<Int> = emptySet(), onDeplie: ((Int) -> Unit)? = null) {
    // Ce que l'utilisateur a déplié reste déplié quand l'étape en cours change en route (elle s'y ajoute).
    var ouverts by remember { mutableStateOf(deplies) }
    LaunchedEffect(deplies) { ouverts = ouverts + deplies }
    // Le départ : le bleu de la position sur la carte.
    val accent = Color(0xFF2FB6EA)
    Column {
        pas.forEachIndexed { k, p ->
            val t = p.troncon
            val rail = t?.couleur?.let(::hex)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                RailFrise(anneau = p.couleur?.let(::hex) ?: if (k == 0) accent else Couleurs.pale, dessous = rail, pointille = t?.pointille == true, premier = k == 0, dernier = t == null)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).padding(bottom = if (t == null) 0.dp else 11.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Le nom et la pastille prennent la place qui reste ; l'heure est toujours calée à droite.
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.Top) {
                            Texte(p.titre, Couleurs.texte, 15.5.sp, poids = FontWeight.Medium, lignes = 2, modifier = Modifier.weight(1f, fill = false), hauteurLigne = 20.15.sp)
                            p.pastille?.let { Spacer(Modifier.width(6.dp)); PastilleLigne(it) }
                        }
                        Spacer(Modifier.width(12.dp))
                        // L'heure reste à la hauteur du nom (sa ligne de 20,15 dp), même quand une pastille grandit la rangée.
                        Box(Modifier.align(Alignment.Top).height(20.15.dp), contentAlignment = Alignment.Center) { Chiffres(p.heure, Couleurs.pale, 13.5.sp) }
                    }
                    if (p.detail.isNotBlank()) Texte(p.detail, Couleurs.pale, 12.5.sp, lignes = 2, hauteurLigne = 16.875.sp)
                    if (t != null && t.resume.isNotBlank()) {
                        val ouvert = k in ouverts
                        Row(Modifier.padding(top = 1.dp).deborde(4.dp).clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = t.arrets.isNotEmpty(), role = Role.Button) { ouverts = if (ouvert) ouverts - k else ouverts + k; onDeplie?.invoke(k) }
                            .semantics { contentDescription = t.resume + when { t.arrets.isEmpty() -> ""; ouvert -> ", replier les arrêts"; else -> ", déplier les arrêts" } }
                            .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Texte(t.resume, Couleurs.texte, 12.5.sp, lignes = 1, hauteurLigne = 16.875.sp)
                            if (t.arrets.isNotEmpty()) Picto(if (ouvert) "chevron-up" else "chevron-down", Couleurs.texte, 14.dp, Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }
            if (t != null && k in ouverts) t.arrets.forEach { a -> ArretFrise(a, rail ?: Couleurs.pale) }
        }
    }
}

/** Un arrêt traversé, déplié : un petit rond sur le rail, son nom et son heure. */
@Composable
private fun ArretFrise(a: ArretTrajet, k: Color) {
    val fond = work.igor.theme.Teintes.jeton
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Canvas(Modifier.width(16.dp).fillMaxHeight()) {
            val x = 7.dp.toPx()
            drawLine(k, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
            drawCircle(fond, 3.5.dp.toPx(), Offset(x, size.height / 2))
            drawCircle(k, 3.5.dp.toPx(), Offset(x, size.height / 2), style = Stroke(2.dp.toPx()))
        }
        Spacer(Modifier.width(12.dp))
        Row(Modifier.weight(1f).padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte(a.nom, Couleurs.pale, 13.sp, Modifier.weight(1f), lignes = 1)
            if (a.heure.isNotBlank()) Chiffres(a.heure, Couleurs.sourd, 12.5.sp)
        }
    }
}

/**
 * Le rail d'un arrêt (croquis 172, « e-et ») : son anneau de 14 dp en haut, puis le tronçon jusqu'au suivant, un trait
 * de 3 dp : plein dans la couleur de la ligne, ou en pointillés à pied.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
private fun RailFrise(anneau: Color, dessous: Color?, pointille: Boolean, premier: Boolean, dernier: Boolean) {
    val fond = work.igor.theme.Teintes.jeton
    val marche = Couleurs.sourd
    Canvas(Modifier.width(16.dp).fillMaxHeight()) {
        val x = 7.dp.toPx()
        val y = 10.dp.toPx()
        if (!dernier) {
            if (pointille) drawLine(marche, Offset(x, y + 7.dp.toPx()), Offset(x, size.height + 4.dp.toPx()), 3.dp.toPx(), StrokeCap.Butt,
                PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
            else drawLine(dessous ?: marche, Offset(x, y), Offset(x, size.height + 4.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
        }
        drawCircle(fond, 7.dp.toPx(), Offset(x, y))
        drawCircle(anneau, 5.5.dp.toPx(), Offset(x, y), style = Stroke(3.dp.toPx()))
    }
}

/**
 * « Démarrer » (croquis 172) : LE bouton plein, en ambre, « Igor vous dit quand descendre » dessous ; « Options » à
 * côté ramène à la liste.
 */
@Composable
internal fun PiedDetailTransports(onListe: () -> Unit, onDemarrer: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Croquis 175 : « Options » garde ses 54 dp, calé en haut à côté de « Démarrer » (60 dp).
        Bouton("Options", hauteur = 54.dp, rayon = 27.dp, onClick = onListe)
        Bouton("Démarrer", Modifier.weight(1f), "directions", plein = true, detail = "Igor vous dit quand descendre", hauteur = 60.dp, rayon = 20.dp, onClick = onDemarrer)
    }
}
