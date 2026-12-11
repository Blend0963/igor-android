package work.igor.commun.montre

import work.igor.connect.contrat.Accuser
import work.igor.connect.contrat.Annoncer
import work.igor.connect.contrat.DeConnect
import work.igor.connect.contrat.Disponible
import work.igor.connect.contrat.Fichier
import work.igor.connect.contrat.Jour
import work.igor.connect.contrat.Lire
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Seance
import work.igor.connect.contrat.Sorte
import work.igor.connect.contrat.VersConnect
import work.igor.connect.contrat.Wire

/** Ce que l'application a reçu de la montre (pour les alertes et le cache des pages). */
sealed interface RecuMontre {
    data class UnJour(val jour: Jour) : RecuMontre
    data class UneNuit(val nuit: Nuit) : RecuMontre
    data class UneSeance(val seance: Seance) : RecuMontre
    data class UnFit(val id: String) : RecuMontre
    /** Un fichier de la montre gardé tel quel (METRICS, HRV…), avec son type FIT. */
    data class UnBrut(val id: String, val typeFit: Int) : RecuMontre
}

/**
 * La récolte de ce que Connect annonce (contrat, § 4.2) : à `Disponible`, lire la donnée (`Lire`) ; à la réception du
 * fichier, la ranger dans la [FileMontre] ; la file l'envoie au site, puis [accuse] dit à Connect de l'effacer.
 *
 * - Une donnée déjà dans la file n'est pas relue ; une donnée mise de côté (refusée par le site) et annoncée de
 *   nouveau (un nouvel import, un accusé perdu) est relue pour un nouvel essai : le site, ou le lecteur de Connect, a
 *   pu changer depuis. Pas de boucle : le refus suivant l'accuse, et Connect l'efface.
 * - Pleine, la file refuse la donnée (non accusée, elle reste chez Connect), et une annonce n'est même pas lue tant
 *   qu'elle n'y entrerait pas ; quand la file a retrouvé de la place,
 *   [placeRetrouvee] redemande l'annonce à Connect (`Annoncer`), sans attendre une nouvelle liaison.
 * - Une lecture sans réponse est redemandée après [RELECTURE_MS] ; un fichier illisible n'est ni rangé ni accusé (une
 *   version plus récente de l'application saura peut-être le lire), et pas redemandé avant le prochain démarrage.
 * - Aucune valeur n'est notée nulle part : seulement « jour reçu », « séance reçue » par [recu].
 */
class Recolte(
    private val envoyer: (VersConnect) -> Unit,
    private val file: FileMontre,
    private val horloge: () -> Long,
    private val recu: (RecuMontre) -> Unit = {},
) {
    private val enLecture = HashMap<String, Long>()
    private val illisibles = HashSet<String>()
    private var refusParFilePleine = false

    @Synchronized fun message(m: DeConnect) {
        if (m !is Disponible) return
        val id = m.id
        when {
            m.taille > TAILLE_MAX || m.taille < 0 -> return
            id in illisibles || file.contient(id) -> return
            enLecture[id]?.let { horloge() - it < RELECTURE_MS } == true -> return
            // Pleine : pas de lecture (le fichier serait transféré pour être jeté) ; Connect le réannoncera.
            !file.peutPrendre(m.taille) -> refusParFilePleine = true
            else -> { enLecture[id] = horloge(); envoyer(Lire(id)) }
        }
    }

    /** La réponse à `Lire` : l'en-tête et le contenu du fichier (null : le fichier n'a pas pu être lu). */
    fun fichier(f: Fichier, octets: ByteArray?) {
        val decode: Pair<Pair<ElementMontre, ByteArray>, RecuMontre>? = octets?.let {
            when (f.sorte) {
                Sorte.Jour -> Wire.decodeJour(String(it))?.let { j -> ElementsMontre.jour(f.id, j)?.to(RecuMontre.UnJour(j)) }
                Sorte.Nuit -> Wire.decodeNuit(String(it))?.let { n -> ElementsMontre.nuit(f.id, n)?.to(RecuMontre.UneNuit(n)) }
                Sorte.Seance -> Wire.decodeSeance(String(it))?.let { s -> ElementsMontre.seance(f.id, s)?.to(RecuMontre.UneSeance(s)) }
                Sorte.Fit -> ElementsMontre.fit(f.id, it)?.to(RecuMontre.UnFit(f.id))
                // Un fichier gardé tel quel (METRICS, HRV…) : il part au site avec son type, sans être lu ici.
                Sorte.Brut -> ElementsMontre.brut(f.id, f.typeFit, it)?.to(RecuMontre.UnBrut(f.id, f.typeFit!!))
            }
        }
        synchronized(this) {
            enLecture.remove(f.id)
            if (decode == null) illisibles += f.id
        }
        val (element, quoi) = decode ?: return
        // Pleine : rien n'est accusé, la donnée reste chez Connect et sera annoncée de nouveau.
        if (file.ajoute(element.first, element.second)) recu(quoi)
        else synchronized(this) { refusParFilePleine = true }
    }

    /** Après un envoi : si la file a refusé une donnée faute de place et en a de nouveau, Connect réannonce tout. */
    fun placeRetrouvee() {
        val annoncer = synchronized(this) { (refusParFilePleine && file.aDeLaPlace()).also { if (it) refusParFilePleine = false } }
        if (annoncer) envoyer(Annoncer)
    }

    /** Le site a la donnée (ou Igor la garde de côté) : Connect peut l'effacer. */
    fun accuse(id: String) = envoyer(Accuser(id))

    /** « Oublier la montre » : ce qui était en route s'oublie aussi. */
    @Synchronized fun oublie() { enLecture.clear(); illisibles.clear(); refusParFilePleine = false }

    companion object {
        const val RELECTURE_MS = 2 * 60_000L
        /** Une donnée plus grosse ne passe pas (une journée fait quelques centaines de Ko, une séance quelques Mo). */
        const val TAILLE_MAX = 64L * 1024 * 1024
    }
}
