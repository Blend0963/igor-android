package work.igor.voiture.ecrans.route

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min
import work.igor.commun.explorer.guidage.CouleursTrajet
import work.igor.commun.explorer.Etape
import work.igor.commun.explorer.guidage.DistanceVive
import work.igor.commun.guidage.BarreVoies
import work.igor.commun.guidage.CaseVoie
import work.igor.commun.guidage.CodeVoies
import work.igor.commun.guidage.Encre
import work.igor.commun.guidage.Pictos
import work.igor.fleches.DistanceQuiDecompte
import work.igor.fleches.DistanceTenue
import work.igor.fleches.Manoeuvre
import work.igor.fleches.ManoeuvreEnFondu
import work.igor.fleches.PAS_AUTORADIO_MS
import work.igor.fleches.peinsDessin
import work.igor.frise.*
import work.igor.theme.melange
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.Chiffre
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Nombre
import work.igor.voiture.ecrans.Textes
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.contour
import work.igor.voiture.ecrans.degradeCss
import work.igor.voiture.ecrans.gorge
import work.igor.voiture.ecrans.lettres
import work.igor.voiture.ecrans.ombreCss
import work.igor.voiture.ecrans.pleine
import work.igor.voiture.ecrans.teinte
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.VoieFleche
import work.igor.voiture.guidage.VueArrivee
import work.igor.voiture.guidage.VueEtape
import work.igor.voiture.guidage.VueGuidage
import work.igor.voiture.guidage.VuePlaque
import work.igor.voiture.guidage.VueVirage

/*
 * La colonne de guidage de l'écran Route (croquis 201) : la manœuvre sur sa tuile et sa distance, la consigne sur une
 * ligne (elle défile, jamais coupée), la sortie, les numéros de route et la direction, « puis … », les voies, puis
 * l'arrivée et les bouchons en bas. Elle ne prend qu'un état pur (`EtatGuidage.vue`) : aucun geste, aucun réseau. La rue
 * où l'on roule est au milieu, au-dessus de la frise ([PlaqueRue]) ; [rueIci] la remet dans la colonne quand le milieu
 * montre autre chose, si la place y est.
 */

/** Les couleurs du trajet sur l'autoradio (croquis 116, les mêmes qu'Explorer : CouleursTrajet). */
object CouleursRoute {
    /** Vers la prochaine étape : le violet du guidage (croquis 172). */
    val etape = teinteTrajet(CouleursTrajet.ETAPE)
    /** Vers l'arrivée (ou le seul trajet) : le turquoise pâle du tracé. */
    val arrivee = teinteTrajet(CouleursTrajet.ARRIVEE)

    private fun teinteTrajet(hex: String) = Color(0xFF000000 or hex.removePrefix("#").toLong(16))
}

/** Les deux bouts de la tuile de la flèche et de « vous » (croquis 201) : assez foncés pour que le dessin blanc s'y lise (3 pour 1 au moins). */
enum class TeinteTuile(val haut: Color, val bas: Color) {
    Arrivee(Color(0xFF36A8DC), Color(0xFF1A7AAA)), Etape(Color(0xFF9F7CE0), Color(0xFF7450B5)), Degrade(Color(0xFFCF8A26), Color(0xFF9C6212));

    companion object {
        /** Violet tant qu'une étape reste, bleu ensuite ; une manœuvre d'étape ou d'arrivée garde la sienne ; ambre sans téléphone. */
        fun de(versEtape: Boolean, degrade: Boolean, picto: String = ""): TeinteTuile = when {
            degrade -> Degrade
            Pictos.teinte(picto) == Encre.Etape -> Etape
            Pictos.teinte(picto) == Encre.Arrivee -> Arrivee
            else -> if (versEtape) Etape else Arrivee
        }
    }
}

/** Le passage du violet au bleu : 2 s, comme le tracé. */
private const val FONDU_TRAJET_MS = 2000

/** La couleur du tronçon en cours : violet tant qu'une étape reste, turquoise ensuite, en fondu de 2 s au passage. */
@Composable
fun couleurTronconRoute(versEtape: Boolean): Color =
    animateColorAsState(if (versEtape) CouleursRoute.etape else CouleursRoute.arrivee, tween(FONDU_TRAJET_MS), label = "troncon").value

