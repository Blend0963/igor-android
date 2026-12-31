package work.igor.telephone.page205.musique

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import work.igor.telephone.coeur.Champ
import work.igor.telephone.coeur.DeuxBoutons
import work.igor.telephone.coeur.Feuille
import work.igor.telephone.page205.Picto
import work.igor.telephone.page205.Tons
import work.igor.telephone.page205.Trait205
import work.igor.telephone.page205.Traits205
import work.igor.theme.AppuiIgor
import work.igor.voiture.ecrans.musique.ActionMusique
import work.igor.voiture.ecrans.musique.ReglesMenu
import work.igor.voiture.ecrans.musique.ReglesMusique
import work.igor.voiture.ecrans.musique.actionsDuMenu
import work.igor.voiture.ecrans.musique.agit
import work.igor.voiture.ecrans.musique.ajoute
import work.igor.voiture.ecrans.musique.aUnMenu
import work.igor.voiture.ecrans.musique.motDe
import work.igor.voiture.musique.ElementMusique

internal fun traitDe(a: ActionMusique): Trait205 = when (a) {
    ActionMusique.Apres -> Traits205.ensuite; ActionMusique.Mix -> Traits205.mix; ActionMusique.Playlist -> Traits205.plus; ActionMusique.Aimer -> Traits205.coeur
    ActionMusique.Artiste -> Traits205.note; ActionMusique.Retirer, ActionMusique.Supprimer -> Traits205.poubelle
}

/** Les trois points d'un titre ; absents quand son menu serait vide. */
@Composable
internal fun Points(g: Gestes, x: ElementMusique, couleur: androidx.compose.ui.graphics.Color = Tons.pale) { if (g.e.aUnMenu(x)) Nu(Traits205.points, "Autres actions : ${x.nom}", couleur = couleur) { g.e.menu.ouvre(x) } }

/** Le menu d'un titre (feuille du bas) : ses actions, puis le choix d'une playlist, puis le nom d'une nouvelle. */
@Composable
internal fun MenuTelephone(g: Gestes) {
    val e = g.e; val x = e.menu.element ?: return; val nom = e.menu.nom
    // Retenus ici : la feuille qui s'en va se redessine encore, le menu déjà fermé.
    val choix = e.menu.choix; val l = e.menu.playlists; val refus = e.menu.refus; val actions = e.actionsDuMenu
    Feuille({ e.menu.ferme() }) {
        Row(Modifier.fillMaxWidth().padding(bottom = 14.c), Arrangement.spacedBy(16.c), Alignment.CenterVertically) {
            Pochette(imageDe(g, x), traitDe(x.type), Modifier.size(58.c), 14.c, 24.c)
            Column(Modifier.weight(1f)) {
                Text(if (nom != null) "Nouvelle playlist" else if (choix) "Ajouter à une playlist" else x.nom, style = lettres(20f, CLAIR, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (choix) x.nom else x.artiste ?: ReglesMusique.genre(x.type), style = lettres(15.5f, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        when {
            nom != null -> {
                Champ(nom, { e.menu.nom = it.take(100) }, ReglesMenu.nomDuJour())
                DeuxBoutons("Annuler", { e.menu.nom = null }, "Créer", { g.fais { e.ajoute(it, null, nom) } })
            }
            choix -> {
                Ligne(Traits205.plus, "Nouvelle playlist") { e.menu.nom = "" }
                if (l == null) Text(refus ?: "Chargement", style = lettres(17f, if (refus != null) Tons.ambre else Tons.pale), modifier = Modifier.padding(vertical = 14.c))
                else l.forEach { p -> Ligne(Traits205.note, p.nom) { g.fais { e.ajoute(it, p) } } }
            }
            else -> actions.forEach { a ->
                val aime = a == ActionMusique.Aimer && e.gardee
                Ligne(if (aime) Traits205.coeurPlein else traitDe(a), e.motDe(a), violet = aime) { g.fais { e.agit(it, a, g.avantDeJouer) } }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun Ligne(t: Trait205, mot: String, violet: Boolean = false, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().height(58.c).clickable(null, AppuiIgor, role = Role.Button, onClick = onClick).padding(horizontal = 6.c), Arrangement.spacedBy(20.c), Alignment.CenterVertically) {
        Picto(t, if (violet) VIOLET else CLAIR, 25.c); Text(mot, style = lettres(18f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
