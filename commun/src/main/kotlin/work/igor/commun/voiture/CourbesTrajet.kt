package work.igor.commun.voiture

/** Une mesure du relevé : son nom et son unité, tels qu'ils se lisent partout (courbes, dossier, tableur). */
data class MesureObd(val pid: String, val nom: String, val unite: String, val decimales: Int = 0)

object MesuresObd {
    /** Dans l'ordre du dossier. Consommation instantanée et couple n'y sont pas : ils sont estimés. */
    val TOUTES = listOf(
        MesureObd("0C", "Régime", "tr/min"), MesureObd("0D", "Vitesse", "km/h"), MesureObd("04", "Charge", "%"),
        MesureObd("0B", "Collecteur", "kPa"), MesureObd("10", "Débit d'air", "g/s", 1), MesureObd("05", "Eau", "°C"),
        MesureObd("100", "Tension", "V", 1), MesureObd("0F", "Air admis", "°C"), MesureObd("11", "Papillon", "%"),
        MesureObd("49", "Accélérateur", "%"), MesureObd("4A", "Accélérateur E", "%"), MesureObd("5A", "Accélérateur relatif", "%"),
        MesureObd("23", "Rampe d'injection", "kPa"), MesureObd("22", "Rampe relative", "kPa"), MesureObd("2C", "Commande EGR", "%"),
        MesureObd("2D", "Écart EGR", "%"), MesureObd("33", "Pression de l'air", "kPa"), MesureObd("46", "Air extérieur", "°C"),
        MesureObd("5C", "Huile", "°C"), MesureObd("42", "Tension calculateur", "V", 1), MesureObd("3C", "Catalyseur", "°C"),
        MesureObd("06", "Correction courte", "%"), MesureObd("07", "Correction longue", "%"), MesureObd("0E", "Avance", "°"),
        MesureObd("5D", "Calage injection", "°"), MesureObd("24", "Lambda", "", 2), MesureObd("44", "Richesse commandée", "", 2),
        MesureObd("4C", "Commande papillon", "%"), MesureObd("43", "Charge absolue", "%"), MesureObd("2F", "Niveau carburant", "%"),
        MesureObd("1F", "Depuis le démarrage", "s"), MesureObd("21", "Distance voyant allumé", "km"), MesureObd("31", "Distance depuis l'effacement", "km"),
    )
    private val PAR_PID = TOUTES.associateBy { it.pid }
    fun de(pid: String): MesureObd? = PAR_PID[pid]
}

/** Une courbe : ses instants (ms, croissants) et ses valeurs, sans les secondes où la voiture n'a pas répondu. */
class SerieTrajet(val cle: String, val nom: String, val unite: String, val decimales: Int, val bas: Double, val haut: Double, private val a: LongArray, private val v: DoubleArray) {
    val taille: Int get() = a.size

    /** La valeur la plus proche de [t] ; null dans un trou. */
    fun valeur(t: Long): Double? {
        val i = a.binarySearch(t).let { if (it >= 0) return v[it] else -it - 1 }
        val j = listOf(i - 1, i).filter { it in a.indices }.minByOrNull { Math.abs(a[it] - t) } ?: return null
        return v[j].takeIf { Math.abs(a[j] - t) <= CourbesTrajet.TROU_MS }
    }

    /**
     * Les traits à dessiner entre [debut] et [fin] : (part de la largeur, part de la hauteur) de 0 à 1. Un trou de plus de
     * [CourbesTrajet.TROU_MS] coupe le trait. Au plus deux points par pas ([pas] sur la largeur), le plus bas et le plus haut : aucune pointe n'est perdue.
     */
    fun traits(debut: Long, fin: Long, pas: Int = 400): List<List<Pair<Float, Float>>> {
        val duree = (fin - debut).coerceAtLeast(1).toDouble(); val h = (haut - bas).coerceAtLeast(1e-9)
        val r = ArrayList<List<Pair<Float, Float>>>(); var ici = ArrayList<Pair<Float, Float>>()
        fun point(k: Int) { ici.add(((a[k] - debut) / duree).toFloat().coerceIn(0f, 1f) to ((v[k] - bas) / h).toFloat().coerceIn(0f, 1f)) }
        fun case(k: Int) = ((a[k] - debut) / duree * pas).toInt()
        var i = 0
        while (i < a.size) {
            if (i > 0 && a[i] - a[i - 1] > CourbesTrajet.TROU_MS) { r.add(ici); ici = ArrayList() }
            var min = i; var max = i; var j = i + 1
            while (j < a.size && case(j) == case(i) && a[j] - a[j - 1] <= CourbesTrajet.TROU_MS) { if (v[j] < v[min]) min = j; if (v[j] > v[max]) max = j; j++ }
            point(minOf(min, max)); if (min != max) point(maxOf(min, max))
            i = j
        }
        if (ici.isNotEmpty()) r.add(ici)
        return r
    }
}

