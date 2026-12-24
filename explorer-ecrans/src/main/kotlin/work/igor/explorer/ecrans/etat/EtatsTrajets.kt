package work.igor.explorer.ecrans.etat

// L'état des transports, des sentiers, des souvenirs, des trajets et du mode trajet (socle). Sans Android : les
// lectures passent par igor-geo ([Geo]), la logique est dans commun (Gares, Sentiers, Photos, Carnet, Socle).

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.Carnet
import work.igor.commun.explorer.Departs
import work.igor.commun.explorer.DessinTransports
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.GeoException
import work.igor.commun.explorer.RaisonGeo
import work.igor.commun.explorer.DemandePhrase
import work.igor.commun.explorer.Gpx
import work.igor.commun.explorer.Grappe
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Profil
import work.igor.commun.explorer.Sentier
import work.igor.commun.explorer.SentierInfo
import work.igor.commun.explorer.Sentiers
import work.igor.commun.explorer.Souvenir
import work.igor.commun.explorer.Souvenirs
import work.igor.commun.explorer.Station
import work.igor.commun.explorer.TraceGpx
import work.igor.commun.explorer.TracesGardees
import work.igor.commun.explorer.Trajet
import work.igor.commun.explorer.TrajetLocal
import java.time.ZoneId

private fun mot(e: Throwable): String = RaisonGeo.de(e)

