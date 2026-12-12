package work.igor.explorer.ecrans.panneaux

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
internal fun ModesDeTrajet(mode: ModeTrajet, onMode: (ModeTrajet) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MODES_AFFICHES.forEach { m ->
            val choisi = m == mode
            val forme = RoundedCornerShape(14.dp)
            val encre = if (choisi) Couleurs.accentEncre else Couleurs.pale
            Column(Modifier.weight(1f).height(56.dp).clip(forme).background(if (choisi) Couleurs.accent else Couleurs.carte2)
                .border(1.dp, if (choisi) Couleurs.accent else Couleurs.trait, forme)
                .clickable(role = Role.Button) { onMode(m) }.semantics { contentDescription = nomMode(m); selected = choisi },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Picto(pictoMode(m), encre, 19.dp)
                Spacer(Modifier.height(3.dp))
                Texte(nomMode(m), if (choisi) Couleurs.accentEncre else Couleurs.texte, 13.sp, poids = if (choisi) FontWeight.Medium else FontWeight.Normal, lignes = 1)
            }
        }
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
    val forme = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(forme).background(if (choisi) Couleurs.teinte(Couleurs.accent, 0.10f) else Couleurs.carte2)
        .border(if (choisi) 1.5.dp else 1.dp, if (choisi) Couleurs.accent.copy(alpha = 0.75f) else Couleurs.trait, forme)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Texte(ItineraireTransports.horaires(d), Couleurs.texte, 19.sp, Modifier.weight(1f), lignes = 1)
            Texte(ItineraireTransports.duree(d, r), Couleurs.texte, 19.sp, poids = FontWeight.Medium, lignes = 1)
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        Texte("${ItineraireTransports.horaires(d)} · ${ItineraireTransports.duree(d, r)}", Couleurs.texte, 19.sp, Modifier.weight(1f), lignes = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { d.lignes.take(4).forEach { PastilleLigne(ItineraireTransports.pastille(it)) } }
    }
    Texte(ItineraireTransports.resume(d), Couleurs.pale, 13.sp, Modifier.padding(top = 2.dp, bottom = 10.dp), lignes = 2)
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
    val accent = Couleurs.accent
    Column {
        pas.forEachIndexed { k, p ->
            val t = p.troncon
            val rail = t?.couleur?.let(::hex)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                RailFrise(anneau = p.couleur?.let(::hex) ?: if (k == 0) accent else Couleurs.pale, dessous = rail, pointille = t?.pointille == true, premier = k == 0, dernier = t == null)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).padding(bottom = if (t == null) 0.dp else 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Le nom et la pastille prennent la place qui reste ; l'heure est toujours calée à droite.
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Texte(p.titre, Couleurs.texte, 16.sp, poids = FontWeight.Medium, lignes = 2, modifier = Modifier.weight(1f, fill = false))
                            p.pastille?.let { Spacer(Modifier.width(8.dp)); PastilleLigne(it) }
                        }
                        Spacer(Modifier.width(8.dp))
                        Texte(p.heure, Couleurs.texte, 14.sp, lignes = 1)
                    }
                    if (p.detail.isNotBlank()) Texte(p.detail, Couleurs.pale, 13.sp, lignes = 2)
                    if (t != null && t.resume.isNotBlank()) {
                        val ouvert = k in ouverts
                        Row(Modifier.padding(top = 2.dp).clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = t.arrets.isNotEmpty(), role = Role.Button) { ouverts = if (ouvert) ouverts - k else ouverts + k; onDeplie?.invoke(k) }
                            .semantics { contentDescription = t.resume + when { t.arrets.isEmpty() -> ""; ouvert -> ", replier les arrêts"; else -> ", déplier les arrêts" } }
                            .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Texte(t.resume, Couleurs.pale, 13.sp, lignes = 1)
                            if (t.arrets.isNotEmpty()) Picto(if (ouvert) "chevron-up" else "chevron-down", Couleurs.pale, 18.dp)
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
    val fond = Couleurs.carte
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Canvas(Modifier.width(22.dp).fillMaxHeight()) {
            val x = size.width / 2
            drawLine(k, Offset(x, 0f), Offset(x, size.height), 4.dp.toPx())
            drawCircle(fond, 4.dp.toPx(), Offset(x, size.height / 2))
            drawCircle(k, 4.dp.toPx(), Offset(x, size.height / 2), style = Stroke(2.dp.toPx()))
        }
        Spacer(Modifier.width(10.dp))
        Row(Modifier.weight(1f).padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte(a.nom, Couleurs.pale, 13.5.sp, Modifier.weight(1f), lignes = 1)
            if (a.heure.isNotBlank()) Texte(a.heure, Couleurs.sourd, 12.5.sp, lignes = 1)
        }
    }
}

/** Le rail d'un arrêt : son anneau en haut, puis le tronçon jusqu'au suivant (plein dans la couleur de la ligne, ou pointillé à pied). */
@Composable
private fun RailFrise(anneau: Color, dessous: Color?, pointille: Boolean, premier: Boolean, dernier: Boolean) {
    val fond = Couleurs.carte
    val marche = Couleurs.sourd
    Canvas(Modifier.width(22.dp).fillMaxHeight()) {
        val x = size.width / 2
        val y = 10.dp.toPx()
        val r = 6.dp.toPx()
        if (!dernier) {
            if (pointille) drawLine(marche, Offset(x, y + r + 2.dp.toPx()), Offset(x, size.height), 3.dp.toPx(), StrokeCap.Round,
                PathEffect.dashPathEffect(floatArrayOf(1f, 6.dp.toPx())))
            else drawLine(dessous ?: marche, Offset(x, y), Offset(x, size.height), 4.dp.toPx())
        }
        drawCircle(fond, r, Offset(x, y))
        drawCircle(anneau, r, Offset(x, y), style = Stroke(3.dp.toPx()))
        if (premier) drawCircle(anneau, r * 0.45f, Offset(x, y))
    }
}

/**
 * « Démarrer » (croquis 122, écran 3) : pleine, turquoise, « Igor vous dit quand descendre » dessous ; « Toutes les
 * options » à côté ramène à la liste.
 */
@Composable
internal fun PiedDetailTransports(onListe: () -> Unit, onDemarrer: () -> Unit) {
    val forme = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(0.42f).height(58.dp).clip(forme).background(Couleurs.carte2).border(1.dp, Couleurs.trait, forme)
            .clickable(role = Role.Button, onClick = onListe), contentAlignment = Alignment.Center) {
            Texte("Options", Couleurs.texte, 16.sp, poids = FontWeight.Medium)
        }
        Row(Modifier.weight(1f).height(58.dp).clip(forme).background(Couleurs.accent).clickable(role = Role.Button, onClick = onDemarrer)
            .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Picto("navigation-variant", Couleurs.accentEncre, 22.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Texte("Démarrer", Couleurs.accentEncre, 17.sp, poids = FontWeight.Medium, lignes = 1)
                Texte("Igor vous dit quand descendre", Couleurs.accentEncre.copy(alpha = 0.8f), 12.5.sp, lignes = 1)
            }
        }
    }
}
