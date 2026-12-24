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
    /**
     * Le résultat montré sur la carte (22 décembre) : Entrée sur un lieu précis, ou un résultat touché ; son épingle
     * reste tant que la recherche n'est pas effacée.
     */
    val montre = MutableStateFlow<ResultatRecherche?>(null)
    /**
     * La feuille repliée sur ses résultats (Entrée sur un genre de lieu, « boulangerie ») : la carte montre les épingles,
     * la liste reste sous la saisie. Écrire, effacer ou « Déplier » la rouvre en entier.
     */
    val repliee = MutableStateFlow(false)
    /** Le numéro de la saisie : chaque frappe (et la croix) l'augmente ; une recherche partie avant est abandonnée. */
    @Volatile var saisie: Int = 0; internal set
    /** Favoris touché : la liste des lieux gardés à la place des résultats. */
    val favorisOuverts = MutableStateFlow(false)
    /** Maison ou Travail à définir (12 décembre) : le premier lieu choisi (un résultat, la carte touchée) le devient. */
    val aDefinir = MutableStateFlow<PlaceNommee?>(null)
    /** La case Maison ou Travail appuyée longtemps : « Changer » ou « Retirer ». */
    val menuMonLieu = MutableStateFlow<PlaceNommee?>(null)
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
    /** Les modes de transport montrés (croquis 162) : stations (Lieux) et lignes (Calques) ensemble. */
    val modesTransport = MutableStateFlow(work.igor.commun.explorer.FiltreTransports.TOUT)
    val montres = MutableStateFlow<List<Lieu>>(emptyList())
    /** Tous les lieux d'igor-geo autour de la vue, sans filtre : la maquette (croquis 200) y complète ceux de sa carte. */
    val alentour = MutableStateFlow<List<Lieu>>(emptyList())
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
    /** [valide] : la touche Entrée ; le résultat est alors montré sur la carte (RechercheSurCarte). */
    data class Cherche(val texte: String, val valide: Boolean = false) : DemandeChercher
    /** La carte va au résultat choisi, au zoom de sa nature. */
    data class Montre(val r: ResultatRecherche) : DemandeChercher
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
    data object ModesTransport : DemandeChercher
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
    recherche.saisie++
    recherche.categorie.value = null
    recherche.genre.value = null
    recherche.lieuxCategorie.value = emptyList()
    recherche.favorisOuverts.value = false
    // Ce qui était montré sur la carte s'en va avec la recherche (la croix retire les épingles) ; la feuille se rouvre.
    recherche.montre.value = null
    recherche.repliee.value = false
    if (texte.isBlank()) { recherche.resultats.value = emptyList(); recherche.message.value = null }
}

/**
 * « Chercher » (la touche Entrée) : tout de suite, même sous 3 caractères, et le résultat est montré sur la carte
 * (22 décembre) : un lieu précis → la carte y va, son épingle, sa fiche ; un genre de lieu → la feuille se replie sur
 * la liste, la carte se cadre sur les épingles du secteur.
 */
fun ExplorerEtat.chercheMaintenant() {
    val texte = recherche.texte.value
    if (texte.isBlank()) return
    // Pendant un guidage la carte suit la voiture : rien à cadrer, la feuille reste entière.
    if (!guidage.actif.value && work.igor.commun.explorer.RechercheSurCarte.decide(texte, null) is work.igor.commun.explorer.RechercheSurCarte.DesLieux) recherche.repliee.value = true
    chercher.demande(DemandeChercher.Cherche(texte, valide = true))
}

/** « Déplier » : la feuille repliée sur ses résultats redevient toute la recherche. */
fun ExplorerEtat.deplieRecherche() { recherche.repliee.value = false }

/** Le mode choisi dans la recherche : il vaut aussi pour « Y aller » (croquis 122 : le dernier mode choisi est retenu). */
fun ExplorerEtat.choisisMode(m: ModeDeplacement) {
    recherche.mode.value = m; chercher.demande(DemandeChercher.Mode)
    work.igor.commun.explorer.guidage.ModeTrajet.entries.firstOrNull { it.cle == m.cle }?.let(itineraires::retiensMode)
}

/** Le mode choisi sur la fiche (croquis 122, écran 1) : retenu pour « Y aller », et la recherche le suit. */
fun ExplorerEtat.choisisModeTrajet(m: work.igor.commun.explorer.guidage.ModeTrajet) {
    itineraires.retiensMode(m)
    if (recherche.mode.value.cle != m.cle) { recherche.mode.value = ModeDeplacement.de(m.cle); chercher.demande(DemandeChercher.Mode) }
}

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

/**
 * Un résultat de la recherche touché (ou le premier, à la touche Entrée) : la carte y va et pose son épingle, sa fiche
 * s'ouvre (et il entre dans l'historique).
 */
fun ExplorerEtat.choisisResultat(r: ResultatRecherche) {
    chercher.demande(DemandeChercher.Retiens(r))
    recherche.montre.value = r
    chercher.demande(DemandeChercher.Montre(r))
    choisisLieu(MoteurChercher.lieuDe(r))
}

/**
 * Un lieu choisi dans la recherche ou sur la carte : sa fiche ; et si Maison ou Travail attend d'être défini, il le
 * devient (la fiche dit « Gardé comme Travail »). Un point sans nom (« Ce point ») est gardé sous le nom de la place.
 */
