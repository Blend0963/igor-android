package work.igor.explorer.ecrans.panneaux

import androidx.compose.foundation.layout.offset
import work.igor.explorer.ecrans.ui.*
import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Alertes
import work.igor.commun.explorer.DemandeWiki
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.ModeDeplacement
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.commun.explorer.EtatMaison
import work.igor.commun.explorer.Fiches
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.Genre
import work.igor.commun.explorer.Genres
import work.igor.commun.explorer.Incident
import work.igor.commun.explorer.LieuGarde
import work.igor.commun.explorer.PageWiki
import work.igor.commun.explorer.PlaceNommee
import work.igor.commun.explorer.VueFiche
import work.igor.commun.explorer.pageWiki
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.PhraseIgor
import work.igor.explorer.ecrans.etat.SorteFiche
import work.igor.explorer.ecrans.etat.peutAjouterEtape
import work.igor.explorer.ecrans.etat.ajouteEnEtape
import work.igor.explorer.ecrans.etat.allerVers
import work.igor.explorer.ecrans.etat.basculeGarde
import work.igor.explorer.ecrans.etat.choisisModeTrajet
import work.igor.explorer.ecrans.ui.BoutonTuile
import work.igor.explorer.ecrans.ui.BulleIgor
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.HeureChercher
import work.igor.explorer.ecrans.ui.LienTexte
import work.igor.explorer.ecrans.ui.Mot
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.PuceChercher
import work.igor.explorer.ecrans.ui.Bouton
import work.igor.explorer.ecrans.ui.Mesure
import work.igor.theme.Teintes
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Sorties
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.hex
import java.time.LocalDateTime

/**
 * La fiche d'un lieu (croquis 59, image 3) : nom, genre, adresse, distance et temps à pied ; les puces (ouvert,
 * note, prix, mots-clés) ; la phrase d'Igor marquée de l'œil ; Y aller, Appeler, Site, Garder, Partager, puis
 * Wikipédia, Uber, Citymapper. Aussi « Ce point », la maison, un incident de la route.
 *
 * Wikipédia : igor-geo cherche l'article en français (`place/wiki`) dès que le lieu a son étiquette, sinon quand sa
 * fiche est lue (son nom et sa ville) ; le bouton ouvre l'article reçu et dit sa langue s'il n'est pas en français.
 * Pendant la recherche, ou si rien ne vient (rien trouvé, igor-geo injoignable ou plus ancien), l'ancien lien reste.
 */
