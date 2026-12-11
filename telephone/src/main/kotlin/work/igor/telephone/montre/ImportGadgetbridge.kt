package work.igor.telephone.montre

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.connect.contrat.Activites
import work.igor.connect.contrat.ImportEtat
import work.igor.connect.contrat.ImporterFit
import work.igor.connect.contrat.RaisonImport
import work.igor.connect.contrat.Seance
import java.io.File
import java.io.IOException
import java.io.InputStream

enum class PhaseImport { Repos, Lecture, Envoi, Fini, Arrete, Erreur }

/**
 * Ce que montre l'écran d'import : [envoyes] sur [total] (ceux déjà passés lors d'un import précédent sont dans
 * [dejaLa]), par sorte ([seances], [nuits], fichiers de [suivis]), les [jours] reçus en retour, les [erreurs] (refus de
 * Connect), les fichiers [tropGros] sautés. [attenteSite] : la file vers le site est pleine, l'import attend.
 * [apercus] : les séances reçues qui sont des aperçus santé (sport FIT 60) : rangées dans Santé, pas dans Sport.
 */
data class EtatImport(
    val phase: PhaseImport = PhaseImport.Repos,
    val total: Int = 0,
    val envoyes: Int = 0,
    val dejaLa: Int = 0,
    val seances: Int = 0,
    val nuits: Int = 0,
    val suivis: Int = 0,
    val jours: Int = 0,
    val erreurs: Int = 0,
    val tropGros: Int = 0,
    val attenteSite: Boolean = false,
    val message: String? = null,
    val apercus: Int = 0,
) {
    val faits: Int get() = envoyes + dejaLa + erreurs
    val enCours: Boolean get() = phase == PhaseImport.Lecture || phase == PhaseImport.Envoi
}

/** Les fichiers déjà passés (clé `<type>:<nom>`), pour reprendre un import et ne rien renvoyer. */
interface MemoireImport {
    fun contient(cle: String): Boolean
    fun ajoute(cle: String)
    /** « Tout renvoyer » : tout s'oublie, un prochain import renverra chaque fichier. */
    fun vide()
}

/**
 * La mémoire dans un fichier de l'application (une clé par ligne, ajoutée au bout), bornée à [max] clés : les plus
 * anciennes s'oublient (le fichier est récrit quand il dépasse [max] d'un dixième).
 */
class MemoireImportFichier(private val fichier: File, private val max: Int = MAX) : MemoireImport {
    private val cles = LinkedHashSet<String>()
    private var lignes = 0

    init {
        runCatching {
            if (fichier.isFile) {
                val l = fichier.readLines().filter { CLE.matches(it) }
                lignes = l.size
                l.forEach { cles.remove(it); cles += it }
                while (cles.size > max) cles.remove(cles.first())
            }
        }
    }

    @Synchronized override fun contient(cle: String) = cle in cles

    @Synchronized override fun ajoute(cle: String) {
        if (!CLE.matches(cle) || !cles.add(cle)) return
        while (cles.size > max) cles.remove(cles.first())
        runCatching {
            fichier.parentFile?.mkdirs()
            if (lignes + 1 > max + max / 10) {
                val tmp = File(fichier.path + ".tmp")
                tmp.writeText(cles.joinToString("") { "$it\n" })
                if (!tmp.renameTo(fichier)) { fichier.delete(); tmp.renameTo(fichier) }
                lignes = cles.size
            } else {
                fichier.appendText("$cle\n")
                lignes++
            }
        }
    }

    @Synchronized override fun vide() {
        cles.clear(); lignes = 0
        runCatching { fichier.delete() }
    }

    companion object {
        const val MAX = 50_000
        private val CLE = Regex("\\d{1,3}:gb-[a-z0-9-]{1,61}")
    }
}

/**
 * L'import de l'historique de Gadgetbridge, sans Android (essayé sur la JVM) : l'export est lu une fois pour compter,
 * puis une fois par dossier (activités, nuits, puis suivi). Chaque fichier part seul à Igor Connect ([envoyer]) ; le
 * suivant attend l'[ImportEtat] du précédent ([DELAI_ACCUSE_MS] au plus). Les fichiers rangés sont notés dans la
 * [memoire] : un import interrompu reprend, un second import du même zip n'envoie rien. Pendant que la file vers le
 * site est pleine ([place] faux), l'import attend. À la fin, [fin] relance l'envoi au site. Arrêter = annuler la
 * coroutine de [importe].
 */
