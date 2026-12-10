package work.igor.telephone.montre

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.montre.PointTrace
import work.igor.commun.montre.parcours.LectureGpx
import work.igor.commun.montre.parcours.PointsParcours
import work.igor.commun.montre.parcours.ResumeParcours
import work.igor.commun.montre.parcours.Simplification
import work.igor.connect.contrat.EnvoyerParcours
import work.igor.connect.contrat.EtapeParcours
import work.igor.connect.contrat.ParcoursEtat
import work.igor.connect.contrat.PointsFichier
import work.igor.connect.contrat.RaisonParcours
import java.util.Locale

/** Ce que montre l'écran « Envoyer à la montre ». */
sealed interface EtatEnvoi {
    /** Le fichier est en lecture. */
    data object Lecture : EtatEnvoi

    data class Apercu(
        val resume: ResumeParcours,
        val nom: String,
        val virages: Boolean,
        val traces: Int,
        /** Les étapes possibles (une seule si le parcours tient en un envoi). */
        val etapes: List<IntRange>,
        /** Le parcours dépasse [Simplification.ETAPE_MAX] points : l'écran propose de le couper. */
        val choixEtapes: Boolean,
        /** Couper en étapes (proposé par défaut quand le parcours est long). */
        val couper: Boolean,
        /** Faux quand le parcours dépasse ce qu'un seul envoi peut porter ([EnvoyerParcours.POINTS_MAX]). */
        val enEntierPossible: Boolean,
        /** Le dessin de l'aperçu (400 points au plus). */
        val trace: List<PointTrace>,
    ) : EtatEnvoi {
        val texteTraces: String? get() = if (traces > 1) "1er tracé sur $traces" else null
        val texteEtapes: String? get() = if (choixEtapes) "Ce parcours est très long (${milliers(resume.points)} points). Le couper en ${etapes.size} étapes ?" else null
    }

    /** [etape] de 1 à [sur]. */
    data class Envoi(val pourcent: Int, val etape: Int, val sur: Int) : EtatEnvoi
    data object Fini : EtatEnvoi
    data class Refus(val texte: String, val reessayable: Boolean) : EtatEnvoi
}

private fun milliers(n: Int): String = String.format(Locale.US, "%,d", n).replace(',', ' ')

/**
 * L'envoi d'un parcours à la montre, sans Android (essayé sur la JVM) : la lecture du GPX donne l'aperçu (tracé
 * simplifié à 3 m), puis chaque étape part à son tour par [envoyer] ; les [ParcoursEtat] de Connect font avancer
 * l'écran. 60 s sans nouvelle de Connect pendant un envoi : il est sans doute trop ancien pour comprendre.
 */
