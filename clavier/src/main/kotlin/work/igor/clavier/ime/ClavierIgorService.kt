package work.igor.clavier.ime

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import work.igor.clavier.ipc.FournisseurAbsent
import work.igor.clavier.ipc.FournisseurIgor
import work.igor.clavier.noyau.ActionValider
import work.igor.clavier.noyau.Champ
import work.igor.clavier.noyau.Clavier as Noyau
import work.igor.clavier.noyau.Dispositions
import work.igor.clavier.noyau.Emojis
import work.igor.clavier.noyau.EtatFrappe
import work.igor.clavier.noyau.Gabarit
import work.igor.clavier.noyau.ReglagesClavier
import work.igor.clavier.noyau.ReglesChamp
import work.igor.clavier.noyau.ReglesVitesse
import work.igor.clavier.noyau.Saisie
import work.igor.clavier.noyau.Securite
import work.igor.clavier.noyau.Touche
import work.igor.clavier.ui.Clavier
import work.igor.clavier.ui.GestesClavier
import work.igor.clavier.ui.VueClavier

/*
 * Croquis 73 — le clavier du système d'Igor. Un `InputMethodService` dessiné avec Compose. Il lit le champ
 * (EditorInfo), dessine la bonne disposition et écrit par `InputConnection`. Il n'a NI Internet NI micro : les
 * suggestions d'Igor et la dictée viennent de l'application Igor ([FournisseurIgor]) ; par défaut elle est absente
 * (hors ligne), et le clavier marche seul (frappe + émojis), micro grisé.
 *
 * Le repli vers le clavier du système est toujours offert ([revenirAuClavierSysteme]) : on ne bloque jamais le
 * retour au clavier d'origine, gardé en secours.
 *
 * NON VÉRIFIÉ ICI : le cycle de vie Compose dans un IME et le branchement sur le vrai autoradio (activation,
 * sélection, survie au redémarrage) demandent un essai sur l'appareil, comme le dit le croquis.
 */
