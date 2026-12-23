package work.igor.explorer.ecrans.ui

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

/**
 * Le fond de la feuille : le bleu nuit d'Igor Sport, plein, un peu plus clair en haut. Ni verre ni flou ici (demande du
 * 23 décembre) : les couleurs de la carte ne la teintent plus.
 */
internal val FOND_FEUILLE: Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val a = Math.toRadians(160.0); val dx = kotlin.math.sin(a).toFloat(); val dy = -kotlin.math.cos(a).toFloat()
        val demi = (kotlin.math.abs(size.width * dx) + kotlin.math.abs(size.height * dy)) / 2
        val c = Offset(size.width / 2, size.height / 2)
        return LinearGradientShader(Offset(c.x - dx * demi, c.y - dy * demi), Offset(c.x + dx * demi, c.y + dy * demi), listOf(Color(0xFF1C2740), Color(0xFF111A2D)))
    }
}

/** Une donnée de la feuille ; une donnée absente n'est jamais fabriquée ni montrée vide. */
private class Mesure(val titre: String, val valeur: String, val unite: String? = null, val couleur: Color = TenueSport.texte)

/**
 * La feuille du choix (croquis 178, planche B) : elle monte dès qu'une épingle est posée. Pour un départ, une piste ou une
 * de mes séances, la même forme : les pilules, le nom, une phrase, les mesures connues, le profil, deux boutons.
 * Tirée vers le bas, elle se range en une barre ([BarreDepartSport]) et le tracé reste ; [onFerme] (la croix) : plus rien
 * n'est choisi, et tout ce qui était caché revient.
 */
@Composable
internal fun FeuilleDepartSport(etat: ExplorerEtat, ctx: ContexteExplorer, c: ChoixSport, hauteurMax: Dp, modifier: Modifier, onFerme: () -> Unit) {
    val s = etat.sport
    val fiche by s.fiche.collectAsState()
    val lue by s.seanceLue.collectAsState()
    val densite = LocalDensity.current.density
    Feuille(
        onFerme = s::reduis, hauteurMax = hauteurMax, modifier = modifier.onSizeChanged { s.hauteurFeuille.value = (it.height / densite).toInt() },
        pied = { Pied(etat, ctx, c, fiche, lue) }, fond = FOND_FEUILLE, filet = Color.Transparent,
        marge = 20.dp, surPoignee = 10.dp, sousPoignee = 12.dp, rayon = 30.dp, ombre = 0.5f, ombreHaut = 24.dp, ombreFlou = 50.dp,
    ) {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                when (c) {
                    is ChoixSport.Depart -> FicheDepart(etat, ctx, c, fiche)
                    is ChoixSport.Seance -> FicheSeanceCarte(c, lue)
                    is ChoixSport.UnePiste -> FichePiste(etat, c.piste)
                }
            }
            Croix(Modifier.align(Alignment.TopEnd).offset(x = 11.dp, y = (-14).dp), onFerme)
        }
    }
}

/** La feuille rangée : le nom et la distance de ce qui est choisi. Touchée ou tirée vers le haut, elle se rouvre. */
@Composable
internal fun BarreDepartSport(c: ChoixSport, modifier: Modifier, onOuvre: () -> Unit, onFerme: () -> Unit) {
    val (nom, km) = when (c) {
        is ChoixSport.Depart -> c.d.nom to c.d.distanceKm
        is ChoixSport.Seance -> "Ma séance" to 0.0
        is ChoixSport.UnePiste -> Pistes.titre(c.piste) to 0.0
    }
    val tire = androidx.compose.foundation.gestures.rememberDraggableState { }
    Row(modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp).fillMaxWidth().height(56.dp).flottant(28.dp)
        .draggable(tire, androidx.compose.foundation.gestures.Orientation.Vertical, onDragStopped = { v -> if (v < 0) onOuvre() })
        .clickable(role = Role.Button, onClickLabel = "Rouvrir la fiche") { onOuvre() }.padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(teinteSport(c.famille)))
        TitreSport(nom, TenueSport.texte, 17.sp, Modifier.padding(start = 11.dp).weight(1f), lignes = 1)
        if (km > 0) Chiffre("${DessinSport.km1(km)} km", 14.sp, TenueSport.pale, Modifier.padding(horizontal = 8.dp))
        PictoSport("chevron-right", TenueSport.pale, 18.dp, Modifier.rotate(-90f))
        Croix(Modifier, onFerme)
    }
}

