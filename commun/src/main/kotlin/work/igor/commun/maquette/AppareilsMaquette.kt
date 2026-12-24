package work.igor.commun.maquette

import work.igor.commun.EntityState
import work.igor.commun.IGOR_WHITE
import work.igor.commun.lightColor
import work.igor.commun.num
import work.igor.commun.text

/*
 * Ce que montre la maquette, lu dans les états de la maison : les mêmes règles qu'au mur (croquis 193). Rien n'est supposé : un
 * appareil sans état (le rôle ne le lit pas, ou il a disparu) n'a pas de pastille.
 */

/** Le dessin d'une pastille. */
enum class SignePastille { LAMPE, VENTILO, VOLET, ASPI, THERMO, PRISE, TELE, ENCEINTE, IGOR }

/** La page où la maquette est posée : son angle, et ce qu'elle montre. */
enum class PageMaquette(val angle: Angle) {
    ACCUEIL(Angle(-.62f, .86f)), MAISON(Angle(-.62f, .98f)), SON(Angle(-.62f, .9f)), SECURITE(Angle(.55f, .8f)), REVEIL(Angle(2.5f, .62f)),
}

/** Un appareil posé : sa place, son état, sa couleur allumée. [grande] : une lampe (sa pastille est plus grande). */
data class Pastille(val id: String, val place: Place3, val signe: SignePastille, val allumee: Boolean, val couleur: Triple<Int, Int, Int>, val nom: String, val detail: String) {
    val grande: Boolean get() = signe == SignePastille.LAMPE
}

object AppareilsMaquette {
    private val ABSENT = setOf("unavailable", "unknown", "")
    private val TELE = Regex("t[ée]l[ée](?!phone)|\\btv\\b|projecteur", RegexOption.IGNORE_CASE)
    private fun estTele(s: EntityState) = s.domain == "media_player" && (s.text("device_class") == "tv" || TELE.containsMatchIn(s.name))

    fun signe(s: EntityState): SignePastille = when (s.domain) {
        "light" -> SignePastille.LAMPE
        "fan" -> SignePastille.VENTILO
        "cover" -> SignePastille.VOLET
        "vacuum" -> SignePastille.ASPI
        "climate", "humidifier" -> SignePastille.THERMO
        "switch" -> SignePastille.PRISE
        else -> if (estTele(s)) SignePastille.TELE else SignePastille.ENCEINTE
    }

    fun allume(s: EntityState): Boolean = when (s.domain) {
        "media_player" -> s.state == "playing"
        "cover" -> s.state == "open" || s.state == "opening"
        "vacuum" -> s.state == "cleaning"
        "climate" -> s.state !in ABSENT && s.state != "off"
        else -> s.state == "on"
    }

    private fun rvb(c: Long) = Triple((c shr 16 and 255).toInt(), (c shr 8 and 255).toInt(), (c and 255).toInt())
    /** La couleur d'une lampe sur la maquette ; elle ne la dit pas : le blanc chaud du croquis. */
    fun couleurLampe(s: EntityState): Triple<Int, Int, Int> = lightColor(s).let { if (it == IGOR_WHITE) Triple(255, 196, 130) else rvb(it) }

    fun couleur(s: EntityState): Triple<Int, Int, Int> = when (signe(s)) {
        SignePastille.LAMPE -> couleurLampe(s)
        SignePastille.VENTILO, SignePastille.THERMO -> Triple(79, 200, 189)
        SignePastille.VOLET, SignePastille.ASPI -> Triple(143, 180, 201)
        SignePastille.PRISE -> Triple(226, 169, 74)
        SignePastille.TELE -> Triple(108, 182, 230)
        SignePastille.ENCEINTE -> Triple(183, 156, 240)
        SignePastille.IGOR -> Triple(229, 50, 59)
    }

