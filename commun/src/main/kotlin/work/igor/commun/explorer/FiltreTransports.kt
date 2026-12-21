package work.igor.commun.explorer

import java.text.Normalizer

/** Les groupes de modes qu'on peut montrer ou cacher sur la carte (croquis 162), dans l'ordre des puces. */
enum class ModeTransport(val cle: String, val nom: String, val picto: String) {
    METRO("metro", "Métro", "subway-variant"),
    RER_TRAIN("rer", "RER·Train", "train"),
    TRAM("tram", "Tram", "tram"),
    BUS("bus", "Bus", "bus"),
    AUTRES("autres", "Autres", "ferry");

    companion object {
        /** Le groupe d'un mode d'igor-geo ou de PRIM (accents et casse ignorés) ; inconnu : « Autres ». */
        fun de(mode: String): ModeTransport = when (Normalizer.normalize(mode.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")) {
            "subway", "metro" -> METRO
            "rer", "transilien", "train", "rail", "ter", "grandes lignes", "intercites", "tgv" -> RER_TRAIN
            "tram", "tramway", "light_rail" -> TRAM
            "bus", "noctilien", "navette", "coach", "trolleybus" -> BUS
            else -> AUTRES
        }
    }
}

/**
 * Le filtre des transports par mode (croquis 162) : un seul réglage pour les stations (Lieux) et les lignes (Calques).
 * Une station à plusieurs modes reste tant qu'un de ses modes est montré ; elle prend alors le mode montré le plus fort
 * (train, métro, tram, bus, autres) et ne garde que les lignes montrées.
 */
object FiltreTransports {
    val TOUT: Set<ModeTransport> = ModeTransport.entries.toSet()

    /** L'ordre de force pour l'épingle d'une station à plusieurs modes. */
    private val FORCE = listOf(ModeTransport.RER_TRAIN, ModeTransport.METRO, ModeTransport.TRAM, ModeTransport.BUS, ModeTransport.AUTRES)

    fun toutMontre(montres: Set<ModeTransport>): Boolean = montres.containsAll(TOUT)

    fun applique(d: DessinTransports, montres: Set<ModeTransport>): DessinTransports {
        if (toutMontre(montres)) return d
        return DessinTransports(d.lignes.filter { ModeTransport.de(it.mode) in montres }, d.stations.mapNotNull { station(it, montres) })
    }

    /** La station telle qu'elle se montre, ou null si aucun de ses modes n'est montré. */
    fun station(s: Station, montres: Set<ModeTransport>): Station? {
        val propre = ModeTransport.de(s.mode)
        val gardees = s.lignes.filter { ModeTransport.de(it.mode) in montres }
        // Le mode propre de la station compte toujours, avec ou sans lignes (une gare RER dont seuls les bus sont connus).
        if (gardees.isEmpty()) return if (propre in montres) s.copy(refs = "", lignes = emptyList()).takeIf { s.lignes.isNotEmpty() } ?: s else null
        if (gardees.size == s.lignes.size && propre in montres) return s
        val fort = FORCE.first { g -> g in montres && (g == propre || gardees.any { ModeTransport.de(it.mode) == g }) }
        // Le badge reste : il fait l'identifiant de la station ([Gares.id]), que le toucher retrouve dans le dessin entier.
        if (fort == propre) return s.copy(refs = gardees.joinToString(" · ") { it.ref }, lignes = gardees)
        val premiere = gardees.first { ModeTransport.de(it.mode) == fort }
        return s.copy(mode = premiere.mode, couleur = premiere.couleur, refs = gardees.joinToString(" · ") { it.ref }, lignes = gardees)
    }

    /** Toucher une puce ; la dernière montrée ne s'éteint pas (pour tout cacher, il y a la case « Transports »). */
    fun bascule(montres: Set<ModeTransport>, m: ModeTransport): Set<ModeTransport> =
        if (m in montres) (montres - m).ifEmpty { montres } else montres + m

    fun ecris(montres: Set<ModeTransport>): String = ModeTransport.entries.filter { it in montres }.joinToString(",") { it.cle }

    /** Relu de l'appareil ; vide, absent ou illisible : tout montré. */
    fun lis(texte: String?): Set<ModeTransport> =
        texte.orEmpty().split(',').mapNotNull { c -> ModeTransport.entries.firstOrNull { it.cle == c.trim() } }.toSet().ifEmpty { TOUT }
}
