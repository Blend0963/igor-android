package work.igor.voiture.ecrans.bord

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import work.igor.commun.voiture.PleinPropose
import work.igor.voiture.can.JaugeBord
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Bloc
import work.igor.voiture.ecrans.Cap
import work.igor.voiture.ecrans.CarnetVu
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Nombre
import work.igor.voiture.ecrans.PleinVoiture
import work.igor.voiture.ecrans.PleinVu
import work.igor.voiture.ecrans.ReponsePlein
import work.igor.voiture.ecrans.Textes
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.degradeCss
import work.igor.voiture.ecrans.habilleNombres
import work.igor.voiture.ecrans.pleine
import work.igor.voiture.ecrans.route.Reservoir
import work.igor.voiture.ecrans.teinte
import work.igor.voiture.ecrans.touche

/** La page Carburant (croquis 251). Les litres du réservoir se déduisent de l'autonomie : jamais mesurés. */
data class CarburantPage(
    val bord: BordVu, val litres: Double?, val moisEur: Double?, val moisLitres: Double?, val moisPleins: Int, val conso: Double?,
    val pleins: List<PleinVu>, /** Noté sans réponse, pas encore parti. */ val seul: PleinVoiture?,
) {
    val reserve: Boolean get() = (bord.autonomieKm ?: 999.0) < JaugeBord.RESERVE_KM
}

object CarburantRegles {
    fun litres(r: Reservoir?): Double? = r?.let { JaugeBord.RESERVOIR_L - it.litresAMettre }

    fun vue(b: BordVu, r: Reservoir?, conso: Double?, c: CarnetVu?, seul: PleinVoiture?, maintenant: Long, zone: TimeZone): CarburantPage {
        val mois = SimpleDateFormat("yyyy-MM", Locale.ROOT).apply { timeZone = zone }.format(Date(maintenant))
        val duMois = c?.pleins.orEmpty().filter { it.date.startsWith(mois) }
        return CarburantPage(b, litres(r), c?.moisEur, duMois.mapNotNull { it.litres }.takeIf { it.isNotEmpty() }?.sum(), duMois.size, conso, c?.pleins.orEmpty(), seul)
    }

    fun source(b: BordVu, maintenant: Long): String = when {
        b.autonomieKm == null -> "autonomie inconnue"
        b.source == SourceBord.Calcul -> "déduit des kilomètres roulés"
        else -> MotsBord.source(b, maintenant)
    }

    fun sousMois(p: CarburantPage): String = if (p.moisPleins == 0) (if ((p.moisEur ?: 0.0) > 0) "" else "aucun plein noté") else listOfNotNull(p.moisLitres?.let { "${Textes.nombre(it)} L" }, "${p.moisPleins} plein" + if (p.moisPleins > 1) "s" else "").joinToString(" · ")

    fun litresDe(p: PleinVoiture): String = if (p.montant != null) "d'après le montant payé" else "déduits de l'autonomie gagnée"
    fun prixDe(p: PleinVoiture): String = when {
        p.prix == null -> "prix inconnu"
        !p.prixStation -> "dernier prix noté"
        else -> listOf(PleinPropose.lieu(p.station).removePrefix("la "), p.carburant.lowercase(Locale.FRENCH)).filter { it.isNotEmpty() }.joinToString(" · ")
    }
    fun parLitre(litres: Double?, eur: Double?): String = if (litres == null || eur == null || litres <= 0) "" else "${Textes.nombre(eur / litres, 3)} €/L"
}

private val BLEU = degradeCss(180f, listOf(Color(0xFF3AA5DD), Color(0xFF2380B8)))
private val VERT = degradeCss(180f, listOf(Color(0xFF4B7A5F), Color(0xFF36604A)))

