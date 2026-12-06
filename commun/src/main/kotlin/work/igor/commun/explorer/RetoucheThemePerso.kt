package work.igor.commun.explorer

/**
 * Les RETOUCHES d'un thème sur le téléphone fermé (croquis 75), en logique PURE.
 * L'éditeur complet est sur le site et le Pixel Fold ouvert ; ici, on retouche
 * un sous-ensemble de couches ([SelecteurThemePerso.RETOUCHES]) : la couleur et,
 * pour quelques-unes, la taille. Tout s'annule pendant la séance. Le contrôle de
 * lisibilité AVERTIT, il ne décide pas. Un thème de départ ne se modifie pas :
 * la première retouche en fait une copie ([copieCreee]).
 *
 * Les transformations ([avecCouleur], [avecTaille]) sont pures : elles rendent un
 * nouveau [ThemeCartePerso.Theme] (modèle immuable), jamais de mutation en place.
 */
class RetoucheThemePerso(depart: ThemeCartePerso.Theme, val estDepart: Boolean = false) {
    var theme: ThemeCartePerso.Theme = depart; private set
    var variante: String = "nuit"; private set
    var choisie: String? = null; private set
    var copieCreee: Boolean = false; private set
    private val annuler = ArrayDeque<ThemeCartePerso.Theme>()
    private val retablir = ArrayDeque<ThemeCartePerso.Theme>()

    val peutAnnuler: Boolean get() = annuler.isNotEmpty()
    val peutRetablir: Boolean get() = retablir.isNotEmpty()

    /** La taille réglable d'une couche retouchée (null : pas de taille ici). */
    fun cleTaille(key: String): String? = when (key) {
        "trace" -> "trace_px"; "position" -> "position_px"; "radar" -> "radar_px"; "city" -> "nom_ville"; else -> null
    }

    fun choisir(key: String) { choisie = key }
    fun variante(v: String) { if (v == "nuit" || v == "jour") variante = v }

    /** La couleur actuelle d'une couche pour la variante retouchée. */
    fun couleur(key: String): String? = SelecteurThemePerso.couleur(theme, variante, key)

    /** La taille actuelle d'une couche (null si elle n'en a pas, ou base verrouillée). */
    fun taille(key: String): Double? {
        val sk = cleTaille(key) ?: return null
        val v = theme.variantes[variante]
        val m = when (v) {
            is ThemeCartePerso.VarianteIgor -> v.tailles
            is ThemeCartePerso.VarianteStandard -> v.overlayTailles
            null -> emptyMap()
        }
        return m[sk]
    }

    /** Vrai si la couche est dessinée par Standard (on ne la retouche pas). */
    fun verrou(key: String): Boolean = theme.base == "standard" && key !in ThemeCartePerso.OVERLAY_COULEURS

    private fun avant() {
        if (estDepart && !copieCreee) {
            theme = theme.copy(nom = (theme.nom + " (copie)").take(ThemeCartePerso.NOM_MAX))
            copieCreee = true
        }
        annuler.addLast(theme); retablir.clear()
    }

    fun poseCouleur(key: String, hex: String) {
        if (verrou(key) || avecCouleur(theme, variante, key, hex) == null) return
        avant() // peut renommer le thème en copie : on transforme APRÈS, pour garder le nouveau nom
        theme = avecCouleur(theme, variante, key, hex)!!
    }
    fun poseTaille(key: String, valeur: Double) {
        val sk = cleTaille(key) ?: return
        if (verrou(key) && key !in ThemeCartePerso.OVERLAY_COULEURS) return
        if (avecTaille(theme, variante, sk, valeur) == null) return
        avant()
        theme = avecTaille(theme, variante, sk, valeur)!!
    }

    fun annule() { val h = annuler.removeLastOrNull() ?: return; retablir.addLast(theme); theme = h }
    fun retablis() { val h = retablir.removeLastOrNull() ?: return; annuler.addLast(theme); theme = h }

    fun controle(): ThemeCartePerso.ControleVariante = ThemeCartePerso.controleLisibilite(theme, variante)
}

/** Un thème avec une couleur changée sur une couche (pur). null si la couche est verrouillée. */
fun avecCouleur(theme: ThemeCartePerso.Theme, variante: String, key: String, hex: String): ThemeCartePerso.Theme? {
    val v = theme.variantes[variante] ?: return null
    val neuf: ThemeCartePerso.Variante = when (v) {
        is ThemeCartePerso.VarianteIgor -> v.copy(couleurs = v.couleurs + (key to hex))
        is ThemeCartePerso.VarianteStandard -> {
            if (key !in ThemeCartePerso.OVERLAY_COULEURS) return null
            v.copy(overlayCouleurs = v.overlayCouleurs + (key to hex))
        }
    }
    return theme.copy(variantes = theme.variantes + (variante to neuf))
}

/** Un thème avec une taille changée (pur). null si la base ne la règle pas ici. */
fun avecTaille(theme: ThemeCartePerso.Theme, variante: String, sizeKey: String, valeur: Double): ThemeCartePerso.Theme? {
    val v = theme.variantes[variante] ?: return null
    val neuf: ThemeCartePerso.Variante = when (v) {
        is ThemeCartePerso.VarianteIgor -> v.copy(tailles = v.tailles + (sizeKey to valeur))
        is ThemeCartePerso.VarianteStandard -> {
            if (sizeKey !in ThemeCartePerso.TAILLES_OVERLAY) return null
            v.copy(overlayTailles = v.overlayTailles + (sizeKey to valeur))
        }
    }
    return theme.copy(variantes = theme.variantes + (variante to neuf))
}
