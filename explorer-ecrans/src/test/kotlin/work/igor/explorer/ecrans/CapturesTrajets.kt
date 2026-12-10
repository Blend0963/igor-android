package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Arret
import work.igor.commun.explorer.Depart
import work.igor.commun.explorer.Departs
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.LigneDeStation
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Profil
import work.igor.commun.explorer.Sentier
import work.igor.commun.explorer.SentierInfo
import work.igor.commun.explorer.Souvenir
import work.igor.commun.explorer.Souvenirs
import work.igor.commun.explorer.Station
import work.igor.commun.explorer.TraceGpx
import work.igor.commun.explorer.TracesGardees
import work.igor.explorer.ecrans.panneaux.MesTraces
import work.igor.explorer.ecrans.panneaux.OuvertTrace
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import work.igor.commun.explorer.Trajet
import work.igor.commun.explorer.TrajetLocal
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.ModeExplorer
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice
import java.time.ZoneId
import java.time.ZonedDateTime

/** Les panneaux des transports, des sentiers, des souvenirs, des trajets et le mode trajet, avec les données du croquis 59. */
internal object DonneesTrajets {
    val zone: ZoneId = ZoneId.of("Europe/Paris")
    fun a(j: Int, h: Int, m: Int): Long = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()
    /** Jeudi 3 décembre 2026, 17 h 42 (l'heure du croquis). */
    val maintenant = a(3, 17, 42)
    val defense = PointGeo(48.8919, 2.2380)

    private fun ligne(n: Int, depart: PointGeo, pas: Double): List<PointGeo> = List(n) { i ->
        PointGeo(depart.lat + pas * i * (0.6 + 0.4 * Math.sin(i / 3.0)), depart.lon + pas * i * (1 + 0.5 * Math.cos(i / 4.0)))
    }

    fun transport(e: ExplorerEtat) = e.also {
        val station = Station(defense, "rer", "#E2231A", "A", "A 1 T2", listOf(
            LigneDeStation("rer", "A", "#E2231A"), LigneDeStation("subway", "1", "#FFCD00"), LigneDeStation("tram", "T2", "#00A88F")))
        e.transports.choisis(defense, "La Défense", station)
        fun d(mode: String, l: String, c: String, tc: String, dir: String, min: Int) = Depart(mode, l, c, tc, dir, "17:%02d".format(42 + min), min, true, 0, "")
        e.transports.departs.value = Departs(true, true, null, Arret("stop_area:IDFM:71517", "La Défense"), listOf(
            d("RER", "A", "#E2231A", "#FFFFFF", "Cergy-le-Haut", 3), d("RER", "A", "#E2231A", "#FFFFFF", "Cergy-le-Haut", 12),
            d("RER", "A", "#E2231A", "#FFFFFF", "Boissy-Saint-Léger", 6), d("RER", "A", "#E2231A", "#FFFFFF", "Boissy-Saint-Léger", 15),
            d("Métro", "1", "#FFCD00", "#111111", "Château de Vincennes", 2), d("Métro", "1", "#FFCD00", "#111111", "Château de Vincennes", 5),
            d("Tram", "T2", "#00A88F", "#FFFFFF", "Pont de Bezons", 8),
        ), emptyList(), "prim")
        e.panneaux.ouvre(Panneau.TRANSPORT)
    }

    fun sentier(e: ExplorerEtat) = e.also {
        val s = e.sentiers
        s.maintenant = { a(3, 11, 5) }; s.zone = zone
        val tr = ligne(40, PointGeo(45.90, 6.86), 0.0012)
        val st = Sentier("r9", "Tour du lac", "GR 96", "nwn", "#E5323B", listOf(tr))
        s.visibles.value = listOf(st)
        s.choisisSentier(st)
        s.sentier.value = SentierInfo("r9", "nwn", null, mapOf("distance" to "11.4", "from" to "Annecy", "to" to "Talloires", "ascent" to "540", "descent" to "520",
            "osmc:symbol" to "red:white:red_bar", "operator" to "FFRandonnée", "wikipedia" to "fr:GR 96"))
        s.ficheMot.value = null
        s.profil.value = Profil(List(60) { 450 + 180 * Math.sin(it / 9.0) + 60 * Math.sin(it / 2.5) + it * 2.0 }, 540.0, 520.0)
        s.igor.value = "Facile, un peu plus de 4 h 30 de marche. Partez avant midi. Eau à Menthon, toilettes au port de Talloires ; ne manquez pas le belvédère."
        e.panneaux.ouvre(Panneau.SENTIER)
    }