@Composable
private fun Cadre(titre: String, vif: Boolean, detail: String, maintenant: Long, zone: TimeZone, onRetour: () -> Unit, cuve: @Composable (Modifier) -> Unit, droite: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 18.dp), Arrangement.spacedBy(10.dp)) {
        EnTeteBord(titre, vif, detail, maintenant, zone, onRetour)
        Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(22.dp)) {
            cuve(Modifier.width(520.dp).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(14.dp), content = droite)
        }
    }

@Composable
fun PageCarburant(p: CarburantPage, maintenant: Long, zone: TimeZone, onRetour: () -> Unit, onStations: () -> Unit, onPlein: () -> Unit, onModifier: () -> Unit) {
    val approche = !p.bord.autonomieReelle
    Cadre("Carburant", p.bord.source == SourceBord.Direct, CarburantRegles.source(p.bord, maintenant), maintenant, zone, onRetour, { Cuve(p.litres, null, work.igor.theme.animationsReduites(), it) }) {
        Row((if (p.reserve) Modifier.teinte(Tons.or, 24.dp) else Modifier.bosse(24.dp)).fillMaxWidth().weight(1.2f).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Cap(if (p.reserve) "Réserve" else "Autonomie", couleur = if (p.reserve) Tons.or else Tons.gris)
                Nombre(p.bord.autonomieKm?.let { (if (approche) "≈ " else "") + Textes.entier(if (approche) it.toInt() / 10 * 10 else it.toInt()) } ?: Textes.VIDE, 66, "km", tailleUnite = 21f)
            }
            p.litres?.let { Nombre(Textes.nombre(JaugeBord.RESERVOIR_L - it), 32, "L pour le plein", tailleUnite = 20f) }
        }
        Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(14.dp)) {
            Somme("Ce mois", p.moisEur?.let { Textes.nombre(it) }, "€", CarburantRegles.sousMois(p))
            Somme("Moyenne", p.conso?.let { Textes.nombre(it, 1) }, "L/100", "apprise de la voiture et des pleins")
        }
        Bloc(Modifier.fillMaxWidth().weight(1.2f), 24.dp) {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.SpaceEvenly) {
                Cap("Derniers pleins")
                p.seul?.let { s ->
                    Ligne("noté seul · Modifier", s.litresTexte, CarburantRegles.parLitre(s.litres, s.total), s.total, Modifier.height(50.dp).teinte(Tons.or, 16.dp).touche("Modifier", onClick = onModifier).padding(horizontal = 14.dp))
                }
                if (p.seul == null && p.pleins.isEmpty()) Mot("Aucun plein noté", 20f, Tons.gris)
                for (x in p.pleins.take(if (p.seul == null) 3 else 1)) Ligne(Textes.jourDe(x.date), "${Textes.nombre(x.litres)} L", CarburantRegles.parLitre(x.litres, x.eur), x.eur, Modifier)
            }
        }
        Actions {
            Box(Modifier.weight(1f).fillMaxHeight().bosse(41.dp).touche("Plein fait", onClick = onPlein), Alignment.Center) { Mot("Plein fait", 23f, poids = FontWeight.Medium) }
            Pleine("Stations", Trait.Pompe, BLEU, onStations)
        }
    }
}

