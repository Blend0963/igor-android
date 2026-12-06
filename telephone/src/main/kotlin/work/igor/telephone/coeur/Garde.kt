package work.igor.telephone.coeur

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import work.igor.commun.Garde
import work.igor.commun.LockRules
import work.igor.telephone.AppLock
import work.igor.telephone.IgorColors
import work.igor.telephone.LockAgain

/*
 * « Le verrou devient un choix » (6 décembre) : une seule règle pour toute l'application, LockRules.garde (commun,
 * essayée dans GardeTest) ; elle sert aux mises à jour, aux appareils, aux réglages d'Igor (ReglagesScreen,
 * DevicesScreen, MajScreen) et ici aux écrans du cœur (réglages du cœur, effacements de la mémoire).
 * Sans verrou réglé, une confirmation à l'écran suffit (aucune si le geste vient d'en avoir une) ; avec un verrou,
 * il est redemandé (le code, ou l'empreinte), à chaque geste. Le site garde ses propres garde-fous.
 */

object GardeRegle {
    const val PHRASE = "Si vous avez mis un verrou, il vous est redemandé."
    /** Aucune activité trouvée pour demander le verrou : le geste ne part pas (jamais sans garde). */
    const val SANS_ECRAN = "Rien n'a été envoyé : rouvrez Igor et recommencez."
}

/**
 * L'activité qui porte l'écran, en remontant les [android.content.ContextWrapper] (Compose peut donner un contexte
 * enveloppé, un thème par exemple) ; null si aucune.
 */
fun android.content.Context.activiteFragment(): FragmentActivity? =
    generateSequence(this) { (it as? android.content.ContextWrapper)?.baseContext }.take(20).firstNotNullOfOrNull { it as? FragmentActivity }

@Stable
class Gardien {
    internal class Attente(val question: String, val code: Boolean, val action: () -> Unit)
    internal var attente by mutableStateOf<Attente?>(null)

    /**
     * Le geste [action] passe après la confirmation ou le verrou ; [refus] dit pourquoi il n'est pas parti.
     * [dejaConfirme] : l'écran vient de demander une confirmation (« Effacer », « Tout effacer ») ; sans verrou, il part.
     */
    fun protege(activity: FragmentActivity, question: String, refus: (String) -> Unit, dejaConfirme: Boolean = false, action: () -> Unit) {
        when (LockRules.garde(AppLock.mode(activity), dejaConfirme)) {
            Garde.Passe -> action()
            Garde.Confirmation -> attente = Attente(question, false, action)
            Garde.Code -> attente = Attente(question, true, action)
            Garde.Empreinte -> AppLock.askBiometric(activity, action) { refus("Rien n'a été envoyé.") }
        }
    }
}

@Composable
fun rememberGardien(): Gardien = remember { Gardien() }

/** À poser au-dessus de l'écran : la feuille de confirmation, ou le code. */
@Composable
fun GardienHote(g: Gardien, activity: FragmentActivity?, refus: (String) -> Unit) {
    val a = g.attente ?: return
    if (a.code && activity != null) {
        LockAgain(activity, onOpen = { g.attente = null; a.action() }, onCancel = { g.attente = null; refus("Rien n'a été envoyé.") })
        return
    }
    Feuille(onFerme = { g.attente = null; refus("Rien n'a été envoyé.") }) {
        TitreFeuille(a.question)
        Text(GardeRegle.PHRASE, style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 6.dp))
        DeuxBoutons("Annuler", { g.attente = null; refus("Rien n'a été envoyé.") }, "Confirmer", { g.attente = null; a.action() })
    }
}
