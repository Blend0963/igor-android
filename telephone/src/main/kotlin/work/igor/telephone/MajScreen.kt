package work.igor.telephone

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.ClientMaj
import work.igor.commun.EtatEtape
import work.igor.commun.LanceIgor
import work.igor.commun.LanceMaison
import work.igor.commun.LockMode
import work.igor.commun.MajIgor
import work.igor.commun.MajLigneJournal
import work.igor.commun.MajMaison
import work.igor.commun.MajMaisonVue
import work.igor.commun.MajRegles
import work.igor.commun.MajTout
import work.igor.commun.PretIgor
import work.igor.commun.PretMaison
import work.igor.commun.SiteException
import work.igor.commun.SuiviIgor
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

/*
 * « Mises à jour » (téléphone administrateur seulement ; plan 7, § 1.3, lot A6 ; croquis 66) : Igor, l'application,
 * Home Assistant. Tout passe par le site d'Igor (ClientMaj, sur la porte signée), jamais par Home Assistant.
 *
 * Garde-fous, comme ReglagesScreen.kt :
 * - sans verrou de l'application, l'écran ne montre rien et l'exige ;
 * - rien ne se lance d'un seul geste : « préparer » demande au site ce qui serait installé, la feuille montre
 *   exactement ce qu'il a rendu, puis le verrou est REDEMANDÉ, et seulement alors le jeton part (« lancer »,
 *   « installer ») ; le jeton ne vit que le temps de la feuille et du verrou, et n'est jamais montré ni journalisé ;
 * - l'APK : une annonce et l'ouverture de la page de la publication, jamais d'installation par l'application ;
 * - les notes de version sont du texte, jamais rendues autrement.
 *
 * La logique est dans [MajUi] (pure, essayée par MajStateTest) ; [MajView] dessine un état (captures MajShots) ;
 * [MajPage] fait les appels, le verrou et les relectures (3 s pour Igor, 5 s pour la maison).
 */

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)
/** Le vert du croquis 66 (« fait », « à jour ») ; l'œil reste le seul rouge. */
private val Vert = Color(0xFF5CC28F)

/** Ce qui attend le verrou : le jeton de confirmation, jamais montré. */
sealed interface MajGeste {
    class LanceIgor(val jeton: String, val de: String, val vers: String) : MajGeste {
        override fun toString() = "LanceIgor($de → $vers, jeton masqué)"
    }
    class InstalleMaison(val jeton: String, val sauvegarde: Boolean, val ids: List<String>) : MajGeste {
        override fun toString() = "InstalleMaison($ids, sauvegarde=$sauvegarde, jeton masqué)"
    }
}

/** Ce que l'écran demande à [MajPage] après un geste. */
sealed interface MajDemande {
    /** Relire l'écran entier (et la liste de la maison). */
    data object Relit : MajDemande
    data object RelitMaison : MajDemande
    data object PrepareIgor : MajDemande
    data class PrepareMaison(val ids: List<String>) : MajDemande
    data class Notes(val id: String) : MajDemande
    /** Ouvrir la page de téléchargement de l'APK dans le navigateur. */
    data class Ouvre(val lien: String) : MajDemande
    /** Redemander le verrou, puis faire [geste]. */
    class Verrou(val geste: MajGeste) : MajDemande
}

/** La mise à jour d'Igor que l'écran suit. [lanceeA] : à l'horloge du téléphone depuis son démarrage. */
data class MajSuivi(val id: String, val de: String?, val vers: String?, val lanceeA: Long, val etat: SuiviIgor)

/** Les notes d'une mise à jour ; [texte] null : lecture en cours. */
data class MajNotes(val id: String, val nom: String, val texte: String?)

enum class MajEcran { Ensemble, Maison }

