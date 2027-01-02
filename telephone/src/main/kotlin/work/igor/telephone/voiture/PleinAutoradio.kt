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
import work.igor.voiture.can.PleinMesure
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.Pids
import work.igor.voiture.ecrans.PleinVoiture
import work.igor.voiture.ecrans.ReglesPlein
import work.igor.voiture.ecrans.ReponsePlein

/**
 * Le plein proposé par l'autoradio (croquis 242) : le moteur redémarre à la place où il s'était arrêté, dans une station. Rien
 * n'est noté sans « Noter », et « Annuler » reste possible 8 s : la note part après.
 *
 * Quand l'autonomie affichée par la voiture a remonté (croquis 251), c'est un plein : sans réponse, ou si la voiture repart, il se
 * note seul avec « ≈ ». Il se modifie jusqu'à l'arrêt du moteur, [SEUL_MS] au plus, puis part. Fil principal.
 */
internal class PleinAutoradio(
    private val arret: ArretStation, private val portee: CoroutineScope,
    private val pompe: suspend () -> Pompe?,
    /** La station à 50 m, avec le prix du carburant choisi ; null : aucune, ou pas de réponse. */
    private val stations: suspend (PointGeo) -> Result<StationPlein?>,
    private val carburant: () -> String, private val km: () -> Int?, private val possible: () -> Boolean,
    private val note: (GesteAutoradio.Plein) -> Unit,
    /** L'autonomie relue sur la voiture, arrêtée dans la station ; null : pas de gain vu. */
    private val mesure: suspend () -> PleinMesure? = { null },
    /** Ce qu'est devenu le plein vu par l'autonomie : ses litres validés, ou null (ce n'était pas un plein). */
    private val repond: (Double?) -> Unit = {},
    private val dernierPrix: () -> Double? = { null },
    /** Validé, en attente de la fin des 8 s : gardé si l'autoradio s'éteint entre-temps. */
    private val enPoche: (String?) -> Unit, private val poche: () -> String?,
) {
    private val _carte = MutableStateFlow<PleinVoiture?>(null)
    val carte: StateFlow<PleinVoiture?> = _carte.asStateFlow()
    private val _seul = MutableStateFlow<PleinVoiture?>(null)
    /** Le plein noté seul, pas encore parti. */
    val seul: StateFlow<PleinVoiture?> = _seul.asStateFlow()
    private var roule = false
    private var tourne = false
    private var travail: Job? = null
    private var envoi: Job? = null

    /** Un plein validé juste avant une coupure : il part maintenant. */
    fun reprend() { val g = lis(poche()); enPoche(null); if (g != null) note(g) }

    fun oublie() { travail?.cancel(); envoi?.cancel(); enPoche(null); arret.oublie(); _carte.value = null; _seul.value = null }

    /** Chaque seconde. */
    fun tic(e: EtatVoiture, t: Long = System.currentTimeMillis()) {
        fun frais(pid: Int) = e.mesures[pid]?.takeIf { t - it.a in -5_000..5_000 }?.valeur
        val ou = e.position?.takeIf { t - it.a in -5_000..60_000 }
        this.ou = ou?.let { PointGeo(it.lat, it.lon) }
        val v = frais(Pids.VITESSE) ?: ou?.vitesse?.times(3.6)
        val moteur = frais(Pids.REGIME)?.let { it >= TOURNE }
        roule = (v ?: 0.0) >= ROULE_KMH
        if (roule && _carte.value.let { it?.gainKm != null && !it.note }) noteSeul()
        if (tourne && moteur != true) part()
        tourne = moteur == true
        val x = arret.tic(moteur, v, ou?.let { PointGeo(it.lat, it.lon) }, t) ?: return
        if (!possible() || travail?.isActive == true || envoi?.isActive == true) return
        travail = portee.launch { cherche(x.ou) }
    }

    /** Le réseau revient quelques secondes après le contact : trois essais. */
    private suspend fun cherche(ou: PointGeo) {
        for (essai in 0 until 3) {
            if (essai > 0) delay(15_000)
            val s = stations(ou).getOrElse { null.also { continue } } ?: return
            val p = pompe()
            val vu = if (p?.noteDepuis(ArretStation.ARRET_MS) == true) null else mesure()
            // Déjà noté du téléphone, ou presque aucun carburant brûlé : l'arrêt était pour autre chose.
            if (p?.noteDepuis(ArretStation.ARRET_MS) == true) return
            val paye = p?.montant?.takeIf { PleinPropose.litres(it, s.prix) != null }
            if (paye == null && vu == null && (p?.litres ?: PleinPropose.LITRES_MIN) < PleinPropose.LITRES_MIN) return
            propose(PleinVoiture(
                s.nom, carburant(), s.prix, km() ?: p?.km,
                if (paye != null) PleinPropose.litres(paye, s.prix)!! else Math.round(vu?.litres ?: p?.litres ?: LITRES_DEFAUT).toDouble().coerceIn(1.0, 100.0), paye, gainKm = vu?.km?.toInt(),
            ).avecPrix())
            return
        }
    }

    private var ou: PointGeo? = null

    /** La voiture affiche bien plus d'autonomie qu'avant : un plein, même hors d'une station connue. */
    fun vu(m: PleinMesure) {
        val c = _carte.value
        if (c != null) { if (!c.note) _carte.value = c.copy(litres = if (c.montant == null) Math.round(m.litres).toDouble() else c.litres, gainKm = m.km.toInt()).avecPrix(); return }
        // La recherche en cours le prendra elle-même.
        if (!possible() || travail?.isActive == true || envoi?.isActive == true) return
        travail = portee.launch {
            val p = pompe()
            val deja = p?.note?.takeIf { p.noteDepuis(ArretStation.ARRET_MS) }
            if (deja != null) { repond(deja.litres); return@launch }
            val s = ou?.let { stations(it).getOrNull() }
            val paye = p?.montant?.takeIf { PleinPropose.litres(it, s?.prix) != null }
            propose(PleinVoiture(s?.nom.orEmpty(), carburant(), s?.prix, km() ?: p?.km, if (paye != null) PleinPropose.litres(paye, s?.prix)!! else Math.round(m.litres).toDouble(), paye, gainKm = m.km.toInt()).avecPrix())
        }
    }

    /** Un plein vu par l'autonomie, sans prix de station : le dernier noté. */
    private fun PleinVoiture.avecPrix() = if (prix != null || gainKm == null) this else copy(prix = dernierPrix(), prixStation = false)

    private suspend fun propose(p: PleinVoiture) {
        _carte.value = p
        // En roulant, aucune page ne couvre la route.
        if (p.gainKm != null && roule) { noteSeul(); return }
        delay(CARTE_MS)
        if (_carte.value?.note == false) { if (_carte.value?.gainKm != null) noteSeul() else _carte.value = null }
    }

    private fun noteSeul() {
        val p = _carte.value?.copy(note = true, seul = true) ?: return
        val g = p.geste
        if (g == null) { ferme(); return }
        travail?.cancel()
        enPoche(ecris(g))
        _carte.value = p; _seul.value = p
        envoi = portee.launch {
            delay(ANNULE_MS)
            if (_carte.value?.seul == true) _carte.value = null
            delay(SEUL_MS - ANNULE_MS)
            part()
        }
    }

    /** Le plein noté seul part. Gardé en poche jusque-là : l'autoradio peut s'éteindre avant. */
    private fun part() {
        val g = _seul.value?.geste ?: return
        _seul.value = null
        if (_carte.value?.seul == true) _carte.value = null
        envoi?.cancel()
        envoi = portee.launch {
            val p = withTimeoutOrNull(3_000) { pompe() }
            val deja = p?.note?.takeIf { p.noteDepuis(SEUL_MS + CARTE_MS + 60_000L) }
            enPoche(null)
            if (deja != null) repond(deja.litres) else note(g)
        }
    }

    fun reponse(r: ReponsePlein) {
        if (r == ReponsePlein.Modifier) {
            val s = _seul.value ?: return
            envoi?.cancel(); _seul.value = null
            travail = portee.launch { propose(s.copy(note = false, seul = false)) }
            return
        }
        val p = _carte.value ?: return
        when (r) {
            ReponsePlein.Modifier -> Unit
            ReponsePlein.Fermer -> if (!p.note) { if (p.gainKm != null) noteSeul() else ferme() }
            ReponsePlein.PrixMoins, ReponsePlein.PrixPlus -> if (!p.note) _carte.value = p.changePrix(if (r == ReponsePlein.PrixPlus) 1 else -1)
            ReponsePlein.Moins, ReponsePlein.Plus -> if (!p.note) _carte.value = p.change(if (r == ReponsePlein.Plus) 1 else -1)
            ReponsePlein.Ignorer, ReponsePlein.Exact -> if (!p.note) { if (r == ReponsePlein.Ignorer) repond(null); enPoche(null); ferme() }
            ReponsePlein.Annuler -> { envoi?.cancel(); enPoche(null); if (p.seul) repond(null); _seul.value = null; ferme() }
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
        const val SEUL_MS = 30 * 60_000L
        private const val ROULE_KMH = 10.0
        /** Sans estimation du site : à ajuster avec − et +. */
        const val LITRES_DEFAUT = 40.0
        fun ecris(g: GesteAutoradio.Plein) = "${g.litres};${g.prixLitre ?: ""};${g.km}"
        fun lis(s: String?): GesteAutoradio.Plein? = runCatching {
            val (l, p, k) = s!!.split(';')
            GesteAutoradio.Plein(l.toDouble(), p.ifEmpty { null }?.toDouble(), k.toInt()).takeIf { it.litres in 0.1..100.0 && it.km in 0..ReglesPlein.KM_MAX }
        }.getOrNull()
    }
}
