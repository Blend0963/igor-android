package work.igor.telephone.page205

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import work.igor.commun.Board
import work.igor.commun.Freshness
import work.igor.commun.View
import work.igor.commun.ecran.OngletsTelephone
import work.igor.commun.ecran.RolePage
import work.igor.commun.home
import work.igor.telephone.BoardView
import work.igor.telephone.ExtraPage
import work.igor.telephone.LocalIcons
import work.igor.telephone.ONGLET_ACTUALITES
import work.igor.telephone.ONGLET_VOITURE
import work.igor.telephone.ONGLET_AGENDA
import work.igor.telephone.ONGLET_BOURSE
import work.igor.telephone.ONGLET_MAISON
import work.igor.telephone.ONGLET_NOTES
import work.igor.telephone.ONGLET_SANTE
import work.igor.telephone.ONGLET_SPORT
import work.igor.telephone.VueDuTableau
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.freshnessText

/*
 * ===== Les pages du téléphone dans le socle (croquis 205) =====
 * Ici, qui est quoi : les vues du tableau de la maison (reconnues par leur contenu, OngletsTelephone), les pages de
 * l'application (Santé, Agenda…), et les écrans à part (Météo, Réveil…) qu'ouvre « Tout ». Une page redessinée remplace la
 * vue de la maison qui a son rôle ; les autres passent telles quelles dans [PageExistante]. Le téléphone seulement : la
 * tablette, le mur et l'autoradio gardent BoardView.
 *
 * Convertir une page existante, sans toucher à ce fichier :
 * - une vue de la maison : une ligne dans [vuesDeLaMaison] (PagesMaison.kt) ou [vuesSuite] (PagesSuite.kt) ;
 * - une page de l'application : son [ExtraPage] (MainActivity) passe à `redessinee = true` et son contenu devient un [PageObjet] ;
 * - un écran à part (Météo, Rappels…) : un [PageSocle] `horsOnglets` dans `aPart`, et sa sortie ouvre sa clé.
 */

/** Une vue de la maison redessinée : la vue (ses cartes), ce que l'application sait faire, et si on la regarde. */
internal typealias VueRedessinee = @Composable (vue: View, env: CardEnv, visible: Boolean) -> Unit

/** Ce qu'une case de « Tout » ouvre hors des pages ; null : cet appareil n'y a pas droit, ou ne l'a pas. */
class SortiesTelephone(
    val explorer: (() -> Unit)? = null, val sport: (() -> Unit)? = null, val banque: (() -> Unit)? = null, val meteo: (() -> Unit)? = null, val reveil: (() -> Unit)? = null,
    val rappels: (() -> Unit)? = null, val fils: (() -> Unit)? = null, val memoire: (() -> Unit)? = null, val couts: (() -> Unit)? = null, val reglages: (() -> Unit)? = null,
    /** L'écran du code qui désarme l'alarme ; null : cet appareil n'y a pas droit. Pas une case de « Tout » : la page Sécurité l'ouvre. */
    val desarmer: (() -> Unit)? = null,
    /** La page Maison se modifie (croquis 249) ; null : cet appareil n'y a pas droit. */
    val disposition: PlaceDisposition? = null,
)

/** Le dessin de chaque rôle. */
internal fun traitDe(r: RolePage): Trait205 = when (r) {
    RolePage.ACCUEIL -> Traits205.maison
    RolePage.MAISON -> Traits205.lampe
    RolePage.SON -> Traits205.son
    RolePage.SANTE -> Traits205.coeur
    RolePage.SPORT -> Traits205.chrono
    RolePage.AGENDA -> Traits205.agenda
    RolePage.NOTES -> Traits205.notes
    RolePage.BOURSE -> Traits205.courbe
    RolePage.BANQUE -> Traits205.depenses
    RolePage.ACTUALITES -> Traits205.journal
    RolePage.VOITURE -> Traits205.voiture
    RolePage.SECURITE -> Traits205.bouclier
    RolePage.NOTIFICATIONS -> Traits205.cloche
    RolePage.MACHINES -> Traits205.serveur
    RolePage.MUSIQUE -> Traits205.note
    RolePage.AUTRE -> Traits205.grille
}

/** La lueur que le croquis donne à une page ; celles de la maison suivent leur première lampe ([LueurMaison]). */
internal fun lueurDe(r: RolePage) = when (r) {
    RolePage.SANTE, RolePage.SPORT -> androidx.compose.ui.graphics.Color(150, 58, 84)
    RolePage.AGENDA -> androidx.compose.ui.graphics.Color(66, 96, 130)
    RolePage.BOURSE, RolePage.BANQUE -> androidx.compose.ui.graphics.Color(58, 116, 84)
    RolePage.ACTUALITES, RolePage.VOITURE -> androidx.compose.ui.graphics.Color(70, 90, 130)
    RolePage.MACHINES -> androidx.compose.ui.graphics.Color(52, 110, 84)
    RolePage.MUSIQUE -> androidx.compose.ui.graphics.Color(120, 70, 150)
    else -> null
}