/** Ce que l'écran montre (lu par [MajView] ; tel quel dans les captures et les essais). */
data class MajUi(
    /** Un verrou est réglé (code ou empreinte) : sinon rien d'autre n'est montré. */
    val lockSet: Boolean,
    /** La version de l'application sur ce téléphone. */
    val surCeTelephone: String? = null,
    val ecran: MajEcran = MajEcran.Ensemble,
    val tout: MajTout? = null,
    /** La lecture n'a pas marché (site trop ancien, hors ligne…). */
    val probleme: String? = null,
    /** Une phrase après un geste (fait, ou refusé). */
    val dit: String? = null,
    val occupe: Boolean = false,
    val journalOuvert: Boolean = false,
    /** Le mot du dernier refus de « préparer » qui change la carte d'Igor : `intervention` ou `service absent`. */
    val refusIgor: String? = null,
    /** La feuille « Mettre à jour Igor ? » : exactement ce que le site a rendu. */
    val pretIgor: PretIgor? = null,
    val suivi: MajSuivi? = null,
    val maison: MajMaisonVue? = null,
    val problemeMaison: String? = null,
    /** L'interrupteur « Sauvegarde avant d'installer ». */
    val sauvegarde: Boolean = true,
    /** La feuille « Installer … ? » : exactement les lignes que le site a rendues, dans son ordre. */
    val pretMaison: PretMaison? = null,
    /** La feuille vient de « Tout installer » (elle dit pourquoi le cœur et le système n'y sont pas). */
    val toutDemande: Boolean = false,
    val notes: MajNotes? = null,
    /** Le dernier lancement dans la maison, à l'horloge du téléphone : la liste est relue un moment après. */
    val maisonLanceeA: Long? = null,
) {
    private val igor get() = tout?.igor

    /** Une mise à jour d'Igor est en route (vue par cet écran ou par le site). */
    val igorEnCours: Boolean get() = suivi?.etat?.fini == false || (suivi == null && MajRegles.enCours(igor))

    /** Ce que « Tout installer » demanderait : sans le cœur ni le système. */
    val toutInstaller: List<String> get() = MajRegles.toutInstaller(maison?.lignes.orEmpty())

    /** Il faut relire l'état d'Igor toutes les 3 s. */
    val suitIgor: Boolean get() = suivi?.etat?.fini == false

    /** Il faut relire la maison toutes les 5 s : une installation est en cours, ou vient d'être lancée. */
    fun suitMaison(horloge: Long): Boolean =
        maison?.lignes?.any { it.enCours } == true || (maisonLanceeA != null && horloge - maisonLanceeA < APRES_LANCEMENT_MS)

    private fun nom(id: String) = maison?.lignes?.firstOrNull { it.id == id }?.nom ?: pretMaison?.lignes?.firstOrNull { it.id == id }?.nom ?: id

    // ── Les lectures ───────────────────────────────────────────────────────────

    /** L'écran entier est lu. Une mise à jour d'Igor déjà en route (lancée d'ailleurs) est suivie aussi. */
    fun lu(t: MajTout, horloge: Long): MajUi {
        val e = t.igor.etat
        val suit = if (suivi == null && e != null && MajRegles.enCours(t.igor))
            MajSuivi(e.id, e.de, e.vers, horloge, MajRegles.suivi(t.igor, e.id, 0, e.vers, 0, t.a))
        else suivi
        return copy(tout = t, probleme = null, suivi = suit)
    }

    fun illisible(pourquoi: String) = copy(probleme = pourquoi, occupe = false)

    fun maisonLue(v: MajMaisonVue) = copy(maison = v, problemeMaison = null)

    fun maisonIllisible(pourquoi: String) = copy(problemeMaison = pourquoi)

    /** « Vérifier » : on relit tout, les anciens messages s'effacent. */
    fun verifie(): Pair<MajUi, MajDemande?> = if (!lockSet) this to null else copy(dit = null, refusIgor = null) to MajDemande.Relit

    fun basculeJournal() = copy(journalOuvert = !journalOuvert)

    // ── Igor ───────────────────────────────────────────────────────────────────

    /** « Mettre à jour Igor » : rien ne part encore, on demande au site ce qui serait installé. */
    fun demandeIgor(): Pair<MajUi, MajDemande?> {
        val i = igor
        return when {
            !lockSet || occupe || i == null -> this to null
            igorEnCours -> copy(dit = MajRegles.refus(409, "en cours")) to null
            i.service == "absent" -> copy(refusIgor = "service absent") to null
            i.service == "ancien" -> copy(refusIgor = "intervention") to null
            i.disponible == null -> copy(dit = "La version publiée d'Igor n'est pas connue : touchez « Vérifier ».") to null
            !MajRegles.plusRecente(i.disponible, i.installee) && i.installee != null -> copy(dit = MajRegles.refus(409, "à jour")) to null
            else -> copy(occupe = true, dit = null, refusIgor = null) to MajDemande.PrepareIgor
        }
    }

    /** Le site a dit ce qui serait installé : la feuille le montre tel quel. */
    fun igorPret(p: PretIgor): MajUi =
        if (!MajRegles.plusRecente(p.vers, p.de)) copy(occupe = false, dit = "Le site propose ${p.vers}, qui n'est pas plus récente que ${p.de} : rien n'est lancé.")
        else copy(occupe = false, pretIgor = p, dit = null)

    /** « Mettre à jour maintenant » : la feuille se ferme, le jeton part vers le verrou, puis le site. */
    fun confirmeIgor(): Pair<MajUi, MajDemande?> {
        val p = pretIgor ?: return this to null
        return copy(pretIgor = null, occupe = true) to MajDemande.Verrou(MajGeste.LanceIgor(p.jeton, p.de, p.vers))
    }

    /** Le site a déposé la demande : on suit son identifiant. */
    fun igorLance(l: LanceIgor, geste: MajGeste.LanceIgor, horloge: Long): MajUi = copy(
        occupe = false, refusIgor = null,
        dit = if (l.vers != geste.vers) "Le site a lancé ${l.vers}, et non ${geste.vers}." else null,
        suivi = MajSuivi(l.id, geste.de, l.vers, horloge, SuiviIgor.Demandee),
    )

    /**
     * Une relecture de l'état pendant la mise à jour. [vu] null : le site ne répond pas depuis [sansReponseMs]
     * (attendu pendant le redémarrage). [maintenant] : l'heure du site, si on la connaît.
     */
    fun suit(vu: MajIgor?, sansReponseMs: Long, horloge: Long, maintenant: Long? = null): MajUi {
        val s = suivi ?: return this
        if (s.etat.fini) return this
        val etat = MajRegles.suivi(vu, s.id, sansReponseMs, s.vers, horloge - s.lanceeA, maintenant)
        return copy(suivi = s.copy(etat = etat), tout = if (vu != null) tout?.copy(igor = vu, a = maintenant ?: tout.a) else tout)
    }

    /** Le site refuse de laisser suivre (appareil plus reconnu, plus administrateur) : on cesse de relire, et on le dit. */
    fun suiviRefuse(pourquoi: String) = copy(suivi = null, dit = pourquoi)

    /** « Fermer » un compte rendu fini : on relit tout. */
    fun fermeSuivi(): Pair<MajUi, MajDemande?> =
        if (suivi?.etat?.fini == true) copy(suivi = null) to MajDemande.Relit else this to null

    // ── L'application ──────────────────────────────────────────────────────────

    /** Un nouvel APK est annoncé (la version du téléphone est plus ancienne, ou n'est pas une version publiée). */
    val apkNouveau: Boolean get() {
        val a = tout?.application ?: return false
        return surCeTelephone == null || !work.igor.commun.MajMots.VERSION.matches(surCeTelephone) || MajRegles.plusRecente(a.disponible, surCeTelephone)
    }

    /** « Télécharger » : la page de la publication s'ouvre dans le navigateur ; rien ne s'installe d'ici. */
    fun telecharge(): Pair<MajUi, MajDemande?> = this to tout?.application?.lien?.takeIf { lockSet && apkNouveau }?.let(MajDemande::Ouvre)

    // ── Home Assistant ─────────────────────────────────────────────────────────

    fun ouvreMaison(): Pair<MajUi, MajDemande?> =
        if (!lockSet) this to null else copy(ecran = MajEcran.Maison, dit = null) to MajDemande.RelitMaison

    fun basculeSauvegarde() = copy(sauvegarde = !sauvegarde)

    /** « Installer » sur une ligne : on demande au site ce qui serait installé. */
    fun demandeUne(id: String): Pair<MajUi, MajDemande?> {
        val l = maison?.lignes?.firstOrNull { it.id == id }
        return when {
            !lockSet || occupe || l == null -> this to null
            l.enCours -> copy(dit = "${l.nom} : ${MajRegles.raison("en cours")}.") to null
            !l.installable -> copy(dit = "${l.nom} : ${MajRegles.raison("non installable")}.") to null
            else -> copy(occupe = true, dit = null, toutDemande = false) to MajDemande.PrepareMaison(listOf(id))
        }
    }

    /** « Tout installer » : tout ce qui s'installe, sauf le cœur et le système. */
    fun demandeTout(): Pair<MajUi, MajDemande?> {
        val ids = toutInstaller
        return when {
            !lockSet || occupe || maison == null -> this to null
            ids.isEmpty() -> copy(dit = "Rien à installer d'un coup : le cœur et le système s'installent un par un, avec leur bouton.") to null
            else -> copy(occupe = true, dit = null, toutDemande = true) to MajDemande.PrepareMaison(ids)
        }
    }

    fun maisonPrete(p: PretMaison) = copy(occupe = false, pretMaison = p, dit = null)

    /** La sauvegarde sera-t-elle demandée ? Seulement si l'interrupteur est mis et qu'une ligne au moins la propose. */
    val sauvegardeDemandee: Boolean get() = sauvegarde && pretMaison?.lignes?.any { it.sauvegarde } == true

    /** Ce que la feuille dit de la sauvegarde. */
    val sauvegardeDite: String get() {
        val lignes = pretMaison?.lignes.orEmpty()
        val n = lignes.count { it.sauvegarde }
        return when {
            n == 0 -> if (lignes.size == 1) "Cette mise à jour ne propose pas de sauvegarde" else if (lignes.size == 2) "Aucune des deux ne propose de sauvegarde" else "Aucune ne propose de sauvegarde"
            !sauvegarde -> "Sans sauvegarde : l'interrupteur est coupé"
            n == lignes.size -> "Sauvegarde faite avant d'installer"
            else -> "Sauvegarde avant d'installer pour $n sur ${lignes.size} (celles qui la proposent)"
        }
    }

    /** « Installer » : la feuille se ferme, le jeton part vers le verrou, puis le site. */
    fun confirmeMaison(): Pair<MajUi, MajDemande?> {
        val p = pretMaison ?: return this to null
        return copy(pretMaison = null, occupe = true) to MajDemande.Verrou(MajGeste.InstalleMaison(p.jeton, sauvegardeDemandee, p.lignes.map { it.id }))
    }

    /** Le site a lancé les installations (il n'attend pas leur fin) : on dit ce qui est parti et ce qui ne l'est pas. */
    fun maisonLancee(l: LanceMaison, horloge: Long): MajUi {
        val n = l.lancees.size
        val parties = when (n) {
            0 -> "Rien n'a été lancé."
            1 -> "${nom(l.lancees[0])} : installation lancée."
            else -> "$n installations lancées, l'une après l'autre."
        }
        val refus = l.refusees.joinToString("") { " ${nom(it.id)} : ${MajRegles.raison(it.raison)}." }
        return copy(occupe = false, dit = parties + refus, maisonLanceeA = if (n > 0) horloge else maisonLanceeA)
    }

    fun demandeNotes(id: String): Pair<MajUi, MajDemande?> {
        val l = maison?.lignes?.firstOrNull { it.id == id && it.notes } ?: return this to null
        return if (!lockSet) this to null else copy(notes = MajNotes(l.id, l.nom, null)) to MajDemande.Notes(l.id)
    }

    /** Les notes arrivent : gardées seulement si ce sont celles de la feuille ouverte. */
    fun notesLues(id: String, texte: String) = if (notes?.id == id) copy(notes = notes.copy(texte = texte.ifBlank { "Pas de notes pour cette version." })) else this

    fun notesIllisibles(id: String, pourquoi: String) = if (notes?.id == id) copy(notes = null, dit = pourquoi) else this

    // ── Les refus et les abandons ──────────────────────────────────────────────

    /** Le site a refusé (« préparer », « lancer », « installer ») : rien n'est parti. [mot] : son mot fermé. */
    fun refuse(pourquoi: String, mot: String? = null) = copy(
        occupe = false, pretIgor = null, pretMaison = null, toutDemande = false,
        dit = if (mot in CARTES) null else pourquoi, refusIgor = mot?.takeIf { it in CARTES } ?: refusIgor,
    )

    /** Le verrou n'a pas été ouvert : rien n'est parti, rien n'est gardé. */
    fun verrouRefuse(pourquoi: String? = null) = copy(occupe = false, dit = pourquoi ?: RIEN)

    /** Le verrou a été retiré entre-temps. */
    fun sansVerrou() = copy(lockSet = false, occupe = false, pretIgor = null, pretMaison = null, notes = null)

    /** « Annuler » sur une feuille. */
    fun annule() = copy(pretIgor = null, pretMaison = null, toutDemande = false, notes = null, dit = if (pretIgor != null || pretMaison != null) RIEN else dit)

    /** Le jeton de la feuille a vécu ses deux minutes. */
    fun expire() = if (pretIgor == null && pretMaison == null) this
    else copy(pretIgor = null, pretMaison = null, toutDemande = false, dit = "La confirmation a expiré (deux minutes) : rien n'a été lancé. Recommencez.")

    /** « Retour » : ferme la feuille, puis revient à la vue d'ensemble ; true : on quitte l'écran. */
    fun retour(): Pair<MajUi, Boolean> = when {
        pretIgor != null || pretMaison != null || notes != null -> annule() to false
        ecran == MajEcran.Maison -> copy(ecran = MajEcran.Ensemble, dit = null) to false
        else -> this to true
    }

    companion object {
        const val RIEN = "Rien n'a été lancé."
        /** Après un lancement dans la maison, la liste est relue pendant ce temps (une installation met un moment à s'annoncer). */
        const val APRES_LANCEMENT_MS = 90_000L
        /** Les refus qui ne sont pas un message mais une carte (croquis 66, écran 7). */
        val CARTES = setOf("intervention", "service absent")
    }
}

