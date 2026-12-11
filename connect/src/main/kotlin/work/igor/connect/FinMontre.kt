// Igor Connect (AGPL-3.0, voir LICENSE) : les fonctions de la montre de montre-fin § 4, côté pilote.
package work.igor.connect

import kotlinx.coroutines.CancellationException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import work.igor.connect.contrat.AgendaMontre
import work.igor.connect.contrat.ChercherMontre
import work.igor.connect.contrat.DeConnect
import work.igor.connect.contrat.EnvoiMontreEtat
import work.igor.connect.contrat.EnvoyerAlarmes
import work.igor.connect.contrat.EnvoyerPoints
import work.igor.connect.contrat.OublierPosition
import work.igor.connect.contrat.PositionTelephone
import work.igor.connect.contrat.QuoiEnvoi
import work.igor.connect.contrat.RaisonParcours
import work.igor.connect.contrat.VersConnect
import work.igor.connect.fit.PointsFit
import work.igor.connect.fit.ReglagesFit
import work.igor.connect.montre.Session
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Les points (fichier Locations), les alarmes (fichier Settings), « trouver la montre », l'agenda et la position du
 * téléphone, pour [Pilote] (gardé à part pour ne pas grossir Pilote.kt). Igor reçoit un [EnvoiMontreEtat] par envoi.
 * L'agenda et la position ne sont gardés qu'en mémoire, et donnés à chaque nouvelle session ; [oublier] les efface.
 * [envoiEnCours] est celui des parcours : un seul fichier vers la montre à la fois.
 */
internal class FinMontre(
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    private val journal: Journal,
    private val horloge: () -> Long,
    private val session: () -> Session?,
    private val envoiEnCours: AtomicBoolean,
    private val envoyer: (DeConnect) -> Unit,
) {
    @Volatile private var agenda: AgendaMontre? = null
    @Volatile private var position: PositionTelephone? = null
    @Volatile private var positionPermise = true

    /** Traite [o] s'il est de montre-fin ; false sinon. */
    fun traiter(o: VersConnect): Boolean {
        when (o) {
            is EnvoyerPoints -> envoyerFichier(o.id, QuoiEnvoi.POINTS) { s ->
                if (o.points.isEmpty()) return@envoyerFichier RaisonParcours.INVALIDE
                val fit = PointsFit.construis(o.points, horloge() / 1000)
                if (!PointsFit.relis(fit, o.points)) RaisonParcours.INVALIDE else if (s == null) RaisonParcours.MONTRE_ABSENTE else s.envoyerPoints(fit)
            }
            is EnvoyerAlarmes -> envoyerFichier(o.id, QuoiEnvoi.ALARMES) { s ->
                if (o.alarmes.isEmpty()) return@envoyerFichier RaisonParcours.INVALIDE
                val fit = ReglagesFit.construis(o.alarmes, null, horloge() / 1000)
                if (!ReglagesFit.relis(fit, o.alarmes)) RaisonParcours.INVALIDE else if (s == null) RaisonParcours.MONTRE_ABSENTE else s.envoyerReglages(fit)
            }
            is ChercherMontre -> scope.launch(io) {
                val raison = try {
                    val s = session()
                    if (s == null) RaisonParcours.MONTRE_ABSENTE else s.chercher(o.actif)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    RaisonParcours.COUPURE
                }
                if (raison == null && o.actif) journal.note(Evenement.MontreCherchee)
                envoyer(EnvoiMontreEtat(o.id, QuoiEnvoi.TROUVER, raison == null, raison))
            }
            is AgendaMontre -> {
                agenda = o
                session()?.donnerAgenda(o)
            }
            is PositionTelephone -> {
                position = o
                positionPermise = true
                session()?.donnerPosition(o, true)
            }
            OublierPosition -> {
                position = null
                positionPermise = false
                session()?.donnerPosition(null, false)
            }
            else -> return false
        }
        return true
    }

    /** Une nouvelle session : ce qu'Igor a donné pendant l'absence de la montre. */
    fun nouvelleSession(s: Session) {
        s.donnerAgenda(agenda)
        s.donnerPosition(position, positionPermise)
    }

    fun oublier() {
        agenda = null
        position = null
        positionPermise = true
    }

    /** Un fichier vers la montre : [faire] rend null si c'est fait, sinon une raison de [RaisonParcours]. */
    private fun envoyerFichier(id: String, quoi: String, faire: suspend (Session?) -> String?) {
        if (!envoiEnCours.compareAndSet(false, true)) {
            envoyer(EnvoiMontreEtat(id, quoi, false, RaisonParcours.OCCUPE))
            return
        }
        scope.launch(io) {
            try {
                val raison = try {
                    faire(session())
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    RaisonParcours.INVALIDE
                }
                journal.note(
                    when {
                        raison != null -> Evenement.EnvoiMontreRefuse
                        quoi == QuoiEnvoi.POINTS -> Evenement.PointsEnvoyes
                        else -> Evenement.AlarmesEnvoyees
                    },
                )
                envoyer(EnvoiMontreEtat(id, quoi, raison == null, raison))
            } finally {
                envoiEnCours.set(false)
            }
        }
    }
}
