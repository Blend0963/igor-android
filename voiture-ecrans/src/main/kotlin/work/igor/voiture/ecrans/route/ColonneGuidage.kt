package work.igor.voiture.ecrans.route

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.JonctionModele
import work.igor.voiture.guidage.VoieFleche
import work.igor.voiture.guidage.VueArrivee
import work.igor.voiture.guidage.VueEtape
import work.igor.voiture.guidage.VueGuidage
import work.igor.voiture.guidage.VuePlaque
import work.igor.voiture.guidage.VueVirage

/*
 * La colonne de guidage de l'écran Route (croquis 68, écrans 2, 2 bis, 4a, 4b ; igor-guide-card `big` de l'original) :
 * le virage en grand et sa distance, la consigne sur une ligne (elle défile, jamais coupée), la sortie, les numéros de
 * route et la direction, « puis … », les voies, la grille arrivée / reste / trafic / destination, l'étape, la plaque de
 * rue et le panneau de ville. Elle ne prend qu'un état pur (`EtatGuidage.vue`) : aucun geste, aucun réseau.
 *
 * Montage (assembleur) : colonne de gauche, sous la carte de la vitesse, sur toute la hauteur restante, quand
 * `vue.etat` vaut Guide, Degrade ou Arrivee. Les autres états (« où allons-nous ? », « sur la route », « guidage
 * interrompu ») ont leurs propres blocs.
 */

/** La colonne entière. Rien n'est dessiné hors guidage (ni virage ni arrivée). */
@Composable
fun ColonneGuidage(vue: VueGuidage, modifier: Modifier = Modifier) {
    val virage = vue.virage
    if (vue.etat != EtatColonne.Arrivee && virage == null) return
    val degrade = vue.degrade != null
    val forme = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(forme).background(Couleurs.carte)
            .let { if (degrade) it.border(1.5.dp, Couleurs.ambre.copy(alpha = 0.7f), forme) else it }
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        vue.bandeauRetour?.let { Bandeau(it, Couleurs.vert) }
        vue.degrade?.let { d ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Etiquette(d.etiquette, Couleurs.ambre)
                Texte(d.source, 13, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (vue.etat == EtatColonne.Arrivee) {
            BlocArrive(vue.arrive.orEmpty())
        } else if (virage != null) {
            val k = if (degrade) Couleurs.ambre else Couleurs.cyan
            BlocVirage(virage, k)
            if (virage.voies.isNotEmpty()) Voies(virage.voies, k)
            vue.arrivee?.let { GrilleArrivee(it) }
            vue.etape?.let { LigneEtape(it) }
            vue.degrade?.let { Texte(it.note, 13, Couleurs.ambre, lignes = 2) }
        }
        Spacer(Modifier.weight(1f))
        vue.plaque?.let { Plaques(it) }
    }
}

/** Le virage : pictogramme et distance en grand, consigne, sortie, écussons et direction, « puis … ». */
@Composable
fun BlocVirage(v: VueVirage, k: Color = Couleurs.cyan) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Couleurs.teinte(k, 0.22f)), contentAlignment = Alignment.Center) {
                PictoRoute(v.picto, k, 46.dp)
            }
            if (v.distance.isNotEmpty()) Distance(v.distance, v.approx, Modifier.padding(start = 10.dp))
        }
        // Après la jonction (la vue de jonction est au milieu) : « après la sortie » en petit, puis ce qui vient.
        val (avant, consigne) = if (v.apresJonction && " · " in v.texte) v.texte.substringBefore(" · ") to v.texte.substringAfter(" · ") else "" to v.texte
        Column {
            if (avant.isNotEmpty()) Texte(avant, 14, Couleurs.pale, lignes = 1)
            // Une consigne trop longue défile jusqu'au bout et revient : jamais coupée, jamais sur deux lignes.
            Text(
                MotsColonne.majuscule(consigne), Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE), maxLines = 1, softWrap = false,
                style = TextStyle(color = Couleurs.texte, fontSize = 21.sp, fontFamily = Barlow, lineHeight = 26.sp),
            )
            LigneDirection(v)
        }
        if (v.puis.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PictoRoute(pictoDe(v.puis), Couleurs.pale, 20.dp)
                Texte(v.puis, 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** « 300 m », « ≈ 1,2 km » : le chiffre en grand, l'unité petite. */
@Composable
private fun Distance(d: String, approx: Boolean, modifier: Modifier = Modifier) {
    val (chiffre, unite) = coupeDistance(d)
    Text(
        buildAnnotatedString {
            if (approx) withStyle(SpanStyle(color = Couleurs.ambre, fontSize = 22.sp)) { append("≈ ") }
            withStyle(SpanStyle(fontSize = 42.sp, fontWeight = FontWeight.Light)) { append(chiffre) }
            if (unite.isNotEmpty()) withStyle(SpanStyle(color = Couleurs.pale, fontSize = 17.sp)) { append(" $unite") }
        },
        modifier, maxLines = 1, softWrap = false, style = TextStyle(color = Couleurs.texte, fontFamily = Barlow, lineHeight = 44.sp),
    )
}

/** « 300 m » → (« 300 », « m ») ; « 1,2 km » → (« 1,2 », « km ») ; « ≈ 420 m » → (« ≈ 420 », « m »). */
internal fun coupeDistance(d: String): Pair<String, String> {
    val t = d.trim()
    val i = t.lastIndexOf(' ')
    return if (i > 0 && t.substring(i + 1).all { it.isLetter() }) t.substring(0, i) to t.substring(i + 1) else t to ""
}

/** Sous la consigne : le numéro de sortie (panneau blanc), les écussons des routes, puis la direction ou la rue. */
@Composable
private fun LigneDirection(v: VueVirage) {
    val vers = v.direction.ifEmpty { if (v.rue.isNotEmpty() && !v.continuez) "vers ${v.rue}" else "" }
    if (v.sortie.isEmpty() && v.numeros.isEmpty() && vers.isEmpty()) return
    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (v.sortie.isNotEmpty()) NumeroSortie(v.sortie)
        for (n in v.numeros.take(2)) Ecusson(n)
        if (vers.isNotEmpty()) Texte(vers, 14, Couleurs.pale, lignes = 1)
    }
}

/** Le numéro de sortie : un panneau blanc à chiffres noirs, comme sur l'autoroute. */
@Composable
fun NumeroSortie(n: String) {
    Box(Modifier.clip(RoundedCornerShape(3.dp)).background(Color.White).padding(horizontal = 5.dp)) {
        Text("⇗ $n", maxLines = 1, style = TextStyle(color = Color(0xFF111111), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow))
    }
}

/** Un numéro de route sur son écusson : rouge (A, N), jaune (D), vert (E), comme les panneaux français. */
@Composable
fun Ecusson(n: String) {
    val (fond, encre) = couleursEcusson(n)
    Box(Modifier.clip(RoundedCornerShape(2.dp)).background(fond).padding(horizontal = 5.dp)) {
        Text(n, maxLines = 1, style = TextStyle(color = encre, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow))
    }
}

/** Les couleurs d'un écusson (fond, encre), d'après la première lettre du numéro. */
internal fun couleursEcusson(n: String): Pair<Color, Color> = when (n.trim().firstOrNull()?.uppercaseChar()) {
    'E' -> Color(0xFF0F6B3A) to Color.White
    'D' -> Color(0xFFF4C542) to Color(0xFF111111)
    else -> Color(0xFFC8102E) to Color.White
}

/** Le pictogramme d'un « puis … » : d'après ses mots (gauche, droite, rond-point, demi-tour), tout droit sinon. */
internal fun pictoDe(puis: String): String = when {
    "demi-tour" in puis -> "arrow-u-left-top"
    "rond-point" in puis -> "rotate-left"
    "gauche" in puis -> "arrow-left-top"
    "droite" in puis -> "arrow-right-top"
    else -> "arrow-up"
}

/** Les voies : une case par voie, la flèche de son sens ; celles à prendre en cyan. */
@Composable
fun Voies(voies: List<VoieFleche>, k: Color = Couleurs.cyan) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (l in voies.take(8)) {
            Box(
                Modifier.width(32.dp).height(28.dp).clip(RoundedCornerShape(8.dp)).background(if (l.prendre) Couleurs.teinte(k, 0.24f) else Couleurs.carte2),
                contentAlignment = Alignment.Center,
            ) { PictoRoute(pictoVoie(l.sens), if (l.prendre) k else Couleurs.sourd, 24.dp) }
        }
    }
}

