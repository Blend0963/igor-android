package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.SiteException
import work.igor.commun.explorer.Alertes
import work.igor.commun.explorer.Autour
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Categorie
import work.igor.commun.explorer.DemandePhrase
import work.igor.commun.explorer.CoucheLieux
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.Epingles
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.GenreCherche
import work.igor.commun.explorer.RechercheSurCarte
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.FicheLieu
import work.igor.commun.explorer.Fiches
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.Genres
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.GeoException
import work.igor.commun.explorer.Historique
import work.igor.commun.explorer.IgorPourExplorer
import work.igor.commun.explorer.Incident
import work.igor.commun.explorer.InviteIgor
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.LieuxEnRoute
import work.igor.commun.explorer.LieuGarde
import work.igor.commun.explorer.LieuxGardes
import work.igor.commun.explorer.LieuxGardesGeo
import work.igor.commun.explorer.LieuxGardesLocaux
import work.igor.commun.explorer.LieuxTuile
import work.igor.commun.explorer.Maisons
import work.igor.commun.explorer.ModeDeplacement
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.PlaceNommee
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.PointInteret
import work.igor.commun.explorer.RegleRecherche
import work.igor.commun.explorer.ResultatRecherche
import work.igor.commun.explorer.Tuile
import work.igor.commun.explorer.ZoneRecherche
import work.igor.commun.explorer.ZoneVisible
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.LigneCarte
import work.igor.explorer.ecrans.carte.PointCarte
import java.text.Normalizer
import java.time.LocalDateTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Le moteur de chercher : ce que l'écran demande (EtatChercher.demandes) et ce que la carte raconte (touches,
 * caméra, position) devient des appels à igor-geo et à Igor, puis de l'état et des points sur la carte :
 * LIEUX (la bibliothèque d'Igor et les points d'intérêt d'igor-geo, en complément de ceux de Mapbox, que le fond
 * montre lui-même et dont le toucher arrive ici en [Touche.Poi]), CATEGORIES (une tuile « Autour de vous », autour de moi),
 * LIEUX_IGOR (cyan), ALERTES (incidents, fermetures), MAISON et ZONE, LIEU_CHOISI.
 *
 * [suis] tourne tant que l'écran est là. Toute réponse d'igor-geo ou d'Igor peut manquer : l'écran le dit, rien ne casse.
 */
