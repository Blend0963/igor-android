package work.igor.voiture.ecrans.route

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.commun.explorer.LieuLeLong
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.frise.IconeFrise
import work.igor.commun.guidage.frise.Mots
import work.igor.theme.fondIgor
import work.igor.voiture.ecrans.BoutonPicto
import work.igor.voiture.ecrans.Cap
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Nombre
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.degradeCss
import work.igor.voiture.ecrans.dessineTrait
import work.igor.voiture.guidage.Boutons
import java.time.ZoneId

/*
 * Croquis 248 : « Trajet ». En haut, la route jusqu'à l'arrivée (alertes, aires, péages, étapes) ; dessous, trois pauses
 * au plus. L'autoradio n'a pas la route du téléphone : les commerces viennent du cœur (`POST /site/app/guidage/le-long`),
 * qui cherche sur la route que le téléphone lui a confiée ; les aires de la trame se montrent sans l'attendre.
 */

object ReglesSurLeTrajet {
    const val INDISPONIBLE = "Recherche sur le trajet indisponible"
    const val SANS_GUIDAGE = "Aucun guidage du téléphone en cours"

    /** Le nom montré : le nom, sinon la marque, sinon le genre. */
    fun nom(l: LieuLeLong): String = l.nom.ifBlank { l.marque.ifBlank { l.genre.un } }

    fun etape(l: LieuLeLong): GesteTrajet = GesteTrajet.Etape(l.position.lat, l.position.lon, Boutons.nom(nom(l)))
}

/** Ce que la fenêtre garde : les lieux trouvés, et le refus du cœur quand rien n'est venu. */
class EtatSurLeTrajetAutoradio(val carburant: String = "gazole") {
    var lieux by mutableStateOf<List<LieuLeLong>>(emptyList())
    var enCours by mutableStateOf(false)
    var refus by mutableStateOf<String?>(null)

    suspend fun charge(ch: ChercheurLieux) {
        enCours = true; refus = null
        var vus = emptyList<LieuLeLong>()
        for (d in ReglesTrajet.DEMANDES) when (val r = ch.leLong(d)) {
            is ReponseGeo.Refus -> refus = r.phrase
            is ReponseGeo.Ok -> { vus = vus + r.valeur; lieux = vus }
        }
        enCours = false
    }
}

/** La fenêtre « Trajet » ; [onGeste] : l'étape à ajouter (l'hôte ferme la fenêtre et revient au guidage). */
@Composable
fun FenetreSurLeTrajet(
    etat: EtatSurLeTrajetAutoradio, trajet: VueTrajet?, maintenant: Long, fuseau: ZoneId, onGeste: (GesteTrajet) -> Unit, onFerme: () -> Unit,
    chercheur: ChercheurLieux? = null, modifier: Modifier = Modifier,
) {
    if (chercheur != null) LaunchedEffect(etat) { etat.charge(chercheur) }
    val pauses = ReglesTrajet.pauses(trajet, etat.lieux, etat.carburant, maintenant)
    Column(modifier.fillMaxSize().fondIgor(autoradio = true).padding(horizontal = 22.dp, vertical = 18.dp)) {
        EnTeteFenetre("Trajet", trajet?.destination.orEmpty(), onFerme) {
            if (trajet != null) Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                Nombre(Mots.heure(trajet.arrivee, fuseau), 30, "arrivée", tailleUnite = 19f)
                Nombre(ReglesTrajet.km(trajet.resteM), 30, "km", tailleUnite = 19f)
                val p = ReglesTrajet.peage(trajet)
                if (p.isNotEmpty()) Nombre(p, 30, "de péage", tailleUnite = 19f)
            }
        }
        if (trajet != null) Bande(trajet, ReglesTrajet.bande(trajet, pauses), Mots.heure(maintenant, fuseau), Mots.heure(trajet.arrivee, fuseau), Modifier.fillMaxWidth().padding(top = 14.dp).height(150.dp))
        Cap("Prochaines pauses", Modifier.padding(start = 4.dp, top = 18.dp, bottom = 12.dp))
        if (pauses.isEmpty()) {
            val dit = when { etat.enCours -> "Recherche sur la route…"; etat.refus != null -> etat.refus!!; else -> "Aucune pause trouvée sur la route" }
            Box(Modifier.fillMaxWidth().weight(1f).bosse(24.dp), Alignment.Center) { Mot(dit, 22f, if (etat.refus != null && !etat.enCours) Couleurs.ambre else Tons.gris, lignes = 2) }
        } else Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(16.dp)) {
            pauses.forEachIndexed { i, p -> CartePause(p, i == 0, Modifier.weight(1f).fillMaxHeight()) { onGeste(p.etape) } }
            repeat(ReglesTrajet.PAUSES - pauses.size) { Box(Modifier.weight(1f)) }
        }
    }
}

