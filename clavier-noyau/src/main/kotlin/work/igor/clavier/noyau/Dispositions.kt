package work.igor.clavier.noyau

/*
 * Croquis 73 — les dispositions, selon l'appareil et les réglages. Choix de l'utilisateur (6 décembre) :
 *  - Autoradio : A (pleine largeur) par défaut, B (compacte, colonne « Igor propose ») en réglage.
 *  - Pixel Fold ouvert : a (coupé en deux) par défaut, b (pleine largeur) et c (flottant) au choix ; mode table (d)
 *    automatique quand la posture est détectable (sinon réglage manuel).
 *  - Fold fermé / téléphone : le clavier classique.
 * Tout est pur : la vue Compose lit [disposition] et dessine. La posture (pliage) vient de l'appareil (Jetpack
 * WindowManager) ; ici, on la reçoit déjà calculée.
 */

/** La forme de l'appareil où le clavier s'ouvre. */
enum class Gabarit { Autoradio, Telephone, FoldFerme, FoldOuvert }

/** La posture du pliage, lue par l'appareil (null si inconnue : alors on s'en tient au réglage). */
enum class Posture { Plat, DemiPlie }

/** Pour l'autoradio. */
enum class DispoAutoradio { A, B }

/** Pour le Pixel Fold ouvert. */
enum class DispoFold { CoupeEnDeux, PleineLargeur, Flottant, Table }

/** Le réglage choisi par l'utilisateur, gardé par l'application (valeurs par défaut = les choix du 6 décembre). */
data class ReglagesClavier(
    val autoradio: DispoAutoradio = DispoAutoradio.A,
    val fold: DispoFold = DispoFold.CoupeEnDeux,
    val modeTableAuto: Boolean = true,
    val ligneChiffres: Boolean = false,
    val sonTouche: Boolean = false,
    val nuit: Boolean = false,
)

/** Ce que la vue doit dessiner, une fois l'appareil, la posture et les réglages connus. */
sealed interface Disposition {
    data object AutoradioA : Disposition
    data object AutoradioB : Disposition
    data object Telephone : Disposition
    data object FoldCoupe : Disposition
    data object FoldPleineLargeur : Disposition
    data object FoldFlottant : Disposition
    data object FoldTable : Disposition
}

object Dispositions {
    /**
     * La disposition à dessiner. Le mode table (d) ne s'impose que si la posture est détectable (demi-plié) ET que
     * le réglage « mode table automatique » est actif ; sinon on garde le choix de l'utilisateur. Un Fold replié ou
     * un gabarit inconnu retombe sur le clavier du téléphone.
     */
    fun choisir(gabarit: Gabarit, reglages: ReglagesClavier, posture: Posture? = null): Disposition = when (gabarit) {
        Gabarit.Autoradio -> if (reglages.autoradio == DispoAutoradio.A) Disposition.AutoradioA else Disposition.AutoradioB
        Gabarit.Telephone, Gabarit.FoldFerme -> Disposition.Telephone
        Gabarit.FoldOuvert -> {
            if (reglages.modeTableAuto && posture == Posture.DemiPlie) Disposition.FoldTable
            else when (reglages.fold) {
                DispoFold.CoupeEnDeux -> Disposition.FoldCoupe
                DispoFold.PleineLargeur -> Disposition.FoldPleineLargeur
                DispoFold.Flottant -> Disposition.FoldFlottant
                DispoFold.Table -> Disposition.FoldTable
            }
        }
    }

    /** Sur l'autoradio, la colonne « Igor propose » (B) reste visible en permanence ; en A, les mots sont au-dessus des touches. */
    fun colonneIgorVisible(d: Disposition): Boolean = d == Disposition.AutoradioB
}
