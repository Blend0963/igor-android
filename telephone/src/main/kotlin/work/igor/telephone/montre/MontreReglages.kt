package work.igor.telephone.montre

import work.igor.theme.defileSansCouper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import work.igor.commun.montre.ArretMontre
import work.igor.commun.montre.Formats
import work.igor.commun.montre.MaisonPoignet
import work.igor.commun.montre.QuestionsPoignet
import work.igor.commun.montre.ReglagesMontre
import work.igor.commun.montre.ReglagesSite
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.Champ
import work.igor.telephone.coeur.Pastille
import work.igor.telephone.coeur.Section
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt
import java.time.ZoneId

/** Une tuile du tableau du téléphone qu'on peut mettre au poignet. */
data class TuileChoix(val entite: String, val nom: String)

/** Ce que la page des réglages de la montre peut faire. */
class ActionsMontre(
    val onReglages: (ReglagesMontre) -> Unit = {},
    val onSite: (ReglagesSite) -> Unit = {},
    val onAppairer: () -> Unit = {},
    val onSynchroniser: () -> Unit = {},
    val onInstaller: () -> Unit = {},
    val onOublier: () -> Unit = {},
    /** Efface tout le carnet de santé et de sport gardé sur le site (et le cache du téléphone) ; null : pas de bouton. */
    val onEffacerTout: (() -> Unit)? = null,
    /** Ouvre « Importer l'historique de Gadgetbridge » ; null : pas de bouton. */
    val onImporter: (() -> Unit)? = null,
    /** « Tout renvoyer » : oublie ce que l'import a déjà passé et ce que le site a refusé, puis rouvre l'import ; null : pas de bouton. */
    val onToutRenvoyer: (() -> Unit)? = null,
    /** Ouvre « Diagnostic de la montre » ; null : pas de bouton. */
    val onDiagnostic: (() -> Unit)? = null,
    /** Ouvre « Données satellites (AGPS) » ; null : pas de bouton. */
    val onAgps: (() -> Unit)? = null,
    /** Ouvre « Sur la montre » (points, alarmes, trouver la montre, agenda, position, profil) ; null : pas de bouton. */
    val onFonctions: (() -> Unit)? = null,
)

private fun hm(m: Int) = if (m % 60 == 0) "${m / 60} h" else "${m / 60} h ${"%02d".format(m % 60)}"

/**
 * Les réglages de la montre (croquis 84, écrans 11 à 13) : la préparer et l'appairer, son état, ce qui part à la
 * montre et les filtres d'Igor, la synchronisation, les alertes et leurs seuils (gardés sur le site), la
 * confidentialité, et « Oublier la montre ».
 */
