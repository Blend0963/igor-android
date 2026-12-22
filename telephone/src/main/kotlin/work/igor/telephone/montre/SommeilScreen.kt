package work.igor.telephone.montre

import work.igor.theme.defileSansCouper
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.montre.Formats
import work.igor.commun.montre.NuitResume
import work.igor.commun.montre.Sommeil
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.PointJour
import work.igor.connect.contrat.TypePhase
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.txt
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/*
 * Le sommeil (demande 8 du 10 décembre 2026) : on choisit la nuit (‹ › ou une barre des sept nuits), on la touche pour
 * son détail (croquis 84, écran 3) : les phases au doigt, les heures, les parts, le pouls, l'oxygène, la respiration.
 * Rien n'est un diagnostic : une mesure absente reste absente.
 */

/** « nuit du 4 au 5 déc. », « nuit du 30 nov. au 1 déc. ». */
internal fun titreNuit(n: Nuit, zone: ZoneId): String {
    val a = Instant.ofEpochMilli(n.debut).atZone(zone).toLocalDate()
    val b = Instant.ofEpochMilli(n.fin).atZone(zone).toLocalDate()
    fun mois(d: java.time.LocalDate) = d.month.getDisplayName(TextStyle.SHORT, Locale.FRANCE)
    return when {
        a == b -> "nuit du ${b.dayOfMonth} ${mois(b)}"
        a.month == b.month -> "nuit du ${a.dayOfMonth} au ${b.dayOfMonth} ${mois(b)}"
        else -> "nuit du ${a.dayOfMonth} ${mois(a)} au ${b.dayOfMonth} ${mois(b)}"
    }
}

/** Les sept nuits des barres, de la plus ancienne à la plus récente : les dernières, ou celles autour de la nuit choisie. */
internal fun septNuits(nuits: List<NuitResume>, id: String?): List<NuitResume> {
    val l = Sommeil.triees(nuits).reversed()
    if (l.isEmpty()) return l
    val i = l.indexOfFirst { it.nuit.id == id }.takeIf { it >= 0 } ?: (l.size - 1)
    var fin = if (i >= l.size - 7) l.size else minOf(l.size, i + 4)
    val debut = maxOf(0, fin - 7)
    fin = minOf(l.size, debut + 7)
    return l.subList(debut, fin)
}

