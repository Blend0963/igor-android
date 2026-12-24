package work.igor.telephone.page205

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import work.igor.commun.meteo.AirMeteo
import work.igor.commun.meteo.CouleurVigilance
import work.igor.commun.meteo.HeureMeteo
import work.igor.commun.meteo.JourMeteo
import work.igor.commun.meteo.LieuMeteo
import work.igor.commun.meteo.MeteoComplete
import work.igor.commun.meteo.Pluie15
import work.igor.commun.meteo.Vigilance
import work.igor.telephone.coeur.Heures
import work.igor.telephone.meteo.ActionsMeteo
import work.igor.telephone.meteo.Ciel
import work.igor.telephone.meteo.ConsentementIci
import work.igor.telephone.meteo.EtatMeteoEcran
import work.igor.telephone.meteo.PageMeteo
import work.igor.telephone.meteo.PhraseMeteo
import work.igor.telephone.meteo.SorteCiel
import work.igor.theme.Retour
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/*
 * ===== Météo (croquis 205) =====
 * Le ciel d'un lieu : la température en grand, et l'arc du jour où le doigt choisit l'heure. À côté : les lieux, la pluie
 * qui vient, les prochains jours ; puis ce que l'application savait déjà (vigilance, mot d'Igor, air, pollens, vent…).
 */

/** Le dessin d'un ciel. */
internal fun traitDuCiel(s: SorteCiel): Trait205 = when (s) {
    SorteCiel.SOLEIL -> Traits205.soleil
    SorteCiel.LUNE -> Traits205.lune
    SorteCiel.PEU_NUAGEUX -> Traits205.peu
    SorteCiel.PEU_NUAGEUX_NUIT -> Traits205.peunuit
    SorteCiel.NUAGE -> Traits205.nuage
    SorteCiel.BROUILLARD -> Traits205.brouillard
    SorteCiel.BRUINE, SorteCiel.PLUIE, SorteCiel.FORTE_PLUIE -> Traits205.pluie
    SorteCiel.PLUIE_NEIGE, SorteCiel.NEIGE -> Traits205.neige
    SorteCiel.GRELE -> Traits205.grele
    SorteCiel.ORAGE -> Traits205.orage
    SorteCiel.VENT -> Traits205.vent
}

/** L'heure que montre l'arc à [h] (0 à 23) : celle d'aujourd'hui, ou celle de demain si elle est déjà passée ; null : pas connue. */
internal fun heureDeLArc(heures: List<HeureMeteo>, h: Int, maintenant: Long, zone: ZoneId): HeureMeteo? =
    heures.filter { it.t > maintenant - 3_600_000L }.firstOrNull { Instant.ofEpochMilli(it.t).atZone(zone).hour == h }

/** « 19 h · pluie 20 % », « demain 7 h · peu nuageux » : une heure choisie sur l'arc. */
internal fun phraseDeLHeure(x: HeureMeteo, maintenant: Long, zone: ZoneId): String {
    val z = Instant.ofEpochMilli(x.t).atZone(zone); val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    val ciel = x.pluieProba?.takeIf { it >= 10 }?.let { "pluie $it %" } ?: Ciel.texte(x.code, x.jour)?.lowercase(Locale.FRENCH)
    return listOfNotNull((if (z.toLocalDate() == auj) "" else "demain ") + "${z.hour} h", ciel).joinToString(" · ")
}

/** Ce que dit la carte de la pluie, au milieu : « il pleut », « pluie dans 15 min », « pas de pluie ». */
internal fun phraseDePluie(l: List<Pluie15>, maintenant: Long): String {
    val p = l.firstOrNull { it.t > maintenant - 15 * 60_000L && it.mm >= 0.1 } ?: return "pas de pluie"
    return if (p.t <= maintenant) "il pleut" else "pluie dans ${(((p.t - maintenant) / 60_000.0 / 5).roundToInt() * 5).coerceAtLeast(5)} min"
}

private fun deg(v: Double?) = v?.let { "${it.roundToInt()}°" } ?: "—"

