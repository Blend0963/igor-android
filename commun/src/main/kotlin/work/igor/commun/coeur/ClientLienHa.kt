package work.igor.commun.coeur

import work.igor.commun.Porte

/*
 * Le lien entre Home Assistant et le cœur d'Igor (contrat K1, `/site/app/reglages/ha`, appareil administrateur du
 * propriétaire). L'application ne voit jamais le jeton de Home Assistant : seulement l'état du lien et un code
 * d'appairage à usage unique (10 min), que le propriétaire tape dans Home Assistant.
 */

data class EtatLienHa(val lie: Boolean, val lieA: Long?, val vuA: Long?)

/** Un code d'appairage : `XXXX-XXXX`, valable jusqu'à [expire]. Jamais dans un toString (journaux). */
class CodeHa(val code: String, val expire: Long) {
    override fun toString() = "CodeHa(masqué, expire=$expire)"

    /** Le temps qui reste, en mots (« 9 min 05 s », « 42 s »), ou null s'il a expiré. */
    fun reste(maintenant: Long): String? {
        val s = (expire - maintenant) / 1000
        if (s <= 0) return null
        return if (s >= 60) "${s / 60} min ${(s % 60).toString().padStart(2, '0')} s" else "$s s"
    }
}

class ClientLienHa(private val porte: Porte) {
    /** `GET /reglages/ha` → `{ lie, lieA?, vuA? }`. */
    suspend fun etat(): EtatLienHa {
        val o = CoeurWire.objet(porte.demande("GET", BASE))
        if (o["lie"] == null) CoeurWire.illisible()
        return EtatLienHa(o.oui("lie"), o.long("lieA"), o.long("vuA"))
    }

    /** `POST /reglages/ha/code` → `{ code, expire }` (un seul code vivant : le précédent ne vaut plus). */
    suspend fun nouveauCode(): CodeHa {
        val o = CoeurWire.objet(porte.demande("POST", "$BASE/code", "{}".toByteArray()))
        val code = o.texte("code", 20)?.takeIf { CODE.matches(it) } ?: CoeurWire.illisible()
        return CodeHa(code, o.long("expire") ?: CoeurWire.illisible())
    }

    /** `DELETE /reglages/ha` : Home Assistant n'est plus reconnu (il faudra un nouvel appairage). */
    suspend fun delie() { porte.demande("DELETE", BASE) }

    companion object {
        const val BASE = "/site/app/reglages/ha"
        val CODE = Regex("^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{4}-[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{4}$")
    }
}
