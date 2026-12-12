package work.igor.explorer.ecrans.etat

// L'état de l'équipe « chercher, lieu, lieux d'Igor » : la recherche, la fiche d'un lieu, les lieux d'Igor, et le
// reste (couche des lieux, avertissements, maison, autour de moi, lieux gardés). Ce que l'utilisateur demande passe par
// les fonctions de ExplorerEtat en bas de ce fichier : elles changent l'état tout de suite et confient le reste
// (igor-geo, Igor) au MoteurChercher par [EtatChercher.demandes].

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import work.igor.commun.explorer.Categorie
import work.igor.commun.explorer.EtatMaison
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.FicheLieu
import work.igor.commun.explorer.FiltreAutour
import work.igor.commun.explorer.GenreCherche
import work.igor.commun.explorer.Incident
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.LieuVu
import work.igor.commun.explorer.MesLieux
import work.igor.commun.explorer.ModeDeplacement
import work.igor.commun.explorer.PlaceNommee
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ResultatRecherche
import work.igor.commun.explorer.Trafic

/** La recherche « Où allez-vous ? » (croquis 59, image 4). */
class EtatRecherche {
    val texte = MutableStateFlow("")
    val resultats = MutableStateFlow<List<ResultatRecherche>>(emptyList())
    val enCours = MutableStateFlow(false)
    /** « Rien trouvé. », « Recherche impossible… » ; null : rien à dire. */
    val message = MutableStateFlow<String?>(null)
    val historique = MutableStateFlow<List<ResultatRecherche>>(emptyList())
    /** Voiture, Transports, À pied, Vélo : gardé, et lu par les itinéraires. */
    val mode = MutableStateFlow(ModeDeplacement.VOITURE)
    /** La tuile « Autour de vous » touchée (elle s'allume). */
    val categorie = MutableStateFlow<Categorie?>(null)
    /**
     * Le genre de lieu cherché dans la zone regardée (12 décembre) : une tuile, ou un mot tapé (« pharmacie ») ; ses lieux
     * dans [lieuxCategorie], les plus proches de [origine] d'abord (le centre de l'écran, ou l'utilisateur s'il y est).
     */
    val genre = MutableStateFlow<GenreCherche?>(null)
    val lieuxCategorie = MutableStateFlow<List<Lieu>>(emptyList())
    val origine = MutableStateFlow<PointGeo?>(null)
    /** « Favoris » touché : la liste des lieux gardés à la place des résultats. */
    val favorisOuverts = MutableStateFlow(false)
}

/** Ce qu'est la fiche ouverte : un lieu, « Ce point » (la carte touchée ailleurs), la maison, un incident. */
enum class SorteFiche { LIEU, CE_POINT, MAISON, INCIDENT }

/** La phrase d'Igor sur le lieu (marquée de l'œil). */
sealed interface PhraseIgor {
    data object Aucune : PhraseIgor
    data object Attente : PhraseIgor
    data class Dite(val texte: String) : PhraseIgor
    data class Echec(val raison: String) : PhraseIgor
}

/** Un lieu touché ou choisi, et sa fiche (croquis 59, image 3). */
class EtatLieu {
    val lieu = MutableStateFlow<Lieu?>(null)
    val fiche = MutableStateFlow<FicheLieu?>(null)
    val sorte = MutableStateFlow(SorteFiche.LIEU)
    val phrase = MutableStateFlow<PhraseIgor>(PhraseIgor.Aucune)
    /** « Recherche des informations… » tant que places/info et place/more n'ont pas répondu. */
    val chargement = MutableStateFlow(false)
    /** « Ce point » : le lieu nommé le plus proche (« près de … »). */
    val pres = MutableStateFlow<String?>(null)
    val incident = MutableStateFlow<Incident?>(null)
    /** Un mot passager (« Gardé », « Impossible de garder : … »). */
    val note = MutableStateFlow<String?>(null)

    internal val _allerVers = MutableSharedFlow<Lieu>(extraBufferCapacity = 4)
    /** « Y aller » : l'équipe des itinéraires écoute ici et ouvre le choix de l'itinéraire (le mode : [EtatRecherche.mode]). */
    val allerVers: SharedFlow<Lieu> = _allerVers
}

/** Ce qu'Igor propose sur la carte (§ 25 : sa réponse {dire, lieux}, épingles cyan). */
class EtatLieuxIgor {
    val question = MutableStateFlow<String?>(null)
    val phrase = MutableStateFlow<String?>(null)
    val lieux = MutableStateFlow<List<Lieu>>(emptyList())
    val enCours = MutableStateFlow(false)
}

