package work.igor.voiture.ecrans.bord

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.TimeZone
import work.igor.voiture.can.TrajetBord
import work.igor.voiture.conduite.UniteConso
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Bloc
import work.igor.voiture.ecrans.Cap
import work.igor.voiture.ecrans.Jauge
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Nombre
import work.igor.voiture.ecrans.Textes
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.Voyant
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.habilleNombres
import work.igor.voiture.ecrans.teinte
import work.igor.voiture.ecrans.touche

/**
 * L'ordinateur de bord (croquis 250), aux couleurs d'Igor : les valeurs de la voiture quand elles se lisent, sinon le calcul
 * d'Igor marqué « ≈ », sinon « — ». La même page sert dans Igor et par-dessus la fenêtre du fabricant ouverte au volant.
 */
@Composable
fun PageBord(b: BordVu, maintenant: Long, zone: TimeZone, onRetour: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 18.dp), Arrangement.spacedBy(16.dp)) {
        EnTeteBord("Ordinateur de bord", b.source == SourceBord.Direct, MotsBord.source(b, maintenant), maintenant, zone, onRetour)
        Row(Modifier.fillMaxWidth().weight(1.4f), Arrangement.spacedBy(16.dp)) {
            Maintenant(b, Modifier.weight(2.04f).fillMaxHeight())
            CeTrajet(b, Modifier.weight(1f).fillMaxHeight())
            Autonomie(b, Modifier.weight(1f).fillMaxHeight())
        }
        Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(16.dp)) {
            TrajetVoiture("Trajet 2", b.trajet2)
            TrajetVoiture("Trajet 3", b.trajet3)
        }
    }
}

@Composable
internal fun EnTeteBord(titre: String, vif: Boolean, detail: String, maintenant: Long, zone: TimeZone, onRetour: () -> Unit) =
    Row(Modifier.fillMaxWidth().height(72.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        Box(Modifier.size(72.dp).bosse(20.dp).touche("Retour", onClick = onRetour), Alignment.Center) { AuTrait(Trait.Retour, Tons.texte, 32.dp) }
        Mot(titre, 34f)
        Row(Modifier.padding(top = 8.dp).weight(1f), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            if (detail.isNotEmpty()) { Voyant(if (vif) Tons.vert else Tons.gris, petit = !vif); Mot(detail, 20f, Tons.gris) }
        }
        Nombre(Textes.heure(maintenant, zone), 30)
    }

/** Les mots de la page, essayés sans écran. */
object MotsBord {
    fun source(b: BordVu, maintenant: Long): String = when (b.source) {
        SourceBord.Direct -> "en direct de la voiture"
        SourceBord.Lue -> "lu sur la voiture ${Textes.ilYA(b.lueA ?: maintenant, maintenant)}"
        SourceBord.Calcul -> "calculé par Igor"
    }

    fun courbe(b: BordVu): String = when {
        b.conso == null -> if (b.moteurTourne) "consommation inconnue" else "moteur à l'arrêt"
        b.conso.unite == UniteConso.Lh -> "moteur tournant, à l'arrêt"
        else -> "5 dernières minutes"
    } + if (b.conso?.reelle == false) " · calculé" else ""

    fun unite(u: UniteConso, reelle: Boolean): String = (if (u == UniteConso.Lh) "L/h" else "L/100 km") + if (reelle) "" else " ≈"
    fun prix(b: BordVu): String = b.prixLitre?.let { "gazole à ${Textes.nombre(it, 3)} €/L" } ?: "prix du gazole inconnu"
}

@Composable
private fun Maintenant(b: BordVu, modifier: Modifier) {
    Column(modifier.teinte(Tons.vert, 24.dp).padding(horizontal = 20.dp, vertical = 18.dp)) {
        Cap("Maintenant")
        Nombre(b.conso?.texte ?: Textes.VIDE, 92, MotsBord.unite(b.conso?.unite ?: UniteConso.L100, b.conso?.reelle != false), Tons.vert, interligne = 1f, tailleUnite = 24f)
        CourbeBord(b.courbe, Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp))
        Mot(MotsBord.courbe(b), 18f, Tons.gris)
    }
}

