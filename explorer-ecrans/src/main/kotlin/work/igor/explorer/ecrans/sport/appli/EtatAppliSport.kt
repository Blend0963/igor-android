package work.igor.explorer.ecrans.sport.appli

import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.EquipementSeance
import work.igor.commun.montre.GestesCasier
import work.igor.commun.montre.Materiel
import work.igor.commun.montre.SetMateriel
import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.Record
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.montre.SeanceResume
import work.igor.commun.montre.Territoire
import work.igor.commun.sport.FiltreSeance
import work.igor.commun.sport.OngletSport
import work.igor.commun.sport.SportPourAppli
import work.igor.commun.sport.TraceSeance
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.LigneCarte

/** Les onglets de la collection (planche F). */
enum class OngletCollection(val titre: String) { SOMMETS("Sommets"), TERRITOIRE("Territoire"), RECORDS("Records"), PISTES("Pistes") }

/** Ce que montre une séance ouverte : sa fiche (sur la carte), ses courbes, ou le renommage (pleine page). */
enum class VueSeance { FICHE, COURBES, RENOMMER }

/** Une séance ouverte : son détail, son tracé et son profil (pour la carte, le survol et la planche D). */
data class SeanceOuverte(
    val resume: SeanceResume, val detail: SeanceDetail?, val points: List<PointGeo>, val profil: List<Double?>,
    /** Le mot d'Igor et le territoire découvert, lus au cœur après la séance ; null : rien (ou pas encore). */
    val mot: work.igor.commun.montre.MotIgor? = null, val gain: work.igor.commun.montre.GainTerritoire? = null,
)

/**
 * L'état de l'application Igor Sport (croquis 149) hors de la carte : l'onglet, les séances, le casier, la collection.
 * La carte garde son propre état (ExplorerEtat en mode Sport). Rien n'est gardé sur l'appareil : tout se relit au cœur.
 */
class EtatAppliSport(private val horloge: () -> Long = System::currentTimeMillis) {
    val onglet = MutableStateFlow(OngletSport.ACCUEIL)
    val seances = MutableStateFlow<List<SeanceResume>?>(null)
    val records = MutableStateFlow<List<Record>>(emptyList())
    /** La suite de la liste (les séances plus anciennes) ; null : tout est là. */
    val suite = MutableStateFlow<Long?>(null)
    /** Les activités remarquées seules par la montre (14 jours) : en bas des séances, discrètes. */
    val detections = MutableStateFlow<List<work.igor.commun.montre.DetectionSite>>(emptyList())
    /** La séance ouverte montre sa fiche, ses courbes ou le renommage. */
    val vueSeance = MutableStateFlow(VueSeance.FICHE)
    /** Le bilan de l'année, ouvert par-dessus l'accueil. */
    val bilanOuvert = MutableStateFlow(false)
    val filtre = MutableStateFlow(FiltreSeance.TOUT)
    val ouverte = MutableStateFlow<SeanceOuverte?>(null)
    /** La hauteur du volet de la séance au téléphone : il s'ouvre bas, le tracé se voit d'abord (croquis 164, B). */
    val cranSeance = MutableStateFlow(CranFiche.BASSE)
    /** La place libre de la carte quand une séance est ouverte (en dp) : l'écran la donne (la fiche couvre le bas). */
    val margesSeance = MutableStateFlow(work.igor.commun.explorer.MargesCadre(96))
    /** Le survol en cours (« Passer › » le montre) ; faux une fois posé au départ. */
    val survol = MutableStateFlow(false)
    val casier = MutableStateFlow<List<ObjetCasier>?>(null)
    val materiel = MutableStateFlow<List<Materiel>>(emptyList())
    /** Les sets du casier (partie 2, 20 décembre 2026). */
    val sets = MutableStateFlow<List<work.igor.commun.montre.SetMateriel>>(emptyList())
    val collection = MutableStateFlow<CollectionSommets?>(null)
    val territoire = MutableStateFlow<Territoire?>(null)
    val ongletCollection = MutableStateFlow(OngletCollection.SOMMETS)
    /** Ce qui n'a pas pu se lire, dit simplement (« Le cœur ne répond pas. ») ; null : rien à dire. */
    val avis = MutableStateFlow<String?>(null)
    /** La page Sorties, ouverte par-dessus l'accueil (croquis 145 D) ; son état survit aux changements d'onglet. */
    val sortiesOuvertes = MutableStateFlow(false)
    val sortiesEtat = EtatSorties()