/** Le dégradé de la tuile et la couleur de sa lueur, en fondu d'une couleur du trajet à l'autre. */
@Composable
internal fun couleursTuile(t: TeinteTuile): Pair<Color, Color> =
    animateColorAsState(t.haut, tween(FONDU_TRAJET_MS), label = "tuile, haut").value to animateColorAsState(t.bas, tween(FONDU_TRAJET_MS), label = "tuile, bas").value

@Composable
internal fun couleursTuile(versEtape: Boolean, degrade: Boolean): Brush = couleursTuile(TeinteTuile.de(versEtape, degrade)).let { (a, b) -> degradeCss(150f, listOf(a, b)) }

/** Ce qui fait qu'une manœuvre est la même que tout à l'heure : deux « à droite » de suite en sont deux. */
internal fun cleManoeuvre(v: VueVirage): String = v.picto + "|" + v.texte + "|" + v.rang + "|" + v.angle

internal fun distanceVive(v: VueVirage?): DistanceVive? = v?.metres?.takeIf { v.distance.isNotEmpty() && !v.approx }?.let { DistanceVive(cleManoeuvre(v), v.metresVifs ?: it.toDouble(), v.vitesse) }

/** La colonne entière. Rien n'est dessiné hors guidage (ni virage ni arrivée). [tenue] : le décompte, partagé avec le virage du milieu. */
@Composable
fun ColonneGuidage(vue: VueGuidage, modifier: Modifier = Modifier, tenue: DistanceTenue = work.igor.fleches.LocalHorlogeDecompte.current.let { h -> remember { DistanceTenue(distanceVive(vue.virage), h) } }, rueIci: Boolean = true) {
    val virage = vue.virage
    if (vue.etat != EtatColonne.Arrivee && virage == null) return
    val degrade = vue.degrade != null
    BoxWithConstraints(if (degrade) modifier.teinte(Tons.or, 22.dp) else modifier.bosse()) {
        // En 1024 × 600, la colonne pleine tient à deux points près : la marge du bas cède.
        val bas = if (maxHeight < 315.dp) 11.dp else 16.dp
        Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = bas)) {
            if (vue.etat == EtatColonne.Arrivee) BlocArrive(vue.arrive.orEmpty())
            else if (virage != null) {
                BlocVirage(virage, TeinteTuile.de(vue.etape != null, degrade, virage.picto), tenue)
                if (virage.voies.isNotEmpty()) Voies(virage.voies, modifier = Modifier.padding(top = 12.dp))
            }
            // Ce que le croquis ne montre pas, dans la place qui reste : une ligne qui n'y entre pas entière ne se montre pas.
            LignesEntieres(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)) {
                vue.degrade?.let { d -> Mot(buildAnnotatedString { withStyle(SpanStyle(color = Tons.or, fontWeight = FontWeight.Medium)) { append(MotsColonne.majuscule(d.etiquette.lowercase())) }; append(" · ${d.source}") }, 15f, Tons.gris) }
                vue.etape?.let { LigneEtape(it) }
                vue.degrade?.let { Mot(it.note, 14f, Tons.or, lignes = 2) }
                vue.plaque?.let { p -> if (rueIci || p.ville.isNotEmpty()) Plaques(if (rueIci) p else p.copy(rue = "")) }
            }
            val retour = vue.bandeauRetour
            if (retour != null) Mot(retour, 15f, Tons.vert, FontWeight.Medium, lignes = 3)
            else vue.arrivee?.let { LigneArrivee(it) }
        }
    }
}

/** Pose ses lignes l'une sous l'autre, 6 entre deux, et s'arrête avant la première qui ne tiendrait pas entière. */
@Composable
private fun LignesEntieres(modifier: Modifier, contenu: @Composable () -> Unit) = Layout(contenu, modifier) { mesurables, c ->
    val ecart = 6.dp.roundToPx()
    val places = mesurables.map { it.measure(c.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)) }
    layout(c.maxWidth, c.maxHeight) {
        var y = 0
        for (p in places) {
            if (y + p.height > c.maxHeight) break
            p.place(0, y); y += p.height + ecart
        }
    }
}

