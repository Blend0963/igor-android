package work.igor.telephone.montre

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.montre.ArretMontre
import work.igor.commun.montre.EtatFileMontre
import work.igor.commun.montre.ReglagesMontre

/** « Importer l'historique de Gadgetbridge » : des chiffres inventés, aucune donnée réelle. */
class ImportGadgetbridgeShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    private val enCours = EtatImport(PhaseImport.Envoi, total = 2_744, envoyes = 1_180, dejaLa = 40, seances = 34, nuits = 124,
        suivis = 1_022, jours = 61, erreurs = 1)

    @Test fun repos() = paparazzi.snapshot { Cadre { ImportVue(EtatImport(), ActionsImport()) } }
    @Test fun enCours() = paparazzi.snapshot { Cadre { ImportVue(enCours, ActionsImport()) } }
    @Test fun attenteSite() = paparazzi.snapshot { Cadre { ImportVue(enCours.copy(attenteSite = true), ActionsImport()) } }
    @Test fun fini() = paparazzi.snapshot {
        Cadre { ImportVue(enCours.copy(phase = PhaseImport.Fini, envoyes = 2_703, suivis = 2_545, jours = 167, tropGros = 1), ActionsImport()) }
    }
    @Test fun finiAvecApercusEtToutRenvoyer() = paparazzi.snapshot {
        Cadre { ImportVue(enCours.copy(phase = PhaseImport.Fini, envoyes = 2_703, suivis = 2_545, jours = 167, apercus = 12), ActionsImport(onToutRenvoyer = {})) }
    }
    @Test fun reposApresToutRenvoyer() = paparazzi.snapshot { Cadre { ImportVue(EtatImport(message = ImportMontre.RECHOISIR), ActionsImport()) } }
    @Test fun arrete() = paparazzi.snapshot { Cadre { ImportVue(enCours.copy(phase = PhaseImport.Arrete), ActionsImport(onReprendre = {})) } }
    @Test fun erreur() = paparazzi.snapshot {
        Cadre { ImportVue(EtatImport(PhaseImport.Erreur, message = ImportMontre.PAS_LIE), ActionsImport(onReprendre = {})) }
    }
}

/** Le bouton, dans les réglages de la montre (la page entière). */
class ImportGadgetbridgeReglagesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 7000)))

    @Test fun boutonDansLesReglages() = paparazzi.snapshot {
        Cadre { MontreReglagesVue(MaquetteMontre.appairee, ReglagesMontre(), MaquetteMontre.site, MaquetteMontre.h, MaquetteMontre.zone, ActionsMontre(onImporter = {})) }
    }

    @Test fun intermediaireEtToutRenvoyer() = paparazzi.snapshot {
        val e = MaquetteMontre.appairee.copy(file = EtatFileMontre(enAttente = 7, misDeCote = 2, dernierEnvoi = MaquetteMontre.h - 3_600_000, arret = ArretMontre.Intermediaire))
        Cadre { MontreReglagesVue(e, ReglagesMontre(), MaquetteMontre.site, MaquetteMontre.h, MaquetteMontre.zone, ActionsMontre(onImporter = {}, onToutRenvoyer = {})) }
    }
}
