package work.igor.commun.montre.parcours

import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.Reader

/** Ce que donne la lecture d'un GPX pour la montre. */
sealed interface LectureGpx {
    /** [traces] : combien de tracés (ou de routes, sans tracé) le fichier contient ; seul le premier est lu. */
    data class Ok(val nom: String?, val points: PointsParcours, val traces: Int) : LectureGpx
    data class Refus(val raison: RaisonGpx) : LectureGpx
}

enum class RaisonGpx(val texte: String) {
    TROP_GROS("Ce fichier dépasse 100 Mo."),
    DTD("Ce fichier contient une déclaration interdite."),
    SANS_TRACE("Ce GPX n'a pas de tracé."),
    TROP_PEU("Ce tracé a moins de deux points."),
    ILLISIBLE("Ce fichier n'est pas un GPX lisible."),
    TROP_DE_POINTS("Ce tracé a plus de 2 millions de points."),
}

/**
 * La lecture d'un GPX pour l'envoyer à la montre (conception : atelier, architecture/2026-12-10-gpx-vers-montre.md).
 *
 * Même principe que la lecture d'Explorer (`explorer.Gpx`) : balise après balise, sans analyseur XML, tampons bornés ;
 * mais au fil de l'eau, sur un flux, jusqu'à [TAILLE_MAX] octets : une randonnée de plusieurs centaines de kilomètres,
 * horodatée, pèse des dizaines de Mo. Aucune entité n'est résolue ; une déclaration `<!DOCTYPE`, `<!ENTITY`… refuse le
 * fichier. Tous les segments du premier tracé (`trk`), comme Gadgetbridge ; sans tracé, la première route (`rte`). Les
 * points hors bornes sont laissés ; une altitude hors de −500..9 000 m est oubliée (le point reste).
 */
object GpxFlux {
    const val TAILLE_MAX = 100L * 1024 * 1024
    const val ALTITUDE_MIN = -500.0
    const val ALTITUDE_MAX = 9_000.0
    /** Une balise plus longue n'est pas lue (le point est laissé), mais le fichier continue. */
    private const val BALISE_MAX = 4_096
    /** Le texte d'un nom ou d'une altitude : au-delà, ignoré. */
    private const val TEXTE_MAX = 2_000

    private val LAT = Regex("\\blat\\s*=\\s*[\"']([^\"']{0,40})[\"']")
    private val LON = Regex("\\blon\\s*=\\s*[\"']([^\"']{0,40})[\"']")

    /** Au-delà, la mémoire d'un téléphone ne suffirait plus à simplifier le tracé. */
    const val POINTS_MAX = 2_000_000

    fun lis(flux: InputStream, pointsMax: Int = POINTS_MAX): LectureGpx {
        val compte = Compteur(flux)
        val r = runCatching { Balayage(InputStreamReader(compte, Charsets.UTF_8), pointsMax).lis() }.getOrElse {
            LectureGpx.Refus(if (it is TropDePoints) RaisonGpx.TROP_DE_POINTS else RaisonGpx.ILLISIBLE)
        }
        return if (compte.depasse) LectureGpx.Refus(RaisonGpx.TROP_GROS) else r
    }

    /** Compte les octets lus et fait comme si le flux s'arrêtait au-delà de [TAILLE_MAX]. */
    private class Compteur(flux: InputStream) : FilterInputStream(flux) {
        var lus = 0L
        var depasse = false
        override fun read(): Int {
            if (depasse) return -1
            val c = super.read()
            if (c >= 0 && ++lus > TAILLE_MAX) { depasse = true; return -1 }
            return c
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (depasse) return -1
            val n = super.read(b, off, minOf(len.toLong(), TAILLE_MAX + 1 - lus).toInt().coerceAtLeast(1))
            if (n > 0) { lus += n; if (lus > TAILLE_MAX) { depasse = true; return -1 } }
            return n
        }
    }

    private class Illisible : Exception()
    private class Declaration : Exception()

    private class Balayage(private val r: Reader, pointsMax: Int) {
        private val buf = CharArray(64 * 1024)
        private var pos = 0
        private var fin = 0
        private var rendu = -2

        private fun lit(): Int {
            if (rendu != -2) { val c = rendu; rendu = -2; return c }
            if (pos == fin) { fin = r.read(buf); pos = 0; if (fin <= 0) { fin = 0; return -1 } }
            return buf[pos++].code
        }

        private fun exige(): Char { val c = lit(); if (c < 0) throw Illisible(); return c.toChar() }

        // L'état de la lecture.
        private var gpx = false
        private var trk = 0
        private var dansTrk = false
        private var rte = 0
        private var dansRte = false
        private val ptsTrk = PointsEnCours(pointsMax)
        private val ptsRte = PointsEnCours(pointsMax)
        private var nomTrk: String? = null
        private var nomRte: String? = null
        private var dansPoint = false
        private var ptLat = Double.NaN
        private var ptLon = Double.NaN
        private var ptEle = Double.NaN
        private var ptCible: PointsEnCours? = null
        /** Ce que le texte en cours remplit : "ele", "nomTrk", "nomRte", ou rien. */
        private var capture: String? = null
        private val tampon = StringBuilder()
        private val balise = StringBuilder()

        private fun garde(c: Char) { if (capture != null && tampon.length < TEXTE_MAX) tampon.append(c) }

