package work.igor.voiture.ecrans.musique

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.voiture.musique.ArtisteVue
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.ResultatsMusique
import work.igor.voiture.musique.TypeMusique

/* La recherche groupée et la page d'artiste (croquis 240) : ce que l'autoradio et le téléphone partagent, sans rien dessiner. */

/** Les groupes d'une recherche, dans l'ordre de l'écran. */
enum class GroupeMusique(val nom: String, val types: List<TypeMusique>) {
    Titres("Titres", listOf(TypeMusique.Titre)), Artistes("Artistes", listOf(TypeMusique.Artiste)), Albums("Albums", listOf(TypeMusique.Album)),
    Playlists("Playlists", listOf(TypeMusique.Playlist)), Antennes("Radios et podcasts", listOf(TypeMusique.Radio, TypeMusique.Podcast)),
}

/** Sous un artiste trouvé en premier, ce sont ses titres à lui. */
fun ResultatsMusique.nom(g: GroupeMusique): String = if (g == GroupeMusique.Titres && chezLui) "Meilleurs titres" else g.nom
val ResultatsMusique.chezLui: Boolean get() = premier?.type == TypeMusique.Artiste && meilleurs.isNotEmpty()

object ReglesRecherche {
    /** Ce qu'un groupe de titres montre avant « Tout afficher ». */
    const val TITRES = 5

    /** Les groupes à montrer ; un groupe vide n'y est pas. */
    fun groupes(r: ResultatsMusique): List<Pair<GroupeMusique, List<ElementMusique>>> =
        GroupeMusique.entries.map { g -> g to if (g == GroupeMusique.Titres && r.chezLui) r.meilleurs else g.types.flatMap(r::de) }.filter { it.second.isNotEmpty() }

    /** Pendant qu'on écrit à l'autoradio, une seule rangée au-dessus du clavier : le meilleur d'abord. */
    fun apercu(r: ResultatsMusique): List<ElementMusique> = (listOfNotNull(r.premier) + ReglesMusique.melange(r)).distinctBy { it.uri }

    /** La deuxième ligne : l'album d'un titre chez son artiste ([chezLui]), l'année d'un album, sinon l'artiste, sinon son genre. */
    fun sous(x: ElementMusique, chezLui: Boolean = false): String = when {
        x.type == TypeMusique.Titre && chezLui -> x.album ?: x.artiste.orEmpty()
        x.type == TypeMusique.Radio -> ReglesMusique.source(x)?.nom ?: "Radio"
        else -> x.annee ?: x.artiste ?: if (x.type == TypeMusique.Titre || x.type == TypeMusique.Album) "" else ReglesMusique.genre(x.type)
    }
}

/** La page d'un artiste ouvert ; elle garde sa place pendant qu'une autre page est devant elle. */
class EtatArtiste(val element: ElementMusique) {
    /** Null : pas encore là. */
    var vue by mutableStateOf<ArtisteVue?>(null)
    var refus by mutableStateOf<String?>(null)
    /** Sa présentation ; null : pas encore là, ou aucune. */
    var apropos by mutableStateOf<String?>(null)
    private var aproposLu = false
    private var complet = false
    /** Igor cherche encore : ce qui est là se montre, le reste suit. */
    var prepare by mutableStateOf(false); private set
    /** « Lire la suite » a été touché. */
    var deplie by mutableStateOf(false)
    /** Les parties montrées tout entières. */
    var entieres by mutableStateOf(emptySet<String>())
    val defile = LazyListState()

    /** Le nom et l'image déjà connus se montrent tout de suite. */
    val image: String? get() = vue?.image ?: element.image
    val sous: String get() = vue?.albums?.size?.takeIf { it > 0 }?.let { "$it album" + if (it > 1) "s" else "" } ?: "Artiste"

    fun bascule(partie: String) { entieres = if (partie in entieres) entieres - partie else entieres + partie }

    /** La page, puis sa présentation, qui ne la retarde pas ; un échec de celle-ci ne se voit pas. */
    suspend fun lit(c: ClientMusique, redemande: Long = REDEMANDE_MS, auPlus: Long = PREPARATION_MS) = coroutineScope {
        var demandee = aproposLu
        fun presente() { if (!demandee) { demandee = true; launch { (c.apropos(element) as? ReponseMusique.Ok)?.let { apropos = it.valeur.texte; aproposLu = true } } } }
        if (vue != null) presente()
        if (complet) return@coroutineScope
        refus = null; prepare = true
        try {
            withTimeoutOrNull(auPlus) {
                while (true) {
                    when (val r = c.artiste(element)) {
                        is ReponseMusique.Ok -> { vue = r.valeur; complet = !r.valeur.encours; presente(); if (complet) break }
                        // Un échec de passage n'efface pas ce qui est déjà là.
                        is ReponseMusique.Refus -> if (vue == null || r.code in DEFINITIFS) { if (sansMusique) refus = r.phrase; break }
                    }
                    delay(redemande)
                }
            }
        } finally { prepare = false }
        if (!complet && sansMusique && refus == null) refus = EtatMusique.EN_PREPARATION
    }

    private val sansMusique: Boolean get() = vue?.vide != false

    private companion object {
        /** Mal demandé, non autorisé, introuvable : redemander n'y change rien. */
        val DEFINITIFS = setOf(400, 403, 404)
        const val REDEMANDE_MS = 2_000L; const val PREPARATION_MS = 90_000L
    }
}
