package work.igor.explorer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.mapbox.bindgen.Value
import com.mapbox.common.MapboxOptions
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapInitOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.Style
import com.mapbox.maps.plugin.PuckBearing
import com.mapbox.maps.plugin.animation.MapAnimationOptions.Companion.mapAnimationOptions
import com.mapbox.maps.plugin.animation.easeTo
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.compass.compass
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar
import com.mapbox.maps.plugin.locationcomponent.createDefault2DPuck
import com.mapbox.maps.plugin.locationcomponent.location
import com.mapbox.maps.plugin.viewport.ViewportStatus
import com.mapbox.maps.plugin.viewport.ViewportStatusObserver
import com.mapbox.maps.plugin.viewport.data.FollowPuckViewportStateBearing
import com.mapbox.maps.plugin.viewport.data.FollowPuckViewportStateOptions
import com.mapbox.maps.plugin.viewport.viewport
import kotlinx.coroutines.launch
import work.igor.commun.CarteMapbox
import work.igor.commun.SourceCarte

/**
 * Explorer : la carte d'Igor, moteur de Mapbox, en ligne seulement (décisions du 3 décembre : piste A, une seule
 * application, deux icônes). Premier morceau : la carte 3D de nuit, la position du téléphone suivie dans le sens de la
 * marche, 2D ou 3D, le retour à la Maison et « Demander à Igor ». La recherche, les itinéraires, les calques et le socle
 * viendront par morceaux.
 */
class ExplorerActivity : ComponentActivity() {
    private var etat by mutableStateOf<Etat>(Etat.Attente)
    private var suivi by mutableStateOf(true)
    private var relief by mutableStateOf(true)
    private var mapView: MapView? = null

    private sealed interface Etat {
        data object Attente : Etat
        data class Prete(val carte: CarteMapbox) : Etat
        data class Refus(val raison: String) : Etat
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        charge()
        setContent { Ecran() }
    }

    private fun charge() {
        etat = Etat.Attente
        val demande = SourceCarte.demande
        if (demande == null) { etat = Etat.Refus("Ouvrez d'abord Igor pour appairer ce téléphone."); return }
        lifecycleScope.launch {
            etat = runCatching { demande() }.fold(
                onSuccess = { c ->
                    // Le jeton reste en mémoire : jamais enregistré, redemandé au site à chaque ouverture.
                    MapboxOptions.accessToken = c.jeton
                    Etat.Prete(c)
                },
                onFailure = { Etat.Refus(it.message ?: "La carte ne répond pas.") },
            )
        }
    }

    private fun positionPermise() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @Composable
    private fun Ecran() {
        Box(Modifier.fillMaxSize().background(FOND)) {
            when (val e = etat) {
                Etat.Attente -> Message("Ouverture de la carte…")
                is Etat.Refus -> Message(e.raison, "Réessayer") { charge() }
                is Etat.Prete -> Carte(e.carte)
            }
        }
    }