@Composable
fun MontreReglagesVue(e: EtatMontre, r: ReglagesMontre, site: ReglagesSite?, maintenant: Long, zone: ZoneId, a: ActionsMontre, onRetour: (() -> Unit)? = null,
                      tuilesMaison: List<TuileChoix> = emptyList()) {
    Column(Modifier.fillMaxWidth()) {
        TitrePage("Montre", onRetour, when {
            e.connectee -> "⌚ connectée"
            e.nom != null -> "⌚ hors de portée"
            else -> null
        }, if (e.connectee) vertSante else IgorColors.pale)
        Column(Modifier.fillMaxWidth().defileSansCouper().padding(bottom = 24.dp)) {
            when {
                !e.installee -> Tuile("Igor Connect", Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()) {
                    Text("La montre se relie par une petite application à part, Igor Connect : sans Internet, elle ne parle qu'à Igor.",
                        style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 6.dp))
                    Bouton("Installer Igor Connect", a.onInstaller, Modifier.padding(top = 12.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
                }
                e.nom == null -> Tuile("Préparer la montre", Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()) {
                    listOf(
                        "Retirez Gadgetbridge et Garmin Connect de ce téléphone : une seule application peut tenir la montre.",
                        "Dans le Bluetooth d'Android, oubliez la montre ; sur la montre, oubliez le téléphone.",
                        "Touchez « Appairer », puis choisissez la montre (Instinct 2).",
                    ).forEachIndexed { i, t -> Text("${i + 1}. $t", style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 6.dp)) }
                    Bouton("Appairer", a.onAppairer, Modifier.padding(top = 12.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
                }
                else -> Tuile(e.nom, Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(),
                    droite = e.batterie?.let { "batterie $it %" + if (e.enCharge == true) " · en charge" else "" } ?: "en charge".takeIf { e.enCharge == true }) {
                    Sous(listOfNotNull(
                        if (e.connectee) "connectée" else "hors de portée",
                        e.derniereSynchro?.let { "synchronisée ${quand(it, maintenant, zone)}" },
                    ).joinToString(" · "))
                    e.micrologiciel?.let { Sous("micrologiciel $it", IgorColors.sourd, 1) }
                    val f = e.file
                    if (f.enAttente > 0) Sous("${f.enAttente} envoi${if (f.enAttente > 1) "s" else ""} en attente vers le site" +
                        (f.arret?.takeIf { it != ArretMontre.Intermediaire }?.let { " : ${it.phrase}" } ?: ""), IgorColors.ambre)
                    if (f.arret == ArretMontre.Intermediaire) Sous("Le serveur intermédiaire refuse les gros envois : rien n'est perdu, l'envoi reprendra quand il les acceptera.", IgorColors.ambre, 3)
                    if (f.misDeCote > 0) Sous("${f.misDeCote} refusé${if (f.misDeCote > 1) "s" else ""} par le site (gardé${if (f.misDeCote > 1) "s" else ""} sur le téléphone)", IgorColors.sourd)
                    if (!e.liee) Sous(Montre.causeLien()?.let { "Igor Connect ne répond pas : $it." } ?: "Igor Connect ne répond pas : rouvrez-la une fois.", IgorColors.ambre)
                    Bouton("Synchroniser maintenant", a.onSynchroniser, Modifier.padding(top = 10.dp).fillMaxWidth())
                }
            }

            Section("Envoyer à la montre")
            Interrupteur("Messages, SMS, appels", r.messages) { a.onReglages(r.copy(messages = it)) }
            Interrupteur("Agenda (rappels)", r.agenda) { a.onReglages(r.copy(agenda = it)) }
            Interrupteur("Toutes les autres applications", r.autres,
                if (!r.autres && r.applications.isNotEmpty()) "Seulement : ${r.applications.size} choisie${if (r.applications.size > 1) "s" else ""}" else null) { a.onReglages(r.copy(autres = it)) }
            Interrupteur("Réponses rapides (Oui, Non, Plus tard…)", r.reponsesRapides) { a.onReglages(r.copy(reponsesRapides = it)) }

            Section("Igor filtre")
            Interrupteur("La nuit, de ${hm(r.nuitDebut)} à ${hm(r.nuitFin)}", r.filtreNuit, "Rien, sauf les appels et messages des favoris et les alertes d'Igor.") { a.onReglages(r.copy(filtreNuit = it)) }
            // « En séance de sport » viendra quand la montre dira qu'une séance est en cours (le contrat ne le porte pas encore).
            Interrupteur("En voiture", r.filtreVoiture, "Rien : l'autoradio s'en charge.") { a.onReglages(r.copy(filtreVoiture = it)) }

            Section("Sur la montre")
            Interrupteur("Météo", r.meteo, "D'igor-geo, à votre position arrondie (ou à la maison).") { a.onReglages(r.copy(meteo = it)) }
            Interrupteur("Musique", r.musique, "Ce qui joue sur le téléphone ; lecture, pause, suivant et volume depuis la montre.") { a.onReglages(r.copy(musique = it)) }
            Interrupteur("Trouver le téléphone", r.trouverTelephone, "Il sonne fort, même en silencieux, deux minutes au plus.") { a.onReglages(r.copy(trouverTelephone = it)) }
            Interrupteur("Flèches du guidage", r.flechesGuidage, "Le prochain virage d'Explorer, une notification par manœuvre.") { a.onReglages(r.copy(flechesGuidage = it)) }
            Interrupteur("La maison au poignet", r.maisonPoignet, "Une notification « La maison » avec les actions des tuiles choisies.") { a.onReglages(r.copy(maisonPoignet = it)) }
            if (r.maisonPoignet) ChoixTuiles(r, tuilesMaison, a)
            QuestionsAIgor(r, a)
            a.onFonctions?.let { Bouton("Points, alarmes, trouver la montre, agenda, profil", it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()) }
            Interrupteur("Retour à la maison sur le mur", site?.murRetour == true, "Le tracé seul d'une sortie qui finit à la maison, 5 minutes sur la tablette. Aucun chiffre.") {
                a.onSite((site ?: ReglagesSite()).copy(murRetour = it))
            }
            Interrupteur("Le mot du matin à voix haute", site?.motMatinVoix == true, "Igor lit son mot du matin à l'ouverture de Santé, une fois par jour. Éteint par défaut.") {
                a.onSite((site ?: ReglagesSite()).copy(motMatinVoix = it))
            }

            Section("Synchronisation")
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("toutes les", style = txt.copy(fontSize = 15.sp, color = IgorColors.pale))
                ReglagesMontre.SYNCHROS.forEach { m -> Pastille("$m min", m == r.synchroMin) { a.onReglages(r.copy(synchroMin = m)) } }
            }
            Text("Quand la montre est à portée. Les alertes arrivent avec la synchronisation.", style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp))

            Section("Alertes sur le téléphone")
            val s = site ?: ReglagesSite()
            Interrupteur("Pouls au repos hors de vos seuils", r.alertePouls) { a.onReglages(r.copy(alertePouls = it)) }
            if (r.alertePouls) {
                Pas("au-dessus de", "${s.seuilHaut} bpm", { a.onSite(s.copy(seuilHaut = (s.seuilHaut - 5).coerceAtLeast(60))) }, { a.onSite(s.copy(seuilHaut = (s.seuilHaut + 5).coerceAtMost(220))) })
                Pas("en dessous de", "${s.seuilBas} bpm", { a.onSite(s.copy(seuilBas = (s.seuilBas - 5).coerceAtLeast(20))) }, { a.onSite(s.copy(seuilBas = (s.seuilBas + 5).coerceAtMost(80))) })
                Pas("pendant", "${s.minutes} min", { a.onSite(s.copy(minutes = (s.minutes - 5).coerceAtLeast(5))) }, { a.onSite(s.copy(minutes = (s.minutes + 5).coerceAtMost(60))) })
            }
            Interrupteur("Nuit courte", r.alerteNuit) { a.onReglages(r.copy(alerteNuit = it)) }
            Interrupteur("Séance enregistrée", r.alerteSeance) { a.onReglages(r.copy(alerteSeance = it)) }
            Interrupteur("Montre injoignable", r.alerteMontre) { a.onReglages(r.copy(alerteMontre = it)) }
            Interrupteur("La montre vibre aussi", r.vibrer) { a.onReglages(r.copy(vibrer = it)) }
            Text("Igor signale un chiffre hors de vos seuils ; il ne pose jamais de diagnostic.", style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))

            Section("Zones et objectifs")
            Pas("pouls maximum", s.zonesMax?.let { "$it bpm" } ?: "auto", { a.onSite(s.copy(zonesMax = ((s.zonesMax ?: 190) - 1).coerceAtLeast(100))) }, { a.onSite(s.copy(zonesMax = ((s.zonesMax ?: 190) + 1).coerceAtMost(240))) })
            Pas("pas par jour", s.objectifPas?.let(Formats::entier) ?: "aucun", { a.onSite(s.copy(objectifPas = (s.objectifPas ?: 10_000).minus(1_000).takeIf { it >= 1_000 })) }, { a.onSite(s.copy(objectifPas = (s.objectifPas ?: 9_000) + 1_000)) })
            Pas("km par semaine", s.objectifKmSemaine?.let { "${it.toInt()}" } ?: "aucun", { a.onSite(s.copy(objectifKmSemaine = (s.objectifKmSemaine ?: 10.0).minus(5).takeIf { it >= 5 })) }, { a.onSite(s.copy(objectifKmSemaine = (s.objectifKmSemaine ?: 0.0) + 5)) })

            a.onAgps?.let { agps ->
                Section("Données satellites (AGPS)")
                Text("La montre trouve sa position en quelques secondes au lieu de quelques minutes, avec un fichier que vous choisissez.",
                    style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp))
                Bouton("Données satellites (AGPS)", agps, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth())
            }

            a.onImporter?.let { importer ->
                Section("Historique")
                Text("Vos séances, nuits et jours gardés par Gadgetbridge : exportez-les (Gadgetbridge › Réglages › Gestion des données › Exporter), puis choisissez le zip.",
                    style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp))
                Bouton("Importer l'historique de Gadgetbridge", importer, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth())
                a.onToutRenvoyer?.let { ToutRenvoyer(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()) }
            }

            a.onDiagnostic?.let { diagnostic ->
                Section("Premier essai")
                Text("Ce que la montre annonce d'elle-même (protocole, capacités, fichiers), à copier après votre premier essai. Rien de personnel.",
                    style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp))
                Bouton("Diagnostic de la montre", diagnostic, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth())
            }

            Section("Confidentialité")
            Tuile(null, Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()) {
                Text("● Aucune connexion vers Internet depuis la montre", style = txt.copy(fontSize = 14.sp, color = vertSante))
                Text("Igor Connect n'a pas Internet : la montre ne parle qu'à Igor, qui ne relaie aucune de ses demandes et ne contacte jamais Garmin.",
                    style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(6.dp))
                listOf(
                    true to "Données gardées sur le téléphone, puis le site d'Igor (chez vous)",
                    true to "Pas de compte Garmin, pas de Garmin Connect",
                    true to "Heure, notifications et météo : fournies par Igor",
                    false to "Demandes web de la montre : refusées",
                    true to "Données satellites : seulement le fichier que vous choisissez",
                    false to "Envoi des activités chez Garmin : jamais",
                    false to "Mises à jour de la montre : aucune automatiquement",
                    false to "Assistance et détection d'incident : ne marchent pas sans Garmin Connect",
                    false to "Santé vers Home Assistant, le mur ou la mémoire d'Igor : jamais",
                ).forEach { (oui, t) -> Ligne(if (oui) "✓" else "✕", if (oui) vertSante else IgorColors.rouge, t) }
            }

            a.onEffacerTout?.let { BoutonConfirme("Effacer ma santé et mon sport sur le site", "Tout effacer pour de bon ?", it) }
            if (e.nom != null) Bouton("Oublier la montre", a.onOublier, Modifier.padding(horizontal = 16.dp, vertical = 16.dp).fillMaxWidth(), SorteBouton.DANGER)
        }
    }
}

