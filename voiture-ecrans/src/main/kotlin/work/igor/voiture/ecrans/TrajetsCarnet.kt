package work.igor.voiture.ecrans

import work.igor.theme.ListeSansCouper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.commun.voiture.TrajetVu
import java.util.TimeZone
import kotlin.math.roundToInt

/*
 * L'onglet « Trajets » du carnet (croquis 147, C) : les derniers trajets tels que le site les rend
 * (`GET /site/app/voiture/trajets`), la part de l'autoradio et celle du téléphone réunies. Lecture seule : on n'efface
 * un trajet que depuis le téléphone. Gardés en mémoire seulement, relus à chaque ouverture de l'onglet.
 */

/** La page lue sur le site ([a] : son heure) ; [raison] : pourquoi la dernière lecture a échoué, null si elle a réussi. */
data class TrajetsCarnet(val a: Long, val trajets: List<TrajetVu>, val raison: String? = null)

/** Les lignes d'un trajet, à la française. */
object LignesTrajets {
    /** « 19/12 · 09:00 ». */
    fun quand(t: TrajetVu, zone: TimeZone): String = "${Textes.jour(t.debut, zone)} · ${Textes.heure(t.debut, zone)}"

    /** « Maison → Lyon » ; sans lieu : « Trajet ». */
    fun lieux(t: TrajetVu): String = listOfNotNull(t.depart, t.arrivee).joinToString(" → ").ifEmpty { "Trajet" }

    /** « 312 km · 3 h 05 · éco 84 ». */
    fun chiffres(t: TrajetVu): String = listOfNotNull(
        t.km?.let { "${Textes.nombre(it)} km" },
        duree(t.fin - t.debut),
        t.eco?.takeIf { it.isFinite() }?.let { "éco ${it.roundToInt()}" },
    ).joinToString(" · ")

    /** « Péages 24,60 € · gazole ≈ 29,00 € · total ≈ 53,60 € » ; null : aucun montant connu. */
    fun argent(t: TrajetVu): String? {
        val p = t.peagesEur?.let { "Péages ${if (t.peagesEstime) "≈ " else ""}${Textes.nombre(it, 2)} €" }
        val c = t.carburantEur?.let { "gazole ≈ ${Textes.nombre(it, 2)} €" }
        val total = if (p != null && c != null) t.totalEur?.let { "total ≈ ${Textes.nombre(it, 2)} €" } else null
        return listOfNotNull(p, c, total).joinToString(" · ").ifEmpty { null }
    }

    /** « 3 h 05 », « 42 min ». */
    fun duree(ms: Long): String {
        val min = (ms.coerceAtLeast(0) / 60_000).toInt()
        return if (min >= 60) "${min / 60} h ${"%02d".format(min % 60)}" else "$min min"
    }
}

/** La liste, dans la carte de gauche du carnet ; [lis] redemande la page au site à l'ouverture. */
@Composable
internal fun ListeTrajets(v: Vue, trajets: TrajetsCarnet?, lis: () -> Unit, modifier: Modifier) {
    LaunchedEffect(Unit) { lis() }
    Carte(modifier) {
        Titre("Derniers trajets", trajets?.takeIf { it.trajets.isNotEmpty() }?.let { "lus ${Textes.ilYA(it.a, v.maintenant)}" }.orEmpty())
        val liste = trajets?.trajets.orEmpty()
        if (liste.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                Column {
                    Texte(if (trajets == null) "Lecture des trajets…" else "Aucun trajet dans le carnet", 22, poids = FontWeight.Light)
                    trajets?.raison?.let { Texte("Raison : $it", 16, Couleurs.ambre, modifier = Modifier.padding(top = 6.dp)) }
                    Texte("Chaque trajet de la voiture y entre, avec le tracé et les péages quand le téléphone était là.", 15, Couleurs.pale, modifier = Modifier.padding(top = 8.dp))
                }
            }
            return@Carte
        }
        trajets?.raison?.let { Texte("Copie d'avant · $it", 14, Couleurs.ambre, lignes = 1) }
        ListeSansCouper(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(liste, key = { _, t -> t.id }) { i, t ->
                if (i > 0) Filet()
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Texte(LignesTrajets.quand(t, v.zone), 14, Couleurs.sourd, lignes = 1, modifier = Modifier.padding(end = 10.dp))
                            Texte(LignesTrajets.lieux(t), 17, poids = FontWeight.Medium, lignes = 1)
                        }
                        Texte(LignesTrajets.chiffres(t), 15, Couleurs.pale, lignes = 1)
                        LignesTrajets.argent(t)?.let { Texte(it, 15, Couleurs.vert, lignes = 1) }
                    }
                }
            }
        }
    }
}
