package work.igor.telephone.page205

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import work.igor.commun.actualites.ThemeActualites
import work.igor.commun.actualites.TitreActualite
import work.igor.commun.bourse.QuandActu
import work.igor.theme.degradeEnBiais
import java.time.ZoneId

/*
 * ===== Actualités (croquis 205) =====
 * Le premier titre de la source choisie en grand, les sources en pilules, les suivants dessous, et « Me les lire » avec la
 * voix d'Igor. Les flux ne donnent pas d'image : à sa place, une teinte, toujours la même pour une même source.
 */

/** [themes] null : pas encore lus. [lit] : la voix d'Igor est en train de lire. */
class EtatPageActualites(val themes: List<ThemeActualites>?, val choisi: String?, val probleme: String?, val lit: Boolean = false, val dit: String? = null)
class GestesActualites(val onTheme: (String) -> Unit = {}, val onOuvrir: (String) -> Unit = {}, val onLire: (String) -> Unit = {}, val onReessayer: () -> Unit = {})

/** La teinte d'une source : une des trois du croquis, par son nom. */
internal fun teinteSource(nom: String): Color = listOf(Color(70, 90, 140), Color(150, 90, 70), Color(80, 130, 150), Color(112, 84, 140), Color(74, 124, 98))[(nom.hashCode() and 0x7FFFFFFF) % 5]

/** « il y a une heure » pour un titre frais (douze heures) ; plus vieux, le jour, comme avant. */
internal fun quandParu(quand: String?, maintenant: Long, zone: ZoneId): String? {
    val min = quand?.trim()?.let(QuandActu::lis)?.let { (maintenant - it.toEpochMilli()) / 60_000 } ?: return QuandActu.texte(quand, maintenant, zone)
    return when (min) {
        in 0..1 -> "à l'instant"; in 2..59 -> "il y a $min minutes"; in 60..119 -> "il y a une heure"; in 120..719 -> "il y a ${min / 60} heures"
        else -> QuandActu.texte(quand, maintenant, zone)
    }
}

/** Ce que lit la voix : la source, puis les titres un par un (dix au plus). */
internal fun paroleActualites(t: ThemeActualites): String = (listOf(t.nom + ".") + t.titres.take(10).map { it.titre.trim().trimEnd('.') + "." }).joinToString("\n")

private const val TITRES_MONTRES = 30

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageActualites(e: EtatPageActualites, g: GestesActualites, maintenant: Long, zone: ZoneId) {
    val t = e.themes?.firstOrNull { it.id == e.choisi } ?: e.themes?.firstOrNull()
    fun sous(a: TitreActualite) = listOfNotNull(a.source.takeIf { it.isNotEmpty() }, quandParu(a.quand, maintenant, zone)).joinToString(" · ")
    PageObjet(objet = {
        when {
            e.themes == null && e.probleme != null -> CarteFeuille { Souci(e.probleme, g.onReessayer) }
            e.themes == null -> CarteFeuille { Text("Lecture des titres…", style = mots(26, Tons.pale)) }
            e.themes.isEmpty() -> PageVide("Aucune source", "Aucune source d'actualités n'est réglée dans Igor.")
            t == null || t.titres.isEmpty() -> PageVide("Rien de neuf", "Cette source n'a pas donné de titre.")
            else -> Une(t.titres.first(), sous(t.titres.first()), g)
        }
    }) {
        val l = e.themes.orEmpty()
        if (l.size > 1) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.u), verticalArrangement = Arrangement.spacedBy(12.u)) {
            l.forEach { x -> Pilule(x.nom, ton = if (x.id == t?.id) TonPilule.CHOISI else TonPilule.ORDINAIRE) { g.onTheme(x.id) } }
        }
        e.dit?.let { Text(it, style = mots(24, Tons.ambre)) }
        val suite = t?.titres.orEmpty().drop(1).take(TITRES_MONTRES)
        if (suite.isNotEmpty()) Carte("Ensuite") {
            suite.forEachIndexed { i, a ->
                val lien = a.lien
                Row(Modifier.fillMaxWidth().filetHaut(i > 0).then(if (lien != null) Modifier.clickable(role = Role.Button) { g.onOuvrir(lien) } else Modifier).heightIn(min = 88.u).padding(vertical = 8.u),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u)) {
                    Column(Modifier.weight(1f)) {
                        Text(a.titre, style = mots(27, Tons.clair, FontWeight.Medium), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        sous(a).takeIf { it.isNotEmpty() }?.let { Text(it, style = mots(21, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.u)) }
                    }
                    Box(Modifier.size(104.u, 74.u).clip(RoundedCornerShape(20.u)).background(degradeEnBiais(140f, teinteSource(a.source.ifEmpty { a.titre }), Color(0xFF262626))))
                }
            }
        }
        if (t != null && t.titres.isNotEmpty()) Carte {
            Ligne(if (e.lit) Traits205.pause else Traits205.son, if (e.lit) "Arrêter la lecture" else "Me les lire", "la voix d'Igor", "›", Tons.rouge, onClick = { g.onLire(paroleActualites(t)) })
        }
    }
}

/** Le titre du moment, en grand, au pied de sa teinte. */
@Composable
private fun Une(a: TitreActualite, sous: String, g: GestesActualites) {
    val c = teinteSource(a.source.ifEmpty { a.titre }); val lien = a.lien
    Box(
        Modifier.fillMaxWidth().height(470.u).clip(RoundedCornerShape(40.u))
            .background(degradeEnBiais(160f, androidx.compose.ui.graphics.lerp(c, Color(0xFF131722), .35f), Color(0xFF131722))).background(Brush.verticalGradient(0f to Color.Transparent, .4f to Color.Transparent, 1f to Color(0xCC000000)))
            .then(if (lien != null) Modifier.clickable(role = Role.Button) { g.onOuvrir(lien) } else Modifier),
        contentAlignment = Alignment.BottomStart,
    ) {
        Column(Modifier.padding(horizontal = 34.u, vertical = 30.u)) {
            if (sous.isNotEmpty()) Text(sous, style = mots(23, Tons.doux), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(a.titre, style = mots(40, Tons.clair, FontWeight.Normal, 1.18f), modifier = Modifier.padding(top = 8.u), maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
    }
}
