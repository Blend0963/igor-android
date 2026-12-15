package work.igor.telephone.musique

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.SiteException
import work.igor.commun.coeur.ClientNotes
import work.igor.commun.musique.AjoutNote
import work.igor.commun.musique.ClientReconnues
import work.igor.commun.musique.LecteurMontre
import work.igor.commun.musique.LectureReconnues
import work.igor.commun.musique.MusiquesAEcouter
import work.igor.commun.musique.Reconnue
import work.igor.telephone.coeur.appelCoeur
import work.igor.telephone.coeur.enMots
import work.igor.telephone.coeur.passagere
import java.io.File

/*
 * Les musiques reconnues sur le téléphone (conception du 11 décembre 2026, croquis 101, disposition A). Un seul état
 * pour le processus : la carte de l'onglet Musique, la page « Tout voir », la fiche et le volet de la voix le partagent.
 * La dernière liste lue est gardée dans `filesDir/musique/reconnues.json` (montrée hors ligne). Une suppression attend
 * 5 s (« Annuler ») avant de partir au site ; rien d'autre n'est gardé.
 */

/**
 * [liste] : la dernière liste lue (null tant que rien n'est connu) ; [horsLigne] : le site ne répond pas, la copie est
 * montrée ; [indisponible] : le site n'a pas la route, ou l'appareil n'y a pas droit : la carte ne s'affiche pas.
 * [masques] : les lignes balayées, en attente de l'« Annuler » ; [retirees] : celles que le site a supprimées.
 * [generation] : monte à chaque suppression ou effacement ; une lecture partie avant est ignorée (rien ne ressuscite).
 */
data class EtatReconnues(
    val liste: List<Reconnue>? = null,
    val horsLigne: Boolean = false,
    val indisponible: Boolean = false,
    val probleme: String? = null,
    val masques: Set<String> = emptySet(),
    val retirees: Set<String> = emptySet(),
    val generation: Int = 0,
) {
    /** Ce qui se montre : sans les lignes balayées ni supprimées. */
    fun visibles(l: List<Reconnue>? = liste): List<Reconnue> = l.orEmpty().filter { it.id !in masques && it.id !in retirees }
}

/**
 * Après « Jouer sur [nom] » : réussi, la liste ne bouge pas ; `musique inconnue` (effacée ailleurs), la ligne part
 * d'ici aussi ; tout autre refus (dont un site trop ancien) ne touche à rien et se dit.
 */
fun EtatReconnues.apresJouer(id: String, nom: String, x: Throwable?): Pair<EtatReconnues, String> = when {
    x == null -> this to "Lecture lancée sur $nom"
    ClientReconnues.musiqueInconnue(x) -> retire(id) to x.enMots()
    else -> this to x.enMots()
}

/** La ligne [id] supprimée au site : retirée, et une génération de plus. */
fun EtatReconnues.retire(id: String): EtatReconnues =
    copy(liste = liste?.filter { it.id != id }, masques = masques - id, retirees = retirees + id, generation = generation + 1)

/** Tout le carnet effacé : la liste vide, et une génération de plus. */
fun EtatReconnues.vide(): EtatReconnues =
    copy(liste = emptyList(), masques = emptySet(), retirees = retirees + liste.orEmpty().map { it.id }, generation = generation + 1)

/** Une première page lue, partie à la génération [gen] ; null : une suppression est passée entre-temps, à ignorer. */
fun EtatReconnues.apresLecture(gen: Int, l: List<Reconnue>): EtatReconnues? =
    if (gen != generation) null else copy(liste = l, horsLigne = false, indisponible = false, probleme = null, retirees = emptySet())

/** 403 : le rôle n'a pas (ou plus) droit aux reconnues ; rien n'en reste montré. */
fun EtatReconnues.refusee(): EtatReconnues =
    copy(liste = null, indisponible = true, horsLigne = false, masques = emptySet(), generation = generation + 1)

/**
 * La copie hors ligne (`<dossier>/musique/reconnues.json`, écrite par un fichier temporaire puis renommée). Un seul
 * verrou pour le processus : lectures, écritures et effacement ne se croisent pas.
 */
internal class CopieReconnues(dossier: File) {
    val fichier = File(dossier, "musique/reconnues.json")
    val tmp = File(fichier.parentFile, fichier.name + ".tmp")

    fun lis(): List<Reconnue>? = synchronized(VERROU) {
        runCatching { fichier.takeIf { it.exists() }?.readText()?.let(LectureReconnues::depuisCopie) }.getOrNull()
    }

    /** Écrit [l] si [encore] le permet toujours (vérifié sous le verrou) ; rend vrai si c'est écrit. */
    fun sauve(l: List<Reconnue>, encore: () -> Boolean = { true }): Boolean = synchronized(VERROU) {
        if (!encore()) return false
        runCatching {
            fichier.parentFile?.mkdirs()
            tmp.writeText(LectureReconnues.versCopie(l))
            if (!tmp.renameTo(fichier)) { fichier.delete(); tmp.renameTo(fichier) }
        }.isSuccess
    }

