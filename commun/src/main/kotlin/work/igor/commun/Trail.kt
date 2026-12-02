package work.igor.commun

/** A board of the site and the page shown in it (null: its first tab). */
data class Place(val board: String, val view: String?)

/**
 * The way through the boards (croquis 53 §3): a card or « ⋯ › Tableaux »
 * opens another board; « ‹ » and Android's back go to the one before, on the
 * page that was shown. A page of the same board is a tab, not a step; a board
 * already on the way is gone back to (no loop); the way stays short.
 */
data class Trail(val places: List<Place>) {
    val here: Place get() = places.last()
    val canGoBack: Boolean get() = places.size > 1

    /** The page shown changes (a tab, a swipe): remembered for the way back. */
    fun at(view: String): Trail = Trail(places.dropLast(1) + here.copy(view = view))

    fun back(): Trail? = if (canGoBack) Trail(places.dropLast(1)) else null

    fun follow(go: Go): Trail = when (go) {
        is Go.View -> at(go.path)
        is Go.Board -> {
            val i = places.indexOfLast { it.board == go.name }
            if (i >= 0) Trail(places.take(i + 1)).let { t -> go.view?.let(t::at) ?: t }
            else {
                val l = places + Place(go.name, go.view)
                Trail(if (l.size > MAX) listOf(l.first()) + l.takeLast(MAX - 1) else l)
            }
        }
    }

    companion object {
        const val MAX = 8
        fun of(start: Place) = Trail(listOf(start))
    }
}
