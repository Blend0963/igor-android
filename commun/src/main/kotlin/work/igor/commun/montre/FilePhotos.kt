package work.igor.commun.montre

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import work.igor.commun.Answer

/** L'état de la file des photos : en attente, abandonnées depuis le démarrage, et pourquoi elle s'est arrêtée. */
data class EtatFilePhotos(val enAttente: Int, val abandonnees: Int, val arret: ArretMontre?)

/**
 * La file d'envoi des photos de la sortie, gardée sur le téléphone et rejouée quand le réseau revient (sur le modèle
 * de [FileMontre]) : rien n'est perdu hors ligne.
 *
 * - une photo à la fois, dans l'ordre d'arrivée ; la même photo (séance et `pid`) ajoutée deux fois ne part qu'une fois ;
 * - 200 (dont `deja`) : faite, effacée ;
 * - 400, 404 « séance inconnue », 409 « trop de photos », 413 : abandonnée pour de bon (comptée, jamais gardée) ;
 * - pas de réseau, 401, 403, une autre 404 (site d'avant), 429, 5xx : tout reste, la file s'arrête ;
 * - bornes : [maxElements] photos et [maxOctets] octets ; pleine, elle refuse (la photo reste dans le téléphone).
 *
 * Chaque photo : `p<numéro>.json` (séance, `pid`, adresse) et `p<numéro>.bin` (le JPEG réduit, sans métadonnées).
 */
class FilePhotos(
    private val rangement: RangementFile,
    private val maxElements: Int = 200,
    private val maxOctets: Long = 150L * 1024 * 1024,
) {
    private class Place(val nom: String, val seance: String, val pid: String, val chemin: String, val taille: Int)

    private val verrou = Any()
    private val unSeulEnvoi = Mutex()
    private val attente = LinkedHashMap<String, Place>()
    private var octets = 0L
    private var suivant = 0L
    private var abandonnees = 0
    private var generation = 0

    @Volatile var arret: ArretMontre? = null
        private set

    /** Pourquoi la dernière photo abandonnée l'a été (null : aucune). */
    @Volatile var derniereRefus: IssuePhoto? = null
        private set

    init {
        for (nom in rangement.noms()) {
            val num = META.matchEntire(nom)?.groupValues?.get(1) ?: continue
            suivant = maxOf(suivant, num.toLong() + 1)
            val base = "p$num"
            val p = rangement.lire(nom)?.let { lisEntete(base, String(it)) }
            val taille = rangement.lire("$base.bin")?.size
            if (p == null || taille == null) { rangement.effacer(nom); rangement.effacer("$base.bin"); continue }
            val place = Place(p.nom, p.seance, p.pid, p.chemin, taille)
            attente.remove(cle(place))?.let { efface(it); octets -= it.taille }
            attente[cle(place)] = place; octets += taille
        }
    }

    /** Met une photo dans la file ; faux si elle ne peut pas partir (pas un JPEG, trop grosse, identifiants) ou si la file est pleine. */
    fun ajoute(seanceId: String, pid: String, t: Long?, lat: Double?, lon: Double?, jpeg: ByteArray): Boolean = synchronized(verrou) {
        val chemin = PhotosSortie.chemin(seanceId, pid, t, lat, lon) ?: return false
        if (!PhotosSortie.estJpeg(jpeg) || jpeg.size > PhotosSortie.OCTETS_MAX) return false
        val k = "$seanceId/$pid"
        val ancien = attente[k]
        val sans = octets - (ancien?.taille ?: 0)
        if ((ancien == null && attente.size >= maxElements) || sans + jpeg.size > maxOctets) return false
        val nom = "p%010d".format(suivant++)
        rangement.ecrire("$nom.bin", jpeg)
        rangement.ecrire("$nom.json", entete(seanceId, pid, chemin).toByteArray())
        if (rangement.lire("$nom.json") == null) { rangement.effacer("$nom.bin"); return false }
        ancien?.let { efface(it); attente.remove(k) }
        attente[k] = Place(nom, seanceId, pid, chemin, jpeg.size)
        octets = sans + jpeg.size
        true
    }

    fun enAttente(seanceId: String): Int = synchronized(verrou) { attente.values.count { it.seance == seanceId } }

    fun etat(): EtatFilePhotos = synchronized(verrou) { EtatFilePhotos(attente.size, abandonnees, arret) }

    /** La séance est effacée : ses photos en attente ne partiront pas. */
    fun oublieSeance(seanceId: String) = synchronized(verrou) {
        attente.values.filter { it.seance == seanceId }.forEach { attente.remove(cle(it)); octets -= it.taille; efface(it) }
    }

    /** Tout s'en va (« Oublier cet appareil », « Tout effacer »). */
    fun vide() = synchronized(verrou) {
        rangement.noms().forEach(rangement::effacer)
        attente.clear(); octets = 0; abandonnees = 0; arret = null; derniereRefus = null
        generation++
    }

    /** Rejoue la file ; [poste] envoie au site ([ClientPhotos.envoie] ; lève sans réseau). */
    suspend fun envoie(poste: suspend (String, ByteArray) -> Answer): EtatFilePhotos = unSeulEnvoi.withLock {
        while (true) {
            val (tete, depart) = synchronized(verrou) { attente.values.firstOrNull()?.let { it to generation } } ?: break
            val corps = rangement.lire("${tete.nom}.bin")
            if (corps == null) { retire(tete); continue }
            val r = try {
                poste(tete.chemin, corps)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (synchronized(verrou) { depart == generation }) arret = ArretMontre.HorsLigne
                return@withLock etat()
            }
            if (synchronized(verrou) { depart != generation }) return@withLock etat()
            when (val i = ClientPhotos.issue(r)) {
                IssuePhoto.Faite, IssuePhoto.Deja -> retire(tete)
                IssuePhoto.Attendre -> { arret = ArretMontre.deStatut(r.status); return@withLock etat() }
                else -> { retire(tete); synchronized(verrou) { abandonnees++ }; derniereRefus = i }
            }
        }
        arret = null
        etat()
    }

    private fun retire(p: Place) = synchronized(verrou) {
        if (attente[cle(p)] === p) { attente.remove(cle(p)); octets -= p.taille; efface(p) }
    }

    private fun cle(p: Place) = "${p.seance}/${p.pid}"

    private fun efface(p: Place) { rangement.effacer("${p.nom}.json"); rangement.effacer("${p.nom}.bin") }

    private fun entete(seance: String, pid: String, chemin: String): String = buildJsonObject {
        put("seance", seance); put("pid", pid); put("chemin", chemin)
    }.toString()

    private class Entete(val nom: String, val seance: String, val pid: String, val chemin: String)

    /** Relu strictement : l'adresse doit être exactement celle de cette séance et de cette photo. */
    private fun lisEntete(nom: String, s: String): Entete? = try {
        val o = Json.parseToJsonElement(s) as JsonObject
        fun t(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val seance = t("seance")?.takeIf(ClientMontre.ID::matches)
        val pid = t("pid")?.takeIf(PhotosSortie.PID::matches)
        val chemin = t("chemin")
        if (seance == null || pid == null || chemin == null) null
        else {
            val base = PhotosSortie.base(seance, pid)
            if (chemin == base || (chemin.startsWith("$base?") && QUERY.matches(chemin.substringAfter('?')))) Entete(nom, seance, pid, chemin) else null
        }
    } catch (_: Exception) { null }

    private companion object {
        val META = Regex("^p(\\d{10})\\.json$")
        val QUERY = Regex("^[a-z0-9=&.-]{1,120}$")
    }
}