private suspend fun <T> essaie(f: suspend () -> T): Result<T> = try { Result.success(f()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }

/** Une gare ou un arrêt, ses passages en temps réel (croquis 59, image 5 ; inventaire § 10 et § 15). */
class EtatTransports {
    /** Où l'on demande les passages (la gare touchée, ou un arrêt donné par la fiche d'un lieu). */
    val position = MutableStateFlow<PointGeo?>(null)
    val nom = MutableStateFlow("")
    /** La station du calque des lignes, si c'en est une (ses pastilles). */
    val station = MutableStateFlow<Station?>(null)
    val departs = MutableStateFlow<Departs?>(null)
    /** Quand les passages ont été lus (« lu chez … il y a 20 s », croquis 159). */
    val lusA = MutableStateFlow<Long?>(null)
    /** L'heure (fixée dans les essais et les captures). */
    var maintenant: () -> Long = System::currentTimeMillis
    /** Le calque : lignes et stations des carreaux de la vue. */
    val dessin = MutableStateFlow(DessinTransports(emptyList(), emptyList()))
    /**
     * Les carrés de zoom 11 (« 11/x/y ») où igor-geo a ses stations, dessinées : les arrêts du fond de carte leur
     * laissent la place là seulement, et restent ailleurs (croquis 159, 21 décembre).
     */
    val couverts = MutableStateFlow<Set<String>>(emptySet())

    fun choisis(position: PointGeo, nom: String = "", station: Station? = null) {
        this.position.value = position; this.nom.value = nom; this.station.value = station; departs.value = null
    }

    fun oublie() { position.value = null; station.value = null; departs.value = null; lusA.value = null; nom.value = "" }

    /** transit?lat&lon&name, gardé aux passages de la station touchée ([Gares.pourStation]) ; une panne devient un « indisponible », jamais une erreur. */
    suspend fun lisPassages(geo: Geo?) {
        val p = position.value ?: return
        if (geo == null) return
        val q = mapOf("lat" to "%.6f".format(java.util.Locale.ROOT, p.lat), "lon" to "%.6f".format(java.util.Locale.ROOT, p.lon), "name" to nom.value.take(80)) +
            listOfNotNull(Gares.modeDemande(station.value)?.let { "mode" to it })
        lusA.value = maintenant()
        departs.value = essaie { Lecture.departs(geo.get("transit", q)).let { d -> d.copy(departs = Gares.pourStation(d.departs, station.value)) } }.getOrElse { Departs(true, false, mot(it), null, emptyList(), emptyList(), null) }
        departs.value?.arret?.nom?.takeIf { it.isNotBlank() && nom.value.isBlank() }?.let { nom.value = it }
    }

    fun titre(): String = nom.value.ifBlank { departs.value?.arret?.nom.orEmpty() }.ifBlank { "Arrêt" }
}

/** Les sentiers balisés et les tracés gardés (inventaire § 14). */
class EtatSentiers {
    /** L'heure et le fuseau des textes (« Aujourd'hui », « Partir avant… ») : fixés dans les captures. */
    var maintenant: () -> Long = System::currentTimeMillis
    var zone: ZoneId = ZoneId.systemDefault()
    /** Les sentiers des carreaux de la vue (calque « Sentiers »). */
    val visibles = MutableStateFlow<List<Sentier>>(emptyList())
    /** Les pistes de ski des carreaux de la vue (calque « Pistes ») et la piste touchée (Igor Sport, croquis 148). */
    val pistes = MutableStateFlow<List<work.igor.commun.explorer.Piste>>(emptyList())
    val piste = MutableStateFlow<work.igor.commun.explorer.Piste?>(null)
    val pistesAvis = MutableStateFlow<String?>(null)
    /** Le sentier balisé touché, et sa fiche (trails/info). */
    val choisi = MutableStateFlow<Sentier?>(null)
    val sentier = MutableStateFlow<SentierInfo?>(null)
    val ficheMot = MutableStateFlow<String?>(null)
    /** Un tracé gardé choisi (GPX importé ou sentier gardé). */
    val trace = MutableStateFlow<TraceGpx?>(null)
    val profil = MutableStateFlow<Profil?>(null)
    /** « Profil du sentier… », ou pourquoi il n'y en a pas. */
    val profilMot = MutableStateFlow<String?>(null)
    val longueurM = MutableStateFlow(0.0)
    /** Ce qu'Igor dit de la randonnée (« Igor prépare »). */
    val igor = MutableStateFlow<String?>(null)
    val gardees = MutableStateFlow<List<TraceGpx>>(emptyList())
    /** Un mot passager (« Gardé », « fichier illisible »). */
    val message = MutableStateFlow<String?>(null)
    /** Ce que le calque des sentiers dit tant qu'il ne peut pas tout montrer (« chargement des environs… »), ou null. */
    val avis = MutableStateFlow<String?>(null)

    /** Où les tracés gardés vont (un fichier privé de l'appareil, écrit hors du fil de l'écran par l'hôte). */
    var range: (List<TraceGpx>) -> Unit = {}
    /** La lecture d'un GPX (remplaçable dans les essais, pour voir sur quel fil elle tourne). */
    var lecteur: (String, String?) -> TraceGpx? = Gpx::lis

    fun charge(texte: String?) { gardees.value = TracesGardees.lis(texte) }
    fun charge(l: List<TraceGpx>) { gardees.value = l }

    private fun change(l: List<TraceGpx>) { gardees.value = l; range(l) }

    fun choisisPiste(p: work.igor.commun.explorer.Piste) { oublie(); piste.value = p }
    fun choisisSentier(s: Sentier) { piste.value = null; choisi.value = s; trace.value = null; sentier.value = null; ficheMot.value = "Fiche du sentier…"; oublieProfil() }
    /** Un tracé choisi (masqué, il se réaffiche : on vient de le demander). */
    fun choisisTrace(t: TraceGpx) {
        val vu = if (!t.visible && t in gardees.value) TracesGardees.change(gardees.value, t, visible = true).also { change(it.first) }.second else t
        trace.value = vu; piste.value = null; choisi.value = null; sentier.value = null; ficheMot.value = null; oublieProfil()
    }
    fun oublie() { piste.value = null; choisi.value = null; trace.value = null; sentier.value = null; ficheMot.value = null; oublieProfil() }
    private fun oublieProfil() { profil.value = null; profilMot.value = null; igor.value = null }

    fun titre(): String = trace.value?.nom ?: choisi.value?.let { listOf(it.ref, it.nom).filter(String::isNotBlank).joinToString(" · ") }?.ifBlank { null } ?: "Sentier balisé"

    /** Les lignes du sentier choisi (tous ses morceaux de la vue) ou du tracé. */
    fun lignes(): List<List<PointGeo>> = trace.value?.lignes ?: choisi.value?.let { c -> visibles.value.filter { it.id == c.id }.flatMap { it.traces }.ifEmpty { c.traces } }.orEmpty()

    fun km(): Double = trace.value?.km?.takeIf { it > 0 } ?: sentier.value?.let(Sentiers::km) ?: (lignes().sumOf(Sentiers::longueurM) / 1000)
    fun montee(): Double = trace.value?.montee?.takeIf { it > 0 } ?: profil.value?.montee?.takeIf { it > 0 } ?: Sentiers.montee(sentier.value)

    /** Un fichier GPX ouvert : lu hors du fil de l'écran ([fil]), puis gardé (huit au plus) ; faux s'il est illisible. */
    suspend fun importe(texte: String, fichier: String?, fil: CoroutineContext = Dispatchers.Default): Boolean {
        val t = withContext(fil) { lecteur(texte, fichier) }
        if (t == null) { message.value = "Ce fichier n'est pas un tracé GPX lisible."; return false }
        change(TracesGardees.ajoute(gardees.value, t))
        message.value = "Tracé « ${t.nom} » gardé."
        // Le tracé tel que gardé (sa couleur libre).
        choisisTrace(gardees.value.firstOrNull { it.nom == t.nom } ?: t)
        return true
    }

    /** « Garder » le sentier choisi parmi les tracés. */
    fun gardeChoisi() {
        val l = lignes()
        if (l.isEmpty()) return
        val t = TraceGpx(titre().take(60), l, emptyList(), Math.round(km() * 100) / 100.0, montee())
        change(TracesGardees.ajoute(gardees.value, t))
        message.value = "Gardé dans vos tracés : « ${t.nom} »"
    }

    fun supprime(t: TraceGpx) { change(gardees.value.filter { it != t }); if (trace.value == t) oublie() }

    // « Mes tracés » : nom, couleur, affiché ou masqué, par tracé (conception GPS du 10 décembre 2026, § 4).
    /** Renomme [t] (nettoyé ; vide : rien ; pris : numéroté) ; le tracé choisi suit. */
    fun renomme(t: TraceGpx, nom: String) = remplace(t, TracesGardees.renomme(gardees.value, t, nom))
    fun colore(t: TraceGpx, couleur: String) = remplace(t, TracesGardees.change(gardees.value, t, couleur = couleur))
    /** Affiché ou masqué ; masquer le tracé choisi ferme sa fiche. */
    fun montre(t: TraceGpx, visible: Boolean) {
        remplace(t, TracesGardees.change(gardees.value, t, visible = visible))
        if (!visible && trace.value?.nom == t.nom) oublie()
    }

    private fun remplace(t: TraceGpx, r: Pair<List<TraceGpx>, TraceGpx>) {
        if (r.second == t) return
        change(r.first)
        if (trace.value == t) trace.value = r.second
    }

    suspend fun lisFiche(geo: Geo?) {
        val c = choisi.value ?: return
        if (geo == null) { ficheMot.value = null; return }
        essaie { Lecture.sentierInfo(geo.get("trails/info", mapOf("id" to c.id.take(24)))) }
            .onSuccess { sentier.value = it; ficheMot.value = if (it == null) "Pas de fiche pour ce sentier." else null }
            .onFailure { ficheMot.value = "Fiche indisponible pour l'instant." }
    }

    /** Le profil : les altitudes de l'IGN par igor-geo (elevation). */
    suspend fun lisProfil(geo: Geo?) {
        val e = Sentiers.echantillons(lignes())
        longueurM.value = e.longueurM
        if (e.points.size < 2) { profilMot.value = "Pas de tracé à mesurer."; return }
        if (geo == null) { profilMot.value = "Altitudes indisponibles."; return }
        profilMot.value = "Profil du sentier…"
        essaie { Lecture.profil(geo.post("elevation", Sentiers.demandeAltitudes(e))) }
            .onSuccess { p -> profil.value = p?.takeIf { it.altitudes.size >= 2 }; profilMot.value = if (profil.value == null) "Altitudes indisponibles pour l'instant." else null }
            .onFailure { profilMot.value = "Altitudes indisponibles : ${mot(it)}" }
    }

    /**
     * « Igor prépare » : les lieux le long du tracé (places/near), puis la phrase d'Igor (route sans outils) ;
     * un site trop ancien pour elle : on le dit, rien d'autre n'est demandé.
     */
    suspend fun prepare(geo: Geo?, demande: (suspend (DemandePhrase) -> String?)?, maintenant: Long, zone: ZoneId = ZoneId.systemDefault()) {
        val l = lignes()
        if (l.isEmpty()) return
        if (demande == null) { igor.value = "Igor n'est pas joignable d'ici."; return }
        igor.value = "Igor prépare la randonnée…"
        val lieux = if (geo == null) emptyList() else essaie {
            Lecture.lieuxProches(geo.get("places/near", mapOf("p" to Sentiers.pointsAutour(l), "r" to "400", "n" to "50", "s" to Sentiers.LIEUX_RANDO)))
        }.getOrDefault(emptyList())
        val ici = l.first().first()
        val jour = work.igor.commun.explorer.Soleil.jour(java.time.Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate(), ici)
        val coucher = (jour as? work.igor.commun.explorer.JourSolaire.Normal)?.coucher?.let { Carnet.heure(it, zone) }
        val q = Sentiers.preparation(titre(), km(), montee(), Carnet.heure(maintenant, zone), coucher, lieux)
        val r = essaie { demande(q) }
        igor.value = if (r.isSuccess && r.getOrNull() == null) DemandePhrase.SITE_ANCIEN
            else r.getOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: "Igor n'a pas répondu."
    }
}

/** Les souvenirs : les photos de Nextcloud sur la carte (inventaire § 18). */
class EtatSouvenirs {
    /** L'heure et le fuseau des textes (« Aujourd'hui », « Partir avant… ») : fixés dans les captures. */
    var maintenant: () -> Long = System::currentTimeMillis
    var zone: ZoneId = ZoneId.systemDefault()
    val souvenirs = MutableStateFlow<Souvenirs?>(null)
    val grappes = MutableStateFlow<List<Grappe>>(emptyList())
    /** La visionneuse : les photos prises autour, la photo montrée, son image (1024 px). */
    val visionneuse = MutableStateFlow<List<Souvenir>>(emptyList())
    val indice = MutableStateFlow(0)
    val image = MutableStateFlow<ByteArray?>(null)
    val imageMot = MutableStateFlow<String?>(null)
    /** « réglez Nextcloud » ou le compte des photos, dit une fois à l'allumage du calque. */
    val message = MutableStateFlow<String?>(null)

    fun ouvre(p: Souvenir) {
        val toutes = souvenirs.value?.photos.orEmpty().ifEmpty { listOf(p) }
        val v = work.igor.commun.explorer.Photos.voisines(p, toutes).ifEmpty { listOf(p) }
        visionneuse.value = v
        indice.value = v.indexOfFirst { it.id == p.id }.coerceAtLeast(0)
        image.value = null
    }

    fun photo(): Souvenir? = visionneuse.value.getOrNull(indice.value)

    fun suivante(): Boolean = va(indice.value + 1)
    fun precedente(): Boolean = va(indice.value - 1)
    private fun va(i: Int): Boolean {
        if (i !in visionneuse.value.indices || i == indice.value) return false
        indice.value = i; image.value = null; imageMot.value = null
        return true
    }

    suspend fun lisImage(geo: Geo?) {
        val p = photo() ?: return
        if (geo == null) { imageMot.value = "Photo indisponible"; return }
        imageMot.value = "Chargement…"
        val o = essaie { geo.octets("souvenirs/thumb", mapOf("id" to p.id.toString(), "s" to work.igor.commun.explorer.Photos.GRANDE.toString())) }.getOrNull()
        if (photo()?.id != p.id) return
        image.value = o
        imageMot.value = if (o == null) "Photo indisponible" else null
    }
}

/** Mes trajets (croquis 59, image 9) : ceux d'igor-geo et ceux de la file du téléphone (« en attente »). */
class EtatTrajets {
    /** L'heure et le fuseau des textes (« Aujourd'hui », « Partir avant… ») : fixés dans les captures. */
    var maintenant: () -> Long = System::currentTimeMillis
    var zone: ZoneId = ZoneId.systemDefault()
    val liste = MutableStateFlow<List<Trajet>>(emptyList())
    val enAttente = MutableStateFlow<List<TrajetLocal>>(emptyList())
    val choisi = MutableStateFlow<Trajet?>(null)
    /** Les tracés lus (trips/<clé>), pour les petits tracés de la liste. */
    val traces = MutableStateFlow<Map<String, List<PointGeo>>>(emptyMap())
    val mot = MutableStateFlow<String?>(null)
    val chargement = MutableStateFlow(false)

    /** Tous, du plus récent au plus ancien : ceux d'Igor et ceux qui attendent le réseau. */
    fun tous(): List<Trajet> = (liste.value + enAttente.value.map(Carnet::local)).sortedByDescending { it.debut }

    fun estEnAttente(t: Trajet) = t.cle.startsWith("local-")

    fun trace(t: Trajet): List<PointGeo> = t.trace.ifEmpty { traces.value[t.cle].orEmpty() }

    suspend fun lis(geo: Geo?, locaux: () -> List<TrajetLocal>, details: Int = 10) {
        enAttente.value = runCatching(locaux).getOrDefault(emptyList())
        if (geo == null) { mot.value = if (enAttente.value.isEmpty()) "Igor n'est pas joignable d'ici." else null; return }
        chargement.value = true
        essaie { Lecture.trajets(geo.get("trips", mapOf("limit" to "50"))) }
            .onSuccess { liste.value = it; mot.value = if (it.isEmpty() && enAttente.value.isEmpty()) "Aucun trajet enregistré pour l'instant." else null }
            .onFailure { mot.value = if ((it as? GeoException)?.status == 403) SANS_DROIT else "Trajets indisponibles : ${mot(it)}" }
        chargement.value = false
        for (t in liste.value.take(details)) if (t.cle !in traces.value) lisDetail(geo, t)
    }

    private suspend fun lisDetail(geo: Geo, t: Trajet): Trajet? {
        if (!Regex("^[0-9a-f]{20}$").matches(t.cle)) return null
        val d = essaie { Lecture.trajet(geo.get("trips/${t.cle}")) }.getOrNull() ?: return null
        traces.value = traces.value + (t.cle to d.trace)
        return d
    }

    suspend fun choisis(geo: Geo?, t: Trajet) {
        choisi.value = t
        if (t.trace.isEmpty() && geo != null) lisDetail(geo, t)?.let { d -> if (choisi.value?.cle == t.cle) choisi.value = d }
    }

    companion object {
        /** igor-geo garde les trajets au niveau « tout » : un rôle au niveau « carte » voit la carte, pas les trajets. */
        const val SANS_DROIT = "Trajets indisponibles : le rôle de ce téléphone n'a que l'accès « carte » ; il faut l'accès « tout » (rôles du site d'Igor)."
    }
}

/** Le trajet en cours, téléphone sur le socle (croquis 59, image 8) : tracé rouge, gros chiffres. */
class EtatTrajetEnCours {
    /** L'heure et le fuseau des textes (« Aujourd'hui », « Partir avant… ») : fixés dans les captures. */
    var maintenant: () -> Long = System::currentTimeMillis
    var zone: ZoneId = ZoneId.systemDefault()
    val trace = MutableStateFlow<List<PointGeo>>(emptyList())
    val debut = MutableStateFlow<Long?>(null)
    val distanceM = MutableStateFlow(0.0)
    /** Le réseau manque : « hors ligne » en ambre. */
    val horsLigne = MutableStateFlow(false)

    /**
     * « Démarrer un trajet » (croquis 200) : compté ici, à la main, sans destination ni socle ; null : aucun. Il n'est pas
     * enregistré dans « Mes trajets » (seul le Bluetooth de la voiture enregistre).
     */
    val manuel = MutableStateFlow<Long?>(null)
    private var compteur: work.igor.commun.explorer.Enregistreur? = null

    fun demarre() {
        if (debut.value != null || manuel.value != null) return
        val t = maintenant()
        compteur = work.igor.commun.explorer.Enregistreur(t); distanceM.value = 0.0; manuel.value = t
    }

    fun termine() { if (manuel.value == null) return; manuel.value = null; compteur = null; if (debut.value == null) distanceM.value = 0.0 }

    /** Une position reçue : la distance du trajet à la main avance (les relevés imprécis ou trop proches sont laissés). */
    internal fun position(t: Long, p: PointGeo, vitesse: Double?, precision: Double?) {
        val c = compteur ?: return
        if (debut.value == null && c.ajoute(work.igor.commun.explorer.PointTrajet(t, p.lat, p.lon, vitesse, precision))) distanceM.value = c.distanceM
    }
}

