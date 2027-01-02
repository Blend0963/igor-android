package work.igor.voiture.ecrans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import work.igor.commun.voiture.PleinPropose
import work.igor.theme.creux

/** Ce que la personne répond à « Plein à… ? ». */
enum class ReponsePlein {
    Moins, Plus, PrixMoins, PrixPlus, Ignorer, Exact, Noter, Annuler,
    /** La page quittée sans réponse : le plein vu par l'autonomie se note seul. */
    Fermer,
    /** Revenir sur un plein noté seul, pas encore parti. */
    Modifier,
}

/**
 * Le plein proposé après un arrêt dans une station (croquis 242). [montant] : la somme lue par le téléphone, les litres en
 * découlent ; null : les litres sont estimés d'après la consommation. [note] : validé, « Annuler » encore possible.
 */
data class PleinVoiture(
    val station: String, val carburant: String, val prix: Double?, val km: Int?, val litres: Double, val montant: Double? = null, val note: Boolean = false,
    /** L'autonomie gagnée à la pompe, d'où viennent les litres ; null : estimés d'après la consommation. */
    val gainKm: Int? = null,
    /** [prix] est celui de la station ; faux : le dernier noté. */
    val prixStation: Boolean = true,
    /** Noté sans réponse : ses litres sont approchés. */
    val seul: Boolean = false,
) {
    val total: Double? get() = montant ?: prix?.let { ReglesPlein.total(litres, it) }
    val litresTexte: String get() = if (montant != null) "${PleinPropose.nombre(litres, 2)} L" else (if (seul) "≈ " else "") + "${ReglesPlein.litresTexte(litres)} L"

    /** − et + : un litre entier de plus ou de moins ; la somme lue ne vaut alors plus. */
    fun change(pas: Int): PleinVoiture {
        val rond = if (litres % 1.0 == 0.0) litres + pas else if (pas > 0) kotlin.math.ceil(litres) else kotlin.math.floor(litres)
        return copy(litres = rond.coerceIn(1.0, 100.0), montant = null)
    }

    /** − et + : un centime de plus ou de moins au litre. */
    fun changePrix(pas: Int): PleinVoiture = copy(prix = prix?.let { Math.round(it * 1000 + pas * 10) / 1000.0 }?.coerceIn(0.5, 3.5) ?: PRIX_DEPART, montant = null)

    val geste: GesteAutoradio.Plein? get() = km?.let { GesteAutoradio.Plein(litres, prix, it) }
}

/** D'où partent − et + quand aucun prix n'est connu. */
private const val PRIX_DEPART = 1.7

private val VERT_PLEIN = degradeCss(150f, listOf(Color(0xFF8FD4A8), Color(0xFF5FAE7E)))
private val FOND_PLEIN = degradeCss(160f, listOf(Color(0xF74A4947), Color(0xFA333332)))
private val ENCRE_VERTE = Color(0xFF0D2417)

/** La carte, au-dessus de la barre du bas ; sans voile : la route reste visible. */
@Composable
internal fun BoxScope.CartePlein(p: PleinVoiture, leve: Modifier, onReponse: (ReponsePlein) -> Unit) {
    Column(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 112.dp).then(leve).width(900.dp).arreteToucher().relief(38.dp, fond = FOND_PLEIN)
            .padding(horizontal = 30.dp, vertical = 26.dp),
        Arrangement.spacedBy(22.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
            Box(Modifier.size(82.dp).creux(41.dp), Alignment.Center) { AuTrait(if (p.note) Trait.Ok else Trait.Pompe, Couleurs.vert, 40.dp) }
            Column(Modifier.weight(1f)) {
                Mot(if (p.note) "Plein noté" else "Plein à ${PleinPropose.lieu(p.station)} ?", if (p.note) 30f else 27f, lignes = 2)
                Mot(
                    if (p.note) listOfNotNull(p.total?.let { PleinPropose.eur(it) + if (p.montant != null) " payés" else "" }, p.litresTexte, PleinPropose.lieu(p.station)).joinToString(" · ")
                    else listOfNotNull(listOfNotNull(p.carburant, p.prix?.let { "${ReglesPlein.texteDecimal(it, 3)} €/L" }).joinToString(" "), p.km?.let { "${Textes.entier(it)} km" }, p.gainKm?.let { "autonomie + ${Textes.entier(it)} km" }).joinToString(" · "),
                    19f, Tons.gris, modifier = Modifier.padding(top = 3.dp), lignes = 1,
                )
            }
            if (p.note) Bouton("Annuler", Modifier.width(176.dp)) { onReponse(ReponsePlein.Annuler) }
            else Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Rond(Trait.Moins, "Un litre de moins") { onReponse(ReponsePlein.Moins) }
                Column(Modifier.width(196.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Mot(p.litresTexte, if (p.montant != null) 42f else 50f, poids = FontWeight.Light, lignes = 1)
                    Mot(listOfNotNull(p.total?.let(PleinPropose::eur), if (p.montant != null) "payés" else "estimé").joinToString(if (p.montant != null) " " else " · "), 18f, Tons.gris, lignes = 1)
                }
                Rond(Trait.Ajoute, "Un litre de plus") { onReponse(ReponsePlein.Plus) }
            }
        }
        if (!p.note) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            Bouton("Ignorer", Modifier.weight(1f)) { onReponse(ReponsePlein.Ignorer) }
            Bouton("Montant exact", Modifier.weight(1f)) { onReponse(ReponsePlein.Exact) }
            Box(Modifier.weight(1f).height(76.dp).pleine(38.dp, VERT_PLEIN, Color(0x555FAE7E)).touche("Noter", p.km != null) { onReponse(ReponsePlein.Noter) }, Alignment.Center) {
                Mot("Noter", 23f, ENCRE_VERTE, FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun Bouton(mot: String, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.height(76.dp).relief(38.dp).touche(mot, onClick = onClick), Alignment.Center) { Mot(mot, 23f, lignes = 1) }

@Composable
private fun Rond(t: Trait, nom: String, onClick: () -> Unit) =
    Box(Modifier.size(76.dp).relief(38.dp).touche(nom, onClick = onClick), Alignment.Center) { AuTrait(t, Couleurs.vert, 36.dp) }
