package work.igor.commun.sport

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.SiteException
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.ClientMontre
import work.igor.commun.montre.Coloration
import work.igor.commun.montre.Fabrique
import work.igor.commun.montre.FaussePorte
import work.igor.commun.montre.Zones
import work.igor.connect.contrat.Flux
import kotlin.math.abs

/*
 * La carte Sport (croquis 95, conception du 11 décembre 2026) : tout ce qui se calcule sans Mapbox. Séances inventées
 * (Fabrique : une ligne droite vers le nord, un point par seconde, 3 m/s), lieux inventés.
 */

private fun proche(attendu: Double, obtenu: Double, marge: Double) =
    assertTrue("attendu $attendu ± $marge, obtenu $obtenu", abs(attendu - obtenu) <= marge)

/** Une ligne droite vers l'est (cap 90°), un point par seconde. */
private fun versLEst(n: Int, vitesse: Double = 3.0): Flux {
    val t = (0 until n).toList()
    val m = Fabrique.M_PAR_DEGRE * Math.cos(Math.toRadians(Fabrique.LAT0))
    return Flux(t = t, lat = t.map { Fabrique.LAT0 }, lon = t.map { Fabrique.LON0 + it * vitesse / m }, alt = t.map { 300.0 })
}

class MesuresTest {
    @Test fun `la couleur par defaut suit le sport`() {
        assertEquals(Mesure.Allure, Mesure.defaut("course"))
        assertEquals(Mesure.Allure, Mesure.defaut("trail"))
        assertEquals(Mesure.Allure, Mesure.defaut("marche"))
        assertEquals(Mesure.Pouls, Mesure.defaut("velo"))
        assertEquals(Mesure.Pouls, Mesure.defaut("vtt"))
        assertEquals(Mesure.Altitude, Mesure.defaut("randonnee"))
        assertEquals(Mesure.Vitesse, Mesure.defaut("natation"))
        assertEquals(Mesure.Vitesse, Mesure.defaut("autre"))
    }

    @Test fun `la puissance colore du froid au chaud, et sans puissance rien n'est colore`() {
        val base = Fabrique.flux(300)
        val avec = base.copy(puissance = base.t.map { 100 + it })
        val a = MesuresSport.arrets(avec, Mesure.Puissance, Zones(190))
        assertTrue(a.size >= 2)
        assertEquals(Coloration.FROID, a.first().couleur)
        assertEquals(Coloration.BRULANT, a.last().couleur)
        assertTrue(MesuresSport.arrets(base, Mesure.Puissance, Zones(190)).isEmpty())
        assertFalse(Mesure.Puissance in MesuresSport.disponibles(base))
        assertTrue(Mesure.Puissance in MesuresSport.disponibles(avec))
        assertTrue(Mesure.Pouls in MesuresSport.disponibles(base))
    }

    @Test fun `la mesure choisie mais absente laisse la place a la premiere disponible`() {
        val sansPouls = Fabrique.flux(300, bpm = { null })
        assertEquals(Mesure.Allure, MesuresSport.retenue(sansPouls, Mesure.Pouls))
        assertEquals(Mesure.Altitude, MesuresSport.retenue(sansPouls, Mesure.Altitude))
    }

    @Test fun `pendant le survol, ce qui reste a parcourir est pale`() {
        val a = MesuresSport.arrets(Fabrique.flux(300, alt = { 800.0 + it }), Mesure.Altitude, Zones(190))
        val s = MesuresSport.parcourus(a, 0.5)
        assertTrue(s.zipWithNext().all { (x, y) -> y.fraction > x.fraction })
        assertEquals(1.0, s.last().fraction, 0.0)
        assertEquals(MesuresSport.RESTE, s.last().couleur)
        assertEquals(a.first().couleur, s.first().couleur)
        assertEquals(MesuresSport.RESTE, MesuresSport.parcourus(a, 0.0).first().couleur)
        assertEquals(a.last().couleur, MesuresSport.parcourus(a, 1.0).last().couleur)
    }

    @Test fun `la legende donne les deux bouts lisibles`() {
        val f = Fabrique.flux(300, alt = { 800.0 + it })
        assertEquals("800 m" to "1 099 m", MesuresSport.legende(f, Mesure.Altitude, Zones(190)))
        // 3 m/s partout : 5'33"/km aux deux bouts.
        assertEquals("5'33\"" to "5'33\"", MesuresSport.legende(f, Mesure.Allure, Zones(190)))
        assertEquals("−10 %" to "+10 %", MesuresSport.legende(f, Mesure.Pente, Zones(190)))
        assertEquals("11 km/h" to "11 km/h", MesuresSport.legende(f, Mesure.Vitesse, Zones(190)))
    }
}