/** Le virage : la tuile et la distance en grand, la consigne, la sortie, les écussons et la direction, « puis … ». */
@Composable
internal fun BlocVirage(v: VueVirage, teinte: TeinteTuile, tenue: DistanceTenue) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // La manœuvre de la famille d'Igor (croquis 78) : elle se trace à chaque nouvelle manœuvre et luit une fois à 50 m.
        Tuile(teinte) { fond ->
            ManoeuvreEnFondu(
                v.picto, Color.White, 46.dp, cle = cleManoeuvre(v), proche = (v.metres ?: Int.MAX_VALUE) <= PROCHE_M,
                fond = fond, rang = v.rang, angle = v.angle, police = Barlow, etape = Color.White, arrivee = Color.White, plein = true,
            )
        }
        // Croquis 176 : la distance décompte au mètre entre deux trames (pas en mode dégradé, où elle est approchée).
        val m = Modifier.padding(start = 14.dp)
        if (v.distance.isNotEmpty() && v.approx) Distance(v.distance, true, m)
        else if (v.distance.isNotEmpty()) DistanceQuiDecompte(distanceVive(v), v.distance, PAS_AUTORADIO_MS, tenue) { Distance(it, false, m) }
    }
    // Une consigne trop longue défile jusqu'au bout et revient : jamais coupée, jamais sur deux lignes.
    Text(MotsColonne.majuscule(v.texte), Modifier.padding(top = 12.dp).fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE), maxLines = 1, softWrap = false, style = lettres(22f, poids = FontWeight.Medium))
    Spacer(Modifier.height(3.dp))
    LigneDirection(v)
    if (v.puis.isNotEmpty()) Row(Modifier.height(LIGNE), verticalAlignment = Alignment.CenterVertically) {
        // Le pictogramme dit par le téléphone (`virage.puisPicto`), jamais deviné d'après les mots.
        if (v.puisPicto.isNotEmpty()) Manoeuvre(v.puisPicto, Tons.gris, 19.dp, Modifier.padding(end = 6.dp), fond = Couleurs.carte)
        Mot(v.puis, 16.5f, Tons.gris)
    }
}

/** Une ligne sous la consigne. */
private val LIGNE = 20.dp

/** La tuile de 74, aux couleurs du trajet, et sa lueur dessous. */
@Composable
private fun Tuile(t: TeinteTuile, contenu: @Composable (Color) -> Unit) {
    val (haut, bas) = couleursTuile(t)
    Box(Modifier.size(74.dp).pleine(21.dp, degradeCss(150f, listOf(haut, bas)), bas.copy(alpha = 0.33f)), contentAlignment = Alignment.Center) { contenu(melange(haut, bas, 0.5f)) }
}