@Composable
fun PageMeteo205(e: EtatMeteoEcran, a: ActionsMeteo, maintenant: Long, zone: ZoneId) {
    val p = e.pages[e.choisi] ?: PageMeteo.Chargement
    val titre = e.onglets.firstOrNull { it.id == e.choisi }?.titre
    PageObjet(objet = {
        when (p) {
            PageMeteo.Chargement -> Text("Lecture de la météo…", style = mots(26, Tons.pale))
            is PageMeteo.Erreur -> CarteFeuille { Souci(p.raison, a.onRelire) }
            PageMeteo.Accord -> CarteFeuille {
                Phrase("La météo d'ici", "Votre position", ConsentementIci.PHRASE + " Le site ne l'écrit jamais dans son journal. Vous pouvez toujours choisir Maison ou un lieu enregistré.")
                Pilules(Modifier.padding(top = 24.u)) { Pilule("Accepter", ton = TonPilule.FORT, onClick = a.onAccepter) }
            }
            is PageMeteo.Prete -> CielDuJour(p, titre, maintenant, zone)
        }
    }) {
        Pilules(ecart = 12) {
            e.onglets.forEach { o ->
                val enregistre = LieuMeteo.UUID.matches(o.id)
                Pilule(if (o.id == "maison") "À la maison" else o.titre, ton = if (o.id == e.choisi) TonPilule.CHOISI else TonPilule.ORDINAIRE, onLong = if (enregistre) ({ a.onRetirer(o) }) else null) { a.onOnglet(o.id) }
            }
            Pilule("Lieu", trait = Traits205.plus, onClick = a.onAjouter)
        }
        e.message?.let { Text(it, style = mots(24, Tons.ambre)) }
        if (p is PageMeteo.Prete) LeReste(p.m, p, maintenant, zone)
    }
}

@Composable
private fun CielDuJour(p: PageMeteo.Prete, onglet: String?, maintenant: Long, zone: ZoneId) {
    val m = p.m
    val h0 = Instant.ofEpochMilli(maintenant).atZone(zone).hour
    // L'heure choisie du doigt ; null : maintenant, avec la vraie mesure.
    var choisie by remember(p.m.lieu.id) { mutableStateOf<Int?>(null) }
    val h = choisie ?: h0
    val x = heureDeLArc(m.heures, h, maintenant, zone)
    val ici = choisie == null || choisie == h0
    val temp = if (ici) m.maintenant.temp ?: x?.temp else x?.temp
    val sorte = if (ici && m.maintenant.code != null) Ciel.sorte(m.maintenant.code, m.maintenant.jour) else Ciel.sorte(x?.code, x?.jour ?: (h in 7..20))
    val phrase = when {
        x != null -> phraseDeLHeure(x, maintenant, zone)
        ici -> listOfNotNull("$h h", Ciel.texte(m.maintenant.code, m.maintenant.jour)?.lowercase(Locale.FRENCH)).joinToString(" · ")
        else -> "$h h · pas encore connu"
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(deg(temp), style = chiffres(158, Tons.clair, serre = -.04f, ligne = 1f), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, modifier = Modifier.hauteurDe(158.u))
            Text(phrase, style = mots(27, Tons.clair), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.u))
        }
        Picto(traitDuCiel(sorte), if (sorte == SorteCiel.SOLEIL) Tons.ambre else Tons.bleu, 150.u, Modifier.semantics { contentDescription = Ciel.texte(m.maintenant.code, m.maintenant.jour) ?: "" })
    }
    ArcDuJour(h, phrase + ", " + deg(temp), Modifier.padding(top = 34.u)) { choisie = it }
    // Ce que les lieux ne disent pas déjà : « Ici · … », ou la dernière lecture sans le site.
    val dit = listOfNotNull(p.titre.takeIf { it != onglet },
        if (p.horsLigne) "hors ligne, dernière lecture " + Heures.court(p.lu, maintenant, zone).let { if (it.contains(":")) "à $it" else it } else null).joinToString(" · ")
    if (dit.isNotEmpty()) Text(dit.replaceFirstChar { it.uppercase() }, style = mots(22, if (p.horsLigne) Tons.ambre else Tons.pale), modifier = Modifier.padding(top = 14.u))
}

