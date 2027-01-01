package work.igor.voiture.ecrans

import androidx.compose.ui.graphics.Color
import work.igor.commun.theme.LueursFond
import work.igor.theme.LueurVoulue
import work.igor.voiture.ecrans.route.CouleursRoute
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.Milieu

/**
 * La couleur de la lueur du haut (croquis 201) : une seule, derrière les onglets et tout l'écran. L'ambre sans trajet et à
 * l'accélération, le bleu pour choisir, la couleur du trajet pendant le guidage (la même règle que le tracé : violet tant
 * qu'une étape reste), le rouge d'un radar ; ailleurs, celle de l'onglet. Une alerte qu'Igor dit ([rougi]) passe avant tout.
 */
object LueurAutoradio {
    fun couleur(onglet: Onglet, plus: Boolean, milieu: Milieu, colonne: EtatColonne, versEtape: Boolean, rougi: Boolean = false): Color = when {
        rougi -> Tons.rouge
        plus -> Tons.or
        else -> when (onglet) {
            Onglet.Route -> when {
                milieu is Milieu.Radar -> Tons.rouge
                milieu is Milieu.Alerte -> if (milieu.vue.icone.teinte == work.igor.commun.guidage.frise.TeinteFrise.Alerte) Tons.rouge else Tons.or
                milieu is Milieu.Itineraires -> Tons.bleu
                milieu is Milieu.Moteur -> Tons.or
                colonne == EtatColonne.Degrade -> Tons.or
                colonne == EtatColonne.Guide || colonne == EtatColonne.Arrivee -> if (versEtape) CouleursRoute.etape else CouleursRoute.arrivee
                else -> Tons.or
            }
            Onglet.Telemetrie, Onglet.Carnet -> Tons.vert
            Onglet.Diagnostic -> Tons.rouge
            Onglet.Reglages -> Tons.neutre
        }
    }

    fun voulue(c: Color) = LueurVoulue(c.copy(alpha = LueursFond.AUTORADIO), fonduMs = LueursFond.AUTORADIO_MS)
}
