package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import work.igor.commun.explorer.CarteSport
import work.igor.commun.explorer.ClientCarteSport
import work.igor.commun.explorer.DepartCourse
import work.igor.commun.explorer.Difficulte
import work.igor.commun.explorer.DonneesSport
import work.igor.commun.explorer.FicheCourse
import work.igor.commun.explorer.IgorPourExplorer
import work.igor.commun.explorer.LieuMontagne
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.RaisonGeo
import work.igor.commun.explorer.Sentiers
import work.igor.commun.explorer.SorteMontagne
import work.igor.commun.explorer.SportCourse
import work.igor.commun.montre.CollectionSommets
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.LigneCarte
import work.igor.explorer.ecrans.carte.PointCarte
import java.time.ZoneId

/**
 * La carte Igor Sport (croquis 148, planches B et C) : un monde à part de la ville. Ses départs de course autour de
 * ce que l'on regarde (les Sorties d'igor-geo, comme une application de randonnée : chercher un lieu, la liste, la
 * fiche), ses sommets, cols et refuges, la course choisie et sa fiche ; ni recherche de la ville, ni itinéraire.
 */
class EtatIgorSport(
    /** L'heure (la fenêtre idéale, l'invitation) ; fixée dans les captures. */
    val horloge: () -> Long = System::currentTimeMillis,
) {
    /** Les cartes du carrousel arrivent une à une (planche A) ; coupé dans les captures. */
    var anime = true
    /** La carte seule, sans les commandes de la carte Sport : une séance ouverte dans Igor Sport (croquis 149, C et D). */
    val epure = MutableStateFlow(false)
    private val _filtre = MutableStateFlow(SportCourse.TRAIL)
    val filtre: StateFlow<SportCourse> = _filtre.asStateFlow()
    fun filtre(s: SportCourse) { if (s != _filtre.value) { _filtre.value = s; ferme() } }

    val departs = MutableStateFlow<List<DepartCourse>>(emptyList())
    val lieux = MutableStateFlow<List<LieuMontagne>>(emptyList())
    val donnees = MutableStateFlow<DonneesSport?>(null)
    /** Un mot passager : « Igor cherche des départs… », « Aucun départ de trail à 15 km. »… */
    val avis = MutableStateFlow<String?>(null)
    val charge = MutableStateFlow(false)

    private val _choisi = MutableStateFlow<DepartCourse?>(null)
    val choisi: StateFlow<DepartCourse?> = _choisi.asStateFlow()
    val fiche = MutableStateFlow<FicheCourse?>(null)
    /** Le meilleur passage déjà fait sur la course choisie (secondes) ; null : aucun. */
    val fantomeS = MutableStateFlow<Int?>(null)
    /** La fiche ouverte (planche C) ; « Fiche complète » l'étend (abris, crédits, GPX). */
    val ficheOuverte = MutableStateFlow(false)
    val ficheComplete = MutableStateFlow(false)

    /** Chercher un lieu (« Où courir ? ») : les réponses d'igor-geo. */
    val recherche = MutableStateFlow<List<Pair<String, PointGeo>>>(emptyList())
    /** Le centre demandé à la main (un lieu cherché) ; sinon le centre de la caméra. */
    internal val centreDemande = MutableStateFlow<PointGeo?>(null)

    fun choisis(d: DepartCourse?) {
        if (d?.id == _choisi.value?.id) return
        _choisi.value = d; fiche.value = null; fantomeS.value = null; ficheComplete.value = false
        if (d == null) ficheOuverte.value = false
    }
    fun ouvreFiche() { if (_choisi.value != null) ficheOuverte.value = true }
    fun ferme() { choisis(null); ficheOuverte.value = false }
    fun vaA(p: PointGeo) { centreDemande.value = p; recherche.value = emptyList() }

    /** Le retour d'Android : la fiche complète, puis la fiche, puis la course choisie. */
    fun retour(): Boolean = when {
        ficheComplete.value -> { ficheComplete.value = false; true }
        ficheOuverte.value -> { ficheOuverte.value = false; true }
        _choisi.value != null -> { choisis(null); true }
        recherche.value.isNotEmpty() -> { recherche.value = emptyList(); true }
        else -> false
    }

    fun saison(): Int? = donnees.value?.collection?.saison
}

/** Ce que la carte Sport dessine (couches DEPARTS, SOMMETS, TRACE_SPORT), sans état : essayé seul. */
object DessinSport {
    const val OR = "#FFC83D"
    const val GRIS = "#5A6270"
    const val ORANGE = "#FF6A2B"

    /** « LES CRÊTES 14,2 km · D+ 1120 m » : le nom, la distance, le dénivelé (s'il est connu). */
    fun etiquette(d: DepartCourse): String =
        d.nom.uppercase() + " " + km1(d.distanceKm) + " km" + (d.monteeM?.let { " · D+ ${it.toInt()} m" } ?: "")

