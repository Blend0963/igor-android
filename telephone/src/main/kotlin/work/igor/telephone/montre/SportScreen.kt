package work.igor.telephone.montre

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import work.igor.commun.montre.Arret
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.de
import work.igor.commun.montre.titre
import work.igor.commun.montre.Coloration
import work.igor.commun.montre.DetectionSite
import work.igor.commun.montre.Detections
import work.igor.connect.contrat.Activites
import work.igor.commun.montre.Formats
import work.igor.commun.montre.ListeSeances
import work.igor.commun.montre.ModeCouleur
import work.igor.commun.montre.PointTrace
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.montre.SeanceResume
import work.igor.commun.montre.Record
import work.igor.commun.montre.LecturesSite
import work.igor.commun.montre.Zones
import work.igor.commun.montre.couleurs
import work.igor.commun.montre.distances
import work.igor.commun.montre.pentes
import work.igor.commun.montre.trace
import work.igor.commun.montre.vitesses
import work.igor.commun.explorer.PointGeo
import work.igor.connect.contrat.Seance
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.txt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** La liste des séances et ce qu'en montre la page Sport. */
data class DonneesSport(val montre: EtatMontre = EtatMontre(), val liste: ListeSeances? = null, val probleme: String? = null,
                        /** Les activités détectées seules par la montre (rien n'a été lancé) : à part, plus discrètes. */
                        val detections: Detections = Detections())

/** Les chiffres de la semaine en cours (lundi à dimanche). */
data class SemaineSport(val km: Double, val dureeS: Int, val dPlus: Double, val kmParJour: List<Double>)

internal fun semaineSport(seances: List<SeanceResume>, maintenant: Long, zone: ZoneId): SemaineSport {
    val lundi = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate().let { it.minusDays((it.dayOfWeek.value - 1).toLong()) }
    val dedans = seances.filter { val d = Instant.ofEpochMilli(it.debut).atZone(zone).toLocalDate(); !d.isBefore(lundi) && d.isBefore(lundi.plusDays(7)) }
    val parJour = (0 until 7).map { k -> dedans.filter { Instant.ofEpochMilli(it.debut).atZone(zone).toLocalDate() == lundi.plusDays(k.toLong()) }.sumOf { (it.distanceM ?: 0.0) / 1000 } }
    return SemaineSport(dedans.sumOf { (it.distanceM ?: 0.0) / 1000 }, dedans.sumOf { it.dureeS }, dedans.sumOf { it.dPlus ?: 0.0 }, parJour)
}

/** « hier 18:12 », « jeudi », « 12 nov. ». */
internal fun quand(t: Long, maintenant: Long, zone: ZoneId, avecHeure: Boolean = true): String {
    val z = Instant.ofEpochMilli(t).atZone(zone)
    val d = z.toLocalDate()
    val ecart = ChronoUnit.DAYS.between(d, Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate())
    val jour = when {
        ecart == 0L -> "aujourd'hui"
        ecart == 1L -> "hier"
        ecart in 2..6 -> d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRANCE)
        else -> "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.FRANCE)}"
    }
    return if (avecHeure) "$jour ${"%02d:%02d".format(z.hour, z.minute)}" else jour
}

private val PAS_DE_DISTANCE = setOf("salle", "natation")

/**
 * Sport, les séances (croquis 84, écran 5) : la dernière sortie en grand ([onApercu] l'ouvre sur la carte Sport,
 * croquis 95 ; null sans la carte : elle s'ouvre alors comme une séance), puis la semaine et la liste, que [filtre] limite à
 * une catégorie (demande 9).
 */
