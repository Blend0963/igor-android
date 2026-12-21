package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.DeviceRules
import work.igor.commun.LockMode

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** What the settings page shows (read by the activity; drawn as it is in the captures). */
data class SettingsInfo(
    val site: String?,
    val device: String?,
    val role: String?,
    val version: String,
    val lock: LockMode,
    val biometric: Boolean,
    val connection: Boolean,
    val connectionStatus: String,
    val notifications: Boolean,
    /** Android 14 and later: may a notification bring Igor in front? Null: nothing to ask. */
    val fullScreen: Boolean?,
    val admin: Boolean,
    /** The tablet's role: the home screen and the way to Android. */
    val tablet: Boolean,
    val home: Boolean,
    val followBrightness: Boolean,
    val brightness: Int?,
    /** « Me prévenir si Igor n'est plus l'assistant » (AssistantRappel.kt) ; null : la ligne n'est pas montrée (tablette, autoradio). */
    val assistantReminder: Boolean? = null,
    /** « Musique entendue » (croquis 83) ; null : la ligne n'est pas montrée (tablette). */
    val musique: work.igor.voiture.ecrans.parler.DetectionMusique? = null,
    /** « Résumé des messages pour Igor » (widget vivant v2) ; null : la ligne n'est pas montrée (ni tablette, ni autoradio). */
    val resumeMessages: Boolean? = null,
    /** L'accès aux notifications est-il accordé dans Android ? */
    val accesNotifications: Boolean = false,
    /** Où en est l'écran d'accueil de la tablette (Kiosk.etat) ; null : déduit de [home]. */
    val accueil: work.igor.commun.EtatAccueil? = null,
    /** « Assistant prêt / pas prêt » (AssistantRappel.diagnostic) ; null : la ligne n'est pas montrée (tablette, autoradio). */
    val assistant: DiagnosticAssistant? = null,
)

/** What the settings page can do. */
class SettingsActions(
    val onLock: (LockMode) -> Unit = {},
    val onConnection: (Boolean) -> Unit = {},
    val onNotifications: () -> Unit = {},
    val onFullScreen: () -> Unit = {},
    val onAdmin: () -> Unit = {},
    val onHome: (Boolean) -> Unit = {},
    val onHomeChoice: () -> Unit = {},
    val onAndroid: () -> Unit = {},
    val onFollowBrightness: (Boolean) -> Unit = {},
    val onDisarm: (() -> Unit)? = null,
    val onAssistant: () -> Unit = {},
    val onAssistantReminder: (Boolean) -> Unit = {},
    val onMusique: (work.igor.voiture.ecrans.parler.DetectionMusique) -> Unit = {},
    val onResumeMessages: (Boolean) -> Unit = {},
    val onForget: () -> Unit = {},
    val onBack: () -> Unit = {},
    /** « Tableaux »: the boards of this device's role (croquis 53 §3). */
    val onBoards: (() -> Unit)? = null,
    /** « Appareils » : un téléphone administrateur seulement (DevicesScreen.kt). */
    val onDevices: (() -> Unit)? = null,
    /** « Réglages d'Igor » (clés des services) : un téléphone administrateur seulement (ReglagesScreen.kt). */
    val onReglages: (() -> Unit)? = null,
    /** « Réglages du cœur » (contrat K2, et le lien avec Home Assistant) : un téléphone administrateur seulement. */
    val onReglagesCoeur: (() -> Unit)? = null,
    /** « Modèles d'IA » (lot 2) : local ou en ligne, les briques de vm-ia ; un téléphone administrateur seulement. */
    val onModelesIa: (() -> Unit)? = null,
    /** « Mises à jour » (Igor, la maison, l'application) : un téléphone administrateur seulement (MajScreen.kt). */
    val onMaj: (() -> Unit)? = null,
    /** « La montre » : Igor Connect (installer, appairer, réglages), sur le téléphone seulement (montre/MontrePage.kt). */
    val onMontre: (() -> Unit)? = null,
    /** « Ce qu'Igor peut faire sur ce téléphone » : un téléphone seulement (contrat téléphone-IA). */
    val onAbilities: (() -> Unit)? = null,
    /** « Trajets en voiture » (carnet des trajets, plein) : le téléphone seulement (voiture/TrajetsPage.kt). */
    val onTrajets: (() -> Unit)? = null,
    /** « Les API d'Igor » (croquis 146) : un téléphone administrateur seulement (coeur/ApisPage.kt). */
    val onApis: (() -> Unit)? = null,
)

/**
 * The application's settings (plan 5): the site and the role, the permanent
 * connection, the notifications, the device's administration, the tablet's
 * home screen, the brightness, the lock, the version.
 */