class EnvoiParcours(
    private val envoyer: (EnvoyerParcours, ByteArray) -> Boolean,
    private val nouvelId: () -> String,
    private val horloge: () -> Long,
) {
    private val _etat = MutableStateFlow<EtatEnvoi>(EtatEnvoi.Lecture)
    val etat: StateFlow<EtatEnvoi> = _etat.asStateFlow()

    private var points: PointsParcours? = null
    private var apercu: EtatEnvoi.Apercu? = null
    private var parts: List<IntRange> = emptyList()
    private var partEnCours = 0
    private var idEnCours: String? = null
    private var dernierSigne = 0L

    /** Long (simplification d'un gros tracé) : à appeler hors du fil de l'écran. */
    @Synchronized fun lu(l: LectureGpx) {
        when (l) {
            is LectureGpx.Refus -> _etat.value = EtatEnvoi.Refus(l.raison.texte, false)
            is LectureGpx.Ok -> {
                val p = Simplification.simplifie(l.points)
                points = p
                val etapes = Simplification.etapes(p)
                if (etapes.size > ETAPES_MAX) {
                    _etat.value = EtatEnvoi.Refus("Ce parcours est trop long pour la montre (plus de $ETAPES_MAX étapes).", false)
                    return
                }
                val long = etapes.size > 1
                montre(EtatEnvoi.Apercu(
                    resume = Simplification.resume(p),
                    nom = Simplification.nomCourt(l.nom, ""),
                    virages = true,
                    traces = l.traces,
                    etapes = etapes,
                    choixEtapes = long,
                    couper = long,
                    enEntierPossible = p.taille <= EnvoyerParcours.POINTS_MAX,
                    trace = dessin(p),
                ))
            }
        }
    }

    @Synchronized fun nom(s: String) = apercu?.let { montre(it.copy(nom = Simplification.nomCourt(s, ""))) }

    @Synchronized fun virages(v: Boolean) = apercu?.let { montre(it.copy(virages = v)) }

    /** Couper en étapes, ou envoyer en entier (seulement si un envoi peut tout porter). */
    @Synchronized fun couper(c: Boolean) = apercu?.let { montre(it.copy(couper = c || !it.enEntierPossible)) }

    @Synchronized fun envoyer() {
        val a = apercu ?: return
        val p = points ?: return
        parts = if (a.couper && a.etapes.size > 1) a.etapes else listOf(0 until p.taille)
        partEnCours = 0
        lance()
    }

    /** Après une coupure : l'étape en cours repart du début ; celles déjà arrivées ne repartent pas. */
    @Synchronized fun reessayer() {
        val r = _etat.value as? EtatEnvoi.Refus ?: return
        if (!r.reessayable) return
        if (parts.isEmpty()) envoyer() else lance()
    }

    @Synchronized fun recu(e: ParcoursEtat) {
        if (e.id != idEnCours || _etat.value !is EtatEnvoi.Envoi) return
        dernierSigne = horloge()
        when (e.etape) {
            EtapeParcours.Envoi -> _etat.value = EtatEnvoi.Envoi(e.pourcent.coerceIn(0, 99), partEnCours + 1, parts.size)
            EtapeParcours.Envoye -> {
                partEnCours++
                if (partEnCours >= parts.size) { idEnCours = null; _etat.value = EtatEnvoi.Fini } else lance()
            }
            EtapeParcours.Refuse -> {
                idEnCours = null
                val r = e.raison ?: RaisonParcours.INVALIDE
                _etat.value = EtatEnvoi.Refus(texteRaison(r), r in REESSAYABLES)
            }
        }
    }

    /** À appeler régulièrement pendant l'envoi (chaque seconde). */
    @Synchronized fun tic() {
        if (_etat.value is EtatEnvoi.Envoi && horloge() - dernierSigne >= SILENCE_MS) {
            idEnCours = null
            _etat.value = EtatEnvoi.Refus(SILENCE, true)
        }
    }

    private fun montre(a: EtatEnvoi.Apercu) { apercu = a; _etat.value = a }

    private fun lance() {
        val a = apercu ?: return
        val p = points ?: return
        val r = parts[partEnCours]
        val t = p.tranche(r)
        val base = Simplification.nomCourt(a.nom)
        val id = nouvelId()
        val m = EnvoyerParcours(id, nomEtape(base, partEnCours + 1, parts.size), a.virages, t.taille)
        idEnCours = id
        dernierSigne = horloge()
        _etat.value = EtatEnvoi.Envoi(0, partEnCours + 1, parts.size)
        if (!envoyer(m, PointsFichier.ecris(t.lat, t.lon, t.ele))) {
            idEnCours = null
            _etat.value = EtatEnvoi.Refus(INJOIGNABLE, true)
        }
    }

    companion object {
        const val SILENCE_MS = 60_000L
        /** Au-delà, la mémoire des parcours de la montre se remplirait d'un seul coup. */
        const val ETAPES_MAX = 15
        const val SILENCE = "Igor Connect ne répond pas : mettez-le à jour."
        const val INJOIGNABLE = "Igor Connect n'est pas joignable : ouvrez-le, puis réessayez."
        private val REESSAYABLES = setOf(RaisonParcours.COUPURE, RaisonParcours.OCCUPE, RaisonParcours.MONTRE_ABSENTE)

        fun texteRaison(r: String): String = when (r) {
            RaisonParcours.MONTRE_ABSENTE -> "La montre n'est pas connectée."
            RaisonParcours.NON_PRIS -> "Votre montre n'accepte pas les parcours."
            RaisonParcours.OCCUPE -> "Un envoi est déjà en cours."
            RaisonParcours.COUPURE -> "La liaison a été coupée : rien n'est abîmé, réessayez."
            RaisonParcours.MONTRE_REFUSE -> "La montre a refusé ce parcours."
            else -> "Ce parcours n'a pas pu être préparé."
        }

        /** « nom k » dans les 15 caractères de la montre (le nom est raccourci, jamais le numéro). */
        fun nomEtape(nom: String, k: Int, sur: Int): String {
            if (sur <= 1) return nom
            val suffixe = " $k"
            val cp = nom.codePoints().toArray()
            val garde = (EnvoyerParcours.NOM_MAX - suffixe.length).coerceAtLeast(1)
            return String(cp, 0, minOf(cp.size, garde)).trimEnd() + suffixe
        }

        /** Au plus 400 points pour le dessin, le premier et le dernier gardés. */
        fun dessin(p: PointsParcours): List<PointTrace> {
            val n = p.taille
            if (n == 0) return emptyList()
            val pas = maxOf(1, (n + 399) / 400)
            val idx = (0 until n step pas).toMutableList()
            if (idx.last() != n - 1) idx += n - 1
            return idx.mapIndexed { k, i -> PointTrace(i, p.lat[i], p.lon[i], if (idx.size == 1) 1.0 else k.toDouble() / (idx.size - 1)) }
        }
    }
}
