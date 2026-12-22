package work.igor.voiture.ecrans

import work.igor.theme.fondEcran
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.voiture.EtatVoiture

/** Les touches du pavé du kilométrage. */
sealed interface ToucheKm {
    data class Chiffre(val c: String) : ToucheKm
    /** Efface le dernier chiffre. */
    data object Retour : ToucheKm
    /** Efface tout. */
    data object Vider : ToucheKm
    /** La virgule (le pavé du plein ; sans effet sur le kilométrage). */
    data object Virgule : ToucheKm
}

/** « Recaler le kilométrage » : à l'arrêt seulement, un entier de 0 à 2 000 000. Pur (RecalageKmTest). */
object ReglesRecalage {
    const val KM_MAX = 2_000_000
    private const val CHIFFRES_MAX = 7
    /** Au-dessus, la voiture roule : pas de recalage. */
    const val ARRET_MAX_KMH = 5.0

    /** Pourquoi on ne peut pas recaler maintenant ; null : on peut (vitesse lue de 5 km/h au plus, ou pas de lecture). */
    fun blocage(voiture: EtatVoiture): String? {
        val v = Regles.valeur(voiture, Pids.VITESSE) ?: return null
        return if (v > ARRET_MAX_KMH) "À l'arrêt seulement : arrêtez la voiture pour recaler le kilométrage." else null
    }

    fun horsBornes(km: Int): String? = if (km in 0..KM_MAX) null else "Le kilométrage va de 0 à ${Textes.entier(KM_MAX)} km."

    fun tape(texte: String, t: ToucheKm): String = when (t) {
        ToucheKm.Retour -> texte.dropLast(1)
        ToucheKm.Vider -> ""
        ToucheKm.Virgule -> texte
        is ToucheKm.Chiffre -> when {
            t.c.length != 1 || !t.c[0].isDigit() -> texte
            texte == "0" -> t.c
            texte.length >= CHIFFRES_MAX -> texte
            else -> texte + t.c
        }
    }

    /** Le nombre tapé, s'il est dans les bornes ; null sinon (vide compris). */
    fun valeur(texte: String): Int? = texte.toIntOrNull()?.takeIf { it in 0..KM_MAX }
}

/** Le pavé, par-dessus le carnet : la valeur à gauche avec Annuler / Recaler, les chiffres à droite (grands, pour le doigt). */
@Composable
internal fun PaveKm(v: Vue, saisie: String, actuel: Int?) {
    val km = ReglesRecalage.valeur(saisie)
    Row(Modifier.fillMaxSize().background(fondEcran(autoradio = true)).padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Carte(Modifier.weight(1f).fillMaxHeight()) {
            Titre("Recaler le kilométrage")
            Grand(if (saisie.isEmpty()) Textes.VIDE else Textes.entier(saisie.toLong()), "km", taille = 56)
            Texte(
                "Le chiffre du compteur de la voiture, en kilomètres entiers. Il remplace celui du carnet d'Igor ; ensuite, il augmente seul en roulant.",
                16, Couleurs.pale, modifier = Modifier.padding(top = 8.dp), lignes = 3,
            )
            actuel?.let { Texte("Actuellement : ${Textes.entier(it)} km", 15, Couleurs.sourd, modifier = Modifier.padding(top = 6.dp), lignes = 1) }
            if (saisie.isNotEmpty() && km == null) Texte(ReglesRecalage.horsBornes(-1)!!, 15, Couleurs.ambre, modifier = Modifier.padding(top = 6.dp), lignes = 1)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Bouton("Annuler", modifier = Modifier.weight(1f).height(CIBLE + 8.dp)) { v.etat.fermeRecalage() }
                Bouton("Recaler", k = Couleurs.vert, actif = km != null, modifier = Modifier.weight(1f).height(CIBLE + 8.dp)) {
                    km?.let { v.geste(GesteAutoradio.RecalerKm(it)) }
                }
            }
        }
        Column(Modifier.width(330.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val lignes = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
            for (l in lignes) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in l) Touche(c, Modifier.weight(1f)) { v.etat.tapeKm(ToucheKm.Chiffre(c)) }
                }
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Touche("Tout effacer", Modifier.weight(1f), petit = true) { v.etat.tapeKm(ToucheKm.Vider) }
                Touche("0", Modifier.weight(1f)) { v.etat.tapeKm(ToucheKm.Chiffre("0")) }
                Touche("Effacer", Modifier.weight(1f), petit = true) { v.etat.tapeKm(ToucheKm.Retour) }
            }
        }
    }
}

@Composable
internal fun Touche(t: String, modifier: Modifier, petit: Boolean = false, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Box(
        modifier.fillMaxHeight().clip(forme).background(Couleurs.carte2).border(1.dp, Couleurs.trait, forme).cible(t, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Texte(t, if (petit) 15 else 30, if (petit) Couleurs.pale else Couleurs.texte, if (petit) FontWeight.Normal else FontWeight.Light, lignes = 1, centre = true) }
}

/** La ligne sous le grand kilométrage : ce qui a été roulé depuis la lecture du carnet, ou le recalage qui attend. */
internal fun ligneKm(c: CarnetVu): String? = when {
    c.recalageEnAttente != null -> "recalé à ${Textes.entier(c.recalageEnAttente)} km sur l'autoradio · envoi à Igor en attente"
    c.roule > 0 -> "dont ${Textes.entier(c.roule)} km roulés depuis la lecture"
    else -> null
}