/** Les heures, en mots. */
object MajTemps {
    private val MOIS = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")

    /** « à l'instant », « il y a 4 min », « il y a 3 h », « il y a 2 j ». */
    fun ilYA(quand: Long, maintenant: Long): String {
        val min = (maintenant - quand) / 60_000
        return when {
            min < 1 -> "à l'instant"
            min < 60 -> "il y a $min min"
            min < 48 * 60 -> "il y a ${min / 60} h"
            else -> "il y a ${min / (24 * 60)} j"
        }
    }

    /** « aujourd'hui 21:56 », « hier 21:40 », « 2 déc. 23:05 ». */
    fun jour(quand: Long, maintenant: Long, zone: ZoneId): String {
        val q = Instant.ofEpochMilli(quand).atZone(zone)
        val m = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val heure = "%d:%02d".format(q.hour, q.minute)
        return when (q.toLocalDate()) {
            m -> "aujourd'hui $heure"
            m.minusDays(1) -> "hier $heure"
            else -> "${q.dayOfMonth} ${MOIS[q.monthValue - 1]}${if (q.year != m.year) " ${q.year}" else ""} $heure"
        }
    }

    /** « dans 9 min », ou null si le délai entre deux mises à jour est passé. */
    fun attente(dernier: Long, maintenant: Long): String? {
        val reste = MajRegles.ENTRE_DEUX_MS - (maintenant - dernier)
        return if (reste <= 0 || reste > MajRegles.ENTRE_DEUX_MS) null else "dans ${(reste + 59_999) / 60_000} min"
    }

    fun genre(g: String): String = when (g) {
        "coeur" -> "cœur"
        "systeme" -> "système"
        "superviseur" -> "superviseur"
        "module" -> "module"
        "integration" -> "intégration"
        "appareil" -> "micrologiciel"
        else -> "autre"
    }
}

class MajActions(
    val onBack: () -> Unit = {},
    val onChooseLock: () -> Unit = {},
    val onVerifie: () -> Unit = {},
    val onJournal: () -> Unit = {},
    val onIgor: () -> Unit = {},
    val onConfirmeIgor: () -> Unit = {},
    val onFermeSuivi: () -> Unit = {},
    val onTelecharge: () -> Unit = {},
    val onMaison: () -> Unit = {},
    val onSauvegarde: () -> Unit = {},
    val onInstalle: (String) -> Unit = {},
    val onTout: () -> Unit = {},
    val onConfirmeMaison: () -> Unit = {},
    val onNotes: (String) -> Unit = {},
    val onAnnule: () -> Unit = {},
)

