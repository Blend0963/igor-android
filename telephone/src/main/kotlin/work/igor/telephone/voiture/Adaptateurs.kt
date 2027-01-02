package work.igor.telephone.voiture

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import work.igor.commun.Porte
import work.igor.voiture.Defauts
import work.igor.voiture.Effacement
import work.igor.voiture.EtatFile
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Horloge
import work.igor.voiture.Journal
import work.igor.voiture.Liaison
import work.igor.voiture.Memoire
import work.igor.voiture.Mesure
import work.igor.voiture.Trajet
import work.igor.voiture.android.Envoyeur
import work.igor.voiture.android.MoteurObd
import work.igor.voiture.android.Reglages
import work.igor.voiture.android.SuiviTrajets
import work.igor.voiture.envoi.Cadence
import work.igor.voiture.envoi.Charges
import work.igor.voiture.envoi.ClientVoiture
import work.igor.voiture.envoi.Elements
import work.igor.voiture.envoi.Envoi
import work.igor.voiture.envoi.FileEnvoi
import work.igor.voiture.envoi.Geste
import work.igor.voiture.envoi.OrdresObd
import work.igor.voiture.obd.ChoixMesures
import work.igor.voiture.obd.Elm327
import work.igor.voiture.obd.Lecteur
import work.igor.voiture.obd.LecteurDefauts
import work.igor.voiture.obd.ObdProtocol
import work.igor.voiture.obd.PidParser
import work.igor.voiture.obd.PidRegistry
import work.igor.voiture.obd.QuestionsRares
import work.igor.voiture.obd.Scanner
import java.io.IOException

/*
 * Les adaptateurs que l'assemblage pose entre le service de la voiture (lot A3, `Branchements.kt`) et l'OBD pur
 * (lot A1), les trajets (lot A1) et l'envoi à Igor (lot A2). Rien d'Android ici : essayés dans BranchementsTest.
 */

/** Une session OBD sur une liaison ouverte : l'ELM327, la découverte, la lecture en boucle, les défauts. */
class MoteurElm(
    liaison: Liaison, journal: Journal, private val memoire: Memoire, private val reglages: Reglages, private val horloge: Horloge,
    private val questions: QuestionsRares = QuestionsRares(memoire),
) : MoteurObd {
    private val elm = Elm327(liaison, journal)
    private val defauts = LecteurDefauts(elm, horloge)
    @Volatile private var lecteur: Lecteur? = null

    override suspend fun reinitialise() = elm.reinitialise()
    override suspend fun tension(): Double? = elm.tension()

    override suspend fun connecte(): String? {
        // Un nom inconnu dans la mémoire (ancienne version) vaut « automatique »
        val voulu = Conversions.protocole(reglages.protocole) ?: ObdProtocol.AUTO
        val trouve = elm.connecte(voulu, Conversions.protocole(reglages.dernierProtocole))
        if (trouve != ObdProtocol.AUTO) reglages.dernierProtocole = trouve.name
        return trouve.label
    }

    override suspend fun mesuresConnues(force: Boolean, progres: suspend (fait: Int, total: Int) -> Unit): Set<Int> =
        Scanner(elm, memoire, progres).mesures(force)

    override fun mesures(): Flow<Mesure> {
        val (rapides, lentes) = ChoixMesures.aLire(memoire)
        // Rien à lire : la lecture tournerait à vide. Elle tombe, et la session suivante refait la découverte.
        if (rapides.isEmpty() && lentes.isEmpty()) return flow { throw IOException("Aucune mesure à lire : relancez la découverte des mesures") }
        // La boucle écrirait le journal à chaque demande
        elm.detaille = false
        return Lecteur(elm, rapides, lentes, horloge).also { lecteur = it }.mesures()
    }

    override fun cycleMs(): Long? = lecteur?.cycleMs?.value

    override suspend fun litDefauts(): Defauts = defauts.lit()
    override suspend fun trameFigee(code: String): Map<String, Double> = questions.figee(elm, code)
    override suspend fun litSerie() = questions.litSerie(elm)

    /** 01 0C, demandé maintenant : pour juger un effacement quand la lecture en boucle n'a pas de régime récent. */
    override suspend fun regime(): Double? = PidParser.parse(REGIME, elm.commande(PidRegistry.command(REGIME)))

    /** Moteur arrêté seulement (régime nul ou non lu, comme le dit le contrat) : sinon rien n'est envoyé à la voiture. */
    override suspend fun effaceDefauts(regime: Double?): Effacement =
        if (!OrdresObd.moteurArrete(regime)) OrdresObd.refus(horloge.maintenant()) else defauts.efface(regime)

    private companion object { const val REGIME = 0x0C }
}

