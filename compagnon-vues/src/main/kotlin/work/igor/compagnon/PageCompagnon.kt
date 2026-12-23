package work.igor.compagnon

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * La page d'Igor Liaison et d'Igor Connect (croquis 185) : des [Bloc] posés de haut en bas sur le fond d'Igor. [montre]
 * ne refait que les blocs qui ont changé : un battement de cœur ne redessine pas les boutons sous le doigt.
 */
class PageCompagnon(contexte: Context, private val geste: (String) -> Unit) : FrameLayout(contexte) {
    private val d = resources.displayMetrics.density
    private val colonne = colonne()
    private var poses: List<Bloc> = emptyList()
    private val leger = police(R.font.barlow_light)
    private val courant = police(R.font.barlow_regular)
    private val demi = police(R.font.barlow_medium)

    init {
        background = Fond(d)
        val defile = ScrollView(contexte).apply { clipChildren = false; clipToPadding = false; isVerticalScrollBarEnabled = false; isFillViewport = true }
        colonne.setPadding(dp(22), dp(22), dp(22), dp(20))
        defile.addView(colonne)
        addView(defile)
        // Les barres d'Android et l'encoche : le fond passe dessous, le contenu commence après.
        setOnApplyWindowInsetsListener { _, i ->
            @Suppress("DEPRECATION")
            colonne.setPadding(dp(22) + i.systemWindowInsetLeft, dp(22) + i.systemWindowInsetTop, dp(22) + i.systemWindowInsetRight, dp(20) + i.systemWindowInsetBottom)
            i
        }
    }

    /** Pose la page dans [activite], le fond sous les barres d'Android. */
    fun installe(activite: Activity) {
        @Suppress("DEPRECATION")
        systemUiVisibility = SYSTEM_UI_FLAG_LAYOUT_STABLE or SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        @Suppress("DEPRECATION")
        activite.window.run { statusBarColor = Color.TRANSPARENT; navigationBarColor = Color.TRANSPARENT }
        activite.setContentView(this)
    }

