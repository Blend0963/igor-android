package work.igor.telephone.page205

import work.igor.telephone.coeur.plein
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt
import work.igor.commun.ActionOutcome
import work.igor.commun.PhoneAction
import work.igor.commun.coeur.Reveils
import work.igor.commun.maquette.PageMaquette
import work.igor.telephone.actions.ClockAbility
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.coeur.JOURS_LETTRES
import work.igor.telephone.coeur.JOURS_NOMS
import work.igor.telephone.coeur.ReveilSuivi
import work.igor.telephone.coeur.RouleauxHeure
import work.igor.telephone.coeur.prochainTexte
import work.igor.telephone.maquette.TrouMaquette
import work.igor.telephone.maquette.maquetteIci
import work.igor.theme.AppuiIgor
import work.igor.theme.creux
import work.igor.theme.interrupteur

/*
 * Le réveil (croquis 205) : l'heure en grand, le matin qui entre par la fenêtre de la maquette (le jour monte avec l'heure choisie),
 * la réglette de 05:00 à 10:00, les sept jours, un minuteur. L'heure part au lâcher. Gardé d'avant : une heure hors de la réglette
 * (touchez l'heure : les rouleaux), marche ou arrêt et le prochain réveil, plusieurs réveils, Répéter et Arrêter quand il sonne.
 */

internal object HeureReglette {
    private const val DE = 5 * 60; private const val A = 10 * 60
    fun minutes(h: String): Int = h.split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: 7) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
    fun part(h: String): Float = ((minutes(h) - DE) / (A - DE).toFloat()).coerceIn(0f, 1f)
    fun heure(part: Float): String { val m = ((DE + part.coerceIn(0f, 1f) * (A - DE)) / 5).roundToInt() * 5; return "%02d:%02d".format(m / 60, m % 60) }
    /** Le jour dans la maquette, comme sur le croquis. */
    fun jour(h: String): Float = .25f + part(h) * 1.5f
}

