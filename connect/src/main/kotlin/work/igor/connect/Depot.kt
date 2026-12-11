// Igor Connect (AGPL-3.0, voir LICENSE) : ce que Connect garde, dans son stockage privé, jusqu'à l'accusé d'Igor.
package work.igor.connect

import work.igor.connect.contrat.Disponible
import work.igor.connect.contrat.Meteo
import work.igor.connect.contrat.Sorte
import work.igor.connect.contrat.VersConnect
import work.igor.connect.contrat.Wire
import work.igor.connect.montre.Rangement
import java.io.File
import java.io.IOException
import java.util.Properties

/**
 * Le dépôt de Connect, sous [racine] (filesDir/depot) :
 * - `entrants/<clé>.<type>.fit` : les fichiers FIT tels que la montre les a remis, pas encore lus (ils survivent à un
 *   arrêt de l'application : rien n'est perdu entre la remise et la lecture) ;
 * - `donnees/<id>.<sorte>` : les données du contrat (JSON) et le FIT brut des séances, annoncés à Igor, effacés à
 *   l'accusé ; un fichier gardé tel quel (Sorte.Brut) porte aussi son type FIT : `donnees/<id>.<type>.brut` ;
 * - `misdecote/<heure>-<clé>.fit` : les fichiers illisibles, gardés 7 jours pour comprendre, jamais envoyés ;
 * - `cles.txt` : les clés des fichiers reçus (90 jours), pour ne pas redemander un fichier à la montre ;
 * - `reglages.properties` : la fréquence de synchronisation, le numéro de série, la dernière synchronisation ;
 * - `meteo.json` : la dernière météo donnée par Igor (M2), servie à la montre ; son heure de réception est dans les
 *   réglages. Elle est remplacée par la suivante et effacée par « Oublier ».
 * - `agps/` : les données satellites choisies dans Igor ([DepotAgps]), effacées aussi par « Oublier ».
 *
 * Les noms viennent de la montre (clés) ou du Lecteur (identifiants) : ils sont vérifiés avant de toucher un fichier
 * (lettres minuscules, chiffres et tirets seulement), pour ne jamais sortir du dossier.
 */
class Depot(private val racine: File, private val horloge: () -> Long) : Rangement {
    /** Un fichier reçu, pas encore lu : sa clé, son type FIT (celui du répertoire de la montre : 4, 32, 44…). */
    data class Entrant(val cle: String, val type: Int, val fichier: File)

    /** Une donnée annoncée : sa sorte, son fichier, et le type FIT d'un fichier gardé tel quel (Sorte.Brut). */
    data class Stockee(val sorte: Sorte, val fichier: File, val typeFit: Int? = null)

    private val entrants = File(racine, "entrants")
    private val donnees = File(racine, "donnees")
    private val deCote = File(racine, "misdecote")
    private val fichierCles = File(racine, "cles.txt")
    private val fichierReglages = File(racine, "reglages.properties")
    private val fichierMeteo = File(racine, "meteo.json")
    private val cles = LinkedHashMap<String, Long>()
    private val reglages = Properties()

    /** Les données satellites (AGPS) : relues sur le disque à chaque fois, donc effacées avec [toutEffacer]. */
    val agps = DepotAgps(File(racine, "agps"), horloge)

    init {
        runCatching {
            if (fichierCles.exists()) fichierCles.readLines().forEach { l ->
                val (cle, t) = l.split(' ').takeIf { it.size == 2 } ?: return@forEach
                val quand = t.toLongOrNull() ?: return@forEach
                if (valide(cle)) cles[cle] = quand
            }
        }
        runCatching { if (fichierReglages.exists()) fichierReglages.inputStream().use { reglages.load(it) } }
    }

    // ---------- Rangement (appelé par la Session, sous son verrou) ----------

    @Synchronized
    override fun garder(nom: String, type: Int, octets: ByteArray): String {
        require(valide(nom)) { "nom de fichier refusé" }
        ecrireSur(File(entrants, "$nom.$type.fit"), octets)
        cles[nom] = horloge()
        ecrireCles()
        return nom
    }

    @Synchronized
    override fun dejaRecu(cle: String): Boolean = cle in cles

    /**
     * Un fichier de l'historique de Gadgetbridge, rangé avec ceux de la montre (même lecture ensuite). Son nom n'entre
     * pas dans les clés de la montre : il n'en est pas une, et des milliers de fichiers récriraient `cles.txt` à chaque
     * fois.
     */
    @Synchronized
    fun garderImporte(nom: String, type: Int, octets: ByteArray) {
        require(valide(nom)) { "nom de fichier refusé" }
        ecrireSur(File(entrants, "$nom.$type.fit"), octets)
    }

