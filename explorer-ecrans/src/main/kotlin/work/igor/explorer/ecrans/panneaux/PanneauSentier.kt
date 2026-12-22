package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
import work.igor.theme.verre
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.DemandeWiki
import work.igor.commun.explorer.Fiches
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PageWiki
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Profil
import work.igor.commun.explorer.SourceIgor
import work.igor.commun.explorer.Sentiers
import work.igor.commun.explorer.pageWiki
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.basculeGarde
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Interrupteur
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.PuceChercher
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Sorties
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.hex
import kotlin.math.roundToInt

/**
 * La randonnée (inventaire § 14). Un sentier ou un tracé choisi : sa fiche, son profil dessiné, la durée (4 km/h,
 * plus 300 m de montée par heure), « Partir avant HH h MM » d'après le coucher du soleil, puis Rejoindre · Voir ·
 * Garder · Wikipédia · Igor prépare. Rien de choisi : l'interrupteur des sentiers balisés, les tracés GPX gardés
 * (Voir, Igor prépare, Aller au départ, Supprimer) et « Importer un fichier GPX ».
 */
@Composable
fun PanneauSentier(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val s = etat.sentiers
    val choisi by s.choisi.collectAsState()
    val trace by s.trace.collectAsState()
    val piste by s.piste.collectAsState()
    val p = piste
    if (p != null) FichePiste(p) else if (choisi == null && trace == null) Randonnee(etat, ctx) else Fiche(etat, ctx)
}

/** La piste ou la remontée touchée (Igor Sport, croquis 148) : son nom, sa couleur, sa difficulté et sa sorte. */
@Composable
private fun FichePiste(p: work.igor.commun.explorer.Piste) {
    val couleur = hex(work.igor.commun.explorer.Pistes.couleur(p))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Picto(if (p.sorte == work.igor.commun.explorer.Piste.Sorte.REMONTEE) "gondola" else "ski", couleur, 26.dp)
        Spacer(Modifier.padding(start = 10.dp))
        Column(Modifier.weight(1f)) {
            Texte(work.igor.commun.explorer.Pistes.titre(p), Couleurs.texte, 20.sp)
            Texte(work.igor.commun.explorer.Pistes.sousTitre(p), Couleurs.pale, 13.sp)
        }
        Box(Modifier.padding(start = 8.dp).clip(RoundedCornerShape(50)).background(couleur).height(14.dp).padding(horizontal = 7.dp))
    }
    Spacer(Modifier.height(10.dp))
    Texte("Données OpenStreetMap : l'état d'ouverture du jour n'y est pas.", Couleurs.sourd, 12.5.sp)
}

@Composable
private fun Randonnee(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val s = etat.sentiers
    val gardees by s.gardees.collectAsState()
    val message by s.message.collectAsState()
    val reglages by etat.carte.reglages.collectAsState()
    TitrePanneau("Randonnée", dessous = 12.dp)
    Bloc {
        Rangee(derniere = true) {
            Picto("hiking", Couleurs.vert, 22.dp)
            Column(Modifier.weight(1f)) {
                Texte("Sentiers balisés", Couleurs.texte, 15.5.sp)
                Texte("GR, GRP, PR ; touchez-en un sur la carte", Couleurs.sourd, 12.5.sp)
            }
            Interrupteur(Calque.SENTIERS in reglages.calques, "Sentiers balisés", { etat.carte.bascule(Calque.SENTIERS, it) })
        }
    }
    Section("Mes tracés")
    if (gardees.isEmpty()) Mot("Aucun tracé gardé. Importez un fichier GPX, ou gardez un sentier depuis sa fiche.")
    else MesTraces(s)
    message?.let { Texte(it, Couleurs.ambre, 13.5.sp, Modifier.padding(top = 8.dp)) }
    Boutons(Triple("Importer un fichier GPX", "file-upload-outline") { ctx.actions.importeGpx() })
}

