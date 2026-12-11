package work.igor.commun.coeur

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.SiteException
import java.io.IOException
import java.text.Normalizer

/*
 * Les notes sur le téléphone, sans le réseau : le texte découpé pour l'écran, les gestes appliqués tout de suite à la
 * copie, et la file des gestes à rejouer au retour du réseau (dans l'ordre ; le cœur reconnaît une création rejouée
 * par son identifiant et une opération de liste par la clé de l'élément : rien ne se fait deux fois).
 * La clé suit `cle()` de `notes/markdown.ts` du cœur.
 */

sealed interface LigneNote {
    data class Titre(val niveau: Int, val texte: String) : LigneNote
    /** [ligne] : le numéro de la ligne dans le texte (pour la basculer). */
    data class Case(val ligne: Int, val cochee: Boolean, val texte: String) : LigneNote
    data class Puce(val texte: String) : LigneNote
    data class Texte(val texte: String) : LigneNote
    data object Vide : LigneNote
}

object LignesNote {
    private val CASE = Regex("^(\\s*)([-*+]) \\[( |x|X)\\] (.*)$")
    private val PUCE = Regex("^\\s*[-*+] (.*)$")
    private val TITRE = Regex("^(#{1,6})\\s+(.*)$")
    private val ARTICLES = Regex("^(?:(?:du|de la|des|le|la|les|un|une)\\s+|(?:de l|l|d)['’]\\s*)", RegexOption.IGNORE_CASE)
    private val QUANTITE = Regex("^(\\d+(?:[.,]\\d+)?|un|une|deux|trois|quatre|cinq|six|sept|huit|neuf|dix|onze|douze)\\s+(?:(?:litres?|l|kilos?|kg|grammes?|g|paquets?|boites?|bouteilles?|pots?|tranches?)\\s+)?(?:de\\s+|d')?")

    fun decoupe(corps: String): List<LigneNote> = corps.lines().mapIndexed { i, l ->
        CASE.matchEntire(l)?.let { m -> return@mapIndexed LigneNote.Case(i, m.groupValues[3] != " ", m.groupValues[4].trim()) }
        TITRE.matchEntire(l.trim())?.let { m -> return@mapIndexed LigneNote.Titre(m.groupValues[1].length, m.groupValues[2].trim()) }
        PUCE.matchEntire(l)?.let { m -> return@mapIndexed LigneNote.Puce(m.groupValues[1].trim()) }
        if (l.isBlank()) LigneNote.Vide else LigneNote.Texte(l.trim())
    }

    /** Coche ou décoche la case de la ligne [ligne] ; toute autre ligne laisse le texte tel quel. */
    fun bascule(corps: String, ligne: Int): String {
        val l = corps.split("\n").toMutableList()
        val m = l.getOrNull(ligne)?.let { CASE.matchEntire(it) } ?: return corps
        val (avant, puce, coche, reste) = m.destructured
        l[ligne] = "$avant$puce [${if (coche == " ") "x" else " "}] $reste"
        return l.joinToString("\n")
    }

    /** (cases non cochées, cases en tout). */
    fun compte(corps: String): Pair<Int, Int> {
        val c = decoupe(corps).filterIsInstance<LigneNote.Case>()
        return c.count { !it.cochee } to c.size
    }

    fun plier(s: String): String =
        Normalizer.normalize(s.replace("œ", "oe").replace("Œ", "Oe").replace("æ", "ae").replace("Æ", "Ae"), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "").lowercase()

    fun cle(texte: String): String {
        var s = plier(texte).replace(Regex("\\([^)]*\\)"), " ").replace('’', '\'').trim()
        s = s.replace(QUANTITE, "")
        s = s.replace(ARTICLES, "")
        return s.replace(Regex("[^a-z0-9' -]"), " ").split(Regex("[\\s-]+")).filter { it.isNotEmpty() }
            .joinToString(" ") { if (it.length > 3 && (it.endsWith("s") || it.endsWith("x"))) it.dropLast(1) else it }
    }