    fun etat(s: EntityState): String {
        if (s.state in ABSENT) return "indisponible"
        val on = allume(s)
        return when (s.domain) {
            "light" -> if (!on) "éteinte" else s.num("brightness")?.let { "${Math.round(it / 2.55)} %" } ?: "allumée"
            "cover" -> when (s.state) {
                "opening" -> "s'ouvre"; "closing" -> "se ferme"
                else -> if (!on) "fermé" else s.num("current_position")?.takeIf { it > 0 && it < 100 }?.let { "ouvert à ${Math.round(it)} %" } ?: "ouvert"
            }
            "media_player" -> if (on) "en lecture" else "au repos"
            "vacuum" -> when (s.state) { "cleaning" -> "aspire"; "returning" -> "rentre"; "docked" -> "à sa base"; "paused" -> "en pause"; "error" -> "en erreur"; else -> "au repos" }
            else -> if (on) "en marche" else "arrêté"
        }
    }

    /** Les pastilles de cette page : l'accueil sans la télé, le son avec ce qui en fait, le réveil et la sécurité sans aucune. */
    fun pastilles(plan: PlanMaison, etats: Map<String, EntityState>, page: PageMaquette): List<Pastille> = plan.places.entries.mapNotNull { (id, p) ->
        if (page == PageMaquette.REVEIL || page == PageMaquette.SECURITE) return@mapNotNull null
        if (id == PlanMaison.VOIX) return@mapNotNull if (page == PageMaquette.SON) Pastille(id, p, SignePastille.IGOR, true, Triple(229, 50, 59), "Voix d'Igor", "sa voix") else null
        val s = etats[id] ?: return@mapNotNull null
        val g = signe(s)
        if (page == PageMaquette.ACCUEIL && g == SignePastille.TELE) return@mapNotNull null
        if (page == PageMaquette.SON && g != SignePastille.TELE && g != SignePastille.ENCEINTE) return@mapNotNull null
        Pastille(id, p, g, allume(s), couleur(s), s.name, etat(s))
    }

    /** « Placer » : tout ce qui est posé, même muet, sous le nom que le site lui donne ([noms]) ou le sien. */
    fun aPlacer(places: Map<String, Place3>, etats: Map<String, EntityState>, noms: Map<String, String>): List<Pastille> = places.map { (id, p) ->
        if (id == PlanMaison.VOIX) return@map Pastille(id, p, SignePastille.IGOR, true, Triple(229, 50, 59), noms[id] ?: "Voix d'Igor", "sa voix")
        val s = etats[id] ?: EntityState(id, "unavailable", kotlinx.serialization.json.JsonObject(emptyMap()))
        Pastille(id, p, signe(s), allume(s), couleur(s), noms[id] ?: s.name, etat(s))
    }

    /** Les lampes posées, avec leur force : leur intensité, ou 80 % quand elles ne la disent pas. */
    fun lampes(plan: PlanMaison, etats: Map<String, EntityState>): List<LampeMaquette> = plan.places.entries.mapNotNull { (id, p) ->
        val s = etats[id]?.takeIf { it.domain == "light" } ?: return@mapNotNull null
        LampeMaquette(id, p.x, p.y, p.z, s.state == "on", s.num("brightness")?.let { maxOf(.06f, (it / 255).toFloat()) } ?: .8f, couleurLampe(s))
    }

    /** Le jour dehors : la nuit (le soleil de la maison, sinon l'heure), presque rien. */
    fun jour(etats: Map<String, EntityState>, heure: Int): Float {
        val nuit = when (etats["sun.sun"]?.state) { "below_horizon" -> true; "above_horizon" -> false; else -> heure < 8 || heure > 19 }
        return if (nuit) .06f else .9f
    }

    /** Le volet posé, de 0 (fermé) à 1 (ouvert) ; sans volet : ouvert. */
    fun volet(plan: PlanMaison, etats: Map<String, EntityState>): Float {
        val s = plan.places.keys.firstNotNullOfOrNull { id -> etats[id]?.takeIf { it.domain == "cover" } } ?: return 1f
        if (!allume(s)) return 0f
        return s.num("current_position")?.let { (it / 100).toFloat().coerceIn(0f, 1f) } ?: 1f
    }
}
