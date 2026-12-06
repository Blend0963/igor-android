package work.igor.voiture.conduite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.Memoire

/** Une mémoire en mémoire vive. */
class MemoireEssai : Memoire {
    val valeurs = mutableMapOf<String, String>()
    override fun lit(cle: String): String? = valeurs[cle]
    override fun ecrit(cle: String, valeur: String?) { if (valeur == null) valeurs.remove(cle) else valeurs[cle] = valeur }
}

/** Le rapport engagé, appris en roulant. Une boîte inventée : 8, 15, 23, 32, 41 et 50 km/h pour 1 000 tr/min. */
class RapportTest {
    private val boite = listOf(8.0, 15.0, 23.0, 32.0, 41.0, 50.0)

    /** Roule [secondes] dans le rapport de rang [n] (1 à 6) à [regime], deux relevés par seconde. */
    private fun RapportAppris.roule(n: Int, regime: Double, depuis: Long, secondes: Int): Long {
        var t = depuis
        repeat(secondes * 2) { mesure(boite[n - 1] * regime / 1000, regime, t); t += 500 }
        return t
    }

    /** Un peu de chaque rapport, plusieurs fois, à des régimes variés. */
    private fun RapportAppris.apprendTout(): Long {
        var t = 1_000L
        repeat(4) { tour ->
            for (n in 1..6) t = roule(n, 1500.0 + 200 * tour + 50 * n, t, 8)
            // un passage débrayé entre deux tours : la vitesse ne colle à rien
            mesure(20.0, 2500.0, t); t += 500
        }
        return t
    }

    @Test fun `sans rien appris le rapport est inconnu`() {
        val r = RapportAppris()
        assertEquals(Engage.Inconnu, r.mesure(50.0, 2000.0, 0))
        assertTrue(r.paliers.isEmpty())
    }

    @Test fun `appris en roulant six paliers proches de la boite`() {
        val r = RapportAppris()
        r.apprendTout()
        assertEquals(6, r.paliers.size)
        r.paliers.zip(boite).forEach { (appris, vrai) -> assertEquals(vrai, appris, vrai * 0.02) }
        assertTrue(r.complet)
    }

    @Test fun `le rapport engage est le palier qui colle`() {
        val r = RapportAppris()
        r.apprendTout()
        assertEquals(4, (r.engage(32.0 * 2.1, 2100.0) as Engage.Rapport).n)
        assertEquals(1, (r.engage(8.0 * 1.5, 1500.0) as Engage.Rapport).n)
        assertEquals(6, (r.engage(50.0 * 2.6, 2600.0) as Engage.Rapport).n)
    }

    @Test fun `point mort sous 5 kmh ou quand rien ne colle`() {
        val r = RapportAppris()
        r.apprendTout()
        assertEquals(Engage.PointMort, r.engage(3.0, 900.0))
        // Entre la 2e (15) et la 3e (23) : 19 km/h pour 1 000 tr/min, rien ne colle : débrayé.
        assertEquals(Engage.PointMort, r.engage(19.0 * 2.0, 2000.0))
        // Moteur au ralenti en roue libre.
        assertEquals(Engage.PointMort, r.engage(60.0, 800.0))
        assertEquals(Engage.Inconnu, r.engage(null, 2000.0))
    }

    @Test fun `un regime qui bouge ne s'apprend pas`() {
        val r = RapportAppris()
        var t = 0L
        // L'embrayage patine : le rapport vitesse / régime change sans cesse.
        repeat(200) { i -> r.mesure(30.0 + (i % 7) * 3, 2000.0 - (i % 5) * 150, t); t += 500 }
        assertTrue(r.paliers.isEmpty())
    }

    @Test fun `quelques mesures egarees ne font pas un palier`() {
        val r = RapportAppris()
        r.apprendTout()
        // Trois secondes stables à un rapport qui n'existe pas (19) : une fois, pas assez pour compter.
        r.roulePas(19.0, 2000.0, 1_000_000L, 3)
        assertEquals(6, r.paliers.size)
        assertFalse(r.paliers.any { it in 18.0..20.0 })
    }

    private fun RapportAppris.roulePas(k: Double, regime: Double, depuis: Long, secondes: Int) {
        var t = depuis
        repeat(secondes * 2) { mesure(k * regime / 1000, regime, t); t += 500 }
    }

