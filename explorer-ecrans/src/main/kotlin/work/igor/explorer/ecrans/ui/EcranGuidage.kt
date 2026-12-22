package work.igor.explorer.ecrans.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.VoiesTroncon
import work.igor.commun.explorer.guidage.Bandeau
import work.igor.commun.explorer.guidage.Manoeuvres
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.explorer.guidage.ProchainDepart
import work.igor.commun.explorer.guidage.Repere
import work.igor.commun.explorer.guidage.Restant
import work.igor.explorer.ecrans.etat.ConversionGuidage
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.commun.guidage.CodeVoies
import work.igor.fleches.BarreDeVoies
import work.igor.fleches.ManoeuvreAnimee
import work.igor.fleches.couleurDe
import work.igor.commun.explorer.guidage.CouleursTrajet
import work.igor.explorer.ecrans.etat.Panneau

/*
 * Le guidage à l'écran (croquis 59, image 2 ; l'autoradio, image 12) : le virage en grand en haut, la limitation et
 * la vitesse à gauche, en bas l'heure d'arrivée, la durée, la distance, la voix, Arrêter et la barre du trajet.
 * Et, hors guidage : l'en-tête des itinéraires (image 6) et la pastille « Partir à l'heure ».
 */

/** Tout le guidage par-dessus la carte ; [large] : l'autoradio (le virage à gauche, l'arrivée à droite). */
@Composable
fun EcranGuidage(etat: ExplorerEtat, large: Boolean, haut: Modifier, bas: Modifier, boutons: @Composable (Modifier) -> Unit) {
    // En transports (croquis 122, écran 5) : leur écran, sans bandeau voiture ni vitesse.
    val enTransports by etat.guidage.transports.collectAsState()
    val trajetTransports by etat.guidage.detailTransports.collectAsState()
    if (trajetTransports != null || enTransports != null) { EcranTransports(etat, enTransports, large, haut, bas, boutons); return }
    val g = etat.guidage
    val bandeau by g.bandeau.collectAsState()
    val restant by g.restant.collectAsState()
    val message by g.message.collectAsState()
    val radar by g.radar.collectAsState()
    val parkings by g.parkings.collectAsState()
    val pause by g.pause.collectAsState()
    // Le zoom de jonction : la carte cadre dans ce que l'interface laisse voir (ZoneCarte.kt) ; les parkings se replient.
    val zoomJonction by etat.carte.zoomJonction.collectAsState()
    val o = etat.carte.obstacles
    // La barre du trajet en voiture et ses vignettes (croquis 93, BarreVignettes.kt) ; à pied et à vélo, l'ancienne barre.
    val trajet by g.vignettes.trajet.collectAsState()
    val reperes by g.reperes.collectAsState()
    // La couleur du tronçon (croquis 116) : violet tant qu'une étape reste, turquoise ensuite, en fondu au passage.
    val destination by etat.itineraires.destination.collectAsState()
    val chemin = couleurTroncon(destination?.etapes.orEmpty().isNotEmpty())
    val barreNav = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight()) {
        // Où est la barre (les marges et les boutons ci-dessous) : la frise et la vignette s'y règlent dès la première image.
        val geo = if (large) GeometrieBarre(54.dp, maxWidth - 172.dp, 28.dp) else GeometrieBarre(18.dp, maxWidth - 36.dp, barreNav + 12.dp + 24.dp)
        val frise = rememberFriseTrajet(etat, geo)
        val onPoint = touchePoint(etat, frise)
        Column(haut.widthIn(max = if (large) 330.dp else 520.dp)) {
            BandeauVirage(bandeau ?: Bandeau("timer-sand", "", "Calcul de l'itinéraire…", sorte = "attente"), Modifier.masqueLaCarte(o, "bandeau"), chemin)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.masqueLaCarte(o, "vitesse")) { VitesseEtLimite(etat) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).masqueLaCarte(o, "cartons"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Croquis 86 : la carte posée à plat sur la jonction ; la toucher rend la 3D.
                    PuceCarrefour(etat, Modifier.align(Alignment.End))
                    radar?.let { r ->
                        Carton(if (r.respecte) Couleurs.ambre else Couleurs.rouge) {
                            Picto("cctv", if (r.respecte) Couleurs.ambre else Couleurs.rouge, 22.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Texte(r.titre, Couleurs.texte, 15.sp, lignes = 1)
                                Spacer(Modifier.height(5.dp))
                                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Couleurs.trait)) {
                                    Box(Modifier.fillMaxWidth(r.barre.toFloat().coerceIn(0f, 1f)).height(4.dp).background(if (r.respecte) Couleurs.ambre else Couleurs.rouge))
                                }
                            }
                        }
                    }
                    message?.let { m -> Carton(Couleurs.bleu) { Texte(m, Couleurs.texte, 14.sp) } }
                    pause?.let { p ->
                        Carton(Couleurs.ambre, onClick = g::fermePause) {
                            Picto("coffee", Couleurs.ambre, 20.dp); Spacer(Modifier.width(8.dp)); Texte(p, Couleurs.texte, 14.sp, Modifier.weight(1f))
                        }
                    }
                    // Montrés d'eux-mêmes près de l'arrivée : repliés pendant le zoom de jonction (ils masquaient le carrefour).
                    if (parkings.isNotEmpty() && zoomJonction == null) Column(Modifier.clip(RoundedCornerShape(14.dp)).background(Couleurs.carteVoile).padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Texte("Se garer près de l'arrivée", Couleurs.pale, 13.sp, Modifier.weight(1f))
                            Box(Modifier.size(28.dp).clickable(role = Role.Button, onClick = g::fermeParkings).semantics { contentDescription = "Fermer" }, contentAlignment = Alignment.Center) {
                                Picto("close", Couleurs.sourd, 18.dp)
                            }
                        }
                        parkings.forEachIndexed { i, (pk, d) ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { etat.itineraires.versParking(i) }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Tuile("parking", Couleurs.bleu, 30.dp)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Texte(pk.nom, Couleurs.texte, 14.sp, lignes = 1)
                                    Texte("${Manoeuvres.metres(d)} de l'arrivée · ${Math.round(d / 75.0).coerceAtLeast(1)} min à pied", Couleurs.pale, 12.sp, lignes = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (large) {
            Column(Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(end = 12.dp, top = 8.dp).width(250.dp).masqueLaCarte(o, "arrivee"), horizontalAlignment = Alignment.End) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Couleurs.carteVoile).clickable(role = Role.Button) { etat.panneaux.ouvre(Panneau.GUIDAGE) }.padding(14.dp)) {
                    Arrivee(restant)
                }
                boutons(Modifier.padding(top = 14.dp))
            }
            Row(bas.fillMaxWidth().height(56.dp).masqueLaCarte(o, "bas").background(Couleurs.carte).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Oeil(26.dp)
                Spacer(Modifier.width(14.dp))
                if (trajet != null) BarreTrajetVoiture(frise, reperes, onPoint, Modifier.width(geo.largeur), chemin) else BarreDuTrajet(reperes, Modifier.weight(1f), chemin)
                Spacer(Modifier.width(14.dp))
                BoutonsDuGuidage(etat, 40.dp)
            }
        } else {
            boutons(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).masqueLaCarte(o, "boutons"))
            Column(bas.fillMaxWidth().masqueLaCarte(o, "bas").clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Couleurs.carte)
                .clickable(role = Role.Button) { etat.panneaux.ouvre(Panneau.GUIDAGE) }
                .windowInsetsPadding(WindowInsets.navigationBars).padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Arrivee(restant) }
                    BoutonsDuGuidage(etat, 48.dp)
                }
                if (trajet != null) {
                    Spacer(Modifier.height(3.dp))
                    BarreTrajetVoiture(frise, reperes, onPoint, Modifier.fillMaxWidth(), chemin)
                } else {
                    Spacer(Modifier.height(12.dp))
                    BarreDuTrajet(reperes, Modifier.fillMaxWidth(), chemin)
                }
            }
        }
        frise?.let { VignetteDuTrajet(etat, it, geo, large, onPoint) }
    }
}