@Composable
fun PanneauLieu(etat: ExplorerEtat, ctx: ContexteExplorer, maintenant: LocalDateTime = HeureChercher.current ?: LocalDateTime.now(), enTete: Boolean = true) {
    val lieu by etat.lieu.lieu.collectAsState()
    val fiche by etat.lieu.fiche.collectAsState()
    val sorte by etat.lieu.sorte.collectAsState()
    val phrase by etat.lieu.phrase.collectAsState()
    val chargement by etat.lieu.chargement.collectAsState()
    val pres by etat.lieu.pres.collectAsState()
    val incident by etat.lieu.incident.collectAsState()
    val note by etat.lieu.note.collectAsState()
    val mes by etat.chercher.mesLieux.collectAsState()
    val maison by etat.chercher.maison.collectAsState()
    val aLaMaison by etat.chercher.aLaMaison.collectAsState()
    val position by etat.carte.position.collectAsState()
    val destination by etat.itineraires.destination.collectAsState()
    val mode by etat.itineraires.prefere.collectAsState()
    val l = lieu ?: run { Mot("Aucun lieu choisi."); return }
    // Un trajet en cours (choix ou guidage) : ce lieu peut devenir une étape.
    val etape = remember(destination, l) { etat.peutAjouterEtape(l) }
    val c = LocalContext.current
    val demande = if (sorte == SorteFiche.LIEU) Fiches.demandeWiki(l) else null
    val pret = demande != null && (demande.wikipedia != null || demande.wikidata != null || !chargement)
    val trouve by produceState<Pair<DemandeWiki?, PageWiki?>>(null to null, demande, pret) {
        value = demande to if (pret) ctx.igor.pageWiki(demande) else null
    }
    // L'article d'un autre lieu (la réponse précédente) ne sert jamais à celui-ci.
    val v = Fiches.vue(l, fiche, position?.point, maintenant, trouve.second.takeIf { trouve.first == demande })
    val garde = mes.garde(v.nom, l.position)
    VueLieu(
        v, sorte, phrase, chargement,
        pres ?: if (sorte == SorteFiche.CE_POINT) "%.5f, %.5f".format(java.util.Locale.ROOT, l.position.lat, l.position.lon) else null, incident, garde, note, maison, aLaMaison,
        mode = mode,
        estimation = position?.point?.let { p -> estimation(Distance.metres(p, l.position), mode) },
        onMode = { etat.choisisModeTrajet(it) },
        onAller = { etat.allerVers(l) },
        onEtape = if (etape && sorte != SorteFiche.INCIDENT) ({ etat.ajouteEnEtape(l) }) else null,
        onAppeler = { v.telephone?.let { Sorties.appelle(c, ctx.actions, Fiches.numero(it)) } },
        onSite = { v.site?.let { Sorties.ouvre(c, ctx.actions, it) } },
        onGarder = { etat.basculeGarde(l) },
        onPlace = { etat.basculeGarde(l, it) },
        onPartager = { Sorties.partage(c, ctx.actions, v.nom, v.partage) },
        onLien = { Sorties.ouvre(c, ctx.actions, it) }, enTete = enTete,
    )
}

