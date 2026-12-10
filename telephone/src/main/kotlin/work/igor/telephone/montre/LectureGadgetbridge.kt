package work.igor.telephone.montre

import work.igor.connect.contrat.ImporterFit
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

/** Les dossiers utiles d'un export de Gadgetbridge, dans l'ordre de l'import, et le type FIT de chacun. */
enum class DossierGb(val typeFit: Int) {
    ACTIVITY(ImporterFit.TYPE_ACTIVITE),
    SLEEP(ImporterFit.TYPE_SOMMEIL),
    MONITOR(ImporterFit.TYPE_SUIVI),
}

/** Un fichier FIT de l'export : son dossier, son nom pour Connect ([ImporterFit.nomDe]) et ses octets. */
class FitGb(val dossier: DossierGb, val nom: String, val octets: ByteArray)

/**
 * Ce qu'une lecture a vu : [trouves] fichiers utiles par dossier, [tropGros] fichiers utiles de plus de
 * [LectureGadgetbridge.maxFichier] (sautés), [entrees] entrées du zip en tout, [borne] : une borne a arrêté la lecture.
 */
data class BilanZip(val trouves: Map<DossierGb, Int>, val tropGros: Int, val entrees: Int, val borne: Boolean)

/**
 * La lecture d'un export de Gadgetbridge (« Exporter les données »), en flux, sans Android : seuls les fichiers
 * `files/<montre>/(ACTIVITY|SLEEP|MONITOR)/…/<nom>.fit` sont lus et donnés. Le reste (préférences, base, journaux,
 * captures) n'est jamais donné ni interprété : le zip lu en flux oblige seulement à le décompresser pour passer à
 * l'entrée suivante, dans un tampon aussitôt réécrit. Bornes : [maxFichier] octets par fichier (au-delà, sauté et
 * compté), [maxEntrees] entrées et [maxTotal] octets décompressés en tout (au-delà, la lecture s'arrête). Le nom ne vient
 * que du dernier segment du chemin, nettoyé ; un chemin avec `..`, `.` ou un segment vide est ignoré.
 */
class LectureGadgetbridge(
    val maxFichier: Long = ImporterFit.TAILLE_MAX,
    val maxEntrees: Int = 30_000,
    val maxTotal: Long = 1024L * 1024 * 1024,
) {
    /**
     * Parcourt le zip et donne à [visite], dans l'ordre du zip, chaque fichier utile d'un des [dossiers] ; [visite] rend
     * faux pour arrêter. Un zip abîmé lève une IOException. Les noms en double d'un même dossier reçoivent un suffixe
     * (`-2`, `-3`…), le même à chaque lecture du même zip.
     */
    suspend fun parcours(entree: InputStream, dossiers: Set<DossierGb>, visite: suspend (FitGb) -> Boolean): BilanZip {
        val trouves = DossierGb.entries.associateWith { 0 }.toMutableMap()
        val vus = HashMap<Pair<DossierGb, String>, Int>()
        val tampon = ByteArray(64 * 1024)
        var tropGros = 0
        var entrees = 0
        var total = 0L
        fun bilan(borne: Boolean) = BilanZip(trouves.filterValues { it > 0 }, tropGros, entrees, borne)

        ZipInputStream(entree).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (++entrees > maxEntrees) { entrees--; return bilan(true) }
                val dossier = if (e.isDirectory) null else classe(e.name)
                if (dossier == null) {
                    // Sauté sans être gardé : le tampon est réécrit à chaque bloc.
                    while (true) {
                        val n = zip.read(tampon)
                        if (n < 0) break
                        total += n
                        if (total > maxTotal) return bilan(true)
                    }
                    continue
                }
                val sortie = ByteArrayOutputStream()
                var taille = 0L
                while (true) {
                    val n = zip.read(tampon)
                    if (n < 0) break
                    total += n
                    if (total > maxTotal) return bilan(true)
                    taille += n
                    if (taille <= maxFichier) sortie.write(tampon, 0, n)
                }
                if (taille > maxFichier) { tropGros++; continue }
                val base = ImporterFit.nomDe(dernierSegment(e.name))
                val k = (vus[dossier to base] ?: 0) + 1
                vus[dossier to base] = k
                val nom = if (k == 1) base else base.take(ImporterFit.NOM_MAX - "-$k".length).trimEnd('-') + "-$k"
                trouves[dossier] = trouves.getValue(dossier) + 1
                if (dossier in dossiers && !visite(FitGb(dossier, nom, sortie.toByteArray()))) return bilan(false)
            }
        }
        return bilan(false)
    }

    companion object {
        /** Le dossier utile d'un chemin du zip, ou null (autre dossier, autre extension, chemin douteux). */
        fun classe(chemin: String): DossierGb? {
            val s = chemin.split('/', '\\')
            if (s.size < 4 || s.any { it.isEmpty() || it == "." || it == ".." }) return null
            if (s[0] != "files") return null
            if (!s.last().lowercase(Locale.ROOT).endsWith(".fit")) return null
            return DossierGb.entries.firstOrNull { it.name == s[2].uppercase(Locale.ROOT) }
        }

        private fun dernierSegment(chemin: String) = chemin.split('/', '\\').last()
    }
}
