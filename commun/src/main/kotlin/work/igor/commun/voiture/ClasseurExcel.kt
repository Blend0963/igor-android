package work.igor.commun.voiture

import java.io.OutputStream
import java.io.Writer
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

sealed interface Cellule {
    data class Texte(val t: String) : Cellule
    data class Nombre(val v: Double, val decimales: Int = 0) : Cellule
    /** Un instant, écrit en vraie date Excel à l'heure de [ZoneId] donnée au classeur ; [secondes] : l'heure à la seconde. */
    data class Date(val a: Long, val secondes: Boolean = false) : Cellule
}

/** Une feuille : ses en-têtes (figés) et ses lignes, écrites au fil de l'eau. */
class FeuilleExcel(val nom: String, val entetes: List<String>, val lignes: Sequence<List<Cellule?>>, val largeurs: List<Int> = entetes.map { maxOf(12, it.length + 3) })

/** Un classeur `.xlsx` sans bibliothèque : un zip et du XML (ECMA-376), rien d'autre qu'une grille. */
object ClasseurExcel {
    private const val TETE = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
    private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private val ORIGINE = LocalDateTime.of(1899, 12, 30, 0, 0)

    fun ecrit(feuilles: List<FeuilleExcel>, zone: ZoneId, sortie: OutputStream) {
        require(feuilles.isNotEmpty())
        val noms = noms(feuilles.map { it.nom })
        ZipOutputStream(sortie).use { z ->
            val w = z.writer()
            fun entree(nom: String, corps: Writer.() -> Unit) { z.putNextEntry(ZipEntry(nom)); w.write(TETE); w.corps(); w.flush(); z.closeEntry() }
            entree("[Content_Types].xml") {
                write("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/>")
                write("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
                feuilles.indices.forEach { write("<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>") }
                write("</Types>")
            }
            entree("_rels/.rels") { write("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"$REL/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>") }
            entree("xl/workbook.xml") {
                write("<workbook xmlns=\"$MAIN\" xmlns:r=\"$REL\"><sheets>")
                noms.forEachIndexed { i, n -> write("<sheet name=\"${xml(n)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>") }
                write("</sheets></workbook>")
            }
            entree("xl/_rels/workbook.xml.rels") {
                write("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
                feuilles.indices.forEach { write("<Relationship Id=\"rId${it + 1}\" Type=\"$REL/worksheet\" Target=\"worksheets/sheet${it + 1}.xml\"/>") }
                write("<Relationship Id=\"rId${feuilles.size + 1}\" Type=\"$REL/styles\" Target=\"styles.xml\"/></Relationships>")
            }
            entree("xl/styles.xml") { write(STYLES) }
            feuilles.forEachIndexed { i, f -> entree("xl/worksheets/sheet${i + 1}.xml") { feuille(this, f, zone) } }
        }
    }

    private fun feuille(w: Writer, f: FeuilleExcel, zone: ZoneId) {
        w.write("<worksheet xmlns=\"$MAIN\"><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/><selection pane=\"bottomLeft\"/></sheetView></sheetViews><cols>")
        f.largeurs.forEachIndexed { i, l -> w.write("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$l\" customWidth=\"1\"/>") }
        w.write("</cols><sheetData>")
        ligne(w, 1, f.entetes.map(Cellule::Texte), zone, 1)
        f.lignes.forEachIndexed { i, l -> ligne(w, i + 2, l, zone, 0) }
        w.write("</sheetData></worksheet>")
    }

    private fun ligne(w: Writer, n: Int, l: List<Cellule?>, zone: ZoneId, style: Int) {
        w.write("<row r=\"$n\">")
        l.forEachIndexed { i, c ->
            val r = colonne(i) + n
            when (c) {
                null -> {}
                is Cellule.Texte -> w.write("<c r=\"$r\" s=\"$style\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${xml(c.t)}</t></is></c>")
                is Cellule.Nombre -> if (c.v.isFinite()) w.write("<c r=\"$r\" s=\"${4 + c.decimales.coerceIn(0, 2)}\"><v>${"%.${c.decimales.coerceIn(0, 6)}f".format(Locale.ROOT, c.v)}</v></c>")
                is Cellule.Date -> w.write("<c r=\"$r\" s=\"${if (c.secondes) 3 else 2}\"><v>${"%.11f".format(Locale.ROOT, serie(c.a, zone))}</v></c>")
            }
        }
        w.write("</row>")
    }

    /** Les jours depuis le 30 décembre 1899, à l'heure du lieu : une date telle qu'Excel la compte. */
    fun serie(a: Long, zone: ZoneId): Double = ChronoUnit.SECONDS.between(ORIGINE, Instant.ofEpochMilli(a).atZone(zone).toLocalDateTime()) / 86_400.0

    fun colonne(i: Int): String { var n = i + 1; var s = ""; while (n > 0) { s = 'A' + (n - 1) % 26 + s; n = (n - 1) / 26 }; return s }
    private operator fun Char.plus(s: String) = toString() + s

    /** Des noms qu'Excel accepte : 31 caractères au plus, sans `[]:*?/\`, ni apostrophe au bord, ni vide, tous différents. */
    fun noms(l: List<String>): List<String> {
        val pris = HashSet<String>()
        return l.map { brut ->
            val base = brut.map { if (it in "[]:*?/\\" || it.isISOControl()) ' ' else it }.joinToString("").trim().trim('\'').trim().take(31).trim().ifEmpty { "Feuille" }
            var n = base; var k = 2
            while (!pris.add(n.lowercase())) { val suite = " ($k)"; n = base.take(31 - suite.length) + suite; k++ }
            n
        }
    }

    /** Le texte échappé, sans les caractères que le XML refuse. */
    fun xml(t: String): String = buildString {
        var i = 0
        while (i < t.length) {
            val c = t.codePointAt(i); i += Character.charCount(c)
            when {
                c == '&'.code -> append("&amp;"); c == '<'.code -> append("&lt;"); c == '>'.code -> append("&gt;"); c == '"'.code -> append("&quot;")
                c == 9 || c == 10 || c in 0x20..0xD7FF || c in 0xE000..0xFFFD || c in 0x10000..0x10FFFF -> appendCodePoint(c)
            }
        }
    }

    // Styles : 0 texte, 1 en-tête, 2 date et heure, 3 à la seconde, 4 à 6 nombres à 0, 1, 2 décimales.
    private const val STYLES = "<styleSheet xmlns=\"$MAIN\"><numFmts count=\"3\"><numFmt numFmtId=\"164\" formatCode=\"dd/mm/yyyy\\ hh:mm\"/><numFmt numFmtId=\"165\" formatCode=\"dd/mm/yyyy\\ hh:mm:ss\"/><numFmt numFmtId=\"166\" formatCode=\"0.0\"/></numFmts>" +
        "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>" +
        "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
        "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"7\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/><xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>" +
        "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/><xf numFmtId=\"165\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/><xf numFmtId=\"1\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>" +
        "<xf numFmtId=\"166\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/><xf numFmtId=\"2\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/></cellXfs>" +
        "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>"
}
