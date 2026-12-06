package work.igor.commun.coeur

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/*
 * Le rendu riche d'une réponse d'Igor dans un fil (croquis 77, « le contrat commun ») : le texte devient des blocs
 * (titres, paragraphes, listes, citations, règles, code, tableaux, graphiques, sondages) que l'écran dessine. Les
 * mêmes règles que le site (`fils.js` : `rendre`, `markdown`, `enLigne`, `graphiqueOuCode`) : un bloc ```` ``` ````
 * non fermé court jusqu'à la fin (le texte qui arrive en flux), un lien ne mène qu'à `https://` ou à un fichier
 * d'Igor (`api/media/<uuid>`), un graphique ou un sondage illisible se montre comme du code.
 */

enum class TypeGraphique(val cle: String) { BAR("bar"), LINE("line"), AREA("area"), STACKED("stacked"), PIE("pie") }

data class SerieGraphique(val nom: String, val valeurs: List<Double?>)

/** Une part d'un camembert : [index] de l'étiquette, sa valeur (> 0), son pourcentage arrondi à l'entier. */
data class PartGraphique(val index: Int, val etiquette: String, val valeur: Double, val pourcent: Int)

/** Un bloc ```` ```chart ```` validé : au plus 6 séries, 200 étiquettes, chaque série de la longueur des étiquettes. */
data class SpecGraphique(
    val type: TypeGraphique,
    val titre: String?,
    val unite: String?,
    val etiquettes: List<String>,
    val series: List<SerieGraphique>,
) {
    /** Les parts du camembert : la première série seule, valeurs > 0 seulement. */
    fun parts(): List<PartGraphique> {
        val s = series.firstOrNull() ?: return emptyList()
        val total = s.valeurs.sumOf { if (it != null && it > 0) it else 0.0 }
        if (total <= 0) return emptyList()
        return s.valeurs.mapIndexedNotNull { i, v ->
            if (v == null || v <= 0) null else PartGraphique(i, etiquettes[i], v, Math.round(v / total * 100).toInt())
        }
    }

    /** Le bas et le haut de l'axe : zéro toujours compris ; empilé, les sommes des valeurs positives. */
    fun bornes(): Pair<Double, Double> {
        val vals = if (type == TypeGraphique.STACKED) {
            etiquettes.indices.map { i -> series.sumOf { s -> s.valeurs[i]?.takeIf { it > 0 } ?: 0.0 } }
        } else series.flatMap { s -> s.valeurs.filterNotNull() }
        val finies = vals.filter { it.isFinite() } + 0.0
        val min = finies.min()
        val max = finies.max()
        // Un écart nul ou qui n'est pas fini (valeurs démesurées) : un axe neutre, jamais de NaN au dessin.
        val ecart = max - min
        if (!ecart.isFinite() || ecart == 0.0) return if (ecart == 0.0 && min.isFinite()) min to min + 1 else 0.0 to 1.0
        return min to max
    }

    /** Ce que le toucher montre : « étiquette · série : valeur unité ». */
    fun bulle(i: Int, k: Int): String {
        val s = series.getOrNull(k) ?: return ""
        val v = s.valeurs.getOrNull(i)
        return "${etiquettes.getOrElse(i) { "" }} · ${s.nom} : ${RenduFil.nombre(v)}" + (unite?.let { " $it" } ?: "")
    }
}

/** Un bloc ```` ```sondage ```` validé : une question, 2 à 8 choix sans doublon. */
data class SpecSondage(val question: String, val choix: List<String>, val multiple: Boolean = false, val autre: Boolean = false)

object RenduFil {
    sealed interface EnLigne {
        data class Texte(val texte: String) : EnLigne
        data class Gras(val texte: String) : EnLigne
        data class Italique(val texte: String) : EnLigne
        data class Code(val texte: String) : EnLigne
        /** [adresse] : `https://…` ou `api/media/<uuid>` (un fichier d'Igor, [media]). */
        data class Lien(val texte: String, val adresse: String) : EnLigne { val media get() = adresse.startsWith("api/") }
        data class Image(val alt: String, val adresse: String) : EnLigne { val media get() = adresse.startsWith("api/") }
    }

