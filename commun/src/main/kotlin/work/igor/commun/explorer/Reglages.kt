package work.igor.commun.explorer

/** Les calques qui s'allument d'un interrupteur (croquis 59, panneau 7 ; inventaire § 24). */
enum class Calque(val cle: String, val nom: String, val detail: String) {
    TRAFIC("trafic", "Trafic", "bouchons en direct"),
    SENTIERS("sentiers", "Sentiers de randonnée", "GR, GRP, PR"),
    PISTES("pistes", "Pistes de ski", "couleur de la difficulté, remontées"),
    RELIEF("relief", "Relief et altitudes", "relief 3D, ombrage, courbes ; coupé à chaque ouverture"),
    TRANSPORTS("transports", "Transports en commun", "lignes, arrêts, gares"),
    SOUVENIRS("souvenirs", "Souvenirs", "vos photos, là où elles ont été prises"),
    TRAJETS("trajets", "Mes trajets", "téléphone et autoradio"),
}

/**
 * Les réglages de la carte que l'on garde (préférences de l'appareil) : calques, vue 2D ou 3D, zoom aux carrefours,
 * vue satellite. En texte : « v=3;calques=trafic,trajets;vue=3d » (« ;carrefour=non », « ;satellite=oui » s'ils
 * changent du défaut). Une partie illisible reprend sa valeur par défaut, sans perdre les
 * autres.
 *
 * Plus de thème ni d'éclairage (croquis 119, 12 décembre 2026) : la carte est toujours Mapbox Standard, éclairée selon le
 * soleil (Eclairage.AUTO). Le relief est un calque comme les autres, mais jamais gardé : coupé à chaque ouverture
 * d'Explorer. Les réglages d'avant (v=1, v=2 : « theme=… », « eclairage=… », « perso=… », « relief=… ») se relisent
 * sans erreur : ces parties sont oubliées, le reste gardé. Ceux d'avant la vue satellite (12 décembre) se relisent
 * satellite coupé.
 */
data class ReglagesCarte(
    /** Les calques allumés ; [Calque.RELIEF] peut y être pendant une ouverture, jamais dans le texte gardé. */
    val calques: Set<Calque> = PAR_DEFAUT,
    val vue3d: Boolean = true,
    /** Aux ronds-points et sorties, la carte se pose à plat sur l'intersection (croquis 86) ; « carrefour=non » le coupe. */
    val zoomCarrefour: Boolean = true,
    /** La vue satellite (Calques, 12 décembre 2026) : le style Mapbox Standard Satellite ; coupée par défaut, gardée. */
    val satellite: Boolean = false,
    /** Ville ou Sport (croquis 148) : gardé ; « mode=sport » seulement quand c'est Sport. */
    val mode: ModeCarte = ModeCarte.VILLE,
    /** Croquis 157 : le dernier genre choisi dans « Sur le trajet » (clé d'igor-geo), gardé. */
    val genreLeLong: String = "carburant",
    /** Croquis 157 : le carburant choisi dans « Sur le trajet » (null : aucun filtre), gardé. */
    val carburantLeLong: String? = null,
    /** Les courbes de niveau en mode Sport (croquis 178) : éteintes par défaut, l'ombrage suffit ; gardé. */
    val courbesSport: Boolean = false,
) {
    fun enTexte(): String = listOf(
        "v=3",
        "calques=" + Calque.entries.filter { it in calques && it != Calque.RELIEF }.joinToString(",") { it.cle },
        "vue=" + if (vue3d) "3d" else "2d",
    ).plus(listOfNotNull("carrefour=non".takeIf { !zoomCarrefour }, "satellite=oui".takeIf { satellite }, "mode=sport".takeIf { mode == ModeCarte.SPORT },
        "lelong=$genreLeLong".takeIf { genreLeLong != "carburant" }, carburantLeLong?.let { "carburant=$it" }, "courbes=oui".takeIf { courbesSport })).joinToString(";")

    fun avec(calque: Calque, allume: Boolean): ReglagesCarte = copy(calques = if (allume) calques + calque else calques - calque)

    /** À l'ouverture d'Explorer : le relief coupé, le reste tel quel. */
    fun aLOuverture(): ReglagesCarte = avec(Calque.RELIEF, false)

    companion object {
        val PAR_DEFAUT = setOf(Calque.TRAFIC, Calque.TRAJETS)

        fun lis(texte: String?): ReglagesCarte {
            val d = ReglagesCarte()
            if (texte.isNullOrBlank() || texte.length > 2000) return d
            val parts = texte.split(';').mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it).trim() to p.substring(it + 1).trim() } }.toMap()
            val calques = parts["calques"]?.let { c -> c.split(',').mapNotNull { k -> Calque.entries.firstOrNull { it.cle == k.trim() } }.toSet() }
            return ReglagesCarte(
                calques = (calques ?: d.calques) - Calque.RELIEF,
                vue3d = when (parts["vue"]) { "2d" -> false; "3d" -> true; else -> d.vue3d },
                zoomCarrefour = parts["carrefour"] != "non",
                satellite = parts["satellite"] == "oui",
                mode = ModeCarte.de(parts["mode"]),
                genreLeLong = parts["lelong"]?.takeIf { g -> GenreLeLong.de(g) != null } ?: d.genreLeLong,
                carburantLeLong = parts["carburant"]?.takeIf(Carburants::valide),
                courbesSport = parts["courbes"] == "oui",
            )
        }
    }
}
