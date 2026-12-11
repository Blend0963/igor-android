package work.igor.voiture.ecrans.route

import work.igor.frise.*

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.guidage.DestinationTrame
import work.igor.commun.guidage.EtapeReste
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.MeteoArriveeTrame
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.RouteTrame
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.VirageSuivant
import work.igor.commun.guidage.VirageTrame
import work.igor.voiture.ecrans.Carte
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Planche
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.guidage.AdresseVoiture
import work.igor.voiture.guidage.Ambiance
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.EtatGuidage
import work.igor.commun.guidage.frise.Frise
import work.igor.voiture.guidage.JonctionAffichee
import work.igor.voiture.guidage.JonctionModele
import work.igor.voiture.guidage.NiveauRadar
import work.igor.voiture.guidage.PanneauRadar
import work.igor.commun.guidage.frise.SorteFrise
import work.igor.commun.guidage.frise.StationPrix
import work.igor.voiture.guidage.VueDegrade
import work.igor.commun.guidage.frise.VueFrise
import work.igor.voiture.guidage.VueGuidage
import work.igor.voiture.guidage.VueRadar
import work.igor.commun.guidage.frise.VueVignette
import work.igor.commun.guidage.frise.Vignettes
import java.time.ZoneOffset
import java.time.ZonedDateTime

/*
 * Les captures du guidage (croquis 68) : les composables de ce lot montés dans un gabarit de l'écran Route en trois
 * colonnes (les autres cartes, laissées à l'assembleur, ne sont que des cases muettes). Données inventées (lieux du
 * croquis) ; aucun réseau, aucun matériel. Chaque capture relève aussi ses cibles tactiles : 48 dp au moins.
 */

private val UTC = ZoneOffset.UTC
/** 17:54 (UTC), comme le croquis. */
private val T0 = ZonedDateTime.of(2026, 12, 5, 17, 54, 0, 0, UTC).toInstant().toEpochMilli()
private fun hm(h: Int, m: Int) = ZonedDateTime.of(2026, 12, 5, h, m, 0, 0, UTC).toInstant().toEpochMilli()

private val DEVANT = listOf(
    PointDevant(SortePoint.Radar, 2_100, "Radar fixe 90"),
    PointDevant(SortePoint.Station, 4_800, "Station de la Vallée", prix = 1.689, lat = 48.86, lon = 2.36),
    PointDevant(SortePoint.Bouchon, 7_000, "+6 min", long = 2_400, niveau = 2),
    PointDevant(SortePoint.Bouchon, 9_400, "ralenti", long = 700, niveau = 1),
    PointDevant(SortePoint.Radar, 10_600, "Radar fixe 110"),
    PointDevant(SortePoint.Peage, 12_000, "péage"),
    PointDevant(SortePoint.Station, 14_200, "Relais des Peupliers", prix = 1.712, lat = 48.87, lon = 2.33),
    PointDevant(SortePoint.Meteo, 16_000, "Forte pluie", long = 12_000, sorte = "rain", conseil = "distances de freinage doublées"),
    PointDevant(SortePoint.Etape, 19_500, "Boulangerie du Marché"),
)

private val GUIDEE = TrameGuidage(
    seq = 10, a = T0, guide = true,
    destination = DestinationTrame("Bureau", 48.85, 2.35),
    virage = VirageTrame("arrow-right-top", 300, "Tournez à droite", puis = "puis tournez à gauche", puisM = 150, rue = "Avenue des Tilleuls", voies = "s,s,r*r", voiesM = 250),
    reste = ResteTrame(27_000, 33 * 60, hm(18, 27), bouchonsMin = 6, etape = EtapeReste("Boulangerie du Marché", hm(18, 2))),
    route = RouteTrame("Rue de la République", 90),
    devant = DEVANT,
    meteoArrivee = MeteoArriveeTrame(9, "averses", "rainy"),
)

