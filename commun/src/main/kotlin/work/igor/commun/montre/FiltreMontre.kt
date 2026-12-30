package work.igor.commun.montre

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** Les sortes de notifications du téléphone, pour les réglages de la montre (croquis 84, écran 11). */
enum class SorteNotif { Appel, Message, Agenda, Igor, Autre }

/** Une notification du téléphone, réduite à ce que le filtre regarde (jamais son texte). */
data class NotifPhone(
    val app: String,
    val sorte: SorteNotif,
    /** De l'un des contacts favoris (étoilés) du téléphone. */
    val favori: Boolean = false,
    /** Elle propose une réponse rapide (une saisie libre). */
    val repondable: Boolean = false,
)

/** Ce que vit la personne au moment de la notification. [minuteDuJour] : 0 à 1439, heure locale. */
data class Contexte(val minuteDuJour: Int, val enSeance: Boolean = false, val enVoiture: Boolean = false)

/**
 * Les réglages de la montre gardés sur le téléphone : ce qui part à la montre, les filtres d'Igor, la synchronisation
 * et les alertes du téléphone. Les seuils des alertes sont sur le site ([ReglagesSite]).
 */
data class ReglagesMontre(
    /** « Messages, SMS, appels ». */
    val messages: Boolean = true,
    /** « Agenda (rappels) ». */
    val agenda: Boolean = true,
    /** « Toutes les autres applications ». */
    val autres: Boolean = false,
    /** Les autres applications choisies une à une (paquets), quand [autres] est éteint. */
    val applications: Set<String> = emptySet(),
    /** « Réponses rapides (Oui, Non, Plus tard…) ». */
    val reponsesRapides: Boolean = true,
    val filtreNuit: Boolean = true,
    /** La nuit, en minutes depuis minuit (22 h à 7 h par défaut). */
    val nuitDebut: Int = 22 * 60,
    val nuitFin: Int = 7 * 60,
    val filtreSport: Boolean = true,
    val filtreVoiture: Boolean = true,
    /** Synchroniser la montre toutes les 5, 15, 30 ou 60 minutes. */
    val synchroMin: Int = 15,
    // Les alertes du téléphone (croquis 84, écran 4), réglables une par une.
    val alertePouls: Boolean = true,
    val alerteNuit: Boolean = true,
    val alerteSeance: Boolean = true,
    val alerteMontre: Boolean = true,
    /** La montre vibre aussi pour une alerte. */
    val vibrer: Boolean = false,
    // M2 : ce que la montre fait de plus.
    /** La météo d'igor-geo, donnée à la montre (à la connexion, toutes les 30 min, à sa demande). */
    val meteo: Boolean = true,
    /** Ce qui joue sur le téléphone, et les commandes de la montre. */
    val musique: Boolean = true,
    /** « Trouver le téléphone » lancé de la montre fait sonner le téléphone. */
    val trouverTelephone: Boolean = true,
    /** Les flèches du guidage d'Explorer, une notification par manœuvre. */
    val flechesGuidage: Boolean = true,
    /** La maison au poignet : une notification « La maison » avec les actions des tuiles choisies. */
    val maisonPoignet: Boolean = false,
    /** Les tuiles choisies (entités), [MaisonPoignet.MAX] au plus, jamais une serrure ni l'alarme. */
    val maisonTuiles: List<String> = emptyList(),
    /** Les questions toutes faites de la notification « Igor » ([QuestionsPoignet]) ; vide : pas de notification. */
    val questions: List<String> = QuestionsPoignet.DEFAUTS,
) {
    fun json(): String = buildJsonObject {
        put("messages", messages); put("agenda", agenda); put("autres", autres)
        put("applications", JsonArray(applications.sorted().map(::JsonPrimitive)))
        put("reponsesRapides", reponsesRapides); put("filtreNuit", filtreNuit); put("nuitDebut", nuitDebut); put("nuitFin", nuitFin)
        put("filtreSport", filtreSport); put("filtreVoiture", filtreVoiture); put("synchroMin", synchroMin)
        put("alertePouls", alertePouls); put("alerteNuit", alerteNuit); put("alerteSeance", alerteSeance); put("alerteMontre", alerteMontre)
        put("vibrer", vibrer)
        put("meteo", meteo); put("musique", musique); put("trouverTelephone", trouverTelephone); put("flechesGuidage", flechesGuidage)
        put("maisonPoignet", maisonPoignet); put("maisonTuiles", JsonArray(maisonTuiles.map(::JsonPrimitive)))
        put("questions", JsonArray(questions.map(::JsonPrimitive)))
    }.toString()

    companion object {
        val SYNCHROS = listOf(5, 15, 30, 60)
        val REPONSES = listOf("Oui", "Non", "Plus tard")

        /** Relu avec tolérance : un champ absent ou faux prend sa valeur par défaut ; jamais d'exception. */
        fun lis(s: String?): ReglagesMontre {
            val d = ReglagesMontre()
            val o = try { s?.let { Json.parseToJsonElement(it) as? JsonObject } } catch (_: Exception) { null } ?: return d
            fun b(k: String, v: Boolean) = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: v
            fun minute(k: String, v: Int) = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in 0 until 24 * 60 } ?: v
            val apps = (o["applications"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.takeIf { a -> a.length <= 200 } }
                ?.take(200)?.toSet() ?: d.applications
            return ReglagesMontre(
                messages = b("messages", d.messages), agenda = b("agenda", d.agenda), autres = b("autres", d.autres), applications = apps,
                reponsesRapides = b("reponsesRapides", d.reponsesRapides), filtreNuit = b("filtreNuit", d.filtreNuit),
                nuitDebut = minute("nuitDebut", d.nuitDebut), nuitFin = minute("nuitFin", d.nuitFin),
                filtreSport = b("filtreSport", d.filtreSport), filtreVoiture = b("filtreVoiture", d.filtreVoiture),
                synchroMin = (o["synchroMin"] as? JsonPrimitive)?.intOrNull?.takeIf { it in SYNCHROS } ?: d.synchroMin,
                alertePouls = b("alertePouls", d.alertePouls), alerteNuit = b("alerteNuit", d.alerteNuit),
                alerteSeance = b("alerteSeance", d.alerteSeance), alerteMontre = b("alerteMontre", d.alerteMontre), vibrer = b("vibrer", d.vibrer),
                meteo = b("meteo", d.meteo), musique = b("musique", d.musique), trouverTelephone = b("trouverTelephone", d.trouverTelephone),
                flechesGuidage = b("flechesGuidage", d.flechesGuidage), maisonPoignet = b("maisonPoignet", d.maisonPoignet),
                maisonTuiles = (o["maisonTuiles"] as? JsonArray)?.let { l ->
                    MaisonPoignet.garde(l.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content })
                } ?: d.maisonTuiles,
                questions = (o["questions"] as? JsonArray)?.let { l ->
                    QuestionsPoignet.garde(l.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content })
                } ?: d.questions,
            )
        }
    }
}

