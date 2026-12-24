package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.ModeSport
import work.igor.commun.explorer.ModeTransport
import work.igor.commun.explorer.Carreaux
import work.igor.commun.explorer.DessinTransports
import work.igor.commun.explorer.Epingles
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.FiltreTransports
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.PlaquesArrets
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.Gpx
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.LignesTransport
import work.igor.commun.explorer.Station
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.Photos
import work.igor.commun.explorer.Sentier
import work.igor.commun.explorer.Sentiers
import work.igor.commun.explorer.SentiersTuile
import work.igor.commun.explorer.SocleTrajets
import work.igor.commun.explorer.TrajetEnCoursInfo
import work.igor.commun.explorer.TrajetLocal
import work.igor.commun.explorer.Vue
import work.igor.commun.explorer.ZoneVisible
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.CarteSportive
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.LigneCarte
import work.igor.explorer.ecrans.carte.PointCarte
import java.util.concurrent.ConcurrentHashMap

/**
 * Les calques et les écrans des transports, des sentiers, des souvenirs, des trajets et du mode trajet, liés à la
 * carte et à igor-geo tant que l'écran d'Explorer est là (à côté de [LiaisonCarte]) :
 * - calques : les carreaux de la vue demandés une fois (redemandés tant qu'igor-geo les prépare), dessinés ;
 * - touches : une station, une grappe de photos, un sentier près du doigt ouvrent leur panneau ;
 * - panneaux : les passages relus toutes les 30 s, la fiche et le profil d'un sentier, l'image d'une photo, la liste
 *   des trajets ;
 * - le socle : le trajet en cours ([SocleTrajets]) dessiné en rouge ; Explorer passe en mode trajet quand il commence.
 */
