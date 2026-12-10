package work.igor.commun.explorer

/**
 * Le thème de la carte (choix de l'utilisateur, 3 décembre 2026) : deux seulement, tous deux sur Mapbox Standard.
 * La carte de secours d'Igor (spare d'igor-geo) n'est pas un thème : la carte la prend seule si Mapbox ne charge pas.
 */
enum class ThemeCarte(val cle: String, val nom: String, val detail: String) {
    /** Mapbox Standard recoloré aux couleurs d'Igor, en noir seulement (pas d'éclairage au choix). */
    IGOR("igor", "Igor", "noir, aux couleurs d'Igor"),
    /** Mapbox Standard tel quel (ses couleurs, son thème par défaut), éclairé au choix. */
    MAPBOX("mapbox", "Mapbox", "ses couleurs, éclairage au choix"),
    ;

    /** Ce thème a-t-il les cinq éclairages (Auto, Aube, Jour, Crépuscule, Nuit) ? */
    val eclairages: Boolean get() = this == MAPBOX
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
 * Les réglages de la carte que l'on garde (préférences de l'appareil) : thème, éclairage (thème Mapbox), calques,
 * vue 2D ou 3D. En texte : « v=2;theme=igor;eclairage=auto;calques=trafic,relief,trajets;vue=3d ». Une partie
 * illisible reprend sa valeur par défaut, sans perdre les autres.
 *
 * Les réglages d'avant (v=1, cinq fonds) sont relus : un éclairage clair choisi (aube, jour, crépuscule) donne le
 * thème Mapbox, seul à les avoir ; tout le reste (Mapbox recoloré, carte d'Igor, TomTom, IGN, hors ligne) le thème Igor.
 */
data class ReglagesCarte(
    val theme: ThemeCarte = ThemeCarte.IGOR,
    /** L'éclairage choisi pour le thème Mapbox (gardé même quand le thème Igor est choisi). */
    val eclairage: Eclairage = Eclairage.AUTO,
    val calques: Set<Calque> = PAR_DEFAUT,
    val vue3d: Boolean = true,
    /**
     * Le thème à soi choisi (croquis 75) : l'identifiant d'igor-geo (12 chiffres hexadécimaux), ou null pour
     * [theme] (Igor ou Mapbox). Le même thème partout : il vient du site ; seul son choix est gardé ici.
     */
    val perso: String? = null,
    /** Aux ronds-points et sorties, la carte se pose à plat sur l'intersection (croquis 86) ; « carrefour=non » le coupe. */
    val zoomCarrefour: Boolean = true,
) {
    /** L'éclairage que la carte doit suivre : la nuit pour le thème Igor, le choix (peut-être AUTO) pour Mapbox. */
    val eclairageVoulu: Eclairage get() = if (theme.eclairages) eclairage else Eclairage.NUIT

    fun enTexte(): String = listOf(
        "v=2", "theme=${theme.cle}", "eclairage=${eclairage.cle}",
        "calques=" + Calque.entries.filter { it in calques }.joinToString(",") { it.cle },
        "vue=" + if (vue3d) "3d" else "2d",
    ).plus(listOfNotNull(perso?.let { "perso=$it" }, "carrefour=non".takeIf { !zoomCarrefour })).joinToString(";")

    fun avec(calque: Calque, allume: Boolean): ReglagesCarte = copy(calques = if (allume) calques + calque else calques - calque)

    companion object {
        val PAR_DEFAUT = setOf(Calque.TRAFIC, Calque.RELIEF, Calque.TRAJETS)
        private val CLAIRS = setOf(Eclairage.AUBE, Eclairage.JOUR, Eclairage.CREPUSCULE)

        fun lis(texte: String?): ReglagesCarte {
            val d = ReglagesCarte()
            if (texte.isNullOrBlank() || texte.length > 2000) return d
            val parts = texte.split(';').mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it).trim() to p.substring(it + 1).trim() } }.toMap()
            val eclairage = Eclairage.entries.firstOrNull { it.cle == parts["eclairage"] } ?: d.eclairage
            val theme = if (parts["v"] == "2" || "theme" in parts) {
                ThemeCarte.entries.firstOrNull { it.cle == parts["theme"] } ?: d.theme
            } else if (parts["fond"] == "mapbox" && eclairage in CLAIRS) ThemeCarte.MAPBOX else ThemeCarte.IGOR
            return ReglagesCarte(
                theme = theme,
                eclairage = eclairage,
                calques = parts["calques"]?.let { c -> c.split(',').mapNotNull { k -> Calque.entries.firstOrNull { it.cle == k.trim() } }.toSet() } ?: d.calques,
                vue3d = when (parts["vue"]) { "2d" -> false; "3d" -> true; else -> d.vue3d },
                perso = parts["perso"]?.takeIf { ThemesSite.idValide(it) },
                zoomCarrefour = parts["carrefour"] != "non",
            )
        }
    }
}
