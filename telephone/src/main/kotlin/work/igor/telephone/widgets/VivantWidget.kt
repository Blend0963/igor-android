package work.igor.telephone.widgets

import work.igor.commun.theme.ThemeIgor
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.LockMode
import work.igor.commun.SiteException
import work.igor.commun.meteo.CaseMoment
import work.igor.commun.meteo.ClientMeteo
import work.igor.commun.meteo.MomentListe
import work.igor.commun.meteo.Moments
import work.igor.commun.meteo.TypeCase
import work.igor.telephone.AppLock
import work.igor.telephone.R
import work.igor.telephone.Site
import work.igor.telephone.Store
import java.time.Instant
import java.time.ZoneId

/*
 * Le widget vivant d'Igor, disposition B (croquis 99 B ; conception « widget vivant v2 ») : en tête l'œil (couleur du
 * ton), « Igor · heure » et le casque s'il est branché (plus de batterie : la case « Batterie » du site la dit sous
 * 20 % ou en charge) ; la phrase d'Igor ; la bande météo du téléphone ; quatre cases au plus, qui apparaissent et
 * disparaissent (ce qui compte prend deux colonnes). Les moments arrivent par la connexion permanente
 * (`event: moment` → [DonneesMoments.recu]) ; sans elle, le widget lit `GET /site/app/moment` quand Android le redessine
 * (30 min). Hors ligne : la dernière lecture, et « dernier relevé ». Rien n'agit sur la maison depuis ici : toucher
 * ouvre seulement des pages de l'application.
 */

/** Ce que le widget vivant sait : rien (« Ouvrez Igor ») ou la liste des moments, son relevé, et s'il est hors ligne. */
sealed interface EtatVivantWidget {
    data object OuvrezIgor : EtatVivantWidget
    data class Pret(val liste: MomentListe?, val releve: Long? = null, val horsLigne: Boolean = false) : EtatVivantWidget
}

object DonneesMoments {
    const val PREFS = "igor-moments"
    /** Une lecture de moins de 5 min suffit : le flux pousse les changements. */
    private const val FRAIS_MS = 5 * 60_000L

    suspend fun charge(ctx: Context): EtatVivantWidget {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (Store(ctx).saved == null) { p.edit().clear().apply(); enMemoire = null; return EtatVivantWidget.OuvrezIgor }
        var horsLigne = false
        if (System.currentTimeMillis() - p.getLong("lu", 0) !in 0..FRAIS_MS) {
            val r = withTimeoutOrNull(12_000) {
                try {
                    val c = Site.client(ctx) ?: return@withTimeoutOrNull null
                    try { ClientMeteo(c.porte()).moment() } finally { Site.keep(ctx, c) }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: SiteException) {
                    // Plus de droit (401, 403) : rien n'est gardé.
                    if (e.status == 401 || e.status == 403) { p.edit().clear().apply(); enMemoire = null; return@withTimeoutOrNull MomentListe(-1, emptyList()) }
                    null
                } catch (_: Exception) { null }
            }
            if (r?.a == -1L) return EtatVivantWidget.OuvrezIgor
            if (r != null) garde(ctx, r) else horsLigne = true
        }
        val lu = p.getLong("lu", 0).takeIf { it > 0 }
        // La liste du disque (sans prénoms), ou la même gardée en mémoire avec ses prénoms.
        val disque = p.getString("liste", null)?.let(Moments::lis)
        val liste = enMemoire?.takeIf { disque != null && it.a == disque.a } ?: disque
        return EtatVivantWidget.Pret(liste, lu, horsLigne && lu != null)
    }

    /** L'instant d'une liste, ramené à maintenant s'il est à plus de 5 min devant (une horloge du site en avance ne bloque rien). */
    fun borne(a: Long, maintenant: Long): Long = if (a > maintenant + 5 * 60_000L) maintenant else a

    /**
     * Ce qui s'écrit sur le disque : jamais un prénom (la case « messages » y devient « N messages »), pour que la
     * promesse de l'interrupteur (« en mémoire seulement ») reste vraie. Les prénoms ne vivent qu'en mémoire ([enMemoire]).
     */
    fun pourDisque(l: MomentListe, maintenant: Long): String = Moments.ecris(CasesVivant.sansPrenoms(l.copy(a = borne(l.a, maintenant))))

