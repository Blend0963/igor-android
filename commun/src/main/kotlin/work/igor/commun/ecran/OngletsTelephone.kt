package work.igor.commun.ecran

import work.igor.commun.Board
import work.igor.commun.ButtonAction
import work.igor.commun.Card
import work.igor.commun.JournalCard
import work.igor.commun.MusicCard
import work.igor.commun.NewsCard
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
    BANQUE("Banque"), ACTUALITES("Actualités"), VOITURE("Voiture"), SECURITE("Sécurité"), NOTIFICATIONS("Notifications"), MACHINES("Machines"),
    MUSIQUE("Musique"), AUTRE(null);
}

object OngletsTelephone {
    /** L'ordre du croquis ; ce qui n'y est pas suit, dans l'ordre de la maison. */
    val ORDRE = listOf(
        RolePage.ACCUEIL, RolePage.MAISON, RolePage.SON, RolePage.SANTE, RolePage.AGENDA, RolePage.NOTES, RolePage.BOURSE, RolePage.BANQUE,
        RolePage.ACTUALITES, RolePage.VOITURE, RolePage.SECURITE, RolePage.NOTIFICATIONS, RolePage.MACHINES, RolePage.SPORT, RolePage.AUTRE,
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

    /**
     * Les vues dont le téléphone n'a pas besoin : elles ne portent que des raccourcis vers le site de la maison, des nouvelles
     * que la page Actualités donne déjà ([actualites] : elle est là), ou le journal d'Igor, que la page Notifications reprend.
     * Reconnues à ce qu'elles contiennent : une seule autre carte, ou un bouton qui commande la maison, et la vue reste.
     */
    fun superflues(b: Board, actualites: Boolean): Set<String> {
        val roles = roles(b)
        val notifications = roles.containsValue(RolePage.NOTIFICATIONS)
        return b.tabs.filter { v ->
            val c = cartes(v)
            roles[v.path] == RolePage.AUTRE && c.isNotEmpty() && c.all {
                when (it) {
                    is Card.Assist -> true
                    is Card.Buttons -> it.buttons.none { x -> x.action is ButtonAction.Service }
                    is NewsCard -> actualites
                    is JournalCard -> notifications
                    else -> false
                }
            }
        }.map { it.path }.toSet()
    }

    /** Le journal d'Igor des vues retirées, à montrer dans [v] (la page Notifications) ; elle en a déjà un : rien à ajouter. */
    fun avecJournal(v: View, b: Board, retirees: Set<String>): View {
        if (cartes(v).any { it is JournalCard }) return v
        val j = b.tabs.filter { it.path in retirees }.flatMap(::cartes).firstOrNull { it is JournalCard } ?: return v
        return v.copy(columns = v.columns + listOf(listOf(j)))
    }

    /** Range des pages dans l'ordre du croquis (l'ordre donné départage) ; celles hors de la rangée n'y sont pas. */
    fun <T> range(pages: List<T>, role: (T) -> RolePage): List<T> =
        pages.filter { role(it) !in HORS_ONGLETS }.withIndex().sortedWith(compareBy({ ORDRE.indexOf(role(it.value)) }, { it.index })).map { it.value }
}
