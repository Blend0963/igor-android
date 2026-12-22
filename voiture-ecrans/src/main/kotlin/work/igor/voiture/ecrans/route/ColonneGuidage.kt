package work.igor.voiture.ecrans.route

import work.igor.theme.creux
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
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
import work.igor.fleches.TeintesVoies
import work.igor.fleches.peinsDessin
import work.igor.commun.guidage.CaseVoie
import work.igor.commun.guidage.CodeVoies
import work.igor.voiture.ecrans.INTERLIGNE_CSS
import work.igor.voiture.ecrans.refletHaut
import work.igor.voiture.ecrans.relief
import work.igor.voiture.ecrans.styleTexte
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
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
    fun tuile(k: Color): Brush =
        if (k == Teintes.violet) Brush.verticalGradient(listOf(Color(0xFFC6AEF7), Color(0xFFA98BE6)))
        else Brush.verticalGradient(listOf(melange(Color.White, k, 0.2f), melange(Color.Black, k, 0.07f)))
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
    // « .c-man » : un relief (croquis 175), 13 en haut, 14 sur les côtés et en bas ; guidage dégradé : du verre ambre.
    Column(
        (if (degrade) modifier.verre(RAYON_CARTE, allume = Couleurs.ambre) else modifier.relief(RAYON_CARTE))
            .padding(start = 15.dp, end = 15.dp, top = 14.dp, bottom = 15.dp),
    ) {
        // « .c-man » : rien entre les blocs que leurs propres marges (la manœuvre, 9, les voies, puis les cases en bas).
        vue.bandeauRetour?.let { Box(Modifier.fillMaxWidth().padding(bottom = 5.dp).sousVitre()) { Bandeau(it, Couleurs.vert) } }
        vue.degrade?.let { d ->
            Row(Modifier.padding(bottom = 5.dp).sousVitre(), verticalAlignment = Alignment.CenterVertically) {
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
            if (virage.voies.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Voies(virage.voies, k)
                // La rue où l'on roule : à droite des voies, sur deux lignes au plus (voir [plaqueACote]).
                plaqueACote(vue)?.let { rue ->
                    Spacer(Modifier.width(14.dp))
                    RueACote(rue, Modifier.weight(1f).sousVitre())
                }
            }
        }
        val arrivee = vue.arrivee
        if (vue.etat != EtatColonne.Arrivee && virage != null && arrivee != null) {
            // Croquis 170, V2b : seule la manœuvre (virage et voies) reste nette pendant « Parler à Igor » ; le reste passe
            // sous la vitre. Croquis 172 : les quatre cases tiennent le bas de la carte ; l'étape, la note et la plaque
            // prennent la place qui reste entre les deux (rien si la carte est pleine, comme avant).
            // Une ligne qui n'entre pas tout entière ne se montre pas : jamais de plaque ni de texte rogné à mi-hauteur.
            // Les voies ne touchent jamais les cases du dessous : 9 d'écart au moins (retour du 22 déc. 2026), pris sur les
            // marges intérieures des quatre cases.
            Spacer(Modifier.height(ECART_SOUS_VOIES))
            androidx.compose.ui.layout.Layout(
                content = {
                    vue.etape?.let { LigneEtape(it) }
                    vue.degrade?.let { Texte(it.note, 13, Couleurs.ambre, lignes = 2) }
                    // La rue déjà posée à droite des voies ne se répète pas ici : il ne reste que le panneau de ville.
                    vue.plaque?.let { p -> (if (plaqueACote(vue) != null) p.copy(rue = "") else p).takeIf { it.rue.isNotEmpty() || it.ville.isNotEmpty() }?.let { Plaques(it) } }
                },
                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds().sousVitre(),
            ) { mesurables, c ->
                val ecart = 5.dp.roundToPx()
                val places = mesurables.map { it.measure(c.copy(minWidth = 0, minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)) }
                layout(c.maxWidth, c.maxHeight) {
                    var y = 0
                    for (p in places) {
                        if (y + p.height + ecart > c.maxHeight) break
                        p.place(0, y); y += p.height + ecart
                    }
                }
            }
            Box(Modifier.fillMaxWidth().sousVitre()) { GrilleArrivee(arrivee) }
        } else {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp).sousVitre(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // La tuile : la manœuvre de la famille d'Igor (croquis 78), qui se trace à chaque nouvelle manœuvre et luit une fois à 50 m ;
            // la case pleine de la couleur du trajet (« .c-fl .c-t » : un reflet d'un trait en haut), le dessin dans le noir d'Igor.
            val tuile = couleurDe(v.picto, k, CouleursRoute.etape, CouleursRoute.arrivee)
            Box(Modifier.size(58.dp).clip(RoundedCornerShape(15.dp)).background(CouleursRoute.tuile(tuile)).refletHaut(15.dp, Color.White.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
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
        // « .c-man h4 » : 9 au-dessus, une ligne de 24, 1 dessous.
        Column(Modifier.padding(top = 9.dp)) {
            if (avant.isNotEmpty()) Texte(avant, 14, Couleurs.pale, lignes = 1)
            // Une consigne trop longue défile jusqu'au bout et revient : jamais coupée, jamais sur deux lignes.
            Text(
                MotsColonne.majuscule(consigne), Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE), maxLines = 1, softWrap = false,
                style = TextStyle(color = Couleurs.texte, fontSize = 20.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow, lineHeight = 24.sp, lineHeightStyle = INTERLIGNE_CSS),
            )
            LigneDirection(v)
        }
        if (v.puis.isNotEmpty()) {
            Row(if (v.puisPicto.isEmpty()) Modifier.height(LIGNE_MANOEUVRE) else Modifier, verticalAlignment = Alignment.CenterVertically) {
                // Le pictogramme dit par le téléphone (`virage.puisPicto`), jamais deviné d'après les mots.
                if (v.puisPicto.isNotEmpty()) Manoeuvre(v.puisPicto, Couleurs.pale, 24.dp, Modifier.padding(end = 6.dp), fond = Couleurs.carte)
                LigneManoeuvre(v.puis)
            }
        }
    }
}

/** Les lignes sous la consigne (« .c-man p » : 14 sur une ligne de 19) se serrent à 16 quand la carte est pleine, comme au croquis. */
private val LIGNE_MANOEUVRE = 16.1.dp

@Composable
private fun LigneManoeuvre(t: String) {
    Text(t, Modifier.wrapContentHeight(Alignment.Top, unbounded = true), maxLines = 1, overflow = TextOverflow.Ellipsis, style = styleTexte(14, Couleurs.pale).copy(lineHeight = 19.sp))
}

/** « 300 m », « ≈ 1,2 km » : le chiffre en grand (Rubik 50, serré de 3 %), l'unité petite à 5 du chiffre. */
@Composable
private fun Distance(d: String, approx: Boolean, modifier: Modifier = Modifier) {
    val (chiffre, unite) = coupeDistance(d)
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        if (approx) Text("≈ ", Modifier.alignByBaseline(), maxLines = 1, softWrap = false, style = TextStyle(color = Couleurs.ambre, fontSize = 22.sp, fontFamily = Barlow))
        // Quatre signes et plus (« 1,2 », « ≈ 420 ») : un peu plus petit, pour tenir à côté de la tuile.
        val taille = if (chiffre.length + (if (approx) 2 else 0) > 3) 40 else 50
        work.igor.voiture.ecrans.Chiffre(chiffre, taille, modifier = Modifier.alignByBaseline(), serre = -0.03f)
        if (unite.isNotEmpty()) Text(unite, Modifier.alignByBaseline().padding(start = 5.dp), maxLines = 1, softWrap = false, style = TextStyle(color = Couleurs.pale, fontSize = 17.sp, fontFamily = Barlow))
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
    val seul = v.sortie.isEmpty() && v.numeros.isEmpty()
    Row(Modifier.padding(top = 1.dp).then(if (seul) Modifier.height(LIGNE_MANOEUVRE) else Modifier), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (v.sortie.isNotEmpty()) NumeroSortie(v.sortie, v.coteSortie)
        for (n in v.numeros.take(2)) Ecusson(n)
        if (vers.isNotEmpty()) { if (seul) LigneManoeuvre(vers) else Texte(vers, 14, Couleurs.pale, lignes = 1) }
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

/** L'écart entre la rangée des voies (ou la manœuvre) et ce qui suit dans la colonne. */
private val ECART_SOUS_VOIES = 9.dp

/** La place de la barre des voies dans la colonne (236 dp moins ses marges de 15), plus l'écart qui suit la dernière tuile. */
internal val PLACE_VOIES = 210.dp

/**
 * Le pas d'une voie dans la colonne : une tuile de 36 × 34 et 4 d'écart (croquis 175, planche C, « .c-vo ») ; cinq voies
 * tiennent dans la colonne, au-delà la tuile rétrécit, puis les compteurs.
 */
internal val CASE_COLONNE = 40.dp
private val HAUTEUR_VOIE = 34.dp
private val ECART_VOIES = 4.dp

/**
 * Les voies (« .c-vo ») : une tuile par voie, au trait (filet `--line`, rayon 9, sans fond) ; la voie à prendre teintée
 * de [k] (fond à 20 %, filet à 60 %), sa flèche en [k]. Les flèches gardent le dessin de la famille d'Igor. La largeur
 * suit le nombre de voies, rien n'est coupé.
 */
@Composable
fun Voies(voies: List<VoieFleche>, k: Color = CouleursRoute.arrivee, place: Dp = PLACE_VOIES) {
    if (voies.isEmpty()) return
    val b = remember(voies, place) { CodeVoies.barre(voies, place.value.toDouble(), CASE_COLONNE.value.toDouble()) }
    val mesure = rememberTextMeasurer()
    val dit = "${voies.size} voies" + voies.mapIndexedNotNull { i, v -> if (v.conseillee) i + 1 else null }.takeIf { it.isNotEmpty() }?.let { " · voies conseillées ${it.joinToString(", ")}" }.orEmpty()
    Canvas(Modifier.size((b.largeur.toFloat() - ECART_VOIES.value).dp, HAUTEUR_VOIE).semantics { contentDescription = dit }) {
        val u = density
        val pas = b.case.toFloat() * u
        val l = pas - ECART_VOIES.toPx(); val h = size.height
        val cpt = CodeVoies.COMPTEUR.toFloat() * u
        val rayon = CornerRadius(minOf(9.dp.toPx(), l / 3))
        val un = 1.dp.toPx()
        var x = 0f
        fun compteur(t: String) {
            val m = mesure.measure(t, TextStyle(color = Couleurs.pale, fontSize = 12.sp, fontFamily = Barlow), softWrap = false, maxLines = 1)
            drawText(m, topLeft = Offset(x + (cpt - m.size.width) / 2f, (h - m.size.height) / 2f))
            x += cpt
        }
        if (b.avant > 0) compteur("‹ ${b.avant}")
        // La flèche garde la taille qu'elle avait dans sa tuile (les sept dixièmes d'une case de 38 × 36).
        val fl = 26.6; val fh = 25.3
        for (voie in b.voies) {
            if (voie.conseillee) drawRoundRect(k.copy(alpha = 0.2f), Offset(x, 0f), Size(l, h), rayon)
            drawRoundRect(if (voie.conseillee) k.copy(alpha = 0.6f) else Teintes.lisere, Offset(x + un / 2, un / 2), Size(l - un, h - un), CornerRadius((rayon.x - un / 2).coerceAtLeast(0f)), style = Stroke(un))
            for ((sens, d) in CaseVoie.fleches(voie.dessus, fl, fh)) {
                val suivie = voie.conseillee && sens == voie.suivre
                peinsDessin(d, x + (l - fl.toFloat() * u) / 2, (h - fh.toFloat() * u) / 2, u, if (suivie) k else TeintesVoies.SOMBRE.gris, Color.Transparent)
            }
            x += pas
        }
        if (b.apres > 0) compteur("${b.apres} ›")
    }
}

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
    // « .c-c4 div » : un fond sombre (noir à 22 %) liseré, resté tel quel au croquis 175 ; l'étiquette en petites capitales sourdes.
    val forme = RoundedCornerShape(11.dp)
    Column(modifier.clip(forme).background(Color.Black.copy(alpha = 0.22f)).border(1.dp, Teintes.lisere, forme).padding(start = 11.dp, end = 7.dp, top = 5.dp, bottom = 6.dp)) {
        Text(nom.uppercase(), maxLines = 1, softWrap = false, style = TextStyle(color = Couleurs.sourd, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow, letterSpacing = 1.365.sp, lineHeight = 13.sp))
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

/**
 * La rue où l'on roule se pose à DROITE DES VOIES quand la colonne en montre trois au plus : sous les voies, la place
 * manque sur l'autoradio (la plaque disparaissait dès qu'une rangée de voies s'affichait ; retour du 22 déc. 2026).
 * Avec quatre voies ou plus, ou sans voies, elle garde sa place d'avant, sous la manœuvre, si elle y tient.
 */
internal fun plaqueACote(vue: VueGuidage): String? =
    vue.plaque?.rue?.takeIf { it.isNotEmpty() && vue.etat != EtatColonne.Arrivee && vue.virage?.voies.orEmpty().size in 1..3 }

/**
 * La rue où l'on roule, à côté des voies : dans la matière de la colonne (« sur » en pâle et le nom en clair),
 * sans la plaque bleue, qui tranchait trop à cet endroit (retour du 22 déc. 2026). Deux lignes au plus.
 */
@Composable
fun RueACote(rue: String, modifier: Modifier = Modifier) {
    // « sur » en pâle, le nom en clair : deux lignes au plus, pas plus haut que la rangée des voies (sinon le bas de la colonne est rogné).
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = Couleurs.pale)) { append("sur ") }
            withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(rue) }
        },
        modifier, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        style = TextStyle(color = Couleurs.texte, fontSize = 12.sp, lineHeight = 14.sp, fontFamily = Barlow),
    )
}

