package work.igor.telephone.coeur

import work.igor.theme.placeDeChoix
import work.igor.theme.pastilleSuivie
import work.igor.theme.defileSansCouper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import work.igor.theme.Teintes
import work.igor.theme.creux
import kotlinx.coroutines.launch
import work.igor.commun.EntityState
import work.igor.commun.Outcome
import work.igor.commun.ServiceCall
import work.igor.commun.coeur.EtatReveil
import work.igor.commun.coeur.Reveil
import work.igor.commun.coeur.Reveils
import work.igor.telephone.House
import work.igor.telephone.IgorColors

/*
 * Le réveil réglé depuis le téléphone (tuile `alarm` d'un tableau), comme la fenêtre du mur : l'heure, les jours,
 * marche ou arrêt ; quand il sonne, Répéter et Arrêter. Chaque geste part tout de suite par les services ordinaires du
 * site ([Reveils.appels]) ; l'heure part avec « Régler ».
 */

internal val JOURS_LETTRES = listOf("L", "M", "M", "J", "V", "S", "D")
internal val JOURS_NOMS = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")

class ReveilActions(
    val onRetour: () -> Unit = {},
    val onHeure: (String, String) -> Unit = { _, _ -> },
    val onRegler: (Reveil) -> Unit = {},
    val onChange: (Reveil, EtatReveil) -> Unit = { _, _ -> },
    val onAppel: (ServiceCall?) -> Unit = {},
    val onActualiser: () -> Unit = {},
)

@Composable
fun ReveilVue(
    reveils: List<Reveil>?, etats: (String) -> EntityState?, heures: Map<String, String>,
    probleme: String?, dit: String?, a: ReveilActions,
) {
    Box(Modifier.fillMaxSize()) {
        PageCoeur {
            EnteteCoeur("Réveil", a.onRetour)
            Dit(dit)
            Column(Modifier.weight(1f).defileSansCouper()) {
                when {
                    reveils == null && probleme != null -> Column(Modifier.padding(MARGE)) {
                        Text(probleme, style = txt.copy(color = IgorColors.ambre))
                        Bouton("Réessayer", a.onActualiser, Modifier.padding(top = 12.dp))
                    }
                    reveils == null -> Text("Lecture…", style = txt.copy(color = IgorColors.sourd), modifier = Modifier.padding(MARGE))
                    reveils.isEmpty() -> Vide("Aucun réveil", "Home Assistant n'a pas de réveil (intégration Alarm Clocks) que ce téléphone puisse voir.")
                    else -> reveils.forEach { r -> CarteReveil(r, Reveils.etat(r, etats), etats, heures[r.appareil], a) }
                }
            }
        }
    }
}

/**
 * Un réveil (croquis 172, planche A) : sa carte (l'anneau du mur autour de l'heure, plein et ambre quand il sonne, les
 * jours en pastilles rondes, Répéter et Arrêter quand il sonne), puis la carte « Régler » (Marche ou Arrêt, la roue).
 */
@Composable
private fun CarteReveil(r: Reveil, e: EtatReveil, etats: (String) -> EntityState?, tape: String?, a: ReveilActions) {
    CarteVerre(Modifier.padding(horizontal = MARGE), sonne = if (e.sonne) IgorColors.ambre else null, bas = 19.dp) {
        EtiquetteCarte(r.nom + if (e.sonne) " · il sonne" else if (!e.actif) " · éteint" else "", couleur = if (e.sonne) IgorColors.ambre else IgorColors.pale)
        Anneau(if (e.sonne) 1f else 0f, 190.dp, 7.9.dp, Modifier.padding(top = 14.dp).align(Alignment.CenterHorizontally)) {
            val encre = if (e.actif) IgorColors.texte else IgorColors.sourd
            // Un seul texte : l'espacement serré (−1,56) joue aussi de part et d'autre des deux-points.
            Text(androidx.compose.ui.text.buildAnnotatedString {
                val (hh, mm) = e.heure.split(":").let { (it.getOrNull(0) ?: e.heure) to it.getOrNull(1) }
                append(hh)
                if (mm != null) {
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = IgorColors.sourd, letterSpacing = (-4.2).sp, baselineShift = androidx.compose.ui.text.style.BaselineShift(0.04f))); append(":"); pop()
                    append(mm)
                }
            }, style = chiffres.copy(fontSize = 52.sp, letterSpacing = (-1.56).sp, color = encre), maxLines = 1, softWrap = false,
                modifier = Modifier.semantics { contentDescription = e.heure })
        }
        val prochain = r.prochain?.let(etats)?.state?.takeIf { it.isNotBlank() && it !in setOf("unknown", "unavailable") }
        Text(if (!e.actif) "éteint" else Reveils.joursTexte(e.jours) + (prochain?.let { " · prochain : ${prochainTexte(it)}" } ?: ""),
            style = txt.copy(fontSize = 13.5.sp, color = IgorColors.pale), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
        if (r.jours.isNotEmpty()) Row(Modifier.padding(top = 12.dp).align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            (1..7).forEach { j ->
                if (r.jours.containsKey(j)) {
                    val oui = j in e.jours
                    Box(Modifier.size(32.dp).then(if (oui) Modifier.plein(16.dp) else Modifier.clip(CircleShape).border(1.dp, Teintes.lisere, CircleShape))
                        .semantics { contentDescription = JOURS_NOMS[j - 1]; selected = oui }
                        .clickable(role = Role.Checkbox) { a.onChange(r, e.copy(jours = if (oui) e.jours - j else e.jours + j)) }, contentAlignment = Alignment.Center) {
                        Text(JOURS_LETTRES[j - 1], style = txt.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (oui) Teintes.encre else IgorColors.sourd))
                    }
                }
            }
        }
        if (e.sonne) RangBoutons(Modifier.padding(top = 17.5.dp)) {
            Bouton("Répéter", { a.onAppel(Reveils.repeter(r)) }, Modifier.weight(1f), actif = r.repeter != null)
            Bouton("Arrêter", { a.onAppel(Reveils.arreter(r)) }, Modifier.weight(1f), SorteBouton.PRINCIPAL, actif = r.arreter != null)
        }
    }
    CarteVerre(Modifier.padding(horizontal = MARGE).padding(top = ECART), bas = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EtiquetteCarte("Régler", Modifier.weight(1f), picto = "alarm")
            if (r.actif != null) {
                // Croquis 176 : la pastille claire glisse de « Marche » à « Arrêt » et prend la largeur du mot.
                val places = remember { work.igor.theme.PlacesChoix() }
                Row(Modifier.creux(17.dp).padding(3.dp).pastilleSuivie(places, if (e.actif) 0 else 1, 2) { x, l ->
                    drawRoundRect(IgorColors.texte, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Size(l, size.height), androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()))
                }) {
                    listOf("Marche" to true, "Arrêt" to false).forEachIndexed { rang, (t, marche) ->
                        val oui = e.actif == marche
                        Box(Modifier.placeDeChoix(places, rang).height(28.dp).clip(RoundedCornerShape(14.dp))
                            .semantics { selected = oui }
                            .clickable(role = Role.Tab) { if (!oui) a.onChange(r, e.copy(actif = marche)) }.padding(horizontal = 13.dp), contentAlignment = Alignment.Center) {
                            Text(t, style = txt.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (oui) encreSurClair else IgorColors.pale))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            RouleauxHeure(tape ?: e.heure, { a.onHeure(r.appareil, it) })
            Spacer(Modifier.weight(1f))
            Bouton("Régler", { a.onRegler(r) }, chiffre = true, actif = tape != null && Reveils.heure(tape) != null && Reveils.heure(tape) != e.heure)
        }
    }
    Spacer(Modifier.height(ECART))
}

