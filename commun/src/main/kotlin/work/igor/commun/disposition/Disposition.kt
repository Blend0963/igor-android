package work.igor.commun.disposition

import java.text.Normalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.commun.Porte
import work.igor.commun.TileSpec

/*
 * La disposition de la page Maison (croquis 249) : les commandes d'un écran, leur ordre, ce qu'on y ajoute. Lue et enregistrée
 * au site d'Igor, qui la tient ; rien ici ne parle à Home Assistant. Tout se passe sur une copie ([Brouillon]) jusqu'à « Terminer ».
 */

/** Une commande de l'écran. [id] : sa place d'origine (« carte.rang »), ou « +entité » quand elle vient d'être ajoutée. */
data class CommandePlacee(val id: String, val entite: String?, val nom: String?, val piece: String?) { val neuve: Boolean get() = id.startsWith("+") }
/** [discret] : masqué au mur, proposé seulement quand on le recherche. */
data class AppareilAjout(val entite: String, val nom: String, val discret: Boolean = false)
/** [vraie] : une pièce de la maison ; sinon un groupe par type. */
data class PieceAjout(val nom: String, val vraie: Boolean, val appareils: List<AppareilAjout>)
data class NouvelAppareil(val entite: String, val nom: String, val vu: Long, val piece: String?)
/** [borne] : un écran qui ne commande que ce qu'il montre (la tablette). */
data class EcranModifiable(val tableau: String, val vue: String, val nom: String, val borne: Boolean, val commandes: Int)