    @Composable
    private fun Carte(carte: CarteMapbox) {
        var permise by androidx.compose.runtime.remember { mutableStateOf(positionPermise()) }
        val demandePosition = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            permise = positionPermise()
        }
        LaunchedEffect(Unit) {
            if (!permise) demandePosition.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        Box(Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    MapView(ctx, MapInitOptions(ctx, styleUri = null)).also { mv ->
                        mapView = mv
                        // Avant la première position : la France entière.
                        mv.mapboxMap.setCamera(CameraOptions.Builder().center(Point.fromLngLat(2.4, 46.6)).zoom(5.0).build())
                        // Ni marque Mapbox, ni « i », ni échelle, ni boussole de Mapbox (choix de l'utilisateur, comme sur le site).
                        mv.logo.enabled = false
                        mv.attribution.enabled = false
                        mv.scalebar.enabled = false
                        mv.compass.enabled = false
                        mv.mapboxMap.loadStyle(carte.style ?: Style.STANDARD) { style ->
                            // Le style Standard de Mapbox aux couleurs d'Igor (croquis 59) : la nuit, monochrome, puis la
                            // palette d'Igor là où le style accepte une couleur. Une propriété que ce style ne connaît
                            // pas est simplement refusée par Mapbox (rien ne casse).
                            PALETTE_CARTE.forEach { (nom, valeur) ->
                                runCatching { style.setStyleImportConfigProperty("basemap", nom, valeur) }
                            }
                        }
                        // Le doigt sur la carte arrête le suivi ; le bouton de visée le reprend.
                        mv.viewport.addStatusObserver(ViewportStatusObserver { _, to, _ -> if (to == ViewportStatus.Idle) suivi = false })
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            DisposableEffect(permise) {
                mapView?.let { mv -> if (permise) { allumePosition(mv); suis(mv) } }
                onDispose { }
            }
            // En haut à gauche : la Maison (croquis 63, B2).
            val coin = margeDesCoins()
            Bouton(Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = coin, top = 6.dp), "Revenir à la Maison", onClick = { ouvre(MAISON) }) {
                Pictogramme(MAISON_ICONE)
            }
            // À droite : la visée (reprendre le suivi) et 2D / 3D.
            Column(
                Modifier.align(Alignment.CenterEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(end = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (permise) Bouton(Modifier, "Suivre ma position", actif = suivi, onClick = { mapView?.let { suivi = true; suis(it) } }) {
                    Pictogramme(VISEE)
                }
                Bouton(Modifier, if (relief) "Passer en 2D" else "Passer en 3D", onClick = { relief = !relief; mapView?.let(::incline) }) {
                    Text(if (relief) "2D" else "3D", color = TEXTE, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
            // En bas : parler à Igor, comme dans la Maison.
            Row(
                Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = coin, vertical = 12.dp)
                    .fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(CARTE)
                    .clickable(role = Role.Button) { ouvre(DEMANDER) }.padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(painterResource(R.drawable.explorer_oeil), null, Modifier.size(34.dp))
                Spacer(Modifier.size(10.dp))
                Text("Demander à Igor…", color = SOURD, fontSize = 15.sp)
            }
        }
    }

    /**
     * L'écran a des coins arrondis : un bouton collé au coin y serait coupé. La marge suit le rayon du coin que
     * donne Android (12 et plus) ; 18 dp au moins, et 18 dp tels quels avant Android 12.
     */
    @Composable
    private fun margeDesCoins(): Dp {
        val vue = LocalView.current
        val densite = LocalDensity.current
        val rayon = if (android.os.Build.VERSION.SDK_INT >= 31) {
            vue.rootWindowInsets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
        } else 0
        // La part du rayon qui mord vers l'intérieur à 45° (1 − 1/√2), plus un peu d'air.
        val px = rayon * 0.3f
        return with(densite) { maxOf(18.dp, px.toDp() + 10.dp) }
    }

    private fun allumePosition(mv: MapView) {
        mv.location.apply {
            locationPuck = createDefault2DPuck(withBearing = true)
            puckBearingEnabled = true
            puckBearing = PuckBearing.COURSE
            enabled = true
        }
    }

    // Le suivi : la carte tourne avec le sens de la marche, penchée en 3D.
    private fun suis(mv: MapView) {
        val vp = mv.viewport
        vp.transitionTo(
            vp.makeFollowPuckViewportState(
                FollowPuckViewportStateOptions.Builder()
                    .bearing(FollowPuckViewportStateBearing.SyncWithLocationPuck)
                    .pitch(if (relief) 60.0 else 0.0)
                    .zoom(16.0)
                    .build(),
            ),
        )
    }

    private fun incline(mv: MapView) {
        if (suivi && positionPermise()) suis(mv)
        else mv.mapboxMap.easeTo(CameraOptions.Builder().pitch(if (relief) 60.0 else 0.0).build(), mapAnimationOptions { duration(600L) })
    }

    /** Ouvre un écran de l'application Igor par son nom : Explorer ne dépend pas de son code. */
    private fun ouvre(activite: String) {
        runCatching {
            startActivity(Intent().setClassName(packageName, activite)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }

    @Composable
    private fun Message(texte: String, action: String? = null, onAction: () -> Unit = {}) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.explorer_oeil), null, Modifier.size(44.dp))
            Spacer(Modifier.size(16.dp))
            Text(texte, color = TEXTE, fontSize = 17.sp)
            if (action != null) {
                Spacer(Modifier.size(18.dp))
                Text(action, color = TEXTE, fontSize = 15.sp, modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(CARTE)
                    .clickable(role = Role.Button, onClick = onAction).padding(horizontal = 20.dp, vertical = 10.dp))
            }
            Spacer(Modifier.size(12.dp))
            Text("Revenir à la Maison", color = SOURD, fontSize = 14.sp, modifier = Modifier.clickable { ouvre(MAISON) }.padding(8.dp))
        }
    }

    @Composable
    private fun Bouton(modifier: Modifier, nom: String, actif: Boolean = false, onClick: () -> Unit, contenu: @Composable () -> Unit) {
        Box(
            modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(CARTE)
                .border(1.dp, if (actif) ROUGE else TRAIT, RoundedCornerShape(15.dp))
                .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom },
            contentAlignment = Alignment.Center,
        ) { contenu() }
    }

    @Composable
    private fun Pictogramme(v: ImageVector) = Image(v, null, Modifier.size(24.dp))

    private companion object {
        const val MAISON = "work.igor.telephone.MainActivity"
        const val DEMANDER = "work.igor.telephone.AskActivity"

        // La palette d'Igor.
        val FOND = Color(0xFF131211)
        val CARTE = Color(0xF21B1A18)
        val TRAIT = Color(0xFF2E2B27)
        val TEXTE = Color(0xFFECE7DE)
        val SOURD = Color(0xFF9A948A)
        val ROUGE = Color(0xFFE0372F)

        /**
         * La carte aux couleurs d'Igor (croquis 59) : charbon chaud, eau bleu nuit, verts sourds, routes brunes,
         * grands axes ambrés, noms en gris chaud. Toujours la nuit : la direction artistique d'Igor est sombre.
         */
        val PALETTE_CARTE: List<Pair<String, Value>> = listOf(
            "lightPreset" to Value.valueOf("night"),
            "theme" to Value.valueOf("monochrome"),
            "showPointOfInterestLabels" to Value.valueOf(false),
            "colorLand" to Value.valueOf("#181715"),
            "colorWater" to Value.valueOf("#17242B"),
            "colorGreenspace" to Value.valueOf("#1A2620"),
            "colorRoads" to Value.valueOf("#3E3831"),
            "colorTrunks" to Value.valueOf("#4A4036"),
            "colorMotorways" to Value.valueOf("#6B5530"),
            "colorBuildings" to Value.valueOf("#302D29"),
            "colorPlaceLabels" to Value.valueOf("#8D867B"),
            "colorRoadLabels" to Value.valueOf("#8D867B"),
        )

        val MAISON_ICONE = ImageVector.Builder("maison", 24.dp, 24.dp, 24f, 24f).path(
            stroke = SolidColor(TEXTE), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(4f, 11f); lineTo(12f, 4f); lineTo(20f, 11f)
            moveTo(6.5f, 9.5f); lineTo(6.5f, 20f); lineTo(17.5f, 20f); lineTo(17.5f, 9.5f)
            moveTo(10f, 20f); lineTo(10f, 14f); lineTo(14f, 14f); lineTo(14f, 20f)
        }.build()

        val VISEE = ImageVector.Builder("visee", 24.dp, 24.dp, 24f, 24f).path(
            stroke = SolidColor(TEXTE), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(12f, 5f); arcTo(7f, 7f, 0f, true, true, 11.99f, 5f)
            moveTo(12f, 1.5f); lineTo(12f, 5f); moveTo(12f, 19f); lineTo(12f, 22.5f)
            moveTo(1.5f, 12f); lineTo(5f, 12f); moveTo(19f, 12f); lineTo(22.5f, 12f)
        }.path(fill = SolidColor(ROUGE)) {
            moveTo(12f, 9f); arcTo(3f, 3f, 0f, true, true, 11.99f, 9f)
        }.build()
    }
}
