package work.igor.telephone.voiture

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint
import work.igor.commun.voiture.CartePeage
import work.igor.commun.voiture.CoutTrajet
import work.igor.commun.voiture.Peage
import work.igor.commun.voiture.Peages

/**
 * Les péages sur l'autoradio (croquis 244, A et B) : le prix à l'approche, d'après le guidage du téléphone ; au passage, ce
 * qu'il coûte et le total depuis le départ ; et le coût du trajet, relu sur le site chaque minute. Sans guidage, le passage
 * est connu du téléphone (le chemin roulé) et arrive un peu après la barrière. Rien d'Android ici.
 */
class PeagesAutoradio(private val portee: CoroutineScope, private val lit: suspend () -> CoutTrajet?) {
    private val _carte = MutableStateFlow<CartePeage?>(null)
    val carte: StateFlow<CartePeage?> = _carte.asStateFlow()
    /** Le dernier coût lu ; null : jamais, ou site d'avant. */
    @Volatile var cout: CoutTrajet? = null
        private set

    private var finCarte = 0L
    private val lectures = ArrayList<Long>()
    private var lecture: Job? = null
    /** La gare la plus proche devant, à la trame précédente. */
    private var devant: PointDevant? = null
    private var annoncee: String? = null
    private val montres = ArrayList<Peage>()

    /** Chaque seconde. [debut] : le départ du trajet en cours, null sans trajet ; [points] : la frise du guidage, null sans guidage. */
    fun tic(t: Long, debut: Long?, points: List<PointDevant>?) {
        if (_carte.value != null && t >= finCarte) _carte.value = null
        if (debut == null && points == null) { devant = null; annoncee = null; lectures.clear(); return }
        if (points != null) guide(t, debut, points) else devant = null
        if (lectures.isEmpty()) lectures += t
        if (t >= lectures.min() && lecture?.isActive != true) {
            lectures.removeAll { it <= t }
            lectures += t + LECTURE_MS
            lecture = portee.launch { lit()?.let { c -> cout = c; recu(t, debut, c) } }
        }
    }

    private fun guide(t: Long, debut: Long?, points: List<PointDevant>) {
        val g = points.filter { it.t == SortePoint.Peage && it.m >= 0 }.minByOrNull { it.m }
        val avant = devant
        devant = g
        // La gare était à deux pas et n'est plus la prochaine : elle vient d'être passée.
        if (avant != null && avant.m <= PASSEE_M && (g == null || g.nom != avant.nom || g.m > avant.m + PASSEE_M)) {
            annoncee = null
            lectures += t + 10_000L; lectures += t + 25_000L
            avant.prix?.takeIf { it > 0 }?.let { passe(t, debut, Peage(avant.nom.ifBlank { null }, it, t), cout) }
        }
        val prix = g?.prix ?: return
        if (g.m > APPROCHE_M || prix <= 0) return
        val c = CartePeage.Approche(Peages.titre(g.nom), prix, g.estime == true, g.m)
        if (annoncee != g.nom) { annoncee = g.nom; _carte.value = c; finCarte = t + APPROCHE_MS }
        // La distance suit tant que la carte est là.
        else if ((_carte.value as? CartePeage.Approche)?.titre == c.titre) _carte.value = c
    }

    private fun recu(t: Long, debut: Long?, c: CoutTrajet) {
        val neuf = duTrajet(c.peages, debut).lastOrNull { t - it.a in -60_000L..NEUF_MS } ?: return
        passe(t, debut, neuf, c)
    }

    private fun passe(t: Long, debut: Long?, p: Peage, c: CoutTrajet?) {
        if (montres.any { meme(it, p) }) return
        montres += p
        while (montres.size > 50) montres.removeAt(0)
        val autres = duTrajet(c?.peages.orEmpty(), debut).filterNot { meme(it, p) }
        _carte.value = CartePeage.Passe(Peages.titre(p.nom), p.eur, !p.paye, Peages.total(autres + p)); finCarte = t + PASSE_MS
    }

    private fun meme(a: Peage, b: Peage) = Math.abs(a.a - b.a) < 10 * 60_000L && (a.nom == b.nom || (a.nom == null || b.nom == null || Math.abs(a.a - b.a) < 3 * 60_000L) && Math.abs(a.eur - b.eur) < 1.0)

    fun oublie() { lecture?.cancel(); _carte.value = null; cout = null; devant = null; annoncee = null; montres.clear(); lectures.clear() }

    companion object {
        const val APPROCHE_M = 2_000
        /** L'approche se montre 15 s : la route reste lisible ensuite. */
        const val APPROCHE_MS = 15_000L
        const val PASSE_MS = 12_000L
        const val PASSEE_M = 300
        const val LECTURE_MS = 60_000L
        const val NEUF_MS = 5 * 60_000L

        /** Les péages du trajet affiché : ceux d'un trajet d'avant, encore au site, ne comptent pas. */
        fun duTrajet(l: List<Peage>, debut: Long?): List<Peage> = if (debut == null) l else l.filter { it.a >= debut - 5 * 60_000L }
    }
}
