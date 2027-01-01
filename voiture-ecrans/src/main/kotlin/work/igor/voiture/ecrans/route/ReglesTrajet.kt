package work.igor.voiture.ecrans.route

import work.igor.commun.explorer.GenreLeLong
import work.igor.commun.explorer.LieuLeLong
import work.igor.commun.explorer.guidage.PrixPeages
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.TrameGuidageWire
import work.igor.commun.guidage.frise.Frise
import work.igor.commun.guidage.frise.IconeFrise
import work.igor.commun.guidage.frise.Mots
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.guidage.Boutons
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/* Croquis 248 : ce que la fenêtre « Trajet » dit de la route. Rien d'Android ici. */

/** Le trajet du téléphone, pour la fenêtre : ce qui reste et ce qui attend sur la route. */
data class VueTrajet(val destination: String, val resteM: Int, val resteS: Int, val arrivee: Long, val points: List<PointDevant>) {
    companion object {
        fun de(t: TrameGuidage?): VueTrajet? {
            val r = t?.takeIf { it.guide }?.reste ?: return null
            return VueTrajet(t.destination?.nom.orEmpty(), r.m, r.s, r.arrivee, t.devant)
        }
    }
}

/** Un jeton de la bande : sa place (de 0 à 1), sa distance au-dessus, son mot au-dessous ; [fin] : où finit le tronçon ralenti. */
data class JetonTrajet(val x: Double, val m: Int, val icone: IconeFrise, val dessus: String, val dessous: String, val fin: Double? = null)

data class ServicePause(val icone: Trait, val texte: String)

/** Un lieu où s'arrêter : une aire, ou les commerces voisins d'une même sortie. */
data class PauseTrajet(
    val km: Double, val min: Int?, val nom: String, val ou: String, val services: List<ServicePause>, val lat: Double, val lon: Double, val aire: Boolean,
) {
    val etape: GesteTrajet get() = GesteTrajet.Etape(lat, lon, Boutons.nom(nom))
}

object ReglesTrajet {
    /** Cinq jetons au plus entre la voiture et l'arrivée, et leur écart sur la bande. */
    private const val JETONS = 5
    private const val ECART = 0.125
    private const val MEME_AIRE_KM = 1.5
    private const val MEME_SORTIE_KM = 1.0
    /** Trop près pour décider, et l'écart voulu entre deux pauses. */
    private const val PREMIERE_KM = 2.0
    private const val ENTRE_DEUX_KM = 12.0
    private const val CHOIX_KM = 15.0
    private const val DETOUR_MAX = 10.0
    const val PAUSES = 3

    /** Les deux demandes au cœur : les aires d'abord, pour que les commerces des villes ne prennent pas leur place. */
    val DEMANDES = listOf(listOf("aires", "carburant", "toilettes"), listOf("boulangeries", "cafes", "restos"))

    fun km(m: Int): String = (m / 1000.0).roundToInt().toString()

    /** « 8,40 € » : tous les péages restants ; vide sans péage, ou quand un prix manque (la somme serait fausse). */
    fun peage(v: VueTrajet): String {
        val p = v.points.filter { it.t == SortePoint.Peage && it.m >= 0 }
        if (p.isEmpty() || p.any { it.prix == null } || v.points.size >= TrameGuidageWire.MAX_DEVANT) return ""
        return PrixPeages.etiquette(p.sumOf { it.prix!! }, p.any { it.estime == true })
    }

    private fun rang(p: PointDevant) = when (p.t) { SortePoint.Alerte -> 0; SortePoint.Etape -> 1; SortePoint.Peage -> 2; else -> 3 }

    /** La place d'une distance : la racine, pour que les premiers kilomètres se lisent sur un long trajet. */
    fun place(m: Double, reste: Double): Double = sqrt((m / max(1.0, reste)).coerceIn(0.0, 1.0))

