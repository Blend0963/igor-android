package work.igor.voiture.ecrans.route

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.commun.explorer.LieuLeLong
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.frise.Mots
import work.igor.theme.defileSansCouper
import work.igor.theme.fondIgor
import work.igor.voiture.ecrans.Cap
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Nombre
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.dessineTrait
import work.igor.voiture.ecrans.gorge
import work.igor.voiture.ecrans.pleine
import work.igor.voiture.ecrans.touche
import kotlin.math.roundToInt

/*
 * Croquis 248 : les Stations, le carburant et lui seul. À gauche la plus avantageuse (le détour compte), à droite les
 * autres. « Sur le trajet » vient du cœur, qui cherche sur la route du téléphone ; « Autour », des stations proches
 * d'igor-geo croisées avec les prix de l'État. Pictogramme de pompe, jamais de logo de marque.
 */

/** Les carburants de l'original ; [code] est celui que l'hôte passe à `car_fuel`. */
enum class Carburant(val nom: String, val code: String) {
    Gazole("Gazole", "gazole"), SP95E10("SP95-E10", "e10"), SP95("SP95", "sp95"), SP98("SP98", "sp98"), E85("E85", "e85"), GPLc("GPLc", "gplc");

    companion object {
        fun de(code: String?): Carburant = entries.firstOrNull { it.code == code } ?: Gazole
    }
}

/**
 * Une station ; [prix] en €/L (null : non communiqué) ; [detourMin] : le détour depuis la route, null s'il est inconnu ;
 * [ouvreA] et [fermee] : à l'heure de passage.
 */
data class StationTrouvee(
    val nom: String, val lat: Double, val lon: Double, val distanceM: Int?, val prix: Double?, val rupture: Boolean,
    val surLeTrajet: Boolean = false, val detourMin: Int? = null, val autoroute: Boolean = false, val fermee: Boolean = false, val ouvreA: String? = null,
)

/** Les stations et l'heure des prix de l'État (null : inconnue). */
data class PrixStations(val stations: List<StationTrouvee>, val majA: Long?)

/** Ce que la voiture dit de son réservoir ; rien quand elle ne donne pas son niveau. */
data class Reservoir(val litresAMettre: Int, val autonomieKm: Int?)

object ReglesStations {
    const val MAX = 20
    /** Le réservoir de la voiture visée (Peugeot 407), en litres. */
    const val RESERVOIR_L = 66
    /** Ce qu'une minute de détour coûte : le carburant du détour et un peu du temps. */
    private const val MINUTE_EUR = 0.20
    /** Le plein supposé pour comparer deux stations quand le niveau est inconnu. */
    private const val PLEIN_L = 45
    /** On ne vise pas une station au bout de l'autonomie. */
    private const val RESERVE_KM = 20
    private const val LOIN = Int.MAX_VALUE

    /** [niveau] : 0 à 100 (OBD 2F) ; [moyenne] : L/100 km, null tant qu'elle n'est pas calée sur de vrais pleins (l'autonomie serait fausse). */
    fun reservoir(niveau: Double?, moyenne: Double?): Reservoir? {
        val n = niveau?.takeIf { it > 0.0 && it <= 100.0 } ?: return null
        return Reservoir((RESERVOIR_L * (1 - n / 100)).roundToInt(), moyenne?.takeIf { it in 3.0..25.0 }?.let { (RESERVOIR_L * n / it / 10).roundToInt() * 10 })
    }

    /** Le même, déduit de l'autonomie que la voiture affiche. */
    fun reservoirBord(autonomieKm: Double?, conso: Double?): Reservoir? {
        val km = autonomieKm?.takeIf { it >= 0 } ?: return null
        val c = conso?.takeIf { it in 3.0..15.0 } ?: return null
        return Reservoir((RESERVOIR_L - km * c / 100).roundToInt().coerceIn(0, RESERVOIR_L), (km / 10).toInt() * 10)
    }

    private fun servie(s: StationTrouvee) = !s.rupture && !s.fermee