/** Le choix des tuiles de la maison au poignet : [MaisonPoignet.MAX] au plus, dans l'ordre où on les touche. */
@Composable
private fun ChoixTuiles(r: ReglagesMontre, tuiles: List<TuileChoix>, a: ActionsMontre) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
        Text("Jusqu'à ${MaisonPoignet.MAX} tuiles du tableau du téléphone (${r.maisonTuiles.size} choisie${if (r.maisonTuiles.size > 1) "s" else ""}). Jamais l'alarme, une serrure, un portail, un garage, un script ni une scène ; un portail ou une porte se ferme seulement.",
            style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd))
        if (tuiles.isEmpty()) Text("Aucune tuile à choisir : le tableau du téléphone n'est pas lu.", style = txt.copy(fontSize = 13.sp, color = IgorColors.ambre), modifier = Modifier.padding(top = 6.dp))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            tuiles.forEach { t ->
                val oui = t.entite in r.maisonTuiles
                val plein = r.maisonTuiles.size >= MaisonPoignet.MAX
                Pastille(t.nom, oui, if (!oui && plein) IgorColors.sourd else IgorColors.texte) {
                    val l = if (oui) r.maisonTuiles - t.entite else if (plein) r.maisonTuiles else r.maisonTuiles + t.entite
                    a.onReglages(r.copy(maisonTuiles = l))
                }
            }
        }
    }
}

