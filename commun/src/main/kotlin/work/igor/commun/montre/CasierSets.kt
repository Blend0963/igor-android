package work.igor.commun.montre

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import work.igor.commun.Porte
import work.igor.commun.SiteException
import java.time.LocalDate

/*
 * Le casier, partie 2 (conception `architecture/2026-12-20-sport-dans-igor-sport.md` dans l'atelier), côté téléphone :
 * les sets, l'équipement porté pendant une séance et « Je prends ce set » de Sorties. Routes du cœur
 * (site/montre-equipement.ts) :
 *
 * POST montre/reglages {sets: [{id, nom, sport, objets ≤ 20, parDefaut}] ≤ 10}   (la liste entière)
 * GET  montre/seance/:id/equipement → {set, objets, source: objets|set|un|prevu|defaut|places}
 * POST montre/seance/:id/equipement {set, objets} (null les deux : le choix par défaut) → {ok, set, objets, source}
 * GET  montre/set-prevu?jour=&sport= → {set}
 * POST montre/set-prevu {jour, sport, set | null} → {ok, set}
 *
 * Règle de la santé : rien de cela ne va ailleurs qu'au cœur, pour la personne.
 */

/** Un set : plusieurs objets portés ensemble (« Trail long » : chaussures, sac 12 L, bâtons). */
data class SetMateriel(val id: String, val nom: String, val sport: Categorie, val objets: List<String>, val parDefaut: Boolean) {
    companion object {
        const val MAX = 10
        const val OBJETS_MAX = 20
        fun nouvelId(pris: Set<String>): String {
            var i = System.currentTimeMillis().toString(36)
            while ("s-$i" in pris) i += "x"
            return "s-$i".take(40)
        }
    }
}

/** D'où vient l'équipement d'une séance (le cœur décide, dans cet ordre). */
enum class SourceEquipement(val cle: String, val dit: String) {
    OBJETS("objets", "Objets cochés pour cette séance"), SET("set", "Set choisi pour cette séance"),
    UN("un", "Objet choisi pour cette séance"), PREVU("prevu", "Set pris dans Sorties"),
    DEFAUT("defaut", "Set par défaut du sport"), PLACES("places", "Un objet par place, le plus récent");
    companion object { fun de(c: String?) = entries.firstOrNull { it.cle == c } ?: PLACES }
}

data class EquipementSeance(val set: String?, val objets: List<String>, val source: SourceEquipement)

object LecturesSets {
    fun sets(corps: String): List<SetMateriel> = (objet(corps)?.get("sets") as? JsonArray).orEmpty().mapNotNull { e ->
        val x = e as? JsonObject ?: return@mapNotNull null
        val id = x.texte("id")?.takeIf { Materiel.ID.matches(it) } ?: return@mapNotNull null
        val nom = x.texte("nom")?.trim()?.take(40)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val objets = (x["objets"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.takeIf { o -> Materiel.ID.matches(o) } }
            .distinct().take(SetMateriel.OBJETS_MAX)
        SetMateriel(id, nom, Categorie.de(x.texte("sport")) ?: Categorie.Autre, objets, (x["parDefaut"] as? JsonPrimitive)?.booleanOrNull ?: false)
    }.take(SetMateriel.MAX)

    fun equipement(corps: String): EquipementSeance? {
        val o = objet(corps) ?: return null
        val objets = (o["objets"] as? JsonArray ?: return null).mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.takeIf { x -> Materiel.ID.matches(x) } }
        return EquipementSeance(o.texte("set")?.takeIf { Materiel.ID.matches(it) }, objets.take(Materiel.MAX), SourceEquipement.de(o.texte("source")))
    }

    private fun objet(s: String): JsonObject? = runCatching { Json.parseToJsonElement(s) as? JsonObject }.getOrNull()
    private fun JsonObject.texte(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
}

/** Le client des sets et de l'équipement (porte signée de l'appareil). */
class ClientCasier(private val porte: Porte) {
    private val base = ClientMontre.BASE

    suspend fun sets(): List<SetMateriel> {
        val r = porte.appel("GET", "$base/reglages", null)
        if (r.status != 200) throw ClientMontre.refus(r)
        return LecturesSets.sets(r.body)
    }

    /** Écrit la liste entière des sets (10 au plus, 20 objets chacun) ; le reste des réglages ne bouge pas. */
    suspend fun ecrisSets(l: List<SetMateriel>) {
        val corps = buildJsonObject {
            putJsonArray("sets") {
                for (s in l.take(SetMateriel.MAX)) add(buildJsonObject {
                    put("id", s.id); put("nom", s.nom.take(40)); put("sport", s.sport.cle)
                    putJsonArray("objets") { for (o in s.objets.distinct().take(SetMateriel.OBJETS_MAX)) add(o) }
                    put("parDefaut", s.parDefaut)
                })
            }
        }.toString()
        val r = porte.appel("POST", "$base/reglages", corps.toByteArray())
        if (r.status != 200) throw ClientMontre.refus(r)
    }