/** Est-on dans la nuit réglée (qui peut passer minuit) ? */
fun estNuit(minuteDuJour: Int, r: ReglagesMontre): Boolean =
    if (r.nuitDebut <= r.nuitFin) minuteDuJour >= r.nuitDebut && minuteDuJour < r.nuitFin
    else minuteDuJour >= r.nuitDebut || minuteDuJour < r.nuitFin

/**
 * La notification part-elle à la montre ? D'abord les réglages par sorte (croquis 84, écran 11), puis les filtres
 * d'Igor :
 * - en voiture : rien (l'autoradio s'en charge) ;
 * - en séance de sport : les appels seulement ;
 * - la nuit : seulement les appels et messages des contacts favoris, et les alertes d'Igor.
 */
fun passe(notif: NotifPhone, reglages: ReglagesMontre, contexte: Contexte): Boolean {
    val voulue = when (notif.sorte) {
        SorteNotif.Appel, SorteNotif.Message -> reglages.messages
        SorteNotif.Agenda -> reglages.agenda
        SorteNotif.Igor -> true
        SorteNotif.Autre -> reglages.autres || notif.app in reglages.applications
    }
    if (!voulue) return false
    if (reglages.filtreVoiture && contexte.enVoiture) return false
    if (reglages.filtreSport && contexte.enSeance) return notif.sorte == SorteNotif.Appel
    if (reglages.filtreNuit && estNuit(contexte.minuteDuJour, reglages)) {
        return notif.sorte == SorteNotif.Igor || (notif.favori && (notif.sorte == SorteNotif.Appel || notif.sorte == SorteNotif.Message))
    }
    return true
}

/** Ce que dit une notification d'Android d'elle-même ; [style] : le nom de sa mise en forme ; [session] : elle porte une session de lecture. */
data class SignesNotif(val enCours: Boolean = false, val resume: Boolean = false, val categorie: String? = null, val style: String? = null, val session: Boolean = false) {
    /**
     * La musique en cours, de n'importe quel lecteur. En pause, elle n'est plus « en cours » pour Android : sans ce
     * signe, chaque pause la faisait partir à la montre.
     */
    val musique: Boolean get() = categorie == "transport" || session || style.orEmpty().substringAfterLast('$').let { it == "MediaStyle" || it == "DecoratedMediaCustomViewStyle" }
}

/** Peut-elle seulement être relayée ? Jamais la musique, un résumé de groupe ni une permanente, sauf un appel qui sonne. */
fun partirait(n: SignesNotif): Boolean = !n.resume && !n.musique && (!n.enCours || n.categorie == "call")

/** Les réponses rapides proposées sur la montre : seulement si la notification en a une et si le réglage le veut. */
fun reponses(notif: NotifPhone, reglages: ReglagesMontre): List<String> =
    if (notif.repondable && reglages.reponsesRapides) ReglagesMontre.REPONSES else emptyList()

/** Les applications de messages les plus courantes, quand elles ne disent pas leur catégorie. */
private val MESSAGERIES = setOf(
    "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging", "org.thoughtcrime.securesms",
    "com.whatsapp", "org.telegram.messenger", "com.facebook.orca", "com.android.messaging",
)
private val AGENDAS = setOf("com.google.android.calendar", "com.samsung.android.calendar", "com.android.calendar", "org.fossify.calendar")

/** La sorte d'une notification, d'après sa catégorie d'Android, son paquet, et si elle vient d'Igor lui-même ([propre]). */
fun sorteDe(paquet: String, categorie: String?, propre: Boolean): SorteNotif = when {
    propre -> SorteNotif.Igor
    categorie == "call" || categorie == "missed_call" -> SorteNotif.Appel
    categorie == "msg" || paquet in MESSAGERIES -> SorteNotif.Message
    categorie == "event" || categorie == "reminder" || paquet in AGENDAS -> SorteNotif.Agenda
    else -> SorteNotif.Autre
}