/** « 18:42 arrivée · 2 h 05 · 214 km », et les bouchons. */
@Composable
private fun Arrivee(r: Restant?) {
    Row(verticalAlignment = Alignment.Bottom) {
        Texte(r?.let { Formats.heure(it.arriveeMs) } ?: "–", Couleurs.texte, 40.sp, poids = FontWeight.Light)
        Texte("  arrivée", Couleurs.pale, 13.sp, Modifier.padding(bottom = 8.dp))
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Texte(r?.let { Formats.duree(it.secondes) } ?: "", Couleurs.texte, 24.sp, poids = FontWeight.Light)
        Texte("  " + (r?.let { Formats.distance(it.metres) } ?: ""), Couleurs.pale, 14.sp, Modifier.padding(bottom = 3.dp))
    }
    r?.etape?.let { (nom, a) -> Texte("étape ${nom.ifBlank { "" }} · ${Formats.heure(a)}", Couleurs.pale, 12.sp, lignes = 1) }
    if ((r?.bouchonsMin ?: 0) > 0) Texte("+${r!!.bouchonsMin} min de bouchons", Couleurs.rouge, 13.sp)
}

/** La voix (Tout, Alertes, Muet : un appui passe au suivant) et Arrêter. */
@Composable
internal fun BoutonsDuGuidage(etat: ExplorerEtat, taille: Dp) {
    val voix by etat.voix.mode.collectAsState()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Rond(when (voix) { ModeVoix.TOUT -> "volume-high"; ModeVoix.ALERTES -> "volume-medium"; ModeVoix.MUET -> "volume-off" },
            "Voix : ${voix.nom}", if (voix == ModeVoix.MUET) Couleurs.sourd else Couleurs.texte, taille, etat.voix::suivant)
        Rond("close", "Arrêter le guidage", Couleurs.rouge, taille, etat.itineraires::arreter, fond = Couleurs.teinte(Couleurs.rouge, 0.25f))
    }
}