    /** Par distance ; sans prix, puis fermées ou en rupture à la fin. */
    fun ordre(l: List<StationTrouvee>): List<StationTrouvee> = l.sortedWith(compareBy({ !servie(it) }, { it.prix == null }, { it.distanceM ?: LOIN }))

    /** La moins coûteuse, détour compris, à portée du réservoir ; null : aucun prix. */
    fun avantageuse(l: List<StationTrouvee>, r: Reservoir? = null): StationTrouvee? {
        val litres = r?.litresAMettre?.takeIf { it >= 5 } ?: PLEIN_L
        val portee = r?.autonomieKm?.let { (it - RESERVE_KM) * 1000 } ?: LOIN
        return l.filter { servie(it) && it.prix != null && (it.distanceM ?: 0) <= portee }.minByOrNull { it.prix!! * litres + (it.detourMin ?: 0) * MINUTE_EUR }
    }

    /** La moyenne des prix de la liste (les stations servies). */
    fun moyenne(l: List<StationTrouvee>): Double? = l.filter(::servie).mapNotNull { it.prix }.takeIf { it.size >= 2 }?.average()

    /** Les euros gagnés sur ce plein, contre la moyenne de la liste ; null sous cinquante centimes. */
    fun gagne(s: StationTrouvee, l: List<StationTrouvee>, litres: Int): Double? = moyenne(l)?.let { (it - (s.prix ?: return null)) * litres }?.takeIf { it >= 0.5 }

    fun prix(s: StationTrouvee): String = when {
        s.rupture -> "rupture"
        s.prix == null -> "prix inconnu"
        else -> Mots.virgule(s.prix, 3)
    }

    /** « 27 km · détour 4 min », « 12 km · sur l'autoroute », « 61 km · ouvre à 06:00 ». */
    fun detail(s: StationTrouvee): String {
        val ou = when {
            s.fermee -> s.ouvreA?.let { "ouvre à $it" } ?: "fermée"
            s.autoroute || (s.surLeTrajet && s.detourMin != null) -> ReglesTrajet.ou(s.autoroute, (s.detourMin ?: 0).toDouble())
            (s.detourMin ?: 0) >= 1 -> "détour ${s.detourMin} min"
            else -> null
        }
        return listOfNotNull(s.distanceM?.let { ReglesChercher.distance(it) }, ou).joinToString(" · ")
    }

    fun lieu(s: StationTrouvee) = LieuTrouve(s.nom, "", s.lat, s.lon, s.distanceM)

    /** Une station trouvée le long de la route. */
    fun de(l: LieuLeLong, k: Carburant) = StationTrouvee(
        ReglesSurLeTrajet.nom(l), l.position.lat, l.position.lon, (l.km * 1000).roundToInt(), l.prix[k.code], false, true, l.detourMin.roundToInt(),
        l.autoroute, l.ouvert == false, l.ouvreA,
    )
}

sealed interface ListeStations {
    data object Repos : ListeStations
    data object EnCours : ListeStations
    data class Trouvees(val stations: List<StationTrouvee>, val majA: Long?) : ListeStations
    data class Refus(val phrase: String) : ListeStations
}

/** Ce que la fenêtre Stations garde. [carburant] : celui de la voiture, gardé par l'hôte ; [surTrajet] : guidé, sinon « Autour ». */
class EtatStations(guide: Boolean, carburant: Carburant = Carburant.Gazole) {
    var carburant by mutableStateOf(carburant)
    var surTrajet by mutableStateOf(guide)
    var choix by mutableStateOf(false)
    var liste by mutableStateOf<ListeStations>(ListeStations.Repos)

    suspend fun charge(ch: ChercheurLieux) {
        val c = carburant; val t = surTrajet
        liste = ListeStations.EnCours
        val r = if (!t) ch.stations(c) else when (val x = ch.leLong(listOf("carburant"))) {
            is ReponseGeo.Refus -> x
            is ReponseGeo.Ok -> ReponseGeo.Ok(PrixStations(x.valeur.map { ReglesStations.de(it, c) }, null))
        }
        if (c != carburant || t != surTrajet) return
        liste = when (r) {
            is ReponseGeo.Refus -> ListeStations.Refus(r.phrase)
            is ReponseGeo.Ok -> ListeStations.Trouvees(r.valeur.stations, r.valeur.majA)
        }
    }
}

