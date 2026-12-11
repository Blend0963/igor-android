package work.igor.connect.fit

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.FitFile
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.DisplayMeasure
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.Tone
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitAlarmSettings
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitDeviceSettings
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitFileId
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitLocation
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitUserProfile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.connect.contrat.AlarmeMontre
import work.igor.connect.contrat.FonctionsMontre
import work.igor.connect.contrat.PointMontre
import work.igor.connect.contrat.SonAlarme
import java.time.LocalTime
import java.time.ZoneOffset

class MontreFinFitTest {
    private val t0 = 1_796_500_000L
    private val points = listOf(PointMontre("Maison", 45.1234567, 5.7654321, 230.0), PointMontre("Lac Blanc", 45.98, 6.88))

    @Test fun pointsEnFichierLocations() {
        val o = PointsFit.construis(points, t0)
        val f = FitFile.parseIncoming(o)
        assertEquals(FileType.FILETYPE.LOCATION, f.fileType)
        val id = f.records.filterIsInstance<FitFileId>().single()
        assertEquals(1, id.manufacturer)
        val l = f.records.filterIsInstance<FitLocation>()
        assertEquals(listOf("Maison", "Lac Blanc"), l.map { it.name })
        assertEquals(listOf(0, 1), l.map { it.messageIndex })
        assertEquals(230f, l[0].altitude!!, 0.5f)
        assertTrue(PointsFit.relis(o, points))
        assertFalse(PointsFit.relis(o, points.reversed()))
        assertFalse(PointsFit.relis(o.copyOf(o.size - 3), points))
    }

    @Test fun cinquantePoints() {
        val l = List(FonctionsMontre.POINTS_MAX) { PointMontre("P$it", 45.0 + it * 0.01, 5.0) }
        assertTrue(PointsFit.relis(PointsFit.construis(l, t0), l))
    }

    /** Le Lecteur (celui des fichiers reçus) relit le fichier sans le trouver abîmé ni inconnu : « autre », type 8. */
    @Test fun leLecteurLeRelit() {
        val lu = Lecteur.lire(PointsFit.construis(points, t0), null, ZoneOffset.UTC)
        assertEquals(Lu.Autre(8), lu)
    }

    @Test fun alarmesEnFichierReglages() {
        val a = listOf(AlarmeMontre(6, 45, true, 0b0011111, SonAlarme.VIBRE), AlarmeMontre(9, 0, false, 0, SonAlarme.SONNE))
        val o = ReglagesFit.construis(a, null, t0)
        val f = FitFile.parseIncoming(o)
        assertEquals(FileType.FILETYPE.SETTINGS, f.fileType)
        val l = f.records.filterIsInstance<FitAlarmSettings>()
        assertEquals(listOf(LocalTime.of(6, 45), LocalTime.of(9, 0)), l.map { it.time })
        assertEquals(listOf(31L, 128L), l.map { it.repeat })
        assertEquals(listOf(Tone.VIBRATION, Tone.SOUND), l.map { it.sound })
        assertEquals(listOf(true, false), l.map { it.enabled })
        val d = f.records.filterIsInstance<FitDeviceSettings>().single()
        assertArrayEquals(arrayOf(405, 540), d.alarmsTime)
        assertArrayEquals(arrayOf(1, 0), d.alarmsEnabled)
        assertArrayEquals(arrayOf(31L, 128L), d.alarmsRepeat)
        assertTrue(f.records.none { it is FitUserProfile })
        assertTrue(ReglagesFit.relis(o, a))
        assertFalse(ReglagesFit.relis(o, a.take(1)))
        assertEquals(Lu.Autre(2), Lecteur.lire(o, null, ZoneOffset.UTC))
    }

    @Test fun profilMetrique() {
        val o = ReglagesFit.construis(emptyList(), ProfilFit(42, 178, 71.5, femme = false), t0)
        val p = FitFile.parseIncoming(o).records.filterIsInstance<FitUserProfile>().single()
        assertEquals(42, p.age)
        assertEquals(1.78f, p.height!!, 0.01f)
        assertEquals(71.5f, p.weight!!, 0.1f)
        assertEquals(1, p.gender)
        assertEquals(DisplayMeasure.metric, p.distSetting)
        assertEquals(DisplayMeasure.metric, p.weightSetting)
    }
}