    // ---------- Les fichiers reçus, pas encore lus ----------

    @Synchronized
    fun entrants(): List<Entrant> = (entrants.listFiles() ?: emptyArray())
        .mapNotNull { f ->
            val m = ENTRANT.matchEntire(f.name) ?: return@mapNotNull null
            Entrant(m.groupValues[1], m.groupValues[2].toInt(), f)
        }
        .sortedBy { it.fichier.name }

    fun lireEntrant(e: Entrant): ByteArray = e.fichier.readBytes()

    @Synchronized
    fun oublierEntrant(e: Entrant) {
        e.fichier.delete()
    }

    /** Un fichier illisible : gardé 7 jours dans misdecote/, jamais annoncé. */
    @Synchronized
    fun mettreDeCote(e: Entrant) {
        deCote.mkdirs()
        val cible = File(deCote, "${horloge()}-${e.cle}.fit")
        if (!e.fichier.renameTo(cible)) {
            ecrireSur(cible, e.fichier.readBytes())
            e.fichier.delete()
        }
    }

    @Synchronized
    fun misDeCote(): List<String> = (deCote.listFiles() ?: emptyArray())
        .mapNotNull { DE_COTE.matchEntire(it.name)?.groupValues?.get(2) }
        .sorted()

    // ---------- Les données annoncées à Igor ----------

    /** Écrit une donnée et rend son annonce ; [typeFit] est exigé pour Sorte.Brut (et seulement pour elle). */
    @Synchronized
    fun ecrire(id: String, sorte: Sorte, octets: ByteArray, typeFit: Int? = null): Disponible {
        require(valide(id)) { "identifiant refusé" }
        require((sorte == Sorte.Brut) == (typeFit != null) && (typeFit == null || typeFit in TYPES_FIT)) { "type FIT refusé" }
        // Une même donnée n'a qu'un fichier : un brut réécrit avec un autre type remplace l'ancien.
        if (sorte == Sorte.Brut) bruts(id).forEach { it.delete() }
        ecrireSur(File(donnees, nomDonnee(id, sorte, typeFit)), octets)
        return Disponible(id, sorte, octets.size.toLong(), typeFit)
    }

    @Synchronized
    fun disponibles(): List<Disponible> = (donnees.listFiles() ?: emptyArray())
        .mapNotNull { f -> donnee(f)?.let { (id, s) -> Disponible(id, s.sorte, f.length(), s.typeFit) } }
        .sortedBy { it.id }

    /** Le fichier d'une donnée annoncée, ou null (inconnue, déjà accusée, identifiant douteux). */
    @Synchronized
    fun fichier(id: String): Pair<Sorte, File>? = stockee(id)?.let { it.sorte to it.fichier }

    /** Une donnée annoncée (avec le type FIT d'un brut), ou null (inconnue, déjà accusée, identifiant douteux). */
    @Synchronized
    fun stockee(id: String): Stockee? {
        if (!valide(id)) return null
        Sorte.entries.filter { it != Sorte.Brut }.forEach { s ->
            File(donnees, "$id.${s.name.lowercase()}").takeIf { it.isFile }?.let { return Stockee(s, it) }
        }
        return bruts(id).firstNotNullOfOrNull { f -> donnee(f)?.second }
    }

    /** Igor a bien reçu la donnée : elle est effacée. */
    @Synchronized
    fun accuser(id: String): Boolean = stockee(id)?.fichier?.delete() ?: false

    private fun bruts(id: String): List<File> = (donnees.listFiles() ?: emptyArray())
        .filter { f -> BRUT.matchEntire(f.name)?.groupValues?.get(1) == id }

    private fun nomDonnee(id: String, sorte: Sorte, typeFit: Int?): String =
        if (sorte == Sorte.Brut) "$id.$typeFit.brut" else "$id.${sorte.name.lowercase()}"

    // ---------- Réglages ----------

    var synchroMin: Int
        @Synchronized get() = reglages.getProperty("synchroMin")?.toIntOrNull() ?: SYNCHRO_PAR_DEFAUT
        @Synchronized set(v) = regler("synchroMin", v.toString())

    var numeroSerie: Long?
        @Synchronized get() = reglages.getProperty("numeroSerie")?.toLongOrNull()
        @Synchronized set(v) = regler("numeroSerie", v?.toString())

    var derniereSynchro: Long?
        @Synchronized get() = reglages.getProperty("derniereSynchro")?.toLongOrNull()
        @Synchronized set(v) = regler("derniereSynchro", v?.toString())

    // ---------- La météo (M2) ----------