/** La flèche d'une voie selon son sens (-1, 0, 1, ou le demi-tour). */
internal fun pictoVoie(sens: Int): String = when (sens) {
    -1 -> "arrow-left-top"
    1 -> "arrow-right-top"
    JonctionModele.DEMI_TOUR -> "arrow-u-left-top"
    else -> "arrow-up"
}

/** La grille de quatre cases : arrivée, reste, trafic, destination. */
@Composable
fun GrilleArrivee(a: VueArrivee) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Case("arrivée", Modifier.weight(1f)) { Chiffres(a.heure) }
            Case("reste", Modifier.weight(1f)) {
                val (km, u) = coupeDistance(a.reste)
                Chiffres(km, u, MotsColonne.duree(a.minutes))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Case("trafic", Modifier.weight(1f)) { Chiffres(a.trafic, couleur = if (a.fluide) Couleurs.vert else Couleurs.ambre) }
            Case("destination", Modifier.weight(1f)) { Texte(a.destination, 16, lignes = 1) }
        }
    }
}

@Composable
private fun Case(nom: String, modifier: Modifier, contenu: @Composable () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(Couleurs.carte2).padding(horizontal = 9.dp, vertical = 3.dp)) {
        Texte(nom, 11, Couleurs.pale, lignes = 1)
        contenu()
    }
}

/** « 27 km 33 min » : les chiffres, leurs unités plus petites. */
@Composable
private fun Chiffres(valeur: String, unite: String = "", suite: Pair<String, String>? = null, couleur: Color = Couleurs.texte) {
    Text(
        buildAnnotatedString {
            append(valeur)
            if (unite.isNotEmpty()) withStyle(SpanStyle(color = Couleurs.pale, fontSize = 12.sp)) { append(" $unite") }
            suite?.let { (v, u) ->
                append(" $v")
                if (u.isNotEmpty()) withStyle(SpanStyle(color = Couleurs.pale, fontSize = 12.sp)) { append(" $u") }
            }
        },
        maxLines = 1, softWrap = false, style = TextStyle(color = couleur, fontSize = 17.sp, fontWeight = FontWeight.Light, fontFamily = Barlow, lineHeight = 21.sp),
    )
}

/** « étape Boulangerie du Marché · 18:02 » : le nom se coupe par « … » si la place manque, l'heure reste entière. */
@Composable
fun LigneEtape(e: VueEtape) {
    val style = TextStyle(color = Couleurs.texte, fontSize = 14.sp, fontFamily = Barlow)
    Row(verticalAlignment = Alignment.CenterVertically) {
        PictoRoute("flag-variant", Couleurs.violet, 18.dp)
        Text(
            buildAnnotatedString {
                append("étape ")
                withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(e.nom) }
            },
            Modifier.padding(start = 6.dp).weight(1f, fill = false), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = style,
        )
        if (e.heure.isNotEmpty()) Text(" · ${e.heure}", maxLines = 1, softWrap = false, style = style.copy(color = Couleurs.pale))
    }
}

/** La plaque de rue (bleue, liserée de blanc) et le panneau d'entrée de ville (blanc, liseré de rouge). */
@Composable
fun Plaques(p: VuePlaque) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (p.rue.isNotEmpty()) {
            Box(
                Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF1D4B9B)).padding(2.dp)
                    .border(1.5.dp, Color.White, RoundedCornerShape(3.dp)).padding(horizontal = 7.dp),
            ) { Text(p.rue, maxLines = 1, style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow)) }
        }
        if (p.ville.isNotEmpty()) {
            Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White).border(3.dp, Color(0xFFC8102E), RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 1.dp)) {
                Text(p.ville.uppercase(), maxLines = 1, style = TextStyle(color = Color(0xFF111111), fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow, letterSpacing = 0.5.sp))
            }
        }
    }
}

/** L'arrivée, tenue 8 s : le drapeau et « Vous êtes arrivé ». */
@Composable
private fun BlocArrive(texte: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Couleurs.teinte(Couleurs.vert, 0.22f)), contentAlignment = Alignment.Center) {
            PictoRoute("flag-checkered", Couleurs.vert, 40.dp)
        }
        Column(Modifier.padding(start = 10.dp)) {
            Texte("Vous êtes arrivé", 21, lignes = 1)
            if (texte.isNotEmpty()) Texte(texte, 15, Couleurs.pale, lignes = 2)
        }
    }
}

