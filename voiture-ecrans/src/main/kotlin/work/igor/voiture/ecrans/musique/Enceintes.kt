package work.igor.voiture.ecrans.musique

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import work.igor.theme.animationsReduites
import work.igor.theme.creux
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.relief
import work.igor.voiture.ecrans.touche
import work.igor.voiture.musique.ClientPartout
import work.igor.voiture.musique.EnceintePartout
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.GenreEnceinte
import work.igor.voiture.musique.ReglesPartout
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.VuePartout
import work.igor.voiture.musique.aDire

internal fun traitDe(g: GenreEnceinte): Trait = when (g) { GenreEnceinte.Telephone -> Trait.Mobile; GenreEnceinte.Voiture -> Trait.Voiture; GenreEnceinte.Pc -> Trait.Pc; GenreEnceinte.Maison -> Trait.Enceinte }

/** Les enceintes d'Igor, le temps que leur page est ouverte (croquis 239, planche 4) : un appui déplace la musique. */
class EtatEnceintes {
    var vue by mutableStateOf<VuePartout?>(null)
    var image by mutableStateOf<ImageBitmap?>(null)
    /** Là où la musique est en train d'aller. */
    var vers by mutableStateOf<GenreEnceinte?>(null)
    /** Pourquoi elle n'y est pas allée : écrit sur la case. */
    var refus by mutableStateOf<Pair<GenreEnceinte, String>?>(null)
    /** Pourquoi les enceintes ne sont pas là. */
    var panne by mutableStateOf<String?>(null)
    private var imageDe: String? = null

    suspend fun lit(c: ClientPartout) {
        when (val r = c.vue()) {
            // Une lecture manquée ne vide pas l'écran.
            is ReponseMusique.Refus -> if (vue == null) panne = r.phrase
            is ReponseMusique.Ok -> {
                vue = r.valeur; panne = null
                val j = r.valeur.joue
                val cle = j?.pochette?.let { "${j.cle} $it" }
                if (cle == imageDe) return
                val o = if (cle != null) c.pochette(j) else null
                image = o?.let { imageMusique(it, 300) }
                imageDe = cle.takeIf { image != null || cle == null }
            }
        }
    }

    /** Un déplacement à la fois. */
    suspend fun deplace(c: ClientPartout, e: EnceintePartout) {
        if (vers != null) return
        refus = null; vers = e.genre
        try {
            // En pause, elle le reste ailleurs ; « Continuer ici » veut l'entendre.
            val joue = vue?.joue
            when (val r = c.deplace(e.cle, joue?.cle, lecture = e.ici || joue?.etat == EtatLecture.Lecture)) {
                is ReponseMusique.Refus -> refus = r.aDire?.let { e.genre to it }
                is ReponseMusique.Ok -> lit(c)
            }
        } finally { vers = null }
    }

    /** Sous le nom ; le vrai dit une mauvaise nouvelle. */
    fun sous(e: EnceintePartout): Pair<String, Boolean> {
        val joue = vue?.joue
        return when {
            vers == e.genre -> "Passage en cours" to false
            refus?.first == e.genre -> refus!!.second to true
            joue?.genre == e.genre -> (if (e.etat == EtatLecture.Lecture) "En lecture" else "En pause") to false
            e.ici && joue != null -> "Continuer ici" to false
            !e.present -> "En veille" to false
            else -> "" to false
        }
    }
}

/** Quatre grandes cases, sans volume ; celle qui a la musique est en creux, avec sa pochette. */
@Composable
internal fun Enceintes(e: EtatEnceintes, onIci: () -> Unit, onVers: (EnceintePartout) -> Unit) {
    val v = e.vue
    if (v == null || v.enceintes.isEmpty()) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { Mot(e.panne ?: if (v == null) "Chargement" else "Aucune enceinte", 26f, if (e.panne != null) Tons.or else Tons.gris, lignes = 2, centre = true, modifier = Modifier.padding(horizontal = 120.dp)) }
        return
    }
    Row(Modifier.fillMaxSize().padding(start = 64.dp, end = 64.dp, top = 150.dp, bottom = 60.dp), Arrangement.spacedBy(26.dp)) {
        for (x in ReglesPartout.quatre(v)) {
            val la = v.joue?.genre == x.genre
            val (sous, mauvais) = e.sous(x)
            val geste = when { !la -> Modifier.touche("Déplacer la musique : ${x.nom}", actif = e.vers == null) { onVers(x) }; x.ici -> Modifier.touche("Voir la lecture", onClick = onIci); else -> Modifier }
            Column(
                Modifier.weight(1f).fillMaxHeight().then(if (la) Modifier.creux(34.dp) else Modifier.relief(34.dp)).semantics { selected = la }.then(geste).padding(horizontal = 14.dp),
                Arrangement.Center, Alignment.CenterHorizontally,
            ) {
                if (la) Pochette(e.image, Trait.Note, Modifier.size(150.dp), 30.dp)
                else Box(Modifier.size(150.dp).creux(75.dp).attente(e.vers == x.genre), Alignment.Center) { AuTrait(traitDe(x.genre), if (x.present) Tons.texte else Tons.gris, 64.dp, epais = 1.7f) }
                Mot(x.nom, 25f, modifier = Modifier.padding(top = 20.dp), centre = true)
                // Une place réservée : le nom ne bouge pas quand le mot arrive.
                Box(Modifier.padding(top = 6.dp).heightIn(min = 72.dp), Alignment.TopCenter) { if (sous.isNotEmpty()) Mot(sous, 19f, if (mauvais) Tons.or else Color(0xFFA9A398), lignes = 3, centre = true) }
            }
        }
    }
}

/** Un arc violet qui tourne autour de la case ; immobile quand les animations sont réduites. */
@Composable
private fun Modifier.attente(oui: Boolean): Modifier {
    if (!oui) return this
    val tour = if (animationsReduites()) null else rememberInfiniteTransition(label = "attente").animateFloat(0f, 360f, infiniteRepeatable(tween(1_400, easing = LinearEasing)), label = "tour")
    return drawBehind {
        val t = 5.dp.toPx()
        drawArc(VIOLET_CLAIR, (tour?.value ?: 0f) - 90f, 110f, false, Offset(t / 2, t / 2), Size(size.width - t, size.height - t), style = Stroke(t, cap = StrokeCap.Round))
    }
}
