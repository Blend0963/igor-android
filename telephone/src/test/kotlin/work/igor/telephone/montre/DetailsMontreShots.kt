package work.igor.telephone.montre

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.ModeCouleur

/** Les demandes 8, 9 et 10 du 10 décembre 2026 : la nuit choisie et son détail, la séance renommée, l'aperçu du tracé. */
class DetailsMontreShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))
    private val m = MaquetteMontre
    private val sante = DonneesSante(m.appairee, m.resume, zonesMax = 188, direct = m.direct)
    /** La course renommée, la randonnée rangée en « Marche » : le titre et la catégorie dans la liste. */
    private val liste = m.liste.copy(seances = m.liste.seances.map {
        when (it.id) {
            "s-course-1" -> it.copy(nom = "Tour du lac par la crête")
            "s-rando-1" -> it.copy(categorie = Categorie.Marche)
            else -> it
        }
    })
    private val renommee = m.detail.copy(resume = m.detail.resume.copy(nom = "Tour du lac par la crête"))

    @Test fun sommeilNuitChoisie() = paparazzi.snapshot { Cadre { SanteVue(sante, OngletSante.Sommeil, {}, {}, m.h, m.zone, nuitId = "n-3", onDetailNuit = {}) } }
    @Test fun nuitDetail() = paparazzi.snapshot {
        Cadre { NuitVue(m.resume.nuits.last(), m.resume.jours.flatMap { it.points }, m.zone, {}, curseurDepart = 0.42f) }
    }
    @Test fun sportApercu() = paparazzi.snapshot { Cadre { SportVue(DonneesSport(m.appairee, liste), m.h, m.zone, onApercu = {}) {} } }
    @Test fun sportFiltreCourse() = paparazzi.snapshot { Cadre { SportVue(DonneesSport(m.appairee, liste), m.h, m.zone, filtre = Categorie.Course, onApercu = {}) {} } }
    @Test fun renommer() = paparazzi.snapshot { Cadre { RenommerVue(renommee.resume, { _, _ -> }, {}) } }
    @Test fun renommerRefuse() = paparazzi.snapshot {
        Cadre { RenommerVue(m.detail.resume, { _, _ -> }, {}, probleme = "Le nom n'a pas pu être gardé : le site ne répond pas.") }
    }
    @Test fun seanceRenommee() = paparazzi.snapshot {
        Cadre { SeanceVue(renommee, ModeCouleur.Effort, {}, 188, m.h, m.zone, {}, {}, onRenommer = {}, onCarte = {}) }
    }
}

/** Les mêmes pages en entier (un écran très haut). */
class DetailsMontreLonguesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 5600)))
    private val m = MaquetteMontre

    @Test fun nuitEntiere() = paparazzi.snapshot {
        Cadre { NuitVue(m.resume.nuits.last(), m.resume.jours.flatMap { it.points }, m.zone, {}, curseurDepart = 0.42f) }
    }
    @Test fun seanceRenommeeEntiere() = paparazzi.snapshot {
        Cadre { SeanceVue(m.detail.copy(resume = m.detail.resume.copy(nom = "Tour du lac")), ModeCouleur.Effort, {}, 188, m.h, m.zone, {}, {}, onRenommer = {}, onCarte = {}) }
    }
}
