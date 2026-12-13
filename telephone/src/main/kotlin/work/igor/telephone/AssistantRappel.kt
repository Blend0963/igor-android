package work.igor.telephone

import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import work.igor.commun.DeviceRules

/*
 * Igor a été choisi comme assistant d'Android, puis ne l'est plus (plan 7, § 7, lot A8) : Android l'a retiré (après un
 * redémarrage, une mise à jour), ou la personne en a choisi un autre. On le dit, sans insister : un bandeau à
 * l'ouverture de l'application, une notification après le démarrage du téléphone, avec le bouton qui ouvre le choix de
 * l'assistant dans Android. Jamais sur la tablette ni sur l'autoradio. Igor ne change aucun réglage d'Android lui-même.
 */

/** Igor est-il l'assistant d'Android ? Inconnu : rien n'a pu être lu, on ne dit rien. */
enum class EstAssistant { Oui, Non, Inconnu }

/** Ce dont l'application se souvient : Igor a été vu assistant ; « Plus tard » dit tant de fois ; ne plus le dire. */
data class AssistantMemoire(val choisi: Boolean = false, val plusTard: Int = 0, val silence: Boolean = false)

/**
 * « Assistant prêt / pas prêt » (mur complet, L6) : le geste de l'assistant marche-t-il ? [pret] : oui ; [texte] : ce
 * qu'il faut faire, dit dans les réglages de l'application.
 */
enum class DiagnosticAssistant(val pret: Boolean, val texte: String) {
    PRET(true, "Prêt : le geste de l'assistant ouvre Igor."),
    NON_RELIE(false, "Igor est choisi, mais Android n'a pas relié son service : ouvrez le choix de l'assistant, choisissez " +
        "« Aucun » ou un autre, puis Igor de nouveau."),
    INCOHERENT(false, "Les réglages d'Android se contredisent (une automatisation comme Tasker a pu n'en changer qu'un) : " +
        "ouvrez le choix de l'assistant, choisissez « Aucun » ou un autre, puis Igor de nouveau."),
    PAS_CHOISI(false, "Igor n'est pas l'assistant d'Android."),
    INCONNU(false, "Android ne laisse pas lire ce réglage sur cet appareil."),
}

/** Le service de l'assistant relié par Android dans ce processus (IgorVoiceService : onReady, onShutdown). */
object EtatAssistant {
    @Volatile var relie: Boolean = false
}

/** Les règles, sans Android : essayées dans AssistantRappelTest. */
object AssistantRegles {
    /** « Plus tard » dit ce nombre de fois : la personne a choisi, Igor n'insiste plus. */
    const val PLUS_TARD_MAX = 2

    /** Tout rôle connu, sauf la tablette et l'autoradio ; un rôle pas encore connu : rien. */
    fun concerne(role: String?): Boolean = role != null && role != DeviceRules.TABLET && role != DeviceRules.CAR

    private fun deMoi(paquet: String, composant: String?): Boolean = !composant.isNullOrEmpty() && composant.substringBefore('/') == paquet

    /**
     * [roleTenu] : le rôle « assistant » d'Android 10 et plus (null : pas de rôle sur cet Android, ou illisible).
     * [assistant], [service] : les deux réglages d'Android (« paquet/classe » ; vide : aucun ; null : illisible).
     * Un seul signe pour Igor suffit ; sans aucun signe lisible, on ne sait pas.
     */
    fun estIgor(paquet: String, roleTenu: Boolean?, assistant: String?, service: String?): EstAssistant = when {
        roleTenu == true || deMoi(paquet, assistant) || deMoi(paquet, service) -> EstAssistant.Oui
        roleTenu == null && assistant == null && service == null -> EstAssistant.Inconnu
        else -> EstAssistant.Non
    }

    private fun estService(composant: String?): Boolean = composant?.substringAfter('/', "")?.endsWith("IgorVoiceService") == true

    /**
     * Le diagnostic du geste : [roleTenu], [assistant], [service] comme [estIgor] ; [relie] : Android a relié le service de
     * l'assistant d'Igor dans ce processus. Un seul signe contraire suffit à dire « incohérent » : c'est l'état que laisse
     * une automatisation qui réécrit un seul des réglages (`assistant` ou `voice_interaction_service`) sans le rôle.
     */
    fun diagnostic(paquet: String, roleTenu: Boolean?, assistant: String?, service: String?, relie: Boolean): DiagnosticAssistant {
        if (roleTenu == null && assistant == null && service == null) return DiagnosticAssistant.INCONNU
        val a = deMoi(paquet, assistant)
        val s = deMoi(paquet, service)
        val autreA = !assistant.isNullOrEmpty() && !a
        val autreS = !service.isNullOrEmpty() && !s
        return when {
            !a && !s && roleTenu != true -> DiagnosticAssistant.PAS_CHOISI
            s -> when {
                autreA || roleTenu == false -> DiagnosticAssistant.INCOHERENT
                relie -> DiagnosticAssistant.PRET
                else -> DiagnosticAssistant.NON_RELIE
            }
            // Le service n'est pas Igor : seule la porte ASSIST d'Igor (une activité) fait marcher le geste, sans service.
            a && !estService(assistant) && !autreS && roleTenu != false -> DiagnosticAssistant.PRET
            autreA || autreS || a || roleTenu == false -> DiagnosticAssistant.INCOHERENT
            // Le rôle seul, réglages vides : le service relié décide.
            relie -> DiagnosticAssistant.PRET
            else -> DiagnosticAssistant.NON_RELIE
        }
    }

