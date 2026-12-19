package work.igor.voiture.ecrans.degrade

import work.igor.commun.guidage.RadarTrame
import work.igor.voiture.ecrans.Textes
import work.igor.commun.guidage.frise.Mots
import work.igor.voiture.trajet.QuestionReprise
import kotlin.math.ceil

/** Les phrases des écrans du mode dégradé, de « guidage interrompu », de la reprise et du hors ligne. Pur. */
object TextesDegrade {
    /** Croquis 144 : Explorer fermé, le téléphone sur le socle. */
    const val ROUVRIR = "Rouvrir la carte du téléphone"
    /** À l'écran, à côté de « Waze ». */
    const val ROUVRIR_COURT = "Rouvrir la carte"
    /** « 800 m » → (« 800 », « m ») ; « 1,2 km » → (« 1,2 », « km »). */
    fun decoupe(distance: String): Pair<String, String> {
        val i = distance.trim().lastIndexOf(' ')
        return if (i < 0) distance.trim() to "" else distance.trim().substring(0, i) to distance.trim().substring(i + 1)
    }

    /** « Radar fixe · 400 m ». */
    fun radar(r: RadarTrame): String = "${r.quoi.trim().ifEmpty { "Radar" }} · ${Mots.metres(r.m.toDouble())}"

    /** Ce que dit l'encart hors ligne ; [depuisMs] : depuis quand le site ne répond plus (nul : on ne sait pas). */
    fun horsLigne(depuisMs: Long?): String {
        val min = depuisMs?.let { it / 60_000 } ?: 0
        return if (min >= 1) "Igor ne répond pas depuis ${duree(min.toInt())}. Ici, seulement le véhicule."
        else "Igor ne répond pas. Ici, seulement le véhicule."
    }

    /** « nouvel essai dans 20 s » ; vide si l'on ne sait pas. */
    fun essai(dansMs: Long?): String = dansMs?.takeIf { it >= 0 }?.let { "nouvel essai dans ${ceil(it / 1000.0).toLong()} s" }.orEmpty()

    /** « arrêt de 12 min · 40,2 km avant ». */
    fun question(q: QuestionReprise): String = "arrêt de ${duree(q.arretMin)} · ${km(q.avantKm)} km avant"

    private fun duree(min: Int): String = if (min >= 60) "${min / 60} h ${"%02d".format(min % 60)}" else "$min min"
    private fun km(v: Double): String = Textes.nombre(v, 1).removeSuffix(",0")

    const val GUIDAGE_TELEPHONE = "Le guidage continue sur le téléphone : il reprend le bandeau du virage et la voix."
    const val NON_APPAIRE = "Cet autoradio n'est pas encore appairé à Igor. Ici, seulement le véhicule."
    const val APPAIRER = "Réglages → Igor pour l'appairer."
}
