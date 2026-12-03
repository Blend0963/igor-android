package work.igor.explorer.ecrans.panneaux

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.commun.explorer.Gares
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.basculeGarde
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Sorties
import work.igor.explorer.ecrans.ui.Texte

/**
 * Une gare ou un arrêt (croquis 59, image 5) : les pastilles des lignes à leurs couleurs officielles, le nom, les
 * prochains passages en temps réel (relus toutes les 30 s par LiaisonTrajets), les perturbations, la phrase d'Igor,
 * puis À pied · Garder · Partager · Billet (les gares de train).
 */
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

    Row(verticalAlignment = Alignment.CenterVertically) {
        station?.let { s ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Gares.pastilles(s).forEach { PastilleLigne(it) } }
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Texte(titre, Couleurs.texte, 20.sp)
            station?.let { Texte(Gares.sousTitre(it), Couleurs.pale, 13.sp) }
        }
    }

    Section("Prochains passages · temps réel")
    val d = departs
    when {
        d == null -> Mot("Lecture des passages…")
        !d.actif -> Mot("Les passages en temps réel ne sont pas réglés dans les options d'Igor.")
        else -> {
            val rangees = Gares.rangees(d.departs)
            if (rangees.isEmpty()) Mot(if (!d.ok) "Départs indisponibles pour l'instant." else "Pas de départ dans les deux heures.")
            else Bloc {
                rangees.forEachIndexed { i, r ->
                    Rangee(derniere = i == rangees.lastIndex) {
                        PastilleLigne(r.pastille)
                        Texte(r.direction, Couleurs.texte, 15.5.sp, Modifier.weight(1f), lignes = 1)
                        Texte(r.premier + if (r.retardMin > 0) " +${r.retardMin}" else "", if (r.tempsReel) Couleurs.vert else Couleurs.texte, 15.5.sp)
                        Texte(r.suivant.ifBlank { "—" }, Couleurs.sourd, 15.5.sp, Modifier.width(48.dp), lignes = 1)
                    }
                }
            }
            d.perturbations.take(3).forEach { p ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Picto("alert-outline", Couleurs.ambre, 18.dp)
                    Texte(p.take(240), Couleurs.ambre, 13.5.sp)
                }
            }
        }
    }
    d?.let(Gares::conseil)?.let { PhraseIgor(it, Modifier.padding(top = 10.dp)) }

    val ici = position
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