@Composable
fun SettingsView(
    info: SettingsInfo,
    actions: SettingsActions,
    /** Position et autoradio : [PositionAndCarSection], à sa place dans la page. */
    positionAndCar: @Composable () -> Unit = {},
    /** La clé Mistral du mode dégradé (téléphone et autoradio) : horsligne/CleDegradeeEcran.kt. */
    modeDegrade: @Composable () -> Unit = {},
    /** Les transports favoris du widget (croquis 161, planche C). */
    transportsFavoris: @Composable () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().background(IgorColors.fond).statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("‹  Réglages", style = style.copy(fontSize = 20.sp), modifier = Modifier.clickable(role = Role.Button, onClick = actions.onBack).padding(vertical = 8.dp))

            Section("Cet appareil")
            Fact("Site", info.site ?: "non appairé")
            Fact("Nom", info.device ?: "—")
            Fact("Rôle", info.role ?: "—")

            // La page de la tablette, en tête (mur complet, L6) : l'écran d'accueil s'y trouve sans chercher.
            if (info.tablet) {
                Section("Tablette")
                val accueil = info.accueil ?: if (info.home) work.igor.commun.EtatAccueil.A_CHOISIR else work.igor.commun.EtatAccueil.AUTRE
                Etat(if (accueil == work.igor.commun.EtatAccueil.ACCUEIL) "Écran d'accueil" else "Pas l'écran d'accueil", accueil.texte,
                    ok = accueil == work.igor.commun.EtatAccueil.ACCUEIL)
                if (accueil.bouton) Bouton("En faire l'écran d'accueil", actions.onHomeChoice)
                Text(
                    "Igor remplace l'accueil d'Android : plein écran, toujours allumé. Sortie : un doigt tenu 5 secondes dans le coin " +
                        "en haut à droite, puis le verrou." + if (info.lock == LockMode.None) " Un code vous sera demandé d'abord : c'est lui qui garde la sortie." else "",
                    style = style.copy(color = IgorColors.sourd, fontSize = 13.sp), modifier = Modifier.padding(top = 6.dp),
                )
                if (info.home) Line("Ne plus être l'écran d'accueil", { actions.onHome(false) })
                Line("Réglages d'Android", actions.onAndroid)
            }

            Section("Connexion permanente")
            Toggle("Rester connecté à Igor", info.connection, actions.onConnection,
                detail = if (info.connection) info.connectionStatus else "Pour recevoir ses messages et ses ordres, même application fermée.")
            Toggle("Notifications", info.notifications, { actions.onNotifications() },
                detail = if (info.notifications) "Autorisées." else "Refusées : touchez pour les autoriser.")
            info.fullScreen?.let { ok ->
                Toggle("Ouvrir Igor sur ordre", ok, { actions.onFullScreen() },
                    detail = if (ok) "Autorisé (écran allumé, page demandée)." else "À autoriser dans Android pour « allume l'écran ».")
            }
            Toggle("Éteindre l'écran sur ordre", info.admin, { actions.onAdmin() },
                detail = if (info.admin) "Administration de l'appareil accordée (verrouillage de l'écran seulement)." else "Demande l'administration de l'appareil, pour verrouiller l'écran seulement.")
            Toggle("Suivre la luminosité demandée", info.followBrightness, actions.onFollowBrightness,
                detail = info.brightness?.let { "Dernière demandée : $it %." } ?: "Aucune demandée pour l'instant.")

            // Position et autoradio
            positionAndCar()

            modeDegrade()
            info.resumeMessages?.let { on ->
                Section("Widget Igor")
                Toggle("Résumé des messages pour Igor", on, actions.onResumeMessages, detail = when {
                    on && !info.accesNotifications -> "À finir dans Android : touchez pour donner à Igor l'accès aux notifications."
                    else -> "Le widget dit « 2 messages de Léa » : Igor ne garde que l'application, le prénom et le nombre (SMS, WhatsApp, " +
                        "Signal, Telegram…), jamais le texte, en mémoire seulement. Demande l'accès aux notifications d'Android, " +
                        "le même qui sert aussi à la voiture et à la montre."
                })
            }

            transportsFavoris()

            Section("Verrou de l'application")
            Choice("Aucun", info.lock == LockMode.None) { actions.onLock(LockMode.None) }
            Choice("Un code (4 à 8 chiffres)", info.lock == LockMode.Code) { actions.onLock(LockMode.Code) }
            if (info.biometric) Choice("L'empreinte du téléphone", info.lock == LockMode.Biometric) { actions.onLock(LockMode.Biometric) }
            Text(
                if (info.tablet && info.lock == LockMode.None) "Sans verrou, n'importe qui sort de la tablette : choisissez un code."
                else "Facultatif. Demandé à l'ouverture et après cinq minutes ailleurs ; le volet et les widgets le demandent aussi. " +
                    "Les mises à jour, les appareils et les réglages d'Igor le redemandent ; sans verrou, une confirmation à l'écran suffit.",
                style = style.copy(color = if (info.tablet && info.lock == LockMode.None) IgorColors.ambre else IgorColors.sourd, fontSize = 13.sp),
                modifier = Modifier.padding(top = 6.dp),
            )

            Spacer(Modifier.height(22.dp))
            actions.onBoards?.let { Line("Tableaux", it) }
            actions.onDevices?.let { Line("Appareils", it) }
            actions.onReglages?.let { Line("Réglages d'Igor", it) }
            actions.onApis?.let { Line("Les API d'Igor", it) }
            actions.onReglagesCoeur?.let { Line("Réglages du cœur", it) }
            actions.onModelesIa?.let { Line("Modèles d'IA", it) }
            actions.onMaj?.let { Line("Mises à jour", it) }
            actions.onMontre?.let { Line("La montre (Igor Connect)", it) }
            actions.onTrajets?.let { Line("Trajets en voiture", it) }
            actions.onAbilities?.let { Line("Ce qu'Igor peut faire sur ce téléphone", it) }
            val diag = info.assistant
            if (diag != null) {
                // Le geste de l'assistant (mur complet, L6) : prêt ou non, et quoi faire.
                Etat(if (diag.pret) "Assistant prêt" else "Assistant pas prêt", diag.texte, ok = diag.pret)
                Line(if (diag.pret) "Igor comme assistant du téléphone" else "Rouvrir le choix de l'assistant", actions.onAssistant)
            } else if (!info.tablet) Line("Igor comme assistant du téléphone", actions.onAssistant)
            info.assistantReminder?.let { Toggle("Me prévenir si Igor n'est plus l'assistant", it, actions.onAssistantReminder) }
            info.musique?.let { m ->
                // Le petit modèle local pendant l'écoute : en essai au départ, le temps de vérifier qu'il entend juste.
                Text(work.igor.voiture.ecrans.parler.DetectionMusique.TITRE, style = style.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 14.dp))
                work.igor.voiture.ecrans.parler.DetectionMusique.entries.forEach { d ->
                    Choice(d.nom.replaceFirstChar { it.uppercase() }, m == d) { actions.onMusique(d) }
                }
                Text(m.detail.replaceFirstChar { it.uppercase() } + ".", style = style.copy(color = IgorColors.sourd, fontSize = 13.sp), modifier = Modifier.padding(top = 6.dp, bottom = 8.dp))
            }
            actions.onDisarm?.let { Line("Désarmer l'alarme", it) }
            Line("Oublier cet appareil", actions.onForget, warn = true)
            Spacer(Modifier.height(22.dp))
            Text("Igor version ${info.version}", style = style.copy(color = IgorColors.sourd, fontSize = 12.sp))
        }
    }
}