    /** Une distance au dixième (« 14,2 »), comme sur les cartes du croquis. */
    fun km1(v: Double): String = "%.1f".format(java.util.Locale.FRANCE, v).removeSuffix(",0")

    /** Les chevrons de difficulté (› › ›), écrits sous la balise. */
    fun chevrons(d: DepartCourse): String = "›".repeat(Difficulte.de(d.distanceKm, d.monteeM).chevrons)

    fun departs(l: List<DepartCourse>, choisi: DepartCourse?): List<PointCarte> = l.map { d ->
        val c = d.id == choisi?.id
        PointCarte(
            "depart:${d.id}", d.depart, d.sport.couleur, d.sport.picto, titre = chevrons(d), grand = c,
            etiquette = etiquette(d),
            // Le plus proche devant ; le choisi par-dessus tout.
            priorite = if (c) 1e6 else -(d.eloignementKm ?: 99.0),
            hexagone = true,
        )
    }

    /** Les sommets : médaille d'or s'ils sont atteints, grise sinon ; nom et altitude dessous. Cols et refuges à part. */
    fun lieux(l: List<LieuMontagne>, c: CollectionSommets?): List<PointCarte> = l.map { x ->
        val titre = listOfNotNull(x.nom, x.alt?.let { "$it m" }).joinToString(" · ").ifEmpty { null }
        when (x.sorte) {
            SorteMontagne.SOMMET -> PointCarte("lieu:${x.id}", x.point, if (CarteSport.atteint(x, c)) OR else GRIS, "medaille", titre)
            SorteMontagne.COL -> PointCarte("lieu:${x.id}", x.point, GRIS, "col", titre)
            SorteMontagne.REFUGE -> PointCarte("lieu:${x.id}", x.point, "#8B6A4A", "refuge", titre)
        }
    }

    /** Le voile du territoire autour de [centre] : sombre, hachuré, percé des cellules parcourues. */
    fun voile(t: work.igor.commun.montre.Territoire, centre: PointGeo) = work.igor.explorer.ecrans.carte.ZoneCarte(
        "territoire", work.igor.commun.explorer.VoileTerritoire.contour(centre), "#0E1726", 0.38f,
        trous = work.igor.commun.explorer.VoileTerritoire.trous(t, centre), hachures = true,
    )

    /** La course choisie : le tracé orange en tirets (planche B). */
    fun trace(f: FicheCourse?): List<LigneCarte> =
        f?.points?.takeIf { it.size >= 2 }?.let { listOf(LigneCarte("course:${f.id}", it, ORANGE, 5f, pointillee = true, lisere = "rgba(0,0,0,0.45)")) } ?: emptyList()
}

/**
 * Le moteur de la carte Sport : tant qu'elle est montrée, il cherche les départs et les lieux autour de ce que l'on
 * regarde (à plus de 3 km du dernier centre, ou un autre sport), lit les données du cœur, et dessine. [client] null
 * (pas appairé, les captures) : rien n'est cherché.
 */