private val ROLES_APPLI = mapOf(
    ONGLET_SANTE to RolePage.SANTE, ONGLET_SPORT to RolePage.SPORT, ONGLET_AGENDA to RolePage.AGENDA, ONGLET_NOTES to RolePage.NOTES,
    ONGLET_BOURSE to RolePage.BOURSE, ONGLET_ACTUALITES to RolePage.ACTUALITES, ONGLET_VOITURE to RolePage.VOITURE, ONGLET_MAISON to RolePage.ACCUEIL,
)

/** Les pages et leur rôle, rangées comme sur le croquis ; celles hors de la rangée ensuite. [soeur] : une sous-vue ouverte. */
@Composable
internal fun pagesDuTelephone(board: Board?, courante: String, env: CardEnv, appli: List<ExtraPage>, lueurs: LueurMaison, aPart: List<PageSocle> = emptyList()): List<Pair<RolePage, PageSocle>> {
    val roles = remember(board) { board?.let(OngletsTelephone::roles).orEmpty() }
    val home = remember(board) { board?.home()?.path }
    val homelab = work.igor.telephone.page205.homelab.LocalHomelab.current?.h != null
    // Les vues qui ne font que doubler le reste n'ont plus d'onglet ; le journal d'Igor qu'elles portaient va dans Notifications.
    val retirees = remember(board, appli) { board?.let { OngletsTelephone.superflues(it, appli.any { e -> e.path == ONGLET_ACTUALITES }) }.orEmpty() }
    val vues = board?.tabs.orEmpty().filter { it.path !in retirees }.map { brute ->
        val v = if (roles[brute.path] == RolePage.NOTIFICATIONS) OngletsTelephone.avecJournal(brute, board!!, retirees) else brute
        val r = roles[v.path] ?: RolePage.AUTRE
        r to PageSocle(v.path, if (r == RolePage.MACHINES && homelab) "Homelab" else r.titre ?: v.title, traitDe(r), if (r == RolePage.SECURITE && alarmeArmee(v, env)) lueurs.urgence ?: androidx.compose.ui.graphics.Color(150, 40, 46) else lueurs.de(r), horsOnglets = r in OngletsTelephone.HORS_ONGLETS, titrePropre = r == RolePage.MUSIQUE && env.musique?.absente == false) { visible ->
            val neuve = vuesDeLaMaison(r) ?: vuesSuite(r)
            if (neuve != null) neuve(v, env, visible) else PageExistante { VueDuTableau(v, env, v.path == home) }
        }
    }
    val pages = appli.map { e -> val r = ROLES_APPLI[e.path] ?: RolePage.AUTRE; r to PageSocle(e.path, r.titre?.takeIf { e.path != ONGLET_MAISON } ?: e.title, traitDe(r), lueurs.de(r)) { v -> if (e.redessinee) e.content(v) else PageExistante { e.content(v) } } }
    // Le son n'est pas une vue de la maison : sa page est faite de ce que le site et les cartes en disent.
    val son = if (vues.none { it.first == RolePage.SON } && aDuSon(board, env)) listOf(RolePage.SON to PageSocle(PAGE_SON, "Son", traitDe(RolePage.SON), lueurs.de(RolePage.SON)) { v -> PageSon(env, v) }) else emptyList()
    val tout = vues + son + pages
    val rang = OngletsTelephone.range(tout) { it.first }
    return rang + tout.filter { it !in rang } + aPart.map { RolePage.AUTRE to it }
}

/** La page Son du téléphone, et son réveil. */
const val PAGE_SON = "igor:son"
const val PAGE_REVEIL = "igor:reveil"

private fun alarmeArmee(v: View, env: CardEnv): Boolean = v.cartes().filterIsInstance<work.igor.commun.SecurityCard>().any { work.igor.commun.securityLook(it, env.states).level in setOf(work.igor.commun.AlarmLevel.Armed, work.igor.commun.AlarmLevel.Alert) }

/** La lueur de chaque page : la couleur de la première lampe allumée pour celles de la maison ; [alerte] l'emporte partout. */
class LueurMaison(private val lampe: androidx.compose.ui.graphics.Color? = null, private val alerte: androidx.compose.ui.graphics.Color? = null) {
    fun de(r: RolePage) = alerte ?: when (r) { RolePage.ACCUEIL, RolePage.MAISON, RolePage.SON -> lampe; else -> lueurDe(r) }
    val urgence get() = alerte

    companion object {
        /** Lue dans les états, par la même règle que les lueurs d'avant ; la maison ne répond plus : rien ne luit. */
        fun lis(etats: Collection<work.igor.commun.EntityState>, enDirect: Boolean): LueurMaison {
            val haut = work.igor.commun.theme.LueursFond.maison(etats, enDirect).haut ?: return LueurMaison()
            val c = androidx.compose.ui.graphics.Color(haut.couleurs.first())
            return if (haut.vive) LueurMaison(alerte = c) else LueurMaison(lampe = c)
        }
    }
}

/**
 * Le téléphone entier. [board] : le tableau d'accueil (null : pas encore lu) ; [autre] : un autre tableau, ouvert depuis une
 * carte ([retour] ramène d'où l'on vient). [courante] : la page montrée. [aPart] : les écrans à part redessinés, hors de la rangée ;
 * leur case de « Tout » est leur sortie.
 */
