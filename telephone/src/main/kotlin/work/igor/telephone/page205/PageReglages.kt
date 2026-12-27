package work.igor.telephone.page205

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import work.igor.commun.ConditionRetrouver
import work.igor.commun.EtatRetrouver
import work.igor.commun.LinkStatus
import work.igor.commun.LockMode
import work.igor.commun.NePasDerangerRegles
import work.igor.commun.RetrouverConditions
import work.igor.commun.text
import work.igor.telephone.SettingsActions
import work.igor.telephone.SettingsInfo
import work.igor.telephone.coeur.Feuille
import work.igor.telephone.coeur.TitreFeuille
import work.igor.telephone.position.LocationGrant
import work.igor.voiture.ecrans.parler.DetectionMusique

/*
 * ===== Réglages (croquis 205) =====
 * L'œil d'Igor et comment il va ; les quatre interrupteurs de ce téléphone ; ce qui mène aux grands réglages. Les réglages
 * plus rares, que le croquis ne montre pas, suivent dans les mêmes cartes, ou s'ouvrent d'une ligne.
 */

/** Un réglage qui s'allume : son nom, au besoin ce qu'il faut savoir, l'interrupteur. */
@Composable
fun LigneBascule(nom: String, oui: Boolean, detail: String? = null, premiere: Boolean = true, detailCouleur: Color = Tons.pale, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().filetHaut(!premiere).semantics { stateDescription = if (oui) "activé" else "désactivé" }.clickable(role = Role.Switch) { onChange(!oui) }.heightIn(min = 88.u).padding(vertical = if (detail == null) 0.u else 14.u),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u),
) {
    Column(Modifier.weight(1f)) {
        Text(nom, style = mots(27, Tons.clair, FontWeight.Medium))
        if (!detail.isNullOrBlank()) Text(detail, style = mots(21, detailCouleur), modifier = Modifier.padding(top = 3.u))
    }
    Bascule(oui)
}

/** « Position », avec ce qu'Android attend encore (l'autorisation), dit et touchable. */
@Composable
fun LignePosition(oui: Boolean, droit: LocationGrant, etat: String?, onChange: (Boolean) -> Unit, onDroit: () -> Unit, onToujours: (() -> Unit)?) {
    val (dit, geste) = when {
        !oui -> null to null
        droit == LocationGrant.None -> "À autoriser dans Android : touchez ici." to onDroit
        droit == LocationGrant.Coarse -> "Position précise à autoriser : touchez ici." to onDroit
        droit == LocationGrant.WhileOpen && onToujours != null -> "Choisissez « Toujours autoriser » : touchez ici." to onToujours
        else -> etat to null
    }
    LigneBascule("Position", oui, premiere = false, onChange = onChange)
    if (dit != null) Text(dit, style = mots(21, if (geste != null) Tons.ambre else Tons.pale), modifier = Modifier.fillMaxWidth().then(if (geste != null) Modifier.clickable(role = Role.Button, onClick = geste) else Modifier).padding(bottom = 16.u))
}

/** Un choix parmi plusieurs : le choisi est coché. */
@Composable
private fun LigneChoix(nom: String, oui: Boolean, premiere: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().filetHaut(!premiere).clickable(role = Role.RadioButton, onClick = onClick).semantics { stateDescription = if (oui) "choisi" else "" }.heightIn(min = 80.u),
    verticalAlignment = Alignment.CenterVertically,
) { Text(nom, style = mots(27, Tons.clair, FontWeight.Medium), modifier = Modifier.weight(1f)); if (oui) Picto(Traits205.coche, Tons.ambre, 32.u) }

private enum class Ouverte { VOIX, VERROU, PLUS }

