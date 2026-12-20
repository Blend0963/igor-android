package work.igor.voiture.envoi

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.igor.commun.Answer
import work.igor.commun.SiteException
import work.igor.voiture.EtatFile
import work.igor.voiture.Horloge
import work.igor.voiture.Memoire
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Pourquoi le dernier envoi de la file (ou la dernière lecture du carnet) s'est arrêté avant la fin. [phrase] : en clair, sans adresse ni jeton. */
enum class ArretFile(val phrase: String) {
    /** Le site ne répond pas (pas de réseau). */
    HorsLigne("hors ligne"),
    /** L'appareil n'est plus reconnu, ou son rôle n'a pas la voiture (401, 403). */
    NonAutorise("pas autorisé (403)"),
    /** Le quota du site (429) : on reprendra plus tard. */
    TropTot("trop de demandes, nouvel essai plus tard (429)"),
    /** La maison ne répond pas au site (502). */
    MaisonInjoignable("maison injoignable (502)"),
    /** Le site n'est pas réglé pour la voiture (503). */
    NonRegle("non réglé sur la VM d'Igor (503)"),
    /** Le site ne connaît pas la route (404) : il est trop ancien. */
    SiteTropAncien("site d'Igor trop ancien (404)"),
    /** Une réponse inattendue : on garde et on réessaiera. */
    Autre("réponse inattendue du site"),
    ;

    companion object {
        /** Le statut d'un refus du site (hors 200). */
        fun deStatut(status: Int): ArretFile = when (status) {
            401, 403 -> NonAutorise
            404 -> SiteTropAncien
            429 -> TropTot
            502 -> MaisonInjoignable
            503 -> NonRegle
            else -> Autre
        }

        /** L'erreur d'une lecture (le carnet) : un refus du site garde son statut ; toute autre erreur est « hors ligne ». */
        fun de(e: Exception): ArretFile = if (e is SiteException) deStatut(e.status) else HorsLigne
    }
}

/** Où en est un élément : il attend, il est mis de côté, ou il est parti (fait, ou sorti de la file pleine). */
enum class EtatElement { EnAttente, MisDeCote, Parti }

/** Un élément mis de côté : le site l'a refusé pour de bon, le renvoyer ne servirait à rien. */
data class MisDeCote(val element: Element, val raison: String)

/**
 * La file de ce qui ne doit pas se perdre (trajets finis, défauts, effacements, gestes du carnet), gardée sur
 * l'appareil et rejouée quand le réseau revient (plan 7, § 1.2 et § 3.1).
 *
 * - Un élément à la fois, dans l'ordre (le site refuse deux envois simultanés du même identifiant).
 * - 200 : fait (ou déjà fait, `deja:true`) : l'élément est effacé.
 * - 400 (dont « hors bornes » et « non réglé » : un kilométrage que la maison ne peut pas prendre), 409 « trop tard »,
 *   404 « geste inconnu », 413 : mis de côté et compté ; la file continue.
 * - 401, 403, 429, 502, 503, tout autre statut, pas de réseau : on s'arrête et on garde tout. Sauf un recalage du
 *   kilométrage refusé en 503 ou 429 plus de [ESSAIS_RECALAGE] fois (comptés en mémoire vive, depuis le démarrage) :
 *   il est mis de côté, pour ne jamais retenir les trajets derrière lui (le remettre en fin de file fausserait
 *   l'ordre qui le place parmi les trajets).
 * - Bornes : 500 éléments et 5 Mo. Quand c'est plein, le plus vieux qui n'est ni un trajet ni un recalage sort ; un
 *   trajet ou un recalage n'est jamais sorti (l'écran dirait « fait » un recalage perdu), et entre même si la file
 *   n'est faite que d'eux.
 * - Un seul relevé de défauts en attente : le plus récent remplace l'ancien. De même pour le recalage du kilométrage.
 *
 * La mémoire : une clé par élément (`file.e.<id>`) et une clé pour l'ordre (`file.index`), pour ne jamais réécrire
 * toute la file.
 */
