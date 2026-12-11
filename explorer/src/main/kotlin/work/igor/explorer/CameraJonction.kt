package work.igor.explorer

import com.mapbox.android.gestures.MoveGestureDetector
import com.mapbox.android.gestures.RotateGestureDetector
import com.mapbox.android.gestures.StandardScaleGestureDetector
import com.mapbox.bindgen.Value
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.MapView
import com.mapbox.maps.Style
import com.mapbox.maps.plugin.animation.MapAnimationOptions.Companion.mapAnimationOptions
import com.mapbox.maps.plugin.animation.easeTo
import com.mapbox.maps.plugin.gestures.OnMoveListener
import com.mapbox.maps.plugin.gestures.OnRotateListener
import com.mapbox.maps.plugin.gestures.OnScaleListener
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.plugin.viewport.viewport
import work.igor.commun.explorer.Epingles
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.ZoomJonction

/**
 * Le zoom de jonction sur Mapbox (croquis 86 et 88), à part de CarteMapbox : la carte quitte l'état « suivre le
 * point » du viewport (viewport.idle()), puis se pose avec easeTo à plat (pitch 0) sur l'intersection, tournée dans le
 * sens d'arrivée ; le repère de la voiture continue de bouger seul, c'est lui qui avance dans le cadre. Le retour au
 * suivi est l'affaire de CarteMapbox (son état « suivre le point », en 1,5 s).
 *
 * Ce que le doigt fait pendant le zoom se voit par les gestes (le viewport, déjà au repos, ne le dit plus) : [ecouteDoigt].
 *
 * Écrit sans pouvoir être construit ici (le moteur ne se télécharge qu'avec le jeton de GitHub Actions) : à essayer
 * sur l'appareil.
 */
internal class CameraJonction(private val vue: MapView, private val horloge: () -> Long = System::currentTimeMillis) {
    /** Le zoom demandé par l'état, ou null. */
    var zoom: ZoomJonction? = null
    /** Le dernier zoom posé par cette carte (null : rien de posé, ou le doigt l'a défait). */
    private var pose: ZoomJonction? = null

    val actif: Boolean get() = zoom != null

    /**
     * Pose la caméra sur [zoom] : 1,2 s à la bascule, le cadre qui glisse vers la jonction suivante, le cadre qui suit
     * la voiture (un relevé par seconde, 0,9 s d'animation) ; sans animation pour une carte recréée (pli du Fold) quand
     * la bascule est déjà faite. [force] : la carte revient au zoom après un geste (« Recentrer »).
     */
    fun applique(force: Boolean) {
        val z = zoom ?: return
        val avant = pose
        if (!force && avant == z) return
        val duree = when {
            avant == null && force -> 700L
            avant == null -> if (horloge() - z.depuis > ZoomJonction.ALLER_MS + 300) 0L else ZoomJonction.ALLER_MS
            avant.cle != z.cle -> ZoomJonction.GLISSE_MS
            else -> ZoomJonction.RESSERRE_MS
        }
        pose = z
        vue.viewport.idle()
        // Le centre est celui de toute la carte (CadrageJonction a tenu compte des panneaux) : sans marge intérieure,
        // sinon celle du suivi (la voiture aux trois quarts de la hauteur) décalait tout vers le bas (capture du 10 décembre).
        val camera = CameraOptions.Builder()
            .center(Point.fromLngLat(z.centre.lon, z.centre.lat))
            .padding(EdgeInsets(0.0, 0.0, 0.0, 0.0))
            .zoom(z.zoom).bearing(z.cap).pitch(0.0)
            .build()
        if (duree == 0L) vue.mapboxMap.setCamera(camera) else vue.mapboxMap.easeTo(camera, mapAnimationOptions { duration(duree) })
    }

    /** La carte reprend le suivi de la voiture (le zoom fini) : ce qui était posé est oublié. */
    fun lache() { pose = null }

    /** Un doigt sur la carte pendant le zoom : [geste] est appelé (une fois par geste), ce qui était posé est défait. */
    fun ecouteDoigt(geste: () -> Unit) {
        fun doigt() { if (zoom != null) { pose = null; geste() } }
        vue.gestures.addOnMoveListener(object : OnMoveListener {
            override fun onMoveBegin(detector: MoveGestureDetector) = doigt()
            override fun onMove(detector: MoveGestureDetector): Boolean = false
            override fun onMoveEnd(detector: MoveGestureDetector) {}
        })
        vue.gestures.addOnScaleListener(object : OnScaleListener {
            override fun onScaleBegin(detector: StandardScaleGestureDetector) = doigt()
            override fun onScale(detector: StandardScaleGestureDetector) {}
            override fun onScaleEnd(detector: StandardScaleGestureDetector) {}
        })
        vue.gestures.addOnRotateListener(object : OnRotateListener {
            override fun onRotateBegin(detector: RotateGestureDetector) = doigt()
            override fun onRotate(detector: RotateGestureDetector) {}
            override fun onRotateEnd(detector: RotateGestureDetector) {}
        })
    }

    /**
     * Les épingles des lieux cachées pendant le zoom (les lieux du fond de Mapbox, et les couches de lieux d'Igor :
     * [ZoomJonction.COUCHES_MASQUEES]) ; les alertes, les radars, l'étape, l'arrivée et la voiture restent. [calques] :
     * les calques de points d'une couche. Au retour, CarteMapbox remet le fond (regleLeFond) puis appelle ceci avec faux.
     */
    fun masque(s: Style, calques: (Couche) -> List<String>) {
        val v = Value.valueOf(if (actif) "none" else "visible")
        if (actif) for (c in listOf(Epingles.CALQUE_LIEUX, Epingles.CALQUE_ARRETS, Epingles.CALQUE_VUES, Epingles.CALQUE_SOMMETS))
            if (s.styleLayerExists(c)) runCatching { s.setStyleLayerProperty(c, "visibility", v) }
        for (c in ZoomJonction.COUCHES_MASQUEES) for (id in calques(c))
            if (s.styleLayerExists(id)) runCatching { s.setStyleLayerProperty(id, "visibility", v) }
    }
}
