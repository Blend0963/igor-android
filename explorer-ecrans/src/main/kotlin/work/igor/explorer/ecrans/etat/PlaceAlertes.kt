package work.igor.explorer.ecrans.etat

/**
 * La place des alertes du guidage (radar, péage, pause, parkings) sur le téléphone, à côté de la colonne des boutons de
 * la carte (Nord, 3D, position) posée au bord droit : les alertes s'arrêtent AVANT cette colonne, sur toutes les
 * largeurs d'écran, pour ne jamais passer dessous (retour du 22 déc. 2026). Mesures en dp.
 */
object PlaceAlertes {
    /** Un bouton de la carte, sa marge au bord droit de l'écran, et l'écart gardé entre une alerte et lui. */
    const val BOUTON = 50.0
    const val MARGE_BOUTONS = 12.0
    const val ECART = 8.0

    /** Le bord gauche de la colonne des boutons, sur un écran large de [largeur]. */
    fun gaucheDesBoutons(largeur: Double): Double = largeur - MARGE_BOUTONS - BOUTON

    /** Ce dont les alertes rentrent à droite, quand leur colonne s'arrête déjà à [margeColonne] du bord de l'écran. */
    fun retrait(margeColonne: Double): Double = (MARGE_BOUTONS + BOUTON + ECART - margeColonne).coerceAtLeast(0.0)

    /** Le bord droit des alertes, sur un écran large de [largeur] dont la colonne est à [margeColonne] des bords et large de [largeurMax] au plus. */
    fun droiteDesAlertes(largeur: Double, margeColonne: Double, largeurMax: Double = 520.0): Double =
        minOf(largeur - margeColonne, margeColonne + largeurMax) - retrait(margeColonne)
}
