package work.igor.voiture.ecrans.parler

import work.igor.voiture.ecrans.relief
import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Oeil

/*
 * Le bandeau de la dictée (demande 13), partagé par le fil et les notes du téléphone : l'œil d'Igor en petit, l'onde de
 * la voix ([CourbeVoix]), le texte qui s'écrit pendant qu'on parle (la partie confirmée en clair, le reste encore
 * provisoire en pâle), et deux boutons, « Fini » et « Annuler ». Il prend la place de la rangée de saisie pendant la
 * dictée. Palette d'Igor, Barlow ; mouvements réduits : l'onde reste posée.
 */

/** Ce qui est dit dans le bandeau avant le premier mot. */
const val DICTEE_ATTENTE = "Je vous écoute… Touchez « Fini » quand vous avez terminé."
/** Pendant que le texte final arrive. */
const val DICTEE_TRANSCRIT = "Je transcris…"

/**
 * [niveau] : celui du micro (0 à 1) ; [texte] : tout ce qui est entendu ; [sur] : la partie déjà confirmée (préfixe) ;
 * [transcrit] : la parole est finie, le texte final arrive (« Fini » ne répond plus) ; [reduit] : mouvements réduits.
 */
@Composable
fun BandeauDictee(
    niveau: Float, texte: String, sur: String, transcrit: Boolean,
    onFini: () -> Unit, onAnnuler: () -> Unit, modifier: Modifier = Modifier, reduit: Boolean = false,
) {
    val forme = RoundedCornerShape(18.dp)
    Column(
        modifier.fillMaxWidth().relief(18.dp)
            .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Oeil(26.dp)
            Spacer(Modifier.width(12.dp))
            BoxWithConstraints(Modifier.weight(1f).height(30.dp), contentAlignment = Alignment.CenterStart) {
                // Pendant la transcription, l'onde se calme (le micro est fermé).
                CourbeVoix(if (transcrit) 0f else niveau, maxWidth, 30.dp, figee = reduit && !transcrit)
            }
        }
        TexteDicte(texte, sur, transcrit, Modifier.padding(top = 8.dp, bottom = 10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            BoutonDictee("Annuler", principal = false, actif = true, onClick = onAnnuler)
            Spacer(Modifier.width(8.dp))
            BoutonDictee("Fini", principal = true, actif = !transcrit, onClick = onFini)
        }
    }
}

/** Le texte : la partie confirmée en clair, le reste en pâle ; rien encore, l'invitation à parler. Quatre lignes au plus. */
@Composable
private fun TexteDicte(texte: String, sur: String, transcrit: Boolean, modifier: Modifier) {
    val style = TextStyle(fontFamily = Barlow, fontSize = 17.sp, lineHeight = 22.sp, color = Couleurs.pale)
    val m = modifier.fillMaxWidth().heightIn(min = 22.dp).semantics { liveRegion = LiveRegionMode.Polite }
    if (texte.isBlank()) {
        Text(if (transcrit) DICTEE_TRANSCRIT else DICTEE_ATTENTE, m, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
        return
    }
    val (debut, clair, reste) = finDicte(texte, sur)
    val t = buildAnnotatedString {
        if (debut) append("… ")
        withStyle(SpanStyle(color = Couleurs.texte)) { append(clair) }
        append(reste)
    }
    Text(t, m, style = style, maxLines = 4, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun BoutonDictee(nom: String, principal: Boolean, actif: Boolean, onClick: () -> Unit) {
    val forme = RoundedCornerShape(20.dp)
    val fond = if (principal) (if (actif) Couleurs.texte else Couleurs.carte2) else Color.Transparent
    val encre = if (principal) (if (actif) Couleurs.fond else Couleurs.sourd) else Couleurs.pale
    Box(
        Modifier.heightIn(min = 44.dp).then(if (principal) Modifier.relief(20.dp, fond = SolidColor(fond), plein = true) else Modifier.relief(20.dp))
            .clickable(enabled = actif, role = Role.Button, onClickLabel = nom, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(nom, style = TextStyle(fontFamily = Barlow, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = encre), maxLines = 1)
    }
}

/** Ce qu'on garde d'une longue dictée à l'écran. */
const val DICTEE_MONTREE = 150

/**
 * Le texte montré : la fin seulement s'il est long (on lit toujours ce qui vient d'être dit) ; rend (coupé au début,
 * partie confirmée, partie provisoire).
 */
fun finDicte(texte: String, sur: String): Triple<Boolean, String, String> {
    val k = if (texte.startsWith(sur)) sur.length else 0
    if (texte.length <= DICTEE_MONTREE) return Triple(false, texte.substring(0, k), texte.substring(k))
    val depart = texte.length - DICTEE_MONTREE
    // Au début d'un mot, si possible.
    val mot = texte.indexOf(' ', depart).takeIf { it in depart until depart + 30 }?.plus(1) ?: depart
    return Triple(true, if (k > mot) texte.substring(mot, k) else "", texte.substring(maxOf(mot, k)))
}
