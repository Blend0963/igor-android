package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.LockMode

/** The settings page (plan 5), long enough to show it whole. */
class SettingsShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 3400))

    private val phone = SettingsInfo(
        site = "igor.example", device = "Téléphone", role = "telephone", version = "0.0.0-local",
        lock = LockMode.Code, biometric = true,
        connection = true, connectionStatus = "Igor connecté",
        notifications = true, fullScreen = false, admin = false,
        tablet = false, home = false, followBrightness = true, brightness = null,
    )

    @Test fun telephone() = paparazzi.snapshot { SettingsView(phone, SettingsActions(onBoards = {}, onDisarm = {})) }

    @Test fun eteinte() = paparazzi.snapshot {
        SettingsView(phone.copy(connection = false, notifications = false, fullScreen = null, lock = LockMode.None), SettingsActions())
    }

    @Test fun tablette() = paparazzi.snapshot {
        SettingsView(
            phone.copy(device = "Tablette", role = "tablette", tablet = true, home = true, admin = true, fullScreen = true, brightness = 40, lock = LockMode.None),
            SettingsActions(),
        )
    }
}