    /** Le dernier tracé survolé et quand : pas de second survol du même tracé dans la minute (planche C). */
    private var dernierSurvol: Pair<String, Long>? = null

    /** Vrai si ce tracé doit être survolé maintenant (et le retient) ; faux s'il l'a été il y a moins d'une minute. */
    fun survolPermis(id: String): Boolean {
        val m = horloge()
        val d = dernierSurvol
        if (d != null && d.first == id && m - d.second < SURVOL_REPOS_MS) return false
        dernierSurvol = id to m
        return true
    }

    fun ferme() { ouverte.value = null; cranSeance.value = CranFiche.BASSE; survol.value = false; vueSeance.value = VueSeance.FICHE }

    companion object { const val SURVOL_REPOS_MS = 60_000L }
}

/**
 * Ce qui lit le cœur et pose les séances sur la carte. [sport] null (captures, pas appairé) : rien ne se lit, l'avis le dit.
 */
class MoteurAppliSport(private val etat: EtatAppliSport, private val sport: SportPourAppli?, private val carte: Carte?) {
    private suspend fun <T> ou(f: suspend () -> T): T? = try { f() } catch (x: CancellationException) { throw x } catch (_: Exception) { null }

    suspend fun charge() {
        val s = sport ?: run { etat.avis.value = "Ouvrez d'abord Igor pour appairer ce téléphone."; return }
        val l = ou { s.seances(null, 40) }
        if (l == null) etat.avis.value = "Le cœur d'Igor ne répond pas : réessayez dans un instant."
        else { etat.seances.value = l.seances; etat.records.value = l.records; etat.suite.value = l.suite; etat.avis.value = null }
        ou { s.detections() }?.let { etat.detections.value = it.detections }
        ou { s.collection() }?.let { etat.collection.value = it }
        ou { s.territoire() }?.let { etat.territoire.value = it }
        ou { s.casier() }?.let { etat.casier.value = it }
        ou { s.materiel() }?.let { etat.materiel.value = it }
        ou { s.sets() }?.let { etat.sets.value = it }
    }

    /**
     * Une séance touchée : son tracé sur la carte, et la carte posée tout de suite sur la séance, départ compris, comme
     * « Montrer sur la carte » (demande du 20 décembre : plus de survol automatique, « Revoir » le garde). Sans tracé
     * (salle, piscine), la fiche seule.
     */
    /**
     * Une de mes séances touchée sur la carte (croquis 156) : sa fiche, sur l'onglet Séances. Le résumé vient de la liste
     * déjà lue, sinon du cœur ; faux si rien ne se lit (la carte reste telle quelle).
     */
    suspend fun ouvreId(id: String): Boolean {
        val r = etat.seances.value?.firstOrNull { it.id == id } ?: sport?.let { s -> ou { s.seance(id) } }?.resume ?: return false
        etat.onglet.value = OngletSport.SEANCES
        ouvre(r)
        return true
    }

    suspend fun ouvre(r: SeanceResume): Unit = kotlinx.coroutines.coroutineScope {
        etat.survol.value = false
        etat.cranSeance.value = CranFiche.BASSE
        etat.ouverte.value = SeanceOuverte(r, null, r.apercu, emptyList())
        // L'aperçu d'abord : la carte part vers la séance sans attendre le détail.
        carte?.let { c -> pose(c, r, r.apercu) }
        val d = sport?.let { s -> ou { s.seance(r.id) } }
        val (pts, profil) = d?.let { TraceSeance.de(it.seance.flux) } ?: (r.apercu to emptyList())
        if (etat.ouverte.value?.resume?.id != r.id) return@coroutineScope
        etat.ouverte.value = SeanceOuverte(r, d, pts, profil)
        // Le mot et le territoire arrivent ensuite.
        if (sport != null) {
            val s = sport
            launch {
                val mot = ou { s.mot(r.id) }
                val gain = ou { s.gain(r.id) }
                etat.ouverte.value?.takeIf { it.resume.id == r.id }?.let { etat.ouverte.value = it.copy(mot = mot, gain = gain) }
            }
        }
        carte?.let { c -> if (pts !== r.apercu) pose(c, r, pts) }
    }

