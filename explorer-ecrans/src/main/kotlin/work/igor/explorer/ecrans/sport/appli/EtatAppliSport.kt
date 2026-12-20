package work.igor.explorer.ecrans.sport.appli

import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.SurvolTrace
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.Materiel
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
    val filtre = MutableStateFlow(FiltreSeance.TOUT)
    val ouverte = MutableStateFlow<SeanceOuverte?>(null)
    /** Le survol en cours (« Passer › » le montre) ; faux une fois posé au départ. */
    val survol = MutableStateFlow(false)
    val casier = MutableStateFlow<List<ObjetCasier>?>(null)
    val materiel = MutableStateFlow<List<Materiel>>(emptyList())
    val collection = MutableStateFlow<CollectionSommets?>(null)
    val territoire = MutableStateFlow<Territoire?>(null)
    val ongletCollection = MutableStateFlow(OngletCollection.SOMMETS)
    /** Ce qui n'a pas pu se lire, dit simplement (« Le cœur ne répond pas. ») ; null : rien à dire. */
    val avis = MutableStateFlow<String?>(null)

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

    fun ferme() { ouverte.value = null; survol.value = false }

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
        else { etat.seances.value = l.seances; etat.records.value = l.records; etat.avis.value = null }
        ou { s.collection() }?.let { etat.collection.value = it }
        ou { s.territoire() }?.let { etat.territoire.value = it }
        ou { s.casier() }?.let { etat.casier.value = it }
        ou { s.materiel() }?.let { etat.materiel.value = it }
    }

    /**
     * Une séance touchée (planche C) : son tracé sur la carte, puis le survol (tout le parcours, le long du tracé, posé au
     * départ) ; une seule fois par minute pour le même tracé. Sans tracé (salle, piscine), la fiche seule.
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
        etat.ouverte.value = SeanceOuverte(r, null, r.apercu, emptyList())
        val d = sport?.let { s -> ou { s.seance(r.id) } }
        val (pts, profil) = d?.let { TraceSeance.de(it.seance.flux) } ?: (r.apercu to emptyList())
        if (etat.ouverte.value?.resume?.id != r.id) return@coroutineScope
        etat.ouverte.value = SeanceOuverte(r, d, pts, profil)
        // Le mot et le territoire arrivent sans retenir le survol.
        if (sport != null) {
            val s = sport
            launch {
                val mot = ou { s.mot(r.id) }
                val gain = ou { s.gain(r.id) }
                etat.ouverte.value?.takeIf { it.resume.id == r.id }?.let { etat.ouverte.value = it.copy(mot = mot, gain = gain) }
            }
        }
        val c = carte ?: return@coroutineScope
        c.lignes(Couche.SEANCE, if (pts.size < 2) emptyList() else listOf(LigneCarte("seance-${r.id}", pts, COULEUR, 5f, halo = true, couleurHalo = COULEUR)))
        if (pts.size < 2) return@coroutineScope
        if (!etat.survolPermis(r.id)) { c.cadre(pts, 96); return@coroutineScope }
        val etapes = if (profil.any { it != null }) SurvolTrace.course(pts, profil) else SurvolTrace.trace(pts, null)
        if (etapes.isEmpty()) { c.cadre(pts, 96); return@coroutineScope }
        etat.survol.value = true
        c.survol(etapes)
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

    companion object { const val COULEUR = "#FF6A2B" }
}
