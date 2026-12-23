package work.igor.commun.theme

/*
 * Croquis 183 : une seule règle pour tout verre fumé posé par-dessus autre chose. Ou bien ce qui est derrière est vraiment
 * flouté, et le verre peut rester translucide ; ou bien il ne l'est pas, et le verre devient presque plein. Jamais de
 * translucide sans flou : on lirait à travers.
 *
 * Le palier se décide par CAPACITÉ, jamais par la version affichée ni par le nom de l'appareil : un autoradio peut annoncer
 * « Android 13 » sous Android 10 ou 11, et peut mentir aussi sur son niveau d'API.
 */

/** [Flou] : ce qui est derrière est flouté ; [Plein] : il ne peut pas l'être, le verre est presque opaque. */
enum class PalierVerre { Flou, Plein }

object ReglePalier {
    /** Le niveau d'API où apparaissent le flou d'un dessin (`RenderEffect`) et le flou entre fenêtres. */
    const val API_FLOU = 31

    /** Le flou DANS une fenêtre (un encart par-dessus un écran d'Igor) : [effet] fabrique vraiment un `RenderEffect`. */
    fun dessin(sdk: Int, effet: () -> Boolean): PalierVerre = palier(sdk, effet)

    /** Le flou ENTRE fenêtres (le volet de l'assistant par-dessus une autre application) : [permis] lit `isCrossWindowBlurEnabled`. */
    fun fenetres(sdk: Int, permis: () -> Boolean): PalierVerre = palier(sdk, permis)

    // Toute erreur, y compris une classe ou une méthode absente (NoClassDefFoundError, NoSuchMethodError), veut dire : pas de flou.
    private fun palier(sdk: Int, sonde: () -> Boolean): PalierVerre =
        if (sdk >= API_FLOU && (try { sonde() } catch (_: Throwable) { false })) PalierVerre.Flou else PalierVerre.Plein

    /** La ligne de la page « À propos » : ce que l'appareil sait vraiment faire. */
    fun ligne(sdk: Int, dessin: PalierVerre, fenetres: PalierVerre): String {
        fun mot(p: PalierVerre) = if (p == PalierVerre.Flou) "oui" else "non"
        return if (dessin == fenetres) "API $sdk · flou : ${mot(dessin)}" else "API $sdk · flou : ${mot(dessin)} · entre fenêtres : ${mot(fenetres)}"
    }
}

/** Le volet de l'assistant vocal (croquis 183) : une teinte unique, un flou limité au volet. */
object VerreAssistant {
    const val TEINTE = 0xFF181818L
    const val OPACITE_FLOU = 0.76f
    const val OPACITE_PLEIN = 0.94f
    const val FLOU_DP = 24f
    /** Le verre et son flou viennent ensemble, dès la première image (ms) : jamais un volet sans flou qui se floute ensuite. */
    const val POSE_MS = 160
    /** Ce qui est posé sur le verre monte de cette hauteur (dp), avec le ressort du volet. */
    const val MONTEE_DP = 36f

    /** L'opacité de la teinte quand le flou est posé à [part] (0 à 1). */
    fun opacite(part: Float): Float = OPACITE_PLEIN + (OPACITE_FLOU - OPACITE_PLEIN) * part.coerceIn(0f, 1f)

    /**
     * Le rayon du flou (dp) : [part] du verre posé, [presence] du volet (1 : là, 0 : effacé). Quand le volet s'en va, le flou
     * part deux fois plus vite que lui : il ne reste jamais un rectangle flou sans volet.
     */
    fun rayon(part: Float, presence: Float): Float = FLOU_DP * part.coerceIn(0f, 1f) * (presence.coerceIn(0f, 1f) * 2 - 1).coerceAtLeast(0f)
}

/** L'écriture posée à même le volet de l'assistant : plus claire que [ThemeIgor], pour rester à 4,5:1 sur une page blanche. */
object TextesVolet {
    const val PALE = 0xFFCFC9BFL
    const val SOURD = 0xFFC9C4BBL
    const val AMBRE = 0xFFF0C27AL
    const val CYAN = 0xFF6FDCE4L
}
