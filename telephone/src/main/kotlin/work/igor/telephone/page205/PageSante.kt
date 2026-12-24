package work.igor.telephone.page205

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import work.igor.commun.montre.FormeJour
import work.igor.commun.montre.Formats
import work.igor.commun.montre.JourSemaine
import work.igor.commun.montre.MotDuMatin
import work.igor.commun.montre.Sommeil
import work.igor.connect.contrat.Activites
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.TypePhase
import work.igor.telephone.montre.Barres
import work.igor.telephone.montre.Courbe
import work.igor.telephone.montre.DonneesSante
import work.igor.telephone.montre.OngletSante
import work.igor.telephone.montre.dort
import work.igor.telephone.montre.dureesPhases
import work.igor.telephone.montre.heure
import work.igor.telephone.montre.jourCourt
import work.igor.telephone.montre.lignesForme
import work.igor.telephone.montre.motScore
import work.igor.telephone.montre.motStress
import work.igor.telephone.montre.phraseForme
import work.igor.telephone.montre.septNuits
import work.igor.telephone.montre.titreNuit
import work.igor.theme.animationsReduites
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * ===== Santé (croquis 205) =====
 * Le cœur qui bat et la nuit ; à côté, l'énergie, le stress, les pas, l'oxygène et le mot d'Igor. « Sommeil » et « Semaine »
 * montrent les nuits et les sept jours. Une mesure que la montre n'a pas donnée ne se dessine pas. Rien du sport ici.
 */

/** Les gestes de la page. [onCoeur] : le direct en entier ; [onDetailNuit] : la nuit choisie en entier. */
class GestesSante(
    val onOnglet: (OngletSante) -> Unit = {}, val onCoeur: () -> Unit = {}, val onNuit: (String) -> Unit = {}, val onDetailNuit: () -> Unit = {},
)

/** Les couleurs du croquis pour les quatre phases. */
internal fun teintePhase(t: TypePhase): Color = when (t) {
    TypePhase.Eveil -> Tons.rose
    TypePhase.Paradoxal -> Color(160, 196, 244)
    TypePhase.Leger -> Color(120, 140, 235)
    TypePhase.Profond -> Color(112, 98, 214)
}
private val PHASES = listOf(TypePhase.Eveil to "Éveil", TypePhase.Paradoxal to "Rêve", TypePhase.Leger to "Léger", TypePhase.Profond to "Profond")

/** « 6 h 00 » : une durée en heures et minutes, toujours à deux chiffres. */
internal fun dureeNuit(s: Int): String = "%d h %02d".format(s / 3600, s / 60 % 60)

/** Où se dessine chaque phase : (de, a) en part de la nuit, et son rang, de l'éveil (0) au sommeil profond (3). */
internal fun marchesNuit(n: Nuit): List<Triple<Float, Float, Int>> {
    val l = (n.fin - n.debut).toFloat().takeIf { it > 0 } ?: return emptyList()
    return n.phases.sortedBy { it.debut }.mapNotNull { p ->
        val a = ((p.debut - n.debut) / l).coerceIn(0f, 1f); val b = ((p.fin - n.debut) / l).coerceIn(0f, 1f)
        if (b > a) Triple(a, b, PHASES.indexOfFirst { it.first == p.type }) else null
    }
}

@Composable
fun PageSante(d: DonneesSante, onglet: OngletSante, g: GestesSante, maintenant: Long, zone: ZoneId, nuitId: String? = null) {
    val nuit = Sommeil.choisie(d.resume?.nuits.orEmpty(), nuitId)
    val jours = joursDeLaSemaine(d)
    PageObjet(
        objet = {
            when {
                onglet == OngletSante.Sommeil && nuit != null -> NuitChoisie(d, nuitId, g, zone)
                onglet == OngletSante.Sommeil -> PageVide("Pas encore de nuit", "La nuit arrive avec la première synchronisation du matin.")
                onglet == OngletSante.Semaine && jours.isNotEmpty() -> PasDeLaSemaine(jours)
                onglet == OngletSante.Semaine -> PageVide("Pas encore de semaine", "Les jours s'ajoutent à chaque synchronisation.")
                else -> CoeurEtNuit(d, g, zone)
            }
        },
    ) {
        d.probleme?.let { Souci(it, null) }
        when (onglet) {
            OngletSante.Aujourdhui -> DuJour(d, g, maintenant, zone)
            OngletSante.Sommeil -> DuSommeil(d, nuitId, g, zone)
            OngletSante.Semaine -> DeLaSemaine(d, jours)
        }
        Carte { Segments(OngletSante.entries.map { it.titre }, onglet.ordinal) { g.onOnglet(OngletSante.entries[it]) } }
        // La montre et sa charge : dites petit, tout en bas.
        etatMontre(d, zone)?.let { Discrets { Discret(it) } }
    }
}

