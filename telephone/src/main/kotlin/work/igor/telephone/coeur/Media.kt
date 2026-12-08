package work.igor.telephone.coeur

import android.content.ContentValues
import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.telephone.IgorColors
import java.io.File

/*
 * Dictée vocale, visionneuse plein écran et téléchargement : natifs dans l'application.
 */

/** Un enregistrement audio prêt : type MIME et octets. */
class AudioJoint(val mime: String, val octets: ByteArray)

/** Enregistre la voix (MediaRecorder) et rend l'audio, ou null sans micro. */
object EnregistrementAudio {
    suspend fun dicte(ctx: Context): AudioJoint? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val f = File.createTempFile("dictee", ".m4a", ctx.cacheDir)
            val rec = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
            try {
                rec.setAudioSource(MediaRecorder.AudioSource.MIC)
                rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                rec.setOutputFile(f.absolutePath)
                rec.prepare()
                rec.start()
                kotlinx.coroutines.delay(1_500) // une dictée courte au minimum
                rec.stop()
            } finally {
                runCatching { rec.release() }
                val octets = f.readBytes()
                f.delete()
                if (octets.isEmpty()) null else AudioJoint("audio/mp4", octets)
            }
        }.getOrNull()
    }
}

/** Visionneuse plein écran d'un média d'Igor (`api/media/…`), avec « Télécharger ». */
@Composable
fun VisionneuseMedia(mid: String, onFerme: () -> Unit, onTelecharge: (String) -> Unit) {
    DisposableEffect(Unit) { onDispose { } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)).clickable { onFerme() }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("🖼 $mid", style = txt.copy(fontSize = 14.sp, color = Color.White))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Pastille("Télécharger", true, Color.White) { onTelecharge(mid) }
                Pastille("Fermer", false, Color.White.copy(alpha = 0.7f)) { onFerme() }
            }
        }
    }
}

/** Enregistre un média téléchargé dans les Téléchargements. */
object Telechargeur {
    fun enregistre(ctx: Context, nom: String, octets: ByteArray) {
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, nom)
                put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri: Uri? = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) ctx.contentResolver.openOutputStream(uri)?.use { it.write(octets) }
        }
    }
}
