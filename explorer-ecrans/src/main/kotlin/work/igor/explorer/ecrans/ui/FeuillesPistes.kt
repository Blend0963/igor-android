package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.DepartPistes
import work.igor.commun.explorer.DepartsPistes
import work.igor.commun.explorer.Piste
import work.igor.commun.explorer.Pistes
import work.igor.commun.explorer.StationSki
import work.igor.commun.explorer.StationsSki
import work.igor.commun.explorer.TriPistes
import work.igor.explorer.ecrans.etat.DessinSport
import work.igor.explorer.ecrans.etat.EtatStationsSki
import work.igor.explorer.ecrans.sport.*
import work.igor.theme.ListeSansCouper

/* Croquis 189, planche B : les pistes qui partent du même endroit, et la liste de toutes les pistes d'une station. */

@Composable
private fun FeuilleSport(onFerme: () -> Unit, hauteurMax: Dp, modifier: Modifier, hauteurMin: Dp = 0.dp, titre: String, sous: String, pied: (@Composable () -> Unit)? = null, contenu: @Composable () -> Unit) =
    Feuille(onFerme = onFerme, hauteurMax = hauteurMax, modifier = modifier, pied = pied, fond = FOND_FEUILLE, filet = Color.Transparent, hauteurMin = hauteurMin,
        marge = 20.dp, surPoignee = 10.dp, sousPoignee = 12.dp, rayon = 30.dp, ombre = 0.5f, ombreHaut = 24.dp, ombreFlou = 50.dp) {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                TitreSport(titre, TenueSport.texte, 30.sp, Modifier.padding(end = 34.dp), lignes = 1, espace = 0.012.em)
                if (sous.isNotEmpty()) Courant(sous, TenueSport.pale, 13.sp, Modifier.padding(top = 5.dp, end = 34.dp), lignes = 1)
                contenu()
            }
            Croix(Modifier.align(Alignment.TopEnd).offset(x = 11.dp, y = (-14).dp), onFerme)
        }
    }

/** « 3 pistes partent d'ici » : une par ligne ; les autres pâlissent sur la carte. Une ligne touchée ouvre sa fiche. */
@Composable
internal fun FeuilleDepartPistes(d: DepartPistes, s: EtatStationsSki, hauteurMax: Dp, modifier: Modifier, onPiste: (Piste) -> Unit) {
    val z by s.altitudes.collectAsState(); val domaine by s.domaine.collectAsState()
    val lieu = remember(d, z, domaine) { DepartsPistes.lieu(d, domaine.orEmpty(), z) }
    FeuilleSport({ s.fermeFeuille() }, hauteurMax, modifier, titre = "${d.pistes.size} pistes partent d'ici", sous = lieu) {
        Column(Modifier.padding(top = 14.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            for (p in d.pistes) LignePiste(p, DepartsPistes.detail(p, z[p.id], pente = false)) { onPiste(p) }
        }
    }
}

/** « Les pistes » : toutes celles de la station, à trier par longueur, pente ou nom, et par couleur. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeuilleListePistes(st: StationSki, s: EtatStationsSki, hauteurMax: Dp, modifier: Modifier, onPiste: (Piste) -> Unit) {
    val z by s.altitudes.collectAsState(); val domaine by s.domaine.collectAsState()
    val couleurs by s.couleurs.collectAsState(); val tri by s.tri.collectAsState()
    val lignes = remember(domaine, couleurs, tri, z) { DepartsPistes.trie(DepartsPistes.pistes(domaine.orEmpty(), couleurs), tri, z) }
    val defile = androidx.compose.foundation.lazy.rememberLazyListState()
    FeuilleSport({ s.fermeFeuille() }, hauteurMax, modifier, hauteurMin = hauteurMax, titre = "Les pistes",
        sous = st.nom + " · " + StationsSki.resume(domaine.orEmpty(), couleurs).substringBefore(" · "),
        // Une station en a parfois plus de cent : seules les lignes à l'écran sont dessinées. L'en-tête ne défile pas.
        pied = {
            ListeSansCouper(Modifier.fillMaxWidth().height((hauteurMax - EN_TETE).coerceAtLeast(150.dp)), defile, Arrangement.spacedBy(9.dp)) {
                items(lignes, key = { it.id }) { p -> LignePiste(p, DepartsPistes.detail(p, z[p.id], pente = true)) { onPiste(p) } }
            }
        }) {
        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { PucesDuDomaine(s) }
        TriEnCreux(TriPistes.entries.map { it.nom }, tri.ordinal, Modifier.padding(top = 14.dp)) { s.tri.value = TriPistes.entries[it] }
    }
}

/** Ce que prennent la poignée, le titre, deux rangs de couleurs, le tri et les marges, au-dessus de la liste. */
private val EN_TETE = 256.dp

@Composable
private fun LignePiste(p: Piste, detail: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp).reliefSport(20.dp, doux = true).clickable(role = Role.Button, onClick = onClick).padding(start = 12.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        PastilleDepart(p.niveau, Modifier.size(38.dp))
        Column(Modifier.padding(start = 12.dp, end = 8.dp).weight(1f)) {
            TitreSport(Pistes.titre(p), TenueSport.texte, 17.sp, lignes = 1, espace = 0.03.em)
            Courant(detail, TenueSport.pale, 13.sp, Modifier.padding(top = 1.dp), lignes = 1)
        }
        Chiffre("${DessinSport.km1(DepartsPistes.longueurM(p) / 1000)} km", 16.sp, TenueSport.texte, poids = FontWeight.Medium)
    }
}

/** La pastille du départ, exactement celle de la carte. */
@Composable
private fun PastilleDepart(n: Piste.Niveau, modifier: Modifier) {
    val densite = LocalDensity.current.density
    val image = remember(n, densite) { EpinglesSport.image(DepartsPistes.image(listOf(n)), densite)?.asImageBitmap() } ?: return
    Box(modifier, contentAlignment = Alignment.Center) { Image(image, null, Modifier.size(32.dp)) }
}

/** Des choix côte à côte dans un creux ; le choisi en relief, écrit en orange (croquis 189). */
@Composable
internal fun TriEnCreux(noms: List<String>, choisi: Int, modifier: Modifier = Modifier, onChoix: (Int) -> Unit) =
    Row(modifier.fillMaxWidth().creuxSport(20.dp).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        noms.forEachIndexed { i, n ->
            val oui = i == choisi
            Box(Modifier.weight(1f).height(34.dp).then(if (oui) Modifier.reliefSport(16.dp, doux = true) else Modifier).clickable(role = Role.Tab) { onChoix(i) }.semantics { selected = oui }, contentAlignment = Alignment.Center) {
                TitreSport(n, if (oui) TenueSport.orangeClair else TenueSport.pale, 13.sp, lignes = 1, espace = 0.05.em)
            }
        }
    }
