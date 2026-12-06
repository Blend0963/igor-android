package work.igor.voiture.ecrans.parler

import kotlin.math.max

/**
 * Le gain logiciel de « Parler à Igor » sur l'autoradio (retour d'essai du 6 décembre : la jauge ne monte jamais ; le
 * micro rend une voix faible mais non nulle, des crêtes de 30 à 240, sous l'échelle de la jauge et sous le seuil).
 *
 * Le bruit de fond est appris sur les [apprentissageMs] premières millisecondes (la plus forte crête lue, pour rester
 * prudent si l'on parle déjà) ; ensuite chaque amplitude est multipliée par [cible] / bruit, entre 1 et [max]. Un micro
 * normal (bruit ≥ [cible]) n'est donc pas touché. Le gain ne sert qu'à la jauge et à la fin de phrase ([EcouteMicro]) :
 * le fichier enregistré, envoyé au site, reste tel quel. Le téléphone ne s'en sert pas.
 */
class GainVoixFaible(
    private val apprentissageMs: Long = 400,
    private val cible: Double = 150.0,
    private val max: Double = 6.0,
) {
    private var debut = -1L
    private var bruit = 0

    /** Le gain appris ; null pendant l'apprentissage. */
    var gain: Double? = null
        private set

    /** L'amplitude [a] (0 à 32 767), lue à [aMs], telle que la jauge et la fin de phrase doivent la voir. */
    fun applique(a: Int, aMs: Long): Int {
        val brut = a.coerceAtLeast(0)
        if (debut < 0) debut = aMs
        val g = gain ?: run {
            if (aMs - debut < apprentissageMs) { bruit = max(bruit, brut); return brut }
            (cible / max(bruit, 1)).coerceIn(1.0, max).also { gain = it }
        }
        return (brut * g).toInt().coerceAtMost(32_767)
    }
}
