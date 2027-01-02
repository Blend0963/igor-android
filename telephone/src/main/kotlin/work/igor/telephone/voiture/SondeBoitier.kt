package work.igor.telephone.voiture

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.voiture.android.ReglagesVoiture
import work.igor.voiture.android.Voiture
import work.igor.voiture.can.AvisSonde
import work.igor.voiture.can.DirectBord
import work.igor.voiture.can.LigneSonde
import work.igor.voiture.can.RapportCan
import work.igor.voiture.can.SondeCanVue
import work.igor.voiture.can.SuiviVolant
import work.igor.voiture.can.TextesDex
import work.igor.voiture.can.TramesCan
import work.igor.voiture.can.ValeursBord
import work.igor.voiture.ecrans.Pids
import work.igor.voiture.ecrans.Regles
import work.igor.voiture.obd.ChoixMesures

/**
 * « Test complet du boîtier CAN » (croquis 250) : toutes les pistes pour lire la voiture, cinq minutes au plus. Lecture seule :
 * rien n'est écrit dans un port, aucun message n'est envoyé au boîtier ni à ses applications ; à son service, seulement le lien et
 * son nom (la question standard d'Android). Le rapport reste sur l'autoradio.
 */
internal object SondeBoitier {
    val vue = MutableStateFlow<SondeCanVue?>(null)
    val enCours: Boolean get() = travail?.isActive == true
    private var travail: Job? = null
    @Volatile private var logcat: Process? = null
    private var touches = ArrayList<String>()
    private var direct = DirectBord()
    private var sous = 0
    private var dernier: ValeursBord? = null
    private val lignes = LinkedHashMap<String, LigneSonde>()
    private val parties = LinkedHashMap<String, List<String>>()
    private val recus = ConcurrentHashMap<String, String>()

    fun touche(nom: String) { if (enCours && touches.size < 30) { touches += nom; dis(TOUCHES, AvisSonde.Bon, touches.distinct().joinToString(" ").take(120)) } }

    fun arrete() { travail?.cancel() }

    fun lance(ctx: Context, portee: CoroutineScope, signale: (String) -> Unit) {
        if (enCours) return
        touches = ArrayList(); direct = DirectBord(); sous = 0; dernier = null; lignes.clear(); parties.clear(); recus.clear()
        for (n in listOf(PAGE, SOUS, AUTONOMIE, COMPTEUR, SERVICE, MESSAGES, TRAMES, TOUCHES, OBD, AUTRES)) lignes[n] = LigneSonde(n, AvisSonde.Attente, "en cours")
        vue.value = SondeCanVue(true, 0, lignes.values.toList())
        travail = portee.launch {
            val debut = System.currentTimeMillis()
            var recepteur: BroadcastReceiver? = null
            var lien: ServiceConnection? = null
            val trames = TramesCan()
            try {
                if (EssaiCan.service == null) EssaiCan.accessibilite(ctx, signale)
                EssaiCan.service?.suis()
                obd(ctx)
                val paquets = withContext(Dispatchers.IO) { inventaire(ctx) }
                lien = service(ctx)
                val actions = withContext(Dispatchers.IO) { textes(ctx, paquets) }
                recepteur = ecoute(ctx, actions)
                launch(Dispatchers.IO) { autres(ctx, paquets) }
                val journal = launch(Dispatchers.IO) { journal(ctx, trames) }
                fenetre(debut) { s -> vue.value = SondeCanVue(true, s, lignes.values.toList()); messages(actions.size); trames(trames, journal.isActive, ctx) }
            } finally {
                withContext(kotlinx.coroutines.NonCancellable) {
                    logcat?.destroy(); logcat = null
                    recepteur?.let { r -> runCatching { ctx.unregisterReceiver(r) } }
                    lien?.let { l -> runCatching { ctx.unbindService(l) } }
                    bilan(trames)
                    val texte = RapportCan.texte("Test complet du boîtier CAN · ${EssaiCan.appareil()}", lignes.values.toList(), parties.toList())
                    val ou = withContext(Dispatchers.IO) { runCatching { ecrit(ctx, texte) }.getOrNull() }
                    vue.value = SondeCanVue(false, ((System.currentTimeMillis() - debut) / 1000).toInt(), lignes.values.toList(), ou)
                }
            }
        }.also { j -> j.invokeOnCompletion { portee.launch { EssaiCan.service?.suis() } } }
    }