private val SORTIE = JonctionTrame(
    "sortie_droite", 600, cote = "d", voies = 3, voiesSortie = 1, ville = "Valombre", suivant = VirageSuivant("arrow-right-top", "Tournez à droite", 800),
    codeVoies = "s,s,s,r*r", sortieNumero = "17", numeros = listOf("N 999"), vers = "Saint-Imaginaire", route = listOf("A 99"),
)
private val ROND_POINT = JonctionTrame("rond_point", 60, cote = "d", branches = 5, sortie = 3, suivant = VirageSuivant("arrow-left-top", "Tournez à gauche", 220))
/** Un carrefour compliqué (croquis 88 : la patte d'oie, deux branches à 30°), comme le téléphone l'envoie. */
private val PATTE_OIE = JonctionTrame("patte_oie", 50, cote = "d", angle = 30, suivant = VirageSuivant("flag-checkered", "Arrivée : Bureau", 2_300))

private fun guidage(t: TrameGuidage, adresse: AdresseVoiture? = null, jx: JonctionAffichee? = null): VueGuidage =
    EtatGuidage(UTC).apply { recoit(t, T0) }.vue(Ambiance(T0, adresse = adresse, jonction = jx))

private val FRISE: VueFrise = Frise.vue(GUIDEE, T0, T0, 92.0, UTC)!!
private fun id(sorte: SorteFrise, nom: String) = FRISE.points.first { it.sorte == sorte && it.source?.nom == nom }.id

/** La vignette du point [id], ouverte depuis [depuis] ms ; [prix] : la réponse de car_fuel pour une station. */
private fun vignette(id: String, depuis: Long = 2_000, prix: List<StationPrix>? = null, attendre: Boolean = false): VueVignette {
    val v = Vignettes()
    val d = v.touchePoint(id, FRISE, T0)
    if (d != null && !attendre) v.prixRecus(d, prix)
    return v.vue(FRISE, GUIDEE, 96.0, T0 + depuis, UTC)!!
}

private val PRIX_VALLEE = listOf(
    StationPrix(48.86, 2.36, "12 place du Marché", "Val-Songe", mapOf("gazole" to 1.689, "e10" to 1.779, "sp98" to 1.899, "gplc" to 0.989), setOf("e85")),
)

private val RADAR_ROUGE = VueRadar(PanneauRadar.Limite, 90, "Radar fixe", "420 m", 0.58, "96 km/h · ralentissez de 6 km/h", NiveauRadar.Rouge, null)
private val FEU = VueRadar(PanneauRadar.Feu, null, "Feu rouge", "180 m", 0.3, "arrêtez-vous au rouge", NiveauRadar.Ambre, null)
private val SANS_TELEPHONE = VueRadar(PanneauRadar.Limite, null, "Radar fixe · environ", "≈ 650 m", 0.2, "78 km/h · vitesse conforme", NiveauRadar.Ambre, "sans téléphone : position de l'autoradio, moins précise")

