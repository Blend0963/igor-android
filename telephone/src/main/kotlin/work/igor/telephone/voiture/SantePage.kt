package work.igor.telephone.voiture

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.SiteException
import work.igor.commun.voiture.ClientSante
import work.igor.commun.voiture.ClientTrajets
import work.igor.commun.voiture.DossierGarage
import work.igor.commun.voiture.EtatTendance
import work.igor.commun.voiture.LigneVoiture
import work.igor.commun.voiture.MomentVoiture
import work.igor.commun.voiture.MotsSante
import work.igor.commun.voiture.OptionsDossier
import work.igor.commun.voiture.ReleveTrajet
import work.igor.commun.voiture.SanteVoiture
import work.igor.commun.voiture.Tendance
import work.igor.commun.voiture.Ton
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon
import work.igor.telephone.READING
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.EnteteCoeur
import work.igor.telephone.coeur.Feuille
import work.igor.telephone.coeur.Interrupteur
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.TitreFeuille
import work.igor.telephone.coeur.appelCoeur
import work.igor.telephone.coeur.chiffres
import work.igor.telephone.coeur.txt
import work.igor.telephone.margeBas
import work.igor.telephone.margeHaut
import work.igor.theme.defileSansCouper
import work.igor.theme.fondIgor
import work.igor.theme.verre

/*
 * « Santé de la voiture » (croquis 245, B et C) : ce qui dérive d'un trajet à l'autre, les codes présents, les moments
 * signalés ; puis « Avant contrôle » et « Dossier garage ». Ouverte depuis « Dépenses de route ».
 */

private enum class VueSante { SANTE, CONTROLE, DOSSIER }

/** Un refus du site, en mots courts. */
internal fun Throwable.motVoiture(): String = message?.takeIf { this is SiteException && status > 0 } ?: "Site indisponible"

/** Les relevés du dossier. [derniers] : les trajets relevés, du plus récent. */
internal class RelevesDossier(val derniers: List<String>, val tous: Map<String, ReleveTrajet>, val incomplets: Boolean)

/** Les trois derniers trajets relevés, et ceux où un code est apparu. */
private suspend fun lisReleves(ctx: Context, s: SanteVoiture): RelevesDossier = withContext(Dispatchers.Default) {
    val tous = LinkedHashMap<String, ReleveTrajet>(); var manques = 0
    suspend fun releve(id: String): ReleveTrajet? = tous[id] ?: appelCoeur(ctx) { c -> ClientSante(c.porte()).releve(id) }.onFailure { manques++ }.getOrNull()?.takeIf { it.parts.isNotEmpty() }?.also { tous[id] = it }
    val page = appelCoeur(ctx) { c -> ClientTrajets(c.porte()).page(null, 12) }.onFailure { manques++ }.getOrNull()?.trajets.orEmpty()
    val derniers = ArrayList<String>()
    for (t in page) { if (derniers.size == DossierGarage.TRAJETS || manques >= 2) break; if (releve(t.id) != null) derniers.add(t.id) }
    for (id in DossierGarage.trajetsDesCodes(s)) releve(id)
    RelevesDossier(derniers, tous, manques > 0)
}