class MoteurIgorSport(
    private val etat: ExplorerEtat,
    private val client: ClientCarteSport?,
    private val igor: IgorPourExplorer?,
    private val carte: Carte,
) {
    private val s get() = etat.sport

    suspend fun suis() = coroutineScope {
        val enSport = etat.carte.mode.map { it == ModeCarte.SPORT }.distinctUntilChanged()
        // Entrer en Sport : la ville se range (panneaux, choix d'itinéraire), les données du cœur sont relues.
        launch {
            enSport.collectLatest { oui ->
                if (!oui) { efface(); return@collectLatest }
                etat.fermePanneaux()
                if (igor != null) s.donnees.value = ou { igor.sport(etat.carte.position.value?.point ?: etat.carte.camera.value?.centre) }
            }
        }
        // Chercher autour du centre (la caméra ou le lieu cherché), par sport.
        launch {
            val centre = combine(etat.carte.camera.map { it?.centre }, s.centreDemande) { c, d -> d ?: c }
                .filter { it != null }.map { it!! }
                .distinctUntilChanged { a, b -> Sentiers.distanceM(a, b) < 3000 }
            combine(enSport, centre, s.filtre) { o, c, f -> Triple(o, c, f) }.collectLatest { (o, c, f) ->
                if (!o || client == null) return@collectLatest
                s.charge.value = true; s.avis.value = null
                // igor-geo lit Overpass et peut dépasser le délai du site ; il garde quand même la réponse : on redemande.
                var d: List<DepartCourse>? = null
                var raison = ""
                for (essai in 0..REESSAIS) {
                    if (essai > 0) { s.avis.value = CHERCHE_ENCORE; delay(REESSAI_MS) }
                    try { d = client.departs(c, f); break } catch (x: CancellationException) { throw x } catch (x: Exception) { raison = RaisonGeo.de(x) }
                }
                s.charge.value = false; s.avis.value = null
                if (d == null) { s.avis.value = "Igor n'a pas pu chercher les départs : $raison" } else {
                    s.departs.value = d.sortedBy { it.eloignementKm ?: 99.0 }
                    if (d.isEmpty()) s.avis.value = "Aucun départ de ${f.nom.lowercase()} à ${CarteSport.RAYON_KM} km."
                }
                ou { client.lieux(c) }?.let { s.lieux.value = it }
            }
        }
        // La course choisie : sa fiche, son fantôme, et la carte qui la cadre.
        launch {
            s.choisi.collectLatest { d ->
                if (d == null || client == null) return@collectLatest
                val f = ou { client.fiche(d.id) } ?: return@collectLatest
                s.fiche.value = f
                // Le survol du parcours, puis la caméra posée au départ, tournée vers le sommet (demandes du 19 décembre).
                val survol = work.igor.commun.explorer.SurvolTrace.course(f.points, f.profil)
                if (survol.isNotEmpty()) carte.survol(survol) else if (f.points.size >= 2) carte.cadre(f.points, 96)
                s.fantomeS.value = igor?.let { i -> ou { i.fantome(f.points) } }?.dureeS
            }
        }
        // Le dessin, seulement en Sport.
        launch {
            combine(enSport, s.departs, s.choisi) { o, l, c -> if (o) DessinSport.departs(l, c) else emptyList() }
                .distinctUntilChanged().collect { carte.points(Couche.DEPARTS, it) }
        }
        launch {
            combine(enSport, s.lieux, s.donnees) { o, l, d -> if (o) DessinSport.lieux(l, d?.collection) else emptyList() }
                .distinctUntilChanged().collect { carte.points(Couche.SOMMETS, it) }
        }
        launch {
            combine(enSport, s.fiche) { o, f -> if (o) DessinSport.trace(f) else emptyList() }
                .distinctUntilChanged().collect { carte.lignes(Couche.TRACE_SPORT, it) }
        }
        // Une piste touchée : survolée de bas en haut, puis posée en haut, face à la pente.
        launch {
            etat.sentiers.piste.collect { p ->
                if (p == null || etat.carte.mode.value != ModeCarte.SPORT) return@collect
                p.traces.maxByOrNull { it.size }?.let(work.igor.commun.explorer.SurvolTrace::piste)?.takeIf { it.isNotEmpty() }?.let(carte::survol)
            }
        }
        // Le voile du territoire (planche B) : sombre et hachuré, percé de ce que l'on a déjà parcouru.
        launch {
            val centre = etat.carte.camera.map { it?.centre }.filter { it != null }.map { it!! }
                .distinctUntilChanged { a, b -> Sentiers.distanceM(a, b) < 8000 }
            combine(enSport, s.donnees.map { it?.territoire }.distinctUntilChanged(), centre) { o, t, c -> Triple(o, t, c) }.collectLatest { (o, t, c) ->
                carte.zone(Couche.TERRITOIRE, if (o && t != null && t.cellules.isNotEmpty()) DessinSport.voile(t, c) else null)
            }
        }
        // Toucher une balise : la course choisie (le carrousel la montre) ; toucher ailleurs : rien.
        launch {
            etat.touches.collect { t ->
                if (t is Touche.Point && t.couche == Couche.DEPARTS) {
                    val id = t.id.removePrefix("depart:")
                    s.departs.value.firstOrNull { it.id == id }?.let(s::choisis)
                }
            }
        }
    }

    /** « Où courir ? » : un lieu cherché par son nom (igor-geo, sorties/lieux). */
    suspend fun cherche(q: String) {
        if (client == null || q.isBlank()) { s.recherche.value = emptyList(); return }
        s.recherche.value = ou { client.ou(q.trim()) } ?: emptyList()
        if (s.recherche.value.isEmpty()) s.avis.value = "Aucun lieu trouvé pour « ${q.trim()} »."
    }

    private fun efface() {
        s.ferme()
        carte.points(Couche.DEPARTS, emptyList()); carte.points(Couche.SOMMETS, emptyList()); carte.lignes(Couche.TRACE_SPORT, emptyList())
        carte.zone(Couche.TERRITOIRE, null)
    }

    private suspend fun <T> ou(f: suspend () -> T): T? =
        try { f() } catch (x: CancellationException) { throw x } catch (_: Exception) { null }

    companion object {
        /** Les départs redemandés après un échec (le site coupe à 20 s, igor-geo finit et garde) : combien de fois, après combien. */
        const val REESSAIS = 2
        const val REESSAI_MS = 15_000L
        const val CHERCHE_ENCORE = "Igor cherche encore les départs…"

        /** L'invitation d'Igor (planche B), d'après le ciel, la Body Battery et l'agenda ; null : pas d'invitation. */
        fun invitation(d: DonneesSport?, depart: DepartCourse?, maintenant: Long, zone: ZoneId = ZoneId.systemDefault()): String? =
            d?.let { CarteSport.invitation(CarteSport.fenetre(it.heures, maintenant, zone), it.energie, it.occupe, depart) }
    }
}
