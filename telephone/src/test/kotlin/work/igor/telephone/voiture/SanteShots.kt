package work.igor.telephone.voiture

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.sin
import org.junit.Rule
import org.junit.Test
import work.igor.commun.voiture.*
import work.igor.telephone.coeur.Feuille
import work.igor.theme.fondIgor

/** « Santé de la voiture », la fiche d'un trajet et le dossier garage (croquis 245, A à C) ; données inventées. */
class SanteShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))
    private val zone = ZoneId.of("Europe/Paris")
    private fun a(mois: Int, jour: Int, h: Int, m: Int) = ZonedDateTime.of(2026, mois, jour, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val t = a(12, 31, 17, 0)
    private val dep = a(12, 28, 16, 36)
    private val code = a(12, 28, 17, 42)
    private fun br(i: Double) = sin(i * 1.7) * .5 + sin(i * .63 + 1) * .5

    private fun part(debut: Long, n: Int, de: Double, a: Double) = ReleveVoiture(debut, debut, n, buildMap {
        fun col(pid: String, f: (Double, Int) -> Double?) = put(pid, List(n) { f(de + (a - de) * it / n, it) })
        val choc = ((code - debut) / 1000).toInt()
        col("0D") { x, i -> if (i < 20) 0.0 else if (x < .1) 45 + br(i / 60.0) * 22 else if (x > .92) maxOf(0.0, 600 * (1 - x) + br(i / 60.0) * 8) else 126 + br(i / 80.0) * 7 }
        col("05") { x, i -> if (i % 10 != 0) null else if (x < .09) 18 + x / .09 * 70 else 88.0 + if (x > .55 && x < .62) 5 else 0 }
        col("0C") { x, i -> if (i < 20) 800.0 else 1900 + br(i / 9.0) * 60 + if (i in choc - 8..choc + 10) (i - choc + 8) * 28.0 else 0.0 }
        col("0B") { x, i -> if (i < 20) 101.0 else if (i in choc - 8..choc + 10) 215 - (i - choc + 8) * 6.0 else 130 + br(i / 7.0) * 25 }
        col("04") { _, i -> 60 + br(i / 11.0) * 34 }
        col("10") { _, i -> 71 + br(i / 11.0) * 20 }
        col("100") { _, i -> 14.1 + br(i / 100.0) * .12 }
    })
    private val moment = MomentVoiture("m1", code + 9_000, "vibre en accélérant", "v-1")
    private val defaut = CodeVu(code, "P0299", "Pression de suralimentation trop basse", false)
    private val releve = ReleveTrajet(dep, dep + 8_040_000, 86.0, 1, 4.0, 10.4, ResumeVoiture(9.0, 93.0, 14.1, 1.32, 2_410.0, 118.0, 110.0), ConsoTrajet(212.0, 6.4, 5.9), listOf(defaut), listOf(moment),
        listOf(part(dep, 2_900, 0.0, .43), part(dep + 3_600_000, 4_440, .45, 1.0)))
    private fun tendance(cle: String, etat: EtatTendance, ecart: Double?, vararg v: Double) = Tendance(cle, etat, ecart, a(10, 1, 0, 0), v.mapIndexed { i, x -> PointTendance(a(10, 1 + i, 8, 0), x) })
    private val sante = SanteVoiture(t, 47, a(9, 28, 8, 0), 214_380.0, "Peugeot 407 2.2 HDi", "VF3ABC12345678901",
        listOf(tendance("demarrage", EtatTendance.SURVEILLER, -0.8, 10.5, 10.4, 10.4, 10.3, 10.1, 10.2, 9.9, 9.8, 9.6), tendance("charge", EtatTendance.STABLE, 0.0, 14.1, 14.2, 14.1, 14.1, 14.0, 14.1, 14.1, 14.2, 14.1),
            tendance("montee", EtatTendance.STABLE, 0.0, 8.0, 9.0, 8.0, 9.0, 10.0, 9.0, 9.0, 8.0, 9.0), tendance("turbo", EtatTendance.PEU, null, 1.3, 1.34, 1.32), tendance("air", EtatTendance.STABLE, 0.0, 119.0, 117.0, 120.0, 118.0)),
        DiagVoiture(a(12, 31, 16, 50), true, listOf(CodePresent("P0299", "Pression de suralimentation trop basse", false)),
            listOf("Système carburant", "Composants", "Pression de suralimentation", "Capteur gaz d'échappement", "EGR / distribution variable").map { ControleAntipollution(it, true) } + ControleAntipollution("Filtre à particules", false)),
        a(12, 20, 10, 0), listOf(CodeSante(defaut, "v-1")), listOf(moment),
        listOf(EcheanceVoiture("Vidange", 4_200.0, 120.0, "ok"), EcheanceVoiture("Filtres", 9_800.0, null, "ok"), EcheanceVoiture("Distribution", 31_000.0, null, "ok"), EcheanceVoiture("Contrôle technique", null, 45.0, "ok")), 0.92)

    private fun page(c: @Composable () -> Unit) = paparazzi.snapshot { Box(Modifier.fillMaxSize().fondIgor().padding(top = 40.dp)) { c() } }
    private fun fiche(decalage: Int) = paparazzi.snapshot {
        Column(Modifier.fillMaxSize().fondIgor().padding(horizontal = 16.dp, vertical = 40.dp), Arrangement.spacedBy(14.dp)) {
            if (decalage == 0) DetailDepenses(TrajetVu("v-1", dep, dep + 8_040_000, 212.0, "Belle-Rive", "Val-Songe", 18.7, true, 7.8, 13.15, 86.0, true), null, t, zone)
            if (decalage == 0) CartesDuTrajet(releve, null, zone) {} else CarteCourbes(CourbesTrajet.de(releve.parts, releve.codes, releve.moments)!!, zone)
        }
    }

    @Test fun ficheHaut() = fiche(0)
    @Test fun ficheBas() = fiche(1)
    @Test fun moyenne() = page { Feuille({}) { SaisieMoyenne(releve.conso!!, null, false) {} } }
    @Test fun entree() = page { Column(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp)) { LigneSante(sante) {}; LigneSante(sante.copy(diag = null, tendances = sante.tendances.filter { it.etat == EtatTendance.STABLE })) {} } }
    @Test fun santeHaut() = page { VueSanteVoiture(sante.copy(diag = sante.diag!!.copy(voyant = false, codes = emptyList()), moments = emptyList()), null, t, zone, {}, {}, {}, {}) }
    @Test fun santeAvecCode() = page { VueSanteVoiture(sante.copy(tendances = sante.tendances.take(2)), null, t, zone, {}, {}, {}, {}) }
    @Test fun avantControle() = page { VueAvantControle(sante, t, zone) {} }
    @Test fun dossier() = page { VueDossier(sante, 3, OptionsDossier(), {}, t, zone, null, true, {}, {}, {}) }
    @Test fun pdf1() = pdf(0)
    @Test fun pdf2() = pdf(1)
    private fun pdf(n: Int) = paparazzi.snapshot {
        val ctx = LocalContext.current
        Canvas(Modifier.fillMaxSize()) {
            val g = PdfGarage(ctx)
            val pages = g.pages(DossierGarage.prepare(sante, listOf("v-1", "v-2"), mapOf("v-1" to releve, "v-2" to releve.copy(debut = dep - 86_400_000, parts = listOf(part(dep - 86_400_000, 3_000, 0.0, 1.0)))), OptionsDossier(), t, zone))
            drawIntoCanvas { c -> val k = size.width / PagesDossier.LARGEUR; c.nativeCanvas.save(); c.nativeCanvas.scale(k, k); c.nativeCanvas.clipRect(0f, 0f, PagesDossier.LARGEUR, PagesDossier.HAUTEUR); pages.getOrNull(n)?.let { g.dessine(c.nativeCanvas, it) }; c.nativeCanvas.restore() }
        }
    }
}
