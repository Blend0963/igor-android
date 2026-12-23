package work.igor.commun

/**
 * Ce que le doigt sent quand il touche une tuile (vibrations « Expressif », choisies le 23 décembre 2026) : une intention,
 * une sensation, et un seul coup (deux pour une commande : l'appui et la remontée). La logique seule ; le motif d'Android est dans le socle (`MotifRetour`).
 */
enum class GesteTuile {
    /** Le coup net d'un bouton : la tuile ouvre, lance ou arrête quelque chose. */
    APPUI,
    /** La lampe, la prise, le ventilateur s'allume : un coup franc. */
    ALLUME,
    /** Le même, plus doux. */
    ETEINT,
    /** Scène, portail, garage : rien à l'appui, « c'est fait » quand la maison a répondu. */
    ATTEND,
    /** L'appareil ne répond pas : le refus. */
    REFUS;

    companion object {
        private val PORTES = setOf("gate", "garage", "door")

        fun de(spec: TileSpec, s: EntityState?): GesteTuile = when (val tap = tapOf(spec, s)) {
            Tap.Nothing -> REFUS
            Tap.Options, Tap.Site -> APPUI
            is Tap.Call -> {
                val domaine = tap.call.service.substringBefore('.'); val ordre = tap.call.service.substringAfter('.')
                when {
                    domaine == "scene" || (s?.domain == "cover" && (s.attributes["device_class"] as? kotlinx.serialization.json.JsonPrimitive)?.content in PORTES) -> ATTEND
                    domaine == "script" -> APPUI
                    ordre == "turn_on" -> ALLUME
                    ordre == "turn_off" -> ETEINT
                    ordre == "toggle" -> if (s?.state == "on") ETEINT else ALLUME
                    else -> APPUI
                }
            }
        }
    }
}
