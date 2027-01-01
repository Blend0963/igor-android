package work.igor.telephone.page205

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Freshness
import work.igor.commun.coeur.Agenda
import work.igor.commun.coeur.CalendrierAgenda
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.commun.coeur.SorteCalendrier
import work.igor.commun.coeur.SorteNote
import work.igor.commun.coeur.Synchro
import work.igor.commun.ecran.RolePage
import work.igor.commun.montre.JourResume
import work.igor.commun.montre.JourSemaine
import work.igor.commun.montre.MotIgor
import work.igor.commun.montre.NuitResume
import work.igor.commun.montre.Objectifs
import work.igor.commun.montre.ResumeMontre
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Phase
import work.igor.connect.contrat.PointJour
import work.igor.connect.contrat.Pouls
import work.igor.connect.contrat.TypePhase
import work.igor.telephone.ExtraPage
import work.igor.telephone.Maquette
import work.igor.telephone.ONGLET_ACTUALITES
import work.igor.telephone.ONGLET_AGENDA
import work.igor.telephone.ONGLET_BOURSE
import work.igor.telephone.ONGLET_NOTES
import work.igor.telephone.ONGLET_SANTE
import work.igor.telephone.Pliant
import work.igor.telephone.coeur.AgendaActions
import work.igor.telephone.coeur.AgendaEtat
import work.igor.telephone.coeur.FeuilleAgenda
import work.igor.telephone.coeur.FeuilleDeLAgenda
import work.igor.telephone.coeur.NotesActions
import work.igor.telephone.coeur.NotesEtat
import work.igor.telephone.coeur.NotesVue
import work.igor.telephone.coeur.VueAgenda
import work.igor.telephone.montre.DonneesSante
import work.igor.telephone.montre.EtatMontre
import work.igor.telephone.montre.OngletSante
import work.igor.theme.LocalFondPose
import work.igor.theme.SocleIgor
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Une page du croquis 205 dans son socle, avec les données (inventées) du croquis. */
internal object PageEssai {
    val zone: ZoneId = ZoneId.of("Europe/Paris")
    fun le(j: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()
    val maintenant = le(23, 19, 32)
    val mercredi: LocalDate = LocalDate.of(2026, 12, 23)

    private val titres = listOf(ONGLET_SANTE to "Santé", ONGLET_AGENDA to "Agenda", ONGLET_NOTES to "Notes", ONGLET_BOURSE to "Bourse", "igor:banque" to "Banque", ONGLET_ACTUALITES to "Actualités", work.igor.telephone.ONGLET_VOITURE to "Voiture")

    @Composable fun Onglet(cle: String, page: @Composable () -> Unit) = Ecran(cle, work.igor.telephone.page205.LueurMaison().de(roleEssai(cle)), titres.map { (c, t) -> ExtraPage(c, t, redessinee = true) { if (c == cle) page() } }, emptyList())
    @Composable fun APart(titre: String, trait: Trait205, lueur: androidx.compose.ui.graphics.Color? = null, page: @Composable () -> Unit) =
        Ecran("igor:part", lueur, titres.map { (c, t) -> ExtraPage(c, t, redessinee = true) {} }, listOf(PageSocle("igor:part", titre, trait, lueur, horsOnglets = true, retour = {}) { page() }))

    private fun roleEssai(cle: String) = when (cle) { ONGLET_SANTE -> RolePage.SANTE; ONGLET_AGENDA -> RolePage.AGENDA; ONGLET_BOURSE, "igor:banque" -> RolePage.BOURSE; ONGLET_ACTUALITES -> RolePage.ACTUALITES; work.igor.telephone.ONGLET_VOITURE -> RolePage.VOITURE; else -> RolePage.NOTES }
    @Composable private fun Ecran(cle: String, lueur: androidx.compose.ui.graphics.Color?, pages: List<ExtraPage>, aPart: List<PageSocle>) = SocleIgor {
        val l = androidx.compose.runtime.remember { LueurSocle(lueur) }
        Box(Modifier.fillMaxSize().fondSocle(l)) {
            CompositionLocalProvider(LocalLueurSocle provides l, LocalFondPose provides true) {
                EcranTelephone(Maquette.board, null, cle, {}, {}, Maquette.env, Freshness.Live, null, pages, EcranEssai.sorties, LueurMaison(), {}, aPart = aPart)
            }
        }
    }

    // ── Santé ──
    private val phases = listOf(3 to 1, 1 to 3, 0 to 5, 1 to 2, 2 to 3, 1 to 3, 0 to 4, 1 to 3, 3 to 1, 2 to 4, 1 to 3, 0 to 2, 1 to 4, 2 to 5, 3 to 1, 1 to 2, 2 to 3, 3 to 1).let { l ->
        val debut = le(23, 0, 40); val total = l.sumOf { it.second }; var t = 0
        val types = listOf(TypePhase.Profond, TypePhase.Leger, TypePhase.Paradoxal, TypePhase.Eveil)
        l.map { (n, d) -> val a = debut + (le(23, 6, 52) - debut) * t / total; t += d; Phase(a, debut + (le(23, 6, 52) - debut) * t / total, types[n]) }
    }
    private val nuit = NuitResume(Nuit("n23", le(23, 0, 40), le(23, 6, 52), phases, 78))
    private val jour = JourResume("2026-12-23", repos = 51, pas = 6240, bpmMin = 47, bpmMax = 128, stressMoy = 25, energieFin = 40, spo2Moy = 96,
        points = (0..40).map { PointJour(maintenant - (40 - it) * 60_000L * 5, 60 + it % 7, 20 + it % 9, 40, 96, null, null) })
    val sante = DonneesSante(
        montre = EtatMontre(nom = "Instinct 2", batterie = 84, derniereSynchro = le(23, 19, 10)),
        resume = ResumeMontre(listOf(jour), listOf(nuit) + (17..22).map { NuitResume(Nuit("n$it", le(it, 0, 10), le(it, 6, 10 + it), phases.map { p -> val d = (23 - it) * 86_400_000L; Phase(p.debut - d, p.fin - d, p.type) }, 70 + it % 9)) },
            objectifs = Objectifs(8000, null, 6240, null), semaine = (17..23).map { JourSemaine("2026-12-$it", 5000 + (it * 733) % 5000, 50 + it % 4) }),
        direct = listOf(Pouls(maintenant, 63)),
        motMatin = MotIgor("Votre cœur s'est calmé plus tôt que d'habitude.", emptyList(), null),
    )

    // ── Agenda ──
    private fun rv(id: String, c: String, t: String, d: Long, f: Long, lieu: String? = null, r: Boolean = false) = OccurrenceAgenda(id, id, c, t, d, f, false, lieu = lieu, recurrent = r)
    val agenda = AgendaEtat(
        Agenda("Europe/Paris", listOf(
            CalendrierAgenda("t", "Travail", 0xFF6CB6E6, SorteCalendrier.NEXTCLOUD, true, true, true), CalendrierAgenda("p", "Projet", 0xFF4FC8BD, SorteCalendrier.NEXTCLOUD, true, true, false),
            CalendrierAgenda("s", "Sorties", 0xFFD66EAA, SorteCalendrier.LOCAL, true, true, false)), Synchro("ok", maintenant, null)),
        listOf(rv("1", "t", "Point d'équipe", le(23, 9), le(23, 10, 30)), rv("2", "p", "Revue de conception", le(23, 14), le(23, 16, 30)), rv("3", "s", "Dîner chez Camille", le(23, 20, 30), le(23, 23)), rv("4", "t", "Dentiste", le(24, 9, 15), le(24, 10), "Cabinet du centre")),
        jour = mercredi)

    // ── Notes ──
    private fun note(id: String, titre: String, corps: String, t: Long, sorte: SorteNote = SorteNote.NOTE, ep: Boolean = false) =
        Note(id, "camille", false, sorte, titre, "# $titre\n$corps", emptyList(), ep, NiveauIgor.FERMEE, false, 1, t, t, "telephone", false)
    val notes = NotesEtat(notes = listOf(
        note("1", "Courses", "- [x] Pain\n- [x] Lait\n- [ ] Piles\n- [ ] Terreau\n- [ ] Citrons", le(23, 9), SorteNote.LISTE, true),
        note("2", "Idées pour le balcon", "Tailler avant l'hiver", le(22, 9)), note("3", "Livres à lire", "Camille m'en a prêté deux", le(21, 9)),
        note("4", "Valise de ski", (1..14).joinToString("\n") { "- [${if (it < 10) "x" else " "}] Chose $it" }, le(20, 9), SorteNote.LISTE)))
}

abstract class PagesSuite(appareil: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(appareil))
    private fun prise(vue: @Composable () -> Unit) = paparazzi.snapshot { vue() }
    /** Une image un peu plus tard : ce qui s'ouvre par-dessus se pose à la deuxième. */
    private fun priseApres(vue: @Composable () -> Unit) {
        paparazzi.gif(androidx.compose.ui.platform.ComposeView(paparazzi.context).apply { setContent { CompositionLocalProvider(work.igor.theme.LocalAnimationsReduites provides true) { vue() } } }, "apres", start = 0, end = 300, fps = 10)
    }

