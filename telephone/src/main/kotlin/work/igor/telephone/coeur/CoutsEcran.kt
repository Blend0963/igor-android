package work.igor.telephone.coeur

import work.igor.theme.defileSansCouper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.coeur.ClientCouts
import work.igor.commun.coeur.CoutsMois
import work.igor.commun.coeur.Euros
import work.igor.commun.coeur.Portes
import work.igor.commun.coeur.Sortes
import work.igor.commun.coeur.Tarif
import work.igor.telephone.IgorColors
import java.time.YearMonth
import java.time.ZoneId

/* Les coûts, version téléphone (croquis 71, écrans 27 à 30), en euros. */

class CoutsActions(
    val onRetour: () -> Unit = {},
    val onMois: (String) -> Unit = {},
    val onVue: (VueCouts) -> Unit = {},
    val onAlerte: (String?) -> Unit = {},
    val onEnregistrerAlerte: (Boolean) -> Unit = {},
    val onTarifs: () -> Unit = {},
    val onFermerTarifs: () -> Unit = {},
    val onTarif: (Int, Tarif) -> Unit = { _, _ -> },
    val onEnregistrerTarifs: () -> Unit = {},
    val onActualiser: () -> Unit = {},
)

@Composable
fun CoutsVue(e: CoutsEtat, a: CoutsActions, maintenant: Long, zone: ZoneId, onglets: @Composable () -> Unit = {}) {
    // Le téléphone (croquis 205) : la page du socle, les mêmes feuilles.
    val socle = work.igor.telephone.page205.dansLeSocle
    Box(Modifier.fillMaxSize()) {
        if (socle) work.igor.telephone.page205.PageCouts(e, a, maintenant, zone) else PageCoeur {
            EnteteCoeur("Coûts", a.onRetour) {
                Text("Tarifs", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.clickable(role = Role.Button, onClick = a.onTarifs).padding(8.dp))
            }
            onglets()
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("‹", style = txt.copy(fontSize = 24.sp), modifier = Modifier.semantics { contentDescription = "Mois précédent" }
                    .clickable(role = Role.Button) { a.onMois(Mois.precedent(e.mois)) }.padding(horizontal = 14.dp))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                    Text(Mois.titre(e.mois), style = txt.copy(fontSize = 17.sp))
                    if (!e.peutAvancer(maintenant, zone)) Text("  en cours", style = txt.copy(fontSize = 12.sp, color = IgorColors.ambre))
                }
                val avance = e.peutAvancer(maintenant, zone)
                Text("›", style = txt.copy(fontSize = 24.sp, color = if (avance) IgorColors.texte else IgorColors.trait), modifier = Modifier.semantics { contentDescription = "Mois suivant" }
                    .clickable(enabled = avance, role = Role.Button) { a.onMois(Mois.suivant(e.mois)) }.padding(horizontal = 14.dp))
            }
            Dit(e.dit)
            val d = e.donnees
            Column(Modifier.weight(1f).defileSansCouper()) {
                when {
                    d == null && e.probleme != null -> Column(Modifier.padding(16.dp)) {
                        Text(e.probleme, style = txt.copy(color = IgorColors.ambre))
                        Bouton("Réessayer", a.onActualiser, Modifier.padding(top = 12.dp))
                    }
                    d == null -> Text("Lecture…", style = txt.copy(color = IgorColors.sourd), modifier = Modifier.padding(18.dp))
                    else -> Mois(d, e, a, maintenant, zone)
                }
            }
        }
        if (e.alerte != null) Feuille({ a.onAlerte(null) }) {
            TitreFeuille("Alerte du mois", "Un message à vos téléphones quand le mois dépasse ce montant. Rien n'est coupé.")
            Spacer(Modifier.height(10.dp))
            Champ(e.alerte, { a.onAlerte(it.take(10)) }, "10", clavier = KeyboardType.Decimal)
            Text("en euros", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 4.dp))
            DeuxBoutons("Pas d'alerte", { a.onEnregistrerAlerte(false) }, "Enregistrer", { a.onEnregistrerAlerte(true) },
                droiteActif = e.alerte.replace(',', '.').toDoubleOrNull()?.let { it >= 0 } == true && !e.occupe)
        }
        e.tarifs?.let { tarifs ->
            Feuille(a.onFermerTarifs) {
                TitreFeuille("Tarifs", "En euros par million de jetons, envoyés et reçus. Le modèle local ne coûte rien.")
                Spacer(Modifier.height(8.dp))
                tarifs.forEachIndexed { i, t ->
                    Text(t.modele, style = txt.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(top = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("envoyés", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
                        Champ(nombreTexte(t.entree), { v -> v.replace(',', '.').toDoubleOrNull()?.let { a.onTarif(i, t.copy(entree = it)) } }, "0", Modifier.weight(1f), clavier = KeyboardType.Decimal)
                        Text("reçus", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
                        Champ(nombreTexte(t.sortie), { v -> v.replace(',', '.').toDoubleOrNull()?.let { a.onTarif(i, t.copy(sortie = it)) } }, "0", Modifier.weight(1f), clavier = KeyboardType.Decimal)
                    }
                }
                if (tarifs.isEmpty()) Text("Aucun tarif lu.", style = txt.copy(color = IgorColors.sourd))
                DeuxBoutons("Fermer", a.onFermerTarifs, "Enregistrer", a.onEnregistrerTarifs, droiteActif = tarifs.isNotEmpty() && !e.occupe)
            }
        }
    }
}

private fun nombreTexte(d: Double): String = if (d == Math.floor(d)) d.toLong().toString() else d.toString().replace('.', ',')

@Composable
private fun Mois(d: CoutsMois, e: CoutsEtat, a: CoutsActions, maintenant: Long, zone: ZoneId) {
    Carte {
        Text(if (Mois.projection(d, maintenant, zone) != null) "Du 1er à aujourd'hui" else "Le mois entier", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
        Text("≈ " + Euros.texte(d.total).removePrefix("≈ "), style = txt.copy(fontSize = 32.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(top = 2.dp))
        Mois.projection(d, maintenant, zone)?.let { Text("à ce rythme ≈ ${Euros.texte(it).removePrefix("≈ ")} à la fin du mois", style = txt.copy(fontSize = 12.sp, color = IgorColors.pale)) }
        Text(d.alerte?.let { "Alerte à ${Euros.texte(it)} · changer" } ?: "Pas d'alerte · en mettre une",
            style = txt.copy(fontSize = 12.sp, color = if (d.alerte.let { it != null && d.total >= it }) IgorColors.ambre else IgorColors.pale),
            modifier = Modifier.padding(top = 8.dp).clickable(role = Role.Button) { a.onAlerte(d.alerte?.let(::nombreTexte) ?: "") }.padding(vertical = 4.dp))
    }
    if (d.parJour.isNotEmpty()) Carte {
        Text("Coût par jour", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
        Barres(d)
    }
    Spacer(Modifier.height(8.dp))
    Segments(VueCouts.entries.map { it.titre }, e.vue.ordinal) { a.onVue(VueCouts.entries[it]) }
    Carte {
        val lignes: List<Triple<String, String, Double>> = when (e.vue) {
            VueCouts.PORTE -> d.parPorte.sortedByDescending { it.eur }.map { Triple(Portes.nom(it.porte).let { n -> if (n == "Ailleurs") it.porte else n }, "", it.eur) }
            VueCouts.SORTE -> d.parSorte.sortedByDescending { it.eur }.map { Triple(Sortes.nom(it.sorte), "", it.eur) }
            VueCouts.MODELE -> d.parModele.sortedByDescending { it.eur }.map { Triple(it.modele, jetons(it.jetonsEntree) + " / " + jetons(it.jetonsSortie), it.eur) }
        }
        if (lignes.isEmpty()) Text("Rien ce mois-ci.", style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd))
        lignes.forEach { (nom, sous, eur) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(nom, style = txt.copy(fontSize = 14.sp))
                    if (sous.isNotEmpty()) Text("jetons $sous", style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd))
                }
                Text(if (eur == 0.0) "gratuit" else Euros.texte(eur), style = txt.copy(fontSize = 14.sp, color = if (eur == 0.0) IgorColors.sourd else IgorColors.texte))
            }
        }
    }
    Text("Compté : les conversations, les titres des fils, la mémoire, la lecture d'images, la recherche web de Mistral et la voix, aux tarifs publics. Une estimation, pas la facture.",
        style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp))
}