    fun efface() = synchronized(VERROU) { tmp.delete(); fichier.delete(); Unit }

    private companion object { val VERROU = Any() }
}

/** Le bandeau en bas : un mot (fait, refusé) ; [annuler] : la suppression peut encore être reprise. */
data class Bandeau(val texte: String, val annuler: Boolean = false, val n: Long = System.nanoTime())

object ReconnuesTel {
    const val ANNULER_MS = 5_000L
    /** La ligne d'une reconnaissance faite par ce téléphone reste mise en avant 10 min. */
    const val NOUVELLE_MS = 10 * 60_000L
    private const val N_CARTE = 50

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _etat = MutableStateFlow(EtatReconnues())
    val etat: StateFlow<EtatReconnues> = _etat

    /** Monte à chaque événement `reconnues` ou reconnaissance de ce téléphone : la carte visible se relit. */
    private val _tick = MutableStateFlow(0L)
    val tick: StateFlow<Long> = _tick

    /** La ligne à mettre en avant (id, heure du téléphone), juste après une reconnaissance faite ici. */
    private val _nouvelle = MutableStateFlow<Pair<String, Long>?>(null)
    val nouvelle: StateFlow<Pair<String, Long>?> = _nouvelle

    /** La fiche ouverte (la carte ou la page). */
    private val _fiche = MutableStateFlow<Reconnue?>(null)
    val fiche: StateFlow<Reconnue?> = _fiche

    private val _bandeau = MutableStateFlow<Bandeau?>(null)
    val bandeau: StateFlow<Bandeau?> = _bandeau

    /** Le lecteur de la carte musique (l'Enceinte du salon), proposé en premier pour « Jouer sur … » ; null : pas de carte musique. */
    @Volatile var lecteur: String? = null

    internal var copieLue = false
    internal var suppression: Pair<Reconnue, Job>? = null

    private fun dossier(ctx: Context) = ctx.applicationContext.filesDir

    /** Pour les essais : pose un état. */
    internal fun pose(e: EtatReconnues) { _etat.value = e }

    /** La copie, une fois par processus, avant le premier appel au site. */
    suspend fun charge(ctx: Context) {
        if (copieLue) return
        copieLue = true
        val gen = _etat.value.generation
        val l = withContext(Dispatchers.IO) { CopieReconnues(dossier(ctx)).lis() }
        if (l != null && _etat.value.liste == null && _etat.value.generation == gen) _etat.value = _etat.value.copy(liste = l)
    }

    /** Écrit la copie, seulement si aucune suppression ni aucun oubli n'est passé depuis la génération [gen]. */
    internal fun sauveSi(dossier: File, gen: Int, l: List<Reconnue>): Boolean =
        CopieReconnues(dossier).sauve(l) { _etat.value.generation == gen }

    private suspend fun sauve(ctx: Context, gen: Int, l: List<Reconnue>) {
        val d = dossier(ctx)
        withContext(Dispatchers.IO) { sauveSi(d, gen, l) }
    }

    /** Le désappairage : rien des reconnues ne reste, ni à l'écran, ni en mémoire, ni sur le disque. */
    fun oublie(ctx: Context) = oublie(dossier(ctx))

    internal fun oublie(dossier: File) {
        suppression?.second?.cancel(); suppression = null
        _etat.value = EtatReconnues(generation = _etat.value.generation + 1)
        copieLue = false
        _nouvelle.value = null; _fiche.value = null; _bandeau.value = null
        lecteur = null
        CopieReconnues(dossier).efface()
    }

    /** Relit la première page (la carte, la copie). */
    suspend fun rafraichis(ctx: Context) {
        charge(ctx)
        val gen = _etat.value.generation
        appelCoeur(ctx) { ClientReconnues(it.porte()).liste(n = N_CARTE) }.fold(
            { p ->
                // Une suppression (ou un oubli) est passée pendant la lecture : la réponse est périmée.
                val e = _etat.value.apresLecture(gen, p.reconnues) ?: return
                _etat.value = e
                sauve(ctx, gen, p.reconnues)
            },
            { x ->
                if (_etat.value.generation != gen) return
                val s = (x as? SiteException)?.status
                if (s == 403) {
                    // Le rôle n'a pas (ou plus) droit : la liste et la copie s'effacent.
                    _etat.value = _etat.value.refusee()
                    val d = dossier(ctx)
                    withContext(Dispatchers.IO) { CopieReconnues(d).efface() }
                    return
                }
                _etat.value = when {
                    s == 404 -> _etat.value.copy(indisponible = true)
                    x.passagere() -> _etat.value.copy(horsLigne = true)
                    else -> _etat.value.copy(probleme = x.enMots())
                }
            },
        )
    }

    /** L'événement `reconnues` : la carte visible se relit. */
    fun signal() { _tick.value++ }

    /** Une reconnaissance faite par ce téléphone, rangée par le site sous [id] : mise en avant, et relue. */
    fun reconnue(id: String) {
        _nouvelle.value = id to System.currentTimeMillis()
        signal()
    }

    fun ouvre(r: Reconnue) { _fiche.value = r }
    fun ferme() { _fiche.value = null }