    private fun dis(nom: String, avis: AvisSonde, detail: String) { synchronized(lignes) { lignes[nom] = LigneSonde(nom, avis, detail) } }

    // ── La page des consommations, à nu puis sous la page d'Igor ──

    /** Une lecture de la voiture, d'où qu'elle vienne. */
    fun lu(v: ValeursBord) {
        if (!enCours || v.a == dernier?.a) return
        dernier = v
        if (BoutonsVolant.gestes?.ouverte == true) sous++
        direct.recoit(v, Regles.valeur(Voiture.etat.value, Pids.VITESSE))
    }

    private suspend fun fenetre(debut: Long, chaque: (Int) -> Unit) {
        var couvertA = 0L; var montre = 0; var essaye = false
        while (System.currentTimeMillis() - debut < DUREE_MS) {
            delay(500)
            val g = BoutonsVolant.gestes
            if (g != null) {
                if (!g.ouverte) g.lit { if (it) montre++ }
                // Dix secondes lues à nu : la page d'Igor se pose dessus dix secondes, pour savoir si la lecture continue dessous.
                if (!essaye && montre >= 20 && !g.ouverte) { essaye = true; couvertA = System.currentTimeMillis(); g.pose(volant = false); g.suite() }
                if (couvertA > 0 && System.currentTimeMillis() - couvertA > COUVERT_MS) { couvertA = 0; g.retire() }
            }
            page(couvertA > 0 || essaye || g?.ouverte == true)
            chaque(((System.currentTimeMillis() - debut) / 1000).toInt())
        }
    }

    private fun page(couverte: Boolean) {
        val d = direct
        if (EssaiCan.service == null) { dis(PAGE, AvisSonde.Attente, "accès Accessibilité à autoriser"); return }
        if (d.lectures == 0) { dis(PAGE, AvisSonde.Attente, "page à ouvrir avec le bouton du volant"); return }
        dis(PAGE, if (d.changements > 2) AvisSonde.Bon else AvisSonde.Partiel, listOfNotNull(
            "${d.lectures} lectures", "${d.changements} changements", "dont ${d.enRoulant} en roulant".takeIf { d.enRoulant > 0 }, d.rythmeS?.let { "toutes les ${"%.1f".format(java.util.Locale.FRENCH, it)} s" },
        ).joinToString(", "))
        if (sous > 0) dis(SOUS, AvisSonde.Bon, "toujours lisible, $sous lectures") else if (couverte) dis(SOUS, AvisSonde.Partiel, "aucune lecture pour l'instant")
        val v = d.dernier ?: return
        dis(AUTONOMIE, if (v.autonomieKm != null) AvisSonde.Bon else AvisSonde.Partiel, v.autonomieKm?.let { "${it.toInt()} km" } ?: "aucune valeur donnée par la voiture")
        dis(COMPTEUR, if (v.compteurKm != null) AvisSonde.Bon else AvisSonde.Aucun, v.compteurKm?.let { "${it.toInt()} km" } ?: "absent de la page")
    }

    // ── Les applications du fabricant ──

    private fun obd(ctx: Context) {
        val m = ReglagesVoiture(ctx)
        val v = Regles.valeur(Voiture.etat.value, PID_KM)
        val connues = ChoixMesures.connues(m)
        dis(OBD, if (v != null) AvisSonde.Bon else AvisSonde.Aucun, when { v != null -> "${v.toInt()} km"; connues.isEmpty() -> "mesures pas encore recherchées"; PID_KM in connues -> "annoncé, pas de valeur"; else -> "mesure A6 absente" })
    }

