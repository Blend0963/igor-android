package work.igor.voiture.ecrans.parler

import work.igor.theme.Matiere
import work.igor.voiture.ecrans.pleinRouge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlinx.coroutines.launch
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.styleEtiquette
import work.igor.voiture.ecrans.verreBouton
import work.igor.theme.melange
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Text
import androidx.compose.ui.unit.sp
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.LocalContexteEcoute
import work.igor.voiture.ecrans.Oeil
import work.igor.voiture.ecrans.Picto
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.relief
import work.igor.voiture.ecrans.lueur
import work.igor.voiture.ecrans.refletHaut
import work.igor.voiture.ecrans.cible
import work.igor.voiture.ecrans.parler.SpecEcouteAutoradio as S

/*
 * Croquis 170, V1 et V2b (choix de l'utilisateur, 21 décembre 2026) : « Parler à Igor » ne prend plus tout l'écran.
 * La tuile s'étire sur toute la rangée du bas (le ressort S1 du mur, un peu plus vif) ; l'écran reste derrière sa vitre
 * (posée par l'hôte, [work.igor.voiture.ecrans.Vitre]), la vitesse et la manœuvre nettes par-dessus. La zone garde
 * tout ce que faisait l'écran plein ([EcranParler]) : Envoyer, Écouter la musique, Ouvrir dans Deezer, les pièces en
 * roulant, oui ou non, « parlez plus fort », le mode dégradé, l'échec. En roulant, une ligne de réponse (trois à
 * l'arrêt) ; Arrêter toujours en bas à droite. Toucher la zone pendant l'écoute ou la réflexion annule ; pendant la
 * réponse, seul Arrêter agit. Mêmes paramètres qu'[EcranParler] : l'hôte passe de l'un à l'autre sans rien changer.
 */
