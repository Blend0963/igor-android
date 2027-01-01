package work.igor.telephone.voiture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import com.wireguard.android.backend.BackendException
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.crypto.Key
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.telephone.horsligne.CoffreAppareil
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.GesteTunnel
import work.igor.voiture.ecrans.TunnelVu
import work.igor.voiture.tunnel.ConfTunnel
import work.igor.voiture.tunnel.EtatTunnel
import work.igor.voiture.tunnel.SuiviTunnel
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Le tunnel WireGuard de l'autoradio, lancé et tenu par Igor : la bibliothèque officielle le porte, [SuiviTunnel] décide.
 * Tout passe par lui ou rien (route complète, un seul pair : Android coupe le reste).
 *
 * Le fichier importé contient une clé privée : gardé chiffré sur l'appareil ([CoffreAppareil.tunnel]), jamais affiché, ni
 * envoyé, ni écrit au journal. Rien n'est chargé tant qu'aucun fichier n'est importé.
 */
internal class TunnelAutoradio(
    private val ctx: Context,
    private val portee: CoroutineScope,
    private val journal: (String) -> Unit,
    /** L'état vient de changer ; vrai : le tunnel a été refait depuis la dernière fois qu'il était connecté. */
    private val change: (EtatTunnel, Boolean) -> Unit,
) {
    private val _vu = MutableStateFlow(TunnelVu())
    val vu: StateFlow<TunnelVu> = _vu.asStateFlow()

    private val coffre by lazy { CoffreAppareil.tunnel(ctx) }
    private val memoire by lazy { MemoirePrefs(ctx, "tunnel") }
    private val moteur by lazy { GoBackend(ctx) }
    private val tunnel = object : Tunnel {
        override fun getName() = "igor"
        // Coupé par Android (une autre application VPN) : relu tout de suite.
        override fun onStateChange(newState: Tunnel.State) { reveil.trySend(Unit) }
    }
    /** Le moteur ne se commande qu'une fois à la fois ; [suivi] se lit et s'écrit sous ce verrou. */
    private val verrou = Mutex()
    private val suivi = SuiviTunnel()
    private val reveil = Channel<Unit>(Channel.CONFLATED)
    private val reseaux = ConcurrentHashMap.newKeySet<Network>()
    @Volatile private var conf: ConfTunnel? = null
    @Volatile private var raison: String? = null
    @Volatile private var boucle: Job? = null
    private var branche = false
    /** Android a donné un réseau depuis le dernier tour. */
    private val reseauNeuf = AtomicBoolean(false)
    /** Le temps passé endormi, au dernier tour écran allumé. */
    private var sommeil = endormi()
    /** Refait depuis la dernière connexion : ce qui était ouvert dedans est mort. */
    private var refait = false
    /** La dernière fois que « Direct » a été gardé (temps de l'appareil). */
    private var directEcrit = 0L

    /** Au démarrage du processus, sur l'autoradio seulement ; sans effet si c'est fait, ou sans fichier importé. */
    fun demarre() {
        synchronized(this) {
        if (boucle?.isActive == true) return
        boucle = portee.launch(Dispatchers.IO) {
            // Sous le verrou : un oubli arrivé pendant la lecture gagne, sa clé ne revient pas.
            verrou.withLock {
                ensureActive()
                conf = conf ?: lit() ?: return@launch
                regle()
            }
            brancheAndroid()
            while (true) {
                runCatching { verrou.withLock { tour() } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                withTimeoutOrNull(if (_vu.value.etat == EtatTunnel.Connecte) CALME_MS else TOUR_MS) { reveil.receive() }
            }
        }
        }
    }

    /** Le fichier choisi ; null : pris, sinon la raison en une phrase (jamais son contenu). */
    suspend fun importe(texte: String): String? = withContext(Dispatchers.IO) {
        val c = when (val l = ConfTunnel.lit(texte)) {
            is ConfTunnel.Lue.Refusee -> return@withContext l.phrase
            is ConfTunnel.Lue.Bonne -> l.conf
        }
        if (runCatching { config(c) }.isFailure) return@withContext "Ce fichier WireGuard est illisible."
        if (runCatching { coffre.enregistre(CLE, c.texte()) }.isFailure) return@withContext "L'autoradio n'a pas pu garder le fichier."
        verrou.withLock {
            coupe()
            conf = c
            raison = null
            memoire.ecrit(DIRECT, null)
            memoire.ecrit(HEURE, null)
            memoire.ecrit(ADRESSE, null)
            suivi.regle(false)
            suivi.regle(true)
        }
        journal("Tunnel : fichier importé.")
        if (boucle?.isActive != true) demarre()
        reveil.trySend(Unit)
        null
    }

    /** Quitte le tunnel ; rendu une fois coupé : l'application ouverte ensuite a Internet. */
    suspend fun quitte() = withContext(Dispatchers.IO) {
        verrou.withLock {
            suivi.quitte()
            if (suivi.direct) gardeDirect()
            coupe()
            montre()
        }
        journal("Tunnel quitté.")
    }

    fun reprend() {
        portee.launch(Dispatchers.IO) {
            verrou.withLock { memoire.ecrit(DIRECT, null); suivi.reprend(); raison = null }
            demarre()
            reveil.trySend(Unit)
        }
    }

    /** Cet appareil n'est plus l'autoradio : le tunnel se coupe, le fichier reste. */
    fun arrete() { if (boucle != null) portee.launch(Dispatchers.IO) { verrou.withLock { eteint() } } }

    /** « Oublier ce tunnel », ou l'oubli de l'appareil : le fichier, sa clé et la clé qui les chiffrait. */
    fun oublie() {
        portee.launch(Dispatchers.IO) {
            verrou.withLock {
                eteint()
                runCatching { coffre.effaceTout() }
                memoire.ecrit(DIRECT, null)
                memoire.ecrit(HEURE, null)
                memoire.ecrit(ADRESSE, null)
            }
        }
    }

    /** Un geste des réglages, ou l'avertissement accepté : le tunnel se coupe, puis [fais] ouvre l'application. */
    fun geste(g: GesteTunnel, ecran: Autoradio.Ecran?, signale: (String) -> Unit, fais: (GesteAutoradio) -> Unit) {
        when (g) {
            GesteTunnel.Importer -> ecran?.fichierTunnel { t ->
                portee.launch { signale((if (t == null) "Ce fichier est illisible." else importe(t)) ?: "Tunnel importé."); accorde(ecran, signale) }
            } ?: signale("Ouvrez Igor pour choisir le fichier.")
            GesteTunnel.Autoriser -> accorde(ecran, signale)
            GesteTunnel.Quitter -> portee.launch { quitte() }
            GesteTunnel.Reprendre -> reprend()
            GesteTunnel.Oublier -> oublie()
            is GesteTunnel.EnDirect -> portee.launch { quitte(); fais(g.geste) }
        }
    }

    /** L'accord d'Android, demandé une fois ; déjà donné, rien ne s'affiche. */
    private fun accorde(ecran: Autoradio.Ecran?, signale: (String) -> Unit) {
        if (_vu.value.etat == EtatTunnel.Absent && conf == null) return
        val question = runCatching { VpnService.prepare(ctx) }.getOrNull() ?: run { reprend(); return }
        ecran?.accordTunnel(question) { ok -> if (ok) reprend() else signale("Sans l'accord d'Android, le tunnel ne peut pas démarrer.") }
            ?: signale("Ouvrez Igor pour donner l'accord.")
    }

    // ── Sous le verrou ──

    private fun eteint() {
        boucle?.cancel()
        boucle = null
        suivi.regle(false)
        if (conf != null) coupe()
        conf = null
        raison = null
        suivi.suit(SuiviTunnel.Vu(SystemClock.elapsedRealtime(), reseaux.isNotEmpty(), autorise = false, monte = false, poignee = null))
        montre()
    }

    private fun lit(): ConfTunnel? = runCatching { coffre.lis(CLE) }.getOrNull()?.let { (ConfTunnel.lit(it) as? ConfTunnel.Lue.Bonne)?.conf }

    private fun regle() {
        suivi.regle(true)
        // Igor relancé pendant une navigation : il ne recoupe pas Waze. Au démarrage suivant de l'autoradio, le tunnel revient.
        if (SuiviTunnel.directTient(memoire.lit(DIRECT), demarrages(), SystemClock.elapsedRealtime())) suivi.quitte() else memoire.ecrit(DIRECT, null)
    }

    private fun gardeDirect() { directEcrit = SystemClock.elapsedRealtime(); memoire.ecrit(DIRECT, SuiviTunnel.gardeDirect(demarrages(), directEcrit)) }

    private suspend fun tour() {
        val c = conf ?: return
        val heure = System.currentTimeMillis()
        val gardee = memoire.lit(HEURE)?.toLongOrNull()
        val monte = monte()
        val maintenant = SystemClock.elapsedRealtime()
        val allume = ctx.getSystemService(PowerManager::class.java)?.isInteractive != false
        suivi.ecran(allume, maintenant)
        // La voiture a dormi : seulement écran allumé, un autoradio en veille ne refait pas son tunnel à chaque sursaut.
        if (allume) { val dormi = endormi(); if (dormi - sommeil > SOMMEIL_MS) suivi.reveil(); sommeil = dormi }
        if (reseauNeuf.getAndSet(false)) suivi.reseauNeuf()
        if (reseaux.isEmpty()) cherche()
        if (suivi.direct && allume && maintenant - directEcrit >= DIRECT_MS) gardeDirect()
        val avantDirect = suivi.direct
        val ordre = suivi.suit(SuiviTunnel.Vu(
            maintenant, reseaux.isNotEmpty(), runCatching { VpnService.prepare(ctx) == null }.getOrDefault(false), monte,
            if (monte) poignee(c, heure) else null, gardee != null && heure < gardee - ECART_MS,
        ))
        if (avantDirect && !suivi.direct) memoire.ecrit(DIRECT, null)
        when (ordre) {
            SuiviTunnel.Ordre.Rien -> Unit
            SuiviTunnel.Ordre.Monter, SuiviTunnel.Ordre.Relancer -> monte(c)
            SuiviTunnel.Ordre.Couper -> coupe()
        }
        if (suivi.etat == EtatTunnel.Connecte) {
            raison = null
            if (gardee == null || heure - gardee !in 0 until ECART_MS) memoire.ecrit(HEURE, heure.toString())
        }
        montre()
    }

    private fun monte(): Boolean = runCatching { moteur.getState(tunnel) == Tunnel.State.UP }.getOrDefault(false)

    private fun poignee(c: ConfTunnel, heure: Long): Long? = runCatching {
        moteur.getStatistics(tunnel).peer(Key.fromBase64(c.clePublique))?.latestHandshakeEpochMillis()?.takeIf { it > 0 }?.let { heure - it }
            // Dans le futur : l'horloge a été corrigée depuis, cet âge ne prouve plus rien.
            ?.takeIf { it > -ECART_MS }?.coerceAtLeast(0)
    }.getOrNull()

    /**
     * L'adresse du serveur, cherchée par le vrai réseau pendant que le tunnel en place reste fermé : la bibliothèque, elle, le
     * descend d'abord et ne cherche qu'ensuite, tout sortirait entre-temps. Introuvable : la dernière connue.
     */
    private suspend fun adresse(c: ConfTunnel): String? {
        val trouvee = portee.async(Dispatchers.IO) {
            reseaux.firstNotNullOfOrNull { r -> runCatching { r.getAllByName(c.hote) }.getOrNull()?.let { l -> l.firstOrNull { it is Inet4Address } ?: l.firstOrNull() } }?.hostAddress?.substringBefore('%')
        }
        val a = withTimeoutOrNull(NOM_MS) { trouvee.await() }
        if (a != null) memoire.ecrit(ADRESSE, a)
        return a ?: memoire.lit(ADRESSE)
    }

    /** Monte le tunnel, ou le relance avec l'adresse du jour. */
    private suspend fun monte(c: ConfTunnel) {
        val avant = raison
        val ip = adresse(c)
        raison = if (ip == null) "l'adresse du serveur est introuvable" else try {
            moteur.setState(tunnel, Tunnel.State.UP, Config.parse(c.texte(ip).byteInputStream()))
            refait = true
            null
        } catch (e: BackendException) {
            when (e.reason) {
                BackendException.Reason.DNS_RESOLUTION_FAILURE -> "l'adresse du serveur est introuvable"
                BackendException.Reason.VPN_NOT_AUTHORIZED -> "l'accord d'Android est à donner"
                else -> "Android refuse le tunnel"
            }
        } catch (e: InterruptedException) {
            throw kotlinx.coroutines.CancellationException("tunnel arrêté")
        } catch (e: Exception) {
            "Android refuse le tunnel"
        }
        raison?.takeIf { it != avant }?.let { journal("Tunnel : $it.") }
    }

    private fun coupe() { if (monte()) runCatching { moteur.setState(tunnel, Tunnel.State.DOWN, null) } }

    private fun montre() {
        val avant = _vu.value.etat
        val e = suivi.etat
        _vu.value = TunnelVu(if (suivi.regle && e == EtatTunnel.Absent) EtatTunnel.Connexion else e, raison.takeIf { e == EtatTunnel.Connexion })
        if (avant != _vu.value.etat) { journal("Tunnel : ${work.igor.voiture.ecrans.ReglesTunnel.mot(_vu.value.etat)}."); change(_vu.value.etat, refait); if (e == EtatTunnel.Connecte) refait = false }
    }

    private fun config(c: ConfTunnel): Config = c.texte().byteInputStream().use(Config::parse)

    /** Le nombre de démarrages de l'appareil : il change à chaque fois que l'autoradio s'allume vraiment. */
    private fun demarrages(): String = runCatching { Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(0).toString()

    /** Le temps passé endormi depuis le démarrage de l'appareil. */
    private fun endormi() = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()

    /** Un réseau qu'Android n'a pas annoncé (au réveil, l'annonce peut manquer) : « pas de réseau » n'est dit qu'après l'avoir cherché. */
    @Suppress("DEPRECATION")
    private fun cherche() {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.allNetworks.filterTo(reseaux) { n -> cm.getNetworkCapabilities(n)?.let { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) } == true }
        }
    }

    private fun brancheAndroid() {
        if (branche) return
        branche = true
        // Le vrai réseau, celui qui porte le tunnel : jamais le tunnel lui-même.
        val demande = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build()
        runCatching {
            ctx.getSystemService(ConnectivityManager::class.java)?.registerNetworkCallback(demande, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { reseaux += network; reseauNeuf.set(true); reveil.trySend(Unit) }
                override fun onLost(network: Network) { reseaux -= network; reveil.trySend(Unit) }
            })
        }
        runCatching {
            ctx.registerReceiver(object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    val allume = i.action == Intent.ACTION_SCREEN_ON
                    val t = SystemClock.elapsedRealtime()
                    portee.launch(Dispatchers.IO) { verrou.withLock { suivi.ecran(allume, t) }; reveil.trySend(Unit) }
                }
            }, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) })
        }
    }

    private companion object {
        const val CLE = "wireguard"
        const val DIRECT = "direct"
        const val HEURE = "heure"
        const val ADRESSE = "adresse"
        const val NOM_MS = 6_000L
        const val DIRECT_MS = 60_000L
        const val TOUR_MS = 2_000L
        const val CALME_MS = 10_000L
        const val ECART_MS = 60_000L
        const val SOMMEIL_MS = 5_000L
    }
}

/** Le fichier « .conf » choisi : du texte, d'une taille de fichier WireGuard ; null : illisible ou trop gros. */
internal object FichierTunnel {
    suspend fun lit(ctx: Context, uri: android.net.Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { f ->
                val t = ByteArray(ConfTunnel.TAILLE_MAX + 1)
                var n = 0
                while (n < t.size) { val lu = f.read(t, n, t.size - n); if (lu < 0) break; n += lu }
                if (n > ConfTunnel.TAILLE_MAX) null else t.decodeToString(0, n)
            }
        }.getOrNull()
    }
}
