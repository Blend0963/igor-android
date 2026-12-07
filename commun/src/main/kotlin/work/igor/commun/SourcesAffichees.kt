package work.igor.commun

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Une source du lecteur sur la page « Sources affichées » : son vrai nom, le nom montré, son interrupteur. */
data class LigneSource(val source: String, val nom: String, val affichee: Boolean)

/**
 * « Sources affichées › » de la fiche d'un lecteur : toutes ses sources
 * (`source_list`), chacune avec un interrupteur. Le réglage est celui de la
 * tuile, sur le site (`POST /site/app/sources`) : les sources masquées
 * disparaissent des gros boutons sur tous les écrans. Une source au moins
 * reste affichée, vingt au plus (la borne du site).
 */
object SourcesAffichees {
    const val MAX_VISIBLES = 20
    private const val MAX_LIGNES = 40

    /** Les lignes, dans l'ordre du lecteur ; vide pour ce qui n'est pas un lecteur à sources. */
    fun lignes(state: EntityState, spec: TileSpec?): List<LigneSource> {
        if (state.domain != "media_player") return emptyList()
        val list = (state.attributes["source_list"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull?.takeIf(::acceptee) }
            ?.distinct()?.take(MAX_LIGNES) ?: return emptyList()
        val kept = spec?.sources.orEmpty()
        return list.mapIndexed { i, s ->
            LigneSource(s, kept[s] ?: s, if (kept.isEmpty()) i < MAX_VISIBLES else s in kept)
        }
    }

    /** [source] basculée ; null si elle n'existe pas, si c'était la dernière affichée, ou au-delà de vingt. */
    fun bascule(lignes: List<LigneSource>, source: String): List<LigneSource>? {
        val l = lignes.firstOrNull { it.source == source } ?: return null
        val n = lignes.count { it.affichee }
        if (l.affichee && n <= 1) return null
        if (!l.affichee && n >= MAX_VISIBLES) return null
        return lignes.map { if (it.source == source) it.copy(affichee = !it.affichee) else it }
    }

    private val INTERDITS = Regex("[<>\\u0000-\\u001f\\u007f-\\u009f\\u2028\\u2029]")

    /**
     * Un nom de source que le site accepte (`app-sources.ts`) : 1 à 60 caractères, sans espace au bord, sans `<`, `>`
     * ni caractère de contrôle. Les autres ne sont pas proposées : une seule ferait refuser tout le réglage.
     */
    fun acceptee(s: String): Boolean = s.length in 1..60 && s == s.trim() && !INTERDITS.containsMatchIn(s)

    fun visibles(lignes: List<LigneSource>): List<String> = lignes.filter { it.affichee }.map { it.source }

    /** Ce que la tuile devient (le site garde les noms déjà donnés) : à montrer tout de suite. */
    fun tuile(lignes: List<LigneSource>): Map<String, String> =
        LinkedHashMap<String, String>().apply { lignes.filter { it.affichee }.forEach { put(it.source, it.nom) } }

    /** Pourquoi un interrupteur ne bouge pas. */
    fun refus(lignes: List<LigneSource>, source: String): String =
        if (lignes.firstOrNull { it.source == source }?.affichee == true) "Gardez au moins une source affichée."
        else "Vingt sources affichées au plus."
}
