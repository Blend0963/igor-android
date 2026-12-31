package work.igor.telephone.page205

import androidx.compose.runtime.Composable
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.telephone.Pliant
import work.igor.telephone.musique.EtatPartout
import work.igor.telephone.musique.PageMusiqueTel
import work.igor.telephone.musique.ParolesTel
import work.igor.telephone.musique.VolumeTelephone
import work.igor.telephone.page205.musique.FeuilleArret
import work.igor.telephone.page205.musique.FeuilleContinuer
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.Rayon
import work.igor.voiture.ecrans.musique.VueMusique
import work.igor.voiture.musique.ArretMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EnceintePartout
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.FileVue
import work.igor.voiture.musique.GenreEnceinte
import work.igor.voiture.musique.LigneParoles
import work.igor.voiture.musique.ParolesVue
import work.igor.voiture.musique.SelectionVue
import work.igor.voiture.musique.SuiteMusique
import work.igor.voiture.musique.TypeMusique
import work.igor.voiture.musique.VuePartout

/** La musique partout au téléphone (croquis 239) ; titres, paroles, appareils et pochettes inventés. */
internal object PartoutEssai {
    private val M = MusiqueEssai
    private fun x(g: GenreEnceinte, nom: String, etat: EtatLecture = EtatLecture.Arret, present: Boolean = true, volume: Int? = null, lecteur: String = "l.${g.mot}", groupe: List<String> = emptyList()) =
        EnceintePartout(g, nom, lecteur, etat, g == GenreEnceinte.Telephone, present, if (etat == EtatLecture.Arret) null else M.titres[0].nom, "Groupe inventé", null, 214, 71, null, volume, groupe)
    val tel = x(GenreEnceinte.Telephone, "Téléphone"); val auto = x(GenreEnceinte.Voiture, "Autoradio", present = false); val sejour = x(GenreEnceinte.Maison, "Séjour", volume = 38); val pc = x(GenreEnceinte.Pc, "PC")
    fun vue(vararg l: EnceintePartout, joue: Int? = 0, proposer: Int? = null, suite: SuiteMusique = SuiteMusique.Proposer, arret: ArretMusique? = null) = VuePartout(l.toList(), joue?.let { l[it] }, proposer?.let { l[it] }, suite, arret, true)
    val ici = vue(tel.copy(etat = EtatLecture.Lecture, titre = M.titres[0].nom), auto, sejour, pc)
    val selections = listOf("Route du soir", "Dimanche matin", "Pluie et vitres").mapIndexed { i, t -> SelectionVue("s$i", t, null, 30) }
    val paroles = ParolesTel("l.telephone|${M.titres[0].nom}", ParolesVue(M.titres[0].nom, listOf("Le jour descend sur les pylônes", "On a laissé la ville au bord", "Deux phares ouvrent la brume", "Et la route chante encore", "Garde la vitre un peu baissée", "Que la nuit monte avec nous", "", "Il reste un café, trois chansons", "Et la mer au bout du goût").mapIndexed { i, t -> LigneParoles(60_000L + i * 5_000, t) }, true), aRedire = false)
    val file = FileVue(M.titres[0], M.titres.drop(1), 7, true)
    private val stations = M.stations + ElementMusique("p://1", TypeMusique.Podcast, "Le jazz en dix nuits", image = "i5")

    fun etat(page: PageMusiqueTel, v: VuePartout? = ici, f: FileVue? = file, par: ParolesTel = paroles, enRoute: String? = null, p: Int = 0, sel: List<SelectionVue> = selections, ensemble: Boolean = false, g: EtatMusique.() -> Unit = {}) = M.musique(
        VueMusique.Bibliotheque, l = M.joue.copy(lecteur = v?.joue?.lecteur ?: "l.telephone"), p = p,
        partout = EtatPartout(null, null, volumeTelephone = object : VolumeTelephone { override val volume = 42; override fun lis() {}; override fun pose(v: Int) {} }).apply { pose(v, page, f, par, sel, enRoute); this.ensemble = ensemble },
    ) { favorites = stations.take(2); rayons[Rayon.Radios] = ListeMusique.Elements(stations.subList(2, 3)); rayons[Rayon.Podcasts] = ListeMusique.Elements(stations.drop(3)); g() }
    @Composable fun Vue(m: work.igor.telephone.musique.MusiqueTelephone) = MusiqueEssai.Vue(m)
}

class MusiquePartoutShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.EXTERIEUR))
    private val e = PartoutEssai
    private fun capture(m: work.igor.telephone.musique.MusiqueTelephone) = paparazzi.snapshot { e.Vue(m) }

    @Test fun musiquePartoutEcouter() = capture(e.etat(PageMusiqueTel.Ecouter, e.vue(e.tel, e.auto.copy(etat = EtatLecture.Lecture, present = true, titre = MusiqueEssai.titres[0].nom), e.sejour, e.pc, joue = 1, proposer = 1)))
    /** Rien à reprendre ni de préparé : les écoutes récentes d'abord. */
    @Test fun musiquePartoutEcouterSimple() = capture(e.etat(PageMusiqueTel.Ecouter, sel = emptyList()))
    @Test fun musiquePartoutLecture() = capture(e.etat(PageMusiqueTel.Lecture, p = 1))
    private fun menu(m: work.igor.telephone.musique.MusiqueTelephone) = paparazzi.snapshot { MusiqueEssai.Menu(m) }
    /** Le menu à trois points, le cœur plein, puis le choix d'une playlist. */
    @Test fun musiquePartoutMenu() = menu(e.etat(PageMusiqueTel.Lecture, p = 1) { pose(lecture!!.copy(courant = MusiqueEssai.titres[0].copy(favori = true)), SuiteEssai.env.now().toInstant().toEpochMilli()); menu.ouvre(MusiqueEssai.titres[0]) })
    @Test fun musiquePartoutMenuPlaylists() = menu(e.etat(PageMusiqueTel.Bibliotheque) { menu.ouvre(MusiqueEssai.titres[1]); menu.choix = true; menu.playlistsPourEssai(listOf("Route du soir", "Dimanche matin").mapIndexed { i, n -> ElementMusique("igor://playlist/$i", TypeMusique.Playlist, n) }) })
    @Test fun musiquePartoutMenuNom() = menu(e.etat(PageMusiqueTel.Bibliotheque) { menu.ouvre(MusiqueEssai.titres[1]); menu.choix = true; menu.nom = "" })
    @Test fun musiquePartoutPodcasts() = capture(e.etat(PageMusiqueTel.Bibliotheque) { choisit(Rayon.Podcasts); rayons[Rayon.Podcasts] = ListeMusique.Elements(listOf(ElementMusique("p://1", TypeMusique.Podcast, "Le jazz en dix nuits", favori = true), ElementMusique("p://2", TypeMusique.Podcast, "Histoires de phares", propose = true), ElementMusique("p://3", TypeMusique.Podcast, "Cuisine lente", propose = true))) })
    @Test fun musiquePartoutClaire() = capture(e.etat(PageMusiqueTel.Lecture, p = 5) { avis = "Ajouté aux favoris" })
    @Test fun musiquePartoutBibliotheque() = capture(e.etat(PageMusiqueTel.Bibliotheque))
    @Test fun musiquePartoutParoles() = capture(e.etat(PageMusiqueTel.Paroles))
    @Test fun musiquePartoutParolesSimples() = capture(e.etat(PageMusiqueTel.Paroles, par = e.paroles.copy(vue = e.paroles.vue!!.copy(synchro = false))))
    @Test fun musiquePartoutParolesAbsentes() = capture(e.etat(PageMusiqueTel.Paroles, par = e.paroles.copy(vue = null, phrase = "Paroles introuvables pour ce titre.")))
    @Test fun musiquePartoutSuite() = capture(e.etat(PageMusiqueTel.Suite, e.ici.copy(arret = ArretMusique.FinDuTitre)))
    @Test fun musiquePartoutSuiteFixe() = capture(e.etat(PageMusiqueTel.Suite, f = e.file.copy(elements = e.file.elements.take(3), modifiable = false)))
    @Test fun musiquePartoutEnceintes() = capture(e.etat(PageMusiqueTel.Enceintes, p = 3))
    @Test fun musiquePartoutEnsemble() = capture(e.etat(PageMusiqueTel.Enceintes, e.vue(e.tel, e.auto, e.sejour.copy(etat = EtatLecture.Lecture, groupe = listOf("l.maison", "l.cuisine")), e.sejour.copy(nom = "Cuisine", lecteur = "l.cuisine", etat = EtatLecture.Lecture, volume = 24), e.sejour.copy(nom = "Bureau", lecteur = "l.bureau", etat = EtatLecture.Lecture), e.pc, joue = 2), p = 2, ensemble = true))
    @Test fun musiquePartoutReveil() = capture(e.etat(PageMusiqueTel.Enceintes, enRoute = "l.voiture"))
    @Test fun musiquePartoutArret() = paparazzi.snapshot { e.Vue(e.etat(PageMusiqueTel.Suite)); MaquetteEssai.Avec { AuxMesures(androidx.compose.ui.unit.Dp(411f), androidx.compose.ui.unit.Dp(900f)) { FeuilleArret(ArretMusique.FinDuTitre, {}) {} } } }
    @Test fun musiquePartoutContinuer() = paparazzi.snapshot { e.Vue(e.etat(PageMusiqueTel.Enceintes)); MaquetteEssai.Avec { AuxMesures(androidx.compose.ui.unit.Dp(411f), androidx.compose.ui.unit.Dp(900f)) { FeuilleContinuer(SuiteMusique.Proposer, {}) {} } } }
}

class MusiquePartoutDeplieShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.DEPLIE))
    private val e = PartoutEssai
    @Test fun musiquePartoutDeplie() = paparazzi.snapshot { e.Vue(e.etat(PageMusiqueTel.Lecture, e.vue(e.tel, e.auto.copy(etat = EtatLecture.Lecture, present = true, titre = MusiqueEssai.titres[0].nom), e.sejour, e.pc, joue = 1, proposer = 1))) }
    @Test fun musiquePartoutDeplieEnceintes() = paparazzi.snapshot { e.Vue(e.etat(PageMusiqueTel.Enceintes)) }
    @Test fun musiquePartoutDeplieParoles() = paparazzi.snapshot { e.Vue(e.etat(PageMusiqueTel.Paroles)) }
    @Test fun musiquePartoutDeplieSuite() = paparazzi.snapshot { e.Vue(e.etat(PageMusiqueTel.Suite)) }
    @Test fun musiquePartoutDeplieBibliotheque() = paparazzi.snapshot { e.Vue(e.etat(PageMusiqueTel.Bibliotheque)) }
}
