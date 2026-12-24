package work.igor.telephone.montre

import work.igor.theme.defileSansCouper
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.montre.Formats
import work.igor.commun.montre.JourResume
import work.igor.commun.montre.JourSemaine
import work.igor.commun.montre.NuitResume
import work.igor.commun.montre.ResumeMontre
import work.igor.commun.montre.Seuils
import work.igor.commun.montre.Zones
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Pouls
import work.igor.connect.contrat.TypePhase
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.Segments
import work.igor.telephone.coeur.txt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

enum class OngletSante(val titre: String) { Aujourdhui("Aujourd'hui"), Sommeil("Sommeil"), Semaine("Semaine") }

/** Ce que montrent les pages Santé : le résumé du site (ou le cache), l'état de la montre, le direct. */
data class DonneesSante(
    val montre: EtatMontre = EtatMontre(),
    val resume: ResumeMontre? = null,
    val seuils: Seuils = Seuils(),
    val zonesMax: Int? = null,
    val direct: List<Pouls> = emptyList(),
    /** Une phrase quand le site ne répond pas (on montre le cache). */
    val probleme: String? = null,
    /** Les activités détectées seules par la montre et les aperçus santé : en bas du jour, discrets. */
    val detections: work.igor.commun.montre.Detections = work.igor.commun.montre.Detections(),
    /** Le mot d'Igor du matin (croquis 145 B) ; null quand il n'a rien à dire. */
    val motMatin: work.igor.commun.montre.MotIgor? = null,
) {
    val aujourdhui: JourResume? get() = resume?.jours?.maxByOrNull { it.date }
    val nuit: NuitResume? get() = resume?.nuits?.maxByOrNull { it.nuit.fin }
    val bpmDirect: Int? get() = direct.lastOrNull()?.bpm
}

/** « ⌚ Instinct 2 · 84 % », « ⌚ synchronisé 06:58 », ou rien sans montre. */
internal fun etatCourt(e: EtatMontre, zone: ZoneId, batterie: Boolean = true): String? {
    val nom = e.nom ?: return if (e.installee) "⌚ montre à appairer" else null
    return if (batterie && e.batterie != null) "⌚ $nom · ${e.batterie} %"
    else e.derniereSynchro?.let { "⌚ synchronisé ${heure(it, zone)}" } ?: "⌚ $nom"
}

internal fun heure(t: Long, zone: ZoneId): String = Instant.ofEpochMilli(t).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) }

internal fun jourCourt(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.FRANCE).take(3).removeSuffix(".")

/** Le niveau du stress (échelle de la montre, 0 à 100), en un mot. */
internal fun motStress(s: Int): String = when { s < 26 -> "bas"; s < 51 -> "moyen"; s < 76 -> "élevé"; else -> "très élevé" }

/** La durée de chaque phase d'une nuit, en secondes : celle comptée par le site, sinon celle des phases. */
internal fun dureesPhases(r: NuitResume): Map<TypePhase, Int> =
    TypePhase.entries.associateWith { t ->
        r.minutes[t]?.let { it * 60 } ?: r.nuit.phases.filter { it.type == t }.sumOf { ((it.fin - it.debut) / 1000).toInt() }
    }

/** La durée de sommeil d'une nuit (sans l'éveil), en secondes : celle du site, sinon celle des phases. */
internal fun dort(r: NuitResume): Int {
    r.dureeMin?.let { return it * 60 }
    val n = r.nuit
    return if (n.phases.isEmpty()) ((n.fin - n.debut) / 1000).toInt() else dureesPhases(r).filterKeys { it != TypePhase.Eveil }.values.sum()
}

/**
 * Santé, l'onglet du jour (croquis 84, écran 1). Le sommeil (demande 8) : [nuitId] la nuit choisie (null : la
 * dernière), [onNuit] en choisit une autre, [onDetailNuit] ouvre son détail (null : la nuit ne s'ouvre pas).
 */
