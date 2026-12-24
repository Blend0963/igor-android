package work.igor.commun.ecran

import work.igor.commun.Board
import work.igor.commun.Card
import work.igor.commun.MusicCard
import work.igor.commun.NotificationsCard
import work.igor.commun.ProxmoxCard
import work.igor.commun.SecurityCard
import work.igor.commun.View
import work.igor.commun.home

/*
 * Les pages du téléphone (croquis 205) : ce que chaque vue du tableau de la maison devient dans la rangée d'onglets. Une
 * vue est reconnue par CE QU'ELLE CONTIENT, jamais par son nom : le propriétaire peut les renommer. Une vue que rien ne
 * reconnaît garde son nom et vient après les autres : aucune ne disparaît.
 */

/** Ce qu'une page montre ; [titre] : son nom sur le croquis (null : le nom que lui donne la maison). */
enum class RolePage(val titre: String?) {
    ACCUEIL("Accueil"), MAISON("Maison"), SON("Son"), SANTE("Santé"), SPORT("Sport"), AGENDA("Agenda"), NOTES("Notes"), BOURSE("Bourse"),
    BANQUE("Banque"), ACTUALITES("Actualités"), SECURITE("Sécurité"), NOTIFICATIONS("Notifications"), MACHINES("Machines"),
    MUSIQUE("Musique"), AUTRE(null);
}

object OngletsTelephone {
    /** L'ordre du croquis ; ce qui n'y est pas suit, dans l'ordre de la maison. */
    val ORDRE = listOf(
        RolePage.ACCUEIL, RolePage.MAISON, RolePage.SON, RolePage.SANTE, RolePage.AGENDA, RolePage.NOTES, RolePage.BOURSE, RolePage.BANQUE,
        RolePage.ACTUALITES, RolePage.SECURITE, RolePage.NOTIFICATIONS, RolePage.MACHINES, RolePage.SPORT, RolePage.AUTRE,
    )

    /** Hors de la rangée : on y va par « Tout », par une tuile ou par une carte. */
    val HORS_ONGLETS = setOf(RolePage.MUSIQUE)

    /** Toutes les cartes d'une vue, celles des grilles comprises. */
    fun cartes(v: View): List<Card> = v.columns.flatten().flatMap(::avecLesSiennes)
    private fun avecLesSiennes(c: Card): List<Card> = if (c is Card.Grid) c.cards.flatMap(::avecLesSiennes) else listOf(c)

    private fun roleDe(v: View, b: Board): RolePage {
        val c = cartes(v)
        return when {
            v.path == b.home()?.path -> RolePage.ACCUEIL
            c.any { it is SecurityCard } -> RolePage.SECURITE
            c.any { it is NotificationsCard } -> RolePage.NOTIFICATIONS
            c.any { it is ProxmoxCard } -> RolePage.MACHINES
            c.any { it is MusicCard } -> RolePage.MUSIQUE
            c.any { it is Card.Tiles } -> RolePage.MAISON
            else -> RolePage.AUTRE
        }
    }

    /** Le rôle de chaque vue montrée du tableau ; un rôle n'est donné qu'une fois (la première vue qui y a droit). */
    fun roles(b: Board): Map<String, RolePage> {
        val pris = mutableSetOf<RolePage>()
        return b.tabs.associate { v -> v.path to roleDe(v, b).let { r -> if (r == RolePage.AUTRE || pris.add(r)) r else RolePage.AUTRE } }
    }

    /** Range des pages dans l'ordre du croquis (l'ordre donné départage) ; celles hors de la rangée n'y sont pas. */
    fun <T> range(pages: List<T>, role: (T) -> RolePage): List<T> =
        pages.filter { role(it) !in HORS_ONGLETS }.withIndex().sortedWith(compareBy({ ORDRE.indexOf(role(it.value)) }, { it.index })).map { it.value }
}