class ProfilTest {
    private val flux = Fabrique.flux(601)
    private val p = Profil.de(flux)!!

    @Test fun `le profil suit la distance, et un point de la carte retrouve sa distance`() {
        proche(1800.0, p.total, 2.0)
        val milieu = p.aDistance(900.0)
        proche(Fabrique.LAT0 + 900 / Fabrique.M_PAR_DEGRE, milieu.lat, 1e-5)
        proche(300.0, milieu.tS, 1.0)
        proche(300.0, p.plusProche(Fabrique.LAT0 + 300 / Fabrique.M_PAR_DEGRE, Fabrique.LON0 + 0.0001).d, 2.0)
        proche(300.0, p.aTemps(100.0).d, 1.0)
        // Hors du tracé : les bouts.
        assertEquals(0.0, p.aDistance(-50.0).d, 0.0)
        proche(p.total, p.aDistance(1e9).d, 1e-6)
    }

    @Test fun `un doigt sur le trace le touche, un doigt a cote non`() {
        val lat = Fabrique.LAT0 + 300 / Fabrique.M_PAR_DEGRE
        proche(300.0, p.touche(lat, Fabrique.LON0 + 0.0002, 30.0)!!.d, 2.0) // 16 m à l'est
        assertNull(p.touche(lat, Fabrique.LON0 + 0.002, 30.0)) // 160 m
        // Au zoom 15 à 45° : un peu plus de 1,6 m par pixel.
        proche(1.69, Geo.metresParPixel(45.0, 15.0), 0.02)
    }

    @Test fun `sans position il n'y a pas de profil`() {
        assertNull(Profil.de(Fabrique.flux(100, positions = false)))
    }

    @Test fun `la bulle donne les chiffres de l'endroit`() {
        val b = p.bulle(p.aDistance(900.0))
        assertTrue(b, b.startsWith("km 0,9"))
        assertTrue(b, "5'33\"/km" in b)
        assertTrue(b, "140 bpm" in b)
        assertTrue(b, "300 m" in b)
    }
}

class BornesEtPortionsTest {
    @Test fun `les bornes tombent tous les n kilometres, jamais au depart ni au-dela`() {
        val p = Profil.de(Fabrique.flux(1000))!! // 2 997 m
        assertEquals(listOf(1, 2), Bornes.de(p, 1).map { it.km })
        assertEquals(listOf(2), Bornes.de(p, 2).map { it.km })
        assertTrue(Bornes.de(p, 5).isEmpty())
        assertTrue(Bornes.de(p, 0).isEmpty())
        proche(Fabrique.LAT0 + 2000 / Fabrique.M_PAR_DEGRE, Bornes.de(p, 2).single().lat, 1e-5)
    }

    @Test fun `sur la carte, une borne tous les 5 km de loin, tous les kilometres a partir du zoom 13`() {
        // Croquis 164, planche C : pas de « collier » de bornes vu de haut.
        assertEquals(5, Bornes.pasSelonZoom(null))
        assertEquals(5, Bornes.pasSelonZoom(9.0))
        assertEquals(5, Bornes.pasSelonZoom(12.99))
        assertEquals(1, Bornes.pasSelonZoom(13.0))
        assertEquals(1, Bornes.pasSelonZoom(16.5))
    }

    @Test fun `chaque kilometre est une portion, le bout qui reste aussi s'il est assez long`() {
        val p = Profil.de(Fabrique.flux(834))!! // 2 499 m
        val km = Portions.kilometres(p)
        assertEquals(listOf("Kilomètre 1", "Kilomètre 2", "Les 499 derniers mètres"), km.map { it.titre })
        proche(333.0, km[0].dureeS.toDouble(), 1.0)
        assertTrue(km.all { it.sorte == SortePortion.Kilometre })
        // Un bout de moins de 100 m n'est pas une portion.
        assertEquals(2, Portions.kilometres(Profil.de(Fabrique.flux(690))!!).size)
    }

