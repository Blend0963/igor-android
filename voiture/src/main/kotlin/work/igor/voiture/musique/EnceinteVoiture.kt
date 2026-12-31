package work.igor.voiture.musique

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Un ordre du cœur à l'enceinte « Autoradio » (`GET /site/app/musique/enceinte/ordres`). */
sealed interface OrdreEnceinte {
    /** Un morceau : [suite], à enchaîner après celui qui joue ; [auto], il part seul dès qu'il est prêt. */
    data class Jouer(val id: String, val auto: Boolean, val suite: Boolean) : OrdreEnceinte
    data object Pause : OrdreEnceinte
    data object Lecture : OrdreEnceinte
    data object Stop : OrdreEnceinte
    data class Volume(val v: Float) : OrdreEnceinte
    /** À chaque ouverture du flux : ce que le cœur croit que l'autoradio a en main. */
    data class Reprise(val ids: List<String>, val lecture: Boolean, val volume: Float, val relie: Boolean) : OrdreEnceinte
    /** Music Assistant joint par le cœur, ou non. */
    data class Relie(val oui: Boolean) : OrdreEnceinte

    companion object {
        private val ID = Regex("^[a-z0-9]{1,12}-\\d{1,9}$")

        /** Une ligne du flux ; null : un battement, ou rien de connu. */
        fun lit(ligne: String): OrdreEnceinte? {
            if (!ligne.startsWith("data:")) return null
            val o = runCatching { Json.parseToJsonElement(ligne.removePrefix("data:").trim()) as JsonObject }.getOrNull() ?: return null
            fun p(k: String) = o[k] as? JsonPrimitive
            fun vrai(k: String) = p(k)?.takeIf { !it.isString }?.booleanOrNull == true
            fun gain(k: String) = p(k)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)?.toFloat()
            return when (p("t")?.takeIf { it.isString }?.content) {
                "jouer" -> p("id")?.content?.takeIf(ID::matches)?.let { Jouer(it, vrai("auto"), vrai("suite")) }
                "pause" -> Pause
                "lecture" -> Lecture
                "stop" -> Stop
                "volume" -> gain("v")?.let(::Volume)
                "relie" -> Relie(vrai("oui"))
                "reprise" -> Reprise(
                    (o["ids"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content?.takeIf(ID::matches) }.take(2),
                    vrai("lecture"), gain("volume") ?: 1f, vrai("relie"),
                )
                else -> null
            }
        }
    }
}

/** Ce que l'autoradio répond (`POST …/etat`) ; [mot] est celui du contrat. */
enum class QuoiEnceinte(val mot: String) {
    Pret("pret"), Joue("joue"), Charge("charge"), Pause("pause"), Reprise("reprise"), Fin("fin"), Erreur("erreur"), Position("position"),
}

/** Le lecteur du son (ExoPlayer) : il ne décide de rien. Ses événements reviennent à [EnceinteVoiture]. */
interface Platine {
    /** Les morceaux en main, celui qui joue d'abord. */
    val ids: List<String>
    /** Le son sort, ou sortirait si le réseau et le focus audio le laissaient. */
    val lance: Boolean
    /** Le son s'est arrêté sur une erreur : [lance] est alors faux, et lancer le prépare de nouveau. */
    val panne: Boolean get() = false
    /** Tout ce qui était en main est fini. */
    val finie: Boolean
    fun position(): Long
    fun remplace(id: String, lance: Boolean)
    /** Après celui qui joue, à la place de ce qui attendait. */
    fun enfile(id: String)
    fun lance()
    fun pause()
    fun vide()
    fun volume(v: Float)
    /** Une sortie audio neuve pour la suite : celle d'avant la mise en veille ne donne parfois plus aucun son. */
    fun renoue() {}
}

/**
 * L'enceinte de Music Assistant dans la voiture : les ordres du cœur vers la [Platine], ce qu'elle joue vraiment vers le
 * cœur ([dit]). Pure ; tout s'appelle sur un même fil.
 *
 * Une coupure ne s'entend pas : la platine joue sa réserve. Ce qui n'a pas pu être dit pendant ce temps l'est à la
 * réouverture du flux ([OrdreEnceinte.Reprise]).
 *
 * Contact coupé ([endort]) : la musique se met en pause et ne repart que sur un geste ([lecture]), ou un nouveau morceau demandé.
 */
