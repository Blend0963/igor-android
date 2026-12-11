package work.igor.commun.explorer

/** Les styles des thèmes Lagune et Ardoise, servis par igor-geo (porte du site, niveau « carte »). */
object StylesIgorGeo {
    /** « styles/lagune.json » : le chemin du style ; le thème doit être [ThemeCarte.styleIgorGeo]. */
    fun chemin(t: ThemeCarte): String {
        require(t.styleIgorGeo) { "Pas un style d'igor-geo : ${t.cle}" }
        return "styles/${t.cle}.json"
    }

    /** Les paramètres du style : t (jour ou nuit), p (police), b3 (bâtiments 3D, 0 ou 1). */
    fun parametres(clair: Boolean, police: PoliceCarte, b3: Boolean): Map<String, String> =
        mapOf("t" to if (clair) "jour" else "nuit", "p" to police.cle, "b3" to if (b3) "1" else "0")
}