    /** La dernière liste reçue, avec ses prénoms, le temps du processus seulement. */
    @Volatile private var enMemoire: MomentListe? = null

    /** Gardé seulement si le téléphone est toujours appairé (l'oubli a pu passer pendant la lecture). */
    private fun garde(ctx: Context, l: MomentListe) {
        if (Store(ctx).saved == null) return
        val maintenant = System.currentTimeMillis()
        enMemoire = l.copy(a = borne(l.a, maintenant))
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("liste", pourDisque(l, maintenant)).putLong("lu", maintenant).apply()
    }

    /** Un moment poussé par le flux : gardé (jamais plus vieux que le précédent), puis le widget se redessine. */
    suspend fun recu(ctx: Context, l: MomentListe) {
        val avant = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("liste", null)?.let(Moments::lis)
        if (avant != null && avant.a > borne(l.a, System.currentTimeMillis())) return
        garde(ctx, l)
        runCatching { VivantWidget().updateAll(ctx) }
    }
}

class VivantWidget internal constructor(
    private val donnees: EtatVivantWidget? = null,
    private val maintenant: Long? = null,
    private val verrou: Boolean? = null,
    private val telephone: TelephoneLocal? = null,
    private val agendaPose: Boolean? = null,
    private val bourse: List<PageBande>? = null,
    private val transports: work.igor.commun.explorer.BandeFavoris.Bande? = null,
) : GlanceAppWidget() {
    constructor() : this(null)
    override val sizeMode = SizeMode.Exact

    /** Une erreur en se dessinant : le widget la dit (ErreurWidget) au lieu du message muet d'Android. */
    override fun onCompositionError(context: android.content.Context, glanceId: androidx.glance.GlanceId, appWidgetId: Int, throwable: Throwable) {
        android.util.Log.e("IgorWidget", "Igor", throwable)
        work.igor.telephone.widgets.ErreurWidget.montre(context, appWidgetId, "Igor", throwable)
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = donnees ?: DonneesMoments.charge(context)
        val v = verrou ?: (AppLock.mode(context) != LockMode.None)
        val jeton = JetonWidget.de(context)
        val tel = telephone ?: EtatTelephone.lis(context)
        val agenda = agendaPose ?: EtatTelephone.agendaPose(context)
        // La bande Bourse : vos valeurs (relues au plus toutes les 15 min), seulement quand le widget sait quelque chose.
        val valeurs = bourse ?: if (d is EtatVivantWidget.Pret) DonneesBourse.pages(context) else emptyList()
        // Les transports favoris (croquis 161) : seulement près d'un arrêt favori ; jamais une erreur.
        val proches = transports ?: if (d is EtatVivantWidget.Pret) runCatching { ProchesFavoris.bande(context) }.getOrNull() else null
        // Toutes les tailles du widget dans la mémoire d'images permise (21 décembre : refus d'Android sur un pliable).
        val idAndroid = runCatching { androidx.glance.appwidget.GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrNull()
        val dessin = Dessin(context, imposee = BudgetImages.pour(context, idAndroid, bourse = valeurs.isNotEmpty()))
        provideContent {
            val page = androidx.glance.currentState<androidx.datastore.preferences.core.Preferences>()[PAGE_BOURSE] ?: 0
            ContenuVivantWidget(d, v, LocalSize.current, maintenant ?: System.currentTimeMillis(), ZoneId.systemDefault(), jeton, tel, agenda, dessin, valeurs, page, proches)
        }
    }
}

class VivantReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = VivantWidget() }

/** La page de la bande Bourse choisie aux flèches, gardée par widget. */
private val PAGE_BOURSE = androidx.datastore.preferences.core.intPreferencesKey("page_bourse")
private val SENS = androidx.glance.action.ActionParameters.Key<Int>("sens")
private val NOMBRE = androidx.glance.action.ActionParameters.Key<Int>("n")

