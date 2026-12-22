package work.igor.voiture.ecrans.route

import work.igor.theme.fondEcran
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import work.igor.commun.guidage.GesteTrajet
import work.igor.voiture.ecrans.BoutonPicto
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Grand
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.commun.guidage.frise.Mots

/*
 * Croquis 68, écran 6b : les Stations (inventaire n° 29 et 30). La liste d'Igor (`car_nearby`, détour en minutes le
 * long du trajet quand on est guidé) croisée avec les prix de l'État (`car_fuel`) : l'hôte la fournit par
 * [ChercheurLieux.stations]. Trois tris (« sur le trajet » guidé seulement), le carburant d'un toucher, prix à trois
 * décimales, la moins chère en vert, « rupture » en rouge, « Étape » sur chaque ligne quand on est guidé.
 * Pictogramme de pompe, jamais de logo de marque.
 */

/** Les carburants de l'original ; [code] est celui que l'hôte passe à `car_fuel`. */
enum class Carburant(val nom: String, val code: String) {
    Gazole("Gazole", "gazole"), SP95E10("SP95-E10", "e10"), SP95("SP95", "sp95"), SP98("SP98", "sp98"), E85("E85", "e85"), GPLc("GPLc", "gplc");

    companion object {
        fun de(code: String?): Carburant = entries.firstOrNull { it.code == code } ?: Gazole
    }
}

/** Une station ; [prix] en €/L (null : non communiqué) ; [detourMin] : le détour guidé, null s'il est inconnu. */
data class StationTrouvee(
    val nom: String, val lat: Double, val lon: Double, val distanceM: Int?, val prix: Double?, val rupture: Boolean,
    val surLeTrajet: Boolean = false, val detourMin: Int? = null,
)

/** Les stations et l'heure des prix de l'État (null : inconnue). */
data class PrixStations(val stations: List<StationTrouvee>, val majA: Long?)

enum class TriStations(val nom: String) { SurLeTrajet("sur le trajet"), PlusProches("plus proches"), MoinsCheres("moins chères") }

object ReglesStations {
    const val MAX = 12

    fun tris(guide: Boolean): List<TriStations> = if (guide) TriStations.entries else listOf(TriStations.PlusProches, TriStations.MoinsCheres)
    fun triParDefaut(guide: Boolean): TriStations = if (guide) TriStations.SurLeTrajet else TriStations.PlusProches
    fun triValable(t: TriStations, guide: Boolean): TriStations = if (t in tris(guide)) t else triParDefaut(guide)

    private fun sansPrix(s: StationTrouvee) = s.rupture || s.prix == null
    private const val LOIN = Int.MAX_VALUE

    /** La rupture toujours à la fin (rien à y prendre). */
    fun trie(l: List<StationTrouvee>, t: TriStations): List<StationTrouvee> = when (t) {
        TriStations.PlusProches -> l.sortedWith(compareBy({ it.rupture }, { it.distanceM ?: LOIN }))
        TriStations.MoinsCheres -> l.sortedWith(compareBy({ it.rupture }, { it.prix == null }, { it.prix ?: 0.0 }, { it.distanceM ?: LOIN }))
        TriStations.SurLeTrajet -> l.sortedWith(
            compareBy({ it.rupture }, { !it.surLeTrajet }, { if (it.surLeTrajet) it.distanceM ?: LOIN else it.detourMin ?: LOIN }, { it.distanceM ?: LOIN }),
        )
    }

    /** La moins chère de celles qui ont du carburant : en vert. */
    fun moinsChere(l: List<StationTrouvee>): StationTrouvee? = l.filter { !sansPrix(it) }.minByOrNull { it.prix!! }

    fun prix(s: StationTrouvee): String = when {
        s.rupture -> "rupture"
        s.prix == null -> "prix non communiqué"
        else -> Mots.virgule(s.prix, 3)
    }

    /** « sur le trajet · +1 min », « +6 min » ; hors guidage, rien. */
    fun detail(s: StationTrouvee, guide: Boolean): String {
        if (!guide) return ""
        val detour = s.detourMin?.let { if (it <= 0) "0 min" else "+$it min" }
        return if (s.surLeTrajet) listOfNotNull("sur le trajet", detour).joinToString(" · ") else detour.orEmpty()
    }

    /** « prix de l'État · il y a 40 min ». */
    fun source(majA: Long?, maintenant: Long): String {
        if (majA == null) return "prix de l'État"
        val min = ((maintenant - majA) / 60_000).coerceAtLeast(0)
        val age = when {
            min < 1 -> "à l'instant"
            min < 60 -> "il y a $min min"
            else -> "il y a ${min / 60} h"
        }
        return "prix de l'État · $age"
    }

    fun lieu(s: StationTrouvee) = LieuTrouve(s.nom, "", s.lat, s.lon, s.distanceM)
}

sealed interface ListeStations {
    data object Repos : ListeStations
    data object EnCours : ListeStations
    data class Trouvees(val stations: List<StationTrouvee>, val majA: Long?) : ListeStations
    data class Refus(val phrase: String) : ListeStations
}

/** Ce que la fenêtre Stations garde. [carburant] : celui de la voiture, gardé par l'hôte. */
class EtatStations(guide: Boolean, carburant: Carburant = Carburant.Gazole) {
    var carburant by mutableStateOf(carburant)
    var tri by mutableStateOf(ReglesStations.triParDefaut(guide))
    var liste by mutableStateOf<ListeStations>(ListeStations.Repos)