data class Disposition(
    val version: String, val vue: String, val commandes: List<CommandePlacee>, val pieces: List<PieceAjout>,
    val nouveaux: List<NouvelAppareil> = emptyList(), val ecrans: List<EcranModifiable> = emptyList(),
) {
    companion object {
        private val NOM = Regex("^[a-z0-9_-]{1,40}$")
        private val ENTITE = Regex("^[a-z_]{1,40}\\.[a-z0-9_]{1,160}$")
        private val ID = Regex("^\\d{1,3}\\.\\d{1,3}$")

        /** Une vue dont le nom peut voyager dans une adresse. */
        fun vueValable(v: String) = NOM.matches(v)

        /** null : réponse illisible. */
        fun lis(texte: String): Disposition? = runCatching {
            val o = Json.parseToJsonElement(texte) as JsonObject
            Disposition(
                version = o.mot("version") ?: return null, vue = o.mot("vue")?.takeIf(NOM::matches) ?: return null,
                commandes = o.objets("commandes").mapNotNull { c -> CommandePlacee(c.mot("id")?.takeIf(ID::matches) ?: return@mapNotNull null, c.entite(), c.mot("nom"), c.mot("piece")) },
                pieces = o.objets("pieces").mapNotNull { p ->
                    PieceAjout(p.mot("nom") ?: return@mapNotNull null, p.vrai("vraie"), p.objets("appareils").mapNotNull { a -> AppareilAjout(a.entite() ?: return@mapNotNull null, a.mot("nom") ?: return@mapNotNull null, a.vrai("discret")) })
                },
                nouveaux = o.objets("nouveaux").mapNotNull { n -> NouvelAppareil(n.entite() ?: return@mapNotNull null, n.mot("nom") ?: return@mapNotNull null, (n["vu"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null, n.mot("piece")) },
                ecrans = o.objets("ecrans").mapNotNull { e ->
                    EcranModifiable(e.mot("tableau")?.takeIf(NOM::matches) ?: return@mapNotNull null, e.mot("vue")?.takeIf(NOM::matches) ?: return@mapNotNull null, e.mot("nom") ?: return@mapNotNull null, e.vrai("borne"), (e["commandes"] as? JsonPrimitive)?.intOrNull ?: 0)
                },
            )
        }.getOrNull()

        private fun JsonObject.mot(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.take(200)?.takeIf { it.isNotBlank() }
        private fun JsonObject.vrai(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull == true
        private fun JsonObject.entite() = mot("entite")?.takeIf(ENTITE::matches)
        private fun JsonObject.objets(k: String) = (this[k] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    }
}

/** Les commandes d'une même pièce, dans l'ordre de l'écran. [piece] null : on ne peut pas y ajouter (sans pièce connue). */
data class GroupeCommandes(val titre: String, val piece: String?, val commandes: List<CommandePlacee>)

/** Ce qu'on est en train de changer sur un écran. [aussi] : les appareils ajoutés ici qui iront aussi sur d'autres écrans. */
data class Brouillon(val source: Disposition, val ordre: List<CommandePlacee> = source.commandes, val aussi: Set<String> = emptySet()) {
    val change: Boolean get() = ordre != source.commandes
    val ajouts: List<CommandePlacee> get() = ordre.filter { it.neuve }

    private fun cle(c: CommandePlacee) = if (c.entite?.substringBefore('.') == "scene") SCENES else c.piece ?: SANS_PIECE

    /** Les pièces de la maison d'abord, dans leur ordre, puis les autres groupes, puis « Sans pièce » et les scènes. */
    val groupes: List<GroupeCommandes> get() {
        val par = ordre.groupBy(::cle)
        val rang = source.pieces.withIndex().associate { (i, p) -> p.nom to if (p.vraie) i else 1_000 + i }
        return par.entries.sortedBy { (k, _) -> if (k == SCENES) 3_000 else if (k == SANS_PIECE) 2_000 else rang[k] ?: 1_900 }
            .map { (k, l) -> GroupeCommandes(k, source.pieces.firstOrNull { it.nom == if (k == SCENES) l.first().piece else k }?.nom, l) }
    }

    /** La commande [id] passe au [rang] de son groupe ; les autres groupes gardent exactement leurs places. */
    fun deplace(id: String, rang: Int): Brouillon {
        val c = ordre.firstOrNull { it.id == id } ?: return this
        val places = ordre.indices.filter { cle(ordre[it]) == cle(c) }
        val membres = places.map { ordre[it] }.toMutableList()
        membres.remove(c); membres.add(rang.coerceIn(0, membres.size), c)
        val n = ordre.toMutableList(); places.forEachIndexed { k, i -> n[i] = membres[k] }
        return copy(ordre = n)
    }

    fun retire(id: String) = copy(ordre = ordre.filter { it.id != id })

    fun affiche(entite: String) = ordre.any { it.entite == entite }

    /** Ajouté à la fin de sa pièce ; retiré juste avant, il reprend sa commande d'origine (son dessin, son nom). */
    fun ajoute(entite: String, nom: String, piece: String?): Brouillon {
        if (affiche(entite)) return this
        val c = source.commandes.firstOrNull { it.entite == entite } ?: CommandePlacee("+$entite", entite, nom, piece)
        val apres = ordre.indexOfLast { cle(it) == cle(c) }
        return copy(ordre = if (apres < 0) ordre + c else ordre.toMutableList().apply { add(apres + 1, c) })
    }

    /** Ce qui s'affiche aussi sur [e] : les appareils ajoutés ici qu'il peut recevoir. */
    fun pourAutre(e: EcranModifiable): List<String> = if (e.tableau !in aussi) emptyList() else recevables(e)
    fun recevables(e: EcranModifiable): List<String> = ajouts.mapNotNull { it.entite }.filter { !(e.borne && it.substringBefore('.') == "script") }

    fun corps(): String = JsonObject(buildMap {
        put("vue", JsonPrimitive(source.vue)); put("version", JsonPrimitive(source.version))
        put("ordre", JsonArray(ordre.map { if (it.neuve) JsonObject(mapOf("entite" to JsonPrimitive(it.entite))) else JsonPrimitive(it.id) }))
        val plus = source.ecrans.associate { it.tableau to pourAutre(it) }.filterValues { it.isNotEmpty() }
        if (plus.isNotEmpty()) put("aussi", JsonObject(plus.mapValues { (_, l) -> JsonArray(l.map(::JsonPrimitive)) }))
    }).toString()

    /** Ce qu'une recherche trouve dans toute la maison, sans accents ni majuscules ; les appareils discrets compris. */
    fun recherche(mot: String): List<Pair<PieceAjout, AppareilAjout>> {
        val m = nu(mot.trim()); if (m.isEmpty()) return emptyList()
        return source.pieces.flatMap { p -> p.appareils.filter { m in nu(it.nom) || m in nu(p.nom) }.map { p to it } }.take(MAX_TROUVES)
    }

    companion object {
        const val SCENES = "Scènes"
        const val SANS_PIECE = "Sans pièce"
        const val MAX_TROUVES = 40
        private fun nu(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

        /** « aujourd'hui », « hier », « il y a 4 jours », en jours du calendrier. */
        fun quand(vu: Long, maintenant: java.time.ZonedDateTime): String {
            val j = java.time.temporal.ChronoUnit.DAYS.between(java.time.Instant.ofEpochMilli(vu).atZone(maintenant.zone).toLocalDate(), maintenant.toLocalDate())
            return if (j <= 0) "aujourd'hui" else if (j == 1L) "hier" else "il y a $j jours"
        }

        /** Ce qu'est un appareil, en un mot. */
        fun sorte(entite: String): String = when (entite.substringBefore('.')) {
            "light" -> "lampe"; "switch" -> "prise"; "fan" -> "ventilateur"; "cover" -> "volet"; "climate" -> "chauffage"; "media_player" -> "lecteur"
            "vacuum" -> "aspirateur"; "humidifier" -> "humidificateur"; "scene" -> "scène"; "script" -> "programme"; else -> "interrupteur"
        }

        /** La commande telle que l'écran de tous les jours la montre, sinon juste son nom et son appareil. */
        fun dessin(c: CommandePlacee, connues: Map<String, TileSpec>): TileSpec =
            c.entite?.let(connues::get)?.let { t -> if (c.nom != null) t.copy(name = c.nom) else t } ?: TileSpec(c.entite, c.nom, if (c.entite == null) "mdi:alarm" else null, alarm = c.entite == null)
    }
}

/** Ce que le site a répondu à un enregistrement. */
sealed interface SuiteDisposition {
    /** [manques] : les écrans où l'ajout n'a pas été enregistré. */
    data class Faite(val manques: List<String>) : SuiteDisposition
    /** L'écran a changé ailleurs entre-temps : rien n'est enregistré. */
    data object Changee : SuiteDisposition
    data class Refus(val dit: String) : SuiteDisposition
}

class ClientDisposition(private val porte: Porte) {
    /** [vue] : la page du téléphone ; null pour un écran qui n'en a qu'une (la tablette). */
    suspend fun lis(tableau: String, vue: String?): Disposition? {
        val a = porte.appel("GET", "$CHEMIN/$tableau" + if (vue == null) "" else "?vue=$vue", null)
        return if (a.status == 200) Disposition.lis(a.body) else null
    }

    suspend fun enregistre(tableau: String, b: Brouillon): SuiteDisposition {
        val a = porte.appel("PUT", "$CHEMIN/$tableau", b.corps().toByteArray())
        return when (a.status) {
            200 -> {
                val o = runCatching { (Json.parseToJsonElement(a.body) as JsonObject)["ailleurs"] as? JsonObject }.getOrNull().orEmpty()
                SuiteDisposition.Faite(b.source.ecrans.filter { e -> b.pourAutre(e).isNotEmpty() && (o[e.tableau] as? JsonPrimitive)?.booleanOrNull != true }.map { it.nom })
            }
            409 -> SuiteDisposition.Changee
            400 -> SuiteDisposition.Refus("Un appareil n'est plus disponible")
            403 -> SuiteDisposition.Refus("Modification réservée au propriétaire d'Igor")
            else -> SuiteDisposition.Refus("Enregistrement impossible pour le moment")
        }
    }

    companion object { const val CHEMIN = "/site/app/disposition" }
}
