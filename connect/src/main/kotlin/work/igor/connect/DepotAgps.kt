// Igor Connect (AGPL-3.0, voir LICENSE) : les données satellites (AGPS) que l'utilisateur a choisies dans Igor.
package work.igor.connect

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.agps.AgpsSource
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.agps.GarminAgpsFile
import work.igor.connect.contrat.AgpsEtat
import work.igor.connect.contrat.CheminAgps
import work.igor.connect.contrat.DeConnect
import work.igor.connect.contrat.DonneesAgps
import work.igor.connect.contrat.ResultatAgps
import work.igor.connect.contrat.Wire
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Le dépôt des données satellites, sous [racine] (`filesDir/depot/agps`, effacé avec le dépôt par « Oublier ») :
 * - `chemins.json` : les chemins que la montre a demandés (sans la requête), [AgpsEtat.MAX] au plus, et pour chacun
 *   le fichier en place ;
 * - `<empreinte du chemin>.bin` : le fichier choisi pour ce chemin. Le nom ne vient jamais du chemin lui-même.
 *
 * C'est la source de l'intercepteur AGPS (repris de Gadgetbridge) : la montre demande, le chemin est noté
 * ([onAgpsRequest]), Igor envoie le fichier que l'utilisateur a choisi ([garder]) et Connect le sert ([getAgpsFile]).
 * Connect ne télécharge jamais rien.
 *
 * [chemins] donne les chemins demandés pour `Diagnostic.agps` (sans la requête : rien de personnel).
 */
class DepotAgps(private val racine: File, private val horloge: () -> Long) : AgpsSource {
    /** Appelé après chaque demande de la montre, avec son résultat (le pilote prévient Igor). */
    @Volatile var quandDemande: ((String) -> Unit)? = null

    private val index = File(racine, "chemins.json")

    /** Ce que Connect sait des chemins demandés, pour Igor. */
    @Synchronized
    fun etat(): AgpsEtat = AgpsEtat(lire())

    /** Les chemins demandés par la montre (sans la requête), du plus récent au plus ancien. */
    @Synchronized
    fun chemins(): List<String> = lire().sortedByDescending { it.demande ?: 0L }.map { it.chemin }

    /**
     * Le fichier choisi par l'utilisateur pour [m].chemin : vérifié (chemin demandé par la montre, taille, format, âge
     * d'un RxNetworks), puis gardé à la place du précédent. Rend null s'il est pris, sinon la raison du refus
     * ([ResultatAgps]) ; un refus laisse le fichier précédent en place.
     */
    @Synchronized
    fun garder(m: DonneesAgps, octets: ByteArray?): String? {
        val liste = lire()
        val i = liste.indexOfFirst { it.chemin == m.chemin }
        if (!DonneesAgps.cheminValide(m.chemin) || i < 0) return ResultatAgps.INCONNU
        val refus = controle(m, octets)
        val maintenant = horloge()
        val avant = liste[i]
        liste[i] = if (refus != null) avant.copy(refus = refus) else {
            ecrireSur(fichier(m.chemin), octets!!)
            val dateRx = GarminAgpsFile(octets, maintenant).rxNetworksTimestamp
            avant.copy(taille = octets.size.toLong(), recu = maintenant, date = dateRx ?: m.modifie ?: maintenant, servi = null, refus = null)
        }
        ecrire(liste)
        return refus
    }

    private fun controle(m: DonneesAgps, octets: ByteArray?): String? {
        if (m.taille > DonneesAgps.TAILLE_MAX || (octets != null && octets.size > DonneesAgps.TAILLE_MAX)) return ResultatAgps.TROP_GROS
        if (octets == null || octets.isEmpty() || octets.size.toLong() != m.taille) return ResultatAgps.FORMAT
        val f = GarminAgpsFile(octets, horloge())
        if (!f.isKnownFormat) return ResultatAgps.FORMAT
        val dateRx = f.rxNetworksTimestamp ?: return null
        if (!f.isValidRxNetworks) return if (dateRx > horloge()) ResultatAgps.DATE_FUTURE else ResultatAgps.TROP_VIEUX
        return null
    }

    /** « Retirer » : le fichier s'en va ; le chemin reste (la montre le redemandera). */
    @Synchronized
    fun effacer(chemin: String) {
        val liste = lire()
        val i = liste.indexOfFirst { it.chemin == chemin }
        if (i < 0) return
        fichier(chemin).delete()
        liste[i] = CheminAgps(chemin, demande = liste[i].demande, resultat = liste[i].resultat)
        ecrire(liste)
    }

    // ---------- AgpsSource (appelé par l'intercepteur, pendant une session) ----------

    @Synchronized
    override fun getAgpsFile(path: String): ByteArray? {
        if (lire().none { it.chemin == path && it.taille != null }) return null
        return runCatching { fichier(path).takeIf { it.isFile && it.length() <= DonneesAgps.TAILLE_MAX }?.readBytes() }.getOrNull()
    }

    override fun onAgpsRequest(path: String, result: String) {
        synchronized(this) {
            if (!DonneesAgps.cheminValide(path)) return
            val maintenant = horloge()
            val liste = lire()
            val i = liste.indexOfFirst { it.chemin == path }
            val avant = if (i >= 0) liste.removeAt(i) else CheminAgps(path)
            liste.add(0, avant.copy(demande = maintenant, resultat = result, servi = if (result == ResultatAgps.SERVI) maintenant else avant.servi))
            // Les plus anciens partent, avec leur fichier.
            while (liste.size > AgpsEtat.MAX) fichier(liste.removeAt(liste.lastIndex).chemin).delete()
            ecrire(liste)
        }
        quandDemande?.invoke(result)
    }

    override fun nowMillis(): Long = horloge()

    // ---------- Fichiers ----------

    private fun lire(): MutableList<CheminAgps> = runCatching {
        if (!index.isFile) return@runCatching mutableListOf()
        val e = Wire.decodeDeConnect(index.readText()) as? AgpsEtat ?: return@runCatching mutableListOf()
        e.chemins.filter { DonneesAgps.cheminValide(it.chemin) }.distinctBy { it.chemin }.take(AgpsEtat.MAX).toMutableList()
    }.getOrDefault(mutableListOf())

    private fun ecrire(liste: List<CheminAgps>) {
        ecrireSur(index, Wire.encode(AgpsEtat(liste) as DeConnect).toByteArray())
    }

    /** Le fichier d'un chemin : nommé par l'empreinte du chemin, jamais par le chemin lui-même. */
    private fun fichier(chemin: String): File {
        val h = MessageDigest.getInstance("SHA-256").digest(chemin.toByteArray(Charsets.UTF_8))
        return File(racine, h.take(16).joinToString("") { "%02x".format(it) } + ".bin")
    }

    /** Écrit d'abord à côté, puis remplace : un arrêt au milieu ne laisse jamais un fichier à moitié écrit. */
    private fun ecrireSur(cible: File, octets: ByteArray) {
        racine.mkdirs()
        val tmp = File(racine, cible.name + ".tmp")
        tmp.writeBytes(octets)
        if (tmp.renameTo(cible)) return
        cible.delete()
        if (!tmp.renameTo(cible)) throw IOException("écriture impossible")
    }
}
