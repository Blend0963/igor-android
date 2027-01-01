package work.igor.telephone.page205

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import java.time.Instant
import kotlin.math.sin
import org.junit.Rule
import org.junit.Test
import work.igor.commun.bourse.ActuBourse
import work.igor.commun.bourse.ArticleExplique
import work.igor.commun.bourse.ExplicationBourse
import work.igor.commun.bourse.PointBourse
import work.igor.commun.voiture.MoisDepenses
import work.igor.commun.voiture.SanteVoiture
import work.igor.commun.voiture.TrajetVu
import work.igor.commun.voiture.VoitureEnBref
import work.igor.telephone.ONGLET_BOURSE
import work.igor.telephone.ONGLET_VOITURE
import work.igor.telephone.Pliant
import work.igor.theme.SocleIgor

/** Le croquis 246 : Bourse, une valeur, un titre, Voiture. Titres et chiffres inventés. */
internal object Essai246 {
    private fun le(j: Int, h: Int, m: Int = 0) = PageEssai.le(j, h, m)
    val maintenant = PageEssai.maintenant; val zone = PageEssai.zone
    private fun a(t: String, s: String, q: Long, n: Int? = null) = ActuBourse(t, s, Instant.ofEpochMilli(q).toString(), "https://exemple.fr/$q", n = n)
    val luxe = a("Le luxe chute après des ventes décevantes", "Reuters", le(21, 10, 20), 1)
    val marches = ActusDeBourse(
        titres = listOf(a("L'Europe termine en baisse, le pétrole pèse", "Reuters", le(23, 17, 52)), a("La zone euro attend les chiffres de l'inflation", "AFP", le(23, 16, 10)), a("Wall Street ouvre en ordre dispersé", "Reuters", le(23, 15, 41))),
        marches = ExplicationBourse(listOf("Les Bourses européennes reculent : le pétrole remonte et ravive la crainte d'une inflation plus longue.", "Dans vos valeurs, Énergie en profite. Le CAC 40 est freiné par le luxe."), le(23, 17, 40), 4, listOf("Reuters", "AFP")),
        mots = mapOf("CAC 40" to "freiné par le luxe", "Or" to "stable, sans nouvelle marquante", "Énergie" to "portée par le pétrole"),
    )
    val valeur = marches.copy(
        valeur = ExplicationBourse(listOf("Le recul se joue lundi, quand deux groupes de luxe annoncent des ventes plus faibles. L'indice se reprend un peu mardi, avec les banques."), le(23, 17), 5, listOf("Reuters", "AFP", "Zonebourse")),
        nouvelles = listOf(luxe, a("Les banques portent la Bourse de Paris", "AFP", le(22, 14, 5), 2), a("Les valeurs à suivre à Paris", "Reuters", le(18, 8, 12))),
    )
    val jour = (0..60).map { val v = 12530.0 - it * 1.0 + 9 * sin(it * 1.3); PointBourse(le(23, 9) + it * 500_000L, v, v, v, v) }
    val semaine = (0..60).map { i -> val x = i / 60.0; val v = 7500 - (if (x < .6) x * 20 else if (x < .7) 12 + (x - .6) * 1100 else 122 - (x - .7) * 120) + 5 * sin(i * 1.1); PointBourse(le(17, 9) + i * 9_000_000L, v, v, v, v) }
    val article = ArticleExplique("Deux groupes de luxe annoncent des ventes en baisse au quatrième trimestre, surtout en Asie. Leurs actions perdent plus de 5 % et entraînent le CAC 40, où le luxe pèse lourd.",
        "Un indice suit surtout ses plus grosses entreprises : quand elles baissent ensemble, il baisse même si les autres montent.", listOf("CAC 40"))

    private fun t(id: String, d: Long, min: Int, km: Double, de: String, a: String, peages: Double?, litres: Double, gazole: Double) = TrajetVu(id, d, d + min * 60_000L, km, de, a, peages, false, litres, gazole, null, false)
    val trajets = listOf(t("a", le(22, 16, 36), 134, 212.0, "Belle-Rive", "Val-Songe", 9.0, 12.9, 22.85), t("b", le(20, 9), 130, 209.0, "Val-Songe", "Belle-Rive", 9.0, 13.1, 23.1), t("c", le(19, 15), 40, 34.0, "Val-Songe", "Val-Songe", null, 2.4, 3.05))
    private val sante = SanteVoiture(maintenant, 47, null, 214_380.0, "Peugeot 407", null, emptyList(), null, null, emptyList(), emptyList(), emptyList(), null)
    val voiture = EtatPageVoiture(VoitureEnBref.de(trajets, listOf(MoisDepenses("2026-12", 61.0, 127.0)), sante, maintenant, zone), null, "1 point à surveiller · batterie", 1, true)
}

abstract class BourseVoiture(appareil: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(appareil))
    private val e = Essai246
    private fun bourse(valeur: String?, periode: String, points: List<PointBourse>, actus: ActusDeBourse) = paparazzi.snapshot {
        PageEssai.Onglet(ONGLET_BOURSE) { PageBourse(EtatPageBourse(Suite.bourse, null, Suite.portefeuille, valeur, periode, points, null, false, false, actus), GestesBourse(), e.zone, e.maintenant) }
    }
    @Test fun marches() = bourse(null, "jour", e.jour, e.marches)
    @Test fun lecture() = bourse(null, "jour", e.jour, e.marches.copy(marches = null, marchesEnLecture = true, mots = emptyMap()))
    @Test fun valeur() = bourse("CAC 40", "semaine", e.semaine, e.valeur)
    @Test fun titre() = article(EtatArticle.Lu(e.article))
    @Test fun titreSansResume() = article(EtatArticle.Absent)
    @Composable private fun Fond(c: @Composable () -> Unit) = SocleIgor { Box(Modifier.fillMaxSize().fondSocle(LueurSocle(null)).padding(top = 30.dp)) { c() } }
    private fun article(x: EtatArticle) = paparazzi.snapshot { Fond { PageArticle(e.luxe, x, Suite.bourse.valeurs, e.maintenant, e.zone, {}, {}) } }
    @Test fun voiture() = paparazzi.snapshot { PageEssai.Onglet(ONGLET_VOITURE) { PageVoiture(e.voiture, GestesVoiture(), e.maintenant, e.zone) } }
    @Test fun voitureVide() = paparazzi.snapshot { PageEssai.Onglet(ONGLET_VOITURE) { PageVoiture(EtatPageVoiture(VoitureEnBref.de(emptyList(), null, null, e.maintenant, e.zone)), GestesVoiture(), e.maintenant, e.zone) } }
}
class BourseVoiturePlieesShots : BourseVoiture(Pliant.EXTERIEUR)
class BourseVoitureDeplieesShots : BourseVoiture(Pliant.DEPLIE)
