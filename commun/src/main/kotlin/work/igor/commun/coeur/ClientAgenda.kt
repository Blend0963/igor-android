package work.igor.commun.coeur

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Porte
import work.igor.commun.SiteException
import java.time.LocalDate
import java.time.ZoneId

/*
 * L'agenda d'Igor (conception du 10 décembre 2026, croquis 91 ; `/site/app/agenda`) : les calendriers de la personne
 * (ceux d'Igor et ceux de Nextcloud), les événements d'une période, ajouter, modifier, supprimer. Les heures partent
 * en « heure de la maison » (« YYYY-MM-DDTHH:MM ») : le site les lit dans le fuseau qu'il rend ([Agenda.fuseau]).
 */

enum class SorteCalendrier { LOCAL, NEXTCLOUD }

data class CalendrierAgenda(
    val id: String, val nom: String, val couleur: Long, val sorte: SorteCalendrier,
    val ecriture: Boolean, val montre: Boolean, val defaut: Boolean,
)

/** L'état de la synchronisation avec Nextcloud : « ok », « erreur », « non_reglee ». */
data class Synchro(val etat: String, val a: Long?, val erreur: String?)

data class Agenda(val fuseau: String?, val calendriers: List<CalendrierAgenda>, val synchro: Synchro?)

data class OccurrenceAgenda(
    val id: String, val evenement: String, val calendrier: String, val titre: String,
    val debut: Long, val fin: Long, val journee: Boolean,
    val lieu: String? = null, val notes: String? = null, val alerteMin: Int? = null,
    val recurrent: Boolean = false, val enAttente: Boolean = false, val lectureSeule: Boolean = false,
)

enum class FrequenceAgenda(val cle: String) { JOUR("jour"), SEMAINE("semaine"), MOIS("mois"), ANNEE("annee") }

/** Pour une occurrence d'une série : celle-ci, celle-ci et les suivantes, toute la série. */
enum class Portee(val cle: String) { CELLE_CI("celle_ci"), SUIVANTES("suivantes"), SERIE("serie") }

/** [debut], [fin] : « YYYY-MM-DDTHH:MM », ou « YYYY-MM-DD » pour une journée entière (fin incluse). */
data class NouvelEvenement(
    val titre: String, val debut: String, val fin: String? = null, val journee: Boolean = false,
    val lieu: String? = null, val notes: String? = null, val calendrier: String? = null,
    val repetition: FrequenceAgenda? = null, val alerteMin: Int? = null,
)

/** Seul ce qui est donné part ; [sansAlerte] retire l'alerte. */
data class ChangementEvenement(
    val titre: String? = null, val debut: String? = null, val fin: String? = null,
    val lieu: String? = null, val notes: String? = null, val alerteMin: Int? = null, val sansAlerte: Boolean = false,
)

class ClientAgenda(private val porte: Porte) {
    suspend fun calendriers(): Agenda = lisAgenda(calendriersBruts())

    /** La réponse telle quelle (le widget la garde pour la relire hors ligne, par [lisAgenda]). */
    suspend fun calendriersBruts(): String = demande("GET", "$BASE/calendriers")

    /** Les occurrences des calendriers montrés, du jour [de] au jour [a] inclus (100 jours au plus). */
    suspend fun evenements(de: LocalDate, a: LocalDate): List<OccurrenceAgenda> = lisOccurrences(evenementsBruts(de, a))

    /** La réponse telle quelle (relue par [lisOccurrences]). */
    suspend fun evenementsBruts(de: LocalDate, a: LocalDate): String = demande("GET", "$BASE/evenements?de=$de&a=$a")

    suspend fun ajoute(n: NouvelEvenement): OccurrenceAgenda? {
        val titre = titre(n.titre) ?: throw SiteException(0, "Écrivez un titre.")
        verifieDates(n.debut, n.fin, n.journee)
        val corps = CoeurWire.corps(
            "titre" to JsonPrimitive(titre), "debut" to JsonPrimitive(n.debut), "fin" to CoeurWire.s(n.fin),
            "journee" to JsonPrimitive(n.journee), "lieu" to CoeurWire.s(n.lieu?.trim()?.ifEmpty { null }?.take(LIEU_MAX)),
            "notes" to CoeurWire.s(n.notes?.trim()?.ifEmpty { null }?.take(NOTES_MAX)),
            "calendrier" to n.calendrier?.let { JsonPrimitive(CoeurWire.id(it)) },
            "repetition" to n.repetition?.let { JsonObject(mapOf("frequence" to JsonPrimitive(it.cle))) },
            "alerteMin" to n.alerteMin?.coerceIn(0, ALERTE_MAX)?.let(::JsonPrimitive),
        )
        return (CoeurWire.objet(demande("POST", "$BASE/evenements", corps))["occurrence"] as? JsonObject)?.let(::occurrence)
    }

    suspend fun modifie(id: String, c: ChangementEvenement, portee: Portee = Portee.SERIE): OccurrenceAgenda? {
        val t = c.titre?.let { titre(it) ?: throw SiteException(0, "Écrivez un titre.") }
        c.debut?.let { verifieDates(it, c.fin, it.length == 10) }
        val corps = CoeurWire.corps(
            "titre" to CoeurWire.s(t), "debut" to CoeurWire.s(c.debut), "fin" to CoeurWire.s(c.fin),
            "lieu" to CoeurWire.s(c.lieu?.trim()?.take(LIEU_MAX)), "notes" to CoeurWire.s(c.notes?.trim()?.take(NOTES_MAX)),
            "alerteMin" to (if (c.sansAlerte) JsonNull else c.alerteMin?.coerceIn(0, ALERTE_MAX)?.let(::JsonPrimitive)),
            "portee" to JsonPrimitive(portee.cle),
        )
        return (CoeurWire.objet(demande("PATCH", "$BASE/evenements/${CoeurWire.id(id)}", corps))["occurrence"] as? JsonObject)?.let(::occurrence)
    }