/* ----- Un départ ----- */

@Composable
private fun FicheDepart(etat: ExplorerEtat, ctx: ContexteExplorer, c: ChoixSport.Depart, f: FicheCourse?) {
    val s = etat.sport
    val d = c.d
    val fantomeS by s.fantomeS.collectAsState()
    val complete by s.ficheComplete.collectAsState()
    val muette by s.ficheMuette.collectAsState()
    val ici by etat.carte.position.collectAsState()
    val monteeM = f?.monteeM ?: d.monteeM
    val eloignement = remember(d, ici != null) { ici?.point?.let { Sentiers.distanceM(it, d.depart) / 1000 } ?: d.eloignementKm }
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
    Nom(d.nom)
    Sous(listOfNotNull("parcours balisé".takeIf { !(f?.reseau ?: d.reseau).isNullOrBlank() }, "boucle".takeIf { d.boucle }, d.source.uppercase().ifBlank { null }).joinToString(" · "))
    // Une estimation d'igor-geo, sinon la même règle ici ; un sport trop vague (route ou VTT, fond ou montée) n'en a pas.
    val estime = d.tempsMin ?: if (c.precis || c.famille !in setOf(FamilleSport.VELO, FamilleSport.SKI)) TracesSport.estimeMin(d.sport, d.distanceKm, monteeM) else null
    Mesures(listOfNotNull(
        Mesure("Distance", DessinSport.km1(d.distanceKm), "km").takeIf { d.distanceKm > 0 },
        monteeM?.let { Mesure("D+", LigneSeance.milliers(it.toInt()), "m") },
        estime?.let { Mesure("Estimé", CarteSport.duree(it)) },
        fantomeS?.let { Mesure("Fantôme", chrono(it), couleur = TenueSport.bleu) },
    ))
    f?.profil?.let { Profil(it, teinteSport(c.famille)) }
    if (muette) Courant("Igor n'a pas pu lire ce parcours : ni tracé ni profil.", TenueSport.pale, 13.sp, Modifier.padding(top = 12.dp))
    if (complete) FicheCompleteDepart(etat, ctx, d, f)
}