/** L'arc du jour, de 0 h à 23 h ; le doigt qui glisse (ou se pose) choisit l'heure [h]. */
@Composable
private fun ArcDuJour(h: Int, dit: String, modifier: Modifier = Modifier, onHeure: (Int) -> Unit) = BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(584f / 300f)) {
    val vue = LocalView.current
    val change by rememberUpdatedState(onHeure); val actuelle by rememberUpdatedState(h)
    fun choisit(part: Float) { val n = (part.coerceIn(0f, 1f) * 23).roundToInt(); if (n != actuelle) { Retour(vue).cran(); change(n) } }
    val k = maxWidth / 584
    Canvas(
        Modifier.matchParentSize()
            .semantics {
                contentDescription = "L'heure"; stateDescription = dit
                progressBarRangeInfo = ProgressBarRangeInfo(h.toFloat(), 0f..23f, 22)
                setProgress { v -> choisit(v / 23f); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val d = awaitFirstDown()
                    // De côté seulement : vers le haut ou le bas, c'est la page qui défile.
                    val g = awaitHorizontalTouchSlopOrCancellation(d.id) { c, _ -> c.consume() }
                    if (g != null) { choisit(g.position.x / size.width); horizontalDrag(g.id) { c -> c.consume(); choisit(c.position.x / size.width) } }
                }
            }
            .pointerInput(Unit) { detectTapGestures { o -> choisit(o.x / size.width) } },
    ) {
        val u = size.width / 584f
        fun y(x: Float) = 128f - 112f * cos((x - 12.75f) / 24f * 2f * PI.toFloat())
        val chemin = Path().apply { for (i in 0..92) { val x = i / 4f; val px = x / 23f * 584f * u; val py = y(x) * u; if (i == 0) moveTo(px, py) else lineTo(px, py) } }
        drawPath(chemin, Color(0xFF141414), style = Stroke(22f * u, cap = StrokeCap.Round))
        drawPath(chemin, Brush.horizontalGradient(0f to Color(0xFF3B5A80), .32f to Color(0xFFE2A94A), .55f to Color(0xFFFFE0A0), .72f to Color(0xFFE07A4A), 1f to Color(0xFF3B4A80), endX = size.width), style = Stroke(8f * u, cap = StrokeCap.Round))
        val c = Offset(h / 23f * 584f * u, y(h.toFloat()) * u)
        drawCircle(if (h in 9..16) Color(0xFFFFE2A8) else Color(0xFFB9C8E8), 22f * u, c)
        drawCircle(Color.White.copy(alpha = .5f), 22f * u, c, style = Stroke(2f * u))
    }
    listOf(3, 8, 13, 18).forEach { n ->
        val l = k * 80
        Text("$n h", style = mots(21, Tons.pale), textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.width(l).offset(x = maxWidth * (n / 23f) - l / 2, y = k * 268))
    }
}