@Composable
fun SanteVue(d: DonneesSante, onglet: OngletSante, onOnglet: (OngletSante) -> Unit, onCoeur: () -> Unit, maintenant: Long, zone: ZoneId,
             nuitId: String? = null, onNuit: (String) -> Unit = {}, onDetailNuit: (() -> Unit)? = null, enTete: (@Composable () -> Unit)? = null,
             /** Où en est le défilement de la page (une capture le fixe). */
             defilement: androidx.compose.foundation.ScrollState = androidx.compose.foundation.rememberScrollState(work.igor.theme.DefilementDeDepart.px)) {
    Column(Modifier.fillMaxWidth()) {
        TitrePage("Santé", null, if (onglet == OngletSante.Sommeil) etatCourt(d.montre, zone, batterie = false) else etatCourt(d.montre, zone))
        // L'entrée d'Igor Sport, en haut de Santé quand l'application est là (l'onglet Sport s'y est fondu).
        enTete?.invoke()
        // (12 du sélecteur à la première carte, dont 6 DANS la zone défilante : la crête claire de la carte n'y est pas rognée.)
        OngletsSante(OngletSante.entries.map { it.titre }, onglet.ordinal, Modifier.padding(top = 8.dp)) { onOnglet(OngletSante.entries[it]) }
        Column(Modifier.fillMaxWidth().defileSansCouper(defilement).padding(top = 6.dp, bottom = 16.dp)) {
            d.probleme?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.ambre), modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) }
            when (onglet) {
                OngletSante.Aujourdhui -> Aujourdhui(d, onCoeur, { d.nuit?.let { onNuit(it.nuit.id) }; onOnglet(OngletSante.Sommeil) }, maintenant, zone)
                OngletSante.Sommeil -> SommeilChoix(d, nuitId, onNuit, onDetailNuit, zone)
                OngletSante.Semaine -> Semaine(d, zone)
            }
        }
    }
}

@Composable
private fun Aujourdhui(d: DonneesSante, onCoeur: () -> Unit, onSommeil: () -> Unit, maintenant: Long, zone: ZoneId) {
    d.motMatin?.let { CarteMotIgor(it, "Le mot d'Igor, ce matin") }
    val j = d.aujourdhui
    if (j == null && d.direct.isEmpty()) {
        work.igor.telephone.coeur.Vide("Rien de la montre aujourd'hui", if (d.montre.installee) "La montre n'a pas encore été synchronisée aujourd'hui." else "Installez Igor Connect et appairez la montre (onglet Montre).")
        return
    }
    val direct = d.bpmDirect
    val pouls = if (d.direct.size >= 2) d.direct.map { it.bpm.toFloat() }
    else j?.points?.filter { maintenant - it.t <= 30 * 60_000L && it.bpm != null }?.map { it.bpm!!.toFloat() }.orEmpty()
    Tuile(null, Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(), onClick = onCoeur) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Le direct : une pastille verte (un état), sans rouge.
            // (La pastille de 7 au bord de la carte, son halo déborde autour ; le libellé à 8.)
            if (direct != null) Box(Modifier.padding(end = 8.dp).size(7.dp).drawBehind { drawCircle(vertSante.copy(alpha = 0.25f), radius = 6.5.dp.toPx()); drawCircle(vertSante) })
            EtiquetteSante(if (direct != null) "en direct · cœur" else "cœur")
        }
        // Croquis 175, planche H : le cœur au trait dans un cadre de 58, le chiffre à 18, la rangée à 14 sous l'étiquette.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 11.5.dp)) {
            CoeurQuiBat(direct, 58.dp, auTrait = true)
            Spacer(Modifier.width(18.dp))
            Column {
                Chiffre((direct ?: j?.points?.lastOrNull { it.bpm != null }?.bpm)?.toString() ?: "—", "bpm", 56.sp, interligne = 0.9f)
                Text(modifier = Modifier.padding(top = 8.dp), text = listOfNotNull(j?.repos?.let { "repos $it" }, j?.bpmMin?.let { "min $it" }, j?.bpmMax?.let { "max $it" }).joinToString(" · "),
                    style = txt.copy(fontFamily = work.igor.theme.Lettres.rubik, fontSize = 13.sp, lineHeight = 15.sp, color = IgorColors.pale), maxLines = 1)
            }
        }
        if (pouls.size >= 2) Courbe(pouls, IgorColors.texte, Modifier.fillMaxWidth().height(64.dp).padding(top = 12.dp), remplir = true)
        Sous(if (direct != null) "les 60 dernières secondes" else "les 30 dernières minutes · touchez pour le direct", IgorColors.pale, modifier = Modifier.padding(top = 6.dp), taille = 12.5.sp)
    }
    d.nuit?.let { r ->
        val n = r.nuit
        val profond = dureesPhases(r)[TypePhase.Profond] ?: 0
        Tuile("Sommeil · nuit dernière", Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(), onClick = onSommeil, droite = "›") {
            Row(verticalAlignment = Alignment.Bottom) {
                Chiffre(Formats.heures(dort(r)), taille = 34.sp, interligne = 1f)
                Spacer(Modifier.width(10.dp))
                // Le mot du score en vert (un état) ; le reste discret.
                val mot = n.score?.let { motScore(it) }
                val suite = profond.takeIf { it > 0 }?.let { "profond ${Formats.heures(it)}" }
                mot?.let { Text(it, style = txt.copy(fontSize = 13.5.sp, color = vertSante), modifier = Modifier.padding(bottom = 6.dp)) }
                suite?.let { Text((if (mot != null) " · " else "") + it, style = txt.copy(fontSize = 13.5.sp, color = IgorColors.pale), modifier = Modifier.padding(bottom = 6.dp)) }
            }
            Hypnogramme(n.phases, n.debut, n.fin, Modifier.fillMaxWidth().height(60.dp).padding(top = 14.dp))
        }
    }
    Deux {
        Tuile("Énergie du corps", Modifier.weight(1f).fillMaxHeight()) {
            Chiffre(j?.energieFin?.toString() ?: "—", "/100", 34.sp, interligne = 1f)
            j?.energieFin?.let { Jauge(it / 100f, IgorColors.cyan, Modifier.padding(top = 12.dp, bottom = 12.dp)) }
        }
        Tuile("Stress", Modifier.weight(1f).fillMaxHeight()) {
            Chiffre(j?.stressMoy?.toString() ?: "—", j?.stressMoy?.let(::motStress), 34.sp, interligne = 1f)
            val s = j?.points?.mapNotNull { it.stress?.toFloat() }.orEmpty()
            if (s.size >= 2) Courbe(s.takeLast(120), IgorColors.ambre, Modifier.fillMaxWidth().height(36.dp).padding(top = 8.dp))
        }
    }
    Deux {
        Tuile("Pas", Modifier.weight(1f).fillMaxHeight()) {
            Chiffre(j?.pas?.let(Formats::entier) ?: "—", taille = 34.sp, interligne = 1f)
            d.resume?.objectifs?.pas?.let { Sous("objectif ${Formats.entier(it)}", modifier = Modifier.padding(top = 6.dp), taille = 12.5.sp) }
        }
        Tuile("Oxygène · nuit", Modifier.weight(1f).fillMaxHeight()) {
            Chiffre(j?.spo2Moy?.toString() ?: "—", "%", 34.sp, interligne = 1f)
            j?.spo2Min?.let { Sous("min $it %", modifier = Modifier.padding(top = 6.dp), taille = 12.5.sp) }
        }
    }
    DetecteDuJour(d, maintenant, zone)
}

