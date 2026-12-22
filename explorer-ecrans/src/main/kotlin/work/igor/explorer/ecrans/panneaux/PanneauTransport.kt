package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.semantics
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.FavoriTransport
import work.igor.commun.explorer.Favoris
import work.igor.commun.explorer.SourceFavoris
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.PlaquesArrets
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.basculeGarde
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Epingle
import work.igor.explorer.ecrans.ui.hex
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.PlaqueStation
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Sorties
import work.igor.explorer.ecrans.ui.Texte

/**
 * Une gare ou un arrêt (croquis 59, image 5) : les pastilles des lignes à leurs couleurs officielles, le nom, les
 * prochains passages en temps réel (relus toutes les 30 s par LiaisonTrajets), les perturbations, la phrase d'Igor,
 * puis À pied · Garder · Partager · Billet (les gares de train).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PanneauTransport(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val t = etat.transports
    val station by t.station.collectAsState()
    val departs by t.departs.collectAsState()
    val position by t.position.collectAsState()
    val nom by t.nom.collectAsState()
    val presse = LocalClipboardManager.current
    val contexte = LocalContext.current
    val mes by etat.chercher.mesLieux.collectAsState()
    val titre = t.titre()
    // Les minutes se recomptent toutes les 5 s depuis l'heure de chaque passage (un passage parti ne reste pas « dans 5 min »).
    val maintenant by produceState(t.maintenant(), departs) { while (true) { value = t.maintenant(); kotlinx.coroutines.delay(5_000) } }
    // Les transports favoris (croquis 161) : l'étoile d'un sens, et ce qu'elle vient de faire (4 s).
    val ici = position
    val favoris by (SourceFavoris.magasin?.favoris ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList())).collectAsState()
    var mot by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(mot) { if (mot != null) { kotlinx.coroutines.delay(4_000); mot = null } }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // Croquis 159 B : la plaque de la station (la lettre du mode, toutes ses lignes), le nom, d'où viennent les passages.
            station?.let { s -> PlaqueStation(PlaquesArrets.de(s, 18.0), Modifier.padding(bottom = 6.dp), Gares.sousTitre(s)) }
            Texte(titre, Couleurs.texte, 20.sp)
            station?.let { Texte(Gares.sousTitre(it), Couleurs.pale, 13.sp) }
            luChez(t)?.let { Texte(it, Couleurs.sourd, 12.5.sp, lignes = 1) }
        }
    }

    Section("Prochains passages · temps réel")
    val d = departs
    when {
        d == null -> Mot("Lecture des passages…")
        !d.actif -> Mot("Les passages en temps réel ne sont pas réglés dans les options d'Igor.")
        else -> {
            val aJour = Gares.aJour(d.departs, maintenant)
            val rangees = Gares.parLigne(Gares.rangees(aJour))
            val sans = Gares.sansPassage(aJour, d.lignes)
            if (rangees.isEmpty() && sans.isEmpty()) Mot(if (!d.ok) "Départs indisponibles pour l'instant." else "Pas de départ dans les deux heures.")
            else if (rangees.isEmpty()) Mot("Pas de départ dans les deux heures.")
            else Bloc {
                rangees.forEachIndexed { i, r ->
                    // Les deux sens d'une ligne l'un sous l'autre : la pastille une fois (croquis 161, A).
                    val cleLigne = { x: work.igor.commun.explorer.RangeeDepart -> x.ligne.ifBlank { x.pastille.texte } }
                    val memeLigne = i > 0 && cleLigne(rangees[i - 1]).equals(cleLigne(r), ignoreCase = true)
                    Rangee(derniere = i == rangees.lastIndex) {
                        Box(Modifier.widthIn(min = PASTILLE_DP.dp)) { if (!memeLigne) PastilleLigne(r.pastille) }
                        Texte(r.direction, Couleurs.texte, 15.5.sp, Modifier.weight(1f), lignes = 1)
                        Texte(r.premier + if (r.retardMin > 0) " +${r.retardMin}" else "", if (r.tempsReel) Couleurs.vert else Couleurs.texte, 15.5.sp)
                        Texte(r.suivant.takeIf { it.isNotBlank() }?.let { "puis $it" } ?: "—", Couleurs.sourd, 14.sp, Modifier.width(64.dp), lignes = 1)
                        // Une ligne sans numéro ne se retrouverait pas dans les passages : pas d'étoile.
                        if (r.ligne.isNotBlank()) ici?.let { p -> EtoileFavori(favoris, FavoriTransport(titre, p.lat, p.lon, r.mode, r.ligne, r.direction,
                            r.pastille.couleur, r.pastille.couleurTexte, Gares.modeDemande(station).orEmpty())) { mot = it } }
                    }
                }
            }
            mot?.let { Texte(it, Couleurs.pale, 13.sp, Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, lignes = 2) }
            // Les lignes de l'arrêt qui ne passent pas dans les deux heures : montrées quand même (toutes les lignes).
            if (sans.isNotEmpty()) {
                Texte("Sans passage dans les deux heures", Couleurs.pale, 13.sp, Modifier.padding(top = 10.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { sans.forEach { PastilleLigne(it) } }
            }
            // Les perturbations, en bandeau (croquis 159).
            d.perturbations.take(3).forEach { p ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(Couleurs.ambre.copy(alpha = 0.16f))
                    .padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Picto("alert-outline", Couleurs.ambre, 18.dp)
                    Texte(p.take(240), Couleurs.ambre, 13.5.sp)
                }
            }
        }
    }
    // Les autres arrêts à moins de 300 m (croquis 108) : leur épingle, leurs lignes, la distance ; touchés, leur fiche.
    val dessin by t.dessin.collectAsState()
    val correspondances = station?.let { Gares.correspondances(it, dessin.stations) }.orEmpty()
    if (correspondances.isNotEmpty()) {
        Section("Correspondances ici")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            correspondances.forEach { (o, m) ->
                val forme = RoundedCornerShape(19.dp)
                Row(Modifier.height(38.dp).clip(forme).background(Couleurs.carte2).border(1.dp, Couleurs.trait, forme)
                    .clickable(role = Role.Button) { t.choisis(o.position, "", o) }.padding(start = 4.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    PlaqueStation(PlaquesArrets.de(o, 18.0), description = Gares.sousTitre(o))
                    Texte(Formats.distance(m), Couleurs.pale, 12.5.sp, lignes = 1)
                    Picto("chevron-right", Couleurs.pale, 16.dp)
                }
            }
        }
    }
    d?.let { Gares.conseil(it, maintenant) }?.let { PhraseIgor(it, Modifier.padding(top = 10.dp)) }

    val gardee = ici?.let { mes.garde(titre, it) }
    val boutons = buildList {
        if (ici != null) add(Triple("À pied", "walk") {
            etat.itineraires.allerVers(ici, titre, ModeTrajet.A_PIED)
            etat.panneaux.ouvre(Panneau.ITINERAIRES)
        })
        // Garder : dans les lieux gardés de la recherche (comme la fiche d'un lieu) ; touché encore, retiré.
        if (ici != null) add(Triple(if (gardee != null) "Gardé" else "Garder", if (gardee != null) "bookmark" else "bookmark-outline") {
            etat.basculeGarde(Lieu("gare:%.5f,%.5f".format(java.util.Locale.ROOT, ici.lat, ici.lon), ici, "railway", "station", titre, 3))
        })
        add(Triple("Partager", "share-variant") {
            val lien = ici?.let { "https://www.openstreetmap.org/?mlat=%.6f&mlon=%.6f#map=18/%.6f/%.6f".format(java.util.Locale.ROOT, it.lat, it.lon, it.lat, it.lon) }
            Sorties.partage(contexte, ctx.actions, titre, listOfNotNull(titre, station?.let(Gares::sousTitre), lien).joinToString("\n"))
        })
        if (station?.let(Gares::billet) == true) add(Triple("Billet", "train") {
            presse.setText(AnnotatedString("De ${nom.ifBlank { titre }} à "))
            Sorties.ouvre(contexte, ctx.actions, "https://www.sncf-connect.com/")
        })
    }
    Boutons(*boutons.toTypedArray())
    if (station?.let(Gares::billet) == true) Texte("Billet : « De $titre à … » est copié, collez-le dans la recherche de SNCF Connect.", Couleurs.sourd, 12.sp,
        Modifier.padding(top = 6.dp), lignes = 2)
    Spacer(Modifier.height(4.dp))
}

private const val PASTILLE_DP = 44

/** L'étoile d'une ligne dans un sens : pleine (or) quand elle est au widget ; touchée, elle bascule. */
@Composable
private fun EtoileFavori(favoris: List<FavoriTransport>, f: FavoriTransport, dit: (String) -> Unit) {
    val magasin = SourceFavoris.magasin ?: return
    val pris = favoris.any { it.cle == f.cle }
    Box(Modifier.size(48.dp).clip(CircleShape).background(if (pris) Couleurs.ambre.copy(alpha = 0.14f) else Color.Transparent)
        .clickable(role = Role.Button, onClickLabel = if (pris) "Retirer du widget" else "Ajouter au widget") {
            dit(when (magasin.bascule(f)) {
                Favoris.Bascule.AJOUTE -> "★ Ajouté au widget · ${f.ligne} vers ${f.direction}"
                Favoris.Bascule.RETIRE -> "Retiré du widget · ${f.ligne} vers ${f.direction}"
                Favoris.Bascule.PLEIN -> "${Favoris.MAX} favoris au plus : retirez-en un dans les réglages du widget."
            })
        }.semantics { contentDescription = if (pris) "Favori du widget : ${f.ligne} vers ${f.direction}" else "Mettre en favori : ${f.ligne} vers ${f.direction}" },
        contentAlignment = Alignment.Center) {
        Picto("star", if (pris) Couleurs.ambre else Couleurs.sourd, 22.dp)
    }
}

/** « lu chez Île-de-France Mobilités il y a 20 s », redit toutes les 5 s ; null sans passages lus ni source connue. */
@Composable
private fun luChez(t: work.igor.explorer.ecrans.etat.EtatTransports): String? {
    val d by t.departs.collectAsState()
    val a by t.lusA.collectAsState()
    val maintenant by produceState(t.maintenant(), a) { while (true) { value = t.maintenant(); kotlinx.coroutines.delay(5_000) } }
    val dd = d ?: return null
    val quand = a ?: return null
    return Gares.lu(dd, maintenant - quand)
}
