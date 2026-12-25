package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.drawscope.clipRect
import work.igor.commun.sport.montagne.Montees
import androidx.compose.foundation.layout.fillMaxHeight
import work.igor.explorer.ecrans.sport.creuxDoux
import androidx.compose.foundation.border
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import work.igor.theme.defileEnLigne
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.explorer.CarteSport
import work.igor.commun.explorer.Difficulte
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.FicheCourse
import work.igor.commun.explorer.Piste
import work.igor.commun.explorer.Pistes
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Sentiers
import work.igor.commun.explorer.StationsSki
import work.igor.commun.explorer.TraceGpx
import work.igor.commun.explorer.TracesSport
import work.igor.commun.explorer.accesMin
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.sport.LigneSeance
import work.igor.commun.sport.TraceSeance
import work.igor.explorer.ecrans.etat.ChoixSport
import work.igor.explorer.ecrans.etat.DessinSport
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.sport.*
import java.time.Instant
import java.time.ZoneId

/** L'encre posée sur une pastille de couleur (le noir bleuté des planches). */
private val ENCRE_COULEUR = Color(0xFF0B1020)

/** L'or de mes séances, celui de leur tracé. */
private val OR = Color(android.graphics.Color.parseColor(FamilleSport.OR))

/** La couleur d'une famille de sports (croquis 178 : épingle, anneau, barre et tracé disent la même). */
internal fun teinteSport(f: FamilleSport) = Color(android.graphics.Color.parseColor(f.couleur))


/** Une donnée de la feuille ; une donnée absente n'est jamais fabriquée ni montrée vide. */
private class Mesure(val titre: String, val valeur: String, val unite: String? = null, val couleur: Color = TenueSport.texte)

/** Ce que la fiche demande à la page : promener le point, parcourir une montée, rejouer le dessin, montrer la carte. */
internal class GestesDuChoix(
    val onTouche: (Float) -> Unit, val onMontee: (Float, Float) -> Unit, val onDemarre: () -> Unit, val onCarte: () -> Unit,
    /** Jusqu'où va ce qui compte (dp) : le volet posé s'arrête là, la suite se tire. */
    val onCoupe: (Float) -> Unit,
    /** Où en est le point (0 à 1), et la part du tracé déjà dessinée sur la montagne ; lus au dessin. */
    val point: () -> Float?, val dessine: () -> Float,
)

/**
 * La fiche du choix dans le volet (croquis 213) : les mesures connues, le profil (le doigt promène le point sur la montagne),
 * « Démarrer » et « Carte » ; le volet tiré donne la suite. Pour un départ, une piste ou une de mes séances, la même forme.
 * Son nom est dans l'en-tête ([resumeDuChoix]).
 */
@Composable
internal fun CorpsDuChoix(etat: ExplorerEtat, ctx: ContexteExplorer, c: ChoixSport, gestes: GestesDuChoix) {
    val s = etat.sport
    val fiche by s.fiche.collectAsState()
    val lue by s.seanceLue.collectAsState()
    val pied: @Composable () -> Unit = { Pied(etat, ctx, c, fiche, lue) }
    androidx.compose.runtime.CompositionLocalProvider(LocalGestes provides gestes) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
            when (c) {
                is ChoixSport.Depart -> FicheDepart(etat, ctx, c, fiche, pied)
                is ChoixSport.Seance -> FicheSeanceCarte(c, lue, pied)
                is ChoixSport.UnePiste -> FichePiste(etat, c.piste, pied)
            }
        }
    }
}
private val LocalGestes = androidx.compose.runtime.staticCompositionLocalOf<GestesDuChoix> { error("hors de la fiche") }

/** Ce qui compte, que le volet posé montre en entier. */
@Composable
private fun EnTete(contenu: @Composable () -> Unit) {
    val g = LocalGestes.current; val d = androidx.compose.ui.platform.LocalDensity.current.density
    Column(Modifier.fillMaxWidth().onSizeChanged { g.onCoupe(it.height / d + 14f) }, Arrangement.spacedBy(14.dp)) { contenu() }
}

/** Ce qui est choisi en deux lignes : son nom, ce que c'est, ses chiffres et son tracé. */
internal class ResumeChoix(val nom: String, val sous: String, val chiffres: String, val points: List<work.igor.commun.explorer.PointGeo>, val teinte: Color, val picto: String)