/** La couche « Lieux » sur la carte : les familles éteintes (cases du panneau Lieux) et ce qui est dessiné. */
class EtatCoucheLieux {
    val eteintes = MutableStateFlow<Set<Famille>>(emptySet())
    val montres = MutableStateFlow<List<Lieu>>(emptyList())
}

class EtatAlertes {
    val trafic = MutableStateFlow<Trafic?>(null)
}

/** « Autour de moi » (§ 16), rangé dans le panneau Lieux. [cap] : la boussole du téléphone (null sans boussole). */
class EtatAutour {
    val actif = MutableStateFlow(false)
    val filtre = MutableStateFlow(FiltreAutour.TOUT)
    val cap = MutableStateFlow<Double?>(null)
    val lieux = MutableStateFlow<List<Lieu>>(emptyList())
    val vus = MutableStateFlow<List<LieuVu>>(emptyList())
    val enCours = MutableStateFlow(false)
    /** La position est-elle connue ? Sans elle, l'écran le dit : ce n'est pas « rien trouvé ». */
    val positionConnue = MutableStateFlow(true)
}

/** Ce que l'utilisateur demande et que le moteur fait (igor-geo, Igor). */
sealed interface DemandeChercher {
    data class Cherche(val texte: String) : DemandeChercher
    data class Categorie(val c: work.igor.commun.explorer.Categorie) : DemandeChercher
    data class Fiche(val lieu: Lieu) : DemandeChercher
    data class CePoint(val point: PointGeo) : DemandeChercher
    data class Garde(val lieu: Lieu, val place: PlaceNommee?) : DemandeChercher
    data class Retire(val id: String) : DemandeChercher
    data class Igor(val question: String) : DemandeChercher
    data object Autour : DemandeChercher
    data class Retiens(val r: ResultatRecherche) : DemandeChercher
    data object Familles : DemandeChercher
    data object Mode : DemandeChercher
}

/** Le reste de chercher. */
class EtatChercher {
    val couche = EtatCoucheLieux()
    val alertes = EtatAlertes()
    val maison = MutableStateFlow<EtatMaison?>(null)
    val aLaMaison = MutableStateFlow(false)
    val mesLieux = MutableStateFlow(MesLieux.VIDE)
    val autour = EtatAutour()

    internal val _demandes = MutableSharedFlow<DemandeChercher>(extraBufferCapacity = 32)
    val demandes: SharedFlow<DemandeChercher> = _demandes
    internal fun demande(d: DemandeChercher) { _demandes.tryEmit(d) }
}

// --- Ce que l'écran demande ---

/** La saisie : le moteur cherche 600 ms après la dernière frappe, dès 3 caractères. */
fun ExplorerEtat.ecrit(texte: String) {
    recherche.texte.value = texte.take(200)
    recherche.categorie.value = null
    recherche.genre.value = null
    recherche.lieuxCategorie.value = emptyList()
    recherche.favorisOuverts.value = false
    if (texte.isBlank()) { recherche.resultats.value = emptyList(); recherche.message.value = null }
}

/** « Chercher » (la touche Entrée) : tout de suite, même sous 3 caractères. */
fun ExplorerEtat.chercheMaintenant() {
    if (recherche.texte.value.isNotBlank()) chercher.demande(DemandeChercher.Cherche(recherche.texte.value))
}

fun ExplorerEtat.choisisMode(m: ModeDeplacement) { recherche.mode.value = m; chercher.demande(DemandeChercher.Mode) }

/** Une tuile « Autour de vous » : ses lieux dans la zone regardée (ZoneRecherche). */
fun ExplorerEtat.ouvreCategorie(c: Categorie) {
    recherche.categorie.value = c
    recherche.genre.value = work.igor.commun.explorer.ZoneRecherche.deCategorie(c)
    recherche.favorisOuverts.value = false
    recherche.lieuxCategorie.value = emptyList()
    chercher.demande(DemandeChercher.Categorie(c))
}

fun ExplorerEtat.basculeFavoris() {
    recherche.favorisOuverts.value = !recherche.favorisOuverts.value
    recherche.categorie.value = null; recherche.genre.value = null
}

/** Un résultat de la recherche touché : sa fiche (et il entre dans l'historique). */
fun ExplorerEtat.choisisResultat(r: ResultatRecherche) {
    chercher.demande(DemandeChercher.Retiens(r))
    ouvreFiche(MoteurChercher.lieuDe(r))
}

