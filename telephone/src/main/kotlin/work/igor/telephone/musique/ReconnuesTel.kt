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
 */
data class EtatReconnues(
    val liste: List<Reconnue>? = null,
    val horsLigne: Boolean = false,
    val indisponible: Boolean = false,
    val probleme: String? = null,
    val masques: Set<String> = emptySet(),
    val retirees: Set<String> = emptySet(),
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
    ClientReconnues.musiqueInconnue(x) -> copy(liste = liste?.filter { it.id != id }, masques = masques - id, retirees = retirees + id) to x.enMots()
    else -> this to x.enMots()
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

    private var copieLue = false
    private var suppression: Pair<Reconnue, Job>? = null

    private fun fichier(ctx: Context) = File(ctx.applicationContext.filesDir, "musique/reconnues.json")

    /** La copie, une fois par processus, avant le premier appel au site. */
    suspend fun charge(ctx: Context) {
        if (copieLue) return
        copieLue = true
        val l = withContext(Dispatchers.IO) { runCatching { fichier(ctx).takeIf { it.exists() }?.readText()?.let(LectureReconnues::depuisCopie) }.getOrNull() }
        if (l != null && _etat.value.liste == null) _etat.value = _etat.value.copy(liste = l)
    }

    private suspend fun sauve(ctx: Context, l: List<Reconnue>) = withContext(Dispatchers.IO) {
        runCatching {
            val f = fichier(ctx).apply { parentFile?.mkdirs() }
            val t = File(f.parentFile, f.name + ".tmp")
            t.writeText(LectureReconnues.versCopie(l))
            if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }
        }
    }

    /** Relit la première page (la carte, la copie). */
    suspend fun rafraichis(ctx: Context) {
        charge(ctx)
        appelCoeur(ctx) { ClientReconnues(it.porte()).liste(n = N_CARTE) }.fold(
            { p ->
                _etat.value = _etat.value.copy(liste = p.reconnues, horsLigne = false, indisponible = false, probleme = null, retirees = emptySet())
                sauve(ctx, p.reconnues)
            },
            { x ->
                val s = (x as? SiteException)?.status
                _etat.value = when {
                    s == 404 || s == 403 -> _etat.value.copy(indisponible = true)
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
        suppression?.let { (avant, job) -> if (avant.id != r.id) { job.cancel(); envoieSuppression(ctx.applicationContext, avant) } }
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
        val e = _etat.value
        val l = e.liste?.filter { it.id != id }
        _etat.value = e.copy(liste = l, masques = e.masques - id, retirees = e.retirees + id)
        if (l != null) sauve(ctx, l)
    }

    /** « Tout effacer » confirmé : la liste du site entière ; rend vrai si c'est fait. */
    suspend fun effaceTout(ctx: Context): Boolean {
        suppression?.second?.cancel(); suppression = null
        return appelCoeur(ctx) { ClientReconnues(it.porte()).effaceTout() }.fold(
            { n ->
                val e = _etat.value
                _etat.value = e.copy(liste = emptyList(), masques = emptySet(), retirees = e.retirees + e.liste.orEmpty().map { it.id })
                sauve(ctx, emptyList())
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

    /** « Jouer sur [l] » : par la route du site, qui retrouve lui-même le morceau rangé (rien d'autre que le lecteur ne part). */
    fun joue(ctx: Context, r: Reconnue, l: LecteurMontre) {
        val app = ctx.applicationContext
        scope.launch {
            val x = appelCoeur(app) { ClientReconnues(it.porte()).joue(r.id, l.id) }.exceptionOrNull()
            val (e, mot) = _etat.value.apresJouer(r.id, l.nom, x)
            if (e != _etat.value) { _etat.value = e; e.liste?.let { sauve(app, it) } }
            dit(mot)
        }
    }
}
