package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.CallInfo
import work.igor.commun.CallKind
import work.igor.commun.CallLogEntry
import work.igor.commun.CallStatus
import work.igor.commun.Capability
import work.igor.commun.Contact
import work.igor.commun.ContactNumber
import work.igor.commun.MediaInfo
import work.igor.commun.Trigger
import work.igor.telephone.actions.AbilitiesActions
import work.igor.telephone.actions.AbilitiesInfo
import work.igor.telephone.actions.AbilitiesView
import work.igor.telephone.actions.AbilityRow
import work.igor.telephone.actions.IgnoredAppsChooser
import work.igor.telephone.actions.IgnoredRow
import work.igor.telephone.actions.CarPhoneActions
import work.igor.telephone.actions.CarPhoneUi
import work.igor.telephone.actions.CarPhoneView

/** « Ce qu'Igor peut faire sur ce téléphone » (téléphone seulement), long pour la montrer entière. */
class AbilitiesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 5400)))

    private val off = AbilitiesInfo(
        rows = Capability.entries.map { AbilityRow(it, on = false, granted = false) },
        triggers = Trigger.entries.associateWith { false }, carName = null, homeSsid = null, connection = true,
    )

    /** Tout éteint, au départ. */
    @Test fun eteintes() = paparazzi.snapshot { AbilitiesView(off, AbilitiesActions()) }

    /** Quelques capacités allumées, une sans sa permission ; la voiture et le Wi-Fi choisis. */
    @Test fun allumees() = paparazzi.snapshot {
        AbilitiesView(off.copy(
            rows = Capability.entries.map {
                when (it) {
                    Capability.Contacts, Capability.Calls, Capability.Timer, Capability.Remote -> AbilityRow(it, on = true, granted = true)
                    Capability.Notifications -> AbilityRow(it, on = true, granted = false)
                    else -> AbilityRow(it, on = false, granted = false)
                }
            },
            triggers = mapOf(Trigger.Car to true, Trigger.Charger to true, Trigger.HomeWifi to false, Trigger.Home to true),
            carName = "Voiture", carAddress = "00:11:22:33:44:55", homeSsid = "Maison", connection = false,
        ), AbilitiesActions())
    }

    /** Les notifications allumées et permises : le lien vers les applications ignorées, avec leur nombre. */
    @Test fun notificationsAllumees() = paparazzi.snapshot {
        AbilitiesView(off.copy(rows = Capability.entries.map { AbilityRow(it, on = it == Capability.Notifications, granted = it == Capability.Notifications) }, ignoredCount = 5), AbilitiesActions())
    }

    /** Le socle : les trajets en voiture allumés, la position pas encore permise, l'affichage par-dessus à accorder. */
    @Test fun socle() = paparazzi.snapshot {
        AbilitiesView(off.copy(triggers = Trigger.entries.associateWith { it == Trigger.Car }, carName = "Voiture", carAddress = "00:11:22:33:44:55", dockTrips = true), AbilitiesActions())
    }

    /** La montée en voiture : Igor Liaison prête, son dernier essai (le réglage est allumé au départ). */
    @Test fun monteeLiaisonPrete() = paparazzi.snapshot {
        AbilitiesView(off.copy(carName = "Voiture", carAddress = "00:11:22:33:44:55", liaison = work.igor.telephone.socle.Liaison.Etat.Prete,
            liaisonDernier = work.igor.commun.liaison.LiaisonContrat.resume(work.igor.commun.liaison.OrdreLiaison.Connecte, work.igor.commun.liaison.ResultatLiaison.Ok)), AbilitiesActions())
    }

    /** La montée en voiture sans Igor Liaison ni appareil choisi : ce qu'il manque. */
    @Test fun monteeSansLiaison() = paparazzi.snapshot { AbilitiesView(off.copy(liaison = work.igor.telephone.socle.Liaison.Etat.Absente), AbilitiesActions()) }

    /** Les messages lus dans la voiture : l'état de l'écouteur dit, l'interrupteur allumé, la télécommande encore éteinte. */
    @Test fun messagesVoiture() = paparazzi.snapshot {
        AbilitiesView(off.copy(
            rows = Capability.entries.map { AbilityRow(it, on = it == Capability.Notifications, granted = it == Capability.Notifications) },
            carMessages = true, listener = work.igor.commun.EtatEcouteur.phrase(voulue = true, accordee = true, branche = true, gardees = 2),
        ), AbilitiesActions())
    }

    /** La télécommande allumée sans le déclencheur « voiture » : l'écran dit qu'il le faut aussi. */
    @Test fun telecommandeSansVoiture() = paparazzi.snapshot {
        AbilitiesView(off.copy(rows = Capability.entries.map { AbilityRow(it, on = it == Capability.Remote, granted = it == Capability.Remote) }), AbilitiesActions())
    }
}