@Composable
fun MajView(ui: MajUi, actions: MajActions, zone: ZoneId = ZoneId.systemDefault()) {
    Box(Modifier.fillMaxSize().background(IgorColors.fond)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp)) {
                Text(if (ui.ecran == MajEcran.Maison && ui.lockSet) "‹  Home Assistant" else "‹  Mises à jour", style = style.copy(fontSize = 20.sp),
                    modifier = Modifier.clickable(role = Role.Button, onClick = actions.onBack).padding(vertical = 8.dp, horizontal = 2.dp))
                when {
                    !ui.lockSet -> SansVerrou(actions)
                    ui.ecran == MajEcran.Maison -> Maison(ui, actions)
                    else -> Ensemble(ui, actions, zone)
                }
                Spacer(Modifier.height(18.dp))
            }
        }
        if (ui.lockSet && (ui.pretIgor != null || ui.pretMaison != null || ui.notes != null)) {
            // Le voile : toucher à côté annule.
            Box(Modifier.fillMaxSize().background(Color(0xB80C0B0A)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = actions.onAnnule))
            Feuille {
                when {
                    ui.pretIgor != null -> FeuilleIgor(ui.pretIgor, actions)
                    ui.pretMaison != null -> FeuilleMaison(ui, ui.pretMaison, actions)
                    ui.notes != null -> FeuilleNotes(ui.notes, actions)
                }
            }
        }
    }
}

@Composable
private fun SansVerrou(actions: MajActions) {
    Carte {
        Text("Les mises à jour demandent le verrou de l'application (code ou empreinte), redemandé à chaque lancement : un téléphone perdu ne doit pas pouvoir redémarrer Igor ni la maison.",
            style = style.copy(color = IgorColors.pale, fontSize = 15.sp, lineHeight = 20.sp))
        Row(Modifier.padding(top = 11.dp)) { Bouton("Choisir un verrou", actions.onChooseLock, clair = true) }
    }
}

// ── La vue d'ensemble ──────────────────────────────────────────────────────────

@Composable
private fun Ensemble(ui: MajUi, actions: MajActions, zone: ZoneId) {
    ui.dit?.let { Dit(it) }
    ui.probleme?.let { Dit(it) }
    val t = ui.tout
    if (t == null) {
        if (ui.probleme == null) Text("Lecture…", style = style.copy(color = IgorColors.sourd, fontSize = 14.sp), modifier = Modifier.padding(top = 16.dp, start = 2.dp))
        else Row(Modifier.padding(top = 8.dp)) { Bouton("Réessayer", actions.onVerifie) }
        return
    }
    CarteIgor(ui, t, actions, zone)
    if (ui.journalOuvert && ui.suivi == null) Journal(t.igor.journal, t.a, zone)

    Section("Application")
    val a = t.application
    Carte {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("L'application", style = style.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
            if (a != null && ui.apkNouveau) Puce(a.disponible, ambre = true)
        }
        val ici = ui.surCeTelephone?.let { "Sur ce téléphone : $it. " } ?: ""
        when {
            a == null -> Petit("${ici}La dernière publication n'est pas connue pour l'instant.")
            !ui.apkNouveau -> PointVert("${ici}À jour.")
            else -> {
                Petit("${ici}Le nouvel APK est publié ; il se télécharge puis s'installe à la main.")
                if (a.lien != null) Row(Modifier.padding(top = 11.dp)) { Bouton("Télécharger", actions.onTelecharge) }
                else Petit("Le lien de téléchargement n'a pas pu être vérifié : ouvrez la page des publications de l'application.")
            }
        }
    }

    val m = t.maison
    val lignes = ui.maison?.lignes
    Section("Home Assistant", when {
        !m.joignable -> null
        m.disponibles + m.enCours == 0 -> null
        else -> listOfNotNull("${m.disponibles} ${if (m.disponibles > 1) "disponibles" else "disponible"}".takeIf { m.disponibles > 0 }, "${m.enCours} en cours".takeIf { m.enCours > 0 }).joinToString(" · ")
    })
    when {
        ui.igorEnCours -> Carte { Petit("Les mises à jour de la maison attendent qu'Igor soit revenu.", haut = 0) }
        !m.joignable -> Carte { Petit("Home Assistant ne répond pas : ses mises à jour ne peuvent pas être lues.", haut = 0) }
        m.disponibles + m.enCours == 0 -> Carte { PointVert("Tout est à jour" + (ui.maison?.let { " · ${it.aJour} ${if (it.aJour > 1) "éléments suivis" else "élément suivi"}" } ?: ""), haut = 0) }
        else -> Column(Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IgorColors.carte).padding(horizontal = 14.dp, vertical = 6.dp)) {
            lignes?.take(4)?.forEach { l ->
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(l.nom, style = style.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(if (l.enCours) "en cours" else l.nouvelle ?: "", style = style.copy(fontSize = 15.sp, color = IgorColors.pale), maxLines = 1, modifier = Modifier.padding(start = 10.dp))
                }
                Trait()
            }
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = actions.onMaison).padding(vertical = 13.dp)) {
                Text("Tout voir, installer", style = style.copy(fontSize = 15.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
                Text("›", style = style.copy(fontSize = 15.sp, color = IgorColors.pale))
            }
        }
    }
}

