package work.igor.telephone.page205

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import work.igor.commun.BankAccount
import work.igor.commun.BankAccountRef
import work.igor.commun.BankCard
import work.igor.commun.BankCategory
import work.igor.commun.BankModeCard
import work.igor.commun.BankShow
import work.igor.commun.Board
import work.igor.commun.EntityState
import work.igor.commun.LockMode
import work.igor.commun.SentRow
import work.igor.commun.View
import work.igor.commun.actualites.ThemeActualites
import work.igor.commun.actualites.TitreActualite
import work.igor.commun.bourse.LigneBourse
import work.igor.commun.bourse.LigneCalculee
import work.igor.commun.bourse.ListeBourse
import work.igor.commun.bourse.PointBourse
import work.igor.commun.bourse.Portefeuille
import work.igor.commun.bourse.TotalPortefeuille
import work.igor.commun.coeur.CoutJour
import work.igor.commun.coeur.CoutModele
import work.igor.commun.coeur.CoutPorte
import work.igor.commun.coeur.CoutSorte
import work.igor.commun.coeur.CoutsMois
import work.igor.commun.coeur.EtatRappel
import work.igor.commun.coeur.Fait
import work.igor.commun.coeur.Fil
import work.igor.commun.coeur.FilResume
import work.igor.commun.coeur.Frequence
import work.igor.commun.coeur.MemoireFil
import work.igor.commun.coeur.MemoireVue
import work.igor.commun.coeur.MessageFil
import work.igor.commun.coeur.ModeFil
import work.igor.commun.coeur.OrigineFait
import work.igor.commun.coeur.Ou
import work.igor.commun.coeur.Rappel
import work.igor.commun.coeur.Repete
import work.igor.commun.meteo.AirMeteo
import work.igor.commun.meteo.CouleurVigilance
import work.igor.commun.meteo.HeureMeteo
import work.igor.commun.meteo.JourMeteo
import work.igor.commun.meteo.LieuMeteo
import work.igor.commun.meteo.Maintenant
import work.igor.commun.meteo.MeteoComplete
import work.igor.commun.meteo.Pluie15
import work.igor.commun.meteo.Pollen
import work.igor.commun.meteo.RisqueVigilance
import work.igor.commun.meteo.Vigilance
import work.igor.telephone.ONGLET_ACTUALITES
import work.igor.telephone.ONGLET_BOURSE
import work.igor.telephone.Pliant
import work.igor.telephone.SettingsActions
import work.igor.telephone.SettingsInfo
import work.igor.telephone.SettingsView
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.coeur.CoutsActions
import work.igor.telephone.coeur.CoutsEtat
import work.igor.telephone.coeur.CoutsVue
import work.igor.telephone.coeur.FeuilleRappel
import work.igor.telephone.coeur.FilsActions
import work.igor.telephone.coeur.FilsEtat
import work.igor.telephone.coeur.FilsListeVue
import work.igor.telephone.coeur.MemoireActions
import work.igor.telephone.coeur.MemoireEtat
import work.igor.telephone.coeur.MemoireVueEcran
import work.igor.telephone.coeur.RappelsActions
import work.igor.telephone.coeur.RappelsEtat
import work.igor.telephone.coeur.RappelsVue
import work.igor.telephone.meteo.ActionsMeteo
import work.igor.telephone.meteo.EtatMeteoEcran
import work.igor.telephone.meteo.MeteoVue
import work.igor.telephone.meteo.OngletMeteo
import work.igor.telephone.meteo.PageMeteo
import work.igor.telephone.position.LocationGrant
import java.time.LocalDate
import kotlin.math.sin

/** Les données (inventées) du croquis pour la suite des pages. */
internal object Suite {
    val zone = PageEssai.zone; val maintenant = PageEssai.maintenant
    fun le(j: Int, h: Int, m: Int = 0) = PageEssai.le(j, h, m)

