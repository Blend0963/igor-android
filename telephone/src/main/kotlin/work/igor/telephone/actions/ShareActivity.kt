package work.igor.telephone.actions

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import work.igor.commun.DeviceRules
import android.net.Uri
import work.igor.commun.coeur.Images
import work.igor.telephone.AskActivity
import work.igor.telephone.MainActivity
import work.igor.telephone.coeur.PiecesConversation
import work.igor.telephone.Store

/**
 * « Partager → Igor » (contrat § 4) : un texte ou un lien venu d'une autre
 * application ouvre la question à Igor, pré-remplie, à relire avant l'envoi.
 * Aucune route nouvelle. Une à quatre images (lot T du cœur) vont à la
 * conversation, avec le droit de les lire : elles y attendent la question
 * (« Qu'est-ce que c'est ? » si rien n'est écrit). Seules les adresses
 * `content://` passent : jamais un fichier de l'application elle-même.
 */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Un téléphone appairé seulement : ni la tablette, ni l'autoradio, ni une application pas encore appairée.
        val store = Store(applicationContext)
        if (!DeviceRules.phoneActions(store.role) || store.saved == null) { finish(); return }
        val text = shared(intent)
        val images = images(intent).filter { it.authority?.startsWith(packageName) != true }
        if (images.isNotEmpty()) {
            val i = PiecesConversation.intention(this, MainActivity::class.java, images)
                .putExtra(MainActivity.EXTRA_TALK, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            startActivity(i)
        } else if (text == null) {
            Toast.makeText(this, "Igor reçoit du texte, un lien, ou une à quatre images.", Toast.LENGTH_LONG).show()
        } else {
            startActivity(Intent(this, AskActivity::class.java).putExtra(AskActivity.EXTRA_SHARED, text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }

    companion object {
        /** Les images partagées (`content://` seulement, quatre au plus) ; vide si ce n'est pas un partage d'images. */
        @Suppress("DEPRECATION")
        fun images(i: Intent?): List<Uri> {
            if (i?.type?.startsWith("image/") != true) return emptyList()
            val uris = when (i.action) {
                Intent.ACTION_SEND -> listOfNotNull(i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
                Intent.ACTION_SEND_MULTIPLE -> i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                else -> emptyList()
            }
            return uris.filter { it.scheme == "content" }.take(Images.MAX)
        }

        /** Le texte partagé (et son sujet), en texte brut, 2000 caractères au plus ; null si rien de lisible. */
        fun shared(i: Intent?): String? {
            if (i?.action != Intent.ACTION_SEND || i.type?.startsWith("text/") != true) return null
            val text = i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            val subject = i.getStringExtra(Intent.EXTRA_SUBJECT)
            val all = listOfNotNull(subject?.takeIf { it.isNotBlank() && text?.contains(it) != true }, text).joinToString("\n")
            return all.filter { it == '\n' || !it.isISOControl() }.trim().take(2_000).ifEmpty { null }
        }
    }
}