@Composable
private fun Rond(picto: String, nom: String, c: Color, taille: Dp, onClick: () -> Unit, fond: Color = Couleurs.carte2) =
    Box(Modifier.size(taille).clip(CircleShape).background(fond).border(1.dp, Couleurs.trait, CircleShape)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom }, contentAlignment = Alignment.Center) {
        Picto(picto, c, taille * 0.46f)
    }

/** Un carton posé sur la carte (alerte radar, message, pause), liseré de sa couleur. */
@Composable
private fun Carton(c: Color, onClick: (() -> Unit)? = null, contenu: @Composable () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().clip(forme).background(Couleurs.carteVoile).border(1.dp, c.copy(alpha = .55f), forme)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) { contenu() }
}

/** La manœuvre est-elle à 50 m ou moins ? Lu dans la distance affichée (« 40 m ») ; en kilomètres, non. */
internal fun procheDe(distance: String): Boolean {
    val t = distance.trim()
    if (!t.endsWith(" m")) return false
    return t.dropLast(2).trim().toIntOrNull()?.let { it <= 50 } ?: false
}

@Composable
private fun Tuile(picto: String, c: Color, taille: Dp) =
    Box(Modifier.size(taille).clip(RoundedCornerShape(taille / 4)).background(Couleurs.teinte(c, 0.22f)), contentAlignment = Alignment.Center) { Picto(picto, c, taille * 0.62f) }

/**
 * Le virage en grand (croquis 59, image 2) : la tuile, la distance, la rue, les panneaux, « puis … », les voies. La
 * manœuvre et les voies sont celles de la famille d'Igor (croquis 78), dans la couleur du tronçon [chemin] (croquis
 * 116 : violet vers l'étape, turquoise vers l'arrivée), comme sur l'autoradio ; l'ambre reste au calcul et à la route
 * déviée. La case de la manœuvre est pleine, de cette couleur, le dessin sombre dessus (croquis 116).
 */
@Composable
fun BandeauVirage(b: Bandeau, modifier: Modifier = Modifier, chemin: Color = Couleurs.trajetArrivee) {
    val attente = b.sorte == "attente"
    val etape = Couleurs.trajetEtape
    val arrivee = Couleurs.trajetArrivee
    val c = when { attente -> Couleurs.ambre; b.sorte == "arrive" -> arrivee; else -> couleurDe(b.picto, chemin, etape, arrivee) }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Couleurs.carte.copy(alpha = 0xF5 / 255f)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Le calcul : la case teintée, le sablier ambre ; une manœuvre : la case pleine, le dessin dans le noir d'Igor.
            val tuile = if (attente) Couleurs.teinte(c, 0.22f) else c
            Box(Modifier.size(62.dp).background(tuile, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                if (attente) Picto(b.picto, c, 40.dp)
                // Comme sur l'autoradio (croquis 78) : à chaque nouvelle manœuvre le trait se trace du pied vers la
                // pointe, et il luit une fois à 50 m. Rien en boucle, rien si Android demande des animations réduites.
                else ManoeuvreAnimee(
                    b.picto, Couleurs.fond, 44.dp, cle = b.cle.ifEmpty { b.picto + "|" + b.texte + "|" + b.rang + "|" + b.angle }, proche = procheDe(b.distance),
                    fond = tuile, rang = b.rang, angle = b.angle, police = Barlow, plein = true,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (b.distance.isNotEmpty()) Texte(b.distance, Couleurs.texte, 30.sp, poids = FontWeight.Light, lignes = 1)
                Texte(b.texte, Couleurs.texte, 18.sp, lignes = 2)
                if (b.numeros.isNotEmpty() || b.direction.isNotEmpty()) Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    b.numeros.take(3).forEach { n -> Ecusson(n); Spacer(Modifier.width(5.dp)) }
                    if (b.direction.isNotEmpty()) Texte(b.direction, Couleurs.pale, 13.sp, lignes = 1)
                }
            }
        }
        if (b.puis.isNotEmpty()) Texte(b.puis, Couleurs.sourd, 13.sp, Modifier.padding(top = 8.dp), lignes = 1)
        b.voies?.let { Voies(it, if (attente) Couleurs.ambre else c) }
    }
}