@Composable
internal fun SantePage(depart: SanteVoiture, onChange: (SanteVoiture) -> Unit, dossier: Boolean = false, onRetour: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val depuis = if (dossier) VueSante.DOSSIER else VueSante.SANTE
    var vue by rememberSaveable { mutableStateOf(depuis) }
    var dit by remember { mutableStateOf<String?>(null) }
    var options by remember { mutableStateOf(OptionsDossier()) }
    var releves by remember { mutableStateOf<RelevesDossier?>(null) }
    var enCours by remember { mutableStateOf(false) }
    var tableur by remember { mutableStateOf(false) }
    LaunchedEffect(vue) { if (vue == VueSante.DOSSIER && releves?.incomplets != false) { releves = null; releves = lisReleves(ctx.applicationContext, depart) } }
    fun recule() { dit = null; if (tableur) tableur = false else if (vue == depuis) onRetour() else vue = VueSante.SANTE }
    BackHandler { recule() }

    fun partage(sortie: SortieDossier) {
        val r = releves ?: return
        tableur = false; enCours = true; dit = null
        scope.launch {
            val d = withContext(Dispatchers.Default) { DossierGarage.prepare(depart, r.derniers, r.tous, options, System.currentTimeMillis(), zone) }
            dit = PartageDossier.partage(ctx, d, sortie); enCours = false
        }
    }
    Box(Modifier.fillMaxSize().fondIgor()) {
        Column(Modifier.fillMaxSize().margeHaut().margeBas().widthIn(max = READING).align(Alignment.TopCenter)) {
            when (vue) {
                VueSante.SANTE -> VueSanteVoiture(depart, dit, System.currentTimeMillis(), zone, ::recule, { dit = null; vue = VueSante.CONTROLE }, { dit = null; vue = VueSante.DOSSIER }) { m ->
                    scope.launch {
                        appelCoeur(ctx) { c -> ClientSante(c.porte()).effaceMoment(m.id) }.fold({ dit = null; onChange(depart.copy(moments = depart.moments.filterNot { it.id == m.id })) }, { dit = it.motVoiture() })
                    }
                }
                VueSante.CONTROLE -> VueAvantControle(depart, System.currentTimeMillis(), zone, ::recule)
                VueSante.DOSSIER -> VueDossier(
                    depart, releves?.derniers?.size, options, { options = it }, System.currentTimeMillis(), zone,
                    dit ?: if (releves?.incomplets == true) "Relevés incomplets : site indisponible" else null, releves != null && !enCours, ::recule, { tableur = true }, { partage(SortieDossier.PDF) },
                )
            }
        }
        if (tableur) Feuille({ tableur = false }) {
            TitreFeuille("Mesures", "Un fichier à partager")
            Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
                Bouton("Excel", { partage(SortieDossier.EXCEL) }, Modifier.weight(1f), picto = "mdi:tableur")
                // Le CSV n'est qu'une table de mesures : sans trajet, il serait vide.
                Bouton("CSV", { partage(SortieDossier.CSV) }, Modifier.weight(1f), actif = releves?.let { it.derniers.isNotEmpty() && options.courbes || it.tous.isNotEmpty() && options.codes } == true)
            }
        }
    }
}

@Composable
private fun Page(titre: String, sous: String, retour: String, onRetour: () -> Unit, contenu: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    EnteteCoeur(titre, onRetour, retour)
    Column(Modifier.fillMaxSize().defileSansCouper().padding(horizontal = 16.dp).padding(bottom = 28.dp), Arrangement.spacedBy(14.dp)) {
        if (sous.isNotEmpty()) Text(sous, style = txt.copy(fontSize = 16.sp, color = IgorColors.pale), modifier = Modifier.padding(horizontal = 4.dp))
        contenu()
    }
}

@Composable
private fun Avis(t: String?) { t?.let { Text(it, style = txt.copy(fontSize = 14.sp, color = IgorColors.ambre), modifier = Modifier.padding(horizontal = 6.dp)) } }

/** L'entrée, sous le mois de « Dépenses de route ». */
@Composable
internal fun LigneSante(s: SanteVoiture, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val t = MotsSante.tete(s)
    Row(modifier.fillMaxWidth().verre(22.dp).clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        MdiIcon("mdi:moteur", teinte(t.ton), 24.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text("Santé de la voiture", style = txt.copy(fontSize = 18.sp)); Text(t.nom, style = sousVoiture) }
        MdiIcon("mdi:chevron-right", IgorColors.sourd, 18.dp)
    }
}

