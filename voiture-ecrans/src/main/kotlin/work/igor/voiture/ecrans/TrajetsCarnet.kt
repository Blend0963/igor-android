package work.igor.voiture.ecrans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.TimeZone
import kotlin.math.min
import kotlin.math.roundToInt
import work.igor.commun.explorer.Lecture
import work.igor.commun.voiture.TrajetVu
import work.igor.theme.ListeSansCouper
import work.igor.voiture.Trajet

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

    /** Sous les lieux : « 312 km · 3 h 05 », puis ce que le prix réunit (« péages 24,60 € · gazole ≈ 29,00 € ») quand les deux sont connus. */
    fun detail(t: TrajetVu): String = listOfNotNull(
        t.km?.let { "${Textes.nombre(it)} km" }, duree(t.fin - t.debut),
        if (t.totalEur != null && t.peagesEur != null && t.carburantEur != null) "péages ${if (t.peagesEstime) "≈ " else ""}${Textes.nombre(t.peagesEur, 2)} € · gazole ≈ ${Textes.nombre(t.carburantEur, 2)} €"
        else if (t.peagesEur != null) "péages" else if (t.carburantEur != null) "gazole" else null,
    ).joinToString(" · ")

    /** Le prix au bout de la ligne, et s'il est estimé (le gazole l'est toujours) : le total, sinon ce qu'on connaît ; vide sinon. */
    fun prix(t: TrajetVu): Pair<Boolean, String> {
        val p = t.peagesEur; val c = t.carburantEur
        val total = if (p != null && c != null) t.totalEur else null
        val montant = total ?: p ?: c ?: return false to ""
        return (total != null || p == null || t.peagesEstime) to "${Textes.nombre(montant, 2)} €"
    }

    /** « 3 h 05 », « 42 min ». */
    fun duree(ms: Long): String {
        val min = (ms.coerceAtLeast(0) / 60_000).toInt()
        return if (min >= 60) "${min / 60} h ${"%02d".format(min % 60)}" else "$min min"
    }
}

/** La liste (croquis 201) : le jour, les lieux, le prix, l'éco-conduite ; [lis] redemande la page au site à l'ouverture. */
@Composable
internal fun ListeTrajets(v: Vue, trajets: TrajetsCarnet?, lis: () -> Unit, modifier: Modifier) {
    LaunchedEffect(Unit) { lis() }
    val liste = trajets?.trajets.orEmpty()
    BoxWithConstraints(modifier.bosse().padding(horizontal = 26.dp, vertical = 8.dp)) {
        if (liste.isEmpty()) {
            Column(Modifier.align(Alignment.CenterStart)) {
                Mot(if (trajets == null) "Lecture des trajets…" else "Aucun trajet dans le carnet", 26f, poids = FontWeight.Light)
                trajets?.raison?.let { Mot("Raison : $it", 17f, Tons.or, modifier = Modifier.padding(top = 6.dp)) }
                Mot("Chaque trajet de la voiture y entre, avec le tracé et les péages quand le téléphone était là.", 17f, Tons.gris, modifier = Modifier.padding(top = 8.dp), lignes = 2)
            }
            return@BoxWithConstraints
        }
        // Quatre lignes de 56 réparties sur la hauteur (« space-evenly ») ; au-delà, la liste défile au même pas.
        val vide = (maxHeight - 56.dp * 4) / 5
        ListeSansCouper(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(liste, key = { _, t -> t.id }) { i, t ->
                Row(Modifier.padding(top = vide).fillMaxWidth().height(56.dp).filetHaut(i == 0), Arrangement.spacedBy(22.dp), Alignment.CenterVertically) {
                    Mot(LignesTrajets.quand(t, v.zone), 17f, Tons.gris, modifier = Modifier.width(130.dp))
                    Column(Modifier.weight(1f)) {
                        Mot(LignesTrajets.lieux(t), 22f)
                        Mot(LignesTrajets.detail(t), 17f, Tons.gris)
                    }
                    LignesTrajets.prix(t).let { (environ, prix) ->
                        Row(Modifier.width(130.dp), Arrangement.End, Alignment.CenterVertically) {
                            if (environ) Mot("≈ ", 17f, Tons.gris)
                            Chiffre(prix, 26, interligne = 1.185f, tabulaire = false)
                        }
                    }
                    val eco = t.eco?.takeIf { it.isFinite() }?.roundToInt()
                    Mot(eco?.let { "éco $it" }.orEmpty(), 17f, if ((eco ?: 0) > 80) Tons.vert else Tons.or, modifier = Modifier.width(110.dp).wrapContentWidth(Alignment.End))
                }
            }
        }
        // Une copie d'avant : dit en petit, dans le coin.
        if (trajets?.raison != null) Mot("Copie d'avant · ${trajets.raison}", 14f, Tons.or, modifier = Modifier.align(Alignment.TopStart).padding(top = 6.dp))
        else if (trajets != null) Mot("lus ${Textes.ilYA(trajets.a, v.maintenant)}", 14f, Tons.gris, modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp))
    }
}
