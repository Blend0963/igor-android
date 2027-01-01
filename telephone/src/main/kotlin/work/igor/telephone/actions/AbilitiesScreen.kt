package work.igor.telephone.actions

import work.igor.theme.defileSansCouper
import work.igor.theme.fondIgor
import work.igor.theme.verre
import work.igor.telephone.margeBas
import work.igor.telephone.margeHaut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.Capability
import work.igor.commun.explorer.Socle
import work.igor.commun.Trigger
import work.igor.telephone.Barlow
import work.igor.telephone.IgorColors
import work.igor.telephone.Toggle
import work.igor.telephone.socle.Liaison

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** Une capacité telle que l'écran la montre : voulue par la personne, permise par Android. */
data class AbilityRow(val capability: Capability, val on: Boolean, val granted: Boolean)

/** Ce que montre « Ce qu'Igor peut faire sur ce téléphone » (lu par l'activité ; dessiné tel quel dans les captures). */
data class AbilitiesInfo(
    val rows: List<AbilityRow>,
    val triggers: Map<Trigger, Boolean>,
    /** L'appareil Bluetooth de la voiture choisi (son nom), ou null. */
    val carName: String?,
    /** Le Wi-Fi de la maison choisi, ou null. */
    val homeSsid: String?,
    /** La connexion permanente : sans elle, rien n'arrive au téléphone. */
    val connection: Boolean,
    /** Combien d'applications ont leurs notifications ignorées (Home Assistant, le système… au départ). */
    val ignoredCount: Int = 0,
    /** Le socle : les trajets enregistrés en voiture ; la position permise ; l'affichage par-dessus permis. */
    val dockTrips: Boolean = true,
    val location: Boolean = false,
    val overlay: Boolean = false,
    /** L'adresse MAC de l'appareil choisi, montrée avec son nom pour le vérifier. */
    val carAddress: String? = null,
    /** Allumer et connecter le Bluetooth sur le socle, la voiture démarrée (allumé au départ). */
    val dockWireless: Boolean = true,
    /** Igor Liaison : absente, installée sans autorisation, prête. */
    val liaison: Liaison.Etat = Liaison.Etat.Absente,
    /** Le dernier ordre donné à Liaison et son résultat, en mots ; null s'il n'y en a pas eu. */
    val liaisonDernier: String? = null,
    /** Le socle et l'autoradio, vus par le téléphone en ce moment. */
    val monteeEtat: String? = null,
    /** Les chiffres de la batterie au dernier trajet sur le socle ; null : pas encore mesurés. */
    val charge: String? = null,
    /** « Baisser la luminosité quand la batterie baisse » (éteint au départ). */
    val baisseLuminosite: Boolean = false,
    /** « Lire mes messages dans la voiture » (éteint au départ). */
    val carMessages: Boolean = false,
    /** Ce que fait l'écouteur de notifications, en une phrase (`EtatEcouteur`) ; null : rien à dire. */
    val listener: String? = null,
)

/** Une ligne du choix des applications ignorées : son nom pour la personne, son paquet, ignorée ou non. */
data class IgnoredRow(val pkg: String, val label: String, val ignored: Boolean)

class AbilitiesActions(
    val onCapability: (Capability, Boolean) -> Unit = { _, _ -> },
    /** Allumée mais pas permise : redemander la permission, ou ouvrir le réglage d'Android. */
    val onGrant: (Capability) -> Unit = {},
    val onTrigger: (Trigger, Boolean) -> Unit = { _, _ -> },
    val onChooseCar: () -> Unit = {},
    val onUseCurrentWifi: () -> Unit = {},
    /** « Applications ignorées » : ouvrir leur choix. */
    val onIgnored: () -> Unit = {},
    val onDockTrips: (Boolean) -> Unit = {},
    val onGrantLocation: () -> Unit = {},
    val onDockWireless: (Boolean) -> Unit = {},
    val onOverlay: () -> Unit = {},
    val onBaisseLuminosite: (Boolean) -> Unit = {},
    val onCarMessages: (Boolean) -> Unit = {},
    val onBack: () -> Unit = {},
)

