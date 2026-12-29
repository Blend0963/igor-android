package work.igor.telephone.horsligne

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import work.igor.commun.horsligne.ChiffreIrrecuperable
import work.igor.commun.horsligne.Chiffreur
import work.igor.commun.horsligne.CoffreCles
import work.igor.commun.horsligne.JetonCarteGarde
import work.igor.commun.horsligne.SupportCles
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Le coffre de clés de cet appareil (téléphone et autoradio) : AES-GCM 256 avec une clé du Keystore d'Android, sous
 * un alias à lui (la clé ne sort jamais du Keystore : non exportable). Sur disque, seul le texte chiffré, dans des
 * préférences privées ; les sauvegardes d'Android sont exclues pour toute l'application (`allowBackup="false"`,
 * `aucune_sauvegarde.xml`). Rien n'est jamais écrit dans les journaux. Tout s'efface à l'oubli de l'appairage.
 */
object CoffreAppareil {
    private const val ALIAS = "igor-coffre-cles"
    private const val PREFS = "igor-coffre"

    fun de(ctx: Context): CoffreCles = CoffreCles(ChiffreurKeystore(ALIAS), SupportPrefs(ctx.applicationContext, PREFS))

    /** Le jeton de la carte de Mapbox, gardé chiffré (Explorer, la carte Sport, la page de la montre). */
    fun jetonCarte(ctx: Context) = JetonCarteGarde(de(ctx))

    /** Le fichier WireGuard de l'autoradio : son propre alias et ses propres préférences, effacés avec « Oublier ce tunnel ». */
    fun tunnel(ctx: Context): CoffreCles = CoffreCles(ChiffreurKeystore("igor-tunnel"), SupportPrefs(ctx.applicationContext, "igor-tunnel"))

    /** L'oubli de l'appairage : toutes les clés gardées, et la clé du Keystore. */
    fun oublie(ctx: Context) { runCatching { de(ctx).effaceTout() } }
}

private class SupportPrefs(ctx: Context, nom: String) : SupportCles {
    private val p = ctx.getSharedPreferences(nom, Context.MODE_PRIVATE)
    override fun lis(nom: String): String? = p.getString(nom, null)
    override fun ecris(nom: String, valeur: String?) {
        if (valeur == null) p.edit().remove(nom).commit() else p.edit().putString(nom, valeur).commit()
    }
    override fun videTout() { p.edit().clear().commit() }
}

/** AES-GCM, IV tiré par le Keystore à chaque chiffrement ; le texte rangé : version (1 octet), IV (12), chiffré + étiquette. */
private class ChiffreurKeystore(private val alias: String) : Chiffreur {
    private fun magasin() = KeyStore.getInstance(MAGASIN).apply { load(null) }

    private fun cle(): SecretKey {
        (magasin().getKey(alias, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, MAGASIN)
        g.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return g.generateKey()
    }

    override fun chiffre(clair: ByteArray): ByteArray {
        val c = Cipher.getInstance(TRANSFORMATION)
        c.init(Cipher.ENCRYPT_MODE, cle())
        val iv = c.iv
        require(iv.size == IV) { "IV inattendu." }
        return byteArrayOf(VERSION) + iv + c.doFinal(clair)
    }

    /**
     * Irrécupérable ([ChiffreIrrecuperable], le coffre efface) : forme fausse, clé du Keystore absente ou invalidée ;
     * une étiquette GCM fausse sort en `AEADBadTagException` (effacée aussi). Toute autre erreur est passagère.
     */
    override fun dechiffre(chiffre: ByteArray): ByteArray {
        if (chiffre.size <= 1 + IV || chiffre[0] != VERSION) throw ChiffreIrrecuperable()
        val cle = magasin().getKey(alias, null) as? SecretKey ?: throw ChiffreIrrecuperable()
        val c = Cipher.getInstance(TRANSFORMATION)
        try {
            c.init(Cipher.DECRYPT_MODE, cle, GCMParameterSpec(128, chiffre, 1, IV))
        } catch (_: android.security.keystore.KeyPermanentlyInvalidatedException) {
            throw ChiffreIrrecuperable()
        }
        return c.doFinal(chiffre, 1 + IV, chiffre.size - 1 - IV)
    }

    override fun detruit() { runCatching { magasin().deleteEntry(alias) } }

    private companion object {
        const val MAGASIN = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV = 12
        const val VERSION: Byte = 1
    }
}
