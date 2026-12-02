package work.igor.telephone

import android.view.HapticFeedbackConstants
import android.view.View

/** The two vibrations of the application, in one place: a short one to a touch, a second, firmer, to a long press. */
object Haptics {
    fun touch(v: View) { v.performHapticFeedback(if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY) }
    fun long(v: View) { v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
    fun refused(v: View) { if (android.os.Build.VERSION.SDK_INT >= 30) v.performHapticFeedback(HapticFeedbackConstants.REJECT) }
}
