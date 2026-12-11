package work.igor.voiture.ecrans.route

import androidx.compose.ui.unit.dp
import work.igor.frise.HabillageFrise
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.BarreFluide
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.ToucherIgor

/** La frise et les vignettes (module `frise-ecrans`) sur l'autoradio : Barlow, cibles de 60 sur la planche, le toucher d'Igor, la barre fluide. */
internal val HABILLAGE_AUTORADIO = HabillageFrise(Barlow, CIBLE, ToucherIgor) { part, k, m -> BarreFluide(part, k, m, rayonPart = 2.dp) }
