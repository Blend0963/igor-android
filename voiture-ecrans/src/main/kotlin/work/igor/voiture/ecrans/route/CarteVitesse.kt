package work.igor.voiture.ecrans.route

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import work.igor.voiture.ecrans.relief
import work.igor.theme.Matiere
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.voiture.EtatLiaison
import work.igor.voiture.EtatVoiture
import work.igor.voiture.conduite.Conseil
import work.igor.voiture.conduite.ConsoInstant
import work.igor.voiture.conduite.Consommation
import work.igor.voiture.conduite.Engage
import work.igor.voiture.conduite.Sens
import work.igor.voiture.conduite.UniteConso
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.RAYON_CARTE
import work.igor.voiture.ecrans.styleChiffre
import work.igor.theme.Lettres
import work.igor.theme.verre
import work.igor.voiture.ecrans.Bouton
import work.igor.voiture.ecrans.Carte
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Fluidite
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Pids
import work.igor.voiture.ecrans.Regles
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.Textes
import work.igor.voiture.ecrans.suit

/*
 * La carte de la vitesse de l'écran Route (croquis 68) : la limite, la vitesse (rouge au-dessus de la limite), le
 * rapport engagé dans sa case, la barre du régime, puis la consommation (L/100, L/h à l'arrêt) et sa moyenne du
 * trajet, et à droite le conseil de passage en toutes lettres (sinon le régime en chiffres). L'eau et la batterie ont
 * quitté cette carte : elles vont dans le bandeau ([CarteVitesseRegles.motBandeau]) et restent dans la Télémétrie.
 */

/** Ce que la carte montre ; [CarteVitesseRegles.vue] le fait à partir de l'état de la voiture. */
data class VitesseVue(
    val liaison: EtatLiaison,
    val vitesseKmh: Double?,
    /** La limite de la route (trame du guidage), ou null : pas de panneau. */
    val limite: Int?,
    val regime: Double?,
    val rapport: Engage,
    val conseil: Conseil?,
    val conso: ConsoInstant?,
    /** La moyenne du trajet en L/100. */
    val moyenne: Double?,
    /** Liaison coupée : ce que dit l'adaptateur. */
    val message: String? = null,
)

object CarteVitesseRegles {
    /** La vue de la carte : les mesures seulement en lecture (comme ailleurs), le reste calculé par la conduite. */
    fun vue(e: EtatVoiture, limite: Int?, rapport: Engage, conseil: Conseil?, conso: ConsoInstant?, moyenne: Double?): VitesseVue {
        val lecture = Regles.enLecture(e)
        return VitesseVue(
            e.liaison, Regles.valeur(e, Pids.VITESSE), limite, Regles.valeur(e, Pids.REGIME),
            if (lecture) rapport else Engage.Inconnu, conseil.takeIf { lecture }, conso.takeIf { lecture }, moyenne, e.message,
        )
    }

    /** Au-dessus de la limite : la vitesse en rouge. */
    fun depasse(v: VitesseVue): Boolean = v.vitesseKmh != null && v.limite != null && v.vitesseKmh.toInt() > v.limite

    /**
     * La taille du chiffre de la vitesse (croquis 172, planche C) : 58 jusqu'à 99 km/h, 52 à côté du panneau de la
     * limite ; au-delà (trois chiffres) 46, et 38 à côté du panneau, pour que « km/h » tienne avant la case du rapport.
     */
    fun tailleVitesse(kmh: Double?, panneau: Boolean = false): Int =
        if (kmh != null && kmh.toInt() >= 100) (if (panneau) 38 else 46) else (if (panneau) 52 else 58)

    /** Ce que dit la case du rapport : « 4 » et « e », « N », « — ». */
    fun rapport(e: Engage): Pair<String, String> = when (e) {
        is Engage.Rapport -> e.n.toString() to (if (e.n == 1) "re" else "e")
        Engage.PointMort -> "N" to ""
        Engage.Inconnu -> Textes.VIDE to ""
    }

    /** La couleur du conseil (et du liseré de la case) : ambre pour monter, rouge pour rétrograder. */
    fun couleur(c: Conseil?): Color? = when (c?.sens) { Sens.Monter -> Couleurs.ambre; Sens.Descendre -> Couleurs.rouge; null -> null }

    /**
     * Ce qui part dans le bandeau, à ajouter après le nom de la voiture : « eau 88 °C · 14,1 V » ; vide sans mesure.
     * (Les températures et la tension ont quitté la carte de vitesse.)
     */
    fun motBandeau(e: EtatVoiture): String {
        val eau = Regles.valeur(e, Pids.EAU)?.let { "eau ${Textes.nombre(it)} °C" }
        val volts = Regles.tension(e)?.let { "${Textes.nombre(it, 1)} V" }
        return listOfNotNull(eau, volts).joinToString(Regles.SEPARATEUR)
    }
}

