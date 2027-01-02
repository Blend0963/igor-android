package work.igor.voiture.ecrans.route

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.theme.Lettres
import work.igor.voiture.EtatLiaison
import work.igor.voiture.EtatVoiture
import work.igor.voiture.conduite.Conseil
import work.igor.voiture.conduite.ConsoInstant
import work.igor.voiture.conduite.Consommation
import work.igor.voiture.conduite.Engage
import work.igor.voiture.conduite.Sens
import work.igor.voiture.conduite.UniteConso
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Cadran
import work.igor.voiture.ecrans.Chiffre
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Nombre
import work.igor.voiture.ecrans.Pan
import work.igor.voiture.ecrans.Pids
import work.igor.voiture.ecrans.Regles
import work.igor.voiture.ecrans.Textes
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.gorge
import work.igor.voiture.ecrans.teinte
import work.igor.voiture.ecrans.touche

/*
 * La carte de la vitesse de l'écran Route : ce qu'elle dit vient de [CarteVitesseRegles] ; l'eau et la batterie sont dans
 * la tête ([CarteVitesseRegles.motBandeau]), le régime en chiffres dans la Télémétrie.
 */

/** Ce que la carte montre ; [CarteVitesseRegles.vue] le fait à partir de l'état de la voiture. */
data class VitesseVue(
    val liaison: EtatLiaison,
    val vitesseKmh: Double?,
    /** La limite de la route (trame du guidage), ou null : pas de panneau. */
    val limite: Int?,
    val regime: Double?,
    val rapport: Engage,
    val conseil: Conseil?,
    val conso: ConsoInstant?,
    /** La moyenne du trajet en L/100. */
    val moyenne: Double?,
    /** Liaison coupée : ce que dit l'adaptateur. */
    val message: String? = null,
    /** La moyenne vient des litres lus sur la voiture. */
    val moyenneReelle: Boolean = true,
)

object CarteVitesseRegles {
    /** La vue de la carte : les mesures seulement en lecture (comme ailleurs), le reste calculé par la conduite. */
    fun vue(e: EtatVoiture, limite: Int?, rapport: Engage, conseil: Conseil?, conso: ConsoInstant?, moyenne: Double?, moyenneReelle: Boolean = true): VitesseVue {
        val lecture = Regles.enLecture(e)
        return VitesseVue(
            e.liaison, Regles.valeur(e, Pids.VITESSE), limite, Regles.valeur(e, Pids.REGIME),
            if (lecture) rapport else Engage.Inconnu, conseil.takeIf { lecture }, conso.takeIf { lecture }, moyenne, e.message, moyenneReelle,
        )
    }

    /** Au-dessus de la limite : la vitesse en rouge. */
    fun depasse(v: VitesseVue): Boolean = v.vitesseKmh != null && v.limite != null && v.vitesseKmh.toInt() > v.limite

    /** Ce que dit la case du rapport : « 4 » et « e », « N », « — ». */
    fun rapport(e: Engage): Pair<String, String> = when (e) {
        is Engage.Rapport -> e.n.toString() to (if (e.n == 1) "re" else "e")
        Engage.PointMort -> "N" to ""
        Engage.Inconnu -> Textes.VIDE to ""
    }

    /** La couleur du conseil (et du liseré de la case) : ambre pour monter, rouge pour rétrograder. */
    fun couleur(c: Conseil?): Color? = when (c?.sens) { Sens.Monter -> Couleurs.ambre; Sens.Descendre -> Couleurs.rouge; null -> null }

    /**
     * Ce qui part dans le bandeau, à ajouter après le nom de la voiture : « eau 88 °C · 14,1 V » ; vide sans mesure.
     * (Les températures et la tension ont quitté la carte de vitesse.)
     */
    fun motBandeau(e: EtatVoiture): String {
        val eau = Regles.valeur(e, Pids.EAU)?.let { "eau ${Textes.nombre(it)} °C" }
        val volts = Regles.tension(e)?.let { "${Textes.nombre(it, 1)} V" }
        return listOfNotNull(eau, volts).joinToString(Regles.SEPARATEUR)
    }
}

