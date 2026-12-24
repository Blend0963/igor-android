package work.igor.telephone.coeur

import work.igor.commun.coeur.EtatRappel
import work.igor.commun.coeur.Frequence
import work.igor.commun.coeur.NouveauRappel
import work.igor.commun.coeur.Ou
import work.igor.commun.coeur.Rappel
import work.igor.commun.coeur.Repete
import work.igor.commun.coeur.Reveils
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/* Les rappels dans l'application (croquis 71, écrans 22 à 26) : l'état pur. */

enum class OngletRappels(val titre: String) { A_VENIR("À venir"), RECURRENTS("Récurrents"), PASSES("Passés") }

sealed interface FeuilleRappel {
    /** Créer ([id] null) ou modifier : [jour], 0 = aujourd'hui ; [heure] « HH:MM ». */
    data class Edition(
        val id: String?, val texte: String, val jour: Int, val heure: String,
        val frequence: Frequence?, val jours: Set<Int>, val ou: Set<Ou>, val commun: Boolean,
    ) : FeuilleRappel {
        fun quand(maintenant: Long, zone: ZoneId): Long? {
            val h = Reveils.heure(heure) ?: return null
            val d = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate().plusDays(jour.toLong())
            return d.atTime(LocalTime.parse(h)).atZone(zone).toInstant().toEpochMilli()
        }

        fun repete(): Repete? = frequence?.let { Repete(it, if (it == Frequence.SEMAINE) jours.sorted() else emptyList()) }

        /** Ce qui part, ou null si l'heure n'en est pas une (le texte vide est dit par le client). */
        fun nouveau(maintenant: Long, zone: ZoneId): NouveauRappel? {
            val q = quand(maintenant, zone) ?: return null
            return NouveauRappel(texte.trim(), q, repete(), Ou.entries.filter { it in ou }, commun)
        }

        companion object {
            fun nouveau() = Edition(null, "", 1, "09:00", null, emptySet(), setOf(Ou.TELEPHONE), false)
            fun de(r: Rappel, maintenant: Long, zone: ZoneId): Edition {
                val z = Instant.ofEpochMilli(r.quand).atZone(zone)
                val jour = java.time.temporal.ChronoUnit.DAYS.between(Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate(), z.toLocalDate()).toInt().coerceAtLeast(0)
                return Edition(r.id, r.texte, jour, "%02d:%02d".format(z.hour, z.minute), r.repete?.tous, r.repete?.jours?.toSet() ?: emptySet(), r.ou.toSet(), r.commun)
            }
        }
    }
    data class Menu(val id: String) : FeuilleRappel
    /** « Plus tard » (croquis 205) : le repousser d'une heure, à ce soir, à demain. */
    data class PlusTard(val id: String) : FeuilleRappel
    data class Supprimer(val id: String) : FeuilleRappel
}

data class RappelsEtat(
    val rappels: List<Rappel>? = null,
    val probleme: String? = null,
    val onglet: OngletRappels = OngletRappels.A_VENIR,
    val feuille: FeuilleRappel? = null,
    val dit: String? = null,
    val occupe: Boolean = false,
    /** Les titres des notes de la copie du téléphone, pour nommer la note d'un rappel. */
    val notes: Map<String, String> = emptyMap(),
) {
    fun rappel(id: String) = rappels?.firstOrNull { it.id == id }

    /** La note attachée au rappel, en mots : son titre, ou « une note » si le téléphone ne la connaît pas ; null : aucune. */
    fun noteDe(r: Rappel): String? = r.note?.let { notes[it] ?: "une note" }

    fun groupes(maintenant: Long, zone: ZoneId): List<Pair<String, List<Rappel>>> {
        val l = rappels ?: emptyList()
        return when (onglet) {
            OngletRappels.RECURRENTS -> listOf("" to l.filter { it.repete != null && it.etat != EtatRappel.PASSE }.sortedBy { it.quand })
            OngletRappels.PASSES -> listOf("" to l.filter { it.etat == EtatRappel.PASSE }.sortedByDescending { it.passeA ?: it.quand })
            OngletRappels.A_VENIR -> {
                val jour = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
                val g = l.filter { it.repete == null && it.etat != EtatRappel.PASSE }.sortedBy { it.quand }.groupBy {
                    val d = Instant.ofEpochMilli(it.quand).atZone(zone).toLocalDate()
                    when {
                        !d.isAfter(jour) -> "Aujourd'hui"
                        d == jour.plusDays(1) -> "Demain"
                        else -> "Plus tard"
                    }
                }
                listOf("Aujourd'hui", "Demain", "Plus tard").mapNotNull { t -> g[t]?.let { t to it } }
            }
        }.filter { it.second.isNotEmpty() }
    }
}

/** Quand sonne un rappel, en mots (« ce soir, 22:30 », « demain, 10:00 », « chaque dim., 18:00 »). */
object Quand {
    private val FR = Locale.FRENCH
    private val JOURS = listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim.")

    fun jourTexte(d: LocalDate, aujourdhui: LocalDate): String = when (d) {
        aujourdhui -> "aujourd'hui"
        aujourdhui.plusDays(1) -> "demain"
        else -> d.format(DateTimeFormatter.ofPattern("EEE d MMM", FR))
    }

    fun texte(r: Rappel, maintenant: Long, zone: ZoneId): String {
        val z = Instant.ofEpochMilli(r.quand).atZone(zone)
        val h = "%02d:%02d".format(z.hour, z.minute)
        val rep = r.repete
        if (rep != null) return when (rep.tous) {
            Frequence.JOUR -> "chaque jour, $h"
            Frequence.MOIS -> "chaque mois le ${z.dayOfMonth}, $h"
            Frequence.SEMAINE -> "chaque ${(rep.jours.ifEmpty { listOf(z.dayOfWeek.value) }).sorted().joinToString(", ") { JOURS[it - 1] }}, $h"
        }
        val aujourdhui = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val d = z.toLocalDate()
        return when {
            d == aujourdhui && z.hour >= 18 -> "ce soir, $h"
            else -> "${jourTexte(d, aujourdhui)}, $h"
        }
    }
}
