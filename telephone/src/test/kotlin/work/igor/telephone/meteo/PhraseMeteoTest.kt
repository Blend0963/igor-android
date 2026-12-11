package work.igor.telephone.meteo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.meteo.AirMeteo
import work.igor.commun.meteo.CouleurVigilance
import work.igor.commun.meteo.HeureMeteo
import work.igor.commun.meteo.JourMeteo
import work.igor.commun.meteo.LieuMeteo
import work.igor.commun.meteo.Maintenant
import work.igor.commun.meteo.MeteoComplete
import work.igor.commun.meteo.Pluie15
import work.igor.commun.meteo.RisqueVigilance
import work.igor.commun.meteo.Vigilance
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** La phrase d'en-tête de l'écran Météo, faite sur le téléphone sans modèle (conception § 5). Données inventées. */
class PhraseMeteoTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun a(h: Int, m: Int = 0, j: Int = 11) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val maintenant = a(16, 25)
    private val jeudi = LocalDate.of(2026, 12, 11)
    private fun heures(vararg mm: Double) = mm.mapIndexed { i, v -> HeureMeteo(a(17) + i * 3_600_000L, 8.0, if (v > 0) 61 else 3, true, if (v > 0) 70 else 5, v) }
    private fun jour(min: Double = 3.0, max: Double = 11.0, uv: Double = 1.0, rafales: Double = 30.0, d: LocalDate = jeudi) =
        JourMeteo(d, min, max, 3, 10, 0.0, uv, rafales, null, null)
    private fun m(
        code: Int = 3, pluie15: List<Pluie15> = emptyList(), heures: List<HeureMeteo> = heures(0.0, 0.0, 0.0), jours: List<JourMeteo> = listOf(jour()),
        vigilance: Vigilance? = null, air: AirMeteo? = null, rafales: Double? = 20.0,
    ) = MeteoComplete(LieuMeteo("ici", "Ici"), maintenant, "92", Maintenant(temp = 9.0, code = code, rafalesKmh = rafales), pluie15, heures, jours, air, null, vigilance, emptyList())

    private fun phrase(x: MeteoComplete, t: Long = maintenant) = PhraseMeteo.de(x, t, zone)

    @Test fun `pluie plus tard dans la journee, dite a l heure`() {
        assertEquals("Pluie vers 17 h.", phrase(m(heures = heures(0.8, 0.4, 0.0))))
    }

    @Test fun `pluie dans l heure, dite en minutes par les quarts d heure`() {
        val p = listOf(Pluie15(a(16, 30), 0.0), Pluie15(a(16, 45), 0.0), Pluie15(a(17, 0), 0.6))
        assertEquals("Pluie dans 35 min.", phrase(m(pluie15 = p)))
    }

    @Test fun `il pleut, et l on dit quand ca s arrete`() {
        val p = listOf(Pluie15(a(16, 15), 0.7), Pluie15(a(16, 30), 0.5), Pluie15(a(16, 45), 0.0))
        assertEquals("Il pleut ; ça s'arrête dans 20 min.", phrase(m(code = 61, pluie15 = p)))
        assertEquals("Il pleut ; ça s'arrête vers 19 h.", phrase(m(code = 61, heures = heures(0.8, 0.4, 0.0))))
        assertEquals("Il pleut, et pour un moment.", phrase(m(code = 63, heures = heures(0.8, 0.4, 0.3))))
        assertEquals("Il neige ; ça s'arrête vers 17 h.", phrase(m(code = 73, heures = heures(0.0))))
    }

    @Test fun `la vigilance orange passe avant tout, avec sa fin`() {
        val v = Vigilance(CouleurVigilance.ORANGE, listOf(RisqueVigilance("pluie-inondation", CouleurVigilance.JAUNE), RisqueVigilance("Vent", CouleurVigilance.ORANGE)), a(6, 0, 12), "meteofrance")
        assertEquals("Vigilance orange vent jusqu'à demain 6 h.", phrase(m(heures = heures(0.8), vigilance = v)))
        assertEquals("Vigilance orange vent jusqu'à 6 h.", phrase(m(vigilance = v), t = a(1, 0, 12)))
        assertEquals("Vigilance rouge.", phrase(m(vigilance = Vigilance(CouleurVigilance.ROUGE, emptyList(), null, "ha"))))
    }

    @Test fun `la vigilance jaune vient apres la pluie`() {
        val v = Vigilance(CouleurVigilance.JAUNE, listOf(RisqueVigilance("orages", CouleurVigilance.JAUNE)), null, "ha")
        assertEquals("Vigilance jaune orages.", phrase(m(vigilance = v)))
        assertEquals("Pluie vers 17 h.", phrase(m(vigilance = v, heures = heures(0.8))))
    }

    @Test fun `gel, rafales, UV, ou rien de special`() {
        assertEquals("Gelée cette nuit, jusqu'à -2°.", phrase(m(jours = listOf(jour(), jour(min = -2.4, d = jeudi.plusDays(1))))))
        assertEquals("Rafales jusqu'à 85 km/h.", phrase(m(rafales = 85.0)))
        assertEquals("UV forts aujourd'hui : protégez-vous.", phrase(m(jours = listOf(jour(uv = 7.0))), t = a(10)))
        assertEquals("Pas de pluie prévue.", phrase(m()))
    }

    @Test fun `un air mauvais s ajoute en seconde phrase`() {
        val air = AirMeteo(4, 70.0, 30.0, 40.0, 50.0, 20.0, "pm25")
        assertEquals("Pluie vers 17 h. Air mauvais : limitez l'effort dehors.", phrase(m(heures = heures(0.8), air = air)))
        assertEquals("Air très mauvais : limitez l'effort dehors.", phrase(m(air = air.copy(indice = 5))))
    }

    @Test fun `les mots du ciel, de l air et des pollens`() {
        assertEquals("Ensoleillé", Ciel.texte(0, true))
        assertEquals("Ciel clair", Ciel.texte(0, false))
        assertEquals("Pluie faible", Ciel.texte(61, true))
        assertEquals("Orage", Ciel.texte(95, true))
        assertNull(Ciel.texte(null, true))
        assertEquals(SorteCiel.PLUIE, Ciel.sorte(81))
        assertEquals(SorteCiel.NEIGE, Ciel.sorte(85))
        assertEquals("Mauvais", Ciel.air(4))
        assertEquals("particules fines (PM2,5)", Ciel.polluant("pm25"))
        assertEquals("Graminées", Ciel.pollen("graminees"))
        assertTrue(Ciel.heure(a(17, 30), zone) == "17 h 30" && Ciel.heure(a(6), zone) == "6 h")
    }
}