    @Test fun `la sixieme rarement prise numerote quand meme depuis la premiere`() {
        val r = RapportAppris()
        var t = 1_000L
        repeat(4) { for (n in 1..5) t = r.roule(n, 1800.0, t, 8) }
        assertEquals(5, r.paliers.size)
        assertFalse(r.complet)
        assertEquals(5, (r.engage(41.0 * 2.0, 2000.0) as Engage.Rapport).n)
    }

    @Test fun `le souvenir se garde et se relit`() {
        val memoire = MemoireEssai()
        val r = RapportAppris(memoire)
        r.apprendTout()
        val relu = RapportAppris(memoire)
        assertEquals(r.paliers.size, relu.paliers.size)
        r.paliers.zip(relu.paliers).forEach { (a, b) -> assertEquals(a, b, 0.01) }
        assertEquals(3, (relu.engage(23.0 * 2.0, 2000.0) as Engage.Rapport).n)
    }

    @Test fun `un souvenir illisible est ignore`() {
        val memoire = MemoireEssai()
        memoire.ecrit(RapportAppris.CLE, "n'importe quoi;12:x|-3:4|NaN:2")
        val r = RapportAppris(memoire)
        assertTrue(r.paliers.isEmpty())
    }

    @Test fun `les rapports saisis a la main passent avant l'apprentissage`() {
        val r = RapportAppris(manuels = listOf(9.0, 17.0, 26.0))
        assertEquals(listOf(9.0, 17.0, 26.0), r.paliers)
        assertEquals(2, (r.engage(17.0 * 2.0, 2000.0) as Engage.Rapport).n)
        r.apprendTout()
        assertEquals(listOf(9.0, 17.0, 26.0), r.paliers)
        // Retirés : l'apprentissage reprend la main.
        r.manuels = null
        assertEquals(6, r.paliers.size)
    }

    @Test fun `des rapports saisis faux sont refuses`() {
        assertNull(Boite.valide(listOf(15.0, 8.0)))
        assertNull(Boite.valide(listOf(8.0, 8.1)))
        assertNull(Boite.valide(listOf(0.0, 8.0)))
        assertNull(Boite.valide(emptyList()))
        assertNull(Boite.valide((1..7).map { it * 10.0 }))
        val r = RapportAppris(manuels = listOf(15.0, 8.0))
        assertNull(r.manuels)
    }

    @Test fun `la saisie se lit a la francaise`() {
        assertEquals(listOf(8.0, 15.5, 23.0), Boite.lit("8 ; 15,5 ; 23"))
        assertEquals(listOf(8.0, 15.5), Boite.lit("8 15.5"))
        assertNull(Boite.lit("8 ; quinze"))
        assertNull(Boite.lit(""))
        assertEquals("8 ; 15,5 ; 23", Boite.texte(listOf(8.0, 15.5, 23.0)))
    }

    @Test fun `oublier efface ce qui est appris`() {
        val memoire = MemoireEssai()
        val r = RapportAppris(memoire)
        r.apprendTout()
        r.oublie()
        assertTrue(r.paliers.isEmpty())
        assertNull(memoire.lit(RapportAppris.CLE))
    }

    @Test fun `le rapport se dit 1re 2e`() {
        assertEquals("1re", Engage.Rapport(1, 8.0).ordinal)
        assertEquals("4e", Engage.Rapport(4, 32.0).ordinal)
    }

    @Test fun `juste reinstalle sur l'autoroute en 6e le rapport reste inconnu pas 3e`() {
        // Retour de route (6 décembre) : application réinstallée (rien d'appris), 130 km/h en 6e, affiché « 3e ».
        val r = RapportAppris()
        val t = r.roule(6, 2600.0, 1_000L, 60)
        assertEquals(1, r.paliers.size)
        assertEquals(Engage.Inconnu, r.engage(130.0, 2600.0))
        assertEquals(Engage.Inconnu, r.mesure(130.0, 2600.0, t))
    }