    @Test fun `une montee de plus de 30 m est une portion, une bosse de 20 m non`() {
        // Plat 300 s, montée de 45 m en 300 s, descente de 45 m, bosse de 20 m, plat.
        val alt: (Int) -> Double = { i ->
            when {
                i < 300 -> 300.0
                i < 600 -> 300.0 + (i - 300) * 0.15
                i < 900 -> 345.0 - (i - 600) * 0.15
                i < 1000 -> 300.0 + (i - 900) * 0.2
                i < 1100 -> 320.0 - (i - 1000) * 0.2
                else -> 300.0
            }
        }
        val p = Profil.de(Fabrique.flux(1300, alt = alt))!!
        val m = Portions.montees(p)
        assertEquals(1, m.size)
        assertEquals(SortePortion.Montee, m[0].sorte)
        proche(45.0, m[0].deniveleM, 1.0)
        proche(900.0, m[0].debutM, 10.0)
        proche(1800.0, m[0].finM, 10.0)
        proche(0.05, m[0].pente, 0.005)
        assertTrue(m[0].titre, m[0].titre.startsWith("Montée"))
    }

    @Test fun `les points d'une portion sont ceux du trace entre ses bornes`() {
        val p = Profil.de(Fabrique.flux(1001))!!
        val pts = p.entre(1000.0, 2000.0)
        proche(Fabrique.LAT0 + 1000 / Fabrique.M_PAR_DEGRE, pts.first().lat, 1e-6)
        proche(Fabrique.LAT0 + 2000 / Fabrique.M_PAR_DEGRE, pts.last().lat, 1e-6)
    }
}

class SurvolTest {
    @Test fun `la camera regarde devant elle, vers le nord puis vers l'est`() {
        val nord = Survol.de(Profil.de(Fabrique.flux(1001))!!)
        assertTrue(Geo.ecartCap(0.0, nord.camera(0.5).cap) < 2)
        val est = Survol.de(Profil.de(versLEst(1001))!!)
        assertTrue(Geo.ecartCap(90.0, est.camera(0.5).cap) < 2)
        val c = est.camera(0.5)
        assertTrue(c.inclinaison in 45.0..70.0)
        assertTrue(c.zoom in Survol.ZOOM_MIN..Survol.ZOOM_MAX)
    }

    @Test fun `la camera avance avec la fraction, du depart a l'arrivee`() {
        val s = Survol.de(Profil.de(Fabrique.flux(1001))!!)
        val l = (0..10).map { s.camera(it / 10.0).lat }
        assertTrue(l.zipWithNext().all { (a, b) -> b >= a })
        proche(Fabrique.LAT0, s.camera(0.0).lat, 1e-6)
        proche(Fabrique.LAT0 + 3000 / Fabrique.M_PAR_DEGRE, s.camera(1.0).lat, 1e-6)
    }

    @Test fun `le cap passe par le plus court chemin`() {
        assertEquals(0.0, Geo.interpoleCap(350.0, 10.0, 0.5), 1e-9)
        assertEquals(355.0, Geo.interpoleCap(350.0, 10.0, 0.25), 1e-9)
        assertEquals(180.0, Geo.interpoleCap(170.0, 190.0, 0.5), 1e-9)
    }

    @Test fun `la vitesse x10 x30 x60 donne la distance a chaque instant`() {
        val p = Profil.de(Fabrique.flux(1001))!!
        // 10 s réelles à ×30 : 300 s de séance, 900 m.
        proche(0.3, Survol.fractionA(p, 10_000, 30), 0.01)
        assertEquals(1.0, Survol.fractionA(p, 10_000_000, 60), 0.0)
        assertEquals(listOf(10, 30, 60), Survol.VITESSES)
    }
}

class ChaleurTest {
    private fun trace(dLon: Double) = (0..100).map { PointGeo(45.0 + it * 0.0001, 5.0 + dLon) }

    @Test fun `deux passages au meme endroit comptent deux, et sont les plus chauds`() {
        val g = GrilleChaleur.de(listOf(trace(0.0), trace(0.0), trace(0.05)))
        assertEquals(2, g.maxOf { it.nombre })
        val chaude = g.first { it.nombre == 2 }
        assertEquals(1.0, chaude.intensite, 1e-9)
        assertTrue(g.filter { it.nombre == 1 }.all { it.intensite < 1.0 })
        // Une case contient bien son point.
        val p = PointGeo(45.005, 5.0)
        assertTrue(g.any { it.nombre == 2 && p.lat in it.sud..it.nord && p.lon in it.ouest..it.est })
    }

    @Test fun `un passage compte une fois par case, meme s'il y tourne en rond`() {
        val allerRetour = trace(0.0) + trace(0.0).reversed()
        assertEquals(1, GrilleChaleur.de(listOf(allerRetour)).maxOf { it.nombre })
    }