/** « 300 m », « ≈ 1,2 km » : le chiffre en grand (52), de largeur fixe : rien ne bouge à côté quand il descend. */
@Composable
private fun Distance(d: String, approx: Boolean, modifier: Modifier = Modifier) {
    val (chiffre, unite) = coupeDistance(d)
    Row(modifier) {
        if (approx) Mot("≈ ", 22f, Tons.or, modifier = Modifier.alignByBaseline())
        // Quatre signes et plus (« ≈ 420 ») : un peu plus petit, pour tenir à côté de la tuile.
        val taille = if (chiffre.length + (if (approx) 2 else 0) > 3) 42 else 52
        work.igor.voiture.ecrans.Chiffre(chiffre, taille, modifier = Modifier.alignByBaseline(), interligne = 1f, serre = -0.02f)
        if (unite.isNotEmpty()) Mot(unite, 22f, Tons.gris, modifier = Modifier.alignByBaseline().padding(start = 5.dp))
    }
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
    Row(Modifier.height(LIGNE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (v.sortie.isNotEmpty()) NumeroSortie(v.sortie, v.coteSortie)
        for (n in v.numeros.take(2)) Ecusson(n)
        if (vers.isNotEmpty()) Mot(vers, 16.5f, Tons.gris)
    }
}

/** Le numéro de sortie : un panneau blanc à chiffres noirs, comme sur l'autoroute ; la flèche du côté de la sortie ([cote] -1 : à gauche). */
@Composable
fun NumeroSortie(n: String, cote: Int = 1) {
    Box(Modifier.clip(RoundedCornerShape(3.dp)).background(Color.White).padding(horizontal = 5.dp)) {
        Text((if (cote < 0) "⇖ " else "⇗ ") + n, maxLines = 1, style = TextStyle(color = Color(0xFF111111), fontSize = 15.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow))
    }
}

/** Un numéro de route sur son écusson : rouge (A, N), jaune (D), vert (E), comme les panneaux français. */
@Composable
fun Ecusson(n: String) {
    val (fond, encre) = couleursEcusson(n)
    Box(Modifier.clip(RoundedCornerShape(2.dp)).background(fond).padding(horizontal = 5.dp)) {
        Text(n, maxLines = 1, style = TextStyle(color = encre, fontSize = 15.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow))
    }
}

/** Les couleurs d'un écusson (fond, encre), d'après la première lettre du numéro. */
internal fun couleursEcusson(n: String): Pair<Color, Color> = when (n.trim().firstOrNull()?.uppercaseChar()) {
    'E' -> Color(0xFF0F6B3A) to Color.White
    'D' -> Color(0xFFF4C542) to Color(0xFF111111)
    else -> Color(0xFFC8102E) to Color.White
}

/** À 50 m du virage, la flèche luit une fois. */
internal const val PROCHE_M = 50

/** Une voie (46 × 52) et l'écart qui la suit ; la place des voies dans la colonne, l'écart de la dernière compris. */
internal val CASE_COLONNE = 51.dp
private val PLACE_VOIES = 251.dp
private val HAUTEUR_VOIE = 52.dp
private val ECART_VOIES = 5.dp

/**
 * Les voies, dans leur creux : la voie à prendre sur sa plaquette claire, sa flèche en blanc ; les autres en gris. Les
 * flèches gardent le dessin de la famille d'Igor. Au-delà de quatre voies les cases rétrécissent, puis des compteurs
 * disent le reste : rien n'est coupé.
 */
@Composable
fun Voies(voies: List<VoieFleche>, modifier: Modifier = Modifier, place: Dp = PLACE_VOIES) {
    if (voies.isEmpty()) return
    val b = remember(voies, place) {
        // La case du croquis tant que les voies tiennent ; plus nombreuses, la règle commune les serre ou les compte.
        val w = minOf(place.value / voies.size, CASE_COLONNE.value).toDouble()
        if (w >= CodeVoies.MAX) BarreVoies(voies, 0, 0, 0, w, w * 1.2) else CodeVoies.barre(voies, place.value.toDouble())
    }
    val mesure = rememberTextMeasurer()
    val dit = "${voies.size} voies" + voies.mapIndexedNotNull { i, v -> if (v.conseillee) i + 1 else null }.takeIf { it.isNotEmpty() }?.let { " · voies conseillées ${it.joinToString(", ")}" }.orEmpty()
    Canvas(modifier.gorge(16.dp).padding(5.dp).size((b.largeur.toFloat() - ECART_VOIES.value).dp, HAUTEUR_VOIE).semantics { contentDescription = dit }) {
        val u = density
        val pas = b.case.toFloat() * u
        val l = pas - ECART_VOIES.toPx(); val h = size.height
        val cpt = CodeVoies.COMPTEUR.toFloat() * u
        var x = 0f
        fun compteur(t: String) {
            val m = mesure.measure(t, TextStyle(color = Tons.gris, fontSize = 13.sp, fontFamily = Barlow), softWrap = false, maxLines = 1)
            drawText(m, topLeft = Offset(x + (cpt - m.size.width) / 2f, (h - m.size.height) / 2f))
            x += cpt
        }
        if (b.avant > 0) compteur("‹ ${b.avant}")
        // La flèche se dessine dans une case de 38 × 36 (son dessin de toujours), plus petite si la voie est étroite.
        val fl = minOf(38.0, (l / u).toDouble()); val fh = 36.0
        for (voie in b.voies) {
            if (voie.conseillee) translate(x, 0f) { plaquetteVoie(Size(l, h)) }
            for ((sens, d) in CaseVoie.fleches(voie.dessus, fl, fh)) {
                val suivie = voie.conseillee && sens == voie.suivre
                // Aux trois quarts de son dessin de toujours, comme au croquis : 24 de haut.
                scale(FLECHE_VOIE, FLECHE_VOIE, Offset(x + l / 2, h / 2)) {
                    peinsDessin(d, x + (l - fl.toFloat() * u) / 2, (h - fh.toFloat() * u) / 2, u, if (suivie) Color.White else GRIS_VOIE, Color.Transparent)
                }
            }
            x += pas
        }
        if (b.apres > 0) compteur("${b.apres} ›")
    }
}

private const val FLECHE_VOIE = 0.72f
private val GRIS_VOIE = Color(0xFF77726A)
private val FOND_VOIE = degradeCss(150f, listOf(Color(0xFF4A4A4A), Color(0xFF363636)))

private fun DrawScope.plaquetteVoie(t: Size) = inset(0f, 0f, size.width - t.width, size.height - t.height) {
    val r = 11.dp.toPx().coerceAtMost(size.minDimension / 2)
    ombreCss(Color(0x88000000), r, 3.dp.toPx(), 3.dp.toPx(), 8.dp.toPx())
    drawRoundRect(FOND_VOIE, cornerRadius = CornerRadius(r))
}

/** Le bas de la colonne : l'heure et le nom de l'arrivée, les bouchons à droite. */
@Composable
private fun LigneArrivee(a: VueArrivee) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.weight(1f, fill = false)) {
            Nombre(a.heure, 27)
            Mot("arrivée" + a.destination.takeIf { it.isNotEmpty() && it != Textes.VIDE }?.let { ", $it" }.orEmpty(), 15f, Tons.gris)
        }
        Column(Modifier.padding(start = 10.dp), horizontalAlignment = Alignment.End) {
            Nombre(a.trafic, 20, couleur = if (a.fluide) Tons.vert else Tons.rougeMot)
            Mot(if (a.fluide) "trafic" else "de bouchons", 15f, Tons.gris)
        }
    }
}

