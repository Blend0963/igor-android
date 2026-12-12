package work.igor.explorer

import com.mapbox.android.gestures.AndroidGesturesManager
import com.mapbox.maps.MapView
import com.mapbox.maps.plugin.gestures.gestures

/**
 * À deux doigts : tourner et pencher la carte dans le même geste (Explorer et la carte Sport). Mapbox rend par défaut
 * « pencher » et « tourner » exclusifs (on ne pouvait faire que l'un ou l'autre) ; on garde ses autres exclusions
 * (pencher ou pincer ; pincer ou appui long). Les trois gestes sont laissés allumés.
 */
internal fun MapView.gestesDeuxDoigts() {
    gestures.pitchEnabled = true
    gestures.rotateEnabled = true
    gestures.pinchToZoomEnabled = true
    runCatching {
        gestures.getGesturesManager().setMutuallyExclusiveGestures(
            setOf(AndroidGesturesManager.GESTURE_TYPE_SHOVE, AndroidGesturesManager.GESTURE_TYPE_SCALE),
            setOf(AndroidGesturesManager.GESTURE_TYPE_SCALE, AndroidGesturesManager.GESTURE_TYPE_LONG_PRESS),
        )
    }
}
