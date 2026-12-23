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
    val carte = ColorProvider(IgorColors.carte)
    val carte2 = ColorProvider(IgorColors.carte2)
    val trait = ColorProvider(IgorColors.trait)
    /**
     * Croquis 176, § 4 : dans la plaque mate, ce qui compte est en RELIEF, la suite en CREUX ; des fonds dessinés. Le relief
     * porte ses deux ombres douces dans la marge transparente de son dessin : le bloc visible est en retrait de 8 en haut et
     * à gauche, de 10 en bas et à droite ([relief] pose le fond et rend cette marge au contenu). Une boîte en relief
     * occupe donc toute la largeur utile de la plaque ; ce qui n'est pas en relief se pose à [DEBUT] et s'arrête à [FIN]
     * du bord de cette largeur, pour s'aligner sur les blocs visibles (à 18 du bord de la plaque). Jamais de `cornerRadius`
     * sur un bloc en relief : il rognerait ses ombres.
     */
    val bosse = ImageProvider(R.drawable.widget_bosse)
    val bosseRond = ImageProvider(R.drawable.widget_bosse_rond)
    const val DEBUT = 8f
    const val FIN = 10f
    /** [DEBUT] + [FIN] : ce qu'une boîte en relief a de plus que son bloc visible, en largeur comme en hauteur. */
    const val MARGES = 18f
    fun relief(m: GlanceModifier): GlanceModifier = m.background(bosse).padding(start = DEBUT.dp, top = DEBUT.dp, end = FIN.dp, bottom = FIN.dp)
    /** Ce qui n'est pas en relief, aligné sur les blocs visibles. */
    fun dedans(m: GlanceModifier = GlanceModifier): GlanceModifier = m.padding(start = DEBUT.dp, end = FIN.dp)
    val creux = ImageProvider(R.drawable.widget_creux)
    val creuxPetit = ImageProvider(R.drawable.widget_creux_petit)
    /** Le fond d'une jauge fine : la couleur du creux. */
    val rail = ColorProvider(Color(work.igor.commun.theme.ThemeIgor.CREUX))
    val texte = ColorProvider(IgorColors.texte)
    val pale = ColorProvider(IgorColors.pale)
    val sourd = ColorProvider(IgorColors.sourd)
    val rouge = ColorProvider(IgorColors.rouge)
    val ambre = ColorProvider(IgorColors.ambre)
    val orange = ColorProvider(IgorColors.orange)
    val cyan = ColorProvider(IgorColors.cyan)
    val vert = ColorProvider(IgorColors.vert)
    val fondClair = ColorProvider(IgorColors.texte)
    val texteSombre = ColorProvider(IgorColors.fond)

    fun t(size: Int, color: ColorProvider = texte, weight: FontWeight = FontWeight.Normal) = TextStyle(color = color, fontSize = size.sp, fontWeight = weight)

    fun ton(t: TonOeil): ColorProvider = when (t) {
        TonOeil.ROUGE -> rouge; TonOeil.AMBRE -> ambre; TonOeil.ORANGE -> orange; TonOeil.VERT -> vert; TonOeil.CYAN -> cyan
    }

    /** La couleur du point d'un moment (« Aussi »). */
    fun point(n: NiveauMoment): ColorProvider = when (n) {
        NiveauMoment.SECURITE, NiveauMoment.ALERTE -> orange
        NiveauMoment.SAVOIR -> ambre
        NiveauMoment.LOISIRS -> cyan
        NiveauMoment.JOURNEE -> pale
    }

    /** Le cadre d'une alerte : la couleur mêlée au fond (Glance n'a pas de bordure). */
    fun bord(t: TonOeil): ColorProvider = ColorProvider(when (t) {
        TonOeil.ORANGE -> Color(0xFF5A3620)
        else -> IgorColors.trait
    })
}

/** La carte d'un widget : la plaque mate d'Igor (croquis 175), les coins ronds ; [bord] dessine un liseré (une alerte). */
@Composable
internal fun CarteWidget(modifier: GlanceModifier = GlanceModifier, bord: ColorProvider? = null, content: @Composable () -> Unit) {
    // Croquis 176, § 4 : 18 de marge autour de ce qui se voit. Les blocs en relief portent 8 et 10 de marge dans leur
    // dessin : la plaque garde donc 10 à gauche, 8 à droite et en bas, 18 en haut (l'en-tête n'est pas en relief).
    if (bord == null) Box(modifier.background(ImageProvider(R.drawable.widget_fond_verre)).cornerRadius(28.dp).padding(start = 10.dp, top = 18.dp, end = 8.dp, bottom = 8.dp)) { content() }
    else Box(modifier.background(bord).cornerRadius(28.dp).padding(2.dp)) {
        Box(GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_fond_verre)).cornerRadius(26.dp).padding(start = 8.dp, top = 16.dp, end = 6.dp, bottom = 6.dp)) { content() }
    }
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

/**
 * Une image dessinée par [Dessin], posée dans le widget. À la finesse de l'écran ([nette]), elle est posée pixel pour
 * pixel (`centerInside` : jamais agrandie, réduite seulement si le lanceur donne moins de place qu'annoncé) ; l'`Image`
 * de Glance, elle, ajuste toujours l'image à sa boîte et la rééchantillonne, d'où un texte baveux (23 décembre 2026).
 * Réduite par la mémoire permise, elle est agrandie à sa boîte comme avant. [modifier] porte la taille et le toucher.
 */
@Composable
internal fun ImageNette(image: android.graphics.Bitmap, description: String?, nette: Boolean, modifier: GlanceModifier = GlanceModifier) {
    val ctx = androidx.glance.LocalContext.current
    val rv = android.widget.RemoteViews(ctx.packageName, if (nette) R.layout.widget_image_nette else R.layout.widget_image_ajustee)
    rv.setImageViewBitmap(R.id.image, image)
    if (description != null) rv.setContentDescription(R.id.image, description)
    androidx.glance.appwidget.AndroidRemoteViews(rv, modifier)
}