@Composable
internal fun VueSanteVoiture(s: SanteVoiture, dit: String?, maintenant: Long, zone: ZoneId, onRetour: () -> Unit, onControle: () -> Unit, onDossier: () -> Unit, onEfface: (MomentVoiture) -> Unit) =
    Page("Santé de la voiture", MotsSante.etendue(s, zone), "Dépenses", onRetour) {
        val tete = MotsSante.tete(s)
        Row(Modifier.fillMaxWidth().verre(26.dp).padding(horizontal = 22.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            MdiIcon(iconeVoiture(tete.cle), teinte(tete.ton), 34.dp)
            Column(Modifier.weight(1f).padding(start = 18.dp)) {
                Text(tete.nom, style = txt.copy(fontSize = 21.sp, fontWeight = FontWeight.Light))
                if (tete.detail.isNotEmpty()) Text(tete.detail, style = sousVoiture, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Avis(dit)
        s.diag?.codes?.takeIf { it.isNotEmpty() }?.let { l ->
            Column(Modifier.fillMaxWidth().verre(24.dp).padding(horizontal = 18.dp, vertical = 8.dp)) {
                for (c in l) LigneDeVoiture(LigneVoiture("alerte", c.code, listOfNotNull(c.description.ifEmpty { null }, s.codes.firstOrNull { it.vu.code == c.code }?.let { "vu le ${MotsSante.quand(it.vu.a, maintenant, zone)}" }).joinToString("\n"), if (c.attente) "en attente" else "enregistré", Ton.ATTENTION))
            }
        }
        for (t in s.tendances) CarteTendance(t, maintenant, zone)
        if (s.moments.isNotEmpty()) CarteMoments(s.moments, maintenant, zone, onEfface)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Bouton("Avant contrôle", onControle, Modifier.weight(1f), picto = "mdi:check")
            Bouton("Dossier garage", onDossier, Modifier.weight(1f), SorteBouton.PRINCIPAL, picto = "mdi:pdf")
        }
    }

@Composable
private fun CarteTendance(t: Tendance, maintenant: Long, zone: ZoneId) {
    val s = MotsSante.sujet(t.cle)
    val k = teinte(when (t.etat) { EtatTendance.SURVEILLER -> Ton.ATTENTION; EtatTendance.STABLE -> Ton.BON; EtatTendance.PEU -> Ton.NEUTRE })
    Row(Modifier.fillMaxWidth().verre(24.dp).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        MdiIcon(iconeVoiture(t.cle), k, 24.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(s.nom, style = txt.copy(fontSize = 17.sp, lineHeight = 21.sp))
            Text(MotsSante.ecart(t, maintenant, zone), style = sousVoiture.copy(color = if (t.etat == EtatTendance.SURVEILLER) k else IgorColors.pale), modifier = Modifier.padding(top = 2.dp))
        }
        PetiteCourbe(t.valeurs, s.etendue, k)
        Text(MotsSante.mesure(t.valeurs.last().v, s.unite, s.decimales), style = chiffres.copy(fontSize = 19.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End), maxLines = 1, modifier = Modifier.widthIn(min = 84.dp))
    }
}

@Composable
private fun CarteMoments(l: List<MomentVoiture>, maintenant: Long, zone: ZoneId, onEfface: (MomentVoiture) -> Unit) {
    var confirme by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().verre(24.dp).padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
        Text("Moments notés", style = sousVoiture)
        for (m in l) Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text("« ${m.texte} »", style = txt.copy(fontSize = 16.sp)); Text(MotsSante.quand(m.a, maintenant, zone), style = sousVoiture)
            }
            if (confirme == m.id) Bouton("Effacer", { confirme = null; onEfface(m) }, Modifier.padding(start = 10.dp, end = 8.dp), SorteBouton.DANGER)
            else Box(Modifier.size(48.dp).semantics { contentDescription = "Effacer ce moment" }.clickable(role = Role.Button) { confirme = m.id }, Alignment.Center) { MdiIcon("mdi:corbeille", IgorColors.pale, 22.dp) }
        }
    }
}

@Composable
internal fun VueAvantControle(s: SanteVoiture, maintenant: Long, zone: ZoneId, onRetour: () -> Unit) =
    Page("Avant contrôle", s.diag?.let { "Lecture du ${MotsSante.quand(it.a, maintenant, zone)}" } ?: "Aucune lecture de la voiture", "Santé", onRetour) {
        val l = MotsSante.avantControle(s, zone)
        if (l.isNotEmpty()) Column(Modifier.fillMaxWidth().verre(28.dp).padding(horizontal = 20.dp, vertical = 12.dp)) { l.forEach { LigneDeVoiture(it) } }
        Text(MotsSante.HORS_DE_VUE, style = sousVoiture, modifier = Modifier.padding(horizontal = 6.dp))
    }

