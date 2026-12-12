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
    /** Le thème lagon d'igor-geo (style servi par le site), jour et nuit. */
    LAGUNE("lagune", "Lagune", "lagon, jour et nuit"),
    /** Le thème ardoise d'igor-geo (style servi par le site), aux couleurs d'Igor, jour et nuit. */
    ARDOISE("ardoise", "Ardoise", "aux couleurs d'Igor"),
    ;

    /** Les éclairages que l'on peut choisir : tous pour Mapbox, Auto, Jour et Nuit pour Lagune et Ardoise, aucun pour Igor. */
    val eclairagesProposes: List<Eclairage> get() = when (this) {
        MAPBOX -> Eclairage.entries
        LAGUNE, ARDOISE -> listOf(Eclairage.AUTO, Eclairage.JOUR, Eclairage.NUIT)
        IGOR -> emptyList()
    }

    /** Ce thème laisse-t-il choisir l'éclairage ? */
    val eclairages: Boolean get() = eclairagesProposes.isNotEmpty()

    /** Le style vient-il d'igor-geo (le site), et non de Mapbox ? */
    val styleIgorGeo: Boolean get() = this == LAGUNE || this == ARDOISE
}

/** La police des étiquettes des thèmes d'igor-geo (Lagune, Ardoise). */
enum class PoliceCarte(val cle: String, val nom: String) {
    OSWALD("oswald", "Oswald"),
    BARLOW("barlow", "Barlow Condensed"),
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
    /** Le relief : Auto (selon l'usage, Relief.allume), Toujours, Jamais. Plus un calque à interrupteur. */
    val relief: ModeRelief = ModeRelief.AUTO,
    /** Aux ronds-points et sorties, la carte se pose à plat sur l'intersection (croquis 86) ; « carrefour=non » le coupe. */
    val zoomCarrefour: Boolean = true,
    /** La police des étiquettes pour Lagune et Ardoise ; « police=barlow » n'est écrit que si ce n'est pas Oswald. */
    val police: PoliceCarte = PoliceCarte.OSWALD,
) {
    /** L'éclairage que la carte doit suivre : la nuit pour le thème Igor, le choix (peut-être AUTO) pour Mapbox. */
    val eclairageVoulu: Eclairage get() = if (theme.eclairages) eclairage else Eclairage.NUIT

    fun enTexte(): String = listOf(
        "v=2", "theme=${theme.cle}", "eclairage=${eclairage.cle}",
        // Le relief s'écrit comme avant (le calque « relief » tant qu'il n'est pas « Jamais ») : un texte déjà gardé ne change pas.
        "calques=" + Calque.entries.filter { it in calques - Calque.RELIEF || (it == Calque.RELIEF && relief != ModeRelief.JAMAIS) }.joinToString(",") { it.cle },
        "vue=" + if (vue3d) "3d" else "2d",
    ).plus(listOfNotNull(if (relief == ModeRelief.TOUJOURS) "relief=toujours" else null, perso?.let { "perso=$it" }, "carrefour=non".takeIf { !zoomCarrefour }, "police=${police.cle}".takeIf { police != PoliceCarte.OSWALD })).joinToString(";")

    fun avec(calque: Calque, allume: Boolean): ReglagesCarte = copy(calques = if (allume) calques + calque else calques - calque)

    companion object {
        /** Le relief n'en est plus (ModeRelief) : [Calque.RELIEF] ne sert plus qu'à le dire au moteur. */
        val PAR_DEFAUT = setOf(Calque.TRAFIC, Calque.TRAJETS)
        private val CLAIRS = setOf(Eclairage.AUBE, Eclairage.JOUR, Eclairage.CREPUSCULE)

        fun lis(texte: String?): ReglagesCarte {
            val d = ReglagesCarte()
            if (texte.isNullOrBlank() || texte.length > 2000) return d
            val parts = texte.split(';').mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it).trim() to p.substring(it + 1).trim() } }.toMap()
            val eclairage = Eclairage.entries.firstOrNull { it.cle == parts["eclairage"] } ?: d.eclairage
            val theme = if (parts["v"] == "2" || "theme" in parts) {
                ThemeCarte.entries.firstOrNull { it.cle == parts["theme"] } ?: d.theme
            } else if (parts["fond"] == "mapbox" && eclairage in CLAIRS) ThemeCarte.MAPBOX else ThemeCarte.IGOR
            val calques = parts["calques"]?.let { c -> c.split(',').mapNotNull { k -> Calque.entries.firstOrNull { it.cle == k.trim() } }.toSet() }
            return ReglagesCarte(
                theme = theme,
                eclairage = eclairage,
                calques = (calques ?: d.calques) - Calque.RELIEF,
                vue3d = when (parts["vue"]) { "2d" -> false; "3d" -> true; else -> d.vue3d },
                perso = parts["perso"]?.takeIf { ThemesSite.idValide(it) },
                // Avant le 10 décembre 2026, le relief était un calque : allumé (ou jamais écrit) donne Auto, éteint Jamais.
                relief = ModeRelief.entries.firstOrNull { it.cle == parts["relief"] } ?: Relief.depuisCalques(calques),
                zoomCarrefour = parts["carrefour"] != "non",
                police = PoliceCarte.entries.firstOrNull { it.cle == parts["police"] } ?: PoliceCarte.OSWALD,
            )
        }
    }
}
