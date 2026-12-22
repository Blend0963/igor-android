package work.igor.commun

/**
 * Les tuiles d'une carte rangées par famille, comme sur le mur (croquis 172, planche A) : Lumières, Scènes, Appareils.
 * L'ordre du tableau est gardé dans chaque famille ; une tuile sans entité (« Tout éteindre ») reste avec celle qui la précède.
 */
enum class Famille(val titre: String, val icone: String) {
    Lumieres("Lumières", "lightbulb"), Scenes("Scènes", "television-play"), Appareils("Appareils", "apps"),
}

data class Rangee(val famille: Famille, val tuiles: List<TileSpec>)

private val DOMAINES_SCENE = setOf("scene", "script", "automation", "input_boolean", "input_button", "button")

fun familleDe(entity: String?): Famille? = when (entity?.substringBefore('.', "")) {
    null, "" -> null
    "light" -> Famille.Lumieres
    in DOMAINES_SCENE -> Famille.Scenes
    else -> Famille.Appareils
}

/** Les familles d'une carte, dans l'ordre Lumières, Scènes, Appareils ; une seule famille : pas de rangement (liste vide). */
fun rangeParFamille(tuiles: List<TileSpec>): List<Rangee> {
    val par = linkedMapOf<Famille, MutableList<TileSpec>>()
    var derniere: Famille? = null
    for (t in tuiles) {
        val f = (if (t.alarm) Famille.Appareils else familleDe(t.entity)) ?: derniere ?: Famille.Appareils
        par.getOrPut(f) { mutableListOf() } += t
        derniere = f
    }
    if (par.size < 2) return emptyList()
    return Famille.entries.mapNotNull { f -> par[f]?.let { Rangee(f, it) } }
}