@Composable
fun ZoneParler(
    etat: EtatParler, heure: String, onArreter: () -> Unit, mouvementsReduits: Boolean = false,
    fermeture: Boolean = false, onFermeture: () -> Unit = {}, modifier: Modifier = Modifier,
    onDeezer: (String) -> Unit = {}, onPiece: (GesteRoulant) -> Unit = {}, onEnvoyer: () -> Unit = {},
    musiqueJouait: Boolean = false, onMusique: () -> Unit = {},
) {
    val ctx = LocalContexteEcoute.current
    val reduits = mouvementsReduits || ctx.mouvementsReduits
    val sorte = S.sorte(etat)
    // 0 : la taille de la tuile ; 1 : toute la rangée. Mouvements réduits (et les captures) : ouverte d'un coup.
    val etire = remember { Animatable(if (reduits) 1f else 0f) }
    val opacite = remember { Animatable(if (reduits) 1f else 0f) }
    LaunchedEffect(Unit) {
        launch { opacite.animateTo(1f, tween(S.duree(S.LANCEURS_MS, reduits))) }
        if (!reduits) etire.animateTo(1f, spring(S.RESSORT_AMORTI, S.RESSORT_RAIDEUR))
    }
    // La fin : la zone rentre dans sa tuile, puis l'hôte la retire.
    LaunchedEffect(fermeture) {
        if (!fermeture) return@LaunchedEffect
        ctx.onFin(null)
        val d = S.duree(S.RETOUR_MS, reduits)
        launch { opacite.animateTo(0f, tween(d)) }
        if (!reduits) etire.animateTo(0f, tween(d)) else kotlinx.coroutines.delay(d.toLong())
        onFermeture()
    }
    val arreter = { ctx.onFin(S.motFin(sorte)); onArreter() }
    val lignes = S.lignesReponse(ctx.enRoulant)
    val repond = etat as? EtatParler.Repond
    val boutons = repond != null && (repond.deezer != null || PiecesEnRoulant.boutons(repond.pieces).isNotEmpty())
    val haut by animateDpAsState(S.hauteurZone(sorte, lignes, ctx.manoeuvreProche, boutons).dp, tween(S.duree(S.MONTE_MS, reduits)), label = "hauteur")

    BoxWithConstraints(modifier.fillMaxSize().padding(start = S.MARGE.dp, end = S.MARGE.dp, bottom = S.MARGE.dp), contentAlignment = Alignment.BottomStart) {
        val tuile = S.largeurTuile(maxWidth.value, ctx.tuiles).dp
        val forme = RoundedCornerShape(20.dp)
        val faible = (etat as? EtatParler.Ecoute)?.micro?.faible == true
        // « .c-zi » du croquis 172 : pendant l'écoute, le verre teinté de rouge (30 % puis 14 %) liseré de rouge ; pour
        // répondre, la matière en relief liserée de rouge (croquis 175). L'ambre dit « en cours » ou « je vous entends mal », le bleu la musique.
        val k = when {
            sorte == SorteZone.Echec || faible || sorte == SorteZone.Reflechit -> Couleurs.ambre
            sorte == SorteZone.Musique -> Couleurs.bleu
            else -> Couleurs.rouge
        }
        val fond = if (sorte == SorteZone.Repond) Matiere.Autoradio.bosse
            else Brush.verticalGradient(listOf(melange(k, FOND_ZONE, 0.30f), melange(k, FOND_ZONE, 0.14f)))
        val annule = S.appui(sorte) == AppuiZone.Annuler
        // Dans l'hôte, la lueur est dessinée par lui, sous les cartes ; seule (une capture), la zone la dessine elle-même.
        val halo = work.igor.voiture.ecrans.LocalHaloParler.current
        if (halo != null) {
            androidx.compose.runtime.SideEffect { halo.couleur = if (sorte == SorteZone.Repond) null else k; halo.opacite = { opacite.value }
                // La réponse sur un rang est plus haute que les lanceurs : la page lui laisse la place (croquis 175), au lieu d'être recouverte.
                val cible = S.hauteurZone(sorte, lignes, ctx.manoeuvreProche, boutons)
                // Elle suit la hauteur animée de la zone : la page remonte du même pas qu'elle.
                halo.reserve = if (sorte == SorteZone.Repond && cible == S.RANGEE_REPONSE) (haut - S.RANGEE.dp).coerceIn(0.dp, (S.RANGEE_REPONSE - S.RANGEE).dp) else 0.dp
            }
            androidx.compose.runtime.DisposableEffect(halo) { onDispose { halo.couleur = null; halo.zone = null; halo.reserve = 0.dp } }
        }
        Box(
            Modifier.width(lerp(tuile, maxWidth, etire.value.coerceAtLeast(0f))).height(haut)
                .graphicsLayer { alpha = opacite.value }
                // « .c-zi » du croquis 175 : pour répondre, le relief d'une carte, liseré de la couleur (60 %) ; sinon une
                // lueur qui monte de la zone (18 au-dessus, en cloche, sans flou), le verre teinté, son liseré (75 %) et un reflet en haut.
                .then(
                    if (sorte == SorteZone.Repond) Modifier.relief(20.dp, filet = k.copy(alpha = 0.6f))
                    else (if (halo != null) Modifier.onGloballyPositioned { halo.zone = it; halo.tic++ }
                        else Modifier.lueur(k.copy(alpha = 0.55f), 20.dp, flou = 40.dp, dy = (-18).dp, etalement = (-18).dp))
                        .clip(forme).background(fond).border(1.dp, k.copy(alpha = 0.75f), forme).padding(1.dp).refletHaut(19.dp, Color.White.copy(alpha = 0.12f)),
                )
                // Le doigt sur la zone pendant l'écoute ou la réflexion : annulé ; pendant la réponse, rien.
                .let { if (annule && !fermeture) it.clickable(interactionSource = null, indication = null, onClickLabel = "Annuler", onClick = arreter) else it },
        ) {
            // Le contenu n'apparaît qu'une fois la zone assez large (le ressort part de la tuile).
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = ((etire.value - 0.55f) / 0.45f).coerceIn(0f, 1f) }) {
                when (etat) {
                    is EtatParler.Ecoute -> RangEcoute(etat, musiqueJouait, onMusique, onEnvoyer, arreter)
                    is EtatParler.Musique -> RangMusique(etat, reduits, arreter)
                    is EtatParler.Reflechit -> RangReflechit(etat, reduits, arreter)
                    is EtatParler.Repond -> if (ctx.manoeuvreProche || S.reponseEnRang(lignes, boutons)) RangReponse(etat, arreter)
                        else BlocReponse(etat, lignes, fermeture, onDeezer, onPiece, arreter)
                    is EtatParler.Echec -> RangEchec(etat, arreter)
                }
            }
        }
    }
}

