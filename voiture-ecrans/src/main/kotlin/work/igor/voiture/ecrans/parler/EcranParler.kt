package work.igor.voiture.ecrans.parler

import work.igor.theme.fondEcran
import work.igor.theme.verre
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.commun.coeur.PieceIgor
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Oeil
import work.igor.voiture.ecrans.Picto
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible

/*
 * Croquis 68, écran 7, puis croquis 74, 2.1 « La fente » (choix de l'utilisateur, 6 décembre) : « Parler à Igor » sur
 * l'autoradio, la voix seule (aucun clavier). L'œil est une paupière : un trait rouge s'ouvre (l'ouverture), puis la
 * pupille se dilate avec la voix jusqu'au cercle pointillé du seuil (l'écoute) ; la barre « micro » reste en bas. Un
 * arc tourne pendant la réflexion ; à la réponse, l'œil se range à gauche et la phrase s'écrit en très grand. De C,
 * l'avertissement : quand la voix reste sous le seuil plus d'une seconde, le cercle (et les bords) passent à l'ambre
 * et « Je vous entends mal : parlez plus fort » s'affiche. À la fin, l'œil file en haut à gauche et cligne une fois
 * ([fermeture] → [FinParlerAutoradio]). « Arrêter » (72) toujours au même endroit. Mouvements réduits : pas
 * d'ouverture ni de vol, l'état voulu tout de suite.
 */

/** Ce que l'écran montre ; l'hôte le fait avancer (micro, envoi au site, réponse). */
sealed interface EtatParler {
    /**
     * [phrase] : ce qui a été compris jusqu'ici, s'il y a lieu (sinon rien) ; [diagnostic] : en petit sous la jauge, la
     * source ouverte et la crête brute ([EssaiMicro.diagnostic]), pour l'essai sur l'autoradio. [essai] : ce que le
     * petit modèle entend (« musique 85 % · parole 5 % »), en mode essai de « Musique entendue » ([DetectionMusique]).
     */
    data class Ecoute(val micro: LectureMicro, val phrase: String? = null, val diagnostic: String? = null, val essai: String? = null) : EtatParler
    /**
     * Igor écoute un morceau (croquis 83, 1) : le disque tourne, l'égaliseur suit [niveau] (0 à 1, mesure [tick]), l'arc
     * fait le tour des 10 s d'écoute ; [cherche] : l'extrait est parti, Igor attend le nom du morceau.
     */
    data class Musique(val cherche: Boolean = false, val niveau: Float = 0f, val tick: Int = 0) : EtatParler
    data class Reflechit(val texte: String = "") : EtatParler
    /**
     * [ouiNon] : Igor attend « oui » ou « non » (l'hôte réécoute aussitôt). [deezer] : le numéro du morceau reconnu chez
     * Deezer (déjà revalidé) : le bouton « Ouvrir dans Deezer » s'affiche, rien ne s'ouvre sans un appui. [enregistree] :
     * le site a rangé le morceau dans les musiques reconnues (croquis 101) : la puce « Enregistrée dans Reconnues » sous
     * la réponse, qui part avec elle ; rien à toucher.
     */
    /** [degrade] : répondu en mode dégradé (Mistral depuis l'autoradio, le site injoignable) : la ligne du dessous le dit. */
    /** [pieces] : les pièces d'Igor montrables en roulant (`musique`, `question` : [PiecesEnRoulant]), en grands boutons. */
    data class Repond(
        val texte: String, val ouiNon: Boolean = false, val deezer: String? = null, val enregistree: Boolean = false, val degrade: Boolean = false,
        val pieces: List<PieceIgor> = emptyList(),
    ) : EtatParler
    /** Rien entendu, site injoignable… : dit sans bloquer. */
    data class Echec(val texte: String) : EtatParler
}

/** Le bouton après une reconnaissance réussie (le texte seul : ni le logo ni les couleurs de Deezer). */
const val OUVRIR_DEEZER = "Ouvrir dans Deezer"