class FileEnvoi(
    private val memoire: Memoire,
    private val horloge: Horloge,
    private val maxElements: Int = 500,
    private val maxOctets: Long = 5L * 1024 * 1024,
) {
    /** La file dans un dossier de l'application (un fichier par clé). */
    constructor(dossier: File, horloge: Horloge) : this(MemoireDossier(dossier), horloge)

    private class Attente(val element: Element, val corps: ByteArray)

    private val verrou = Any()
    private val unSeulEnvoi = Mutex()
    private val attente = LinkedHashMap<String, Attente>()
    private val cote = LinkedHashMap<String, MisDeCote>()
    private var octets = 0L
    /** Combien de fois chaque recalage a été refusé en 503 ou 429 (en mémoire vive). */
    private val refusRecalage = HashMap<String, Int>()
    private var refusesTotal = 0
    private var perdusTotal = 0
    private var dernierEnvoi: Long? = null
    private var horsLigne = false
    /** Change à chaque [vide] : la réponse d'un envoi parti avant ne compte plus. */
    private var generation = 0

    /** Pourquoi le dernier envoi s'est arrêté ; null s'il est allé au bout. */
    @Volatile var arret: ArretFile? = null
        private set

    /** Ce qui est sorti de la file parce qu'elle était pleine (jamais un trajet). */
    val perdus: Int get() = synchronized(verrou) { perdusTotal }

    init {
        ids(INDEX).forEach { id ->
            val e = memoire.lit(CLE_E + id)?.let(Charges::lisElement)
            if (e != null && e.id == id) { val c = Charges.element(e); attente[id] = Attente(e, c); octets += c.size }
            else memoire.ecrit(CLE_E + id, null)
        }
        ids(INDEX_COTE).forEach { id ->
            val texte = memoire.lit(CLE_R + id)
            val e = texte?.substringAfter('\n', "")?.let(Charges::lisElement)
            if (e != null) cote[id] = MisDeCote(e, texte.substringBefore('\n').take(80)) else memoire.ecrit(CLE_R + id, null)
        }
        refusesTotal = maxOf(memoire.lit(REFUSES)?.toIntOrNull() ?: 0, cote.size)
        perdusTotal = memoire.lit(PERDUS)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        dernierEnvoi = memoire.lit(DERNIER)?.toLongOrNull()
    }

    /**
     * Met un élément dans la file. Rend false s'il n'y entre pas : trop gros pour le site (plus de 12 Ko), ou file
     * pleine de trajets. Le même identifiant remis remplace l'ancien, à sa place.
     */
    fun ajoute(e: Element): Boolean = synchronized(verrou) {
        val corps = Charges.element(e)
        if (corps.size > Charges.CORPS_MAX || Charges.lisElement(String(corps)) == null) return false
        attente[e.id]?.let { ancien ->
            octets += corps.size - ancien.corps.size
            attente[e.id] = Attente(e, corps)
            memoire.ecrit(CLE_E + e.id, String(corps))
            return true
        }
        if (e.sorte == Sorte.Defauts || e.sorte == Sorte.Kilometrage) attente.values.filter { it.element.sorte == e.sorte }.forEach { retire(it.element.id) }
        while (attente.size >= maxElements || octets + corps.size > maxOctets) {
            val victime = attente.values.firstOrNull { it.element.sorte !in PROTEGES }
            if (victime == null) {
                if (e.sorte in PROTEGES) break
                perdu(); ecritIndex()
                return false
            }
            retire(victime.element.id); perdu()
        }
        attente[e.id] = Attente(e, corps)
        octets += corps.size
        memoire.ecrit(CLE_E + e.id, String(corps))
        ecritIndex()
        true
    }

    fun etat(): EtatFile = synchronized(verrou) { EtatFile(enAttente = attente.size, refuses = refusesTotal, dernierEnvoi = dernierEnvoi, horsLigne = horsLigne, arret = arret) }

    fun etatDe(id: String): EtatElement = synchronized(verrou) {
        when (id) {
            in attente -> EtatElement.EnAttente
            in cote -> EtatElement.MisDeCote
            else -> EtatElement.Parti
        }
    }

    /** Les éléments mis de côté (les 50 derniers). */
    fun refuses(): List<Element> = synchronized(verrou) { cote.values.map { it.element } }
    fun misDeCote(): List<MisDeCote> = synchronized(verrou) { cote.values.toList() }

    /** L'utilisateur a vu les refus : on les oublie et le compte repart de zéro. */
    fun oublieRefuses() = synchronized(verrou) {
        cote.keys.forEach { memoire.ecrit(CLE_R + it, null) }
        cote.clear(); refusesTotal = 0
        memoire.ecrit(INDEX_COTE, null); memoire.ecrit(REFUSES, null)
    }

    /**
     * « Oublier cet appareil » : tout ce que la file garde s'en va (en attente, mis de côté, compteurs, fichiers), pour
     * que rien de cette voiture ne parte vers le site auquel l'appareil sera appairé ensuite. Un envoi déjà parti ne se
     * rattrape pas ; sa réponse ne remet rien dans la file.
     */
    fun vide() = synchronized(verrou) {
        attente.keys.forEach { memoire.ecrit(CLE_E + it, null) }
        cote.keys.forEach { memoire.ecrit(CLE_R + it, null) }
        listOf(INDEX, INDEX_COTE, REFUSES, PERDUS, DERNIER).forEach { memoire.ecrit(it, null) }
        attente.clear(); cote.clear()
        octets = 0; refusesTotal = 0; refusRecalage.clear(); perdusTotal = 0; dernierEnvoi = null; horsLigne = false
        generation++
        arret = null
        // Dans un dossier : aussi ce que l'index ne connaît pas (un élément écrit juste avant un arrêt brutal).
        (memoire as? MemoireDossier)?.vide()
    }

    /**
     * Rejoue la file : [poste] envoie un corps au site (`ClientVoiture::element`) et lève s'il n'y a pas de réseau.
     * À appeler quand le lien revient « en direct », puis de temps en temps tant qu'il reste des éléments.
     */
    suspend fun envoie(poste: suspend (ByteArray) -> Answer): EtatFile = unSeulEnvoi.withLock {
        while (true) {
            val (tete, depart) = synchronized(verrou) { attente.values.firstOrNull()?.let { it to generation } } ?: break
            val reponse = try {
                poste(tete.corps)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                synchronized(verrou) { if (depart == generation) { horsLigne = true; arret = ArretFile.HorsLigne } }
                return@withLock etat()
            }
            // La file a été vidée pendant l'envoi : cette réponse n'est plus la sienne.
            if (synchronized(verrou) { depart != generation }) return@withLock etat()
            synchronized(verrou) { horsLigne = false }
            val mot = ClientVoiture.mot(reponse.body)
            val recalage = tete.element.sorte == Sorte.Kilometrage
            val plein = tete.element.sorte == Sorte.Plein
            // Un recalage ne retient jamais la file longtemps : au-delà de quelques 503 ou 429, il est mis de côté.
            val passager = recalage && (reponse.status == 503 || reponse.status == 429)
            val stop: ArretFile? = when {
                passager && trop(tete) -> { refuse(tete, if (reponse.status == 503) NON_REGLE else "recalage refusé trop souvent par le site (429)"); null }
                else -> when (reponse.status) {
                    200 -> { fait(tete); null }
                    400 -> {
                        refuse(tete, when {
                            mot == "hors bornes" -> if (plein) "plein hors des bornes" else "kilométrage hors des bornes de Home Assistant"
                            recalage && mot == "non réglé" -> NON_REGLE
                            plein && mot == "non réglé" -> PLEIN_NON_REGLE
                            else -> "forme refusée par le site"
                        })
                        null
                    }
                    409 -> { refuse(tete, "trop tard"); null }
                    413 -> { refuse(tete, "trop gros"); null }
                    404 -> if (mot == "geste inconnu") { refuse(tete, "geste inconnu du site"); null } else ArretFile.SiteTropAncien
                    else -> ArretFile.deStatut(reponse.status)
                }
            }
            if (stop != null) { arret = stop; return@withLock etat() }
        }
        arret = null
        etat()
    }

    private fun fait(a: Attente) = synchronized(verrou) {
        // Remplacé pendant l'envoi : la nouvelle version reste à envoyer.
        if (attente[a.element.id]?.corps?.contentEquals(a.corps) == true) { retire(a.element.id); ecritIndex() }
        dernierEnvoi = horloge.maintenant()
        memoire.ecrit(DERNIER, dernierEnvoi.toString())
    }

    /** Un refus passager de plus pour ce recalage : vrai au-delà de [ESSAIS_RECALAGE]. */
    private fun trop(a: Attente): Boolean = synchronized(verrou) {
        val n = (refusRecalage[a.element.id] ?: 0) + 1
        refusRecalage[a.element.id] = n
        n > ESSAIS_RECALAGE
    }

    private fun refuse(a: Attente, raison: String) = synchronized(verrou) {
        if (attente[a.element.id]?.corps?.contentEquals(a.corps) != true) return@synchronized
        retire(a.element.id); ecritIndex()
        cote[a.element.id] = MisDeCote(a.element, raison)
        memoire.ecrit(CLE_R + a.element.id, raison + "\n" + String(a.corps))
        while (cote.size > COTE_MAX) { val vieux = cote.keys.first(); cote.remove(vieux); memoire.ecrit(CLE_R + vieux, null) }
        memoire.ecrit(INDEX_COTE, cote.keys.joinToString("\n"))
        refusesTotal++
        memoire.ecrit(REFUSES, refusesTotal.toString())
    }

    private fun retire(id: String) {
        attente.remove(id)?.let { octets -= it.corps.size }
        refusRecalage.remove(id)
        memoire.ecrit(CLE_E + id, null)
    }

    private fun perdu() { perdusTotal++; memoire.ecrit(PERDUS, perdusTotal.toString()) }
    private fun ecritIndex() = memoire.ecrit(INDEX, attente.keys.joinToString("\n").ifEmpty { null })
    private fun ids(cle: String): List<String> = memoire.lit(cle)?.lineSequence()?.filter { ID.matches(it) }?.distinct()?.toList() ?: emptyList()

    private companion object {
        const val INDEX = "file.index"
        const val INDEX_COTE = "file.refuses.index"
        const val CLE_E = "file.e."
        const val CLE_R = "file.r."
        const val REFUSES = "file.refuses.total"
        const val PERDUS = "file.perdus.total"
        const val DERNIER = "file.dernier"
        const val COTE_MAX = 50
        const val ESSAIS_RECALAGE = 3
        const val NON_REGLE = "recalage non réglé chez la maison"
        const val PLEIN_NON_REGLE = "plein non réglé chez la maison"
        /** Jamais sortis de la file pleine. */
        val PROTEGES = setOf(Sorte.Trajet, Sorte.Kilometrage, Sorte.Plein)
        val ID = Regex("^[0-9a-f]{32}$")
    }
}

