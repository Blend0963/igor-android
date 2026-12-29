package work.igor.telephone.page205.homelab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import work.igor.commun.homelab.CibleLab
import work.igor.commun.homelab.CompteDns
import work.igor.commun.homelab.DemandeLab
import work.igor.commun.homelab.DitsHomelab
import work.igor.commun.homelab.ElementLab
import work.igor.commun.homelab.EtatLab
import work.igor.commun.homelab.FicheLab
import work.igor.commun.homelab.Homelab
import work.igor.commun.homelab.TypeLab
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.page205.Carte
import work.igor.telephone.page205.GrosChiffre
import work.igor.telephone.page205.Ligne
import work.igor.telephone.page205.Segments
import work.igor.telephone.page205.Tons
import work.igor.telephone.page205.Traits205
import work.igor.telephone.page205.chiffres
import work.igor.telephone.page205.filetHaut
import work.igor.telephone.page205.mots
import work.igor.telephone.page205.u
import kotlin.math.roundToInt

/** Ce qui demande un regard, et ce qui vient d'être ajouté à la maison. */
@Composable
internal fun AVoir(h: Homelab, e: EtatHomelab) {
    val l = remember(h) { DitsHomelab.aVoir(h) }
    if (l.isNotEmpty()) Carte("À voir") {
        ListeLab(l, 6) { x, premiere ->
            Ligne(Traits205.alerte, x.titre, x.detail, couleur = Tons.ambre, premiere = premiere, onClick = x.cible?.let { c -> { e.cible = c } }) { x.valeur?.let { Text(it, style = chiffres(28, Tons.ambre), maxLines = 1) } }
            x.commande?.let { c -> BoutonLab(if (e.enCours == c.demande) "En cours" else c.nom, Modifier.padding(start = 76.u, bottom = 16.u), clair = c.clair, actif = e.enCours == null) { e.envoie(c.demande) } }
        }
    }
}

@Composable
internal fun OngletReseau(h: Homelab, e: EtatHomelab, env: CardEnv) {
    AVoir(h, e)
    e.trafic?.takeIf { it.ok }?.let { t -> FriseLab(t, e.instant, env.now().zone) { e.instant = it } }
    val x = h.schema?.echanges.orEmpty()
    if (x.isNotEmpty()) Carte("En ce moment") { ListeLab(x, 5) { l, premiere -> LigneLab("${l.de} vers ${l.vers}", l.sous, DitsHomelab.debit(l.debit), Tons.bleu, premiere) } }
}

private val GROUPES = listOf(TypeLab.HOTE to "Serveurs", TypeLab.VM to "Machines virtuelles", TypeLab.RESEAU to "Équipements réseau", TypeLab.APPAREIL to "Appareils")

@Composable
internal fun OngletMachines(h: Homelab, e: EtatHomelab, env: CardEnv) {
    AVoir(h, e)
    val mesures = h.elements.filter { it.type == TypeLab.HOTE && (it.cpu != null || it.memoire != null) }
    mesures.forEach { s ->
        Carte(onClick = { e.cible = CibleLab.Element(s.id) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.nom, style = mots(30, Tons.clair, FontWeight.Medium), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                FicheLab.ligne(h, s).takeIf { s.etat != EtatLab.MARCHE || s.id in h.nouveaux }?.let { Text(it.valeur, style = mots(24, couleur(it.ton)), modifier = Modifier.padding(end = 14.u)) }
                if (h.temperature != null && s.id == h.schema?.serveurs?.firstOrNull()?.id) Text("${h.temperature!!.roundToInt()} °C", style = chiffres(26, Tons.chiffre))
            }
            s.cpu?.let { JaugeLab("Processeur", (it / 100).toFloat(), DitsHomelab.pct(it)) }
            s.memoire?.let { JaugeLab("Mémoire", (it / 100).toFloat(), DitsHomelab.pct(it)) }
        }
    }
    h.proxmox.forEach { p ->
        Carte(if (h.proxmox.size > 1 && p.hote.isNotEmpty()) "Stockage de ${h.nomHote(p.hote)}" else "Stockage") {
            p.stockages.forEach { s -> val part = (s.utilise / s.total).toFloat(); JaugeLab(s.nom, part, "${DitsHomelab.octets(s.utilise)} sur ${DitsHomelab.octets(s.total)}", if (part >= .9f) Tons.ambre else Tons.bleu) }
            p.sauvegarde?.let { s ->
                val quand = s.quand?.let { DitsHomelab.quand(it, env.now().toInstant().toEpochMilli(), env.now().zone) }
                LigneLab("Dernière sauvegarde", if (s.ok == false) quand else null, if (s.ok == false) "En échec" else quand ?: "Réussie", if (s.ok == false) Tons.ambre else if (s.ok == true) Tons.vert else Tons.chiffre, p.stockages.isEmpty())
            }
        }
    }
    GROUPES.forEach { (t, titre) ->
        val l = remember(h, t) { h.elements.filter { it.type == t && it !in mesures }.sortedWith(compareBy({ it.id !in h.nouveaux }, { it.etat != EtatLab.ALERTE }, { it.etat != EtatLab.MARCHE }, { it.nom.lowercase() })) }
        if (l.isNotEmpty()) Carte(titre) { ListeLab(l) { x, premiere -> LigneMachine(h, x, premiere) { e.cible = CibleLab.Element(x.id) } } }
    }
    if (h.elements.isEmpty()) Carte { Text("Aucune machine", style = mots(25, Tons.pale)) }
}

