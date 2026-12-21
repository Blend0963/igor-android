package work.igor.telephone.bourse

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.bourse.LecturePortefeuille
import work.igor.commun.bourse.LignePortefeuille
import work.igor.commun.bourse.Portefeuille
import work.igor.telephone.IgorColors
import work.igor.telephone.Toggle
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.Champ
import work.igor.telephone.coeur.Feuille
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.TitreFeuille
import work.igor.telephone.coeur.txt
import work.igor.telephone.widgets.PagesBourse

/*
 * Le portefeuille de l'écran Bourse (croquis 145 E) : parts et prix unitaire de chaque valeur détenue, la valeur et la
 * plus-value calculées par le site. Seulement au propriétaire d'Igor (le site répond 403 aux autres : rien ne s'affiche).
 */

/** La saisie d'une ligne : deux textes, lus à la française (« 42,5 »). */
data class SaisieLigne(val parts: String = "", val prix: String = "")

object SaisiePortefeuille {
    /** Un nombre tapé : virgule ou point, espaces ignorés ; null s'il est vide, faux ou non positif. */
    fun nombre(s: String): Double? = s.replace(" ", "").replace("\u202F", "").replace("\u00A0", "").replace(',', '.')
        .takeIf { Regex("^[0-9]+(\\.[0-9]+)?$").matches(it) }?.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }

    /** Les lignes à envoyer, dans l'ordre des valeurs suivies ; une ligne vide est ignorée ; null si une ligne est fausse. */
    fun lignes(favoris: List<String>, saisies: Map<String, SaisieLigne>): List<LignePortefeuille>? = favoris.mapNotNull { v ->
        val s = saisies[v] ?: return@mapNotNull null
        if (s.parts.isBlank() && s.prix.isBlank()) return@mapNotNull null
        val l = LignePortefeuille(v, nombre(s.parts) ?: return null, nombre(s.prix) ?: return null)
        if (LecturePortefeuille.valide(l)) l else return null
    }

    /** Les saisies de départ, depuis le portefeuille lu. */
    fun depuis(p: Portefeuille?): Map<String, SaisieLigne> = p?.lignes.orEmpty().associate { l -> l.valeur to SaisieLigne(texte(l.parts), texte(l.prixUnitaire)) }

    fun texte(v: Double): String = java.math.BigDecimal.valueOf(v).stripTrailingZeros().toPlainString().replace('.', ',')
}

private fun montant(v: Double, devise: String) = "${prix(v)} ${PagesBourse.symbole(devise)}"
private fun signe(v: Double, devise: String) = (if (v >= 0) "+" else "−") + montant(kotlin.math.abs(v), devise)

/** La carte du portefeuille : le total, chaque ligne, « Masquer les montants » (pour le widget). */
@Composable
internal fun CartePortefeuille(p: Portefeuille, masque: Boolean, onMasque: (Boolean) -> Unit, onModifier: () -> Unit) {
    Section("Portefeuille", if (p.manquantes > 0) "sans ${p.manquantes} valeur${if (p.manquantes > 1) "s" else ""}" else null) {
        val t = p.total
        if (p.lignes.isEmpty()) Text("Indiquez vos parts et votre prix d'achat pour suivre votre plus-value.", style = txt.copy(color = IgorColors.pale))
        else if (t == null) Text("Aucun cours connu pour l'instant.", style = txt.copy(color = IgorColors.pale))
        else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(montant(t.valeur, p.devise), style = txt.copy(fontSize = 26.sp, fontWeight = FontWeight.Medium))
                Spacer(Modifier.width(10.dp))
                Text("${signe(t.plusValue, p.devise)} · ${variation(t.plusValuePct)}", style = txt.copy(fontSize = 15.sp, color = couleurVariation(t.plusValue)),
                    modifier = Modifier.padding(bottom = 3.dp))
            }
            Text("investi ${montant(t.investi, p.devise)}" + (t.jourPct?.let { " · aujourd'hui ${variation(it)}" } ?: ""),
                style = txt.copy(fontSize = 13.sp, color = IgorColors.pale))
        }
        p.lignes.forEach { l ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(l.valeur, style = txt.copy(fontSize = 15.sp), maxLines = 1)
                    Text("${SaisiePortefeuille.texte(l.parts)} parts × ${prix(l.prixUnitaire)}",
                        style = txt.copy(fontSize = 12.sp, color = IgorColors.pale))
                }
                Column(horizontalAlignment = Alignment.End) {
                    val d = l.devise ?: p.devise
                    Text(l.valeurActuelle?.let { montant(it, d) } ?: "sans cours", style = txt.copy(fontSize = 15.sp, color = if (l.valeurActuelle == null) IgorColors.sourd else IgorColors.texte))
                    l.plusValue?.let { pv -> Text("${signe(pv, d)} · ${variation(l.plusValuePct)}", style = txt.copy(fontSize = 12.sp, color = couleurVariation(pv))) }
                }
            }
        }
        Toggle("Masquer les montants", masque, onMasque, "Dans le widget, seuls les pourcentages restent.")
        Bouton(if (p.lignes.isEmpty()) "Indiquer mes parts" else "Modifier les parts", onModifier, Modifier.padding(top = 10.dp).fillMaxWidth())
    }
}

/** La feuille de saisie : pour chaque valeur suivie, les parts et le prix unitaire (laisser vide : non détenue). */
@Composable
internal fun FeuillePortefeuille(
    favoris: List<String>, saisies: Map<String, SaisieLigne>, enCours: Boolean, erreur: String?,
    onChange: (Map<String, SaisieLigne>) -> Unit, onEnregistrer: () -> Unit, onFerme: () -> Unit,
) {
    Feuille(onFerme) {
        TitreFeuille("Mon portefeuille", "Parts (décimales permises) et prix unitaire moyen d'achat. Vide : valeur non détenue. Visible de vous seul.")
        Spacer(Modifier.height(10.dp))
        if (favoris.isEmpty()) Text("Ajoutez d'abord une valeur suivie.", style = txt.copy(color = IgorColors.pale))
        favoris.forEach { v ->
            val s = saisies[v] ?: SaisieLigne()
            Text(v, style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 10.dp))
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Champ(s.parts, { onChange(saisies + (v to s.copy(parts = it.take(16)))) }, "Parts", Modifier.weight(1f), clavier = KeyboardType.Decimal,
                    erreur = s.parts.isNotBlank() && SaisiePortefeuille.nombre(s.parts) == null)
                Spacer(Modifier.width(8.dp))
                Champ(s.prix, { onChange(saisies + (v to s.copy(prix = it.take(16)))) }, "Prix unitaire", Modifier.weight(1f), clavier = KeyboardType.Decimal,
                    erreur = s.prix.isNotBlank() && SaisiePortefeuille.nombre(s.prix) == null)
            }
        }
        val pret = SaisiePortefeuille.lignes(favoris, saisies) != null
        (erreur ?: if (!pret) "Remplissez les parts et le prix, en nombres positifs, ou laissez les deux vides." else null)?.let {
            Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.ambre), modifier = Modifier.padding(top = 10.dp))
        }
        Bouton(if (enCours) "Enregistrement…" else "Enregistrer", onEnregistrer, Modifier.padding(top = 14.dp).fillMaxWidth(), SorteBouton.PRINCIPAL, actif = pret && !enCours)
    }
}