    val bourse = ListeBourse(listOf(
        LigneBourse("CAC 40", "^FCHI", 7412.0, "EUR", .6, true, (0..20).map { 100 + it + 3 * sin(it.toDouble()) }), LigneBourse("Or", "GC=F", 2310.0, "EUR", .2, true, (0..20).map { 100 + it * .5 + 2 * sin(it * .7) }),
        LigneBourse("Énergie", "ENR", 58.4, "EUR", -.8, true, (0..20).map { 100 - it + 3 * sin(it.toDouble()) })), listOf("CAC 40"), listOf("jour" to "24 h", "semaine" to "1 semaine", "mois" to "1 mois", "an" to "1 an", "5ans" to "5 ans"), emptyList(), "Cours différés.", true)
    val portefeuille = Portefeuille(listOf(LigneCalculee("Énergie", 100.0, 56.0, 5600.0, 5840.0, 240.0, 4.3, -.8, "EUR")), TotalPortefeuille(12000.0, 12480.0, 480.0, 4.0, .3), 0, "EUR")
    val points = (0..60).map { val v = 12330.0 + it * 2.5 + 40 * sin(it / 4.0) + 20 * sin(it * 1.3); PointBourse(maintenant - (60 - it) * 43_200_000L, v, v, v, v) }

    private fun e(id: String, v: String, a: String = "{}") = id to EntityState(id, v, Json.parseToJsonElement(a) as JsonObject)
    private val cats = listOf(Triple("Courses", 412, "c"), Triple("Maison", 290, "m"), Triple("Voiture", 198, "v"), Triple("Sorties", 120, "s"))
    val banque = Board("Banque", listOf(
        View("resume", "Résumé", null, listOf(listOf(BankCard(null, "sensor.total", listOf(BankAccount("Compte courant", "sensor.courant")), "sensor.depense", "sensor.recu", "sensor.budgets", emptyList())))),
        View("depenses", "Dépenses", null, listOf(listOf(BankModeCard(BankShow.Categories, null, categories = cats.map { BankCategory(it.first, "sensor.${it.third}", null, null, null) })))),
        View("operations", "Opérations", null, listOf(listOf(BankModeCard(BankShow.Operations, null, entity = "sensor.ops")))),
        View("budgets", "Budgets", null, listOf(listOf(BankModeCard(BankShow.Budgets, null)))), View("comptes", "Comptes", null, listOf(listOf(BankModeCard(BankShow.Accounts, null, accounts = listOf(BankAccountRef("Compte courant", "sensor.courant", null))))))), emptyMap())
    val envBanque = CardEnv(mapOf(e("sensor.total", "2431"), e("sensor.courant", "2431"), e("sensor.depense", "1120"), e("sensor.recu", "1800"), e("sensor.budgets", "0", """{"total_budget":1200,"total_spent_budgeted":1120}"""),
        e("sensor.ops", "2", """{"operations":[{"date":"2026-12-22","merchant":"Supermarché","amount":-34.2},{"date":"2026-12-21","merchant":"Train","amount":-27}]}""")) + cats.map { e("sensor.${it.third}", "${it.second}") },
        now = { java.time.Instant.ofEpochMilli(maintenant).atZone(zone) })

    val actus = listOf(ThemeActualites("une", "À la une", listOf(TitreActualite("Un télescope photographie une lune jamais vue", java.time.Instant.ofEpochMilli(le(23, 18, 30)).toString(), "Sciences", "https://exemple.fr/1"),
        TitreActualite("Les trains de nuit reviennent", null, "Transports", "https://exemple.fr/2"), TitreActualite("Un musée ouvre ses réserves", null, "Culture", "https://exemple.fr/3"), TitreActualite("La neige attendue dès samedi", null, "Météo", "https://exemple.fr/4"))),
        ThemeActualites("eco", "Économie", emptyList()), ThemeActualites("sport", "Sport", emptyList()), ThemeActualites("sci", "Sciences", emptyList()))

    val notifs = listOf(SentRow("19:27", "Un colis est devant la porte", "Igor a répondu au livreur.", "téléphone", le(23, 19, 27)), SentRow("19:20", "Rappel", "Sortir les poubelles", "téléphone", le(23, 19, 20)),
        SentRow("17:30", "Un nouvel appareil", "à placer sur le mur", "ha", le(23, 17, 30)), SentRow("22 déc. 22:10", "Igor est à jour", "ce qui change pour vous", "téléphone", le(22, 22, 10)))

