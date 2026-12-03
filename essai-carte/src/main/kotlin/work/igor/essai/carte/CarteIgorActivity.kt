package work.igor.essai.carte

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.mapbox.common.MapboxOptions
import com.mapbox.common.OfflineSwitch
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.GlyphsRasterizationMode
import com.mapbox.maps.GlyphsRasterizationOptions
import com.mapbox.maps.MapInitOptions
import com.mapbox.maps.MapOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.applyDefaultParams
import com.mapbox.maps.dsl.cameraOptions
import com.mapbox.maps.plugin.animation.MapAnimationOptions.Companion.mapAnimationOptions
import com.mapbox.maps.plugin.animation.flyTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.MesureImages
import work.igor.commun.PmTiles
import work.igor.commun.StyleIgor
import work.igor.commun.taille
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Second essai : la carte hors ligne d'Igor (le fichier PMTiles d'igor-geo, copié dans le téléphone),
 * dessinée par le moteur de Mapbox, sans réseau. Les tuiles passent par un petit serveur local (127.0.0.1).
 * À faire en mode avion : c'est le vrai cas « pas de réseau ».
 */
class CarteIgorActivity : ComponentActivity() {
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("essai", Context.MODE_PRIVATE) }

    private var etat by mutableStateOf("Choisissez le fichier de la carte d'Igor (tiles.pmtiles), copié dans le téléphone.")
    private var avecNoms by mutableStateOf(true)
    private var mapboxCoupe by mutableStateOf(false)
    private var rapport by mutableStateOf("")
    private var parcoursActif by mutableStateOf(false)
    private var pret by mutableStateOf(false)

    private var mapView: MapView? = null
    private var fichier: ParcelFileDescriptor? = null
    private var canal: FileChannel? = null
    private var carte: PmTiles? = null
    private var serveur: ServeurLocal? = null
    private var tailleFichier = 0L
    private var parcours: Job? = null
    private val mesure = MesureImages()
    private var dernierImage = 0L
    private var affichee: Boolean? = null
    private val erreurs = linkedMapOf<String, Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs.getString("jeton", null)?.let { MapboxOptions.accessToken = it }
        OfflineSwitch.getInstance().isMapboxStackConnected = true
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFE0372F), background = Color(0xFF131211), surface = Color(0xFF1B1A18))) {
                val choisir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { ouvre(it, garder = true) } }
                Column(Modifier.fillMaxSize().background(Color(0xFF131211))) {
                    AndroidView(
                        factory = { ctx ->
                            // Les noms sont dessinés avec la police du téléphone : rien à télécharger pour les afficher.
                            val options = MapOptions.Builder().applyDefaultParams(ctx)
                                .glyphsRasterizationOptions(
                                    GlyphsRasterizationOptions.Builder()
                                        .rasterizationMode(GlyphsRasterizationMode.ALL_GLYPHS_RASTERIZED_LOCALLY)
                                        .fontFamily("sans-serif")
                                        .build(),
                                ).build()
                            MapView(ctx, MapInitOptions(ctx, mapOptions = options, styleUri = null)).also { mv ->
                                mapView = mv
                                mv.setOnFpsChangedListener { fps -> surImage(fps) }
                                mv.mapboxMap.subscribeMapLoadingError { e -> main.post { note("${e.type.name.lowercase()} : ${e.message}") } }
                                mv.mapboxMap.subscribeMapIdle { main.post { if (carte != null && affichee == null) { affichee = true; majRapport() } } }
                                prefs.getString("carte_igor", null)?.let { main.post { ouvre(Uri.parse(it), garder = false) } }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 330.dp).background(Color(0xFF1B1A18)).verticalScroll(rememberScrollState()).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(etat, color = Color(0xFFECE7DE))
                        Text(if (reseauPresent()) "Réseau présent : passez en mode avion pour le vrai essai." else "Pas de réseau (mode avion) : c'est le bon cas.",
                            color = Color(0xFF9A948A), fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { choisir.launch(arrayOf("*/*")) }) { Text("Choisir le fichier") }
                            OutlinedButton(onClick = { lancerParcours() }, enabled = pret && !parcoursActif) { Text("Parcours 30 s") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(selected = avecNoms, onClick = { avecNoms = true; chargeStyle() }, label = { Text("Avec les noms") })
                            FilterChip(selected = !avecNoms, onClick = { avecNoms = false; chargeStyle() }, label = { Text("Sans texte") })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Switch(checked = mapboxCoupe, onCheckedChange = { c ->
                                mapboxCoupe = c
                                OfflineSwitch.getInstance().isMapboxStackConnected = !c
                                chargeStyle()
                            })
                            Text("Couper aussi le réseau de Mapbox", color = Color(0xFFECE7DE))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { copier() }) { Text("Copier le rapport") }
                            OutlinedButton(onClick = { finish() }) { Text("Retour") }
                        }
                        if (rapport.isNotEmpty()) Text(rapport, color = Color(0xFF9A948A), fontSize = 13.sp)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        serveur?.arrete()
        runCatching { canal?.close() }
        runCatching { fichier?.close() }
        OfflineSwitch.getInstance().isMapboxStackConnected = true
        super.onDestroy()
    }

    private fun reseauPresent(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return cm.activeNetwork != null
    }

    // --- le fichier : ouvert sur place (pas de copie), lu par morceaux ---
    private fun ouvre(uri: Uri, garder: Boolean) {
        etat = "Ouverture du fichier…"
        lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    if (garder) contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    val pfd = contentResolver.openFileDescriptor(uri, "r") ?: error("fichier illisible")
                    val ch = FileInputStream(pfd.fileDescriptor).channel
                    val lecture = PmTiles.Lecture { off, n ->
                        val b = ByteBuffer.allocate(n)
                        var pos = off
                        while (b.hasRemaining()) { val lu = ch.read(b, pos); if (lu < 0) break; pos += lu }
                        if (b.position() == n) b.array() else b.array().copyOf(b.position())
                    }
                    Triple(pfd, ch, PmTiles.ouvre(lecture))
                }
            }
            r.onFailure { etat = "Ce fichier ne se lit pas : ${it.message}"; prefs.edit().remove("carte_igor").apply() }
            r.onSuccess { (pfd, ch, pm) ->
                serveur?.arrete(); runCatching { canal?.close() }; runCatching { fichier?.close() }
                fichier = pfd; canal = ch; carte = pm; tailleFichier = ch.size(); pret = true
                if (garder) prefs.edit().putString("carte_igor", uri.toString()).apply()
                serveur = ServeurLocal(pm).also { it.demarre() }
                val e = pm.entete
                etat = "Carte d'Igor : ${taille(tailleFichier)}, zooms ${e.minZoom} à ${e.maxZoom}. Lancez le parcours."
                chargeStyle()
                mapView?.mapboxMap?.setCamera(
                    CameraOptions.Builder().center(Point.fromLngLat(e.centreLon, e.centreLat))
                        .zoom(minOf(14.0, e.maxZoom.toDouble())).pitch(50.0).build(),
                )
            }
        }
    }

    private fun chargeStyle() {
        val pm = carte ?: return
        val s = serveur ?: return
        affichee = null
        mapView?.mapboxMap?.loadStyle(StyleIgor.json(s.base, pm.entete.minZoom, pm.entete.maxZoom, avecNoms))
    }

    private fun note(m: String) { erreurs[m] = (erreurs[m] ?: 0) + 1; majRapport() }

    // --- la fluidité, comme dans le premier essai ---
    private fun surImage(fps: Double) {
        if (!parcoursActif) return
        val t = System.currentTimeMillis()
        if (t - dernierImage < 1000) return
        dernierImage = t
        mesure.ajoute(fps)
    }

    private fun lancerParcours() {
        val mv = mapView ?: return
        val c = mv.mapboxMap.cameraState.center
        mesure.vide()
        parcoursActif = true
        etat = "Parcours en cours (30 s)…"
        parcours = lifecycleScope.launch {
            for (i in 0 until 8) {
                val a = i * Math.PI / 4
                mv.mapboxMap.flyTo(
                    cameraOptions {
                        center(Point.fromLngLat(c.longitude() + 0.004 * Math.cos(a), c.latitude() + 0.003 * Math.sin(a)))
                        zoom(if (i % 2 == 0) 16.0 else 14.5)
                        bearing(i * 45.0)
                        pitch(if (i % 3 == 0) 40.0 else 60.0)
                    },
                    mapAnimationOptions { duration(3500L) },
                )
                delay(3750)
            }
            parcoursActif = false
            etat = "Parcours fini : " + mesure.resume()
            majRapport()
        }
    }

    private fun majRapport() {
        val pm = carte ?: return
        val s = serveur
        rapport = buildString {
            appendLine("Carte d'Igor hors ligne, moteur Mapbox — ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
            appendLine("Fichier : ${taille(tailleFichier)}, zooms ${pm.entete.minZoom} à ${pm.entete.maxZoom}, tuiles ${pm.entete.compressionTuiles.name.lowercase()}")
            appendLine("Réseau : " + (if (reseauPresent()) "présent" else "aucun (mode avion)") + (if (mapboxCoupe) ", Mapbox coupé" else ""))
            appendLine("Style : " + if (avecNoms) "avec les noms" else "sans texte")
            appendLine("Affichage : " + when (affichee) { true -> "la carte s'affiche"; false -> "ne s'affiche pas"; null -> "pas fini" })
            if (s != null) {
                val n = s.servies.get()
                appendLine("Tuiles servies : $n (${taille(s.octets.get())}), absentes : ${s.absentes.get()}" +
                    if (n > 0) ", ${s.tempsMs.get() / n} ms en moyenne pour en lire une" else "")
            }
            appendLine("Fluidité : ${mesure.resume()}")
            if (erreurs.isNotEmpty()) {
                appendLine("Erreurs :")
                erreurs.entries.take(10).forEach { (m, n) -> appendLine("- ${m.take(200)}" + if (n > 1) " (×$n)" else "") }
            }
        }.trimEnd()
    }

    private fun copier() {
        majRapport()
        if (rapport.isEmpty()) { etat = "Rien à copier : choisissez d'abord le fichier."; return }
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Essai carte d'Igor", rapport))
        etat = "Rapport copié : collez-le dans la conversation."
    }
}