/** La fenêtre Stations. [onGeste] : en étape (guidé) ou « Y aller » ; [onCarburant] : pour que l'hôte garde le choix. */
@Composable
fun Stations(
    etat: EtatStations, guide: Boolean, reservoir: Reservoir?,
    onGeste: (GesteTrajet) -> Unit, onFerme: () -> Unit,
    chercheur: ChercheurLieux? = null, onCarburant: (Carburant) -> Unit = {}, modifier: Modifier = Modifier,
) {
    // Le guidage s'arrête pendant que la fenêtre est là : il ne reste que « Autour ».
    LaunchedEffect(guide) { if (!guide) etat.surTrajet = false }
    if (chercheur != null) LaunchedEffect(etat.carburant, etat.surTrajet) { etat.charge(chercheur) }
    val geste = { s: StationTrouvee -> onGeste(ReglesChercher.geste(ReglesStations.lieu(s), guide, guide)) }
    Box(modifier.fillMaxSize().fondIgor(autoradio = true).padding(horizontal = 22.dp, vertical = 18.dp)) {
        Column(Modifier.fillMaxSize()) {
            EnTeteFenetre("Stations", reservoir?.autonomieKm?.let { "autonomie $it km" }.orEmpty(), onFerme) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (guide) Row(Modifier.height(68.dp).gorge(34.dp).padding(5.dp)) {
                        Cran("Sur le trajet", etat.surTrajet) { etat.surTrajet = true }
                        Cran("Autour", !etat.surTrajet) { etat.surTrajet = false }
                    }
                    Row(Modifier.height(68.dp).bosse(34.dp).touche("Carburant") { etat.choix = !etat.choix }.padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Canvas(Modifier.size(26.dp)) { dessineTrait(Trait.Pompe, VERT_CLAIR, Offset.Zero, size.minDimension, 1.7f) }
                        Mot(etat.carburant.nom, 20f)
                        Canvas(Modifier.size(20.dp)) { dessineTrait(Trait.Deplie, Tons.texte, Offset.Zero, size.minDimension, 1.7f) }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f).padding(top = 16.dp)) {
                when (val l = etat.liste) {
                    is ListeStations.Trouvees -> if (l.stations.isEmpty()) Dit(if (etat.surTrajet) "Aucune station trouvée sur la route" else "Aucune station trouvée autour") else Trouvees(l.stations, reservoir, guide, geste)
                    ListeStations.EnCours, ListeStations.Repos -> Dit(if (etat.surTrajet) "Recherche sur la route…" else "Recherche autour de la voiture…")
                    is ListeStations.Refus -> Dit(l.phrase, Couleurs.ambre)
                }
            }
        }
        if (etat.choix) Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClickLabel = "Fermer la liste") { etat.choix = false })
        AnimatedVisibility(etat.choix, Modifier.align(Alignment.TopEnd).padding(top = 80.dp), enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.width(250.dp).bosse(26.dp).padding(8.dp)) {
                for (c in Carburant.entries) Row(
                    Modifier.fillMaxWidth().height(68.dp).then(if (c == etat.carburant) Modifier.pleine(20.dp, Brush.verticalGradient(PILULE_GRISE)) else Modifier)
                        .touche(c.nom) { etat.choix = false; etat.carburant = c; onCarburant(c) }.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Mot(c.nom, 21f, if (c == etat.carburant) Tons.texte else Tons.gris) }
            }
        }
    }
}

@Composable
private fun Cran(nom: String, choisi: Boolean, onClick: () -> Unit) =
    Box(Modifier.fillMaxHeight().then(if (choisi) Modifier.pleine(29.dp, Brush.verticalGradient(PILULE_GRISE)) else Modifier).touche(nom, onClick = onClick).padding(horizontal = 24.dp), Alignment.Center) { Mot(nom, 19f, if (choisi) Tons.texte else Tons.gris) }