/** Un bandeau coloré (le retour du téléphone : vert). */
@Composable
private fun Bandeau(t: String, k: Color) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Couleurs.teinte(k, 0.22f)).padding(horizontal = 9.dp, vertical = 4.dp)) {
        Texte(t, 13, k, lignes = 2)
    }
}

/** Une étiquette en majuscules espacées (« MODE DÉGRADÉ »). */
@Composable
private fun Etiquette(t: String, k: Color) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Couleurs.teinte(k, 0.22f)).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text(t.uppercase(), maxLines = 1, style = TextStyle(color = k, fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow, letterSpacing = 0.8.sp))
    }
}

/** Les petits mots de la colonne. */
internal object MotsColonne {
    fun majuscule(s: String): String = s.replaceFirstChar { it.uppercase() }

    /** 33 → (« 33 », « min ») ; 65 → (« 1 h », « 05 »). */
    fun duree(minutes: Int): Pair<String, String> = if (minutes >= 60) "${minutes / 60} h" to (minutes % 60).toString().padStart(2, '0') else "$minutes" to "min"
}

/** Un pictogramme de la route par son nom (liste fermée des manœuvres, points de la frise, lignes des vignettes). */
@Composable
fun PictoRoute(nom: String, couleur: Color = Couleurs.pale, taille: Dp = 22.dp, modifier: Modifier = Modifier) {
    val trace = PictosRoute.traces[nom] ?: PictosRoute.traces.getValue("arrow-up")
    val chemin = remember(trace) { PathParser().parsePathString(trace).toPath() }
    Canvas(modifier.size(taille)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) { drawPath(chemin, couleur) }
    }
}

/**
 * Les tracés (Material Design Icons, Pictogrammers, licence Apache 2.0, grille de 24) : les quinze pictogrammes de
 * la trame (`TrameGuidageWire.PICTOS`), puis ceux de la frise, des vignettes et du radar. Aucun logo de marque.
 */
