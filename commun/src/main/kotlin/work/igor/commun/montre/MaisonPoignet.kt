package work.igor.commun.montre

import work.igor.commun.Board
import work.igor.commun.Card
import work.igor.commun.EntityState
import work.igor.commun.NEVER_TOUCHED
import work.igor.commun.ServiceCall
import work.igor.commun.Tap
import work.igor.commun.TileSpec
import work.igor.commun.tapOf
import work.igor.commun.tileLook
import work.igor.connect.contrat.Notifier
import work.igor.connect.contrat.Wire

/** Une action de la maison proposée sur la montre : [libelle] est la réponse rapide (« Salon : allumer »). */
data class ActionMaison(val entite: String, val libelle: String, val appel: ServiceCall)

/**
 * La maison au poignet (M2, éteinte par défaut) : une notification « La maison » sur la montre, avec l'état court des
 * tuiles choisies et, en réponses rapides, leurs actions. Pur.
 *
 * - Seulement les tuiles du tableau du téléphone, et seulement l'action que fait leur toucher ([tapOf]) : rien de plus
 *   que ce que le téléphone permet déjà (le site vérifie encore le droit de l'appareil).
 * - Jamais une serrure ni l'alarme, même choisies (deux fois vérifié : au choix et à l'action).
 * - Une réponse qui ne correspond plus à une action d'aujourd'hui (l'état a changé entre-temps) n'agit pas :
 *   « Confirmez sur le téléphone ».
 */
object MaisonPoignet {
    const val MAX = 6
    const val ID = "maison"
    const val APP = "Igor"
    const val TITRE = "La maison"
    const val REFUS = "Confirmez sur le téléphone."
    /** Le texte de la notification : quelques lignes. */
    const val TEXTE_MAX = 400

    private val INTERDITS = setOf("lock", "alarm_control_panel")
    /** Les domaines qu'un toucher de tuile fait agir (Looks.tapOf), sans service nommé. */
    // Relecture de sécurité M2 : ni script, ni scène, ni bouton (ils peuvent tout faire, déverrouiller compris).
    private val AGISSENT = setOf("light", "switch", "input_boolean", "fan", "cover", "media_player", "vacuum")
    /** Les volets et stores s'ouvrent du poignet ; toute autre ouverture (portail, garage, porte, sans type) se ferme seulement. */
    private val OUVRABLES = setOf("shutter", "blind", "curtain", "shade", "awning")
    /** Un interrupteur dont le nom évoque un accès ou l'alarme n'est jamais au poignet (gâche, portail, sirène…). */
    private val ACCES = Regex("port[ae]|portail|garage|g[aâ]che|serrure|verrou|alarm|sir[eè]ne|door|gate|lock", RegexOption.IGNORE_CASE)
    private val ENTITE = Regex("^[a-z_]+\\.[a-z0-9_]+$")

    fun interdite(entite: String): Boolean = entite.substringBefore('.') in INTERDITS

    private fun nomAcces(entite: String, nom: String?): Boolean =
        entite.substringBefore('.') in setOf("switch", "input_boolean") && (ACCES.containsMatchIn(entite) || (nom != null && ACCES.containsMatchIn(nom)))

    /** Ouvrir un accès (portail, garage, porte, ouverture sans type) : jamais du poignet. */
    private fun ouvreUnAcces(appel: ServiceCall, s: EntityState): Boolean {
        if (appel.service.substringBefore('.') != "cover") return false
        val classe = (s.attributes["device_class"] as? kotlinx.serialization.json.JsonPrimitive)?.content
        if (classe in OUVRABLES) return false
        return appel.service.substringAfter('.') !in setOf("close_cover", "stop_cover")
    }

    /** Les entités gardées dans les réglages : lisibles, sans serrure ni alarme, sans doublon, [MAX] au plus. */
    fun garde(l: List<String>): List<String> = l.filter { it.length <= 120 && ENTITE.matches(it) && !interdite(it) }.distinct().take(MAX)

    /** Une tuile qu'on peut choisir : une entité que son toucher fait agir, ni réveil, ni options, ni serrure, ni alarme. */
    fun choisissable(t: TileSpec): Boolean {
        val e = t.entity ?: return false
        if (t.alarm || t.tap == "more-info" || interdite(e) || nomAcces(e, t.name)) return false
        if (e.substringBefore('.') !in AGISSENT) return false
        val s = t.service
        return s == null || (NEVER_TOUCHED.none(s::startsWith) && s.substringBefore('.') in AGISSENT)
    }

