package work.igor.voiture.ecrans.parler


/*
 * « Parler à Igor » sur l'autoradio (croquis 201) : la barre animée du mur. La pilule rouge s'étire sur toute la barre du
 * bas, sur le ressort du mur, pendant que les lanceurs s'effacent ; rien d'autre ne bouge à l'écran (ni vitre, ni flou).
 * En roulant, une seule ligne à lire ; « Annuler » ou « Stop » au bout de la barre. Tout est pur ici (essayé sur la JVM) ;
 * le dessin (ZoneParler.kt) ne fait que lire ces valeurs. Durées non essayées sur le vrai autoradio.
 */

/** Ce que montre la zone. */
enum class SorteZone { Ecoute, Musique, Reflechit, Repond, Echec }

/** Ce que fait un toucher sur la zone (hors de ses boutons). */
enum class AppuiZone { Annuler, Rien }

object SpecEcouteAutoradio {
    // ── Le geste (ms) ──
    /** La pilule s'étire, et rentre, sur le ressort du mur : ζ 0,72, ω 16 rad/s, posé en 480 ms. */
    const val ETIRE_MS = 480
    const val RESSORT_AMORTI = 0.72f
    const val RESSORT_OMEGA = 16f
    /** Les lanceurs s'effacent en descendant de 14. */
    const val LANCEURS_MS = 260
    const val LANCEURS_DESCENTE = 14
    /** Le contenu : il paraît en 220 ms, 260 ms après le départ ; il s'efface en 150 ms. */
    const val CONTENU_MS = 220
    const val CONTENU_ATTEND_MS = 260
    const val CONTENU_PART_MS = 150
    const val MONTE_MS = 220
    const val LIBELLE_MS = 1_500L
    const val REDUIT_MS = 150

    // ── Les tailles (points de la planche du croquis 201) ──
    const val RANGEE = 82
    /** Le bouton du bout, et ceux qu'une réponse apporte. */
    const val BOUTON = 64
    /** Une ligne de réponse (18, à 1,2). */
    const val LIGNE = 22
    const val MANOEUVRE_PROCHE_M = 300

    /** Où en est la pilule [t] secondes après le départ : le ressort du mur (il dépasse d'un rien, puis se pose). */
    fun ressort(t: Float): Float {
        val z = RESSORT_AMORTI; val w = RESSORT_OMEGA; val wd = w * kotlin.math.sqrt(1 - z * z)
        if (t >= ETIRE_MS / 1000f) return 1f
        if (t <= 0f) return 0f
        return 1f - kotlin.math.exp(-z * w * t) * (kotlin.math.cos(wd * t) + z * w / wd * kotlin.math.sin(wd * t))
    }

    fun duree(ms: Int, reduits: Boolean): Int = if (reduits) REDUIT_MS else ms

    /** À l'arrêt seulement si l'OBD lit une vitesse nulle ; sans vitesse lue, on compte en roulant (une ligne). */
    fun enRoulant(vitesseKmh: Double?): Boolean = vitesseKmh == null || vitesseKmh > 0.5

    fun lignesReponse(enRoulant: Boolean): Int = if (enRoulant) 1 else 3

    /**
     * La hauteur de la barre : celle des lanceurs, sauf une réponse de deux ou trois lignes ([lignes], à l'arrêt) ou qui
     * apporte des boutons ([boutons] : un second rang). Jamais plus d'un rang à l'approche d'une manœuvre ([proche]).
     */
    fun hauteurZone(s: SorteZone, lignes: Int, proche: Boolean, boutons: Boolean = false): Int {
        if (s != SorteZone.Repond || proche) return RANGEE
        val texte = if (lignes <= 1) RANGEE else 40 + 25 + lignes.coerceAtMost(3) * LIGNE
        return texte + if (boutons) BOUTON + 8 else 0
    }

    /** « 300 m », « 1,2 km », « ≈ 250 m » → des mètres ; null : pas une distance. */
    fun metres(d: String?): Int? {
        val m = Regex("""(\d+(?:[.,]\d+)?)\s*(km|m)\b""").find(d ?: return null) ?: return null
        val n = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        return Math.round(if (m.groupValues[2] == "km") n * 1000 else n).toInt()
    }

    fun manoeuvreProche(distance: String?): Boolean = metres(distance)?.let { it <= MANOEUVRE_PROCHE_M } ?: false

    fun appui(s: SorteZone): AppuiZone = when (s) {
        SorteZone.Ecoute, SorteZone.Musique, SorteZone.Reflechit -> AppuiZone.Annuler
        SorteZone.Repond, SorteZone.Echec -> AppuiZone.Rien
    }

    /** Le mot laissé 1,5 s dans la pilule après un arrêt à la main. */
    fun motFin(s: SorteZone): String = if (appui(s) == AppuiZone.Annuler) "Annulé" else "Arrêté"

    /** Les mots entendus sur une ligne : la fin, au début d'un mot, après « … ». */
    fun motsEcoute(p: String, max: Int = 56): String {
        val t = p.trim()
        if (t.length <= max) return t
        val depart = t.length - max
        val mot = t.indexOf(' ', depart).takeIf { it in depart until depart + 16 }?.plus(1) ?: depart
        return "… " + t.substring(mot)
    }

    fun sorte(e: EtatParler): SorteZone = when (e) {
        is EtatParler.Ecoute -> SorteZone.Ecoute
        is EtatParler.Musique -> SorteZone.Musique
        is EtatParler.Reflechit -> SorteZone.Reflechit
        is EtatParler.Repond -> SorteZone.Repond
        is EtatParler.Echec -> SorteZone.Echec
    }
}
