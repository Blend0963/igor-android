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

/** « Cette semaine » : km, temps, D+ et les km de chaque jour, du lundi au dimanche (aujourd'hui en orange). */
@Composable
internal fun PanneauSemaine(s: SemaineSport, aujourdhui: Int, modifier: Modifier = Modifier) {
    Panneau(modifier.fillMaxWidth()) {
        Column {
            work.igor.explorer.ecrans.sport.Etiquette("CETTE SEMAINE")
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    TexteSport(LigneSeance.nombre(s.km), TeintesAppli.or, 34.sp)
                    TexteSport(" KM", TeintesAppli.texte, 16.sp, Modifier.padding(bottom = 5.dp))
                }
                TexteSport(LigneSeance.duree(s.dureeS), TeintesAppli.texte, 26.sp, Modifier.padding(bottom = 2.dp))
                if (s.dPlus >= 1) TexteSport("+${LigneSeance.milliers(s.dPlus.toInt())} M", TeintesAppli.menthe, 22.sp, Modifier.padding(bottom = 3.dp))
            }
            BarresSemaine(s.kmParJour, aujourdhui, Modifier.fillMaxWidth().height(46.dp).padding(top = 8.dp))
            Row(Modifier.fillMaxWidth()) {
                for ((i, j) in listOf("L", "M", "M", "J", "V", "S", "D").withIndex())
                    TexteSport(j, if (i == aujourdhui) TeintesAppli.orange else TeintesAppli.sourd, 12.sp, Modifier.weight(1f).padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun BarresSemaine(km: List<Double>, aujourdhui: Int, modifier: Modifier) {
    Canvas(modifier) {
        val max = km.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        val pas = size.width / 7
        val l = pas * 0.55f
        km.forEachIndexed { i, v ->
            val h = if (v <= 0) 3.dp.toPx() else (size.height * (v / max)).toFloat().coerceAtLeast(4.dp.toPx())
            val c = when { v <= 0 -> TeintesAppli.trait; i == aujourdhui -> TeintesAppli.orange; else -> TeintesAppli.or }
            drawRoundRect(c, Offset(i * pas, size.height - h), Size(l, h), CornerRadius(3.dp.toPx()))
        }
    }
}

/** « Plus anciennes › » : la suite de la liste (le cœur la donne par pages). */
@Composable
internal fun PlusAnciennes(onClick: () -> Unit) {
    TexteSport("PLUS ANCIENNES ›", TeintesAppli.orange, 17.sp,
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp))
}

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