/** La hauteur de la carte. */
val HAUTEUR_VITESSE = 206.dp

/**
 * La carte (croquis 201) : le cadran du régime avec la vitesse au milieu, et à droite la limite, le rapport, puis la
 * consommation (ou le conseil de passage quand il y en a un). Lecture arrêtée : le geste pour repartir.
 */
@Composable
internal fun CarteVitesse(v: VitesseVue, modifier: Modifier = Modifier, onBord: () -> Unit = {}, onDemarrer: () -> Unit = {}) {
    Row(modifier.height(HAUTEUR_VITESSE).bosse().padding(14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val pave = Regles.pavesRegime(v.regime ?: 0.0)
        Cadran(84.dp, 15.dp, v.regime?.let { (it / REGIME_PLEIN).toFloat() }, if (pave > 12) Tons.rouge else if (pave > 9) Tons.or else Tons.vert) {
            Chiffre(Textes.nombre(v.vitesseKmh), 52, if (CarteVitesseRegles.depasse(v)) Tons.rougeMot else Tons.texte)
            Mot("km/h", 15f, Tons.gris)
        }
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            if (v.liaison == EtatLiaison.Arret) {
                Column(Modifier.fillMaxWidth().teinte(Tons.or).touche("Démarrer la lecture", onClick = onDemarrer).padding(horizontal = 4.dp, vertical = 18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                    AuTrait(Trait.Auto, Tons.or); Mot("Démarrer la lecture", 15f, Tons.or, FontWeight.Medium, lignes = 2, centre = true)
                }
                return@Column
            }
            if (v.limite != null) Pan(v.limite.toString())
            else Box(Modifier.size(62.dp).gorge(20.dp), Alignment.Center) { AuTrait(Trait.Auto, Tons.texte) }
            val rapport = CarteVitesseRegles.rapport(v.rapport).first
            val k = CarteVitesseRegles.couleur(v.conseil)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Nombre(rapport, 27, couleur = k ?: Tons.texte)
                Mot("rapport", 15f, Tons.gris)
            }
            when {
                v.liaison == EtatLiaison.Coupee && !v.message.isNullOrBlank() -> Mot(v.message, 13f, Tons.or, lignes = 3, centre = true)
                v.conseil != null && k != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Pictogramme(if (v.conseil.sens == Sens.Monter) Traces.MONTER else Traces.DESCENDRE, k, 20)
                    Mot(v.conseil.texte, 14f, k, FontWeight.Medium, lignes = 2, interligne = 1.15f, centre = true)
                }
                else -> Column(Modifier.touche("Ordinateur de bord", onClick = onBord), horizontalAlignment = Alignment.CenterHorizontally) {
                    Nombre(v.conso?.mot ?: Textes.VIDE, 22, couleur = Tons.vert)
                    Mot((v.conso?.unite ?: UniteConso.L100).mot + "\n" + (if (v.conso?.unite == UniteConso.Lh) "à l'arrêt" else "moy. ${Consommation.mot(v.moyenne, v.moyenneReelle)}"), 14f, Tons.gris, lignes = 2, interligne = 1.25f, centre = true)
                }
            }
        }
    }
}

/** Le régime au bout du cadran (tr/min). */
private const val REGIME_PLEIN = 5000.0

/** Le panneau rond de la limite (contour rouge, fond blanc, chiffre noir). */
@Composable
internal fun Panneau(limite: Int?, taille: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.size(taille.dp).clip(CircleShape).background(Couleurs.rouge).padding((taille * 0.118f).dp).clip(CircleShape).background(Color(0xFFF4F1EA)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            limite?.toString() ?: "?", maxLines = 1,
            style = TextStyle(color = Color(0xFF141516), fontSize = (taille * 0.385f).sp, fontWeight = FontWeight.Medium, fontFamily = Lettres.rubik, textAlign = TextAlign.Center, lineHeight = (taille * 0.42f).sp),
        )
    }
}
