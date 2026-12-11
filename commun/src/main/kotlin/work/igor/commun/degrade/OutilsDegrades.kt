package work.igor.commun.degrade

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import work.igor.commun.coeur.ClientAgenda
import work.igor.commun.coeur.LignesNote
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.SorteNote
import work.igor.commun.horsligne.CopieAgenda
import work.igor.commun.meteo.MeteoComplete
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Ce que l'appareil sait faire seul, pour le mode dégradé (Android dans l'application, un faux dans les essais) : les
 * copies et les files existantes des notes et de l'agenda, l'horloge d'Android, la météo gardée, Explorer. Les
 * actions rendent null quand elles sont faites, sinon la phrase qui dit ce qui l'empêche.
 */
interface OutilsLocaux {
    suspend fun notes(): List<Note>
    /** Ajoute [texte] à la liste [id] (copie et file des notes, comme la page Notes hors ligne). */
    suspend fun ajouteALaListe(id: String, texte: String): String?
    /** Crée une note de [texte] (copie et file des notes). */
    suspend fun creeNote(texte: String): String?
    suspend fun agenda(): CopieAgenda
    suspend fun minuteur(secondes: Int, nom: String?): String?
    suspend fun reveil(heure: Int, minute: Int, nom: String?): String?
    /** La dernière météo gardée par l'appareil (ici, sinon la maison), et l'heure de sa lecture. */
    suspend fun meteo(): Pair<MeteoComplete, Long>?
    suspend fun ouvreExplorer(): String?
}

/** Ce qu'un outil rend : le texte pour Mistral, et l'étiquette de ce qui a été fait (null : rien de fait). */
data class ResultatOutil(val texte: String, val fait: String?)

/**
 * Les outils du mode dégradé, en liste fermée (appel d'outils de Mistral) : lire et ajouter une note, lire l'agenda,
 * un minuteur, un réveil, la météo de l'appareil, ouvrir Explorer. Les arguments sont lus strictement (aucune clé de
 * plus, types et bornes). Jamais la maison, la mémoire, la santé, les photos ni une position précise.
 *
 * Les notes : seulement celles qu'Igor peut lire (« Lecture » ou « Lecture et ajout »), jamais une note gardée
 * « locale » ; l'ajout à une liste, seulement celles ouvertes à l'ajout.
 */