    /** La ligne de la case dont la clé est celle de [texte], ou -1. */
    fun ligneDe(corps: String, texte: String): Int {
        val k = cle(texte)
        if (k.isEmpty()) return -1
        return decoupe(corps).filterIsInstance<LigneNote.Case>().firstOrNull { cle(it.texte) == k }?.ligne ?: -1
    }

    /** Un geste de liste appliqué à la copie, en attendant que le cœur le fasse (et range l'élément dans son rayon). */
    fun applique(corps: String, op: OpListe): String = when (op) {
        is OpListe.Ajoute -> {
            val t = op.texte.replace(Regex("\\s+"), " ").trim().take(500)
            if (t.isEmpty() || ligneDe(corps, t) >= 0) corps
            else corps.trimEnd('\n') + "\n- [ ] " + t + (op.quantite?.takeIf { it.isNotBlank() }?.let { " (${it.trim()})" } ?: "")
        }
        is OpListe.Coche -> ligneDe(corps, op.texte).let { i -> if (i >= 0 && !cochee(corps, i)) bascule(corps, i) else corps }
        is OpListe.Decoche -> ligneDe(corps, op.texte).let { i -> if (i >= 0 && cochee(corps, i)) bascule(corps, i) else corps }
        is OpListe.Retire -> ligneDe(corps, op.texte).let { i -> if (i < 0) corps else corps.split("\n").filterIndexed { j, _ -> j != i }.joinToString("\n") }
        OpListe.VidePanier -> corps.split("\n").filterNot { l -> CASE.matchEntire(l)?.groupValues?.get(3)?.let { it != " " } == true }.joinToString("\n")
    }

    private fun cochee(corps: String, ligne: Int) = CASE.matchEntire(corps.split("\n")[ligne])?.groupValues?.get(3) != " "
}

/** Un geste fait hors ligne, en attente. */
sealed interface Attente {
    data class Cree(val note: NouvelleNote) : Attente
    data class Envoie(val id: String, val corps: String, val base: Int) : Attente
    data class Ops(val id: String, val ops: List<OpListe>) : Attente
}

/**
 * Les versions que nos propres envois ont déjà dépassées, note par note. La file garde, pour chaque modification, la
 * version de la copie au moment du geste ; deux modifications faites avant la réponse du cœur partent donc de la même
 * version. Au rejeu, une telle version est remplacée par la dernière que le cœur nous a rendue : la copie du téléphone
 * contenait déjà nos gestes précédents, il n'y a pas de conflit. Une version que nous n'avons pas dépassée nous-mêmes
 * reste telle quelle (un changement venu d'ailleurs sera fusionné par le cœur).
 */
class SuiteVersions {
    private val depassees = mutableMapOf<String, MutableSet<Int>>()
    private val derniere = mutableMapOf<String, Int>()

    fun base(id: String, base: Int): Int = if (depassees[id]?.contains(base) == true) derniere[id] ?: base else base

    /** Le cœur a accepté un geste à nous sur [id] : [envoyee] la base envoyée (null pour une opération de liste). */
    fun recu(id: String, envoyee: Int?, nouvelle: Int) {
        val d = depassees.getOrPut(id) { mutableSetOf() }
        envoyee?.let { d += it }
        derniere[id]?.let { d += it }
        d -= nouvelle
        derniere[id] = nouvelle
    }
}

data class Rejeu(val reste: FileNotes, val faits: Int, val refus: List<String>)

/** La file des gestes hors ligne (gardée par le téléphone, 200 au plus : les plus anciens d'abord). */
data class FileNotes(val attente: List<Attente>) {
    fun ajoute(a: Attente): FileNotes = FileNotes((attente + a).takeLast(MAX))

    /**
     * Rejoue la file dans l'ordre. Un geste réussi part de la file ; un refus durable du site (4xx sauf 429) aussi, et
     * il est dit ; une panne (réseau, 429, 5xx) arrête là et garde ce qui reste, pour la fois suivante.
     */
    suspend fun rejoue(fais: suspend (Attente) -> Unit): Rejeu {
        var faits = 0
        val refus = mutableListOf<String>()
        attente.forEachIndexed { i, a ->
            try {
                fais(a); faits++
            } catch (e: SiteException) {
                if (e.status == 0 && e.message == "Identifiant illisible.") refus += e.message ?: ""
                else if (e.status == 0 || e.status == 429 || e.status >= 500) return Rejeu(FileNotes(attente.drop(i)), faits, refus)
                else refus += e.message ?: ""
            } catch (_: IOException) {
                return Rejeu(FileNotes(attente.drop(i)), faits, refus)
            }
        }
        return Rejeu(FileNotes(emptyList()), faits, refus)
    }

