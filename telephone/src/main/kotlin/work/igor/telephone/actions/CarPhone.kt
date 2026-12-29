package work.igor.telephone.actions

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.stateIn
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome
import work.igor.commun.CallInfo
import work.igor.commun.CallKind
import work.igor.commun.CallStatus
import work.igor.commun.DeviceRules
import work.igor.commun.MediaInfo
import work.igor.commun.PhoneAction
import work.igor.commun.Results
import work.igor.telephone.Site
import work.igor.telephone.Store
import work.igor.telephone.poseIgor
import work.igor.telephone.voiture.Conversions
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.ecrans.MusiqueVue
import work.igor.voiture.ecrans.Planche
import work.igor.voiture.ecrans.telephone.AppelPasse
import work.igor.voiture.ecrans.telephone.AppelVu
import work.igor.voiture.ecrans.telephone.EtatAppel
import work.igor.voiture.ecrans.telephone.EtatTelephone
import work.igor.voiture.ecrans.telephone.LigneTelephone
import work.igor.voiture.ecrans.telephone.LigneVue
import work.igor.voiture.ecrans.telephone.NumeroContact
import work.igor.voiture.ecrans.telephone.PageTelephone
import work.igor.voiture.ecrans.telephone.ReponseTelephone
import work.igor.voiture.ecrans.telephone.SorteAppel
import java.time.ZoneId

/** Un refus dont le site donne la raison : dit discrètement, ce n'est pas une panne. */
internal fun carQuiet(o: ActionOutcome.Err): Boolean = o.error == ActionError.Refused && o.message != null

/** Les mots d'une erreur relayée par le site, pour l'écran de l'autoradio. */
internal fun carWords(o: ActionOutcome.Err): String = when (o.error) {
    ActionError.Offline -> "Le téléphone n'est pas joignable (connexion permanente coupée ?)."
    // Le site dit lui-même pourquoi (le téléphone n'est pas dans la voiture) : tel quel.
    ActionError.Refused -> o.message ?: "Sur le téléphone, allumez « Télécommande de l'autoradio » et la capacité demandée."
    ActionError.Timeout -> "Le téléphone ne répond pas."
    ActionError.NotFound -> o.message ?: "Introuvable."
    ActionError.Limit -> "Trop de demandes : un instant."
    ActionError.NoReply -> o.message ?: "Cette application ne permet pas de répondre."
    ActionError.Invalid, ActionError.Failed -> o.message ?: "Le téléphone n'a pas pu le faire."
}

/** Le téléphone du propriétaire, par le site (`POST /telecommande`), pour la page Téléphone de l'autoradio (contrat § 5). */
internal class LigneIgor(private val ctx: Context, portee: CoroutineScope) : LigneTelephone {
    private val lu = MutableStateFlow(LigneVue())

    /** L'état poussé par le site (`event: telephone`) remplace celui lu à l'ouverture. */
    override val vue: StateFlow<LigneVue> = combine(lu, RemotePhone.state) { l, p -> if (p == null) l else LigneVue(appel(p.call), musique(p.media)) }
        .stateIn(portee, SharingStarted.WhileSubscribed(5_000), LigneVue())

    override suspend fun relit(): ReponseTelephone<Unit> {
        val a = envoie(PhoneAction.CurrentCall) { Results.readCall(it.result) }
        (a as? ReponseTelephone.Ok)?.valeur?.let { c -> pose({ it.copy(appel = appel(c)) }) { it.copy(call = c) } }
        val m = litMusique()
        return if (a is ReponseTelephone.Refus) a else m
    }

    override suspend fun derniers() = envoie(PhoneAction.CallLog(20)) { o ->
        Results.readCallLog(o.result).orEmpty().map { AppelPasse(it.name, it.number, sorte(it.kind), it.at) }
    }

    override suspend fun cherche(texte: String) = envoie(PhoneAction.Contacts(texte), absent = emptyList()) { o ->
        Results.readContacts(o.result).orEmpty().flatMap { c -> c.numbers.map { NumeroContact(c.name, it.number, it.type) } }
    }

    override suspend fun appelle(numero: String) = envoie(PhoneAction.Dial(numero)) {}
    override suspend fun repond() = envoie(PhoneAction.Pickup()) {}
    override suspend fun raccroche() = envoie(PhoneAction.HangUp) {}
    override suspend fun musique(c: CommandeMusique): ReponseTelephone<Unit> =
        envoie(PhoneAction.Media(Conversions.commande(c))) {}.let { if (it is ReponseTelephone.Ok) litMusique() else it }

    private suspend fun litMusique(): ReponseTelephone<Unit> = envoie(PhoneAction.MediaState) { o ->
        Results.readMedia(o.result)?.let { m -> pose({ it.copy(musique = musique(m)) }) { it.copy(media = m) } }
    }

    private fun pose(ici: (LigneVue) -> LigneVue, pousse: (work.igor.commun.PhoneState) -> work.igor.commun.PhoneState) {
        lu.value = ici(lu.value)
        RemotePhone.state.value?.let { RemotePhone.update(pousse(it)) }
    }

    private suspend fun <T> envoie(a: PhoneAction, absent: T? = null, lit: (ActionOutcome.Ok) -> T): ReponseTelephone<T> {
        val c = Site.client(ctx) ?: return ReponseTelephone.Refus("Cet autoradio n'est pas appairé à Igor.")
        val o = try { c.remote(a) } catch (e: CancellationException) { throw e } catch (_: Exception) { ActionOutcome.Err(ActionError.Failed, "Le site ne répond pas.") }
        Site.keep(ctx, c)
        return when (o) {
            is ActionOutcome.Ok -> ReponseTelephone.Ok(lit(o))
            is ActionOutcome.Err -> if (absent != null && o.error == ActionError.NotFound) ReponseTelephone.Ok(absent) else ReponseTelephone.Refus(carWords(o), carQuiet(o))
        }
    }

    companion object {
        fun appel(c: CallInfo) = AppelVu(when (c.status) { CallStatus.None -> EtatAppel.Aucun; CallStatus.Ringing -> EtatAppel.Sonne; CallStatus.InCall -> EtatAppel.EnCours }, c.name ?: c.number)
        fun musique(m: MediaInfo) = MusiqueVue(m.app, m.title, m.artist, m.playing)
        fun sorte(k: CallKind) = when (k) { CallKind.Incoming -> SorteAppel.Recu; CallKind.Outgoing -> SorteAppel.Passe; CallKind.Missed -> SorteAppel.Manque; CallKind.Rejected -> SorteAppel.Refuse }
    }
}

/**
 * La page Téléphone seule, ouverte depuis le tableau d'un autoradio qui n'a pas ses écrans de voiture (rôle autoradio
 * seulement). En plein écran : ni barre d'état ni barre de navigation d'Android.
 */
class CarPhoneActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!DeviceRules.phoneRemote(Store(applicationContext).role) || Store(applicationContext).saved == null) { finish(); return }
        cacheBarres()
        val ligne = LigneIgor(applicationContext, lifecycleScope)
        poseIgor {
            val etat = remember { EtatTelephone() }
            androidx.activity.compose.BackHandler { if (!etat.retour()) finish() }
            Planche { PageTelephone(etat, ligne, horsLigne = false, zone = ZoneId.systemDefault(), onFerme = ::finish) }
        }
    }

    override fun onResume() { super.onResume(); cacheBarres() }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) cacheBarres() }

    private fun cacheBarres() = WindowCompat.getInsetsController(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }

    companion object {
        fun open(ctx: Context) = ctx.startActivity(Intent(ctx, CarPhoneActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
