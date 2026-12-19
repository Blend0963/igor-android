package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.LockMode
import work.igor.telephone.position.GpsRelay
import work.igor.telephone.position.LocationGrant
import work.igor.telephone.position.PositionSender
import work.igor.telephone.position.PositionSettingsView
import work.igor.telephone.position.RelaySettingsView

/** The settings page (plan 5), long enough to show it whole. */
class SettingsShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 3400)))

    private val phone = SettingsInfo(
        site = "igor.example", device = "Téléphone", role = "telephone", version = "0.0.0-local",
        lock = LockMode.Code, biometric = true,
        connection = true, connectionStatus = "Igor connecté",
        notifications = true, fullScreen = false, admin = false,
        tablet = false, home = false, followBrightness = true, brightness = null,
    )

    @Test fun telephone() = paparazzi.snapshot {
        SettingsView(phone, SettingsActions(onBoards = {}, onDisarm = {}), positionAndCar = {
            PositionAndCarSection(phone.role, phone.connection,
                position = { PositionSettingsView(true, LocationGrant.WhileOpen, PositionSender.Status.Waiting, {}, {}, {}) },
                relay = {})
        })
    }

    /** The car radio: the GPS relay, no phone's position, no tablet. */
    @Test fun autoradio() = paparazzi.snapshot {
        val car = phone.copy(device = "Autoradio", role = "autoradio")
        SettingsView(car, SettingsActions(), positionAndCar = {
            PositionAndCarSection(car.role, car.connection,
                position = {},
                relay = { RelaySettingsView(true, mockAppChosen = true, fineLocation = true, status = GpsRelay.Status.Waiting, onToggle = {}, onDeveloperOptions = {}, onAskLocation = {}) })
        })
    }

    @Test fun eteinte() = paparazzi.snapshot {
        SettingsView(phone.copy(connection = false, notifications = false, fullScreen = null, lock = LockMode.None), SettingsActions(), positionAndCar = {
            PositionAndCarSection("telephone", connection = false,
                position = { PositionSettingsView(false, LocationGrant.None, null, {}, {}, {}) },
                relay = {})
        })
    }

    @Test fun tablette() = paparazzi.snapshot {
        SettingsView(
            phone.copy(device = "Tablette", role = "tablette", tablet = true, home = true, admin = true, fullScreen = true, brightness = 40, lock = LockMode.None),
            SettingsActions(),
            // Neither section for the tablet.
            positionAndCar = { PositionAndCarSection("tablette", true, position = { PositionSettingsView(true, LocationGrant.Always, null, {}, {}, null) }, relay = {}) },
        )
    }

    /** La page de la tablette en tête (mur complet, L6) : pas encore l'écran d'accueil, le bouton qui y mène. */
    @Test fun tabletteAccueilAChoisir() = paparazzi.snapshot {
        SettingsView(
            phone.copy(device = "Tablette", role = "tablette", tablet = true, home = false, lock = LockMode.None, accueil = work.igor.commun.EtatAccueil.AUTRE),
            SettingsActions(),
        )
    }

    /** L'assistant du téléphone : pas prêt (réglages d'Android contradictoires), et le bouton qui rouvre le choix. */
    @Test fun assistantPasPret() = paparazzi.snapshot {
        SettingsView(phone.copy(assistant = DiagnosticAssistant.INCOHERENT, assistantReminder = true), SettingsActions())
    }
}