    private fun pose(c: Carte, r: SeanceResume, pts: List<PointGeo>) {
        c.lignes(Couche.SEANCE, if (pts.size < 2) emptyList() else listOf(LigneCarte("seance-${r.id}", pts, COULEUR, 5f, halo = true, couleurHalo = COULEUR)))
        // Cadrée quand la carte a sa taille, dans la place que la fiche laisse libre (l'ancien cadrage partait trop tôt :
        // la carte restait sur l'Europe, retour du 20 décembre).
        if (pts.size >= 2) c.cadreTrace(pts, etat.margesSeance.value, en3d = false)
    }

    /** Le volet a changé de cran (ou l'écran de taille) : le tracé est recadré dans la place laissée libre. */
    fun recadre() {
        val pts = etat.ouverte.value?.points ?: return
        if (pts.size >= 2) carte?.cadreTrace(pts, etat.margesSeance.value, en3d = false)
    }

    /** « Passer › » : la caméra se pose tout de suite au départ. */
    fun passe() {
        val o = etat.ouverte.value ?: return
        etat.survol.value = false
        val pts = o.points
        val pied = if (o.profil.any { it != null }) work.igor.commun.explorer.VueDuPied.course(pts, o.profil) else null
        if (pied != null) carte?.vueDuPied(pied) else if (pts.size >= 2) carte?.cadre(pts, 96)
    }

    fun efface() { carte?.lignes(Couche.SEANCE, emptyList()); etat.ferme() }

    /** « Plus anciennes › » : la suite de la liste, ajoutée au bout (sans doublon) ; faux si rien n'a pu se lire. */
    suspend fun plus(): Boolean {
        val s = sport ?: return false
        val avant = etat.suite.value ?: return false
        val l = ou { s.seances(avant, 40) } ?: return false
        val deja = etat.seances.value.orEmpty().map { it.id }.toSet()
        etat.seances.value = etat.seances.value.orEmpty() + l.seances.filter { it.id !in deja }
        etat.suite.value = l.suite
        return true
    }

    /** Renomme et range la séance ouverte ; la liste et la fiche suivent ce que le cœur a gardé. Rend le problème, ou null. */
    suspend fun renomme(nom: String?, categorie: work.igor.commun.montre.Categorie): String? {
        val s = sport ?: return "Ouvrez d'abord Igor pour appairer ce téléphone."
        val o = etat.ouverte.value ?: return null
        val (n, k) = ou { s.renomme(o.resume.id, nom, categorie) } ?: return "Le nom n'a pas pu être gardé : le cœur d'Igor ne répond pas."
        val r = o.resume.copy(nom = n, categorie = k)
        etat.seances.value = etat.seances.value?.map { if (it.id == r.id) r else it }
        etat.ouverte.value = o.copy(resume = r, detail = o.detail?.copy(resume = o.detail.resume.copy(nom = n, categorie = k)))
        etat.vueSeance.value = VueSeance.FICHE
        return null
    }

    /** Efface pour de bon la séance ouverte (après confirmation à l'écran). Rend le problème, ou null. */
    suspend fun supprime(): String? {
        val s = sport ?: return "Ouvrez d'abord Igor pour appairer ce téléphone."
        val o = etat.ouverte.value ?: return null
        ou { s.efface(o.resume.id) } ?: return "L'effacement n'a pas pu se faire : le cœur d'Igor ne répond pas."
        etat.seances.value = etat.seances.value?.filter { it.id != o.resume.id }
        efface()
        return null
    }

    /** Les photos gardées au cœur pour cette séance ; null : le cœur ne répond pas. */
    suspend fun photos(seance: String): List<work.igor.commun.montre.PhotoSite>? = sport?.let { s -> ou { s.photos(seance) } }

    /** Les octets d'une photo (vignette à l'écran) ; null : illisible. */
    suspend fun photo(seance: String, pid: String): ByteArray? = sport?.let { s -> ou { s.photo(seance, pid) } }