/** Une flèche ‹ › de la bande Bourse : la page d'à côté, puis le widget redessiné entier (comme le jour de l'agenda). */
class FlecheBourse : androidx.glance.appwidget.action.ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: androidx.glance.action.ActionParameters) {
        val sens = parameters[SENS] ?: return
        val n = parameters[NOMBRE] ?: return
        androidx.glance.appwidget.state.updateAppWidgetState(context, glanceId) { it[PAGE_BOURSE] = PageBourse.apres(it[PAGE_BOURSE] ?: 0, n, sens) }
        VivantWidget().update(context, glanceId)
    }
}

private fun fleche(sens: Int, n: Int) = androidx.glance.appwidget.action.actionRunCallback<FlecheBourse>(
    androidx.glance.action.actionParametersOf(SENS to sens, NOMBRE to n))

private fun couleur(t: TonOeil): Int = when (t) {
    TonOeil.ROUGE -> ThemeIgor.ROUGE.toInt(); TonOeil.AMBRE -> ThemeIgor.AMBRE.toInt(); TonOeil.ORANGE -> ThemeIgor.ORANGE.toInt()
    TonOeil.VERT -> ThemeIgor.VERT.toInt(); TonOeil.CYAN -> ThemeIgor.SARCELLE.toInt()
}

private val VIOLET = Color(ThemeIgor.VIOLET)

internal fun couleurCase(t: TonCouleur): ColorProvider = when (t) {
    TonCouleur.TEXTE -> S.texte; TonCouleur.VERT -> S.vert; TonCouleur.VIOLET -> ColorProvider(VIOLET)
    TonCouleur.CYAN -> S.cyan; TonCouleur.AMBRE -> S.ambre; TonCouleur.ORANGE -> S.orange
}

private fun argb(t: TonCouleur): Int = when (t) {
    TonCouleur.TEXTE -> Dessin.PALE; TonCouleur.VERT -> ThemeIgor.VERT.toInt(); TonCouleur.VIOLET -> ThemeIgor.VIOLET.toInt()
    TonCouleur.CYAN -> ThemeIgor.SARCELLE.toInt(); TonCouleur.AMBRE -> ThemeIgor.AMBRE.toInt(); TonCouleur.ORANGE -> ThemeIgor.ORANGE.toInt()
}

private fun icone(t: TypeCase): Int = when (t) {
    TypeCase.RDV -> R.drawable.ic_case_rdv; TypeCase.MEDIA -> R.drawable.ic_case_media; TypeCase.JAUGE -> R.drawable.ic_case_jauge
    TypeCase.MAISON -> R.drawable.ic_case_maison; TypeCase.APPAREIL -> R.drawable.ic_case_appareil; TypeCase.PILES -> R.drawable.ic_case_piles
    TypeCase.MESSAGES -> R.drawable.ic_case_messages; TypeCase.BATTERIE -> R.drawable.ic_case_batterie; TypeCase.VIGILANCE -> R.drawable.ic_case_vigilance
}

