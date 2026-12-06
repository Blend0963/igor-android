package work.igor.commun.coeur

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Aim
import work.igor.commun.EntityState
import work.igor.commun.Registry
import work.igor.commun.ServiceCall

/*
 * Le réveil réglé dans l'application (tuile `alarm` d'un tableau, intégration Alarm Clocks), comme la fenêtre du mur
 * (`cards/src/wall/igor-alarm-card.js`) : les entités d'un réveil sont trouvées par son appareil (`switch.*_enabled`,
 * `time.*_alarm_time`, `switch.*_monday`…, `button.*_snooze` / `_dismiss`, `sensor.*_state` / `_next_alarm`).
 *
 * Ici on lit le registre du site (`/site/app/registre`) : un appareil qui a une entité `time.*_alarm_time` est un réveil.
 * La tuile ne donne pas (encore) l'identifiant de l'appareil à l'application (Board.kt ne garde qu'un booléen) : avec
 * plusieurs réveils, l'écran les montre tous.
 *
 * Les réglages passent par les services ordinaires (`/site/app/service`) : `switch.turn_on` / `turn_off`,
 * `time.set_value`, `button.press`. Le site les permet à un appareil administrateur dont le rôle les liste ; pour un
 * rôle « vues » (la tablette), `time.set_value` et `button.press` ne sont pas dans la liste de devices.ts.
 */

data class Reveil(
    val appareil: String, val nom: String,
    val actif: String?, val heure: String, val prochain: String?, val etat: String?,
    /** 1 (lundi) à 7 (dimanche) → l'interrupteur du jour. */
    val jours: Map<Int, String>,
    val repeter: String?, val arreter: String?,
)

/** Ce que montre l'écran : [heure] « HH:MM », [jours] 1 à 7 ; [sonne] : il sonne (ou est répété) en ce moment. */
data class EtatReveil(val actif: Boolean, val heure: String, val jours: Set<Int>, val sonne: Boolean)

object Reveils {
    private val JOURS = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
    private val COURTS = listOf("lun", "mar", "mer", "jeu", "ven", "sam", "dim")

    fun trouve(reg: Registry): List<Reveil> = reg.devices().mapNotNull { (appareil, ids) ->
        val heure = ids.firstOrNull { Regex("^time\\..*_alarm_time$").matches(it) } ?: return@mapNotNull null
        fun un(r: String) = ids.firstOrNull { Regex(r).matches(it) }
        Reveil(
            appareil = appareil, nom = reg.deviceName(appareil) ?: "Réveil",
            actif = un("^switch\\..*_enabled$"), heure = heure,
            prochain = un("^sensor\\..*_next_alarm$"), etat = un("^sensor\\..*_state$"),
            jours = JOURS.mapIndexedNotNull { i, j -> un("^switch\\..*_$j$")?.let { (i + 1) to it } }.toMap(),
            repeter = un("^button\\..*_snooze$"), arreter = un("^button\\..*_dismiss$"),
        )
    }.sortedBy { it.nom }

    fun etat(r: Reveil, etats: (String) -> EntityState?): EtatReveil = EtatReveil(
        actif = r.actif?.let(etats)?.state == "on",
        heure = etats(r.heure)?.state?.let(::heure) ?: "07:00",
        jours = r.jours.filter { etats(it.value)?.state == "on" }.keys,
        sonne = r.etat?.let(etats)?.state in setOf("ringing", "snoozed"),
    )

    /** « HH:MM » d'une heure lue ou tapée (« 7:5 », « 07:30:00 ») ; null si ce n'en est pas une. */
    fun heure(s: String): String? {
        val m = Regex("^(\\d{1,2}):(\\d{1,2})(:\\d{1,2})?$").matchEntire(s.trim()) ?: return null
        val h = m.groupValues[1].toInt()
        val mn = m.groupValues[2].toInt()
        if (h > 23 || mn > 59) return null
        return "%02d:%02d".format(h, mn)
    }

    fun joursTexte(jours: Set<Int>): String = when {
        jours.isEmpty() -> "aucun jour"
        jours.size == 7 -> "tous les jours"
        else -> jours.sorted().joinToString(", ") { COURTS[it - 1] }
    }

    /** Les appels qui mènent de [avant] à [apres], rien de plus ; une heure illisible n'est pas envoyée. */
    fun appels(r: Reveil, avant: EtatReveil, apres: EtatReveil): List<ServiceCall> = buildList {
        if (r.actif != null && avant.actif != apres.actif) add(bascule(r.actif, apres.actif))
        val h = heure(apres.heure)
        if (h != null && h != heure(avant.heure)) {
            add(ServiceCall("time.set_value", r.heure, JsonObject(mapOf("time" to JsonPrimitive("$h:00"))), Aim("$h:00")))
        }
        for ((jour, id) in r.jours.toSortedMap()) {
            val a = jour in avant.jours
            val b = jour in apres.jours
            if (a != b) add(bascule(id, b))
        }
    }

    fun repeter(r: Reveil): ServiceCall? = r.repeter?.let { ServiceCall("button.press", it) }
    fun arreter(r: Reveil): ServiceCall? = r.arreter?.let { ServiceCall("button.press", it) }

    private fun bascule(id: String, on: Boolean) = ServiceCall(if (on) "switch.turn_on" else "switch.turn_off", id, aim = Aim(if (on) "on" else "off"))
}

/**
 * Les rouleaux de l'heure du réveil (heures 00 à 23, minutes 00 à 59) : une très longue liste de [TOTAL] éléments dont
 * l'indice, ramené modulo le nombre de valeurs, donne la valeur ; on part du milieu, si bien qu'il « boucle » en pratique.
 */
object Rouleau {
    const val TOTAL = 100_000

    /** La valeur de l'élément [indice] d'un rouleau de [n] valeurs (0 à n - 1). */
    fun valeur(indice: Int, n: Int): Int = if (n <= 0) 0 else Math.floorMod(indice, n)

    /** L'indice de départ, au milieu de la liste, qui montre [valeur] (ramenée entre 0 et n - 1). */
    fun depart(valeur: Int, n: Int): Int {
        if (n <= 0) return 0
        val milieu = TOTAL / 2
        return milieu - Math.floorMod(milieu, n) + Math.floorMod(valeur, n)
    }

    /** « HH:MM » à partir de l'heure et des minutes (ramenées dans leurs bornes). */
    fun hhmm(h: Int, m: Int): String = String.format(java.util.Locale.ROOT, "%02d:%02d", Math.floorMod(h, 24), Math.floorMod(m, 60))

    /** L'heure et les minutes d'une heure lue (« 07:30 », « 06:45:00 ») ; 07:00 si elle est illisible. */
    fun lit(s: String): Pair<Int, Int> {
        val h = Reveils.heure(s) ?: return 7 to 0
        return h.substring(0, 2).toInt() to h.substring(3, 5).toInt()
    }

    fun deux(v: Int): String = String.format(java.util.Locale.ROOT, "%02d", v)
}