    fun montre(blocs: List<Bloc>) {
        blocs.forEachIndexed { i, b ->
            if (poses.getOrNull(i) == b) return@forEachIndexed
            if (i < colonne.childCount) colonne.removeViewAt(i)
            colonne.addView(vue(b), i, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(sous(b)) })
        }
        while (colonne.childCount > blocs.size) colonne.removeViewAt(colonne.childCount - 1)
        poses = blocs.toList()
    }

    private fun sous(b: Bloc) = when (b) { is Bloc.Bouton -> 16; is Bloc.Intertitre -> 10; else -> 18 }

    private fun vue(b: Bloc): View = when (b) {
        is Bloc.Tete -> tete(b)
        is Bloc.Texte -> mot(b.texte, 15f, if (b.alerte) Teinte.AMBRE else Teinte.PALE).apply {
            setLineSpacing(0f, 1.12f)
            if (b.alerte) accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
        }
        is Bloc.Intertitre -> majuscules(b.texte, .18f).apply { setPadding(dp(4), 0, 0, 0); if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true }
        is Bloc.Etats -> etats(b)
        is Bloc.Chiffres -> chiffres(b)
        is Bloc.Pouls -> pouls(b)
        is Bloc.Bouton -> bouton(b)
    }

    private fun tete(b: Bloc.Tete) = rangee().apply {
        val teinte = if (b.bien) Teinte.VERT else Teinte.AMBRE
        addView(FrameLayout(context).apply {
            background = Pastille(d, teinte)
            addView(picto(b.picto, teinte), LayoutParams(dp(30), dp(30), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(62), dp(62)).apply { marginEnd = dp(16) })
        addView(colonne().apply {
            addView(mot(b.titre, 30f, Teinte.TEXTE, leger).apply { if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true })
            addView(mot(b.etat, 16f, teinte))
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
    }

    private fun etats(b: Bloc.Etats) = colonne().apply {
        background = Relief(d, 22 * d)
        setPadding(dp(18), dp(4), dp(18), dp(4))
        b.lignes.forEachIndexed { i, l ->
            if (i > 0) addView(View(context).apply { setBackgroundColor(Teinte.FILET) }, LinearLayout.LayoutParams(MATCH, maxOf(1, dp(1))))
            addView(rangee().apply {
                minimumHeight = dp(46)
                setPadding(0, dp(8), 0, dp(8))
                l.picto?.let { addView(picto(it, Teinte.PALE), LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(12) }) }
                addView(mot(l.nom, 16f, Teinte.TEXTE), LinearLayout.LayoutParams(WRAP, WRAP))
                addView(mot(l.valeur, 16f, when { !l.bien -> Teinte.AMBRE; l.fait -> Teinte.VERT; else -> Teinte.PALE }).apply { gravity = Gravity.END },
                    LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(16) })
                // Lu d'un trait par TalkBack : « Bluetooth, allumé ».
                isFocusable = true
                contentDescription = "${l.nom}, ${l.valeur}"
            }, LinearLayout.LayoutParams(MATCH, WRAP))
        }
    }

    private fun chiffres(b: Bloc.Chiffres) = rangee().apply {
        gravity = Gravity.FILL_VERTICAL
        b.chiffres.forEachIndexed { i, c ->
            addView(colonne().apply {
                background = Relief(d, 22 * d)
                setPadding(dp(18), dp(14), dp(18), dp(16))
                addView(majuscules(c.titre, .14f).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                addView(valeur(c.valeur, c.unite, 40f))
                c.note?.let { addView(mot(it, 14f, Teinte.PALE)) }
                c.jauge?.let {
                    addView(View(context).apply { background = Jauge(it / 100f, if (c.bien) Teinte.VERT else Teinte.AMBRE) },
                        LinearLayout.LayoutParams(MATCH, dp(8)).apply { topMargin = dp(8) })
                }
            }, LinearLayout.LayoutParams(0, MATCH, 1f).apply { if (i > 0) marginStart = dp(16) })
        }
    }

    private fun pouls(b: Bloc.Pouls) = colonne().apply {
        background = Relief(d, 22 * d)
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        addView(majuscules("Pouls en direct", .16f), LinearLayout.LayoutParams(WRAP, WRAP))
        addView(FrameLayout(context).apply {
            background = Halo(Teinte.ROUGE)
            addView(picto(Picto.Coeur, Teinte.ROUGE), LayoutParams(dp(38), dp(38), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(76), dp(76)).apply { topMargin = dp(14); bottomMargin = dp(8) })
        if (b.bpm != null) addView(valeur(b.bpm.toString(), "bpm", 64f), LinearLayout.LayoutParams(WRAP, WRAP))
        else addView(mot(b.attente, 16f, Teinte.TEXTE).apply { gravity = Gravity.CENTER })
        addView(mot(b.note, 14f, Teinte.PALE).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(10) })
    }

    private fun bouton(b: Bloc.Bouton) = rangee().apply {
        gravity = Gravity.CENTER
        minimumHeight = dp(52)
        setPadding(dp(20), dp(10), dp(20), dp(10))
        val encre = when (b.genre) { Genre.Principal -> Teinte.ENCRE; Genre.Simple -> Teinte.TEXTE; Genre.Discret -> Teinte.PALE }
        background = when (b.genre) {
            Genre.Principal -> Relief(d, 26 * d, Teinte.AMBRE_HAUT, Teinte.AMBRE_BAS, Teinte.AMBRE)
            Genre.Simple -> Relief(d, 26 * d)
            Genre.Discret -> Contour(d)
        }
        b.picto?.let { addView(picto(it, encre), LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(10) }) }
        addView(mot(b.texte, 16f, encre, demi).apply { gravity = Gravity.CENTER })
        isClickable = true
        isFocusable = true
        contentDescription = b.texte
        accessibilityDelegate = object : AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(hote: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(hote, info)
                info.className = "android.widget.Button"
            }
        }
        setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); geste(b.geste) }
        enfonce(this)
    }

    /** Le bouton s'enfonce sous le doigt et remonte, comme dans Igor. */
    private fun enfonce(v: View) = v.setOnTouchListener { b, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> b.animate().scaleX(.97f).scaleY(.97f).setDuration(90).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> b.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
        }
        false
    }

    private fun valeur(v: String, unite: String?, taille: Float) = rangee().apply {
        gravity = Gravity.BOTTOM
        isBaselineAligned = true
        addView(mot(v, taille, Teinte.TEXTE, leger).apply { maxLines = 1 })
        unite?.let { addView(mot(it, 18f, Teinte.PALE), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(4) }) }
    }

    private fun majuscules(t: String, espace: Float) = mot(t.uppercase(), 12f, Teinte.PALE, demi).apply { letterSpacing = espace; contentDescription = t }

    private fun mot(t: String, taille: Float, couleur: Int, lettres: Typeface = courant) = TextView(context).apply {
        text = t; textSize = taille; setTextColor(couleur); typeface = lettres; includeFontPadding = false
    }

    private fun picto(p: Picto, couleur: Int) = ImageView(context).apply {
        setImageResource(p.dessin); imageTintList = ColorStateList.valueOf(couleur); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    // Les ombres débordent des plaques : aucun parent ne rogne.
    private fun colonne() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
    private fun rangee() = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; clipChildren = false; clipToPadding = false }
    private fun police(id: Int): Typeface = runCatching { resources.getFont(id) }.getOrDefault(Typeface.DEFAULT)
    private fun dp(v: Int) = (v * d + .5f).toInt()

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