class EnceinteVoiture(
    private val platine: Platine,
    /** Le cœur a oublié ce qui joue ici, et le son vient de finir (`true`) ou de s'arrêter (`false`) : à Music Assistant de donner la suite. */
    private val suite: (fini: Boolean) -> Unit = {},
    private val dit: (id: String, quoi: QuoiEnceinte, ms: Long?) -> Unit,
) {
    var relie = false
        private set
    /** Un morceau chargé sans partir seul : le cœur attend « prêt », puis dit « lecture ». */
    private var attendu: String? = null
    private val charges = mutableSetOf<String>()
    /** Le contact a été coupé depuis la dernière lecture. */
    var endormie = false
        private set
    private var oubliee = false
    /** Change à chaque geste, ordre ou nouveau morceau : une suite demandée avant ne vaut plus. */
    var tour = 0
        private set

    fun ordre(o: OrdreEnceinte) {
        when (o) {
            is OrdreEnceinte.Jouer -> if (o.suite && platine.ids.isNotEmpty()) platine.enfile(o.id) else neuf(o.id, o.auto)
            OrdreEnceinte.Pause -> pause()
            OrdreEnceinte.Lecture -> lecture()
            // Arrive souvent deux fois avant un nouveau morceau.
            OrdreEnceinte.Stop -> vide()
            is OrdreEnceinte.Volume -> platine.volume(o.v)
            is OrdreEnceinte.Relie -> relie = o.oui
            is OrdreEnceinte.Reprise -> reprise(o)
        }
    }

    private fun neuf(id: String, auto: Boolean) {
        tour++
        if (auto) eveille()
        oubliee = false
        charges.clear()
        attendu = if (auto) null else id
        platine.remplace(id, auto)
    }

    /** Un autre appareil a pris la place de celui-ci : la musique ne joue pas à deux endroits. */
    fun perdue() = vide()

    private fun vide() { tour++; attendu = null; oubliee = false; charges.clear(); platine.vide() }

    fun endort() { endormie = true; pause() }
    private fun eveille() { if (endormie) { endormie = false; platine.renoue() } }

    /** Un ordre, ou le doigt : l'effet est immédiat, sans attendre la maison. */
    // Même arrêtée (une erreur, un morceau fini) : la platine garderait sinon l'envie de repartir au morceau suivant.
    fun pause() { tour++; platine.pause() }
    /** La musique remise après « Parler à Igor » ou un message : pas un geste, donc jamais après une coupure du contact. */
    fun relance() { if (!endormie) lecture() }
    fun lecture() { tour++; eveille(); attendu = null; if (platine.ids.isNotEmpty() && !platine.lance) platine.lance() }

    private fun reprise(o: OrdreEnceinte.Reprise) {
        relie = o.relie
        platine.volume(o.volume)
        val ici = platine.ids.firstOrNull()
        if (o.ids.isEmpty()) {
            // Le cœur a oublié (redémarré, coupure longue) : le morceau en cours finit, rien n'est arraché. Joint à la
            // maison, il sait : la musique est ailleurs.
            // Contact coupé : le morceau en pause attend ici le geste qui le relance.
            val attend = !platine.finie && (if (oubliee) platine.lance || endormie else endormie && !o.relie)
            if (ici != null && !attend && (o.relie || !platine.lance || platine.finie)) vide() else oubliee = ici != null
            return
        }
        oubliee = false
        if (ici == null || ici !in o.ids) {
            val id = o.ids.first()
            neuf(id, o.lecture && !endormie)
            // En pause, et dit : « prêt » ferait repartir le son sans un geste.
            if (endormie) { attendu = null; if (o.lecture) dit(id, QuoiEnceinte.Pause, 0) }
            return
        }
        // Le morceau suivant a commencé pendant la coupure.
        if (o.ids.indexOf(ici) > 0) dit(ici, QuoiEnceinte.Joue, platine.position())
        for (id in platine.ids) if (id in charges && id in o.ids) dit(id, QuoiEnceinte.Charge, null)
        o.ids.drop(o.ids.indexOf(ici) + 1).firstOrNull { it !in platine.ids }?.let(platine::enfile)
        when {
            platine.finie && platine.ids.size == 1 -> dit(ici, QuoiEnceinte.Fin, null)
            // Arrêté sur une erreur, et attendu en lecture : préparé de nouveau, une fois par ouverture du flux.
            platine.panne && o.lecture && !endormie -> platine.lance()
            platine.lance && !o.lecture -> dit(ici, QuoiEnceinte.Reprise, platine.position())
            !platine.lance && o.lecture && attendu == null -> dit(ici, QuoiEnceinte.Pause, platine.position())
            else -> dit(ici, QuoiEnceinte.Position, platine.position())
        }
    }

    // ── Ce que dit la platine ──
    fun pret(id: String) { if (id == attendu) dit(id, QuoiEnceinte.Pret, null) }
    /** Le son de ce morceau commence (le premier, ou le suivant qui s'enchaîne). */
    fun debute(id: String) = dit(id, QuoiEnceinte.Joue, 0)
    fun charge(id: String) { if (id in platine.ids && charges.add(id)) dit(id, QuoiEnceinte.Charge, null) }
    fun enPause() { platine.ids.firstOrNull()?.let { if (attendu == null) dit(it, QuoiEnceinte.Pause, platine.position()) } }
    fun repart() { platine.ids.firstOrNull()?.let { dit(it, QuoiEnceinte.Reprise, platine.position()) } }
    fun fini() { platine.ids.lastOrNull()?.let { if (oubliee) suite(true) else dit(it, QuoiEnceinte.Fin, null) } }
    fun erreur(id: String) { if (oubliee) { if (!endormie) suite(false) } else dit(id, QuoiEnceinte.Erreur, null) }
    fun ouEnEst() { platine.ids.firstOrNull()?.let { if (platine.lance && !platine.finie) dit(it, QuoiEnceinte.Position, platine.position()) } }
}