    private fun inventaire(ctx: Context): List<PackageInfo> {
        val pm = ctx.packageManager
        val tous = runCatching { pm.getInstalledPackages(0) }.getOrDefault(emptyList())
        // Un à un, avec leurs composants : tous ensemble, la réponse dépasse ce qu'Android laisse passer.
        val l = tous.filter { NOMS.containsMatchIn(it.packageName) && it.packageName != ctx.packageName }.take(40).mapNotNull { p ->
            runCatching { pm.getPackageInfo(p.packageName, PackageManager.GET_SERVICES or PackageManager.GET_PROVIDERS or PackageManager.GET_RECEIVERS or PackageManager.GET_ACTIVITIES) }.getOrNull()
        }
        partie("Applications du fabricant", l.flatMap { p ->
            listOf("${p.packageName} ${p.versionName.orEmpty()}") +
                p.services.orEmpty().filter { it.exported }.map { "  service ${it.name} ${it.permission.orEmpty()}" } +
                p.providers.orEmpty().filter { it.exported }.map { "  données ${it.authority} ${it.readPermission.orEmpty()}" } +
                p.receivers.orEmpty().filter { it.exported }.map { "  message ${it.name} ${it.permission.orEmpty()}" } +
                p.activities.orEmpty().filter { it.exported }.map { "  page ${it.name} ${it.permission.orEmpty()}" }
        })
        return l
    }

    /** Se lie au service du boîtier et lui demande son nom, rien d'autre. */
    private fun service(ctx: Context): ServiceConnection? {
        val s = runCatching { ctx.packageManager.getPackageInfo(SuiviVolant.BOITIER, PackageManager.GET_SERVICES).services.orEmpty().firstOrNull { it.exported && it.permission == null } }.getOrNull()
        if (s == null) { dis(SERVICE, AvisSonde.Aucun, "absent ou réservé au fabricant"); return null }
        dis(SERVICE, AvisSonde.Attente, "sans réponse pour l'instant")
        val c = object : ServiceConnection {
            override fun onServiceConnected(n: ComponentName, b: IBinder?) {
                val nom = runCatching { b?.interfaceDescriptor }.getOrNull()
                dis(SERVICE, if (nom.isNullOrEmpty()) AvisSonde.Partiel else AvisSonde.Bon, if (nom.isNullOrEmpty()) "réponse reçue, langage inconnu" else "répond : $nom")
                partie("Service du boîtier", listOf(s.name, "descripteur : ${nom.orEmpty()}"))
            }
            override fun onNullBinding(n: ComponentName) = dis(SERVICE, AvisSonde.Aucun, "aucun accès donné")
            override fun onServiceDisconnected(n: ComponentName) = Unit
        }
        val ok = runCatching { ctx.bindService(Intent().setClassName(SuiviVolant.BOITIER, s.name), c, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
        if (!ok) dis(SERVICE, AvisSonde.Aucun, "lien refusé par Android")
        return c
    }

    /** Les textes de leurs programmes : les noms des messages, les chemins, les propriétés. Rend les messages à écouter. */
    private fun textes(ctx: Context, paquets: List<PackageInfo>): List<String> {
        val messages = sortedSetOf<String>()
        for (p in paquets) {
            val fichier = p.applicationInfo?.sourceDir ?: continue
            val l = runCatching {
                ZipFile(fichier).use { z -> z.entries().asSequence().filter { it.name.matches(DEX) && it.size < DEX_MAX }.flatMap { e -> TextesDex.lit(z.getInputStream(e).use { it.readBytes() }) }.toList() }
            }.getOrDefault(emptyList())
            val m = TextesDex.messages(l); messages += m
            partie("Textes de ${p.packageName}", m + TextesDex.chemins(l))
        }
        return messages.toList().take(300)
    }

    private fun ecoute(ctx: Context, actions: List<String>): BroadcastReceiver? {
        if (actions.isEmpty()) return null
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val a = i.action ?: return
                @Suppress("DEPRECATION")
                val x = runCatching { i.extras?.let { e -> e.keySet().joinToString(" ") { k -> "$k=" + e.get(k).let { v -> if (v is ByteArray) TramesCan.hexa(v) else v.toString() }.take(160) } } }.getOrNull().orEmpty()
                if (recus.size < 80 || recus.containsKey(a)) recus[a] = x
            }
        }
        val f = IntentFilter().apply { actions.forEach(::addAction) }
        return runCatching { ContextCompat.registerReceiver(ctx, r, f, ContextCompat.RECEIVER_EXPORTED); r }.getOrNull()
    }

