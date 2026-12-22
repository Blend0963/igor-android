package work.igor.telephone.montre

import work.igor.theme.defileSansCouper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.MesLieux
import work.igor.commun.montre.Annonce
import work.igor.commun.montre.FonctionsTelephone
import work.igor.commun.montre.ProfilMontre
import work.igor.commun.montre.ReglagesFonctions
import work.igor.connect.contrat.AlarmeMontre
import work.igor.connect.contrat.EnvoiMontreEtat
import work.igor.connect.contrat.FonctionsMontre
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.Pastille
import work.igor.telephone.coeur.Section
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt

/** Ce que l'écran « Sur la montre, à la demande » peut faire. */
class ActionsFonctions(
    val onReglages: (ReglagesFonctions) -> Unit = {},
    val onEnvoyerPoints: () -> Unit = {},
    val onEnvoyerAlarmes: () -> Unit = {},
    val onChercher: (Boolean) -> Unit = {},
)

private const val JOURS = "LMMJVSD"

/**
 * « Sur la montre, à la demande » (montre-fin § 4) : points, trouver la montre, alarmes, agenda, position du
 * téléphone et profil. Chaque fonction attend la capacité que la montre annonce ([capacites], celles du dernier
 * diagnostic) ; sinon rien n'est envoyé et l'écran dit « la montre ne l'annonce pas ».
 */
@Composable
fun FonctionsMontreVue(e: EtatMontre, capacites: List<String>?, r: ReglagesFonctions, lieux: MesLieux?, envoi: EnvoiMontreEtat?,
                       a: ActionsFonctions, onRetour: () -> Unit) {
    fun annonce(f: (Collection<String>) -> Boolean) = FonctionsTelephone.annonce(capacites, f)
    Column(Modifier.fillMaxWidth()) {
        TitrePage("Sur la montre", onRetour, if (e.connectee) "⌚ connectée" else "⌚ hors de portée", if (e.connectee) vertSante else IgorColors.pale)
        Column(Modifier.fillMaxWidth().defileSansCouper().padding(bottom = 24.dp)) {
            Note("Rien n'a encore été essayé sur la vraie montre : chaque fonction attend ce que la montre annonce d'elle-même.")
            envoi?.let { Note(FonctionsTelephone.phrase(it), if (it.reussi) vertSante else IgorColors.ambre) }

            // ---------- Points ----------
            Section("Points sur la montre")
            val ap = annonce(FonctionsMontre::points)
            Disponibilite(ap)
            Interrupteur("La maison", r.maison) { a.onReglages(r.copy(maison = it)) }
            ChoixLieux(r, lieux, a)
            val n = FonctionsTelephone.points(r, lieux?.maison, listOfNotNull(lieux?.travail) + (lieux?.lieux ?: emptyList())).size
            Bouton(if (n > 0) "Envoyer $n point${if (n > 1) "s" else ""} à la montre" else "Aucun point choisi", a.onEnvoyerPoints,
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), actif = ap != Annonce.NON && n > 0 && e.connectee)
            Note("Ils remplacent les points envoyés la fois d'avant. ${FonctionsMontre.POINTS_MAX} au plus.")

            // ---------- Trouver ----------
            Section("Trouver la montre")
            val at = annonce(FonctionsMontre::trouver)
            Disponibilite(at)
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Bouton("Faire sonner", { a.onChercher(true) }, Modifier.weight(1f), SorteBouton.PRINCIPAL, actif = at != Annonce.NON && e.connectee)
                Bouton("Arrêter", { a.onChercher(false) }, Modifier.weight(1f), actif = at != Annonce.NON && e.connectee)
            }

            // ---------- Alarmes ----------
            Section("Alarmes")
            val aa = annonce(FonctionsMontre::alarmes)
            Disponibilite(aa)
            Note("La montre ne rend pas ses alarmes : voici celles envoyées depuis ce téléphone. Elles remplacent celles de la montre.")
            r.alarmes.forEachIndexed { i, al -> LigneAlarme(al, { nv -> a.onReglages(r.copy(alarmes = r.alarmes.toMutableList().also { it[i] = nv })) }) {
                a.onReglages(r.copy(alarmes = r.alarmes.filterIndexed { j, _ -> j != i }))
            } }
            if (r.alarmes.size < FonctionsMontre.ALARMES_MAX)
                Bouton("Ajouter une alarme", { a.onReglages(r.copy(alarmes = r.alarmes + AlarmeMontre(7, 0, jours = 0x1F))) },
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth())
            Bouton("Envoyer les alarmes", a.onEnvoyerAlarmes, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                actif = aa != Annonce.NON && r.alarmes.isNotEmpty() && e.connectee)

            // ---------- Agenda et position ----------
            Section("À la demande de la montre")
            Interrupteur("Agenda d'Igor", r.agenda, "Les 7 prochains jours des calendriers montrés, quand la montre le demande. Titre, heures et lieu ; jamais les notes.") {
                a.onReglages(r.copy(agenda = it))
            }
            Disponibilite(annonce(FonctionsMontre::agenda))
            Interrupteur("Position du téléphone", r.position, "La dernière position connue du téléphone, quand la montre la demande. Elle va seulement à la montre.") {
                a.onReglages(r.copy(position = it))
            }
            Disponibilite(annonce(FonctionsMontre::position))

            // ---------- Profil ----------
            Section("Profil")
            Note("Gardé sur ce téléphone seulement, jamais envoyé au site. Pas encore envoyé à la montre : rien ne dit qu'elle le prend, un essai le dira. Unités : métriques.")
            Profil(r.profil) { a.onReglages(r.copy(profil = it)) }
        }
    }
}