/** Les mots de chaque capacité, pour la personne. */
fun Capability.title(): String = when (this) {
    Capability.Contacts -> "Contacts"
    Capability.Calls -> "Appels"
    Capability.CallLog -> "Journal d'appels"
    Capability.Sms -> "SMS"
    Capability.Notifications -> "Notifications"
    Capability.Sound -> "Son"
    Capability.Timer -> "Minuteur et réveil"
    Capability.Calendar -> "Agenda"
    Capability.Media -> "Musique"
    Capability.Torch -> "Lampe torche"
    Capability.Apps -> "Ouvrir une application"
    Capability.Remote -> "Télécommande de l'autoradio"
}

fun Capability.detail(): String = when (this) {
    Capability.Contacts -> "Chercher un contact et ses numéros."
    Capability.Calls -> "Appeler (toujours après votre « oui »), répondre, raccrocher."
    Capability.CallLog -> "Qui a appelé, et quand."
    Capability.Sms -> "Lire les derniers reçus, en envoyer après votre « oui » (10 par heure au plus). Les codes à usage unique ne sont jamais lus."
    Capability.Notifications -> "Lire les 50 dernières (gardées en mémoire du téléphone seulement), y répondre après votre « oui », les effacer. Sans Home Assistant ni les notifications permanentes du système. L'accès s'accorde dans Android."
    Capability.Sound -> "Normal, vibreur, silencieux, ne pas déranger ; volumes. L'accès « Ne pas déranger » s'accorde dans Android."
    Capability.Timer -> "Par l'horloge d'Android ; le prochain réveil."
    Capability.Calendar -> "Lire les rendez-vous d'une période, en créer un."
    Capability.Media -> "Lecture, pause, suivant, précédent. Passe par l'accès aux notifications."
    Capability.Torch -> "L'allumer, l'éteindre."
    Capability.Apps -> "Ouvrir une application par son nom."
    Capability.Remote -> "L'autoradio peut piloter ce téléphone (appels, musique), seulement quand il est dans la voiture."
}

fun Trigger.title(): String = when (this) {
    Trigger.Car -> "Je monte en voiture"
    Trigger.Charger -> "Le téléphone est branché"
    Trigger.HomeWifi -> "Je suis sur le Wi-Fi de la maison"
    Trigger.Home -> "J'arrive ou je pars de la maison"
}

/**
 * « Ce qu'Igor peut faire sur ce téléphone » (téléphone seulement) : un
 * interrupteur par capacité, éteint par défaut, qui demande la permission
 * d'Android en s'allumant ; puis les déclencheurs, chacun à part.
 */
