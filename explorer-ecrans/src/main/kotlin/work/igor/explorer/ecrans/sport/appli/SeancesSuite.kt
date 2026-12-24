package work.igor.explorer.ecrans.sport.appli

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.montre.DetectionSite
import work.igor.commun.sport.LigneSeance
import work.igor.commun.sport.SemaineSport
import work.igor.connect.contrat.Activites
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/*
 * Ce que l'onglet Sport de l'application Igor montrait dans sa liste, repris dans les Séances d'Igor Sport (demande du
 * 20 décembre 2026) : la semaine en cours, « Plus anciennes › », « Détecté par la montre ».
 */




/**
 * « Détecté par la montre » : ce qu'elle a remarqué seule, sans séance lancée. Plus discret que les séances, et on ne
 * l'ouvre pas (ni tracé ni fichier).
 */
@Composable
internal fun DetecteParLaMontre(l: List<DetectionSite>, zone: ZoneId, max: Int = 12) {
    if (l.isEmpty()) return
    val recentes = l.sortedByDescending { it.debut }
    Section("Détecté par la montre")
    TexteCourant("Remarqué par la montre seule, sans séance lancée.", TeintesAppli.sourd, 13.sp)
    for (x in recentes.take(max)) {
        val t = Activites.type(x.type)
        val jour = Instant.ofEpochMilli(x.debut).atZone(zone).let {
            "${it.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.FRANCE)} ${it.dayOfMonth} · %02d:%02d".format(it.hour, it.minute)
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TexteSport(t.nom.uppercase(), TeintesAppli.pale, 15.sp, Modifier.weight(1f), lignes = 1)
            TexteCourant("${x.dureeS / 60} min · $jour", TeintesAppli.sourd, 13.sp)
        }
    }
    if (recentes.size > max) TexteCourant("et ${recentes.size - max} de plus", TeintesAppli.sourd, 13.sp, Modifier.padding(top = 4.dp))
}