/**
 * « Position » (rôles téléphone) et « Autoradio » (rôle autoradio) : la
 * tablette n'a ni l'une ni l'autre. `position` et `relay` : les réglages eux-mêmes
 * (avec Android dans l'application, leurs vues dans les captures).
 */
@Composable
fun PositionAndCarSection(role: String?, connection: Boolean, position: @Composable () -> Unit, relay: @Composable () -> Unit) {
    val phone = DeviceRules.sendsOwnPosition(role)
    val car = DeviceRules.relaysGps(role)
    if (phone) { Section("Position"); position() }
    if (car) { Section("Autoradio"); relay() }
    if ((phone || car) && !connection) {
        Text("Fonctionne avec la connexion permanente : activez « Rester connecté à Igor ».",
            style = style.copy(color = IgorColors.ambre, fontSize = 13.sp), modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = style.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.padding(top = 22.dp, bottom = 2.dp))
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = style.copy(color = IgorColors.sourd, fontSize = 15.sp), modifier = Modifier.width(72.dp))
        Text(value, style = style.copy(fontSize = 15.sp))
    }
}

/** A line with a switch drawn in Igor's colours (no Material look). */
@Composable
internal fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit, detail: String? = null) {
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte)
            .semantics { stateDescription = if (on) "activé" else "désactivé" }
            .clickable(role = Role.Switch) { onChange(!on) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = style.copy(fontSize = 15.sp))
            if (detail != null) Text(detail, style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(width = 40.dp, height = 22.dp).clip(RoundedCornerShape(11.dp)).background(if (on) IgorColors.texte else IgorColors.trait)) {
            Box(Modifier.offset(x = if (on) 21.dp else 3.dp, y = 3.dp).size(16.dp).clip(RoundedCornerShape(8.dp)).background(if (on) IgorColors.fond else IgorColors.sourd))
        }
    }
}