@Composable
private fun CarteIgor(ui: MajUi, t: MajTout, actions: MajActions, zone: ZoneId) {
    val igor = t.igor
    val s = ui.suivi
    val e = igor.etat
    /** Le dernier essai a échoué et la même version attend toujours : on montre ce qui s'est passé (croquis 66, écran 4). */
    val rate = if (s == null && e != null && (e.phase == "echec" || e.phase == "panne") && e.code != "intervention" && (e.phase == "panne" || MajRegles.plusRecente(igor.disponible, igor.installee)))
        MajRegles.suivi(igor, e.id, 0) else null
    val intervention = ui.refusIgor == "intervention" || igor.service == "ancien" || (e?.phase == "echec" && e.code == "intervention" && !igor.aJour)
    val verifie = igor.verifieeA?.let { "Vérifié ${MajTemps.ilYA(it, t.a)}" }
    val derniere = igor.journal.firstOrNull()?.let { "dernière mise à jour ${MajTemps.jour(it.a, t.a, zone)}, ${MajRegles.court(it.code)}" }

    when {
        s != null -> CompteRendu(s.etat, s.de, s.vers, igor.installee, actions, fermer = true, attente = null, journal = false)
        ui.refusIgor == "service absent" || igor.service == "absent" -> Carte(ambre = true) {
            TeteIgor { igor.installee?.let { Text(it, style = style.copy(fontSize = 13.sp, color = IgorColors.pale)) } }
            Texte(MajRegles.SERVICE_ABSENT)
            Row(Modifier.padding(top = 11.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Bouton("Vérifier", actions.onVerifie) }
        }
        intervention -> Carte(ambre = true) {
            TeteIgor { igor.disponible?.let { Puce(it, ambre = true) } }
            Texte(MajRegles.INTERVENTION)
            igor.installee?.let { Petit("Installée : $it.") }
            Row(Modifier.padding(top = 11.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Bouton("Vérifier", actions.onVerifie); Bouton("Journal", actions.onJournal, sourd = true) }
        }
        rate != null -> CompteRendu(rate, e?.de, e?.vers, igor.installee, actions, fermer = false,
            attente = e?.takeIf { rate is SuiviIgor.Echec }?.let { MajTemps.attente(it.depuis, t.a) }, journal = true, occupe = ui.occupe)
        igor.installee != null && MajRegles.plusRecente(igor.disponible, igor.installee) -> Carte {
            TeteIgor { Puce("nouvelle version", ambre = true) }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
                Version("installée", igor.installee ?: "")
                Text("→", style = style.copy(fontSize = 20.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                Version("disponible", igor.disponible ?: "")
            }
            Petit(listOfNotNull(verifie, derniere).joinToString(" · "))
            Row(Modifier.padding(top = 11.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Bouton(if (ui.occupe) "Un instant…" else "Mettre à jour Igor", actions.onIgor, clair = true, actif = !ui.occupe)
                Bouton("Journal", actions.onJournal)
            }
        }
        else -> Carte {
            TeteIgor {
                if (igor.aJour) Row(verticalAlignment = Alignment.CenterVertically) { Point(); Text("à jour", style = style.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(start = 6.dp)) }
            }
            Row(Modifier.padding(top = 10.dp)) { Version("installée", igor.installee ?: "inconnue") }
            Petit(listOfNotNull(
                verifie ?: "La version publiée n'a pas pu être lue",
                igor.disponible?.takeIf { !igor.aJour && igor.installee == null }?.let { "publiée : $it" }, derniere,
            ).joinToString(" · "))
            Row(Modifier.padding(top = 11.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Bouton("Vérifier", actions.onVerifie)
                Bouton("Journal", actions.onJournal, sourd = true)
            }
        }
    }
}

/** Le compte rendu d'une mise à jour d'Igor : en cours (écran 3) ou finie (écran 4). */
@Composable
private fun CompteRendu(etat: SuiviIgor, de: String?, vers: String?, installee: String?, actions: MajActions, fermer: Boolean, attente: String?, journal: Boolean, occupe: Boolean = false) {
    val mauvais = etat is SuiviIgor.Echec || etat is SuiviIgor.Panne || etat == SuiviIgor.Secours || etat == SuiviIgor.SansNouvelles
    if (mauvais) Dit(MajRegles.explication(etat))
    Carte(ambre = mauvais) {
        TeteIgor {
            val inchangee = (etat as? SuiviIgor.Echec)?.let { it.revenuEn ?: installee }
            Text(if (inchangee != null) "$inchangee (inchangée)" else listOfNotNull(de, vers).joinToString(" → "), style = style.copy(fontSize = 13.sp, color = IgorColors.pale))
        }
        if (!mauvais) {
            Text(MajRegles.titre(etat), style = style.copy(fontSize = 22.sp, fontWeight = FontWeight.Light), modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
            Petit(MajRegles.explication(etat), haut = 0)
        }
        Column(Modifier.padding(top = 8.dp)) {
            MajRegles.etapes(etat).forEach { p ->
                Row(Modifier.padding(vertical = 8.dp)) {
                    Rond(p.etat)
                    Column(Modifier.padding(start = 11.dp)) {
                        Text(p.titre, style = style.copy(fontSize = 15.sp, color = if (p.etat == EtatEtape.AVenir) IgorColors.sourd else IgorColors.texte))
                        if (p.detail.isNotEmpty()) Text(p.detail, style = style.copy(fontSize = 13.sp, color = IgorColors.pale))
                    }
                }
            }
        }
        if (etat.fini) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (fermer) Bouton("Fermer", actions.onFermeSuivi, clair = etat is SuiviIgor.Fait)
            else {
                if (etat is SuiviIgor.Echec) Bouton(if (occupe) "Un instant…" else "Réessayer", actions.onIgor, actif = !occupe)
                Bouton("Vérifier", actions.onVerifie, sourd = etat is SuiviIgor.Echec)
            }
            if (journal) Bouton("Journal", actions.onJournal, sourd = true)
        }
        attente?.let { Text("Nouvel essai possible $it.", style = style.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 10.dp)) }
    }
    if (!etat.fini && etat != SuiviIgor.RetourArriere) Carte {
        Petit("Si le contrôle échoue, l'ancienne version${de?.let { " ($it)" } ?: ""} est remise seule et vous le lirez ici.", haut = 0)
    }
}

@Composable
private fun Journal(lignes: List<MajLigneJournal>, maintenant: Long, zone: ZoneId) {
    Section("Journal")
    Column(Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IgorColors.carte).padding(horizontal = 14.dp, vertical = 8.dp)) {
        if (lignes.isEmpty()) Petit("Aucune mise à jour notée pour l'instant.", haut = 0)
        lignes.forEach { l ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text(MajTemps.jour(l.a, maintenant, zone), style = style.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
                Text(listOfNotNull(l.vers, MajRegles.court(l.code)).joinToString(" · "), style = style.copy(fontSize = 13.sp, color = IgorColors.pale))
            }
            l.par?.let { Text("depuis $it", style = style.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(bottom = 3.dp)) }
        }
    }
}

// ── Home Assistant ─────────────────────────────────────────────────────────────

@Composable
private fun Maison(ui: MajUi, actions: MajActions) {
    ui.dit?.let { Dit(it) }
    ui.problemeMaison?.let { Dit(it) }
    Row(Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IgorColors.carte)
        .toggleable(value = ui.sauvegarde, role = Role.Switch, onValueChange = { actions.onSauvegarde() }).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Sauvegarde avant d'installer", style = style.copy(fontSize = 16.sp))
            Text("quand la mise à jour la propose", style = style.copy(fontSize = 13.sp, color = IgorColors.pale))
        }
        Interrupteur(ui.sauvegarde)
    }
    val v = ui.maison
    if (v == null) {
        if (ui.problemeMaison == null) Text("Lecture…", style = style.copy(color = IgorColors.sourd, fontSize = 14.sp), modifier = Modifier.padding(top = 16.dp, start = 2.dp))
        else Row(Modifier.padding(top = 8.dp)) { Bouton("Réessayer", actions.onVerifie) }
        return
    }
    val disponibles = v.lignes.count { !it.enCours }
    val enCours = v.lignes.count { it.enCours }
    val tout = ui.toutInstaller.size
    Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 6.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(listOfNotNull("$disponibles ${if (disponibles > 1) "disponibles" else "disponible"}".takeIf { disponibles > 0 }, "$enCours en cours".takeIf { enCours > 0 }).joinToString(" · "),
            style = style.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
        if (tout > 0) Bouton(if (ui.occupe) "Un instant…" else "Tout installer ($tout)", actions.onTout, actif = !ui.occupe, petit = true)
    }
    if (v.lignes.isEmpty()) Carte { PointVert("Tout est à jour · ${v.aJour} ${if (v.aJour > 1) "éléments suivis" else "élément suivi"}", haut = 0) }
    v.lignes.forEach { LigneMaisonVue(it, ui, actions) }
    Row(Modifier.padding(top = 6.dp)) { Bouton("Actualiser", actions.onVerifie, sourd = true) }
}

@Composable
private fun LigneMaisonVue(l: MajMaison, ui: MajUi, actions: MajActions) {
    Column(Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IgorColors.carte).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(l.nom, style = style.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium))
                Text(MajTemps.genre(l.genre) + if (l.ignoree) " · version ignorée dans Home Assistant" else "", style = style.copy(fontSize = 13.sp, color = IgorColors.pale))
            }
            if (l.redemarre) Puce("redémarre la maison", ambre = true)
        }
        Row(Modifier.padding(top = 6.dp)) {
            Text("${l.installee ?: "?"} ", style = style.copy(fontSize = 13.sp, color = IgorColors.pale))
            Text("→ ", style = style.copy(fontSize = 13.sp, color = IgorColors.sourd))
            Text(l.nouvelle ?: "?", style = style.copy(fontSize = 13.sp))
        }
        l.resume?.let { Text(it, style = style.copy(fontSize = 13.sp, color = IgorColors.pale), maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)) }
        if (l.enCours) {
            val part = (l.progression ?: 0) / 100f
            Box(Modifier.padding(top = 9.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.trait)) {
                if (l.progression != null) Box(Modifier.fillMaxWidth(part.coerceIn(0.02f, 1f)).height(4.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.texte))
            }
            Petit("Installation en cours" + (l.progression?.let { " · $it %" } ?: ""))
        } else Row(Modifier.padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (l.installable) Bouton("Installer", { actions.onInstalle(l.id) }, actif = !ui.occupe, petit = true)
            else Text("ne s'installe pas d'ici", style = style.copy(fontSize = 13.sp, color = IgorColors.sourd))
            if (l.notes) Bouton("Notes", { actions.onNotes(l.id) }, sourd = true, petit = true)
            Spacer(Modifier.weight(1f))
            if (l.installable && l.sauvegarde) Text(if (ui.sauvegarde) "sauvegarde avant" else "sans sauvegarde", style = style.copy(fontSize = 13.sp, color = IgorColors.sourd))
        }
    }
}