internal object PictosRoute {
    val traces: Map<String, String> = mapOf(
        "arrow-up" to "M13,20H11V8L5.5,13.5L4.08,12.08L12,4.16L19.92,12.08L18.5,13.5L13,8V20Z",
        "arrow-left-top" to "M20 13.5V20H18V13.5C18 11 16 9 13.5 9H7.83L10.91 12.09L9.5 13.5L4 8L9.5 2.5L10.92 3.91L7.83 7H13.5C17.09 7 20 9.91 20 13.5Z",
        "arrow-right-top" to "M20 8L14.5 13.5L13.09 12.09L16.17 9H10.5C8 9 6 11 6 13.5V20H4V13.5C4 9.91 6.91 7 10.5 7H16.17L13.08 3.91L14.5 2.5L20 8Z",
        "arrow-top-left" to "M19,17.59L17.59,19L7,8.41V15H5V5H15V7H8.41L19,17.59Z",
        "arrow-top-right" to "M5,17.59L15.59,7H9V5H19V15H17V8.41L6.41,19L5,17.59Z",
        "arrow-left-bottom" to "M20 4V10.5C20 14.09 17.09 17 13.5 17H7.83L10.92 20.09L9.5 21.5L4 16L9.5 10.5L10.91 11.91L7.83 15H13.5C16 15 18 13 18 10.5V4H20Z",
        "arrow-right-bottom" to "M20 16L14.5 21.5L13.08 20.09L16.17 17H10.5C6.91 17 4 14.09 4 10.5V4H6V10.5C6 13 8 15 10.5 15H16.17L13.09 11.91L14.5 10.5L20 16Z",
        "arrow-u-left-top" to "M20 13.5C20 17.09 17.09 20 13.5 20H6V18H13.5C16 18 18 16 18 13.5S16 9 13.5 9H7.83L10.91 12.09L9.5 13.5L4 8L9.5 2.5L10.92 3.91L7.83 7H13.5C17.09 7 20 9.91 20 13.5Z",
        "rotate-left" to "M13,4.07V1L8.45,5.55L13,10V6.09C15.84,6.57 18,9.03 18,12C18,14.97 15.84,17.43 13,17.91V19.93C16.95,19.44 20,16.08 20,12C20,7.92 16.95,4.56 13,4.07M7.1,18.32C8.26,19.22 9.61,19.76 11,19.93V17.9C10.13,17.75 9.29,17.41 8.54,16.87L7.1,18.32M6.09,13H4.07C4.24,14.39 4.79,15.73 5.69,16.89L7.1,15.47C6.58,14.72 6.23,13.88 6.09,13M7.11,8.53L5.7,7.11C4.8,8.27 4.24,9.61 4.07,11H6.09C6.23,10.13 6.58,9.28 7.11,8.53Z",
        "call-split" to "M14,4L16.29,6.29L13.41,9.17L14.83,10.59L17.71,7.71L20,10V4M10,4H4V10L6.29,7.71L11,12.41V20H13V11.59L7.71,6.29",
        "call-merge" to "M17,20.41L18.41,19L15,15.59L13.59,17M7.5,8H11V13.59L5.59,19L7,20.41L13,14.41V8H16.5L12,3.5",
        "navigation-variant" to "M21 3L3 10.53V11.5L9.84 14.16L12.5 21H13.46L21 3Z",
        "flag-checkered" to "M14.4,6H20V16H13L12.6,14H7V21H5V4H14L14.4,6M14,14H16V12H18V10H16V8H14V10L13,8V6H11V8H9V6H7V8H9V10H7V12H9V10H11V12H13V10L14,12V14M11,10V8H13V10H11M14,10H16V12H14V10Z",
        "ferry" to "M6,6H18V9.96L12,8L6,9.96M3.94,19H4C5.6,19 7,18.12 8,17C9,18.12 10.4,19 12,19C13.6,19 15,18.12 16,17C17,18.12 18.4,19 20,19H20.05L21.95,12.31C22.03,12.06 22,11.78 21.89,11.54C21.76,11.3 21.55,11.12 21.29,11.04L20,10.62V6C20,4.89 19.1,4 18,4H15V1H9V4H6A2,2 0 0,0 4,6V10.62L2.71,11.04C2.45,11.12 2.24,11.3 2.11,11.54C2,11.78 1.97,12.06 2.05,12.31M20,21C18.61,21 17.22,20.53 16,19.67C13.56,21.38 10.44,21.38 8,19.67C6.78,20.53 5.39,21 4,21H2V23H4C5.37,23 6.74,22.65 8,22C10.5,23.3 13.5,23.3 16,22C17.26,22.65 18.62,23 20,23H22V21H20Z",
        "bus-clock" to "M16.5,4V8.25L19.36,9.94L18.61,11.16L15,9V4H16.5M16,13C17.36,13 18.54,12.5 19.5,11.53C20.5,10.56 21,9.39 21,8C21,6.64 20.5,5.46 19.5,4.5C18.54,3.5 17.36,3 16,3C14.61,3 13.44,3.5 12.47,4.5C11.5,5.46 11,6.64 11,8C11,9.39 11.5,10.56 12.47,11.53C13.44,12.5 14.61,13 16,13M13.5,19C13.94,19 14.3,18.84 14.58,18.54C14.86,18.24 15,17.89 15,17.5C15,17.08 14.86,16.73 14.58,16.43C14.3,16.13 13.94,16 13.5,16C13.06,16 12.7,16.13 12.42,16.43C12.14,16.73 12,17.08 12,17.5C12,17.89 12.14,18.24 12.42,18.54C12.7,18.84 13.06,19 13.5,19M3,13H11.11C9.7,11.64 9,10 9,8H3V13M4.5,19C4.94,19 5.3,18.84 5.58,18.54C5.86,18.24 6,17.89 6,17.5C6,17.08 5.86,16.73 5.58,16.43C5.3,16.13 4.94,16 4.5,16C4.06,16 3.7,16.13 3.42,16.43C3.14,16.73 3,17.08 3,17.5C3,17.89 3.14,18.24 3.42,18.54C3.7,18.84 4.06,19 4.5,19M16,1C17.92,1 19.58,1.67 20.95,3.05C22.33,4.42 23,6.08 23,8C23,9.77 22.44,11.29 21.28,12.59C20.13,13.88 18.7,14.66 17,14.91V18C17,18.84 16.67,19.58 16,20.2V22C16,22.27 15.89,22.5 15.7,22.71C15.5,22.91 15.28,23 15,23H14C13.73,23 13.5,22.91 13.29,22.71C13.09,22.5 13,22.27 13,22V21H5V22C5,22.27 4.91,22.5 4.71,22.71C4.5,22.91 4.27,23 4,23H3C2.72,23 2.5,22.91 2.3,22.71C2.11,22.5 2,22.27 2,22V20.2C1.33,19.58 1,18.84 1,18V8C1,6.42 1.67,5.35 3.05,4.8C4.42,4.26 6.41,4 9,4C9.13,4 9.33,4 9.61,4C9.89,4 10.09,4.03 10.22,4.03C11.63,2 13.55,1 16,1Z",
        "cctv" to "M6.03 12.03L8.03 15.5L5.5 18.68L2 12.62L6.03 12.03M17 18V15.29C17.88 14.9 18.5 14.03 18.5 13C18.5 12.43 18.3 11.9 17.97 11.5L19.94 10.35C20.95 9.76 21.3 8.47 20.71 7.46L19.33 5.06C18.74 4.05 17.45 3.7 16.44 4.28L8.31 9C7.36 9.53 7.03 10.75 7.58 11.71L9.08 14.31C9.63 15.26 10.86 15.59 11.81 15.04L13.69 13.96C13.94 14.55 14.41 15.03 15 15.29V18C15 19.1 15.9 20 17 20H22V18H17Z",
        "gas-station" to "M18,10A1,1 0 0,1 17,9A1,1 0 0,1 18,8A1,1 0 0,1 19,9A1,1 0 0,1 18,10M12,10H6V5H12M19.77,7.23L19.78,7.22L16.06,3.5L15,4.56L17.11,6.67C16.17,7 15.5,7.93 15.5,9A2.5,2.5 0 0,0 18,11.5C18.36,11.5 18.69,11.42 19,11.29V18.5A1,1 0 0,1 18,19.5A1,1 0 0,1 17,18.5V14C17,12.89 16.1,12 15,12H14V5C14,3.89 13.1,3 12,3H6C4.89,3 4,3.89 4,5V21H14V13.5H15.5V18.5A2.5,2.5 0 0,0 18,21A2.5,2.5 0 0,0 20.5,18.5V9C20.5,8.31 20.22,7.68 19.77,7.23Z",
        "alert" to "M13 14H11V9H13M13 18H11V16H13M1 21H23L12 2L1 21Z",
        "boom-gate" to "M20,9H8.22C7.11,7.77 5.21,7.68 4,8.8C3.36,9.36 3,10.16 3,11V20A1,1 0 0,0 2,21V22H10V21A1,1 0 0,0 9,20V13H20A2,2 0 0,0 22,11A2,2 0 0,0 20,9M6,12.5A1.5,1.5 0 0,1 4.5,11A1.5,1.5 0 0,1 6,9.5A1.5,1.5 0 0,1 7.5,11A1.5,1.5 0 0,1 6,12.5M10.5,12L9,10H10.5L12,12H10.5M14.5,12L13,10H14.5L16,12H14.5M18.5,12L17,10H18.5L20,12H18.5Z",
        "weather-pouring" to "M9,12C9.53,12.14 9.85,12.69 9.71,13.22L8.41,18.05C8.27,18.59 7.72,18.9 7.19,18.76C6.65,18.62 6.34,18.07 6.5,17.54L7.78,12.71C7.92,12.17 8.47,11.86 9,12M13,12C13.53,12.14 13.85,12.69 13.71,13.22L11.64,20.95C11.5,21.5 10.95,21.8 10.41,21.66C9.88,21.5 9.56,20.97 9.7,20.43L11.78,12.71C11.92,12.17 12.47,11.86 13,12M17,12C17.53,12.14 17.85,12.69 17.71,13.22L16.41,18.05C16.27,18.59 15.72,18.9 15.19,18.76C14.65,18.62 14.34,18.07 14.5,17.54L15.78,12.71C15.92,12.17 16.47,11.86 17,12M17,10V9A5,5 0 0,0 12,4C9.5,4 7.45,5.82 7.06,8.19C6.73,8.07 6.37,8 6,8A3,3 0 0,0 3,11C3,12.11 3.6,13.08 4.5,13.6V13.59C5,13.87 5.14,14.5 4.87,14.96C4.59,15.43 4,15.6 3.5,15.32V15.33C2,14.47 1,12.85 1,11A5,5 0 0,1 6,6C7,3.65 9.3,2 12,2C15.43,2 18.24,4.66 18.5,8.03L19,8A4,4 0 0,1 23,12C23,13.5 22.2,14.77 21,15.46V15.46C20.5,15.73 19.91,15.57 19.63,15.09C19.36,14.61 19.5,14 20,13.72V13.73C20.6,13.39 21,12.74 21,12A2,2 0 0,0 19,10H17Z",
        "snowflake" to "M20.79,13.95L18.46,14.57L16.46,13.44V10.56L18.46,9.43L20.79,10.05L21.31,8.12L19.54,7.65L20,5.88L18.07,5.36L17.45,7.69L15.45,8.82L13,7.38V5.12L14.71,3.41L13.29,2L12,3.29L10.71,2L9.29,3.41L11,5.12V7.38L8.5,8.82L6.5,7.69L5.92,5.36L4,5.88L4.47,7.65L2.7,8.12L3.22,10.05L5.55,9.43L7.55,10.56V13.45L5.55,14.58L3.22,13.96L2.7,15.89L4.47,16.36L4,18.12L5.93,18.64L6.55,16.31L8.55,15.18L11,16.62V18.88L9.29,20.59L10.71,22L12,20.71L13.29,22L14.7,20.59L13,18.88V16.62L15.5,15.17L17.5,16.3L18.12,18.63L20,18.12L19.53,16.35L21.3,15.88L20.79,13.95M9.5,10.56L12,9.11L14.5,10.56V13.44L12,14.89L9.5,13.44V10.56Z",
        "weather-fog" to "M3,15H13A1,1 0 0,1 14,16A1,1 0 0,1 13,17H3A1,1 0 0,1 2,16A1,1 0 0,1 3,15M16,15H21A1,1 0 0,1 22,16A1,1 0 0,1 21,17H16A1,1 0 0,1 15,16A1,1 0 0,1 16,15M1,12A5,5 0 0,1 6,7C7,4.65 9.3,3 12,3C15.43,3 18.24,5.66 18.5,9.03L19,9C21.19,9 22.97,10.76 23,13H21A2,2 0 0,0 19,11H17V10A5,5 0 0,0 12,5C9.5,5 7.45,6.82 7.06,9.19C6.73,9.07 6.37,9 6,9A3,3 0 0,0 3,12C3,12.35 3.06,12.69 3.17,13H1.1L1,12M3,19H5A1,1 0 0,1 6,20A1,1 0 0,1 5,21H3A1,1 0 0,1 2,20A1,1 0 0,1 3,19M8,19H21A1,1 0 0,1 22,20A1,1 0 0,1 21,21H8A1,1 0 0,1 7,20A1,1 0 0,1 8,19Z",
        "weather-lightning" to "M6,16A5,5 0 0,1 1,11A5,5 0 0,1 6,6C7,3.65 9.3,2 12,2C15.43,2 18.24,4.66 18.5,8.03L19,8A4,4 0 0,1 23,12A4,4 0 0,1 19,16H18A1,1 0 0,1 17,15A1,1 0 0,1 18,14H19A2,2 0 0,0 21,12A2,2 0 0,0 19,10H17V9A5,5 0 0,0 12,4C9.5,4 7.45,5.82 7.06,8.19C6.73,8.07 6.37,8 6,8A3,3 0 0,0 3,11A3,3 0 0,0 6,14H7A1,1 0 0,1 8,15A1,1 0 0,1 7,16H6M12,11H15L13,15H15L11.25,22L12,17H9.5L12,11Z",
        "weather-windy" to "M4,10A1,1 0 0,1 3,9A1,1 0 0,1 4,8H12A2,2 0 0,0 14,6A2,2 0 0,0 12,4C11.45,4 10.95,4.22 10.59,4.59C10.2,5 9.56,5 9.17,4.59C8.78,4.2 8.78,3.56 9.17,3.17C9.9,2.45 10.9,2 12,2A4,4 0 0,1 16,6A4,4 0 0,1 12,10H4M19,12A1,1 0 0,0 20,11A1,1 0 0,0 19,10C18.72,10 18.47,10.11 18.29,10.29C17.9,10.68 17.27,10.68 16.88,10.29C16.5,9.9 16.5,9.27 16.88,8.88C17.42,8.34 18.17,8 19,8A3,3 0 0,1 22,11A3,3 0 0,1 19,14H5A1,1 0 0,1 4,13A1,1 0 0,1 5,12H19M18,18H4A1,1 0 0,1 3,17A1,1 0 0,1 4,16H18A3,3 0 0,1 21,19A3,3 0 0,1 18,22C17.17,22 16.42,21.66 15.88,21.12C15.5,20.73 15.5,20.1 15.88,19.71C16.27,19.32 16.9,19.32 17.29,19.71C17.47,19.89 17.72,20 18,20A1,1 0 0,0 19,19A1,1 0 0,0 18,18Z",
        "flag-variant" to "M6,3A1,1 0 0,1 7,4V4.88C8.06,4.44 9.5,4 11,4C14,4 14,6 16,6C19,6 20,4 20,4V12C20,12 19,14 16,14C13,14 13,12 11,12C8,12 7,14 7,14V21H5V4A1,1 0 0,1 6,3Z",
        "speedometer" to "M12,16A3,3 0 0,1 9,13C9,11.88 9.61,10.9 10.5,10.39L20.21,4.77L14.68,14.35C14.18,15.33 13.17,16 12,16M12,3C13.81,3 15.5,3.5 16.97,4.32L14.87,5.53C14,5.19 13,5 12,5A8,8 0 0,0 4,13C4,15.21 4.89,17.21 6.34,18.65H6.35C6.74,19.04 6.74,19.67 6.35,20.06C5.96,20.45 5.32,20.45 4.93,20.07V20.07C3.12,18.26 2,15.76 2,13A10,10 0 0,1 12,3M22,13C22,15.76 20.88,18.26 19.07,20.07V20.07C18.68,20.45 18.05,20.45 17.66,20.06C17.27,19.67 17.27,19.04 17.66,18.65V18.65C19.11,17.2 20,15.21 20,13C20,12 19.81,11 19.46,10.1L20.67,8C21.5,9.5 22,11.18 22,13Z",
        "car" to "M5,11L6.5,6.5H17.5L19,11M17.5,16A1.5,1.5 0 0,1 16,14.5A1.5,1.5 0 0,1 17.5,13A1.5,1.5 0 0,1 19,14.5A1.5,1.5 0 0,1 17.5,16M6.5,16A1.5,1.5 0 0,1 5,14.5A1.5,1.5 0 0,1 6.5,13A1.5,1.5 0 0,1 8,14.5A1.5,1.5 0 0,1 6.5,16M18.92,6C18.72,5.42 18.16,5 17.5,5H6.5C5.84,5 5.28,5.42 5.08,6L3,12V20A1,1 0 0,0 4,21H5A1,1 0 0,0 6,20V19H18V20A1,1 0 0,0 19,21H20A1,1 0 0,0 21,20V12L18.92,6Z",
        "arrow-expand-horizontal" to "M9,11H15V8L19,12L15,16V13H9V16L5,12L9,8V11M2,20V4H4V20H2M20,20V4H22V20H20Z",
        "clock-alert-outline" to "M11 7V13L16.2 16.1L17 14.9L12.5 12.2V7H11M20 12V18H22V12H20M20 20V22H22V20H20M18 20C16.3 21.3 14.3 22 12 22C6.5 22 2 17.5 2 12S6.5 2 12 2C16.8 2 20.9 5.4 21.8 10H19.7C18.8 6.6 15.7 4 12 4C7.6 4 4 7.6 4 12S7.6 20 12 20C14.4 20 16.5 18.9 18 17.3V20Z",
        "map-marker-distance" to "M6.5,8.11C5.61,8.11 4.89,7.39 4.89,6.5A1.61,1.61 0 0,1 6.5,4.89C7.39,4.89 8.11,5.61 8.11,6.5V6.5A1.61,1.61 0 0,1 6.5,8.11M6.5,2C4,2 2,4 2,6.5C2,9.87 6.5,14.86 6.5,14.86C6.5,14.86 11,9.87 11,6.5C11,4 9,2 6.5,2M17.5,8.11A1.61,1.61 0 0,1 15.89,6.5C15.89,5.61 16.61,4.89 17.5,4.89C18.39,4.89 19.11,5.61 19.11,6.5A1.61,1.61 0 0,1 17.5,8.11M17.5,2C15,2 13,4 13,6.5C13,9.87 17.5,14.86 17.5,14.86C17.5,14.86 22,9.87 22,6.5C22,4 20,2 17.5,2M17.5,16C16.23,16 15.1,16.8 14.68,18H9.32C8.77,16.44 7.05,15.62 5.5,16.17C3.93,16.72 3.11,18.44 3.66,20C4.22,21.56 5.93,22.38 7.5,21.83C8.35,21.53 9,20.85 9.32,20H14.69C15.24,21.56 16.96,22.38 18.5,21.83C20.08,21.28 20.9,19.56 20.35,18C19.92,16.8 18.78,16 17.5,16V16M17.5,20.5A1.5,1.5 0 0,1 16,19A1.5,1.5 0 0,1 17.5,17.5A1.5,1.5 0 0,1 19,19A1.5,1.5 0 0,1 17.5,20.5Z",
        "lightbulb-on-outline" to "M20,11H23V13H20V11M1,11H4V13H1V11M13,1V4H11V1H13M4.92,3.5L7.05,5.64L5.63,7.05L3.5,4.93L4.92,3.5M16.95,5.63L19.07,3.5L20.5,4.93L18.37,7.05L16.95,5.63M12,6A6,6 0 0,1 18,12C18,14.22 16.79,16.16 15,17.2V19A1,1 0 0,1 14,20H10A1,1 0 0,1 9,19V17.2C7.21,16.16 6,14.22 6,12A6,6 0 0,1 12,6M14,21V22A1,1 0 0,1 13,23H11A1,1 0 0,1 10,22V21H14M11,18H13V15.87C14.73,15.43 16,13.86 16,12A4,4 0 0,0 12,8A4,4 0 0,0 8,12C8,13.86 9.27,15.43 11,15.87V18Z",
        "weather-sunny" to "M12,7A5,5 0 0,1 17,12A5,5 0 0,1 12,17A5,5 0 0,1 7,12A5,5 0 0,1 12,7M12,9A3,3 0 0,0 9,12A3,3 0 0,0 12,15A3,3 0 0,0 15,12A3,3 0 0,0 12,9M12,2L14.39,5.42C13.65,5.15 12.84,5 12,5C11.16,5 10.35,5.15 9.61,5.42L12,2M3.34,7L7.5,6.65C6.9,7.16 6.36,7.78 5.94,8.5C5.5,9.24 5.25,10 5.11,10.79L3.34,7M3.36,17L5.12,13.23C5.26,14 5.53,14.78 5.95,15.5C6.37,16.24 6.91,16.86 7.5,17.37L3.36,17M20.65,7L18.88,10.79C18.74,10 18.47,9.23 18.05,8.5C17.63,7.78 17.1,7.15 16.5,6.64L20.65,7M20.64,17L16.5,17.36C17.09,16.85 17.62,16.22 18.04,15.5C18.46,14.77 18.73,14 18.87,13.21L20.64,17M12,22L9.59,18.56C10.33,18.83 11.14,19 12,19C12.82,19 13.63,18.83 14.37,18.56L12,22Z",
        "weather-night" to "M17.75,4.09L15.22,6.03L16.13,9.09L13.5,7.28L10.87,9.09L11.78,6.03L9.25,4.09L12.44,4L13.5,1L14.56,4L17.75,4.09M21.25,11L19.61,12.25L20.2,14.23L18.5,13.06L16.8,14.23L17.39,12.25L15.75,11L17.81,10.95L18.5,9L19.19,10.95L21.25,11M18.97,15.95C19.8,15.87 20.69,17.05 20.16,17.8C19.84,18.25 19.5,18.67 19.08,19.07C15.17,23 8.84,23 4.94,19.07C1.03,15.17 1.03,8.83 4.94,4.93C5.34,4.53 5.76,4.17 6.21,3.85C6.96,3.32 8.14,4.21 8.06,5.04C7.79,7.9 8.75,10.87 10.95,13.06C13.14,15.26 16.1,16.22 18.97,15.95M17.33,17.97C14.5,17.81 11.7,16.64 9.53,14.5C7.36,12.31 6.2,9.5 6.04,6.68C3.23,9.82 3.34,14.64 6.35,17.66C9.37,20.67 14.19,20.78 17.33,17.97Z",
        "weather-partly-cloudy" to "M12.74,5.47C15.1,6.5 16.35,9.03 15.92,11.46C17.19,12.56 18,14.19 18,16V16.17C18.31,16.06 18.65,16 19,16A3,3 0 0,1 22,19A3,3 0 0,1 19,22H6A4,4 0 0,1 2,18A4,4 0 0,1 6,14H6.27C5,12.45 4.6,10.24 5.5,8.26C6.72,5.5 9.97,4.24 12.74,5.47M11.93,7.3C10.16,6.5 8.09,7.31 7.31,9.07C6.85,10.09 6.93,11.22 7.41,12.13C8.5,10.83 10.16,10 12,10C12.7,10 13.38,10.12 14,10.34C13.94,9.06 13.18,7.86 11.93,7.3M13.55,3.64C13,3.4 12.45,3.23 11.88,3.12L14.37,1.82L15.27,4.71C14.76,4.29 14.19,3.93 13.55,3.64M6.09,4.44C5.6,4.79 5.17,5.19 4.8,5.63L4.91,2.82L7.87,3.5C7.25,3.71 6.65,4.03 6.09,4.44M18,9.71C17.91,9.12 17.78,8.55 17.59,8L19.97,9.5L17.92,11.73C18.03,11.08 18.05,10.4 18,9.71M3.04,11.3C3.11,11.9 3.24,12.47 3.43,13L1.06,11.5L3.1,9.28C3,9.93 2.97,10.61 3.04,11.3M19,18H16V16A4,4 0 0,0 12,12A4,4 0 0,0 8,16H6A2,2 0 0,0 4,18A2,2 0 0,0 6,20H19A1,1 0 0,0 20,19A1,1 0 0,0 19,18Z",
        "weather-cloudy" to "M6,19A5,5 0 0,1 1,14A5,5 0 0,1 6,9C7,6.65 9.3,5 12,5C15.43,5 18.24,7.66 18.5,11.03L19,11A4,4 0 0,1 23,15A4,4 0 0,1 19,19H6M19,13H17V12A5,5 0 0,0 12,7C9.5,7 7.45,8.82 7.06,11.19C6.73,11.07 6.37,11 6,11A3,3 0 0,0 3,14A3,3 0 0,0 6,17H19A2,2 0 0,0 21,15A2,2 0 0,0 19,13Z",
        "weather-rainy" to "M6,14.03A1,1 0 0,1 7,15.03C7,15.58 6.55,16.03 6,16.03C3.24,16.03 1,13.79 1,11.03C1,8.27 3.24,6.03 6,6.03C7,3.68 9.3,2.03 12,2.03C15.43,2.03 18.24,4.69 18.5,8.06L19,8.03A4,4 0 0,1 23,12.03C23,14.23 21.21,16.03 19,16.03H18C17.45,16.03 17,15.58 17,15.03C17,14.47 17.45,14.03 18,14.03H19A2,2 0 0,0 21,12.03A2,2 0 0,0 19,10.03H17V9.03C17,6.27 14.76,4.03 12,4.03C9.5,4.03 7.45,5.84 7.06,8.21C6.73,8.09 6.37,8.03 6,8.03A3,3 0 0,0 3,11.03A3,3 0 0,0 6,14.03M12,14.15C12.18,14.39 12.37,14.66 12.56,14.94C13,15.56 14,17.03 14,18C14,19.11 13.1,20 12,20A2,2 0 0,1 10,18C10,17.03 11,15.56 11.44,14.94C11.63,14.66 11.82,14.4 12,14.15M12,11.03L11.5,11.59C11.5,11.59 10.65,12.55 9.79,13.81C8.93,15.06 8,16.56 8,18A4,4 0 0,0 12,22A4,4 0 0,0 16,18C16,16.56 15.07,15.06 14.21,13.81C13.35,12.55 12.5,11.59 12.5,11.59",
        "weather-snowy" to "M6,14A1,1 0 0,1 7,15A1,1 0 0,1 6,16A5,5 0 0,1 1,11A5,5 0 0,1 6,6C7,3.65 9.3,2 12,2C15.43,2 18.24,4.66 18.5,8.03L19,8A4,4 0 0,1 23,12A4,4 0 0,1 19,16H18A1,1 0 0,1 17,15A1,1 0 0,1 18,14H19A2,2 0 0,0 21,12A2,2 0 0,0 19,10H17V9A5,5 0 0,0 12,4C9.5,4 7.45,5.82 7.06,8.19C6.73,8.07 6.37,8 6,8A3,3 0 0,0 3,11A3,3 0 0,0 6,14M7.88,18.07L10.07,17.5L8.46,15.88C8.07,15.5 8.07,14.86 8.46,14.46C8.85,14.07 9.5,14.07 9.88,14.46L11.5,16.07L12.07,13.88C12.21,13.34 12.76,13.03 13.29,13.17C13.83,13.31 14.14,13.86 14,14.4L13.41,16.59L15.6,16C16.14,15.86 16.69,16.17 16.83,16.71C16.97,17.24 16.66,17.79 16.12,17.93L13.93,18.5L15.54,20.12C15.93,20.5 15.93,21.15 15.54,21.54C15.15,21.93 14.5,21.93 14.12,21.54L12.5,19.93L11.93,22.12C11.79,22.66 11.24,22.97 10.71,22.83C10.17,22.69 9.86,22.14 10,21.6L10.59,19.41L8.4,20C7.86,20.14 7.31,19.83 7.17,19.29C7.03,18.76 7.34,18.21 7.88,18.07Z",
        "weather-snowy-rainy" to "M18.5,18.67C18.5,19.96 17.5,21 16.25,21C15,21 14,19.96 14,18.67C14,17.12 16.25,14.5 16.25,14.5C16.25,14.5 18.5,17.12 18.5,18.67M4,17.36C3.86,16.82 4.18,16.25 4.73,16.11L7,15.5L5.33,13.86C4.93,13.46 4.93,12.81 5.33,12.4C5.73,12 6.4,12 6.79,12.4L8.45,14.05L9.04,11.8C9.18,11.24 9.75,10.92 10.29,11.07C10.85,11.21 11.17,11.78 11,12.33L10.42,14.58L12.67,14C13.22,13.83 13.79,14.15 13.93,14.71C14.08,15.25 13.76,15.82 13.2,15.96L10.95,16.55L12.6,18.21C13,18.6 13,19.27 12.6,19.67C12.2,20.07 11.54,20.07 11.15,19.67L9.5,18L8.89,20.27C8.75,20.83 8.18,21.14 7.64,21C7.08,20.86 6.77,20.29 6.91,19.74L7.5,17.5L5.26,18.09C4.71,18.23 4.14,17.92 4,17.36M1,11A5,5 0 0,1 6,6C7,3.65 9.3,2 12,2C15.43,2 18.24,4.66 18.5,8.03L19,8A4,4 0 0,1 23,12A4,4 0 0,1 19,16A1,1 0 0,1 18,15A1,1 0 0,1 19,14A2,2 0 0,0 21,12A2,2 0 0,0 19,10H17V9A5,5 0 0,0 12,4C9.5,4 7.45,5.82 7.06,8.19C6.73,8.07 6.37,8 6,8A3,3 0 0,0 3,11C3,11.85 3.35,12.61 3.91,13.16C4.27,13.55 4.26,14.16 3.88,14.54C3.5,14.93 2.85,14.93 2.47,14.54C1.56,13.63 1,12.38 1,11Z",
        "weather-lightning-rainy" to "M4.5,13.59C5,13.87 5.14,14.5 4.87,14.96C4.59,15.44 4,15.6 3.5,15.33V15.33C2,14.47 1,12.85 1,11A5,5 0 0,1 6,6C7,3.65 9.3,2 12,2C15.43,2 18.24,4.66 18.5,8.03L19,8A4,4 0 0,1 23,12A4,4 0 0,1 19,16A1,1 0 0,1 18,15A1,1 0 0,1 19,14A2,2 0 0,0 21,12A2,2 0 0,0 19,10H17V9A5,5 0 0,0 12,4C9.5,4 7.45,5.82 7.06,8.19C6.73,8.07 6.37,8 6,8A3,3 0 0,0 3,11C3,12.11 3.6,13.08 4.5,13.6V13.59M9.5,11H12.5L10.5,15H12.5L8.75,22L9.5,17H7L9.5,11M17.5,18.67C17.5,19.96 16.5,21 15.25,21C14,21 13,19.96 13,18.67C13,17.12 15.25,14.5 15.25,14.5C15.25,14.5 17.5,17.12 17.5,18.67Z",
        "weather-hail" to "M6,14A1,1 0 0,1 7,15A1,1 0 0,1 6,16A5,5 0 0,1 1,11A5,5 0 0,1 6,6C7,3.65 9.3,2 12,2C15.43,2 18.24,4.66 18.5,8.03L19,8A4,4 0 0,1 23,12A4,4 0 0,1 19,16H18A1,1 0 0,1 17,15A1,1 0 0,1 18,14H19A2,2 0 0,0 21,12A2,2 0 0,0 19,10H17V9A5,5 0 0,0 12,4C9.5,4 7.45,5.82 7.06,8.19C6.73,8.07 6.37,8 6,8A3,3 0 0,0 3,11A3,3 0 0,0 6,14M10,18A2,2 0 0,1 12,20A2,2 0 0,1 10,22A2,2 0 0,1 8,20A2,2 0 0,1 10,18M14.5,16A1.5,1.5 0 0,1 16,17.5A1.5,1.5 0 0,1 14.5,19A1.5,1.5 0 0,1 13,17.5A1.5,1.5 0 0,1 14.5,16M10.5,12A1.5,1.5 0 0,1 12,13.5A1.5,1.5 0 0,1 10.5,15A1.5,1.5 0 0,1 9,13.5A1.5,1.5 0 0,1 10.5,12Z",
        "map-marker-plus" to "M9,11.5A2.5,2.5 0 0,0 11.5,9A2.5,2.5 0 0,0 9,6.5A2.5,2.5 0 0,0 6.5,9A2.5,2.5 0 0,0 9,11.5M9,2C12.86,2 16,5.13 16,9C16,14.25 9,22 9,22C9,22 2,14.25 2,9A7,7 0 0,1 9,2M15,17H18V14H20V17H23V19H20V22H18V19H15V17Z",
        "train" to "M12,2C8,2 4,2.5 4,6V15.5A3.5,3.5 0 0,0 7.5,19L6,20.5V21H8.23L10.23,19H14L16,21H18V20.5L16.5,19A3.5,3.5 0 0,0 20,15.5V6C20,2.5 16.42,2 12,2M7.5,17A1.5,1.5 0 0,1 6,15.5A1.5,1.5 0 0,1 7.5,14A1.5,1.5 0 0,1 9,15.5A1.5,1.5 0 0,1 7.5,17M11,10H6V6H11V10M13,10V6H18V10H13M16.5,17A1.5,1.5 0 0,1 15,15.5A1.5,1.5 0 0,1 16.5,14A1.5,1.5 0 0,1 18,15.5A1.5,1.5 0 0,1 16.5,17Z",
        "traffic-light" to "M12,9A2,2 0 0,1 10,7C10,5.89 10.9,5 12,5C13.11,5 14,5.89 14,7A2,2 0 0,1 12,9M12,14A2,2 0 0,1 10,12C10,10.89 10.9,10 12,10C13.11,10 14,10.89 14,12A2,2 0 0,1 12,14M12,19A2,2 0 0,1 10,17C10,15.89 10.9,15 12,15C13.11,15 14,15.89 14,17A2,2 0 0,1 12,19M20,10H17V8.86C18.72,8.41 20,6.86 20,5H17V4A1,1 0 0,0 16,3H8A1,1 0 0,0 7,4V5H4C4,6.86 5.28,8.41 7,8.86V10H4C4,11.86 5.28,13.41 7,13.86V15H4C4,16.86 5.28,18.41 7,18.86V20A1,1 0 0,0 8,21H16A1,1 0 0,0 17,20V18.86C18.72,18.41 20,16.86 20,15H17V13.86C18.72,13.41 20,11.86 20,10Z",
        "check-circle" to "M12 2C6.5 2 2 6.5 2 12S6.5 22 12 22 22 17.5 22 12 17.5 2 12 2M10 17L5 12L6.41 10.59L10 14.17L17.59 6.58L19 8L10 17Z",
        "chevron-right" to "M8.59,16.58L13.17,12L8.59,7.41L10,6L16,12L10,18L8.59,16.58Z",
    )
}
