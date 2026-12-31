package work.igor.telephone.voiture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Rule
import org.junit.Test
import work.igor.commun.voiture.MoisDepenses
import work.igor.commun.voiture.Peage
import work.igor.commun.voiture.SansPeage
import work.igor.commun.voiture.TrajetVu
import work.igor.telephone.coeur.EnteteCoeur
import work.igor.theme.fondIgor

/** « Dépenses de route » (croquis 244, C et D) ; données inventées. */
class DepensesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))
    private val zone = ZoneId.of("Europe/Paris")
    private val t = ZonedDateTime.of(2026, 12, 31, 17, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val h = 3_600_000L
    private fun trajet(a: Long, km: Double, de: String?, vers: String?, peages: Double?, gazole: Double?) = TrajetVu("t$a", a, a + 2 * h + 14 * 60_000, km, de, vers, peages, true, gazole?.div(1.686), gazole, 84.0, true)
    private val hier = trajet(t - 24 * h, 212.0, "Belle-Rive", "Val-Songe", 18.7, 13.15).copy(peages = listOf(Peage("Belle-Rive Nord", 6.3, t - 24 * h, true), Peage("Val-Songe", 12.4, t - 23 * h)))

    @Test fun depensesMois() = paparazzi.snapshot {
        Column(Modifier.fillMaxSize().fondIgor().padding(vertical = 40.dp), Arrangement.spacedBy(14.dp)) {
            EnteteCoeur("Dépenses de route", {})
            Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp)) {
                CarteMois(listOf(MoisDepenses("2026-08", 96.0, 142.0), MoisDepenses("2026-09", 0.0, 121.0), MoisDepenses("2026-10", 42.0, 133.0), MoisDepenses("2026-11", 24.0, 0.0), MoisDepenses("2026-12", 61.2, 127.22)))
                LigneTrajet(hier, t, zone) {}
                LigneTrajet(trajet(t - 72 * h, 209.0, "Val-Songe", "Belle-Rive du Lac et des Tilleuls", 18.7, 13.4), t, zone) {}
                LigneTrajet(trajet(t - 96 * h, 34.0, "Val-Songe", "Val-Songe", null, 3.05), t, zone) {}
            }
        }
    }
    @Test fun depensesTrajet() = paparazzi.snapshot {
        Column(Modifier.fillMaxSize().fondIgor().padding(horizontal = 16.dp, vertical = 60.dp)) { DetailDepenses(hier, SansPeage(171 * 60_000L, 16.9), t, zone) }
    }
}