    val journal = listOf(
        work.igor.commun.JournalRow("19:12", "Baisse la lumière du salon", "C'est fait, le salon est à 30 %.", "local · 0,6 s", work.igor.commun.Level.Ok, listOf("Salon · allumé"), emptyList()),
        work.igor.commun.JournalRow("18:40", "Lance la radio dans la cuisine", null, "échec · 2,1 s", work.igor.commun.Level.Bad, emptyList(), listOf("Cuisine · échec")),
        work.igor.commun.JournalRow("17:05", "Quel temps fera-t-il demain matin à la montagne", "Neige dès huit heures, moins trois degrés.", "en ligne · 1,8 s", work.igor.commun.Level.Warn, emptyList(), emptyList()),
        work.igor.commun.JournalRow("12:30", "Minuteur de dix minutes", "Dix minutes, c'est parti.", "local · 0,4 s", work.igor.commun.Level.Ok, emptyList(), emptyList()),
        work.igor.commun.JournalRow("09:02", "Ferme les volets du bureau", "Volets fermés.", "local · 0,5 s", work.igor.commun.Level.Ok, emptyList(), emptyList()),
        work.igor.commun.JournalRow("08:15", "Bonjour", "Bonjour.", "local · 0,3 s", work.igor.commun.Level.Ok, emptyList(), emptyList()),
    )

    private val temps = listOf(4, 4, 3, 3, 3, 3, 4, 4, 5, 6, 7, 8, 9, 9, 9, 9, 8, 8, 7, 7, 6, 6, 5, 5)
    private val pluie = mapOf(19 to 30, 20 to 40, 21 to 60, 22 to 40, 23 to 20)
    val meteo = MeteoComplete(LieuMeteo("maison", "Maison"), maintenant, "92", Maintenant(7.0, 5.0, 61, false, 82.0, 24.0, 40.0, 250.0, 1008.0, 1.0, 9000.0),
        listOf(0, 0, 3, 14, 34, 40, 26, 12).mapIndexed { i, v -> Pluie15(le(23, 19, 30) + i * 900_000L, v / 25.0) },
        (0..40).map { i -> val h = (19 + i) % 24; HeureMeteo(le(23, 19) + i * 3_600_000L, temps[h].toDouble(), if (i < 5) 61 else 2, h in 8..17, if (i < 5) pluie[h] else 0, null) },
        listOf(Triple(4, 9, 61), Triple(3, 9, 3), Triple(5, 11, 61), Triple(1, 8, 0), Triple(-2, 3, 73), Triple(0, 6, 3), Triple(2, 7, 61), Triple(1, 6, 3)).mapIndexed { i, (a, b, c) ->
            JourMeteo(LocalDate.of(2026, 12, 23).plusDays(i.toLong()), a.toDouble(), b.toDouble(), c, if (c == 61 || c == 73) 70 else 10, 0.0, 1.0, 30.0, le(23, 8, 40), le(23, 16, 58)) },
        AirMeteo(2, 31.0, 8.0, 14.0, 40.0, 12.0, "pm10"), listOf(Pollen("graminees", 0, 0.0), Pollen("aulne", 1, 4.0)), null, listOf("Prévisions : Météo-France par Open-Meteo"))
    val lieux = listOf(OngletMeteo("maison", "Maison"), OngletMeteo("ici", "Ici"), OngletMeteo("0b6b5a4e-12f3-4c7d-9a1e-3f2b8c9d0e1f", "Bureau"))
    fun ecranMeteo(m: MeteoComplete) = EtatMeteoEcran(lieux, "maison", mapOf("maison" to PageMeteo.Prete(m, "Maison", maintenant)))
    val vigilance = Vigilance(CouleurVigilance.ORANGE, listOf(RisqueVigilance("Vent violent", CouleurVigilance.ORANGE), RisqueVigilance("Pluie-inondation", CouleurVigilance.JAUNE)), le(24, 6), "mf")

