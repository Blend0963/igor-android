package work.igor.voiture.can

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Le « test complet » du boîtier CAN : tout ce qu'une application peut apprendre du boîtier sans rien lui commander.
 * Ici, l'analyse, sans Android : les textes de l'application du fabricant, les trames, et ce qu'elles portent.
 */

/** Les textes utiles d'un fichier `classes.dex` : messages, services, nœuds, propriétés. */
object TextesDex {
    private val ACTION = Regex("""^[a-z][a-z0-9_]*(\.[A-Za-z0-9_]+){2,}$""")
    private val AUTRE = Regex("""^(content://.+|/dev/.+|/sys/.+|(persist|sys|ro)\.[a-z0-9_.]+)$""")
    private val ECARTES = Regex("""^(android|androidx|java|javax|kotlin|kotlinx|com\.google|org)\.""")

    /** La table des textes du fichier (format DEX) ; vide si ce n'en est pas un. */
    fun lit(dex: ByteArray): List<String> = runCatching {
        if (dex.size < 0x70 || String(dex, 0, 4, Charsets.ISO_8859_1) != "dex\n") return emptyList()
        val b = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN)
        val n = b.getInt(0x38); val table = b.getInt(0x3C)
        if (n < 0 || table < 0 || table + n.toLong() * 4 > dex.size) return emptyList()
        (0 until n).mapNotNull { i ->
            var p = b.getInt(table + i * 4); if (p !in 0 until dex.size) return@mapNotNull null
            while (p < dex.size && dex[p].toInt() and 0x80 != 0) p++
            p++
            var f = p; while (f < dex.size && dex[f].toInt() != 0 && f - p < 200) f++
            if (p >= f) null else String(dex, p, f - p, Charsets.UTF_8)
        }
    }.getOrDefault(emptyList())

    /** Ce qui ressemble à un message entre applications : un nom à points dont la fin est en capitales, ou qui parle de voiture. */
    fun messages(l: List<String>): List<String> = l.filter { ACTION.matches(it) && !ECARTES.containsMatchIn(it) }
        .filter { s -> s.substringAfterLast('.').let { f -> f.length > 2 && f.none(Char::isLowerCase) } || Regex("""(?i)action|broadcast""").containsMatchIn(s) }.distinct().sorted().take(MAX)

    fun chemins(l: List<String>): List<String> = l.filter { AUTRE.matches(it) }.distinct().sorted().take(MAX)
    const val MAX = 120
}

/** Une sorte de trame : ses premiers octets, combien reçues, la dernière, et les octets qui bougent. */
data class SorteTrame(val cle: String, val nombre: Int, val derniere: String, val mobiles: List<Int>)

/** Ce qu'une trame semble porter. [octets] : la place du premier octet, et s'il y en a deux. */
data class Trouvaille(val quoi: String, val cle: String, val octet: Int, val deux: Boolean, val grosBout: Boolean, val detail: String) {
    val texte: String get() = "$quoi : trame $cle, octet${if (deux) "s $octet-${octet + 1}" else " $octet"}${if (deux && !grosBout) " (inversés)" else ""}, $detail"
}

/**
 * Les trames lues dans le journal d'Android. Elles se rangent par leurs premiers octets (repère, longueur, sorte) ; puis
 * deux recherches : les valeurs de la fenêtre écrites telles quelles, et les octets qui suivent la vitesse ou le régime de l'OBD.
 */
class TramesCan {
    private class Sorte(var nombre: Int = 0, var derniere: ByteArray = ByteArray(0), val mobiles: MutableSet<Int> = sortedSetOf(), val suivis: ArrayDeque<Triple<ByteArray, Double?, Double?>> = ArrayDeque())
    private val sortes = LinkedHashMap<String, Sorte>()
    var recues = 0
        private set