@Composable
private fun LigneMachine(h: Homelab, x: ElementLab, premiere: Boolean, onClick: () -> Unit) {
    val l = FicheLab.ligne(h, x)
    LigneLab(x.nom, listOfNotNull(x.cpu?.takeIf { x.etat == EtatLab.MARCHE || x.etat == EtatLab.ALERTE }?.let { "Processeur ${DitsHomelab.pct(it)}" }, h.zone(x.zone)?.nom).joinToString(", "), if (x.type == TypeLab.VM || x.type == TypeLab.HOTE || l.valeur == "Nouveau") l.valeur else DitsHomelab.masculin(x.etat), couleur(l.ton), premiere, onClick)
}

@Composable
internal fun OngletConteneurs(h: Homelab, e: EtatHomelab) {
    if (h.conteneurs.isNullOrEmpty()) return Carte { Text(if (h.sources["docker"] == "injoignable") "Docker est hors ligne." else "Aucun conteneur", style = mots(25, Tons.pale)) }
    val maj = h.conteneurs!!.filter { it.majDispo }.map { it.id }
    Carte {
        Text(DitsHomelab.compteConteneurs(h), style = mots(28, Tons.clair, FontWeight.Medium))
        if (maj.isNotEmpty()) Row(Modifier.padding(top = 16.u), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Mises à jour", style = mots(25, Tons.clair)); Text("${maj.size} disponible" + if (maj.size > 1) "s" else "", style = mots(22, Tons.ambre)) }
            BoutonLab(if (e.enCours?.chemin == "maj") "En cours" else "Tout mettre à jour", actif = e.enCours == null) { e.envoie(DemandeLab.maj(maj)) }
        }
    }
    h.docker.filter { it.images != null || it.volumes != null || it.nettoyer != null }.forEach { d ->
        Carte("Espace de Docker, ${h.nomHote(d.hote)}") {
            d.images?.let { LigneLab("Images", valeur = DitsHomelab.octets(it)) }; d.volumes?.let { LigneLab("Volumes", valeur = DitsHomelab.octets(it), premiere = d.images == null) }
            d.nettoyer?.let { a -> Spacer(Modifier.height(10.u)); BoutonLab("Supprimer les images inutilisées", Modifier.fillMaxWidth(), actif = e.enCours == null) { e.envoie(DemandeLab.action(a)) } }
        }
    }
    if (h.piles.isNotEmpty()) Carte("Piles") { ListeLab(h.piles, 6) { p, premiere -> LigneLab(p.nom, h.nomHote(p.hote), premiere = premiere, onClick = { e.cible = CibleLab.Pile(p.nom, p.hote) }) } }
    ChoixLab(DitsHomelab.Filtre.entries.map { it.titre }, e.filtre.ordinal) { e.filtre = DitsHomelab.Filtre.entries[it] }
    val l = remember(h, e.filtre) { DitsHomelab.conteneurs(h, e.filtre) }
    l.forEach { (hote, cs) -> Carte(hote) { ListeLab(cs, 20) { c, premiere -> val f = FicheLab.ligne(c); LigneLab(c.nom, c.pile, if (c.id in h.nouveaux) "Nouveau" else f.valeur, if (c.id in h.nouveaux) Tons.ambre else couleur(f.ton), premiere, { e.cible = CibleLab.Conteneur(c.id) }) } } }
    if (l.isEmpty()) Carte { Text("Aucun conteneur", style = mots(25, Tons.pale)) }
}