@Composable
internal fun resumeDuChoix(etat: ExplorerEtat, c: ChoixSport): ResumeChoix {
    val s = etat.sport
    val fiche by s.fiche.collectAsState(); val lue by s.seanceLue.collectAsState(); val ici by etat.carte.position.collectAsState()
    val pistes by etat.sentiers.pistes.collectAsState(); val domaine by s.ski.domaine.collectAsState(); val station by s.ski.choisie.collectAsState()
    fun ligne(vararg l: String?) = l.filterNotNull().filter { it.isNotBlank() }.joinToString(" · ").replaceFirstChar(Char::uppercase)
    return when (c) {
        is ChoixSport.Depart -> { val d = c.d; val f = fiche?.takeIf { it.id == d.id }
            ResumeChoix(d.nom, ligne("parcours balisé".takeIf { !(f?.reseau ?: d.reseau).isNullOrBlank() }, TracesSport.nomBalise(c.famille, f?.balise ?: d.balise)?.takeIf { !c.precis || it != d.sport.nom }, eloignement(d, ici?.point)?.let { "≈ ${CarteSport.duree(accesMin(it))}" }).ifEmpty { c.famille.nom },
                ligne("${DessinSport.km1(d.distanceKm)} km".takeIf { d.distanceKm > 0 }, (f?.monteeM ?: d.monteeM)?.let { "D+ ${LigneSeance.milliers(it.toInt())} m" }, estime(c, f)?.let { CarteSport.duree(it) }), f?.points.orEmpty(), teinteSport(c.famille), c.famille.picto) }
        is ChoixSport.Seance -> { val r = lue?.resume
            ResumeChoix(nomSeance(c, lue), "Ma séance · ${r?.type?.nom ?: c.famille.nom}", ligne(r?.distanceM?.takeIf { it > 0 }?.let { "${DessinSport.km1(it / 1000)} km" }, r?.dPlus?.takeIf { it >= 1 }?.let { "D+ ${LigneSeance.milliers(it.toInt())} m" }, r?.dureeS?.takeIf { it > 0 }?.let { LigneSeance.duree(it) }), c.seance.trace, OR, c.famille.picto) }
        is ChoixSport.UnePiste -> { val p = c.piste; val alpin = p.sorte == Piste.Sorte.ALPIN
            val remontee = remember(p, domaine, pistes) { if (alpin) TracesSport.remonteeProche(p, domaine ?: pistes) else null }
            ResumeChoix(Pistes.titre(p), ligne(if (alpin) "Descente" else Pistes.sousTitre(p), remontee?.let { "remontée la plus proche : $it" } ?: station?.nom), longueurDite(p), p.traces.maxByOrNull { it.size }.orEmpty(), teinteFiche(p), c.famille.picto) }
    }
}

private fun eloignement(d: work.igor.commun.explorer.DepartCourse, ici: work.igor.commun.explorer.PointGeo?) = ici?.let { Sentiers.distanceM(it, d.depart) / 1000 } ?: d.eloignementKm
/** Une estimation d'igor-geo, sinon la même règle ici ; un sport trop vague (route ou VTT, fond ou montée) n'en a pas. */
private fun estime(c: ChoixSport.Depart, f: FicheCourse?): Int? = c.d.tempsMin ?: if (c.precis || c.famille !in setOf(FamilleSport.VELO, FamilleSport.SKI)) TracesSport.estimeMin(c.d.sport, c.d.distanceKm, f?.monteeM ?: c.d.monteeM) else null
private fun longueurM(p: Piste) = p.traces.sumOf { t -> t.zipWithNext { a, b -> Sentiers.distanceM(a, b) }.sum() }
private fun longueurDite(p: Piste) = longueurM(p).let { if (it >= 1000) "${DessinSport.km1(it / 1000)} km" else "${it.toInt()} m" }
private fun teinteFiche(p: Piste) = if (noire(p)) TenueSport.texte else Color(android.graphics.Color.parseColor(TracesSport.piste(p).couleur))

/* ----- Un départ ----- */

