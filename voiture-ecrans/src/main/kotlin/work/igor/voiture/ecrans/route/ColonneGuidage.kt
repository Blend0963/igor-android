package work.igor.voiture.ecrans.route

import work.igor.theme.verre
import work.igor.frise.*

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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.RAYON_CARTE
import work.igor.theme.Lettres
import work.igor.theme.Teintes
import work.igor.theme.melange
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.wrapContentHeight
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.sousVitre
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.guidage.EtatColonne
import work.igor.fleches.BarreDeVoies
import work.igor.fleches.Manoeuvre
import work.igor.fleches.ManoeuvreEnFondu
import work.igor.fleches.DistanceQuiDecompte
import work.igor.fleches.couleurDe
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

/** Les couleurs du trajet sur l'autoradio (croquis 116, les mêmes qu'Explorer : CouleursTrajet). */
object CouleursRoute {
    /** Vers la prochaine étape : le violet du guidage (croquis 172). */
    val etape = Teintes.violet
    /** Vers l'arrivée (ou le seul trajet) : la sarcelle du thème. */
    val arrivee = Teintes.sarcelle

    /** La tuile de la flèche : la couleur du trajet, un peu plus claire en haut (« .c-fl .c-t » du croquis 172). */
    fun tuile(k: Color): Brush = Brush.verticalGradient(listOf(melange(Color.White, k, 0.2f), melange(Color.Black, k, 0.07f)))
    /** L'encre de la flèche sur sa tuile. */
    val encre = Color(0xFF17122A)
}

/** La couleur du tronçon en cours : violet tant qu'une étape reste, turquoise ensuite, en fondu de 2 s au passage. */
@Composable
fun couleurTronconRoute(versEtape: Boolean): Color =
    animateColorAsState(if (versEtape) CouleursRoute.etape else CouleursRoute.arrivee, tween(2000), label = "troncon").value

