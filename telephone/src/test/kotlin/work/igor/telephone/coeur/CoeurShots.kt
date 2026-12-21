package work.igor.telephone.coeur

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import work.igor.commun.EntityState
import work.igor.commun.coeur.ChampReglage
import work.igor.commun.coeur.CodeHa
import work.igor.commun.coeur.EtatLienHa
import work.igor.commun.coeur.CoutJour
import work.igor.commun.coeur.CoutModele
import work.igor.commun.coeur.CoutPorte
import work.igor.commun.coeur.CoutSorte
import work.igor.commun.coeur.CoutsMois
import work.igor.commun.coeur.Etape
import work.igor.commun.coeur.EtatPasse
import work.igor.commun.coeur.EtatRappel
import work.igor.commun.coeur.Fait
import work.igor.commun.coeur.Fil
import work.igor.commun.coeur.FilResume
import work.igor.commun.coeur.Frequence
import work.igor.commun.coeur.ImageJointe
import work.igor.commun.coeur.MemoireFil
import work.igor.commun.coeur.MemoireVue
import work.igor.commun.coeur.MessageFil
import work.igor.commun.coeur.ModeFil
import work.igor.commun.coeur.OrigineFait
import work.igor.commun.coeur.Ou
import work.igor.commun.coeur.Rappel
import work.igor.commun.coeur.ReglagesCoeur
import work.igor.commun.coeur.Repete
import work.igor.commun.coeur.Reveil
import work.igor.commun.coeur.TypeReglage
import kotlinx.serialization.json.JsonObject
import work.igor.commun.coeur.Agenda
import work.igor.commun.coeur.CalendrierAgenda
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.commun.coeur.SorteCalendrier
import work.igor.commun.coeur.Synchro
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Les pages du cœur (croquis 70 et 71, version téléphone), avec des données inventées. */
class CoeurShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    private val zone = ZoneId.of("Europe/Paris")
    private val maintenant = ZonedDateTime.of(2026, 12, 5, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
    private fun il(min: Long) = maintenant - min * 60_000

    private val fils = listOf(
        FilResume("f1", "Chauffage du bureau", il(2), ModeFil.FIL, MemoireFil.SEULE, null, true, "Je regarde l'historique du radiateur…"),
        FilResume("f2", "Recette de la soupe", il(90), ModeFil.FIL, MemoireFil.PARTAGEE, null, false, "Pour quatre personnes, comptez…"),
        FilResume("f3", "Carte des transports", il(60 * 30), ModeFil.CODE, MemoireFil.SEULE, null, false, "La carte est prête."),
        FilResume("f4", "Vacances d'hiver", il(60 * 24 * 9), ModeFil.FIL, MemoireFil.SEULE, null, false, "Trois idées de séjour."),
    )
    private val onglets = @androidx.compose.runtime.Composable { Onglets(OngletCoeur.FILS, OngletCoeur.entries) {} }

    @Test fun filsListe() = paparazzi.snapshot { FilsListeVue(FilsEtat(fils = fils), FilsActions(), maintenant, zone, true, onglets) }

    @Test fun filsCreer() = paparazzi.snapshot { FilsListeVue(FilsEtat(fils = fils).creer(), FilsActions(), maintenant, zone, true, onglets) }

    @Test fun filsVide() = paparazzi.snapshot { FilsListeVue(FilsEtat(fils = emptyList()), FilsActions(), maintenant, zone, false) }

    @Test fun filEnTravail() = paparazzi.snapshot {
        val fil = Fil("f1", "Chauffage du bureau", ModeFil.FIL, MemoireFil.SEULE, null, listOf(
            MessageFil(true, "Pourquoi le bureau est-il froid le matin ?", il(5)),
            MessageFil(false, "Le radiateur s'allume à 7 h, mais la fenêtre reste ouverte jusqu'à 7 h 20 : la pièce perd la chaleur.", il(4),
                listOf(Etape("historique", "Historique : radiateur du bureau"), Etape("historique", "Historique : fenêtre du bureau"))),
            MessageFil(true, "Et ce matin ?", il(1)),
        ))
        FilVue(FilEtat("f1", fil = fil, enCours = true, etapes = listOf(Etape("etats", "États : thermomètre du bureau")), partiel = "Ce matin, la fenêtre",
            images = listOf(ImageJointe("image/jpeg", ByteArray(120_000)))), FilActions(), maintenant, zone)
    }

    private val faits = listOf(
        Fait("m1", "Vous préférez 19 °C dans le salon le soir.", "preference", 0.9, il(60 * 24 * 3), il(60), OrigineFait("site", "f2", il(60 * 24 * 3), "mets 19 le soir")),
        Fait("m2", "Le chat s'appelle Moka.", "identity", 1.0, il(60 * 24 * 40), null, OrigineFait("voix", null, il(60 * 24 * 40), null)),
        Fait("m3", "La chaudière se met en sécurité sous 1 bar.", "device", 0.8, il(60 * 24 * 8), null, null),
        Fait("m4", "Vous partez au travail vers 8 h en semaine.", "pattern", 0.7, il(60 * 24 * 12), il(60 * 24), null),
    )

    @Test fun memoire() = paparazzi.snapshot {
        MemoireVueEcran(MemoireEtat(vue = MemoireVue(faits, 3, emptyList())), MemoireActions(), maintenant, zone) { Onglets(OngletCoeur.MEMOIRE, OngletCoeur.entries) {} }
    }

    @Test fun memoireFaitOuvert() = paparazzi.snapshot { MemoireVueEcran(MemoireEtat(vue = MemoireVue(faits, 3, emptyList()), ouvert = "m1"), MemoireActions(), maintenant, zone) }

    @Test fun memoireToutEffacer() = paparazzi.snapshot {
        MemoireVueEcran(MemoireEtat(vue = MemoireVue(faits, 3, emptyList()), feuille = FeuilleMemoire.ToutEffacer(4, "etape2", "EFF")), MemoireActions(), maintenant, zone)
    }

    private val rappels = listOf(
        Rappel("r1", "Sortir les poubelles", maintenant + 9 * 3_600_000, Repete(Frequence.SEMAINE, listOf(4)), listOf(Ou.TELEPHONE, Ou.MAISON), EtatRappel.ACTIF, null, true),
        Rappel("r2", "Appeler le plombier", maintenant + 26 * 3_600_000, null, listOf(Ou.TELEPHONE), EtatRappel.ACTIF, null, false),
        Rappel("r3", "Arroser les plantes", maintenant + 72 * 3_600_000, Repete(Frequence.JOUR), listOf(Ou.TELEPHONE), EtatRappel.SUSPENDU, null, false),
    )

    @Test fun rappels() = paparazzi.snapshot { RappelsVue(RappelsEtat(rappels), RappelsActions(), maintenant, zone, true) { Onglets(OngletCoeur.RAPPELS, OngletCoeur.entries) {} } }

    @Test fun rappelNouveau() = paparazzi.snapshot {
        RappelsVue(RappelsEtat(rappels, feuille = FeuilleRappel.Edition.nouveau().copy(texte = "Rendre le livre", frequence = Frequence.SEMAINE, jours = setOf(1, 4))),
            RappelsActions(), maintenant, zone, true)
    }

    private val mois = CoutsMois(
        "2026-12", 3.42, 10.0,
        listOf(CoutPorte("site", 1.8), CoutPorte("voix", 0.9), CoutPorte("telephone", 0.72)),
        listOf(CoutSorte("conversation", 2.6), CoutSorte("voix", 0.5), CoutSorte("titres", 0.02), CoutSorte("ocr", 0.3)),
        (1..5).map { CoutJour("2026-12-0$it", 0.3 + it * 0.12) },
        listOf(CoutModele("mistral-large", 3.1, 820_000, 120_000), CoutModele("igor-local", 0.0, 400_000, 60_000)),
    )

    @Test fun couts() = paparazzi.snapshot { CoutsVue(CoutsEtat("2026-12", mois), CoutsActions(), maintenant, zone) { Onglets(OngletCoeur.COUTS, OngletCoeur.entries) {} } }

    @Test fun coutsModeles() = paparazzi.snapshot { CoutsVue(CoutsEtat("2026-11", mois.copy(mois = "2026-11"), vue = VueCouts.MODELE), CoutsActions(), maintenant, zone) }

    private val reglages = ReglagesCoeur(
        valeurs = mapOf("nom" to JsonPrimitive("Igor"), "vouvoiement" to JsonPrimitive(true), "temperature" to JsonPrimitive(0.4), "matin" to JsonPrimitive("07:30")),
        secrets = mapOf("mistral" to true, "cle_modele" to false),
        schema = listOf(
            ChampReglage("nom", "Igor", "Nom", "Comment il se présente.", TypeReglage.TEXTE, emptyList(), null, false),
            ChampReglage("vouvoiement", "Igor", "Vouvoyer", "", TypeReglage.INTERRUPTEUR, emptyList(), null, false),
            ChampReglage("temperature", "Modèles", "Température", "Entre 0 et 1.", TypeReglage.NOMBRE, emptyList(), null, true),
            ChampReglage("matin", "Résumé du matin", "Heure du résumé", "", TypeReglage.HEURE, emptyList(), null, false),
        ),
        historique = listOf(EtatPasse(il(60 * 26), "Téléphone", listOf("temperature"))),
        redemarrageAttendu = true,
    )

    @Test fun reglagesCoeur() = paparazzi.snapshot {
        ReglagesCoeurVue(ReglagesCoeurEtat(reglages, famille = "Igor").change("nom", "Igor!").copy(erreurs = mapOf("nom" to "Une seule ligne.")), ReglagesCoeurActions(), zone)
    }

    @Test fun reglagesCoeurSecret() = paparazzi.snapshot {
        ReglagesCoeurVue(ReglagesCoeurEtat(reglages).saisitSecret("mistral").tapeSecret("valeur-inventee"), ReglagesCoeurActions(), zone)
    }

    @Test fun reglagesCoeurHomeAssistant() = paparazzi.snapshot {
        ReglagesCoeurVue(ReglagesCoeurEtat(reglages, lienHa = EtatLienHa(true, il(60 * 24 * 3), il(2))), ReglagesCoeurActions(), zone, maintenant)
    }

    @Test fun reglagesCoeurCodeHa() = paparazzi.snapshot {
        ReglagesCoeurVue(ReglagesCoeurEtat(reglages, lienHa = EtatLienHa(false, null, null), codeHa = CodeHa("K7MP-Q4ZX", maintenant + 545_000)),
            ReglagesCoeurActions(), zone, maintenant)
    }

    @Test fun reveil() = paparazzi.snapshot {
        val r = Reveil("d1", "Réveil de la chambre", "switch.r_enabled", "time.r_alarm_time", "sensor.r_next_alarm", "sensor.r_state",
            (1..7).associateWith { "switch.r_j$it" }, "button.r_snooze", "button.r_dismiss")
        val etats = mapOf(
            "switch.r_enabled" to "on", "time.r_alarm_time" to "06:45:00", "sensor.r_next_alarm" to "2026-12-07T06:45:00+01:00", "sensor.r_state" to "ringing",
        ) + (1..5).associate { "switch.r_j$it" to "on" }
        ReveilVue(listOf(r), { id -> etats[id]?.let { EntityState(id, it, JsonObject(emptyMap())) } }, emptyMap(), null, null, ReveilActions())
    }

    @Test fun conversationImages() = paparazzi.snapshot {
        work.igor.telephone.ConversationView(
            lines = listOf(
                work.igor.commun.Said(true, "Qu'est-ce que c'est ?", pieces = 1),
                work.igor.commun.Said(false, "Une prise connectée : le voyant vert dit qu'elle est appairée."),
            ),
            busy = null, recording = false, typed = "", onTyped = {}, onSend = {}, onEye = {}, onBack = {},
            env = work.igor.telephone.Maquette.env, icons = work.igor.telephone.Maquette.icons,
            extras = work.igor.telephone.ExtrasConversation(listOf(ImageJointe("image/jpeg", ByteArray(300_000))), {}, {}, {}, {}, null),
        )
    }

    // ── Agenda (croquis 91) ──────────────────────────────────────────────
    private fun le(j: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val agenda = Agenda("Europe/Paris", listOf(
        CalendrierAgenda("c-p", "Personnel", 0xFF4FC3D9, SorteCalendrier.NEXTCLOUD, true, true, true),
        CalendrierAgenda("c-t", "Travail", 0xFFE2A94A, SorteCalendrier.NEXTCLOUD, true, true, false),
        CalendrierAgenda("c-m", "Maison", 0xFFB48CE0, SorteCalendrier.LOCAL, true, true, false),
        CalendrierAgenda("c-a", "Anniversaires", 0xFF7FB58F, SorteCalendrier.NEXTCLOUD, false, true, false),
    ), Synchro("ok", maintenant, null))
    private val evenements = listOf(
        OccurrenceAgenda("a1", "a1", "c-a", "Anniversaire de Léa", le(5, 0), le(6, 0), true, lectureSeule = true),
        OccurrenceAgenda("a2", "a2", "c-t", "Réunion d'équipe", le(5, 9, 30), le(5, 11), false, lieu = "Bureau", recurrent = true),
        OccurrenceAgenda("a3", "a3", "c-p", "Dentiste", le(5, 15), le(5, 16), false, lieu = "Cabinet du centre", alerteMin = 30),
        OccurrenceAgenda("a4", "a4", "c-m", "Courses pour dimanche", le(5, 18), le(5, 18, 45), false, enAttente = true),
        OccurrenceAgenda("a5", "a5", "c-p", "Piscine", le(7, 18), le(7, 19), false, recurrent = true),
        OccurrenceAgenda("a6", "a6", "c-t", "Garage : vidange", le(9, 8), le(9, 8, 45), false),
    )
    private val samedi = LocalDate.of(2026, 12, 5)
    private val ongletsAgenda = @androidx.compose.runtime.Composable { }  // Agenda : un onglet du tableau, sans rangée propre (21 déc.)

    @Test fun agendaJour() = paparazzi.snapshot { AgendaVue(AgendaEtat(agenda, evenements, jour = samedi), AgendaActions(), samedi, ongletsAgenda) }

    @Test fun agendaListe() = paparazzi.snapshot { AgendaVue(AgendaEtat(agenda, evenements, vue = VueAgenda.LISTE, jour = samedi), AgendaActions(), samedi, ongletsAgenda) }

    @Test fun agendaVide() = paparazzi.snapshot { AgendaVue(AgendaEtat(agenda.copy(synchro = Synchro("erreur", maintenant, "identifiants refusés")), emptyList(), jour = samedi), AgendaActions(), samedi, ongletsAgenda) }

    @Test fun agendaNouveau() = paparazzi.snapshot {
        AgendaVue(AgendaEtat(agenda, evenements, jour = samedi, feuille = FeuilleAgenda.Edition.nouveau(samedi, "c-p").copy(titre = "Contrôle technique", debut = "14:00", fin = "15:00", alerteMin = 60)),
            AgendaActions(), samedi)
    }

    @Test fun agendaOuvert() = paparazzi.snapshot { AgendaVue(AgendaEtat(agenda, evenements, jour = samedi, feuille = FeuilleAgenda.Ouvert("a3")), AgendaActions(), samedi) }

    @Test fun agendaSupprimerSerie() = paparazzi.snapshot { AgendaVue(AgendaEtat(agenda, evenements, jour = samedi, feuille = FeuilleAgenda.Supprimer("a2")), AgendaActions(), samedi) }
}
