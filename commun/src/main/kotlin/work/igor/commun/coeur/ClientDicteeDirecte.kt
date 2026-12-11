package work.igor.commun.coeur

import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.TexteDirect
import work.igor.commun.VoieDirecte

/**
 * Le micro en direct par la porte signée (demande 13), mêmes droits que `/igor/stt` :
 * - `POST /site/app/igor/stt/direct` `{"v":1,"format":"pcm_s16le","hz":16000}` → `{"id"}` ; tout refus (503
 *   `non_reglee`, 429, 502, 403…) rend null : l'appareil passe au secours sans rien dire ;
 * - `POST …/direct/<id>/<n>`, corps brut `application/octet-stream` (PCM, longueur paire, 1 à 65 536 octets) →
 *   `{"texte","sur"}` ; un refus lève une [SiteException] qui garde le statut et le mot (413 `trop` : plus rien ne part,
 *   la fin rend le texte entendu ; 502 `indisponible` : la session est fermée, le secours suit) ; un morceau rejoué
 *   (même numéro, même taille) est accepté sans être transcrit deux fois ;
 * - `POST …/direct/<id>/fin` `{}` → `{"texte"}` (deux appels rendent la même réponse : relance sûre) ;
 * - `DELETE …/direct/<id>` pour annuler.
 * Un identifiant n'entre dans une adresse que s'il a la forme permise ([CoeurWire.ID]).
 */
class ClientDicteeDirecte(private val porte: Porte) : VoieDirecte {
    override suspend fun ouvre(): String? {
        if (porte !is PorteStt) return null
        val corps = CoeurWire.corps("v" to JsonPrimitive(1), "format" to JsonPrimitive("pcm_s16le"), "hz" to JsonPrimitive(16_000))
        val a = porte.appel("POST", BASE, corps)
        if (a.status != 200) return null
        val id = runCatching { CoeurWire.objet(a.body).texte("id", 100) }.getOrNull() ?: return null
        return id.takeIf { CoeurWire.ID.matches(it) && !it.contains("..") }
    }

    override suspend fun morceau(id: String, n: Int, pcm: ByteArray): TexteDirect {
        if (n < 0 || pcm.isEmpty() || pcm.size % 2 != 0 || pcm.size > MORCEAU_MAX) throw SiteException(0, "Morceau illisible.")
        val p = porte as? PorteStt ?: throw SiteException(0, "La transcription n'est pas branchée.")
        val a = p.appelBrut("POST", "$BASE/${CoeurWire.id(id)}/$n", pcm, "application/octet-stream")
        if (a.status != 200) throw SiteException(a.status, "Transcription indisponible.", CoeurWire.mot(a.body))
        val o = CoeurWire.objet(a.body)
        return TexteDirect(o.texte("texte", TEXTE_MAX) ?: CoeurWire.illisible(), o.texte("sur", TEXTE_MAX) ?: "")
    }

    override suspend fun fin(id: String): String {
        val a = porte.appel("POST", "$BASE/${CoeurWire.id(id)}/fin", "{}".toByteArray())
        if (a.status != 200) throw SiteException(a.status, "Transcription indisponible.", CoeurWire.mot(a.body))
        return CoeurWire.objet(a.body).texte("texte", TEXTE_MAX) ?: CoeurWire.illisible()
    }

    /** La session est fermée ; déjà fermée (404) ou injoignable, rien n'est dit : le site la ferme seul après 10 s. */
    override suspend fun annule(id: String) {
        porte.appel("DELETE", "$BASE/${CoeurWire.id(id)}", null)
    }

    companion object {
        const val BASE = "/site/app/igor/stt/direct"
        const val MORCEAU_MAX = 65_536
        const val TEXTE_MAX = ClientFils.TEXTE_MAX_STT
    }
}
