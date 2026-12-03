package work.igor.commun

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream

/**
 * Lecture d'un fichier PMTiles v3 (la carte hors ligne d'Igor, fabriquée par igor-geo) sans réseau :
 * l'en-tête, les répertoires (racine puis feuilles) et les tuiles, lus par morceaux dans le fichier.
 * Spécification : https://github.com/protomaps/PMTiles/blob/main/spec/v3/spec.md
 */
class PmTiles private constructor(private val lire: Lecture, val entete: Entete) {

    /** Lit [longueur] octets à partir de [decalage] (un fichier du téléphone, ou un tableau dans les essais). */
    fun interface Lecture { fun lis(decalage: Long, longueur: Int): ByteArray }

    enum class Compression { INCONNUE, AUCUNE, GZIP, BROTLI, ZSTD }

    data class Entete(
        val racineOff: Long, val racineLong: Long,
        val feuillesOff: Long, val donneesOff: Long,
        val compressionInterne: Compression, val compressionTuiles: Compression, val typeTuiles: Int,
        val minZoom: Int, val maxZoom: Int,
        val ouest: Double, val sud: Double, val est: Double, val nord: Double,
        val centreZoom: Int, val centreLon: Double, val centreLat: Double,
    )

    private data class Entree(val id: Long, val off: Long, val long: Long, val repet: Long)

    // Les répertoires déjà lus (la racine et quelques feuilles), pour ne pas relire le fichier à chaque tuile.
    private val cache = object : LinkedHashMap<Long, List<Entree>>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Long, List<Entree>>) = size > 64
    }

    /** La tuile z/x/y telle qu'elle est rangée dans le fichier (souvent en gzip), ou null si elle n'existe pas. */
    fun tuile(z: Int, x: Int, y: Int): ByteArray? {
        val id = tileIdOrNull(z, x, y) ?: return null
        var off = entete.racineOff
        var long = entete.racineLong
        repeat(4) {
            val e = trouve(repertoire(off, long), id) ?: return null
            if (e.repet > 0) return lire.lis(entete.donneesOff + e.off, e.long.toInt())
            off = entete.feuillesOff + e.off
            long = e.long
        }
        return null
    }

    @Synchronized private fun repertoire(off: Long, long: Long): List<Entree> =
        cache.getOrPut(off) { litRepertoire(decompresse(lire.lis(off, long.toInt()), entete.compressionInterne)) }

    companion object {
        fun ouvre(lire: Lecture): PmTiles {
            val b = ByteBuffer.wrap(lire.lis(0, 127)).order(ByteOrder.LITTLE_ENDIAN)
            require(b.remaining() >= 127) { "fichier trop court" }
            val magie = ByteArray(7).also { b.get(it) }
            require(String(magie) == "PMTiles") { "ce n'est pas un fichier PMTiles" }
            require(b.get().toInt() == 3) { "seule la version 3 de PMTiles est lue" }
            val racineOff = b.long; val racineLong = b.long
            b.long; b.long // métadonnées
            val feuillesOff = b.long; b.long
            val donneesOff = b.long; b.long
            b.long; b.long; b.long; b.get()
            val ci = compression(b.get()); val ct = compression(b.get()); val type = b.get().toInt()
            val zmin = b.get().toInt() and 0xff; val zmax = b.get().toInt() and 0xff
            val ouest = b.int / 1e7; val sud = b.int / 1e7; val est = b.int / 1e7; val nord = b.int / 1e7
            val cz = b.get().toInt() and 0xff; val clon = b.int / 1e7; val clat = b.int / 1e7
            return PmTiles(lire, Entete(racineOff, racineLong, feuillesOff, donneesOff, ci, ct, type, zmin, zmax, ouest, sud, est, nord, cz, clon, clat))
        }

        private fun compression(b: Byte) = Compression.entries.getOrElse(b.toInt()) { Compression.INCONNUE }

        fun decompresse(b: ByteArray, c: Compression): ByteArray = when (c) {
            Compression.AUCUNE, Compression.INCONNUE -> b
            Compression.GZIP -> GZIPInputStream(ByteArrayInputStream(b)).use { it.readBytes() }
            else -> throw IllegalArgumentException("compression $c non prise en charge")
        }

        fun tileIdOrNull(z: Int, x: Int, y: Int): Long? {
            if (z < 0 || z > 26) return null
            val n = 1L shl z
            if (x < 0 || y < 0 || x >= n || y >= n) return null
            return tileId(z, x, y)
        }

        /** L'identifiant d'une tuile : les tuiles des niveaux précédents, puis la position sur la courbe de Hilbert. */
        fun tileId(z: Int, x0: Int, y0: Int): Long {
            val avant = ((1L shl (2 * z)) - 1) / 3
            var x = x0.toLong(); var y = y0.toLong(); var d = 0L
            var s = (1L shl z) / 2
            while (s > 0) {
                val rx = if (x and s > 0) 1L else 0L
                val ry = if (y and s > 0) 1L else 0L
                d += s * s * ((3 * rx) xor ry)
                if (ry == 0L) {
                    if (rx == 1L) { x = s - 1 - x; y = s - 1 - y }
                    val t = x; x = y; y = t
                }
                s /= 2
            }
            return avant + d
        }

        private fun litRepertoire(b: ByteArray): List<Entree> {
            var i = 0
            fun varint(): Long {
                var v = 0L; var dec = 0
                while (true) {
                    val o = b[i++].toInt() and 0xff
                    v = v or ((o and 0x7f).toLong() shl dec)
                    if (o < 0x80) return v
                    dec += 7
                }
            }
            val n = varint().toInt()
            val ids = LongArray(n); var dernier = 0L
            for (k in 0 until n) { dernier += varint(); ids[k] = dernier }
            val repet = LongArray(n) { varint() }
            val longs = LongArray(n) { varint() }
            val offs = LongArray(n)
            for (k in 0 until n) {
                val v = varint()
                offs[k] = if (v == 0L && k > 0) offs[k - 1] + longs[k - 1] else v - 1
            }
            return List(n) { Entree(ids[it], offs[it], longs[it], repet[it]) }
        }

        private fun trouve(es: List<Entree>, id: Long): Entree? {
            var bas = 0; var haut = es.size - 1
            while (bas <= haut) {
                val m = (bas + haut) ushr 1
                val c = id.compareTo(es[m].id)
                when {
                    c > 0 -> bas = m + 1
                    c < 0 -> haut = m - 1
                    else -> return es[m]
                }
            }
            if (haut >= 0) {
                val e = es[haut]
                if (e.repet == 0L) return e
                if (id - e.id < e.repet) return e
            }
            return null
        }
    }
}