@Composable
fun EcranTelephone(
    board: Board?, autre: Board?, courante: String, onPage: (String) -> Unit, retour: () -> Unit, env: CardEnv, fraicheur: Freshness, avis: String?,
    appli: List<ExtraPage>, sorties: SortiesTelephone, lueurs: LueurMaison, onDemander: () -> Unit, barreVisible: Boolean = true, retourActif: Boolean = true,
    onAccueil: (String) -> Unit = onPage, aPart: List<PageSocle> = emptyList(), dessus: (@Composable BoxScope.() -> Unit)? = null,
) = CompositionLocalProvider(LocalIcons provides (autre ?: board)?.icons.orEmpty()) {
    val pages = pagesDuTelephone(board, courante, env, appli, lueurs, aPart)
    fun cle(r: RolePage) = pages.firstOrNull { it.first == r }?.second?.cle
    val chemins = Chemins(sorties, pages.filter { it.first != RolePage.AUTRE }.associate { it.first to it.second.cle }, onAccueil, board)
    val barre = BarreSocle(cle(RolePage.ACCUEIL), cle(RolePage.MAISON), cle(RolePage.SON), onDemander)
    val tout = remember(pages, sorties) { casesDeTout(pages.filter { it.second !in aPart }, sorties, onAccueil) }
    // Une sous-vue du tableau (le schéma du réseau…), ou un autre tableau : seule, avec son retour.
    val sousVue: View? = if (autre == null) board?.view(courante)?.takeIf { v -> pages.none { it.second.cle == v.path } } else null
    val seule = when {
        autre != null && autre.estLaBanque() -> PageSocle(AUTRE_TABLEAU, "Banque", Traits205.depenses, lueurs.urgence ?: lueurDe(RolePage.BANQUE), horsOnglets = true, retour = retour) { PageBanque(autre, courante, onPage, env) }
        autre != null -> PageSocle(AUTRE_TABLEAU, autre.title, Traits205.grille, lueurs.urgence, horsOnglets = true, retour = retour) {
            PageExistante { BoardView(autre, courante, onPage, env, Freshness.Live, showTabs = autre.tabs.size > 1) }
        }
        sousVue != null -> PageSocle(sousVue.path, sousVue.title, Traits205.grille, lueurs.urgence, horsOnglets = true, retour = { onPage(cle(RolePage.ACCUEIL) ?: PAGE_TOUT) }) { PageExistante { VueDuTableau(sousVue, env, false) } }
        else -> null
    }
    val laquelle = when { seule != null -> seule.cle; courante == PAGE_TOUT || pages.any { it.second.cle == courante } -> courante; else -> pages.firstOrNull()?.second?.cle ?: PAGE_TOUT }
    CompositionLocalProvider(LocalChemins provides chemins) { Socle(
        pages.map { it.second } + listOfNotNull(seule), laquelle, { p -> if (autre != null) onAccueil(p) else onPage(p) }, barre, tout = tout, avis = avis ?: freshnessText(fraicheur),
        barreVisible = barreVisible, retourActif = retourActif, dessus = dessus,
    ) }
}

private const val AUTRE_TABLEAU = "igor:tableau"

/** Les cases de « Tout », dans l'ordre du croquis ; une page que le croquis ne montre pas vient juste avant les réglages. */
internal fun casesDeTout(pages: List<Pair<RolePage, PageSocle>>, s: SortiesTelephone, onPage: (String) -> Unit): List<CaseTout> {
    fun page(p: PageSocle) = CaseTout(p.titre, p.trait) { onPage(p.cle) }
    fun role(r: RolePage) = pages.firstOrNull { it.first == r }?.let { page(it.second) }
    fun sortie(nom: String, t: Trait205, f: (() -> Unit)?) = f?.let { CaseTout(nom, t, it) }
    return listOfNotNull(sortie("Explorer", Traits205.boussole, s.explorer), sortie("Igor Sport", Traits205.chrono, s.sport)) +
        listOf(RolePage.MAISON, RolePage.SON, RolePage.SANTE, RolePage.SPORT, RolePage.AGENDA, RolePage.NOTES, RolePage.BOURSE).mapNotNull(::role) +
        listOfNotNull(role(RolePage.BANQUE) ?: sortie("Banque", Traits205.depenses, s.banque)) +
        listOf(RolePage.ACTUALITES, RolePage.VOITURE, RolePage.SECURITE, RolePage.NOTIFICATIONS, RolePage.MACHINES, RolePage.MUSIQUE).mapNotNull(::role) +
        listOfNotNull(
            sortie("Météo", Traits205.nuage, s.meteo), sortie("Réveil", Traits205.reveil, s.reveil), sortie("Rappels", Traits205.cloche, s.rappels), sortie("Conversations", Traits205.bulle, s.fils),
            sortie("Mémoire", Traits205.couches, s.memoire), sortie("Coûts", Traits205.depenses, s.couts),
        ) + pages.filter { it.first == RolePage.AUTRE }.map { page(it.second) } + listOfNotNull(sortie("Réglages", Traits205.reglages, s.reglages))
}