/** « 2026-12-06T07:30:00+01:00 » → « 07:30 » ; un autre texte tel quel. */
internal fun prochainTexte(s: String): String = Regex("T(\\d{2}:\\d{2})").find(s)?.groupValues?.get(1) ?: s.take(40)

/** Le réveil suivi : ce qu'il montre et ses gestes ; [regle] : une heure choisie, envoyée tout de suite. */
class ReveilSuivi(
    val reveils: List<Reveil>?, val etats: (String) -> EntityState?, val heures: Map<String, String>, val probleme: String?, val dit: String?,
    val actions: ReveilActions, val regle: (Reveil, String) -> Unit,
)

/** Le réveil, écran vivant (la tablette n'en a pas) ; le téléphone a sa page (page205/PageReveil.kt). */
@Composable
fun ReveilPage(onRetour: () -> Unit) {
    val s = suisReveils(onRetour)
    ReveilVue(s.reveils, s.etats, s.heures, s.probleme, s.dit, s.actions)
}

/** Les réveils de la maison : le registre lu une fois, les états suivis par [House]. */
@Composable
fun suisReveils(onRetour: () -> Unit = {}): ReveilSuivi {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val suivis by House.store.states.collectAsState()
    var lus by remember { mutableStateOf<Map<String, EntityState>>(emptyMap()) }
    var reveils by remember { mutableStateOf<List<Reveil>?>(null) }
    var probleme by remember { mutableStateOf<String?>(null) }
    var dit by remember { mutableStateOf<String?>(null) }
    var heures by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    fun lis() {
        probleme = null
        scope.launch {
            appelCoeur(ctx) { c -> Reveils.trouve(c.registre()) to c.states() }
                .fold({ (r, s) -> reveils = r; lus = s.associateBy { it.entityId } }, { probleme = it.enMots() })
        }
    }
    LaunchedEffect(Unit) { House.ensure(ctx); lis() }
    val etats: (String) -> EntityState? = { id -> suivis[id] ?: lus[id] }

    fun envoie(appels: List<ServiceCall>) {
        if (appels.isEmpty()) return
        dit = null
        scope.launch {
            for (c in appels) {
                val o = House.run(ctx, c)
                if (o is Outcome.Failed) { dit = o.reason; break }
            }
            // Si le flux de la maison ne suit pas ces entités, les états sont relus.
            appelCoeur(ctx) { it.states() }.onSuccess { s -> lus = s.associateBy { it.entityId } }
        }
    }

    return ReveilSuivi(reveils, etats, heures, probleme, dit, ReveilActions(
        onRetour = onRetour,
        onHeure = { app, t -> heures = heures + (app to t) },
        onRegler = { r ->
            val avant = Reveils.etat(r, etats)
            val t = heures[r.appareil] ?: return@ReveilActions
            heures = heures - r.appareil
            envoie(Reveils.appels(r, avant, avant.copy(heure = t)))
        },
        onChange = { r, apres -> envoie(Reveils.appels(r, Reveils.etat(r, etats), apres)) },
        onAppel = { c -> if (c != null) envoie(listOf(c)) },
        onActualiser = { lis() },
    )) { r, t -> val avant = Reveils.etat(r, etats); envoie(Reveils.appels(r, avant, avant.copy(heure = t))) }
}