/** [minuteur] : le minuteur du téléphone, en secondes ; null : l'horloge s'ouvre pour le régler. */
@Composable
internal fun PageReveil(s: ReveilSuivi, env: CardEnv, visible: Boolean, minuteur: (Int?) -> Unit) {
    var choisi by rememberSaveable { mutableStateOf<String?>(null) }
    val r = s.reveils?.let { l -> l.firstOrNull { it.appareil == choisi } ?: l.firstOrNull() }
    val e = r?.let { Reveils.etat(it, s.etats) }
    var tenue by remember(r?.appareil, e?.heure) { mutableStateOf<String?>(null) }
    var rouleaux by remember { mutableStateOf(false) }
    val heure = tenue ?: e?.heure
    val maquette = maquetteIci(visible)
    PageObjet(objet = {
        if (heure != null) Text(
            heure, style = chiffres(168, if (e?.actif == false && tenue == null) Tons.pale else Tons.clair, serre = -.045f, ligne = 1f), maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().hauteurDeLettres(168.u).clickable(interactionSource = null, indication = AppuiIgor, role = Role.Button, onClickLabel = "Choisir l'heure exacte") { rouleaux = !rouleaux },
        )
        if (maquette != null) TrouMaquette(maquette, PageMaquette.REVEIL, env, 420, visible, jour = HeureReglette.jour(heure ?: "07:00"), volet = 1f)
    }) {
        s.dit?.let { Text(it, style = mots(23, Tons.ambre)) }
        when {
            s.reveils == null && s.probleme != null -> Carte { Text(s.probleme!!, style = mots(25, Tons.ambre)); Pilule("Réessayer", Modifier.padding(top = 18.u)) { s.actions.onActualiser() } }
            s.reveils == null -> Text("Lecture…", style = mots(25, Tons.pale))
            r == null || e == null || heure == null -> Carte { Text("Aucun réveil", style = mots(27, Tons.clair, FontWeight.Medium)); Text("Home Assistant n'a pas de réveil (intégration Alarm Clocks) que ce téléphone puisse voir.", style = mots(22, Tons.pale), modifier = Modifier.padding(top = 6.u)) }
            else -> {
                if (s.reveils!!.size > 1) Pilules { s.reveils!!.forEach { x -> Pilule(x.nom, ton = if (x === r) TonPilule.CHOISI else TonPilule.ORDINAIRE) { choisi = x.appareil } } }
                if (e.sonne) Carte("Il sonne") {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.u)) {
                        Pilule("Répéter", actif = r.repeter != null) { s.actions.onAppel(Reveils.repeter(r)) }
                        Pilule("Arrêter", ton = TonPilule.FORT, actif = r.arreter != null) { s.actions.onAppel(Reveils.arreter(r)) }
                    }
                }
                Carte {
                    if (rouleaux) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            RouleauxHeure(heure, { tenue = it })
                            Pilule("Régler", ton = TonPilule.FORT, actif = tenue != null && tenue != e.heure) { tenue?.let { s.regle(r, it) }; rouleaux = false }
                        }
                        Spacer(Modifier.height(22.u))
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("05:00", style = mots(23, Tons.pale)); Text("Glissez pour choisir l'heure", style = mots(23, Tons.clair)); Text("10:00", style = mots(23, Tons.pale))
                        }
                        Curseur(HeureReglette.part(heure), Tons.ambre, "Heure du réveil", Modifier.padding(top = 22.u, bottom = 28.u), onChange = { tenue = HeureReglette.heure(it) }) { v -> val h = HeureReglette.heure(v); tenue = h; if (h != e.heure) s.regle(r, h) }
                    }
                    if (r.jours.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { (1..7).forEach { j -> if (j in r.jours) Jour(j, j in e.jours) { s.actions.onChange(r, e.copy(jours = if (j in e.jours) e.jours - j else e.jours + j)) } } }
                    val prochain = r.prochain?.let(s.etats)?.state?.takeIf { it.isNotBlank() && it !in setOf("unknown", "unavailable") }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 20.u).then(if (r.actif == null) Modifier else Modifier.semantics { stateDescription = if (e.actif) "marche" else "arrêt" }.interrupteur(e.actif) { s.actions.onChange(r, e.copy(actif = !e.actif)) }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (!e.actif) "éteint" else Reveils.joursTexte(e.jours) + (prochain?.let { " · prochain : ${prochainTexte(it)}" } ?: ""), style = mots(22, Tons.pale), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (r.actif != null) Bascule(e.actif)
                    }
                }
            }
        }
        Carte("Minuteur") {
            Pilules { listOf(3, 5, 10).forEach { m -> Pilule("$m min") { minuteur(m * 60) } }; Pilule("Autre") { minuteur(null) } }
        }
    }
}

@Composable
private fun Jour(j: Int, oui: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(72.u).then(if (oui) Modifier.plein(36.u, Brush.verticalGradient(listOf(Color(0xFFF0BD63), Color(0xFFCF9434))), Color(0x66000000)) else Modifier.creux(36.u))
        .semantics { contentDescription = JOURS_NOMS[j - 1]; selected = oui }.clickable(role = Role.Checkbox, onClick = onClick),
    contentAlignment = Alignment.Center,
) { Text(JOURS_LETTRES[j - 1], style = mots(25, if (oui) Color(0xFF1A1408) else Tons.pale)) }

/** Le minuteur part dans l'horloge du téléphone ; sans durée, elle s'ouvre pour la choisir. Rend ce qui a empêché, ou null. */
internal fun lanceMinuteur(ctx: Context, secondes: Int?): String? {
    if (secondes != null) return (ClockAbility.run(ctx, PhoneAction.Timer(secondes, "Igor")) as? ActionOutcome.Err)?.let { it.message ?: "Le minuteur n'est pas parti." }
    return runCatching { ctx.startActivity(Intent(AlarmClock.ACTION_SET_TIMER)) }.exceptionOrNull()?.let { "Aucune horloge ne sait régler un minuteur." }
}
