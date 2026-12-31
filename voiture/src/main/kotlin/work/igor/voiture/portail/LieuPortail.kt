package work.igor.voiture.portail

import work.igor.commun.Geo
import work.igor.commun.explorer.InviteIgor
import work.igor.voiture.PositionVoiture

/** Où est un portail, dit par l'utilisateur et gardé dans l'autoradio seulement ; [adresse] null : la position de la voiture, enregistrée sur place. */
data class LieuPortail(val lat: Double, val lon: Double, val adresse: String? = null) {
    val valide: Boolean get() = lat in -90.0..90.0 && lon in -180.0..180.0

    companion object {
        /** Une position existe peut-être, mais n'a pas pu être lue : jamais prise pour « aucune ». */
        val ILLISIBLE = LieuPortail(Double.NaN, Double.NaN)
        const val ADRESSE_MAX = 80
        private fun propre(t: String) = t.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().take(ADRESSE_MAX).trim().ifEmpty { null }

        // Une ligne par portail : « numéro, latitude, longitude, adresse », séparés par une tabulation.
        fun ecrit(l: Map<Int, LieuPortail>): String? = l.entries.joinToString("\n") { (n, p) -> "$n\t${p.lat}\t${p.lon}\t${p.adresse?.let(::propre).orEmpty()}" }.ifEmpty { null }
        fun lit(t: String?): Map<Int, LieuPortail> = t.orEmpty().lines().mapNotNull { x ->
            val c = x.split('\t')
            val n = c[0].toIntOrNull() ?: return@mapNotNull null
            val p = LieuPortail(c.getOrNull(1)?.toDoubleOrNull() ?: Double.NaN, c.getOrNull(2)?.toDoubleOrNull() ?: Double.NaN, c.getOrNull(3)?.let(::propre))
            n to if (p.valide) p else ILLISIBLE
        }.toMap()
    }
}

/** La voiture par rapport à un portail : ce que dit sa ligne, et s'il faut confirmer avant d'envoyer l'impulsion. */
sealed interface Eloignement {
    /** Aucune position enregistrée pour ce portail : rien à vérifier. */
    data object SansLieu : Eloignement
    /** La voiture ne sait pas où elle est, ou ne le sait plus. */
    data object Inconnu : Eloignement
    data class A(val metres: Double) : Eloignement {
        val pres: Boolean get() = metres <= PRES_M
        val mot: String get() = "À ${InviteIgor.distanceRonde(metres)}"
    }

    /** L'impulsion ne part pas sans « Confirmer ». */
    val aConfirmer: Boolean get() = this == Inconnu || this is A && metres > LOIN_M

    companion object {
        const val PRES_M = 150.0
        const val LOIN_M = 500.0
        /** Au-delà, la voiture a pu rouler depuis. */
        const val RECENTE_MS = 60_000L

        fun de(lieu: LieuPortail?, voiture: PositionVoiture?, maintenant: Long): Eloignement = when {
            lieu == null -> SansLieu
            !lieu.valide || voiture == null || maintenant - voiture.a !in -5_000L..RECENTE_MS -> Inconnu
            else -> Geo.distanceM(lieu.lat, lieu.lon, voiture.lat, voiture.lon).let { if (it.isNaN()) Inconnu else A(it) }
        }

        /** Le plus proche d'abord ; les autres gardent leur ordre, après. */
        fun range(l: List<PortailVu>, voiture: PositionVoiture?, maintenant: Long): List<PortailVu> =
            l.sortedBy { (de(it.lieu, voiture, maintenant) as? A)?.metres ?: Double.MAX_VALUE }
    }
}
