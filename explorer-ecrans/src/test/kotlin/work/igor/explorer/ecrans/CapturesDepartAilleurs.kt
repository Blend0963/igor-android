package work.igor.explorer.ecrans

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.LieuGarde
import work.igor.commun.explorer.MesLieux
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ResultatRecherche
import work.igor.commun.explorer.guidage.BoutTrajet
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.choisisBout
import work.igor.explorer.ecrans.etat.ecrit

/** Croquis 180 : un trajet qui part d'ailleurs (lieux inventés). */
internal object DepartAilleursExemple {
    private val ICI = PointGeo(48.93, 2.20)
    private val GARE = PointGeo(48.86, 2.36)

    private fun base(ici: PointGeo?) = aChoisir().also { e ->
        // Deux choix, sans les détails : ceux du croquis.
        val i = e.itineraires
        i.destination.value = Destination(PointGeo(48.99, 2.10), "Place de la Mairie", emptyList(), emptyList())
        i.choix.value = i.choix.value.take(2)
        ici?.let { p -> e.carte.recoitPosition(PositionCarte(p, null, null, 5.0, 0L)) }
    }
    private fun gare() = Destination(GARE, "Gare centrale", emptyList(), emptyList())

    /** 1 : par défaut, « Votre position ». */
    fun defaut() = base(ICI)
    /** 2 : le départ se choisit, « gare » écrit. */
    fun choisir(texte: String = "gare") = base(ICI).also { e ->
        e.chercher.mesLieux.value = MesLieux(LieuGarde("home", "Maison", PointGeo(48.94, 2.21), ""), LieuGarde("work", "Travail", PointGeo(48.88, 2.30), ""),
            listOf(LieuGarde("a", "Chez Camille", PointGeo(48.95, 2.25), "Rue des Lilas")), true)
        e.choisisBout(BoutTrajet.DEPART)
        e.ecrit(texte)
        if (texte.isNotEmpty()) e.recherche.resultats.value = listOf(ResultatRecherche("Gare centrale", "Paris", GARE), ResultatRecherche("Gare du Nord", "Paris", PointGeo(48.88, 2.355)))
    }
    /** 3 : le trajet depuis ailleurs, loin de lui. */
    fun loin() = base(ICI).also { it.itineraires.depart.value = gare() }
    /** 4 : arrivé au départ. */
    fun pres() = base(PointGeo(GARE.lat + 0.001, GARE.lon)).also { it.itineraires.depart.value = gare() }
    /** « Voir le trajet » touché. */
    fun regarde() = loin().also { it.itineraires.regarder() }
    fun surCarte() = choisir("").also { it.itineraires.boutSurCarte.value = true }
}

class CapturesDepartAilleurs {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)
    private fun jour(e: ExplorerEtat) = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, base = e) }
    private fun nuit(e: ExplorerEtat) = paparazzi.snapshot { EcranLumiere(Eclairage.NUIT, base = e) }
    @Test fun defautJour() = jour(DepartAilleursExemple.defaut())
    @Test fun defautNuit() = nuit(DepartAilleursExemple.defaut())
    @Test fun choisirJour() = jour(DepartAilleursExemple.choisir())
    @Test fun choisirNuit() = nuit(DepartAilleursExemple.choisir())
    @Test fun lieuxGardesNuit() = nuit(DepartAilleursExemple.choisir(""))
    @Test fun loinJour() = jour(DepartAilleursExemple.loin())
    @Test fun loinNuit() = nuit(DepartAilleursExemple.loin())
    @Test fun presJour() = jour(DepartAilleursExemple.pres())
    @Test fun presNuit() = nuit(DepartAilleursExemple.pres())
    @Test fun regardeNuit() = nuit(DepartAilleursExemple.regarde())
    @Test fun surCarteNuit() = nuit(DepartAilleursExemple.surCarte())
}

/** Explorer ouvert sur l'autoradio : le même panneau, les deux lignes restent visibles. */
class CapturesDepartAilleurs1024 {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
    ))
    @Test fun choisirNuit() = paparazzi.snapshot { EcranLumiere(Eclairage.NUIT, base = DepartAilleursExemple.choisir()) }
    @Test fun loinJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, base = DepartAilleursExemple.loin()) }
}

class CapturesDepartAilleurs1280 {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))
    @Test fun choisirNuit() = paparazzi.snapshot { EcranLumiere(Eclairage.NUIT, base = DepartAilleursExemple.choisir()) }
    @Test fun loinJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, base = DepartAilleursExemple.loin()) }
}
