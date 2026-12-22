package work.igor.telephone.maison

import work.igor.theme.defileSansCouper
import work.igor.theme.verre
import work.igor.theme.fondIgor
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.igor.commun.PorteOctets
import work.igor.commun.maison.MessageMaison
import work.igor.telephone.IgorColors
import work.igor.telephone.Notices
import work.igor.telephone.R
import work.igor.telephone.Site
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt

/** L'alarme en cours sur le téléphone : son message et les clichés déjà arrivés (dans l'ordre, null : pas encore). */
data class AlarmeVue(val alarme: MessageMaison.Alarme, val photos: List<Bitmap?>)

/*
 * L'alarme de la maison (plan du lot, A4) : une notification urgente, sur son propre canal (importance haute, le son
 * d'alarme du téléphone, vibration), en plein écran là où Android le permet. Elle part tout de suite, sans attendre les
 * clichés ; ceux-ci (trois au plus : la détection, +5 s, +10 s) sont lus par la porte signée du site (adresses signées
 * éphémères du cœur), redemandés tant qu'ils ne sont pas encore pris, puis montrés côte à côte dans la notification
 * (sans nouveau son) et en grand sur l'écran de l'alarme.
 */
object AlarmeMaison {
    private const val CANAL = "alarme-maison"
    private const val LARGEUR = 960
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO + kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> })
    private val verrou = Mutex()
    private var lecture: Job? = null

    private val _enCours = MutableStateFlow<AlarmeVue?>(null)
    val enCours: StateFlow<AlarmeVue?> = _enCours.asStateFlow()

    fun recoit(ctx: Context, a: MessageMaison.Alarme) {
        val c = ctx.applicationContext
        _enCours.value = AlarmeVue(a, a.photos.map { null })
        notifie(c, a, null, premiere = true)
        lecture?.cancel()
        if (a.photos.isEmpty()) return
        lecture = portee.launch {
            val client = runCatching { Site.client(c, readTimeoutMs = 15_000) }.getOrNull() ?: return@launch
            try {
                val porte = client.porte() as? PorteOctets ?: return@launch
                a.photos.mapIndexed { i, chemin ->
                    async {
                        val b = photo(porte, chemin) ?: return@async
                        verrou.withLock {
                            val v = _enCours.value?.takeIf { it.alarme == a } ?: return@withLock
                            val liste = v.photos.toMutableList().also { it[i] = b }
                            _enCours.value = v.copy(photos = liste)
                            notifie(c, a, montage(liste.filterNotNull()), premiere = false)
                        }
                    }
                }.awaitAll()
            } finally { runCatching { Site.keep(c, client) } }
        }
    }

    /** Un cliché, redemandé tant qu'il n'est pas encore pris ([ReglesMaison.attentePhoto]) ; null : pas de cliché. */
    private suspend fun photo(porte: PorteOctets, chemin: String): Bitmap? {
        var essai = 0
        while (true) {
            val r = try { porte.octets(chemin) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (r != null && r.status == 200 && r.bytes.isNotEmpty()) {
                return runCatching { BitmapFactory.decodeByteArray(r.bytes, 0, r.bytes.size, BitmapFactory.Options().apply { inSampleSize = 1 }) }.getOrNull()
            }
            val attente = ReglesMaison.attentePhoto(essai, r?.status ?: 503) ?: return null
            delay(attente); essai++
        }
    }

    /** Les clichés arrivés, côte à côte en 4:3, dans une seule image (la notification n'en montre qu'une). */
    private fun montage(photos: List<Bitmap>): Bitmap? {
        val m = ReglesMaison.montage(photos.size, LARGEUR)
        if (m.cases.isEmpty()) return null
        val sortie = Bitmap.createBitmap(LARGEUR, m.hauteur, Bitmap.Config.ARGB_8888)
        val c = Canvas(sortie)
        c.drawColor(0xFF131211.toInt())
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        photos.zip(m.cases).forEach { (b, k) ->
            // Recadrée au centre en 4:3, jamais étirée.
            val ratio = 4f / 3f
            val (lw, lh) = if (b.width.toFloat() / b.height > ratio) (b.height * ratio).toInt() to b.height else b.width to (b.width / ratio).toInt()
            val src = Rect((b.width - lw) / 2, (b.height - lh) / 2, (b.width + lw) / 2, (b.height + lh) / 2)
            c.drawBitmap(b, src, Rect(k.x, 0, k.x + k.l, k.h), p)
        }
        return sortie
    }

    private fun canal(c: Context) {
        val son = RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_ALARM) ?: android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, "Alarme de la maison", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Quand l'alarme de la maison se déclenche : urgente, avec le son d'alarme et les clichés de la caméra."
                setSound(son, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 600, 300, 600, 300, 600)
                setBypassDnd(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            })
    }

    private fun notifie(c: Context, a: MessageMaison.Alarme, image: Bitmap?, premiere: Boolean) {
        canal(c)
        val ecran = PendingIntent.getActivity(c, 33, Intent(c, AlarmeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val texte = listOfNotNull(a.heure?.let { "À $it" }, when (a.photos.size) { 0 -> null; 1 -> "1 cliché de la caméra"; else -> "${a.photos.size} clichés de la caméra" })
            .joinToString(" · ").ifEmpty { "Touchez pour voir." }
        val n = NotificationCompat.Builder(c, CANAL)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle(a.titre)
            .setContentText(texte)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            // Écran verrouillé : l'alarme et l'heure, jamais les clichés de l'intérieur (relecture de sécurité).
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(c, CANAL).setSmallIcon(R.drawable.ic_igor).setContentTitle(a.titre)
                .setContentText(listOfNotNull(a.heure?.let { "À $it" }, "déverrouillez pour voir les clichés").joinToString(" · "))
                .setCategory(NotificationCompat.CATEGORY_ALARM).setColor(0xFFE0372F.toInt()).build())
            .setColor(0xFFE0372F.toInt())
            .setAutoCancel(true)
            // Le son et la vibration une fois : l'arrivée des clichés met l'image à jour en silence.
            .setOnlyAlertOnce(true)
            .setContentIntent(ecran)
            .apply {
                if (image != null) setLargeIcon(image).setStyle(NotificationCompat.BigPictureStyle().bigPicture(image).bigLargeIcon(null as Bitmap?).setSummaryText(texte))
                if (premiere && ReglesMaison.pleinEcran(Build.VERSION.SDK_INT, Notices.fullScreenAllowed(c))) setFullScreenIntent(ecran, true)
            }
            .build()
        if (!Notices.allowed(c)) return
        try { NotificationManagerCompat.from(c).notify(Notices.ALARME_ID, n) } catch (_: SecurityException) {}
    }

    fun vu(ctx: Context) {
        runCatching { NotificationManagerCompat.from(ctx).cancel(Notices.ALARME_ID) }
        _enCours.value = null
    }
}