/** Un numéro de route : rouge pour l'autoroute (A), jaune pour la départementale (D), vert pour l'européenne (E). */
@Composable
private fun Ecusson(n: String) {
    val (fond, texte) = when (n.trim().firstOrNull()?.uppercaseChar()) {
        'A' -> Couleurs.rouge to Color.White
        'E' -> Couleurs.vert to Color.White
        'D' -> Color(0xFFF2C94C) to Color.Black
        else -> Color.White to Color.Black
    }
    Texte(n, texte, 12.sp, Modifier.clip(RoundedCornerShape(4.dp)).background(fond).padding(horizontal = 5.dp, vertical = 1.dp), FontWeight.Medium, lignes = 1)
}

/** Les voies : une case par voie, toutes leurs flèches, la direction à suivre dans la couleur [k] du tronçon ; la largeur suit la place, rien n'est coupé. */
@Composable
private fun Voies(v: VoiesTroncon, k: Color) {
    val voies = CodeVoies.lire(ConversionGuidage.codeVoies(v))
    if (voies.isEmpty()) return
    // L'interface est toujours sombre (croquis 119) : les voies en teintes sombres.
    BoxWithConstraints(Modifier.padding(top = 8.dp).fillMaxWidth()) { BarreDeVoies(voies, maxWidth, k, police = Barlow, teintes = work.igor.fleches.TeintesVoies.SOMBRE) }
}

/** La limitation (panneau rond, liseré rouge) et la vitesse ; la vitesse clignote en rouge au-delà. */
@Composable
private fun VitesseEtLimite(etat: ExplorerEtat) {
    val lim by etat.guidage.limitation.collectAsState()
    val v by etat.guidage.vitesseKmh.collectAsState()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        lim?.kmh?.let { k ->
            Box(Modifier.size(54.dp).clip(CircleShape).background(Color.White).border(6.dp, Couleurs.rouge, CircleShape).semantics { contentDescription = "Limitée à $k" },
                contentAlignment = Alignment.Center) { Texte("$k", Color.Black, 20.sp, poids = FontWeight.Medium) }
        }
        val trop = lim?.depassee == true
        val clignote = if (trop) rememberInfiniteTransition(label = "vitesse").animateFloat(1f, 0.35f, infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "a").value else 1f
        Column(Modifier.width(58.dp).clip(RoundedCornerShape(12.dp)).background(if (trop) Couleurs.teinte(Couleurs.rouge, 0.45f) else Couleurs.carteVoile).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Texte(v?.toString() ?: "–", if (trop) Couleurs.texte else Couleurs.texte, 22.sp, Modifier.alpha(clignote), FontWeight.Medium)
            Texte("km/h", Couleurs.pale, 11.sp)
        }
    }
}

/**
 * La barre du trajet : ici à gauche, l'arrivée à droite, les repères entre (radars, péages, carburant, pluie…). Sa
 * couleur est un échantillon du tracé (croquis 116) : [debut] (la couleur du tronçon) jusqu'à l'étape, puis turquoise,
 * les ralentis et les bouchons sur leur longueur ; l'étape cerclée de violet, l'arrivée de turquoise.
 */
