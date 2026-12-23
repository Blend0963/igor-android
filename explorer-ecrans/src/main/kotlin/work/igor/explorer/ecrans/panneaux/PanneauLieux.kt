package work.igor.explorer.ecrans.panneaux

import work.igor.theme.creux
import work.igor.explorer.ecrans.ui.*
import work.igor.theme.verre
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.commun.explorer.Autour
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.FiltreTransports
import work.igor.commun.explorer.ModeTransport
import work.igor.commun.explorer.FiltreAutour
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.Genres
import work.igor.commun.explorer.LieuVu
import work.igor.commun.explorer.ModeDeplacement
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.basculeModeTransport
import work.igor.explorer.ecrans.etat.autourDeMoi
import work.igor.explorer.ecrans.etat.basculeFamille
import work.igor.explorer.ecrans.etat.filtreAutour
import work.igor.explorer.ecrans.etat.ouvreFiche
import work.igor.explorer.ecrans.etat.toutesLesFamilles
import work.igor.explorer.ecrans.ui.Bloc
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Interrupteur
import work.igor.explorer.ecrans.ui.LienTexte
import work.igor.explorer.ecrans.ui.LigneLieu
import work.igor.explorer.ecrans.ui.Mot
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.PuceChercher
import work.igor.explorer.ecrans.ui.Epingle
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.hex
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import work.igor.theme.Teintes
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt

/**
 * Onglet « Lieux » : Mes lieux, « Autour de moi » (§ 16 : les lieux proches orientés par la boussole), et les cases
 * des familles de lieux montrées sur la carte (§ 11 : « Lieux sur la carte », Tout afficher / masquer).
 */
@Composable
fun PanneauLieux(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val autour by etat.chercher.autour.actif.collectAsState()
    if (autour) { VueAutour(etat); return }
    val eteintes by etat.chercher.couche.eteintes.collectAsState()
    val position by etat.carte.position.collectAsState()
    val mode by etat.recherche.mode.collectAsState()
    TitrePanneau("Lieux")
    SectionMesLieux(etat, position?.point, mode)
    Section("Autour de moi")
    Groupe {
        LigneGroupe(true, Modifier.clickable(role = Role.Button) { etat.autourDeMoi(true) }) {
            Picto("compass-outline", Couleurs.texte, 21.dp)
            NomEtDetail("Ce qu'il y a autour de vous", "à 900 m, dans le sens où vous tenez le téléphone", Modifier.weight(1f).padding(vertical = 9.dp), lignesDetail = 2)
            Picto("chevron-right", Couleurs.pale, 18.dp)
        }
    }
    val modes by etat.chercher.couche.modesTransport.collectAsState()
    VueFamilles(eteintes, onFamille = { f, on -> etat.basculeFamille(f, on) }, onTout = { etat.toutesLesFamilles(it) },
        modes = modes, onMode = { etat.basculeModeTransport(it) })
}

/** Les cases des familles (sans état : captures). */
@Composable
fun VueFamilles(
    eteintes: Set<Famille>, onFamille: (Famille, Boolean) -> Unit, onTout: (Boolean) -> Unit,
    modes: Set<ModeTransport> = FiltreTransports.TOUT, onMode: (ModeTransport) -> Unit = {},
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Section("Lieux sur la carte", Modifier.weight(1f))
        LienTexte(if (eteintes.isEmpty()) "Tout masquer" else "Tout afficher") { onTout(eteintes.isNotEmpty()) }
    }
    Bloc {
        Famille.entries.forEachIndexed { i, f ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                // L'épingle de la famille, telle qu'elle est sur la carte (sa forme, sa couleur).
                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { Epingle(f, PICTOS[f] ?: "map-marker", 26.dp) }
                Spacer(Modifier.width(12.dp))
                Texte(f.nom, Couleurs.texte, 15.sp, Modifier.weight(1f), FontWeight.Medium)
                Interrupteur(f !in eteintes, f.nom, { onFamille(f, it) })
            }
            // Croquis 162 : les modes montrés, sous la case « Transports » cochée.
            if (f == Famille.TRANSPORT && f !in eteintes) PucesModesTransport(modes, onMode)
            if (i < Famille.entries.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(Teintes.lisere))
        }
    }
}

private val PICTOS = mapOf(
    Famille.MANGER to "silverware-fork-knife", Famille.COURSES to "cart", Famille.SANTE to "pill", Famille.VOITURE to "car",
    Famille.TRANSPORT to "subway-variant", Famille.TOURISME to "binoculars", Famille.NATURE to "tree", Famille.HEBERGEMENT to "bed",
    Famille.SERVICES to "office-building",
)