/** La fiche seule, sans état (captures). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VueLieu(
    v: VueFiche, sorte: SorteFiche, phrase: PhraseIgor, chargement: Boolean, pres: String?, incident: Incident?, garde: LieuGarde?,
    note: String?, maison: EtatMaison?, aLaMaison: Boolean,
    /** Le mode retenu (croquis 122) : « Comment y allez-vous ? » et « Y aller en … » ; null : la tuile « Y aller » d'avant. */
    mode: ModeTrajet? = null, estimation: String? = null, onMode: (ModeTrajet) -> Unit = {},
    onAller: () -> Unit = {}, onEtape: (() -> Unit)? = null, onAppeler: () -> Unit = {}, onSite: () -> Unit = {}, onGarder: () -> Unit = {},
    onPlace: (PlaceNommee) -> Unit = {}, onPartager: () -> Unit = {}, onLien: (String) -> Unit = {},
    /** Faux : la fiche du croquis 200 a déjà le nom, la distance et « Y aller » ; il reste le détail (adresse, puces, actions). */
    enTete: Boolean = true,
) {
    val genre = when (sorte) {
        SorteFiche.MAISON -> Genre(v.genre.famille, "home", "Votre maison")
        SorteFiche.CE_POINT -> Genre(v.genre.famille, "map-marker-question-outline", "")
        SorteFiche.INCIDENT -> incident?.let { Genres.de("").copy(picto = Alertes.aspect(it.sorte).second) } ?: v.genre
        SorteFiche.LIEU -> v.genre
    }
    val k = when (sorte) {
        SorteFiche.INCIDENT -> hex(incident?.let { Alertes.aspect(it.sorte).first } ?: "#E2A94A")
        SorteFiche.MAISON -> Couleurs.ambre
        SorteFiche.CE_POINT -> Couleurs.pale
        SorteFiche.LIEU -> hex(v.genre.famille.couleur)
    }
    // L'en-tête (croquis 172, « e-tete ») : la pastille du genre, le nom et le genre, la distance et le temps à pied.
    // La couleur ne reste qu'à un incident de la route (une alerte) ; un lieu est neutre.
    val sous = when (sorte) {
        SorteFiche.CE_POINT -> pres
        SorteFiche.MAISON -> "Votre maison"
        SorteFiche.INCIDENT -> incident?.let { Alertes.texte(it) }
        SorteFiche.LIEU -> v.sousTitre.ifBlank { null }
    }
    if (!enTete) sous?.let { Texte(it, Couleurs.pale, 14.sp, Modifier.padding(start = 4.dp), lignes = 2, hauteurLigne = 19.sp) }
    else Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(50.dp).verre(16.dp, matiere = Couleurs.matiere), contentAlignment = Alignment.Center) {
            Picto(genre.picto, if (sorte == SorteFiche.INCIDENT) k else Couleurs.texte, 24.dp)
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Texte(v.nom, Couleurs.texte, 23.sp, Modifier.offset(y = (-1).dp), lignes = 2, espacement = (-0.23).sp, hauteurLigne = 26.5.sp)
            // Mesuré contre le croquis 175 (E5) : le genre 3 dp plus haut que sa ligne naturelle, la distance 2 dp.
            if (sous != null) Texte(sous, Couleurs.pale, 13.sp, Modifier.offset(y = (-3).dp), lignes = 2, hauteurLigne = 17.5.sp)
        }
        if (v.distance != null && sorte != SorteFiche.MAISON || (sorte == SorteFiche.MAISON && !aLaMaison && v.distance != null)) {
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Mesure(v.distance!!, 22.sp, Modifier.offset(y = (-2).dp), poids = FontWeight.Normal)
                v.temps?.let { Texte(it, Couleurs.pale, 12.5.sp) }
            }
        }
    }
    when (sorte) {
        SorteFiche.MAISON -> {
            val presence = maison?.presence.orEmpty()
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (aLaMaison) PuceChercher("Vous êtes à la maison", Couleurs.vert, "home-account")
                PuceChercher(if (presence.isEmpty()) "Personne de détecté à la maison" else "Présence · " + presence.take(3).joinToString(", "), null, "home-account")
            }
        }
        SorteFiche.INCIDENT -> {
            incident?.let { i ->
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (i.ferme) PuceChercher("Route fermée", Couleurs.rougeMot, "road-variant")
                    if (i.retardS >= 60) PuceChercher(Formats.retard(i.retardS.toDouble()), Couleurs.ambre, "clock-outline")
                    i.routes.forEach { PuceChercher(it) }
                }
            }
        }
        else -> {
            if (v.puces.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    v.puces.forEach { p -> PuceChercher(p.texte, p.couleur?.let(::hex), p.picto) }
                }
            } else if (chargement) { Spacer(Modifier.height(6.dp)); Mot("Recherche des informations…") }
            if (phrase != PhraseIgor.Aucune) Spacer(Modifier.height(14.dp))
            when (phrase) {
                is PhraseIgor.Dite -> BulleIgor(phrase.texte)
                PhraseIgor.Attente -> BulleIgor("Igor regarde…", Couleurs.pale)
                is PhraseIgor.Echec -> BulleIgor(phrase.raison, Couleurs.sourd)
                PhraseIgor.Aucune -> {}
            }
        }
    }
    // « Comment y allez-vous ? » (croquis 122, écran 1) : le mode retenu, et « Y aller » dans ce mode.
    val peutAller = sorte != SorteFiche.INCIDENT && !(sorte == SorteFiche.MAISON && aLaMaison)
    if (peutAller && mode != null) {
        Section("Comment y allez-vous ?")
        ModesDeTrajet(mode, onMode = onMode)
        Spacer(Modifier.height(8.dp))
        if (enTete) { BoutonYAller(yAller(mode), estimation, onAller); Spacer(Modifier.height(8.dp)) }
    } else Spacer(Modifier.height(14.dp))
    // Les actions en tuiles ; la principale prend la couleur.
    val actions = buildList<Triple<String, String, () -> Unit>> {
        // Pendant un trajet, l'ajouter en étape vient d'abord (« Y aller » remplacerait la destination).
        onEtape?.let { add(Triple("Étape", "map-marker-plus", it)) }
        if (peutAller && mode == null) add(Triple("Y aller", "directions", onAller))
        if (v.telephone != null && sorte == SorteFiche.LIEU) add(Triple("Appeler", "phone", onAppeler))
        if (v.site != null && sorte == SorteFiche.LIEU) add(Triple("Site", "web", onSite))
        if (sorte == SorteFiche.LIEU || sorte == SorteFiche.CE_POINT) add(Triple(if (garde != null) "Gardé" else "Garder", if (garde != null) "bookmark" else "bookmark-outline", onGarder))
        add(Triple("Partager", "share-variant", onPartager))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.forEachIndexed { i, (nom, picto, f) ->
            // Un seul bouton plein par écran : « Y aller en … » quand il est là, sinon la première action.
            val principal = mode == null && i == 0 && (nom == "Y aller" || nom == "Étape")
            BoutonTuile(nom, picto, Modifier.weight(if (principal) 1.3f else 1f), principal = principal, actif = nom == "Gardé", onClick = f)
        }
    }
    // Garder comme Maison ou Travail, même un lieu pas encore gardé (12 décembre).
    if (sorte == SorteFiche.LIEU || sorte == SorteFiche.CE_POINT) {
        Row(Modifier.padding(start = 2.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            // Croquis 175 (« e-garder ») : 14 dp entre les mots (les liens ont 6 dp de marge de chaque côté).
            Texte("Garder comme", Couleurs.sourd, 13.sp, Modifier.padding(end = 8.dp))
            LienTexte("Maison") { onPlace(PlaceNommee.MAISON) }
            Spacer(Modifier.width(2.dp))
            LienTexte("Travail") { onPlace(PlaceNommee.TRAVAIL) }
        }
    }
    note?.let { Texte(it, Couleurs.pale, 13.sp, Modifier.padding(top = 6.dp)) }
    // Le second rang : Wikipédia, Uber, Citymapper.
    if (sorte == SorteFiche.LIEU || sorte == SorteFiche.CE_POINT) {
        Spacer(Modifier.height(6.dp))
        // En rangées : « Wikipédia (pas en français) » ne tient pas toujours avec les deux autres sur un téléphone.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            v.liens.filter { sorte == SorteFiche.LIEU || it.picto != Fiches.PICTO_WIKI }.forEach { lien -> PuceChercher(lien.nom) { onLien(lien.url) } }
        }
    }
    // Ce qu'on en dit sur le web (Tavily), et ses sources.
    if (sorte == SorteFiche.LIEU && (v.resumeWeb != null || v.sources.isNotEmpty())) {
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().verre(14.dp, matiere = Couleurs.matiere).padding(12.dp)) {
            Texte("Sur le web", Couleurs.sourd, 12.sp)
            v.resumeWeb?.let { Texte(it, Couleurs.texte, 14.sp, Modifier.padding(top = 4.dp)) }
            v.sources.forEach { s -> LienTexte(s.titre.ifBlank { s.url.removePrefix("https://").substringBefore('/') }) { onLien(s.url) } }
        }
    }
}

/** « 1,8 km · environ 9 min » : une estimation à vol d'oiseau (la vraie durée vient du calcul de l'itinéraire). */
internal fun estimation(metres: Double, mode: ModeTrajet): String =
    "${Formats.distance(metres)} · environ ${Distance.minutes(metres, ModeDeplacement.de(mode.cle))} min"

/** « Y aller en transports » (croquis 172, « e-aller ») : LE bouton plein de la fiche, en ambre, l'estimation dessous. */
@Composable
internal fun BoutonYAller(texte: String, sousTitre: String?, onClick: () -> Unit) =
    Bouton(texte, Modifier.fillMaxWidth().semantics { contentDescription = texte }, "directions", plein = true, detail = sousTitre.orEmpty(), hauteur = 60.dp, rayon = 20.dp, onClick = onClick)
