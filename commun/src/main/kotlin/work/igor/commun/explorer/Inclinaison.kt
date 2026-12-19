package work.igor.commun.explorer

/**
 * La vue 2D ou 3D qui suit le zoom, comme la carte du site (gps-layers-igor-warnings.js : pitchLaw ; igor-gps-card.js :
 * pitchHold) : vue de haut, la carte est à plat ; en s'approchant, elle se penche d'elle-même, sans saut
 * (de [ZOOM_PLAT] à [ZOOM_PENCHE], adoucie).
 *
 * Ce que l'utilisateur règle lui-même est tenu ([tenue]) :
 * - il remet la carte à plat (le bouton, ou deux doigts) ou la penche à sa façon (deux doigts) : cette inclinaison
 *   reste, en zoomant comme en dézoomant, jusqu'à ce qu'il dézoome assez pour que la loi soit à plat ([zoom]) ; elle
 *   est alors lâchée, et en rezoomant la carte se penche de nouveau seule (le réarmement) ;
 * - le bouton 3D a toujours le dernier mot : il lâche ce qui était tenu ; si la loi est encore à plat à ce zoom
 *   (vue de haut), la carte est penchée quand même, et le reste jusqu'à ce que la loi l'ait rejointe en zoomant.
 *
 * Sans Android ni moteur : la carte lui dit ce qui arrive et applique l'inclinaison rendue.
 */
class Inclinaison(
    /** L'inclinaison de près, en degrés (l'application : 60 ; le site : 45, ou 50 sur Mapbox). */
    val base: Double = 60.0,
) {
    /** L'inclinaison tenue par l'utilisateur (degrés), ou null : la loi du zoom. */
    var tenue: Double? = null
        private set
    /** Tenue par le bouton 3D au-dessus de la loi : lâchée quand la loi l'a rejointe, pas en dézoomant. */
    private var forcee = false

    /** La loi du site : 0 sous [ZOOM_PLAT], [base] au-dessus de [ZOOM_PENCHE], adoucie entre les deux (smoothstep). */
    fun loi(zoom: Double): Double {
        val t = ((zoom - ZOOM_PLAT) / (ZOOM_PENCHE - ZOOM_PLAT)).coerceIn(0.0, 1.0)
        return base * t * t * (3 - 2 * t)
    }

    /** L'inclinaison que la carte doit avoir à ce zoom, sans rien changer. */
    fun voulue(zoom: Double): Double = tenue ?: loi(zoom)

    /** Le zoom a changé (par le doigt ou non) : lâche ce qui doit l'être, et rend l'inclinaison à prendre. */
    fun zoom(zoom: Double): Double {
        val t = tenue
        if (t != null) {
            val l = loi(zoom)
            if (forcee) { if (l >= t - PLAT) lache() }
            else if (l < PLAT) lache()
        }
        return voulue(zoom)
    }

    /** L'utilisateur a penché (ou remis à plat) la carte lui-même, à deux doigts : cette inclinaison est tenue. */
    fun geste(inclinaison: Double, zoom: Double): Double {
        tenue = inclinaison.coerceIn(0.0, MAX)
        forcee = false
        return voulue(zoom)
    }

    /** Le bouton : 2D (tenue à plat jusqu'au réarmement) ou 3D (toujours le dernier mot). */
    fun bouton(en3d: Boolean, zoom: Double): Double {
        if (!en3d) { tenue = 0.0; forcee = false }
        else if (loi(zoom) >= EN_3D) lache()
        else { tenue = base; forcee = true }
        return voulue(zoom)
    }

    /**
     * Le mode Sport (croquis 148) : la carte tenue à [penchee] degrés à tout zoom (plus que la loi : jamais lâchée en
     * zoomant ni en dézoomant ; un geste ou le bouton la reprennent) ; la Ville lâche tout et rend la loi du zoom.
     */
    fun sport(oui: Boolean, zoom: Double, penchee: Double = ModeSport.INCLINAISON): Double {
        if (oui) { tenue = penchee.coerceIn(0.0, MAX); forcee = true } else lache()
        return voulue(zoom)
    }

    private fun lache() { tenue = null; forcee = false }

    companion object {
        /** Le site : `(z - 10.5) / 3.5`. */
        const val ZOOM_PLAT = 10.5
        const val ZOOM_PENCHE = 14.0
        /** Sous ce demi-degré, la loi est « à plat » : ce qui était tenu est lâché (le site : `< 0.5`). */
        const val PLAT = 0.5
        /** Au-delà, l'écran dit « 3D » (le bouton). */
        const val EN_3D = 5.0
        const val MAX = 85.0
        /** La carte ne corrige pas un écart plus petit (le site : 0,3° pendant le geste). */
        const val ECART = 0.3

        fun en3d(inclinaison: Double): Boolean = inclinaison >= EN_3D
    }
}