/** La puce sous la réponse, quand le morceau est rangé dans les musiques reconnues (croquis 101). */
const val ENREGISTREE = "Enregistrée dans Reconnues"
/** Sous une réponse du mode dégradé (le site injoignable, Mistral depuis l'autoradio). */
const val MODE_DEGRADE_VOITURE = "mode dégradé · sans la maison ni la mémoire"

/** Croquis 158 : les deux boutons de l'écoute. */
const val ENVOYER = "Envoyer"
const val ECOUTER_LA_MUSIQUE = "Écouter la musique"
/** Material Design Icons « arrow-right » (Apache 2.0). */
internal const val FLECHE_ENVOYER = "M4,11V13H16L10.5,18.5L11.92,19.92L19.84,12L11.92,4.08L10.5,5.5L16,11H4Z"

object ReglesParler {
    /** « Envoyer » ne fait rien (pâle) tant que rien n'est entendu : ni voix prise, ni texte en direct. */
    fun envoiPossible(e: EtatParler.Ecoute): Boolean = e.micro.entendu || !e.phrase.isNullOrBlank()
}

/** Ce que l'écran dit sous la phrase quand la voix est trop faible (croquis, animation C). */
const val PARLEZ_PLUS_FORT = "Je vous entends mal : parlez plus fort"

/** Le mot de l'état, dans la puce en haut. */
internal fun motEtat(e: EtatParler): String = when (e) {
    is EtatParler.Ecoute -> "écoute"
    is EtatParler.Reflechit -> "réfléchit"
    is EtatParler.Musique -> if (e.cherche) "cherche" else "musique"
    is EtatParler.Repond -> "répond"
    is EtatParler.Echec -> "pas compris"
}

/**
 * L'écran entier de la voix. [heure] : « 17:54 » ; [onArreter] : l'écoute s'arrête, rien n'est envoyé, l'écran se
 * ferme ; [mouvementsReduits] : le réglage d'accessibilité d'Android (l'hôte le lit).
 */