// ── Les feuilles ───────────────────────────────────────────────────────────────

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Feuille(contenu: @Composable () -> Unit) {
    val haut = (LocalConfiguration.current.screenHeightDp * 0.86f).dp
    Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(IgorColors.carte)
        // La feuille avale les touchers : seul le voile annule.
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
        .navigationBarsPadding().heightIn(max = haut).verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 22.dp)) {
        Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 14.dp).size(38.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.trait))
        contenu()
    }
}

@Composable
private fun FeuilleIgor(p: PretIgor, actions: MajActions) {
    Text("Mettre à jour Igor ?", style = style.copy(fontSize = 21.sp), modifier = Modifier.padding(bottom = 8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(p.de, style = style.copy(fontSize = 30.sp, fontWeight = FontWeight.Light))
        Text("→", style = style.copy(fontSize = 20.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 10.dp))
        Text(p.vers, style = style.copy(fontSize = 30.sp, fontWeight = FontWeight.Light))
    }
    Texte("Igor redémarre : une à trois minutes sans site, sans voix et sans écrans. Home Assistant n'est pas touché.", haut = 10)
    Texte("Si la nouvelle version ne répond pas, l'ancienne est remise toute seule.", haut = 6)
    Text("Le verrou vous est redemandé · geste noté au journal", style = style.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 14.dp, bottom = 14.dp))
    Large("Mettre à jour maintenant", actions.onConfirmeIgor)
    Large("Annuler", actions.onAnnule, clair = false)
}

@Composable
private fun FeuilleMaison(ui: MajUi, p: PretMaison, actions: MajActions) {
    val n = p.lignes.size
    Text(if (n == 1) "Installer cette mise à jour ?" else "Installer $n mises à jour ?", style = style.copy(fontSize = 21.sp), modifier = Modifier.padding(bottom = 8.dp))
    if (n > 1) Text("Dans cet ordre :", style = style.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(bottom = 4.dp))
    p.lignes.forEachIndexed { i, l ->
        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (n > 1) Text("${i + 1}. ", style = style.copy(fontSize = 15.sp, color = IgorColors.sourd))
            Text(l.nom, style = style.copy(fontSize = 15.sp), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("${l.installee ?: "?"} → ${l.nouvelle ?: "?"}", style = style.copy(fontSize = 13.sp, color = IgorColors.pale), maxLines = 1, modifier = Modifier.padding(start = 10.dp))
        }
        Trait()
    }
    if (p.lignes.any { it.redemarre }) Text("Home Assistant redémarre : la maison ne répond plus pendant quelques minutes, et Igor ne la commande plus pendant ce temps.",
        style = style.copy(fontSize = 15.sp, color = IgorColors.ambre, lineHeight = 20.sp), modifier = Modifier.padding(top = 12.dp))
    if (p.refusees.isNotEmpty()) Texte("Laissé de côté : " + p.refusees.joinToString(" ; ") { r -> "${ui.maison?.lignes?.firstOrNull { it.id == r.id }?.nom ?: r.id} (${MajRegles.raison(r.raison)})" } + ".", haut = 12)
    if (ui.toutDemande) Texte("Le cœur et le système ne sont pas dans « tout installer » : ils redémarrent la maison et s'installent un par un.", haut = 12)
    Text("${ui.sauvegardeDite} · le verrou vous est redemandé", style = style.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 12.dp, bottom = 14.dp))
    Large("Installer", actions.onConfirmeMaison)
    Large("Annuler", actions.onAnnule, clair = false)
}

@Composable
private fun FeuilleNotes(n: MajNotes, actions: MajActions) {
    Text(n.nom, style = style.copy(fontSize = 21.sp), modifier = Modifier.padding(bottom = 2.dp))
    Text("Notes de version", style = style.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(bottom = 10.dp))
    // Du texte, tel quel : ni lien, ni image, ni mise en forme.
    Text(n.texte ?: "Lecture…", style = style.copy(fontSize = 14.sp, color = if (n.texte == null) IgorColors.sourd else IgorColors.pale, lineHeight = 19.sp))
    Spacer(Modifier.height(14.dp))
    Large("Fermer", actions.onAnnule, clair = false)
}

// ── Les petits morceaux ────────────────────────────────────────────────────────

@Composable
private fun Carte(ambre: Boolean = false, contenu: @Composable () -> Unit) {
    val forme = RoundedCornerShape(18.dp)
    Column(Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(forme).background(IgorColors.carte)
        .then(if (ambre) Modifier.border(1.dp, IgorColors.ambre.copy(alpha = .45f), forme) else Modifier).padding(14.dp)) { contenu() }
}