    /** Vu assistant : on s'en souvient, et le compte des « Plus tard » repart de zéro. Sinon rien ne change. */
    fun constate(m: AssistantMemoire, verdict: EstAssistant): AssistantMemoire =
        if (verdict == EstAssistant.Oui) AssistantMemoire(choisi = true) else m

    /** Le dire : un appareil appairé et concerné, Igor a été l'assistant, ne l'est plus, et la personne n'a pas dit d'arrêter. */
    fun doitDire(role: String?, appaire: Boolean, verdict: EstAssistant, m: AssistantMemoire): Boolean =
        appaire && concerne(role) && verdict == EstAssistant.Non && m.choisi && !m.silence

    fun plusTard(m: AssistantMemoire): AssistantMemoire {
        if (m.silence) return m
        val n = m.plusTard + 1
        return m.copy(plusTard = n, silence = n >= PLUS_TARD_MAX)
    }

    /** La ligne des réglages « Me prévenir si Igor n'est plus l'assistant » rallumée. */
    fun reactive(m: AssistantMemoire): AssistantMemoire = m.copy(plusTard = 0, silence = false)
}

object AssistantRappel {
    private const val PREFS = "igor-assistant"
    private const val NOTIF_ID = Notices.ASSISTANT_RAPPEL_ID
    /** Le canal « Igor » (ses messages), créé par [Notices.channels]. */
    private const val CANAL = "igor"
    internal const val ACTION_PLUS_TARD = "work.igor.telephone.ASSISTANT_PLUS_TARD"

    /** « Plus tard » ou « Le remettre » touché : le bandeau ne revient pas avant la prochaine ouverture de l'application. */
    internal var reporte by mutableStateOf(false)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun memoire(ctx: Context): AssistantMemoire = prefs(ctx).let {
        AssistantMemoire(it.getBoolean("choisi", false), it.getInt("plus-tard", 0), it.getBoolean("silence", false))
    }

    private fun garde(ctx: Context, avant: AssistantMemoire, m: AssistantMemoire) {
        if (m != avant) prefs(ctx).edit().putBoolean("choisi", m.choisi).putInt("plus-tard", m.plusTard).putBoolean("silence", m.silence).apply()
    }

    /** Le réglage d'Android, lu seulement : vide s'il n'y en a pas, null s'il n'est pas lisible (certains Android le refusent). */
    private fun reglage(ctx: Context, nom: String): String? =
        try { Settings.Secure.getString(ctx.contentResolver, nom) ?: "" } catch (_: Exception) { null }

    private fun roleTenu(ctx: Context): Boolean? {
        if (Build.VERSION.SDK_INT < 29) return null
        return try {
            val roles = ctx.getSystemService(RoleManager::class.java) ?: return null
            if (!roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) null else roles.isRoleHeld(RoleManager.ROLE_ASSISTANT)
        } catch (_: Exception) { null }
    }

    fun lit(ctx: Context): EstAssistant =
        AssistantRegles.estIgor(ctx.packageName, roleTenu(ctx), reglage(ctx, "assistant"), reglage(ctx, "voice_interaction_service"))

    /** « Assistant prêt / pas prêt », pour les réglages de l'application. Jamais d'exception. */
    fun diagnostic(ctx: Context): DiagnosticAssistant = runCatching {
        AssistantRegles.diagnostic(ctx.packageName, roleTenu(ctx), reglage(ctx, "assistant"), reglage(ctx, "voice_interaction_service"), EtatAssistant.relie)
    }.getOrDefault(DiagnosticAssistant.INCONNU)

    /** Android vient de lier le service de l'assistant d'Igor : il est choisi (appelé par [IgorVoiceService], téléphone déverrouillé). */
    fun estChoisi(ctx: Context) {
        runCatching {
            val avant = memoire(ctx)
            garde(ctx, avant, AssistantRegles.constate(avant, EstAssistant.Oui))
            NotificationManagerCompat.from(ctx).cancel(NOTIF_ID)
        }
    }