    private fun messages(n: Int) = dis(MESSAGES, if (recus.isNotEmpty()) AvisSonde.Bon else AvisSonde.Attente, "$n écoutés, ${recus.size} reçus")

    // ── Le journal d'Android (permission donnée par câble) ──

    private fun permis(ctx: Context) = ctx.checkSelfPermission(android.Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED

    private fun journal(ctx: Context, trames: TramesCan) {
        if (!permis(ctx)) return
        val p = runCatching { ProcessBuilder("logcat", "-v", "brief", "-T", "1").redirectErrorStream(true).start() }.getOrNull() ?: return
        // La lecture bloque : l'arrêt du test ferme le programme, et la lecture finit avec lui.
        logcat = p
        try {
            p.inputStream.bufferedReader().use { r ->
                while (true) {
                    val l = r.readLine() ?: break
                    val e = Voiture.etat.value
                    synchronized(trames) { trames.ligne(l, Regles.valeur(e, Pids.VITESSE), Regles.valeur(e, Pids.REGIME)) }
                }
            }
        } catch (_: java.io.IOException) {
        } finally { p.destroy() }
    }

    private fun trames(t: TramesCan, actif: Boolean, ctx: Context) {
        if (!permis(ctx)) { dis(TRAMES, AvisSonde.Partiel, "accès à autoriser par câble"); return }
        val n = synchronized(t) { t.recues }
        dis(TRAMES, if (n > 0) AvisSonde.Bon else AvisSonde.Attente, if (n > 0) "$n reçues" else if (actif) "aucune pour l'instant" else "journal d'Android fermé")
    }

    // ── Le reste : propriétés, réglages, données, ports ──

    private fun autres(ctx: Context, paquets: List<PackageInfo>) {
        val proprietes = runCatching { ProcessBuilder("getprop").redirectErrorStream(true).start().inputStream.bufferedReader().readLines().filter { UTILES.containsMatchIn(it) } }.getOrDefault(emptyList())
        val reglages = listOf(Settings.System.CONTENT_URI, Settings.Global.CONTENT_URI).flatMap { u -> donnees(ctx, u, 500).filter { UTILES.containsMatchIn(it) } }
        val partagees = paquets.flatMap { p -> p.providers.orEmpty().filter { it.exported && it.readPermission == null && it.authority != null }.flatMap { x ->
            val a = x.authority.substringBefore(';'); donnees(ctx, Uri.parse("content://$a"), 5).map { "$a : $it" }
        } }
        val ports = runCatching { File("/dev").list().orEmpty().filter { PORTS.containsMatchIn(it) }.sorted().map { "/dev/$it" + if (File("/dev/$it").canRead()) " lisible" else "" } }.getOrDefault(emptyList())
        partie("Propriétés", proprietes); partie("Réglages d'Android", reglages); partie("Données partagées", partagees); partie("Ports", ports)
        val n = proprietes.size + reglages.size + partagees.size
        dis(AUTRES, if (partagees.isNotEmpty()) AvisSonde.Bon else if (n > 0) AvisSonde.Partiel else AvisSonde.Aucun, "${proprietes.size} propriétés, ${reglages.size} réglages, ${partagees.size} données, ${ports.size} ports")
    }

    private fun donnees(ctx: Context, u: Uri, max: Int): List<String> = runCatching {
        ctx.contentResolver.query(u, null, null, null, null)?.use { c ->
            buildList { while (c.moveToNext() && size < max) add((0 until c.columnCount).joinToString(" ") { i -> c.getColumnName(i) + "=" + runCatching { c.getString(i) }.getOrNull().orEmpty().take(80) }) }
        }
    }.getOrNull().orEmpty()

    // ── La fin ──

    private fun bilan(t: TramesCan) {
        synchronized(t) {
            val v = direct.dernier?.let(t::valeurs).orEmpty(); val suivent = t.suivent()
            if (t.recues > 0) dis(TRAMES, AvisSonde.Bon, listOfNotNull("${t.recues} reçues, ${t.sortes().size} sortes", (suivent + v).firstOrNull()?.texte).joinToString(" · "))
            partie("Trames", t.sortes().map { "${it.cle} × ${it.nombre} : ${it.derniere} ; octets mobiles ${it.mobiles}" })
            partie("Ce que les trames semblent porter", (suivent + v).map { it.texte })
        }
        if (recus.isEmpty()) lignes[MESSAGES]?.let { dis(MESSAGES, AvisSonde.Aucun, it.detail) }
        partie("Messages reçus", recus.toSortedMap().map { (a, x) -> "$a $x" })
        direct.dernier?.let { partie("Dernière lecture", listOf(it.toString())) }
        if (touches.isEmpty()) dis(TOUCHES, AvisSonde.Aucun, "aucune")
        for ((n, l) in lignes.toMap()) if (l.avis == AvisSonde.Attente) dis(n, AvisSonde.Aucun, if (l.detail == "en cours") "sans résultat" else l.detail)
    }

    private fun partie(nom: String, l: List<String>) { synchronized(parties) { parties[nom] = l.take(400) } }

    /** Dans le dossier Téléchargements, lisible avec n'importe quel gestionnaire de fichiers ; rend son nom. */
    private fun ecrit(ctx: Context, texte: String): String {
        if (Build.VERSION.SDK_INT >= 29) {
            val r = ctx.contentResolver
            val u = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, FICHIER); put(MediaStore.Downloads.MIME_TYPE, "text/plain") })!!
            r.openOutputStream(u)!!.use { it.write(texte.toByteArray()) }
            val nom = r.query(u, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: FICHIER
            return "Download/$nom"
        }
        return File(ctx.getExternalFilesDir(null), FICHIER).also { it.writeText(texte) }.path
    }

    private const val PAGE = "Page des consommations"; private const val SOUS = "Sous la page d'Igor"; private const val AUTONOMIE = "Autonomie"; private const val COMPTEUR = "Compteur total"
    private const val SERVICE = "Service du boîtier"; private const val MESSAGES = "Messages du boîtier"; private const val TRAMES = "Trames dans le journal"; private const val TOUCHES = "Touches du volant"
    private const val OBD = "Kilométrage par OBD"; private const val AUTRES = "Réglages et ports"
    private const val FICHIER = "igor-boitier-can.txt"
    private const val DUREE_MS = 5 * 60_000L; private const val COUVERT_MS = 10_000L; private const val PID_KM = 0xA6; private const val DEX_MAX = 16_000_000L
    private val NOMS = Regex("""(?i)hcn|autochips|autocan|canbus|\bmcu|carservice|\.can\b""")
    private val UTILES = Regex("""(?i)(\b|_|\.)(can|canbus|car|trip|fuel|mile|mileage|mcu|odo)(\b|_|\.)""")
    private val PORTS = Regex("""(?i)^tty(S|MT|HS|USB|ACM)|can|mcu|^spi""")
    private val DEX = Regex("""classes\d*\.dex""")
}
