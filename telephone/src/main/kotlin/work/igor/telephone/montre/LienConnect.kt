package work.igor.telephone.montre

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.connect.contrat.Canal
import work.igor.connect.contrat.DeConnect
import work.igor.connect.contrat.DonneesAgps
import work.igor.connect.contrat.EnvoyerParcours
import work.igor.connect.contrat.Fichier
import work.igor.connect.contrat.ImporterFit
import work.igor.connect.contrat.ParcoursEtat
import work.igor.connect.contrat.VersConnect
import work.igor.connect.contrat.Wire
import java.io.FileInputStream

/** Le transport vers le service d'Igor Connect : sur Android, [CanalAndroid] ; dans les essais, un faux. */
interface CanalConnect {
    /** Lie le service ; faux s'il est absent, d'une autre signature, ou mal protégé. */
    fun lie(recepteur: RecepteurConnect): Boolean
    /** Pourquoi la dernière liaison a été refusée (en français, sans donnée), ou null. */
    val cause: String? get() = null
    /** Un message du contrat (JSON) ; faux s'il n'a pas pu partir. */
    fun envoie(json: String): Boolean
    /** Un en-tête (JSON) et ses octets, par un tube ([Canal.QUOI_FICHIER]) ; faux s'il n'a pas pu partir. */
    fun envoieFichier(entete: String, octets: ByteArray): Boolean
    fun delie()
}

/** Ce que le transport remet au lien. */
interface RecepteurConnect {
    fun connecte()
    fun deconnecte()
    /**
     * La liaison est morte et ne reviendra pas seule (`onBindingDied` : Connect mis à jour ou arrêté de force pendant
     * qu'Igor tournait) : il faut délier puis relier.
     */
    fun perdue()
    fun json(s: String)
    fun fichier(entete: String, octets: ByteArray?)
}

/** Les règles de liaison, pures (essayées sur la JVM). */
object LienRegles {
    /** PackageManager.SIGNATURE_MATCH. */
    const val SIGNATURE_PAREILLE = 0

    /**
     * Igor ne lie que le service du paquet [Canal.PAQUET_CONNECT], signé de la même clé que lui
     * (`checkSignatures` = SIGNATURE_MATCH), et exporté seulement avec la permission de signature [Canal.PERMISSION] :
     * une autre application qui imiterait Connect n'a ni la clé ni le nom.
     */
    fun serviceAcceptable(signatures: Int, paquet: String?, permission: String?): Boolean =
        memeCle(signatures) && paquet == Canal.PAQUET_CONNECT && permission == Canal.PERMISSION

    /** `checkSignatures(Igor, Connect)` dit que Connect est signée de la même clé qu'Igor. */
    fun memeCle(signatures: Int): Boolean = signatures == SIGNATURE_PAREILLE

    /** Pourquoi Igor refuse de lier le service trouvé (ou introuvable), en mots ; null s'il est acceptable. */
    fun refus(resolu: Boolean, signatures: Int, paquet: String?, permission: String?): String? = when {
        !resolu -> "le service d'Igor Connect est introuvable : mettez-la à jour"
        !memeCle(signatures) -> "Igor Connect n'est pas signée de la même clé qu'Igor : installez les deux de la même version"
        !serviceAcceptable(signatures, paquet, permission) -> "le service d'Igor Connect n'est pas protégé comme prévu"
        else -> null
    }

    /**
     * Un message n'est lu que s'il vient de Connect : son uid connu (le service lié), et l'uid de l'expéditeur que le
     * Messenger d'Android a noté identique. Avant la liaison, ou sans expéditeur connu, rien n'est lu.
     */
    fun expediteurAcceptable(uidConnect: Int, sendingUid: Int): Boolean = uidConnect >= 0 && sendingUid == uidConnect
}

/**
 * Le lien avec Igor Connect (contrat `connect-contrat`, `Canal`) : les ordres d'Igor partent en JSON ; ceux donnés
 * avant la liaison attendent ([ATTENTE_MAX] au plus, les plus anciens tombent) et partent dans l'ordre à la liaison.
 * Ce qui vient de Connect est lu par Wire : un message incompris est ignoré, jamais une exception. Aucune valeur n'est
 * notée dans le journal.
 */