    /** Une case de tableau : son texte brut, son contenu, et si c'est un nombre (aligné à droite). */
    data class Cellule(val brut: String, val contenu: List<EnLigne>) {
        val nombre get() = estNombre(brut)

        companion object {
            private val NOMBRE = Regex("^[+\\-−]?\\d[\\d\\s  .,:]*\\s?(%|[^\\s\\d]{1,4})?$")
            fun estNombre(t: String) = NOMBRE.matches(t.trim())
        }
    }

    sealed interface Bloc {
        data class Titre(val niveau: Int, val contenu: List<EnLigne>) : Bloc
        data class Paragraphe(val contenu: List<EnLigne>) : Bloc
        data class Liste(val ordonnee: Boolean, val elements: List<List<EnLigne>>) : Bloc
        data class Citation(val blocs: List<Bloc>) : Bloc
        data object Regle : Bloc
        data class Code(val langue: String, val corps: String) : Bloc
        data class Tableau(val entetes: List<Cellule>, val lignes: List<List<Cellule>>) : Bloc
        data class Graphique(val spec: SpecGraphique) : Bloc
        /** [index] : sa place parmi les sondages de la réponse (0 à 3). */
        data class Sondage(val spec: SpecSondage, val index: Int) : Bloc
    }

    const val MAX_SERIES = 6
    const val MAX_ETIQUETTES = 200
    const val MAX_SONDAGES = 4
    const val MIN_CHOIX = 2
    const val MAX_CHOIX = 8
    const val QUESTION_MAX = 200
    const val CHOIX_MAX = 80

    private val FENCE = Regex("```([^\\n`]*)\\n?([\\s\\S]*?)(?:```|$)")
    private val DOCUMENT = Regex("<document name=\"([^\"]*)\">[\\s\\S]*?(</document>|$)")
    private val REGLE_TABLEAU = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")
    private val ITEM = Regex("^(\\s*)([-*+]|\\d{1,3}[.)])\\s+(.*)$")
    private val TITRE = Regex("^(#{1,6})\\s+(.*)$")
    private val REGLE = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
    private val MEDIA = Regex("^api/media/([0-9a-f-]{36})$")
    private val INLINE = Regex(
        "(`[^`]+`)|(!\\[([^\\]]*)\\]\\(([^)\\s]+)\\))|(\\[([^\\]]+)\\]\\(([^)\\s]+)\\))|(\\*\\*([^*]+)\\*\\*)|(\\*([^*\\s][^*]*)\\*)",
    )

    /** Les `<document name="x">…</document>` joints deviennent « 📄 x », comme sur le site. */
    fun sansDocuments(t: String) = t.replace(DOCUMENT) { "📄 " + it.groupValues[1] }

    /** Le texte d'un message, en blocs. */
    fun blocs(texte: String): List<Bloc> {
        val t = sansDocuments(texte)
        val out = mutableListOf<Bloc>()
        var dernier = 0
        var sondages = 0
        for (m in FENCE.findAll(t)) {
            markdown(t.substring(dernier, m.range.first), out)
            val langue = m.groupValues[1].trim().lowercase()
            val corps = m.groupValues[2].removeSuffix("\n")
            out += when (langue) {
                "chart" -> graphique(corps)?.let(Bloc::Graphique) ?: Bloc.Code(langue, corps)
                "sondage" -> sondage(corps)?.takeIf { sondages < MAX_SONDAGES }?.let { Bloc.Sondage(it, sondages++) } ?: Bloc.Code(langue, corps)
                else -> Bloc.Code(langue, corps)
            }
            dernier = m.range.last + 1
        }
        markdown(t.substring(dernier), out)
        return out
    }

    fun sondages(blocs: List<Bloc>): List<SpecSondage> = blocs.filterIsInstance<Bloc.Sondage>().map { it.spec }

    // ── Le Markdown ──────────────────────────────────────────────────────────

    private fun cellules(l: String): List<String> {
        var t = l.trim()
        if (t.startsWith("|")) t = t.substring(1)
        if (t.endsWith("|")) t = t.dropLast(1)
        return t.split("|").map { it.trim() }
    }

