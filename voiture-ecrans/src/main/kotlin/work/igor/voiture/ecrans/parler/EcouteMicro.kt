package work.igor.voiture.ecrans.parler

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/*
 * L'oreille de l'autoradio : le niveau du micro lu toutes les ~100 ms (l'amplitude maximale de MediaRecorder, 0 à
 * 32 767) devient le niveau montré, le seuil montré, l'avertissement « parlez plus fort » et la fin de la phrase.
 *
 * Même règle que le téléphone (`commun/Silence.kt`) : le bruit de la pièce est appris (vite en descendant, lentement
 * en montant), une voix est ce qui monte nettement au-dessus pendant 300 ms ; 1,2 s de calme après une voix finit la
 * phrase ; rien en 6 s, rien n'est envoyé ; 20 s au plus. En plus (retour d'essai du 5 décembre : micro faible) :
 *   - la sensibilité (décision du 5 décembre) : automatique, plus sensible (seuil × 0,55), moins sensible (× 1,7) ;
 *   - « faible » : un son au-dessus du bruit mais sous le seuil pendant plus d'une seconde (la couronne passe à
 *     l'ambre, Igor dit « parlez plus fort ») ;
 *   - en automatique, chaque seconde de voix faible abaisse le seuil de 15 % (jusqu'à 45 % du seuil de départ),
 *     sans jamais descendre au niveau du bruit.
 */

enum class Sensibilite(val mot: String, val nom: String, val detail: String, internal val facteur: Double) {
    Automatique("auto", "Automatique", "le seuil suit le bruit de la voiture et s'abaisse quand la voix reste faible", 1.0),
    PlusSensible("plus", "Plus sensible", "pour un micro faible ou une voix douce", 0.55),
    MoinsSensible("moins", "Moins sensible", "pour une voiture bruyante (ventilation forte, vitres ouvertes)", 1.7);

    companion object {
        /** Le mot gardé par l'hôte ; inconnu ou absent : automatique. */
        fun de(mot: String?): Sensibilite = entries.firstOrNull { it.mot == mot } ?: Automatique
    }
}

enum class Verdict { Continue, Fini, Rien }

/**
 * Une lecture du micro. [niveau] et [seuil] : de 0 à 1, sur la même échelle (logarithmique, comme l'oreille) ;
 * [faible] : « parlez plus fort » ; [entendu] : une voix a été prise ; [tick] : le numéro de la lecture (la couronne
 * bouge un peu à chacune).
 */
data class LectureMicro(val niveau: Float, val seuil: Float, val faible: Boolean, val entendu: Boolean, val verdict: Verdict, val tick: Int) {
    companion object {
        val REPOS = LectureMicro(0f, 0f, false, false, Verdict.Continue, 0)
    }
}

class EcouteMicro(
    val sensibilite: Sensibilite = Sensibilite.Automatique,
    private val pauseMs: Long = 1_200,
    private val rienMs: Long = 6_000,
    private val plusLongMs: Long = 20_000,
) {
    private var debut = -1L
    private var dernier = -1L
    private var plancher = -1.0
    private var voixMs = 0L
    private var calmeDepuis = -1L
    private var entendu = false
    private var faibleMs = 0L
    private var muetMs = 0L
    private var baisseMs = 0L
    private var auto = 1.0
    private var niveau = 0f
    private var tick = 0

    private fun facteur() = if (sensibilite == Sensibilite.Automatique) auto else sensibilite.facteur
    private fun fort(): Double = max(maxOf(plancher * 2.5, plancher + 500, 700.0) * facteur(), max(plancher * 1.3, plancher + 120))
    private fun calme(): Double = min(max(plancher * 1.6, plancher + 250), fort() * 0.8)
    private fun son(): Double = min(max(plancher * 1.25, plancher + 80), fort() * 0.7)

    fun lit(amplitude: Int, aMs: Long): LectureMicro {
        val a = amplitude.coerceAtLeast(0).toDouble()
        if (debut < 0) { debut = aMs; dernier = aMs; plancher = a }
        val pas = (aMs - dernier).coerceAtLeast(0)
        dernier = aMs
        tick++
        niveau = lisse(niveau, echelle(a))
        if (a < plancher) plancher = plancher * 0.6 + a * 0.4
        else if (a < calme()) plancher = plancher * 0.97 + a * 0.03
        val ecoule = aMs - debut
        if (ecoule < 300) return lecture(Verdict.Continue)

        val fort = fort()
        when {
            a >= fort -> { voixMs += pas; calmeDepuis = -1; faibleMs = 0; muetMs = 0; if (voixMs >= 300) entendu = true }
            a > son() -> {
                faibleMs += pas; muetMs = 0
                if (sensibilite == Sensibilite.Automatique) {
                    baisseMs += pas
                    if (baisseMs >= 1_000) { baisseMs = 0; auto = max(AUTO_MIN, auto * 0.85) }
                }
            }
            else -> { muetMs += pas; if (muetMs >= 400) faibleMs = 0 }
        }
        if (a <= calme() && calmeDepuis < 0 && a < fort) calmeDepuis = aMs
        if (!entendu && a <= calme()) voixMs = 0
        val verdict = when {
            entendu && calmeDepuis >= 0 && aMs - calmeDepuis >= pauseMs -> Verdict.Fini
            entendu && ecoule >= plusLongMs -> Verdict.Fini
            !entendu && ecoule >= rienMs -> Verdict.Rien
            else -> Verdict.Continue
        }
        return lecture(verdict)
    }

    private fun lecture(v: Verdict) = LectureMicro(niveau, if (plancher < 0) 0f else echelle(fort()), faibleMs >= 1_000, entendu, v, tick)

    companion object {
        /** Croquis 158, C : en voiture, 0,9 s de calme après la voix finit la phrase, 12 s au plus. */
        fun voiture(s: Sensibilite = Sensibilite.Automatique) = EcouteMicro(s, pauseMs = 900, plusLongMs = 12_000)

        private const val AUTO_MIN = 0.45
        private const val BAS = 250.0
        private const val HAUT = 20_000.0

        /** L'amplitude sur l'échelle de l'oreille : 0 sous 250, 1 à 20 000. */
        fun echelle(a: Double): Float = if (a <= BAS) 0f else ((ln(a) - ln(BAS)) / (ln(HAUT) - ln(BAS))).toFloat().coerceIn(0f, 1f)

        /** Vite en montant, plus lentement en descendant : la couronne suit la voix sans trembler. */
        private fun lisse(avant: Float, brut: Float): Float {
            val n = avant + (brut - avant) * if (brut > avant) 0.7f else 0.3f
            return if (n < 0.005f) 0f else n
        }
    }
}

/**
 * Croquis 158, C : la phrase est finie quand le texte de la dictée en direct ne bouge plus depuis [stableMs], une
 * voix ayant été entendue (le bruit de la route ne la tient plus ouverte).
 */
class FinParTexte(private val stableMs: Long = 1_000) {
    private var texte: String? = null
    private var depuis = -1L

    fun lit(t: String?, entendu: Boolean, aMs: Long): Boolean {
        val n = t?.trim()?.ifEmpty { null }
        if (n != texte) { texte = n; depuis = aMs }
        return entendu && n != null && aMs - depuis >= stableMs
    }
}
