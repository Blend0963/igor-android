package work.igor.voiture.ecrans

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow
import work.igor.voiture.EtatVoiture

/*
 * PROVISOIRE (socle A0) : le point de branchement des écrans de l'autoradio (plan 7, lot A5). L'application appelle
 * déjà `HoteAutoradio(portes)` (MainActivity) dès que `Autoradio.portes` rend autre chose que null ; le lot A5, qui
 * possède tout ce module, remplace ce fichier : il garde les deux noms `PortesAutoradio` et `HoteAutoradio`, et donne
 * leur vraie forme aux types provisoires d'ici (`EtatLien`, `CarnetVu`, `TelephoneVu`, `ReglagesVus`, `GesteAutoradio`).
 */

/** Le lien avec le site, vu des écrans. Provisoire. */
enum class EtatLien { EnDirect, HorsLigne, NonAppaire }

/** Le carnet tel que les écrans le montrent (copie datée). Provisoire : forme au lot A5. */
class CarnetVu

/** Le téléphone du propriétaire, vu de l'autoradio. Provisoire : forme au lot A5. */
class TelephoneVu

/** Les réglages que les écrans lisent et changent. Provisoire : forme au lot A5. */
class ReglagesVus

/** Liste fermée des gestes : effacer, relire, rescanner, choisir l'adaptateur, geste du carnet, ouvrir une application… Provisoire. */
sealed interface GesteAutoradio

/** Tout ce que les écrans demandent au reste : ils ne voient ni Bluetooth ni réseau. */
interface PortesAutoradio {
    val voiture: StateFlow<EtatVoiture>
    val lien: StateFlow<EtatLien>
    val carnet: StateFlow<CarnetVu?>
    val telephone: StateFlow<TelephoneVu?>
    val meteo: StateFlow<String?>
    val reglages: ReglagesVus
    fun geste(g: GesteAutoradio)
    /** Le panneau de la voix, fourni par l'application. */
    @Composable fun Parler(onFerme: () -> Unit)
}

/** Les onglets, les réglages à deux colonnes, « Plus ». Provisoire : rien n'est dessiné avant le lot A5. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun HoteAutoradio(portes: PortesAutoradio) {
}