@Composable
fun SportVue(d: DonneesSport, maintenant: Long, zone: ZoneId, filtre: Categorie? = null, onFiltre: (Categorie?) -> Unit = {},
             onApercu: ((String) -> Unit)? = null, onEnvoyerGpx: (() -> Unit)? = null, onPlus: (() -> Unit)? = null,
             onIgorSport: ((PageSport) -> Unit)? = null, onSeance: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        TitrePage("Sport", null, etatCourt(d.montre, zone, batterie = false))
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            d.probleme?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.ambre), modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) }
            onIgorSport?.let { EntreesIgorSport(it) }
            onIgorSport?.let { o -> Tuile("Bilan de l'année", Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth(), onClick = { o(PageSport.BILAN) }, droite = "›") {} }
            onEnvoyerGpx?.let { work.igor.telephone.coeur.Bouton("Envoyer un GPX à la montre", it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) }
            // L'aperçu santé n'est pas une séance de sport (le site ne le met plus dans la liste ; un cache d'avant, si).
            val seances = d.liste?.seances.orEmpty().filter { it.type.groupe != "sante" }
            if (seances.isEmpty()) {
                work.igor.telephone.coeur.Vide("Pas encore de séance", "Une séance enregistrée par la montre arrive ici à la synchronisation suivante.")
                DetecteesMontre(d.detections.detections, maintenant, zone)
                return@Column
            }
            derniereSortie(seances)?.let { a -> ApercuSortie(a, maintenant, zone, onApercu != null) { (onApercu ?: onSeance)(a.id) } }
            val s = semaineSport(seances, maintenant, zone)
            Tuile("Cette semaine", Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(top = 2.dp)) {
                    Chiffre(Formats.km(s.km * 1000), "km", 32.sp)
                    Chiffre(Formats.heures(s.dureeS), taille = 32.sp)
                    if (s.dPlus > 0) Chiffre("+" + Formats.entier(s.dPlus.toInt()), "m", 32.sp)
                }
                Barres(s.kmParJour.map { it.toFloat() }, listOf("l", "m", "m", "j", "v", "s", "d"), IgorColors.rouge, Modifier.fillMaxWidth().padding(top = 8.dp), hauteur = 48.dp)
            }
            Spacer(Modifier.height(4.dp))
            FiltreCategories(categoriesPresentes(seances), filtre, onFiltre)
            val visibles = seances.de(filtre)
            if (visibles.isEmpty()) Sous("    Aucune séance dans cette catégorie.", IgorColors.sourd)
            visibles.forEach { LigneSeance(it, maintenant, zone) { onSeance(it.id) } }
            if (d.liste?.suite != null && onPlus != null) Text("Séances plus anciennes ›", style = txt.copy(fontSize = 15.sp, color = IgorColors.cyan),
                modifier = Modifier.clickable(role = Role.Button, onClick = onPlus).padding(horizontal = 18.dp, vertical = 10.dp))
            if (filtre == null) DetecteesMontre(d.detections.detections, maintenant, zone)
            d.liste?.records?.takeIf { it.isNotEmpty() }?.let { r ->
                Tuile("Records", Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()) {
                    lignesRecords(r).forEach { Text(it, style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 4.dp)) }
                }
            }
        }
    }
}

@Composable
private fun LigneSeance(s: SeanceResume, maintenant: Long, zone: ZoneId, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(IgorColors.carte2), contentAlignment = Alignment.Center) {
            if (s.apercu.size >= 2) TraceDessinee(apercu(s.apercu), emptyList(), Modifier.fillMaxSize().padding(4.dp), epaisseur = 2.5.dp, quadrillage = false, unie = couleurCategorie(s.categorie))
            else Picto(s.type, taille = 32.dp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.titre(), style = txt.copy(fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(categorieEnPlus(s), quand(s.debut, maintenant, zone), Formats.duree(s.dureeS),
                if (s.sport in setOf("course", "trail", "marche")) (s.allureMoyS?.let(Formats::duree) ?: Formats.allure(s.distanceM, s.dureeS))?.let { "$it /km" } else s.dPlus?.takeIf { it > 0 }?.let { "+" + Formats.entier(it.toInt()) + " m" },
                if (s.gps == false || s.apercu.size < 2) "sans GPS" else null,
            ).joinToString(" · "), style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            val km = s.distanceM?.takeIf { it >= 100 && s.sport !in PAS_DE_DISTANCE }
            Text(km?.let { Formats.km(it) } ?: "${s.dureeS / 60}", style = txt.copy(fontSize = 20.sp, fontWeight = FontWeight.Light))
            Text(if (km != null) "km" else "min", style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd))
        }
    }
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(IgorColors.trait))
}