    suspend fun supprime(id: String, portee: Portee = Portee.SERIE) {
        demande("DELETE", "$BASE/evenements/${CoeurWire.id(id)}?portee=${portee.cle}")
    }

    /** « Synchroniser » maintenant (la personne du compte Nextcloud seulement). */
    suspend fun synchronise(): Synchro? {
        val s = CoeurWire.objet(demande("POST", "$BASE/synchro", "{}".toByteArray()))["synchro"] as? JsonObject
        return s?.texte("etat", 20)?.let { Synchro(it, s.long("a"), s.texte("erreur", 200)) }
    }

    /** Comme [Porte.demande], mais un refus 400 garde la phrase du site (écrite pour la personne : « la fin doit… »). */
    private suspend fun demande(methode: String, chemin: String, corps: ByteArray? = null): String {
        val a = porte.appel(methode, chemin, corps)
        if (a.status in 200..299) return a.body
        val mot = CoeurWire.mot(a.body)
        if (a.status == 400 && !mot.isNullOrBlank()) throw SiteException(400, CoeurWire.propre(mot, 200).replaceFirstChar { it.uppercase() } + ".", mot)
        throw SiteException(a.status, CoeurWire.refus(a.status, PARTI), mot)
    }

    private fun titre(t: String): String? = CoeurWire.propre(t.trim(), TITRE_MAX).trim().ifEmpty { null }

    private fun verifieDates(debut: String, fin: String?, journee: Boolean) {
        val forme = if (journee) JOUR else HEURE
        if (!forme.matches(debut) || (fin != null && !forme.matches(fin))) throw SiteException(0, "Date illisible.")
        if (fin != null && (if (journee) fin < debut else fin <= debut)) throw SiteException(0, "La fin doit venir après le début.")
    }

    companion object {
        const val BASE = "/site/app/agenda"
        const val TITRE_MAX = 200
        const val LIEU_MAX = 200
        const val NOTES_MAX = 2000
        const val ALERTE_MAX = 40_320
        /** La couleur d'un calendrier illisible : le gris sourd d'Igor. */
        const val SOURD = 0xFF9A948AL
        private const val PARTI = "Cet événement n'existe plus."
        private val COULEUR = Regex("^#[0-9A-Fa-f]{6}$")
        private val JOUR = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        private val HEURE = Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}$")

        fun fuseauConnu(z: String): Boolean = runCatching { ZoneId.of(z) }.isSuccess

        /** Une réponse de `/agenda/calendriers`, lue avec la même tolérance que [calendriers]. */
        fun lisAgenda(corps: String): Agenda {
            val o = CoeurWire.objet(corps)
            val l = o.objets("calendriers").mapNotNull(::calendrier)
            val s = o["synchro"] as? JsonObject
            val synchro = s?.texte("etat", 20)?.let { Synchro(it, s.long("a"), s.texte("erreur", 200)) }
            return Agenda(o.texte("fuseau", 64)?.takeIf(::fuseauConnu), l, synchro)
        }

        /** Une réponse de `/agenda/evenements`. */
        fun lisOccurrences(corps: String): List<OccurrenceAgenda> = CoeurWire.objet(corps).objets("occurrences").mapNotNull(::occurrence)

        private fun calendrier(o: JsonObject): CalendrierAgenda? {
            val id = o.texte("id")?.takeIf { CoeurWire.ID.matches(it) } ?: return null
            val nom = o.texte("nom", 80)?.takeIf { it.isNotBlank() } ?: return null
            val couleur = o.texte("couleur", 7)?.takeIf { COULEUR.matches(it) }?.let { 0xFF000000L or it.drop(1).toLong(16) } ?: SOURD
            val sorte = if (o.texte("sorte") == "nextcloud") SorteCalendrier.NEXTCLOUD else SorteCalendrier.LOCAL
            return CalendrierAgenda(id, nom, couleur, sorte, o.oui("ecriture"), o.oui("montre"), o.oui("defaut"))
        }

        private fun occurrence(o: JsonObject): OccurrenceAgenda? {
            val id = o.texte("id")?.takeIf { CoeurWire.ID.matches(it) && !it.contains("..") } ?: return null
            val titre = o.texte("titre", TITRE_MAX)?.takeIf { it.isNotBlank() } ?: return null
            val debut = o.long("debut") ?: return null
            val fin = o.long("fin")?.takeIf { it >= debut } ?: return null
            return OccurrenceAgenda(
                id, o.texte("evenement")?.takeIf { CoeurWire.ID.matches(it) } ?: id, o.texte("calendrier", 100) ?: "", titre, debut, fin, o.oui("journee"),
                o.texte("lieu", LIEU_MAX)?.ifBlank { null }, o.texte("notes", NOTES_MAX)?.ifBlank { null }, o.long("alerteMin")?.toInt()?.coerceIn(0, ALERTE_MAX),
                o.oui("recurrent"), o.oui("enAttente"), o.oui("lectureSeule"),
            )
        }
    }
}
