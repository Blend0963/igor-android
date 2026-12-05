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
import work.igor.commun.LockMode
import work.igor.telephone.AppLock
import work.igor.telephone.IgorColors
import work.igor.telephone.LockAgain

/*
 * « Le verrou devient un choix » (plan du cœur, lot N, 6 décembre) : un geste qui l'exigeait passe, sans verrou réglé,
 * après une simple confirmation à l'écran ; avec un verrou réglé, il est redemandé (le code, ou l'empreinte), à chaque
 * geste. Le site garde ses propres garde-fous (signature de l'appareil, rôle administrateur).
 *
 * Ici pour les écrans du lot T (réglages du cœur) ; à fondre avec la règle du lot N à l'assemblage si elle est écrite
 * ailleurs (AppLock.kt).
 */

enum class Garde { CONFIRMER, CODE, EMPREINTE }

object GardeRegle {
    fun de(mode: LockMode): Garde = when (mode) {
        LockMode.None -> Garde.CONFIRMER
        LockMode.Code -> Garde.CODE
        LockMode.Biometric -> Garde.EMPREINTE
    }

    const val PHRASE = "Si vous avez mis un verrou, il vous est redemandé."
}

@Stable
class Gardien {
    internal class Attente(val question: String, val code: Boolean, val action: () -> Unit)
    internal var attente by mutableStateOf<Attente?>(null)

    /** Le geste [action] passe après la confirmation ou le verrou ; [refus] dit pourquoi il n'est pas parti. */
    fun protege(activity: FragmentActivity, question: String, refus: (String) -> Unit, action: () -> Unit) {
        when (GardeRegle.de(AppLock.mode(activity))) {
            Garde.CONFIRMER -> attente = Attente(question, false, action)
            Garde.CODE -> attente = Attente(question, true, action)
            Garde.EMPREINTE -> AppLock.askBiometric(activity, action) { refus("Rien n'a été envoyé.") }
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