/** Le dessous du verre de la zone (« #1b1516 » du croquis) et le verre sombre de la réponse. */
private val FOND_ZONE = Color(0xFF1B1516)
/** Les rouges clairs de la zone : l'œil, les barres de la voix, l'étiquette. */
private val ROUGE_OEIL = Color(0xFFFF5A63)
private val ROUGE_ONDE = Color(0xFFFF7A82)
private val ROUGE_MOT = Color(0xFFFF9AA0)

/** La rangée : contenu à gauche (20 du bord, 16 entre deux blocs), « Arrêter » à droite (10 du bord). */
@Composable
private fun Rang(onArreter: () -> Unit, stop: Boolean = false, contenu: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        contenu()
        // « .c-zi » : 16 entre deux blocs, boutons compris.
        BoutonArreter(onArreter, Modifier.padding(start = 16.dp).height(S.STOP_H.dp), stop)
    }
}

/** « Arrêter » : le seul bouton plein de la zone, rouge, en pastille (« .c-zi .c-b.r »). [stop] : le carré de l'arrêt, pendant la réponse. */
@Composable
private fun BoutonArreter(onArreter: () -> Unit, modifier: Modifier, stop: Boolean = false) {
    Row(
        modifier.pleinRouge(32.dp).cible("Arrêter", onClick = onArreter).padding(horizontal = 27.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (stop) work.igor.voiture.ecrans.route.PictoTrace(work.igor.voiture.ecrans.route.TracesRoute.STOP, Color.White, 22.dp)
        else Picto(Icone.Fermer, Color.White, 22.dp)
        Texte("Arrêter", 18, Color.White, FontWeight.Medium, lignes = 1, modifier = Modifier.padding(start = 10.dp))
    }
}

/** Un bouton de la zone : une pastille de verre (64 de haut), le pictogramme clair. */
@Composable
private fun RowScope.Bouton(nom: String, actif: Boolean = true, serre: Boolean = false, picto: @Composable (Color) -> Unit, onClick: () -> Unit) {
    val k = if (actif) Couleurs.texte else Couleurs.sourd
    Row(
        Modifier.padding(start = 16.dp).height(S.STOP_H.dp).verreBouton(32.dp).cible(nom, actif, onClick).padding(horizontal = if (serre) 19.dp else 27.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        picto(k)
        Texte(nom, 18, k, FontWeight.Medium, lignes = 1, modifier = Modifier.padding(start = 10.dp))
    }
}

/** L'étiquette de la zone (« IGOR ÉCOUTE ») et sa ligne (22, coupée par « … »). */
@Composable
private fun RowScope.Mots(mot: String, k: Color, texte: String, couleur: Color = Couleurs.texte, taille: Int = 22, petit: String = "") {
    Column(Modifier.weight(1f).padding(start = 16.dp)) {
        Text(mot.uppercase(), maxLines = 1, softWrap = false, style = styleEtiquette(k, 11f).copy(letterSpacing = 1.76.sp))
        Texte(texte, taille, couleur, lignes = 1, modifier = Modifier.padding(top = 2.dp))
        if (petit.isNotEmpty()) Texte(petit, 12, Couleurs.sourd, lignes = 1)
    }
}

/** L'œil de la zone : l'anneau et la pupille du rouge clair ; [pupille] : sa part (18 / 38 à l'écoute, 12 / 38 pour répondre). */
@Composable
private fun OeilZone(k: Color, pupille: Float) {
    Canvas(Modifier.size(38.dp)) {
        drawCircle(k, radius = size.minDimension / 2 - 2.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx()))
        drawCircle(k, radius = size.minDimension / 2 * pupille)
    }
}

@Composable
private fun RangEcoute(e: EtatParler.Ecoute, musiqueJouait: Boolean, onMusique: () -> Unit, onEnvoyer: () -> Unit, onArreter: () -> Unit) = Rang(onArreter) {
    val m = e.micro
    val k = if (m.faible) Couleurs.ambre else ROUGE_OEIL
    // La pupille suit le niveau du micro (de 86 % à 114 % de sa taille), comme les barres.
    OeilZone(k, 18f / 38f * (0.86f + 0.28f * m.niveau.coerceIn(0f, 1f)))
    Onde(m, Modifier.padding(start = 16.dp).size(width = 52.dp, height = 34.dp))
    val petit = listOfNotNull(e.essai?.takeIf { it.isNotBlank() }?.let { "essai · $it" }, e.diagnostic?.takeIf { it.isNotBlank() }).joinToString(" · ")
    val mot = if (m.faible) Couleurs.ambre else ROUGE_MOT
    when {
        m.faible -> Mots("Igor écoute", mot, PARLEZ_PLUS_FORT, Couleurs.ambre, petit = petit)
        !e.phrase.isNullOrBlank() -> Mots("Igor écoute", mot, S.motsEcoute(e.phrase), petit = petit)
        else -> Mots("Igor écoute", mot, "Je vous écoute…", Couleurs.pale, petit = petit)
    }
    if (musiqueJouait) Bouton(ECOUTER_LA_MUSIQUE, serre = true, picto = { Picto(Icone.Musique, it, 22.dp) }, onClick = onMusique)
    Bouton(ENVOYER, ReglesParler.envoiPossible(e), serre = musiqueJouait, picto = { Picto(Icone.Navigation, it, 22.dp) }, onClick = onEnvoyer)
}

/** L'onde de la voix : sept barres qui suivent le niveau du micro (ambre si trop faible). */
@Composable
private fun Onde(m: LectureMicro, modifier: Modifier) {
    val k = if (m.faible) Couleurs.ambre else ROUGE_ONDE
    Canvas(modifier) {
        val formes = floatArrayOf(0.30f, 0.62f, 1f, 0.74f, 0.46f, 0.82f, 0.38f)
        val l = 4.dp.toPx()
        val pas = (size.width - l) / (formes.size - 1)
        val niveau = 0.3f + 0.7f * m.niveau.coerceIn(0f, 1f)
        for (i in formes.indices) {
            val h = size.height * (formes[i] * niveau).coerceIn(0.12f, 1f)
            drawRoundRect(k, Offset(i * pas, (size.height - h) / 2), Size(l, h), CornerRadius(l / 2))
        }
    }
}

@Composable
private fun RangMusique(e: EtatParler.Musique, reduits: Boolean, onArreter: () -> Unit) = Rang(onArreter) {
    DisqueMusique(40.dp, tourne = !reduits)
    Mots(if (e.cherche) "Igor cherche" else "Igor écoute la musique", Couleurs.bleu, if (e.cherche) CHERCHE_MORCEAU else ECOUTE_MORCEAU)
    if (!e.cherche) Egaliseur(e.niveau, e.tick, 120.dp, 32.dp, barres = 9, couleur = Couleurs.bleu)
}

@Composable
private fun RangReflechit(e: EtatParler.Reflechit, reduits: Boolean, onArreter: () -> Unit) = Rang(onArreter) {
    OeilZone(Couleurs.ambre, 12f / 38f)
    TroisPoints(reduits, Modifier.padding(start = 16.dp))
    Mots("Igor réfléchit", Couleurs.ambre, e.texte.ifBlank { "Je réfléchis…" }, Couleurs.pale)
}

/** Trois points ambre qui s'allument l'un après l'autre (fixes en mouvements réduits). */
@Composable
private fun TroisPoints(reduits: Boolean, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "points")
    val p = t.animateFloat(0f, 3f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "p")
    Canvas(modifier.size(width = 52.dp, height = 20.dp)) {
        val r = size.height / 2.6f
        for (i in 0 until 3) {
            val a = if (reduits) 0.8f else if (p.value.toInt() == i) 1f else 0.35f
            drawCircle(Couleurs.ambre.copy(alpha = a), r, Offset(size.width * (0.17f + i * 0.33f), size.height / 2))
        }
    }
}

