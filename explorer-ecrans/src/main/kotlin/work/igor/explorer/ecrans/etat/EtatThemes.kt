package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.ThemeCartePerso
import work.igor.commun.explorer.ThemesSite
import work.igor.commun.explorer.ThemesUsage

/** Un thème lu du site : l'un des miens (id d'igor-geo) ou un de départ (« depart:… »), avec sa ligne d'explication. */
data class ThemeLu(val id: String, val ligne: String, val theme: ThemeCartePerso.Theme)

/**
 * « Mes thèmes » dans le panneau Calques : les miens, ceux d'Igor (par usage), et ce qui se passe. [message] : ce
 * qu'une suppression a donné (« « X » est supprimé. ») ; [occupe] : une copie ou une suppression part.
 */
data class VueThemes(
    val chargement: Boolean = false,
    val miens: List<ThemeLu> = emptyList(),
    val defauts: List<ThemeLu> = emptyList(),
    val erreur: String? = null,
    val message: String? = null,
    val occupe: Boolean = false,
) {
    /** Un de mes thèmes, s'il est lu. */
    fun theme(id: String?): ThemeCartePerso.Theme? = miens.firstOrNull { it.id == id }?.theme
}

/**
 * Les thèmes de carte de la personne (croquis 75) : lus par les routes /geo/themes du site, choisis (EtatCarte
 * garde le choix), supprimés. L'éditeur (les retouches) est retiré le 10 décembre 2026. Le contrôle de lisibilité
 * avertit seulement : il n'empêche jamais de choisir.
 */
class EtatThemes {
    private val _vue = MutableStateFlow(VueThemes())
    val vue: StateFlow<VueThemes> = _vue.asStateFlow()

    /** Tout lire : ceux de départ, la liste des miens et chacun d'eux (40 au plus, côté igor-geo). */
    suspend fun charge(geo: Geo) {
        _vue.value = _vue.value.copy(chargement = true, erreur = null)
        try {
            val defauts = ThemesSite.defauts(geo).map { ThemeLu(it.first, it.second, it.third) }
            val miens = ThemesSite.liste(geo).mapNotNull { r ->
                runCatching { ThemeLu(r.id, ligneDe(r), ThemesSite.charge(geo, r.id)) }
                    .onFailure { if (it is CancellationException) throw it }.getOrNull()
            }
            _vue.value = VueThemes(chargement = false, miens = miens, defauts = defauts)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _vue.value = _vue.value.copy(chargement = false, erreur = e.message ?: "Les thèmes ne se lisent pas.")
        }
    }

    /** À l'ouverture d'Explorer : seulement le thème déjà choisi (gardé dans les réglages), pour que la carte le montre. */
    suspend fun chargeLeChoisi(geo: Geo, id: String?) {
        if (!ThemesSite.idValide(id) || _vue.value.theme(id) != null) return
        val t = try { ThemesSite.charge(geo, id!!) } catch (e: CancellationException) { throw e } catch (_: Exception) { return }
        val v = _vue.value
        if (v.theme(id) == null) _vue.value = v.copy(miens = v.miens + ThemeLu(id!!, "", t))
    }

    /**
     * Choisir un thème : un des miens est choisi tel quel ; un thème d'Igor (« depart:… ») est d'abord gardé comme une
     * copie à soi (la carte n'applique qu'un thème gardé par igor-geo), ou sa copie déjà gardée est reprise. L'identifiant
     * choisi, ou null (le refus est dit dans [vue]).
     */
    suspend fun choisis(geo: Geo, carte: EtatCarte, id: String): String? {
        val v = _vue.value
        if (ThemesSite.idValide(id)) { carte.choisisThemePerso(id); return id }
        val depart = v.defauts.firstOrNull { it.id == id } ?: return null
        ThemesUsage.copieDe(depart.theme, v.miens.map { it.id to it.theme })?.let { carte.choisisThemePerso(it); return it }
        _vue.value = v.copy(occupe = true, message = null, erreur = null)
        return try {
            val nouveau = ThemesSite.enregistre(geo, null, depart.theme)
            val w = _vue.value
            _vue.value = w.copy(occupe = false, miens = listOf(ThemeLu(nouveau, depart.ligne, depart.theme)) + w.miens.filter { it.id != nouveau })
            carte.choisisThemePerso(nouveau)
            nouveau
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _vue.value = _vue.value.copy(occupe = false, erreur = e.message ?: "Le thème n'a pas pu être choisi.")
            null
        }
    }

    /**
     * Supprime un de mes thèmes (jamais un thème d'Igor) ; s'il était choisi, la carte revient au thème Igor ou Mapbox.
     * Vrai s'il a été effacé ; le refus est dit dans [vue].
     */
    suspend fun supprime(geo: Geo, carte: EtatCarte, id: String): Boolean {
        if (!ThemesSite.supprimable(id)) return false
        val nom = _vue.value.theme(id)?.nom ?: "Thème"
        _vue.value = _vue.value.copy(occupe = true, message = null, erreur = null)
        return try {
            val efface = ThemesSite.supprime(geo, id)
            val w = _vue.value
            _vue.value = w.copy(occupe = false, miens = w.miens.filter { it.id != id },
                message = if (efface) "« $nom » est supprimé." else "« $nom » n'était plus sur le site.")
            if (carte.reglages.value.perso == id) carte.choisisThemePerso(null)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _vue.value = _vue.value.copy(occupe = false, erreur = e.message ?: "Le thème n'a pas été supprimé.")
            false
        }
    }

    /** Le thème Randonnée est-il actif ? (le thème choisi, [perso], porte l'usage « randonnee ») */
    fun randonnee(perso: Flow<String?>): Flow<Boolean> =
        combine(perso, vue) { id, v -> ThemesUsage.randonnee(v.theme(id)) }.distinctUntilChanged()

    private fun ligneDe(r: ThemesSite.Resume): String =
        (if (r.base == "standard") "Mapbox Standard" else "Style d'Igor") + if (r.versions > 1) " · ${r.versions} versions" else ""
}
