package work.igor.voiture.ecrans

import work.igor.theme.creux
import work.igor.theme.verre
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import work.igor.theme.Teintes
import work.igor.theme.fondIgor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToLong
import work.igor.voiture.EtatVoiture
import work.igor.voiture.ecrans.route.ChercheurLieux
import work.igor.voiture.ecrans.route.Carburant
import work.igor.voiture.ecrans.route.ReponseGeo
import work.igor.voiture.ecrans.route.StationTrouvee

/** Le champ du pavé « Plein fait » où vont les touches. */
enum class ChampPlein { Litres, Prix, Km }

/**
 * Ce qui est tapé dans « Plein fait » (textes à virgule, tels qu'affichés). [prixTouche] : la personne a touché au prix,
 * le prix de la station proche ne le remplace plus.
 */
data class SaisiePlein(
    val litres: String = "",
    val prix: String = "",
    val km: String = "",
    val champ: ChampPlein = ChampPlein.Litres,
    val prixTouche: Boolean = false,
)

/**
 * « Plein fait » (croquis 147, § 5) : à l'arrêt seulement ; litres 0,1 à 100 (deux décimales), prix au litre 0 à 4 €
 * (trois décimales, facultatif), compteur 0 à 999 999 km (les bornes du script de la maison). Pur (PleinFaitTest).
 */
object ReglesPlein {
    /** Au-delà, la station n'est pas celle où l'on est. */
    const val STATION_M = 50
    const val KM_MAX = 999_999

    fun blocage(voiture: EtatVoiture): String? =
        if (ReglesRecalage.blocage(voiture) != null) "À l'arrêt seulement : arrêtez la voiture pour noter le plein." else null

    private fun bornes(c: ChampPlein): Pair<Int, Int> = when (c) {
        ChampPlein.Litres -> 3 to 2
        ChampPlein.Prix -> 1 to 3
        ChampPlein.Km -> 6 to 0
    }

    fun tape(texte: String, t: ToucheKm, champ: ChampPlein): String {
        val (avant, apres) = bornes(champ)
        return when (t) {
            ToucheKm.Retour -> texte.dropLast(1)
            ToucheKm.Vider -> ""
            ToucheKm.Virgule -> when {
                apres == 0 || ',' in texte -> texte
                texte.isEmpty() -> "0,"
                else -> "$texte,"
            }
            is ToucheKm.Chiffre -> {
                if (t.c.length != 1 || !t.c[0].isDigit()) return texte
                val virgule = texte.indexOf(',')
                when {
                    virgule >= 0 -> if (texte.length - virgule - 1 >= apres) texte else texte + t.c
                    texte == "0" -> t.c
                    texte.length >= avant -> texte
                    else -> texte + t.c
                }
            }
        }
    }

    private fun nombre(texte: String): Double? = texte.replace(',', '.').trimEnd('.').toDoubleOrNull()?.takeIf { it.isFinite() }

    fun litres(texte: String): Double? = nombre(texte)?.takeIf { it in 0.1..100.0 }
    fun prix(texte: String): Double? = nombre(texte)?.takeIf { it in 0.0..4.0 }
    fun km(texte: String): Int? = texte.toIntOrNull()?.takeIf { it in 0..KM_MAX }

    /** Litres × prix, arrondi au centime ; null sans prix. */
    fun total(litres: Double, prix: Double?): Double? = prix?.let { (litres * it * 100).roundToLong() / 100.0 }

    /** Le prix de la station la plus proche à [STATION_M] m au plus, qui en a un et n'est pas en rupture ; null sinon. */
    fun prixStation(stations: List<StationTrouvee>): Double? = stations
        .filter { s -> s.distanceM != null && s.distanceM <= STATION_M && s.prix != null && !s.rupture }
        .minByOrNull { it.distanceM!! }?.prix

    fun texteDecimal(v: Double, decimales: Int): String = "%.${decimales}f".format(Locale.ROOT, v).replace('.', ',')

    /** Le geste à envoyer ; null tant que les litres ou le compteur manquent, ou qu'un prix tapé est hors bornes. */
    fun geste(s: SaisiePlein): GesteAutoradio.Plein? {
        val l = litres(s.litres) ?: return null
        val k = km(s.km) ?: return null
        val p = if (s.prix.isEmpty()) null else (prix(s.prix) ?: return null)
        return GesteAutoradio.Plein(l, p, k)
    }

    /** « 40 L », « 42,57 L ». */
    fun litresTexte(l: Double): String = Textes.nombre(l, 2).removeSuffix(",00")

    /** La phrase de la confirmation. */
    fun detail(g: GesteAutoradio.Plein): String {
        val total = total(g.litres, g.prixLitre)
        val prix = g.prixLitre?.let { " à ${texteDecimal(it, 3)} €/L, soit ${Textes.nombre(total, 2)} €" }.orEmpty()
        return "${litresTexte(g.litres)} L$prix, au compteur ${Textes.entier(g.km)} km. Noté dans le carnet ; sans réseau, l'envoi attend et part plus tard."
    }
}

/**
 * Le pavé, par-dessus le carnet (comme le recalage) : les trois champs à gauche (touchés pour y taper), le total, Annuler /
 * Noter ; les chiffres et la virgule à droite. À l'ouverture, le prix de la station où l'on est ([chercheur]) remplace
 * le dernier prix tapé tant que la personne n'y a pas touché.
 */
