package work.igor.commun

import java.security.SecureRandom
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.math.ceil

/** Where a device lands: a board, and maybe a view of it. */
data class Landing(val board: String, val view: String?) {
    companion object {
        fun of(me: Me): Landing? {
            // The tablet: its own view, nothing else.
            me.views?.let { v -> val first = v.firstOrNull() ?: return null; return me.dashboards.firstOrNull()?.let { Landing(it, first) } }
            val parts = me.home?.removePrefix("/")?.split("/")
            if (parts != null && parts[0] in me.dashboards) return Landing(parts[0], parts.getOrNull(1))
            return me.dashboards.firstOrNull()?.let { Landing(it, null) }
        }
    }
}

/** A rough height of a card, to share a column in two without one side much longer. */
private fun weight(c: Card): Double = when (c) {
    is Card.Tiles -> 0.4 + ceil(c.tiles.size / c.columns.toDouble()) * if (c.size == TileSize.Small) 0.5 else 1.0
    is Card.Facts -> 0.6 + c.rows.size * 0.35
    is Card.Weather -> 2.0
    is Card.Mini -> 1.0
    is Card.Grid -> c.cards.chunked(c.columns).sumOf { row -> row.maxOf(::weight) }
    is Card.Alerts -> 1.0
    is Card.Buttons -> 0.4 + ceil(c.buttons.size / 3.0)
    is Card.Assist -> if (c.big) 2.0 else 1.0
    is Card.Unknown -> 0.8
    is EnergyCard -> 1.0
    is BankCard -> 1.2 + c.accounts.size * 0.3 + (if (c.links.isEmpty()) 0.0 else 0.5)
    is MusicCard -> 2.2
    is SecurityCard -> 1.6
    is HistoryCard -> 0.6 + c.series.size * 0.35
    is SoundCard -> 1.8
    is SiteCard -> c.weight
}

/**
 * The view's columns for `slots` places side by side: folded (1), one under
 * the other; open (2), the view's own columns, or its single column shared in
 * order, each card going to the shorter side. Nothing stretched, nothing lost.
 */
fun arrange(columns: List<List<Card>>, slots: Int): List<List<Card>> {
    val cols = columns.filter { it.isNotEmpty() }
    if (slots <= 1 || cols.isEmpty()) return listOf(cols.flatten())
    if (cols.size >= 2) {
        val out = cols.take(slots).map { it.toMutableList() }
        cols.drop(slots).forEach { out.last().addAll(it) }
        return out
    }
    val cards = cols.single()
    if (cards.size == 1) return listOf(cards)
    val out = List(slots) { mutableListOf<Card>() }
    val heights = DoubleArray(slots)
    for (c in cards) {
        val i = heights.indices.minByOrNull { heights[it] }!!
        out[i] += c
        heights[i] += weight(c)
    }
    return out.filter { it.isNotEmpty() }
}

enum class LockMode { None, Code, Biometric }

/** The application's lock: a code kept salted and stretched (never the code), asked at opening and after five minutes away. */
/** Ce qu'un geste sensible demande avant de partir. */
enum class Garde { Code, Empreinte, Confirmation, Passe }

object LockRules {
    const val AWAY_MS = 5 * 60_000L
    private val random = SecureRandom()

    fun validCode(code: String) = Regex("^\\d{4,8}$").matches(code)

    fun newSalt(): String = Base64.getEncoder().encodeToString(ByteArray(16).also(random::nextBytes))

    fun hash(code: String, salt: String): String {
        val spec = PBEKeySpec(code.toCharArray(), Base64.getDecoder().decode(salt), 120_000, 256)
        return Base64.getEncoder().encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded)
    }

    fun matches(code: String, salt: String, kept: String): Boolean =
        validCode(code) && MessageDigest.isEqual(hash(code, salt).toByteArray(), kept.toByteArray())

    fun mustAsk(mode: LockMode, unlockedAt: Long?, awayAt: Long?, now: Long): Boolean = when {
        mode == LockMode.None -> false
        unlockedAt == null -> true
        awayAt == null -> false
        else -> now - awayAt > AWAY_MS
    }

    /**
     * Ce qui garde un geste sensible (mises à jour, appareils, réglages d'Igor) : le verrou est un choix.
     * Avec un verrou, il est redemandé ; sans verrou, une confirmation à l'écran, sauf si le geste vient
     * d'en avoir une ([dejaConfirme] : la feuille d'une mise à jour, « Effacer vraiment », le second toucher de « Révoquer »).
     */
    fun garde(mode: LockMode, dejaConfirme: Boolean): Garde = when (mode) {
        LockMode.Code -> Garde.Code
        LockMode.Biometric -> Garde.Empreinte
        LockMode.None -> if (dejaConfirme) Garde.Passe else Garde.Confirmation
    }

    /** How long to wait after so many wrong codes in a row. */
    fun waitAfter(wrong: Int): Long = if (wrong < 5) 0 else minOf(15 * 60_000L, 30_000L shl (wrong - 5).coerceAtMost(10))
}
