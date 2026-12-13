package work.igor.commun

/** Ce que fait l'ordre « écran » d'Igor sur cet appareil. */
enum class GesteEcran {
    /** La tablette : un voile noir, la luminosité au plus bas ; un toucher (ou l'ordre « allumé ») le retire. */
    VOILER,
    /** L'écran se rallume, Igor devant. */
    REVEILLER,
    /** Un téléphone : l'écran se verrouille (si l'administration de l'appareil est accordée). */
    VERROUILLER,
}

/**
 * « Maison éteinte » (le cœur, `jobs/maison-eteinte.ts`) : quand les lumières, le vidéoprojecteur et les volets sont
 * éteints et fermés depuis 2 minutes, le cœur envoie « écran : éteint » au mur **et à la tablette**, puis « allumé » au
 * réveil. La tablette ne se verrouille pas (un écran verrouillé ne se rallume pas au toucher) : elle se voile, et le
 * toucher la rallume, comme le mur. Pur.
 */
object VeilleEcran {
    /** La luminosité de la fenêtre sous le voile (jamais 0 : certains écrans s'y croient éteints pour de bon). */
    const val LUMINOSITE_VOILE = 0.01f

    fun geste(allume: Boolean, role: String?, vues: Boolean): GesteEcran = when {
        allume -> GesteEcran.REVEILLER
        DeviceRules.modeTablette(role, vues) -> GesteEcran.VOILER
        else -> GesteEcran.VERROUILLER
    }

    /** La luminosité de la fenêtre : celle d'Igor ([DeviceRules.windowBrightness]), ou presque rien sous le voile. */
    fun luminosite(voile: Boolean, normale: Float): Float = if (voile) LUMINOSITE_VOILE else normale

    /**
     * Sous le voile, la tablette reste « toujours allumée » (noire, au plus bas) : éteinte par Android, elle ne se
     * rallumerait plus au toucher, seulement par l'ordre « allumé » du cœur. Choix du 13 décembre : le toucher d'abord.
     */
    @Suppress("UNUSED_PARAMETER")
    fun garderAllume(pleinEcran: Boolean, voile: Boolean): Boolean = pleinEcran

    /** Maison éteinte : la tablette rallumée au toucher se revoile après 30 s sans toucher. */
    const val REVEILLE_MS = 30_000L

    /**
     * Faut-il remettre le voile ? Seulement quand la maison dort ([sommeil] : le cœur a dit « éteint » et pas encore
     * « allumé »). Voilée par le bouton « Éteindre l'écran », la tablette rallumée au toucher le reste.
     */
    fun revoiler(sommeil: Boolean, voile: Boolean, dernierToucherMs: Long, maintenantMs: Long): Boolean =
        sommeil && !voile && maintenantMs - dernierToucherMs >= REVEILLE_MS
}
