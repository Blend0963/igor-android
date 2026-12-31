package work.igor.telephone.voiture

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.explorer.PointGeo
import work.igor.commun.voiture.ArretStation
import work.igor.commun.voiture.PleinPropose
import work.igor.commun.voiture.Pompe
import work.igor.commun.voiture.StationPlein
import work.igor.voiture.EtatVoiture
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.Pids
import work.igor.voiture.ecrans.PleinVoiture
import work.igor.voiture.ecrans.ReglesPlein
import work.igor.voiture.ecrans.ReponsePlein

/**
 * Le plein proposé par l'autoradio (croquis 242) : le moteur redémarre à la place où il s'était arrêté, dans une station. Rien
 * n'est noté sans « Noter », et « Annuler » reste possible 8 s : la note part après. Fil principal.
 */
internal class PleinAutoradio(
    private val arret: ArretStation, private val portee: CoroutineScope,
    private val pompe: suspend () -> Pompe?,
    /** La station à 50 m, avec le prix du carburant choisi ; null : aucune, ou pas de réponse. */
    private val stations: suspend (PointGeo) -> Result<StationPlein?>,
    private val carburant: () -> String, private val km: () -> Int?, private val possible: () -> Boolean,
    private val note: (GesteAutoradio.Plein) -> Unit,
    /** Validé, en attente de la fin des 8 s : gardé si l'autoradio s'éteint entre-temps. */
    private val enPoche: (String?) -> Unit, private val poche: () -> String?,
) {
    private val _carte = MutableStateFlow<PleinVoiture?>(null)
    val carte: StateFlow<PleinVoiture?> = _carte.asStateFlow()
    private var travail: Job? = null
    private var envoi: Job? = null

    /** Un plein validé juste avant une coupure : il part maintenant. */
    fun reprend() { val g = lis(poche()); enPoche(null); if (g != null) note(g) }

    fun oublie() { travail?.cancel(); envoi?.cancel(); enPoche(null); arret.oublie(); _carte.value = null }

    /** Chaque seconde. */
    fun tic(e: EtatVoiture, t: Long = System.currentTimeMillis()) {
        fun frais(pid: Int) = e.mesures[pid]?.takeIf { t - it.a in -5_000..5_000 }?.valeur
        val ou = e.position?.takeIf { t - it.a in -5_000..60_000 }
        val v = frais(Pids.VITESSE) ?: ou?.vitesse?.times(3.6)
        val x = arret.tic(frais(Pids.REGIME)?.let { it >= TOURNE }, v, ou?.let { PointGeo(it.lat, it.lon) }, t) ?: return
        if (!possible() || travail?.isActive == true || envoi?.isActive == true) return
        travail = portee.launch { cherche(x.ou) }
    }

    /** Le réseau revient quelques secondes après le contact : trois essais. */
    private suspend fun cherche(ou: PointGeo) {
        for (essai in 0 until 3) {
            if (essai > 0) delay(15_000)
            val s = stations(ou).getOrElse { null.also { continue } } ?: return
            val p = pompe()
            // Déjà noté du téléphone, ou presque aucun carburant brûlé : l'arrêt était pour autre chose.
            if (p?.noteDepuis(ArretStation.ARRET_MS) == true) return
            val paye = p?.montant?.takeIf { PleinPropose.litres(it, s.prix) != null }
            if (paye == null && (p?.litres ?: PleinPropose.LITRES_MIN) < PleinPropose.LITRES_MIN) return
            propose(PleinVoiture(
                s.nom, carburant(), s.prix, km() ?: p?.km,
                if (paye != null) PleinPropose.litres(paye, s.prix)!! else Math.round(p?.litres ?: LITRES_DEFAUT).toDouble().coerceIn(1.0, 100.0), paye,
            ))
            return
        }
    }

    private suspend fun propose(p: PleinVoiture) {
        _carte.value = p
        delay(CARTE_MS)
        if (_carte.value?.note == false) _carte.value = null
    }

    fun reponse(r: ReponsePlein) {
        val p = _carte.value ?: return
        when (r) {
            ReponsePlein.Moins, ReponsePlein.Plus -> if (!p.note) _carte.value = p.change(if (r == ReponsePlein.Plus) 1 else -1)
            ReponsePlein.Ignorer, ReponsePlein.Exact -> if (!p.note) ferme()
            ReponsePlein.Annuler -> { envoi?.cancel(); enPoche(null); ferme() }
            ReponsePlein.Noter -> {
                val g = p.geste
                if (p.note || g == null) return
                travail?.cancel()
                _carte.value = p.copy(note = true)
                enPoche(ecris(g))
                envoi = portee.launch {
                    delay(ANNULE_MS)
                    // Noté du téléphone entre-temps : une fois suffit. Sans réponse, la note part (le site écarte le doublon).
                    val deja = withTimeoutOrNull(3_000) { pompe() }?.noteDepuis(CARTE_MS + 60_000L) == true
                    enPoche(null); _carte.value = null
                    if (!deja) note(g)
                }
            }
        }
    }

    private fun ferme() { travail?.cancel(); _carte.value = null }

    companion object {
        /** Le régime d'un moteur qui tourne. */
        const val TOURNE = 300.0
        const val CARTE_MS = 3 * 60_000L
        const val ANNULE_MS = 8_000L
        /** Sans estimation du site : à ajuster avec − et +. */
        const val LITRES_DEFAUT = 40.0
        fun ecris(g: GesteAutoradio.Plein) = "${g.litres};${g.prixLitre ?: ""};${g.km}"
        fun lis(s: String?): GesteAutoradio.Plein? = runCatching {
            val (l, p, k) = s!!.split(';')
            GesteAutoradio.Plein(l.toDouble(), p.ifEmpty { null }?.toDouble(), k.toInt()).takeIf { it.litres in 0.1..100.0 && it.km in 0..ReglesPlein.KM_MAX }
        }.getOrNull()
    }
}