/** Un instant marqué sur les courbes : un code apparu, ou un moment signalé. */
data class RepereTrajet(val a: Long, val titre: String, val detail: String, val code: Boolean)

/** Les courbes d'un trajet, à la même échelle de temps ; un trajet repris réunit ses parts, le trou reste visible. */
data class CourbesTrajet(val debut: Long, val fin: Long, val series: List<SerieTrajet>, val reperes: List<RepereTrajet> = emptyList()) {
    companion object {
        /** Les mesures lentes ne sont lues que toutes les dix secondes : au-delà de quinze, c'est un trou. */
        const val TROU_MS = 15_000L
        const val AIR_KPA = 101.0

        /** La pression de l'air extérieur : celle du collecteur au ralenti, à l'arrêt, si elle est vraisemblable. */
        fun air(p: ReleveVoiture): Double {
            val vit = p.colonnes["0D"]; val reg = p.colonnes["0C"]; val col = p.colonnes["0B"] ?: return AIR_KPA
            if (vit == null || reg == null) return AIR_KPA
            val l = (0 until p.n).mapNotNull { i -> col[i]?.takeIf { vit[i] == 0.0 && (reg[i] ?: 0.0) in 400.0..1_100.0 } }.sorted()
            return l.getOrNull(l.size / 2)?.takeIf { it in 80.0..105.0 } ?: AIR_KPA
        }

        /** null : aucune des quatre mesures n'est dans les relevés. */
        fun de(parts: List<ReleveVoiture>, codes: List<CodeVu> = emptyList(), moments: List<MomentVoiture> = emptyList()): CourbesTrajet? {
            if (parts.isEmpty()) return null
            val l = parts.sortedBy { it.debut }
            val series = listOfNotNull(
                serie(l, "vitesse", "Vitesse", "km/h", 0, 0.0, 130.0) { it.colonnes["0D"] },
                serie(l, "eau", "Température d'eau", "°C", 0, 0.0, 120.0) { it.colonnes["05"] },
                serie(l, "turbo", "Turbo", "bar", 2, 0.0, 1.6) { p -> p.colonnes["0B"]?.let { c -> val air = air(p); c.map { v -> v?.let { ((it - air) / 100).coerceAtLeast(0.0) } } } },
                serie(l, "tension", "Tension", "V", 1, 11.0, 15.0) { it.colonnes["100"] },
            )
            if (series.isEmpty()) return null
            val debut = l.first().debut; val fin = l.maxOf { it.debut + (it.n - 1) * ReleveVoiture.PAS_MS }.coerceAtLeast(debut + 1)
            val reperes = codes.map { RepereTrajet(it.a, it.code, it.description, true) } + moments.map { RepereTrajet(it.a, "« ${it.texte} »", "signalé", false) }
            return CourbesTrajet(debut, fin, series, reperes.filter { it.a in debut - TROU_MS..fin + TROU_MS }.sortedBy { it.a })
        }

        private fun serie(parts: List<ReleveVoiture>, cle: String, nom: String, unite: String, d: Int, bas: Double, haut: Double, colonne: (ReleveVoiture) -> List<Double?>?): SerieTrajet? {
            val a = ArrayList<Long>(); val v = ArrayList<Double>()
            for (p in parts) colonne(p)?.forEachIndexed { i, x ->
                val t = p.debut + i * ReleveVoiture.PAS_MS
                if (x != null && x.isFinite() && (a.isEmpty() || t > a.last())) { a.add(t); v.add(x) }
            }
            if (a.isEmpty()) return null
            return SerieTrajet(cle, nom, unite, d, minOf(bas, v.min()), maxOf(haut, v.max()), a.toLongArray(), v.toDoubleArray())
        }
    }
}
