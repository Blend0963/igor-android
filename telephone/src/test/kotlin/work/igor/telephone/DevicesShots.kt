package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.AdminDevice
import work.igor.commun.AdminRole
import work.igor.commun.DeviceList
import work.igor.commun.DeviceStatus
import work.igor.commun.PairingCode
import work.igor.commun.Reported

/** « Appareils » (contrat § 8), made-up devices. */
class DevicesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 3000)))

    private val now = 1_800_000_000_000L
    private val me = "0123456789abcdef01234567"
    private val list = DeviceList(
        roles = listOf(AdminRole("telephone", true), AdminRole("tablette", false), AdminRole("autoradio", false)),
        devices = listOf(
            AdminDevice(me, "Téléphone", "telephone", "ABCD-EFGH-2345", DeviceStatus.Active, now - 86_400_000L * 30, now - 20_000, false,
                Reported(81, false, true, now - 60_000, null), listOf("sms", "appels", "minuteur")),
            AdminDevice("aaaaaaaaaaaaaaaaaaaaaaaa", "Tablette du salon", "tablette", "WXYZ-2345-QRST", DeviceStatus.Pending, now - 60_000, null, false, null, emptyList()),
            AdminDevice("bbbbbbbbbbbbbbbbbbbbbbbb", "Autoradio", "autoradio", "MNOP-6723-KLAB", DeviceStatus.Active, now - 86_400_000L * 3, now - 7_200_000, true,
                Reported(null, null, false, now - 7_200_000, null), emptyList()),
        ),
    )

    @Test fun liste() = paparazzi.snapshot { DevicesView(DevicesUi(lockSet = true, list = list, me = me, now = now), DevicesActions()) }

    @Test fun ajout() = paparazzi.snapshot {
        DevicesView(DevicesUi(lockSet = true, list = list, me = me, now = now, adding = true, name = "Tablette de la cuisine", role = "tablette"), DevicesActions())
    }

    @Test fun code() = paparazzi.snapshot {
        DevicesView(DevicesUi(lockSet = true, list = list, me = me, now = now, code = PairingCode("K7MPQ2XRT", now + 4 * 60_000 + 30_000),
            said = "Cet appareil ne peut pas se révoquer lui-même."), DevicesActions())
    }

    /** Un téléphone administrateur en attente : il se confirme depuis la page Appareils du site, pas d'ici. */
    @Test fun adminEnAttente() = paparazzi.snapshot {
        val pending = AdminDevice("cccccccccccccccccccccccc", "Second téléphone", "telephone", "QRST-2345-WXYZ", DeviceStatus.Pending, now - 60_000, null, false, null, emptyList())
        DevicesView(DevicesUi(lockSet = true, list = list.copy(devices = listOf(pending)), me = me, now = now), DevicesActions())
    }

    /** Sans verrou (il est un choix) : la liste est là ; un geste demande une confirmation à l'écran. */
    @Test fun sansVerrou() = paparazzi.snapshot { DevicesView(DevicesUi(lockSet = false, list = list, me = me, now = now), DevicesActions()) }
    @Test fun confirmation() = paparazzi.snapshot { ConfirmeGeste("Révoquer « Second téléphone » ?", {}, {}) }
}