    /** Une ligne du journal ; vrai : elle portait une trame. */
    fun ligne(l: String, vitesse: Double? = null, regime: Double? = null): Boolean {
        val o = octets(l) ?: return false
        recues++
        val cle = hexa(o.copyOf(minOf(o.size, TETE)))
        val s = sortes[cle] ?: if (sortes.size >= SORTES) return true else Sorte().also { sortes[cle] = it }
        if (s.nombre > 0) for (i in TETE until minOf(o.size, s.derniere.size)) if (o[i] != s.derniere[i]) s.mobiles += i
        s.nombre++; s.derniere = o
        if (vitesse != null || regime != null) { s.suivis.addLast(Triple(o, vitesse, regime)); while (s.suivis.size > SUIVIS) s.suivis.removeFirst() }
        return true
    }

    fun sortes(): List<SorteTrame> = sortes.map { (c, s) -> SorteTrame(c, s.nombre, hexa(s.derniere), s.mobiles.toList()) }

    /** Les valeurs de la fenêtre retrouvées telles quelles dans une trame (en unités ou en dixièmes). */
    fun valeurs(v: ValeursBord): List<Trouvaille> {
        val cherche = listOf(
            "Distance du trajet 2" to v.trajet2?.distanceKm, "Distance du trajet 3" to v.trajet3?.distanceKm, "Autonomie" to v.autonomieKm,
            "Moyenne du trajet 2" to v.trajet2?.moyenneL100, "Moyenne du trajet 3" to v.trajet3?.moyenneL100, "Consommation" to v.instantL100,
        )
        return cherche.flatMap { (nom, n) ->
            if (n == null || n <= 0) return@flatMap emptyList()
            sortes.flatMap { (cle, s) -> listOf(n.roundToInt() to "en unités", (n * 10).roundToInt() to "en dixièmes").distinctBy { it.first }.flatMap { (brut, unite) ->
                // Un petit nombre se retrouve partout par hasard : il n'est cherché que sur deux octets, au-dessus de 255, ou en dixièmes.
                if (brut > 255) (TETE until s.derniere.size - 1).flatMap { i -> listOf(true, false).filter { mot(s.derniere, i, it) == brut }.map { Trouvaille(nom, cle, i, true, it, "$unite, à confirmer") } }
                else if (unite == "en dixièmes" && brut > 20) (TETE until s.derniere.size).filter { s.derniere[it].toInt() and 255 == brut }.map { Trouvaille(nom, cle, it, false, true, "$unite, à confirmer") }
                else emptyList()
            } }
        }.take(TROUVAILLES)
    }

    /** Les octets qui suivent la vitesse ou le régime lus par l'adaptateur OBD. */
    fun suivent(): List<Trouvaille> = sortes.flatMap { (cle, s) ->
        listOf("Vitesse" to 1, "Régime" to 2).flatMap { (nom, q) ->
            val l = s.suivis.mapNotNull { t -> (if (q == 1) t.second else t.third)?.let { t.first to it } }
            val n = l.minOfOrNull { it.first.size } ?: 0
            if (l.size < ASSEZ) return@flatMap emptyList()
            val y = l.map { it.second }
            (TETE until n).flatMap { i -> buildList {
                add(Triple(i, false, true)); if (i < n - 1) { add(Triple(i, true, true)); add(Triple(i, true, false)) }
            } }.mapNotNull { (i, deux, gros) ->
                val x = l.map { (o, _) -> (if (deux) mot(o, i, gros) else o[i].toInt() and 255).toDouble() }
                val r = lien(x, y) ?: return@mapNotNull null
                if (r < FORT) null else r to Trouvaille(nom, cle, i, deux, gros, "suit l'OBD à ${(r * 1000).roundToInt() / 10.0} %".replace('.', ','))
            }.sortedByDescending { it.first }.take(1).map { it.second }
        }
    }.take(TROUVAILLES)