@Composable
internal fun OngletDns(h: Homelab, e: EtatHomelab, env: CardEnv) {
    val d = e.dns; val cherche = e.q != null; val maintenant = env.now().toInstant().toEpochMilli(); val zone = env.now().zone
    if (!cherche) {
        // Les totaux de la maison entière : jamais ceux d'une liste filtrée.
        val d = e.resumeDns; val t = d?.total
        if (d != null && t != null && t > 0 && d.bloquees != null) Carte("Requêtes bloquées") { GrosChiffre("${(100.0 * d.bloquees!! / t).roundToInt()}", "%", "${DitsHomelab.entier(d.bloquees!!)} sur ${DitsHomelab.entier(t)}" + (d.depuis?.let { ", depuis " + DitsHomelab.heure(it, maintenant, zone) } ?: "")) }
        h.dns?.let { r ->
            val pause = r.pauseJusqua?.takeIf { it > maintenant }; val l = listOfNotNull(r.protection) + r.reglages
            if (l.isNotEmpty() || r.pausePossible) Carte("AdGuard") {
                l.forEachIndexed { i, a -> BasculeLab(a, i == 0, e.enCours == null, if (i == 0 && pause != null) "Suspendue jusqu'à ${DitsHomelab.heure(pause, maintenant, zone)}" else null) { v -> e.envoie(DemandeLab.action(a, v)) } }
                if (r.pausePossible) Row(Modifier.padding(top = 14.u), horizontalArrangement = Arrangement.spacedBy(14.u)) {
                    if (pause != null) BoutonLab("Reprendre", Modifier.weight(1f), clair = true, actif = e.enCours == null) { e.envoie(DemandeLab.pause(0)) }
                    else { BoutonLab("Suspendre 5 min", Modifier.weight(1f), actif = e.enCours == null) { e.envoie(DemandeLab.pause(5)) }; BoutonLab("Suspendre 30 min", Modifier.weight(1f), actif = e.enCours == null) { e.envoie(DemandeLab.pause(30)) } }
                }
            }
        }
        if (d != null && d.clients.isNotEmpty()) Carte("Appareils") { val maxi = d.clients.maxOf { it.total }; ListeLab(d.clients, 6) { c, _ -> BarreDns(c, maxi) } }
        if (d != null && d.domaines.isNotEmpty()) Carte("Domaines bloqués") { val maxi = d.domaines.maxOf { it.total }; ListeLab(d.domaines, 6) { c, _ -> BarreDns(c, maxi) } }
    }
    Segments(listOf("Toutes", "Bloquées"), if (e.bloquees) 1 else 0, hauteur = CIBLE) { e.bloquees = it == 1 }
    Carte("Dernières requêtes") {
        if (d == null || d.requetes.isEmpty()) Text(if (d == null) "Lecture du journal" else if (d.etat != "ok") "AdGuard est hors ligne." else "Aucune requête", style = mots(25, Tons.pale))
        else key(e.bloquees, e.q) { ListeLab(d.requetes, 15) { r, premiere ->
            Row(Modifier.fillMaxWidth().filetHaut(!premiere).heightIn(min = 96.u).padding(vertical = 8.u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.u)) {
                Column(Modifier.weight(1f)) {
                    Text(r.domaine, style = mots(25, Tons.clair, FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(r.a?.let { DitsHomelab.heure(it, maintenant, zone) }, r.client.ifEmpty { null }).joinToString(", "), style = mots(21, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (r.bloquee) Text("Bloquée", style = mots(21, Tons.orange))
                }
                BoutonLab(if (r.bloquee) "Autoriser" else "Bloquer", actif = e.enCours == null) { e.envoie(DemandeLab.domaine(r.domaine, r.bloquee)) }
            }
        } }
    }
}

/** Un nom et sa barre : la part bloquée en rouge. */
@Composable
private fun BarreDns(c: CompteDns, maxi: Int) = Column(Modifier.fillMaxWidth().padding(vertical = 10.u)) {
    Row { Text(c.nom, style = mots(24, Tons.clair), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis); Text(DitsHomelab.entier(c.total), style = chiffres(23, Tons.chiffre)) }
    val part = c.total.toFloat() / maxi.coerceAtLeast(1); val rouge = if (c.total > 0) (c.bloquees.toFloat() / c.total).coerceIn(0f, 1f) else 0f
    Box(Modifier.padding(top = 8.u).fillMaxWidth().height(9.u).clip(RoundedCornerShape(5.u)).background(Color(0xFF171717))) {
        Row(Modifier.fillMaxHeight().fillMaxWidth(part.coerceIn(.01f, 1f)).clip(RoundedCornerShape(5.u))) {
            if (rouge < 1f) Box(Modifier.fillMaxHeight().weight(1f - rouge).background(Tons.bleu)); if (rouge > 0f) Box(Modifier.fillMaxHeight().weight(rouge).background(Tons.orange))
        }
    }
}