/** Les trajets, avec leur réglage : éteint, rien n'est compté et le trajet en cours se ferme. */
class TrajetsRegles(private val suivi: SuiviTrajets, private val actif: () -> Boolean) : SuiviTrajets {
    override fun recoit(m: Mesure): Trajet? = if (actif()) suivi.recoit(m) else ferme()
    override fun tic(): Trajet? = if (actif()) suivi.tic() else ferme()
    override fun termine(): Trajet? = suivi.termine()
    override fun position(p: work.igor.voiture.PositionVoiture) { if (actif()) suivi.position(p) }
    override val enCours: Trajet? get() = suivi.enCours
    override val dernier: Trajet? get() = suivi.dernier
    override fun oublie() = suivi.oublie()
    private fun ferme(): Trajet? = if (suivi.enCours != null) suivi.termine() else null
}

/**
 * L'envoi à Igor : le direct (un par seconde au plus, jamais gardé) et la file. [porte] rend null tant que l'appareil
 * n'est pas appairé : rien ne part, la file se remplit dans ses bornes. Tout passe par la porte signée du site.
 */
class EnvoyeurIgor(
    private val porte: () -> Porte?, private val file: FileEnvoi, private val nom: () -> String, private val horloge: Horloge,
    private val cadence: Cadence = Cadence(),
) : Envoyeur {
    private val _joint = MutableStateFlow<Boolean?>(null)
    /** Le dernier envoi a-t-il atteint le site ; null : aucun essai encore. */
    val joint: StateFlow<Boolean?> = _joint.asStateFlow()
    private val _echecs = MutableStateFlow(0)
    /** Combien d'envois ont échoué d'affilée (hors ligne) ; 0 dès qu'un envoi passe ([GraceLien]). */
    val echecs: StateFlow<Int> = _echecs.asStateFlow()
    /** L'heure (écoulée) du premier échec de la série en cours ; null : aucun. */
    @Volatile private var premierEchec: Long? = null

    private fun note(arrive: Boolean) {
        if (arrive) { _echecs.value = 0; premierEchec = null } else { if (premierEchec == null) premierEchec = horloge.ecoule(); _echecs.value += 1 }
        _joint.value = arrive
    }

    /**
     * L'état de la file, avec la même grâce que le lien : « hors ligne » seulement après [GraceLien.ECHECS] échecs
     * d'affilée depuis [GraceLien.GRACE_MS] ; un envoi raté isolé n'allume plus le bandeau.
     */
    private fun etatTenu(): EtatFile {
        val e = file.etat()
        if (!e.horsLigne) return e
        val depuis = premierEchec
        val reel = _echecs.value >= GraceLien.ECHECS && depuis != null && horloge.ecoule() - depuis >= GraceLien.GRACE_MS
        return if (reel) e else e.copy(horsLigne = false)
    }

    override suspend fun direct(etat: EtatVoiture) {
        val p = porte() ?: return
        val t = horloge.ecoule()
        if (!cadence.peutEnvoyer(t)) return
        cadence.envoye(t)
        val r = ClientVoiture(p).direct(Charges.mesures(etat, nom(), horloge.maintenant()))
        if (r == Envoi.TropTot) cadence.tropTot(horloge.ecoule())
        note(!(r is Envoi.Echec && r.raison == "hors ligne"))
    }

    override fun trajet(t: Trajet) { Elements.trajet(t, nom(), horloge.maintenant())?.let(file::ajoute) }
    override fun defauts(d: Defauts) { file.ajoute(Elements.defauts(d, nom(), horloge.maintenant())) }
    override fun effacement(d: Defauts?, e: Effacement) { file.ajoute(Elements.effacement(d, e, nom(), horloge.maintenant())) }

    /** Un geste du carnet : mis dans la file, il part quand Igor répond. */
    fun geste(g: Geste) { file.ajoute(Elements.geste(g, horloge.maintenant())) }

    /** Un recalage du kilométrage : mis dans la file ; rend l'identifiant de l'élément, ou null s'il n'y est pas entré. */
    fun kilometrage(km: Int): String? = Elements.kilometrage(km, horloge.maintenant())?.takeIf(file::ajoute)?.id

    /** Le plein saisi sur l'autoradio ; null : hors bornes ou file pleine. */
    fun plein(litres: Double, prixLitre: Double?, km: Int): String? =
        Elements.plein(litres, prixLitre, km, horloge.maintenant())?.takeIf(file::ajoute)?.id

    override fun file(): EtatFile = etatTenu()

    /** « Oublier cet appareil » : la file est vidée, pour que rien de cette voiture ne parte vers le site appairé ensuite. */
    fun oublie() { file.vide(); _joint.value = null; _echecs.value = 0; premierEchec = null }

    override suspend fun envoieFile(): EtatFile {
        val p = porte() ?: return file.etat()
        file.envoie(ClientVoiture(p)::element).also { note(!it.horsLigne) }
        return etatTenu()
    }
}
