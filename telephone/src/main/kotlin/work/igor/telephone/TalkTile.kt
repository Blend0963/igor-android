package work.igor.telephone

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService

/** The quick settings tile « Igor »: one touch opens the panel over what is open. */
class TalkTile : TileService() {
    override fun onClick() {
        // Locked, the phone is unlocked first: nobody talks to Igor from a locked phone.
        if (isLocked) unlockAndRun { open() } else open()
    }

    private fun open() {
        val intent = Intent(this, AskActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            // Before Android 14, the Intent form is the only one (the PendingIntent form does not exist there).
            @Suppress("DEPRECATION") @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated") startActivityAndCollapse(intent)
        }
    }
}