/**
 * Les questions toutes faites de la notification « Igor » ([QuestionsPoignet.MAX] au plus, [QuestionsPoignet.LONGUEUR_MAX]
 * caractères au plus) : modifiées ici, elles ne partent à la montre qu'à « Enregistrer » (pas à chaque lettre).
 */
@Composable
private fun QuestionsAIgor(r: ReglagesMontre, a: ActionsMontre) {
    var brouillon by remember(r.questions) { mutableStateOf(r.questions) }
    val problemes = brouillon.map(QuestionsPoignet::probleme)
    Column(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
        Text("Questions à Igor", style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 8.dp))
        Text("Une notification « Igor » sur la montre : ces questions en réponses rapides (${QuestionsPoignet.MAX} au plus, ${QuestionsPoignet.LONGUEUR_MAX} caractères au plus). « Rentrer » envoie l'itinéraire de la maison ; « Rentrer à vélo » aussi. Aucune question : pas de notification.",
            style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd))
        brouillon.forEachIndexed { i, q ->
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Champ(q, { v -> brouillon = brouillon.toMutableList().also { it[i] = v.take(QuestionsPoignet.LONGUEUR_MAX + 20) } }, "Une question",
                    Modifier.weight(1f), erreur = problemes[i] != null)
                Spacer(Modifier.width(6.dp))
                Pastille("✕", false) { brouillon = brouillon.filterIndexed { k, _ -> k != i } }
            }
            problemes[i]?.let { Text(it, style = txt.copy(fontSize = 12.sp, color = IgorColors.ambre)) }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (brouillon.size < QuestionsPoignet.MAX) Pastille("+ Ajouter", false) { brouillon = brouillon + "" }
            if (brouillon != QuestionsPoignet.DEFAUTS) Pastille("Par défaut", false) { brouillon = QuestionsPoignet.DEFAUTS }
        }
        if (brouillon != r.questions) Bouton("Enregistrer les questions", { a.onReglages(r.copy(questions = QuestionsPoignet.garde(brouillon))) },
            Modifier.padding(top = 10.dp).fillMaxWidth(), SorteBouton.PRINCIPAL, actif = problemes.none { it != null })
    }
}

@Composable
private fun Ligne(signe: String, c: Color, t: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(signe, style = txt.copy(fontSize = 14.sp, color = c), modifier = Modifier.width(20.dp))
        Text(t, style = txt.copy(fontSize = 14.sp))
    }
}