private fun etatMontre(d: DonneesSante, zone: ZoneId): String? {
    val nom = d.montre.nom ?: return if (d.montre.installee) "Montre à appairer" else null
    return listOfNotNull(nom, d.montre.batterie?.let { "$it %" }, d.montre.derniereSynchro?.let { "synchronisée à ${heure(it, zone)}" }).joinToString(" · ")
}

// ── Aujourd'hui ──────────────────────────────────────────────────────────────

@Composable
private fun CoeurEtNuit(d: DonneesSante, g: GestesSante, zone: ZoneId) {
    val j = d.aujourdhui
    val direct = d.bpmDirect
    val bpm = direct ?: j?.points?.lastOrNull { it.bpm != null }?.bpm
    if (bpm == null && j == null && d.nuit == null) {
        PageVide("Rien de la montre aujourd'hui", if (d.montre.installee) "La montre n'a pas encore été synchronisée aujourd'hui." else "Installez Igor Connect et appairez la montre (Réglages, La montre).")
        return
    }
    if (bpm != null || j?.repos != null) Row(
        Modifier.fillMaxWidth().semantics { contentDescription = "Cœur" }.clickable(role = Role.Button, onClick = g.onCoeur),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(30.u),
    ) {
        CoeurBattant(direct)
        GrosChiffre(bpm?.toString() ?: "—", "bpm", listOfNotNull(j?.repos?.let { "repos $it" }, if (direct != null) "en direct" else null).joinToString(" · "), pale = true)
    }
    d.nuit?.let { r ->
        Carte("La nuit · ${dureeNuit(dort(r))}", Modifier.padding(top = if (bpm != null || j?.repos != null) 26.u else 0.u), onClick = { g.onNuit(r.nuit.id); g.onOnglet(OngletSante.Sommeil) }) { Nuit205(r.nuit, zone) }
    }
}

/** Le cœur au trait, qui bat au rythme reçu ; sans direct, il est immobile. */
@Composable
private fun CoeurBattant(bpm: Int?) {
    val periode = bpm?.takeIf { it in 30..220 }?.let { 60_000 / it }
    val echelle = if (periode != null && !LocalInspectionMode.current && !animationsReduites()) {
        val v by rememberInfiniteTransition(label = "coeur").animateFloat(1f, 1f, infiniteRepeatable(keyframes {
            durationMillis = periode; 1f at 0 using FastOutSlowInEasing; 1.08f at (periode * .15f).toInt() using FastOutSlowInEasing; 1f at (periode * .4f).toInt() using LinearEasing; 1f at periode
        }, RepeatMode.Restart), label = "battement")
        v
    } else 1f
    Picto(Traits205.coeur, Tons.rose, 104.u, Modifier.graphicsLayer { scaleX = echelle; scaleY = echelle })
}