@Composable
internal fun PavePlein(v: Vue, s: SaisiePlein, chercheur: ChercheurLieux?, carburant: Carburant) {
    if (chercheur != null) LaunchedEffect(Unit) {
        val r = runCatching { chercheur.stations(carburant) }.getOrNull()
        if (r is ReponseGeo.Ok) ReglesPlein.prixStation(r.valeur.stations)?.let { v.etat.prixStation(it) }
    }
    val litres = ReglesPlein.litres(s.litres)
    val prix = if (s.prix.isEmpty()) null else ReglesPlein.prix(s.prix)
    val geste = ReglesPlein.geste(s)
    // Croquis 172, planche D (« .d-plein ») : 12 autour, le pavé de chiffres fait 352.
    Row(Modifier.fillMaxSize().fondIgor(autoradio = true).padding(MARGE_ECRAN), horizontalArrangement = Arrangement.spacedBy(ECART_CARTES)) {
        Carte(Modifier.weight(1f).fillMaxHeight()) {
            // « .d-pf » : l'étiquette (17), 4 dessous, puis 8 entre les blocs.
            Titre("Plein fait", carburant.nom, bas = 0.dp)
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Champ(v, ChampPlein.Litres, "Litres", s.litres, "L", s.champ, faux = s.litres.isNotEmpty() && litres == null)
                Champ(v, ChampPlein.Prix, "Prix au litre", s.prix, "€/L", s.champ, faux = s.prix.isNotEmpty() && prix == null)
                Champ(v, ChampPlein.Km, "Compteur", s.km.toLongOrNull()?.let { Textes.entier(it) } ?: s.km, "km", s.champ, faux = s.km.isNotEmpty() && ReglesPlein.km(s.km) == null)
            }
            val total = litres?.let { ReglesPlein.total(it, prix) }
            // « .d-tot » : l'étiquette, puis le total en Rubik 38 et son « € » en petit.
            if (total != null) Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 20.dp), verticalAlignment = Alignment.Bottom) {
                Etiquette("Total", modifier = Modifier.alignByBaseline())
                Chiffre(Textes.nombre(total, 2), 38, modifier = Modifier.alignByBaseline().padding(start = 14.dp), interligne = 1.185f, tabulaire = false)
                Text("€", Modifier.alignByBaseline().padding(start = 5.dp), maxLines = 1, style = styleChiffre(20, Couleurs.pale))
            } else Texte("Les litres et le compteur suffisent ; le prix est facultatif.", 15, Couleurs.sourd, modifier = Modifier.padding(top = 10.dp), lignes = 1)
            Spacer(Modifier.weight(1f))
            // « .d-pb » : Annuler, puis le seul bouton plein de l'écran (ambre), un peu plus large ; 72 de haut.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Bouton("Annuler", modifier = Modifier.weight(1f).height(72.dp), taille = 18) { v.etat.fermePlein() }
                Bouton("Noter", Icone.Coche, actif = geste != null, plein = true, modifier = Modifier.weight(1.35f).height(72.dp), taille = 18) { geste?.let(v.geste) }
            }
        }
        Column(Modifier.width(352.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val lignes = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
            for (l in lignes) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in l) Touche(c, Modifier.weight(1f)) { v.etat.tapePlein(ToucheKm.Chiffre(c)) }
                }
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Touche(",", Modifier.weight(1f)) { v.etat.tapePlein(ToucheKm.Virgule) }
                Touche("0", Modifier.weight(1f)) { v.etat.tapePlein(ToucheKm.Chiffre("0")) }
                Touche("Effacer", Modifier.weight(1f), petit = true) { v.etat.tapePlein(ToucheKm.Retour) }
            }
        }
    }
}

/**
 * Un champ (« .d-ch ») : un fond sombre liseré de 68 (inchangé au croquis 175) ; celui où vont les touches est cerclé d'ambre (liseré, voile et anneau
 * de 3), avec le curseur après son chiffre. Une valeur hors bornes passe en rouge.
 */
@Composable
private fun Champ(v: Vue, c: ChampPlein, nom: String, valeur: String, unite: String, actif: ChampPlein, faux: Boolean) {
    val forme = RoundedCornerShape(15.dp)
    val choisi = c == actif
    val k = if (faux) Couleurs.rouge else Couleurs.ambre
    val fond = if (choisi || faux) Modifier.drawBehind {
        // L'anneau de 3 autour du champ choisi (« box-shadow: 0 0 0 3px »).
        // Un anneau, pas un aplat : le fond du champ ne reçoit que son voile de 9 %.
        val e = 3.dp.toPx()
        if (choisi) drawRoundRect(k.copy(alpha = 0.12f), Offset(-e / 2, -e / 2), Size(size.width + e, size.height + e), CornerRadius(16.5.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(e))
    }.clip(forme).background(k.copy(alpha = 0.09f)).border(1.dp, k.copy(alpha = 0.75f), forme)
    else Modifier.clip(forme).background(Color.Black.copy(alpha = 0.22f)).border(1.dp, Teintes.lisere, forme)
    Row(
        Modifier.fillMaxWidth().height(68.dp).then(fond).cible(nom) { v.etat.champPlein(c) }.padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Texte(nom, 17, if (choisi) Couleurs.texte else Couleurs.pale, modifier = Modifier.weight(1f), lignes = 1)
        Text(if (valeur.isEmpty()) Textes.VIDE else valeur, maxLines = 1, softWrap = false, style = styleChiffre(30, if (faux) Couleurs.rouge else Couleurs.texte, tabulaire = false).copy(letterSpacing = (-0.3f).sp))
        if (choisi) Box(Modifier.padding(start = 3.dp).size(width = 2.dp, height = 28.dp).background(Couleurs.ambre))
        Texte(unite, 14, Couleurs.sourd, lignes = 1, modifier = Modifier.padding(start = 7.dp).width(34.dp))
    }
}