@Composable
private fun Choice(label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(if (on) IgorColors.texte else IgorColors.carte)
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(label, style = style.copy(fontSize = 15.sp, color = if (on) IgorColors.fond else IgorColors.texte)) }
}

/** Un état lu d'Android : un point vert (ça marche) ou ambre (à faire), un titre et ce qu'il faut savoir. */
@Composable
private fun Etat(titre: String, detail: String, ok: Boolean) {
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(IgorColors.carte).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(if (ok) IgorColors.vert else IgorColors.ambre))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(titre, style = style.copy(fontSize = 15.sp))
            Text(detail, style = style.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** Un vrai bouton (56 dp), clair sur le fond sombre. */
@Composable
private fun Bouton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(IgorColors.texte)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = style.copy(fontSize = 16.sp, color = IgorColors.fond, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)) }
}

@Composable
private fun Line(label: String, onClick: () -> Unit, warn: Boolean = false) {
    Text(
        label, style = style.copy(fontSize = 15.sp, color = if (warn) IgorColors.ambre else IgorColors.texte),
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
    )
}

/** La section des réglages qui lit et range les transports favoris du téléphone. */
@Composable
fun TransportsFavorisSection(m: work.igor.telephone.widgets.MagasinFavorisApp) {
    val favoris by m.favoris.collectAsState()
    var rayon by remember { mutableIntStateOf(m.rayon) }
    var actif by remember { mutableStateOf(m.actif) }
    TransportsFavorisVue(favoris, rayon, actif, onRetire = { m.retire(it) }, onRayon = { m.rayon = it; rayon = m.rayon }, onActif = { m.actif = it; actif = it })
}

/**
 * Croquis 161, planche C : les favoris rangés par station, « Retirer » ; la taille de la zone ; l'interrupteur. Sans
 * favori, une phrase dit où les choisir.
 */
@Composable
fun TransportsFavorisVue(
    favoris: List<work.igor.commun.explorer.FavoriTransport>, rayon: Int, actif: Boolean,
    onRetire: (work.igor.commun.explorer.FavoriTransport) -> Unit, onRayon: (Int) -> Unit, onActif: (Boolean) -> Unit,
) {
    Section("Transports favoris")
    Toggle("Montrer dans le widget", actif, onActif,
        detail = "Près d'un arrêt favori, le widget montre ses prochains passages, en vert quand ils sont en direct. " +
            "Les favoris et la position restent dans le téléphone.")
    if (favoris.isEmpty()) {
        Text("Aucun favori : touchez l'étoile d'un sens dans la fiche des passages d'un arrêt, dans Explorer.",
            style = style.copy(color = IgorColors.sourd, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))
        return
    }
    work.igor.commun.explorer.Favoris.parStation(favoris).forEach { (station, liste) ->
        Text(station, style = style.copy(color = IgorColors.pale, fontSize = 14.sp), modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
        liste.forEach { f ->
            Row(Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte)
                .padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                val p = f.pastille()
                Box(Modifier.heightIn(min = 24.dp).widthIn(min = 24.dp).clip(RoundedCornerShape(if (p.carree) 6.dp else 12.dp))
                    .background(couleurLigne(p.couleur)).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                    Text(p.texte, style = style.copy(fontSize = 12.sp, color = couleurLigne(p.couleurTexte, IgorColors.texte)))
                }
                Spacer(Modifier.width(10.dp))
                Text("vers ${f.direction}", style = style.copy(fontSize = 15.sp), modifier = Modifier.weight(1f), maxLines = 1)
                Text("Retirer", style = style.copy(color = IgorColors.pale, fontSize = 14.sp),
                    modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Retirer ${f.ligne} vers ${f.direction}") { onRetire(f) }
                        .padding(horizontal = 14.dp, vertical = 16.dp))
            }
        }
    }
    Text("Taille de la zone", style = style.copy(color = IgorColors.pale, fontSize = 14.sp), modifier = Modifier.padding(top = 14.dp))
    Row(Modifier.padding(top = 2.dp).fillMaxWidth()) {
        work.igor.commun.explorer.ZoneFavoris.RAYONS.forEachIndexed { i, r ->
            if (i > 0) Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) { Choice("$r m", r == rayon) { onRayon(r) } }
        }
    }
}

private fun couleurLigne(s: String, defaut: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(0xFF6E8494)): androidx.compose.ui.graphics.Color {
    val h = s.trim().removePrefix("#")
    if (h.length != 6 || !h.all { it in "0123456789abcdefABCDEF" }) return defaut
    return androidx.compose.ui.graphics.Color(0xFF000000 or h.toLong(16))
}