    @Test fun `tant que la boite n'est pas toute apprise aucun numero n'est devine`() {
        val r = RapportAppris()
        var t = 1_000L
        // 1re, 4e et 6e seulement : l'ancienne règle disait 1, 2, 3.
        repeat(4) { for (n in listOf(1, 4, 6)) t = r.roule(n, 1800.0, t, 8) }
        assertEquals(3, r.paliers.size)
        assertFalse(r.complet)
        assertEquals(Engage.Inconnu, r.engage(50.0 * 2.0, 2000.0))
        assertEquals(Engage.Inconnu, r.engage(32.0 * 2.0, 2000.0))
        // Arrêté : point mort, même sans numéro.
        assertEquals(Engage.PointMort, r.engage(3.0, 800.0))
    }

    @Test fun `la premiere jamais apprise ne decale pas les autres`() {
        val r = RapportAppris()
        var t = 1_000L
        repeat(4) { for (n in 2..6) t = r.roule(n, 1800.0, t, 8) }
        assertEquals(5, r.paliers.size)
        // En 3e (23 km/h pour 1 000 tr/min) : « 3e », pas « 2e ».
        assertEquals(3, (r.engage(23.0 * 2.0, 2000.0) as Engage.Rapport).n)
        assertEquals(6, (r.engage(50.0 * 2.0, 2000.0) as Engage.Rapport).n)
    }

    @Test fun `un rapport du milieu jamais appris rend les suivants inconnus`() {
        val r = RapportAppris()
        var t = 1_000L
        repeat(4) { for (n in listOf(1, 2, 4, 5, 6)) t = r.roule(n, 1800.0, t, 8) }
        assertEquals(listOf(1, 2, null, null, null), Boite.rangs(r.paliers, 6))
        assertEquals(2, (r.engage(15.0 * 2.0, 2000.0) as Engage.Rapport).n)
        assertEquals(Engage.Inconnu, r.engage(32.0 * 2.0, 2000.0))
    }

    @Test fun `les rangs ne se devinent que d'une boite qui s'etage`() {
        assertEquals(listOf(1, 2, 3, 4, 5, 6), Boite.rangs(boite, 6))
        assertEquals(listOf(1, 2, 3), Boite.rangs(listOf(8.0, 15.0, 23.0), 6))
        // Rien de court : ni 1re ni 2e, aucun numéro (l'autoroute juste après une réinstallation).
        assertEquals(listOf<Int?>(null), Boite.rangs(listOf(52.0), 6))
        assertEquals(listOf(null, null), Boite.rangs(listOf(32.0, 52.0), 6))
        // 1re puis un grand saut : la 1re seule est sûre.
        assertEquals(listOf(1, null, null), Boite.rangs(listOf(8.0, 32.0, 52.0), 6))
        // L'écart grandit au lieu de diminuer (5e manquante) : la suite n'est plus sûre.
        assertEquals(listOf(1, 2, 3, 4, null), Boite.rangs(listOf(8.0, 15.0, 23.0, 32.0, 50.0), 6))
        // Jamais plus de rapports que la boîte n'en a.
        assertEquals(listOf(1, 2, 3, null), Boite.rangs(listOf(8.0, 15.0, 23.0, 32.0), 3))
    }

    @Test fun `toute la boite apprise numerote de 1 a 6`() {
        val r = RapportAppris()
        r.apprendTout()
        assertTrue(r.complet)
        assertEquals(6, (r.engage(50.0 * 2.0, 2000.0) as Engage.Rapport).n)
        assertEquals(3, (r.engage(23.0 * 2.0, 2000.0) as Engage.Rapport).n)
    }

    @Test fun `debrayer en roulant garde le rapport trois secondes`() {
        val r = RapportAppris()
        var t = r.apprendTout()
        t = r.roule(3, 2000.0, t, 2)
        // Débrayé à 46 km/h : le moteur retombe au ralenti, la vitesse reste.
        assertEquals(3, (r.mesure(46.0, 700.0, t) as Engage.Rapport).n)
        assertEquals(3, (r.mesure(45.0, 700.0, t + 2_400) as Engage.Rapport).n)
        // Au-delà : roue libre, point mort.
        assertEquals(Engage.PointMort, r.mesure(44.0, 700.0, t + 3_100))
        // Arrêté : point mort tout de suite.
        t = r.roule(1, 1500.0, t + 4_000, 2)
        assertEquals(Engage.PointMort, r.mesure(3.0, 800.0, t))
    }
}