/** [traces] : combien de trajets ont leurs courbes ; null : la lecture est en cours. Une option sans contenu n'est pas montrée. */
@Composable
internal fun VueDossier(
    s: SanteVoiture, traces: Int?, o: OptionsDossier, onOptions: (OptionsDossier) -> Unit, maintenant: Long, zone: ZoneId, dit: String?, pret: Boolean,
    onRetour: () -> Unit, onTableur: () -> Unit, onPdf: () -> Unit,
) = Page("Dossier garage", MotsSante.vehicule(s), "Santé", onRetour) {
    Column(Modifier.fillMaxWidth().verre(28.dp).padding(horizontal = 20.dp, vertical = 8.dp)) {
        val presents = s.diag?.codes.orEmpty(); val attente = presents.count { it.attente }; val enregistres = presents.size - attente
        val codes = listOfNotNull(if (enregistres > 0) "$enregistres enregistré${if (enregistres > 1) "s" else ""}" else null, if (attente > 0) "$attente en attente" else null,
            if (presents.isEmpty()) if (s.codes.isEmpty()) "aucun code" else "${s.codes.distinctBy { it.vu.code }.size} déjà vu${if (s.codes.distinctBy { it.vu.code }.size > 1) "s" else ""}" else null, if (s.codes.isEmpty()) null else "avec les mesures du moment")
        if (s.diag != null || s.codes.isNotEmpty()) Option("Codes défaut", codes.joinToString(" · "), o.codes, premiere = true) { onOptions(o.copy(codes = it)) }
        // Tous, pas seulement le premier : ces mots partent tels quels chez le garagiste.
        if (s.moments.isNotEmpty()) Option("Moments notés", s.moments.joinToString("\n") { m -> "« ${m.texte} », ${MotsSante.jour(m.a, maintenant, zone)}" }, o.moments) { onOptions(o.copy(moments = it)) }
        if (traces != 0) Option("Courbes", if (traces == null) "lecture des relevés" else if (traces == 1) "dernier trajet" else "$traces derniers trajets", o.courbes) { onOptions(o.copy(courbes = it)) }
        if (s.tendances.isNotEmpty()) Option("Santé de la voiture", MotsSante.periode(s, zone).orEmpty(), o.sante) { onOptions(o.copy(sante = it)) }
        if (s.echeances.isNotEmpty()) Option("Entretiens", s.echeances.joinToString(", ") { it.nom.lowercase(java.util.Locale.FRENCH) }, o.entretiens) { onOptions(o.copy(entretiens = it)) }
        if (s.serie != null) Option("Numéro de série", "", o.serie) { onOptions(o.copy(serie = it)) }
    }
    Text(if (o.moments && s.moments.isNotEmpty()) "Sans adresse ni position · moments notés repris mot pour mot" else "Sans adresse, position ni nom", style = sousVoiture, modifier = Modifier.padding(horizontal = 6.dp))
    Avis(dit)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Bouton("Excel ou CSV", onTableur, Modifier.weight(1f), actif = pret, picto = "mdi:tableur")
        Bouton("Partager le PDF", onPdf, Modifier.weight(1f), SorteBouton.PRINCIPAL, actif = pret, picto = "mdi:partage")
    }
}

@Composable
private fun Option(nom: String, detail: String, oui: Boolean, premiere: Boolean = false, onChange: (Boolean) -> Unit) = Column {
    if (!premiere) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
    Row(Modifier.fillMaxWidth().toggleable(oui, role = Role.Switch, onValueChange = onChange).heightIn(min = 60.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(nom, style = txt.copy(fontSize = 17.sp))
            if (detail.isNotEmpty()) Text(detail, style = sousVoiture, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Interrupteur(oui)
    }
}