/** L'onglet Sommeil : la nuit choisie ([nuitId], sinon la dernière), ‹ › pour passer d'une nuit à l'autre. */
@Composable
internal fun SommeilChoix(d: DonneesSante, nuitId: String?, onNuit: (String) -> Unit, onDetail: (() -> Unit)?, zone: ZoneId) {
    val toutes = d.resume?.nuits.orEmpty()
    val n = Sommeil.choisie(toutes, nuitId)
    if (n == null) {
        work.igor.telephone.coeur.Vide("Pas encore de nuit", "La nuit arrive avec la première synchronisation du matin.")
        return
    }
    val avant = Sommeil.voisine(toutes, n.nuit.id, plusAncienne = true)
    val apres = Sommeil.voisine(toutes, n.nuit.id, plusAncienne = false)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Fleche("‹", "Nuit précédente", avant?.let { { onNuit(it.nuit.id) } })
        Text(titreNuit(n.nuit, zone), style = txt.copy(fontSize = 16.sp), textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        Fleche("›", "Nuit suivante", apres?.let { { onNuit(it.nuit.id) } })
    }
    Tuile(null, Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(), onClick = onDetail, droite = if (onDetail != null) "touchez pour le détail ›" else null) {
        Row(verticalAlignment = Alignment.Bottom) {
            Chiffre(Formats.heures(dort(n)), taille = 40.sp, interligne = 1f)
            Spacer(Modifier.width(10.dp))
            Row(Modifier.padding(bottom = 3.dp)) {
                Sous("${heure(n.nuit.debut, zone)} → ${heure(n.nuit.fin, zone)}")
                // Le mot du score en vert : un état.
                n.nuit.score?.let { Sous(" · "); Sous(motScore(it), vertSante) }
            }
        }
        Hypnogramme(n.nuit.phases, n.nuit.debut, n.nuit.fin, Modifier.fillMaxWidth().height(82.dp).padding(top = 22.dp, bottom = 14.dp))
        LignePhases(dureesPhases(n))
    }
    val pendant = d.resume?.jours.orEmpty().flatMap { it.points }.filter { it.t in n.nuit.debut..n.nuit.fin }.sortedBy { it.t }
    if (pendant.any { it.bpm != null }) Tuile("Pouls et oxygène pendant la nuit", Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()) {
        // Le pouls en clair, l'oxygène en bleu (planche H) ; la légende par pastilles.
        val oxygene = pendant.any { it.spo2 != null }
        Courbe(pendant.map { it.bpm?.toFloat() }, IgorColors.texte, Modifier.fillMaxWidth().height(if (oxygene) 52.dp else 86.dp).padding(top = 2.dp), ecartMin = 20f)
        if (oxygene) Courbe(pendant.map { it.spo2?.toFloat() }, bleu, Modifier.fillMaxWidth().height(34.dp).padding(top = 4.dp), ecartMin = 8f)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pastille(IgorColors.texte); Text("pouls", style = txt.copy(fontSize = 12.5.sp, lineHeight = 16.sp, color = IgorColors.pale), modifier = Modifier.padding(start = 8.dp, end = 18.dp))
            if (oxygene) { Pastille(bleu); Text("oxygène", style = txt.copy(fontSize = 12.5.sp, lineHeight = 16.sp, color = IgorColors.pale), modifier = Modifier.padding(start = 8.dp)) }
        }
    }
    val sept = septNuits(toutes, n.nuit.id)
    if (sept.size >= 2) Tuile("Sept nuits · touchez une barre", Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()) {
        Box(Modifier.padding(top = 4.dp).pointerInput(sept) {
            detectTapGestures { o -> sept.getOrNull((o.x / size.width * sept.size).toInt().coerceIn(0, sept.size - 1))?.let { onNuit(it.nuit.id) } }
        }) {
            Barres(sept.map { dort(it) / 3600f }, sept.map { jourCourt(Instant.ofEpochMilli(it.nuit.fin).atZone(zone).toLocalDate()) }, IgorColors.cyan,
                Modifier.fillMaxWidth(), surligne = sept.indexOfFirst { it.nuit.id == n.nuit.id }, hauteur = 70.dp, ecart = 14.dp)
        }
    }
}

/** Une pastille de légende : un petit carré arrondi de la couleur de la courbe ou de la phase. */
@Composable
private fun Pastille(c: androidx.compose.ui.graphics.Color) = Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(c))

@Composable
private fun Fleche(t: String, description: String, onClick: (() -> Unit)?) {
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).let { m -> if (onClick != null) m.clickable(role = Role.Button, onClickLabel = description, onClick = onClick) else m },
        contentAlignment = Alignment.Center) {
        Chevron(if (onClick != null) IgorColors.texte else IgorColors.sourd.copy(alpha = 0.6f), 20.dp, gauche = t == "‹")
    }
}

