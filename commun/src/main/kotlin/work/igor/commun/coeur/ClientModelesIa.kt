package work.igor.commun.coeur

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Porte
import work.igor.commun.SiteException

/*
 * La page « Modèles d'IA » (lot 2 : `/site/app/modeles-ia`, propriétaire seulement pour écrire). Le bouton général
 * (tout local, sur mesure, tout en ligne), un choix par rôle, et les briques de vm-ia que pilote igor-pilote.
 * La clé de vm-ia ne quitte jamais le cœur : l'application n'en voit rien.
 */

enum class ModeIa(val cle: String, val libelle: String) {
    LOCAL("local", "Tout local"), SUR_MESURE("sur_mesure", "Sur mesure"), EN_LIGNE("en_ligne", "Tout en ligne");
    companion object { fun de(c: String?) = entries.firstOrNull { it.cle == c } }
}

enum class OuIa(val cle: String, val libelle: String) {
    LOCAL("local", "Local"), EN_LIGNE("en_ligne", "En ligne");
    companion object { fun de(c: String?) = entries.firstOrNull { it.cle == c } }
}

/** Les rôles du contrat, avec leur défaut ; le code n'existe qu'en ligne pour l'instant. */
enum class RoleIa(val cle: String, val libelle: String, val aide: String, val defaut: OuIa, val localPermis: Boolean = true) {
    VOIX("voix", "Voix", "Tout ce qui est dit à voix haute : oreille, mur, téléphone, autoradio.", OuIa.LOCAL),
    FILS("fils", "Fils écrits", "Les conversations écrites.", OuIa.EN_LIGNE),
    CODE("code", "Code", "Igor Code : en ligne seulement pour l'instant.", OuIa.EN_LIGNE, localPermis = false),
    RECHERCHE("recherche", "Recherche", "Local : la recherche de la maison d'abord.", OuIa.LOCAL),
}

data class BriqueIa(val nom: String, val libelle: String, val installee: Boolean, val actif: Boolean, val repond: Boolean, val ms: Long?) {
    /** L'état en mots, pour le voyant. */
    val etat: String get() = when {
        !installee -> "Non installée"
        !actif -> "Arrêtée"
        !repond -> "Ne répond pas"
        ms != null -> "Prête · $ms ms"
        else -> "Prête"
    }
}

data class ModelesIa(val mode: ModeIa, val roles: Map<RoleIa, OuIa>, val briques: List<BriqueIa>, val pilote: Boolean) {
    /** Où va vraiment un rôle : le bouton général l'emporte, « sur mesure » lit le rôle. */
    fun effectif(r: RoleIa): OuIa = when (mode) {
        ModeIa.LOCAL -> if (r.localPermis) OuIa.LOCAL else OuIa.EN_LIGNE
        ModeIa.EN_LIGNE -> OuIa.EN_LIGNE
        ModeIa.SUR_MESURE -> roles[r] ?: r.defaut
    }

    val avisPilote: String? get() = if (pilote) null else "vm-ia ne répond pas"
}

object ModelesIaWire {
    /** Les briques connues (liste blanche du contrat) et leur nom en mots quand le site n'en donne pas. */
    val BRIQUES = mapOf(
        "oreille" to "Oreille", "mains" to "Mains (modèle d'Igor)", "parole" to "Parole locale", "recherche" to "Recherche",
        "aec" to "Annulation d'écho", "empreinte" to "Empreinte de voix", "detection" to "Détection",
    )

    fun lecture(body: String): ModelesIa {
        val o = CoeurWire.objet(body)
        val r = o["roles"] as? JsonObject
        val roles = RoleIa.entries.associateWith { role ->
            val v = OuIa.de(r?.texte(role.cle, 20)) ?: role.defaut
            if (v == OuIa.LOCAL && !role.localPermis) OuIa.EN_LIGNE else v
        }
        val briques = o.objets("briques").mapNotNull { b ->
            val nom = b.texte("nom", 40)?.takeIf { it in BRIQUES } ?: return@mapNotNull null
            BriqueIa(nom, b.texte("libelle", 60)?.trim()?.ifEmpty { null } ?: BRIQUES.getValue(nom),
                b.oui("installee"), b.oui("actif"), b.oui("repond"), b.long("ms")?.takeIf { it >= 0 })
        }.distinctBy { it.nom }
        return ModelesIa(ModeIa.de(o.texte("mode", 20)) ?: ModeIa.SUR_MESURE, roles, briques, o.oui("pilote"))
    }
}

class ClientModelesIa(private val porte: Porte) {
    suspend fun lit(): ModelesIa = ModelesIaWire.lecture(porte.demande("GET", BASE))

    /** `PUT` : le bouton général, ou un rôle ; seul ce qui est donné part. */
    suspend fun change(mode: ModeIa? = null, role: Pair<RoleIa, OuIa>? = null): ModelesIa {
        if (role != null && role.second == OuIa.LOCAL && !role.first.localPermis) throw SiteException(0, "Le code reste en ligne pour l'instant.")
        if (mode == null && role == null) throw SiteException(0, "Rien à enregistrer.")
        val corps = CoeurWire.corps(
            "mode" to mode?.cle?.let(::JsonPrimitive),
            "roles" to role?.let { JsonObject(mapOf(it.first.cle to JsonPrimitive(it.second.cle))) },
        )
        return ModelesIaWire.lecture(porte.demande("PUT", BASE, corps))
    }

    /** `POST /brique/<nom>` `{ actif }` : allumer ou arrêter une brique de vm-ia (nom de la liste blanche seulement). */
    suspend fun brique(nom: String, actif: Boolean): ModelesIa {
        if (nom !in ModelesIaWire.BRIQUES) throw SiteException(0, "Brique inconnue.")
        return ModelesIaWire.lecture(porte.demande("POST", "$BASE/brique/$nom", CoeurWire.corps("actif" to JsonPrimitive(actif))))
    }

    companion object { const val BASE = "/site/app/modeles-ia" }
}
