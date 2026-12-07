// Igor Connect (AGPL-3.0, voir LICENSE) : Android prévient quand la montre appairée revient à portée (Android 12+).
// Comme GBCompanionDeviceService de Gadgetbridge (commit 87c7c32) : seul le système s'y lie
// (BIND_COMPANION_DEVICE_SERVICE) ; on réveille le Pilote et on remet Connect au premier plan.
package work.igor.connect

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import android.os.Build

class PresenceService : CompanionDeviceService() {
    private fun revenue() {
        val c = Connect.de(this)
        if (!c.appairage.appairee.value) return
        ConnectService.tenir(this, c.journal)
        c.pilote.montreRevenue()
    }

    @Deprecated("Android 12")
    override fun onDeviceAppeared(address: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) revenue()
    }

    @Deprecated("Android 12")
    override fun onDeviceDisappeared(address: String) = Unit

    @Deprecated("Android 13 à 15")
    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.TIRAMISU until Build.VERSION_CODES.BAKLAVA) revenue()
    }

    @Deprecated("Android 13 à 15")
    override fun onDeviceDisappeared(associationInfo: AssociationInfo) = Unit

    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        if (event.event == DevicePresenceEvent.EVENT_BLE_APPEARED || event.event == DevicePresenceEvent.EVENT_BT_CONNECTED) {
            revenue()
        }
    }
}