/** Le choix des applications ignorées : celles de départ cochées, puis les autres. */
class IgnoredAppsShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    @Test fun choix() = paparazzi.snapshot {
        IgnoredAppsChooser(listOf(
            IgnoredRow("io.homeassistant.companion.android", "Home Assistant", true),
            IgnoredRow("android", "Système Android", true),
            IgnoredRow("com.android.systemui", "Interface du système", true),
            IgnoredRow("com.android.vpndialogs", "VPN (Android)", true),
            IgnoredRow("io.homeassistant.companion.android.minimal", "Home Assistant (minimal)", true),
            IgnoredRow("org.thoughtcrime.securesms", "Signal", false),
            IgnoredRow("com.example.courrier", "Courrier", false),
            IgnoredRow("com.example.agenda", "Agenda", false),
        ), onToggle = {}, onClose = {})
    }
}

/** A car radio, landscape: 1024×600 at 160 dpi. */
private val RADIO_1024 = DeviceConfig.NEXUS_7.copy(
    screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
)
/** A car radio, landscape: 1280×720 at 240 dpi (853×480 dp, the tighter case). */
private val RADIO_1280 = DeviceConfig.NEXUS_7.copy(
    screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
)

private object CarSample {
    val recent = listOf(
        CallLogEntry("0612345678", "Paul", CallKind.Missed, 1_764_740_000_000, 0),
        CallLogEntry("0698765432", "Marie", CallKind.Incoming, 1_764_730_000_000, 312),
        CallLogEntry("0145000000", null, CallKind.Outgoing, 1_764_720_000_000, 45),
        CallLogEntry("0611111111", "Garage", CallKind.Incoming, 1_764_700_000_000, 60),
    )
    val media = MediaInfo("Musique", "Un titre assez long pour voir la coupe", "Un artiste", true)
    val ringing = CarPhoneUi(call = CallInfo(CallStatus.Ringing, "0612345678", "Paul"), media = media, recent = recent)
    val search = CarPhoneUi(call = CallInfo(CallStatus.None, null, null), media = media.copy(playing = false), query = "Pa",
        contacts = listOf(Contact("Paul", listOf(ContactNumber("06 12 34 56 78", "mobile"), ContactNumber("01 45 00 00 00", "travail"))), Contact("Pascale", listOf(ContactNumber("06 98 76 54 32", "mobile")))))
    val confirm = search.copy(confirm = "Paul" to "06 12 34 56 78")
    /** Le site refuse : le téléphone n'est pas dans la voiture (dit tel quel, discrètement). */
    val away = search.copy(message = "Le téléphone n'est pas dans la voiture.", quiet = true)
    val inCall = CarPhoneUi(call = CallInfo(CallStatus.InCall, "0698765432", "Marie"), media = MediaInfo(null, null, null, false), recent = recent)
}

class CarPhone1024Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(RADIO_1024))
    @Test fun appelEntrant() = paparazzi.snapshot { CarPhoneView(CarSample.ringing, CarPhoneActions()) }
    @Test fun recherche() = paparazzi.snapshot { CarPhoneView(CarSample.search, CarPhoneActions()) }
    @Test fun confirmation() = paparazzi.snapshot { CarPhoneView(CarSample.confirm, CarPhoneActions()) }
}

class CarPhone1280Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(RADIO_1280))
    @Test fun appelEntrant() = paparazzi.snapshot { CarPhoneView(CarSample.ringing, CarPhoneActions()) }
    @Test fun enCommunication() = paparazzi.snapshot { CarPhoneView(CarSample.inCall, CarPhoneActions()) }
    @Test fun horsVoiture() = paparazzi.snapshot { CarPhoneView(CarSample.away, CarPhoneActions()) }
    @Test fun confirmation() = paparazzi.snapshot { CarPhoneView(CarSample.confirm, CarPhoneActions()) }
}
