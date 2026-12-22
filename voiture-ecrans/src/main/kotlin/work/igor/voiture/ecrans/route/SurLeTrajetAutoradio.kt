package work.igor.voiture.ecrans.route

import work.igor.theme.defileSansCouper
import work.igor.voiture.ecrans.relief
import work.igor.theme.creux
import work.igor.theme.verre
import work.igor.theme.fondIgor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.commun.explorer.LieuLeLong
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.frise.Mots
import work.igor.voiture.ecrans.BoutonPicto
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.guidage.Boutons
import kotlin.math.roundToInt

/*
 * Croquis 157, planche B : « Sur le trajet » à l'autoradio. L'autoradio n'a pas la route du téléphone (seulement la
 * trame) : il demande au cœur (`POST /site/app/guidage/le-long`), qui cherche sur la route que le téléphone lui a
 * confiée. Quatre genres, « ouvert à mon passage » toujours actif (les fermés restent en bas, grisés), « + » ajoute
 * l'étape et revient au guidage. La bande de droite est un schéma (la route droite, les lieux à leur kilomètre), pas
 * une carte.
 */

/** Les quatre genres de l'autoradio et ce qu'ils demandent à igor-geo (4 au plus, comme le cœur l'accepte). */
enum class GenreAutoradio(val nom: String, val cles: List<String>, val trace: String?) {
    Carburant("Carburant", listOf("carburant"), TracesRoute.POMPE),
    Bornes("Bornes", listOf("bornes"), TracesSurLeTrajet.ECLAIR),
    Aires("Aires", listOf("aires"), null),
    Pause("Pause", listOf("boulangeries", "cafes", "restos", "toilettes"), null),
}

internal object TracesSurLeTrajet {
    /** Un éclair (Material Design Icons « flash », Apache 2.0). */
    const val ECLAIR = "M7,2V13H10V22L17,10H13L17,2H7Z"
    /** « + » (Material Design Icons « plus », Apache 2.0). */
    const val PLUS = "M19,13H13V19H11V13H5V11H11V5H13V11H19V13Z"
}

object ReglesSurLeTrajet {
    const val PORTEE_KM = 150
    const val INDISPONIBLE = "Sur le trajet n'est pas disponible."
    const val SANS_GUIDAGE = "Pas de guidage du téléphone en cours."

    /** Les ouverts (ou peut-être) d'abord, par kilomètre ; les fermés à votre passage en bas. */
    fun ordre(l: List<LieuLeLong>): List<LieuLeLong> = l.sortedWith(compareBy({ it.ouvert == false }, { it.km }))

    /** « Ouvert · sur l'autoroute », « Ouvre à 06:00 · +6 min », « Peut-être fermé » (horaires inconnus). */
    fun detail(l: LieuLeLong): String {
        val ouverture = when (l.ouvert) {
            true -> "Ouvert"
            false -> l.ouvreA?.let { "Ouvre à $it" } ?: "Fermé à votre passage"
            null -> "Peut-être fermé"
        }
        val ou = when {
            l.autoroute -> "sur l'autoroute"
            l.detourMin >= 1.0 -> "+${l.detourMin.roundToInt()} min"
            else -> null
        }
        return listOfNotNull(ouverture, ou).joinToString(" · ")
    }

    /** Le prix du carburant de la voiture, « 1,82 € » ; rien hors carburant ou sans prix. */
    fun prix(l: LieuLeLong, carburant: String): String = l.prix[carburant]?.let { "${Mots.virgule(it, 2)} €" }.orEmpty()

    fun km(l: LieuLeLong): String = l.km.roundToInt().coerceAtLeast(0).toString()

    /** Le nom montré : le nom, sinon la marque, sinon le genre. */
    fun nom(l: LieuLeLong): String = l.nom.ifBlank { l.marque.ifBlank { l.genre.un } }

    /** « + » : une étape sur le chemin. */
    fun etape(l: LieuLeLong): GesteTrajet = GesteTrajet.Etape(l.position.lat, l.position.lon, Boutons.nom(nom(l)))
}

sealed interface ListeSurLeTrajet {
    data object EnCours : ListeSurLeTrajet
    data class Trouves(val lieux: List<LieuLeLong>) : ListeSurLeTrajet
    data class Refus(val phrase: String) : ListeSurLeTrajet
}

/** Ce que la fenêtre garde : le genre choisi et la liste. [carburant] : le code du carburant de la voiture. */
class EtatSurLeTrajetAutoradio(genre: GenreAutoradio = GenreAutoradio.Carburant, val carburant: String = "gazole") {
    var genre by mutableStateOf(genre)
    var liste by mutableStateOf<ListeSurLeTrajet>(ListeSurLeTrajet.EnCours)

    suspend fun charge(ch: ChercheurLieux) {
        val g = genre
        liste = ListeSurLeTrajet.EnCours
        val r = ch.leLong(g.cles)
        if (g != genre) return
        liste = when (r) {
            is ReponseGeo.Refus -> ListeSurLeTrajet.Refus(r.phrase)
            is ReponseGeo.Ok -> ListeSurLeTrajet.Trouves(ReglesSurLeTrajet.ordre(r.valeur))
        }
    }
}