@Composable
fun BarreDuTrajet(reperes: List<Repere>, modifier: Modifier = Modifier, debut: Color = Couleurs.trajetArrivee) {
    val arrivee = Couleurs.trajetArrivee
    val etape = Couleurs.trajetEtape
    val arrets = remember(reperes, debut, arrivee) { CouleursTrajet.barre(reperes, debut.enHex(), arrivee.enHex()).map { (f, c) -> f.toFloat() to hex(c) } }
    BoxWithConstraints(modifier.height(30.dp)) {
        val l = maxWidth
        Canvas(Modifier.fillMaxWidth().height(30.dp)) {
            val y = size.height / 2
            val x0 = 15.dp.toPx(); val x1 = size.width - 15.dp.toPx()
            drawLine(Brush.horizontalGradient(*arrets.toTypedArray(), startX = x0, endX = x1), Offset(x0, y), Offset(x1, y), 6.dp.toPx())
        }
        Marque("car", Couleurs.texte, Modifier.offset(x = 0.dp))
        var dernier = -1f
        reperes.forEach { r ->
            val x = (r.part.toFloat() * (l.value - 30) ).coerceIn(0f, l.value - 30)
            if (x - dernier < 26 || x > l.value - 58) return@forEach
            dernier = x
            val (p, c) = pictoRepere(r.sorte)
            Marque(p, if (r.sorte == "etape") etape else c, Modifier.offset(x = x.dp))
        }
        Marque("flag-checkered", arrivee, Modifier.offset(x = l - 30.dp))
    }
}

@Composable
internal fun Marque(picto: String, c: Color, modifier: Modifier) =
    Box(modifier.size(30.dp).clip(CircleShape).background(Couleurs.carte2).border(1.5.dp, c.copy(alpha = .8f), CircleShape), contentAlignment = Alignment.Center) {
        Picto(picto, c, 17.dp)
    }

internal fun pictoRepere(sorte: String): Pair<String, Color> = when (sorte) {
    "radar" -> "speedometer" to Couleurs.ambre
    "bouchon" -> "car-brake-alert" to Couleurs.rouge
    "ralenti" -> "car-brake-alert" to Couleurs.ambre
    "carburant" -> "gas-station" to Couleurs.vert
    "peage" -> "boom-gate" to Couleurs.violet
    "meteo" -> "weather-pouring" to Couleurs.cyan
    "ferry" -> "ferry" to Couleurs.bleu
    "zfe" -> "alert" to Couleurs.ambre
    "etape" -> "flag-variant" to Couleurs.ambre
    else -> "map-marker" to Teinte.SOMBRE.pale
}

/** L'en-tête des itinéraires (croquis 59, image 6) : « De votre position → Pontoise, place du Grand Martroy ». */
@Composable
fun EnTeteItineraires(etat: ExplorerEtat, modifier: Modifier = Modifier) {
    val d by etat.itineraires.destination.collectAsState()
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Couleurs.carteVoile).padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { etat.retour() }.semantics { contentDescription = "Retour" },
            contentAlignment = Alignment.Center) { Picto("close", Couleurs.pale, 20.dp) }
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Texte("De votre position", Couleurs.pale, 13.sp, lignes = 1)
            Texte("→ " + (d?.nom ?: ""), Couleurs.texte, 17.sp, lignes = 1)
        }
    }
}

/** La pastille « Partir à l'heure » (gps-leave-on-time.js) : le rendez-vous, quand partir, Y aller. */
@Composable
fun PastilleDepart(d: ProchainDepart, maintenant: Long, onYAller: () -> Unit, onFerme: () -> Unit, modifier: Modifier = Modifier) {
    val urgent = d.urgent(maintenant)
    val c = if (urgent) Couleurs.rouge else Couleurs.ambre
    val forme = RoundedCornerShape(16.dp)
    Row(modifier.fillMaxWidth().clip(forme).background(Couleurs.carteVoile).border(1.dp, c.copy(alpha = .6f), forme).padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Tuile("calendar-clock", c, 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Texte(d.titre { Formats.heure(it) }, Couleurs.texte, 15.sp, lignes = 1)
            Texte(d.detail(maintenant) { Formats.heure(it) }, c, 13.sp, lignes = 2)
        }
        Texte("Y aller", Couleurs.fond, 14.sp, Modifier.clip(RoundedCornerShape(12.dp)).background(c).clickable(role = Role.Button, onClick = onYAller)
            .padding(horizontal = 12.dp, vertical = 7.dp), FontWeight.Medium)
        Box(Modifier.size(36.dp).clickable(role = Role.Button, onClick = onFerme).semantics { contentDescription = "Fermer" }, contentAlignment = Alignment.Center) {
            Picto("close", Couleurs.sourd, 18.dp)
        }
    }
}
