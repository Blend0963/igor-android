package work.igor.voiture.ecrans.bord

import work.igor.voiture.EtatVoiture
import work.igor.voiture.Trajet
import work.igor.voiture.can.JaugeBord
import work.igor.voiture.can.TrajetBord
import work.igor.voiture.can.ValeursBord
import work.igor.voiture.conduite.ConsoInstant
import work.igor.voiture.ecrans.Pids
import work.igor.voiture.ecrans.Regles

/** D'où viennent les valeurs de la page : la voiture à l'instant, la voiture il y a peu, ou le calcul d'Igor. */
enum class SourceBord { Direct, Lue, Calcul }

/** Un trajet de la page : le carburant brûlé, son prix, la distance ; [reel] : ses litres ont été lus sur la voiture. */
data class TrajetVuBord(val enCours: Boolean, val litres: Double, val km: Double, val eur: Double?, val reel: Boolean)

/** La page « Ordinateur de bord » (croquis 250). Une valeur de la voiture passe avant un calcul ; sans l'une ni l'autre, null. */
data class BordVu(
    val source: SourceBord = SourceBord.Calcul,
    /** L'heure de la dernière lecture de la voiture. */
    val lueA: Long? = null,
    val conso: ConsoInstant? = null,
    /** Les cinq dernières minutes, un point toutes les 10 s, en L/100. */
    val courbe: List<Double> = emptyList(),
    val moteurTourne: Boolean = false,
    val trajet: TrajetVuBord? = null,
    val prixLitre: Double? = null,
    val autonomieKm: Double? = null,
    val autonomieReelle: Boolean = false,
    /** Le réservoir, de 0 à 100. */
    val reservoir: Double? = null,
    /** Donné par la voiture ; faux : déduit de l'autonomie. */
    val reservoirReel: Boolean = false,
    val trajet2: TrajetBord? = null,
    val trajet3: TrajetBord? = null,
)

/** L'autonomie en un coup d'œil ; [direct] : lue à l'instant, sinon la dernière lecture moins les kilomètres roulés. */
data class CarburantVu(val km: Int, val direct: Boolean) {
    val reserve: Boolean get() = km < JaugeBord.RESERVE_KM
    val texte: String get() = listOfNotNull("Réserve".takeIf { reserve }, (if (direct) "" else "≈ ") + "$km km").joinToString(" · ")
}

object BordRegles {
    private const val POINTS = 30

    /** À 10 km près quand elle est déduite. */
    fun carburant(direct: ValeursBord?, autonomie: Double?): CarburantVu? =
        direct?.autonomieKm?.let { CarburantVu(it.toInt(), true) } ?: autonomie?.let { CarburantVu((it / 10).toInt() * 10, false) }

    /**
     * [direct] : la fenêtre du fabricant lue à l'instant ; [recent] : sa dernière lecture, encore montrable. [trajet] : celui
     * en cours, sinon le dernier, ses litres déjà corrigés. [autonomie] : déduite, pour quand la voiture ne la donne pas.
     */
    fun vue(
        e: EtatVoiture, direct: ValeursBord?, recent: ValeursBord?, conso: ConsoInstant?, courbe: List<Double>, trajet: Trajet?, reel: Boolean,
        prixLitre: Double?, autonomie: Double?, jauge: Double? = null,
    ): BordVu {
        val lu = direct ?: recent
        val prix = prixLitre?.takeIf { it > 0 }
        return BordVu(
            source = if (direct != null) SourceBord.Direct else if (recent != null) SourceBord.Lue else SourceBord.Calcul, lueA = lu?.a,
            conso = conso.takeIf { Regles.enLecture(e) || it?.reelle == true }, courbe = courbe.takeLast(POINTS), moteurTourne = Regles.moteurTourne(e),
            trajet = trajet?.let { t -> TrajetVuBord(t.active, t.fuelLitres, t.distanceKm, prix?.let { it * t.fuelLitres }, reel) }, prixLitre = prix,
            autonomieKm = direct?.autonomieKm ?: autonomie ?: recent?.autonomieKm, autonomieReelle = direct?.autonomieKm != null,
            reservoir = (Regles.valeur(e, Pids.CARBURANT) ?: jauge)?.coerceIn(0.0, 100.0), reservoirReel = Regles.valeur(e, Pids.CARBURANT) != null, trajet2 = lu?.trajet2, trajet3 = lu?.trajet3,
        )
    }
}