    private fun r(id: String, t: String, q: Long, rep: Repete? = null, etat: EtatRappel = EtatRappel.ACTIF) = Rappel(id, t, q, rep, listOf(Ou.MAISON), etat, null, false)
    val rappels = RappelsEtat(rappels = listOf(r("1", "Sortir les poubelles", le(23, 21)), r("2", "Appeler le garage", le(24, 10)), r("3", "Arroser", le(26, 9), Repete(Frequence.SEMAINE, listOf(6)))))

    private fun f(id: String, t: String, x: String, q: Long) = FilResume(id, t, q, ModeFil.values().first { it != ModeFil.CODE }, MemoireFil.PARTAGEE, null, false, x)
    val fils = FilsEtat(fils = listOf(f("1", "Abonnements", "", le(23, 19)), f("2", "Recette du soir", "Risotto aux champignons", le(23, 18, 40)), f("3", "Trajet de demain", "Partir à 08:55", le(23, 12, 5)), f("4", "Idées de sorties", "Trois randonnées", le(21, 9))))
    val fil = Fil("1", "Abonnements", ModeFil.values().first { it != ModeFil.CODE }, MemoireFil.PARTAGEE, null, listOf(MessageFil(true, "Compare mes abonnements", le(23, 18, 59)),
        MessageFil(false, "Internet, musique et nom de domaine : **56 € par mois**. Le nom de domaine n'a pas servi depuis un an.", le(23, 19))))

    private fun fait(id: String, t: String, c: String, q: Long) = Fait(id, t, c, .9, q, null, OrigineFait("telephone", null, q, null))
    val memoire = MemoireEtat(vue = MemoireVue(listOf(fait("n", "Vous préférez une lumière chaude après 21 h.", "preference", le(22, 21))) + (1..23).map { fait("p$it", "Préférence $it", "preference", le(1, 9)) } +
        (1..11).map { fait("h$it", "Habitude $it", "pattern", le(1, 9)) } + (1..32).map { fait("a$it", "Appareil $it", "device", le(1, 9)) }, 0, emptyList()))

    val couts = CoutsMois("2026-12", 1.30, 10.0, listOf(CoutPorte("voix", .8), CoutPorte("site", .5)), listOf(CoutSorte("conversation", .9), CoutSorte("voix", .4)),
        listOf(3, 6, 2, 4, 8, 5, 3, 2, 9, 12, 4, 3, 6, 5, 7, 4, 2, 5, 8, 6, 3, 4, 9).mapIndexed { i, v -> CoutJour("2026-12-%02d".format(i + 1), v * .01) }, listOf(CoutModele("Modèle en ligne", 1.3, 120_000, 40_000)))
    val reglages = SettingsInfo("igor.example", "Téléphone", "telephone", "0.0.0", LockMode.Code, true, true, "Igor connecté", true, true, false, false, false, true, null, assistantReminder = true, vibrations = true, montre = "Instinct 2 · 84 %",
        // « Retrouver ce téléphone » : la position sans « Toujours », « Ne pas déranger » à allumer (les trois états se voient).
        retrouver = work.igor.commun.EtatRetrouver(connexion = true, position = true, toujours = false, dndVoulu = false, dndAcces = false, sdk = 34))
    val gestes = SettingsActions(onBoards = {}, onDevices = {}, onReglages = {}, onReglagesCoeur = {}, onModelesIa = {}, onMaj = {}, onMontre = {}, onAbilities = {}, onTrajets = {}, onApis = {})
}