    @Test fun sante() = prise { PageEssai.Onglet(ONGLET_SANTE) { PageSante(PageEssai.sante, OngletSante.Aujourdhui, GestesSante(), PageEssai.maintenant, PageEssai.zone) } }
    @Test fun santeSommeil() = prise { PageEssai.Onglet(ONGLET_SANTE) { PageSante(PageEssai.sante, OngletSante.Sommeil, GestesSante(), PageEssai.maintenant, PageEssai.zone) } }
    @Test fun santeSemaine() = prise { PageEssai.Onglet(ONGLET_SANTE) { PageSante(PageEssai.sante, OngletSante.Semaine, GestesSante(), PageEssai.maintenant, PageEssai.zone) } }
    @Test fun santeVide() = prise { PageEssai.Onglet(ONGLET_SANTE) { PageSante(DonneesSante(), OngletSante.Aujourdhui, GestesSante(), PageEssai.maintenant, PageEssai.zone) } }

    @Test fun agenda() = prise { PageEssai.Onglet(ONGLET_AGENDA) { PageAgenda(PageEssai.agenda, AgendaActions(), PageEssai.mercredi, PageEssai.maintenant) } }
    @Test fun agendaSemaine() = prise { PageEssai.Onglet(ONGLET_AGENDA) { PageAgenda(PageEssai.agenda.copy(vue = VueAgenda.SEMAINE), AgendaActions(), PageEssai.mercredi, PageEssai.maintenant) } }
    @Test fun agendaMois() = prise { PageEssai.Onglet(ONGLET_AGENDA) { PageAgenda(PageEssai.agenda.copy(vue = VueAgenda.MOIS), AgendaActions(), PageEssai.mercredi, PageEssai.maintenant) } }
    @Test fun agendaFeuille() = priseApres { PageEssai.Onglet(ONGLET_AGENDA) {
        PageAgenda(PageEssai.agenda, AgendaActions(), PageEssai.mercredi, PageEssai.maintenant)
        FeuilleDeLAgenda(FeuilleAgenda.Filtre, PageEssai.agenda, AgendaActions(), PageEssai.zone)
    } }

    @Composable private fun Notes(e: NotesEtat) = PageEssai.Onglet(ONGLET_NOTES) { NotesVue(e, NotesActions(), PageEssai.maintenant, PageEssai.zone) }
    @Test fun notes() = prise { Notes(PageEssai.notes) }
    @Test fun noteOuverte() = priseApres { Notes(PageEssai.notes.copy(ouverte = "4")) }
    @Test fun notesVides() = prise { Notes(NotesEtat(notes = emptyList())) }
}

class PagesPlieesShots : PagesSuite(Pliant.EXTERIEUR)
class PagesDeplieesShots : PagesSuite(Pliant.DEPLIE)