@Composable
private fun LignePhases(h: Map<TypePhase, Int>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(TypePhase.Profond, TypePhase.Leger, TypePhase.Paradoxal, TypePhase.Eveil).forEach { t ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pastille(couleurPhase(t))
                    Text(nomPhase(t), style = txt.copy(fontSize = 12.5.sp, lineHeight = 15.sp, color = IgorColors.pale), modifier = Modifier.padding(start = 6.dp))
                }
                Text(Formats.heures(h[t] ?: 0), style = txt.copy(fontFamily = work.igor.theme.Lettres.rubik, fontSize = 15.sp, lineHeight = 18.sp), modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** Le détail d'une nuit (croquis 84, écran 3) ; [curseurDepart] : où le doigt est posé sur les phases (0 à 1). */
@Composable
fun NuitVue(r: NuitResume, points: List<PointJour>, zone: ZoneId, onRetour: () -> Unit, curseurDepart: Float? = null) {
    val n = r.nuit
    val dn = remember(r, points) { Sommeil.detail(r, points) }
    var curseur by remember(n.id) { mutableStateOf(curseurDepart) }
    Column(Modifier.fillMaxWidth().defileSansCouper().padding(bottom = 16.dp)) {
        TitrePage("Nuit", onRetour, titreNuit(n, zone))
        Tuile(null, Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()) {
            val t = curseur?.let { n.debut + ((n.fin - n.debut) * it).toLong() }
            val p = t?.let { Sommeil.phaseA(n, it) }
            Text(if (t == null) "Posez le doigt sur la nuit" else heure(t, zone) + (p?.let { " · ${nomPhase(it.type)}" } ?: ""),
                style = txt.copy(fontSize = 15.sp, color = p?.let { couleurPhase(it.type) } ?: IgorColors.pale))
            Box(Modifier.fillMaxWidth().height(150.dp).padding(vertical = 10.dp).pointerInput(n.id) {
                detectTapGestures { o -> curseur = (o.x / size.width).coerceIn(0f, 1f) }
            }.pointerInput(n.id) {
                detectHorizontalDragGestures { c, _ -> curseur = (c.position.x / size.width).coerceIn(0f, 1f) }
            }) {
                Hypnogramme(n.phases, n.debut, n.fin, Modifier.fillMaxSize())
                curseur?.let { c -> Canvas(Modifier.fillMaxSize()) { val x = c * size.width; drawLine(IgorColors.texte, Offset(x, 0f), Offset(x, size.height), 2f) } }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Sous(heure(n.debut, zone), IgorColors.sourd); Sous(heure(n.fin, zone), IgorColors.sourd)
            }
        }
        Deux {
            Tuile("Couché", Modifier.weight(1f)) { Chiffre(heure(dn.couche, zone), taille = 26.sp) }
            Tuile("Endormi", Modifier.weight(1f)) { Chiffre(dn.endormi?.let { heure(it, zone) } ?: "—", taille = 26.sp) }
            Tuile("Levé", Modifier.weight(1f)) { Chiffre(heure(dn.leve, zone), taille = 26.sp) }
        }
        Deux {
            Tuile("Sommeil", Modifier.weight(1f)) { Chiffre(Formats.heures(dn.dortS), taille = 26.sp) }
            Tuile("Au lit", Modifier.weight(1f)) { Chiffre(Formats.heures(dn.auLitS), taille = 26.sp) }
            Tuile("Réveils", Modifier.weight(1f)) { Chiffre(dn.reveils.toString(), taille = 26.sp) }
        }
        Tuile("Les phases", Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(), droite = n.score?.let { "score $it · ${motScore(it)}" }) {
            listOf(TypePhase.Profond, TypePhase.Leger, TypePhase.Paradoxal, TypePhase.Eveil).forEach { t ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(10.dp)) { drawRect(couleurPhase(t)) }
                    Text(" ${nomPhase(t)}", style = txt.copy(fontSize = 14.sp), modifier = Modifier.width(96.dp))
                    Box(Modifier.weight(1f)) { Jauge((dn.parts[t] ?: 0) / 100f, couleurPhase(t)) }
                    Text(Formats.heures(dn.durees[t] ?: 0), style = txt.copy(fontSize = 14.sp), textAlign = TextAlign.End, modifier = Modifier.width(70.dp))
                    Text("${dn.parts[t] ?: 0} %", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
                }
            }
        }
        if (dn.poulsMoy != null) Tuile("Pouls", Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(),
            droite = listOfNotNull(dn.poulsMin?.let { "min $it" }, "moy ${dn.poulsMoy}", dn.poulsMax?.let { "max $it" }).joinToString(" · ")) {
            Courbe(dn.points.map { it.bpm?.toFloat() }, IgorColors.rouge, Modifier.fillMaxWidth().height(60.dp).padding(top = 6.dp), remplir = true, ecartMin = 20f)
        }
        if (dn.spo2Moy != null || dn.respiration != null) Deux {
            Tuile("Oxygène", Modifier.weight(1f)) {
                Chiffre(dn.spo2Moy?.toString() ?: "—", "%", 26.sp)
                dn.spo2Min?.let { Sous("min $it %") }
            }
            Tuile("Respiration", Modifier.weight(1f)) {
                Chiffre(dn.respiration?.let { String.format(Locale.FRANCE, "%.1f", it) } ?: "—", "/min", 26.sp)
            }
        }
        Sous("    Les mesures de la montre, sans interprétation médicale.", IgorColors.sourd)
    }
}