@Composable
private fun FicheDepart(etat: ExplorerEtat, ctx: ContexteExplorer, c: ChoixSport.Depart, f: FicheCourse?, pied: @Composable () -> Unit) {
    val s = etat.sport
    val d = c.d
    val fantomeS by s.fantomeS.collectAsState()
    val muette by s.ficheMuette.collectAsState()
    val ici by etat.carte.position.collectAsState()
    val monteeM = f?.monteeM ?: d.monteeM
    val eloignement = remember(d, ici != null) { eloignement(d, ici?.point) }
    EnTete {
    Mesures(listOfNotNull(
        Mesure("Distance", DessinSport.km1(d.distanceKm), "km").takeIf { d.distanceKm > 0 },
        monteeM?.let { Mesure("D+", LigneSeance.milliers(it.toInt()), "m") },
        estime(c, f)?.let { Mesure("Estimé", CarteSport.duree(it)) },
        fantomeS?.let { Mesure("Fantôme", chrono(it), couleur = TenueSport.bleu) },
    ))
    f?.profil?.let { Profil(it, teinteSport(c.famille)) }
    if (muette) Courant("Igor n'a pas pu lire ce parcours : ni tracé ni profil.", TenueSport.pale, 13.5.sp)
    pied()
    }
    Pilules {
        Pastille(if (c.precis) d.sport.nom else c.famille.nom, teinteSport(c.famille), ENCRE_COULEUR)
        // La difficulté se compte avec la montée : sans elle, rien.
        monteeM?.let { m ->
            val diff = Difficulte.de(d.distanceKm, m)
            Puce(diff.nom) { Row(Modifier.padding(start = 5.dp), horizontalArrangement = Arrangement.spacedBy((-4).dp)) { repeat(diff.chevrons) { PictoSport("chevron-right", TenueSport.pale, 12.dp) } } }
        }
        TracesSport.nomBalise(c.famille, f?.balise ?: d.balise)?.takeIf { !c.precis || it != d.sport.nom }?.let { nom ->
            val marque = TracesSport.marque(c.famille, f?.balise ?: d.balise)
            Puce(nom, avant = marque?.let { m -> { MarquePeinte(m) } })
        }
        if (d.boucle) Puce("Boucle", "boucle")
        eloignement?.let { Puce("À ${CarteSport.duree(accesMin(it))} · ${DessinSport.km1(it)} km") }
    }
    Column {
        f?.profil?.let { LesMontees(it, d.distanceKm, teinteSport(c.famille)) }
        FicheCompleteDepart(etat, ctx, d, f)
    }
}

/** Les montées du parcours, d'après le relief ; toucher l'une : le point la parcourt sur la montagne. */
@Composable
private fun LesMontees(profil: List<Double?>, km: Double, teinte: Color) {
    val l = remember(profil, km) { Montees.de(profil, km) }; val g = LocalGestes.current
    if (l.isEmpty()) return
    Titre("Les montées, d'après le relief", 0.dp)
    Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { for (m in l) work.igor.explorer.ecrans.sport.appli.CarteMontagne(Modifier.fillMaxWidth(), serree = true, onClick = { g.onMontee(m.de, m.a) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).creuxDoux(13.dp), contentAlignment = Alignment.Center) { PictoSport("terrain", teinte, 20.dp) }
            Column(Modifier.weight(1f)) {
                TitreSport("+${LigneSeance.milliers(m.metres)} m", TenueSport.texte, 20.sp, lignes = 1)
                Courant("du km ${DessinSport.km1(m.de * km)} au km ${DessinSport.km1(m.a * km)}", TenueSport.pale, 13.5.sp, lignes = 1)
            }
            Chiffre("${m.pentePct} %", 14.sp, TenueSport.texte)
        }
    } }
}