    /** Retire une photo du cœur ; faux si cela n'a pas pu se faire. */
    suspend fun retirePhoto(seance: String, pid: String): Boolean = sport?.let { s -> ou { s.retirePhoto(seance, pid) } } != null

    /** Le bilan d'une année (planche du bilan) ; null : rien, ou le cœur ne répond pas. */
    suspend fun bilan(annee: Int): work.igor.commun.montre.BilanMontre? = sport?.let { s -> ou { s.bilan(annee) } }

    /** Écrit l'objectif de la saison (1 à 1 000 ; null le retire), puis relit la collection. */
    suspend fun objectif(n: Int?): Boolean {
        val s = sport ?: return false
        if (ou { s.ecrisObjectif(n) } == null) return false
        ou { s.collection() }?.let { etat.collection.value = it }
        return true
    }

    /** Ajoute un objet au casier (liste entière réécrite, 20 au plus), puis relit le casier. */
    suspend fun ajoute(m: Materiel): String? {
        val s = sport ?: return "Ouvrez d'abord Igor pour appairer ce téléphone."
        val l = etat.materiel.value
        if (l.size >= Materiel.MAX) return "Le casier est plein (${Materiel.MAX} objets)."
        if (ou { s.ecrisMateriel(l + m) } == null) return "Le cœur d'Igor ne répond pas : rien n'est gardé."
        etat.materiel.value = l + m
        ou { s.casier() }?.let { etat.casier.value = it }
        return null
    }

    /* ----- Le casier, partie 2 : retirer, effacer, sets, équipement d'une séance, set prévu ----- */

    private suspend fun ecrisListe(l: List<Materiel>): String? {
        val s = sport ?: return "Ouvrez d'abord Igor pour appairer ce téléphone."
        if (ou { s.ecrisMateriel(l) } == null) return "Le cœur d'Igor ne répond pas : rien n'est changé."
        etat.materiel.value = l
        ou { s.casier() }?.let { etat.casier.value = it }
        return null
    }

    /** Retire un objet (il reste dans l'historique) ; rend le problème, ou null. */
    suspend fun retire(id: String) = ecrisListe(GestesCasier.retire(etat.materiel.value, id))
    suspend fun remet(id: String) = ecrisListe(GestesCasier.remet(etat.materiel.value, id))

    /** Efface un objet pour de bon ; les sets qui le portaient le perdent aussi. */
    suspend fun effaceObjet(id: String): String? {
        val (l, sets) = GestesCasier.efface(etat.materiel.value, etat.sets.value, id)
        ecrisListe(l)?.let { return it }
        if (sets != etat.sets.value) ecrisSets(sets)?.let { return it }
        return null
    }

    private suspend fun ecrisSets(l: List<SetMateriel>): String? {
        val s = sport ?: return "Ouvrez d'abord Igor pour appairer ce téléphone."
        if (ou { s.ecrisSets(l) } == null) return "Le cœur d'Igor ne répond pas : le set n'est pas gardé."
        etat.sets.value = l
        ou { s.casier() }?.let { etat.casier.value = it }
        return null
    }

    /** Garde un set (nouveau ou changé) ; 10 au plus ; un seul « par défaut » par sport. */
    suspend fun gardeSet(set: SetMateriel): String? {
        val l = etat.sets.value
        if (l.none { it.id == set.id } && l.size >= SetMateriel.MAX) return "Dix sets au plus."
        return ecrisSets(GestesCasier.garde(l, set))
    }

    suspend fun effaceSet(id: String) = ecrisSets(etat.sets.value.filter { it.id != id })

    /** L'équipement porté pendant une séance ; null : inconnu ou cœur muet. */
    suspend fun equipement(seance: String): EquipementSeance? = sport?.let { s -> ou { s.equipement(seance) } }

    /** Pose un set ou des objets cochés ; null les deux : le choix par défaut. Rend le nouvel équipement, ou null. */
    suspend fun choisisEquipement(seance: String, set: String?, objets: List<String>?): EquipementSeance? {
        val s = sport ?: return null
        val e = ou { s.choisisEquipement(seance, set, objets) } ?: return null
        ou { s.casier() }?.let { etat.casier.value = it }
        return e
    }

    companion object { const val COULEUR = "#FF6A2B" }
}