internal fun jetons(n: Long): String = when {
    n >= 1_000_000 -> "%.1f M".format(java.util.Locale.FRENCH, n / 1_000_000.0)
    n >= 1_000 -> "${n / 1000} k"
    else -> "$n"
}

@Composable
private fun Barres(d: CoutsMois) {
    val ym = YearMonth.parse(d.mois)
    val parJour = d.parJour.associate { it.jour.takeLast(2).toInt() to it.eur }
    val max = (parJour.values.maxOrNull() ?: 0.0).coerceAtLeast(0.01)
    val n = ym.lengthOfMonth()
    Canvas(Modifier.fillMaxWidth().height(72.dp).padding(top = 8.dp)) {
        val pas = size.width / n
        val l = pas * 0.6f
        for (j in 1..n) {
            val v = parJour[j] ?: continue
            val h = (v / max).toFloat() * size.height
            drawRect(if (j == parJour.keys.maxOrNull()) IgorColors.ambre else IgorColors.pale, Offset((j - 1) * pas + (pas - l) / 2, size.height - h), Size(l, h))
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Text("1", style = txt.copy(fontSize = 10.sp, color = IgorColors.sourd))
        Spacer(Modifier.weight(1f))
        Text("$n", style = txt.copy(fontSize = 10.sp, color = IgorColors.sourd))
    }
}

/** Les coûts, écran vivant (propriétaire seulement). */
@Composable
fun CoutsPage(onRetour: () -> Unit, onglets: @Composable () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    var e by remember { mutableStateOf(CoutsEtat(Mois.courant(System.currentTimeMillis(), zone))) }

    fun lis(m: String) {
        e = e.copy(mois = m, donnees = null, probleme = null)
        scope.launch { appelCoeur(ctx) { ClientCouts(it.porte()).mois(m) }.fold({ if (e.mois == m) e = e.copy(donnees = it) }, { e = e.copy(probleme = it.enMots()) }) }
    }
    LaunchedEffect(Unit) { lis(e.mois) }
    BackHandler(enabled = e.alerte != null || e.tarifs != null) { e = e.copy(alerte = null, tarifs = null) }

    CoutsVue(e, CoutsActions(
        onRetour = onRetour,
        onMois = { lis(it) },
        onVue = { e = e.copy(vue = it) },
        onAlerte = { e = e.copy(alerte = it, dit = null) },
        onActualiser = { lis(e.mois) },
        onEnregistrerAlerte = { mettre ->
            val eur = if (mettre) e.alerte?.replace(',', '.')?.toDoubleOrNull() else null
            e = e.copy(occupe = true)
            scope.launch {
                appelCoeur(ctx) { ClientCouts(it.porte()).alerte(eur) }.fold(
                    { e = e.copy(occupe = false, alerte = null, donnees = e.donnees?.copy(alerte = eur), dit = if (eur == null) "Plus d'alerte." else "Alerte réglée.") },
                    { e = e.copy(occupe = false, dit = it.enMots()) },
                )
            }
        },
        onTarifs = {
            scope.launch { appelCoeur(ctx) { ClientCouts(it.porte()).tarifs() }.fold({ e = e.copy(tarifs = it) }, { e = e.copy(dit = it.enMots()) }) }
        },
        onFermerTarifs = { e = e.copy(tarifs = null) },
        onTarif = { i, t -> e = e.copy(tarifs = e.tarifs?.mapIndexed { j, x -> if (j == i) t else x }) },
        onEnregistrerTarifs = {
            val t = e.tarifs ?: return@CoutsActions
            e = e.copy(occupe = true)
            scope.launch {
                appelCoeur(ctx) { ClientCouts(it.porte()).changeTarifs(t) }.fold({ e = e.copy(occupe = false, tarifs = null, dit = "Tarifs enregistrés.") }, { e = e.copy(occupe = false, dit = it.enMots()) })
            }
        },
    ), System.currentTimeMillis(), zone, onglets)
}
