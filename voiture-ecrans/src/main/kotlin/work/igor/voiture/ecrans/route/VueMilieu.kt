package work.igor.voiture.ecrans.route

import java.util.TimeZone
import kotlin.math.min
import kotlin.math.roundToInt
import work.igor.voiture.Trajet
import work.igor.voiture.conduite.Conseil
import work.igor.voiture.conduite.ConsoInstant
import work.igor.voiture.ecrans.Textes
import work.igor.voiture.guidage.VueMilieu

/*
 * Le milieu de l'écran Route : ce que [VueMilieu] choisit, en mots et en chiffres. Le dessin est à côté : [CarteTrajet]
 * (le trajet), [PageAcceleration] (le moteur), [CadreRadar], [ChoixItineraires] et [VirageCalme] (la jonction).
 */

/** La vue par défaut : le trajet en cours et sa consommation. */
data class CroisiereVue(
    /** « trajet en cours · conduite souple ». */
    val titre: String,
    /** « parti à 17:36 · 18 min ». */
    val droite: String,
    val distanceKm: Double,
    val eur: Double?,
    /** La note éco sur 100. */
    val eco: Int?,
    /** « consommation · 15 dernières minutes ». */
    val titreConso: String,
    /** Un point toutes les 10 s, en L/100 (0 à 30), du plus ancien au plus récent. */
    val courbe: List<Double>,
    val maintenant: ConsoInstant?,
    val moyenne: Double?,
    val litres: Double,
    val accelerations: Int,
    /** Les péages passés depuis le départ (croquis 244), en euros. */
    val peagesEur: Double = 0.0,
    val dureeMin: Int = 0,
    /** Le départ du trajet affiché. */
    val debut: Long = 0,
    /** Les litres ont été lus sur la voiture ; sinon leurs chiffres portent « ≈ ». */
    val reelle: Boolean = true,
) {
    /** Carburant et péages ; null : aucun prix connu. */
    val total: Double? get() = if (eur == null && peagesEur <= 0) null else (eur ?: 0.0) + peagesEur
}

/** Ce que la vue moteur montre en plus de [VueMoteur] : le conseil de la conduite, la puissance et le couple estimés. */
data class MoteurEnPlus(val conseil: Conseil? = null, val puissanceCh: Double? = null, val coupleNm: Double? = null)

object VueMilieuRegles {
    /**
     * La vue en croisière du trajet [t], ses litres déjà corrigés ([Consommation.corrige]). [milieu] donne la courbe ; [prixLitre] (le carnet, s'il le sait) le coût ;
     * [conso] et [moyenne] viennent de [Consommation].
     */
    fun croisiere(t: Trajet, milieu: VueMilieu, conso: ConsoInstant?, moyenne: Double?, prixLitre: Double?, maintenant: Long, zone: TimeZone, pausesMs: Long = 0, reelle: Boolean = true): CroisiereVue {
        val style = VueMilieu.styleDeConduite(t.ecoScore.toDouble())
        val minutes = ((maintenant - t.startMs - pausesMs) / 60_000.0).roundToInt().coerceAtLeast(0)
        return CroisiereVue(
            titre = "trajet en cours" + if (style.isNotEmpty()) " · $style" else "",
            droite = if (t.paused) "en pause" else "parti à ${Textes.heure(t.startMs, zone)} · ${Textes.entier(minutes)} min",
            distanceKm = t.distanceKm, eur = prixLitre?.takeIf { it > 0 }?.let { it * t.fuelLitres }, eco = t.ecoScore,
            titreConso = milieu.titreConso(), courbe = milieu.courbeConso, maintenant = conso, moyenne = moyenne,
            litres = t.fuelLitres, accelerations = t.harshAccelerations, dureeMin = minutes, debut = t.startMs, reelle = reelle,
        )
    }

    /** « 1 accélération forte », « 3 accélérations fortes », vide à zéro. */
    fun accelerations(n: Int): String = when { n <= 0 -> ""; n == 1 -> "1 accélération forte"; else -> "$n accélérations fortes" }

    /** « 420 m » → « 420 » et « m » ; « ≈ 1,2 km » → « ≈ 1,2 » et « km » (la même coupe que la colonne de guidage). */
    fun coupeDistance(d: String): Pair<String, String> = work.igor.voiture.ecrans.route.coupeDistance(d)
}