    fun randonnee(e: ExplorerEtat) = e.also {
        val s = e.sentiers
        s.gardees.value = listOf(
            TraceGpx("Boucle du Semnoz", listOf(ligne(30, PointGeo(45.8, 6.1), 0.001)), emptyList(), 12.4, 610.0),
            TraceGpx("GR 96 · Tour du lac", listOf(ligne(30, PointGeo(45.9, 6.8), 0.001)), emptyList(), 11.4, 540.0, TracesGardees.COULEURS[1]),
            TraceGpx("Crêtes du Parmelan, par le plateau et la grotte", listOf(ligne(30, PointGeo(45.95, 6.3), 0.001)), emptyList(), 9.8, 720.0,
                TracesGardees.COULEURS[3], visible = false),
        )
        e.panneaux.ouvre(Panneau.SENTIER)
    }

    fun souvenir(e: ExplorerEtat, image: ByteArray?) = e.also {
        val s = e.souvenirs
        s.zone = zone
        val prise = a(3, 17, 42) / 1000 - 86_400 * 4 + 3600
        val photos = List(5) { Souvenir(it + 1L, PointGeo(48.8566 + it * 0.0001, 2.3522), prise + it * 60, "IMG_20261129_18${40 + it}.jpg") }
        s.souvenirs.value = Souvenirs(true, photos, 5, 5, 0)
        s.ouvre(photos[1])
        s.image.value = image
        e.panneaux.ouvre(Panneau.SOUVENIR)
    }

    private fun trajet(cle: String, src: String, debut: Long, minutes: Int, km: Double, obd: Map<String, String> = emptyMap(), n: Int = 30, d: PointGeo = defense) =
        Trajet(cle, src, debut, debut + minutes * 60_000L, km * 1000, minutes * 60.0, d, null, obd, ligne(n, d, 0.002))

    fun trajets(e: ExplorerEtat) = e.also {
        val t = e.trajets
        t.maintenant = { maintenant }; t.zone = zone
        t.liste.value = listOf(
            trajet("0123456789abcdef0001", "autoradio", a(3, 8, 51), 24, 13.1, mapOf("fuel_l" to "1.1")),
            trajet("0123456789abcdef0002", "telephone", a(2, 18, 2), 11, 4.2, n = 12, d = PointGeo(48.85, 2.30)),
            trajet("0123456789abcdef0003", "autoradio", a(2, 10, 15), 29, 21.7, mapOf("fuel_l" to "1.6", "cout" to "2.90"), d = PointGeo(48.95, 2.10)),
            trajet("0123456789abcdef0004", "autoradio", a(1, 7, 58), 41, 38.0, mapOf("fuel_l" to "2.7")),
        )
        t.enAttente.value = listOf(TrajetLocal("t1", a(3, 17, 24), a(3, 17, 42), 12_400.0, ligne(25, PointGeo(48.87, 2.25), 0.002)))
        e.panneaux.ouvre(Panneau.TRAJETS)
    }

    fun unTrajet(e: ExplorerEtat) = trajets(e).also {
        e.trajets.choisi.value = e.trajets.liste.value[2]
        e.panneaux.ouvre(Panneau.TRAJET)
    }

    fun modeTrajet(e: ExplorerEtat) = e.also {
        val t = e.trajetEnCours
        t.maintenant = { maintenant }
        t.debut.value = maintenant - 18 * 60_000
        t.distanceM.value = 12_400.0
        t.horsLigne.value = true
        e.carte.recoitPosition(PositionCarte(defense, 90.0, 47 / 3.6, 5.0, maintenant))
        e.passeEnMode(ModeExplorer.TRAJET)
    }
}

private object RienTrajets : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
}

