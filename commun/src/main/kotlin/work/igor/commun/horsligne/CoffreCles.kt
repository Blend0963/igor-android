package work.igor.commun.horsligne

import java.util.Base64

/**
 * Le chiffrement du coffre. Sur Android : AES-GCM avec une clé du Keystore (alias dédié, non exportable) ; ici une
 * interface, pour que la logique du coffre s'essaie sans Android. [detruit] : la clé du chiffrement elle-même s'en va.
 */
interface Chiffreur {
    fun chiffre(clair: ByteArray): ByteArray
    fun dechiffre(chiffre: ByteArray): ByteArray
    fun detruit()
}

/** Où le texte chiffré est rangé (des préférences privées sur Android) : jamais la valeur en clair. */
interface SupportCles {
    fun lis(nom: String): String?
    /** null : efface. */
    fun ecris(nom: String, valeur: String?)
    fun videTout()
}

/** Ce que l'interface peut montrer d'une clé : sa présence, et ses 4 derniers caractères si elle est assez longue. */
data class ApercuCle(val presente: Boolean, val fin: String?)

/**
 * Le coffre des clés gardées sur l'appareil (le jeton de la carte de Mapbox ; la clé de Mistral du mode dégradé
 * ensuite). Seul le texte chiffré touche le disque ; aucune valeur n'apparaît dans une exception ni un journal.
 * Un texte indéchiffrable pour de bon (étiquette GCM fausse, clé du Keystore perdue ou invalidée, appareil restauré)
 * est effacé : la clé est à redonner. Une erreur passagère du Keystore n'efface rien (la lecture rend null).
 */
class CoffreCles(private val chiffreur: Chiffreur, private val support: SupportCles) {
    private val verrou = Any()

    fun enregistre(nom: String, valeur: String) {
        require(NOM.matches(nom)) { "Nom de clé illisible." }
        require(valeur.isNotEmpty()) { "Clé vide." }
        val chiffre = try {
            chiffreur.chiffre(valeur.toByteArray(Charsets.UTF_8))
        } catch (_: Exception) {
            // Sans cause : le message d'origine pourrait porter la valeur.
            throw IllegalStateException("Le coffre n'a pas pu chiffrer la clé.")
        }
        synchronized(verrou) { support.ecris(nom, Base64.getEncoder().encodeToString(chiffre)) }
    }

    fun lis(nom: String): String? {
        if (!NOM.matches(nom)) return null
        synchronized(verrou) {
            val t = support.lis(nom) ?: return null
            return try {
                String(chiffreur.dechiffre(Base64.getDecoder().decode(t)), Charsets.UTF_8)
            } catch (e: Exception) {
                if (e is ChiffreIrrecuperable || e is javax.crypto.AEADBadTagException || e is IllegalArgumentException) support.ecris(nom, null)
                null
            }
        }
    }

    fun efface(nom: String) { if (NOM.matches(nom)) synchronized(verrou) { support.ecris(nom, null) } }

    /** L'oubli de l'appairage : toutes les clés, et la clé du chiffrement. */
    fun effaceTout() {
        synchronized(verrou) {
            support.videTout()
            runCatching { chiffreur.detruit() }
        }
    }

    fun apercu(nom: String): ApercuCle {
        val v = lis(nom) ?: return ApercuCle(false, null)
        return ApercuCle(true, if (v.length >= 8) v.takeLast(4) else null)
    }

    companion object {
        val NOM = Regex("^[a-z0-9][a-z0-9_-]{0,39}$")
    }
}

/**
 * Le texte chiffré ne pourra jamais être relu (clé du Keystore absente ou invalidée, forme fausse) : le coffre l'efface.
 * Toute autre erreur du chiffreur est tenue pour passagère (Keystore occupé) : rien n'est effacé.
 */
class ChiffreIrrecuperable : Exception("Texte chiffré irrécupérable.")