@Composable
private fun Dit(t: String, k: Color = Tons.gris) = Box(Modifier.fillMaxSize().bosse(24.dp), Alignment.Center) { Mot(t, 22f, k, lignes = 2) }

@Composable
private fun Trouvees(toutes: List<StationTrouvee>, reservoir: Reservoir?, guide: Boolean, geste: (StationTrouvee) -> Unit) {
    val ordre = ReglesStations.ordre(toutes)
    val mieux = ReglesStations.avantageuse(toutes, reservoir)
    val tete = mieux ?: ordre.first()
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(20.dp)) {
        Column(Modifier.width(500.dp).fillMaxHeight().bosse(26.dp, FOND_VERT).padding(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 26.dp)) {
            Cap(if (mieux != null) "La plus avantageuse" else "La plus proche")
            if (tete.prix != null && !tete.rupture) Nombre(ReglesStations.prix(tete), 92, "€/L", VERT_CLAIR, tailleUnite = 24f) else Mot(ReglesStations.prix(tete), 40f, Tons.gris, modifier = Modifier.padding(vertical = 20.dp))
            Mot(tete.nom, 30f, modifier = Modifier.padding(top = 8.dp))
            Mot("dans " + ReglesStations.detail(tete), 18f, Tons.gris)
            Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(50.dp), Alignment.CenterVertically) {
                val litres = reservoir?.litresAMettre?.takeIf { it >= 5 }
                val p = tete.prix?.takeIf { mieux != null }
                if (p != null && litres != null) {
                    Chiffre("le plein, $litres L", "${(p * litres).roundToInt()} €", Tons.texte)
                    ReglesStations.gagne(tete, toutes, litres)?.let { Chiffre("gagnés sur ce plein", "${Mots.virgule(it, 2)} €", VERT_CLAIR) }
                } else if (p != null) ReglesStations.moyenne(toutes)?.let { Chiffre("prix moyen de la liste", "${Mots.virgule(it, 3)} €", Tons.texte) }
            }
            BoutonPilule(if (guide) "Ajouter en étape" else "Y aller", PILULE_AMBRE, PILULE_ENCRE, Modifier.fillMaxWidth()) { geste(tete) }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val h = (maxHeight - 36.dp) / 4
            Column(Modifier.fillMaxSize().defileSansCouper(), Arrangement.spacedBy(12.dp)) { for (s in (ordre - tete).take(ReglesStations.MAX)) Ligne(s, guide, Modifier.fillMaxWidth().height(h)) { geste(s) } }
        }
    }
}

@Composable
private fun Chiffre(nom: String, valeur: String, k: Color) = Column { Mot(nom, 18f, Tons.gris); Nombre(valeur, 36, couleur = k) }

@Composable
private fun Ligne(s: StationTrouvee, guide: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.alpha(if (s.fermee || s.rupture) .5f else 1f).bosse(22.dp).padding(start = 24.dp, end = 16.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Mot(s.nom, 24f); Mot(ReglesStations.detail(s), 18f, Tons.gris, modifier = Modifier.padding(top = 3.dp)) }
        if (s.prix != null && !s.rupture) Nombre(ReglesStations.prix(s), 36, "€", tailleUnite = 18f) else Mot(ReglesStations.prix(s), 20f, if (s.rupture) Couleurs.rouge else Tons.gris)
        Box(Modifier.size(76.dp).pleine(38.dp, Brush.verticalGradient(PILULE_GRISE), Color(0x66000000)).touche((if (guide) "Ajouter en étape : " else "Y aller : ") + s.nom, onClick = onClick), Alignment.Center) {
            Canvas(Modifier.size(34.dp)) { dessineTrait(if (guide) Trait.Lieu else Trait.Nav, Couleurs.ambre, Offset.Zero, size.minDimension, 1.7f) }
        }
    }
}
