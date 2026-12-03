package work.igor.telephone.actions

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import work.igor.commun.DeviceRules
import work.igor.telephone.AskActivity
import work.igor.telephone.Store

/**
 * « Partager → Igor » (contrat § 4) : un texte ou un lien venu d'une autre
 * application ouvre la question à Igor, pré-remplie, à relire avant l'envoi.
 * Aucune route nouvelle. Les images ne passent pas encore : la question à
 * Igor n'accepte pas de pièce jointe dans l'application.
 */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Un téléphone appairé seulement : ni la tablette, ni l'autoradio, ni une application pas encore appairée.
        val store = Store(applicationContext)
        if (!DeviceRules.phoneActions(store.role) || store.saved == null) { finish(); return }
        val text = shared(intent)
        if (text == null) {
            Toast.makeText(this, "Igor ne reçoit encore que du texte ou un lien.", Toast.LENGTH_LONG).show()
        } else {
            startActivity(Intent(this, AskActivity::class.java).putExtra(AskActivity.EXTRA_SHARED, text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }

    companion object {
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
