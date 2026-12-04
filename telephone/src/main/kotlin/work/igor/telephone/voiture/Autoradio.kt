package work.igor.telephone.voiture

import android.content.Context
import work.igor.commun.DeviceOrder
import work.igor.voiture.ecrans.PortesAutoradio

/*
 * L'autoradio dans l'application (plan 7, § 5) : ce fichier est à l'assembleur. Le socle (A0) y pose les deux points
 * de branchement, déjà appelés par MainActivity et Orders ; tant qu'ils ne font rien, l'autoradio garde son tableau.
 *
 * À l'assemblage : le vrai `PortesAutoradio` (`Voiture.etat` du lot A3, `ClientVoiture` et `CarnetGarde` du lot A2,
 * `ArbitreGps` et `PositionFictive` du lot A4, `PhoneLink`, `AskPanel`, le lanceur d'applications), et
 * `Voiture.porte = { Site.client(ctx)?.porte() }`.
 */
object Autoradio {
    /** Ce que les écrans de l'autoradio demandent au reste ; null : les écrans ne sont pas encore là, le tableau reste. */
    @Suppress("UNUSED_PARAMETER")
    fun portes(ctx: Context): PortesAutoradio? = null

    /** L'ordre `obd` du site (« effacer », « relire »), reçu par la connexion permanente : remis à `Voiture.ordre` à l'assemblage. */
    @Suppress("UNUSED_PARAMETER")
    fun ordre(ctx: Context, o: DeviceOrder.Obd) {
    }
}