class ClavierIgorService : InputMethodService(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val registre = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val sauvegarde = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registre
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = sauvegarde.savedStateRegistry

    /** L'application Igor, quand elle est branchée (IPC signé). Absente par défaut : hors ligne. */
    private val igor: FournisseurIgor = FournisseurAbsent

    private val reglages = ReglagesClavier()
    private var champ = Champ()
    private var frappe = EtatFrappe()
    private var saisie = Saisie.Clavier
    private var dernierShift = Long.MIN_VALUE

    private var vue by mutableStateOf(vueRepos())

    override fun onCreate() {
        super.onCreate()
        sauvegarde.performRestore(null)
        registre.currentState = Lifecycle.State.CREATED
    }

    override fun onCreateInputView(): View {
        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@ClavierIgorService)
            setViewTreeViewModelStoreOwner(this@ClavierIgorService)
            setViewTreeSavedStateRegistryOwner(this@ClavierIgorService)
            setContent {
                Clavier(
                    vue,
                    GestesClavier(
                        onTouche = ::touche,
                        onOeil = ::demanderIgor,
                        onDicter = ::dicter,
                        onEmoji = ::inserer,
                        onSuggestion = ::inserer,
                        onProposition = ::inserer,
                        onClavierSysteme = ::revenirAuClavierSysteme,
                    ),
                )
            }
        }
        registre.currentState = Lifecycle.State.RESUMED
        return composeView
    }

    override fun onStartInput(info: EditorInfo?, restarting: Boolean) {
        super.onStartInput(info, restarting)
        champ = champDe(info)
        frappe = EtatFrappe()
        majVue()
    }

    override fun onDestroy() {
        registre.currentState = Lifecycle.State.DESTROYED
        store.clear()
        super.onDestroy()
    }

    // ── Les gestes ────────────────────────────────────────────────────────────────────────────────────────────────

    private fun touche(t: Touche) {
        val ic = currentInputConnection ?: return
        val maintenant = System.currentTimeMillis()
        when (t) {
            is Touche.Lettre -> {
                val r = Noyau.tape("", frappe, t, maintenant, dernierShift)
                ic.commitText(r.texte, 1)
                frappe = r.etat
            }
            Touche.Majuscule -> {
                frappe = Noyau.tape("", frappe, t, maintenant, dernierShift).etat
                dernierShift = maintenant
            }
            Touche.Effacer -> ic.deleteSurroundingText(1, 0)
            Touche.Espace -> ic.commitText(" ", 1)
            Touche.Valider -> if (!ic.performEditorAction(champ.action.toImeAction())) ic.commitText("\n", 1)
            is Touche.Page -> frappe = frappe.copy(page = t.page)
        }
        majVue()
    }

    private fun inserer(texte: String) {
        currentInputConnection?.commitText(texte, 1)
        majVue()
    }

    /** « Demander à Igor » (toucher l'œil) : sans mot de passe, et seulement si l'application Igor est là. */
    private fun demanderIgor() {
        if (champ.motDePasse || !igor.disponible) return
        // Le branchement réel (panneau « Demander à Igor », qui dit ce qui part) passe par l'application Igor.
    }

    /** La dictée : l'application Igor écoute le micro et renvoie le texte. Jamais depuis ce clavier. */
    private fun dicter() {
        if (champ.motDePasse || !igor.disponible) return
        // Le branchement réel (coroutine → igor.dicte() → commitText) passe par l'application Igor.
    }

    /** Toujours possible : rendre la main au clavier du système (le secours). */
    private fun revenirAuClavierSysteme() {
        val im = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        // Le sélecteur de clavier d'Android, même si le menu de l'autoradio cache l'écran des réglages.
        im.showInputMethodPicker()
    }

    // ── Le champ et la vue ────────────────────────────────────────────────────────────────────────────────────────

    private fun champDe(info: EditorInfo?): Champ {
        if (info == null) return Champ()
        val classe = info.inputType and InputType.TYPE_MASK_CLASS
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        val motDePasse = classe == InputType.TYPE_CLASS_TEXT &&
            (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) ||
            (classe == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        val numerique = classe == InputType.TYPE_CLASS_NUMBER || classe == InputType.TYPE_CLASS_PHONE
        val pasDApprentissage = info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        return Champ(motDePasse = motDePasse, numerique = numerique, pasDApprentissage = pasDApprentissage, action = actionDe(info))
    }

    private fun actionDe(info: EditorInfo): ActionValider =
        when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> ActionValider.Aller
            EditorInfo.IME_ACTION_SEARCH -> ActionValider.Chercher
            EditorInfo.IME_ACTION_SEND -> ActionValider.Envoyer
            EditorInfo.IME_ACTION_NEXT -> ActionValider.Suivant
            EditorInfo.IME_ACTION_DONE -> ActionValider.Ok
            else -> ActionValider.Retour
        }

    private fun motCourant(): String {
        val avant = currentInputConnection?.getTextBeforeCursor(32, 0)?.toString() ?: return ""
        return avant.takeLastWhile { !it.isWhitespace() }
    }

    private fun majVue() {
        val regles = Securite.regles(champ)
        val mot = motCourant()
        val emojis = if (regles.emojisProposes && mot.isNotEmpty()) Emojis.cherche(mot).map { it.symbole } else emptyList()
        vue = VueClavier(
            disposition = Dispositions.choisir(Gabarit.Autoradio, reglages),
            regles = regles,
            frappe = frappe,
            saisie = ReglesVitesse.saisiePourGabarit(Gabarit.Autoradio, saisie, null),
            nuit = reglages.nuit,
            igorDisponible = igor.disponible,
            emojis = emojis,
            paveNumerique = regles.paveNumerique,
            action = champ.action,
        )
    }

    private fun vueRepos(): VueClavier = VueClavier(
        disposition = Dispositions.choisir(Gabarit.Autoradio, ReglagesClavier()),
        regles = ReglesChamp(suggestions = true, apprentissage = true, emojisProposes = true, dictee = true, pressePapier = true, oeilOuvert = true, paveNumerique = false),
    )

    private fun ActionValider.toImeAction(): Int = when (this) {
        ActionValider.Aller -> EditorInfo.IME_ACTION_GO
        ActionValider.Chercher -> EditorInfo.IME_ACTION_SEARCH
        ActionValider.Envoyer -> EditorInfo.IME_ACTION_SEND
        ActionValider.Suivant -> EditorInfo.IME_ACTION_NEXT
        ActionValider.Ok -> EditorInfo.IME_ACTION_DONE
        ActionValider.Retour -> EditorInfo.IME_ACTION_UNSPECIFIED
    }
}