/** « Autour de moi » : filtres, la boussole, les lieux (devant vous d'abord). */
@Composable
fun VueAutour(etat: ExplorerEtat) {
    Boussole(etat.chercher.autour.cap)
    val filtre by etat.chercher.autour.filtre.collectAsState()
    val cap by etat.chercher.autour.cap.collectAsState()
    val vus by etat.chercher.autour.vus.collectAsState()
    val enCours by etat.chercher.autour.enCours.collectAsState()
    val positionConnue by etat.chercher.autour.positionConnue.collectAsState()
    VueAutourSeule(filtre, cap, vus, enCours, positionConnue = positionConnue, onFiltre = { etat.filtreAutour(it) }, onFermer = { etat.autourDeMoi(false) }, onLieu = { etat.ouvreFiche(it.lieu) })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VueAutourSeule(
    filtre: FiltreAutour, cap: Double?, vus: List<LieuVu>, enCours: Boolean, positionConnue: Boolean = true,
    onFiltre: (FiltreAutour) -> Unit, onFermer: () -> Unit, onLieu: (LieuVu) -> Unit,
) {
    TitrePanneau("Autour de moi", surLaLigne = true) { LienTexte("Retour", Couleurs.pale, onFermer) }
    Spacer(Modifier.height(12.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FiltreAutour.entries.forEach { f -> PuceEtat(f.nom, if (f == filtre) TonPuce.CHOISIE else TonPuce.NEUTRE, Modifier.semantics { selected = f == filtre }, onClick = { onFiltre(f) }) }
    }
    Spacer(Modifier.height(12.dp))
    // Le cap (croquis 175, « e-cap », en creux) : la pointe de navigation montre où l'on regarde (dessinée vers le nord-est,
    // elle tourne du cap moins 45° : 35° pour « E (80°) », comme sur la planche), la direction regardée en clair.
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).creux(14.dp, Couleurs.matiere).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Picto("directions", if (cap != null) Couleurs.texte else Couleurs.sourd, 17.dp, Modifier.rotate(((cap ?: 45.0) - 45).toFloat()))
        Spacer(Modifier.width(11.dp))
        if (cap != null) androidx.compose.material3.Text(androidx.compose.ui.text.buildAnnotatedString {
            append("Vous regardez vers ")
            pushStyle(androidx.compose.ui.text.SpanStyle(color = Couleurs.texte, fontWeight = FontWeight.Medium)); append("${Autour.cardinal(cap)} (${cap.roundToInt()}°)"); pop()
            append(" : devant vous d'abord")
        }, style = androidx.compose.ui.text.TextStyle(fontFamily = Barlow, color = Couleurs.pale, fontSize = 13.5.sp))
        else Texte("Sans boussole : les plus proches d'abord", Couleurs.pale, 13.5.sp)
    }
    Spacer(Modifier.height(10.dp))
    when {
        // « Position inconnue » n'est pas « rien trouvé » : chacun son mot.
        vus.isEmpty() -> Mot(Autour.mot(positionConnue, enCours, filtre))
        else -> Bloc {
            val liste = vus.take(40)
            liste.forEachIndexed { i, v ->
                val g = Genres.de(v.lieu)
                val devant = cap != null && kotlin.math.abs(v.ecart) <= Autour.DEMI_CHAMP
                // « devant » passe au premier niveau de texte (croquis 172) : c'est le mot qui compte en marchant.
                val sens = if (cap != null) Autour.direction(v.ecart) else Autour.cardinal(v.cap)
                LigneLieu(v.lieu.nom, listOf(sens, g.nom,
                    Distance.temps(v.distanceM, ModeDeplacement.A_PIED)).filter { it.isNotBlank() }.joinToString(" · "),
                    Formats.distance(v.distanceM), g.picto, Couleurs.pale, enClair = if (devant) sens else null,
                    derniere = i == liste.lastIndex) { onLieu(v) }
            }
        }
    }
}

/** La boussole du téléphone (capteur de rotation), tant que la vue est là ; rien dans les captures ni sans capteur. */
@Composable
fun Boussole(cap: MutableStateFlow<Double?>) {
    if (LocalInspectionMode.current) return
    val c = LocalContext.current
    DisposableEffect(Unit) {
        val sm = c.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val capteur = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val matrice = FloatArray(9)
        val angles = FloatArray(3)
        val ecoute = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrice, e.values)
                SensorManager.getOrientation(matrice, angles)
                val deg = (Math.toDegrees(angles[0].toDouble()) + 360) % 360
                val avant = cap.value
                if (avant == null || kotlin.math.abs(Distance.ecart(deg, avant)) > 3) cap.value = deg
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (capteur != null) sm.registerListener(ecoute, capteur, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(ecoute); cap.value = null }
    }
}