/** Ce que « Fiche complète » ajoute : les étapes d'un long parcours, le set du jour, ce qu'il y a à débloquer, l'équipement, les abris, le point haut et les crédits. */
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
        // Une case par place : la marque et une coche verte, ou une alerte ambre quand rien ne convient au casier.
        Defile {
            conseils.forEach { k ->
                val o = k.objet
                if (o != null) PuceMateriel(o.marque ?: o.nom, o.nom.takeIf { o.marque != null }, "check", TenueSport.vert)
                else PuceMateriel(k.place.nom, "manque au casier", "alerte", TenueSport.ambre)
            }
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
private fun FicheSeanceCarte(c: ChoixSport.Seance, lue: SeanceDetail?) {
    val r = lue?.resume
    Pilules {
        Pastille("Ma séance", OR, Color(0xFF1D1503))
        Puce(r?.type?.nom ?: c.famille.nom)
        if (r?.fitId != null) Puce("Montre")
    }
    Nom(nomSeance(c, lue))
    Sous("Parcours libre · il n'existe dans aucune base")
    Mesures(listOfNotNull(
        r?.distanceM?.takeIf { it > 0 }?.let { Mesure("Distance", DessinSport.km1(it / 1000), "km") },
        r?.dPlus?.takeIf { it >= 1 }?.let { Mesure("D+", LigneSeance.milliers(it.toInt()), "m") },
        r?.dureeS?.takeIf { it > 0 }?.let { Mesure("Durée", LigneSeance.duree(it)) },
        r?.allureMoyS?.takeIf { it > 0 }?.let { Mesure("Allure", "%d:%02d".format(it / 60, it % 60), "/km") },
    ))
    val profil = remember(lue) { lue?.let { TraceSeance.de(it.seance.flux).second } }
    profil?.let { Profil(it, OR) }
}

private val MOIS = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")

/** « Sortie du 18 décembre », ou le nom que la personne lui a donné. */
private fun nomSeance(c: ChoixSport.Seance, lue: SeanceDetail?): String =
    lue?.resume?.nom?.takeIf { it.isNotBlank() } ?: Instant.ofEpochMilli(c.seance.debut).atZone(ZoneId.systemDefault())
        .let { "Sortie du ${if (it.dayOfMonth == 1) "1er" else "${it.dayOfMonth}"} ${MOIS[it.monthValue - 1]}" }

/* ----- Une piste ----- */

@Composable
private fun FichePiste(etat: ExplorerEtat, p: Piste) {
    val autour by etat.sentiers.pistes.collectAsState()
    // Dans une station (croquis 188) : ses pistes à elle, son nom dans les pilules, le dénivelé et la pente.
    val station by etat.sport.ski.choisie.collectAsState()
    val domaine by etat.sport.ski.domaine.collectAsState()
    val pistes = domaine ?: autour
    val altitudes by etat.sport.altitudesPiste.collectAsState()
    val complete by etat.sport.ficheComplete.collectAsState()
    val trace = remember(p) { TracesSport.piste(p) }
    val longueurM = remember(p) { p.traces.sumOf { t -> t.zipWithNext { a, b -> Sentiers.distanceM(a, b) }.sum() } }
    val alpin = p.sorte == Piste.Sorte.ALPIN
    Pilules {
        val noire = p.niveau == Piste.Niveau.NOIR
        Pastille(when { p.sorte == Piste.Sorte.REMONTEE -> "Remontée"; p.niveau == Piste.Niveau.AUCUN -> "Piste"; else -> "Piste ${p.niveau.mot}" },
            if (noire) TenueSport.texte else Color(android.graphics.Color.parseColor(trace.couleur)), if (noire) Color(0xFF141516) else Color.White,
            point = if (p.niveau == Piste.Niveau.AUCUN) null else if (noire) Color(0xFF141516) else Color.White)
        if (p.sorte != Piste.Sorte.REMONTEE) Puce(if (alpin) "Ski alpin" else p.sorte.mot)
        Puce(station?.nom ?: "OSM")
    }
    Nom(Pistes.titre(p))
    val remontee = remember(p, pistes) { if (alpin) TracesSport.remonteeProche(p, pistes) else null }
    Sous(listOfNotNull(if (alpin) "Descente" else Pistes.sousTitre(p), remontee?.let { "remontée la plus proche : $it" }).joinToString(" · "))
    val mesure = remember(altitudes, p) { altitudes?.let { StationsSki.mesure(it, Sentiers.echantillons(p.traces).longueurM) } }
    Mesures(listOfNotNull(if (longueurM >= 1000) Mesure("Longueur", DessinSport.km1(longueurM / 1000), "km") else Mesure("Longueur", "${longueurM.toInt()}", "m"),
        // Une boucle de fond revient d'où elle part : son dénivelé d'un bout à l'autre ne dirait rien.
        mesure?.takeIf { alpin && it.deniveleM > 0 }?.let { Mesure("Dénivelé", "−${LigneSeance.milliers(it.deniveleM)}", "m") },
        mesure?.takeIf { alpin && it.deniveleM > 0 }?.let { Mesure("Pente", "${it.pentePct}", "%") }))
    // On descend une piste : le profil aussi, même si elle est tracée à l'envers.
    altitudes?.let { a -> Profil(if (alpin && a.first() < a.last()) a.reversed() else a, if (noire(p)) TenueSport.texte else Color(android.graphics.Color.parseColor(trace.couleur))) }
    if (complete) {
        // La collection de la station : les pistes chargées autour, par couleur.
        val parNiveau = remember(pistes) { pistes.filter { it.sorte == Piste.Sorte.ALPIN }.groupingBy { it.niveau }.eachCount() }
        if (parNiveau.isNotEmpty()) {
            Titre("Pistes autour", 14.dp)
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

private fun noire(p: Piste) = p.niveau == Piste.Niveau.NOIR

/* ----- Les deux boutons ----- */

/** Au pied de la feuille : ils ne défilent pas avec elle, donc restent sous le doigt sur un écran bas (autoradio 1024×600). */
@Composable
private fun Pied(etat: ExplorerEtat, ctx: ContexteExplorer, c: ChoixSport, f: FicheCourse?, lue: SeanceDetail?) {
    val s = etat.sport
    val complete by s.ficheComplete.collectAsState()
    val muet by s.ficheMuette.collectAsState()
    val portee = rememberCoroutineScope()
    val montre = ctx.actions.montrePossible()
    /** Court sur ce tracé : envoyé à la montre si elle est là, contre le fantôme ; la feuille descend, le tracé reste. */
    fun demarre(nom: String, points: List<PointGeo>, km: Double, monteeM: Double) {
        if (montre) ctx.actions.envoieMontre(TraceGpx(nom, listOf(points), emptyList(), km, monteeM))
        s.ficheOuverte.value = false
        portee.launch { etat.course.lance(points, ctx.carte) { ctx.igor?.fantome(it) } }
    }
    val station by s.ski.choisie.collectAsState()
    val aller = if (montre) "Démarrer → montre" else "Démarrer"
    Row(Modifier.padding(top = 6.dp, bottom = 8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when (c) {
            // Pas de tracé à suivre : le bouton le dit au lieu de rester un orange éteint.
            is ChoixSport.Depart -> BoutonTenue(if (f == null) (if (muet) "Pas de tracé" else "Lecture du tracé…") else if (f.points.size < 2) "Tracé incomplet" else aller,
                Modifier.weight(1.17f), principal = true, actif = f != null && f.points.size >= 2) {
                f?.let { demarre(it.nom.ifBlank { c.d.nom }, it.points, c.d.distanceKm, it.monteeM ?: 0.0) }
            }
            is ChoixSport.UnePiste -> {
                val trace = c.piste.traces.maxByOrNull { it.size }.orEmpty()
                BoutonTenue(aller, Modifier.weight(1.17f), principal = true, actif = trace.size >= 2) {
                    demarre(Pistes.titre(c.piste), trace, trace.zipWithNext { a, b -> Sentiers.distanceM(a, b) }.sum() / 1000, 0.0)
                }
            }
            is ChoixSport.Seance -> {
                BoutonTenue("Ouvrir la séance", Modifier.weight(1.17f), principal = true) { s.ouvreSeance(c.seance.id) }
                val trace = lue?.let { TraceSeance.de(it.seance.flux).first }?.takeIf { it.size >= 2 } ?: c.seance.trace
                BoutonTenue(if (montre) "Refaire → montre" else "Refaire", Modifier.weight(1f), actif = trace.size >= 2) {
                    demarre(nomSeance(c, lue), trace, (lue?.resume?.distanceM ?: trace.zipWithNext { a, b -> Sentiers.distanceM(a, b) }.sum()) / 1000, lue?.resume?.dPlus ?: 0.0)
                }
            }
        }
        if (c is ChoixSport.UnePiste && station != null) BoutonTenue("La station", Modifier.weight(1f)) { s.ski.fermeFeuille(); s.ferme() }
        else if (c !is ChoixSport.Seance) BoutonTenue(if (complete) "Fiche courte" else "Fiche complète", Modifier.weight(1f)) { s.ficheComplete.value = !complete }
    }
}

/* ----- Les pièces de la feuille ----- */

/** La croix (34, 48 au doigt), en haut à droite. */
@Composable
internal fun Croix(modifier: Modifier, onFerme: () -> Unit) {
    Box(modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { onFerme() }.semantics { contentDescription = "Fermer" }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(34.dp).reliefSport(17.dp, doux = true), contentAlignment = Alignment.Center) { PictoSport("x", TenueSport.pale, 15.dp) }
    }
}

/** Les pilules, en ligne ; elles passent à la ligne plutôt que d'aller sous la croix. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pilules(contenu: @Composable () -> Unit) =
    FlowRow(Modifier.padding(end = 34.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { contenu() }

/** La première pilule : pleine, à la couleur de ce qui est choisi. */
@Composable
private fun Pastille(t: String, fond: Color, encre: Color, point: Color? = null) =
    Row(Modifier.height(26.dp).clip(RoundedCornerShape(13.dp)).background(fond).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        point?.let { Box(Modifier.padding(end = 6.dp).size(11.dp).clip(CircleShape).background(it)) }
        TitreSport(t, encre, 12.5.sp, lignes = 1, espace = 0.03.em)
    }

/** Une pilule en creux. */
@Composable
private fun Puce(t: String, picto: String? = null, avant: (@Composable () -> Unit)? = null, apres: (@Composable () -> Unit)? = null) =
    Row(Modifier.height(26.dp).creuxSport(13.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        avant?.invoke()
        picto?.let { PictoSport(it, TenueSport.pale, 13.dp, Modifier.padding(end = 3.dp)) }
        TitreSport(t, TenueSport.pale, 12.5.sp, lignes = 1, espace = 0.03.em)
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
private fun Nom(t: String) = TitreSport(t, TenueSport.texte, 30.sp, Modifier.padding(top = 9.dp), lignes = 2, espace = 0.012.em)

@Composable
private fun Sous(t: String) { if (t.isNotBlank()) Courant(t.replaceFirstChar(Char::uppercase), TenueSport.pale, 13.sp, Modifier.padding(top = 3.dp), lignes = 2) }

/** Les mesures connues, sur quatre places ; une seule reste à la taille d'une case. */
@Composable
private fun Mesures(l: List<Mesure>) {
    if (l.isEmpty()) return
    Row(Modifier.padding(top = 14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        l.forEach { m ->
            Column((if (l.size == 1) Modifier.width(88.dp) else Modifier.weight(1f)).creuxSport(14.dp).padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)) {
                Etiquette(m.titre, taille = 9.5.sp, espace = 0.14.em)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
                    Chiffre(m.valeur, 17.sp, m.couleur, Modifier.alignByBaseline())
                    m.unite?.let { Courant(it, TenueSport.pale, 11.5.sp, Modifier.padding(start = 3.dp).alignByBaseline(), lignes = 1) }
                }
            }
        }
        // Deux ou trois mesures gardent la taille d'une case sur quatre places.
        if (l.size in 2..3) Spacer(Modifier.weight((4 - l.size).toFloat()).padding(end = (8 * (3 - l.size)).dp))
    }
}

/** Le profil (IGN pour un départ, la montre pour une séance) : le trait à la couleur, un fondu dessous. */
@Composable
private fun Profil(p: List<Double?>, teinte: Color) {
    if (p.count { it != null } < 2) return
    Canvas(Modifier.padding(top = 12.dp).fillMaxWidth().height(46.dp)) {
        val v = p.filterNotNull(); val bas = v.min(); val ecart = (v.max() - bas).coerceAtLeast(1.0)
        val haut = 2.dp.toPx(); val h = size.height - 8.dp.toPx()
        // Un trou du profil est sauté : le trait relie les altitudes connues.
        val pts = p.mapIndexedNotNull { i, a -> a?.let { Offset(size.width * i / (p.size - 1).coerceAtLeast(1), haut + h * (1 - ((it - bas) / ecart).toFloat())) } }
        val trait = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
        val plein = Path().apply { addPath(trait); lineTo(pts.last().x, size.height); lineTo(pts[0].x, size.height); close() }
        drawPath(plein, Brush.verticalGradient(listOf(teinte.copy(alpha = 0.30f), Color.Transparent)))
        drawPath(trait, teinte, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Une rangée qui défile, de bord à bord. */
@Composable
private fun Defile(contenu: @Composable () -> Unit) =
    Row(Modifier.debordeDroite(20.dp).defileEnLigne().padding(end = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { contenu() }

private fun chrono(s: Int) = if (s >= 3600) "%d:%02d".format(s / 3600, (s % 3600) / 60) else "%d:%02d".format(s / 60, s % 60)