/** La nuit en marches (croquis 205) : quatre rangs, chaque marche reliée à la suivante d'un filet. */
@Composable
internal fun Nuit205(n: Nuit, zone: ZoneId, marques: Boolean = true, curseur: Float? = null) {
    val marches = marchesNuit(n)
    val mesure = rememberTextMeasurer()
    val lettres = mots(21, Tons.pale)
    Canvas(Modifier.fillMaxWidth().aspectRatio(584f / 262f)) {
        val u = size.width / 584f
        PHASES.forEachIndexed { i, (_, nom) ->
            val t = mesure.measure(nom, lettres)
            drawText(t, topLeft = Offset(0f, (30 + i * 66) * u - t.size.height / 2f))
        }
        fun x(p: Float) = (96 + 488 * p) * u
        fun y(rang: Int) = (10 + rang * 66) * u
        marches.zipWithNext { a, b -> drawLine(Tons.clair.copy(alpha = .22f), Offset(x(b.first), y(a.third) + 20 * u), Offset(x(b.first), y(b.third) + 20 * u), 2f * u) }
        marches.forEach { (a, b, rang) ->
            val l = maxOf(x(b) - x(a), 2f * u)
            drawRoundRect(teintePhase(PHASES[rang].first), Offset(x(a), y(rang)), Size(l, 40 * u), CornerRadius(minOf(12 * u, l / 2)))
        }
        curseur?.let { c -> drawLine(Tons.clair, Offset(x(c), 0f), Offset(x(c), size.height), 2f * u) }
    }
    if (marques) Row(Modifier.fillMaxWidth().padding(start = 92.u), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(heure(n.debut, zone), style = mots(21, Tons.pale)); Text(heure(n.fin, zone), style = mots(21, Tons.pale))
    }
}

@Composable
private fun DuJour(d: DonneesSante, g: GestesSante, maintenant: Long, zone: ZoneId) {
    val j = d.aujourdhui
    val versNuit = { d.nuit?.let { g.onNuit(it.nuit.id) }; g.onOnglet(OngletSante.Sommeil) }
    val tuiles = buildList<@Composable (Modifier) -> Unit> {
        j?.energieFin?.let { v -> add { m -> Tuile(Traits205.eclair, "$v / 100", "énergie du corps", m, Tons.sarcelle, onClick = { g.onOnglet(OngletSante.Semaine) }) } }
        j?.stressMoy?.let { v -> add { m -> Tuile(Traits205.mesure, "$v", "stress, ${motStress(v)}", m, Tons.ambre, onClick = g.onCoeur) } }
        j?.pas?.let { v ->
            val but = d.resume?.objectifs?.pas
            add { m -> Tuile(Traits205.montagne, Formats.entier(v), if (but != null) "pas sur ${Formats.entier(but)}" else "pas", m, Tons.vert, onClick = { g.onOnglet(OngletSante.Semaine) }) }
        }
        j?.spo2Moy?.let { v -> add { m -> Tuile(Traits205.poumons, "$v %", "oxygène, la nuit", m, Tons.bleu, onClick = { versNuit() }) } }
    }
    if (tuiles.isNotEmpty()) Grille(2, tuiles)
    d.motMatin?.let { m ->
        Carte("Le mot d'Igor") {
            Text(m.texte, style = mots(27, Tons.doux, ligne = 1.42f))
            MotDuMatin.sources(m.sources)?.let { Text(it, style = mots(21, Tons.pale), modifier = Modifier.padding(top = 8.u)) }
        }
    }
    Detections(d, maintenant, zone)
}

/** Ce que la montre a remarqué seule ce jour-là, et les aperçus santé lancés dessus. */
@Composable
private fun Detections(d: DonneesSante, maintenant: Long, zone: ZoneId) {
    val jour = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    fun ceJour(t: Long) = Instant.ofEpochMilli(t).atZone(zone).toLocalDate() == jour
    val lignes = d.detections.apercus.filter { ceJour(it.debut) }.map { Triple(Activites.type("apercu_sante").nom, it.poulsMoy?.let { p -> "pouls $p bpm" }, it.debut) } +
        d.detections.detections.filter { ceJour(it.debut) }.map { Triple(Activites.type(it.type).nom, "${it.dureeS / 60} min", it.debut) }
    if (lignes.isEmpty()) return
    Carte("Remarqué par la montre") {
        lignes.forEachIndexed { i, (nom, detail, t) -> Ligne(Traits205.chrono, nom, detail, heure(t, zone), Tons.sarcelle, premiere = i == 0) }
    }
}