/** Ce que le volet tiré ajoute : les étapes d'un long parcours, le set du jour, ce qu'il y a à débloquer, l'équipement, les abris, le point haut et les crédits. */
@Composable
private fun FicheCompleteDepart(etat: ExplorerEtat, ctx: ContexteExplorer, d: work.igor.commun.explorer.DepartCourse, f: FicheCourse?) {
    val sport = d.sport
    if (f != null && f.complet && d.sport == work.igor.commun.explorer.SportCourse.RANDONNEE && d.distanceKm >= TREK_KM) Etapes(etat, ctx, d.id)
    val donnees by etat.sport.donnees.collectAsState()
    val lieux by etat.sport.lieux.collectAsState()
    val debloque = remember(f, lieux, donnees) { f?.let { CarteSport.aDebloquer(it.points, lieux, donnees?.collection, donnees?.territoire) } }
    if (debloque != null && (debloque.sommets.isNotEmpty() || debloque.territoirePct != null)) {
        Titre("À débloquer")
        Defile {
            debloque.sommets.forEach { x -> Medaille("medaille", x.nom?.takeIf { it.isNotBlank() } ?: "Un sommet", x.alt?.let { "sommet ${LigneSeance.milliers(it.toInt())} m" } ?: "sommet") }
            debloque.territoirePct?.let { Medaille("terrain", "Territoire", "+${"%.1f".format(java.util.Locale.FRANCE, it)} % découvert") }
        }
    }
    val conseils = remember(sport, donnees) { CarteSport.conseils(sport, donnees?.casier ?: emptyList()) }
    if (donnees != null && conseils.isNotEmpty()) {
        Titre("Équipement conseillé", 10.dp)
        // Trois places par ligne ; une place vide au casier se dit en ambre.
        for (l in conseils.chunked(3)) Row(Modifier.padding(bottom = 11.dp).fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            for (k in l) Column(Modifier.weight(1f).fillMaxHeight().creuxDoux(15.dp).padding(horizontal = 12.dp, vertical = 10.dp)) {
                TitreSport(k.place.nom, TenueSport.texte, 16.sp, lignes = 1)
                Courant(k.objet?.nom ?: "manque au casier", if (k.objet != null) TenueSport.pale else TenueSport.ambre, 13.5.sp, lignes = 2)
            }
            repeat(3 - l.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if (f == null) return
    work.igor.explorer.ecrans.sport.appli.PrendreUnSet(ctx, Modifier.padding(top = 4.dp))
    if (f.abris.isNotEmpty()) {
        Titre("Abris et points d'eau")
        f.abris.forEach { a -> Ligne("refuge", TenueSport.sourd, "${a.nom} · ${a.sorte} · à ${a.distanceM} m du tracé") }
    }
    f.pointHautM?.let { Ligne("terrain", TenueSport.sourd, "Point haut : $it m") }
    if (!f.complet) Ligne("alerte", TenueSport.ambre, "Tracé incomplet dans OpenStreetMap")
    if (f.credits.isNotEmpty()) Courant(f.credits.joinToString(" · "), TenueSport.sourd, 12.sp, Modifier.padding(top = 10.dp))
}

/** À partir de cette longueur, une randonnée se partage en jours. */
private const val TREK_KM = 20.0

/** « Étapes » : le parcours partagé en 2 à 6 jours (igor-geo), à votre rythme. */
@Composable
private fun Etapes(etat: ExplorerEtat, ctx: ContexteExplorer, id: String) {
    val sorties = ctx.igor?.appliSport?.sorties ?: return
    val allure by etat.sport.allure.collectAsState()
    var jours by remember(id) { androidx.compose.runtime.mutableStateOf(3) }
    var etapes by remember(id) { androidx.compose.runtime.mutableStateOf<List<work.igor.commun.sorties.EtapeSortie>?>(null) }
    androidx.compose.runtime.LaunchedEffect(id, jours) {
        etapes = null
        etapes = try { sorties.etapes(id, jours, allure) } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (_: Exception) { emptyList() }
    }
    Titre("Étapes")
    Defile { for (n in 2..6) Pilule("$n jours", choisie = n == jours, onClick = { jours = n }) }
    val l = etapes
    if (l == null) Courant("Igor partage le parcours…", TenueSport.pale, 13.sp, Modifier.padding(top = 10.dp))
    else if (l.isEmpty()) Courant("Les étapes n'ont pas pu se lire.", TenueSport.pale, 13.sp, Modifier.padding(top = 10.dp))
    else l.forEach { e ->
        Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
            TitreSport("Jour ${e.jour}", TenueSport.texte, 16.sp, Modifier.weight(1f), espace = 0.03.em)
            Chiffre("${LigneSeance.nombre(e.km)} km · ${work.igor.commun.sorties.dureeSortie(e.minutes)}", 13.sp, TenueSport.pale)
        }
    }
}

/* ----- Une de mes séances ----- */

@Composable
private fun FicheSeanceCarte(c: ChoixSport.Seance, lue: SeanceDetail?, pied: @Composable () -> Unit) {
    val r = lue?.resume
    val profil = remember(lue) { lue?.let { TraceSeance.de(it.seance.flux).second } }
    EnTete {
    Mesures(listOfNotNull(
        r?.distanceM?.takeIf { it > 0 }?.let { Mesure("Distance", DessinSport.km1(it / 1000), "km") },
        r?.dPlus?.takeIf { it >= 1 }?.let { Mesure("D+", LigneSeance.milliers(it.toInt()), "m") },
        r?.dureeS?.takeIf { it > 0 }?.let { Mesure("Durée", LigneSeance.duree(it)) },
        r?.allureMoyS?.takeIf { it > 0 }?.let { Mesure("Allure", "%d:%02d".format(it / 60, it % 60), "/km") },
    ))
    profil?.let { Profil(it, OR) }
    pied()
    }
    Pilules {
        Pastille("Ma séance", OR, Color(0xFF1D1503))
        Puce(r?.type?.nom ?: c.famille.nom)
        if (r?.fitId != null) Puce("Montre")
    }
    Column {
        val km = r?.distanceM?.takeIf { it > 0 }?.let { it / 1000 }
        if (profil != null && km != null) LesMontees(profil, km, OR)
        Sous("Parcours libre · il n'existe dans aucune base")
    }
}

private val MOIS = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")

/** « Sortie du 18 décembre », ou le nom que la personne lui a donné. */
private fun nomSeance(c: ChoixSport.Seance, lue: SeanceDetail?): String =
    lue?.resume?.nom?.takeIf { it.isNotBlank() } ?: Instant.ofEpochMilli(c.seance.debut).atZone(ZoneId.systemDefault())
        .let { "Sortie du ${if (it.dayOfMonth == 1) "1er" else "${it.dayOfMonth}"} ${MOIS[it.monthValue - 1]}" }

/* ----- Une piste ----- */

@Composable
private fun FichePiste(etat: ExplorerEtat, p: Piste, pied: @Composable () -> Unit) {
    val autour by etat.sentiers.pistes.collectAsState()
    // Dans une station (croquis 188) : ses pistes à elle, son nom dans les pilules, le dénivelé et la pente.
    val station by etat.sport.ski.choisie.collectAsState()
    val domaine by etat.sport.ski.domaine.collectAsState()
    val pistes = domaine ?: autour
    val altitudes by etat.sport.altitudesPiste.collectAsState()
    val trace = remember(p) { TracesSport.piste(p) }
    val longueurM = remember(p) { longueurM(p) }
    val alpin = p.sorte == Piste.Sorte.ALPIN
    // On descend une piste : le profil aussi, même si elle est tracée à l'envers.
    val profil = remember(altitudes, p) { altitudes?.let { a -> if (alpin && a.first() < a.last()) a.reversed() else a } }
    EnTete {
    val mesure = remember(altitudes, p) { altitudes?.let { StationsSki.mesure(it, Sentiers.echantillons(p.traces).longueurM) } }
    Mesures(listOfNotNull(if (longueurM >= 1000) Mesure("Longueur", DessinSport.km1(longueurM / 1000), "km") else Mesure("Longueur", "${longueurM.toInt()}", "m"),
        // Une boucle de fond revient d'où elle part : son dénivelé d'un bout à l'autre ne dirait rien.
        mesure?.takeIf { alpin && it.deniveleM > 0 }?.let { Mesure("Dénivelé", "−${LigneSeance.milliers(it.deniveleM)}", "m") },
        mesure?.takeIf { alpin && it.deniveleM > 0 }?.let { Mesure("Pente", "${it.pentePct}", "%") }))
    profil?.let { Profil(it, teinteFiche(p)) }
    pied()
    }
    Pilules {
        val noire = p.niveau == Piste.Niveau.NOIR
        Pastille(when { p.sorte == Piste.Sorte.REMONTEE -> "Remontée"; p.niveau == Piste.Niveau.AUCUN -> "Piste"; else -> "Piste ${p.niveau.mot}" },
            if (noire) TenueSport.texte else Color(android.graphics.Color.parseColor(trace.couleur)), if (noire) Color(0xFF141516) else Color.White,
            point = if (p.niveau == Piste.Niveau.AUCUN) null else if (noire) Color(0xFF141516) else Color.White)
        if (p.sorte != Piste.Sorte.REMONTEE) Puce(if (alpin) "Ski alpin" else p.sorte.mot)
        Puce(station?.nom ?: "OSM")
    }
    Column {
        if (profil != null && profil.size >= 2 && p.sorte != Piste.Sorte.REMONTEE) {
            Titre("La pente, d'après le relief", 0.dp)
            Mesures(listOfNotNull(Mesure("Départ", LigneSeance.milliers(profil.first().toInt()), "m"), Mesure("Arrivée", LigneSeance.milliers(profil.last().toInt()), "m"),
                Montees.plusRaidePct(profil, longueurM / 1000)?.let { Mesure("Plus raide", "$it", "%") }), 3)
        }
        val voisines = remember(p, pistes) { p.traces.firstOrNull()?.firstOrNull()?.let { d -> pistes.filter { it.id != p.id && it.sorte == p.sorte && it.nom.isNotBlank() && it.sorte != Piste.Sorte.REMONTEE && it.traces.firstOrNull()?.isNotEmpty() == true }
            .distinctBy { it.nom }.sortedBy { Sentiers.distanceM(it.traces[0][0], d) }.take(VOISINES) }.orEmpty() }
        if (voisines.isNotEmpty()) {
            Titre("Les pistes autour")
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { for (v in voisines) work.igor.explorer.ecrans.sport.appli.CarteParcours(v.traces.maxBy { it.size }, teinteFiche(v), Pistes.titre(v), "Piste ${v.niveau.mot} · ${longueurDite(v)}", apres = {}) { etat.sport.choisis(etat.sport.ski.choix(v)) } }
        }
        // La collection de la station : les pistes chargées autour, par couleur.
        val parNiveau = remember(pistes) { pistes.filter { it.sorte == Piste.Sorte.ALPIN }.groupingBy { it.niveau }.eachCount() }
        if (parNiveau.isNotEmpty()) {
            Titre("Collection de la station")
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                for (n in listOf(Piste.Niveau.VERT, Piste.Niveau.BLEU, Piste.Niveau.ROUGE, Piste.Niveau.NOIR)) Row(verticalAlignment = Alignment.CenterVertically) {
                    val noire = n == Piste.Niveau.NOIR
                    val teinte = if (noire) Color(0xFF0A0C10) else Color(android.graphics.Color.parseColor(Pistes.couleur(Piste.Sorte.ALPIN, n)))
                    Box(Modifier.size(14.dp).drawBehind {
                        if (noire) drawCircle(TenueSport.texte.copy(alpha = 0.6f), size.minDimension / 2 + 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                        drawCircle(teinte)
                    })
                    Chiffre("${parNiveau[n] ?: 0}", 15.sp, TenueSport.texte, Modifier.padding(start = 7.dp))
                    Courant(n.mot, TenueSport.pale, 13.sp, Modifier.padding(start = 5.dp))
                }
            }
        }
        Courant("© OpenStreetMap", TenueSport.sourd, 12.sp, Modifier.padding(top = 10.dp))
    }
}

/** Combien de pistes voisines la fiche propose. */
private const val VOISINES = 4

private fun noire(p: Piste) = p.niveau == Piste.Niveau.NOIR

/* ----- Les deux boutons ----- */

/** Au pied de la feuille : ils ne défilent pas avec elle, donc restent sous le doigt sur un écran bas (autoradio 1024×600). */
@Composable
private fun Pied(etat: ExplorerEtat, ctx: ContexteExplorer, c: ChoixSport, f: FicheCourse?, lue: SeanceDetail?) {
    val s = etat.sport
    val gestes = LocalGestes.current
    val muet by s.ficheMuette.collectAsState()
    val portee = rememberCoroutineScope()
    val montre = ctx.actions.montrePossible()
    /** Court sur ce tracé : envoyé à la montre si elle est là, contre le fantôme ; la feuille descend, le tracé reste. */
    fun demarre(nom: String, points: List<PointGeo>, km: Double, monteeM: Double) {
        if (montre) ctx.actions.envoieMontre(TraceGpx(nom, listOf(points), emptyList(), km, monteeM))
        gestes.onDemarre()
        portee.launch { etat.course.lance(points, ctx.carte) { ctx.igor?.fantome(it) } }
    }
    val aller = if (montre) "Démarrer → montre" else "Démarrer"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        when (c) {
            // Pas de tracé à suivre : le bouton le dit au lieu de rester un orange éteint.
            is ChoixSport.Depart -> BoutonTenue(if (f == null) (if (muet) "Pas de tracé" else "Lecture du tracé…") else if (f.points.size < 2) "Tracé incomplet" else aller,
                Modifier.weight(1f), principal = true, actif = f != null && f.points.size >= 2) {
                f?.let { demarre(it.nom.ifBlank { c.d.nom }, it.points, c.d.distanceKm, it.monteeM ?: 0.0) }
            }
            is ChoixSport.UnePiste -> {
                val trace = c.piste.traces.maxByOrNull { it.size }.orEmpty()
                BoutonTenue(aller, Modifier.weight(1f), principal = true, actif = trace.size >= 2) {
                    demarre(Pistes.titre(c.piste), trace, trace.zipWithNext { a, b -> Sentiers.distanceM(a, b) }.sum() / 1000, 0.0)
                }
            }
            is ChoixSport.Seance -> BoutonTenue("Ouvrir la séance", Modifier.weight(1f), principal = true) { s.ouvreSeance(c.seance.id) }
        }
        BoutonTenue("Carte", picto = "terrain") { gestes.onCarte() }
    }
    if (c is ChoixSport.Seance) {
                val trace = lue?.let { TraceSeance.de(it.seance.flux).first }?.takeIf { it.size >= 2 } ?: c.seance.trace
                BoutonTenue(if (montre) "Refaire → montre" else "Refaire", Modifier.fillMaxWidth(), actif = trace.size >= 2) {
                    demarre(nomSeance(c, lue), trace, (lue?.resume?.distanceM ?: trace.zipWithNext { a, b -> Sentiers.distanceM(a, b) }.sum()) / 1000, lue?.resume?.dPlus ?: 0.0)
                }
    }
}

/* ----- Les pièces de la feuille ----- */


/** Les pilules, en ligne ; elles passent à la ligne plutôt que d'être coupées. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pilules(contenu: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { contenu() }

/** La première pilule : pleine, à la couleur de ce qui est choisi. */
@Composable
private fun Pastille(t: String, fond: Color, encre: Color, point: Color? = null) =
    Row(Modifier.height(26.dp).clip(RoundedCornerShape(13.dp)).background(fond).padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        point?.let { Box(Modifier.padding(end = 6.dp).size(11.dp).clip(CircleShape).background(it)) }
        TitreSport(t, encre, 13.5.sp, lignes = 1, espace = 0.01.em)
    }

/** Une pilule discrète. */
@Composable
private fun Puce(t: String, picto: String? = null, avant: (@Composable () -> Unit)? = null, apres: (@Composable () -> Unit)? = null) =
    Row(Modifier.height(26.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF131A2A)).padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        avant?.invoke()
        picto?.let { PictoSport(it, TenueSport.pale, 13.dp, Modifier.padding(end = 3.dp)) }
        TitreSport(t, TenueSport.pale, 13.5.sp, lignes = 1, espace = 0.01.em)
        apres?.invoke()
    }

