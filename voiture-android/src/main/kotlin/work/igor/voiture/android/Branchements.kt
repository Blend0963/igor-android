package work.igor.voiture.android

import kotlinx.coroutines.flow.Flow
import work.igor.commun.voiture.CodeVu
import work.igor.voiture.Defauts
import work.igor.voiture.Effacement
import work.igor.voiture.EtatFile
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Liaison
import work.igor.voiture.Mesure
import work.igor.voiture.Trajet

/*
 * Ce que le service de la voiture pilote sans le connaître : l'OBD pur (lot A1), les trajets (lot A1) et l'envoi à
 * Igor (lot A2). Le service ne voit que ces petites interfaces ; l'assembleur écrit les adaptateurs et les donne par
 * `Voiture.branchements`, dans `Application.onCreate` (le service peut renaître dans un processus neuf, sans écran).
 */

/**
 * Une session OBD sur une liaison ouverte. Le moteur n'envoie qu'une commande à la fois (la lecture en boucle et les
 * défauts tournent ensemble). Adaptateur attendu : `Elm327`, `Scanner`, `Lecteur`, `LecteurDefauts`.
 */
interface MoteurObd {
    /** Remet l'adaptateur à zéro, sans parler à aucun calculateur (`Elm327.reinitialise`). */
    suspend fun reinitialise()
    /** La tension vue par l'adaptateur (`Elm327.tension`) : elle ne réveille pas la voiture. */
    suspend fun tension(): Double?
    /** Réveille le calculateur et rend le nom du protocole qui a répondu (`Elm327.connecte`, protocole gardé en mémoire). */
    suspend fun connecte(): String?
    /** Les mesures que la voiture connaît (`Scanner.mesures`) ; [force] : « Rescanner ». */
    suspend fun mesuresConnues(force: Boolean, progres: suspend (fait: Int, total: Int) -> Unit): Set<Int>
    /** La lecture en boucle (`Lecteur.mesures`, avec `ChoixMesures.aLire`) : sans fin, ou une `IOException` quand la liaison tombe. */
    fun mesures(): Flow<Mesure>
    /** La durée d'un cycle de lecture (`Lecteur.cycleMs`), null avant le premier. */
    fun cycleMs(): Long?
    /** Lève une `IOException` quand rien n'a pu être lu : l'ancien relevé est alors gardé. */
    suspend fun litDefauts(): Defauts
    /** Le régime demandé maintenant au calculateur (01 0C), hors de la lecture en boucle ; null s'il ne le donne pas. */
    suspend fun regime(): Double?
    /** Efface les défauts ; refusé moteur tournant ([regime] : le dernier régime lu, null s'il n'est pas connu). */
    suspend fun effaceDefauts(regime: Double?): Effacement
    /** Les mesures gardées par le calculateur à l'instant du [code] (`QuestionsRares.figee`) ; vide s'il ne les donne pas. */
    suspend fun trameFigee(code: String): Map<String, Double> = emptyMap()
    /** Lit le numéro de série s'il manque encore (`QuestionsRares.litSerie`) ; il est gardé à part, jamais publié. */
    suspend fun litSerie() = Unit
}

fun interface FabriqueMoteur { fun cree(liaison: Liaison): MoteurObd }

/** Les trajets, qui vivent avec le processus (un trajet traverse les coupures du Bluetooth). Adaptateur attendu : `SuiviTrajet`, tel quel. */
interface SuiviTrajets {
    /** Une mesure lue ; rend le trajet qui vient de se fermer, s'il y en a un. */
    fun recoit(m: Mesure): Trajet?
    /** De temps en temps, même sans mesure ; rend le trajet qui vient de se fermer. */
    fun tic(): Trajet?
    /** L'arrêt demandé par l'utilisateur : ferme le trajet en cours. */
    fun termine(): Trajet?
    /** Où est la voiture, d'après son propre GPS : il comble les silences de l'adaptateur. */
    fun position(p: work.igor.voiture.PositionVoiture) {}
    val enCours: Trajet?
    val dernier: Trajet?
    /** « Oublier cet appareil » : le trajet en cours, sa copie gardée et le dernier trajet s'en vont, sans être rendus. */
    fun oublie()
}

/**
 * L'envoi à Igor. Rien ici ne doit lever d'erreur vers la lecture ; sans appairage (pas de porte), le direct ne part
 * pas et la file se remplit dans ses bornes. Adaptateur attendu : `ClientVoiture`, `Charges`, `Elements`, `FileEnvoi`.
 */
interface Envoyeur {
    /** Le direct, jamais gardé (`ClientVoiture.direct(Charges.mesures(…))`). Le service l'appelle une fois par seconde au plus. */
    suspend fun direct(etat: EtatVoiture)
    /** Un trajet fini, dans la file (`Elements.trajet`). */
    fun trajet(t: Trajet)
    /** Des défauts qui ont changé, dans la file (`Elements.defauts`). */
    fun defauts(d: Defauts)
    /** Le compte rendu d'un effacement, réussi ou refusé, dans la file (`Elements.effacement`). */
    fun effacement(d: Defauts?, e: Effacement)
    /** L'état de la file (`FileEnvoi.etat`), recopié dans `EtatVoiture.file`. */
    fun file(): EtatFile
    /** Tente de vider la file (`FileEnvoi.envoie(ClientVoiture(porte)::element)`) ; sans porte : rend l'état tel quel. */
    suspend fun envoieFile(): EtatFile
}

/** Les relevés des trajets (croquis 245), à côté de la lecture. Adaptateur attendu : `EnregistreurReleve` et `EnvoiReleves`. */
interface Releves {
    /** Deux fois par seconde ; vrai : un relevé vient de se finir. */
    fun seconde(e: EtatVoiture): Boolean
    /** Un code apparu, puis le même avec sa trame figée. */
    fun code(c: CodeVu)
    /** Envoie les relevés finis ; rend le délai avant le prochain essai, null si rien n'attend. */
    suspend fun envoie(): Long?
}

/** Tout ce que l'assembleur relie. [gpsUsb] : appelé avec le réglage « GPS USB » quand la lecture démarre, s'arrête ou que le réglage change (lot A4). */
class Branchements(
    val moteur: FabriqueMoteur,
    val trajets: SuiviTrajets? = null,
    val envoyeur: Envoyeur? = null,
    val gpsUsb: ((actif: Boolean) -> Unit)? = null,
    val releves: Releves? = null,
)