/** L'en-tête de Trajet et de Stations : le retour, le titre, ce qu'il précise, et [droite]. */
@Composable
internal fun EnTeteFenetre(titre: String, precise: String, onFerme: () -> Unit, droite: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().height(72.dp), verticalAlignment = Alignment.CenterVertically) {
        BoutonPicto("Fermer $titre", Icone.Retour, modifier = Modifier.width(72.dp), large = true, onClick = onFerme)
        Mot(titre, 34f, modifier = Modifier.padding(start = 18.dp))
        Mot(precise, 20f, Tons.gris, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp).weight(1f))
        droite()
    }
}

internal val FOND_VERT: Brush = degradeCss(160f, listOf(Color(0xFF3D4A42), Color(0xFF2D332F)))

@Composable
private fun CartePause(p: PauseTrajet, premiere: Boolean, modifier: Modifier, onEtape: () -> Unit) {
    Column(modifier.bosse(24.dp, if (premiere) FOND_VERT else null).padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Nombre(ReglesTrajet.km((p.km * 1000).toInt()), 46, "km", tailleUnite = 18f, modifier = Modifier.weight(1f))
            p.min?.let { Mot(Mots.duree(it), 19f, Tons.gris, modifier = Modifier.padding(bottom = 8.dp)) }
        }
        Mot(p.nom, 26f)
        Mot(p.ou, 18f, Tons.gris)
        Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
            for (s in p.services) Column {
                Canvas(Modifier.size(28.dp)) { dessineTrait(s.icone, VERT_CLAIR, Offset.Zero, size.minDimension, 1.7f) }
                Mot(s.texte, 17f, modifier = Modifier.padding(top = 5.dp))
            }
        }
        BoutonPilule("Ajouter en étape", if (premiere) PILULE_AMBRE else PILULE_GRISE, if (premiere) PILULE_ENCRE else Tons.texte, Modifier.fillMaxWidth(), onEtape)
    }
}

/** La route, droite, de la voiture à l'arrivée : violette jusqu'à la dernière étape, turquoise ensuite. */
@Composable
private fun Bande(v: VueTrajet, jetons: List<JetonTrajet>, depart: String, arrivee: String, modifier: Modifier) {
    BoxWithConstraints(modifier.bosse(24.dp)) {
        val debut = 38.dp; val long = maxWidth - debut * 2
        Canvas(Modifier.fillMaxSize()) {
            val x0 = debut.toPx(); val l = long.toPx(); val y = size.height / 2; val e = 9.dp.toPx()
            fun trait(a: Double, b: Double, k: Color) = drawLine(k, Offset(x0 + l * a.toFloat(), y), Offset(x0 + l * b.toFloat(), y), e)
            val etape = jetons.lastOrNull { it.icone == IconeFrise.Etape }?.x ?: 0.0
            trait(0.0, etape, work.igor.voiture.ecrans.route.CouleursRoute.etape)
            trait(etape, 1.0, work.igor.voiture.ecrans.route.CouleursRoute.arrivee)
            for (j in jetons) j.fin?.let { trait(j.x, it, Couleurs.rouge) }
            val r = 26.dp.toPx(); val a = 2.5.dp.toPx()
            for (j in jetons) jeton(j.icone, Offset(x0 + l * j.x.toFloat(), y), r, a, 1f)
            jeton(IconeFrise.Arrivee, Offset(x0 + l, y), r, a, 1f)
            jeton(IconeFrise.Arrivee, Offset(x0, y), r, a, 1f, dessin = Trait.Auto)
        }
        @Composable fun mots(x: Double, dessus: String, dessous: String, k: Color = Tons.gris) {
            val w = 132.dp
            Column(Modifier.offset(x = debut + long * x.toFloat() - w / 2).width(w).fillMaxHeight().padding(vertical = 18.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                Nombre(dessus, 17); Mot(dessous, 16f, k)
            }
        }
        mots(0.0, "", depart)
        for (j in jetons) mots(j.x, j.dessus, j.dessous, if (j.fin != null) Color(0xFFFF9A90) else Tons.gris)
        mots(1.0, "${ReglesTrajet.km(v.resteM)} km", arrivee)
    }
}