    @Test fun `la grille est bornee`() {
        val beaucoup = (0 until 200).map { k -> (0..300).map { PointGeo(40.0 + k * 0.01 + it * 0.001, 2.0 + it * 0.001) } }
        assertTrue(GrilleChaleur.de(beaucoup).size <= GrilleChaleur.CASES_MAX)
        assertTrue(GrilleChaleur.de(emptyList()).isEmpty())
    }
}

class PhotosTest {
    private val flux = Fabrique.flux(1001)
    private val p = Profil.de(flux)!!
    private val debut = 1_765_000_000_000L

    @Test fun `une photo se place a sa position, sinon a son heure sur le trace`() {
        val parPosition = Placement.photo(PhotoSeance("a", null, 45.001, 5.0), p, debut)!!
        assertTrue(parPosition.parPosition)
        assertEquals(45.001, parPosition.lat, 0.0)
        val parHeure = Placement.photo(PhotoSeance("b", debut + 100_000, null, null), p, debut)!!
        assertFalse(parHeure.parPosition)
        proche(300.0, parHeure.d!!, 1.0)
        proche(Fabrique.LAT0 + 300 / Fabrique.M_PAR_DEGRE, parHeure.lat, 1e-5)
    }

    @Test fun `une position inutilisable passe par l'heure, et sans rien la photo n'est pas placee`() {
        assertFalse(Placement.photo(PhotoSeance("c", debut + 1000, 0.0, 0.0), p, debut)!!.parPosition)
        assertNull(Placement.photo(PhotoSeance("d", null, null, null), p, debut))
        // Prise une heure après la fin : pas sur le tracé.
        assertNull(Placement.photo(PhotoSeance("e", debut + 4_000_000, null, null), p, debut))
    }

}

class PassagesTest {
    @Test fun `les passages sont lus, bornes et nettoyes`() {
        val l = LecturesSport.passages("""{"traces":[[[45.1,5.1],[45.2,5.2]],[[0,0],[45.3,5.3]],[[91,5],[45,5],[45.01,5.01]],"x"]}""")!!
        assertEquals(2, l.size)
        assertEquals(PointGeo(45.1, 5.1), l[0][0])
        assertEquals(2, l[1].size)
        val trop = (0 until 250).joinToString(",", "{\"traces\":[", "]}") { "[[45,5],[45.1,5.1]]" }
        assertEquals(LecturesSport.TRACES_MAX, LecturesSport.passages(trop)!!.size)
    }

    @Test fun `le client demande les passages d'un sport sur une periode`() = runTest {
        val porte = FaussePorte(Answer(200, """{"traces":[[[45.1,5.1],[45.2,5.2]]]}"""), Answer(200, """{"traces":[]}"""))
        val c = ClientMontre(porte)
        assertEquals(1, c.passages("course", 365).size)
        assertEquals("/site/app/montre/passages?sport=course&jours=365", porte.appels.single().second)
        c.passages("velo", 99_999)
        assertEquals("/site/app/montre/passages?sport=velo&jours=3650", porte.appels.last().second)
        assertTrue(runCatching { c.passages("a b", 30) }.exceptionOrNull() is SiteException)
    }

    @Test fun `les periodes de Tous mes passages`() {
        assertEquals(listOf(90, 365, 3650), PeriodePassages.entries.map { it.jours })
    }
}

class OptionsTest {
    @Test fun `les options se gardent et se relisent`() {
        val o = OptionsCarteSport(fond = FondSport.Satellite, relief3d = false, exageration = 2.5, bornesKm = 5,
            portions = false, passages = true, couleurs = mapOf("velo" to Mesure.Puissance))
        assertEquals(o, OptionsCarteSport.lis(o.texte()))
        assertEquals(Mesure.Puissance, o.mesurePour("velo"))
        assertEquals(Mesure.Allure, o.mesurePour("course"))
    }

    @Test fun `un fond Outdoors garde d'avant redevient le fond Mapbox`() {
        assertEquals(FondSport.Standard, OptionsCarteSport.lis("""{"fond":"Outdoors","relief3d":false}""").fond)
        assertEquals(false, OptionsCarteSport.lis("""{"fond":"Outdoors","relief3d":false}""").relief3d)
    }