    companion object {
        /** Repère (2 octets), longueur, sorte : la forme vue sur la même famille d'autoradios ; une hypothèse. */
        const val TETE = 4
        private const val SORTES = 60; private const val SUIVIS = 400; private const val ASSEZ = 30; private const val FORT = 0.97; private const val TROUVAILLES = 12
        private val TRAME = Regex("""(?i)(?<![0-9a-z])((?:0x)?[0-9a-f]{2}(?:[ ,:-]*(?:0x)?[0-9a-f]{2}){4,80})(?![0-9a-z])""")

        /** La plus longue suite d'au moins cinq octets de la ligne ; une adresse ou une date n'en sont pas une. */
        fun octets(l: String): ByteArray? = TRAME.findAll(l.substringAfter(": ", l)).map { it.groupValues[1] }
            .map { it.replace(Regex("(?i)0x"), "").filter(Char::isLetterOrDigit) }
            .filter { it.length % 2 == 0 && (it.length > 12 || it.startsWith("5AA5", true) || it.startsWith("2E", true) || it.startsWith("FD", true)) }
            .maxByOrNull { it.length }?.chunked(2)?.map { it.toInt(16).toByte() }?.toByteArray()

        fun hexa(o: ByteArray) = o.joinToString("") { String.format(Locale.ROOT, "%02X", it) }
        private fun mot(o: ByteArray, i: Int, gros: Boolean): Int { val a = o[i].toInt() and 255; val b = o[i + 1].toInt() and 255; return if (gros) a * 256 + b else b * 256 + a }

        private fun lien(x: List<Double>, y: List<Double>): Double? {
            val mx = x.average(); val my = y.average()
            var xy = 0.0; var xx = 0.0; var yy = 0.0
            for (i in x.indices) { val a = x[i] - mx; val b = y[i] - my; xy += a * b; xx += a * a; yy += b * b }
            return if (xx < 1 || yy < 100) null else abs(xy / sqrt(xx * yy))
        }
    }
}

/** La fenêtre du fabricant suivie pendant le test : ses valeurs bougent-elles vraiment en direct ? */
class DirectBord {
    var lectures = 0; private set
    var changements = 0; private set
    var enRoulant = 0; private set
    var dernier: ValeursBord? = null; private set
    private val ecarts = ArrayDeque<Long>()
    private var changeA: Long? = null

    fun recoit(v: ValeursBord, vitesse: Double?) {
        lectures++
        val d = dernier
        if (d != null && d.instantL100 != v.instantL100) {
            changements++; if ((vitesse ?: 0.0) > 5) enRoulant++
            changeA?.let { ecarts.addLast(v.a - it); while (ecarts.size > 50) ecarts.removeFirst() }; changeA = v.a
        }
        dernier = v
    }

    /** Le rythme des changements, en secondes (le milieu de tous). */
    val rythmeS: Double? get() = ecarts.sorted().let { if (it.size < 3) null else it[it.size / 2] / 1000.0 }
}

enum class AvisSonde { Bon, Partiel, Aucun, Attente }
data class LigneSonde(val nom: String, val avis: AvisSonde, val detail: String)
/** Ce que la page montre ; [fichier] : où le rapport complet est écrit. */
data class SondeCanVue(val enCours: Boolean, val secondes: Int, val lignes: List<LigneSonde>, val fichier: String? = null)

object RapportCan {
    private val CACHES = listOf(
        Regex("""(?i)\b(?:[0-9a-f]{2}:){5}[0-9a-f]{2}\b""") to "[adresse]", Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""") to "[adresse]",
        Regex("""\b(?=[A-HJ-NPR-Z0-9]*[A-Z])(?=[A-HJ-NPR-Z0-9]*\d)VF[A-HJ-NPR-Z0-9]{15}\b""") to "[châssis]", Regex("""\b\d{14,16}\b""") to "[numéro]",
        Regex("""[\w.+-]+@[\w-]+\.[\w.]+""") to "[adresse]",
    )
    /** Ni adresse, ni numéro de châssis ou d'appareil dans le rapport. */
    fun propre(s: String): String = CACHES.fold(s) { t, (r, par) -> r.replace(t, par) }

    fun texte(titre: String, lignes: List<LigneSonde>, parties: List<Pair<String, List<String>>>): String = buildString {
        appendLine(titre); appendLine()
        for (l in lignes) appendLine("${l.avis} · ${l.nom} : ${l.detail}")
        for ((nom, l) in parties) { appendLine(); appendLine("== $nom (${l.size})"); l.forEach { appendLine(it) } }
    }.let(::propre)
}
