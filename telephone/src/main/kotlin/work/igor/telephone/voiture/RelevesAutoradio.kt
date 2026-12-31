package work.igor.telephone.voiture

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.Porte
import work.igor.commun.voiture.CodeVu
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Horloge
import work.igor.voiture.Memoire
import work.igor.voiture.android.Releves
import work.igor.voiture.ecrans.CarteNotee
import work.igor.voiture.obd.ChoixMesures
import work.igor.voiture.obd.QuestionsRares
import work.igor.voiture.releve.EnregistreurReleve
import work.igor.voiture.releve.EnvoiReleves
import java.io.File

/**
 * Les relevés des trajets de l'autoradio (croquis 245) : l'enregistreur, son envoi, et la carte d'un code apparu ou d'un
 * moment noté. Rien d'Android ici : essayé dans RelevesAutoradioTest.
 */
class RelevesAutoradio(dossier: File, private val memoire: Memoire, private val horloge: Horloge, private val porte: () -> Porte?) : Releves {
    /** Vit avec le processus : ce que la voiture a refusé de dire n'est pas redemandé à chaque reconnexion. */
    val questions = QuestionsRares(memoire)
    // Le choix des mesures ne change qu'à la reconnexion : relu une fois par minute.
    private var rapides: Set<Int> = emptySet()
    private var rapidesA: Long? = null
    private val enregistreur = EnregistreurReleve(dossier, horloge) {
        val t = horloge.ecoule()
        if (rapidesA.let { it == null || t - it >= 60_000L }) { rapides = ChoixMesures.aLire(memoire).first.toSet(); rapidesA = t }
        rapides
    }
    private val envoi = EnvoiReleves(enregistreur, horloge) { questions.serie }

    private val _carte = MutableStateFlow<CarteNotee?>(null)
    val carte: StateFlow<CarteNotee?> = _carte.asStateFlow()
    /** Celles qui attendent leur tour, avec l'heure écoulée où elles ne valent plus rien. */
    private val suite = ArrayDeque<Pair<CarteNotee, Long>>()
    private var perimeA = 0L

    override fun seconde(e: EtatVoiture): Boolean {
        tic()
        return enregistreur.seconde(e.trajet, e.dernierTrajet?.id, e.mesures)
    }

    override fun code(c: CodeVu) {
        val connu = enregistreur.connu(c.code)
        enregistreur.code(c)
        if (!connu) montre(CarteNotee.code(c, enregistreur.enregistre))
    }

    override suspend fun envoie(): Long? = envoi.envoie(porte())

    /** L'ordre « moment » du site. */
    fun moment(texte: String) = montre(CarteNotee.moment(texte, horloge.maintenant(), enregistreur.enregistre))

    @Synchronized private fun montre(c: CarteNotee) {
        suite.addLast(c to horloge.ecoule() + CarteNotee.VIE_MS)
        while (suite.size > ATTENTE_MAX) suite.removeFirst()
        if (_carte.value == null) suivante()
    }

    /** L'écran a montré la carte [cle] le temps voulu. */
    @Synchronized fun montree(cle: String) { if (_carte.value?.cle == cle) suivante() }

    /** Une carte jamais montrée (consigne, autre écran) finit par céder. */
    @Synchronized fun tic() { if (_carte.value != null && horloge.ecoule() >= perimeA) suivante() }

    private fun suivante() {
        while (true) {
            val (c, fin) = suite.removeFirstOrNull() ?: break
            if (horloge.ecoule() < fin) { perimeA = fin; _carte.value = c; return }
        }
        _carte.value = null
    }

    /** Une autre voiture, ou de nouvelles mesures : ce qu'elle sait dire est redemandé. */
    fun rescanne() = questions.oublie()

    fun oublie() {
        enregistreur.oublie()
        questions.oublie()
        synchronized(this) { suite.clear(); _carte.value = null }
    }

    private companion object { const val ATTENTE_MAX = 3 }
}
