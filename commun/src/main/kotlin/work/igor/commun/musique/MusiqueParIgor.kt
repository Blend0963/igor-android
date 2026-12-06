package work.igor.commun.musique

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * « C'est quoi cette chanson ? » comprise par l'IA (conception du 6 décembre 2026, suite) : la liste fixe
 * ([DemandeMusique]) reste le chemin rapide, sans appel au modèle. Pour toute autre formulation, la phrase part à Igor ;
 * s'il comprend qu'il faut écouter, il appelle son outil `ecouter_musique` et la réponse de `/site/app/igor/ask` porte
 * une puce de sorte `musique` : l'appareil lance alors le même déroulé que la liste fixe. Le cœur n'écoute rien.
 *
 * Et « Ouvrir dans Deezer » : le numéro du morceau, rendu par le site après une reconnaissance réussie, revalidé ici
 * (chiffres seulement, 20 au plus) avant d'en faire une adresse ; rien ne s'ouvre sans un appui.
 */
object MusiqueParIgor {
    /** La sorte de la puce d'action qui demande l'écoute (`ActionChip.kind` côté site). */
    const val SORTE = "musique"

    const val OUVRIR_DEEZER = "Ouvrir dans Deezer"

    private val NUMERO = Regex("^[0-9]{1,20}$")

    /** Une des actions de la réponse est la puce `musique`. */
    fun demandee(actions: JsonArray?): Boolean =
        actions?.any { ((it as? JsonObject)?.get("kind") as? JsonPrimitive)?.takeIf { p -> p.isString }?.content == SORTE } == true

    /** Le numéro du morceau chez Deezer, s'il est bien formé ; sinon null. */
    fun numeroDeezer(n: String?): String? = n?.takeIf { NUMERO.matches(it) }

    /** L'adresse du morceau chez Deezer (l'application Deezer l'intercepte si elle est installée), ou null. */
    fun lienDeezer(n: String?): String? = numeroDeezer(n)?.let { "https://www.deezer.com/track/$it" }
}
