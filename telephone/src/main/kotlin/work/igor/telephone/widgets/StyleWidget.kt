package work.igor.telephone.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import work.igor.commun.meteo.NiveauMoment
import work.igor.commun.meteo.OuvreMoment
import work.igor.telephone.AskActivity
import work.igor.telephone.IgorColors
import work.igor.telephone.MainActivity
import work.igor.telephone.Ouverture
import work.igor.telephone.R

/*
 * La grammaire commune des widgets d'Igor (croquis 97, § 4) : même fond, mêmes coins, la petite étiquette avec le point
 * rouge, l'œil, les couleurs d'Igor ; toucher ouvre la page qui va avec. Tous les widgets la prennent ici.
 */

internal object S {
    val fond = ColorProvider(IgorColors.fond)
    val texte = ColorProvider(IgorColors.texte)
    val pale = ColorProvider(IgorColors.pale)
    val rouge = ColorProvider(IgorColors.rouge)
    val ambre = ColorProvider(IgorColors.ambre)
    val orange = ColorProvider(IgorColors.orange)
    val cyan = ColorProvider(IgorColors.cyan)
    val vert = ColorProvider(IgorColors.vert)

    fun t(size: Int, color: ColorProvider = texte, weight: FontWeight = FontWeight.Normal) = TextStyle(color = color, fontSize = size.sp, fontWeight = weight)

    fun ton(t: TonOeil): ColorProvider = when (t) {
        TonOeil.ROUGE -> rouge; TonOeil.AMBRE -> ambre; TonOeil.VERT -> vert; TonOeil.CYAN -> cyan; TonOeil.VIOLET -> ColorProvider(IgorColors.violet)
    }
}

/** La carte d'un widget sans contenu dessiné (« Ouvrez Igor », une erreur) : la plaque mate, 18 de marge. */
@Composable
internal fun CarteWidget(modifier: GlanceModifier = GlanceModifier, content: @Composable () -> Unit) {
    Box(modifier.background(ImageProvider(R.drawable.widget_fond_verre)).cornerRadius(28.dp).padding(18.dp)) { content() }
}

/** La plaque seule, bord à bord : la toile ([ToileWidget]) porte ses marges elle-même. */
@Composable
internal fun PlaqueWidget(fond: Int = R.drawable.widget_fond_verre, content: @Composable () -> Unit) {
    Box(GlanceModifier.fillMaxSize().background(ImageProvider(fond)).cornerRadius(28.dp)) { content() }
}

/** L'étiquette d'un widget : le point rouge d'Igor et le nom, petit et pâle. */
@Composable
internal fun EtiquetteWidget(texte: String, modifier: GlanceModifier = GlanceModifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.size(7.dp).background(S.rouge).cornerRadius(4.dp)) {}
        Spacer(GlanceModifier.width(6.dp))
        // Croquis 176, § 4 : l'en-tête en capitales (Glance ne sait pas espacer les lettres).
        Text(texte.uppercase(java.util.Locale.FRENCH), style = S.t(11, S.pale, FontWeight.Medium), maxLines = 1)
    }
}

/** L'œil d'Igor, teinté selon le ton (le dessin est rouge ; la teinte le remplace). */
@Composable
internal fun OeilWidget(ton: TonOeil, taille: Int, modifier: GlanceModifier = GlanceModifier) {
    Image(ImageProvider(R.drawable.oeil), "Igor", modifier.size(taille.dp), colorFilter = ColorFilter.tint(S.ton(ton)))
}

@Composable
internal fun OuvrezIgorWidget(titre: String, detail: String = "Ouvrez Igor") {
    Column(GlanceModifier.fillMaxSize().clickable(actionStartActivity<MainActivity>()), verticalAlignment = Alignment.CenterVertically) {
        EtiquetteWidget(titre)
        Text(detail, style = S.t(15), maxLines = 2)
    }
}

/**
 * Le jeton des widgets (relecture de sécurité) : MainActivity est exportée, donc n'importe quelle application pourrait
 * lui demander l'écran Météo ou un tableau. Les intentions des widgets portent ce jeton aléatoire, créé une fois et
 * gardé dans les préférences de l'application ; sans lui, `igor.meteo` et `igor.tableau` sont ignorés.
 */
object JetonWidget {
    const val EXTRA = "igor.jeton"
    private const val PREFS = "igor-widgets-jeton"

    fun nouveau(): String = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    @Synchronized
    fun de(ctx: android.content.Context): String {
        val p = ctx.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        p.getString("jeton", null)?.takeIf { it.length == 64 }?.let { return it }
        return nouveau().also { p.edit().putString("jeton", it).commit() }
    }

    /** Comparaison en temps constant ; un jeton vide ou absent ne vaut jamais. */
    fun egal(recu: String?, attendu: String): Boolean =
        !recu.isNullOrEmpty() && attendu.isNotEmpty() && java.security.MessageDigest.isEqual(recu.toByteArray(), attendu.toByteArray())
}

/** Ce qu'ouvre un toucher : seulement des pages de l'application, jamais un geste sur la maison. */
internal object OuvreWidget {
    const val EXTRA_METEO = "igor.meteo"
    const val EXTRA_TABLEAU = "igor.tableau"
    private val METEO = ActionParameters.Key<String>(EXTRA_METEO)
    private val TABLEAU = ActionParameters.Key<String>(EXTRA_TABLEAU)
    private val JETON = ActionParameters.Key<String>(JetonWidget.EXTRA)
    private val PARLER = ActionParameters.Key<Boolean>(MainActivity.EXTRA_TALK)
    private val AGENDA = ActionParameters.Key<Boolean>(Ouverture.EXTRA_AGENDA)
    private val PARTAGE = ActionParameters.Key<String>(AskActivity.EXTRA_SHARED)

    fun application(): Action = actionStartActivity<MainActivity>()
    fun meteo(lieu: String, jeton: String): Action = actionStartActivity<MainActivity>(actionParametersOf(METEO to lieu, JETON to jeton))
    fun bourse(ctx: android.content.Context): Action = androidx.glance.appwidget.action.actionStartActivity(
        android.content.Intent(ctx, MainActivity::class.java).putExtra(Ouverture.EXTRA_OUVRE, "panneau/bourse")
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP))
    fun conversation(): Action = actionStartActivity<MainActivity>(actionParametersOf(PARLER to true))
    fun agenda(): Action = actionStartActivity<MainActivity>(actionParametersOf(AGENDA to true))
    fun tableau(nom: String, jeton: String): Action = actionStartActivity<MainActivity>(actionParametersOf(TABLEAU to nom, JETON to jeton))

    /** « Demander à Igor » : le volet, la phrase déjà écrite en contexte (on la complète ou on l'envoie). */
    fun demander(phrase: String?): Action =
        if (phrase == null) actionStartActivity<AskActivity>() else actionStartActivity<AskActivity>(actionParametersOf(PARTAGE to "À propos de « $phrase » : "))

    fun de(o: OuvreMoment, phrase: String, jeton: String): Action = when (o) {
        OuvreMoment.Meteo -> meteo(work.igor.commun.meteo.LieuMeteo.MAISON, jeton)
        OuvreMoment.Agenda -> agenda()
        OuvreMoment.Conversation -> conversation()
        OuvreMoment.Demander -> demander(phrase)
        is OuvreMoment.Tableau -> tableau(o.nom, jeton)
    }
}