@Composable
private fun Fiche(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val s = etat.sentiers
    val choisi by s.choisi.collectAsState()
    val trace by s.trace.collectAsState()
    val info by s.sentier.collectAsState()
    val ficheMot by s.ficheMot.collectAsState()
    val profil by s.profil.collectAsState()
    val profilMot by s.profilMot.collectAsState()
    val igor by s.igor.collectAsState()
    val gardees by s.gardees.collectAsState()
    val mes by etat.chercher.mesLieux.collectAsState()
    val contexte = LocalContext.current
    val position by etat.carte.position.collectAsState()
    val portee = rememberCoroutineScope()
    val lignes = s.lignes()
    val km = s.km()
    val montee = s.montee()
    val gpx = trace

    Row(verticalAlignment = Alignment.CenterVertically) {
        Picto(if (gpx != null) "map-marker-path" else "hiking", if (gpx != null) hex(work.igor.commun.explorer.Gpx.COULEUR) else hex(choisi?.couleur ?: "#E5323B"), 26.dp)
        Spacer(Modifier.padding(start = 10.dp))
        Column(Modifier.weight(1f)) {
            Texte(s.titre(), Couleurs.texte, 20.sp)
            Texte(if (gpx != null) "tracé GPX gardé" else Sentiers.reseau(choisi?.reseau.orEmpty()), Couleurs.pale, 13.sp)
        }
    }

    // La fiche (trails/info) ou, pour un GPX, sa longueur et sa montée.
    val rangees = info?.let(Sentiers::rangees) ?: if (gpx != null || km > 0) listOfNotNull("Longueur" to "${fmt(km)} km", montee.takeIf { it > 0 }?.let { "Dénivelé" to "+${it.roundToInt()} m" }) else emptyList()
    if (rangees.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Bloc {
            rangees.forEachIndexed { i, (k, v) ->
                Rangee(derniere = i == rangees.lastIndex) {
                    Texte(k, Couleurs.pale, 14.5.sp)
                    Texte(v, Couleurs.texte, 14.5.sp, Modifier.weight(1f), lignes = 2)
                }
            }
        }
    } else ficheMot?.let { Mot(it) }

    // Le profil, la durée et le jour qui reste.
    Section("Profil")
    profil?.let { ProfilDessine(it) } ?: Mot(profilMot ?: "Profil indisponible.")
    if (km > 0) {
        val h = Sentiers.heures(km, montee)
        Texte("Environ ${Sentiers.duree(h)} de marche (4 km/h, plus 300 m de montée par heure).", Couleurs.texte, 14.5.sp, Modifier.padding(top = 8.dp))
        lignes.firstOrNull()?.firstOrNull()?.let { depart ->
            Sentiers.jourRestant(h, depart, s.maintenant(), s.zone)?.let { j ->
                Texte(j.texte, if (j.aTemps) Couleurs.vert else Couleurs.ambre, 14.sp, Modifier.padding(top = 4.dp))
            }
        }
    }
    igor?.let { PhraseIgor(it, Modifier.padding(top = 10.dp)) }

    // Les actions.
    val depart = lignes.firstOrNull()?.firstOrNull()
    val rejoindre = position?.let { p -> lignes.flatten().minByOrNull { Sentiers.distanceM(it, p.point) } } ?: depart
    val prepare: () -> Unit = { portee.launch { s.prepare(ctx.geo, SourceIgor.phrase, s.maintenant(), s.zone) } }
    val voir: () -> Unit = { ctx.carte.cadre(lignes.flatten()) }
    // Igor Sport : la course contre le meilleur passage déjà fait sur ce tracé (le fantôme part au toucher).
    val modeCarte by etat.carte.mode.collectAsState()
    val coursePossible = modeCarte == work.igor.commun.explorer.ModeCarte.SPORT && ctx.igor != null && lignes.flatten().size >= 2
    val course: () -> Unit = {
        portee.launch { etat.course.lance(lignes.flatten(), ctx.carte) { ctx.igor?.fantome(it) }; if (etat.course.active.value) etat.panneaux.fermeTout() }
    }
    val motCourse by etat.course.mot.collectAsState()
    val chercheCourse by etat.course.cherche.collectAsState()
    if (gpx != null) {
        Boutons(
            *listOfNotNull<Triple<String, String, () -> Unit>>(
                Triple("Voir", "eye-outline", voir),
                Triple("Igor prépare", "chart-areaspline", prepare),
                if (coursePossible) Triple("Course", "fantome", course) else null,
                Triple("Aller au départ", "directions") { depart?.let { va(etat, it, gpx.nom) } },
                if (ctx.actions.montrePossible()) Triple("Montre", "watch") { ctx.actions.envoieMontre(gpx) } else null,
                Triple("Supprimer", "delete-outline") { s.supprime(gpx) },
            ).toTypedArray(),
            premierPrincipal = false,
        )
    } else {
        // Wikipédia : l'article en français s'il existe (igor-geo, place/wiki) ; pendant la recherche, ou si rien ne
        // vient, l'ancien lien (l'article que nomme l'étiquette, dans sa langue).
        val etiquette = info?.infos?.get("wikipedia")?.trim()?.takeIf { it.isNotEmpty() }
        val demande = info?.infos?.get("wikidata")?.trim()?.takeIf { it.isNotEmpty() }.let { q ->
            if (etiquette != null || q != null) DemandeWiki(etiquette, q, null, null) else null
        }
        val trouve by produceState<Pair<DemandeWiki?, PageWiki?>>(null to null, demande) { value = demande to ctx.igor.pageWiki(demande) }
        val page = trouve.second.takeIf { trouve.first == demande }
        val wiki = page?.url ?: etiquette?.let(::lienWikipedia)
        val libelle = Fiches.libelleWiki(page)
        val ouvreWiki: () -> Unit = { wiki?.let { Sorties.ouvre(contexte, ctx.actions, it) } }
        val site = info?.infos?.get("website")?.takeIf { it.startsWith("http") }
        val dejaGarde = gardees.any { it.nom == s.titre().take(60) }
        val b = buildList {
            add(Triple("Rejoindre", "directions") { rejoindre?.let { va(etat, it, s.titre()) } ?: Unit })
            add(Triple("Voir", "eye-outline", voir))
            // Garder : le tracé (pour le revoir hors de la vue) et son départ dans les lieux gardés de la recherche.
            if (!dejaGarde) add(Triple("Garder", "content-save-outline") {
                s.gardeChoisi()
                val nom = s.titre().take(60)
                if (depart != null && mes.garde(nom, depart) == null)
                    etat.basculeGarde(Lieu("sentier:${choisi?.id.orEmpty().take(24)}", depart, "route", "hiking", nom, 3))
            })
            // Un article qui n'est pas en français : son libellé est trop long pour un bouton, il va dessous.
            if (wiki != null && page?.repli != true) add(Triple(libelle, Fiches.PICTO_WIKI, ouvreWiki))
            else if (wiki == null && site != null) add(Triple("Site", "web") { Sorties.ouvre(contexte, ctx.actions, site) })
            add(Triple("Igor prépare", "chart-areaspline", prepare))
            if (coursePossible) add(Triple("Course", "fantome", course))
            // Dans la ville : le sentier se court dans Igor Sport, l'application à part (croquis 149, A).
            if (modeCarte != work.igor.commun.explorer.ModeCarte.SPORT && ctx.actions.igorSportPresent()) add(Triple("Igor Sport ↗", "course-pied") { ctx.actions.ouvreIgorSport(depart) })
        }
        Boutons(*b.toTypedArray())
        if (wiki != null && page?.repli == true) PuceChercher(libelle, null, Fiches.PICTO_WIKI, Modifier.padding(top = 8.dp), ouvreWiki)
    }
    if (chercheCourse) Texte("Igor cherche votre meilleur passage…", Couleurs.pale, 13.5.sp, Modifier.padding(top = 8.dp))
    else motCourse?.let { Texte(it, Couleurs.ambre, 13.5.sp, Modifier.padding(top = 8.dp)) }
    Spacer(Modifier.height(4.dp))
}