/** « étape Boulangerie du Marché · 18:02 » : le nom se coupe par « … » si la place manque, l'heure reste entière. */
@Composable
private fun LigneEtape(e: VueEtape) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AuTrait(Trait.Etape, CouleursRoute.etape, 18.dp)
        Mot(e.nom, 15f, modifier = Modifier.padding(start = 7.dp).weight(1f, fill = false))
        if (e.heure.isNotEmpty()) Mot(" · ${e.heure}", 15f, Tons.gris)
    }
}

/** La plaque de rue (bleue, liserée de blanc) ; elle s'arrête à la fin du nom, un nom trop long se coupe d'un « … ». */
@Composable
fun PlaqueRue(rue: String, modifier: Modifier = Modifier) {
    Mot(rue, 15f, Color.White, FontWeight.SemiBold, modifier.clip(RoundedCornerShape(5.dp)).drawBehind { drawRect(Color(0xFF1D56B8)); contour(Color(0x99FFFFFF), 5.dp.toPx(), 1.5.dp.toPx()) }.padding(horizontal = 9.dp, vertical = 3.dp))
}

/** La plaque de rue et le panneau d'entrée de ville (blanc, liseré de rouge). */
@Composable
fun Plaques(p: VuePlaque, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (p.rue.isNotEmpty()) PlaqueRue(p.rue, Modifier.weight(1f, fill = false))
        if (p.ville.isNotEmpty()) Mot(p.ville.uppercase(), 13f, Color(0xFF111111), FontWeight.SemiBold,
            Modifier.clip(RoundedCornerShape(5.dp)).drawBehind { drawRect(Color.White); contour(Color(0xFFC8102E), 5.dp.toPx(), 2.5.dp.toPx()) }.padding(horizontal = 9.dp, vertical = 4.dp))
    }
}

/** L'arrivée, tenue 8 s : le drapeau et « Vous êtes arrivé ». */
@Composable
private fun BlocArrive(texte: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Tuile(TeinteTuile.Arrivee) { Manoeuvre(Pictos.ARRIVEE, Color.White, 46.dp, fond = it, arrivee = Color.White, plein = true) }
        Mot("Vous êtes arrivé", 22f, poids = FontWeight.Medium, modifier = Modifier.padding(start = 14.dp), lignes = 2)
    }
    if (texte.isNotEmpty()) Mot(texte, 16.5f, Tons.gris, modifier = Modifier.padding(top = 12.dp), lignes = 3)
}

/** Les petits mots de la colonne. */
internal object MotsColonne {
    fun majuscule(s: String): String = s.replaceFirstChar { it.uppercase() }

    /** 33 → (« 33 », « min ») ; 65 → (« 1 h », « 05 »). */
    fun duree(minutes: Int): Pair<String, String> = if (minutes >= 60) "${minutes / 60} h" to (minutes % 60).toString().padStart(2, '0') else "$minutes" to "min"
}
