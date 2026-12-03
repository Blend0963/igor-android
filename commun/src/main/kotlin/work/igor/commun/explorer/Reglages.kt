package work.igor.commun.explorer

/** Le fond de la carte (croquis 59, panneau 7 ; inventaire § 3). */
enum class FondCarte(val cle: String, val nom: String) {
    /** Mapbox Standard recoloré aux couleurs d'Igor, en 3D : le fond principal. */
    MAPBOX("mapbox", "Mapbox 3D"),
    /** La carte de secours d'Igor, servie par igor-geo (/geo/spare/style.json), vectorielle. */
    IGOR("igor", "Igor"),
    /** Le fond sombre de TomTom (tuiles PNG relayées par igor-geo, /geo/basemap). */
    TOMTOM("tomtom", "TomTom"),
    /** Le plan de l'IGN (Géoplateforme, sans clé). */
    IGN("ign", "IGN"),
    /** Les tuiles déjà rendues du dossier hors ligne d'igor-geo (/geo/offline/style-raster.json). */
    HORS_LIGNE("hors-ligne", "Hors ligne"),
    ;

    /** Ses tuiles passent par la porte signée du site (igor-geo) : la signature des requêtes du moteur n'est posée que pour eux. */
    val parLeSite: Boolean get() = this == IGOR || this == TOMTOM || this == HORS_LIGNE
}

/** Les calques qui s'allument d'un interrupteur (croquis 59, panneau 7 ; inventaire § 24). */
enum class Calque(val cle: String, val nom: String, val detail: String) {
    TRAFIC("trafic", "Trafic", "bouchons en direct"),
    SENTIERS("sentiers", "Sentiers de randonnée", "GR, GRP, PR"),
    RELIEF("relief", "Relief et altitudes", "relief 3D, ombrage, courbes"),
    TRANSPORTS("transports", "Transports en commun", "lignes, arrêts, gares"),
    SOUVENIRS("souvenirs", "Souvenirs", "vos photos, là où elles ont été prises"),
    TRAJETS("trajets", "Mes trajets", "téléphone et autoradio"),
}

/**
 * Les réglages de la carte que l'on garde (préférences de l'appareil) : fond, éclairage, calques, vue 2D ou 3D.
 * En texte : « v=1;fond=mapbox;eclairage=auto;calques=trafic,relief,trajets;vue=3d ». Une partie illisible reprend
 * sa valeur par défaut, sans perdre les autres.
 */
data class ReglagesCarte(
    val fond: FondCarte = FondCarte.MAPBOX,
    val eclairage: Eclairage = Eclairage.AUTO,
    val calques: Set<Calque> = PAR_DEFAUT,
    val vue3d: Boolean = true,
) {
    fun enTexte(): String = listOf(
        "v=1", "fond=${fond.cle}", "eclairage=${eclairage.cle}",
        "calques=" + Calque.entries.filter { it in calques }.joinToString(",") { it.cle },
        "vue=" + if (vue3d) "3d" else "2d",
    ).joinToString(";")

    fun avec(calque: Calque, allume: Boolean): ReglagesCarte = copy(calques = if (allume) calques + calque else calques - calque)

    companion object {
        val PAR_DEFAUT = setOf(Calque.TRAFIC, Calque.RELIEF, Calque.TRAJETS)

        fun lis(texte: String?): ReglagesCarte {
            val d = ReglagesCarte()
            if (texte.isNullOrBlank() || texte.length > 2000) return d
            val parts = texte.split(';').mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it).trim() to p.substring(it + 1).trim() } }.toMap()
            return ReglagesCarte(
                fond = FondCarte.entries.firstOrNull { it.cle == parts["fond"] } ?: d.fond,
                eclairage = Eclairage.entries.firstOrNull { it.cle == parts["eclairage"] } ?: d.eclairage,
                calques = parts["calques"]?.let { c -> c.split(',').mapNotNull { k -> Calque.entries.firstOrNull { it.cle == k.trim() } }.toSet() } ?: d.calques,
                vue3d = when (parts["vue"]) { "2d" -> false; "3d" -> true; else -> d.vue3d },
            )
        }
    }
}