    fun bande(v: VueTrajet, pauses: List<PauseTrajet> = emptyList()): List<JetonTrajet> {
        val reste = v.resteM.toDouble()
        val trame = v.points.filter { it.m in 0..v.resteM && it.t in SORTES }
        // Les aires trouvées plus loin que la trame ne les donne.
        val loin = pauses.filter { it.aire && it.km * 1000 < reste && trame.none { p -> p.t == SortePoint.Aire && abs(p.m / 1000.0 - it.km) < MEME_AIRE_KM } }
            .map { PointDevant(SortePoint.Aire, (it.km * 1000).roundToInt(), it.nom) }
        val choisis = (trame + loin).sortedWith(compareBy({ rang(it) }, { it.m })).take(JETONS).sortedBy { it.m }
        val x = choisis.map { place(it.m.toDouble(), reste) }.toMutableList()
        for (i in x.indices) x[i] = max(x[i], if (i == 0) ECART else x[i - 1] + ECART)
        for (i in x.indices.reversed()) x[i] = min(x[i], 1 - ECART * (x.size - i))
        return choisis.mapIndexed { i, p ->
            val suivant = x.getOrElse(i + 1) { 1.0 }
            JetonTrajet(
                x[i], p.m, icone(p), Mots.metres(p.m.toDouble()), mot(p),
                fin = if (p.t == SortePoint.Alerte && ((p.long ?: 0) > 0 || p.retardMin != null)) place(p.m + (p.long ?: 0).toDouble(), reste).coerceIn(x[i] + 0.06, max(x[i] + 0.06, suivant - 0.03)) else null,
            )
        }
    }

    private val SORTES = setOf(SortePoint.Alerte, SortePoint.Aire, SortePoint.Peage, SortePoint.Etape)
    private fun icone(p: PointDevant) = when (p.t) {
        SortePoint.Alerte -> IconeFrise.alerte(p.sorte); SortePoint.Peage -> IconeFrise.Peage; SortePoint.Etape -> IconeFrise.Etape; else -> IconeFrise.Aire
    }
    private fun mot(p: PointDevant) = when (p.t) {
        SortePoint.Alerte -> p.retardMin?.takeIf { it > 0 }?.let(Frise::retard) ?: p.nom.lowercase()
        SortePoint.Peage -> PrixPeages.etiquette(p.prix, p.estime).ifEmpty { "péage" }
        SortePoint.Etape -> "étape"
        else -> "aire"
    }

    /** « détour 4 min », sinon ce que l'on sait de l'endroit. */
    fun ou(autoroute: Boolean, detourMin: Double): String = when {
        autoroute -> "sur l'autoroute"
        detourMin >= 1 -> "détour ${detourMin.roundToInt()} min"
        else -> "sur la route"
    }

    private class Groupe(val km: Double, val trame: PointDevant?, val lieux: List<LieuLeLong>, val aire: Boolean) {
        val sortes: Int get() = (lieux.map { it.genre } - GenreLeLong.AIRES).distinct().size + (trame?.let { listOf(it.prix, it.restos?.takeIf { n -> n > 0 }, it.cafe, it.toilettes?.takeIf { b -> b }).count { s -> s != null } } ?: 0)
        val note: Double get() = sortes + if (aire) 3.0 else 0.0
    }

