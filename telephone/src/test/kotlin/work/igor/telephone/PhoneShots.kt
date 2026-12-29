package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Capability
import work.igor.commun.Trigger
import work.igor.telephone.actions.AbilitiesActions
import work.igor.telephone.actions.AbilitiesInfo
import work.igor.telephone.actions.AbilitiesView
import work.igor.telephone.actions.AbilityRow
import work.igor.telephone.actions.IgnoredAppsChooser
import work.igor.telephone.actions.IgnoredRow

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
