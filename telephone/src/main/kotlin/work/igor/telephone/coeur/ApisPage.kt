package work.igor.telephone.coeur

import work.igor.theme.fondEcran
import work.igor.theme.verre
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.coeur.ApiIgor
import work.igor.commun.coeur.ClientApisIgor
import work.igor.telephone.IgorColors
import work.igor.telephone.READING

/*
 * « Les API d'Igor » (croquis 146) : d'un coup d'œil, quelles API sont réglées, ce que chacune allume, et le dernier
 * essai (une phrase fermée du site : jamais une clé ni une adresse). « Essayer » fait un essai gratuit de chacune
 * (6 par heure). Le téléphone administrateur seulement.
 */
@Composable
fun ApisPage(onRetour: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var apis by remember { mutableStateOf<List<ApiIgor>?>(null) }
    var erreur by remember { mutableStateOf<String?>(null) }
    var essai by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appelCoeur(ctx) { c -> ClientApisIgor(c.porte()).etat() }.fold({ apis = it }, { erreur = it.enMots() }) }
    BackHandler(onBack = onRetour)
    Box(Modifier.fillMaxSize().background(fondEcran()).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize().widthIn(max = READING).align(Alignment.TopCenter)) {
            EnteteCoeur("Les API d'Igor", onRetour)
            val l = apis
            Text(
                listOfNotNull(
                    l?.let { "${it.count { a -> a.present }} réglées sur ${it.size}" },
                    "les clés se saisissent dans les Réglages d'Igor du site, jamais ici",
                ).joinToString(" · "),
                style = txt.copy(color = IgorColors.sourd, fontSize = 13.sp), modifier = Modifier.padding(horizontal = 16.dp),
            )
            erreur?.let { Text(it, style = txt.copy(color = IgorColors.ambre, fontSize = 14.sp), modifier = Modifier.padding(16.dp)) }
            Bouton(if (essai) "Essai en cours…" else "Essayer chaque API", {
                essai = true
                scope.launch {
                    appelCoeur(ctx, delaiMs = 60_000) { c -> ClientApisIgor(c.porte()).essayer() }.fold({ apis = it; erreur = null }, { erreur = it.enMots() })
                    essai = false
                }
            }, Modifier.padding(16.dp).fillMaxWidth(), SorteBouton.PRINCIPAL, actif = !essai && l != null)
            if (l == null && erreur == null) Text("Lecture…", style = txt.copy(color = IgorColors.sourd), modifier = Modifier.padding(16.dp))
            if (l != null) LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(l.sortedWith(compareBy({ it.present }, { it.nom })), key = { it.id }) { a -> CarteApi(a) }
            }
        }
    }
}

@Composable
private fun CarteApi(a: ApiIgor) {
    val ok = a.present && a.essai?.ok != false
    val couleur = when {
        !a.present -> IgorColors.sourd
        a.essai?.ok == false -> IgorColors.ambre
        else -> IgorColors.vert
    }
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().verre(14.dp).padding(horizontal = 14.dp, vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(couleur))
            Text(a.nom, style = txt.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(start = 9.dp).weight(1f), maxLines = 1)
            Text(if (a.present) "réglée" else "absente", style = txt.copy(color = couleur, fontSize = 13.sp))
        }
        if (!a.present) Text(a.ou.titre, style = txt.copy(color = IgorColors.pale, fontSize = 13.sp))
        a.essai?.let { e ->
            Text(listOfNotNull("Essai : ${e.detail}", e.ms?.let { "$it ms" }).joinToString(" · "),
                style = txt.copy(color = if (e.ok == false) IgorColors.ambre else IgorColors.pale, fontSize = 13.sp))
        }
        if (a.fonctions.isNotEmpty()) Text(
            a.fonctions.joinToString(" · ") { (if (it.active && ok) "✓ " else "– ") + it.nom },
            style = txt.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.padding(top = 4.dp),
        )
    }
}