/** La fiche d'un lieu. */
fun ExplorerEtat.ouvreFiche(l: Lieu, sorte: SorteFiche = SorteFiche.LIEU) {
    lieu.lieu.value = l
    lieu.sorte.value = sorte
    lieu.fiche.value = null
    lieu.pres.value = null
    lieu.note.value = null
    lieu.incident.value = null
    lieu.phrase.value = PhraseIgor.Aucune
    panneaux.ouvre(Panneau.LIEU)
    if (sorte == SorteFiche.LIEU) chercher.demande(DemandeChercher.Fiche(l))
}

/** « Y aller » : l'intention, pour l'équipe des itinéraires, et le panneau du choix de l'itinéraire. */
fun ExplorerEtat.allerVers(l: Lieu) {
    chercher.demande(DemandeChercher.Retiens(ResultatRecherche(l.nom, l.infos[work.igor.commun.explorer.Fiches.ADRESSE].orEmpty(), l.position)))
    lieu._allerVers.tryEmit(l)
    // Le choix de l'itinéraire (équipe guidage) part de ce lieu.
    itineraires.allerVers(l)
    panneaux.ouvre(Panneau.ITINERAIRES)
}

/**
 * Un lieu peut devenir une étape (12 décembre) : un trajet est choisi ou guidé, il a moins de 3 étapes, et ce lieu
 * n'est ni sa destination ni déjà une étape (à 30 m près).
 */
fun ExplorerEtat.peutAjouterEtape(l: Lieu): Boolean {
    val d = itineraires.destination.value ?: return false
    if (d.etapes.size >= 3) return false
    fun proche(p: PointGeo) = kotlin.math.abs(p.lat - l.position.lat) < 0.0003 && kotlin.math.abs(p.lon - l.position.lon) < 0.0004
    return !proche(d.position) && d.etapes.none { proche(it.position) }
}

/** « Étape » sur la fiche d'un lieu : il entre dans le trajet, et l'on revient au choix de l'itinéraire (ou au guidage). */
fun ExplorerEtat.ajouteEnEtape(l: Lieu) {
    if (!peutAjouterEtape(l)) return
    val n = (itineraires.destination.value?.etapes?.size ?: 0) + 1
    itineraires.ajouteEtape(l.position, l.nom.ifBlank { "Étape $n" })
    if (guidage.actif.value) panneaux.fermeTout() else panneaux.revientA(Panneau.ITINERAIRES)
}

/** « Chercher une étape » : la recherche par-dessus le choix de l'itinéraire, qui reste en attente. */
fun ExplorerEtat.chercherEtape() = panneaux.ouvre(Panneau.RECHERCHE)

/** « Garder » : gardé s'il ne l'était pas, retiré sinon ; [place] : Maison ou Travail. */
fun ExplorerEtat.basculeGarde(l: Lieu, place: PlaceNommee? = null) {
    val deja = chercher.mesLieux.value.garde(l.nom, l.position)
    chercher.demande(if (deja != null && place == null) DemandeChercher.Retire(deja.id) else DemandeChercher.Garde(l, place))
}

fun ExplorerEtat.retireGarde(id: String) = chercher.demande(DemandeChercher.Retire(id))

/** « Demander à Igor » depuis la recherche : sa réponse et ses lieux sur la carte. */
fun ExplorerEtat.demandeAIgor(question: String) {
    val q = question.trim()
    if (q.isEmpty()) return
    lieuxIgor.question.value = q
    lieuxIgor.phrase.value = null
    lieuxIgor.lieux.value = emptyList()
    lieuxIgor.enCours.value = true
    panneaux.ouvre(Panneau.LIEUX_IGOR)
    chercher.demande(DemandeChercher.Igor(q))
}

fun ExplorerEtat.basculeFamille(f: Famille, allumee: Boolean) {
    val e = chercher.couche.eteintes.value
    chercher.couche.eteintes.value = if (allumee) e - f else e + f
    chercher.demande(DemandeChercher.Familles)
}

fun ExplorerEtat.toutesLesFamilles(allumees: Boolean) {
    chercher.couche.eteintes.value = if (allumees) emptySet() else Famille.entries.toSet()
    chercher.demande(DemandeChercher.Familles)
}

fun ExplorerEtat.autourDeMoi(actif: Boolean) {
    chercher.autour.actif.value = actif
    if (actif) chercher.demande(DemandeChercher.Autour)
}

fun ExplorerEtat.filtreAutour(f: FiltreAutour) { chercher.autour.filtre.value = f; chercher.demande(DemandeChercher.Autour) }