    private fun markdown(texte: String, out: MutableList<Bloc>) {
        if (texte.isBlank()) return
        val lignes = texte.replace("\r", "").split("\n")
        val para = mutableListOf<String>()
        fun vider() {
            if (para.isEmpty()) return
            out += Bloc.Paragraphe(lignesEnLigne(para))
            para.clear()
        }
        var i = 0
        while (i < lignes.size) {
            val l = lignes[i]
            val h = TITRE.find(l)
            when {
                l.isBlank() -> { vider(); i++ }
                h != null -> { vider(); out += Bloc.Titre(h.groupValues[1].length, enLigne(h.groupValues[2])); i++ }
                REGLE.matches(l) -> { vider(); out += Bloc.Regle; i++ }
                '|' in l && i + 1 < lignes.size && REGLE_TABLEAU.matches(lignes[i + 1]) -> {
                    vider()
                    val entetes = cellules(l).map { Cellule(it, enLigne(it)) }
                    val rangs = mutableListOf<List<Cellule>>()
                    i += 2
                    while (i < lignes.size && '|' in lignes[i] && lignes[i].isNotBlank()) {
                        val c = cellules(lignes[i])
                        rangs += entetes.indices.map { k -> c.getOrElse(k) { "" }.let { Cellule(it, enLigne(it)) } }
                        i++
                    }
                    out += Bloc.Tableau(entetes, rangs)
                }
                Regex("^\\s*>").containsMatchIn(l) -> {
                    vider()
                    val qb = mutableListOf<String>()
                    while (i < lignes.size && Regex("^\\s*>").containsMatchIn(lignes[i])) { qb += lignes[i].replaceFirst(Regex("^\\s*>\\s?"), ""); i++ }
                    val dedans = mutableListOf<Bloc>()
                    markdown(qb.joinToString("\n"), dedans)
                    out += Bloc.Citation(dedans)
                }
                ITEM.matches(l) -> {
                    vider()
                    val ordonnee = ITEM.find(l)!!.groupValues[2].any { it.isDigit() }
                    val elements = mutableListOf<MutableList<String>>()
                    while (i < lignes.size) {
                        val it = ITEM.find(lignes[i])
                        if (it != null) { elements += mutableListOf(it.groupValues[3]); i++; continue }
                        if (elements.isNotEmpty() && Regex("^\\s{2,}\\S").containsMatchIn(lignes[i])) { elements.last() += lignes[i].trim(); i++; continue }
                        break
                    }
                    out += Bloc.Liste(ordonnee, elements.map(::lignesEnLigne))
                }
                else -> { para += l; i++ }
            }
        }
        vider()
    }

    private fun lignesEnLigne(lignes: List<String>): List<EnLigne> =
        lignes.flatMapIndexed { k, l -> (if (k > 0) listOf(EnLigne.Texte("\n")) else emptyList()) + enLigne(l) }

    /** L'adresse permise d'un lien ou d'une image : `https://…`, ou `api/media/<uuid>` ; sinon null. */
    fun adresse(url: String): String? = when {
        url.startsWith("https://") -> url
        MEDIA.matches(url) -> url
        else -> null
    }

    /** L'identifiant d'un fichier d'Igor (`api/media/<uuid>`), ou null. */
    fun mediaId(url: String): String? = MEDIA.find(url)?.groupValues?.get(1)

    fun enLigne(texte: String): List<EnLigne> {
        val out = mutableListOf<EnLigne>()
        var dernier = 0
        for (m in INLINE.findAll(texte)) {
            if (m.range.first > dernier) out += EnLigne.Texte(texte.substring(dernier, m.range.first))
            val g = m.groupValues
            out += when {
                g[1].isNotEmpty() -> EnLigne.Code(g[1].substring(1, g[1].length - 1))
                g[2].isNotEmpty() -> adresse(g[4])?.let { EnLigne.Image(g[3], it) } ?: EnLigne.Texte(g[3])
                g[5].isNotEmpty() -> adresse(g[7])?.let { EnLigne.Lien(g[6], it) } ?: EnLigne.Texte(g[6])
                g[8].isNotEmpty() -> EnLigne.Gras(g[9])
                else -> EnLigne.Italique(g[11])
            }
            dernier = m.range.last + 1
        }
        if (dernier < texte.length) out += EnLigne.Texte(texte.substring(dernier))
        return out
    }

