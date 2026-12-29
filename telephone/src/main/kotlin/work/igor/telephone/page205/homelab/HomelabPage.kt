package work.igor.telephone.page205.homelab

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import work.igor.commun.DnsCard
import work.igor.commun.NetMapCard
import work.igor.commun.View
import work.igor.commun.WifiCard
import work.igor.commun.WorldMapCard
import work.igor.commun.homelab.CibleLab
import work.igor.commun.homelab.DitsHomelab
import work.igor.commun.homelab.Homelab
import work.igor.commun.homelab.VueBlocs
import work.igor.commun.homelab.VueLab
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.page205.AutresCartes
import work.igor.telephone.page205.Carte
import work.igor.telephone.page205.ChampCreux
import work.igor.telephone.page205.LocalChemins
import work.igor.telephone.page205.LocalForme
import work.igor.telephone.page205.PageMachines
import work.igor.telephone.page205.PageObjet
import work.igor.telephone.page205.Rond
import work.igor.telephone.page205.Segments
import work.igor.telephone.page205.Tons
import work.igor.telephone.page205.Traits205
import work.igor.telephone.page205.mots
import work.igor.telephone.page205.u

/**
 * La page « Homelab » du téléphone du propriétaire (croquis 235 et 237) : le réseau en blocs, les machines, les conteneurs, le DNS et
 * les règles, avec leurs commandes. Sans homelab (un autre appareil, un cœur d'avant, une maison muette), c'est la page Machines
 * d'avant, telle quelle.
 */
@Composable
internal fun PageHomelab(vue: View, env: CardEnv, visible: Boolean) {
    val e = LocalHomelab.current ?: return PageMachines(vue, env, visible)
    LectureHomelab(e, visible)
    val h = e.h
    if (h == null) {
        if (e.ancien || e.souci != null) PageMachines(vue, env, visible)
        else PageObjet(null) { Text("Lecture du homelab", style = mots(25, Tons.pale), modifier = Modifier.padding(top = 20.u)) }
        return
    }
    if (visible && LocalOnBackPressedDispatcherOwner.current != null) BackHandler(e.question != null || e.cible != null || e.q != null) { if (e.question != null) e.question = null else if (e.cible != null) e.cible = null else e.q = null }
    val deplie = LocalForme.current.deplie; val reseau = e.onglet == OngletLab.RESEAU && e.q == null
    PageObjet(if (deplie && !reseau) null else ({ if (!deplie) Tete(e, visible); if (reseau) ObjetReseau(h, e, visible) })) {
        if (deplie) Tete(e, visible)
        e.souci?.let { Text(it, style = mots(23, Tons.ambre)) }
        val q = e.q
        when {
            q != null && e.onglet != OngletLab.DNS -> Trouves(h, q, e)
            e.onglet == OngletLab.RESEAU -> OngletReseau(h, e, env)
            e.onglet == OngletLab.MACHINES -> OngletMachines(h, e, env)
            e.onglet == OngletLab.CONTENEURS -> OngletConteneurs(h, e)
            e.onglet == OngletLab.DNS -> OngletDns(h, e, env)
            e.onglet == OngletLab.REGLES -> OngletRegles(h, e)
        }
        if (q == null) Ailleurs(vue, e.onglet)
        // Ce que montrait la page d'avant (Proxmox, Docker, les courbes) reste là, en entier.
        if (q == null && e.onglet == OngletLab.MACHINES) AutresCartes(vue, emptyList(), env)
    }
    if (visible) FicheHomelab(e)
}

/** Les onglets et la recherche. */
@Composable
internal fun Tete(e: EtatHomelab, visible: Boolean) = Column(Modifier.padding(top = 10.u, bottom = 14.u), verticalArrangement = Arrangement.spacedBy(14.u)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.u)) {
        OngletsLab(OngletLab.entries.map { it.titre }, e.onglet.ordinal, Modifier.weight(1f)) { e.change(OngletLab.entries[it]) }
        if (e.q == null) Rond(LOUPE, "Rechercher", 84, picto = 34) { e.cherche() } else Rond(Traits205.croix, "Fermer la recherche", 84, picto = 30) { e.q = null }
    }
    e.q?.let { q ->
        val doigt = remember { FocusRequester() }
        ChampCreux(q, if (e.onglet == OngletLab.DNS) "Domaine ou appareil" else "Machine, conteneur ou réseau", Modifier.focusRequester(doigt), onEntree = {}) { e.q = it.take(100) }
        // Seulement au toucher de la loupe, et sur la page regardée : jamais un clavier venu d'une page voisine.
        LaunchedEffect(e.saisie, visible) { if (e.saisie) { e.saisie = false; if (visible) runCatching { doigt.requestFocus() } } }
    }
}

/** Les blocs, et le choix de leur vue. */
@Composable
private fun ColumnScope.ObjetReseau(h: Homelab, e: EtatHomelab, visible: Boolean) {
    val serveurs = remember(h) { DitsHomelab.serveurs(h) }
    val serveur = e.serveur?.takeIf { s -> serveurs.any { it.first == s } } ?: serveurs.firstOrNull()?.first
    val vues = remember(h, serveur) { VueLab.entries.mapNotNull { v -> VueBlocs.de(h, v, if (v == VueLab.SERVEUR) serveur else null)?.let { v to it } } }
    val i = vues.indexOfFirst { it.first == e.vue }.coerceAtLeast(0)
    val v = vues.getOrNull(i) ?: return Carte { Text("OPNsense et Proxmox sont hors ligne.", style = mots(25, Tons.pale)) }
    if (v.first == VueLab.SERVEUR && serveurs.size > 1) { ChoixLab(serveurs.map { it.second }, serveurs.indexOfFirst { it.first == serveur }) { e.serveur = serveurs[it].first } }
    BlocsVue(v.second, e.cible?.bloc, visible) { e.cible = CibleLab.duBloc(it) }
    if (vues.size > 1) { Spacer(Modifier.height(10.u)); Segments(vues.map { it.first.titre }, i, hauteur = CIBLE) { e.vue = vues[it].first } }
}

/** Ce que la recherche trouve, tous onglets confondus. */
@Composable
private fun Trouves(h: Homelab, q: String, e: EtatHomelab) {
    if (q.isBlank()) return
    val l = remember(h, q) { DitsHomelab.cherche(h, q) }
    Carte { if (l.isEmpty()) Text("Aucun résultat", style = mots(25, Tons.pale)) else ListeLab(l, 20) { x, premiere -> LigneLab(x.nom, x.detail, premiere = premiere, onClick = { e.cible = x.cible }) } }
}

/** Les pages de la maison qui en disent plus : la carte du réseau, le Wi-Fi, le monde, le journal DNS. */
@Composable
private fun Ailleurs(vue: View, o: OngletLab) {
    val c = LocalChemins.current
    val l = when (o) {
        OngletLab.RESEAU, OngletLab.MACHINES -> listOfNotNull(c.vue(vue.path) { it is NetMapCard }?.let { "Carte du réseau" to it }, c.vue(vue.path) { it is WifiCard }?.let { "Wi-Fi" to it }, c.vue(vue.path) { it is WorldMapCard }?.let { "Monde" to it })
        OngletLab.DNS -> listOfNotNull(c.vue(vue.path) { it is DnsCard }?.let { "Journal DNS" to it })
        else -> emptyList()
    }
    if (l.isNotEmpty()) Carte("Voir aussi") { l.forEachIndexed { i, (n, f) -> LigneLab(n, premiere = i == 0, onClick = f, droite = { Text("›", style = mots(34, Tons.pale, FontWeight.Light)) }) } }
}