/** Ce jour-là, en bas et discret : ce que la montre a remarqué seule, et les aperçus santé lancés sur la montre. */
@Composable
private fun DetecteDuJour(d: DonneesSante, maintenant: Long, zone: ZoneId) {
    val jour = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    val ceJour = { t: Long -> Instant.ofEpochMilli(t).atZone(zone).toLocalDate() == jour }
    val aps = d.detections.apercus.filter { ceJour(it.debut) }
    val dets = d.detections.detections.filter { ceJour(it.debut) }
    if (aps.isEmpty() && dets.isEmpty()) return
    Text("Détecté par la montre", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd, fontWeight = FontWeight.Medium),
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 2.dp))
    val ligne = @Composable { type: String, texte: String, t: Long ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Picto(work.igor.connect.contrat.Activites.type(type), taille = 18.dp, couleur = IgorColors.sourd)
            Spacer(Modifier.width(10.dp))
            Text(texte, style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
            Text(heure(t, zone), style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
        }
    }
    aps.forEach { ligne("apercu_sante", work.igor.connect.contrat.Activites.type("apercu_sante").nom + (it.poulsMoy?.let { p -> " · pouls $p bpm" } ?: ""), it.debut) }
    dets.forEach { ligne(it.type, "${work.igor.connect.contrat.Activites.type(it.type).nom} · ${it.dureeS / 60} min", it.debut) }
}

internal fun motScore(s: Int): String = when { s >= 80 -> "bon"; s >= 60 -> "correct"; else -> "court" }

/** Une phrase sur la forme, d'après le rapport de charge 7 jours / 28 jours calculé par le site. Jamais un diagnostic. */
internal fun phraseForme(ratio: Double?): String? {
    val r = ratio?.takeIf { it.isFinite() && it >= 0 } ?: return null
    return when {
        r > 1.3 -> "Semaine chargée par rapport au mois : une journée calme serait bienvenue."
        r < 0.8 -> "Semaine légère : prêt pour une sortie longue."
        else -> "Charge régulière, dans la moyenne de votre mois."
    }
}