    @Test fun `des options illisibles donnent les defauts, bornes comprises`() {
        assertEquals(OptionsCarteSport(), OptionsCarteSport.lis("n'importe quoi"))
        assertEquals(OptionsCarteSport(), OptionsCarteSport.lis(null))
        val o = OptionsCarteSport.lis("""{"fond":"inconnu","exageration":9,"bornesKm":7,"couleurs":{"velo":"Rien","course":"Pente"}}""")
        assertEquals(FondSport.Standard, o.fond)
        assertEquals(3.0, o.exageration, 0.0)
        assertEquals(2, o.bornesKm)
        assertEquals(mapOf("course" to Mesure.Pente), o.couleurs)
    }

    @Test fun `par defaut le relief est allume a 1,5 et le fond est Mapbox, seulement Mapbox et Satellite`() {
        val o = OptionsCarteSport()
        assertTrue(o.relief3d)
        assertEquals(1.5, o.exageration, 0.0)
        assertEquals(FondSport.Standard, o.fond)
        assertEquals(listOf("Mapbox", "Satellite"), FondSport.entries.map { it.titre })
        assertTrue(FondSport.entries.all { it.style.startsWith("mapbox://styles/mapbox/") })
    }

    @Test fun `choisir une couleur la retient pour ce sport seulement`() {
        val o = OptionsCarteSport().avecMesure("course", Mesure.Pouls)
        assertEquals(Mesure.Pouls, o.mesurePour("course"))
        assertEquals(Mesure.Allure, o.mesurePour("marche"))
    }
}

class VideoSurvolTest {
    @Test fun `la video fait 20 s au plus, a 30 images par seconde, en 1080 x 1080`() {
        val c = CalendrierVideo.de()
        assertEquals(1080, c.cote)
        assertEquals(30, c.imagesParSeconde)
        assertEquals(600, c.images)
        assertEquals(0L, c.instantUs(0))
        assertEquals(1_000_000L, c.instantUs(30))
        assertEquals(0.0, c.fraction(0), 0.0)
        assertEquals(1.0, c.fraction(599), 0.0)
        assertTrue(CalendrierVideo.de(dureeS = 60).images == 600)
        assertEquals(240, CalendrierVideo.de(dureeS = 8).images)
    }

    @Test fun `le debit tient la video sous 25 Mo, et une video trop lourde est refaite plus legere ou abandonnee`() {
        val c = CalendrierVideo.de()
        assertTrue(c.debit.toLong() * 20 / 8 < CalendrierVideo.OCTETS_MAX)
        assertTrue(CalendrierVideo.tailleOk(10_000_000L))
        assertFalse(CalendrierVideo.tailleOk(26L * 1024 * 1024))
        val moins = c.plusLeger(30L * 1024 * 1024)!!
        assertTrue(moins.debit < c.debit)
        assertNull(moins.copy(debit = CalendrierVideo.DEBIT_MIN).plusLeger(30L * 1024 * 1024))
    }

    @Test fun `le fichier de la video est efface au plus tard apres 24 h`() {
        val h = 3_600_000L
        assertFalse(CalendrierVideo.aEffacer(modifie = 0, maintenant = 23 * h))
        assertTrue(CalendrierVideo.aEffacer(modifie = 0, maintenant = 25 * h))
        // Une date dans le futur (horloge changée) : effacé aussi.
        assertTrue(CalendrierVideo.aEffacer(modifie = 10 * h, maintenant = 0))
    }
}

class SortieOuverteTest {
    @Test fun `la seance posee est prise une fois, pour son identifiant seulement`() {
        val d = work.igor.commun.montre.SeanceDetail(Fabrique.seance(Fabrique.flux(10)),
            work.igor.commun.montre.SeanceResume("s-1-1000", "course", 0, 10))
        SortieOuverte.pose(d, 180)
        assertNull(SortieOuverte.prends("autre"))
        val s = SortieOuverte.prends("s-1-1000")
        assertNotNull(s)
        assertEquals(180, s!!.zonesMax)
        assertNull(SortieOuverte.prends("s-1-1000"))
    }
}

class YuvTest {
    @Test fun `le noir, le blanc et le rouge de l'oeil passent en YUV limite`() {
        assertEquals(16, Yuv.y(0xFF000000.toInt())); assertEquals(128, Yuv.u(0xFF000000.toInt())); assertEquals(128, Yuv.v(0xFF000000.toInt()))
        assertEquals(235, Yuv.y(0xFFFFFFFF.toInt())); assertEquals(128, Yuv.u(0xFFFFFFFF.toInt())); assertEquals(128, Yuv.v(0xFFFFFFFF.toInt()))
        val rouge = 0xFFE0372F.toInt()
        assertTrue(Yuv.v(rouge) > 200)
        assertTrue(Yuv.u(rouge) < 128)
    }
}
