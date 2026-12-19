package work.igor.explorer.ecrans.sport.appli

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Le code-barres d'une boîte ou d'une étiquette (croquis 149 E), lu par le lecteur de Google Play services : son écran à
 * lui, sans permission de l'appareil photo pour Igor, l'image reste sur l'appareil. Seul le numéro revient (EAN-13, EAN-8,
 * UPC-A) ; null : annulé, pas de Play services, ou autre chose qu'un code de produit.
 */
object LecteurCodeBarre {
    suspend fun lis(ctx: Context): String? = suspendCancellableCoroutine { k ->
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A)
            .build()
        val tache = runCatching { GmsBarcodeScanning.getClient(ctx, options).startScan() }.getOrElse { k.resume(null); return@suspendCancellableCoroutine }
        tache.addOnSuccessListener { b -> if (k.isActive) k.resume(b.rawValue?.trim()?.takeIf { v -> v.length in 8..14 && v.all(Char::isDigit) }) }
            .addOnCanceledListener { if (k.isActive) k.resume(null) }
            .addOnFailureListener { if (k.isActive) k.resume(null) }
    }
}