/**
 * « Détecté par la montre » : les activités que la montre a remarquées seule (Move IQ), sans séance lancée. À part des
 * séances et plus discrètes : petites lignes grises, qu'on ne peut pas ouvrir (il n'y a ni tracé ni fichier).
 */
@Composable
internal fun DetecteesMontre(l: List<DetectionSite>, maintenant: Long, zone: ZoneId, max: Int = 12) {
    if (l.isEmpty()) return
    val recentes = l.sortedByDescending { it.debut }
    Text("Détecté par la montre", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd, fontWeight = FontWeight.Medium),
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 2.dp))
    Text("Remarqué par la montre seule, sans séance lancée.", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd),
        modifier = Modifier.padding(horizontal = 18.dp))
    recentes.take(max).forEach { x ->
        val t = Activites.type(x.type)
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Picto(t, taille = 18.dp, couleur = IgorColors.sourd)
            Spacer(Modifier.width(10.dp))
            Text("${t.nom} · ${x.dureeS / 60} min", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
            Text(quand(x.debut, maintenant, zone), style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
        }
    }
    if (recentes.size > max) Text("et ${recentes.size - max} de plus", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 46.dp, vertical = 2.dp))
}

private fun apercu(p: List<PointGeo>): List<PointTrace> = p.mapIndexed { i, g -> PointTrace(i, g.lat, g.lon, i.toDouble() / (p.size - 1)) }

/** Les records rendus par le site, une ligne par sport : « Course · 10 km 56:12 · plus longue 21,1 km ». */
internal fun lignesRecords(r: List<Record>): List<String> = r.mapNotNull { x ->
    val morceaux = buildList {
        LecturesSite.DISTANCES.forEach { d -> x.temps[d]?.let { add("${d / 1000} km ${Formats.duree(it.valeur.toInt())}") } }
        x.distanceM?.takeIf { it.valeur >= 100 }?.let { add("plus longue ${Formats.km(it.valeur)} km") }
        x.dureeS?.let { add("plus longtemps ${Formats.heures(it.valeur.toInt())}") }
        x.dPlus?.takeIf { it.valeur > 0 }?.let { add("+" + Formats.entier(it.valeur.toInt()) + " m") }
    }
    // Chaque morceau reste sur une ligne (espaces insécables) : un retour ne coupe jamais « 21,1 | km ».
    if (morceaux.isEmpty() || x.sport == "autre") null else (listOf(Formats.sport(x.sport)) + morceaux.map { it.replace(' ', '\u00A0') }).joinToString(" · ")
}

/** Le titre d'une séance : son nom, sinon son sport, et quand (« Course · hier 18:12 », « Tour du lac · hier 18:12 »). */
internal fun titreSeance(d: SeanceDetail, maintenant: Long, zone: ZoneId) = "${d.resume.titre()} · ${quand(d.seance.debut, maintenant, zone)}"

/** La petite carte d'une séance : Mapbox (module explorer) s'il est dans l'application, sinon le tracé dessiné ([TraceDessinee]). */
typealias CarteSeance = @Composable (Modifier, Seance, List<Arret>) -> Unit

val carteDessinee: CarteSeance = { m, s, a -> TraceDessinee(trace(s.flux), a, m.clip(RoundedCornerShape(16.dp)).background(IgorColors.carte)) }