/** La consommation des cinq dernières minutes ; le haut suit la plus forte, jamais sous 12 L/100. */
@Composable
private fun CourbeBord(points: List<Double>, modifier: Modifier) = Box(modifier.semantics { contentDescription = "Consommation des 5 dernières minutes" }.drawWithCache {
    val haut = maxOf(12.0, (points.maxOrNull() ?: 0.0) * 1.15)
    val ligne = Path(); val aire = Path()
    if (points.size >= 2) {
        val pas = size.width / (points.size - 1)
        fun y(v: Double) = (size.height * (1 - v / haut)).toFloat()
        points.forEachIndexed { i, v ->
            if (i == 0) ligne.moveTo(0f, y(v)) else { val x = pas * i; val m = x - pas / 2; ligne.cubicTo(m, y(points[i - 1]), m, y(v), x, y(v)) }
        }
        aire.addPath(ligne); aire.lineTo(size.width, size.height); aire.lineTo(0f, size.height); aire.close()
    }
    val trait = Stroke(3.dp.toPx(), join = StrokeJoin.Round)
    onDrawBehind { drawPath(aire, Tons.vert.copy(alpha = 0.14f)); drawPath(ligne, Tons.vert, style = trait) }
})

@Composable
private fun CeTrajet(b: BordVu, modifier: Modifier) = Bloc(modifier, 24.dp) {
    val t = b.trajet
    val a = if (t == null || t.reel) "" else "≈ "
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
        Cap(if (t?.enCours == false) "Dernier trajet" else "Ce trajet")
        Nombre(t?.eur?.let { a + Textes.nombre(it, 2) } ?: Textes.VIDE, if (a.isEmpty()) 78 else 62, "€", tailleUnite = 22f)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Nombre(t?.let { a + Textes.nombre(it.litres, 1) } ?: Textes.VIDE, 36, "L", tailleUnite = 22f)
            Nombre(t?.let { Textes.nombre(it.km, if (it.km < 100) 1 else 0) } ?: Textes.VIDE, 36, "km", tailleUnite = 22f)
        }
        Spacer(Modifier.weight(1f))
        Mot(habilleNombres(MotsBord.prix(b)), 18f, Tons.gris)
    }
}

@Composable
private fun Autonomie(b: BordVu, modifier: Modifier) = Bloc(modifier, 24.dp) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
        Cap(if ((b.autonomieKm ?: 999.0) < work.igor.voiture.can.JaugeBord.RESERVE_KM) "Réserve" else "Autonomie")
        val approche = b.autonomieKm != null && !b.autonomieReelle
        Nombre(b.autonomieKm?.let { (if (approche) "≈ " else "") + Textes.entier(if (approche) it.toInt() / 10 * 10 else it.toInt()) } ?: Textes.VIDE, if (approche) 62 else 78, "km", tailleUnite = 22f)
        Spacer(Modifier.weight(1f))
        Jauge(((b.reservoir ?: 0.0) / 100).toFloat(), Tons.or, Modifier.fillMaxWidth())
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            AuTrait(Trait.Pompe, Tons.gris, 18.dp)
            Mot(habilleNombres(b.reservoir?.let { (if (b.reservoirReel) "" else "≈ ") + "${Textes.nombre(it)} %" } ?: "niveau inconnu"), 18f, Tons.gris)
        }
    }
}

@Composable
private fun RowScope.TrajetVoiture(nom: String, t: TrajetBord?) = Bloc(Modifier.weight(1f).fillMaxHeight(), 24.dp) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
        Cap(nom)
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Mesure(t?.moyenneL100?.let { Textes.nombre(it, 1) }, "L/100", "moyenne")
            Mesure(t?.vitesseKmh?.let { Textes.nombre(it) }, "km/h", "vitesse")
            Mesure(t?.distanceKm?.let { Textes.entier(it.toInt()) }, "km", "distance")
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun Mesure(valeur: String?, unite: String, nom: String) = Column {
    Nombre(valeur ?: Textes.VIDE, 44, unite)
    Mot(nom, 18f, Tons.gris)
}

/** Le message court posé sur une autre application (bouton du volant, hors d'Igor). */
@Composable
fun MessageVolant(texte: String) = Box(Modifier.fillMaxSize().padding(bottom = 26.dp), Alignment.BottomCenter) {
    Row(Modifier.height(64.dp).bosse(32.dp).padding(horizontal = 26.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Voyant(Tons.rouge)
        Mot(texte, 22f)
    }
}
