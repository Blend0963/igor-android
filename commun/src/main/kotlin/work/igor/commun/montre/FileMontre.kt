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
import work.igor.connect.contrat.Sorte
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Où la file range ses éléments : un dossier de l'application (un fichier par nom), ou la mémoire dans les essais. */
interface RangementFile {
    fun ecrire(nom: String, octets: ByteArray)
    fun lire(nom: String): ByteArray?
    fun effacer(nom: String)
    fun noms(): List<String>
}

/** Un [RangementFile] dans un dossier : écrit à côté puis renommé (jamais un fichier à moitié écrit). */
class RangementDossier(private val dossier: File) : RangementFile {
    private fun f(nom: String): File? = if (NOM.matches(nom)) File(dossier, nom) else null

    @Synchronized override fun ecrire(nom: String, octets: ByteArray) {
        val f = f(nom) ?: return
        try {
            dossier.mkdirs()
            val voisin = File(dossier, "$nom.tmp")
            voisin.writeBytes(octets)
            try {
                Files.move(voisin.toPath(), f.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(voisin.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (_: Exception) {
            // Disque plein : l'élément n'est pas gardé ; la file le sait (lire rend null) et le laisse chez Connect.
        }
    }

    @Synchronized override fun lire(nom: String): ByteArray? = try { f(nom)?.takeIf { it.isFile }?.readBytes() } catch (_: Exception) { null }
    @Synchronized override fun effacer(nom: String) { try { f(nom)?.delete() } catch (_: Exception) { } }
    @Synchronized override fun noms(): List<String> =
        try { dossier.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }?.map { it.name }?.sorted() } catch (_: Exception) { null } ?: emptyList()

    private companion object { val NOM = Regex("^[a-z0-9][a-z0-9._-]{0,80}$") }
}

/** Un élément de la file : [id] est celui de la donnée chez Connect (accusé après le site), [chemin] la route du site. */
data class ElementMontre(val id: String, val sorte: Sorte, val methode: String, val chemin: String)

/** Pourquoi le dernier envoi s'est arrêté avant la fin (en clair, sans adresse ni valeur). */
enum class ArretMontre(val phrase: String) {
    HorsLigne("hors ligne"),
    NonAutorise("ce téléphone n'a pas le droit (403)"),
    TropTot("trop de demandes, nouvel essai plus tard (429)"),
    MaisonInjoignable("site injoignable (502)"),
    NonRegle("non réglé sur la machine d'Igor (503)"),
    SiteTropAncien("site d'Igor trop ancien (404)"),
    /** Un 4xx sans le corps JSON du site : un relais devant lui (reverse proxy) a refusé, pas le site. */
    Intermediaire("le serveur intermédiaire refuse les gros envois"),
    Autre("réponse inattendue du site"),
    ;

    companion object {
        fun deStatut(s: Int): ArretMontre = when (s) {
            401, 403 -> NonAutorise
            404 -> SiteTropAncien
            429 -> TropTot
            502 -> MaisonInjoignable
            503 -> NonRegle
            else -> Autre
        }
    }
}

data class EtatFileMontre(val enAttente: Int, val misDeCote: Int, val dernierEnvoi: Long?, val arret: ArretMontre?)

/**
 * La file d'envoi au site de ce que la montre a donné (jours, nuits, séances, FIT), gardée sur le téléphone et rejouée
 * quand le réseau revient : rien n'est perdu sans réseau. Les mêmes règles que la file de la voiture (FileEnvoi) :
 *
 * - un élément à la fois, dans l'ordre d'arrivée ;
 * - 200 (dont `deja:true`) : fait, effacé, puis accusé à Connect, qui efface sa copie ;
 * - un 4xx (sauf 401, 403, 404, 429) dont le corps est le JSON d'erreur du site ([ClientMontre.mot]) : refusé pour de
 *   bon par le site, mis de côté (les [COTE_MAX] derniers sont gardés, [COTE_JOURS] jours au plus), et accusé aussi :
 *   Igor tient la donnée, Connect n'a plus à la garder ni à l'annoncer ;
 * - le même 4xx sans ce corps (une page d'un relais, Nginx…) : ce n'est pas le site qui refuse ; on garde tout et on
 *   s'arrête ([ArretMontre.Intermediaire]), sans accuser ;
 * - 401, 403, 404, 429, 5xx, tout autre statut, pas de réseau : on garde tout et on s'arrête, sans accuser ;
 * - bornes : [maxElements] éléments et [maxOctets] octets ; pleine, la file refuse (rien n'est perdu : non accusée, la
 *   donnée reste chez Connect, qui l'annoncera encore).
 *
 * Chaque élément : deux fichiers `e<numéro>.json` (son en-tête) et `e<numéro>.bin` (le corps envoyé tel quel).
 */
class FileMontre(
    private val rangement: RangementFile,
    private val horloge: () -> Long,
    private val maxElements: Int = 500,
    private val maxOctets: Long = 200L * 1024 * 1024,
) {
    /** [quand] : pour un élément mis de côté, l'heure où il l'a été (il s'en va après [COTE_JOURS] jours). */
    private class Place(val nom: String, val element: ElementMontre, val taille: Int, val quand: Long = 0)

    private val verrou = Any()
    private val unSeulEnvoi = Mutex()
    private val attente = LinkedHashMap<String, Place>()
    private val cote = LinkedHashMap<String, Place>()
    private var octets = 0L
    private var suivant = 0L
    private var dernierEnvoi: Long? = null
    private var generation = 0

    @Volatile var arret: ArretMontre? = null
        private set

    init {
        for (nom in rangement.noms()) {
            val m = META.matchEntire(nom) ?: continue
            val (lettre, num) = m.destructured
            suivant = maxOf(suivant, num.toLong() + 1)
            val texte = rangement.lire(nom)?.let { String(it) }
            val e = texte?.let(::lisEntete)
            val corps = "$lettre$num.bin"
            val taille = rangement.lire(corps)?.size
            if (e == null || taille == null) { rangement.effacer(nom); rangement.effacer(corps); continue }
            if (lettre == "e") {
                val p = Place("$lettre$num", e, taille)
                attente[e.id]?.let { efface(it); octets -= it.taille }; attente[e.id] = p; octets += taille
            } else {
                // Un élément mis de côté sans date (version précédente) prend celle d'aujourd'hui : il partira dans 30 jours.
                val quand = lisQuand(texte) ?: horloge().also { rangement.ecrire(nom, entete(e, lisStatut(texte), it).toByteArray()) }
                cote[e.id] = Place("$lettre$num", e, taille, quand)
            }
        }
        dernierEnvoi = rangement.lire(DERNIER)?.let { String(it).toLongOrNull() }
        purgeCote()
    }

    /** Met un élément dans la file ; faux s'il n'y entre pas (pleine). Le même identifiant remplace l'ancien. */
    fun ajoute(e: ElementMontre, corps: ByteArray): Boolean = synchronized(verrou) {
        val ancien = attente[e.id]
        val sans = octets - (ancien?.taille ?: 0)
        if ((ancien == null && attente.size >= maxElements) || sans + corps.size > maxOctets) return false
        val nom = "e%010d".format(suivant++)
        rangement.ecrire("$nom.bin", corps)
        rangement.ecrire("$nom.json", entete(e, null).toByteArray())
        if (rangement.lire("$nom.json") == null) { rangement.effacer("$nom.bin"); return false }
        ancien?.let { efface(it); attente.remove(e.id) }
        attente[e.id] = Place(nom, e, corps.size)
        octets = sans + corps.size
        true
    }

    /** Une donnée de [taille] octets entrerait-elle (taille annoncée par Connect, au plus celle de l'élément) ? */
    fun peutPrendre(taille: Long): Boolean = synchronized(verrou) { attente.size < maxElements && octets + taille <= maxOctets }

    fun contient(id: String): Boolean = synchronized(verrou) { id in attente }
    fun misDeCote(id: String): Boolean = synchronized(verrou) { id in cote }

    fun etat(): EtatFileMontre = synchronized(verrou) { EtatFileMontre(attente.size, cote.size, dernierEnvoi, arret) }

    /**
     * Tout s'en va : appelé par « Oublier la montre » (Montre.oublier) et par « Oublier cet appareil »
     * (OubliMontre.appareil, qui efface aussi le dossier).
     */
    fun vide() = synchronized(verrou) {
        rangement.noms().forEach(rangement::effacer)
        attente.clear(); cote.clear(); octets = 0; dernierEnvoi = null; arret = null
        generation++
    }

    /**
     * Rejoue la file : [poste] envoie au site (ClientMontre::envoie ; lève sans réseau), [accuser] dit à Connect
     * qu'il peut effacer sa copie.
     */
    suspend fun envoie(poste: suspend (String, String, ByteArray) -> Answer, accuser: (String) -> Unit): EtatFileMontre = unSeulEnvoi.withLock {
        purgeCote()
        // Ceux que l'intermédiaire a refusés pendant ce passage : gardés (non accusés), on passe aux suivants.
        val bloques = HashSet<String>()
        while (true) {
            val (tete, depart) = synchronized(verrou) { attente.values.firstOrNull { it.element.id !in bloques }?.let { it to generation } } ?: break
            val corps = rangement.lire("${tete.nom}.bin")
            if (corps == null) { synchronized(verrou) { if (attente[tete.element.id] === tete) { attente.remove(tete.element.id); octets -= tete.taille; efface(tete) } }; continue }
            val r = try {
                poste(tete.element.methode, tete.element.chemin, corps)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (synchronized(verrou) { depart == generation }) arret = ArretMontre.HorsLigne
                return@withLock etat()
            }
            if (synchronized(verrou) { depart != generation }) return@withLock etat()
            when (r.status) {
                200 -> { fait(tete); accuser(tete.element.id) }
                in REFUS_POSSIBLES -> {
                    if (ClientMontre.motDuSite(r.body) == null) bloques += tete.element.id
                    else { metDeCote(tete, r.status); accuser(tete.element.id) }
                }
                else -> { arret = ArretMontre.deStatut(r.status); return@withLock etat() }
            }
        }
        // Le passage est fini : s'il reste des éléments refusés par l'intermédiaire, l'écran le dit.
        arret = if (bloques.isEmpty()) null else ArretMontre.Intermediaire
        etat()
    }

    /**
     * La file a-t-elle retrouvé de la place (moitié vide au plus) ? Alors Connect peut annoncer de nouveau ce qu'elle
     * avait refusé, pleine ([Recolte.placeRetrouvee]).
     */
    fun aDeLaPlace(): Boolean = synchronized(verrou) { attente.size <= maxElements / 2 && octets <= maxOctets / 2 }

    /**
     * « Tout renvoyer » : ce qui est mis de côté repart en attente, au bout de la file, du plus ancien au plus récent,
     * tant qu'il entre dans ses bornes ; le reste reste de côté. Rien n'est effacé : une donnée accusée à Connect
     * n'existe plus qu'ici. Rend le nombre d'éléments remis.
     */
    fun remetEnAttente(): Int = synchronized(verrou) {
        var n = 0
        for (p in cote.values.toList()) {
            if (p.element.id in attente) continue // une version plus récente attend déjà
            if (attente.size >= maxElements || octets + p.taille > maxOctets) break
            val corps = rangement.lire("${p.nom}.bin") ?: continue
            val nom = "e%010d".format(suivant++)
            rangement.ecrire("$nom.bin", corps)
            rangement.ecrire("$nom.json", entete(p.element, null).toByteArray())
            if (rangement.lire("$nom.json") == null) { rangement.effacer("$nom.bin"); break } // disque plein : il reste de côté
            attente[p.element.id] = Place(nom, p.element, p.taille)
            octets += p.taille
            cote.remove(p.element.id); efface(p)
            n++
        }
        n
    }

    private fun fait(p: Place) = synchronized(verrou) {
        if (attente[p.element.id] === p) { attente.remove(p.element.id); octets -= p.taille; efface(p) }
        // Mis de côté autrefois, renvoyé (nouvel import) et reçu cette fois : il n'est plus de côté.
        cote.remove(p.element.id)?.let(::efface)
        dernierEnvoi = horloge()
        rangement.ecrire(DERNIER, dernierEnvoi.toString().toByteArray())
    }

    private fun metDeCote(p: Place, statut: Int) = synchronized(verrou) {
        if (attente[p.element.id] !== p) return@synchronized
        attente.remove(p.element.id); octets -= p.taille
        val nom = "c" + p.nom.drop(1)
        rangement.lire("${p.nom}.bin")?.let { rangement.ecrire("$nom.bin", it) }
        val quand = horloge()
        rangement.ecrire("$nom.json", entete(p.element, statut, quand).toByteArray())
        efface(p)
        cote.remove(p.element.id)?.let(::efface)
        cote[p.element.id] = Place(nom, p.element, p.taille, quand)
        while (cote.size > COTE_MAX) { val vieux = cote.keys.first(); efface(cote.remove(vieux)!!) }
    }

    /** Oublie ce qui est de côté depuis plus de [COTE_JOURS] jours. */
    private fun purgeCote() = synchronized(verrou) {
        val limite = horloge() - COTE_JOURS * 24 * 3_600_000L
        cote.values.filter { it.quand < limite }.forEach { cote.remove(it.element.id); efface(it) }
    }

    private fun efface(p: Place) { rangement.effacer("${p.nom}.json"); rangement.effacer("${p.nom}.bin") }

    private fun entete(e: ElementMontre, statut: Int?, quand: Long? = null): String = buildJsonObject {
        put("id", e.id); put("sorte", e.sorte.name); put("methode", e.methode); put("chemin", e.chemin)
        statut?.let { put("statut", it) }
        quand?.let { put("quand", it) }
    }.toString()

    private fun nombre(s: String, cle: String): Long? = try {
        ((Json.parseToJsonElement(s) as JsonObject)[cle] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toLongOrNull()
    } catch (_: Exception) { null }
    private fun lisQuand(s: String): Long? = nombre(s, "quand")
    private fun lisStatut(s: String): Int? = nombre(s, "statut")?.toInt()

    private fun lisEntete(s: String): ElementMontre? = try {
        val o = Json.parseToJsonElement(s) as JsonObject
        fun t(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val sorte = Sorte.entries.firstOrNull { it.name == t("sorte") }
        val chemin = t("chemin")?.takeIf { it.startsWith(ClientMontre.BASE + "/") }
        val methode = t("methode")?.takeIf { it == "POST" || it == "PUT" }
        val id = t("id")
        if (sorte == null || chemin == null || methode == null || id == null) null else ElementMontre(id, sorte, methode, chemin)
    } catch (_: Exception) { null }

    private companion object {
        /** Les statuts d'un refus du site pour de bon (avec son corps JSON) : tout 4xx sauf 401, 403, 404 et 429. */
        val REFUS_POSSIBLES = (400..499).toSet() - setOf(401, 403, 404, 429)
        const val COTE_MAX = 20
        const val COTE_JOURS = 30
        const val DERNIER = "dernier"
        val META = Regex("^([ec])(\\d{10})\\.json$")
    }
}