@Composable
private fun TeteIgor(droite: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Eye(22.dp)
        Text("Igor", style = style.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(start = 9.dp).weight(1f))
        droite()
    }
}

@Composable
private fun Version(sous: String, v: String) {
    Column {
        Text(sous, style = style.copy(fontSize = 13.sp, color = IgorColors.pale))
        Text(v, style = style.copy(fontSize = 30.sp, fontWeight = FontWeight.Light))
    }
}

@Composable
private fun Section(titre: String, droite: String? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 14.dp, bottom = 7.dp)) {
        Text(titre, style = style.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
        droite?.let { Text(it, style = style.copy(fontSize = 13.sp, color = IgorColors.pale)) }
    }
}

/** Une phrase qui prévient (un refus, un échec) : en ambre, au-dessus des cartes. */
@Composable
private fun Dit(texte: String) = Text(texte, style = style.copy(color = IgorColors.ambre, fontSize = 14.sp, lineHeight = 19.sp), modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 10.dp))

@Composable
private fun Texte(texte: String, haut: Int = 8) = Text(texte, style = style.copy(color = IgorColors.pale, fontSize = 15.sp, lineHeight = 20.sp), modifier = Modifier.padding(top = haut.dp))

@Composable
private fun Petit(texte: String, haut: Int = 6) = Text(texte, style = style.copy(color = IgorColors.pale, fontSize = 13.sp, lineHeight = 18.sp), modifier = Modifier.padding(top = haut.dp))

@Composable
private fun Point() = Box(Modifier.size(8.dp).clip(CircleShape).background(Vert))

@Composable
private fun PointVert(texte: String, haut: Int = 6) = Row(Modifier.padding(top = haut.dp), verticalAlignment = Alignment.CenterVertically) {
    Point()
    Text(texte, style = style.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.padding(start = 6.dp))
}

@Composable
private fun Trait() = Box(Modifier.fillMaxWidth().height(1.dp).background(IgorColors.trait))

@Composable
private fun Puce(texte: String, ambre: Boolean = false) = Text(texte, style = style.copy(fontSize = 12.sp, color = if (ambre) IgorColors.ambre else IgorColors.pale), maxLines = 1,
    modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(if (ambre) Color(0xFF3D3324) else IgorColors.carte2).padding(horizontal = 8.dp, vertical = 2.dp))

/** Un bouton : 48 dp de haut au moins sous le doigt, la pastille dessinée dedans. */
@Composable
private fun Bouton(texte: String, onClick: () -> Unit, clair: Boolean = false, sourd: Boolean = false, actif: Boolean = true, petit: Boolean = false) {
    Box(Modifier.heightIn(min = 48.dp).clickable(enabled = actif, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(texte, style = style.copy(fontSize = if (petit) 14.sp else 15.sp, fontWeight = if (clair) FontWeight.Medium else FontWeight.Normal,
            color = when { clair -> IgorColors.fond; !actif || sourd -> IgorColors.sourd; else -> IgorColors.texte }),
            modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (clair) IgorColors.texte.copy(alpha = if (actif) 1f else .5f) else IgorColors.carte2)
                .padding(horizontal = if (petit) 13.dp else 15.dp, vertical = if (petit) 7.dp else 9.dp))
    }
}

@Composable
private fun Large(texte: String, onClick: () -> Unit, clair: Boolean = true) {
    Box(Modifier.padding(top = if (clair) 0.dp else 8.dp).fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(if (clair) IgorColors.texte else Color.Transparent)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 15.dp, vertical = 13.dp), contentAlignment = Alignment.Center) {
        Text(texte, style = style.copy(fontSize = 16.sp, fontWeight = if (clair) FontWeight.Medium else FontWeight.Normal, color = if (clair) IgorColors.fond else IgorColors.pale))
    }
}

@Composable
private fun Interrupteur(mis: Boolean) {
    Box(Modifier.size(42.dp, 24.dp).clip(RoundedCornerShape(12.dp)).background(if (mis) IgorColors.texte else IgorColors.trait)) {
        Box(Modifier.align(if (mis) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 3.dp).size(18.dp).clip(CircleShape).background(if (mis) IgorColors.fond else IgorColors.pale))
    }
}

/** Le rond d'une étape : faite (vert, coché), ratée (ambre, croix), en cours (cerné, un point), à venir (cerné). */
@Composable
private fun Rond(etat: EtatEtape) {
    Canvas(Modifier.padding(top = 1.dp).size(20.dp)) {
        val r = size.minDimension / 2
        val trait = size.minDimension * 0.1f
        val encre = IgorColors.fond
        when (etat) {
            EtatEtape.Faite -> {
                drawCircle(Vert, r)
                drawLine(encre, Offset(size.width * .28f, size.height * .52f), Offset(size.width * .44f, size.height * .68f), trait, StrokeCap.Round)
                drawLine(encre, Offset(size.width * .44f, size.height * .68f), Offset(size.width * .73f, size.height * .34f), trait, StrokeCap.Round)
            }
            EtatEtape.Ratee -> {
                drawCircle(IgorColors.ambre, r)
                drawLine(encre, Offset(size.width * .33f, size.height * .33f), Offset(size.width * .67f, size.height * .67f), trait, StrokeCap.Round)
                drawLine(encre, Offset(size.width * .67f, size.height * .33f), Offset(size.width * .33f, size.height * .67f), trait, StrokeCap.Round)
            }
            EtatEtape.EnCours -> {
                drawCircle(IgorColors.texte, r - trait / 2, style = Stroke(trait))
                drawCircle(IgorColors.texte, size.minDimension * .2f)
            }
            EtatEtape.AVenir -> drawCircle(IgorColors.trait, r - trait / 2, style = Stroke(trait))
        }
    }
}

/**
 * L'écran vivant. Rien n'est journalisé ; l'état n'est pas sauvegardé (remember, pas rememberSaveable) : un jeton de
 * confirmation ne survit ni à une rotation ni à la fermeture de l'écran.
 */