/** Ce que la page « Cœur » dit en plus : les 30 dernières minutes, les extrêmes et le stress du jour. */
@Composable
internal fun CoeurEnPlus(d: DonneesSante, maintenant: Long) {
    val j = d.aujourdhui ?: return
    val pouls = j.points.filter { maintenant - it.t <= 30 * 60_000L && it.bpm != null }.map { it.bpm!!.toFloat() }
    val stress = j.points.mapNotNull { it.stress?.toFloat() }.takeLast(120)
    val extremes = listOfNotNull(j.repos?.let { "repos $it" }, j.bpmMin?.let { "min $it" }, j.bpmMax?.let { "max $it" }).joinToString(" · ")
    Column(Modifier.padding(horizontal = 28.u, vertical = 10.u), verticalArrangement = Arrangement.spacedBy(20.u)) {
        if (extremes.isNotEmpty() || pouls.size >= 2) Carte("Les 30 dernières minutes") {
            if (extremes.isNotEmpty()) Text(extremes, style = mots(26, Tons.doux))
            if (pouls.size >= 2) Courbe(pouls, Tons.rose, Modifier.fillMaxWidth().height(110.u).padding(top = 14.u), remplir = true)
        }
        if (stress.size >= 2) Carte("Le stress, aujourd'hui") { Courbe(stress, Tons.ambre, Modifier.fillMaxWidth().height(110.u), remplir = true) }
    }
}

// ── Sommeil ──────────────────────────────────────────────────────────────────

@Composable
private fun NuitChoisie(d: DonneesSante, nuitId: String?, g: GestesSante, zone: ZoneId) {
    val toutes = d.resume?.nuits.orEmpty()
    val n = Sommeil.choisie(toutes, nuitId) ?: return
    val avant = Sommeil.voisine(toutes, n.nuit.id, plusAncienne = true); val apres = Sommeil.voisine(toutes, n.nuit.id, plusAncienne = false)
    Voisins(titreNuit(n.nuit, zone).replaceFirstChar { it.uppercase() }, "Nuit précédente", "Nuit suivante", avant?.let { { g.onNuit(it.nuit.id) } }, apres?.let { { g.onNuit(it.nuit.id) } }, Modifier.fillMaxWidth())
    GrosChiffre(dureeNuit(dort(n)), "", null, contenuSous = {
        Text(listOfNotNull(n.nuit.score?.let(::motScore)?.let { "sommeil $it" }, "${heure(n.nuit.debut, zone)} → ${heure(n.nuit.fin, zone)}").joinToString(" · "), style = mots(28, Tons.pale))
    })
    Carte("Les phases · touchez pour le détail", Modifier.padding(top = 26.u), onClick = g.onDetailNuit) {
        Nuit205(n.nuit, zone)
        val h = dureesPhases(n)
        Row(Modifier.fillMaxWidth().padding(top = 18.u), horizontalArrangement = Arrangement.SpaceBetween) {
            PHASES.forEach { (t, nom) ->
                Column {
                    Text(nom, style = mots(21, teintePhase(t)))
                    Text(Formats.heures(h[t] ?: 0), style = chiffres(26, Tons.clair))
                }
            }
        }
    }
}

@Composable
private fun DuSommeil(d: DonneesSante, nuitId: String?, g: GestesSante, zone: ZoneId) {
    val toutes = d.resume?.nuits.orEmpty()
    val n = Sommeil.choisie(toutes, nuitId) ?: return
    val pendant = d.resume?.jours.orEmpty().flatMap { it.points }.filter { it.t in n.nuit.debut..n.nuit.fin }.sortedBy { it.t }
    if (pendant.any { it.bpm != null }) {
        val oxygene = pendant.any { it.spo2 != null }
        Carte(if (oxygene) "Pouls et oxygène pendant la nuit" else "Pouls pendant la nuit") {
            Courbe(pendant.map { it.bpm?.toFloat() }, Tons.rose, Modifier.fillMaxWidth().height(110.u), ecartMin = 20f)
            if (oxygene) Courbe(pendant.map { it.spo2?.toFloat() }, Tons.bleu, Modifier.fillMaxWidth().height(64.u).padding(top = 8.u), ecartMin = 8f)
            Row(Modifier.padding(top = 12.u), horizontalArrangement = Arrangement.spacedBy(26.u)) {
                Text("pouls", style = mots(21, Tons.rose)); if (oxygene) Text("oxygène", style = mots(21, Tons.bleu))
            }
        }
    }
    val sept = septNuits(toutes, n.nuit.id)
    if (sept.size >= 2) Carte("Sept nuits · touchez une barre") {
        Box(Modifier.pointerInput(sept) { detectTapGestures { o -> sept.getOrNull((o.x / size.width * sept.size).toInt().coerceIn(0, sept.size - 1))?.let { g.onNuit(it.nuit.id) } } }) {
            Barres(sept.map { dort(it) / 3600f }, sept.map { jourCourt(Instant.ofEpochMilli(it.nuit.fin).atZone(zone).toLocalDate()) }, teintePhase(TypePhase.Leger),
                Modifier.fillMaxWidth(), surligne = sept.indexOfFirst { it.nuit.id == n.nuit.id }, hauteur = 120.u, ecart = 22.u)
        }
    }
}