/** Une [Memoire] dans un dossier : un fichier par clé, écrit à côté puis renommé (jamais un fichier à moitié écrit). */
class MemoireDossier(private val dossier: File) : Memoire {
    private fun fichier(cle: String): File {
        val nom = if (NOM.matches(cle)) cle else "x" + cle.toByteArray().joinToString("") { "%02x".format(it) }
        return File(dossier, nom)
    }

    @Synchronized override fun lit(cle: String): String? = try {
        fichier(cle).takeIf { it.isFile && it.length() <= 1024 * 1024 }?.readText()
    } catch (_: Exception) { null }

    @Synchronized override fun ecrit(cle: String, valeur: String?) {
        try {
            val f = fichier(cle)
            if (valeur == null) { f.delete(); return }
            dossier.mkdirs()
            val voisin = File(dossier, f.name + ".tmp")
            voisin.writeText(valeur)
            try {
                Files.move(voisin.toPath(), f.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(voisin.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (_: Exception) {
            // Disque plein ou dossier retiré : la file reste en mémoire vive, l'envoi continue.
        }
    }

    /** Efface tous les fichiers du dossier (il n'a pas de sous-dossier). */
    @Synchronized fun vide() {
        try { dossier.listFiles()?.forEach { if (it.isFile) it.delete() } } catch (_: Exception) { }
    }

    private companion object { val NOM = Regex("^[a-z0-9][a-z0-9._-]{0,80}$") }
}