@Composable
private fun EcranTrajets(etat: ExplorerEtat) = Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
    EcranExplorer(etat, ContexteExplorer(null, CarteFactice(), RienTrajets)) { FondFactice(Eclairage.NUIT) }
}

/** La liste « Mes tracés » seule, un tracé ouvert (le deuxième). */
@Composable
private fun ListeMesTraces(o: OuvertTrace) = Box(Modifier.fillMaxSize().background(Couleurs.carte).padding(16.dp)) {
    val e = DonneesTrajets.randonnee(ExplorerEtat())
    MesTraces(e.sentiers, e.sentiers.gardees.value[1].nom to o)
}

/** Une photo de remplacement (un dégradé du soir), en PNG, pour la visionneuse. */
private fun photo(): ByteArray? = runCatching {
    val b = android.graphics.Bitmap.createBitmap(512, 340, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b)
    val p = android.graphics.Paint()
    p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 340f, intArrayOf(0xFF2B3A67.toInt(), 0xFFE2A94A.toInt(), 0xFF3A2A1E.toInt()), floatArrayOf(0f, 0.62f, 1f),
        android.graphics.Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, 512f, 340f, p)
    p.shader = null; p.color = 0xFF1B1A18.toInt()
    c.drawRect(0f, 250f, 512f, 340f, p)
    val o = java.io.ByteArrayOutputStream()
    b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o)
    o.toByteArray()
}.getOrNull()

/** Le téléphone (Pixel 5). */
class TrajetsShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    /** Croquis 59, image 5 : une gare, ses passages en temps réel, la phrase d'Igor. */
    @Test fun gare() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.transport(ExplorerEtat())) }
    /** Inventaire § 14 : un sentier, sa fiche, son profil, « Partir avant… ». */
    @Test fun sentier() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.sentier(ExplorerEtat())) }
    /** Inventaire § 14 : la randonnée, les tracés GPX gardés. */
    @Test fun randonnee() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.randonnee(ExplorerEtat())) }
    /** « Mes tracés » : la palette ouverte sous un tracé, puis son renommage (conception GPS, § 4). */
    @Test fun mesTracesCouleur() = paparazzi.snapshot { ListeMesTraces(OuvertTrace.COULEUR) }
    @Test fun mesTracesRenommer() = paparazzi.snapshot { ListeMesTraces(OuvertTrace.NOM) }
    @Test fun mesTracesSupprimer() = paparazzi.snapshot { ListeMesTraces(OuvertTrace.SUPPRIMER) }
    /** Inventaire § 18 : la visionneuse des souvenirs. */
    @Test fun souvenir() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.souvenir(ExplorerEtat(), photo())) }
    /** Souvenirs sans Nextcloud. */
    @Test fun souvenirsSansNextcloud() = paparazzi.snapshot {
        EcranTrajets(ExplorerEtat().also { it.souvenirs.message.value = "Souvenirs : réglez Nextcloud dans les options d'Igor."; it.panneaux.ouvre(Panneau.SOUVENIR) })
    }
    /** Croquis 59, image 9 : mes trajets. */
    @Test fun mesTrajets() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.trajets(ExplorerEtat())) }
    /** Un trajet de la liste. */
    @Test fun unTrajet() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.unTrajet(ExplorerEtat())) }
    /** Croquis 59, image 8 : le mode trajet (socle). */
    @Test fun modeTrajet() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.modeTrajet(ExplorerEtat())) }
}

/** L'autoradio, 1024 × 600 (160 dpi). */
class TrajetsAutoradioShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Test fun gare() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.transport(ExplorerEtat())) }
    @Test fun sentier() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.sentier(ExplorerEtat())) }
    @Test fun randonnee() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.randonnee(ExplorerEtat())) }
    @Test fun mesTrajets() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.trajets(ExplorerEtat())) }
    @Test fun modeTrajet() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.modeTrajet(ExplorerEtat())) }
}

/** L'autoradio, 1280 × 720 à 240 dpi (853 × 480 dp) : le mode trajet, le plus serré. */
class TrajetsAutoradio1280Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Test fun modeTrajet() = paparazzi.snapshot { EcranTrajets(DonneesTrajets.modeTrajet(ExplorerEtat())) }
}