@Composable
private fun LeReste(m: MeteoComplete, p: PageMeteo.Prete, maintenant: Long, zone: ZoneId) {
    val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    val alerte = m.vigilance?.takeIf { it.couleur != CouleurVigilance.VERTE }
    alerte?.let { CarteVigilance(it, maintenant, zone) }
    if (m.pluie15.isNotEmpty()) Carte(if (m.pluie15.size <= 5) "Dans l'heure" else "Dans les deux heures") {
        Barres205(m.pluie15.map { (it.mm / 2.0).toFloat().let { v -> if (it.mm >= 0.1) maxOf(v, .06f) else 0f } }, Tons.bleu, 90)
        Row(Modifier.fillMaxWidth().padding(top = 12.u), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("maintenant", phraseDePluie(m.pluie15, maintenant), if (m.pluie15.size <= 5) "+ 1 h" else "+ 2 h").forEach { Text(it, style = mots(21, Tons.pale), maxLines = 1) }
        }
    }
    if (m.jours.isNotEmpty()) ProchainsJours(m.jours, auj)
    // Le mot d'Igor, sauf quand il ne ferait que répéter la vigilance.
    val mot = PhraseMeteo.de(m, maintenant, zone)
    if (alerte == null || !mot.startsWith("Vigilance ")) Carte("Le mot d'Igor") { Text(mot, style = mots(27, Tons.doux, ligne = 1.42f)) }
    val n = m.maintenant; val jour = m.jours.firstOrNull { it.date == auj }
    val tuiles = listOfNotNull(
        n.ressentie?.let { Fait205(Traits205.thermo, deg(it), "ressenti") },
        jour?.takeIf { it.min != null && it.max != null }?.let { Fait205(Traits205.mesure, "${deg(it.min)} à ${deg(it.max)}", "aujourd'hui") },
        n.ventKmh?.let { Fait205(Traits205.vent, "${it.roundToInt()} km/h", n.rafalesKmh?.let { r -> "vent, rafales ${r.roundToInt()}" } ?: "vent") },
        (n.uv ?: jour?.uvMax)?.let { Fait205(Traits205.soleil, "UV ${it.roundToInt()}", Ciel.uv(it)) },
        n.humidite?.let { Fait205(Traits205.poumons, "${it.roundToInt()} %", "humidité") },
        n.pression?.let { Fait205(Traits205.mesure, "${it.roundToInt()} hPa", "pression") },
        jour?.takeIf { it.lever != null && it.coucher != null }?.let { Fait205(Traits205.soleil, "${Ciel.horaire(it.lever!!, zone)} · ${Ciel.horaire(it.coucher!!, zone)}", "soleil") },
        n.visibiliteM?.let { Fait205(OEIL, if (it >= 1000) "${(it / 1000).roundToInt()} km" else "${it.roundToInt()} m", "visibilité") },
    )
    if (tuiles.isNotEmpty()) Grille(2, tuiles.map { t -> { mod -> TuileFait(t, mod) } })
    m.air?.let { QualiteAir(it) }
    m.pollens?.takeIf { it.isNotEmpty() }?.let { l ->
        Carte("Pollens") {
            l.filter { it.niveau > 0 }.sortedByDescending { it.niveau }.forEachIndexed { i, x ->
                Ligne(null, Ciel.pollen(x.nom), Ciel.niveauPollen(x.niveau), premiere = i == 0, droite = { Paliers(x.niveau, 4, Tons.ambre) })
            }
            val zero = l.filter { it.niveau == 0 }.map { Ciel.pollen(it.nom) }
            if (zero.isNotEmpty()) Text(zero.joinToString(", ") + " : rien aujourd'hui", style = mots(21, Tons.pale), modifier = Modifier.padding(top = 8.u))
        }
    }
    val il = ((maintenant - p.lu) / 60_000).coerceAtLeast(0)
    val sources = m.sources + listOfNotNull(m.vigilance?.let { if (it.source == "ha") "vigilance : Météo-France par Home Assistant" else "vigilance : Météo-France" })
    Text((sources + ("lu " + if (il < 1) "à l'instant" else "il y a $il min")).joinToString(" · ").replaceFirstChar { it.uppercase() }, style = mots(20, Tons.eteint), modifier = Modifier.padding(horizontal = 12.u))
}

@Composable
private fun CarteVigilance(v: Vigilance, maintenant: Long, zone: ZoneId) {
    val c = if (v.couleur == CouleurVigilance.ROUGE) Tons.rouge else if (v.couleur == CouleurVigilance.ORANGE) Tons.orange else Tons.ambre
    val premier = v.risques.maxByOrNull { it.couleur.rang }
    val autres = v.risques.filter { it != premier }
    Carte("Vigilance ${v.couleur.cle}") {
        Ligne(Traits205.alerte, premier?.nom ?: "Soyez attentif", listOfNotNull(
            v.fin?.takeIf { it > maintenant }?.let { "jusqu'à " + jusquA(it, maintenant, zone) },
            autres.takeIf { it.isNotEmpty() }?.let { "aussi " + it.joinToString(", ") { r -> "${r.nom.lowercase(Locale.FRENCH)} (${r.couleur.cle})" } },
        ).joinToString(" · "), couleur = c)
    }
}