abstract class CapturesGuidage(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    private class Releve(val cibles: List<String>, val tropPetites: List<String>, val textes: List<String>)

    private fun capture(contenu: @Composable () -> Unit): Releve {
        var r = Releve(emptyList(), emptyList(), emptyList())
        paparazzi.snapshot {
            val racine = LocalView.current
            Box(Modifier.fillMaxSize().onGloballyPositioned { r = releve(racine as RootForTest, racine.resources.displayMetrics.density) }) {
                Planche(contenu)
            }
        }
        assertTrue("cibles de moins de 48 dp : ${r.tropPetites}", r.tropPetites.isEmpty())
        return r
    }

    private fun releve(racine: RootForTest, densite: Float): Releve {
        val cibles = ArrayList<String>(); val petites = ArrayList<String>(); val textes = ArrayList<String>()
        val min = 48 * densite - 0.5f
        for (n in racine.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)) {
            val texte = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
            if (texte.isNotEmpty()) textes += texte
            val clic = n.config.getOrNull(SemanticsActions.OnClick) ?: continue
            val nom = clic.label ?: texte
            cibles += nom
            if (n.size.width < min || n.size.height < min) petites += "$nom (${n.size.width} × ${n.size.height} px)"
        }
        return Releve(cibles, petites, textes)
    }

    @Test fun guidee() {
        val r = capture {
            Montage(
                gauche = { ColonneGuidage(guidage(GUIDEE), it) },
                vignette = { Vignette(h = HABILLAGE_AUTORADIO, vue = vignette(id(SorteFrise.Meteo, "Forte pluie")), flecheX = 0.5f, onToucher = {}) },
                vignetteX = FRISE.points.first { it.sorte == SorteFrise.Meteo }.x.toFloat(),
            )
        }
        for (t in listOf("Tournez à droite", "puis tournez à gauche · 150 m", "18:27", "+6 min", "Bureau", "Rue de la République", "Forte pluie", "dans 16 km")) {
            assertTrue("« $t » manque : ${r.textes}", r.textes.any { it.contains(t) })
        }
        assertTrue(r.textes.any { it.contains("pendant 12 km · vers 18:") })
        assertTrue(r.cibles.contains("Garder la vignette"))
    }

    @Test fun guideeStation() {
        val r = capture {
            Montage(
                gauche = { ColonneGuidage(guidage(GUIDEE, AdresseVoiture(ville = "Val-Songe")), it) },
                vignette = { Vignette(h = HABILLAGE_AUTORADIO, vue = vignette(id(SorteFrise.Station, "Station de la Vallée"), prix = PRIX_VALLEE), onToucher = {}, onAjouterEtape = {}) },
                vignetteX = FRISE.points.first { it.sorte == SorteFrise.Station }.x.toFloat(),
            )
        }
        assertTrue(r.cibles.contains("Ajouter en étape"))
        // La vignette se touche en entier : ses textes sont réunis sous sa cible.
        assertTrue(r.textes.any { "1,689 €" in it && "rupture" in it && "12 place du Marché" in it })
    }

    @Test fun jonctionSortie() {
        val t = GUIDEE.copy(virage = VirageTrame("arrow-right-top", 600, "Sortie 17 · Saint-Imaginaire", rue = "A 99"), jonction = SORTIE, route = RouteTrame("A 99", 130))
        val jx = JonctionAffichee(SORTIE, 600.0)
        val r = capture {
            Montage(
                gauche = { ColonneGuidage(guidage(t, jx = jx), it) },
                milieu = { CadreJonction(JonctionModele.vue(SORTIE, 600.0, t.virage), it) },
                frise = false,
            )
        }
        assertTrue(r.textes.any { it.contains("après la sortie") })
        assertTrue(r.textes.any { it.contains("Tournez à droite") })
    }

    @Test fun jonctionRondPoint() {
        val t = GUIDEE.copy(virage = VirageTrame("rotate-left", 60, "Au rond-point, 3e sortie", rue = "Rue des Écoles"), jonction = ROND_POINT, route = RouteTrame("Avenue de la Gare", 50))
        val jx = JonctionAffichee(ROND_POINT, 60.0)
        // Croquis 88 : le rond-point vu de dessus, la voiture à 60 m sur le tracé, la sortie à prendre dans sa pastille.
        val r = capture {
            Montage(
                gauche = { ColonneGuidage(guidage(t, AdresseVoiture(ville = "Val-Songe"), jx), it) },
                milieu = { CadreJonction(JonctionModele.vue(ROND_POINT, 60.0, t.virage), it) },
                frise = false,
            )
        }
        assertTrue(r.textes.any { it.contains("après le rond-point") })
    }

    @Test fun jonctionCarrefourComplique() {
        val t = GUIDEE.copy(virage = VirageTrame("arrow-top-right", 50, "Serrez à droite", rue = "Rue des Tilleuls"), jonction = PATTE_OIE, route = RouteTrame("Rue des Tilleuls", 50))
        val jx = JonctionAffichee(PATTE_OIE, 50.0)
        val r = capture {
            Montage(
                gauche = { ColonneGuidage(guidage(t, jx = jx), it) },
                milieu = { CadreJonction(JonctionModele.vue(PATTE_OIE, 50.0, t.virage), it) },
                frise = false,
            )
        }
        assertTrue(r.textes.any { it.contains("après le carrefour") })
    }

    /** Sans la jonction au milieu : la sortie et ses écussons dans la colonne, la consigne longue qui défile. */
    @Test fun colonneSortieLongue() {
        val t = GUIDEE.copy(virage = VirageTrame("arrow-top-right", 1_200, "Prenez la sortie 17 vers Saint-Imaginaire, Valombre et la zone d'activités des Peupliers",
            direction = "Saint-Imaginaire, Valombre", numeros = listOf("N 999", "D 999"), sortie = "17", voies = "s,s,sb*b,b*b"))
        val r = capture { Montage(gauche = { ColonneGuidage(guidage(t), it) }, milieu = { CadreJonction(JonctionModele.vue(SORTIE.copy(m = 1_200), 1_200.0, t.virage), it) }) }
        assertTrue(r.textes.any { it == "direction Saint-Imaginaire, Valombre" })
    }

    @Test fun radarRouge() { capture { Montage(gauche = { ColonneGuidage(guidage(GUIDEE), it) }, milieu = { CadreRadar(RADAR_ROUGE, it) }) } }

    @Test fun radarFeuEtSansTelephone() {
        capture {
            Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CadreRadar(FEU, Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CadreRadar(SANS_TELEPHONE, Modifier.fillMaxWidth().weight(1f))
                    CadreRadar(RADAR_ROUGE.copy(panneau = PanneauRadar.PassageANiveau, quoi = "Passage à niveau", message = "ne vous engagez pas si ça sonne", niveau = NiveauRadar.Ambre), Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }

    /** Les autres vignettes, côte à côte. */
    @Test fun vignettes() {
        val r = capture {
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                    Vignette(h = HABILLAGE_AUTORADIO, vue = vignette(id(SorteFrise.Radar, "Radar fixe 90")), onToucher = {})
                    Vignette(h = HABILLAGE_AUTORADIO, vue = vignette(id(SorteFrise.Bouchon, "+6 min"), depuis = 4_500), onToucher = {})
                    Vignette(h = HABILLAGE_AUTORADIO, vue = vignette(id(SorteFrise.Peage, "péage")), flecheX = 0.15f, onToucher = {})
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                    Vignette(h = HABILLAGE_AUTORADIO, vue = vignette(id(SorteFrise.Etape, "Boulangerie du Marché")), onToucher = {})
                    Vignette(h = HABILLAGE_AUTORADIO, vue = vignette(FRISE.points.first { it.sorte == SorteFrise.Arrivee }.id), onToucher = {})
                    Vignette(h = HABILLAGE_AUTORADIO, vue = vignette(id(SorteFrise.Station, "Relais des Peupliers"), prix = null), flecheX = 0.85f, onToucher = {})
                }
            }
        }
        assertTrue(r.textes.any { "prix indisponibles" in it })
        assertTrue(r.textes.any { "Vous" in it && "96 km/h" in it })
        assertEquals(6, r.cibles.count { it == "Garder la vignette" })
    }

    /** La station pendant la demande des prix, et une station au nom long (sur deux lignes, jamais coupé au milieu du prix). */
    @Test fun vignettesStations() {
        val r = capture {
            Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                Vignette(h = HABILLAGE_AUTORADIO, vue = vignette(id(SorteFrise.Station, "Station de la Vallée"), attendre = true), onToucher = {}, onAjouterEtape = {})
                Vignette(h = HABILLAGE_AUTORADIO, vue = vignette(id(SorteFrise.Station, "Station de la Vallée"), prix = PRIX_VALLEE), onToucher = {}, onAjouterEtape = {})
            }
        }
        assertTrue(r.textes.any { "prix…" in it })
        assertEquals(2, r.cibles.count { it == "Ajouter en étape" })
    }

    @Test fun degradeEtArrivee() {
        val v = guidage(GUIDEE.copy(virage = GUIDEE.virage!!.copy(texte = "Tournez à droite sur l'avenue des Tilleuls, direction le centre commercial des Peupliers")))
        val degrade = v.copy(etat = EtatColonne.Degrade, virage = v.virage!!.copy(approx = true, puis = "Avenue des Tilleuls"), degrade = VueDegrade("mode dégradé", "GPS de l'autoradio", "annonces un peu plus tôt, distances arrondies"))
        capture {
            Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ColonneGuidage(degrade, Modifier.width(286.dp).fillMaxHeight())
                ColonneGuidage(VueGuidage(EtatColonne.Arrivee, "guidage", arrive = "Bureau", bandeauRetour = "✓ téléphone sur le socle · sa carte reprend le guidage vers Bureau"), Modifier.width(286.dp).fillMaxHeight())
            }
        }
    }
}