/** Le balisage tel qu'il est peint sur le terrain : un ou deux traits (GR : blanc sur rouge), ou la pastille ronde d'une piste. */
@Composable
private fun MarquePeinte(m: work.igor.commun.explorer.MarqueBalise) {
    fun teinte(c: String) = Color(android.graphics.Color.parseColor(c))
    // Un filet clair : une marque noire se voit aussi sur le bleu nuit.
    val filet = Modifier.padding(end = 6.dp)
    if (m.ronde) Box(filet.size(13.dp).clip(CircleShape).background(teinte(m.bandes.first())).border(1.dp, Color(0x99FFFFFF), CircleShape))
    else Column(filet, verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
        m.bandes.forEach { b -> Box(Modifier.size(18.dp, if (m.bandes.size == 1) 6.5.dp else 5.5.dp).clip(RoundedCornerShape(1.5.dp)).background(teinte(b))
            .then(if (b == "#1B1B1F") Modifier.border(0.8.dp, Color(0x99FFFFFF), RoundedCornerShape(1.5.dp)) else Modifier)) }
    }
}

@Composable
private fun Sous(t: String) { if (t.isNotBlank()) Courant(t.replaceFirstChar(Char::uppercase), TenueSport.pale, 13.5.sp, lignes = 2) }