@Composable
internal fun CarteVitesse(v: VitesseVue, modifier: Modifier = Modifier, onDemarrer: () -> Unit = {}) {
    // « .c-vit » du croquis 172 : une bordure d'un point, puis 12 en haut, 14 sur les côtés, 11 en bas.
    Column(modifier.relief(RAYON_CARTE).padding(start = 15.dp, end = 15.dp, top = 13.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (v.limite != null) Panneau(v.limite, 42)
            val rouge = CarteVitesseRegles.depasse(v)
            // « .c-vh » : le chiffre et « km/h » posés sur le bas de la rangée (50) ; 8 après le panneau (sa marge de 2 et l'écart de 6).
            Row(Modifier.weight(1f).align(Alignment.Bottom).padding(start = if (v.limite != null) 8.dp else 0.dp), verticalAlignment = Alignment.Bottom) {
                // Trois chiffres (100 km/h et plus) : un peu plus petits, pour que « km/h » tienne à côté de la case du rapport.
                val taille = CarteVitesseRegles.tailleVitesse(v.vitesseKmh, v.limite != null)
                work.igor.voiture.ecrans.Chiffre(Textes.nombre(v.vitesseKmh), taille, if (rouge) Couleurs.rouge else Couleurs.texte, interligne = 0.86f, serre = -0.03f)
                // « small » : une ligne de 17,5, relevée de 3.
                Text("km/h", Modifier.padding(start = if (v.limite != null) 6.dp else 8.dp, bottom = 3.dp), maxLines = 1, softWrap = false, style = TextStyle(color = Couleurs.pale, fontSize = 14.sp, fontFamily = Barlow, lineHeight = 17.5.sp, lineHeightStyle = work.igor.voiture.ecrans.INTERLIGNE_CSS))
            }
            CaseRapport(v.rapport, v.conseil, etroite = v.limite != null)
        }
        if (v.liaison == EtatLiaison.Arret) {
            // À l'arrêt : rien à lire, mais un geste pour repartir (la carte garde sa hauteur, la colonne aussi).
            Bouton("Démarrer la lecture", Icone.Demarrage, Couleurs.ambre, Modifier.fillMaxWidth().padding(top = 12.dp), onClick = onDemarrer)
            return@Column
        }
        BarreRegime(v.regime, Modifier.padding(top = 11.dp, bottom = 9.dp))
        LigneConso(v)
        if (v.liaison == EtatLiaison.Coupee && !v.message.isNullOrBlank()) Texte(v.message, 14, Couleurs.ambre, lignes = 2, modifier = Modifier.padding(top = 8.dp))
    }
}

/**
 * La consommation (L/100, sa moyenne) et, à droite, le conseil ou le régime. La moyenne est retirée en entier (jamais
 * coupée au milieu) quand le conseil prend la place : « rétrogradez en 2e » est long.
 */
@Composable
private fun LigneConso(v: VitesseVue) {
    val c = v.conso
    val k = CarteVitesseRegles.couleur(v.conseil)
    val unite = (c?.unite ?: UniteConso.L100).mot + if (c?.unite == UniteConso.Lh) " à l'arrêt" else ""
    val moyenne = " · moy. ${Consommation.texte(v.moyenne)}"
    val droite = v.conseil?.texte ?: v.regime?.let { "${Textes.nombre(it)} tr/min" }.orEmpty()
    val styleValeur = TextStyle(color = Couleurs.vert, fontSize = 16.sp, fontFamily = Lettres.rubik)
    // « .c-vb » : 12,5 et 5 d'écart ; à côté du panneau (« .gd »), 12 et 4.
    val serre = v.limite != null
    val styleUnite = TextStyle(color = Couleurs.pale, fontSize = if (serre) 12.sp else 12.5.sp, fontFamily = Barlow)
    // Le régime en chiffres : Rubik clair ; le conseil en toutes lettres : Barlow, dans sa couleur.
    val styleDroite = if (v.conseil != null) TextStyle(color = k ?: Couleurs.pale, fontSize = 12.5.sp, fontFamily = Barlow)
        else TextStyle(color = Couleurs.texte, fontSize = 13.sp, fontFamily = Lettres.rubik)
    val mesureur = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val densite = LocalDensity.current
        val avecMoyenne = remember(c?.texte, unite, moyenne, droite, maxWidth) {
            fun l(t: String, st: TextStyle) = mesureur.measure(t, st, maxLines = 1, softWrap = false).size.width
            val pictos = with(densite) { (15 + 5 + 4 + (if (v.conseil != null) 16 else 0) + 3).dp.roundToPx() }
            pictos + l(c?.texte ?: Textes.VIDE, styleValeur) + l(unite + moyenne, styleUnite) + l(droite, styleDroite) <= with(densite) { maxWidth.roundToPx() }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Pictogramme(Traces.POMPE, Couleurs.vert, 15)
            Row(Modifier.weight(1f).alignByBaseline().padding(start = if (serre) 4.dp else 5.dp), verticalAlignment = Alignment.Bottom) {
                Text(c?.texte ?: Textes.VIDE, Modifier.alignByBaseline(), maxLines = 1, style = styleValeur)
                Text(unite + if (avecMoyenne) moyenne else "", Modifier.alignByBaseline().padding(start = if (serre) 4.dp else 5.dp), maxLines = 1, softWrap = false, style = styleUnite)
            }
            if (v.conseil != null && k != null) Pictogramme(if (v.conseil.sens == Sens.Monter) Traces.MONTER else Traces.DESCENDRE, k, 15)
            if (droite.isNotEmpty()) Text(droite, Modifier.alignByBaseline().padding(start = 1.dp), maxLines = 1, softWrap = false, style = styleDroite)
        }
    }
}