/** La colonne entière. Rien n'est dessiné hors guidage (ni virage ni arrivée). */
@Composable
fun ColonneGuidage(vue: VueGuidage, modifier: Modifier = Modifier) {
    val virage = vue.virage
    if (vue.etat != EtatColonne.Arrivee && virage == null) return
    val degrade = vue.degrade != null
    val forme = RoundedCornerShape(RAYON_CARTE)
    // « .c-man » du croquis 172 : du verre, 13 en haut, 14 sur les côtés et en bas.
    Column(
        modifier.verre(RAYON_CARTE)
            .let { if (degrade) it.border(1.5.dp, Couleurs.ambre.copy(alpha = 0.7f), forme) else it }
            .padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        vue.bandeauRetour?.let { Box(Modifier.fillMaxWidth().sousVitre()) { Bandeau(it, Couleurs.vert) } }
        vue.degrade?.let { d ->
            Row(Modifier.sousVitre(), verticalAlignment = Alignment.CenterVertically) {
                Etiquette(d.etiquette, Couleurs.ambre)
                Texte(d.source, 13, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (vue.etat == EtatColonne.Arrivee) {
            Box(Modifier.fillMaxWidth().sousVitre()) { BlocArrive(vue.arrive.orEmpty()) }
        } else if (virage != null) {
            val troncon = couleurTronconRoute(vue.etape != null)
            val k = if (degrade) Couleurs.ambre else troncon
            BlocVirage(virage, k)
            if (virage.voies.isNotEmpty()) Box(Modifier.padding(top = 2.dp)) { Voies(virage.voies, k) }
        }
        val arrivee = vue.arrivee
        if (vue.etat != EtatColonne.Arrivee && virage != null && arrivee != null) {
            // Croquis 170, V2b : seule la manœuvre (virage et voies) reste nette pendant « Parler à Igor » ; le reste passe
            // sous la vitre. Croquis 172 : les quatre cases tiennent le bas de la carte ; l'étape, la note et la plaque
            // prennent la place qui reste entre les deux (rien si la carte est pleine, comme avant).
            Column(Modifier.fillMaxWidth().weight(1f).clipToBounds().sousVitre()) {
                Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    vue.etape?.let { LigneEtape(it) }
                    vue.degrade?.let { Texte(it.note, 13, Couleurs.ambre, lignes = 2) }
                    vue.plaque?.let { Plaques(it) }
                }
            }
            Box(Modifier.fillMaxWidth().sousVitre()) { GrilleArrivee(arrivee) }
        } else {
            Column(Modifier.fillMaxWidth().padding(top = 3.dp).sousVitre(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                vue.arrivee?.let { GrilleArrivee(it) }
                vue.etape?.let { LigneEtape(it) }
                vue.degrade?.let { Texte(it.note, 13, Couleurs.ambre, lignes = 2) }
            }
            Spacer(Modifier.weight(1f))
            vue.plaque?.let { Box(Modifier.fillMaxWidth().sousVitre()) { Plaques(it) } }
        }
    }
}

/** Le virage : pictogramme et distance en grand, consigne, sortie, écussons et direction, « puis … ». */
@Composable
fun BlocVirage(v: VueVirage, k: Color = CouleursRoute.arrivee) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.padding(bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            // La tuile : la manœuvre de la famille d'Igor (croquis 78), qui se trace à chaque nouvelle manœuvre et luit une fois à 50 m ;
            // la case pleine de la couleur du trajet, le dessin dans le noir d'Igor (croquis 116).
            val tuile = couleurDe(v.picto, k, CouleursRoute.etape, CouleursRoute.arrivee)
            Box(Modifier.size(58.dp).background(CouleursRoute.tuile(tuile), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                ManoeuvreEnFondu(
                    v.picto, CouleursRoute.encre, 42.dp, cle = v.picto + "|" + v.texte + "|" + v.rang + "|" + v.angle, proche = (v.metres ?: Int.MAX_VALUE) <= PROCHE_M,
                    fond = tuile, rang = v.rang, angle = v.angle, police = Barlow, plein = true,
                )
            }
            // Croquis 176 : la distance décompte au mètre entre deux trames (pas en mode dégradé, où elle est approchée).
            if (v.distance.isNotEmpty() && v.approx) Distance(v.distance, true, Modifier.padding(start = 13.dp))
            // La même clé que la flèche : deux « à droite » de suite sont deux manœuvres, chacune avec sa distance.
            else if (v.distance.isNotEmpty()) DistanceQuiDecompte(v.picto + "|" + v.texte + "|" + v.rang + "|" + v.angle, v.metres, v.distance) { Distance(it, false, Modifier.padding(start = 13.dp)) }
        }
        // Après la jonction (la vue de jonction est au milieu) : « après la sortie » en petit, puis ce qui vient.
        val (avant, consigne) = if (v.apresJonction && " · " in v.texte) v.texte.substringBefore(" · ") to v.texte.substringAfter(" · ") else "" to v.texte
        Column {
            if (avant.isNotEmpty()) Texte(avant, 14, Couleurs.pale, lignes = 1)
            // Une consigne trop longue défile jusqu'au bout et revient : jamais coupée, jamais sur deux lignes.
            Text(
                MotsColonne.majuscule(consigne), Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE), maxLines = 1, softWrap = false,
                style = TextStyle(color = Couleurs.texte, fontSize = 20.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow, lineHeight = 25.sp),
            )
            LigneDirection(v)
        }
        if (v.puis.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Le pictogramme dit par le téléphone (`virage.puisPicto`), jamais deviné d'après les mots.
                if (v.puisPicto.isNotEmpty()) Manoeuvre(v.puisPicto, Couleurs.pale, 24.dp, Modifier.padding(end = 6.dp), fond = Couleurs.carte)
                Texte(v.puis, 14, Couleurs.pale, lignes = 1)
            }
        }
    }
}