// ── Semaine ──────────────────────────────────────────────────────────────────

/** Les 7 jours rendus par le site, sinon les 7 derniers jours du résumé. */
private fun joursDeLaSemaine(d: DonneesSante): List<JourSemaine> = d.resume?.semaine.orEmpty().sortedBy { it.date }.takeLast(7).ifEmpty {
    d.resume?.jours.orEmpty().sortedBy { it.date }.takeLast(7).map { JourSemaine(it.date, it.pas, it.repos) }
}

@Composable
private fun PasDeLaSemaine(jours: List<JourSemaine>) {
    val pas = jours.mapNotNull { it.pas }
    Text("Pas · ${jours.size} jours", style = mots(25, Tons.pale))
    GrosChiffre(if (pas.isEmpty()) "—" else Formats.entier(pas.average().toInt()), "pas par jour")
    Carte(null, Modifier.padding(top = 26.u)) {
        Barres(jours.map { (it.pas ?: 0).toFloat() }, jours.map { jourCourt(LocalDate.parse(it.date)) }, Tons.vert, Modifier.fillMaxWidth(), surligne = jours.size - 1, hauteur = 190.u, ecart = 22.u)
    }
}

@Composable
private fun DeLaSemaine(d: DonneesSante, jours: List<JourSemaine>) {
    if (jours.count { it.repos != null } >= 2) Carte("Pouls au repos" + (jours.last().repos?.let { " · $it bpm" } ?: "")) {
        Courbe(jours.map { it.repos?.toFloat() }, Tons.rose, Modifier.fillMaxWidth().height(100.u), ecartMin = 10f)
    }
    FormeJour.derniere(d.resume?.jours.orEmpty())?.let { f ->
        Carte("Forme, selon la montre") {
            lignesForme(f).forEach { (t, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.u)) { Text(t, style = mots(26, Tons.pale), modifier = Modifier.weight(1f)); Text(v, style = chiffres(26, Tons.clair)) }
            }
        }
    }
    d.resume?.charge?.let { c ->
        Carte("Forme et récupération") {
            Row {
                listOf(c.j7 to "charge, 7 jours", c.j28 to "charge, 28 jours").forEach { (v, nom) ->
                    Column(Modifier.weight(1f)) { Text(v?.let(Formats::entier) ?: "—", style = chiffres(46, Tons.clair)); Text(nom, style = mots(21, Tons.pale)) }
                }
            }
            phraseForme(c.ratio)?.let { Text(it, style = mots(26, Tons.doux, ligne = 1.42f), modifier = Modifier.padding(top = 14.u)) }
        }
    }
    d.resume?.objectifs?.let { o ->
        if (o.pas == null && o.kmSemaine == null) return@let
        Carte("Objectifs") {
            o.pas?.let { but ->
                val fait = o.pasFaits ?: jours.lastOrNull()?.pas ?: 0
                Text("${Formats.entier(fait)} pas sur ${Formats.entier(but)} aujourd'hui", style = mots(26, Tons.doux), modifier = Modifier.padding(bottom = 12.u))
                Jauge205(fait.toFloat() / but, Tons.vert)
            }
            o.kmSemaine?.let { but ->
                val fait = o.kmFaits ?: 0.0
                Text("${Formats.km(fait * 1000)} km sur ${Formats.km(but * 1000)} cette semaine", style = mots(26, Tons.doux), modifier = Modifier.padding(top = 20.u, bottom = 12.u))
                Jauge205((fait / but).toFloat(), Tons.sarcelle)
            }
        }
    }
}