    /** Trois pauses au plus, espacées : dans chaque tronçon, l'endroit qui a le plus à offrir, une aire de préférence. */
    fun pauses(v: VueTrajet?, lieux: List<LieuLeLong>, carburant: String, maintenant: Long): List<PauseTrajet> {
        val ouverts = lieux.filter { it.ouvert != false && it.detourMin <= DETOUR_MAX }
        val aires = v?.points.orEmpty().filter { it.t == SortePoint.Aire && it.lat != null && it.lon != null }
        val groupes = ArrayList<Groupe>()
        val reste = ouverts.toMutableList()
        fun prend(f: (LieuLeLong) -> Boolean): List<LieuLeLong> = reste.filter(f).also { reste.removeAll(it) }
        for (a in aires) { val km = a.m / 1000.0; groupes += Groupe(km, a, prend { (it.autoroute || it.genre == GenreLeLong.AIRES) && abs(it.km - km) < MEME_AIRE_KM }, true) }
        for (a in ouverts.filter { it.genre == GenreLeLong.AIRES }) if (a in reste) groupes += Groupe(a.km, null, prend { it == a || (it.autoroute && it.genre != GenreLeLong.AIRES && abs(it.km - a.km) < MEME_AIRE_KM) }, true)
        while (reste.isNotEmpty()) {
            val p = reste.minBy { it.km }
            val g = prend { it.autoroute == p.autoroute && it.genre != GenreLeLong.AIRES && it.km - p.km <= MEME_SORTIE_KM }.ifEmpty { prend { it == p } }
            // Hors d'une aire : il faut de quoi manger ou boire, une pompe seule est l'affaire de « Stations ».
            if (p.autoroute || (g.any { it.genre in MANGER } && g.map { it.genre }.distinct().size >= 2)) groupes += Groupe(p.km, null, g, p.autoroute)
        }
        val tous = groupes.filter { it.km >= PREMIERE_KM && it.sortes > 0 && (v == null || it.km * 1000 < v.resteM) }.sortedBy { it.km }
        val choisis = ArrayList<Groupe>()
        var de = 0.0
        while (choisis.size < PAUSES) {
            val premier = tous.firstOrNull { it.km >= de } ?: break
            val g = tous.filter { it.km >= de && it.km <= premier.km + CHOIX_KM }.maxWith(compareBy<Groupe> { it.note }.thenByDescending { it.km })
            choisis += g; de = g.km + ENTRE_DEUX_KM
        }
        return choisis.map { pause(it, v, carburant, maintenant) }
    }

    private val MANGER = setOf(GenreLeLong.BOULANGERIES, GenreLeLong.CAFES, GenreLeLong.RESTOS)

    private fun pause(g: Groupe, v: VueTrajet?, carburant: String, maintenant: Long): PauseTrajet {
        val t = g.trame
        fun de(k: GenreLeLong) = g.lieux.filter { it.genre == k }
        val repere = de(GenreLeLong.AIRES).firstOrNull() ?: MANGER.firstNotNullOfOrNull { de(it).firstOrNull() } ?: g.lieux.firstOrNull()
        val s = buildList {
            val pompes = de(GenreLeLong.CARBURANT)
            val prix = pompes.mapNotNull { it.prix[carburant] }.minOrNull() ?: t?.prix?.takeIf { carburant == "gazole" }
            if (prix != null || pompes.isNotEmpty()) add(ServicePause(Trait.Pompe, prix?.let(PrixPeages::litre) ?: "carburant"))
            val pain = de(GenreLeLong.BOULANGERIES)
            if (pain.isNotEmpty()) add(ServicePause(Trait.Pain, if (pain.any { it.ouvert == true }) "ouverte" else "boulangerie"))
            val restos = max(de(GenreLeLong.RESTOS).size, t?.restos ?: 0)
            if (restos > 0) add(ServicePause(Trait.Couverts, "$restos"))
            if (t?.cafe != null || de(GenreLeLong.CAFES).isNotEmpty()) add(ServicePause(Trait.Tasse, if (t?.cafe == "h24") "24 h/24" else "café"))
            if (t?.toilettes == true || de(GenreLeLong.TOILETTES).isNotEmpty()) add(ServicePause(Trait.Toilettes, "sur place"))
        }
        // À l'allure du téléphone (bouchons compris) ; sans elle, l'heure de passage d'igor-geo.
        val min = if (v != null && v.resteM > 0) (v.resteS / 60.0 * g.km * 1000 / v.resteM).roundToInt()
            else repere?.passageMs?.let { ((it - maintenant) / 60_000.0).roundToInt().coerceAtLeast(1) }
        val aireNommee = g.lieux.firstNotNullOfOrNull { l -> l.aire?.takeIf { it.isNotBlank() } }
        return PauseTrajet(
            g.km, min?.coerceAtLeast(1),
            t?.nom ?: aireNommee ?: repere?.let(ReglesSurLeTrajet::nom) ?: "Aire",
            if (t != null) ou(t.autoroute == true, 0.0) else ou(repere?.autoroute == true, g.lieux.minOfOrNull { it.detourMin } ?: 0.0),
            s, t?.lat ?: repere!!.position.lat, t?.lon ?: repere!!.position.lon, g.aire,
        )
    }
}