/** La page qui s'ouvre quand l'autonomie a remonté : le réservoir se remplit, les litres et le prix se corrigent. */
@Composable
fun PagePlein(p: PleinVoiture, r: Reservoir?, autonomieKm: Double?, maintenant: Long, zone: TimeZone, pose: Boolean, onReponse: (ReponsePlein) -> Unit) {
    val niveau = CarburantRegles.litres(r) ?: p.litres
    Cadre("Plein détecté", true, "autonomie + ${Textes.entier(p.gainKm ?: 0)} km", maintenant, zone, { onReponse(ReponsePlein.Fermer) }, { Cuve(niveau, (niveau - p.litres).coerceAtLeast(0.0), pose, it) }) {
        Corrige("Litres ajoutés", CarburantRegles.litresDe(p), if (p.montant != null) PleinPropose.nombre(p.litres, 2) else Textes.nombre(p.litres), "L", "Un litre de moins", "Un litre de plus", { onReponse(ReponsePlein.Moins) }) { onReponse(ReponsePlein.Plus) }
        Corrige("Prix du litre", CarburantRegles.prixDe(p), p.prix?.let { Textes.nombre(it, 3) } ?: Textes.VIDE, "€", "Un centime de moins", "Un centime de plus", { onReponse(ReponsePlein.PrixMoins) }) { onReponse(ReponsePlein.PrixPlus) }
        Row(Modifier.fillMaxWidth().weight(1.15f).bosse(24.dp).padding(horizontal = 20.dp), Arrangement.spacedBy(26.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Cap("Total"); Nombre(p.total?.let { Textes.nombre(it, 2) } ?: Textes.VIDE, 66, "€", tailleUnite = 21f) }
            p.km?.let { Nombre(Textes.entier(it), 32, "km", tailleUnite = 20f) }
            autonomieKm?.let { Nombre(Textes.entier(it.toInt()), 32, "km d'autonomie", tailleUnite = 20f) }
        }
        Actions {
            Box(Modifier.weight(1f).fillMaxHeight().bosse(41.dp).touche("Ce n'est pas un plein") { onReponse(ReponsePlein.Ignorer) }, Alignment.Center) { Mot("Ce n'est pas un plein", 21f, poids = FontWeight.Medium) }
            Pleine("Confirmer", Trait.Ok, VERT, { onReponse(ReponsePlein.Noter) }, p.km != null)
        }
    }
}

@Composable
private fun RowScope.Somme(nom: String, valeur: String?, unite: String, sous: String) = Bloc(Modifier.weight(1f).fillMaxHeight(), 24.dp) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), Arrangement.Center) {
        Cap(nom); Nombre(valeur ?: Textes.VIDE, 48, unite, tailleUnite = 21f); Mot(habilleNombres(sous), 18f, Tons.gris)
    }
}

@Composable
private fun Ligne(nom: String, litres: String, prix: String, eur: Double?, modifier: Modifier) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Mot(nom, 20f, Tons.gris, modifier = Modifier.weight(1f))
    Mot(litres, 20f, Tons.gris, modifier = Modifier.width(96.dp)); Mot(prix, 20f, Tons.gris, modifier = Modifier.width(126.dp))
    Box(Modifier.width(112.dp), Alignment.CenterEnd) { Mot("${Textes.nombre(eur, 2)} €", 20f, poids = FontWeight.Medium) }
}

@Composable
private fun ColumnScope.Corrige(nom: String, sous: String, valeur: String, unite: String, moins: String, plus: String, onMoins: () -> Unit, onPlus: () -> Unit) =
    Row(Modifier.fillMaxWidth().weight(1f).bosse(24.dp).padding(start = 20.dp, end = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { Cap(nom); Mot(sous, 19f, Tons.gris, lignes = 2) }
        Rond(Trait.Moins, moins, onMoins)
        Box(Modifier.width(184.dp), Alignment.Center) { Nombre(valeur, if (valeur.length > 4) 50 else 56, unite, tailleUnite = 21f) }
        Rond(Trait.Ajoute, plus, onPlus)
    }

@Composable
private fun Rond(t: Trait, nom: String, onClick: () -> Unit) = Box(Modifier.size(72.dp).bosse(36.dp).touche(nom, onClick = onClick), Alignment.Center) { AuTrait(t, Tons.texte, 30.dp) }

@Composable
private fun Actions(contenu: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().height(82.dp), Arrangement.spacedBy(14.dp), content = contenu)

@Composable
private fun RowScope.Pleine(mot: String, t: Trait, fond: androidx.compose.ui.graphics.Brush, onClick: () -> Unit, actif: Boolean = true) =
    Row(Modifier.weight(1.35f).fillMaxHeight().pleine(41.dp, fond).touche(mot, actif, onClick), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { AuTrait(t, Tons.texte, 26.dp); Mot(mot, 23f, poids = FontWeight.Medium) }
