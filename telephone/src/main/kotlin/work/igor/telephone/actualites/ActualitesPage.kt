package work.igor.telephone.actualites

import work.igor.theme.defileSansCouper
import work.igor.theme.verre
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import work.igor.theme.defileEnLigne
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.actualites.ClientActualites
import work.igor.commun.actualites.ThemeActualites
import work.igor.commun.bourse.QuandActu
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.EnteteCoeur
import work.igor.telephone.coeur.PageCoeur
import work.igor.telephone.coeur.appelCoeur
import work.igor.telephone.coeur.enMots
import work.igor.telephone.coeur.txt
import java.time.ZoneId

/*
 * L'onglet « Actualités » de l'application (16 décembre 2026 : à côté de la Bourse, deux onglets distincts) : les
 * sources générales réglées dans Igor (par défaut l'AFP, France Info, L'Équipe), un choix par source en tête, les titres
 * avec leur source et leur heure ; toucher un titre l'ouvre dans le navigateur. Relu à chaque ouverture de l'onglet.
 */

private sealed interface Etat {
    data object Chargement : Etat
    data class Erreur(val raison: String) : Etat
    data class Pret(val themes: List<ThemeActualites>) : Etat
}

@Composable
fun ActualitesPage(onRetour: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var etat by remember { mutableStateOf<Etat>(Etat.Chargement) }
    var choisi by remember { mutableStateOf<String?>(null) }

    suspend fun relis() {
        appelCoeur(ctx) { c -> ClientActualites(c.porte()).themes() }.fold(
            { t -> etat = Etat.Pret(t); if (t.none { it.id == choisi }) choisi = t.firstOrNull()?.id },
            { etat = Etat.Erreur(it.enMots()) },
        )
    }
    LaunchedEffect(Unit) { relis() }

    if (work.igor.telephone.page205.dansLeSocle) {
        val e = etat
        val texte by work.igor.telephone.coeur.LectureVoix.texte.collectAsState()
        var dit by remember { mutableStateOf<String?>(null) }
        work.igor.telephone.page205.PageActualites(
            work.igor.telephone.page205.EtatPageActualites((e as? Etat.Pret)?.themes, choisi, (e as? Etat.Erreur)?.raison, texte != null, dit),
            work.igor.telephone.page205.GestesActualites(
                onTheme = { choisi = it }, onOuvrir = { l -> runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(l)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                onLire = { t -> dit = null; if (texte != null) work.igor.telephone.coeur.LectureVoix.arrete() else work.igor.telephone.coeur.LectureVoix.bascule(ctx, t) { dit = it } },
                onReessayer = { scope.launch { etat = Etat.Chargement; relis() } },
            ), System.currentTimeMillis(), ZoneId.systemDefault(),
        )
        return
    }
    PageCoeur {
        EnteteCoeur("Actualités", onRetour)
        when (val e = etat) {
            Etat.Chargement -> Text("Lecture des titres…", style = txt.copy(color = IgorColors.pale), modifier = Modifier.padding(18.dp))
            is Etat.Erreur -> Column(Modifier.padding(18.dp)) {
                Text(e.raison, style = txt.copy(color = IgorColors.pale))
                Bouton("Réessayer", { scope.launch { etat = Etat.Chargement; relis() } }, Modifier.padding(top = 12.dp))
            }
            is Etat.Pret -> Column(Modifier.fillMaxSize().defileSansCouper().padding(horizontal = 16.dp).padding(bottom = 30.dp)) {
                if (e.themes.isEmpty()) Text("Aucune source d'actualités n'est réglée dans Igor.", style = txt.copy(color = IgorColors.pale), modifier = Modifier.padding(top = 12.dp))
                Row(Modifier.fillMaxWidth().defileEnLigne().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    e.themes.forEach { t ->
                        val oui = t.id == choisi
                        Text(t.nom, style = txt.copy(fontSize = 13.sp, color = if (oui) IgorColors.fond else IgorColors.pale, fontWeight = if (oui) FontWeight.Medium else FontWeight.Normal),
                            maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (oui) IgorColors.texte else IgorColors.carte)
                                .clickable(role = Role.Tab) { choisi = t.id }.padding(horizontal = 14.dp, vertical = 7.dp))
                    }
                }
                val maintenant = System.currentTimeMillis()
                val zone = ZoneId.systemDefault()
                e.themes.firstOrNull { it.id == choisi }?.titres?.forEach { a ->
                    val lien = a.lien
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).verre(12.dp)
                        .then(if (lien != null) Modifier.clickable(role = Role.Button) {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lien)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        } else Modifier).padding(12.dp)) {
                        Text(a.titre, style = txt.copy(fontSize = 15.sp))
                        val sous = listOfNotNull(a.source.takeIf { it.isNotEmpty() }, QuandActu.texte(a.quand, maintenant, zone)).joinToString(" · ")
                        if (sous.isNotEmpty()) Text(sous, style = txt.copy(fontSize = 12.sp, color = IgorColors.pale))
                    }
                }
            }
        }
    }
}
