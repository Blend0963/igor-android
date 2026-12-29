package work.igor.voiture.portail

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import work.igor.commun.Porte
import work.igor.commun.SiteException

/**
 * Le portail que l'interphone commande : l'application le demande au site d'Igor (`/site/app/interphone`), qui parle seul
 * au service du fabricant. Le bouton n'existe que si le site dit l'interphone réglé et cet appareil autorisé.
 *
 * Un ordre part une seule fois : jamais répété, jamais gardé pour plus tard. « Émis » veut dire que l'interphone a
 * accepté ; personne ne sait si le portail a bougé.
 *
 * [lecture], [ordre] : la porte signée du site (null : non appairé), la seconde assez patiente pour une ouverture.
 */
class PortailInterphone(private val lecture: () -> Porte?, private val ordre: () -> Porte?, private val signale: (String) -> Unit) {
    private val _vu = MutableStateFlow<PortailVu?>(null)
    /** Le bouton ; null : pas de bouton. */
    val vu: StateFlow<PortailVu?> = _vu.asStateFlow()
    /** Change quand l'appareil est oublié : une réponse de l'ancien site ne ramène pas le bouton. */
    private var tour = 0

    /** Demande au site si le bouton existe. Hors ligne ou en panne : rien ne change. */
    suspend fun relit() {
        val avant = synchronized(this) { tour }
        val r = try { (lecture() ?: return).appel("GET", CHEMIN, null) } catch (e: CancellationException) { throw e } catch (_: Exception) { return }
        val o = if (r.status == 200) objet(r.body) ?: return else null
        if (o == null && r.status != 403 && r.status != 404) return
        val regle = (o?.get("regle") as? JsonPrimitive)?.booleanOrNull == true
        val nom = (o?.get("nom") as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?.filterNot { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() }?.trim()?.take(NOM_MAX)?.ifEmpty { null }
        synchronized(this) {
            if (tour != avant) return
            val v = _vu.value
            _vu.value = if (!regle) null else PortailVu(PortailVu.INTERPHONE, nom, v?.etat ?: EtatPortail.Pret)
        }
    }

    /** L'ordre, déjà confirmé à l'écran. Sans effet si un autre est en cours ou si son résultat est encore montré. */
    suspend fun ouvre() {
        val mien = synchronized(this) {
            val v = _vu.value
            if (v == null || v.etat != EtatPortail.Pret) return
            _vu.value = v.copy(etat = EtatPortail.Envoi)
            tour
        }
        var fin = EtatPortail.Echec
        try {
            val p = ordre()
            var pasParti = false
            val r = p?.let {
                try { it.appel("POST", "$CHEMIN/ouvrir", VIDE) } catch (e: CancellationException) { throw e } catch (e: Exception) { pasParti = jamaisParti(e); null }
            }
            fin = when {
                p == null -> EtatPortail.Echec.also { signale("Cet autoradio n'est pas appairé à Igor.") }
                pasParti -> EtatPortail.Echec.also { signale("Igor est hors ligne : l'ordre n'est pas parti.") }
                // L'ordre est peut-être parti : on ne dit pas qu'il a échoué.
                r == null -> EtatPortail.SansReponse.also { signale(SANS_REPONSE) }
                r.status == 200 -> EtatPortail.Emis
                r.status == 409 || r.status == 429 -> EtatPortail.Attendre
                else -> {
                    val mot = (objet(r.body)?.get("error") as? JsonPrimitive)?.takeIf { it.isString }?.content
                    signale(phrase(r.status, mot))
                    if (r.status == 502 && mot == "delai") EtatPortail.SansReponse else EtatPortail.Echec
                }
            }
            montre(mien, fin)
            delay(MONTRE_MS)
        } finally { montre(mien, EtatPortail.Pret) }
    }

    /** L'appareil est oublié : plus de bouton. */
    fun oublie() { synchronized(this) { tour++; _vu.value = null } }

    private fun montre(mien: Int, e: EtatPortail) { synchronized(this) { if (tour == mien) _vu.value = _vu.value?.copy(etat = e) } }

    companion object {
        const val CHEMIN = "/site/app/interphone"
        const val MONTRE_MS = 4_000L
        const val NOM_MAX = 20
        private const val SANS_REPONSE = "Portail : pas de réponse à temps. L'ordre est peut-être passé."
        private val VIDE = "{}".encodeToByteArray()
        private fun objet(t: String): JsonObject? = runCatching { Json.parseToJsonElement(t) as? JsonObject }.getOrNull()

        /** Aucune connexion, ou refus du client avant l'envoi : rien n'a pu ouvrir. Un délai dépassé, lui, ne dit rien. */
        private fun jamaisParti(e: Exception): Boolean =
            e is SiteException || e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.NoRouteToHostException

        /** Une phrase pour chaque refus ; le mot du site n'est jamais recopié à l'écran. */
        internal fun phrase(statut: Int, mot: String?): String = when (statut) {
            401, 403 -> "Cet autoradio n'a pas le droit d'ouvrir ce portail."
            404 -> "Igor doit être mis à jour pour ouvrir ce portail."
            503 -> "L'interphone n'est pas réglé dans Igor."
            502 -> when (mot) {
                "expiree" -> "Le certificat de l'interphone a expiré."
                "refusee", "identite" -> "L'interphone ne reconnaît plus Igor : appairage à refaire."
                "injoignable" -> "Le service de l'interphone est hors ligne."
                "occupee" -> "L'interphone est déjà en communication."
                "rejetee" -> "L'interphone a refusé l'ouverture."
                "delai" -> SANS_REPONSE
                else -> "L'ouverture du portail a échoué."
            }
            else -> "L'ouverture du portail a échoué."
        }
    }
}