fun ExplorerEtat.choisisLieu(l: Lieu, sorte: SorteFiche = SorteFiche.LIEU) {
    // Un bout du trajet se choisit (croquis 180) : le lieu touché sur la carte le devient.
    if (boutAttendu()) { poseBout(l); return }
    val p = recherche.aDefinir.value.takeIf { attendMonLieu() }
    annuleMonLieu()
    ouvreFiche(l, sorte)
    if (p != null) {
        chercher.demande(DemandeChercher.Garde(if (sorte == SorteFiche.CE_POINT || l.nom.isBlank()) l.copy(nom = nomMonLieu(p)) else l, p))
    }
}

// --- Maison et Travail (12 décembre : « il connaît ma maison, mais pas mon travail ») ---

fun nomMonLieu(p: PlaceNommee): String = when (p) { PlaceNommee.MAISON -> "Maison"; PlaceNommee.TRAVAIL -> "Travail" }

/** L'invite de la recherche pendant que l'on définit Maison ou Travail. */
fun inviteMonLieu(p: PlaceNommee): String = when (p) {
    PlaceNommee.MAISON -> "Votre maison : cherchez une adresse ou touchez la carte"
    PlaceNommee.TRAVAIL -> "Votre travail : cherchez une adresse ou touchez la carte"
}

/** Maison ou Travail, s'il est défini : gardé (igor-geo ou l'appareil), et pour la maison, celle de Home Assistant. */
fun ExplorerEtat.monLieu(p: PlaceNommee): Lieu? = when (p) {
    PlaceNommee.MAISON -> chercher.mesLieux.value.maison?.let(MoteurChercher::lieuDe)
        ?: chercher.maison.value?.maison?.let { Lieu("maison", it.centre, "", "house", it.nom, 1) }
    PlaceNommee.TRAVAIL -> chercher.mesLieux.value.travail?.let(MoteurChercher::lieuDe)
}

/** La case Maison ou Travail touchée : sa fiche ; pas encore définie, la recherche l'attend. */
fun ExplorerEtat.toucheMonLieu(p: PlaceNommee) {
    recherche.menuMonLieu.value = null
    val l = monLieu(p)
    if (l != null) ouvreFiche(l) else definisMonLieu(p)
}

/** Appuyée longtemps : « Changer » ou « Retirer » si elle est définie ; sinon, la définir. */
fun ExplorerEtat.appuiLongMonLieu(p: PlaceNommee) {
    if (monLieu(p) != null) recherche.menuMonLieu.value = p else definisMonLieu(p)
}

fun ExplorerEtat.changeMonLieu(p: PlaceNommee) = definisMonLieu(p)

/** « Retirer » : la place gardée s'en va (la maison de Home Assistant, elle, reste : elle n'est pas gardée ici). */
fun ExplorerEtat.retireMonLieu(p: PlaceNommee) {
    recherche.menuMonLieu.value = null
    if (peutRetirerMonLieu(p)) chercher.demande(DemandeChercher.Retire(p.cle))
}

/** La recherche s'ouvre et attend le lieu : un résultat choisi, ou la carte touchée (appui court ou long). */
fun ExplorerEtat.definisMonLieu(p: PlaceNommee) {
    recherche.menuMonLieu.value = null
    recherche.favorisOuverts.value = false
    ecrit("")
    recherche.aDefinir.value = p
    if (panneaux.ouvert.value != Panneau.RECHERCHE) panneaux.ouvre(Panneau.RECHERCHE)
}

fun ExplorerEtat.annuleMonLieu() { recherche.aDefinir.value = null; recherche.menuMonLieu.value = null }

/** Maison ou Travail attend d'être défini, et la recherche qui l'attend est ouverte (sinon l'attente ne vaut plus). */
fun ExplorerEtat.attendMonLieu(): Boolean = recherche.aDefinir.value != null && panneaux.ouvert.value == Panneau.RECHERCHE

/** « Retirer » n'a de sens que pour une place gardée (la maison de Home Assistant, elle, ne se retire pas d'ici). */
fun ExplorerEtat.peutRetirerMonLieu(p: PlaceNommee): Boolean = chercher.mesLieux.value.let {
    when (p) { PlaceNommee.MAISON -> it.maison != null; PlaceNommee.TRAVAIL -> it.travail != null }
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
    // Le choix de l'itinéraire (équipe guidage) part de ce lieu, dans le mode retenu (croquis 122).
    itineraires.allerVers(l.position, l.nom.ifBlank { "Ce lieu" }, itineraires.prefere.value)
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
fun ExplorerEtat.chercherEtape() { annuleMonLieu(); panneaux.ouvre(Panneau.RECHERCHE) }

/** « Garder » : gardé s'il ne l'était pas, retiré sinon ; [place] : Maison ou Travail. */
fun ExplorerEtat.basculeGarde(l: Lieu, place: PlaceNommee? = null) {
    val deja = chercher.mesLieux.value.garde(l.nom, l.position)
    // « Ce point » gardé comme Maison ou Travail prend le nom de la place.
    val nomme = if (place != null && (lieu.sorte.value == SorteFiche.CE_POINT && lieu.lieu.value?.id == l.id || l.nom.isBlank())) l.copy(nom = nomMonLieu(place)) else l
    chercher.demande(if (deja != null && place == null) DemandeChercher.Retire(deja.id) else DemandeChercher.Garde(nomme, place))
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

/** Croquis 162 : montrer ou cacher un mode de transport ; le dernier montré reste. */
fun ExplorerEtat.basculeModeTransport(m: work.igor.commun.explorer.ModeTransport) {
    chercher.couche.modesTransport.value = work.igor.commun.explorer.FiltreTransports.bascule(chercher.couche.modesTransport.value, m)
    chercher.demande(DemandeChercher.ModesTransport)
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