private fun va(etat: ExplorerEtat, p: PointGeo, nom: String) {
    etat.itineraires.allerVers(p, nom)
    etat.panneaux.ouvre(Panneau.ITINERAIRES)
}

/** « fr:Tour du Mont-Blanc » → l'article : l'ancien lien, quand igor-geo n'a pas (encore) donné le sien. */
internal fun lienWikipedia(v: String): String? {
    val (langue, titre) = v.split(':', limit = 2).let { if (it.size == 2 && it[0].length in 2..3) it[0] to it[1] else "fr" to v }
    if (titre.isBlank() || !langue.all { it.isLetter() }) return null
    return "https://$langue.wikipedia.org/wiki/" + java.net.URLEncoder.encode(titre.trim().replace(' ', '_'), "UTF-8").replace("+", "_")
}

private fun fmt(km: Double) = "%.1f".format(java.util.Locale.FRANCE, km)
internal fun resume(km: Double, montee: Double) = listOfNotNull("${fmt(km)} km", montee.takeIf { it > 0 }?.let { "+${it.roundToInt()} m" }).joinToString(" · ")

/** Le profil (le site : trailProfile) : l'aire, le trait vert, et en bas le point bas, le point haut, montée et descente. */
@Composable
private fun ProfilDessine(p: Profil) {
    val c = Sentiers.courbe(p.altitudes)
    Box(Modifier.fillMaxWidth().height(110.dp).verre(14.dp).padding(10.dp)) {
        Canvas(Modifier.fillMaxWidth().height(90.dp)) {
            if (c.x.size < 2) return@Canvas
            val w = size.width; val h = size.height
            fun o(i: Int) = Offset(c.x[i] * w, h - c.y[i] * h * 0.9f)
            val trait = Path().apply { moveTo(o(0).x, o(0).y); for (i in 1 until c.x.size) lineTo(o(i).x, o(i).y) }
            val aire = Path().apply { addPath(trait); lineTo(w, h); lineTo(0f, h); close() }
            drawPath(aire, Couleurs.vert.copy(alpha = 0.18f))
            drawPath(trait, Couleurs.vert, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Texte("${c.bas.roundToInt()} – ${c.haut.roundToInt()} m", Couleurs.pale, 13.sp)
        Texte("↗ ${p.montee.roundToInt()} m   ↘ ${p.descente.roundToInt()} m", Couleurs.pale, 13.sp)
    }
}