class LienConnect(
    private val canal: CanalConnect,
    private val ecoute: (DeConnect) -> Unit,
    private val fichier: (Fichier, ByteArray?) -> Unit,
) : RecepteurConnect {
    private val _lie = MutableStateFlow(false)
    val lie: StateFlow<Boolean> = _lie.asStateFlow()
    private val attente = ArrayDeque<String>()
    private var ouvert = false

    /** Lie le service (une fois) ; faux si Connect n'est pas là ou n'est pas digne de confiance. */
    @Synchronized fun ouvre(): Boolean {
        if (ouvert) return true
        ouvert = canal.lie(this)
        return ouvert
    }

    /** Une liaison qui ne répond pas : délier, puis relier. */
    @Synchronized fun relie(): Boolean {
        if (_lie.value) return true
        if (ouvert) canal.delie()
        ouvert = canal.lie(this)
        return ouvert
    }

    @Synchronized fun ferme() {
        if (ouvert) canal.delie()
        ouvert = false
        _lie.value = false
    }

    fun envoie(m: VersConnect) {
        val json = Wire.encode(m)
        synchronized(this) {
            if (_lie.value && canal.envoie(json)) return
            attente.addLast(json)
            while (attente.size > ATTENTE_MAX) attente.removeFirst()
        }
    }

    /**
     * Un parcours et ses points ([work.igor.connect.contrat.PointsFichier]). Pas de file d'attente : sans liaison, faux
     * tout de suite, et l'écran le dit (un fichier de plusieurs Mo n'attend pas en mémoire).
     */
    fun envoieParcours(m: EnvoyerParcours, octets: ByteArray): Boolean {
        if (!_lie.value) return false
        return canal.envoieFichier(Wire.encode(m), octets)
    }

    /** Un fichier de l'historique de Gadgetbridge ; comme un parcours, sans file d'attente : faux sans liaison. */
    fun envoieImport(m: ImporterFit, octets: ByteArray): Boolean {
        if (!_lie.value) return false
        return canal.envoieFichier(Wire.encode(m), octets)
    }

    /** Un fichier de données satellites (1 Mo au plus) ; comme un parcours, sans file d'attente : faux sans liaison. */
    fun envoieAgps(m: DonneesAgps, octets: ByteArray): Boolean {
        if (!_lie.value) return false
        return canal.envoieFichier(Wire.encode(m), octets)
    }

    override fun connecte() {
        synchronized(this) {
            _lie.value = true
            while (attente.isNotEmpty()) { if (!canal.envoie(attente.first())) break; attente.removeFirst() }
        }
    }

    override fun deconnecte() { _lie.value = false }

    /** Pourquoi Igor n'est pas lié à Connect (pour l'écran), ou null s'il l'est. */
    @Synchronized fun cause(): String? = when {
        _lie.value -> null
        ouvert -> SANS_REPONSE
        else -> canal.cause ?: "liaison pas encore demandée"
    }

    /** La liaison est morte : on délie et on relie tout de suite (sinon Igor resterait sans Connect jusqu'à son arrêt). */
    override fun perdue() {
        synchronized(this) {
            _lie.value = false
            if (ouvert) canal.delie()
            ouvert = canal.lie(this)
        }
    }

    override fun json(s: String) { Wire.decodeDeConnect(s)?.let(ecoute) }

    override fun fichier(entete: String, octets: ByteArray?) { Wire.decodeFichier(entete)?.let { fichier(it, octets) } }

    companion object {
        const val ATTENTE_MAX = 50
        const val SANS_REPONSE = "liaison demandée, Igor Connect n'a pas encore répondu"
    }
}

/** L'état de l'envoi de parcours en cours : seuls les [ParcoursEtat] de son id comptent. */
class SuiviParcours {
    private val _etat = MutableStateFlow<ParcoursEtat?>(null)
    val etat: StateFlow<ParcoursEtat?> = _etat.asStateFlow()
    @Volatile private var id: String? = null

    fun commence(id: String) { this.id = id; _etat.value = null }

    /** Vrai si l'état est celui de l'envoi en cours (et alors gardé). */
    fun recu(e: ParcoursEtat): Boolean {
        if (e.id != id) return false
        _etat.value = e
        return true
    }
}

/**
 * Le transport sur Android : `bindService` sur [Canal.ACTION] du paquet [Canal.PAQUET_CONNECT], après avoir vérifié la
 * signature et la protection du service ([LienRegles]) ; puis des `Messenger` dans les deux sens. Les messages qui
 * arrivent sont aussi vérifiés : ils doivent venir de l'identifiant (uid) de Connect.
 */
class CanalAndroid(context: Context) : CanalConnect {
    private val ctx = context.applicationContext
    private val fil = HandlerThread("igor-connect").apply { start() }
    private var service: Messenger? = null
    private var recepteur: RecepteurConnect? = null
    private var liaison: ServiceConnection? = null
    private var uidConnect = -1
    @Volatile override var cause: String? = null
        private set