/** « 300 m », « ≈ 1,2 km » : le chiffre en grand, l'unité petite. */
@Composable
private fun Distance(d: String, approx: Boolean, modifier: Modifier = Modifier) {
    // Le texte n'est refait que si la distance change (dix lectures par seconde pendant le décompte).
    val texte = remember(d, approx) { texteDistance(d, approx) }
    Text(texte, modifier, maxLines = 1, softWrap = false, style = TextStyle(color = Couleurs.texte, fontFamily = Barlow, lineHeight = 52.sp))
}

private fun texteDistance(d: String, approx: Boolean): AnnotatedString {
    val (chiffre, unite) = coupeDistance(d)
    return buildAnnotatedString {
            if (approx) withStyle(SpanStyle(color = Couleurs.ambre, fontSize = 22.sp)) { append("≈ ") }
            // Quatre signes et plus (« 1,2 », « ≈ 420 ») : un peu plus petit, pour tenir à côté de la tuile.
            val taille = if (chiffre.length + (if (approx) 2 else 0) > 3) 40 else 50
            withStyle(SpanStyle(fontSize = taille.sp, fontWeight = FontWeight.Light, fontFamily = Lettres.rubik, letterSpacing = (-0.03f * taille).sp, fontFeatureSettings = "tnum")) { append(chiffre) }
            if (unite.isNotEmpty()) withStyle(SpanStyle(color = Couleurs.pale, fontSize = 17.sp)) { append(" $unite") }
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
    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (v.sortie.isNotEmpty()) NumeroSortie(v.sortie, v.coteSortie)
        for (n in v.numeros.take(2)) Ecusson(n)
        if (vers.isNotEmpty()) Texte(vers, 14, Couleurs.pale, lignes = 1)
    }
}

/** Le numéro de sortie : un panneau blanc à chiffres noirs, comme sur l'autoroute ; la flèche du côté de la sortie ([cote] -1 : à gauche). */
@Composable
fun NumeroSortie(n: String, cote: Int = 1) {
    Box(Modifier.clip(RoundedCornerShape(3.dp)).background(Color.White).padding(horizontal = 5.dp)) {
        Text((if (cote < 0) "⇖ " else "⇗ ") + n, maxLines = 1, style = TextStyle(color = Color(0xFF111111), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow))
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

/** À 50 m du virage, la flèche luit une fois. */
internal const val PROCHE_M = 50

/** La place de la barre des voies dans la colonne (236 dp moins ses marges de 14). */
internal val PLACE_VOIES = 208.dp

/** Les voies : une case par voie, toutes leurs flèches, celles à prendre en [k] ; la largeur suit le nombre de voies, rien n'est coupé. */
@Composable
fun Voies(voies: List<VoieFleche>, k: Color = CouleursRoute.arrivee, place: Dp = PLACE_VOIES) = BarreDeVoies(voies, place, k, police = Barlow, caseMax = CASE_COLONNE)

/**
 * La case la plus large dans la colonne : 30 dp, soit 36 de haut (croquis 172, planche C) ; cinq voies tiennent
 * dans les 208 dp de la colonne, au-delà la case rétrécit (20 dp au moins), puis les compteurs « ‹ n » / « n › ».
 */
internal val CASE_COLONNE = 30.dp

/** La grille de quatre cases : arrivée, reste, trafic, destination. */
@Composable
fun GrilleArrivee(a: VueArrivee) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Case("arrivée", Modifier.weight(1f)) { Chiffres(a.heure) }
            Case("reste", Modifier.weight(1f)) {
                val (km, u) = coupeDistance(a.reste)
                Chiffres(km, u, MotsColonne.duree(a.minutes))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Case("trafic", Modifier.weight(1f)) { Chiffres(a.trafic, couleur = if (a.fluide) Couleurs.vert else Couleurs.ambre) }
            Case("destination", Modifier.weight(1f)) { Texte(a.destination, 17, poids = FontWeight.Medium, lignes = 1) }
        }
    }
}