@Composable
fun EcranParler(
    etat: EtatParler, heure: String, onArreter: () -> Unit, mouvementsReduits: Boolean = false,
    /** La fin : l'œil file en haut à gauche et cligne une fois ; [onFermeture] une fois posé (l'écran se retire). */
    fermeture: Boolean = false, onFermeture: () -> Unit = {}, modifier: Modifier = Modifier,
    /** « Ouvrir dans Deezer » touché, avec le numéro du morceau ([EtatParler.Repond.deezer]). */
    onDeezer: (String) -> Unit = {},
    /** Un grand bouton de pièce touché ([EtatParler.Repond.pieces]). */
    onPiece: (GesteRoulant) -> Unit = {},
    /** Croquis 158 : « Envoyer » pendant l'écoute, ce qui est entendu part tout de suite. */
    onEnvoyer: () -> Unit = {},
    /** De la musique jouait à l'appui sur « Parler à Igor » : « Écouter la musique » s'affiche pendant l'écoute. */
    musiqueJouait: Boolean = false,
    onMusique: () -> Unit = {},
) {
    val faible = (etat as? EtatParler.Ecoute)?.micro?.faible == true
    Box(
        modifier.fillMaxSize().background(fondEcran(autoradio = true))
            .background(Brush.radialGradient(listOf(Couleurs.rouge.copy(alpha = 0.10f), Color.Transparent), radius = 900f)),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Oeil(20.dp)
            Texte("Parler à Igor", 17, modifier = Modifier.padding(start = 9.dp), lignes = 1)
            Box(Modifier.padding(start = 12.dp).verre(9.dp).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Texte(motEtat(etat), 14, if (faible) Couleurs.ambre else Couleurs.pale, lignes = 1)
            }
            Spacer(Modifier.weight(1f))
            Texte(heure, 26, poids = FontWeight.Light, lignes = 1)
        }
        when (etat) {
            is EtatParler.Ecoute -> Ecoute(etat, mouvementsReduits)
            is EtatParler.Reflechit -> Reflechit(etat, mouvementsReduits)
            is EtatParler.Musique -> Morceau(etat, mouvementsReduits)
            is EtatParler.Repond -> Reponse(etat.texte, when {
                etat.ouiNon -> "dites « oui » ou « non »"
                etat.degrade -> MODE_DEGRADE_VOITURE
                else -> PiecesEnRoulant.ligneMusique(etat.pieces) ?: ""
            }, Couleurs.texte, disque = etat.deezer != null || etat.enregistree, enregistree = etat.enregistree)
            is EtatParler.Echec -> Reponse(etat.texte, "touchez « Parler à Igor » pour recommencer", Couleurs.ambre)
        }
        Row(Modifier.fillMaxSize().padding(22.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.End) {
            val forme = RoundedCornerShape(14.dp)
            // Après une reconnaissance réussie : le morceau dans Deezer, d'un appui (le texte seul, les couleurs d'Igor).
            val deezer = (etat as? EtatParler.Repond)?.deezer
            val boutons = (etat as? EtatParler.Repond)?.pieces?.let { PiecesEnRoulant.boutons(it) }.orEmpty()
            if (boutons.isNotEmpty() && !fermeture) RangeeEnRoulant(boutons, onPiece, Modifier.weight(1f).padding(end = 16.dp))
            val ecoute = etat as? EtatParler.Ecoute
            if (ecoute != null && !fermeture) {
                if (musiqueJouait) Row(
                    Modifier.padding(end = 14.dp).height(72.dp).clip(forme).background(Couleurs.carte2).border(1.5.dp, Couleurs.bleu.copy(alpha = 0.55f), forme)
                        .cible(ECOUTER_LA_MUSIQUE, onClick = onMusique).padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                ) {
                    Picto(Icone.Musique, Couleurs.bleu, 22.dp, Modifier.padding(end = 10.dp))
                    Texte(ECOUTER_LA_MUSIQUE, 19, Couleurs.bleu, lignes = 1)
                }
                val pret = ReglesParler.envoiPossible(ecoute)
                val k = if (pret) Couleurs.vert else Couleurs.vert.copy(alpha = 0.4f)
                Row(
                    Modifier.weight(1f).padding(end = 14.dp).height(72.dp).clip(forme).background(Couleurs.teinte(Couleurs.vert, if (pret) 0.12f else 0.05f))
                        .border(1.5.dp, Couleurs.vert.copy(alpha = if (pret) 0.65f else 0.25f), forme).cible(ENVOYER, pret, onEnvoyer),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                ) {
                    work.igor.voiture.ecrans.route.PictoTrace(FLECHE_ENVOYER, k, 24.dp, Modifier.padding(end = 10.dp))
                    Texte(ENVOYER, 22, k, lignes = 1)
                }
            }
            if (deezer != null && !fermeture) Row(
                Modifier.padding(end = 16.dp).height(72.dp).clip(forme).background(Couleurs.carte2).border(1.5.dp, Couleurs.texte.copy(alpha = 0.55f), forme)
                    .cible(OUVRIR_DEEZER, onClick = { onDeezer(deezer) }).padding(horizontal = 26.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                Picto(Icone.Musique, Couleurs.texte, 24.dp, Modifier.padding(end = 12.dp))
                Texte(OUVRIR_DEEZER, 21, Couleurs.texte, lignes = 1)
            }
            Row(
                Modifier.height(72.dp).width(150.dp).clip(forme).background(Couleurs.teinte(Couleurs.rouge, 0.10f)).border(1.5.dp, Couleurs.rouge.copy(alpha = 0.65f), forme)
                    .cible("Arrêter", onClick = onArreter),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                Picto(Icone.Fermer, Couleurs.rouge, 22.dp, Modifier.padding(end = 8.dp))
                Texte("Arrêter", 19, Couleurs.rouge, lignes = 1)
            }
        }
        // La fin : l'œil file en haut à gauche et cligne une fois, par-dessus l'écran, qui se retire une fois l'œil posé.
        if (fermeture) {
            Box(Modifier.fillMaxSize().background(fondEcran(autoradio = true))) {
                FinParlerAutoradio(reduits = mouvementsReduits, onFini = onFermeture)
            }
        }
    }
}

@Composable
private fun Ecoute(e: EtatParler.Ecoute, reduits: Boolean) {
    val m = e.micro
    // Croquis 158 : la phrase et la barre au-dessus des trois boutons (72 de haut, à 22 du bas).
    Column(Modifier.fillMaxSize().padding(top = 62.dp, bottom = 22.dp + 72.dp + 14.dp, start = 180.dp, end = 180.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            OeilEcoutePaupiere(m, reduits, 236.dp)
        }
        when {
            m.faible -> {
                Texte(PARLEZ_PLUS_FORT, 26, Couleurs.ambre, lignes = 1, centre = true)
                Texte("ou approchez-vous du micro de l'autoradio", 15, Couleurs.pale, lignes = 1, centre = true)
            }
            // La phrase qui s'écrit pendant qu'on parle (demande 13) : deux lignes au plus, la fin toujours lisible.
            !e.phrase.isNullOrBlank() -> Texte("« ${phraseEcoute(e.phrase)} »", 24, lignes = 2, centre = true)
            else -> Texte("Je vous écoute…", 24, Couleurs.pale, lignes = 1, centre = true)
        }
        BarreMicro(m, Modifier.padding(top = 14.dp))
        if (!e.essai.isNullOrBlank()) Texte("essai · ${e.essai}", 15, Couleurs.cyan, lignes = 1, centre = true, modifier = Modifier.padding(top = 6.dp))
        if (!e.diagnostic.isNullOrBlank()) Texte(e.diagnostic, 12, Couleurs.sourd, lignes = 1, centre = true, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Ce que l'écoute garde d'une longue phrase : sa fin (environ deux lignes), au début d'un mot, après « … ». */
fun phraseEcoute(p: String, max: Int = PHRASE_ECOUTE_MAX): String {
    val t = p.trim()
    if (t.length <= max) return t
    val depart = t.length - max
    val mot = t.indexOf(' ', depart).takeIf { it in depart until depart + 20 }?.plus(1) ?: depart
    return "… " + t.substring(mot)
}

const val PHRASE_ECOUTE_MAX = 90

/** Les phrases de l'écoute d'un morceau (croquis 83). */
const val ECOUTE_MORCEAU = "J'écoute la musique…"
const val CHERCHE_MORCEAU = "Je cherche le morceau…"
/** La durée de l'écoute du morceau, pour l'arc (EcouteMusique.EXTRAIT_MS, dans commun). */
const val EXTRAIT_MS = 10_000

/** Croquis 83, 1 : le disque qui tourne, l'arc des 10 s (ou l'arc rouge de la recherche), l'égaliseur rouge dessous. */
@Composable
private fun Morceau(e: EtatParler.Musique, reduits: Boolean) {
    Column(Modifier.fillMaxSize().padding(top = 62.dp, bottom = 22.dp, start = 180.dp, end = 180.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            if (e.cherche) {
                val t = rememberInfiniteTransition(label = "recherche")
                val angle = t.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "arc")
                Canvas(Modifier.size(300.dp).graphicsLayer { rotationZ = if (reduits) 300f else angle.value }) {
                    val e2 = 4.dp.toPx()
                    drawArc(Couleurs.rouge, 0f, 70f, false, Offset(e2, e2), Size(size.width - 2 * e2, size.height - 2 * e2), style = Stroke(e2, cap = StrokeCap.Round))
                }
            } else CompteRebours(300.dp, EXTRAIT_MS, Unit, epaisseur = 3.5f)
            DisqueMusique(236.dp, tourne = !reduits)
        }
        Texte(if (e.cherche) CHERCHE_MORCEAU else ECOUTE_MORCEAU, 24, lignes = 1, centre = true)
        Egaliseur(if (e.cherche) 0f else e.niveau, e.tick, 300.dp, 40.dp, modifier = Modifier.padding(top = 14.dp))
    }
}

/** La petite barre « micro » : le niveau, le trait du seuil, et ce qu'il en est. */
@Composable
internal fun BarreMicro(m: LectureMicro, modifier: Modifier = Modifier) {
    val (mot, k) = when {
        m.faible -> "trop faible" to Couleurs.ambre
        m.niveau >= m.seuil && m.niveau > 0f -> "bon niveau" to Couleurs.vert
        else -> "" to Couleurs.pale
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Texte("micro", 14, Couleurs.pale, lignes = 1)
        Canvas(Modifier.padding(horizontal = 10.dp).width(240.dp).height(14.dp).graphicsLayer()) {
            val h = size.height
            drawRoundRect(Couleurs.trait, size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
            val w = size.width * m.niveau.coerceIn(0f, 1f)
            if (w > 0f) drawRoundRect(if (m.faible) Couleurs.ambre else if (m.niveau >= m.seuil) Couleurs.vert else Couleurs.pale, size = Size(w, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
            val x = size.width * m.seuil.coerceIn(0f, 1f)
            drawLine(Couleurs.texte, Offset(x, -3f), Offset(x, h + 3f), strokeWidth = 2.dp.toPx())
        }
        Texte(mot, 14, k, lignes = 1, modifier = Modifier.width(90.dp))
    }
}

@Composable
private fun Reflechit(e: EtatParler.Reflechit, reduits: Boolean) {
    // L'arc tourne par sa couche (lu seulement là) : rien n'est redessiné ni recomposé à chaque image.
    val t = rememberInfiniteTransition(label = "réflexion")
    val angle = t.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "arc")
    Column(Modifier.fillMaxSize().padding(top = 62.dp, bottom = 22.dp, start = 180.dp, end = 180.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(210.dp)) {
                val e2 = 5.dp.toPx()
                drawCircle(Couleurs.trait, radius = size.minDimension / 2 - e2, style = Stroke(e2))
            }
            Canvas(Modifier.size(210.dp).graphicsLayer { rotationZ = if (reduits) 300f else angle.value }) {
                val e2 = 5.dp.toPx()
                drawArc(Couleurs.rouge, 0f, 70f, false, Offset(e2, e2), Size(size.width - 2 * e2, size.height - 2 * e2), style = Stroke(e2, cap = StrokeCap.Round))
            }
            Oeil(118.dp)
        }
        Texte(e.texte.ifBlank { "Je réfléchis…" }, 24, Couleurs.pale, lignes = 2, centre = true, modifier = Modifier.padding(bottom = 40.dp))
    }
}

@Composable
private fun Reponse(texte: String, sous: String, k: Color, disque: Boolean = false, enregistree: Boolean = false) {
    Row(Modifier.fillMaxSize().padding(top = 80.dp, bottom = 110.dp, start = 40.dp, end = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        // Un morceau reconnu : le disque, arrêté (croquis 83).
        if (disque) DisqueMusique(110.dp, tourne = false) else Oeil(110.dp)
        Column(Modifier.padding(start = 34.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            // Avec la puce, une ligne de moins : la phrase et la puce tiennent au-dessus des boutons, même à 1024 × 600.
            Texte(texte, 34, k, FontWeight.Light, lignes = if (enregistree) 4 else 5)
            if (sous.isNotEmpty()) Texte(sous, 17, Couleurs.pale, modifier = Modifier.padding(top = 18.dp), lignes = 1)
            if (enregistree) PuceEnregistree(Modifier.padding(top = 18.dp))
        }
    }
}

/** « ✓ Enregistrée dans Reconnues » : le violet de la musique, sans rien à toucher (croquis 101, autoradio). */
@Composable
private fun PuceEnregistree(modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(22.dp)
    Row(
        modifier.height(44.dp).clip(forme).background(Couleurs.teinte(Couleurs.violet, 0.28f)).border(1.dp, Couleurs.violet.copy(alpha = 0.55f), forme)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Picto(Icone.Coche, Couleurs.texte, 20.dp, Modifier.padding(end = 10.dp))
        Texte(ENREGISTREE, 18, Couleurs.texte, lignes = 1)
    }
}
