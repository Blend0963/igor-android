package work.igor.voiture.ecrans

import work.igor.voiture.conduite.Conseil
import work.igor.voiture.conduite.ConsoInstant
import work.igor.voiture.conduite.Engage
import work.igor.voiture.ecrans.degrade.VueHorsLigne
import work.igor.voiture.ecrans.route.CroisiereVue
import work.igor.voiture.ecrans.route.MoteurEnPlus
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.LieuChoisi
import work.igor.voiture.guidage.Milieu
import work.igor.voiture.guidage.VueBoutons
import work.igor.voiture.guidage.VueDuMilieu
import work.igor.commun.guidage.frise.VueFrise
import work.igor.voiture.guidage.VueGuidage
import work.igor.commun.guidage.frise.VueVignette
import work.igor.voiture.igor.SortieIgor
import work.igor.voiture.trajet.QuestionReprise

/**
 * L'écran Route à l'instant (croquis 68 et 69) : ce que l'hôte calcule chaque seconde ([work.igor.voiture.ecrans.route.PiloteRoute])
 * à partir du guidage du téléphone, de la voiture et d'Igor. Rien d'Android ; les captures le posent tel quel.
 */
data class RouteVue(
    /** La colonne de gauche sous la vitesse (`EtatGuidage.vue`). */
    val guidage: VueGuidage = VueGuidage(EtatColonne.SansItineraire, "où allons-nous ?"),
    /** Le milieu (`VueMilieu.vue`). */
    val milieu: VueDuMilieu = VueDuMilieu(Milieu.TrajetEnCours, friseCachee = false, change = false, fonduMs = 200),
    /** La frise « devant vous » ; null : pas de frise (sans guidage). */
    val frise: VueFrise? = null,
    /** La vignette ouverte au-dessus d'un point de la frise. */
    val vignette: VueVignette? = null,
    /** La barre des boutons du GPS (`Boutons.vue`). */
    val boutons: VueBoutons = VueBoutons(true, true, emptyList()),
    /** La carte de vitesse : le rapport appris, le conseil de passage, la consommation et sa moyenne du trajet. */
    val rapport: Engage = Engage.Inconnu,
    val conseil: Conseil? = null,
    val conso: ConsoInstant? = null,
    val moyenne: Double? = null,
    /** Le facteur appris des pleins, pour les litres des trajets de la voiture (bruts). */
    val correction: Double = 1.0,
    /** Le trajet en cours, pour la vue de croisière ; null : aucun. */
    val croisiere: CroisiereVue? = null,
    val moteur: MoteurEnPlus = MoteurEnPlus(),
    /** Igor sur la route : la bulle, l'encart, l'œil. */
    val igor: SortieIgor = SortieIgor.RIEN,
    /** « Reprendre le trajet ? » (reprise du trajet, lot D). */
    val reprise: QuestionReprise? = null,
    /** L'encart de la reprise (la question, ou le bandeau d'une minute), montré par-dessus tous les écrans ; null : rien. */
    val encartReprise: work.igor.commun.reprise.EncartReprise? = null,
    /** « 2 pauses · 25 min » du trajet repris ; vide sans pause. */
    val pauses: String = "",
    /** Hors ligne : ce que dit l'encart ; null : en direct. */
    val horsLigne: VueHorsLigne? = null,
    /** Les derniers lieux choisis (« Où allons-nous ? »). */
    val recents: List<LieuChoisi> = emptyList(),
    /** La météo à l'arrivée, pour l'en-tête des itinéraires (« averses à l'arrivée · 9 °C »). */
    val meteoArrivee: String? = null,
    /** Les étapes du trajet, dans l'ordre où la voiture y passera (croquis 152) ; vide : aucune. */
    val etapes: List<work.igor.commun.guidage.LieuTrame> = emptyList(),
    /** Ce qui attend jusqu'à l'arrivée, pour la fenêtre « Trajet » ; null : pas de guidage du téléphone. */
    val trajet: work.igor.voiture.ecrans.route.VueTrajet? = null,
    /** Le réservoir, pour « Stations » ; null : la voiture ne donne pas son niveau. */
    val reservoir: work.igor.voiture.ecrans.route.Reservoir? = null,
    /** Le réglage « Croquis des carrefours » : faux, aucun virage n'est dessiné au milieu. */
    val croquis: Boolean = true,
    /** L'ordinateur de bord (croquis 250). */
    val bord: work.igor.voiture.ecrans.bord.BordVu = work.igor.voiture.ecrans.bord.BordVu(),
    /** L'autonomie montrée dans la tête ; null : jamais lue sur la voiture. */
    val carburant: work.igor.voiture.ecrans.bord.CarburantVu? = null,
    /** La consommation qui change l'autonomie en litres (L/100), apprise de la voiture et des pleins ; null : inconnue. */
    val consoApprise: Double? = null,
    /** Les litres du trajet montré (en cours, sinon le dernier), corrigés ; [litresReels] : lus sur la voiture. */
    val litres: Double? = null,
    val litresReels: Boolean = false,
)