@Composable
private fun Case(nom: String, modifier: Modifier, contenu: @Composable () -> Unit) {
    // « .c-c4 div » du croquis 172 : un creux sombre (noir à 22 %), liseré, l'étiquette en petites capitales sourdes.
    val forme = RoundedCornerShape(11.dp)
    Column(modifier.clip(forme).background(Color.Black.copy(alpha = 0.22f)).border(1.dp, Teintes.lisere, forme).padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 7.dp)) {
        Text(nom.uppercase(), maxLines = 1, softWrap = false, style = TextStyle(color = Couleurs.sourd, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow, letterSpacing = 1.365.sp, lineHeight = 12.sp))
        contenu()
    }
}

/** « 27 km 33 min » : les chiffres, leurs unités plus petites. */
@Composable
private fun Chiffres(valeur: String, unite: String = "", suite: Pair<String, String>? = null, couleur: Color = Couleurs.texte) {
    // Les chiffres en Rubik (17), leurs unités en Barlow (12).
    val petit = SpanStyle(color = if (couleur == Couleurs.texte) Couleurs.pale else couleur, fontSize = 12.sp, fontFamily = Barlow)
    Text(
        buildAnnotatedString {
            // « +6 min » arrive d'un bloc : le chiffre en Rubik, l'unité en petit.
            val (v, u) = if (unite.isEmpty() && suite == null) coupeDistance(valeur) else valeur to unite
            append(v)
            if (u.isNotEmpty()) withStyle(petit) { append(" $u") }
            suite?.let { (v2, u2) ->
                append(" $v2")
                if (u2.isNotEmpty()) withStyle(petit) { append(" $u2") }
            }
        },
        maxLines = 1, softWrap = false, style = TextStyle(color = couleur, fontSize = 17.sp, fontFamily = Lettres.rubik, lineHeight = 20.sp),
    )
}

/** « étape Boulangerie du Marché · 18:02 » : le nom se coupe par « … » si la place manque, l'heure reste entière. */
@Composable
fun LigneEtape(e: VueEtape) {
    val style = TextStyle(color = Couleurs.texte, fontSize = 14.sp, fontFamily = Barlow)
    Row(verticalAlignment = Alignment.CenterVertically) {
        PictoRoute("flag-variant", CouleursRoute.etape, 18.dp)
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
    // La plaque de rue s'arrête à la fin du nom (retour du 18 déc. 2026, second avis) ; trop long, il se coupe d'un « … ».
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (p.rue.isNotEmpty()) {
            Box(
                Modifier.weight(1f, fill = false).clip(RoundedCornerShape(4.dp)).background(Color(0xFF1D4B9B)).padding(2.dp)
                    .border(1.5.dp, Color.White, RoundedCornerShape(3.dp)).padding(horizontal = 7.dp),
            ) {
                Text(p.rue, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow))
            }
        }
        if (p.ville.isNotEmpty()) {
            // Le texte se tient À L'INTÉRIEUR du liseré de 3 dp (marge de 3 dp en plus) : le haut des lettres n'est plus rogné.
            Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White).border(3.dp, Color(0xFFC8102E), RoundedCornerShape(4.dp)).padding(horizontal = 9.dp, vertical = 5.dp)) {
                Text(p.ville.uppercase(), maxLines = 1, style = TextStyle(color = Color(0xFF111111), fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow, letterSpacing = 0.5.sp, lineHeight = 16.sp))
            }
        }
    }
}

/** L'arrivée, tenue 8 s : le drapeau et « Vous êtes arrivé ». */
@Composable
private fun BlocArrive(texte: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(58.dp).clip(RoundedCornerShape(15.dp)).background(CouleursRoute.tuile(CouleursRoute.arrivee)), contentAlignment = Alignment.Center) {
            Manoeuvre(work.igor.commun.guidage.Pictos.ARRIVEE, CouleursRoute.encre, 42.dp, fond = CouleursRoute.arrivee, plein = true)
        }
        Column(Modifier.padding(start = 10.dp)) {
            Texte("Vous êtes arrivé", 20, poids = FontWeight.Medium, lignes = 1)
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