class LiaisonTrajets(
    private val etat: ExplorerEtat,
    private val geo: Geo?,
    carte: Carte,
    private val horloge: () -> Long = System::currentTimeMillis,
    /** La taille de l'écran en dp (pour savoir quels carreaux il montre). */
    private val taille: () -> Pair<Int, Int> = { 400 to 800 },
    private val demande: (suspend (work.igor.commun.explorer.DemandePhrase) -> String?)? = work.igor.commun.explorer.SourceIgor.phrase,
    private val locaux: () -> List<TrajetLocal> = { SocleTrajets.enAttente() },
    private val enCours: kotlinx.coroutines.flow.StateFlow<TrajetEnCoursInfo?> = SocleTrajets.enCours,
) {
    /**
     * La carte, qui sépare la ville du sport (CarteSportive) : les transports, les souvenirs et les trajets sont des
     * couches de la ville, jamais sur la carte Sport (21 décembre 2026 : les arrêts y passaient, l'activité donnant ici
     * la vraie carte et non celle des écrans).
     */
    private val carte: CarteSportive = carte as? CarteSportive ?: CarteSportive(carte)
    private val reglages get() = etat.carte.reglages
    private fun allume(c: Calque) = reglages.map { c in ModeSport.calquesMontres(it) }.distinctUntilChanged()
    private fun vue(c: CameraCarte): Vue = taille().let { (w, h) -> Carreaux.vue(c.centre, c.zoom, w, h) }
    /** La boîte de la zone que l'écran montre vraiment, la carte penchée et tournée comprises (ZoneVisible) : les carreaux. */
    private fun zoneVue(c: CameraCarte): Vue = taille().let { (w, h) -> ZoneVisible.vue(c.centre, c.zoom, c.cap, c.inclinaison, w, h) }

    suspend fun suis() = coroutineScope {
        launch { etat.carte.mode.collect { carte.sport(it == ModeCarte.SPORT) } }
        launch { etat.deporte.collect { carte.deporte(it) } }
        launch { transports() }
        launch { sentiers() }
        launch { dessineSentiers() }
        launch { pistes() }
        launch { dessinePistes() }
        launch { dessineTraces() }
        launch { souvenirs() }
        launch { dessineSouvenirs() }
        launch { trajets() }
        launch { modeTrajet() }
        launch { touches() }
        launch { passages() }
        launch { ficheSentier() }
        launch { imageSouvenir() }
    }

    // --- les carreaux (z/x/y) : chacun demandé une fois ; « en attente », redemandé plus tard ---
    private class Carreau<T>(val at: Long, val enAttente: Boolean, val donnees: T?)

    private suspend fun <T> carreaux(
        cache: MutableMap<String, Carreau<T>>, cles: List<String>, reessaiMs: Long,
        surErreur: (Exception) -> Unit = {},
        lis: suspend (String) -> Pair<Boolean, T?>,
    ): Boolean {
        var attend = false
        for (k in cles) {
            val c = cache[k]
            if (c == null || (c.enAttente && horloge() - c.at >= reessaiMs)) {
                cache[k] = try {
                    val (enAttente, d) = lis(k)
                    Carreau(horloge(), enAttente, d ?: c?.donnees)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    surErreur(e)
                    Carreau(horloge(), true, c?.donnees)
                }
            }
            if (cache[k]?.enAttente == true) attend = true
        }
        return attend
    }

    // --- transports en commun (transit/lines?t=11/x/y) ---
    private val tuilesTransport = ConcurrentHashMap<String, Carreau<LignesTransport>>()

    /**
     * Comme le site (tlTick) : les carreaux sont demandés pour le calque des lignes (dès le zoom 9,5) ou pour les
     * pastilles des stations, qui vont avec les lieux (famille « Transports » allumée, dès le zoom 12,5).
     */
    private suspend fun transports() {
        val g = geo ?: return
        val stations = etat.chercher.couche.eteintes.map { Famille.TRANSPORT !in it }.distinctUntilChanged()
        // En Sport, aucun transport : ni lignes, ni arrêts, et rien de demandé à igor-geo (Gares.voulu).
        val ville = etat.carte.mode.map { it != ModeCarte.SPORT }.distinctUntilChanged()
        // Croquis 162 : les modes montrés ; un changement redessine ce qui est là (le dessin entier est gardé, filtré au dessin).
        combine(allume(Calque.TRANSPORTS), stations, ville, etat.carte.camera, etat.chercher.couche.modesTransport) { on, st, v, cam, _ -> Triple(on && v, st && v, cam) }.collectLatest { (on, st, cam) ->
            if (cam == null || !Gares.voulu(on, st, cam.zoom)) {
                dessineTransports(DessinTransports(emptyList(), emptyList()), cam, on, st); etat.transports.couverts.value = emptySet(); return@collectLatest
            }
            // Ce qui est déjà dessiné suit tout de suite le calque, la famille et le zoom ; la lecture attend la fin du geste.
            dessineTransports(etat.transports.dessin.value, cam, on, st, geste = true)
            delay(DELAI_MS)
            while (true) {
                // Les carreaux de ce que l'écran montre, penché compris ; trop nombreux (de haut et très penché) : ceux de la vue à plat.
                val cles = Carreaux.cles(zoneVue(cam), 11, 12).ifEmpty { Carreaux.cles(vue(cam), 11, 12) }
                val attend = carreaux(tuilesTransport, cles, Gares.REESSAI_MS) { k ->
                    val t = Lecture.lignesTransport(g.get("transit/lines", mapOf("t" to k)))
                    t.enAttente to t
                }
                dessineTransports(dessinDe(cles.mapNotNull { tuilesTransport[it]?.donnees }), cam, on, st)
                // Les arrêts de Mapbox ne laissent la place que sous les carrés complets où igor-geo a ses stations (croquis 159).
                etat.transports.couverts.value = if (!st) emptySet() else Gares.couverts(cles.associateWith { tuilesTransport[it]?.donnees })
                if (!attend) break
                delay(Gares.REESSAI_MS)
            }
        }
    }

    /**
     * Les lignes dans leur couleur, leur numéro le long (calque allumé) ; chaque station une épingle de son mode
     * (croquis 108 : sa forme et sa teinte, [Epingles.contourArret], [Gares.couleurEpingle]), le pictogramme du mode, rien
     * d'écrit dessous (13 décembre ; famille « Transports » allumée). Gares dès 12 (avec les autres lieux), métro dès 12,5, tram dès 13,5, bus
     * dès 15 : la liste est refaite pour le zoom du moment (jamais celle d'un zoom plus proche), dans la vue seulement ;
     * quand deux épingles se chevauchent, la gare, puis le métro, puis le tram passent devant le bus ([Gares.priorite]).
     */
    // --- ce qui est déjà parti vers la carte (21 décembre : la carte ramait, tout repartait à chaque image d'un geste) ---
    private var carreauxDessines: List<LignesTransport> = emptyList()
    private var dessinDesCarreaux: DessinTransports? = null
    private var lignesEnvoyees: Triple<DessinTransports, Boolean, Double>? = null
    private var arretsEnvoyes: Pair<DessinTransports, Boolean>? = null
    private var paliersArrets = -1
    private var vuesEnvoyees: List<Station>? = null
    // Croquis 162 : le dessin filtré par les modes montrés, gardé tant que le dessin et les modes ne changent pas
    // (le même objet d'une image à l'autre, sinon tout repartirait pendant un geste).
    private var filtreDe: Pair<DessinTransports, Set<ModeTransport>>? = null
    private var filtre: DessinTransports? = null

    private fun filtre(tout: DessinTransports): DessinTransports {
        val modes = etat.chercher.couche.modesTransport.value
        val avant = filtreDe
        if (avant != null && avant.first === tout && avant.second == modes) return filtre!!
        return FiltreTransports.applique(tout, modes).also { filtreDe = tout to modes; filtre = it }
    }

    /** Le dessin des carreaux : le même objet tant que ce sont les mêmes carreaux lus (rien n'est refait ni renvoyé). */
    private fun dessinDe(carreaux: List<LignesTransport>): DessinTransports {
        val avant = dessinDesCarreaux
        if (avant != null && carreaux.size == carreauxDessines.size && carreaux.indices.all { carreaux[it] === carreauxDessines[it] }) return avant
        return Gares.dessin(carreaux).also { carreauxDessines = carreaux; dessinDesCarreaux = it }
    }

    /**
     * [geste] : appelé à chaque image d'un geste. Les lignes ne repartent que si le dessin, le calque ou leur largeur
     * (le zoom arrondi à la demi-unité) changent ; les arrêts, pendant le geste, seulement si le dessin, la famille ou un
     * palier de zoom changent (le moteur cache déjà chaque arrêt sous son zoom), puis, le geste fini, si ceux de la vue changent.
     */
    private fun dessineTransports(tout: DessinTransports, cam: CameraCarte?, lignes: Boolean, stations: Boolean, geste: Boolean = false) {
        val z = cam?.zoom ?: 0.0
        etat.transports.dessin.value = tout
        val d = filtre(tout)
        val zl = Math.round(z * 2) / 2.0
        val cleL = Triple(d, lignes, if (lignes) zl else 0.0)
        val avantL = lignesEnvoyees
        if (avantL == null || avantL.first !== d || avantL.second != cleL.second || avantL.third != cleL.third) {
            lignesEnvoyees = cleL
            carte.lignes(Couche.TRANSPORTS_LIGNES, if (!lignes) emptyList() else d.lignes.flatMapIndexed { i, l ->
                l.traces.mapIndexed { j, tr -> LigneCarte("tl-$i-$j-${l.id}", tr, l.couleur, Gares.largeur(l.mode, zl), lisere = Gares.LISERE, texte = Gares.numero(l, z)) }
            })
        }
        val palier = Gares.palier(z)
        val avantA = arretsEnvoyes
        val memes = avantA != null && avantA.first === d && avantA.second == stations && paliersArrets == palier
        if (geste && memes) return
        val vues = if (!stations || cam == null) emptyList() else {
            // Le trapèze vraiment vu (penchée, tournée) ; au-delà du plafond, le premier plan d'abord : les plus proches
            // du centre de la caméra, ou de l'utilisateur s'il est dans la zone (relecture du 13 décembre).
            val zone = taille().let { (w, h) -> ZoneVisible.coins(cam.centre, cam.zoom, cam.cap, cam.inclinaison, w, h) }
            val ici = etat.carte.position.value?.point
            Gares.aMontrer(d.stations, z, zone, if (ici != null && ZoneVisible.contient(zone, ici)) ici else cam.centre)
        }
        if (memes && vues == vuesEnvoyees) return
        arretsEnvoyes = d to stations; paliersArrets = palier; vuesEnvoyees = vues
        carte.points(Couche.TRANSPORTS_ARRETS, vues.map { s ->
            // Croquis 159 B : la lettre du mode, puis ses lignes dans leurs couleurs (une de loin, trois de près et « +n »).
            PointCarte(Gares.id(s), s.position, Gares.couleurEpingle(s.mode), Gares.picto(s.mode),
                zoomMin = Gares.zoomMin(s.mode), priorite = Gares.priorite(s.mode), plaque = PlaquesArrets.de(s, z))
        })
    }

    // --- sentiers (trails?t=10/x/y) et tracés gardés ---
    private val tuilesSentiers = ConcurrentHashMap<String, Carreau<SentiersTuile>>()

    /**
     * Tous les sentiers balisés (GR, GRP, PR, locaux) des carrés de la vue, comme le site (trailsTick) : igor-geo les
     * demande à OpenStreetMap carré par carré et les garde ; un carré qu'il télécharge encore est redemandé toutes les
     * 31 s, et l'écran le dit ([EtatSentiers.avis]). Vus de trop haut (sous le zoom 9,5), ils s'en vont.
     */
    private suspend fun sentiers() {
        val g = geo
        val s = etat.sentiers
        combine(allume(Calque.SENTIERS), etat.carte.camera) { on, cam -> if (on) cam else null }.collectLatest { cam ->
            if (cam == null || g == null) { s.visibles.value = emptyList(); s.avis.value = null; return@collectLatest }
            if (cam.zoom < Sentiers.ZOOM_MIN) {
                s.visibles.value = emptyList()
                // Dit un instant, pas tant que l'on reste en haut.
                if (s.avis.value != Sentiers.TROP_HAUT && !tropHautDit) { tropHautDit = true; s.avis.value = Sentiers.TROP_HAUT; delay(4_000) }
                s.avis.value = null
                return@collectLatest
            }
            tropHautDit = false
            delay(DELAI_MS)
            while (true) {
                val cles = Carreaux.clesProches(vue(cam), Sentiers.ZOOM, Sentiers.MAX_CARREAUX)
                var erreur: String? = null
                val attend = carreaux(tuilesSentiers, cles, Sentiers.REESSAI_MS, surErreur = { e ->
                    erreur = (e as? work.igor.commun.explorer.GeoException)?.message ?: "la carte ne répond pas (pas d'internet ?)."
                }) { k ->
                    val t = Lecture.sentiers(g.get("trails", mapOf("t" to k)))
                    t.enAttente to t
                }
                val tuiles = cles.mapNotNull { tuilesSentiers[it]?.donnees }
                s.visibles.value = tuiles.flatMap { it.sentiers }
                s.avis.value = Sentiers.mot(cam.zoom, tuiles.size, attend, tuiles.isNotEmpty() && tuiles.all { it.horsFrance }, erreur)
                if (!attend) break
                delay(Sentiers.REESSAI_MS)
            }
        }
    }
    private var tropHautDit = false

    /**
     * Le dessin du site (hikeLayers) : chaque sentier dans sa couleur (la sienne, sinon celle de son réseau) sur son
     * liseré (blanc pour un GR, jaune pour un GRP), plus large de près, son numéro ou son nom le long dès le zoom 12 ;
     * les tracés importés en plus, en orange sur blanc.
     */
    private suspend fun dessineSentiers() {
        val s = etat.sentiers
        // Au demi-zoom près : la largeur et les noms suivent le zoom sans tout redessiner à chaque geste.
        val zoom = etat.carte.camera.map { Math.floor((it?.zoom ?: 14.0) * 2) / 2 }.distinctUntilChanged()
        // En Sport, un départ choisi : les autres tracés s'effacent, le sien est seul (croquis 178, planche B).
        val seul = etat.sport.seul
        combine(s.visibles, s.choisi, zoom, seul) { _, _, z, c -> z to c }.collect { (z, c) ->
            if (c) { carte.lignes(Couche.SENTIERS, emptyList()); return@collect }
            val choisi = s.choisi.value?.id
            val large = Sentiers.largeur(z)
            val lignes = s.visibles.value.flatMapIndexed { i, st ->
                val couleur = Sentiers.couleur(st.reseau, st.couleur, st.osmc)
                val lisere = Sentiers.lisere(st.reseau)
                val texte = Sentiers.texte(st, z)
                st.traces.mapIndexed { j, tr ->
                    LigneCarte("s-$i-$j-${st.id}", tr, couleur, if (st.id == choisi) large * 1.6f else large, halo = st.id == choisi, lisere = lisere, texte = texte)
                }
            }
            carte.lignes(Couche.SENTIERS, lignes)
        }
    }

    // --- pistes de ski (pistes?t=10/x/y, Igor Sport, croquis 148) ---
    private val tuilesPistes = ConcurrentHashMap<String, Carreau<work.igor.commun.explorer.PistesTuile>>()

    /** Les pistes des carrés de la vue, seulement avec le filtre Ski (sinon la carte ne montre que des départs) : igor-geo les demande à OpenStreetMap en fond, on redemande. */
    private suspend fun pistes() {
        val g = geo
        val s = etat.sentiers
        // (Les stations sont là : le domaine choisi vient d'elles, les carreaux ne servent plus. Croquis 188.)
        combine(allume(Calque.PISTES), etat.sport.filtre, etat.carte.camera, etat.sport.ski.liste) { on, f, cam, st -> if (on && f == work.igor.commun.explorer.FamilleSport.SKI && st.isEmpty()) cam else null }.collectLatest { cam ->
            if (cam == null || g == null || cam.zoom < work.igor.commun.explorer.Pistes.ZOOM_MIN) { s.pistes.value = emptyList(); s.pistesAvis.value = null; return@collectLatest }
            delay(DELAI_MS)
            while (true) {
                val cles = Carreaux.clesProches(vue(cam), work.igor.commun.explorer.Pistes.ZOOM, work.igor.commun.explorer.Pistes.MAX_CARREAUX)
                val attend = carreaux(tuilesPistes, cles, work.igor.commun.explorer.Pistes.REESSAI_MS, surErreur = {}) { k ->
                    val t = Lecture.pistes(g.get("pistes", mapOf("t" to k)))
                    t.enAttente to t
                }
                s.pistes.value = cles.mapNotNull { tuilesPistes[it]?.donnees }.flatMap { it.pistes }
                s.pistesAvis.value = if (attend) work.igor.commun.explorer.Pistes.CHARGEMENT else null
                if (!attend) break
                delay(work.igor.commun.explorer.Pistes.REESSAI_MS)
            }
        }
    }

    /** Chaque piste dans la couleur de sa difficulté, les remontées en pointillé ; la piste touchée en halo. */
    private suspend fun dessinePistes() {
        val s = etat.sentiers
        val zoom = etat.carte.camera.map { Math.floor((it?.zoom ?: 14.0) * 2) / 2 }.distinctUntilChanged()
        combine(s.pistes, s.piste, zoom, etat.sport.choix) { _, _, z, c -> z to c }.collect { (z, c) ->
            // En Sport (croquis 178, planche B), la piste choisie est dessinée à part, en plein ; les autres restent, à 25 %.
            val fait = (c as? ChoixSport.UnePiste)?.piste?.id
            fun teinte(couleur: String) = if (c == null) couleur else work.igor.commun.explorer.TracesSport.pale(couleur, work.igor.commun.explorer.TracesSport.AUTRES_PISTES)
            val choisie = s.piste.value?.id
            val large = work.igor.commun.explorer.Pistes.largeur(z)
            carte.lignes(Couche.PISTES, s.pistes.value.flatMapIndexed { i, p ->
                if (p.id == fait) return@flatMapIndexed emptyList()
                val couleur = teinte(work.igor.commun.explorer.Pistes.couleur(p))
                p.traces.mapIndexed { j, tr ->
                    LigneCarte("p-$i-$j-${p.id}", tr, couleur, if (p.id == choisie) large * 1.6f else large,
                        pointillee = work.igor.commun.explorer.Pistes.pointillee(p), halo = p.id == choisie,
                        lisere = teinte(work.igor.commun.explorer.Pistes.lisere(p)), texte = if (c == null) work.igor.commun.explorer.Pistes.texte(p, z) else null)
                }
            })
        }
    }

    /** Mes tracés GPX affichés, sur leur couche, chacun dans sa couleur sur un liseré blanc ; le tracé choisi en halo. */
    private suspend fun dessineTraces() {
        val s = etat.sentiers
        val seul = etat.sport.seul
        combine(s.gardees, s.trace, seul) { l, choisi, c -> (if (c) emptyList() else l) to choisi?.nom }.distinctUntilChanged().collect { (l, choisi) ->
            carte.lignes(Couche.TRACES_GPX, l.withIndex().filter { it.value.visible }.flatMap { (i, t) ->
                t.lignes.mapIndexed { j, tr -> LigneCarte("gpx-$i-$j", tr, t.couleur, 4f, halo = t.nom == choisi, lisere = "#FFFFFF") }
            })
        }
    }

    private suspend fun ficheSentier() {
        val s = etat.sentiers
        combine(s.choisi, s.trace) { c, t -> c?.id to t }.distinctUntilChanged().collectLatest { (c, t) ->
            if (c == null && t == null) return@collectLatest
            // Un tracé choisi (GPX gardé ou sentier balisé) : survolé comme l'aperçu d'une épreuve, puis posé au départ.
            val ligne = (t?.lignes ?: s.choisi.value?.traces)?.maxByOrNull { it.size }
            val survol = ligne?.let { work.igor.commun.explorer.SurvolTrace.trace(it, null) }.orEmpty()
            if (survol.isNotEmpty()) carte.survol(survol) else t?.lignes?.flatten()?.takeIf { it.size >= 2 }?.let { carte.cadre(it) }
            if (c != null) s.lisFiche(geo)
            s.lisProfil(geo)
        }
    }

    /** « Igor prépare » la randonnée choisie. */
    suspend fun prepare() = etat.sentiers.prepare(geo, demande, horloge())

    // --- souvenirs (souvenirs?bbox=) ---
    private suspend fun souvenirs() {
        val g = geo
        var dit = false
        var cle: String? = null
        combine(allume(Calque.SOUVENIRS), etat.carte.camera) { on, cam -> if (on) cam else null }.collectLatest { cam ->
            if (cam == null || g == null) {
                if (cam == null) { etat.souvenirs.souvenirs.value = null; cle = null; dit = false }
                return@collectLatest
            }
            delay(DELAI_MS)
            val v = vue(cam)
            val k = listOf(v.ouest, v.sud, v.est, v.nord).joinToString(",") { "%.2f".format(java.util.Locale.ROOT, it) }
            if (k == cle) return@collectLatest
            val s = runCatching { Lecture.souvenirs(g.get("souvenirs", mapOf("bbox" to v.bbox(0.5)))) }.getOrNull() ?: return@collectLatest
            if (!dit) {
                dit = true
                etat.souvenirs.message.value = Photos.message(s)
                // Sans Nextcloud : le dire dans le panneau des souvenirs.
                if (!s.actif) etat.panneaux.ouvre(Panneau.SOUVENIR)
            }
            if (!s.actif) return@collectLatest
            cle = k
            etat.souvenirs.souvenirs.value = s
        }
    }

    private suspend fun dessineSouvenirs() {
        val zoom = etat.carte.camera.map { it?.zoom?.let { z -> Math.round(z * 2) / 2.0 } ?: 0.0 }.distinctUntilChanged()
        combine(etat.souvenirs.souvenirs, zoom) { s, z -> Photos.grappes(s?.photos.orEmpty(), z) }.collect { g ->
            etat.souvenirs.grappes.value = g
            carte.points(Couche.SOUVENIRS, g.map { x ->
                PointCarte(x.id, x.position, PaletteExplorer.VIOLET, "image-multiple", if (x.photos.size > 1) x.photos.size.toString() else null, grand = x.photos.size > 1)
            })
        }
    }

    private suspend fun imageSouvenir() {
        val s = etat.souvenirs
        combine(etat.panneaux.ouvert, s.visionneuse, s.indice) { p, v, i -> if (p == Panneau.SOUVENIR) v.getOrNull(i)?.id else null }
            .distinctUntilChanged().collectLatest { id -> if (id != null) s.lisImage(geo) }
    }

    // --- mes trajets (trips, trips/<clé>) ---
    private suspend fun trajets() = coroutineScope {
        launch {
            etat.panneaux.ouvert.map { it == Panneau.TRAJETS }.distinctUntilChanged().collectLatest { ouvert ->
                if (ouvert) etat.trajets.lis(geo, locaux)
            }
        }
        val t = etat.trajets
        combine(allume(Calque.TRAJETS), t.choisi, t.traces) { on, c, _ -> if (on && c != null) c to t.trace(c) else null }.collect { x ->
            carte.lignes(Couche.TRAJETS, if (x == null || x.second.size < 2) emptyList() else listOf(LigneCarte("trajet-${x.first.cle}", x.second, PaletteExplorer.TRACE, 5f, halo = true)))
        }
    }

    // --- le mode trajet (socle) ---
    private suspend fun modeTrajet(): Unit = kotlinx.coroutines.coroutineScope {
        launch { etat.carte.position.collect { p -> if (p != null) etat.trajetEnCours.position(p.instant, p.point, p.vitesse, p.precision) } }
        var avant: TrajetEnCoursInfo? = null
        // Relié à la voiture, plus de tracé rouge derrière la flèche (demande du 20 décembre 2026) : il cachait la route.
        // L'enregistrement continue ; la couche reste vide.
        enCours.collect { i ->
            val e = etat.trajetEnCours
            e.trace.value = i?.trace.orEmpty(); e.debut.value = i?.debut; e.distanceM.value = i?.distanceM ?: 0.0; e.horsLigne.value = i?.horsLigne ?: false
            carte.lignes(Couche.TRACE, emptyList())
            // Le trajet de la voiture prend la suite de celui commencé à la main.
            if (i != null) e.termine()
            if (i != null && avant == null) etat.passeEnMode(ModeExplorer.TRAJET)
            if (i == null && avant != null && etat.mode.value == ModeExplorer.TRAJET) etat.passeEnMode(ModeExplorer.EXPLORATION)
            avant = i
        }
    }

    // --- ce que l'on touche ---
    private suspend fun touches() {
        etat.touches.collect { t ->
            when (t) {
                is Touche.Point -> when (t.couche) {
                    Couche.TRANSPORTS_ARRETS -> etat.transports.dessin.value.stations.firstOrNull { Gares.id(it) == t.id }?.let { s ->
                        // Croquis 162 : la station telle qu'elle est montrée (ses modes montrés), pour en demander les passages.
                        val vue = FiltreTransports.station(s, etat.chercher.couche.modesTransport.value) ?: s
                        etat.transports.choisis(vue.position, "", vue)
                        etat.panneaux.ouvre(Panneau.TRANSPORT)
                    }
                    Couche.SOUVENIRS -> etat.souvenirs.grappes.value.firstOrNull { it.id == t.id }?.let { g ->
                        val z = etat.carte.camera.value?.zoom ?: 0.0
                        if (g.photos.size > 1 && z <= Photos.ZOOM_SEUL) carte.recentre(g.position, minOf(z + 2, 18.5))
                        else { etat.souvenirs.ouvre(g.photos.first()); etat.panneaux.ouvre(Panneau.SOUVENIR) }
                    }
                    else -> {}
                }
                is Touche.Carte -> sentierTouche(t.point)
                else -> {}
            }
        }
    }

    private fun sentierTouche(p: work.igor.commun.explorer.PointGeo) {
        // En Sport, la carte Igor Sport s'en charge (MoteurIgorSport) : jamais la fiche d'Explorer.
        if (etat.carte.mode.value == ModeCarte.SPORT) return
        when (val t = etat.sentierSous(p)) {
            is SentierSous.Trace -> etat.sentiers.choisisTrace(t.trace)
            is SentierSous.Balise -> etat.sentiers.choisisSentier(t.sentier)
            is SentierSous.Piste -> etat.sentiers.choisisPiste(t.piste)
            null -> return
        }
        etat.panneaux.ouvre(Panneau.SENTIER)
    }

    // --- les passages d'une gare, relus toutes les 30 s tant que sa fiche est ouverte ---
    private suspend fun passages() {
        combine(etat.panneaux.ouvert, etat.transports.position) { p, pos -> if (p == Panneau.TRANSPORT) pos else null }
            .distinctUntilChanged().collectLatest { pos ->
                if (pos == null) return@collectLatest
                while (true) { etat.transports.lisPassages(geo); delay(Gares.RELECTURE_MS) }
            }
    }

    companion object {
        /** On attend que la carte ne bouge plus avant de demander (le site : 350 ms). */
        const val DELAI_MS = 350L
        /** Les stations, de près (le site : zoom 12,5). */
        const val ZOOM_STATIONS = Gares.ZOOM_STATIONS
    }
}