    /** Les tuiles du tableau qu'on peut choisir, dans l'ordre du tableau, une par entité. */
    fun tuiles(b: Board): List<TileSpec> {
        val out = mutableListOf<TileSpec>()
        fun carte(c: Card) {
            when (c) {
                is Card.Tiles -> out += c.tiles.filter(::choisissable)
                is Card.Grid -> c.cards.forEach(::carte)
                else -> {}
            }
        }
        b.views.forEach { v -> v.columns.flatten().forEach(::carte) }
        return out.distinctBy { it.entity }
    }

    private fun nom(t: TileSpec, s: EntityState?): String = (t.name ?: s?.name ?: t.entity ?: "").trim()

    /** Le verbe de l'action, dit court. */
    private fun verbe(a: ServiceCall, s: EntityState): String {
        val domaine = a.service.substringBefore('.')
        val service = a.service.substringAfter('.')
        return when {
            domaine == "scene" || domaine == "script" -> "lancer"
            service == "toggle" -> if (s.state == "on") "éteindre" else "allumer"
            service == "turn_on" -> "allumer"
            service == "turn_off" -> "éteindre"
            service == "open_cover" -> "ouvrir"
            service == "close_cover" -> "fermer"
            service == "stop_cover" -> "arrêter"
            service == "media_play_pause" -> if (s.state == "playing") "pause" else "lecture"
            service == "start" -> "démarrer"
            service == "pause" -> "pause"
            service == "return_to_base" -> "rentrer"
            service == "press" -> "appuyer"
            else -> "toucher"
        }
    }

    private fun libelle(nom: String, verbe: String): String {
        val fin = " : $verbe"
        val place = Wire.REPONSE_MAX - fin.length
        val n = if (nom.length <= place) nom else nom.take(place - 1).trimEnd() + "…"
        return n + fin
    }

    /** Les actions des tuiles choisies, dans l'ordre choisi ; seulement celles qu'un toucher ferait aujourd'hui. */
    fun actions(tuiles: List<TileSpec>, choisies: List<String>, etats: Map<String, EntityState>): List<ActionMaison> {
        val parEntite = tuiles.filter(::choisissable).associateBy { it.entity!! }
        val out = mutableListOf<ActionMaison>()
        for (e in choisies.distinct().take(MAX)) {
            val t = parEntite[e] ?: continue
            val s = etats[e] ?: continue
            val appel = (tapOf(t, s) as? Tap.Call)?.call ?: continue
            if (interdite(appel.entityId) || appel.entityId != e || NEVER_TOUCHED.any(appel.service::startsWith)) continue
            if (appel.service.substringBefore('.') !in AGISSENT || nomAcces(e, s.name) || ouvreUnAcces(appel, s)) continue
            val l = libelle(nom(t, s), verbe(appel, s))
            if (out.none { it.libelle == l }) out += ActionMaison(e, l, appel)
        }
        return out
    }

    /** L'état court des tuiles choisies, une ligne par tuile (« Salon : allumée »). */
    fun texte(tuiles: List<TileSpec>, choisies: List<String>, etats: Map<String, EntityState>): String {
        val parEntite = tuiles.filter(::choisissable).associateBy { it.entity!! }
        val lignes = choisies.distinct().take(MAX).mapNotNull { e ->
            val t = parEntite[e] ?: return@mapNotNull null
            val s = etats[e]
            "${nom(t, s)} : ${tileLook(t, s).detail}"
        }
        val texte = lignes.joinToString("\n").ifBlank { "Aucune tuile choisie." }
        return if (texte.length <= TEXTE_MAX) texte else texte.take(TEXTE_MAX - 1) + "…"
    }

    fun notification(tuiles: List<TileSpec>, choisies: List<String>, etats: Map<String, EntityState>, quand: Long): Notifier =
        Notifier(ID, APP, TITRE, texte(tuiles, choisies, etats), actions(tuiles, choisies, etats).map { it.libelle }, quand)

    /** Ce que la montre voit quand une réponse n'est pas suivie (sans réponses : on confirme sur le téléphone). */
    fun refus(quand: Long): Notifier = Notifier(ID, APP, TITRE, REFUS, emptyList(), quand)

    sealed interface Suite {
        data class Agir(val action: ActionMaison) : Suite
        data object Refuser : Suite
    }

    /** La réponse choisie sur la montre → l'action d'aujourd'hui qui porte exactement ce libellé, sinon refus. */
    fun suite(libelle: String?, actions: List<ActionMaison>): Suite =
        actions.firstOrNull { libelle != null && it.libelle == libelle }?.let { Suite.Agir(it) } ?: Suite.Refuser
}
