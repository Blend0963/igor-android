package work.igor.essai.carte

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.mapbox.common.Cancelable
import com.mapbox.common.MapboxOptions
import com.mapbox.common.NetworkRestriction
import com.mapbox.common.OfflineSwitch
import com.mapbox.common.TileRegionLoadOptions
import com.mapbox.common.TileStore
import com.mapbox.geojson.Point
import com.mapbox.geojson.Polygon
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.GlyphsRasterizationMode
import com.mapbox.maps.MapInitOptions
import com.mapbox.maps.MapLoadingError
import com.mapbox.maps.MapLoadingErrorType
import com.mapbox.maps.MapView
import com.mapbox.maps.OfflineManager
import com.mapbox.maps.Style
import com.mapbox.maps.StylePackLoadOptions
import com.mapbox.maps.TilesetDescriptorOptions
import com.mapbox.maps.dsl.cameraOptions
import com.mapbox.maps.mapsOptions
import com.mapbox.maps.plugin.animation.MapAnimationOptions.Companion.mapAnimationOptions
import com.mapbox.maps.plugin.animation.flyTo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.MesureImages
import work.igor.commun.RapportEssai
import work.igor.commun.ZoneCarte
import work.igor.commun.taille

/**
 * L'essai de la carte Mapbox hors ligne (croquis 62, piste A), à faire sur le téléphone puis sur l'autoradio :
 * 1. coller le jeton PUBLIC de Mapbox (pk.…), gardé dans l'application seule et jamais affiché ;
 * 2. amener la carte sur la zone voulue, choisir le rayon, télécharger ;
 * 3. lancer le parcours de fluidité en ligne, couper le réseau de Mapbox, recharger, relancer le parcours ;
 * 4. copier le rapport (aucune clé dedans) et le donner à Claude.
 */