/** Le style de la carte hors ligne d'Igor (le même que celui d'igor-geo), lu par le moteur de Mapbox depuis le téléphone. */
object StyleIgor {
    fun json(base: String, minZoom: Int, maxZoom: Int, avecNoms: Boolean): String {
        val largeur = """["interpolate",["linear"],["zoom"],10,0.6,13,2,16,5,18,9]"""
        val couleur = """["match",["get","class"],["motorway","trunk"],"#3d5a73",["primary","secondary","tertiary"],"#2c4257",["residential","unclassified","service"],"#22333f","#22333f"]"""
        val couches = mutableListOf(
            """{"id":"bg","type":"background","paint":{"background-color":"#101820"}}""",
            """{"id":"water","type":"fill","source":"osm","source-layer":"osm","filter":["in","class","water","waterway","ocean"],"paint":{"fill-color":"#12293a"}}""",
            """{"id":"landuse","type":"fill","source":"osm","source-layer":"osm","minzoom":11,"filter":["in","class","park","forest","wood"],"paint":{"fill-color":"#16241d","fill-opacity":0.6}}""",
            """{"id":"roads","type":"line","source":"osm","source-layer":"osm","filter":["has","highway"],"paint":{"line-color":$couleur,"line-width":$largeur,"line-opacity":0.9}}""",
        )
        if (avecNoms) couches += listOf(
            """{"id":"road-names","type":"symbol","source":"osm","source-layer":"osm","minzoom":14,"filter":["all",["has","name"],["==",["geometry-type"],"LineString"],["in",["get","class"],"motorway","trunk","primary","secondary"]],"layout":{"text-field":["get","name"],"text-size":["interpolate",["linear"],["zoom"],12,10,16,13],"text-font":["Noto Sans Regular"],"symbol-placement":"line","text-optional":true},"paint":{"text-color":"#8fa3b5","text-halo-color":"#101820","text-halo-width":1}}""",
            """{"id":"poi","type":"circle","source":"osm","source-layer":"osm","minzoom":15,"filter":["all",["has","amenity"],["==",["geometry-type"],"Point"]],"paint":{"circle-radius":["interpolate",["linear"],["zoom"],13,2,16,4],"circle-color":"#e0a33a","circle-stroke-color":"#101820","circle-stroke-width":1}}""",
            """{"id":"place-names","type":"symbol","source":"osm","source-layer":"osm","minzoom":12,"filter":["all",["has","name"],["==",["geometry-type"],"Point"],["!",["has","amenity"]]],"layout":{"text-field":["get","name"],"text-size":["interpolate",["linear"],["zoom"],10,9,14,12,17,15],"text-font":["Noto Sans Bold"],"text-anchor":"top","text-offset":[0,0.8]},"paint":{"text-color":"#c9d4de","text-halo-color":"#101820","text-halo-width":1.2}}""",
        )
        // Les noms sont dessinés par le téléphone (police du système) : glyphes demandés au serveur local, jamais à Internet.
        return """{"version":8,"name":"Igor hors ligne","glyphs":"$base/glyphes/{fontstack}/{range}.pbf",""" +
            """"sources":{"osm":{"type":"vector","tiles":["$base/tuiles/{z}/{x}/{y}.pbf"],"minzoom":$minZoom,"maxzoom":$maxZoom}},""" +
            """"layers":[${couches.joinToString(",")}]}"""
    }
}
