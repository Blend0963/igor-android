package work.igor.telephone.coeur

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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private val JOURS_LETTRES = listOf("L", "M", "M", "J", "V", "S", "D")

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
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                when {
                    reveils == null && probleme != null -> Column(Modifier.padding(16.dp)) {
                        Text(probleme, style = txt.copy(color = IgorColors.ambre))
                        Bouton("Réessayer", a.onActualiser, Modifier.padding(top = 12.dp))
                    }
                    reveils == null -> Text("Lecture…", style = txt.copy(color = IgorColors.sourd), modifier = Modifier.padding(18.dp))
                    reveils.isEmpty() -> Vide("Aucun réveil", "Home Assistant n'a pas de réveil (intégration Alarm Clocks) que ce téléphone puisse voir.")
                    else -> reveils.forEach { r -> CarteReveil(r, Reveils.etat(r, etats), etats, heures[r.appareil], a) }
                }
            }
        }
    }
}

@Composable
private fun CarteReveil(r: Reveil, e: EtatReveil, etats: (String) -> EntityState?, tape: String?, a: ReveilActions) {
    Carte(bord = if (e.sonne) IgorColors.rouge else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.nom, style = txt.copy(fontSize = 15.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
            if (r.actif != null) {
                Pastille("Marche", e.actif) { if (!e.actif) a.onChange(r, e.copy(actif = true)) }
                Spacer(Modifier.width(6.dp))
                Pastille("Arrêt", !e.actif) { if (e.actif) a.onChange(r, e.copy(actif = false)) }
            }
        }
        Text(e.heure, style = txt.copy(fontSize = 44.sp, fontWeight = FontWeight.Medium, color = if (e.actif) IgorColors.texte else IgorColors.sourd),
            modifier = Modifier.padding(top = 4.dp))
        val prochain = r.prochain?.let(etats)?.state?.takeIf { it.isNotBlank() && it !in setOf("unknown", "unavailable") }
        Text(if (!e.actif) "éteint" else Reveils.joursTexte(e.jours) + (prochain?.let { " · prochain : ${prochainTexte(it)}" } ?: ""),
            style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd))
        if (r.jours.isNotEmpty()) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..7).forEach { j ->
                if (r.jours.containsKey(j)) Pastille(JOURS_LETTRES[j - 1], j in e.jours) {
                    a.onChange(r, e.copy(jours = if (j in e.jours) e.jours - j else e.jours + j))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Champ(tape ?: e.heure, { a.onHeure(r.appareil, it.take(5)) }, "07:30", Modifier.weight(1f), clavier = KeyboardType.Number,
                erreur = tape != null && Reveils.heure(tape) == null)
            Bouton("Régler", { a.onRegler(r) }, actif = tape != null && Reveils.heure(tape) != null && Reveils.heure(tape) != e.heure)
        }
        if (e.sonne) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Bouton("Répéter", { a.onAppel(Reveils.repeter(r)) }, Modifier.weight(1f), actif = r.repeter != null)
            Bouton("Arrêter", { a.onAppel(Reveils.arreter(r)) }, Modifier.weight(1f), SorteBouton.PRINCIPAL, actif = r.arreter != null)
        }
    }
    Spacer(Modifier.height(4.dp))
}

/** « 2026-12-06T07:30:00+01:00 » → « 07:30 » ; un autre texte tel quel. */
private fun prochainTexte(s: String): String = Regex("T(\\d{2}:\\d{2})").find(s)?.groupValues?.get(1) ?: s.take(40)

/** Le réveil, écran vivant : le registre lu une fois, les états suivis par [House]. */
@Composable
fun ReveilPage(onRetour: () -> Unit) {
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

    ReveilVue(reveils, etats, heures, probleme, dit, ReveilActions(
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
    ))
}