class ImportGadgetbridge(
    private val envoyer: (ImporterFit, ByteArray) -> Boolean,
    private val memoire: MemoireImport,
    private val nouvelId: () -> String,
    private val place: () -> Boolean = { true },
    private val fin: () -> Unit = {},
    private val lecture: LectureGadgetbridge = LectureGadgetbridge(),
) {
    private val _etat = MutableStateFlow(EtatImport())
    val etat: StateFlow<EtatImport> = _etat.asStateFlow()

    @Volatile private var attendu: Pair<String, CompletableDeferred<ImportEtat>>? = null
    private val joursVus = HashSet<String>()
    private val apercusVus = HashSet<String>()

    /** La réponse de Connect : seule celle du fichier en cours compte. */
    fun recu(e: ImportEtat) {
        val (id, d) = attendu ?: return
        if (e.id == id) d.complete(e)
    }

    /** Un jour reçu de Connect (pendant ou après un import) : compté une fois. */
    @Synchronized fun jour(date: String) {
        if (_etat.value.phase == PhaseImport.Repos) return
        if (joursVus.add(date)) _etat.update { it.copy(jours = joursVus.size) }
    }

    /** Un aperçu santé reçu de Connect (pendant ou après un import) : compté une fois, à part des séances. */
    @Synchronized fun apercu(id: String) {
        if (_etat.value.phase == PhaseImport.Repos) return
        if (apercusVus.add(id)) _etat.update { it.copy(apercus = apercusVus.size) }
    }

    /** Après une annulation (effacement) : l'écran revient au départ. */
    fun remetAZero() {
        attendu = null
        synchronized(this) { joursVus.clear(); apercusVus.clear() }
        _etat.value = EtatImport()
    }

    /** Tout l'import ; [ouvrir] rouvre l'export à chaque lecture. */
    suspend fun importe(ouvrir: () -> InputStream) {
        synchronized(this) { joursVus.clear(); apercusVus.clear() }
        _etat.value = EtatImport(PhaseImport.Lecture)
        try {
            val inventaire = ouvrir().use { lecture.parcours(it, emptySet()) { true } }
            val total = inventaire.trouves.values.sum()
            if (total == 0) { _etat.value = EtatImport(PhaseImport.Erreur, tropGros = inventaire.tropGros, message = VIDE); return }
            _etat.value = EtatImport(PhaseImport.Envoi, total = total, tropGros = inventaire.tropGros)
            var arret: String? = null
            var borne = inventaire.borne
            for (d in DossierGb.entries) {
                if (d !in inventaire.trouves) continue
                val b = ouvrir().use { entree ->
                    lecture.parcours(entree, setOf(d)) { f ->
                        arret = passe(f)
                        arret == null
                    }
                }
                if (arret != null) break
                borne = borne || b.borne
            }
            val fini = arret == null
            _etat.update { it.copy(phase = if (fini) PhaseImport.Fini else PhaseImport.Erreur, message = arret ?: if (borne) BORNE else null, attenteSite = false) }
            if (fini) fin()
        } catch (e: CancellationException) {
            attendu = null
            _etat.update { it.copy(phase = PhaseImport.Arrete, attenteSite = false) }
            throw e
        } catch (_: IOException) {
            _etat.update { it.copy(phase = PhaseImport.Erreur, message = ILLISIBLE, attenteSite = false) }
        } catch (_: OutOfMemoryError) {
            _etat.update { it.copy(phase = PhaseImport.Erreur, message = ILLISIBLE, attenteSite = false) }
        }
    }

    /** Un fichier : null pour continuer, sinon le message qui arrête l'import. */
    private suspend fun passe(f: FitGb): String? {
        val cle = "${f.dossier.typeFit}:${f.nom}"
        if (memoire.contient(cle)) { _etat.update { it.copy(dejaLa = it.dejaLa + 1) }; return null }
        if (!place()) {
            // Des relances espacées (2 s, 4 s, 8 s… puis chaque minute) ; 30 min sans place : l'import s'arrête.
            _etat.update { it.copy(attenteSite = true) }
            var pause = ATTENTE_PLACE_MS
            var ecoule = 0L
            while (true) {
                if (ecoule >= ATTENTE_PLACE_MAX_MS) { _etat.update { it.copy(attenteSite = false) }; return SANS_PLACE }
                val p = minOf(pause, ATTENTE_PLACE_MAX_MS - ecoule)
                delay(p)
                ecoule += p
                pause = minOf(pause * 2, ATTENTE_PLACE_PLAFOND_MS)
                if (place()) break
            }
            _etat.update { it.copy(attenteSite = false) }
        }
        currentCoroutineContext().ensureActive() // arrêté (ou effacé) pendant la lecture : rien ne part
        val id = nouvelId()
        val d = CompletableDeferred<ImportEtat>()
        attendu = id to d
        if (!envoyer(ImporterFit(id, f.nom, f.dossier.typeFit, f.octets.size.toLong()), f.octets)) { attendu = null; return INJOIGNABLE }
        val r = withTimeoutOrNull(DELAI_ACCUSE_MS) { d.await() }
        attendu = null
        return when {
            r == null -> SILENCE
            r.ok -> {
                memoire.ajoute(cle)
                _etat.update {
                    it.copy(
                        envoyes = it.envoyes + 1,
                        seances = it.seances + if (f.dossier == DossierGb.ACTIVITY) 1 else 0,
                        nuits = it.nuits + if (f.dossier == DossierGb.SLEEP) 1 else 0,
                        suivis = it.suivis + if (f.dossier == DossierGb.MONITOR) 1 else 0,
                    )
                }
                null
            }
            r.raison == RaisonImport.STOCKAGE -> PLEIN
            r.raison == RaisonImport.NON_APPAIREE -> NON_APPAIREE
            else -> {
                // Refusé pour de bon (nom, type, taille) : il ne repartira pas ; un fichier abîmé, si (le tube a pu couper).
                if (r.raison in DEFINITIFS) memoire.ajoute(cle)
                _etat.update { it.copy(erreurs = it.erreurs + 1) }
                null
            }
        }
    }

    companion object {
        /** Une séance « aperçu santé » (sport FIT 60) : le site la range dans Santé, pas dans Sport. */
        fun estApercu(s: Seance): Boolean =
            Activites.type(s.activite?.takeIf(Activites::connu) ?: Activites.deFit(s.sportFit, s.sousSportFit, s.nomProfil)).groupe == "sante"

        const val DELAI_ACCUSE_MS = 60_000L
        const val ATTENTE_PLACE_MS = 2_000L
        const val ATTENTE_PLACE_PLAFOND_MS = 60_000L
        const val ATTENTE_PLACE_MAX_MS = 30 * 60_000L
        private val DEFINITIFS = setOf(RaisonImport.NOM, RaisonImport.TYPE, RaisonImport.TROP_GROS)
        const val SILENCE = "Igor Connect ne répond pas : mettez-le à jour, puis reprenez l'import."
        const val INJOIGNABLE = "Igor Connect n'est pas joignable : ouvrez-le une fois, puis reprenez l'import."
        const val PLEIN = "Igor Connect manque de place sur le téléphone : libérez-en, puis reprenez l'import."
        const val NON_APPAIREE = "Aucune montre n'est appairée à Igor Connect : appairez-la d'abord, puis reprenez l'import."
        const val SANS_PLACE = "Le site ne reçoit plus rien depuis 30 minutes : l'import s'est arrêté. Reprenez-le quand le site répond."
        const val BORNE = "Une partie de l'export a été sautée : il dépasse 30 000 fichiers ou 1 Go."
        const val VIDE = "Aucun fichier de la montre dans cet export. Choisissez le zip de « Exporter les données »."
        const val ILLISIBLE = "Ce fichier n'a pas pu être lu. Choisissez le zip de « Exporter les données »."
    }
}