class MoteurChercher(
    private val etat: ExplorerEtat,
    private val geo: Geo,
    private val carte: Carte,
    private val igor: IgorPourExplorer?,
    private val memoire: MemoireChercher,
    private val horloge: () -> Long = System::currentTimeMillis,
    private val maintenant: () -> LocalDateTime = LocalDateTime::now,
    private val gardes: LieuxGardes = LieuxGardesGeo(geo, LieuxGardesLocaux(memoire.magasin(MemoireChercher.GARDES))),
    /** La taille de l'écran en dp : la zone regardée (ZoneVisible) pour la recherche par genre. */
    private val taille: () -> Pair<Int, Int> = { 400 to 800 },
) {
    private var historique = Historique()
    private val tuiles = LinkedHashMap<Tuile, Pair<Long, LieuxTuile>>()
    private var pois: List<PointInteret> = emptyList()
    private val lieuxTouchables = mutableMapOf<String, Lieu>()
    private val incidents = mutableMapOf<String, Incident>()
    /** La phrase d'Igor (dite, « rien à dire » ou site ancien) par lieu : plus redemandée ; un échec passager n'y est pas. */
    private val phrases = LinkedHashMap<String, PhraseIgor>()
    /** Quand la dernière phrase automatique est partie (horloge) : une toutes les [ECART_PHRASES_MS] au plus. */
    private var dernierePhrase: Long? = null
    /** Le site ne connaît pas la route des phrases (404) : plus rien n'est demandé à Igor d'ici. */
    private var siteAncien = false
    /** Le site ne connaît pas la route du lieu touché (404) : l'ancien chemin des phrases sert, sans la réessayer. */
    private var lieuAncien = false

    suspend fun suis() = coroutineScope {
        lisMemoire()
        launch { try { etat.chercher.mesLieux.value = gardes.liste() } catch (x: CancellationException) { throw x } catch (_: Exception) { } }
        // La saisie : 600 ms après la dernière frappe, dès 3 caractères.
        launch {
            etat.recherche.texte.collectLatest { t ->
                if (!RegleRecherche.enDirect(t)) return@collectLatest
                delay(RegleRecherche.ATTENTE_MS)
                cherche(t)
            }
        }
        // La feuille mesurée par la mise en page : le lieu montré se replace au-dessus de sa fiche, si elle est longue.
        launch { etat.panneaux.hauteurFeuille.collect { fichePosee(it) } }
        // Maison ou Travail attendu : la recherche fermée (Retour, croix, un onglet, une fiche ouverte ailleurs), l'attente
        // s'en va ; le prochain lieu touché n'en deviendra pas un, des minutes plus tard (relecture du 13 décembre).
        launch { etat.panneaux.ouvert.collect { if (it != Panneau.RECHERCHE) etat.annuleMonLieu() } }
        launch {
            var fiche: Job? = null
            var cat: Job? = null
            var ig: Job? = null
            var aut: Job? = null
            etat.chercher.demandes.collect { d ->
                when (d) {
                    is DemandeChercher.Cherche -> launch { cherche(d.texte, d.valide) }
                    is DemandeChercher.Montre -> montre(d.r)
                    is DemandeChercher.Categorie -> { cat?.cancel(); cat = launch { dansLaZone(ZoneRecherche.deCategorie(d.c)) } }
                    is DemandeChercher.Fiche -> { fiche?.cancel(); fiche = launch { fiche(d.lieu) } }
                    is DemandeChercher.CePoint -> { fiche?.cancel(); fiche = launch { cePoint(d.point) } }
                    is DemandeChercher.Garde -> launch { garde(d.lieu, d.place) }
                    is DemandeChercher.Retire -> launch { retire(d.id) }
                    is DemandeChercher.Igor -> { ig?.cancel(); ig = launch { demandeAIgor(d.question) } }
                    DemandeChercher.Autour -> { aut?.cancel(); aut = launch { autour() } }
                    is DemandeChercher.Retiens -> retiens(d.r)
                    DemandeChercher.Familles -> memoire.ecris(MemoireChercher.FAMILLES, CoucheLieux.enTexte(etat.chercher.couche.eteintes.value))
                    DemandeChercher.Mode -> memoire.ecris(MemoireChercher.MODE, etat.recherche.mode.value.cle)
                    DemandeChercher.ModesTransport -> memoire.ecris(MemoireChercher.MODES_TRANSPORT, work.igor.commun.explorer.FiltreTransports.ecris(etat.chercher.couche.modesTransport.value))
                }
            }
        }
        launch { etat.touches.collect { touche(it) } }
        // La couche « Lieux » suit la vue et les familles cochées ; en route (trajet en voiture suivi), les lieux de la voiture.
        launch {
            val enRoute = combine(etat.guidage.actif, etat.itineraires.mode, etat.carte.suivi) { g, m, s ->
                LieuxEnRoute.actif(g && m == work.igor.commun.explorer.guidage.ModeTrajet.VOITURE, s)
            }
            // Sur l'écran de l'autoradio, toujours, et sans tenir compte des familles cochées dans Explorer.
            combine(etat.carte.camera, etat.chercher.couche.eteintes, enRoute, etat.deporte) { c, e, r, d -> if (d) Triple(c, emptySet<Famille>(), true) else Triple(c, e, r) }.collectLatest { (c, e, r) ->
                if (c == null) return@collectLatest
                delay(300)
                coucheLieux(c.centre, c.zoom, e, r)
            }
        }
        // Les incidents suivent le zoom : redessinés quand il passe un seuil (aucun en vue large).
        launch {
            etat.carte.camera.map { c -> c?.zoom?.let { z -> (z >= Alertes.ZOOM_INCIDENTS) to (z >= Alertes.ZOOM_TOUS_INCIDENTS) } }
                .distinctUntilChanged().drop(1).collect { if (incidents.isNotEmpty()) dessineIncidents(incidents.values.toList()) }
        }
        // Les épingles de ce que l'on regarde.
        launch {
            combine(etat.lieu.lieu, etat.panneaux.ouvert) { l, p -> if (p == Panneau.LIEU) l else null }.distinctUntilChanged().collect { l ->
                // Un incident, la maison, « ce point » n'ont pas de genre : la pastille ; un lieu : son épingle, en grand ;
                // le résultat de la recherche montré sur la carte aussi (une ville n'a pas de genre, mais c'est elle que l'on cherche).
                val cherche = etat.recherche.montre.value?.let { lieuDe(it).id }
                carte.points(Couche.LIEU_CHOISI, listOfNotNull(l?.let { point(it, grand = true, epingle = it.sousClasse.isNotBlank() || it.classe.isNotBlank() || it.id == cherche) }))
            }
        }
        launch {
            combine(etat.recherche.genre, etat.recherche.lieuxCategorie, etat.chercher.autour.actif, etat.chercher.autour.lieux, etat.recherche.montre) { g, lc, a, la, m ->
                // Le résultat montré (un lieu précis) garde son épingle tant que la recherche n'est pas effacée.
                if (a) la else if (g != null) lc else listOfNotNull(m?.let(::lieuDe))
            }.distinctUntilChanged().collect { ls -> ls.forEach { lieuxTouchables[it.id] = it }; carte.points(Couche.CATEGORIES, ls.map { point(it) }) }
        }
        launch {
            combine(etat.lieuxIgor.lieux, etat.panneaux.ouvert) { ls, p -> if (p == null) emptyList() else ls }.distinctUntilChanged().collect { ls ->
                ls.forEach { lieuxTouchables[it.id] = it }
                carte.points(Couche.LIEUX_IGOR, ls.map { point(it, couleur = PaletteExplorer.LIEUX_IGOR, grand = true, epingle = false) })
            }
        }
        // Autour de moi : orienté par la boussole, rechargé après 150 m.
        launch {
            combine(etat.chercher.autour.lieux, etat.chercher.autour.cap, etat.carte.position) { ls, cap, p -> Triple(ls, cap, p?.point) }.collect { (ls, cap, p) ->
                etat.chercher.autour.vus.value = if (p == null) emptyList() else Autour.vus(ls, p, cap)
            }
        }
        launch {
            var charge: PointGeo? = null
            etat.carte.position.collect { p ->
                val ici = p?.point ?: return@collect
                if (etat.chercher.autour.actif.value && (charge == null || Distance.metres(charge!!, ici) > 150)) { charge = ici; autour(ouvre = false) }
                etat.chercher.maison.value?.let { etat.chercher.aLaMaison.value = Maisons.aLaMaison(it, ici, etat.guidage.actif.value) }
            }
        }
        launch { boucleAlertes() }
        if (igor != null) launch { boucleMaison(igor) }
    }

    // --- la mémoire ---
    private fun lisMemoire() {
        historique = Historique.lis(memoire.lis(MemoireChercher.HISTORIQUE))
        etat.recherche.historique.value = historique.liste
        etat.recherche.mode.value = ModeDeplacement.de(memoire.lis(MemoireChercher.MODE))
        etat.chercher.couche.eteintes.value = CoucheLieux.lisEteintes(memoire.lis(MemoireChercher.FAMILLES))
        etat.chercher.couche.modesTransport.value = work.igor.commun.explorer.FiltreTransports.lis(memoire.lis(MemoireChercher.MODES_TRANSPORT))
    }

    private fun retiens(r: ResultatRecherche) {
        etat.recherche.historique.value = historique.retiens(r)
        memoire.ecris(MemoireChercher.HISTORIQUE, historique.enTexte())
    }

    private fun ici(): PointGeo? = etat.carte.position.value?.point ?: etat.carte.camera.value?.centre

    /** La préférence de proximité d'une recherche par nom : là où l'on regarde (12 décembre), sinon la position. */
    private fun regarde(): PointGeo? = etat.carte.camera.value?.centre ?: etat.carte.position.value?.point

    /** La place que l'interface laisse à la carte autour de ce que la recherche montre (RechercheSurCarte.marges). */
    private fun marges(dessous: RechercheSurCarte.Dessous) = taille().let { (w, h) -> RechercheSurCarte.marges(w, h, dessous) }

    /** Ce que la carte montre d'un résultat : lui, les marges prises pour le poser, et les gestes comptés à ce moment. */
    private class Pose(val x: ResultatRecherche, var marges: work.igor.commun.explorer.MargesCadre, val gestes: Int)
    private var pose: Pose? = null

    /**
     * La carte va au résultat choisi : au zoom de sa nature, posé au milieu de ce que la fiche laisse voir. Pas pendant
     * un guidage : la carte suit la voiture, l'épingle et la fiche suffisent.
     */
    private fun montre(x: ResultatRecherche) {
        pose = null
        if (etat.guidage.actif.value) return
        // La fiche n'est pas encore là : sa hauteur est estimée, puis corrigée quand elle est mesurée (fichePosee).
        val m = marges(RechercheSurCarte.Dessous.FICHE)
        vaA(x, m)
        pose = Pose(x, m, etat.carte.gestes)
    }

    private fun vaA(x: ResultatRecherche, m: work.igor.commun.explorer.MargesCadre) {
        // Le bloc de ville tient lui-même la place de sa fiche (croquis 200) : le point tel quel.
        if (carte.bloc?.mene == true) { carte.recentre(x.position, x.nature.zoom); return }
        val (w, h) = taille()
        val cam = RechercheSurCarte.camera(x.position, x.nature.zoom, w, h, m, etat.carte.camera.value?.cap ?: 0.0)
        carte.recentre(cam.centre, cam.zoom)
    }

    /**
     * La fiche du résultat montré est mesurée ([hauteur], dp) : si elle est bien plus haute ou plus basse que prévu
     * (une fiche peut couvrir 0,8 de l'écran), le lieu est replacé dans la place vraiment libre. Rien si le doigt a
     * déplacé la carte depuis, si la fiche est celle d'un autre lieu, ou pendant un guidage.
     */
    private fun fichePosee(hauteur: Int?) {
        val p = pose ?: return
        if (hauteur == null || carte.bloc?.mene == true || etat.guidage.actif.value || etat.carte.gestes != p.gestes) return
        if (etat.recherche.montre.value != p.x || etat.panneaux.ouvert.value != Panneau.LIEU || etat.lieu.lieu.value?.id != lieuDe(p.x).id) return
        val (w, h) = taille()
        val m = RechercheSurCarte.marges(w, h, RechercheSurCarte.Dessous.FICHE, feuilleDp = hauteur)
        if (kotlin.math.abs((m.haut - m.bas) - (p.marges.haut - p.marges.bas)) < 2 * ECART_FICHE_DP && kotlin.math.abs(m.gauche - p.marges.gauche) < ECART_FICHE_DP) return
        vaA(p.x, m)
        p.marges = m
    }

    // --- la recherche ---
    /** [valide] (la touche Entrée) : le résultat est montré sur la carte ; sinon (la frappe) la liste seule. */
    internal suspend fun cherche(texte: String, valide: Boolean = false) {
        val r = etat.recherche
        // Un genre de lieu tapé (« pharmacie ») : dans la zone regardée, comme une tuile ; un nom précis : par nom.
        ZoneRecherche.genreDuMot(texte)?.let { g ->
            if (texte != r.texte.value && r.texte.value.isNotBlank()) return
            // Le même genre déjà cherché (la frappe, puis la validation) : une seule recherche ; elle cadrera à la fin
            // d'après la feuille telle qu'elle sera alors (repliée par la validation).
            if (r.genre.value == g && r.enCours.value) return
            r.resultats.value = emptyList()
            r.genre.value = g
            r.lieuxCategorie.value = emptyList()
            dansLaZone(g)
            return
        }
        // La saisie au départ : une frappe ou la croix pendant le chargement, et cette recherche est abandonnée.
        val saisie = r.saisie
        r.enCours.value = true
        r.message.value = RegleRecherche.EN_COURS
        try {
            val trouves = RegleRecherche.resultats(geo.appel("car_search", RegleRecherche.demande(texte, regarde())))
            if (saisie != r.saisie) {
                // Effacée ou réécrite pendant le chargement : rien n'arrive dans la liste ; « Recherche… » s'en va si rien d'autre ne cherche.
                if (!RegleRecherche.enDirect(r.texte.value) && r.message.value == RegleRecherche.EN_COURS) r.message.value = null
                return
            }
            if (texte != r.texte.value && r.texte.value.isNotBlank()) return
            r.resultats.value = trouves.orEmpty()
            r.message.value = when { trouves == null -> RegleRecherche.IMPOSSIBLE; trouves.isEmpty() -> RegleRecherche.RIEN; else -> null }
            // Entrée : le premier résultat sur la carte, sa fiche ; les autres restent dans la liste. Rien trouvé : rien ne bouge.
            if (valide && texte == r.texte.value) (RechercheSurCarte.decide(texte, trouves) as? RechercheSurCarte.UnLieu)?.let { etat.choisisResultat(it.premier) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            if (saisie != r.saisie) return
            r.resultats.value = emptyList()
            r.message.value = if (e is GeoException && e.status != 0) e.message else RegleRecherche.IMPOSSIBLE
        } finally { r.enCours.value = false }
    }

    private suspend fun proches(ici: List<PointGeo>, rayon: Int, nombre: Int, sousClasses: List<String>?): List<Lieu> {
        val p = mutableMapOf(
            "p" to ici.joinToString(";") { "%.5f,%.5f".format(java.util.Locale.ROOT, it.lat, it.lon) },
            "r" to rayon.toString(), "n" to nombre.toString(),
        )
        if (!sousClasses.isNullOrEmpty()) p["s"] = sousClasses.take(150).joinToString(",")
        return Lecture.lieuxProches(geo.get("places/near", p))
    }

    /** igor-geo n'a pas (encore) la route des lieux par boîte (404) : plus demandée jusqu'au prochain lancement. */
    private var sansBoite = false
    /** places/near a dit « library: empty » : sa liste vide ne veut rien dire, la recherche par zone ne la demande plus. */
    private var sansBibliotheque = false

    /**
     * Un genre de lieu (une tuile, un mot tapé) dans la zone que l'on regarde (12 décembre, ZoneRecherche) : autour du
     * centre de l'écran, dans un rayon qui couvre l'écran, élargi par paliers tant qu'il y a moins de cinq lieux. Les
     * sources, à chaque palier : la route des lieux par boîte d'igor-geo (places/box, la boîte du palier ; absente, on
     * s'en passe), les lieux de Mapbox des tuiles chargées (filtrés par genre avant d'être comptés), la bibliothèque
     * d'igor-geo (places/near, souvent vide), TomTom (car_pois, avec sa clé). Jamais car_nearby (relecture du
     * 13 décembre) : il cherche le long de l'itinéraire de la voiture et remplace le choix vocal de la voiture. Puis la
     * carte se cadre, si la zone vraiment vue ne montre pas déjà tout.
     */
    private suspend fun dansLaZone(g: GenreCherche) {
        val r = etat.recherche
        val cam = etat.carte.camera.value
        val position = etat.carte.position.value?.point
        val centre = cam?.centre ?: position ?: run { r.message.value = "Position inconnue : touchez le bouton de position."; return }
        g.categorie?.calque?.let { etat.carte.bascule(it, true) }
        val (w, h) = taille()
        val vue = cam?.let { ZoneVisible.vue(it.centre, it.zoom, it.cap, it.inclinaison, w, h) }
        val zone = cam?.let { ZoneVisible.coins(it.centre, it.zoom, it.cap, it.inclinaison, w, h) }
        val rayonVue = cam?.let { ZoneVisible.rayonM(it.centre, it.zoom, it.cap, it.inclinaison, w, h) } ?: Categorie.RAYON_M.toDouble()
        val origine = if (position != null && (zone == null || ZoneVisible.contient(zone, position))) position else centre
        r.origine.value = origine
        r.enCours.value = true
        r.message.value = RegleRecherche.EN_COURS
        try {
            var trouves = emptyList<Lieu>()
            var tomtom = g.sortes.isNotEmpty()
            val sortesBoite = ZoneRecherche.sortesBoite(g)
            var boite = !sansBoite && sortesBoite.isNotEmpty()
            for (rayon in ZoneRecherche.paliers(rayonVue)) {
                val sources = coroutineScope {
                    // La boîte d'igor-geo (jusqu'à 18 s côté serveur) part la première, sans retenir les autres sources.
                    val deBoite: kotlinx.coroutines.Deferred<List<Lieu>>? = if (!boite) null else async(start = CoroutineStart.UNDISPATCHED) {
                        try { withTimeoutOrNull(BOITE_MS) { parBoite(centre, rayon, sortesBoite) } ?: run { boite = false; emptyList<Lieu>() } }
                        catch (x: CancellationException) { throw x }
                        catch (x: GeoException) { if (x.status == 404) sansBoite = true; boite = false; emptyList() }
                        catch (_: Exception) { boite = false; emptyList() }
                    }
                    val duFond = carte.lieuxAutour(centre, rayon, g::contient)
                    val deGeo = if (sansBibliotheque) emptyList() else try { prochesZone(centre, rayon, g) }
                        catch (x: CancellationException) { throw x } catch (_: Exception) { emptyList() }
                    val deTomTom = if (!tomtom) emptyList() else try {
                        ZoneRecherche.lieuxDePois(geo.appel("car_pois", ZoneRecherche.demandePois(centre, rayon, g.sortes))) ?: run { tomtom = false; emptyList() }
                    } catch (x: CancellationException) { throw x } catch (_: Exception) { tomtom = false; emptyList() }
                    // Ce qui est déjà là (et ce que les paliers d'avant ont trouvé) s'affiche sans attendre la boîte.
                    val vite = ZoneRecherche.reunis(listOf(trouves, deGeo, duFond, deTomTom), g)
                    if (deBoite != null && deBoite.isActive && vite.isNotEmpty() && r.genre.value == g)
                        r.lieuxCategorie.value = ZoneRecherche.trie(vite, origine).take(ZoneRecherche.NOMBRE)
                    listOf(deBoite?.await().orEmpty(), trouves, deGeo, duFond, deTomTom)
                }
                trouves = ZoneRecherche.reunis(sources, g)
                if (r.genre.value != g) return
                if (trouves.isNotEmpty()) r.lieuxCategorie.value = ZoneRecherche.trie(trouves, origine).take(ZoneRecherche.NOMBRE)
                if (trouves.size >= ZoneRecherche.ASSEZ) break
            }
            if (r.genre.value != g) return
            val ls = ZoneRecherche.trie(trouves, origine).take(ZoneRecherche.NOMBRE)
            r.lieuxCategorie.value = ls
            r.message.value = if (ls.isEmpty()) ZoneRecherche.RIEN else null
            // Rien trouvé : la feuille se rouvre en entier (il n'y a rien à montrer derrière), la carte ne bouge pas.
            if (ls.isEmpty()) r.repliee.value = false
            // Pendant un guidage la carte suit la voiture : les épingles et la liste suffisent, rien ne la déplace.
            else if (etat.guidage.actif.value) Unit
            // Validée par Entrée : la carte se cadre sur les épingles, dans la place libre, même si elle les montrait
            // déjà. On lit la feuille maintenant, au moment de cadrer : dépliée entre-temps, on cadre comme avant (la
            // carte ne bouge que si la zone vue ne montre pas tout).
            else if (r.repliee.value) RechercheSurCarte.aCadrer(ls.map { it.position }, centre).takeIf { it.isNotEmpty() }?.let { carte.cadreTrace(it, marges(RechercheSurCarte.Dessous.LISTE), false) }
            else (if (zone != null) ZoneRecherche.aCadrer(ls, centre, zone) else ZoneRecherche.aCadrer(ls, centre, vue))?.let { carte.cadre(it) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            r.message.value = e.message ?: RegleRecherche.IMPOSSIBLE
            if (r.genre.value == g) r.repliee.value = false
        } finally { r.enCours.value = false }
    }

    /**
     * La route des lieux par boîte d'igor-geo, 0.84.0 (GET places/box?bbox=sud,ouest,nord,est&s=<sortes>&n=60) : la même
     * forme de lieu que places/near, nom complet, horaires. Seules les sortes qu'elle connaît sont envoyées
     * (ZoneRecherche.sortesBoite). Une erreur (400, 429, 502, 503, ok faux, délai) remonte : l'appelant s'en passe pour
     * la suite de la recherche, et pour toujours si la route n'existe pas (404, igor-geo plus ancien).
     */
    private suspend fun parBoite(centre: PointGeo, rayon: Int, sortes: List<String>): List<Lieu> {
        val p = mapOf("bbox" to ZoneRecherche.boite(centre, rayon), "s" to sortes.joinToString(","), "n" to Categorie.NOMBRE.toString())
        return ZoneRecherche.lieuxDeBoite(geo.get("places/box", p)) ?: throw GeoException(0, "places/box refuse")
    }

    /** places/near pour la recherche par zone ; s'il dit sa bibliothèque vide, il n'est plus demandé ([sansBibliotheque]). */
    private suspend fun prochesZone(centre: PointGeo, rayon: Int, g: GenreCherche): List<Lieu> {
        val p = mutableMapOf("p" to "%.5f,%.5f".format(java.util.Locale.ROOT, centre.lat, centre.lon), "r" to rayon.toString(), "n" to Categorie.NOMBRE.toString())
        if (g.sousClasses.isNotEmpty()) p["s"] = g.sousClasses.take(150).joinToString(",")
        val e = geo.get("places/near", p)
        if (ZoneRecherche.bibliothequeVide(e)) sansBibliotheque = true
        return Lecture.lieuxProches(e)
    }

    // --- la fiche ---
    private suspend fun fiche(l0: Lieu) {
        val e = etat.lieu
        e.chargement.value = true
        var l = l0
        try {
            l = completeLieu(l0)
        } catch (x: CancellationException) { throw x } catch (_: Exception) { }
        if (e.lieu.value?.id != l0.id) return
        e.lieu.value = l
        val genre = Genres.de(l)
        val plus: FicheLieu? = if (l.nom.isBlank()) null else withTimeoutOrNull(9_000) {
            runCatching {
                Lecture.ficheLieu(geo.get("place/more", mapOf(
                    "lat" to "%.6f".format(java.util.Locale.ROOT, l.position.lat), "lon" to "%.6f".format(java.util.Locale.ROOT, l.position.lon),
                    "name" to l.nom.take(80), "kind" to genre.nom.take(80),
                )))
            }.getOrNull()
        }
        if (e.lieu.value?.id != l0.id) return
        e.fiche.value = plus
        e.chargement.value = false
        phraseIgor(l, plus)
    }

    /** Ce qu'igor-geo sait de plus du lieu : sa fiche (places/info), sinon le lieu de même nom à 120 m. */
    private suspend fun completeLieu(l: Lieu): Lieu {
        if (Regex("^[nwr]\\d+$").matches(l.id)) {
            Lecture.lieuInfo(geo.get("places/info", mapOf("id" to l.id)))?.let { return fusion(l, it) }
        }
        if (l.nom.isBlank()) return l
        val n = norme(l.nom)
        val meme = proches(listOf(l.position), 120, 40, null).firstOrNull { q ->
            val m = norme(q.nom)
            m.isNotEmpty() && (m == n || m.contains(n) || n.contains(m))
        }
        return if (meme != null) fusion(l, meme) else l
    }

    private fun fusion(l: Lieu, d: Lieu) = l.copy(
        classe = l.classe.ifBlank { d.classe }, sousClasse = l.sousClasse.ifBlank { d.sousClasse },
        nom = l.nom.ifBlank { d.nom }, infos = d.infos + l.infos,
    )

    /**
     * La phrase d'Igor sur la fiche ouverte : automatique, une fois par lieu (dite ou « rien à dire » ; un échec
     * passager est redemandé à la prochaine ouverture), et une toutes les
     * 3 s au plus (l'attente est annulée si une autre fiche s'ouvre entre-temps). La carte envoie des faits
     * (`/igor/lieu`), pas une consigne. Depuis le 12 décembre (demande de l'utilisateur), Igor donne toujours son avis :
     * « Igor regarde… » pendant la demande, puis sa phrase ; un refus ou un échec n'affiche rien. Un site qui n'a
     * pas encore cette route (404) : l'ancien chemin des phrases, pour ce lieu et les suivants. Rien de notable (texte
     * vide) : le repli court ([repliCourt]).
     */
    private suspend fun phraseIgor(l: Lieu, f: FicheLieu?) {
        val e = etat.lieu
        e.phrase.value = PhraseIgor.Aucune
        val i = igor ?: return
        if (siteAncien) { e.phrase.value = PhraseIgor.Echec(DemandePhrase.SITE_ANCIEN); return }
        val cle = l.id + "|" + l.nom
        phrases[cle]?.let { e.phrase.value = it; return }
        // L'interaction se voit dès l'ouverture (12 décembre) : « Igor regarde… » jusqu'à son avis.
        e.phrase.value = PhraseIgor.Attente
        dernierePhrase?.let { d -> val reste = d + ECART_PHRASES_MS - horloge(); if (reste > 0) delay(reste) }
        dernierePhrase = horloge()
        val ici = etat.carte.position.value?.point
        // Partie : comptée pour ce lieu, quoi qu'il arrive ensuite.
        phrases[cle] = PhraseIgor.Aucune
        while (phrases.size > 50) phrases.remove(phrases.keys.first())
        var enRepli = false
        val r = try {
            val parLieu = if (lieuAncien) null else i.lieu(InviteIgor.faits(l, f, ici, etat.recherche.mode.value))
            val dit = parLieu ?: run { lieuAncien = true; i.phrase(InviteIgor.surUnLieu(l, f, ici, maintenant())) }
            when {
                dit == null -> { siteAncien = true; PhraseIgor.Echec(DemandePhrase.SITE_ANCIEN) }
                // Aucun fait notable pour le site : le repli court, à la même cadence (une demande toutes les 3 s au plus).
                parLieu != null && parLieu.isBlank() -> { enRepli = true; repliCourt(i, l, f, ici) }
                dit.isBlank() -> PhraseIgor.Aucune
                else -> PhraseIgor.Dite(dit.trim())
            }
        } catch (x: CancellationException) {
            // Une autre fiche ouverte pendant l'attente du repli : il n'est pas parti, ce lieu sera redemandé.
            if (enRepli) phrases.remove(cle)
            throw x
        } catch (_: Exception) {
            // Un refus passager (quota, réseau, Igor occupé) n'est pas retenu : la prochaine ouverture redemande.
            phrases.remove(cle)
            if (e.lieu.value?.id == l.id) e.phrase.value = PhraseIgor.Aucune
            return
        }
        phrases[cle] = r
        if (e.lieu.value?.id == l.id) e.phrase.value = r
    }

    /**
     * Le repli court (décision de l'utilisateur) : `/igor/lieu` n'a rien de notable, une phrase courte est demandée par la
     * route des phrases, avec seulement le nom, la catégorie, la distance arrondie et la fiche publique
     * ([InviteIgor.repliCourt]) ; Igor y donne toujours son avis (12 décembre) ; une réponse vide ou « RIEN », devenue rare, ne fait pas de bulle. Il attend son tour comme l'appel du lieu.
     */
    private suspend fun repliCourt(i: IgorPourExplorer, l: Lieu, f: FicheLieu?, ici: PointGeo?): PhraseIgor {
        dernierePhrase?.let { d -> val reste = d + ECART_PHRASES_MS - horloge(); if (reste > 0) delay(reste) }
        dernierePhrase = horloge()
        // Sur l'autoradio, 120 caractères au plus, comme la phrase de `/igor/lieu` pour un rôle voiture.
        val dit = InviteIgor.lisRepli(i.phrase(InviteIgor.repliCourt(l, f, ici)), court = i.court)
        return if (dit.isEmpty()) PhraseIgor.Aucune else PhraseIgor.Dite(dit)
    }

    private suspend fun cePoint(p: PointGeo) {
        val pres = try {
            proches(listOf(p), 300, 10, null).filter { it.nom.isNotBlank() }.minByOrNull { Distance.metres(p, it.position) }
        } catch (x: CancellationException) { throw x } catch (_: Exception) { null }
        if (etat.lieu.lieu.value?.position != p) return
        etat.lieu.pres.value = pres?.let { "près de ${it.nom} (${Formats.distance(Distance.metres(p, it.position))})" }
    }

    // --- la carte touchée ---
    private suspend fun touche(t: Touche) {
        when (t) {
            is Touche.Point -> when (t.couche) {
                Couche.LIEUX, Couche.CATEGORIES, Couche.LIEUX_IGOR -> lieuxTouchables[t.id]?.let { etat.choisisLieu(it) }
                Couche.ALERTES -> incidents[t.id.substringBefore('#')]?.let { i ->
                    etat.ouvreFiche(Lieu("incident:${i.id}", i.trace.first(), "", "", i.libelle.ifBlank { "Incident" }, 1), SorteFiche.INCIDENT)
                    etat.lieu.incident.value = i
                }
                Couche.MAISON -> etat.chercher.maison.value?.maison?.let { m ->
                    etat.ouvreFiche(Lieu("maison", m.centre, "", "house", m.nom, 1), SorteFiche.MAISON)
                }
                else -> {}
            }
            is Touche.Carte -> carteTouchee(t.point)
            is Touche.Poi -> {
                // Un lieu de Mapbox (son nom, son genre) : sa fiche, complétée par igor-geo (place/more) et Igor.
                val ouvert = etat.panneaux.ouvert.value
                if (ouvert != null && ouvert !in MES_PANNEAUX && !etat.boutAttendu()) return
                lieuxTouchables[t.lieu.id] = t.lieu
                etat.choisisLieu(t.lieu)
            }
            // Un appui long ne sert ici qu'à définir Maison ou Travail (la recherche l'attend).
            is Touche.Long -> if (etat.attendMonLieu()) carteTouchee(t.point)
            // La carte Igor Sport s'en charge (MoteurIgorSport).
            is Touche.DepartSport, is Touche.GroupeSport, is Touche.Station, is Touche.DepartPistes -> {}
        }
    }

    /** La carte touchée ailleurs : le lieu nommé sous le doigt (à 60 m), sinon « Ce point ». */
    private suspend fun carteTouchee(ici: PointGeo) {
        // En Sport, rien de la ville ne s'ouvre (croquis 178 : « tout ce qui est lié au sport reste dans le sport »).
        if (etat.carte.mode.value == work.igor.commun.explorer.ModeCarte.SPORT) return
        val ouvert = etat.panneaux.ouvert.value
        if (ouvert != null && ouvert !in MES_PANNEAUX) return
        // Un sentier (ou un tracé gardé) sous le doigt : sa fiche s'ouvre (LiaisonTrajets), pas celle d'un lieu.
        if (etat.recherche.aDefinir.value == null && etat.sentierSous(ici) != null) return
        // Maison ou Travail attendu : le point touché lui-même, pas le lieu nommé d'à côté (relecture du 13 décembre).
        if (etat.attendMonLieu()) { ouvreCePoint(ici); return }
        val proche = try {
            proches(listOf(ici), 60, 10, null).filter { it.nom.isNotBlank() }.minByOrNull { Distance.metres(ici, it.position) }
        } catch (x: CancellationException) { throw x } catch (_: Exception) { null }
        // Pendant la lecture, une autre fiche a pu s'ouvrir (une gare, un sentier, l'itinéraire) : elle reste.
        if (etat.panneaux.ouvert.value != ouvert) return
        if (proche != null) etat.choisisLieu(proche) else ouvreCePoint(ici)
    }

    private fun ouvreCePoint(p: PointGeo) {
        etat.choisisLieu(Lieu("point:%.5f,%.5f".format(java.util.Locale.ROOT, p.lat, p.lon), p, "", "", "Ce point", 5), SorteFiche.CE_POINT)
        etat.chercher.demande(DemandeChercher.CePoint(p))
    }

    // --- les lieux gardés ---
    private suspend fun garde(l: Lieu, place: PlaceNommee?) {
        try {
            val g = Genres.de(l)
            val adresse = Fiches.adresse(l.infos)
            etat.chercher.mesLieux.value = gardes.garde(LieuGarde("", l.nom.ifBlank { g.nom.ifBlank { "Lieu" } }, l.position, adresse, l.sousClasse.ifBlank { l.classe }), place)
            etat.lieu.note.value = when (place) { PlaceNommee.MAISON -> "Gardé comme Maison"; PlaceNommee.TRAVAIL -> "Gardé comme Travail"; null -> "Gardé" }
        } catch (x: CancellationException) { throw x } catch (x: Exception) {
            etat.lieu.note.value = "Impossible de garder : ${x.message ?: "la carte ne répond pas"}"
        }
    }

    private suspend fun retire(id: String) {
        try {
            etat.chercher.mesLieux.value = gardes.retire(id)
            etat.lieu.note.value = "Retiré de vos lieux"
        } catch (x: CancellationException) { throw x } catch (x: Exception) {
            etat.lieu.note.value = "Impossible de retirer : ${x.message ?: "la carte ne répond pas"}"
        }
    }

    // --- Igor sur la carte ---
    private suspend fun demandeAIgor(question: String) {
        val e = etat.lieuxIgor
        try {
            val i = igor ?: run { e.phrase.value = "Igor n'est pas joignable depuis la carte (ce téléphone est-il appairé ?)."; return }
            if (siteAncien) { e.phrase.value = DemandePhrase.SITE_ANCIEN; return }
            val maison = etat.chercher.maison.value?.maison?.centre
            val ici = etat.carte.position.value?.point ?: (if (etat.chercher.aLaMaison.value) maison else null) ?: etat.carte.camera.value?.centre
                ?: run { e.phrase.value = "Position inconnue : le GPS du téléphone n'a encore rien donné."; return }
            val mode = etat.recherche.mode.value
            var rayon = if (mode == ModeDeplacement.VOITURE) 6000 else 1500
            if (InviteIgor.toutPres(question)) rayon = minOf(rayon, if (mode == ModeDeplacement.VOITURE) 1500 else 400)
            val candidats = try { proches(listOf(ici), rayon, 60, InviteIgor.sousClasses(question)) } catch (x: CancellationException) { throw x } catch (_: Exception) { emptyList() }
            val pos = etat.carte.position.value
            val demande = InviteIgor.question(question, ici, mode, pos?.vitesse, etat.chercher.aLaMaison.value, pos?.precision,
                candidats.sortedBy { it.distanceM ?: 0 }, maintenant(), pos?.cap)
            val dit = i.phrase(demande) ?: run { siteAncien = true; e.phrase.value = DemandePhrase.SITE_ANCIEN; return }
            val r = InviteIgor.lis(dit, candidats)
            e.phrase.value = r.dire.ifBlank { "…" }
            e.lieux.value = r.lieux
            if (r.lieux.isNotEmpty()) carte.cadre(r.lieux.map { it.position } + ici)
        } catch (x: CancellationException) { throw x } catch (x: Exception) {
            e.phrase.value = if (x is SiteException && x.status == 429) x.message else "Igor n'a pas répondu. Vérifiez que l'assistant Igor est joignable."
        } finally { e.enCours.value = false }
    }

    // --- autour de moi ---
    /**
     * Comme le site (aroundLoad) : la bibliothèque d'igor-geo (souvent vide : elle n'est plus fabriquée), plus les
     * lieux de Mapbox des tuiles chargées autour, plus les arrêts connus. Sans position : rien, et l'écran le dit
     * (ce n'est pas « rien trouvé »).
     */
    private suspend fun autour(ouvre: Boolean = true) {
        val a = etat.chercher.autour
        if (!a.actif.value) return
        val ici = etat.carte.position.value?.point
        a.positionConnue.value = ici != null
        if (ici == null) { a.lieux.value = emptyList(); return }
        a.enCours.value = true
        try {
            val filtre = a.filtre.value
            val deGeo = try { proches(listOf(ici), Autour.RAYON_M, Autour.NOMBRE, filtre.sousClassesDemandees()) }
            catch (x: CancellationException) { throw x } catch (_: Exception) { emptyList() }
            // Les tuiles de Mapbox ne sont chargées que là où la carte regarde, de près : elle revient sur vous.
            val cam = etat.carte.camera.value
            if (ouvre && cam != null && (cam.zoom < ZOOM_AUTOUR || Distance.metres(cam.centre, ici) > 300)) { etat.carte.suivre(); delay(1_500) }
            val arrets = etat.transports.dessin.value.stations.map { Gares.lieu(it) }
            val eteintes = etat.chercher.couche.eteintes.value
            var duFond = carte.lieuxAutour(ici, Autour.RAYON_M)
            if (!a.actif.value) return
            // Ce qui est déjà su s'affiche tout de suite ; les tuiles de la carte finissent parfois de se charger après.
            a.lieux.value = Autour.reunis(listOf(deGeo, duFond, arrets), ici, filtre, eteintes)
            var essais = 0
            while (duFond.isEmpty() && essais++ < 3) {
                delay(900)
                duFond = carte.lieuxAutour(ici, Autour.RAYON_M)
                if (!a.actif.value) return
                if (duFond.isNotEmpty()) a.lieux.value = Autour.reunis(listOf(deGeo, duFond, arrets), ici, filtre, eteintes)
            }
        } finally { a.enCours.value = false }
    }

    // --- la couche des lieux ---
    private suspend fun coucheLieux(centre: PointGeo, zoom: Double, eteintes: Set<Famille>, enRoute: Boolean = false) {
        val maintenant = horloge()
        val vues = CoucheLieux.tuiles(centre, zoom)
        for (t in vues) {
            val gardee = tuiles[t]
            val fraiche = gardee != null && maintenant - gardee.first < if (gardee.second.complet) CoucheLieux.GARDE_MS else 5 * 60_000L
            if (fraiche) continue
            try {
                tuiles[t] = maintenant to Lecture.lieuxTuile(geo.get("places", mapOf("t" to t.toString())))
            } catch (x: CancellationException) { throw x } catch (_: Exception) { break }
        }
        while (tuiles.size > 60) tuiles.remove(tuiles.keys.first())
        val tous = vues.flatMap { tuiles[it]?.second?.lieux.orEmpty() }.distinctBy { it.id }
        // En route : les lieux de la voiture et ce qui est dans une aire d'autoroute seulement (LieuxEnRoute).
        val montres = CoucheLieux.choisis(tous, zoom, eteintes).let { if (enRoute) LieuxEnRoute.lieux(it, LieuxEnRoute.aires(pois, tous), eteintes) else it }
        etat.chercher.couche.montres.value = montres
        etat.chercher.couche.alentour.value = if (enRoute || vues.isEmpty()) emptyList() else tous + pois.mapNotNull { p ->
            p.nom.ifBlank { p.marque }.takeIf { it.isNotBlank() }?.let { Lieu("poi:${p.id}", p.position, "", Alertes.SORTES_POI[p.sorte]?.second ?: p.sorte, it, 3) }
        }
        montres.forEach { lieuxTouchables[it.id] = it }
        val noms = montres.map { norme(it.nom) to it.position }
        val zMin = LieuxEnRoute.zoomMin(enRoute)
        val autres = if (zMin != null && zoom < zMin) emptyList() else (if (enRoute) LieuxEnRoute.pointsInteret(pois, eteintes) else pois).mapNotNull { p ->
            val g = Alertes.genrePoi(p.sorte)
            if (g.famille in eteintes) return@mapNotNull null
            val nom = p.nom.ifBlank { p.marque }
            if (noms.any { (n, q) -> n == norme(nom) && Distance.metres(q, p.position) < 40 }) return@mapNotNull null
            val l = Lieu("poi:${p.id}", p.position, "", Alertes.SORTES_POI[p.sorte]?.second ?: p.sorte, nom, 3)
            lieuxTouchables[l.id] = l
            l
        }
        // En route, ceux d'igor-geo d'abord (les aires, à tout zoom) : jamais coupés par le plafond.
        carte.points(Couche.LIEUX, (if (enRoute) autres + montres else montres + autres).take(CoucheLieux.MAX_POINTS).map { point(it) })
    }

    // --- les avertissements ---
    private suspend fun boucleAlertes() {
        var traficA = 0L
        var traficOu: PointGeo? = null
        var poisOu: PointGeo? = null
        var poisSans = 0L
        while (true) {
            val ici = etat.carte.position.value?.point ?: etat.carte.camera.value?.centre
            val t = horloge()
            if (ici != null) {
                val traficVoulu = Calque.TRAFIC in work.igor.commun.explorer.ModeSport.calquesMontres(etat.carte.reglages.value)
                val bouge = traficOu?.let { Distance.metres(it, ici) > 8000 } ?: true
                if (traficVoulu && (bouge || t - traficA > 5 * 60_000L)) {
                    traficA = t; traficOu = ici
                    try {
                        val tr = Alertes.trafic(geo.appel("traffic", JsonObject(mapOf("latitude" to JsonPrimitive(ici.lat), "longitude" to JsonPrimitive(ici.lon), "radius_km" to JsonPrimitive(10)))))
                        etat.chercher.alertes.trafic.value = tr
                        dessineIncidents(tr.incidents)
                    } catch (x: CancellationException) { throw x } catch (_: Exception) { }
                } else if (!traficVoulu && etat.chercher.alertes.trafic.value != null) {
                    etat.chercher.alertes.trafic.value = null
                    dessineIncidents(emptyList())
                    traficOu = null
                }
                // Les points d'intérêt de la base hors ligne : tous les 2 km ; pas de base : redemandé dans 30 min.
                if ((poisOu == null || Distance.metres(poisOu!!, ici) > 2000) && t - poisSans > 30 * 60_000L) {
                    try {
                        val r = geo.appel("car_map_pois", JsonObject(mapOf("latitude" to JsonPrimitive(ici.lat), "longitude" to JsonPrimitive(ici.lon),
                            "radius_km" to JsonPrimitive(5), "kinds" to JsonPrimitive(Alertes.SORTES_PAR_DEFAUT))))
                        if ((r["ok"] as? JsonPrimitive)?.content == "true") { pois = Alertes.pointsInteret(r); poisOu = ici } else poisSans = t
                    } catch (x: CancellationException) { throw x } catch (_: Exception) { poisSans = t }
                }
            }
            delay(30_000)
        }
    }

    /**
     * Les incidents sur la carte, selon le zoom (Alertes.aDessiner) : rien en vue large, les grands axes seulement
     * jusqu'à 13, tous de près. Comme le site : un trait sur la portion touchée (pointillé si la route est fermée),
     * une pastille au début, sans texte (ce qu'il se passe se lit dans la fiche, en touchant la pastille).
     */
    private fun dessineIncidents(liste: List<Incident>) {
        incidents.clear()
        liste.forEach { incidents[it.id] = it }
        // Ceux que le guidage montre déjà avec leur retard (croquis 247) ne sont pas dessinés deux fois.
        val vus = Alertes.aDessiner(liste, etat.carte.camera.value?.zoom)
            .filter { i -> etat.guidage.alertesVues.none { q -> Distance.metres(q, i.trace.first()) < 300 } }
        carte.points(Couche.ALERTES, vus.map { i ->
            val (c, p) = Alertes.aspect(i.sorte)
            PointCarte(i.id, i.trace.first(), c, p)
        })
        carte.lignes(Couche.ALERTES, vus.filter { it.trace.size > 1 }.map { i ->
            LigneCarte("${i.id}#ligne", i.trace, Alertes.aspect(i.sorte).first, 5f, pointillee = i.ferme)
        })
    }

    // --- la maison ---
    private suspend fun boucleMaison(i: IgorPourExplorer) {
        while (true) {
            try {
                val m = Maisons.lis(i.etats())
                etat.chercher.maison.value = m
                val dedans = Maisons.aLaMaison(m, etat.carte.position.value?.point, etat.guidage.actif.value)
                etat.chercher.aLaMaison.value = dedans
                carte.points(Couche.MAISON, listOfNotNull(m.maison?.let {
                    PointCarte("maison", it.centre, PaletteExplorer.AMBRE, "home", if (dedans) "Vous êtes à la maison" else "Maison", grand = true)
                }))
                // Les zones de Home Assistant ne sont plus dessinées (croquis 156) ; m.zones reste lu pour le reste.
            } catch (x: CancellationException) { throw x } catch (_: Exception) { }
            delay(120_000)
        }
    }

    /** Un lieu sur la carte : son épingle (la forme et la couleur de sa famille, comme le site), ou une pastille ronde. */
    private fun point(l: Lieu, couleur: String? = null, grand: Boolean = false, epingle: Boolean = true): PointCarte {
        val g = Genres.de(l)
        return if (epingle) PointCarte(l.id, l.position, couleur ?: Epingles.couleur(g.famille), g.picto, l.nom.ifBlank { null }, grand, forme = g.famille)
        else PointCarte(l.id, l.position, couleur ?: g.famille.couleur, g.picto, l.nom.ifBlank { null }, grand)
    }

    companion object {
        /** Le délai donné à places/box (igor-geo répond en 18 s au pire, le site coupe à 20 s). */
        const val BOITE_MS = 20_000L
        /** Pas plus d'une phrase automatique d'Igor toutes les 3 s. */
        const val ECART_PHRASES_MS = 3_000L
        /** Une fiche mesurée qui déplacerait le lieu montré de moins que cela (dp) ne déplace pas la carte. */
        const val ECART_FICHE_DP = 12
        /** « Autour de moi » : sous ce zoom, les tuiles chargées ne portent pas assez de lieux ; la carte revient de près. */
        const val ZOOM_AUTOUR = 14.5
        private val MES_PANNEAUX = setOf(Panneau.LIEU, Panneau.RECHERCHE, Panneau.LIEUX, Panneau.LIEUX_IGOR)

        fun norme(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ").trim()

        /** Un résultat de recherche (ou un lieu gardé) en lieu, pour sa fiche ; son adresse toute faite dans les infos. */
        fun lieuDe(r: ResultatRecherche): Lieu = Lieu(
            "r:%.5f,%.5f".format(java.util.Locale.ROOT, r.position.lat, r.position.lon), r.position, "", "", r.nom, 3,
            if (r.adresse.isBlank()) emptyMap() else mapOf(Fiches.ADRESSE to r.adresse),
        )

        fun lieuDe(g: LieuGarde): Lieu = Lieu("g:${g.id}", g.position, "", g.genre, g.nom, 3,
            if (g.adresse.isBlank()) emptyMap() else mapOf(Fiches.ADRESSE to g.adresse))
    }
}