@Composable
private fun RangEchec(e: EtatParler.Echec, onArreter: () -> Unit) = Rang(onArreter) {
    Picto(Icone.Alerte, Couleurs.ambre, 30.dp)
    Texte(e.texte, 20, Couleurs.ambre, lignes = 2, modifier = Modifier.weight(1f).padding(start = 16.dp))
}

/** Le dessous de la réponse : oui ou non, le mode dégradé, le morceau. */
private fun sousReponse(e: EtatParler.Repond): String = when {
    e.ouiNon -> "dites « oui » ou « non »"
    e.degrade -> MODE_DEGRADE_VOITURE
    else -> PiecesEnRoulant.ligneMusique(e.pieces) ?: ""
}

/**
 * La réponse sur une rangée (en roulant, ou à moins de 300 m d'une manœuvre) : « IGOR RÉPOND », une ligne à lire (le
 * reste est dit), « Arrêter » seul à droite. L'œil s'est refermé d'un cran.
 */
@Composable
private fun RangReponse(e: EtatParler.Repond, onArreter: () -> Unit) = Rang(onArreter, stop = true) {
    if (e.deezer != null || e.enregistree) DisqueMusique(38.dp, tourne = false) else OeilZone(ROUGE_OEIL, 12f / 38f)
    val sous = listOfNotNull(sousReponse(e).ifEmpty { null }, if (e.enregistree) "✓ $ENREGISTREE" else null).joinToString(" · ")
    Mots(if (sous.isEmpty()) "Igor répond" else "Igor répond · $sous", Couleurs.pale, e.texte, taille = 23)
}