@Composable
fun PageReglages(
    i: SettingsInfo, a: SettingsActions,
    /** La ligne « Position », vivante (autorisations d'Android) ; null : cet appareil n'envoie pas sa position. */
    position: (@Composable () -> Unit)?,
    /** Les réglages qui gardent leur propre dessin : la clé sans la maison, les transports favoris du widget. */
    autres: @Composable () -> Unit = {},
) {
    var ouverte by remember { mutableStateOf<Ouverte?>(null) }
    val relie = i.connection && i.connectionStatus == LinkStatus.Connected.text
    val souci = when {
        i.site == null -> "Ce téléphone n'est pas encore relié."
        i.assistant?.pret == false -> "Igor n'est pas l'assistant du téléphone."
        i.connection && !relie -> i.connectionStatus
        else -> null
    }
    PageObjet(objet = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(44.u)) {
            Box(Modifier.size(150.u), contentAlignment = Alignment.Center) { OeilTrait(132.u, Tons.rouge) }
            Phrase("Igor", if (souci == null) "Tout va bien" else "À vérifier", souci ?: if (relie) "Connecté au site." else "Relié à ${i.site}.", Modifier.weight(1f))
        }
    }) {
        Carte("Ce téléphone") {
            LigneBascule("Rester connecté à Igor", i.connection, onChange = a.onConnection)
            LigneBascule("Notifications", i.notifications, if (i.notifications) null else "Refusées : touchez pour les autoriser.", premiere = false, detailCouleur = Tons.ambre) { a.onNotifications() }
            position?.invoke()
            i.vibrations?.let { LigneBascule("Vibrations", it, premiere = false, onChange = a.onVibrations) }
            if (!i.connection) Text("Éteint, Igor ne reçoit plus les messages ni les ordres quand l'application est fermée" + if (position != null) ", et la position ne part pas." else ".", style = mots(21, Tons.ambre), modifier = Modifier.padding(bottom = 14.u))
        }
        i.retrouver?.let { Retrouver(it, a) }
        Carte("Igor") {
            val l = listOfNotNull(
                Allee(Traits205.micro, "Sa voix et son écoute", i.assistant?.takeIf { !it.pret }?.let { "pas l'assistant du téléphone" }) { ouverte = Ouverte.VOIX },
                a.onMontre?.let { Allee(Traits205.coeur, "La montre", i.montre, Tons.rose, it) },
                a.onTrajets?.let { Allee(Traits205.boussole, "Dans la voiture", "les trajets", Tons.bleu, it) },
                a.onReglages?.let { Allee(Traits205.cadenas, "Clés des services", "jamais affichées", onClick = it) },
                a.onMaj?.let { Allee(Traits205.arrivee, "Mise à jour", "version ${i.version}", Tons.vert, it) },
            )
            l.forEachIndexed { n, x -> LigneAllee(x, n == 0) }
        }
        Carte("La maison et le site") {
            val l = listOfNotNull(
                a.onBoards?.let { Allee(Traits205.grille, "Tableaux", onClick = it) },
                a.onDevices?.let { Allee(Traits205.mobile, "Appareils", "ceux qui parlent à Igor", onClick = it) },
                a.onReglagesCoeur?.let { Allee(Traits205.reglages, "Réglages du cœur", onClick = it) },
                a.onModelesIa?.let { Allee(Traits205.serveur, "Modèles d'IA", onClick = it) },
                a.onApis?.let { Allee(Traits205.prise, "Les API d'Igor", onClick = it) },
                a.onDisarm?.let { Allee(Traits205.bouclier, "Désarmer l'alarme", onClick = it) },
                Allee(Traits205.cadenas, "Verrou de l'application", when (i.lock) { LockMode.None -> "aucun"; LockMode.Code -> "un code"; LockMode.Biometric -> "l'empreinte" }) { ouverte = Ouverte.VERROU },
                Allee(Traits205.telephone, "Le reste de ce téléphone", "écran, messages, transports") { ouverte = Ouverte.PLUS },
            )
            l.forEachIndexed { n, x -> LigneAllee(x, n == 0) }
        }
        Text(listOfNotNull(i.site, i.device, i.role, "version ${i.version}").joinToString(" · "), style = mots(20, Tons.eteint), modifier = Modifier.padding(horizontal = 12.u))
        Discrets { Discret("Oublier cet appareil", couleur = Tons.ambre, onClick = a.onForget) }
    }
    ouverte?.let { o -> Feuille({ ouverte = null }) { when (o) {
        Ouverte.VOIX -> Voix(i, a)
        Ouverte.VERROU -> Verrou(i, a)
        Ouverte.PLUS -> {
            TitreFeuille("Le reste de ce téléphone")
            i.fullScreen?.let { LigneBascule("Ouvrir Igor sur ordre", it, if (it) "Autorisé, écran allumé." else "À autoriser dans Android, pour « allume l'écran ».") { a.onFullScreen() } }
            LigneBascule("Éteindre l'écran sur ordre", i.admin, if (i.admin) "Verrouillage de l'écran accordé, rien d'autre." else "Demande à Android le droit de verrouiller l'écran, rien d'autre.", false) { a.onAdmin() }
            LigneBascule("Suivre la luminosité demandée", i.followBrightness, i.brightness?.let { "Dernière demandée : $it %." } ?: "Aucune demandée pour l'instant.", false, onChange = a.onFollowBrightness)
            i.resumeMessages?.let { LigneBascule("Résumé des messages pour Igor", it, if (it && !i.accesNotifications) "À finir dans Android : touchez pour donner l'accès aux notifications." else "Le widget dit « 2 messages de Léa » : l'application, le prénom et le nombre, jamais le texte.", false,
                if (it && !i.accesNotifications) Tons.ambre else Tons.pale, a.onResumeMessages) }
            a.onAbilities?.let { LigneAllee(Allee(Traits205.mobile, "Ce qu'Igor peut faire ici", "appels, messages, réglages", onClick = it), false) }
            autres()
        }
    } } }
}