/** Les mesures connues, sur quatre places (deux par deux déplié). */
@Composable
private fun Mesures(l: List<Mesure>, n: Int = 4) {
    if (l.isNotEmpty()) work.igor.explorer.ecrans.sport.appli.Cases(l.map { work.igor.explorer.ecrans.sport.appli.Quatre(it.titre, it.valeur, it.unite, it.couleur) }, n)
}

/** Le profil (IGN pour un départ, la montre pour une séance) : le trait à la couleur, un fondu dessous ; le doigt le parcourt. */
@Composable
private fun Profil(p: List<Double?>, teinte: Color) {
    if (p.count { it != null } < 2) return
    val gestes = LocalGestes.current; val touche = gestes.onTouche
    Column {
    Canvas(Modifier.fillMaxWidth().height(96.dp).pointerInput(p) {
        awaitEachGesture {
            val d = awaitFirstDown(); touche((d.position.x / size.width).coerceIn(0f, 1f))
            horizontalDrag(d.id) { touche((it.position.x / size.width).coerceIn(0f, 1f)); it.consume() }
        }
    }) {
        val v = p.filterNotNull(); val bas = v.min(); val ecart = (v.max() - bas).coerceAtLeast(1.0)
        val haut = 4.dp.toPx(); val h = size.height - 14.dp.toPx()
        // Un trou du profil est sauté : le trait relie les altitudes connues.
        val pts = p.mapIndexedNotNull { i, a -> a?.let { Offset(size.width * i / (p.size - 1).coerceAtLeast(1), haut + h * (1 - ((it - bas) / ecart).toFloat())) } }
        val trait = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
        val plein = Path().apply { addPath(trait); lineTo(pts.last().x, size.height); lineTo(pts[0].x, size.height); close() }
        // Le profil se dessine avec le tracé de la montagne ; le point promené s'y pose aussi.
        val fait = gestes.dessine(); val point = gestes.point()
        fun trace(alpha: Float) {
            drawPath(plein, Brush.verticalGradient(listOf(teinte.copy(alpha = 0.28f * alpha), Color.Transparent)))
            drawPath(trait, teinte.copy(alpha = alpha), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (fait >= 1f) trace(1f) else { trace(0.22f); clipRect(top = -4.dp.toPx(), right = size.width * fait) { trace(1f) } }
        if (point != null) {
            val x = size.width * point; val i = pts.indexOfFirst { it.x >= x }.coerceAtLeast(1); val a = pts[i - 1]; val b = pts[i]
            val y = if (b.x > a.x) a.y + (b.y - a.y) * ((x - a.x) / (b.x - a.x)).coerceIn(0f, 1f) else b.y
            drawLine(Color.White.copy(alpha = 0.25f), Offset(x, y), Offset(x, size.height), 1.dp.toPx())
            drawCircle(teinte, 6.dp.toPx(), Offset(x, y)); drawCircle(Color.White, 3.5.dp.toPx(), Offset(x, y))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
        val v = p.filterNotNull()
        Courant("${LigneSeance.milliers(v.min().toInt())} m au plus bas", TenueSport.sourd, 13.sp, lignes = 1)
        Courant("${LigneSeance.milliers(v.max().toInt())} m au plus haut", TenueSport.sourd, 13.sp, lignes = 1)
    }
    }
}

/** Une rangée qui défile, de bord à bord. */
@Composable
private fun Defile(contenu: @Composable () -> Unit) =
    Row(Modifier.debordeDroite(20.dp).defileEnLigne().padding(end = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { contenu() }

private fun chrono(s: Int) = if (s >= 3600) "%d:%02d".format(s / 3600, (s % 3600) / 60) else "%d:%02d".format(s / 60, s % 60)