@Composable
private fun BlocReponse(
    e: EtatParler.Repond, lignes: Int, fermeture: Boolean, onDeezer: (String) -> Unit, onPiece: (GesteRoulant) -> Unit, onArreter: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 10.dp)) {
        Row(Modifier.weight(1f).padding(end = 10.dp), verticalAlignment = Alignment.Top) {
            if (e.deezer != null || e.enregistree) DisqueMusique(38.dp, tourne = false) else OeilZone(ROUGE_OEIL, 12f / 38f)
            Column(Modifier.padding(start = 16.dp)) {
                Text("IGOR RÉPOND", maxLines = 1, softWrap = false, style = styleEtiquette(Couleurs.pale, 11f).copy(letterSpacing = 1.76.sp))
                Texte(e.texte, 23, lignes = lignes, modifier = Modifier.padding(top = 2.dp))
                val sous = sousReponse(e)
                val ligne = listOfNotNull(sous.ifEmpty { null }, if (e.enregistree) "✓ $ENREGISTREE" else null).joinToString(" · ")
                if (ligne.isNotEmpty()) Texte(ligne, 15, if (e.enregistree) Couleurs.violet else Couleurs.pale, lignes = 1, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Row(Modifier.fillMaxWidth().height(S.STOP_H.dp), verticalAlignment = Alignment.CenterVertically) {
            val boutons = PiecesEnRoulant.boutons(e.pieces)
            if (boutons.isNotEmpty() && !fermeture) RangeeEnRoulant(boutons, onPiece, Modifier.weight(1f).padding(end = 12.dp), hauteur = S.STOP_H.dp)
            else Spacer(Modifier.weight(1f))
            val deezer = e.deezer
            if (deezer != null && !fermeture) {
                Row(
                    Modifier.padding(end = 12.dp).fillMaxHeight().verreBouton(32.dp).cible(OUVRIR_DEEZER, onClick = { onDeezer(deezer) }).padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Picto(Icone.Musique, Couleurs.texte, 22.dp, Modifier.padding(end = 10.dp))
                    Texte(OUVRIR_DEEZER, 18, poids = FontWeight.Medium, lignes = 1)
                }
            }
            BoutonArreter(onArreter, Modifier.width(S.STOP_L.dp).height(S.STOP_H.dp), stop = true)
        }
    }
}