    /** Regarde où en est Android, s'en souvient, et dit s'il y a quelque chose à dire. Jamais d'exception. */
    fun aDire(ctx: Context, role: String?): Boolean = runCatching {
        if (!AssistantRegles.concerne(role)) return false
        val verdict = lit(ctx)
        val avant = memoire(ctx)
        val m = AssistantRegles.constate(avant, verdict)
        garde(ctx, avant, m)
        if (verdict == EstAssistant.Oui) NotificationManagerCompat.from(ctx).cancel(NOTIF_ID)
        AssistantRegles.doitDire(role, Store(ctx.applicationContext).saved != null, verdict, m)
    }.getOrDefault(false)

    /** L'écran d'Android où se choisit l'assistant, ouvert comme depuis les réglages de l'application. */
    fun choix(): Intent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun plusTard(ctx: Context) {
        reporte = true
        runCatching {
            val avant = memoire(ctx)
            garde(ctx, avant, AssistantRegles.plusTard(avant))
            NotificationManagerCompat.from(ctx).cancel(NOTIF_ID)
        }
    }

    /** Pour la ligne des réglages : Igor prévient-il encore ? (faux après deux « Plus tard ») */
    fun previent(ctx: Context): Boolean = runCatching { !memoire(ctx).silence }.getOrDefault(true)

    /** Pour la ligne des réglages : prévenir (de nouveau) ou ne plus prévenir. */
    fun previent(ctx: Context, oui: Boolean) {
        runCatching {
            val avant = memoire(ctx)
            garde(ctx, avant, if (oui) AssistantRegles.reactive(avant) else avant.copy(silence = true))
            if (oui) reporte = false else NotificationManagerCompat.from(ctx).cancel(NOTIF_ID)
        }
    }

    /** Après le démarrage du téléphone : la notification, avec le bouton qui ouvre le choix de l'assistant dans Android. */
    fun apresDemarrage(ctx: Context) {
        runCatching {
            if (!aDire(ctx, Store(ctx.applicationContext).role)) return
            // Android 13 et plus : seulement si les notifications sont accordées ; sinon le bandeau le dira à l'ouverture.
            if (!Notices.allowed(ctx)) return
            Notices.channels(ctx)
            val drapeaux = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val remettre = PendingIntent.getActivity(ctx, NOTIF_ID, choix(), drapeaux)
            val plusTard = PendingIntent.getBroadcast(
                ctx, NOTIF_ID, Intent(ctx, AssistantRappelReceiver::class.java).setAction(ACTION_PLUS_TARD), drapeaux)
            val n = NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(R.drawable.ic_igor)
                .setContentTitle(TITRE)
                .setContentText("Touchez pour le remettre.")
                .setSilent(true)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(remettre)
                .addAction(0, "Le remettre", remettre)
                .addAction(0, "Plus tard", plusTard)
                .build()
            try { NotificationManagerCompat.from(ctx).notify(NOTIF_ID, n) } catch (_: SecurityException) {}
        }
    }

    internal const val TITRE = "Android a retiré Igor comme assistant"
}

/** « Plus tard », touché sur la notification : compté comme sur le bandeau. Fermé aux autres applications. */
class AssistantRappelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AssistantRappel.ACTION_PLUS_TARD) AssistantRappel.plusTard(context)
    }
}

/** À l'ouverture de l'application, par-dessus le tableau : le message et son bouton. Rien n'est dessiné tant qu'il n'y a rien à dire. */
@Composable
fun AssistantRappelMessage(role: String?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext
    var dire by remember { mutableStateOf(false) }
    // À chaque retour devant (y compris au retour des réglages d'Android) : relu, donc effacé dès qu'Igor est remis.
    LifecycleResumeEffect(role) {
        dire = AssistantRappel.aDire(ctx, role)
        onPauseOrDispose {}
    }
    if (!dire || AssistantRappel.reporte) return
    AssistantRappelBandeau(
        onRemettre = {
            AssistantRappel.reporte = true
            runCatching { ctx.startActivity(AssistantRappel.choix()) }
        },
        onPlusTard = { AssistantRappel.plusTard(ctx) },
        modifier = modifier,
    )
}

/** Le bandeau seul (capture : AssistantRappelShots). Discret : les couleurs des cartes, aucun rouge. */
@Composable
fun AssistantRappelBandeau(onRemettre: () -> Unit, onPlusTard: () -> Unit, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(16.dp)
    val texte = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 15.sp)
    Column(
        modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 560.dp).fillMaxWidth()
            .clip(forme).background(IgorColors.carte2).border(1.dp, IgorColors.trait, forme)
            // Un toucher sur le bandeau ne traverse pas vers le tableau.
            .clickable(interactionSource = null, indication = null) {}
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
    ) {
        Text(AssistantRappel.TITRE, style = texte)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text("Plus tard", style = texte.copy(color = IgorColors.pale),
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onPlusTard).padding(horizontal = 14.dp, vertical = 10.dp))
            Text("Le remettre", style = texte.copy(fontWeight = FontWeight.Medium),
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onRemettre).padding(horizontal = 14.dp, vertical = 10.dp))
        }
    }
}
