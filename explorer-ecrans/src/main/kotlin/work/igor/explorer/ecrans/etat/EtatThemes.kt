package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.RetoucheThemePerso
import work.igor.commun.explorer.ThemeCartePerso
import work.igor.commun.explorer.ThemesSite

/** Un thème lu du site : l'un des miens (id d'igor-geo) ou un de départ (« depart:… »), avec sa ligne d'explication. */
data class ThemeLu(val id: String, val ligne: String, val theme: ThemeCartePerso.Theme)

/** « Mes thèmes » dans le panneau Calques : les miens, ceux de départ, et ce qui se passe. */
data class VueThemes(
    val chargement: Boolean = false,
    val miens: List<ThemeLu> = emptyList(),
    val defauts: List<ThemeLu> = emptyList(),
    val erreur: String? = null,
) {
    /** Un de mes thèmes, s'il est lu. */
    fun theme(id: String?): ThemeCartePerso.Theme? = miens.firstOrNull { it.id == id }?.theme
}

/**
 * Les retouches ouvertes (panneau « Retoucher le thème ») : [edition] (la logique pure de `commun`), [id] (null tant
 * qu'une copie d'un thème de départ n'est pas enregistrée), [rang] (change à chaque geste, pour redessiner),
 * [message] (« Version enregistrée. », ou le refus du site), [occupe] (un enregistrement part).
 */
data class VueRetouche(
    val id: String?,
    val edition: RetoucheThemePerso,
    val rang: Int = 0,
    val message: String? = null,
    val occupe: Boolean = false,
    /** Une retouche n'est pas encore enregistrée. */
    val modifie: Boolean = false,
)

/**
 * Les thèmes de carte de la personne (croquis 75) : lus par les routes /geo/themes du site, choisis (EtatCarte
 * garde le choix), retouchés sur le téléphone fermé, enregistrés comme une nouvelle version. Le contrôle de
 * lisibilité avertit seulement : il n'empêche jamais de choisir.
 */
class EtatThemes {
    private val _vue = MutableStateFlow(VueThemes())
    val vue: StateFlow<VueThemes> = _vue.asStateFlow()

    private val _retouche = MutableStateFlow<VueRetouche?>(null)
    val retouche: StateFlow<VueRetouche?> = _retouche.asStateFlow()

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

    /** Ouvre les retouches d'un de mes thèmes ou d'un thème de départ (qui deviendra une copie) ; false s'il n'est pas lu. */
    fun ouvre(id: String): Boolean {
        val v = _vue.value
        val mien = v.miens.firstOrNull { it.id == id }
        val depart = v.defauts.firstOrNull { it.id == id }
        val t = mien ?: depart ?: return false
        _retouche.value = VueRetouche(id = mien?.id, edition = RetoucheThemePerso(t.theme, estDepart = mien == null))
        return true
    }

    /** Un geste de retouche (couche, couleur, taille, variante, annuler) : appliqué, puis redessiné. */
    fun retouche(geste: RetoucheThemePerso.() -> Unit) {
        val r = _retouche.value ?: return
        val avant = r.edition.theme
        r.edition.geste()
        _retouche.value = r.copy(rang = r.rang + 1, message = null, modifie = r.modifie || r.edition.theme != avant)
    }

    fun ferme() { _retouche.value = null }

    /** Enregistre une version (une copie neuve pour un thème de départ) ; l'identifiant gardé, ou null (le refus est dit). */
    suspend fun enregistre(geo: Geo): String? {
        val r = _retouche.value ?: return null
        _retouche.value = r.copy(occupe = true, message = null)
        return try {
            val theme = r.edition.theme
            val id = ThemesSite.enregistre(geo, r.id, theme)
            val v = _vue.value
            val lu = ThemeLu(id, v.miens.firstOrNull { it.id == id }?.ligne.orEmpty(), theme)
            _vue.value = v.copy(miens = listOf(lu) + v.miens.filter { it.id != id })
            _retouche.value = _retouche.value?.copy(id = id, occupe = false, modifie = false, message = "Version enregistrée.", rang = r.rang + 1)
            id
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _retouche.value = _retouche.value?.copy(occupe = false, message = e.message ?: "Le thème n'a pas été enregistré.")
            null
        }
    }

    /**
     * « Utiliser partout » : enregistre d'abord ce qui doit l'être (une copie d'un thème de départ, une retouche), puis
     * le choisit sur [carte] ; l'identifiant choisi, ou null (le refus est dit dans les retouches).
     */
    suspend fun utilise(geo: Geo, carte: EtatCarte): String? {
        val r = _retouche.value ?: return null
        val id = if (r.id == null || r.modifie) enregistre(geo) ?: return null else r.id
        carte.choisisThemePerso(id)
        return id
    }

    private fun ligneDe(r: ThemesSite.Resume): String =
        (if (r.base == "standard") "Mapbox Standard" else "Style d'Igor") + if (r.versions > 1) " · ${r.versions} versions" else ""
}