    fun texte(): String = JsonArray(attente.map(::versJson)).toString()

    companion object {
        const val MAX = 200

        fun lis(texte: String): FileNotes {
            val l = runCatching { CoeurWire.json.parseToJsonElement(texte) as? JsonArray }.getOrNull() ?: return FileNotes(emptyList())
            return FileNotes(l.mapNotNull { (it as? JsonObject)?.let(::depuisJson) }.takeLast(MAX))
        }

        private fun versJson(a: Attente): JsonObject = when (a) {
            is Attente.Cree -> JsonObject(mapOf(
                "a" to JsonPrimitive("cree"), "id" to JsonPrimitive(a.note.id), "corps" to JsonPrimitive(a.note.corps),
                "sorte" to JsonPrimitive(a.note.sorte.cle), "commune" to JsonPrimitive(a.note.commune),
                "igor" to JsonPrimitive(a.note.igor.cle), "local" to JsonPrimitive(a.note.local),
            ))
            is Attente.Envoie -> JsonObject(mapOf("a" to JsonPrimitive("envoie"), "id" to JsonPrimitive(a.id), "corps" to JsonPrimitive(a.corps), "base" to JsonPrimitive(a.base)))
            is Attente.Ops -> JsonObject(mapOf("a" to JsonPrimitive("ops"), "id" to JsonPrimitive(a.id), "ops" to JsonArray(a.ops.map { op ->
                when (op) {
                    is OpListe.Ajoute -> JsonObject(buildMap { put("op", JsonPrimitive("ajoute")); put("texte", JsonPrimitive(op.texte)); op.quantite?.let { put("quantite", JsonPrimitive(it)) } })
                    is OpListe.Coche -> JsonObject(mapOf("op" to JsonPrimitive("coche"), "texte" to JsonPrimitive(op.texte)))
                    is OpListe.Decoche -> JsonObject(mapOf("op" to JsonPrimitive("decoche"), "texte" to JsonPrimitive(op.texte)))
                    is OpListe.Retire -> JsonObject(mapOf("op" to JsonPrimitive("retire"), "texte" to JsonPrimitive(op.texte)))
                    OpListe.VidePanier -> JsonObject(mapOf("op" to JsonPrimitive("vide_panier")))
                }
            })))
        }

        private fun depuisJson(o: JsonObject): Attente? {
            val id = o.texte("id", 80)?.takeIf { ClientNotes.ID_NOTE.matches(it) } ?: return null
            return when (o.texte("a")) {
                "cree" -> Attente.Cree(NouvelleNote(
                    id, o.texte("corps", ClientNotes.CORPS_MAX) ?: return null,
                    SorteNote.entries.firstOrNull { it.cle == o.texte("sorte") } ?: SorteNote.NOTE, o.oui("commune"),
                    NiveauIgor.entries.firstOrNull { it.cle == o.texte("igor") } ?: NiveauIgor.FERMEE, o.oui("local"),
                ))
                "envoie" -> Attente.Envoie(id, o.texte("corps", ClientNotes.CORPS_MAX) ?: return null, o.long("base")?.toInt() ?: return null)
                "ops" -> Attente.Ops(id, o.objets("ops").mapNotNull { p ->
                    val t = p.texte("texte", 500)
                    when (p.texte("op")) {
                        "ajoute" -> t?.let { OpListe.Ajoute(it, p.texte("quantite", 100)) }
                        "coche" -> t?.let(OpListe::Coche)
                        "decoche" -> t?.let(OpListe::Decoche)
                        "retire" -> t?.let(OpListe::Retire)
                        "vide_panier" -> OpListe.VidePanier
                        else -> null
                    }
                }.ifEmpty { return null })
                else -> null
            }
        }
    }
}