@Composable
fun AbilitiesView(info: AbilitiesInfo, actions: AbilitiesActions) {
    Column(Modifier.fillMaxSize().fondIgor().margeHaut().margeBas(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().defileSansCouper().padding(16.dp)) {
            Text("‹  Ce qu'Igor peut faire sur ce téléphone", style = style.copy(fontSize = 20.sp),
                modifier = Modifier.clickable(role = Role.Button, onClick = actions.onBack).padding(vertical = 8.dp))
            Text("Tout est éteint au départ. Allumé, Igor ne s'en sert que quand vous le lui demandez ; un appel, un SMS ou une réponse attend votre « oui », et laisse une notification.",
                style = style.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.padding(top = 4.dp))
            if (!info.connection) Warn("Fonctionne avec la connexion permanente : activez « Rester connecté à Igor » dans les réglages.")

            Section("Capacités")
            for (r in info.rows) {
                val missing = r.on && !r.granted
                Toggle(r.capability.title(), r.on, { actions.onCapability(r.capability, it) },
                    detail = if (missing) "Permission d'Android manquante : touchez « Accorder » ci-dessous." else r.capability.detail())
                if (missing) Link("Accorder : ${r.capability.title()}") { actions.onGrant(r.capability) }
                if (r.capability == Capability.Notifications && r.on) {
                    info.listener?.let { Text(it, style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 4.dp)) }
                    Link("Applications ignorées (${info.ignoredCount})", actions.onIgnored)
                    Toggle("Lire mes messages dans la voiture", info.carMessages, actions.onCarMessages,
                        detail = "Téléphone dans la voiture, l'autoradio annonce vos derniers messages et les lit à voix haute ; vous pouvez répondre à la voix " +
                            "(seulement les applications qui ont la réponse rapide, comme WhatsApp ou Messages). Les messages passent par le site d'Igor en mémoire seulement, " +
                            "jamais enregistrés. Il faut aussi « Télécommande de l'autoradio ».")
                    if (info.carMessages && info.rows.none { it.capability == Capability.Remote && it.on })
                        Warn("Allumez aussi « Télécommande de l'autoradio » : sans elle, rien ne part vers l'autoradio.")
                    if (info.carMessages && info.triggers[Trigger.Car] != true)
                        Warn("Allumez aussi « Je monte en voiture » : sans ce déclencheur, Igor ne transmet pas les messages à l'autoradio.")
                }
                if (r.capability == Capability.Remote && r.on && info.carName == null && info.carAddress == null) {
                    Warn("La télécommande ne marche que dans la voiture : son appareil Bluetooth est à choisir.")
                    Link("Choisir l'appareil de la voiture", actions.onChooseCar)
                } else if (r.capability == Capability.Remote && r.on && info.triggers[Trigger.Car] != true)
                    Warn("Allumez aussi « Je monte en voiture » : sans ce déclencheur, l'autoradio montre l'appel et la musique, mais ne commande pas le téléphone.")
            }

            Section("Prévenir Igor quand…")
            for (t in Trigger.entries) {
                val on = info.triggers[t] == true
                val detail = when (t) {
                    Trigger.Car -> Socle.appareil(info.carName, info.carAddress)?.let { "Le Bluetooth se connecte à $it. Éteint, l'autoradio voit le téléphone, sans pouvoir le commander." } ?: "Choisissez l'appareil Bluetooth de la voiture."
                    Trigger.Charger -> "Branché ou débranché."
                    Trigger.HomeWifi -> info.homeSsid?.let { "Wi-Fi « $it »." } ?: "Choisissez le Wi-Fi de la maison (celui où vous êtes)."
                    Trigger.Home -> "Déduit du Wi-Fi de la maison : arrivée dès qu'il est là, départ après 5 minutes sans lui."
                }
                Toggle(t.title(), on, { actions.onTrigger(t, it) }, detail = detail)
                when (t) {
                    Trigger.Car -> if (on || info.carAddress != null) Link(if (info.carName == null) "Choisir l'appareil de la voiture" else "Changer d'appareil", actions.onChooseCar)
                    // Le choix du Wi-Fi sous le premier des deux qui est allumé.
                    Trigger.HomeWifi, Trigger.Home -> if (on && (t == Trigger.HomeWifi || info.triggers[Trigger.HomeWifi] != true))
                        Link(if (info.homeSsid == null) "Utiliser le Wi-Fi actuel" else "Remplacer par le Wi-Fi actuel", actions.onUseCurrentWifi)
                    else -> {}
                }
            }
            Text("Android ne donne le nom du Wi-Fi qu'avec l'accès à la position (« Toujours autoriser » pour qu'il le donne application fermée). Igor ne s'en sert pas pour autre chose.",
                style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 8.dp))
            Text("Ces déclencheurs sont envoyés à Igor : on peut y attacher des consignes.",
                style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp))

            Section("Monter en voiture")
            Toggle("Allumer et connecter le Bluetooth quand le téléphone est sur le socle et la voiture démarrée", info.dockWireless, actions.onDockWireless,
                detail = "Posé sur un chargeur sans fil pendant que la voiture ou son autoradio démarre (Igor le dit au téléphone), le téléphone " +
                    "allume son Bluetooth et se connecte à la voiture, une fois par passage sur le socle. C'est cette connexion qui dit « dans la voiture ».")
            if (info.dockWireless) {
                val appareil = Socle.appareil(info.carName, info.carAddress)
                if (appareil != null) Text("Appareil Bluetooth de la voiture : $appareil", style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp))
                else { Warn("Choisissez l'appareil Bluetooth de la voiture."); Link("Choisir l'appareil de la voiture", actions.onChooseCar) }
                when (info.liaison) {
                    Liaison.Etat.Prete -> Text("Igor Liaison est installée : elle allume le Bluetooth et demande la connexion.",
                        style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp))
                    Liaison.Etat.NonAutorisee -> Warn("Igor Liaison est installée mais n'accepte pas les ordres d'Igor : les deux applications doivent venir " +
                        "de la même publication (l'ordre d'installation ne compte pas). Réinstallez Igor Liaison depuis la même publication qu'Igor.")
                    Liaison.Etat.Absente -> Warn("Igor Liaison n'est pas installée : Android vous demandera d'allumer le Bluetooth par une notification. " +
                        "Pour que tout se fasse seul, installez igor-liaison depuis la page des publications d'Igor (Releases).")
                }
                info.monteeEtat?.let {
                    Text("En ce moment : $it", style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp))
                }
                info.liaisonDernier?.let {
                    Text("Dernier essai : $it", style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp))
                }
            }

            Section("Mes trajets en voiture")
            Toggle("Enregistrer mes trajets en voiture", info.dockTrips, actions.onDockTrips,
                detail = "Connecté au Bluetooth de la voiture, branché ou non : le GPS tourne en arrière-plan, le trajet s'enregistre (une position par seconde en roulant), " +
                    "une notification permanente le montre, et il part vers Igor ; il s'arrête 3 minutes après la perte du Bluetooth. Posé sur le socle, " +
                    "le téléphone bascule sur la carte d'Explorer, en mode trajet. Rien ne reste sur le téléphone plus de 30 jours.")
            if (info.dockTrips) {
                Socle.appareil(info.carName, info.carAddress)?.let {
                    Text("Appareil Bluetooth de la voiture : $it", style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp))
                }
                if (info.carName == null && info.carAddress == null) {
                    Warn("Choisissez l'appareil Bluetooth de la voiture.")
                    Link("Choisir l'appareil de la voiture", actions.onChooseCar)
                }
                if (!info.location) {
                    Warn("Sans l'accès à la position, rien ne s'enregistre.")
                    Link("Autoriser la position", actions.onGrantLocation)
                }
                if (!info.overlay) Link("Ouvrir Explorer tout seul : « Afficher par-dessus les autres applications »", actions.onOverlay)
                else Text("Explorer s'ouvre tout seul quand un trajet commence.", style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp))
                Toggle("Baisser la luminosité sur le socle quand la batterie baisse", info.baisseLuminosite, actions.onBaisseLuminosite,
                    detail = "L'écran reste à pleine luminosité de jour. Allumé, ce réglage le passe à 60 % dès que la batterie perd un point ou que le téléphone chauffe.")
                info.charge?.let {
                    Text("Batterie au dernier trajet : $it", style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp))
                }
            }

            Spacer(Modifier.height(18.dp))
            Text("Si Android répond « paramètre restreint » : Informations sur l'application → ⋮ → « Autoriser les paramètres restreints », puis réessayez.",
                style = style.copy(color = IgorColors.sourd, fontSize = 12.sp))
        }
    }
}

