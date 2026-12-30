package work.igor.voiture.musique

import java.io.File

/**
 * Les pochettes déjà reçues, gardées sur l'appareil : une image vue s'affiche tout de suite, même par un mauvais réseau. Le nom
 * est l'empreinte donnée par Igor (jamais une adresse). Au-delà de [max] octets, les plus anciennes regardées s'en vont.
 */
class ImagesGardees(private val dossier: File, private val max: Long = 40L * 1024 * 1024) {
    private var total = -1L

    @Synchronized fun lit(cle: String): ByteArray? = runCatching {
        fichier(cle)?.takeIf { it.isFile }?.let { f -> f.readBytes().takeIf { it.isNotEmpty() }?.also { f.setLastModified(System.currentTimeMillis()) } }
    }.getOrNull()

    @Synchronized fun ecrit(cle: String, octets: ByteArray) {
        if (octets.isEmpty() || octets.size > max / 4) return
        runCatching {
            val f = fichier(cle) ?: return
            dossier.mkdirs()
            // Écrit à côté puis renommé : une coupure de courant ne laisse jamais une moitié d'image sous le bon nom.
            val t = File(dossier, "$cle.tmp"); t.outputStream().use { it.write(octets); it.fd.sync() }
            val avant = f.length()
            if (!t.renameTo(f)) { t.delete(); return }
            if (total < 0) total = dossier.listFiles().orEmpty().sumOf { it.length() } else total += octets.size - avant
            if (total > max) allege()
        }
    }

    @Synchronized fun efface(cle: String) { fichier(cle)?.let { f -> val n = f.length(); if (f.delete() && total > 0) total -= n } }

    /** Les moins récemment regardées d'abord, jusqu'aux trois quarts : pas un tri à chaque image. */
    private fun allege() {
        val l = dossier.listFiles().orEmpty().sortedBy { it.lastModified() }
        total = l.sumOf { it.length() }
        for (f in l) { if (total <= max * 3 / 4) break; val n = f.length(); if (f.delete()) total -= n }
    }

    private fun fichier(cle: String): File? = if (CLE.matches(cle)) File(dossier, cle) else null
    private companion object { val CLE = Regex("^[A-Za-z0-9_-]{1,120}$") }
}