/** La plaque de rue (bleue, liserée de blanc) ; [compacte] : à côté des voies, plus petite, sur deux lignes au plus. */
@Composable
fun PlaqueRue(rue: String, modifier: Modifier = Modifier, compacte: Boolean = false) {
    Box(
        modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF1D4B9B)).padding(2.dp)
            .border(1.5.dp, Color.White, RoundedCornerShape(3.dp)).padding(horizontal = if (compacte) 6.dp else 7.dp, vertical = if (compacte) 1.dp else 0.dp),
    ) {
        Text(rue, maxLines = if (compacte) 2 else 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            style = TextStyle(color = Color.White, fontSize = if (compacte) 12.sp else 14.sp, lineHeight = if (compacte) 13.sp else androidx.compose.ui.unit.TextUnit.Unspecified, fontWeight = FontWeight.Medium, fontFamily = Barlow,
                textAlign = if (compacte) TextAlign.Center else TextAlign.Start))
    }
}

/** La plaque de rue (bleue, liserée de blanc) et le panneau d'entrée de ville (blanc, liseré de rouge). */
@Composable
fun Plaques(p: VuePlaque) {
    // La plaque de rue s'arrête à la fin du nom (retour du 18 déc. 2026, second avis) ; trop long, il se coupe d'un « … ».
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (p.rue.isNotEmpty()) PlaqueRue(p.rue, Modifier.weight(1f, fill = false))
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