@Composable
private fun Note(t: String, couleur: androidx.compose.ui.graphics.Color = IgorColors.sourd) {
    Text(t, style = txt.copy(fontSize = 13.sp, color = couleur), modifier = Modifier.padding(horizontal = 18.dp, vertical = 3.dp))
}

@Composable
private fun Disponibilite(a: Annonce) {
    when (a) {
        Annonce.OUI -> {}
        Annonce.NON -> Note("La montre ne l'annonce pas : rien n'est envoyé.", IgorColors.ambre)
        Annonce.INCONNUE -> Note("Pas encore de diagnostic de la montre : Igor Connect vérifiera ce qu'elle annonce.")
    }
}

/** Les lieux gardés d'igor-geo : travail et autres, à toucher pour les choisir. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoixLieux(r: ReglagesFonctions, lieux: MesLieux?, a: ActionsFonctions) {
    val tous = listOfNotNull(lieux?.travail) + (lieux?.lieux ?: emptyList())
    when {
        lieux == null -> Note("Lecture des lieux gardés…")
        tous.isEmpty() -> Note("Aucun autre lieu gardé (ou le site ne répond pas).")
        else -> FlowRow(Modifier.padding(horizontal = 18.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val plein = r.lieux.size >= FonctionsMontre.POINTS_MAX
            tous.forEach { l ->
                val oui = l.id in r.lieux
                Pastille(l.nom, oui, if (!oui && plein) IgorColors.sourd else IgorColors.texte) {
                    a.onReglages(r.copy(lieux = if (oui) r.lieux - l.id else if (plein) r.lieux else r.lieux + l.id))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LigneAlarme(al: AlarmeMontre, onChange: (AlarmeMontre) -> Unit, onRetirer: () -> Unit) {
    val m = al.heure * 60 + al.minute
    fun decale(d: Int) = ((m + d) % (24 * 60) + 24 * 60) % (24 * 60)
    Pas("${"%02d".format(al.heure)} h ${"%02d".format(al.minute)}", if (al.active) "active" else "éteinte",
        { decale(-15).let { onChange(al.copy(heure = it / 60, minute = it % 60)) } },
        { decale(15).let { onChange(al.copy(heure = it / 60, minute = it % 60)) } })
    FlowRow(Modifier.padding(horizontal = 18.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        JOURS.forEachIndexed { i, c ->
            val bit = 1 shl i
            Pastille(c.toString(), al.jours and bit != 0) { onChange(al.copy(jours = al.jours xor bit)) }
        }
        Pastille(if (al.active) "Éteindre" else "Allumer", false) { onChange(al.copy(active = !al.active)) }
        Pastille("Retirer", false, IgorColors.rouge, onRetirer)
    }
    if (al.jours == 0) Note("Une seule fois.")
}

@Composable
private fun Profil(p: ProfilMontre, onChange: (ProfilMontre) -> Unit) {
    fun Int?.ou(d: Int) = this ?: d
    Pas("âge", p.age?.let { "$it ans" } ?: "non dit", { onChange(p.copy(age = (p.age.ou(40) - 1).takeIf { it in ProfilMontre.AGES })) },
        { onChange(p.copy(age = (p.age.ou(39) + 1).coerceAtMost(ProfilMontre.AGES.last))) })
    Pas("taille", p.tailleCm?.let { "$it cm" } ?: "non dite", { onChange(p.copy(tailleCm = (p.tailleCm.ou(171) - 1).takeIf { it in ProfilMontre.TAILLES })) },
        { onChange(p.copy(tailleCm = (p.tailleCm.ou(169) + 1).coerceAtMost(ProfilMontre.TAILLES.last))) })
    Pas("poids", p.poidsKg?.let { "%.1f kg".format(it) } ?: "non dit", { onChange(p.copy(poidsKg = ((p.poidsKg ?: 70.5) - 0.5).takeIf { it in ProfilMontre.POIDS })) },
        { onChange(p.copy(poidsKg = ((p.poidsKg ?: 69.5) + 0.5).coerceAtMost(ProfilMontre.POIDS.endInclusive))) })
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("sexe", style = txt.copy(fontSize = 15.sp, color = IgorColors.pale))
        Pastille("femme", p.sexe == "femme") { onChange(p.copy(sexe = if (p.sexe == "femme") null else "femme")) }
        Pastille("homme", p.sexe == "homme") { onChange(p.copy(sexe = if (p.sexe == "homme") null else "homme")) }
    }
    Pas("objectif de pas", p.objectifPas?.let { "$it" } ?: "aucun", { onChange(p.copy(objectifPas = (p.objectifPas.ou(8_500) - 500).takeIf { it in ProfilMontre.PAS })) },
        { onChange(p.copy(objectifPas = (p.objectifPas.ou(7_500) + 500).coerceAtMost(ProfilMontre.PAS.last))) })
    Pas("étages par jour", p.objectifEtages?.let { "$it" } ?: "aucun", { onChange(p.copy(objectifEtages = (p.objectifEtages.ou(11) - 1).takeIf { it in ProfilMontre.ETAGES })) },
        { onChange(p.copy(objectifEtages = (p.objectifEtages.ou(9) + 1).coerceAtMost(ProfilMontre.ETAGES.last))) })
    Pas("minutes intenses par semaine", p.objectifMinutesIntenses?.let { "$it" } ?: "aucun",
        { onChange(p.copy(objectifMinutesIntenses = (p.objectifMinutesIntenses.ou(160) - 10).takeIf { it in ProfilMontre.MINUTES_INTENSES })) },
        { onChange(p.copy(objectifMinutesIntenses = (p.objectifMinutesIntenses.ou(140) + 10).coerceAtMost(ProfilMontre.MINUTES_INTENSES.last))) })
    Pas("sommeil", p.objectifSommeilMin?.let { "${it / 60} h ${"%02d".format(it % 60)}" } ?: "aucun",
        { onChange(p.copy(objectifSommeilMin = (p.objectifSommeilMin.ou(495) - 15).takeIf { it in ProfilMontre.SOMMEIL })) },
        { onChange(p.copy(objectifSommeilMin = (p.objectifSommeilMin.ou(465) + 15).coerceAtMost(ProfilMontre.SOMMEIL.last))) })
}

/** L'écran branché : réglages gardés sur le téléphone ([FinMontreApp]), lieux gardés lus une fois à l'ouverture. */
@Composable
internal fun FonctionsMontrePage(e: EtatMontre, capacites: List<String>?, onRetour: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val r by FinMontreApp.reglages.collectAsState()
    val envoi by FinMontreApp.envoi.collectAsState()
    var lieux by remember { mutableStateOf<MesLieux?>(null) }
    LaunchedEffect(Unit) { lieux = withContext(Dispatchers.IO) { FinMontreApp.lieux(ctx) } }
    FonctionsMontreVue(e, capacites, r, lieux, envoi, ActionsFonctions(
        onReglages = { FinMontreApp.garde(ctx, it) },
        onEnvoyerPoints = { lieux?.let { l -> FinMontreApp.envoiePoints(l.maison, listOfNotNull(l.travail) + l.lieux) } },
        onEnvoyerAlarmes = { FinMontreApp.envoieAlarmes() },
        onChercher = { FinMontreApp.chercher(it) },
    ), onRetour)
}