    /** Garde [m], la dernière météo d'Igor, et l'heure de sa réception. */
    @Synchronized
    fun garderMeteo(m: Meteo) {
        ecrireSur(fichierMeteo, Wire.encode(m as VersConnect).toByteArray())
        regler("meteoRecue", horloge().toString())
    }

    /** La météo gardée, ou null (aucune, ou fichier illisible). */
    @Synchronized
    fun meteo(): Meteo? = runCatching {
        if (fichierMeteo.isFile) Wire.decodeVersConnect(fichierMeteo.readText()) as? Meteo else null
    }.getOrNull()

    /** L'heure (ms) où la météo gardée a été reçue d'Igor. */
    val meteoRecue: Long?
        @Synchronized get() = reglages.getProperty("meteoRecue")?.toLongOrNull()

    // ---------- Entretien ----------

    /** Les fichiers mis de côté depuis plus de 7 jours et les clés de plus de 90 jours s'en vont. */
    @Synchronized
    fun purger() {
        val maintenant = horloge()
        (deCote.listFiles() ?: emptyArray()).forEach { f ->
            val t = DE_COTE.matchEntire(f.name)?.groupValues?.get(1)?.toLongOrNull()
            if (t == null || maintenant - t > DE_COTE_MS) f.delete()
        }
        val avant = cles.size
        cles.entries.removeAll { maintenant - it.value > CLES_MS }
        if (cles.size != avant) ecrireCles()
    }

    /**
     * Oublier la montre : plus rien ne reste. Sous le verrou de [agps] aussi (ordre : Dépôt puis AGPS ; DepotAgps ne
     * prend jamais celui du Dépôt) : une écriture AGPS en cours se termine avant l'effacement, et une écriture suivante
     * ne trouve plus de chemin demandé, donc ne recrée pas `agps/`.
     */
    @Synchronized
    fun toutEffacer() = synchronized(agps) {
        racine.deleteRecursively()
        cles.clear()
        reglages.clear()
    }

    // ---------- Fichiers ----------

    private fun regler(nom: String, valeur: String?) {
        if (valeur == null) reglages.remove(nom) else reglages.setProperty(nom, valeur)
        racine.mkdirs()
        val tmp = File(racine, "reglages.properties.tmp")
        tmp.outputStream().use { reglages.store(it, null) }
        remplacer(tmp, fichierReglages)
    }

    private fun ecrireCles() {
        ecrireSur(fichierCles, cles.entries.joinToString("") { "${it.key} ${it.value}\n" }.toByteArray())
    }

    /** Écrit d'abord à côté, puis remplace : un arrêt au milieu ne laisse jamais un fichier à moitié écrit. */
    private fun ecrireSur(cible: File, octets: ByteArray) {
        cible.parentFile?.mkdirs()
        val tmp = File(cible.parentFile, cible.name + ".tmp")
        tmp.writeBytes(octets)
        remplacer(tmp, cible)
    }

    private fun remplacer(tmp: File, cible: File) {
        if (tmp.renameTo(cible)) return
        cible.delete()
        if (!tmp.renameTo(cible)) throw IOException("écriture impossible")
    }

    private fun donnee(f: File): Pair<String, Stockee>? {
        BRUT.matchEntire(f.name)?.let { m ->
            val type = m.groupValues[2].toIntOrNull()?.takeIf { it in TYPES_FIT } ?: return null
            return m.groupValues[1] to Stockee(Sorte.Brut, f, type)
        }
        val point = f.name.lastIndexOf('.')
        if (point <= 0) return null
        val id = f.name.substring(0, point)
        val sorte = Sorte.entries.firstOrNull { it != Sorte.Brut && it.name.lowercase() == f.name.substring(point + 1) } ?: return null
        return if (valide(id)) id to Stockee(sorte, f) else null
    }

    companion object {
        const val SYNCHRO_PAR_DEFAUT = 15
        private val NOM = Regex("[a-z0-9][a-z0-9-]{0,127}")
        private val ENTRANT = Regex("([a-z0-9][a-z0-9-]{0,127})\\.(\\d{1,5})\\.fit")
        private val DE_COTE = Regex("(\\d+)-([a-z0-9][a-z0-9-]{0,127})\\.fit")
        private val BRUT = Regex("([a-z0-9][a-z0-9-]{0,127})\\.(\\d{1,3})\\.brut")
        /** Un type de fichier FIT tient dans un octet (sous-type du répertoire de la montre). */
        val TYPES_FIT = 0..255
        private const val DE_COTE_MS = 7 * 24 * 3600 * 1000L
        private const val CLES_MS = 90 * 24 * 3600 * 1000L

        fun valide(nom: String): Boolean = NOM.matches(nom)
    }
}