/**
 * « Retrouver ce téléphone » : ce qu'Igor fait depuis l'ordinateur, ses trois conditions et où elles en sont. La
 * troisième se règle ici (lever « Ne pas déranger » le temps de sonner), tant qu'Android le permet encore.
 */
@Composable
private fun Retrouver(e: EtatRetrouver, a: SettingsActions) = Carte(RetrouverConditions.TITRE) {
    val (connexion, position, silence) = RetrouverConditions.de(e)
    Text(RetrouverConditions.EXPLICATION, style = mots(21, Tons.pale), modifier = Modifier.padding(bottom = 10.u))
    LigneCondition(connexion, true)
    LigneCondition(position, false)
    if (NePasDerangerRegles.possible(e.sdk)) LigneBascule("Lever « Ne pas déranger » pour sonner", silence.ok, silence.dit, premiere = false,
        detailCouleur = if (silence.ok) Tons.pale else Tons.ambre, onChange = a.onLeverNePasDeranger)
    else LigneCondition(silence, false)
    Text(RetrouverConditions.LIMITE, style = mots(21, Tons.pale), modifier = Modifier.filetHaut(true).padding(top = 14.u))
}

/** Une condition et son état : cochée en vert quand il n'y a rien à faire, sinon ce qui manque, en ambre. */
@Composable
private fun LigneCondition(c: ConditionRetrouver, premiere: Boolean) = Row(
    Modifier.fillMaxWidth().filetHaut(!premiere).semantics(mergeDescendants = true) { stateDescription = if (c.ok) "prêt" else "à faire" }.heightIn(min = 88.u).padding(vertical = 14.u),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u),
) {
    Column(Modifier.weight(1f)) {
        Text(c.nom, style = mots(27, Tons.clair, FontWeight.Medium))
        Text(c.dit, style = mots(21, if (c.ok) Tons.pale else Tons.ambre), modifier = Modifier.padding(top = 3.u))
    }
    if (c.ok) Picto(Traits205.coche, Tons.vert, 32.u)
}

private class Allee(val trait: Trait205, val nom: String, val detail: String? = null, val couleur: Color = Tons.gris, val onClick: () -> Unit)

@Composable
private fun LigneAllee(x: Allee, premiere: Boolean) = LigneTouche(x.trait, x.nom, x.detail, "›", x.couleur, premiere, onClick = x.onClick)

@Composable
private fun Voix(i: SettingsInfo, a: SettingsActions) {
    TitreFeuille("Sa voix et son écoute", i.assistant?.texte)
    LigneAllee(Allee(Traits205.micro, if (i.assistant?.pret == false) "Rouvrir le choix de l'assistant" else "Igor, l'assistant du téléphone", if (i.assistant?.pret == true) "prêt" else null, if (i.assistant?.pret == true) Tons.vert else Tons.ambre, a.onAssistant), true)
    i.assistantReminder?.let { LigneBascule("Me prévenir s'il ne l'est plus", it, premiere = false, onChange = a.onAssistantReminder) }
    i.musique?.let { m ->
        Etiquette(DetectionMusique.TITRE, Modifier.padding(top = 28.u, bottom = 6.u))
        DetectionMusique.entries.forEachIndexed { n, d -> LigneChoix(d.nom.replaceFirstChar { it.uppercase() }, d == m, n == 0) { a.onMusique(d) } }
        Text(m.detail.replaceFirstChar { it.uppercase() } + ".", style = mots(21, Tons.pale), modifier = Modifier.padding(top = 6.u))
    }
}

@Composable
private fun Verrou(i: SettingsInfo, a: SettingsActions) {
    TitreFeuille("Verrou de l'application", "Demandé à l'ouverture et après cinq minutes ailleurs ; les widgets le demandent aussi. Les mises à jour, les appareils et les réglages d'Igor le redemandent.")
    LigneChoix("Aucun", i.lock == LockMode.None, true) { a.onLock(LockMode.None) }
    LigneChoix("Un code, 4 à 8 chiffres", i.lock == LockMode.Code, false) { a.onLock(LockMode.Code) }
    if (i.biometric) LigneChoix("L'empreinte du téléphone", i.lock == LockMode.Biometric, false) { a.onLock(LockMode.Biometric) }
}
