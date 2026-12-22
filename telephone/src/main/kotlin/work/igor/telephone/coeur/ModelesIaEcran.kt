package work.igor.telephone.coeur

import work.igor.theme.defileSansCouper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.launch
import work.igor.commun.coeur.BriqueIa
import work.igor.commun.coeur.ClientModelesIa
import work.igor.commun.coeur.ModeIa
import work.igor.commun.coeur.ModelesIa
import work.igor.commun.coeur.OuIa
import work.igor.commun.coeur.RoleIa
import work.igor.telephone.IgorColors

/*
 * « Modèles d'IA » (lot 2, point 2) : le bouton qui bascule tout, local ou en ligne par rôle, et les briques de vm-ia
 * (igor-pilote) avec leur voyant. Propriétaire seulement (le site refuse les autres : 403). Chaque écriture passe par
 * le verrou de l'application, s'il est mis. Rien n'est gardé ici : la page relit le site.
 */

data class ModelesIaEtat(val modeles: ModelesIa? = null, val probleme: String? = null, val dit: String? = null, val occupe: Boolean = false)

class ModelesIaActions(
    val onRetour: () -> Unit,
    val onMode: (ModeIa) -> Unit,
    val onRole: (RoleIa, OuIa) -> Unit,
    val onBrique: (BriqueIa, Boolean) -> Unit,
    val onActualiser: () -> Unit,
)

/** La couleur du voyant d'une brique : prête (vert), allumée sans réponse (ambre), arrêtée ou absente (sourd). */
internal fun voyant(b: BriqueIa): Color = when {
    b.installee && b.actif && b.repond -> IgorColors.vert
    b.installee && b.actif -> IgorColors.ambre
    else -> IgorColors.sourd
}

@Composable
fun ModelesIaVue(e: ModelesIaEtat, a: ModelesIaActions) {
    PageCoeur {
        EnteteCoeur("Modèles d'IA", a.onRetour) { BoutonPouce("Actualiser", a.onActualiser) }
        val m = e.modeles
        Column(Modifier.defileSansCouper().padding(bottom = 24.dp)) {
            Dit(e.dit)
            when {
                m == null && e.probleme != null -> Vide("Page indisponible", e.probleme)
                m == null -> Vide("Un instant", "Igor lit ses modèles.")
                else -> Contenu(m, e.occupe, a)
            }
        }
    }
}

@Composable
private fun Contenu(m: ModelesIa, occupe: Boolean, a: ModelesIaActions) {
    Section("Bouton général")
    Segments(ModeIa.entries.map { it.libelle }, ModeIa.entries.indexOf(m.mode), Modifier.padding(horizontal = 16.dp)) {
        if (!occupe) a.onMode(ModeIa.entries[it])
    }
    Text(
        when (m.mode) {
            ModeIa.LOCAL -> "Tout passe par les modèles de la maison (sauf le code, en ligne pour l'instant)."
            ModeIa.EN_LIGNE -> "Tout passe par Mistral, en ligne."
            ModeIa.SUR_MESURE -> "Chaque rôle suit son propre choix, ci-dessous."
        },
        style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
    )

    Section("Rôles")
    for (r in RoleIa.entries) Carte {
        Text(r.libelle, style = txt.copy(fontSize = 16.sp))
        Text(r.aide, style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
        if (m.mode == ModeIa.SUR_MESURE && r.localPermis) {
            Segments(OuIa.entries.map { it.libelle }, OuIa.entries.indexOf(m.effectif(r))) { if (!occupe) a.onRole(r, OuIa.entries[it]) }
        } else {
            // Le bouton général décide (ou le rôle n'a qu'un choix) : la place est seulement dite.
            Pastille(m.effectif(r).libelle, true)
        }
    }

    Section("vm-ia", droite = if (m.pilote) "${m.briques.count { it.actif && it.repond }} prête(s)" else null)
    val avis = m.avisPilote
    if (avis != null) {
        Carte(bord = IgorColors.ambre) {
            Text(avis, style = txt.copy(fontSize = 15.sp, color = IgorColors.ambre))
            Text("Les briques ne peuvent pas être lues ni commandées tant qu'igor-pilote ne répond pas.",
                style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 2.dp))
        }
    } else if (m.briques.isEmpty()) {
        Text("Aucune brique annoncée.", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(horizontal = 18.dp))
    } else for (b in m.briques) Carte {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(voyant(b)))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(b.libelle, style = txt.copy(fontSize = 15.sp))
                Text(b.etat, style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
            }
            if (b.installee) Pastille(if (b.actif) "Arrêter" else "Allumer", false) { if (!occupe) a.onBrique(b, !b.actif) }
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("La clé de vm-ia reste sur le cœur d'Igor ; l'application ne la voit jamais.",
        style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp))
}

@Composable
fun ModelesIaPage(activiteDonnee: FragmentActivity?, onRetour: () -> Unit) {
    val ctx = LocalContext.current
    val activity = activiteDonnee ?: remember(ctx) { ctx.activiteFragment() }
    val scope = rememberCoroutineScope()
    var e by remember { mutableStateOf(ModelesIaEtat()) }
    val gardien = rememberGardien()
    val refus: (String) -> Unit = { e = e.copy(dit = it) }

    fun lis() {
        scope.launch { appelCoeur(ctx) { ClientModelesIa(it.porte()).lit() }.fold({ e = e.copy(modeles = it, probleme = null) }, { e = e.copy(probleme = it.enMots()) }) }
    }
    LaunchedEffect(Unit) { lis() }

    fun ecrit(question: String, dit: String, appel: suspend (ClientModelesIa) -> ModelesIa) {
        if (activity == null) { refus(GardeRegle.SANS_ECRAN); return }
        gardien.protege(activity, question, refus) {
            e = e.copy(occupe = true)
            scope.launch {
                appelCoeur(ctx) { appel(ClientModelesIa(it.porte())) }
                    .fold({ e = e.copy(modeles = it, occupe = false, dit = dit) }, { e = e.copy(occupe = false, dit = it.enMots()) })
            }
        }
    }

    ModelesIaVue(e, ModelesIaActions(
        onRetour = onRetour,
        onMode = { m -> ecrit("Passer à « ${m.libelle} » ?", "${m.libelle}.") { it.change(mode = m) } },
        onRole = { r, o -> ecrit("${r.libelle} : ${o.libelle.lowercase()} ?", "${r.libelle} : ${o.libelle.lowercase()}.") { it.change(role = r to o) } },
        onBrique = { b, actif ->
            ecrit(if (actif) "Allumer « ${b.libelle} » ?" else "Arrêter « ${b.libelle} » ?", if (actif) "${b.libelle} allumée." else "${b.libelle} arrêtée.") { it.brique(b.nom, actif) }
        },
        onActualiser = { e = e.copy(dit = null); lis() },
    ))
    GardienHote(gardien, activity, refus)
}