@Composable
private fun Semaine(d: DonneesSante, zone: ZoneId) {
    // Les 7 jours rendus par le site (« semaine »), sinon les 7 derniers jours du résumé.
    val jours = d.resume?.semaine.orEmpty().sortedBy { it.date }.takeLast(7).ifEmpty {
        d.resume?.jours.orEmpty().sortedBy { it.date }.takeLast(7).map { JourSemaine(it.date, it.pas, it.repos) }
    }
    if (jours.isEmpty()) { work.igor.telephone.coeur.Vide("Pas encore de semaine", "Les jours s'ajoutent à chaque synchronisation."); return }
    val etiquettes = jours.map { jourCourt(LocalDate.parse(it.date)) }
    Tuile("Pas · ${jours.size} jours", Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(),
        droite = jours.mapNotNull { it.pas }.takeIf { it.isNotEmpty() }?.let { "moy. ${Formats.entier(it.average().toInt())}" }) {
        Barres(jours.map { (it.pas ?: 0).toFloat() }, etiquettes, IgorColors.texte, Modifier.fillMaxWidth().padding(top = 8.dp), surligne = jours.size - 1)
    }
    if (jours.count { it.repos != null } >= 2) Tuile("Pouls au repos", Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(), droite = jours.last().repos?.let { "$it bpm" }) {
        Courbe(jours.map { it.repos?.toFloat() }, IgorColors.rouge, Modifier.fillMaxWidth().height(56.dp).padding(top = 6.dp), ecartMin = 10f)
    }
    work.igor.commun.montre.FormeJour.derniere(d.resume?.jours.orEmpty())?.let { TuileForme(it) }
    d.resume?.charge?.let { c ->
        Tuile("Forme et récupération", Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()) {
            Row(Modifier.padding(top = 4.dp)) {
                Column(Modifier.weight(1f)) { Chiffre(c.j7?.let(Formats::entier) ?: "—", taille = 28.sp); Sous("charge, 7 jours") }
                Column(Modifier.weight(1f)) { Chiffre(c.j28?.let(Formats::entier) ?: "—", taille = 28.sp); Sous("charge, 28 jours") }
            }
            phraseForme(c.ratio)?.let { Text(it, style = txt.copy(fontSize = 14.sp), modifier = Modifier.padding(top = 8.dp)) }
        }
    }
    d.resume?.objectifs?.let { o ->
        Tuile("Objectifs", Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()) {
            if (o.pas != null) {
                val fait = o.pasFaits ?: jours.last().pas ?: 0
                Text("${Formats.entier(fait)} pas sur ${Formats.entier(o.pas!!)} aujourd'hui", style = txt.copy(fontSize = 14.sp), modifier = Modifier.padding(top = 6.dp))
                Jauge(fait.toFloat() / o.pas!!, IgorColors.texte, Modifier.padding(top = 6.dp))
            }
            if (o.kmSemaine != null) {
                val fait = o.kmFaits ?: 0.0
                Text("${Formats.km(fait * 1000)} km sur ${Formats.km(o.kmSemaine!! * 1000)} cette semaine", style = txt.copy(fontSize = 14.sp), modifier = Modifier.padding(top = 12.dp))
                Jauge((fait / o.kmSemaine!!).toFloat(), IgorColors.cyan, Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Le cœur en plein écran (croquis 84, écran 2) : le direct n'existe que page ouverte. */
@Composable
fun CoeurVue(d: DonneesSante, enPlus: (@Composable () -> Unit)? = null, onRetour: () -> Unit) {
    val bpm = d.bpmDirect
    val zones = Zones.de(d.zonesMax, d.aujourdhui?.bpmMax)
    Column(Modifier.fillMaxWidth().defileSansCouper().padding(bottom = 16.dp)) {
        TitrePage("Cœur", onRetour, if (bpm != null) "● en direct" else "en attente du direct", if (bpm != null) IgorColors.rouge else IgorColors.sourd)
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            CoeurQuiBat(bpm, 250.dp, halo = true)
            Text(bpm?.toString() ?: "—", style = txt.copy(fontSize = 46.sp, fontWeight = FontWeight.Light, color = IgorColors.fond))
        }
        val serie = d.direct.map { it.bpm.toFloat() }
        if (serie.size >= 2) {
            Courbe(serie, IgorColors.rouge, Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(70.dp), epaisseur = 2.dp)
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Sous("il y a 60 s", IgorColors.sourd); Sous("maintenant", IgorColors.sourd)
            }
        } else Text(if (d.montre.liee) "La montre envoie son pouls dans quelques secondes." else "Igor Connect n'est pas joignable : pas de direct.",
            style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.padding(horizontal = 18.dp))
        Tuile(bpm?.let { "Zone · ${Zones.NOMS[zones.zone(it) - 1]}" } ?: "Zones", Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()) {
            Legende(Zones.NOMS, Modifier.padding(top = 8.dp), repere = bpm?.let { (zones.zone(it) - 0.5f) / 5f })
        }
        enPlus?.invoke()
        Tuile("Me prévenir", Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()) {
            Text("au repos au-dessus de ${d.seuils.haut} bpm pendant ${d.seuils.minutes} min", style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 6.dp))
            Text("en dessous de ${d.seuils.bas} bpm pendant ${d.seuils.minutes} min, éveillé", style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 4.dp))
            Text("quand la montre ne répond plus (plus de 2 h)", style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 4.dp))
            Sous("Les alertes arrivent à la synchronisation, jusqu'à 15 min plus tard. Le direct ne tourne que cette page ouverte, 10 min au plus.", IgorColors.sourd, lignes = 4)
        }
    }
}