class EssaiActivity : ComponentActivity() {
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("essai", Context.MODE_PRIVATE) }

    // L'état de l'essai, lu par l'écran
    private var jetonPret by mutableStateOf(false)
    private var etat by mutableStateOf("Amenez la carte sur la zone à essayer, puis « Télécharger ».")
    private var rayonKm by mutableStateOf(10.0)
    private var zoomMax by mutableStateOf(16)
    private var horsLigne by mutableStateOf(false)
    private var rapport by mutableStateOf("")
    private var occupe by mutableStateOf(false)

    private var mapView: MapView? = null
    private val tileStore: TileStore by lazy { MapboxOptions.mapsOptions.tileStore!! }
    private val offlineManager by lazy { OfflineManager() }
    private val enCours = mutableListOf<Cancelable>()
    private var parcours: Job? = null

    // Les mesures
    private var zone: ZoneCarte? = null
    private var ressources = 0L
    private var octets = 0L
    private var dureeS = 0L
    private val enLigneMesure = MesureImages()
    private val horsLigneMesure = MesureImages()
    private var horsLigneOk: Boolean? = null
    // Chaque erreur une seule fois, avec le nombre de fois où elle est revenue
    private val erreurs = linkedMapOf<String, Int>()
    private var prevues = 0L
    private var manquantes = 0
    private var heure = ""
    private var dernierImage = 0L
    private var attendHorsLigne = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs.getString("jeton", null)?.let { MapboxOptions.accessToken = it; jetonPret = true }
        // Toujours repartir réseau allumé : un essai précédent a pu le laisser coupé.
        OfflineSwitch.getInstance().isMapboxStackConnected = true
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFE0372F), background = Color(0xFF131211), surface = Color(0xFF1B1A18))) {
                Box(Modifier.fillMaxSize().background(Color(0xFF131211))) {
                    if (!jetonPret) EcranJeton() else EcranEssai()
                }
            }
        }
    }

    override fun onDestroy() {
        enCours.forEach { it.cancel() }
        OfflineSwitch.getInstance().isMapboxStackConnected = true
        super.onDestroy()
    }

    @Composable
    private fun EcranJeton() {
        var saisi by remember { mutableStateOf("") }
        var refus by remember { mutableStateOf<String?>(null) }
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Essai de la carte Mapbox", fontSize = 24.sp, color = Color(0xFFECE7DE))
            Text(
                "Collez le jeton PUBLIC de Mapbox (il commence par « pk. »), celui restreint à Igor. " +
                    "Il reste dans cette application et ne s'affiche plus ensuite. Jamais le jeton secret.",
                color = Color(0xFF9A948A),
            )
            OutlinedTextField(saisi, { saisi = it.trim(); refus = null }, label = { Text("Jeton public") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            refus?.let { Text(it, color = Color(0xFFE98C7A)) }
            Button(onClick = {
                when {
                    !saisi.startsWith("pk.") -> refus = "Ce n'est pas un jeton public : il doit commencer par « pk. »."
                    else -> {
                        prefs.edit().putString("jeton", saisi).apply()
                        MapboxOptions.accessToken = saisi
                        saisi = ""
                        jetonPret = true
                    }
                }
            }) { Text("Enregistrer") }
        }
    }

    @Composable
    private fun EcranEssai() {
        Column(Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    MapView(ctx, MapInitOptions(ctx, styleUri = Style.STANDARD)).also { mv ->
                        mapView = mv
                        // Un point de départ neutre (Paris) : déplacez la carte vers la zone à essayer.
                        mv.mapboxMap.setCamera(CameraOptions.Builder().center(Point.fromLngLat(2.3522, 48.8566)).zoom(15.0).pitch(60.0).build())
                        mv.setOnFpsChangedListener { fps -> surImage(fps) }
                        mv.mapboxMap.subscribeMapLoadingError { e -> main.post { surErreur(e) } }
                        mv.mapboxMap.subscribeMapIdle { main.post { surRepos() } }
                    }
                },
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            Column(
                Modifier.fillMaxWidth().heightIn(max = 330.dp).background(Color(0xFF1B1A18)).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(etat, color = Color(0xFFECE7DE))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Rayon", color = Color(0xFF9A948A))
                    listOf(2.0, 10.0, 25.0, 50.0).forEach { r ->
                        FilterChip(selected = rayonKm == r, onClick = { rayonKm = r }, label = { Text("${r.toInt()} km") })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Zoom jusqu'à", color = Color(0xFF9A948A))
                    listOf(14, 16).forEach { z -> FilterChip(selected = zoomMax == z, onClick = { zoomMax = z }, label = { Text("$z") }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { telecharger() }, enabled = !occupe) { Text("Télécharger") }
                    OutlinedButton(onClick = { lancerParcours() }, enabled = parcours?.isActive != true) { Text("Parcours 30 s") }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Switch(checked = horsLigne, onCheckedChange = { couperReseau(it) })
                    Text(if (horsLigne) "Hors ligne : réseau de Mapbox coupé" else "En ligne", color = Color(0xFFECE7DE))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { copierRapport() }) { Text("Copier le rapport") }
                    OutlinedButton(onClick = { effacer() }, enabled = !occupe) { Text("Effacer la zone") }
                }
                Button(onClick = { startActivity(android.content.Intent(this@EssaiActivity, CarteIgorActivity::class.java)) }) {
                    Text("Carte d'Igor hors ligne →")
                }
                OutlinedButton(onClick = { prefs.edit().remove("jeton").apply(); jetonPret = false }) { Text("Changer le jeton") }
                if (rapport.isNotEmpty()) Text(rapport, color = Color(0xFF9A948A), fontSize = 13.sp)
            }
        }
    }

    // --- le téléchargement : le style (Standard, bâtiments 3D) et les tuiles de la zone ---
    private fun telecharger() {
        val mv = mapView ?: return
        val c = mv.mapboxMap.cameraState.center
        val z = ZoneCarte.autour(c.latitude(), c.longitude(), rayonKm) ?: run { etat = "Zone impossible ici."; return }
        // Télécharger demande le réseau : on le rallume s'il était coupé. Relancer sur la même zone reprend ce qui manque.
        if (horsLigne) couperReseau(false)
        zone = z; occupe = true; erreurs.clear(); ressources = 0; octets = 0; prevues = 0
        heure = java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.FRANCE).format(java.util.Date())
        val debut = System.currentTimeMillis()
        var styleFini = false
        var tuilesFinies = false
        fun fin() {
            if (!styleFini || !tuilesFinies) return
            dureeS = (System.currentTimeMillis() - debut) / 1000
            occupe = false
            etat = "Téléchargé : ${taille(octets)}, $ressources ressources, en $dureeS s. Lancez le parcours, puis passez hors ligne."
            majRapport()
        }
        etat = "Téléchargement du style…"
        enCours += offlineManager.loadStylePack(
            Style.STANDARD,
            StylePackLoadOptions.Builder().glyphsRasterizationMode(GlyphsRasterizationMode.IDEOGRAPHS_RASTERIZED_LOCALLY).build(),
            { _ -> },
            { resultat ->
                main.post {
                    resultat.error?.let { note("style : $it") }
                    styleFini = true
                    fin()
                }
            },
        )
        val descripteur = offlineManager.createTilesetDescriptor(
            TilesetDescriptorOptions.Builder()
                .styleURI(Style.STANDARD)
                .pixelRatio(resources.displayMetrics.density)
                .minZoom(0)
                .maxZoom(zoomMax.toByte())
                .build(),
        )
        val contour = Polygon.fromLngLats(listOf(z.anneau().map { (lon, lat) -> Point.fromLngLat(lon, lat) }))
        enCours += tileStore.loadTileRegion(
            REGION,
            TileRegionLoadOptions.Builder()
                .geometry(contour)
                .descriptors(listOf(descripteur))
                .acceptExpired(true)
                .networkRestriction(NetworkRestriction.NONE)
                .build(),
            { p ->
                main.post {
                    ressources = p.completedResourceCount
                    prevues = p.requiredResourceCount
                    octets = p.completedResourceSize
                    etat = "Tuiles : ${p.completedResourceCount} / ${p.requiredResourceCount} · ${taille(p.completedResourceSize)}"
                }
            },
        ) { resultat ->
            main.post {
                resultat.error?.let { note("tuiles : $it") }
                tuilesFinies = true
                fin()
            }
        }
    }

    private fun effacer() {
        tileStore.removeTileRegion(REGION)
        offlineManager.removeStylePack(Style.STANDARD)
        etat = "Zone effacée (Mapbox libère la place peu à peu)."
    }

    // --- hors ligne : on coupe le réseau de Mapbox et on recharge le style, qui doit venir du téléphone ---
    private fun couperReseau(coupe: Boolean) {
        horsLigne = coupe
        OfflineSwitch.getInstance().isMapboxStackConnected = !coupe
        val mv = mapView ?: return
        if (coupe) {
            attendHorsLigne = true
            horsLigneOk = null
            manquantes = 0
            etat = "Hors ligne : rechargement de la carte depuis le téléphone…"
            // Si la carte n'a toujours pas fini au bout de 30 s, elle ne vient pas du téléphone.
            main.postDelayed({
                if (horsLigne && attendHorsLigne) {
                    attendHorsLigne = false; horsLigneOk = false
                    etat = "Hors ligne : la carte ne finit pas de s'afficher (voir le rapport)."; majRapport()
                }
            }, 30_000)
        } else attendHorsLigne = false
        mv.mapboxMap.loadStyle(Style.STANDARD)
    }

    private fun note(message: String) { erreurs[message] = (erreurs[message] ?: 0) + 1 }

    // Hors ligne, une tuile manquante n'empêche pas la carte de s'afficher : en 3D penchée, l'horizon dépasse la zone.
    // Seul le style (ou 30 s sans que la carte finisse) dit qu'elle ne s'affiche pas.
    private fun surErreur(e: MapLoadingError) {
        note("${e.type.name.lowercase()} ${e.sourceId ?: ""} : ${e.message}".replace("  ", " "))
        if (horsLigne && e.type == MapLoadingErrorType.TILE) manquantes++
        if (horsLigne && attendHorsLigne && e.type == MapLoadingErrorType.STYLE) {
            horsLigneOk = false
            attendHorsLigne = false
            etat = "Hors ligne : le style ne se charge pas depuis le téléphone (voir le rapport)."
        }
        majRapport()
    }

    private fun surRepos() {
        if (horsLigne && attendHorsLigne) {
            attendHorsLigne = false
            horsLigneOk = true
            etat = "Hors ligne : la carte s'affiche ($manquantes tuiles manquantes). Lancez le parcours, regardez si des bâtiments manquent."
            majRapport()
        }
    }

    // --- la fluidité : une valeur par seconde, pendant un parcours de caméra de 30 s autour du centre ---
    private fun surImage(fps: Double) {
        if (parcours?.isActive != true) return
        val t = System.currentTimeMillis()
        if (t - dernierImage < 1000) return
        dernierImage = t
        (if (horsLigne) horsLigneMesure else enLigneMesure).ajoute(fps)
    }

    private fun lancerParcours() {
        val mv = mapView ?: return
        val c = mv.mapboxMap.cameraState.center
        (if (horsLigne) horsLigneMesure else enLigneMesure).vide()
        etat = "Parcours en cours (30 s)…"
        parcours = lifecycleScope.launch {
            // Huit étapes autour du centre : on tourne, on avance, on penche, comme en voiture.
            for (i in 0 until 8) {
                val a = i * Math.PI / 4
                mv.mapboxMap.flyTo(
                    cameraOptions {
                        center(Point.fromLngLat(c.longitude() + 0.004 * Math.cos(a), c.latitude() + 0.003 * Math.sin(a)))
                        zoom(if (i % 2 == 0) 16.0 else 15.0)
                        bearing(i * 45.0)
                        pitch(if (i % 3 == 0) 50.0 else 65.0)
                    },
                    mapAnimationOptions { duration(3500L) },
                )
                delay(3750)
            }
            etat = "Parcours fini : " + (if (horsLigne) horsLigneMesure else enLigneMesure).resume()
            majRapport()
        }
    }

    private fun majRapport() {
        val z = zone ?: return
        rapport = RapportEssai(
            appareil = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
            zone = z, zoomMax = zoomMax, ressources = ressources, octets = octets, dureeS = dureeS,
            enLigne = enLigneMesure, horsLigne = horsLigneMesure, horsLigneOk = horsLigneOk,
            erreurs = erreurs.map { (m, n) -> if (n > 1) "$m (×$n)" else m },
            prevues = prevues, manquantes = manquantes, heure = heure,
        ).texte()
    }

    private fun copierRapport() {
        majRapport()
        if (rapport.isEmpty()) { etat = "Rien à copier : téléchargez d'abord une zone."; return }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Essai carte", rapport))
        etat = "Rapport copié : collez-le dans la conversation."
    }

    private companion object {
        const val REGION = "essai-igor"
    }
}
