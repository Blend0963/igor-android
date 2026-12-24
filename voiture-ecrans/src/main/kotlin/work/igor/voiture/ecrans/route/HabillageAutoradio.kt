package work.igor.voiture.ecrans.route

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.frise.HabillageFrise
import work.igor.frise.PeauVignette
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.BarreFluide
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.ENCRE_OR
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.ToucherIgor
import work.igor.voiture.ecrans.contour
import work.igor.voiture.ecrans.or
import work.igor.voiture.ecrans.pleine
import work.igor.voiture.ecrans.touche

/** La frise et les vignettes (module `frise-ecrans`) sur l'autoradio : Barlow, cibles de 60 sur la planche, le toucher d'Igor, la barre fluide. */
internal val HABILLAGE_AUTORADIO = HabillageFrise(
    Barlow, CIBLE, ToucherIgor,
    // Croquis 201, « .verre » : la fiche posée au-dessus de la frise, son bouton d'or.
    PeauVignette(290.dp, { it.pleine(26.dp, SolidColor(Color(0xF52A2A2A)), Color(0x99000000), dy = 10.dp, flou = 26.dp).drawBehind { contour(Color(0x12FFFFFF), 26.dp.toPx()) }.clip(RoundedCornerShape(26.dp)) }, Modifier.padding(horizontal = 18.dp, vertical = 15.dp)) { nom, onClick ->
        Box(Modifier.fillMaxWidth().height(54.dp).or(27.dp).touche(nom, onClick = onClick), Alignment.Center) { Mot(nom, 16f, ENCRE_OR, FontWeight.Medium) }
    },
) { part, k, m -> BarreFluide(part, k, m, rayonPart = 2.dp) }
