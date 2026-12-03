package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Carreaux
import work.igor.commun.explorer.DessinTransports
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.Gpx
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.LignesTransport
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.Photos
import work.igor.commun.explorer.Sentier
import work.igor.commun.explorer.Sentiers
import work.igor.commun.explorer.SentiersTuile
import work.igor.commun.explorer.SocleTrajets
import work.igor.commun.explorer.TrajetEnCoursInfo
import work.igor.commun.explorer.TrajetLocal
import work.igor.commun.explorer.Vue
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.Carte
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
    private val carte: Carte,
    private val horloge: () -> Long = System::currentTimeMillis,
    /** La taille de l'écran en dp (pour savoir quels carreaux il montre). */
    private val taille: () -> Pair<Int, Int> = { 400 to 800 },
    private val demande: (suspend (work.igor.commun.explorer.DemandePhrase) -> String?)? = work.igor.commun.explorer.SourceIgor.phrase,
    private val locaux: () -> List<TrajetLocal> = { SocleTrajets.enAttente() },
    private val enCours: kotlinx.coroutines.flow.StateFlow<TrajetEnCoursInfo?> = SocleTrajets.enCours,
) {
    private val reglages get() = etat.carte.reglages
    private fun allume(c: Calque) = reglages.map { c in it.calques }.distinctUntilChanged()
    private fun vue(c: CameraCarte): Vue = taille().let { (w, h) -> Carreaux.vue(c.centre, c.zoom, w, h) }

    suspend fun suis() = coroutineScope {
        launch { transports() }
        launch { sentiers() }
        launch { dessineSentiers() }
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
                    Carreau(horloge(), true, c?.donnees)
                }
            }
            if (cache[k]?.enAttente == true) attend = true
        }
        return attend
    }

    // --- transports en commun (transit/lines?t=11/x/y) ---
    private val tuilesTransport = ConcurrentHashMap<String, Carreau<LignesTransport>>()

    private suspend fun transports() {
        val g = geo ?: return
        combine(allume(Calque.TRANSPORTS), etat.carte.camera) { on, cam -> if (on) cam else null }.collectLatest { cam ->
            if (cam == null || cam.zoom < Gares.ZOOM_LIGNES) { dessineTransports(DessinTransports(emptyList(), emptyList()), cam); return@collectLatest }
            delay(DELAI_MS)
            while (true) {
                val cles = Carreaux.cles(vue(cam), 11, 12)
                val attend = carreaux(tuilesTransport, cles, Gares.REESSAI_MS) { k ->
                    val t = Lecture.lignesTransport(g.get("transit/lines", mapOf("t" to k)))
                    t.enAttente to t
                }
                dessineTransports(Gares.dessin(cles.mapNotNull { tuilesTransport[it]?.donnees }, cam.zoom), cam)
                if (!attend) break
                delay(Gares.REESSAI_MS)
            }
        }
    }

    private fun dessineTransports(d: DessinTransports, cam: CameraCarte?) {
        etat.transports.dessin.value = d
        carte.lignes(Couche.TRANSPORTS_LIGNES, d.lignes.flatMapIndexed { i, l ->
            l.traces.mapIndexed { j, tr -> LigneCarte("tl-$i-$j-${l.id}", tr, l.couleur, Gares.largeur(l.mode)) }
        })
        val proche = (cam?.zoom ?: 0.0) >= ZOOM_STATIONS
        carte.points(Couche.TRANSPORTS_ARRETS, if (!proche) emptyList() else d.stations.map { s ->
            PointCarte(Gares.id(s), s.position, s.couleur, null, s.badge)
        })
    }

    // --- sentiers (trails?t=10/x/y) et tracés gardés ---
    private val tuilesSentiers = ConcurrentHashMap<String, Carreau<SentiersTuile>>()

    private suspend fun sentiers() {
        val g = geo
        combine(allume(Calque.SENTIERS), etat.carte.camera) { on, cam -> if (on) cam else null }.collectLatest { cam ->
            if (cam == null || cam.zoom < Sentiers.ZOOM_MIN || g == null) { etat.sentiers.visibles.value = emptyList(); return@collectLatest }
            delay(DELAI_MS)
            while (true) {
                val cles = Carreaux.cles(vue(cam), Sentiers.ZOOM, Sentiers.MAX_CARREAUX)
                val attend = carreaux(tuilesSentiers, cles, Sentiers.REESSAI_MS) { k ->
                    val t = Lecture.sentiers(g.get("trails", mapOf("t" to k)))
                    t.enAttente to t
                }
                etat.sentiers.visibles.value = cles.mapNotNull { tuilesSentiers[it]?.donnees }.flatMap { it.sentiers }
                if (!attend) break
                delay(Sentiers.REESSAI_MS)
            }
        }
    }

    private suspend fun dessineSentiers() {
        val s = etat.sentiers
        combine(s.visibles, s.gardees, s.choisi, s.trace) { v, g, c, t -> listOf(v, g, c, t) }.collect {
            val choisi = s.choisi.value?.id
            val lignes = s.visibles.value.flatMapIndexed { i, st ->
                st.traces.mapIndexed { j, tr ->
                    LigneCarte("s-$i-$j-${st.id}", tr, Sentiers.couleur(st.reseau, st.couleur), if (st.id == choisi) 5f else 3f, halo = st.id == choisi)
                }
            } + s.gardees.value.flatMapIndexed { i, t ->
                t.lignes.mapIndexed { j, tr -> LigneCarte("gpx-$i-$j", tr, Gpx.COULEUR, 4f, halo = t == s.trace.value) }
            }
            carte.lignes(Couche.SENTIERS, lignes)
        }
    }

    private suspend fun ficheSentier() {
        val s = etat.sentiers
        combine(s.choisi, s.trace) { c, t -> c?.id to t }.distinctUntilChanged().collectLatest { (c, t) ->
            if (c == null && t == null) return@collectLatest
            // Un tracé GPX choisi : la carte le montre en entier.
            if (t != null) t.lignes.flatten().takeIf { it.size >= 2 }?.let { carte.cadre(it) }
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
    private suspend fun modeTrajet() {
        var avant: TrajetEnCoursInfo? = null
        enCours.collect { i ->
            val e = etat.trajetEnCours
            e.trace.value = i?.trace.orEmpty(); e.debut.value = i?.debut; e.distanceM.value = i?.distanceM ?: 0.0; e.horsLigne.value = i?.horsLigne ?: false
            carte.lignes(Couche.TRACE, if (i == null || i.trace.size < 2) emptyList() else listOf(LigneCarte("trace", i.trace, PaletteExplorer.TRACE, 6f)))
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
                        etat.transports.choisis(s.position, "", s)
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
        when (val t = etat.sentierSous(p)) {
            is SentierSous.Trace -> etat.sentiers.choisisTrace(t.trace)
            is SentierSous.Balise -> etat.sentiers.choisisSentier(t.sentier)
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
        /** Les stations du calque des lignes, de près (le site : zoom 12,5). */
        const val ZOOM_STATIONS = 12.5
    }
}

/** Ce qu'il y a sous le doigt parmi les sentiers : un tracé gardé (d'abord), ou un sentier balisé du calque allumé. */
sealed interface SentierSous {
    data class Trace(val trace: work.igor.commun.explorer.TraceGpx) : SentierSous
    data class Balise(val sentier: Sentier) : SentierSous
}

/**
 * Le sentier touché, sans rien ouvrir : la carte touchée ouvre sa fiche (LiaisonTrajets), et la recherche
 * (MoteurChercher) s'abstient alors d'ouvrir un lieu ou « Ce point » : une seule fiche, celle de la ligne sous le doigt.
 */
fun ExplorerEtat.sentierSous(p: work.igor.commun.explorer.PointGeo): SentierSous? {
    val cam = carte.camera.value ?: return null
    val tol = Sentiers.tolerance(cam.zoom, p.lat)
    val gardees = sentiers.gardees.value
    val gardes = gardees.mapIndexed { i, t -> Sentier("gpx-$i", t.nom, "", "", Gpx.COULEUR, t.lignes) }
    Sentiers.touche(p, gardes, tol)?.let { g -> gardees.getOrNull(g.id.removePrefix("gpx-").toInt())?.let { return SentierSous.Trace(it) } }
    if (Calque.SENTIERS !in carte.reglages.value.calques) return null
    return Sentiers.touche(p, sentiers.visibles.value, tol)?.let(SentierSous::Balise)
}