    suspend fun charge(ch: ChercheurLieux) {
        val c = carburant
        liste = ListeStations.EnCours
        val r = ch.stations(c)
        if (c != carburant) return
        liste = when (r) {
            is ReponseGeo.Refus -> ListeStations.Refus(r.phrase)
            is ReponseGeo.Ok -> ListeStations.Trouvees(r.valeur.stations.take(ReglesStations.MAX), r.valeur.majA)
        }
    }
}

/**
 * La fenêtre Stations. [maintenant] : l'heure de l'autoradio (l'âge des prix) ; [onGeste] : « y aller » (un toucher
 * sur la ligne) ou « en étape » (guidé) ; [onCarburant] : pour que l'hôte garde le choix.
 */
@Composable
fun Stations(
    etat: EtatStations, guide: Boolean, maintenant: Long,
    onGeste: (GesteTrajet) -> Unit, onFerme: () -> Unit,
    chercheur: ChercheurLieux? = null, onCarburant: (Carburant) -> Unit = {}, modifier: Modifier = Modifier,
) {
    if (chercheur != null) LaunchedEffect(etat.carburant) { etat.charge(chercheur) }
    val tri = ReglesStations.triValable(etat.tri, guide)
    Column(modifier.fillMaxSize().background(fondEcran(autoradio = true)).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().height(CIBLE), verticalAlignment = Alignment.CenterVertically) {
            BoutonPicto("Fermer les stations", Icone.Retour, onClick = onFerme)
            Texte("Stations", 26, modifier = Modifier.padding(start = 14.dp), lignes = 1)
            val majA = (etat.liste as? ListeStations.Trouvees)?.majA
            Texte(ReglesStations.source(majA, maintenant), 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 10.dp, top = 6.dp).weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in Carburant.entries) {
                    Puce(c.nom, c == etat.carburant, Couleurs.vert, if (c == Carburant.Gazole) TracesRoute.POMPE else null) {
                        etat.carburant = c
                        onCarburant(c)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in ReglesStations.tris(guide)) Puce(t.nom, t == tri, Couleurs.cyan) { etat.tri = t }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (val l = etat.liste) {
                is ListeStations.Trouvees ->
                    if (l.stations.isEmpty()) Texte("Aucune station dans les environs pour ce carburant.", 17, Couleurs.pale, modifier = Modifier.padding(top = 12.dp))
                    else {
                        val verte = ReglesStations.moinsChere(l.stations)
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            for (s in ReglesStations.trie(l.stations, tri)) LigneStation(s, s == verte, guide, onGeste)
                        }
                    }
                ListeStations.EnCours, ListeStations.Repos -> Texte("Les stations autour de la voiture…", 17, Couleurs.pale, modifier = Modifier.padding(top = 12.dp))
                is ListeStations.Refus -> Texte(l.phrase, 17, Couleurs.ambre, modifier = Modifier.padding(top = 12.dp), lignes = 3)
            }
        }
    }
}

/** Une puce choisissable (carburant, tri) : 60 de haut. */
@Composable
private fun Puce(nom: String, choisie: Boolean, k: Color, trace: String? = null, onClick: () -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    Row(
        Modifier.height(CIBLE).widthIn(min = CIBLE).clip(forme).background(if (choisie) Couleurs.teinte(k, 0.22f) else Couleurs.carte2)
            .border(1.dp, if (choisie) k.copy(alpha = 0.6f) else Couleurs.trait, forme).cible(nom, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (trace != null && choisie) PictoTrace(trace, k, 18.dp, Modifier.padding(end = 6.dp))
        Texte(nom, 15, if (choisie) k else Couleurs.texte, lignes = 1)
    }
}

@Composable
private fun LigneStation(s: StationTrouvee, verte: Boolean, guide: Boolean, onGeste: (GesteTrajet) -> Unit) {
    val lieu = ReglesStations.lieu(s)
    Column {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).cible("Y aller : ${s.nom}") { onGeste(ReglesChercher.geste(lieu, false, guide)) }, verticalAlignment = Alignment.CenterVertically) {
                PictoTrace(TracesRoute.POMPE, if (verte) Couleurs.vert else Couleurs.pale, 24.dp, Modifier.padding(start = 6.dp, end = 14.dp))
                Column(Modifier.weight(1f)) {
                    Texte(s.nom, 18, lignes = 1)
                    val d = ReglesStations.detail(s, guide)
                    if (d.isNotEmpty()) Texte(d, 13, Couleurs.pale, lignes = 1)
                }
                val p = ReglesStations.prix(s)
                when {
                    s.rupture -> Texte(p, 17, Couleurs.rouge, lignes = 1)
                    s.prix == null -> Texte(p, 15, Couleurs.sourd, lignes = 1)
                    else -> Grand(p, "€/L", 28, if (verte) Couleurs.vert else Couleurs.texte)
                }
                Texte(ReglesChercher.distance(s.distanceM), 15, Couleurs.pale, lignes = 1, modifier = Modifier.width(84.dp).padding(start = 12.dp))
            }
            if (guide) {
                Spacer(Modifier.width(10.dp))
                PetitBouton("Étape", TracesRoute.ETAPE) { onGeste(ReglesChercher.geste(lieu, true, true)) }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))
    }
}