abstract class PagesAutres(appareil: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(appareil))
    private fun prise(vue: @Composable () -> Unit) = paparazzi.snapshot { vue() }
    private fun priseApres(vue: @Composable () -> Unit) =
        paparazzi.gif(ComposeView(paparazzi.context).apply { setContent { CompositionLocalProvider(work.igor.theme.LocalAnimationsReduites provides true) { vue() } } }, "apres", start = 0, end = 300, fps = 10)
    private val zone = Suite.zone; private val maintenant = Suite.maintenant

    private fun bourse(valeur: String?, masque: Boolean = false) = prise { PageEssai.Onglet(ONGLET_BOURSE) { PageBourse(EtatPageBourse(Suite.bourse, null, Suite.portefeuille, valeur, "mois", Suite.points, null, false, masque), GestesBourse(), zone, maintenant) } }
    @Test fun bourse() = bourse(null)
    @Test fun bourseValeur() = bourse("CAC 40", masque = true)
    @Test fun banque() = prise { PageEssai.Onglet("igor:banque") { PageBanque(Suite.banque, "resume", {}, Suite.envBanque) } }
    @Test fun actualites() = prise { PageEssai.Onglet(ONGLET_ACTUALITES) { PageActualites(EtatPageActualites(Suite.actus, "une", null), GestesActualites(), maintenant, zone) } }
    @Test fun notifications() = prise { PageEssai.APart("Notifications", Traits205.cloche) { PageNotifications(Suite.notifs, 0, {}, Suite.envBanque, maintenant, zone) } }
    @Test fun notificationsVues() = prise { PageEssai.APart("Notifications", Traits205.cloche) { PageNotifications(Suite.notifs, maintenant, {}, Suite.envBanque, maintenant, zone) } }

    @Test fun notificationsJournal() = prise { PageEssai.APart("Notifications", Traits205.cloche) { PageNotifications(Suite.notifs.take(2), maintenant, {}, Suite.envBanque, maintenant, zone) { JournalIgor(Suite.journal) } } }

    private val ciel = Color(58, 96, 132)
    @Test fun meteo() = prise { PageEssai.APart("Météo", Traits205.nuage, ciel) { MeteoVue(Suite.ecranMeteo(Suite.meteo), ActionsMeteo(), maintenant, zone) } }
    @Test fun meteoVigilance() = prise { PageEssai.APart("Météo", Traits205.nuage, ciel) { MeteoVue(Suite.ecranMeteo(Suite.meteo.copy(vigilance = Suite.vigilance, pluie15 = emptyList())), ActionsMeteo(), maintenant, zone) } }
    @Test fun rappels() = prise { PageEssai.APart("Rappels", Traits205.cloche) { RappelsVue(Suite.rappels, RappelsActions(), maintenant, zone, true) } }
    @Test fun rappelPlusTard() = priseApres { PageEssai.APart("Rappels", Traits205.cloche) { RappelsVue(Suite.rappels.copy(feuille = FeuilleRappel.PlusTard("1")), RappelsActions(), maintenant, zone, true) } }
    @Test fun rappelsVides() = prise { PageEssai.APart("Rappels", Traits205.cloche) { RappelsVue(RappelsEtat(rappels = emptyList()), RappelsActions(), maintenant, zone, true) } }
    @Test fun fils() = prise { PageEssai.APart("Conversations", Traits205.bulle) { FilsListeVue(Suite.fils, FilsActions(onRappeler = {}), maintenant, zone, true, dernier = Suite.fil) } }
    @Test fun memoire() = prise { PageEssai.APart("Mémoire", Traits205.couches) { MemoireVueEcran(Suite.memoire, MemoireActions(), maintenant, zone) } }
    @Test fun memoireSorte() = prise { PageEssai.APart("Mémoire", Traits205.couches) { MemoireVueEcran(Suite.memoire.copy(categorie = "pattern"), MemoireActions(), maintenant, zone, vus = setOf("n")) } }
    @Test fun couts() = prise { PageEssai.APart("Coûts", Traits205.depenses) { CoutsVue(CoutsEtat("2026-12", Suite.couts), CoutsActions(), maintenant, zone) } }
    @Test fun reglages() = prise { PageEssai.APart("Réglages", Traits205.reglages) { SettingsView(Suite.reglages, Suite.gestes, position = { LignePosition(true, LocationGrant.Always, null, {}, {}, null) }) } }
}

class PagesAutresPlieesShots : PagesAutres(Pliant.EXTERIEUR)
class PagesAutresDeplieesShots : PagesAutres(Pliant.DEPLIE)