        fun lis(): LectureGpx {
            try {
                while (true) {
                    val c = lit()
                    if (c < 0) break
                    if (c != '<'.code) { garde(c.toChar()); continue }
                    when (val d = exige()) {
                        '!' -> declaration()
                        '?' -> passe("?>")
                        else -> { rendu = d.code; baliseLue() }
                    }
                }
            } catch (_: Illisible) {
                return LectureGpx.Refus(RaisonGpx.ILLISIBLE)
            } catch (_: Declaration) {
                return LectureGpx.Refus(RaisonGpx.DTD)
            }
            if (!gpx) return LectureGpx.Refus(RaisonGpx.ILLISIBLE)
            val (pts, nom, n) = when {
                trk > 0 -> Triple(ptsTrk, nomTrk, trk)
                rte > 0 -> Triple(ptsRte, nomRte, rte)
                else -> return LectureGpx.Refus(RaisonGpx.SANS_TRACE)
            }
            if (pts.taille < 2) return LectureGpx.Refus(RaisonGpx.TROP_PEU)
            return LectureGpx.Ok(nom, pts.fige(), n)
        }

        /** Après « <! » : un commentaire, une section CDATA, ou une déclaration (refusée). */
        private fun declaration() {
            when (exige()) {
                '-' -> { if (exige() != '-') throw Illisible(); passe("-->") }
                '[' -> {
                    for (k in "CDATA[") if (exige() != k) throw Declaration()
                    // Le texte jusqu'à « ]]> » : gardé si un nom ou une altitude est en cours.
                    var a = 0; var b = 0
                    while (true) {
                        val c = exige()
                        if (c == '>' && a == ']'.code && b == ']'.code) { if (capture != null && tampon.length >= 2) tampon.setLength(tampon.length - 2); return }
                        garde(c); a = b; b = c.code
                    }
                }
                else -> throw Declaration()
            }
        }

        private fun passe(fin: String) {
            var n = 0
            while (true) {
                val c = exige()
                n = if (c == fin[n]) n + 1 else if (c == fin[0]) 1 else 0
                if (n == fin.length) return
            }
        }

        private fun baliseLue() {
            balise.setLength(0)
            var trop = false
            var guillemet = 0
            while (true) {
                val c = exige()
                if (guillemet != 0) { if (c.code == guillemet) guillemet = 0 }
                else if (c == '"' || c == '\'') guillemet = c.code
                else if (c == '>') break
                if (balise.length < BALISE_MAX) balise.append(c) else trop = true
            }
            if (trop || balise.isEmpty()) return
            val fermante = balise[0] == '/'
            val auto = !fermante && balise[balise.length - 1] == '/'
            val a = if (fermante) 1 else 0
            var b = a
            while (b < balise.length && !balise[b].isWhitespace() && balise[b] != '/') b++
            val nom = balise.substring(a, b).substringAfterLast(':').lowercase()
            if (fermante) fermeture(nom) else ouverture(nom, balise.substring(b), auto)
        }

        private fun ouverture(nom: String, attributs: String, auto: Boolean) {
            when (nom) {
                "gpx" -> gpx = true
                "trk" -> { trk++; dansTrk = !auto }
                "rte" -> { rte++; dansRte = !auto }
                "trkpt", "rtept" -> {
                    if (dansPoint) finPoint()
                    dansPoint = true
                    ptCible = when {
                        nom == "trkpt" && dansTrk && trk == 1 -> ptsTrk
                        nom == "rtept" && dansRte && rte == 1 -> ptsRte
                        else -> null
                    }
                    ptLat = LAT.find(attributs)?.groupValues?.get(1)?.trim()?.toDoubleOrNull() ?: Double.NaN
                    ptLon = LON.find(attributs)?.groupValues?.get(1)?.trim()?.toDoubleOrNull() ?: Double.NaN
                    ptEle = Double.NaN
                    if (auto) finPoint()
                }
                "wpt" -> if (!auto) dansPoint = true
                "ele" -> if (dansPoint && !auto) { capture = "ele"; tampon.setLength(0) }
                "name" -> if (!auto && !dansPoint) {
                    capture = when {
                        dansTrk && trk == 1 && nomTrk == null -> "nomTrk"
                        dansRte && rte == 1 && nomRte == null -> "nomRte"
                        else -> null
                    }
                    tampon.setLength(0)
                }
            }
        }

        private fun fermeture(nom: String) {
            when (nom) {
                "ele" -> if (capture == "ele") {
                    ptEle = tampon.toString().trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in ALTITUDE_MIN..ALTITUDE_MAX } ?: Double.NaN
                    capture = null
                }
                "name" -> when (capture) {
                    "nomTrk" -> { nomTrk = clair(tampon.toString()).ifBlank { null }; capture = null }
                    "nomRte" -> { nomRte = clair(tampon.toString()).ifBlank { null }; capture = null }
                }
                "trkpt", "rtept" -> if (dansPoint) finPoint()
                "wpt" -> { dansPoint = false; capture = null }
                "trk" -> { if (dansPoint) finPoint(); dansTrk = false }
                "rte" -> { if (dansPoint) finPoint(); dansRte = false }
            }
        }

        private fun finPoint() {
            dansPoint = false
            if (capture == "ele") capture = null
            val cible = ptCible ?: return
            ptCible = null
            if (!ptLat.isFinite() || !ptLon.isFinite() || ptLat !in -90.0..90.0 || ptLon !in -180.0..180.0) return
            cible.ajoute(ptLat, ptLon, ptEle)
        }
    }

    /** Les entités usuelles et numériques décodées, les blancs réduits. */
    internal fun clair(s: String): String = s
        .replace(Regex("&#(\\d{1,7});")) { m -> m.groupValues[1].toIntOrNull()?.takeIf { it in 32..0x10FFFF }?.let { String(Character.toChars(it)) } ?: "" }
        .replace(Regex("&#x([0-9a-fA-F]{1,6});")) { m -> m.groupValues[1].toIntOrNull(16)?.takeIf { it in 32..0x10FFFF }?.let { String(Character.toChars(it)) } ?: "" }
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
        .replace(Regex("\\s+"), " ").trim()
}