    private val moi = Messenger(Handler(fil.looper) { m -> recoit(m); true })

    @SuppressLint("WrongConstant")
    override fun lie(recepteur: RecepteurConnect): Boolean {
        val pm = ctx.packageManager
        val intent = Intent(Canal.ACTION).setComponent(ComponentName(Canal.PAQUET_CONNECT, Canal.SERVICE))
        val info = runCatching { pm.resolveService(intent, 0)?.serviceInfo }.getOrNull()
        val signatures = runCatching { pm.checkSignatures(ctx.packageName, Canal.PAQUET_CONNECT) }.getOrDefault(PackageManager.SIGNATURE_NO_MATCH)
        cause = LienRegles.refus(info != null, signatures, info?.packageName, info?.permission)
        if (info == null || cause != null) return false
        uidConnect = info.applicationInfo?.uid ?: -1
        this.recepteur = recepteur
        val c = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) { service = Messenger(binder); recepteur.connecte() }
            override fun onServiceDisconnected(name: ComponentName) { service = null; recepteur.deconnecte() }
            override fun onBindingDied(name: ComponentName) { service = null; recepteur.perdue() }
        }
        val essai = runCatching { ctx.bindService(intent, c, Context.BIND_AUTO_CREATE) }
        val ok = essai.getOrDefault(false)
        cause = if (ok) null else "Android a refusé la liaison" + (essai.exceptionOrNull()?.let { " (${it.javaClass.simpleName})" } ?: "")
        if (ok) liaison = c else runCatching { ctx.unbindService(c) }
        return ok
    }

    override fun envoie(json: String): Boolean {
        val s = service ?: return false
        val m = Message.obtain(null, Canal.QUOI_JSON).apply {
            data = Bundle().apply { putString(Canal.CLE_JSON, json) }
            replyTo = moi
        }
        return runCatching { s.send(m) }.isSuccess
    }

    override fun envoieFichier(entete: String, octets: ByteArray): Boolean {
        val s = service ?: return false
        val (lecture, ecriture) = runCatching { ParcelFileDescriptor.createPipe() }.getOrNull() ?: return false
        // L'écriture dans le tube se fait à part : Connect lit pendant qu'on écrit (le tube ne garde que 64 Ko).
        Thread({
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(ecriture).use { it.write(octets) }
            } catch (_: Exception) {
            }
        }, "igor-connect-parcours").start()
        val m = Message.obtain(null, Canal.QUOI_FICHIER).apply {
            data = Bundle().apply {
                putString(Canal.CLE_JSON, entete)
                putParcelable(Canal.CLE_FICHIER, lecture)
            }
            replyTo = moi
        }
        val ok = runCatching { s.send(m) }.isSuccess
        // Le message a sa propre copie du descripteur : la nôtre se ferme. Si rien n'est parti, l'écrivain s'arrête.
        runCatching { lecture.close() }
        return ok
    }

    override fun delie() {
        liaison?.let { runCatching { ctx.unbindService(it) } }
        liaison = null; service = null; recepteur = null
    }

    private fun recoit(m: Message) {
        val r = recepteur ?: return
        // Seulement Connect : un message d'un autre processus est jeté.
        if (!LienRegles.expediteurAcceptable(uidConnect, m.sendingUid)) return
        val json = runCatching { m.data?.getString(Canal.CLE_JSON) }.getOrNull() ?: return
        when (m.what) {
            Canal.QUOI_JSON -> r.json(json)
            Canal.QUOI_FICHIER -> {
                @Suppress("DEPRECATION")
                val pfd = runCatching { m.data?.getParcelable<ParcelFileDescriptor>(Canal.CLE_FICHIER) }.getOrNull()
                r.fichier(json, pfd?.let(::litTout))
            }
        }
    }

    /** Le fichier entier (64 Mo au plus), puis fermé. */
    private fun litTout(pfd: ParcelFileDescriptor): ByteArray? = try {
        FileInputStream(pfd.fileDescriptor).use { entree ->
            val out = java.io.ByteArrayOutputStream()
            val tampon = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = entree.read(tampon)
                if (n < 0) break
                total += n
                if (total > work.igor.commun.montre.Recolte.TAILLE_MAX) return null
                out.write(tampon, 0, n)
            }
            out.toByteArray()
        }
    } catch (_: Exception) {
        null
    } finally {
        runCatching { pfd.close() }
    }
}