/** L'écran de l'alarme, même verrouillé : le titre, l'heure, les clichés en grand. Privé (non exporté). */
class AlarmeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        setContent {
            val v by AlarmeMaison.enCours.collectAsState()
            AlarmeVueEcran(v, verrouille, onDeverrouiller = {
                if (Build.VERSION.SDK_INT >= 26) getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() { verrouille = false }
                })
            }) { AlarmeMaison.vu(this); finish() }
        }
    }

    // Les clichés de l'intérieur ne se montrent qu'au téléphone déverrouillé (relecture de sécurité).
    private var verrouille by mutableStateOf(true)

    override fun onResume() {
        super.onResume()
        verrouille = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked ?: false
    }
}

@Composable
fun AlarmeVueEcran(v: AlarmeVue?, verrouille: Boolean = false, onDeverrouiller: () -> Unit = {}, onVu: () -> Unit) {
    Column(
        Modifier.fillMaxSize().fondIgor().defileSansCouper().padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(v?.alarme?.titre ?: "Alarme à la maison", style = txt.copy(fontSize = 26.sp, fontWeight = FontWeight.Medium, color = IgorColors.rouge), modifier = Modifier.padding(top = 24.dp))
        v?.alarme?.heure?.let { Text("À $it", style = txt.copy(fontSize = 16.sp, color = IgorColors.pale)) }
        if (verrouille && !v?.photos.isNullOrEmpty()) Bouton("Déverrouiller pour voir les clichés", onDeverrouiller, Modifier.fillMaxWidth())
        if (!verrouille) v?.photos?.forEachIndexed { i, b ->
            val m = Modifier.fillMaxWidth().aspectRatio(4f / 3f)
            if (b != null) Image(b.asImageBitmap(), "Cliché ${i + 1}", m.clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
            else Column(m.verre(14.dp), verticalArrangement = Arrangement.Center) {
                Text("Cliché ${i + 1} : en cours…", style = txt.copy(color = IgorColors.pale), modifier = Modifier.padding(16.dp))
            }
        }
        Bouton("Vu", onVu, Modifier.fillMaxWidth().padding(top = 8.dp), SorteBouton.PRINCIPAL)
    }
}