/**
 * Le gabarit de l'écran Route du croquis 68 (planche 1024 × 600) : barre du haut, trois colonnes (286, milieu, 220),
 * la frise sous le milieu et la colonne de droite, les lanceurs. Ce qui n'est pas de ce lot : des cases muettes.
 */
@Composable
private fun Montage(
    gauche: @Composable (Modifier) -> Unit,
    milieu: (@Composable (Modifier) -> Unit)? = null,
    frise: Boolean = true,
    vignette: (@Composable () -> Unit)? = null,
    vignetteX: Float = 0.5f,
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte("Igor · Route", 20, Couleurs.texte)
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.width(286.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Muette("vitesse", Modifier.fillMaxWidth().height(92.dp))
                    gauche(Modifier.fillMaxWidth().weight(1f))
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val m = Modifier.weight(1f).fillMaxHeight()
                            Box(m.clip(RoundedCornerShape(16.dp))) { if (milieu != null) milieu(Modifier.fillMaxSize()) else Muette("vue du milieu", Modifier.fillMaxSize()) }
                            Muette("téléphone · messages · musique", Modifier.width(220.dp).fillMaxHeight())
                        }
                        if (frise) Muette("frise « devant vous » (lot E2)", Modifier.fillMaxWidth().height(104.dp))
                    }
                    if (vignette != null) PoseVignette(vignetteX, vignette)
                }
            }
            Muette("lanceurs", Modifier.fillMaxWidth().height(72.dp))
        }
    }
}

/** La vignette au-dessus de son point de la frise (la piste court sur toute la largeur de la frise). */
@Composable
private fun BoxScope.PoseVignette(x: Float, vignette: @Composable () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.matchParentSize()) {
        val l = (maxWidth - 28.dp) * x + 14.dp - LARGEUR_VIGNETTE / 2
        Box(Modifier.align(Alignment.BottomStart).padding(start = l.coerceIn(0.dp, maxWidth - LARGEUR_VIGNETTE), bottom = 62.dp)) { vignette() }
    }
}

@Composable
private fun Muette(nom: String, modifier: Modifier) {
    Carte(modifier) { Texte(nom, 13, Couleurs.sourd, lignes = 1) }
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

/** L'autoradio, 1024 × 600 à 160 dpi. */
class Guidage1024Shots : CapturesGuidage(gabarit(1024, 600, 160, Density.MEDIUM))

/** L'autoradio, 1280 × 720 à 240 dpi (853 × 480 dp). */
class Guidage1280Shots : CapturesGuidage(gabarit(1280, 720, 240, Density.HIGH))
