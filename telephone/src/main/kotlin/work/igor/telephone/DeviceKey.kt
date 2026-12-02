package work.igor.telephone

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import work.igor.commun.JcaSigner
import work.igor.commun.Signer
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.spec.ECGenParameterSpec

/**
 * This phone's key, made once in Android's keystore and never exported: only
 * its public half ever leaves the phone. Removing it (forget) means pairing again.
 */
object DeviceKey {
    private const val ALIAS = "igor-appareil"
    private const val STORE = "AndroidKeyStore"

    fun signer(): Signer {
        val ks = KeyStore.getInstance(STORE).apply { load(null) }
        if (!ks.containsAlias(ALIAS)) create()
        val entry = ks.getEntry(ALIAS, null) as KeyStore.PrivateKeyEntry
        return JcaSigner(entry.privateKey as PrivateKey, entry.certificate.publicKey)
    }

    /** Is there a key here? A phone restored without its key is not paired, whatever its settings say. */
    fun exists(): Boolean = KeyStore.getInstance(STORE).apply { load(null) }.containsAlias(ALIAS)

    fun forget() {
        KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(ALIAS)
    }

    private fun create() {
        fun spec(strongBox: Boolean) = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .apply { if (strongBox && Build.VERSION.SDK_INT >= 28) setIsStrongBoxBacked(true) }
            .build()
        val gen = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE)
        // The phone's secure chip when it has one; else the keystore's own protected area.
        try {
            gen.initialize(spec(strongBox = true))
            gen.generateKeyPair()
        } catch (_: Exception) {
            // StrongBoxUnavailableException, or ProviderException on some phones: the keystore without the chip.
            gen.initialize(spec(strongBox = false))
            gen.generateKeyPair()
        }
    }
}