    fun dit(texte: String) {
        val b = Bandeau(texte)
        _bandeau.value = b
        scope.launch { delay(3_500); if (_bandeau.value == b) _bandeau.value = null }
    }

    /** Balayée (ou « Supprimer » de la fiche) : cachée tout de suite, supprimée au site après 5 s sans « Annuler ». */
    fun supprime(ctx: Context, r: Reconnue) {
        // La suppression précédente part tout de suite (une autre ligne), ou est remplacée (la même) : son attente s'arrête.
        suppression?.let { (avant, job) -> job.cancel(); if (avant.id != r.id) envoieSuppression(ctx.applicationContext, avant) }
        _fiche.value = null
        _etat.value = _etat.value.copy(masques = _etat.value.masques + r.id)
        val b = Bandeau("Morceau supprimé", annuler = true)
        _bandeau.value = b
        val app = ctx.applicationContext
        val job = scope.launch {
            delay(ANNULER_MS)
            if (_bandeau.value == b) _bandeau.value = null
            suppression = null
            envoieSuppression(app, r)
        }
        suppression = r to job
    }

    fun annule() {
        val (r, job) = suppression ?: return
        job.cancel()
        suppression = null
        _etat.value = _etat.value.copy(masques = _etat.value.masques - r.id)
        _bandeau.value = null
    }

    private fun envoieSuppression(ctx: Context, r: Reconnue) {
        scope.launch {
            appelCoeur(ctx) { ClientReconnues(it.porte()).supprime(r.id) }.fold(
                { retiree(ctx, r.id) },
                { x ->
                    // Déjà partie (404) : c'est ce qu'on voulait. Sinon la ligne revient, et on le dit.
                    if ((x as? SiteException)?.status == 404) retiree(ctx, r.id)
                    else { _etat.value = _etat.value.copy(masques = _etat.value.masques - r.id); dit(x.enMots()) }
                },
            )
        }
    }

    private suspend fun retiree(ctx: Context, id: String) {
        val e = _etat.value.retire(id)
        _etat.value = e
        e.liste?.let { sauve(ctx, e.generation, it) }
    }

    /** « Tout effacer » confirmé : la liste du site entière ; rend vrai si c'est fait. */
    suspend fun effaceTout(ctx: Context): Boolean {
        suppression?.second?.cancel(); suppression = null
        return appelCoeur(ctx) { ClientReconnues(it.porte()).effaceTout() }.fold(
            { n ->
                val e = _etat.value.vide()
                _etat.value = e
                sauve(ctx, e.generation, emptyList())
                dit(if (n <= 1) "Liste effacée." else "$n morceaux effacés.")
                true
            },
            { x -> dit(x.enMots()); false },
        )
    }

    /** « Ajouter à « Musiques à écouter » » : la note créée la première fois, puis l'ajout. */
    fun ajouteALaNote(ctx: Context, r: Reconnue) {
        val app = ctx.applicationContext
        scope.launch {
            appelCoeur(app) { MusiquesAEcouter.ajoute(ClientNotes(it.porte()), r) }.fold(
                { a ->
                    dit(when (a) {
                        AjoutNote.Ajoutee -> "Ajoutée à « ${MusiquesAEcouter.TITRE} »."
                        AjoutNote.DejaLa -> "Déjà dans « ${MusiquesAEcouter.TITRE} »."
                        AjoutNote.Refusee -> "La note n'a pas pris le morceau."
                    })
                },
                { x -> dit(x.enMots()) },
            )
        }
    }

    /**
     * « Ajouter à mes favoris », « Mettre dans la file » : demandés à Igor par un message ordinaire de la conversation
     * (le cœur n'a pas encore les actions ⚡ de la pièce `morceau`) ; la réponse d'Igor est dite dans le bandeau et reste
     * dans la conversation.
     */
    fun demandeAIgor(r: Reconnue, d: work.igor.commun.musique.DemandeReconnue) {
        dit(work.igor.commun.musique.DemandesReconnue.enCours(d))
        scope.launch {
            val avant = work.igor.telephone.House.talk.lines.value.size
            work.igor.telephone.House.talk.say(work.igor.commun.musique.DemandesReconnue.phrase(r, d))
            val reponse = work.igor.telephone.House.talk.lines.value.drop(avant).lastOrNull { !it.fromMe }
            dit(reponse?.text?.lineSequence()?.firstOrNull()?.take(160)?.ifBlank { null } ?: "Igor n'a pas répondu.")
        }
    }

    /** « Jouer sur [l] » : par la route du site, qui retrouve lui-même le morceau rangé (rien d'autre que le lecteur ne part). */
    fun joue(ctx: Context, r: Reconnue, l: LecteurMontre) {
        val app = ctx.applicationContext
        scope.launch {
            val x = appelCoeur(app) { ClientReconnues(it.porte()).joue(r.id, l.id) }.exceptionOrNull()
            val (e, mot) = _etat.value.apresJouer(r.id, l.nom, x)
            if (e != _etat.value) { _etat.value = e; e.liste?.let { sauve(app, e.generation, it) } }
            dit(mot)
        }
    }
}