class OutilsDegrades(
    private val local: OutilsLocaux,
    private val zone: ZoneId,
    private val maintenant: () -> Long = System::currentTimeMillis,
    /** Les mots du ciel d'un code WMO (jour ou nuit) ; null : le code seul. */
    private val ciel: (Int, Boolean) -> String? = { _, _ -> null },
) {
    fun definitions(): JsonArray = JsonArray(listOf(
        outil(LIRE_NOTES, "Lit les notes et les listes qu'Igor a le droit de lire (copie de l'appareil).", emptyMap(), emptyList()),
        outil(AJOUTER_NOTE, "Ajoute un élément à une liste ouverte à Igor (liste), ou crée une nouvelle note (sans liste).",
            mapOf("texte" to prop("string", "Le texte à noter."), "liste" to prop("string", "Le titre de la liste (facultatif).")), listOf("texte")),
        outil(LIRE_AGENDA, "Lit l'agenda (copie de l'appareil) d'aujourd'hui et des jours suivants.",
            mapOf("jours" to prop("integer", "Nombre de jours à lire, de 1 à 14.")), emptyList()),
        outil(MINUTEUR, "Lance un minuteur sur l'horloge de l'appareil.",
            mapOf("secondes" to prop("integer", "Durée en secondes (1 à 86400)."), "nom" to prop("string", "Nom du minuteur (facultatif).")), listOf("secondes")),
        outil(REVEIL, "Règle un réveil sur l'horloge de l'appareil.",
            mapOf("heure" to prop("integer", "Heure, 0 à 23."), "minute" to prop("integer", "Minute, 0 à 59."), "nom" to prop("string", "Nom du réveil (facultatif).")),
            listOf("heure", "minute")),
        outil(METEO, "Donne la dernière météo gardée par l'appareil.", emptyMap(), emptyList()),
        outil(EXPLORER, "Ouvre Explorer, la carte d'Igor, sur l'appareil.", emptyMap(), emptyList()),
    ))

    suspend fun execute(a: AppelOutil): ResultatOutil {
        val args = a.arguments ?: return ResultatOutil("Arguments illisibles.", null)
        return try {
            when (a.nom) {
                LIRE_NOTES -> seul(args) { notes() }
                AJOUTER_NOTE -> seul(args, "texte", "liste") {
                    val t = texte(args, "texte", 500) ?: return@seul invalide()
                    val liste = facultatif(args, "liste", 80) ?: return@seul invalide()
                    ajoute(t, liste.valeur)
                }
                LIRE_AGENDA -> seul(args, "jours") {
                    val j = if (absent(args, "jours")) 3 else entier(args, "jours", 1..14) ?: return@seul invalide()
                    agenda(j)
                }
                MINUTEUR -> seul(args, "secondes", "nom") {
                    val s = entier(args, "secondes", 1..86_400) ?: return@seul invalide()
                    val nom = facultatif(args, "nom", 40) ?: return@seul invalide()
                    fait(local.minuteur(s, nom.valeur), "Minuteur", "Minuteur lancé : ${duree(s)}.")
                }
                REVEIL -> seul(args, "heure", "minute", "nom") {
                    val h = entier(args, "heure", 0..23) ?: return@seul invalide()
                    val m = entier(args, "minute", 0..59) ?: return@seul invalide()
                    val nom = facultatif(args, "nom", 40) ?: return@seul invalide()
                    fait(local.reveil(h, m, nom.valeur), "Réveil", "Réveil réglé à $h h ${m.toString().padStart(2, '0')}.")
                }
                METEO -> seul(args) { meteo() }
                EXPLORER -> seul(args) { fait(local.ouvreExplorer(), "Explorer", "Explorer est ouvert.") }
                else -> ResultatOutil("Outil inconnu : seuls ceux de la liste existent en mode dégradé.", null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sans le message d'origine : il pourrait porter le contenu d'une note.
            ResultatOutil("L'outil a échoué sur l'appareil.", null)
        }
    }

    private suspend fun notes(): ResultatOutil {
        val l = lisibles().take(NOTES_MAX)
        if (l.isEmpty()) return ResultatOutil("Aucune note ouverte à Igor dans la copie de l'appareil.", null)
        val sb = StringBuilder()
        for (n in l) {
            val bloc = "## ${n.titre.ifBlank { "Sans titre" }}${if (n.sorte == SorteNote.LISTE) " (liste)" else ""}\n${n.corps.take(CORPS_MAX)}\n\n"
            if (sb.length + bloc.length > TOTAL_MAX) break
            sb.append(bloc)
        }
        return ResultatOutil(sb.toString().trim(), null)
    }

    private suspend fun lisibles(): List<Note> = local.notes()
        .filter { it.supprimee == null && !it.local && it.igor != NiveauIgor.FERMEE }
        .sortedByDescending { it.modifiee }

    private suspend fun ajoute(texte: String, liste: String?): ResultatOutil {
        if (liste == null) return fait(local.creeNote(texte), "Note", "Note créée ; elle partira au site à son retour.")
        val cle = LignesNote.plier(liste).trim()
        val listes = lisibles().filter { it.sorte == SorteNote.LISTE && it.igor == NiveauIgor.AJOUT }
        // Par morceau seulement avec 3 caractères au moins (« co » ne doit pas tomber sur n'importe quelle liste).
        val l = listes.firstOrNull { LignesNote.plier(it.titre).trim() == cle }
            ?: listes.takeIf { cle.length >= 3 }?.firstOrNull { LignesNote.plier(it.titre).contains(cle) }
            ?: return ResultatOutil("Aucune liste « $liste » ouverte à l'ajout pour Igor.", null)
        return fait(local.ajouteALaListe(l.id, texte), "Liste", "Ajouté à « ${l.titre} » ; la liste partira au site à son retour.")
    }

    private suspend fun agenda(jours: Int): ResultatOutil {
        val auj = Instant.ofEpochMilli(maintenant()).atZone(zone).toLocalDate()
        val debut = auj.atStartOfDay(zone).toInstant().toEpochMilli()
        val fin = auj.plusDays(jours.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        val copie = local.agenda()
        if (copie.lectures.isEmpty()) return ResultatOutil("Aucune copie de l'agenda sur l'appareil.", null)
        val occ = copie.lectures.flatMap { runCatching { ClientAgenda.lisOccurrences(it.evenements) }.getOrDefault(emptyList()) }
            .distinctBy { it.id }.filter { it.fin > debut && it.debut < fin }.sortedBy { it.debut }.take(AGENDA_MAX)
        val lu = copie.lectures.maxOf { it.lu }
        val tete = "Copie de l'agenda lue le ${JOUR_HEURE.format(Instant.ofEpochMilli(lu).atZone(zone))}."
        if (occ.isEmpty()) return ResultatOutil("$tete Rien de prévu sur ces $jours jour(s) dans la copie.", null)
        val lignes = occ.joinToString("\n") { o ->
            val d = Instant.ofEpochMilli(o.debut).atZone(zone)
            "- ${JOUR.format(d)}${if (o.journee) " (toute la journée)" else " " + HEURE.format(d)} : ${o.titre.take(120)}"
        }
        return ResultatOutil("$tete\n$lignes", null)
    }

    private suspend fun meteo(): ResultatOutil {
        val (m, lu) = local.meteo() ?: return ResultatOutil("Aucune météo gardée sur l'appareil.", null)
        val z = Instant.ofEpochMilli(lu).atZone(zone)
        val n = m.maintenant
        val sb = StringBuilder("Météo gardée, lue le ${JOUR_HEURE.format(z)}, pour ${m.lieu.nom.take(60)}.")
        val maint = listOfNotNull(
            n.code?.let { c -> ciel(c, n.jour) ?: "code WMO $c" },
            n.temp?.let { "${it.roundToInt()} °C" }, n.ressentie?.let { "ressenti ${it.roundToInt()} °C" },
            n.ventKmh?.let { "vent ${it.roundToInt()} km/h" },
        )
        if (maint.isNotEmpty()) sb.append(" Alors : ").append(maint.joinToString(", ")).append('.')
        m.jours.take(3).forEach { j ->
            val parts = listOfNotNull(
                j.code?.let { c -> ciel(c, true) ?: "code WMO $c" },
                if (j.min != null && j.max != null) "${j.min.roundToInt()} à ${j.max.roundToInt()} °C" else null,
                j.pluieProba?.let { "pluie $it %" },
            )
            sb.append("\n- ${JOUR.format(j.date)} : ${parts.joinToString(", ")}")
        }
        return ResultatOutil(sb.toString(), null)
    }

    private fun fait(probleme: String?, etiquette: String, ok: String) =
        if (probleme == null) ResultatOutil(ok, etiquette) else ResultatOutil(probleme.take(200), null)

    private fun duree(s: Int): String = when {
        s % 3600 == 0 -> "${s / 3600} h"
        s >= 3600 -> "${s / 3600} h ${(s % 3600) / 60} min"
        s % 60 == 0 -> "${s / 60} min"
        s > 60 -> "${s / 60} min ${s % 60} s"
        else -> "$s s"
    }

    private inline fun seul(args: JsonObject, vararg cles: String, bloc: () -> ResultatOutil): ResultatOutil =
        if (args.keys.all { it in cles }) bloc() else invalide()

    private fun invalide() = ResultatOutil("Arguments refusés.", null)

    private class Facultatif(val valeur: String?)

    /** Absent : une valeur nulle ; présent, il doit être lisible (sinon null : arguments refusés). */
    private fun facultatif(o: JsonObject, k: String, max: Int): Facultatif? =
        if (absent(o, k)) Facultatif(null) else texte(o, k, max)?.let(::Facultatif)

    /** Absent ou `null` (Mistral écrit parfois `"nom": null`). */
    private fun absent(o: JsonObject, k: String) = o[k] == null || o[k] is kotlinx.serialization.json.JsonNull

    private fun texte(o: JsonObject, k: String, max: Int): String? {
        val p = o[k] as? JsonPrimitive ?: return null
        if (!p.isString) return null
        val t = p.content.replace(Regex("\\s+"), " ").trim()
        if (t.isEmpty() || t.length > max) return null
        return t
    }

    private fun entier(o: JsonObject, k: String, bornes: IntRange): Int? {
        val p = o[k] as? JsonPrimitive ?: return null
        if (p.isString) return null
        val d = p.doubleOrNull ?: return null
        val i = p.intOrNull ?: return null
        if (d != i.toDouble() || i !in bornes) return null
        return i
    }

    private fun outil(nom: String, description: String, props: Map<String, JsonObject>, requis: List<String>) = JsonObject(mapOf(
        "type" to JsonPrimitive("function"),
        "function" to JsonObject(mapOf(
            "name" to JsonPrimitive(nom), "description" to JsonPrimitive(description),
            "parameters" to JsonObject(mapOf(
                "type" to JsonPrimitive("object"), "properties" to JsonObject(props),
                "required" to JsonArray(requis.map(::JsonPrimitive)), "additionalProperties" to JsonPrimitive(false),
            )),
        )),
    ))

    private fun prop(type: String, description: String) = JsonObject(mapOf("type" to JsonPrimitive(type), "description" to JsonPrimitive(description)))

    companion object {
        const val LIRE_NOTES = "lire_notes"
        const val AJOUTER_NOTE = "ajouter_note"
        const val LIRE_AGENDA = "lire_agenda"
        const val MINUTEUR = "minuteur"
        const val REVEIL = "reveil"
        const val METEO = "meteo"
        const val EXPLORER = "ouvrir_explorer"
        val NOMS = setOf(LIRE_NOTES, AJOUTER_NOTE, LIRE_AGENDA, MINUTEUR, REVEIL, METEO, EXPLORER)
        private const val NOTES_MAX = 20
        private const val CORPS_MAX = 1_500
        private const val TOTAL_MAX = 6_000
        private const val AGENDA_MAX = 30
        private val JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
        private val HEURE = DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH)
        private val JOUR_HEURE = DateTimeFormatter.ofPattern("EEEE d MMMM 'à' HH:mm", Locale.FRENCH)
    }
}