/** Ce qu'il y a sous le doigt parmi les sentiers : un tracé gardé (d'abord), ou un sentier balisé du calque allumé. */
sealed interface SentierSous {
    data class Trace(val trace: work.igor.commun.explorer.TraceGpx) : SentierSous
    data class Balise(val sentier: Sentier) : SentierSous
    /** Une piste de ski ou une remontée (Igor Sport, croquis 148). */
    data class Piste(val piste: work.igor.commun.explorer.Piste) : SentierSous
}

/**
 * Le sentier touché, sans rien ouvrir : la carte touchée ouvre sa fiche (LiaisonTrajets), et la recherche
 * (MoteurChercher) s'abstient alors d'ouvrir un lieu ou « Ce point » : une seule fiche, celle de la ligne sous le doigt.
 */
fun ExplorerEtat.sentierSous(p: work.igor.commun.explorer.PointGeo): SentierSous? {
    val cam = carte.camera.value ?: return null
    val tol = Sentiers.tolerance(cam.zoom, p.lat)
    // Seuls les tracés affichés se touchent.
    val gardees = sentiers.gardees.value.filter { it.visible }
    val gardes = gardees.mapIndexed { i, t -> Sentier("gpx-$i", t.nom, "", "", t.couleur, t.lignes) }
    Sentiers.touche(p, gardes, tol)?.let { g -> gardees.getOrNull(g.id.removePrefix("gpx-").toInt())?.let { return SentierSous.Trace(it) } }
    // Les pistes d'abord : sur un domaine skiable, c'est elles qu'on vise.
    if (Calque.PISTES in ModeSport.calquesMontres(carte.reglages.value)) {
        val pistes = sentiers.pistes.value
        Sentiers.touche(p, pistes.map(work.igor.commun.explorer.Pistes::commeSentier), tol)?.let { s -> pistes.firstOrNull { it.id == s.id }?.let { return SentierSous.Piste(it) } }
    }
    if (Calque.SENTIERS !in ModeSport.calquesMontres(carte.reglages.value)) return null
    return Sentiers.touche(p, sentiers.visibles.value, tol)?.let(SentierSous::Balise)
}