/** La case du rapport engagé : « 4e », liserée de la couleur du conseil. */
@Composable
private fun CaseRapport(e: Engage, conseil: Conseil?, etroite: Boolean = false) {
    val k = CarteVitesseRegles.couleur(conseil)
    val (chiffre, suite) = CarteVitesseRegles.rapport(e)
    // « .c-rap » : 54 × 50 (48 de large à côté du panneau), en relief (croquis 175) ; un conseil : du verre de sa couleur.
    Column(
        Modifier.width(if (etroite) 48.dp else 54.dp).height(50.dp).then(if (k == null) Modifier.relief(13.dp, doux = true) else Modifier.verre(13.dp, allume = k)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(
            buildAnnotatedString {
                append(chiffre)
                if (suite.isNotEmpty()) withStyle(SpanStyle(fontSize = 11.sp, baselineShift = BaselineShift(0.45f))) { append(suite) }
            },
            maxLines = 1, style = TextStyle(color = Couleurs.texte, fontSize = 20.sp, fontFamily = Lettres.rubik, lineHeight = 20.sp, lineHeightStyle = work.igor.voiture.ecrans.INTERLIGNE_CSS, textAlign = TextAlign.Center),
        )
        Texte("rapport", 11, k ?: Couleurs.sourd, lignes = 1, centre = true, modifier = Modifier.offset(y = (-2).dp))
    }
}

/**
 * La barre du régime : 16 pavés, verts jusqu'au régime, l'ambre et le rouge de la zone haute toujours devinés. Le régime
 * glisse en un quart de seconde : les pavés s'allument l'un après l'autre au lieu de sauter de plusieurs d'un coup. La
 * valeur animée n'est lue que dans le dessin des pavés (pas de recomposition à chaque image).
 */
@Composable
internal fun BarreRegime(regime: Double?, modifier: Modifier = Modifier) {
    val r = suit((regime ?: 0.0).toFloat(), Fluidite.COURT_MS, "régime")
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until 16) {
            Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(2.dp)).drawBehind {
                drawRect(couleurPave(i, Regles.pavesRegime(r.value.toDouble())))
                // `--gorge-fine` : une ombre d'un point en haut et à gauche, un filet de lumière en bas et à droite.
                val u = 1.dp.toPx()
                drawRect(Color.Black.copy(alpha = 0.52f), size = Size(size.width, u)); drawRect(Color.Black.copy(alpha = 0.52f), size = Size(u, size.height))
                drawRect(Color.Black.copy(alpha = 0.12f), Offset(u, u), Size(size.width - u, u)); drawRect(Color.Black.copy(alpha = 0.12f), Offset(u, 2 * u), Size(u, size.height - 2 * u))
                drawRect(Color.White.copy(alpha = 0.05f), Offset(0f, size.height - u), Size(size.width, u)); drawRect(Color.White.copy(alpha = 0.05f), Offset(size.width - u, 0f), Size(u, size.height - u))
            })
        }
    }
}

/** La couleur du pavé [i] quand [allumes] pavés sont allumés. */
private fun couleurPave(i: Int, allumes: Int): Color {
    val zone = if (i > 12) Couleurs.rouge else if (i > 9) Couleurs.ambre else null
    return when {
        i < allumes -> zone ?: Couleurs.vert
        zone != null -> zone.copy(alpha = if (zone == Couleurs.rouge) 0.34f else 0.3f)
        else -> Matiere.Igor.creux
    }
}

/** Le panneau rond de la limite (contour rouge, fond blanc, chiffre noir). */
@Composable
internal fun Panneau(limite: Int?, taille: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.size(taille.dp).clip(CircleShape).background(Couleurs.rouge).padding((taille * 0.118f).dp).clip(CircleShape).background(Color(0xFFF4F1EA)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            limite?.toString() ?: "?", maxLines = 1,
            style = TextStyle(color = Color(0xFF141516), fontSize = (taille * 0.385f).sp, fontWeight = FontWeight.Medium, fontFamily = Lettres.rubik, textAlign = TextAlign.Center, lineHeight = (taille * 0.42f).sp),
        )
    }
}
