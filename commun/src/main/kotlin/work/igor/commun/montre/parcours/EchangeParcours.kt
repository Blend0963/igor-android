package work.igor.commun.montre.parcours

import work.igor.commun.explorer.PointGeo
import java.util.Locale

/**
 * Le passage d'un tracé d'Explorer à l'écran « Envoyer à la montre » de l'application (Explorer ne dépend pas de son
 * code) : un petit GPX écrit dans le cache privé de l'application, `parcours/`, dont seul le nom voyage.
 */
object EchangeParcours {
    const val ACTIVITE = "work.igor.telephone.montre.EnvoiParcoursActivity"
    const val EXTRA = "work.igor.telephone.montre.PARCOURS_INTERNE"
    const val DOSSIER = "parcours"
    /** Igor Connect, qui porte l'envoi : sans elle, pas de bouton. */
    const val PAQUET_CONNECT = "work.igor.connect"

    private val NOM = Regex("[a-z0-9-]{1,40}\\.gpx")

    fun nouveauNom(maintenant: Long): String = "explorer-$maintenant.gpx"

    fun nomValide(nom: String): Boolean = NOM.matches(nom)

    /** Un GPX d'un seul tracé, un segment par ligne (sans altitude : Explorer ne la garde pas). */
    fun gpx(nom: String, lignes: List<List<PointGeo>>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"Igor\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n<trk><name>")
        append(echappe(nom)).append("</name>\n")
        for (l in lignes) {
            append("<trkseg>\n")
            for (p in l) append(String.format(Locale.ROOT, "<trkpt lat=\"%.7f\" lon=\"%.7f\"/>\n", p.lat, p.lon))
            append("</trkseg>\n")
        }
        append("</trk>\n</gpx>\n")
    }

    private fun echappe(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