/** La fenêtre « Sur le trajet » ; [onGeste] : l'étape à ajouter (l'hôte ferme la fenêtre et revient au guidage). */
@Composable
fun FenetreSurLeTrajet(
    etat: EtatSurLeTrajetAutoradio, onGeste: (GesteTrajet) -> Unit, onFerme: () -> Unit,
    chercheur: ChercheurLieux? = null, modifier: Modifier = Modifier,
) {
    if (chercheur != null) LaunchedEffect(etat.genre) { etat.charge(chercheur) }
    val lieux = (etat.liste as? ListeSurLeTrajet.Trouves)?.lieux.orEmpty()
    Row(modifier.fillMaxSize().fondIgor(autoradio = true).padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(0.46f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().height(CIBLE), verticalAlignment = Alignment.CenterVertically) {
                BoutonPicto("Fermer Sur le trajet", Icone.Retour, onClick = onFerme)
                Texte("Sur le trajet", 26, poids = FontWeight.Medium, modifier = Modifier.padding(start = 14.dp).weight(1f), lignes = 1)
                Texte("${ReglesSurLeTrajet.PORTEE_KM} km", 14, Couleurs.pale, lignes = 1)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (g in GenreAutoradio.entries) PuceGenre(g, g == etat.genre, Modifier.weight(1f)) { etat.genre = g }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (val l = etat.liste) {
                    is ListeSurLeTrajet.Trouves ->
                        if (l.lieux.isEmpty()) Texte("Rien d'ouvert sur les ${ReglesSurLeTrajet.PORTEE_KM} prochains km.", 17, Couleurs.pale, modifier = Modifier.padding(top = 12.dp))
                        else Column(Modifier.fillMaxSize().defileSansCouper()) {
                            for (x in l.lieux) LigneSurLeTrajet(x, etat.carburant, onGeste)
                        }
                    ListeSurLeTrajet.EnCours -> Texte("Igor cherche sur la route…", 17, Couleurs.pale, modifier = Modifier.padding(top = 12.dp))
                    is ListeSurLeTrajet.Refus -> Texte(l.phrase, 17, Couleurs.ambre, modifier = Modifier.padding(top = 12.dp), lignes = 3)
                }
            }
        }
        BandeTrajet(lieux, Modifier.weight(0.54f).fillMaxHeight())
    }
}

@Composable
private fun PuceGenre(g: GenreAutoradio, choisie: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Column(
        // Croquis 175 : la puce choisie est un verre allumé (comme les tris des stations), plus un aplat.
        modifier.height(64.dp).then(if (choisie) Modifier.verre(14.dp, allume = Couleurs.cyan) else Modifier.relief(14.dp)).cible(g.nom, onClick = onClick).padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        val k = if (choisie) Couleurs.cyan else Couleurs.texte
        if (g.trace != null) PictoTrace(g.trace, if (choisie) Couleurs.cyan else Couleurs.ambre, 18.dp)
        Texte(g.nom, 16, k, lignes = 1)
    }
}

@Composable
private fun LigneSurLeTrajet(l: LieuLeLong, carburant: String, onGeste: (GesteTrajet) -> Unit) {
    val ferme = l.ouvert == false
    val k = if (ferme) Couleurs.sourd else Couleurs.texte
    val nom = ReglesSurLeTrajet.nom(l)
    Column {
        Row(Modifier.fillMaxWidth().height(76.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Texte(ReglesSurLeTrajet.km(l), 26, k, lignes = 1)
                Texte("km", 12, Couleurs.pale, lignes = 1)
            }
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Texte(nom, 18, k, lignes = 1)
                Texte(ReglesSurLeTrajet.detail(l), 14, if (ferme) Couleurs.sourd else Couleurs.pale, lignes = 1)
            }
            val p = ReglesSurLeTrajet.prix(l, carburant)
            if (p.isNotEmpty()) Texte(p, 20, if (ferme) Couleurs.sourd else Couleurs.texte, poids = FontWeight.Medium, lignes = 1, modifier = Modifier.padding(horizontal = 8.dp))
            val forme = RoundedCornerShape(12.dp)
            Box(
                Modifier.size(64.dp).relief(12.dp)
                    .cible("Ajouter $nom comme étape") { onGeste(ReglesSurLeTrajet.etape(l)) },
                contentAlignment = Alignment.Center,
            ) { PictoTrace(TracesSurLeTrajet.PLUS, Couleurs.cyan, 26.dp) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))
    }
}

/** La route droite, la voiture en bas, chaque lieu à son kilomètre (sur 150 km) : un schéma, pas une carte. */
@Composable
private fun BandeTrajet(lieux: List<LieuLeLong>, modifier: Modifier) {
    val forme = RoundedCornerShape(16.dp)
    Box(modifier.creux(16.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val bas = Offset(size.width * 0.18f, size.height * 0.92f)
            val haut = Offset(size.width * 0.86f, size.height * 0.06f)
            fun a(f: Float) = Offset(bas.x + (haut.x - bas.x) * f, bas.y + (haut.y - bas.y) * f)
            drawLine(Couleurs.trait, bas, haut, strokeWidth = 46.dp.toPx(), cap = StrokeCap.Round)
            drawLine(Couleurs.cyan, bas, haut, strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
            for (l in lieux) {
                val f = (l.km / ReglesSurLeTrajet.PORTEE_KM).toFloat().coerceIn(0.03f, 1f)
                val c = if (l.ouvert == false) Color(0xFF8A6A3A) else Couleurs.ambre
                drawCircle(c, 13.dp.toPx(), a(f))
                drawCircle(Couleurs.fond, 4.dp.toPx(), a(f))
            }
            drawCircle(Couleurs.texte.copy(alpha = 0.25f), 18.dp.toPx(), bas)
            drawCircle(Couleurs.cyan, 8.dp.toPx(), bas)
        }
        Texte("schéma : la route devant vous", 12, Couleurs.sourd, lignes = 1, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp))
    }
}