    /** L'équipement d'une séance ; null : id mal formé ou séance inconnue. */
    suspend fun equipement(id: String): EquipementSeance? {
        if (!ClientMontre.ID.matches(id)) return null
        val r = porte.appel("GET", "$base/seance/$id/equipement", null)
        if (r.status == 404) return null
        if (r.status != 200) throw ClientMontre.refus(r)
        return LecturesSets.equipement(r.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    /** Pose un set ou des objets cochés pour une séance ; null les deux : retour au choix par défaut. */
    suspend fun choisisEquipement(id: String, set: String?, objets: List<String>?): EquipementSeance {
        if (!ClientMontre.ID.matches(id)) throw SiteException(400, "Séance inconnue.")
        val corps = buildJsonObject {
            if (set != null) put("set", set) else put("set", JsonNull)
            if (objets != null) putJsonArray("objets") { for (o in objets.distinct().take(SetMateriel.OBJETS_MAX)) add(o) } else put("objets", JsonNull)
        }.toString()
        val r = porte.appel("POST", "$base/seance/$id/equipement", corps.toByteArray())
        if (r.status != 200) throw ClientMontre.refus(r)
        return LecturesSets.equipement(r.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    /** Le set pris pour ce jour et ce sport ; null : aucun. */
    suspend fun setPrevu(jour: LocalDate, sport: Categorie): String? {
        val r = porte.appel("GET", "$base/set-prevu?jour=$jour&sport=${sport.cle}", null)
        if (r.status == 404) return null
        if (r.status != 200) throw ClientMontre.refus(r)
        return (runCatching { Json.parseToJsonElement(r.body) as? JsonObject }.getOrNull()?.get("set") as? JsonPrimitive)
            ?.takeIf { it.isString }?.content?.takeIf { Materiel.ID.matches(it) }
    }

    /** « Je prends ce set » : la première séance de ce sport ce jour-là le reçoit ; null le retire. */
    suspend fun prendsSet(jour: LocalDate, sport: Categorie, set: String?) {
        val corps = buildJsonObject { put("jour", jour.toString()); put("sport", sport.cle); if (set != null) put("set", set) else put("set", JsonNull) }.toString()
        val r = porte.appel("POST", "$base/set-prevu", corps.toByteArray())
        if (r.status != 200) throw ClientMontre.refus(r)
    }
}

/** Les gestes purs du casier : retirer, remettre, effacer pour de bon, garder un set. */
object GestesCasier {
    fun retire(l: List<Materiel>, id: String) = l.map { if (it.id == id) it.copy(retire = true) else it }
    fun remet(l: List<Materiel>, id: String) = l.map { if (it.id == id) it.copy(retire = false) else it }

    /** Efface un objet pour de bon : il sort aussi des sets qui le portaient. */
    fun efface(l: List<Materiel>, sets: List<SetMateriel>, id: String): Pair<List<Materiel>, List<SetMateriel>> =
        l.filter { it.id != id } to sets.map { s -> if (id in s.objets) s.copy(objets = s.objets - id) else s }

    /** Ajoute ou remplace un set ; s'il est « par défaut », il est le seul de son sport. */
    fun garde(sets: List<SetMateriel>, s: SetMateriel): List<SetMateriel> {
        val l = if (sets.any { it.id == s.id }) sets.map { if (it.id == s.id) s else it } else sets + s
        return if (!s.parDefaut) l else l.map { if (it.id != s.id && it.sport == s.sport && it.parDefaut) it.copy(parDefaut = false) else it }
    }

    /** La sorte de matériel d'une place, pour filtrer la base de marques d'Igor ; null : toutes. */
    fun sorte(p: PlaceCasier): String? = when (p) {
        PlaceCasier.PIEDS -> "chaussures"
        PlaceCasier.HAUT, PlaceCasier.BAS, PlaceCasier.MAINS -> "vetements"
        PlaceCasier.SAC -> "sac"
        PlaceCasier.BATONS -> "batons"
        PlaceCasier.MONTRE -> "montre"
        PlaceCasier.VELO -> "velo"
        PlaceCasier.SKI -> "ski"
        PlaceCasier.BATEAU -> "kayak"
        PlaceCasier.TETE, PlaceCasier.AUTRE -> null
    }
}