/** Une séance (croquis 84, écran 6) : le tracé coloré, les chiffres, les meilleurs temps, la météo, les portions (du site). */
@Composable
fun SeanceVue(d: SeanceDetail, mode: ModeCouleur, onMode: (ModeCouleur) -> Unit, zonesMax: Int?, maintenant: Long, zone: ZoneId,
              onRetour: () -> Unit, onCourbes: () -> Unit, carte: CarteSeance = carteDessinee, onEffacer: (() -> Unit)? = null,
              onRenommer: (() -> Unit)? = null, onCarte: (() -> Unit)? = null, photos: (@Composable () -> Unit)? = null) {
    val s = d.seance
    val zones = Zones.de(d.resume.zonesMax ?: zonesMax, s.poulsMax)
    val arrets = remember(s, mode, zones) { couleurs(s.flux, mode, zones) }
    val avecGps = remember(s) { trace(s.flux).size >= 2 }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        TitrePage(titreSeance(d, maintenant, zone), onRetour)
        if (categorieEnPlus(d.resume) != null || onRenommer != null) Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(d.resume.categorie.nom, style = txt.copy(fontSize = 13.sp, color = couleurCategorie(d.resume.categorie)), modifier = Modifier.weight(1f))
            if (onRenommer != null) Text("Renommer", style = txt.copy(fontSize = 14.sp, color = IgorColors.cyan),
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onRenommer).padding(horizontal = 10.dp, vertical = 6.dp))
        }
        if (avecGps) {
            carte(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(300.dp), s, arrets)
            PucesModes(mode, onMode)
            if (arrets.isEmpty()) Sous("    Pas de ${mode.titre.lowercase()} mesuré dans cette séance.", IgorColors.sourd)
            else Legende(Coloration.legende(mode), Modifier.padding(horizontal = 16.dp))
        } else Text("Pas de tracé pour cette séance (sans GPS) : les courbes restent.", style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
        val chiffres = buildList {
            s.distanceM?.takeIf { it >= 100 }?.let { add(Triple("distance", Formats.km(it), "km")) }
            add(Triple("temps", Formats.duree(s.dureeS), null))
            if (s.sport in setOf("velo", "vtt")) s.distanceM?.takeIf { it >= 100 && s.dureeS > 0 }?.let { add(Triple("vitesse", Formats.km(it / s.dureeS * 3600), "km/h")) }
            else Formats.allure(s.distanceM, s.dureeS)?.let { add(Triple("allure", it, "/km")) }
            s.poulsMoy?.let { add(Triple("pouls moyen", it.toString(), null)) }
            s.dPlus?.takeIf { it > 0 }?.let { add(Triple("dénivelé", "+" + Formats.entier(it.toInt()), "m")) }
            s.cadenceMoy?.let { add(Triple("cadence", it.toString(), null)) }
            s.calories?.let { add(Triple("calories", it.toString(), null)) }
        }
        chiffres.chunked(3).forEach { ligne ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                ligne.forEach { (t, v, u) ->
                    Column(Modifier.weight(1f)) { Sous(t); Chiffre(v, u, 26.sp) }
                }
                repeat(3 - ligne.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        d.resume.meilleurs.takeIf { it.isNotEmpty() }?.let { m ->
            Text("Meilleurs temps : " + m.entries.sortedBy { it.key }.joinToString(" · ") { (dist, t) -> "${dist / 1000} km ${Formats.duree(t)}" },
                style = txt.copy(fontSize = 14.sp), modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
        }
        d.resume.meteo?.let { m ->
            val t = listOfNotNull(m.temp?.let { "${it.toInt()} °C" }, m.condition, m.vent?.let { "vent ${it.toInt()} km/h" }, m.pluie?.takeIf { it > 0 }?.let { "pluie ${Formats.km(it * 1000)} mm" })
            if (t.isNotEmpty()) Text("Météo de la sortie : " + t.joinToString(" · "), style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
        }
        if (d.portions.isNotEmpty()) Tuile("Mes portions", Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
            d.portions.forEach { p ->
                val ici = p.passage(s.id)
                val record = ici != null && p.meilleur != null && ici.tempsS <= p.meilleur!!.tempsS
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(p.longueurM?.let { "${Formats.km(it)} km" } ?: "Portion", style = txt.copy(fontSize = 14.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(ici?.let { Formats.duree(it.tempsS) }, if (record) "record" else p.meilleur?.let { "meilleur ${Formats.duree(it.tempsS)}" },
                        "${p.passages.size} passage${if (p.passages.size > 1) "s" else ""}").joinToString(" · "),
                        style = txt.copy(fontSize = 14.sp, color = if (record) vertSante else IgorColors.pale))
                }
            }
        }
        TuileTousLesChiffres(tousLesChiffres(s, d.resume, zone))
        photos?.invoke()
        if (avecGps && onCarte != null) work.igor.telephone.coeur.Bouton("Voir sur la carte ›", onCarte, Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(), work.igor.telephone.coeur.SorteBouton.PRINCIPAL)
        if (s.flux.t.size >= 2) work.igor.telephone.coeur.Bouton("Courbes et rejouer", onCourbes, Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth())
        if (onEffacer != null) BoutonConfirme("Effacer cette séance", "Effacer pour de bon ?", onEffacer)
    }
}

/** Un bouton qui efface : un premier appui demande la confirmation, le second efface. */
@Composable
internal fun BoutonConfirme(texte: String, confirmation: String, onConfirme: () -> Unit) {
    var arme by remember { mutableStateOf(false) }
    work.igor.telephone.coeur.Bouton(if (arme) confirmation else texte, { if (arme) { arme = false; onConfirme() } else arme = true },
        Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(), work.igor.telephone.coeur.SorteBouton.DANGER)
}

/** Les mesures d'une séance au point [i], pour le curseur commun. */
internal data class AuPoint(val tS: Int, val km: Double?, val allure: String?, val bpm: Int?, val alt: Double?, val cadence: Int?, val pente: Double?)

internal fun auPoint(s: Seance, i: Int, dist: List<Double?>, vit: List<Double?>, pen: List<Double?>): AuPoint {
    val f = s.flux
    fun <T> c(l: List<T?>) = l.getOrNull(i)
    return AuPoint(f.t.getOrElse(i) { 0 }, dist.getOrNull(i)?.let { it / 1000 }, Formats.allureDe(vit.getOrNull(i)), c(f.bpm), c(f.alt), c(f.cadence), pen.getOrNull(i))
}

/** Une courbe lissée pour l'affichage (moyenne glissante, et 400 points au plus). */
internal fun lisse(v: List<Double?>, n: Int = 400, fenetre: Int = 5): List<Float?> {
    if (v.isEmpty()) return emptyList()
    val pas = maxOf(1, v.size / n)
    return (v.indices step pas).map { i ->
        val autour = (maxOf(0, i - fenetre * pas) until minOf(v.size, i + fenetre * pas + 1)).mapNotNull { v[it] }
        if (autour.isEmpty()) null else autour.average().toFloat()
    }
}

/**
 * Les courbes liées (croquis 84, écrans 7 et 8) : allure, pouls, altitude, cadence, un curseur commun que le doigt
 * fait glisser, le point qui bouge sur le tracé, le temps par zone ; et la sortie rejouée (×10, ×60, ×300).
 */
@Composable
fun CourbesVue(d: SeanceDetail, zonesMax: Int?, onRetour: () -> Unit, curseurDepart: Float = 0f, enLecture: Boolean = false) {
    val s = d.seance
    val f = s.flux
    var curseur by remember(s) { mutableStateOf(curseurDepart) }
    var lecture by remember { mutableStateOf(enLecture) }
    var vitesse by remember { mutableStateOf(60) }
    val dist = remember(s) { distances(f) }
    val vit = remember(s) { vitesses(f) }
    val pen = remember(s) { pentes(f) }
    val tr = remember(s) { trace(f) }
    val zones = Zones.de(d.resume.zonesMax ?: zonesMax, s.poulsMax)
    val n = f.t.size
    val i = if (n == 0) 0 else (curseur * (n - 1)).toInt().coerceIn(0, n - 1)
    val p = auPoint(s, i, dist, vit, pen)
    val vitesseActuelle by rememberUpdatedState(vitesse)
    LaunchedEffect(lecture, s) {
        val duree = f.t.lastOrNull()?.takeIf { it > 0 } ?: return@LaunchedEffect
        while (lecture) {
            delay(100)
            curseur = (curseur + 0.1f * vitesseActuelle / duree).let { if (it >= 1f) { lecture = false; 1f } else it }
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        TitrePage("Courbes", onRetour, listOfNotNull(p.km?.let { "km ${Formats.km(it * 1000)}" }, Formats.duree(p.tS)).joinToString(" · "))
        if (tr.size >= 2) {
            val fraction = tr.firstOrNull { it.index >= i }?.fraction?.toFloat() ?: 1f
            Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(170.dp)) {
                TraceDessinee(tr, couleurs(f, ModeCouleur.Effort, zones), Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(IgorColors.carte), curseur = fraction, epaisseur = 3.5.dp)
                Column(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(10.dp)).background(IgorColors.fond.copy(alpha = 0.85f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(Formats.duree(p.tS), style = txt.copy(fontSize = 13.sp))
                    Text(listOfNotNull(p.bpm?.let { "♥ $it" }, p.alt?.let { "${it.toInt()} m" }).joinToString(" · "), style = txt.copy(fontSize = 13.sp))
                    p.pente?.let { Text("pente ${"%.1f".format(Locale.FRANCE, it * 100)} %", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale)) }
                }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp).pointerInput(n) {
            detectTapGestures { o -> curseur = (o.x / size.width).coerceIn(0f, 1f) }
        }.pointerInput(n) {
            detectHorizontalDragGestures { change, _ -> curseur = (change.position.x / size.width).coerceIn(0f, 1f) }
        }) {
            if (vit.any { it != null }) LigneCourbe("allure", p.allure?.let { "$it /km" }, lisse(vit), IgorColors.cyan, curseur, ecartMin = 0.8f)
            if (f.bpm.any { it != null }) LigneCourbe("pouls", p.bpm?.let { "$it bpm" }, lisse(f.bpm.map { it?.toDouble() }), IgorColors.rouge, curseur, remplir = true, ecartMin = 30f)
            if (f.alt.any { it != null }) LigneCourbe("altitude", p.alt?.let { "${it.toInt()} m" }, lisse(f.alt, fenetre = 2), IgorColors.pale, curseur, remplir = true, ecartMin = 40f)
            if (f.cadence.any { it != null }) LigneCourbe("cadence", p.cadence?.let { "$it pas/min" }, lisse(f.cadence.map { it?.toDouble() }), vertSante, curseur, ecartMin = 30f)
        }
        if (s.tours.size >= 2) Text("Tours : " + s.tours.joinToString(" · ") { t -> Formats.allure(t.distanceM, t.dureeS) ?: Formats.duree(t.dureeS) },
            style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        // Le temps par zone est compté par le site (zonesS) : le téléphone ne le recalcule pas.
        val parZone = d.resume.zonesS
        if (parZone.size == 5 && parZone.sum() > 0) Tuile("Temps par zone", Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()) {
            val m = parZone.max().coerceAtLeast(1)
            parZone.forEachIndexed { z, sec ->
                Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Zones.NOMS[z], style = txt.copy(fontSize = 12.sp, color = IgorColors.pale), modifier = Modifier.width(58.dp))
                    Box(Modifier.weight(1f)) {
                        Box(Modifier.fillMaxWidth(maxOf(0.02f, sec.toFloat() / m)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(couleur(Coloration.PALETTE[z])))
                    }
                    Text("${(sec + 30) / 60} min", style = txt.copy(fontSize = 12.sp, color = IgorColors.pale), modifier = Modifier.width(52.dp).padding(start = 6.dp))
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(IgorColors.texte).clickable(role = Role.Button) {
                if (!lecture && curseur >= 1f) curseur = 0f
                lecture = !lecture
            }, contentAlignment = Alignment.Center) {
                Text(if (lecture) "❚❚" else "▶", style = txt.copy(fontSize = 18.sp, color = IgorColors.fond))
            }
            Spacer(Modifier.width(12.dp))
            listOf(10, 60, 300).forEach { v ->
                Text("×$v", style = txt.copy(fontSize = 15.sp, color = if (v == vitesse) IgorColors.texte else IgorColors.sourd, fontWeight = if (v == vitesse) FontWeight.Medium else FontWeight.Normal),
                    modifier = Modifier.clickable(role = Role.Button) { vitesse = v }.padding(horizontal = 8.dp, vertical = 8.dp))
            }
            Spacer(Modifier.weight(1f))
            Text("rejouer la sortie", style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd))
        }
    }
}

@Composable
private fun LigneCourbe(titre: String, valeur: String?, v: List<Float?>, c: Color, curseur: Float, remplir: Boolean = false, ecartMin: Float = 0f) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(titre, style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
        valeur?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = c)) }
    }
    Courbe(v, c, Modifier.fillMaxWidth().height(62.dp).padding(top = 2.dp), remplir = remplir, curseur = curseur, ecartMin = ecartMin)
}