/** L'en-tête commun au vivant et à l'agenda : l'œil, le texte, et à droite ce qu'on y met. */
@Composable
internal fun EnTeteB(oeil: ColorProvider, texte: String, ouvreOeil: androidx.glance.action.Action, droite: @Composable () -> Unit) {
    Row(S.dedans(GlanceModifier.fillMaxWidth()).height(24.dp), verticalAlignment = Alignment.CenterVertically) {
        // Croquis 176, § 4 : l'œil est une bille pleine de 20, de la couleur de l'état, la pupille blanche ; l'en-tête en capitales.
        Box(GlanceModifier.size(20.dp).clickable(ouvreOeil), contentAlignment = Alignment.Center) {
            Image(ImageProvider(R.drawable.oeil_bille), "Igor", GlanceModifier.size(20.dp), colorFilter = ColorFilter.tint(oeil))
            Image(ImageProvider(R.drawable.oeil_pupille), null, GlanceModifier.size(20.dp))
        }
        Spacer(GlanceModifier.width(8.dp))
        Text(texte.uppercase(java.util.Locale.FRENCH), style = S.t(11, S.pale, androidx.glance.text.FontWeight.Medium), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        droite()
    }
}

/** Le contenu du widget pour une taille : une fonction de ses données seules (les captures la dessinent telle quelle). */
@Composable
fun ContenuVivantWidget(
    d: EtatVivantWidget, verrou: Boolean, taille: DpSize, maintenant: Long, zone: ZoneId, jeton: String,
    tel: TelephoneLocal, agendaPose: Boolean, dessin: Dessin,
    bourse: List<PageBande> = emptyList(), pageBourse: Int = 0,
    transports: work.igor.commun.explorer.BandeFavoris.Bande? = null,
) {
    if (d !is EtatVivantWidget.Pret) { CarteWidget(GlanceModifier.fillMaxSize()) { OuvrezIgorWidget("Igor") }; return }
    val a = VivantAffiche.de(d.liste, verrou)
    val m = a.tete
    val heure = Instant.ofEpochMilli(maintenant).atZone(zone).hour
    val ton = TonVivant.oeil(m?.niveau, heure)
    val alerte = TonVivant.alerte(m?.niveau)
    // Les plans de hauteur comptent une plaque à 12 de marge. Celle du croquis 176 en a 18 autour de ce qui se voit, dont 8
    // et 10 dans le dessin des blocs en relief : les boîtes ont 6 de plus en largeur, 2 de moins en hauteur.
    @Suppress("NAME_SHADOWING") val taille = DpSize(taille.width + 6.dp, taille.height - 2.dp)
    val meteo = d.liste?.meteo
    // Avec le verrou d'Igor, la case « messages » ne montre aucun prénom.
    val cases = CasesVivant.visibles(CasesVivant.affichees(d.liste, verrou)?.cases.orEmpty(), agendaPose)
    // Les transports favoris (croquis 161), juste sous la phrase : ce qui tient de la bande, puis le reste du widget se
    // dispose dans la hauteur qui reste, comme un widget plus petit (rien n'est rogné en bas).
    val vus = transports?.let { PlaceFavoris.ajuste(it, taille.height.value - PlaceFavoris.RESTE_MIN - (if (alerte) 4f else 0f)) }
    val hTransports = PlaceFavoris.hauteur(vus)
    val hUtile = taille.height.value - (if (vus != null) hTransports + RepartitionVivant.ECART else 0f)
    val disp = DispositionVivant.de(hUtile, meteo != null)
    // La bande Bourse prend la place d'une rangée de cases (croquis 138 : sous la météo).
    val avecBourse = bourse.isNotEmpty() && disp.rangees >= 1
    val rangees = GrilleCases.rangees(cases, disp.rangees - if (avecBourse) 1 else 0)
    val slotBourse = if (avecBourse) 1 else 0
    // La largeur utile : le widget moins le cadre (12 dp de chaque côté, 2 de plus avec le liseré d'alerte).
    val largeur = taille.width.value - 24f - if (alerte) 4f else 0f
    CarteWidget(GlanceModifier.fillMaxSize(), bord = if (alerte) S.bord(ton) else null) {
        Column(GlanceModifier.fillMaxSize()) {
            EnTeteB(S.ton(ton), EnTeteVivant.texte(maintenant, d.horsLigne, d.releve, zone), OuvreWidget.demander(null)) {
                if (tel.casque) Image(ImageProvider(R.drawable.ic_casque), "Casque branché", GlanceModifier.size(13.dp), colorFilter = ColorFilter.tint(S.pale))
            }
            // La phrase, dessinée en Barlow avec son mot coloré ; toucher ouvre la conversation.
            val phrase = m?.phrase ?: a.vide
            // Entière (12 décembre) : la plus grande taille qui tient, la bande s'efface s'il le faut ; « … » en dernier recours.
            val seule = rangees.isEmpty() && !avecBourse
            val place = DispositionVivant.placePhrase(hUtile, meteo != null && disp.bande, rangees.size + slotBourse, alerte,
                if (seule) DispositionVivant.TAILLES_SEULE else DispositionVivant.TAILLES) { t -> dessin.lignesDe(phrase, largeur - S.MARGES, t) }
            val img = dessin.phrase(phrase, m?.mot, couleur(ton), largeur - S.MARGES, place.lignes, place.taille)
            val hPhrase = img.height / dessin.echelle
            // Les marges sont des espaces à part : en Glance, une marge intérieure serre l'image (déformée par FillBounds).
            Spacer(GlanceModifier.height(4.dp))
            // Largeur de la colonne et image ajustée sans déformation : si le lanceur donne un peu moins que la taille
            // annoncée, l'image rétrécit au lieu d'être coupée à droite (16 décembre : « sans pluie probable avan »).
            Box(S.dedans(GlanceModifier.fillMaxWidth())) {
                Image(ImageProvider(img), phrase, GlanceModifier.fillMaxWidth().height(hPhrase.dp)
                    .clickable(OuvreWidget.conversation()), contentScale = ContentScale.Fit)
            }
            // Le bas (19 décembre) : chaque case sur sa ligne si la place le permet, puis toute la place partagée
            // pour que les sections aient la même hauteur ; rien de vide en bas (RepartitionVivant).
            val avecBande = meteo != null && place.bande
            val libre = hUtile - (24f + 24f + 4f + hPhrase + (if (alerte) 4f else 0f) + 2f)
            if (vus != null) {
                // (Les blocs en relief se touchent : l'écart de 8 est dans la marge de leur dessin.)
                BandeTransports(vus, hTransports + RepartitionVivant.ECART)
            }
            val plan = RepartitionVivant.de(libre, avecBande, avecBourse, cases)
            if (avecBande) {
                val b = dessin.bande(meteo!!, largeur, plan.meteo + 8f, couleur(ton))
                Image(ImageProvider(b), "Météo : ${BandeMeteo.temperature(meteo) ?: ""} ${BandeMeteo.titre(meteo)}",
                    GlanceModifier.fillMaxWidth().height((plan.meteo + 8f).dp).clickable(OuvreWidget.meteo(meteo.lieu.cle, jeton)),
                    contentScale = ContentScale.Fit)
            }
            if (avecBourse) {
                val ctx = androidx.glance.LocalContext.current
                val plusieurs = bourse.size > 1
                Row(S.relief(GlanceModifier.fillMaxWidth().height((plan.bourse + 8f).dp)), verticalAlignment = Alignment.CenterVertically) {
                    if (plusieurs) FlecheTexte("‹", "Valeur précédente", fleche(-1, bourse.size))
                    Box(GlanceModifier.defaultWeight().fillMaxHeight()) {
                        androidx.glance.appwidget.AndroidRemoteViews(BandeBourse.vues(ctx, bourse, largeur - 8f, plan.bourse, dessin, pageBourse), GlanceModifier.fillMaxSize())
                    }
                    if (plusieurs) FlecheTexte("›", "Valeur suivante", fleche(+1, bourse.size))
                }
            }
            plan.rangees.forEachIndexed { k, r ->
                val h = plan.rangee[k]
                Row(GlanceModifier.fillMaxWidth()) {
                    if (r.size == 1) Case(r[0], largeur, h + 8f, seule = true, maintenant, jeton, dessin)
                    else {
                        val w = largeur / 2
                        r.forEachIndexed { i, c ->
                            Case(c, w, h + 8f, seule = false, maintenant, jeton, dessin)
                        }
                    }
                }
            }
            // Un site plus ancien (paquet v1, sans cases) : les autres moments en une ligne chacun, comme avant.
            if (plan.rangees.isEmpty() && a.aussi.isNotEmpty() && disp.rangees > 0) Column(S.dedans(GlanceModifier.fillMaxWidth()).padding(top = 10.dp)) {
                a.aussi.forEach { o ->
                    Row(GlanceModifier.fillMaxWidth().padding(top = 4.dp).clickable(OuvreWidget.conversation()), verticalAlignment = Alignment.CenterVertically) {
                        Box(GlanceModifier.size(7.dp).background(S.point(o.niveau)).cornerRadius(4.dp)) {}
                        Spacer(GlanceModifier.width(8.dp))
                        Text(o.phrase, style = S.t(13, S.pale), maxLines = 1)
                    }
                }
            }
            Spacer(GlanceModifier.defaultWeight())
        }
    }
}


/** Une flèche de la bande Bourse : assez large pour le doigt, pâle. */
@Composable
private fun FlecheTexte(t: String, description: String, action: androidx.glance.action.Action) {
    Box(GlanceModifier.width(BandeBourse.FLECHE.dp).fillMaxHeight().clickable(action)
        .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Text(t, style = S.t(22, S.sourd), maxLines = 1)
    }
}

/** Une case : son icône (ou l'arc de sa jauge), son titre à la couleur du ton, son texte, sa barre ou sa courbe. */
@Composable
private fun Case(c: CaseMoment, largeur: Float, hauteur: Float, seule: Boolean, maintenant: Long, jeton: String, dessin: Dessin) {
    val ton = TonCouleur.de(c)
    val couleurTitre = couleurCase(ton)
    val ouvre = c.ouvre?.let { OuvreWidget.de(it, "", jeton) } ?: OuvreWidget.application()
    val nouvelle = CasesVivant.nouvelle(c, maintenant)
    // [largeur] × [hauteur] : la boîte, marges du relief comprises ; une case nouvelle (pointillée) garde les mêmes marges.
    val fond = if (nouvelle) GlanceModifier.padding(start = S.DEBUT.dp, top = S.DEBUT.dp, end = S.FIN.dp, bottom = S.FIN.dp) else S.relief(GlanceModifier)
    Box(fond.width(largeur.dp).height(hauteur.dp).clickable(ouvre)) {
        // (Dedans, les mesures d'avant : la boîte moins ce que le relief a pris de plus.)
        @Suppress("NAME_SHADOWING") val largeur = largeur - 8f
        @Suppress("NAME_SHADOWING") val hauteur = hauteur - 8f
        if (nouvelle) Image(ImageProvider(dessin.fondPointille(largeur, hauteur, argb(ton))), null, GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Row(GlanceModifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val j = c.jauge
            val gauche = if (j != null && seule) 46f else 22f
            if (j != null) Image(ImageProvider(dessin.jauge(j, argb(ton), gauche)), null, GlanceModifier.size(gauche.dp))
            else Image(ImageProvider(icone(c.type)), null, GlanceModifier.size(22.dp), colorFilter = ColorFilter.tint(if (ton == TonCouleur.TEXTE) S.pale else couleurTitre))
            Spacer(GlanceModifier.width(10.dp))
            val courbe = seule && j != null && j.courbe.size >= 2
            val texteW = largeur - 20f - gauche - 10f - if (courbe) COURBE_DP + 8f else 0f
            Column(GlanceModifier.defaultWeight()) {
                Text(c.titre, style = S.t(16, couleurTitre, FontWeight.Medium), maxLines = 1)
                if (c.texte.isNotEmpty()) Text(c.texte, style = S.t(12, S.pale), maxLines = if (c.avancement != null) 1 else RepartitionVivant.lignesTexte(hauteur))
                c.avancement?.let { f -> BarreAvancement(texteW, f.toFloat(), couleurTitre) }
            }
            // La petite courbe de la jauge, à droite (12 points au plus).
            if (courbe) {
                Spacer(GlanceModifier.width(8.dp))
                Image(ImageProvider(dessin.courbe(j!!.courbe, argb(ton), COURBE_DP, 26f)), null, GlanceModifier.width(COURBE_DP.dp).height(26.dp))
            }
        }
    }
}

private const val COURBE_DP = 58f

/**
 * Une barre d'avancement : Glance n'a pas de largeur relative, ni de boîte posée sur une autre qui garde sa largeur ;
 * deux boîtes côte à côte aux largeurs calculées (la part faite, puis le reste).
 */
@Composable
internal fun BarreAvancement(largeur: Float, f: Float, couleur: ColorProvider) {
    val fait = (largeur * f.coerceIn(0f, 1f)).coerceAtLeast(2f)
    // La marge au-dessus est à part : en Glance, la marge intérieure compte dans la hauteur (3 dp ne laisseraient rien).
    Box(GlanceModifier.padding(top = 5.dp)) {
        Row(GlanceModifier.width(largeur.dp).height(3.dp)) {
            Box(GlanceModifier.width(fait.dp).height(3.dp).background(couleur).cornerRadius(2.dp)) {}
            if (largeur - fait > 1f) Box(GlanceModifier.width((largeur - fait).dp).height(3.dp).background(S.rail).cornerRadius(2.dp)) {}
        }
    }
}