private fun jusquA(t: Long, maintenant: Long, zone: ZoneId): String {
    val j = Instant.ofEpochMilli(t).atZone(zone).toLocalDate(); val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    return (if (j == auj) "" else if (j == auj.plusDays(1)) "demain " else j.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRENCH) + " ") + Ciel.heure(t, zone)
}

private val OEIL = Trait205("M2.5 12s3.5-6 9.5-6 9.5 6 9.5 6-3.500 6-9.500 6-9.500-6-9.500-6zM9.500 12A2.500 2.500 0 1 0 14.500 12A2.500 2.500 0 1 0 9.500 12Z")
private const val JOURS_MONTRES = 5

@Composable
private fun ProchainsJours(l: List<JourMeteo>, auj: LocalDate) {
    var tous by rememberSaveable { mutableStateOf(false) }
    val suite = l.filter { it.date.isAfter(auj) }.ifEmpty { l }
    val bas = suite.mapNotNull { it.min }.minOrNull() ?: 0.0; val haut = suite.mapNotNull { it.max }.maxOrNull() ?: 1.0
    // Un peu d'air de chaque côté, comme sur le croquis.
    val d = bas - 2; val etendue = (haut - bas + 5).coerceAtLeast(1.0)
    Carte("Les prochains jours") {
        (if (tous) suite else suite.take(JOURS_MONTRES)).forEach { j ->
            val s = Ciel.sorte(j.code)
            Row(Modifier.fillMaxWidth().height(70.u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.u)) {
                Column(Modifier.width(124.u)) {
                    Text(if (j.date.isBefore(auj.plusDays(8))) j.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRENCH).replaceFirstChar { it.uppercase() } else j.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.FRENCH) + " " + j.date.dayOfMonth, style = mots(26, Tons.clair), maxLines = 1)
                    j.pluieProba?.takeIf { it >= 40 }?.let { Text("pluie $it %", style = mots(18, Tons.bleu, ligne = 1f), maxLines = 1) }
                }
                Picto(traitDuCiel(s), if (s == SorteCiel.SOLEIL) Tons.ambre else Tons.bleu, 32.u)
                Text(deg(j.min), style = chiffres(26, Tons.pale), textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(52.u))
                Jauge205((((j.max ?: haut) - d) / etendue).toFloat(), null, Modifier.weight(1f), de = (((j.min ?: bas) - d) / etendue).toFloat())
                Text(deg(j.max), style = chiffres(26, Tons.clair), maxLines = 1, softWrap = false, modifier = Modifier.width(52.u))
            }
        }
        if (suite.size > JOURS_MONTRES) Discrets { Discret(if (tous) "Moins de jours" else "Les ${suite.size} jours") { tous = !tous } }
    }
}

/** Un fait de la météo, dans une tuile éteinte. */
private class Fait205(val trait: Trait205, val valeur: String, val quoi: String)

@Composable
private fun TuileFait(t: Fait205, modifier: Modifier) = TuileMuette(t.trait, t.valeur, t.quoi, modifier)

@Composable
private fun QualiteAir(a: AirMeteo) {
    val c = when (a.indice) { 1, 2 -> Tons.vert; 3 -> Tons.ambre; 4 -> Tons.orange; 5 -> Tons.rouge; else -> Tons.violet }
    Carte("Qualité de l'air") {
        val pourquoi = Ciel.aCauseDe(a.dominant)?.takeIf { a.indice >= 3 }?.let { "à cause $it" }
        Ligne(null, Ciel.air(a.indice), listOfNotNull(pourquoi, if (a.indice >= 4) "limitez l'effort dehors" else if (pourquoi == null) "rien à signaler" else null).joinToString(", "), "${a.indice} / 6", droite = null)
        Jauge205(a.indice / 6f, c, Modifier.padding(top = 6.u, bottom = 8.u))
    }
}

/** Un niveau en petits traits. */
@Composable
private fun Paliers(n: Int, sur: Int, couleur: Color) = Row(horizontalArrangement = Arrangement.spacedBy(6.u)) {
    (1..sur).forEach { i -> Box(Modifier.width(26.u)) { Jauge205(if (i <= n) 1f else 0f, couleur, hauteur = 8) } }
}
