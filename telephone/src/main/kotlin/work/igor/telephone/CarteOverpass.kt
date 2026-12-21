package work.igor.telephone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.PresentationOverpass
import work.igor.commun.TonOverpass

/*
 * « Overpass de la maison » (croquis 157, planche C), dans « Réglages d'Igor » : une carte en
 * lecture seule. Les mots viennent de OverpassWire.presente (commun), les mêmes que sur le site.
 */

private val st = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 15.sp)
private val VERT = Color(0xFF7FB58F)
private val ROUGE = Color(0xFFE8776F)
private val PLEIN = Color(0xFF7FD3E6)
private val HACHURE = Color(0xFF4B6670)

private fun couleur(t: TonOverpass) = when (t) {
    TonOverpass.OK -> VERT
    TonOverpass.KO -> ROUGE
    TonOverpass.ATTENTE -> IgorColors.ambre
    TonOverpass.SOURD -> IgorColors.pale
    TonOverpass.NORMAL -> IgorColors.texte
}

@Composable
fun CarteOverpass(p: PresentationOverpass) {
    Text("Overpass de la maison", style = st.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(top = 14.dp))
    Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(IgorColors.carte).padding(horizontal = 16.dp, vertical = 12.dp)) {
        p.lignes.forEachIndexed { i, l ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(IgorColors.trait))
            Ligne(l.libelle, l.valeur, couleur(l.ton))
            if (i == 0) p.note?.let { n -> Text(n, style = st.copy(color = IgorColors.pale, fontSize = 13.5.sp), modifier = Modifier.padding(bottom = 8.dp)) }
        }
        p.disque?.let { d ->
            if (p.lignes.isNotEmpty()) Box(Modifier.fillMaxWidth().height(1.dp).background(IgorColors.trait))
            Ligne("Disque", d.texte, IgorColors.pale)
            Canvas(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(IgorColors.carte2)) {
                val u = size.width * d.pct / 100f
                drawRect(PLEIN, size = Size(u, size.height))
                val r = size.width * d.reservePct / 100f
                clipRect(left = u, right = u + r) {
                    var x = u - size.height
                    while (x < u + r) {
                        drawLine(HACHURE, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 4f)
                        x += 8.dp.toPx()
                    }
                }
            }
            Text(
                if (d.manque) "La place manque pour reconstruire : il faut une base de plus pendant la construction."
                else "en clair : la place à garder pour reconstruire (une base de plus pendant la construction)",
                style = st.copy(color = if (d.manque) IgorColors.ambre else IgorColors.sourd, fontSize = 12.5.sp), modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun Ligne(libelle: String, valeur: String, c: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(libelle, style = st, modifier = Modifier.weight(1f))
        Text(valeur, style = st.copy(color = c, textAlign = TextAlign.End), modifier = Modifier.padding(start = 12.dp))
    }
}