@Composable
fun MajPage(activity: FragmentActivity, onBack: () -> Unit, onChooseLock: () -> Unit) {
    val scope = rememberCoroutineScope()
    var ui by remember {
        mutableStateOf(MajUi(
            lockSet = AppLock.mode(activity) != LockMode.None,
            surCeTelephone = runCatching { activity.packageManager.getPackageInfo(activity.packageName, 0).versionName }.getOrNull(),
        ))
    }
    /** Le geste qui attend le code (verrou « code ») ; oublié s'il est annulé. */
    var enAttente by remember { mutableStateOf<(() -> Unit)?>(null) }
    /** L'heure du site moins celle du téléphone, apprise à chaque lecture de l'écran. */
    var decalage by remember { mutableStateOf(0L) }
    fun horloge() = SystemClock.elapsedRealtime()

    suspend fun <T> appel(delaiMs: Int = 30_000, bloc: suspend (ClientMaj) -> T): Result<T> {
        val c = Site.client(activity, delaiMs) ?: return Result.failure(SiteException(0, "Ce téléphone n'est pas appairé."))
        return try {
            Result.success(bloc(ClientMaj(c.porte())))
        } catch (e: CancellationException) {
            throw e
        } catch (e: SiteException) {
            Result.failure(e)
        } catch (_: IOException) {
            Result.failure(SiteException(0, "Le site ne répond pas."))
        } catch (_: Exception) {
            Result.failure(SiteException(0, "Réponse du site illisible."))
        } finally {
            Site.keep(activity, c)
        }
    }
    fun Throwable.mot() = (this as? SiteException)?.error
    fun Throwable.dit() = message ?: "Le site ne répond pas."

    fun relitMaison() {
        scope.launch { appel { it.maisonVue() }.fold({ ui = ui.maisonLue(it) }, { ui = ui.maisonIllisible(it.dit()) }) }
    }
    fun relit() {
        scope.launch {
            appel { it.tout() }.fold({
                decalage = it.a - System.currentTimeMillis()
                ui = ui.lu(it, horloge())
                if (it.maison.joignable) relitMaison()
            }, { ui = ui.illisible(it.dit()) })
        }
    }

    fun fait(geste: MajGeste) {
        scope.launch {
            when (geste) {
                is MajGeste.LanceIgor -> appel { it.lanceIgor(geste.jeton) }.fold({ ui = ui.igorLance(it, geste, horloge()) }, { ui = ui.refuse(it.dit(), it.mot()) })
                is MajGeste.InstalleMaison -> appel { it.installeMaison(geste.jeton, geste.sauvegarde) }.fold({ ui = ui.maisonLancee(it, horloge()); relitMaison() }, { ui = ui.refuse(it.dit(), it.mot()) })
            }
        }
    }

    /** Le verrou, avant chaque lancement : jamais retenu d'un geste à l'autre. */
    fun verrou(geste: MajGeste) {
        when (AppLock.mode(activity)) {
            LockMode.Biometric -> AppLock.askBiometric(activity, { fait(geste) }) { ui = ui.verrouRefuse() }
            LockMode.Code -> enAttente = { fait(geste) }
            LockMode.None -> ui = ui.sansVerrou()
        }
    }

    fun demande(d: MajDemande?) {
        when (d) {
            null -> Unit
            MajDemande.Relit -> { relit(); if (ui.ecran == MajEcran.Maison) relitMaison() }
            MajDemande.RelitMaison -> relitMaison()
            MajDemande.PrepareIgor -> scope.launch { appel { it.prepareIgor() }.fold({ ui = ui.igorPret(it) }, { ui = ui.refuse(it.dit(), it.mot()) }) }
            is MajDemande.PrepareMaison -> scope.launch { appel { it.prepareMaison(d.ids) }.fold({ ui = ui.maisonPrete(it) }, { ui = ui.refuse(it.dit(), it.mot()) }) }
            is MajDemande.Notes -> scope.launch { appel { it.notes(d.id) }.fold({ ui = ui.notesLues(d.id, it) }, { ui = ui.notesIllisibles(d.id, it.dit()) }) }
            // La page de la publication, dans le navigateur : l'application n'installe rien elle-même.
            is MajDemande.Ouvre -> runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(d.lien))) }
                .onFailure { ui = ui.copy(dit = "Aucun navigateur pour ouvrir la page de téléchargement.") }
            is MajDemande.Verrou -> verrou(d.geste)
        }
    }
    fun geste(suite: Pair<MajUi, MajDemande?>) { ui = suite.first; demande(suite.second) }

    LaunchedEffect(ui.lockSet) { if (ui.lockSet) relit() }

    // Le jeton d'une feuille vit deux minutes : passé ce temps, la feuille se ferme d'elle-même.
    val jeton = ui.pretIgor?.let { it.jeton to it.expireDansS } ?: ui.pretMaison?.let { it.jeton to it.expireDansS }
    LaunchedEffect(jeton?.first) {
        if (jeton != null) { delay(jeton.second * 1000L); ui = ui.expire() }
    }

    // Pendant une mise à jour d'Igor : l'état relu toutes les 3 s ; un site muet est attendu (il redémarre).
    val suivi = ui.suivi?.id
    LaunchedEffect(suivi) {
        if (suivi == null) return@LaunchedEffect
        var derniere = horloge()
        while (ui.suitIgor) {
            delay(MajRegles.SUIVI_TOUTES_LES_MS)
            val r = appel(8_000) { it.etatIgor() }
            val h = horloge()
            val e = r.exceptionOrNull() as? SiteException
            when {
                r.isSuccess -> { derniere = h; ui = ui.suit(r.getOrNull(), 0, h, System.currentTimeMillis() + decalage) }
                // Plus reconnu, plus administrateur : inutile d'insister.
                e != null && (e.status == 401 || e.status == 403) -> ui = ui.suiviRefuse(e.dit())
                else -> ui = ui.suit(null, h - derniere, h)
            }
        }
        if (ui.suivi?.etat is SuiviIgor.Fait) relit()
    }

    // Sur la page de la maison : la liste relue toutes les 5 s tant qu'une installation est en cours ou vient d'être lancée.
    LaunchedEffect(ui.ecran, ui.lockSet) {
        while (ui.lockSet && ui.ecran == MajEcran.Maison) {
            delay(MajRegles.MAISON_TOUTES_LES_MS)
            if (ui.suitMaison(horloge())) appel(8_000) { it.maisonVue() }.onSuccess { ui = ui.maisonLue(it) }
        }
    }

    val attend = enAttente
    if (attend != null) {
        LockAgain(activity, onOpen = { enAttente = null; attend() }, onCancel = { enAttente = null; ui = ui.verrouRefuse() })
        return
    }
    val recule = { val (suite, quitte) = ui.retour(); ui = suite; if (quitte) onBack() }
    BackHandler(onBack = recule)
    MajView(ui, MajActions(
        onBack = recule,
        onChooseLock = onChooseLock,
        onVerifie = { geste(ui.verifie()) },
        onJournal = { ui = ui.basculeJournal() },
        onIgor = { geste(ui.demandeIgor()) },
        onConfirmeIgor = { geste(ui.confirmeIgor()) },
        onFermeSuivi = { geste(ui.fermeSuivi()) },
        onTelecharge = { geste(ui.telecharge()) },
        onMaison = { geste(ui.ouvreMaison()) },
        onSauvegarde = { ui = ui.basculeSauvegarde() },
        onInstalle = { geste(ui.demandeUne(it)) },
        onTout = { geste(ui.demandeTout()) },
        onConfirmeMaison = { geste(ui.confirmeMaison()) },
        onNotes = { geste(ui.demandeNotes(it)) },
        onAnnule = { ui = ui.annule() },
    ))
}