/**
 * Le choix des applications ignorées (sous « Notifications ») : cochées, Igor
 * ne garde ni ne lit leurs notifications. Home Assistant et le système le sont
 * au départ ; Igor lui-même l'est toujours, sans ligne.
 */
@Composable
fun IgnoredAppsChooser(rows: List<IgnoredRow>, onToggle: (IgnoredRow) -> Unit, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xCC0C0B0A)).clickable(onClick = onClose).margeHaut().margeBas(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(20.dp).verre(16.dp)
            .clickable(interactionSource = null, indication = null) {}.padding(16.dp)) {
            Text("Applications ignorées", style = style.copy(fontSize = 17.sp))
            Text("Igor ne garde ni ne lit leurs notifications. Les notifications permanentes (services, chargement, VPN, musique) et celles d'Igor sont toujours ignorées.",
                style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(rows, key = { it.pkg }) { r ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).semantics { stateDescription = if (r.ignored) "ignorée" else "lue" }
                        .clickable(role = Role.Checkbox) { onToggle(r) }.padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(if (r.ignored) IgorColors.texte else IgorColors.trait), contentAlignment = Alignment.Center) {
                            if (r.ignored) Text("✓", style = style.copy(color = IgorColors.fond, fontSize = 13.sp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.label, style = style.copy(fontSize = 15.sp))
                            if (r.label != r.pkg) Text(r.pkg, style = style.copy(color = IgorColors.sourd, fontSize = 11.sp))
                        }
                    }
                }
            }
            Text("Fermer", style = style.copy(color = IgorColors.pale, fontSize = 14.sp),
                modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClose).padding(horizontal = 12.dp, vertical = 10.dp))
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = style.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.padding(top = work.igor.theme.Intertitre.HAUT, bottom = work.igor.theme.Intertitre.BAS))
}

@Composable
private fun Warn(text: String) {
    Text(text, style = style.copy(color = IgorColors.ambre, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Link(label: String, onClick: () -> Unit) {
    Text(label, style = style.copy(fontSize = 14.sp, color = IgorColors.ambre),
        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp))
}
