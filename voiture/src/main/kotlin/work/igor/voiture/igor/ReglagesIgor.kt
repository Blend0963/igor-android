package work.igor.voiture.igor

/*
 * Igor sur la route (croquis 69, premier étage) : les règles locales de l'autoradio, sans modèle. Ici, les réglages
 * de l'écran « Igor sur la route » (plan p8, § 1) et leur forme gardée dans la mémoire de l'application.
 */

/** Le niveau général. Normal : un message toutes les 5 min au plus. Discret : les alertes et le bilan d'arrivée seulement. */
enum class NiveauIgor(val mot: String, val nom: String) { Discret("discret", "Discret"), Normal("normal", "Normal"), Bavard("bavard", "Bavard") }

/** Les sortes de message réglables une à une (voix haute ou écrit seulement). */
enum class SorteIgor(val mot: String, val nom: String, val detail: String) {
    Alerte("alertes", "Alertes", "moteur qui chauffe, défaut moteur, charge, alarme de la maison"),
    Conseil("conseils", "Conseils", "pause, carburant, batterie, météo"),
    Bilan("bilans", "Bilans", "démarrage, arrivée, 0-100"),
    Maison("maison", "Maison", "porte, colis, sonnette, messages"),
}

enum class Rendu(val mot: String, val nom: String) { Voix("voix", "Voix haute"), Ecrit("ecrit", "Écrit seulement") }

data class ReglagesIgor(
    val niveau: NiveauIgor = NiveauIgor.Normal,
    val rendus: Map<SorteIgor, Rendu> = DEFAUT_RENDUS,
    /** Les sous-titres de la voix dans le bandeau : coupés par défaut, pour ne pas lire en roulant. */
    val sousTitres: Boolean = false,
    /** Le silence de nuit (23 h - 6 h) : éteint par défaut ; allumé, rien n'est dit sauf les alertes. */
    val nuit: Boolean = false,
    /** Le détour accepté pour la station la moins chère, en minutes : 0 (sur la route seulement), 3, 5 ou 10. */
    val detourStationMin: Int = 0,
) {
    fun rendu(s: SorteIgor): Rendu = rendus[s] ?: DEFAUT_RENDUS.getValue(s)
    fun avec(s: SorteIgor, r: Rendu) = copy(rendus = SorteIgor.entries.associateWith { if (it == s) r else rendu(it) })
    fun avecDetour(min: Int) = copy(detourStationMin = if (min in DETOURS) min else 0)

    /** « niveau=normal;alertes=voix;…;soustitres=0;nuit=0;detour=0 ». */
    fun ecrit(): String = buildList {
        add("niveau=${niveau.mot}")
        for (s in SorteIgor.entries) add("${s.mot}=${rendu(s).mot}")
        add("soustitres=${if (sousTitres) 1 else 0}")
        add("nuit=${if (nuit) 1 else 0}")
        add("detour=$detourStationMin")
    }.joinToString(";")

    companion object {
        /** Les défauts du plan : alertes et conseils dits, bilans et maison écrits. */
        val DEFAUT_RENDUS = mapOf(SorteIgor.Alerte to Rendu.Voix, SorteIgor.Conseil to Rendu.Voix, SorteIgor.Bilan to Rendu.Ecrit, SorteIgor.Maison to Rendu.Ecrit)
        val DETOURS = listOf(0, 3, 5, 10)

        /** Le texte de [ecrit] ; tout champ illisible garde son défaut. */
        fun lit(texte: String?): ReglagesIgor {
            if (texte.isNullOrBlank()) return ReglagesIgor()
            val champs = texte.split(';').mapNotNull { c -> c.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() } }.toMap()
            var r = ReglagesIgor()
            NiveauIgor.entries.firstOrNull { it.mot == champs["niveau"] }?.let { r = r.copy(niveau = it) }
            for (s in SorteIgor.entries) Rendu.entries.firstOrNull { it.mot == champs[s.mot] }?.let { r = r.avec(s, it) }
            r = r.copy(sousTitres = champs["soustitres"] == "1", nuit = champs["nuit"] == "1")
            champs["detour"]?.toIntOrNull()?.let { r = r.avecDetour(it) }
            return r
        }
    }
}