    // ── Les graphiques ───────────────────────────────────────────────────────

    private fun json(corps: String): JsonObject? = runCatching { CoeurWire.json.parseToJsonElement(corps) as? JsonObject }.getOrNull()

    private fun mot(e: JsonElement?, max: Int): String? =
        (e as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { net(it, max) }?.ifEmpty { null }

    private fun etiquette(e: JsonElement): String = net(when (e) {
        is JsonPrimitive -> e.content
        else -> e.toString()
    }, 80)

    /** La plus grande valeur gardée (au-delà : absente), pour que sommes et écarts restent finis. */
    const val VALEUR_MAX = 1e15

    private fun valeur(e: JsonElement): Double? =
        (e as? JsonPrimitive)?.takeIf { !it.isString && it !is JsonNull }?.doubleOrNull?.takeIf { it.isFinite() && abs(it) <= VALEUR_MAX }

    /** Un caractère qu'on ne montre ni n'envoie : contrôle, format (bidi, Tag…), privé, non attribué, sélecteur de variante. */
    private fun invisible(cp: Int): Boolean = when (Character.getType(cp).toByte()) {
        Character.CONTROL, Character.FORMAT, Character.PRIVATE_USE, Character.UNASSIGNED, Character.SURROGATE -> true
        else -> cp in 0xFE00..0xFE0F || cp in 0xE0100..0xE01EF
    }

    private fun blanc(cp: Int) = Character.isWhitespace(cp) || Character.isSpaceChar(cp) || cp == 0x2028 || cp == 0x2029 ||
        cp == '\t'.code || cp == '\n'.code || cp == '\r'.code

    /**
     * Un texte venu du modèle, nettoyé point de code par point de code (jamais une paire de substitution coupée) :
     * blancs (séparateurs de ligne compris) en une espace, invisibles retirés, puis bords retirés et [max] points de code.
     */
    fun net(t: String, max: Int): String {
        val sb = StringBuilder()
        var i = 0
        while (i < t.length) {
            val cp = t.codePointAt(i)
            i += Character.charCount(cp)
            when {
                blanc(cp) -> if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                invisible(cp) -> {}
                else -> sb.appendCodePoint(cp)
            }
        }
        val propre = sb.toString().trim()
        val n = propre.codePointCount(0, propre.length)
        return if (n <= max) propre else propre.substring(0, propre.offsetByCodePoints(0, max)).trim()
    }

    /** Un bloc ```` ```chart ```` lu et borné, ou null (à montrer comme du code). */
    fun graphique(corps: String): SpecGraphique? {
        val o = json(corps) ?: return null
        val labels = o["labels"] as? JsonArray ?: return null
        val series = o["series"] as? JsonArray ?: return null
        if (series.isEmpty()) return null
        val etiquettes = labels.take(MAX_ETIQUETTES).map(::etiquette)
        val lues = series.take(MAX_SERIES).map { s ->
            val so = s as? JsonObject
            val data = so?.get("data") as? JsonArray ?: JsonArray(emptyList())
            SerieGraphique(mot(so?.get("name"), 60) ?: "", etiquettes.indices.map { i -> data.getOrNull(i)?.let(::valeur) })
        }
        val type = TypeGraphique.entries.firstOrNull { it.cle == mot(o["type"], 20) } ?: TypeGraphique.BAR
        val spec = SpecGraphique(type, mot(o["title"], 120), mot(o["unit"], 20), etiquettes, lues)
        if (lues.none { s -> s.valeurs.any { it != null } }) return null
        if (type == TypeGraphique.PIE && spec.parts().isEmpty()) return null
        return spec
    }

    /** Un nombre comme le site : entier dès 100, sinon deux décimales au plus, à la française ; « — » sans valeur. */
    fun nombre(v: Double?): String {
        if (v == null || !v.isFinite()) return "—"
        val f = NumberFormat.getNumberInstance(Locale.FRANCE).apply {
            maximumFractionDigits = if (abs(v) >= 100) 0 else 2
            roundingMode = java.math.RoundingMode.HALF_UP
        }
        return f.format(v)
    }

    // ── Les sondages ─────────────────────────────────────────────────────────

    private fun une(t: String) = t.replace(Regex("\\s+"), " ").trim()

    /** Un bloc ```` ```sondage ```` lu et borné, ou null (à montrer comme du code). */
    fun sondage(corps: String): SpecSondage? {
        val o = json(corps) ?: return null
        val question = mot(o["question"], QUESTION_MAX) ?: return null
        val vus = mutableSetOf<String>()
        val choix = (o["choix"] as? JsonArray ?: return null).mapNotNull { mot(it, CHOIX_MAX) }
            .filter { vus.add(it.lowercase()) }.take(MAX_CHOIX)
        if (choix.size < MIN_CHOIX) return null
        fun oui(k: String) = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: false
        return SpecSondage(question, choix, oui("multiple"), oui("autre"))
    }

    /** La réponse : une ligne par sondage, « question : choix » (plusieurs joints par « , », dans l'ordre du sondage). */
    fun reponseSondages(sondages: List<SpecSondage>, choix: List<Set<String>>): String =
        sondages.mapIndexed { i, s -> "${s.question} : " + s.choix.filter { it in choix.getOrElse(i) { emptySet() } }.joinToString(", ") }.joinToString("\n")

    /** « Autre… » : ce qui va dans la saisie, sans partir. */
    fun preRempli(s: SpecSondage) = "${s.question} : "

    /** Un seul sondage, à choix unique : toucher un choix envoie tout de suite. */
    fun envoiDirect(sondages: List<SpecSondage>) = sondages.size == 1 && !sondages[0].multiple

    /** « Envoyer » s'active quand chaque sondage a au moins un choix. */
    fun pret(sondages: List<SpecSondage>, choix: List<Set<String>>) =
        sondages.isNotEmpty() && sondages.indices.all { choix.getOrElse(it) { emptySet() }.isNotEmpty() }

    /**
     * Un sondage figé : les choix nommés dans la ligne « question : … » du message de la personne qui suit ; null s'il
     * n'y a pas de telle ligne (tout est pâli, sans « votre choix »). Un choix compte s'il vaut le reste entier ou un de
     * ses morceaux coupés par « , », sans tenir compte de la casse ni des espaces autour.
     */
    fun choixLus(s: SpecSondage, suivant: String?): Set<String>? {
        suivant ?: return null
        val debut = Regex("^\\s*" + Regex.escape(s.question) + "\\s*:", RegexOption.IGNORE_CASE)
        val ligne = suivant.lines().firstOrNull { debut.containsMatchIn(it) } ?: return null
        val reste = ligne.replaceFirst(debut, "")
        val dits = (reste.split(",") + reste).map { une(it).lowercase() }.toSet()
        return s.choix.filter { une(it).lowercase() in dits }.toSet()
    }

    /** Les sondages d'un message ne sont actifs que s'il est le dernier du fil, d'Igor, et qu'Igor ne travaille pas. */
    fun sondageActif(messages: List<MessageFil>, i: Int, enCours: Boolean) =
        !enCours && i == messages.lastIndex && messages.getOrNull(i)?.deMoi == false

    /** Le premier message de la personne après le message [i] (où lire les choix d'un sondage figé). */
    fun reponseApres(messages: List<MessageFil>, i: Int): String? =
        messages.drop(i + 1).firstOrNull { it.deMoi }?.texte

    /**
     * Pour « Lire à voix haute » : chaque sondage valide (4 au plus) devient sa question puis ses choix, en texte ;
     * le reste est inchangé (les graphiques, du code, se taisent ensuite avec lui).
     */
    fun pourLaVoix(texte: String): String {
        var n = 0
        return FENCE.replace(texte) { m ->
            if (m.groupValues[1].trim().lowercase() != "sondage") return@replace m.value
            val s = sondage(m.groupValues[2].removeSuffix("\n"))?.takeIf { n < MAX_SONDAGES } ?: return@replace m.value
            n++
            "\n${s.question}\n${s.choix.joinToString(", ")}.\n"
        }
    }
}
