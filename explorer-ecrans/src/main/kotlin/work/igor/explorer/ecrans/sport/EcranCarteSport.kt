package work.igor.explorer.ecrans.sport

import androidx.compose.ui.unit.Dp
import work.igor.theme.fondEcran
import work.igor.theme.verre
import work.igor.explorer.ecrans.ui.LocalTeinte
import work.igor.explorer.ecrans.ui.Teinte
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.montre.Coloration
import work.igor.commun.montre.Formats
import work.igor.commun.sport.Bornes
import work.igor.commun.sport.FondSport
import work.igor.commun.sport.GrilleChaleur
import work.igor.commun.sport.Mesure
import work.igor.commun.sport.OptionsCarteSport
import work.igor.commun.sport.PeriodePassages
import work.igor.commun.sport.PortionSport
import work.igor.commun.sport.SortePortion
import work.igor.commun.sport.Survol
import work.igor.explorer.ecrans.ui.BoutonCarte
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Feuille
import work.igor.explorer.ecrans.ui.Interrupteur
import work.igor.explorer.ecrans.ui.Oeil
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Texte

/** Ce que l'écran demande à l'activité (la carte, le site, le partage). */
class ActionsCarteSport(
    val onFermer: () -> Unit = {},
    val onRecentrer: () -> Unit = {},
    /** Les options ont changé : l'activité les garde (par sport pour la couleur). */
    val onOptions: (OptionsCarteSport) -> Unit = {},
    val onVideo: () -> Unit = {},
    /** « Tous mes passages » : lire les tracés de ce sport sur cette période. */
    val onPassages: (String, PeriodePassages) -> Unit = { _, _ -> },
)

/** Une couleur ARGB de commun pour Compose. */
internal fun argb(c: Long) = Color(c.toInt())

/**
 * La carte Sport (croquis 95) : la carte en plein écran ([carte], Mapbox dans le module explorer, un fond factice dans
 * les captures), le titre, les boutons (3D, recentrer, revoir), et en bas les chiffres, la couleur, la légende et le
 * profil relié ; ou le survol ; ou « Tous mes passages ». Les options sont une feuille ouverte par « … ».
 */
@Composable
fun EcranCarteSport(etat: EtatCarteSport, actions: ActionsCarteSport, carte: @Composable (Modifier) -> Unit) {
    BackHandler { if (!etat.retour()) actions.onFermer() }
    // Le survol avance avec les images de l'écran.
    LaunchedEffect(etat.survolActif, etat.survolPause) {
        if (!etat.survolActif || etat.survolPause) return@LaunchedEffect
        var avant = withFrameMillis { it }
        while (etat.survolActif && !etat.survolPause) {
            withFrameMillis { t -> etat.avance(t - avant); avant = t }
        }
    }
    // La carte d'une séance est un écran d'Igor Sport : ses neutres bleu nuit (planche H), jusque dans les feuilles partagées.
    androidx.compose.runtime.CompositionLocalProvider(LocalTeinte provides TenueSport.teinte) {
    Box(Modifier.fillMaxSize().background(TenueSport.fond)) {
        carte(Modifier.fillMaxSize())
        // Le haut évite la barre d'état ; le bas, lui, est le panneau, dont le fond va jusqu'au bord de l'écran (sous la
        // barre de gestes d'Android) et dont le contenu reste au-dessus d'elle ([Panneau]).
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            BarreDuHaut(etat, actions)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (etat.passages == null) BoutonsCarte(etat, actions, Modifier.align(Alignment.TopEnd).padding(horizontal = 16.dp))
                val bulle = etat.bulle
                if (bulle != null) Bulle(bulle, Modifier.align(Alignment.TopStart).padding(horizontal = 16.dp))
                if (etat.sansFond) Courant("Pas de fond de carte (pas de réseau) : le tracé reste lisible.", TenueSport.pale, 13.sp,
                    Modifier.align(Alignment.BottomCenter).padding(12.dp).flottant(12.dp).padding(12.dp, 7.dp))
            }
            when {
                etat.passages != null -> PanneauPassages(etat, actions)
                etat.survolActif -> PanneauSurvol(etat)
                else -> PanneauSortie(etat, actions)
            }
        }
        when (etat.feuille) {
            FeuilleSport.Options -> Box(Modifier.align(Alignment.BottomCenter)) { FeuilleOptions(etat, actions) }
            FeuilleSport.Portions -> Box(Modifier.align(Alignment.BottomCenter)) { FeuillePortions(etat) }
            FeuilleSport.Aucune -> {}
        }
        etat.photoOuverte?.let { id -> PhotoOuverte(etat, id) }
    }
    }
}

@Composable
private fun BarreDuHaut(etat: EtatCarteSport, actions: ActionsCarteSport) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BoutonFlottant("Retour", onClick = { if (!etat.retour()) actions.onFermer() }) { PictoSport("chevron-left", TenueSport.texte, 20.dp) }
        val p = etat.passages
        Column(Modifier.weight(1f).height(50.dp).flottant(17.dp).padding(start = 15.dp, end = 15.dp, top = 1.dp), verticalArrangement = Arrangement.Center) {
            if (p == null) {
                Courant(etat.titre, TenueSport.texte, 15.5.sp, lignes = 1, poids = FontWeight.Medium)
                Courant(etat.sousTitre, TenueSport.pale, 12.sp, lignes = 1)
            } else {
                Courant("Tous mes passages", TenueSport.texte, 16.sp, lignes = 1, poids = FontWeight.Medium)
                Courant(listOfNotNull(Formats.sport(p.sport), p.periode.titre, p.traces?.let { "${it.size} sortie${if (it.size > 1) "s" else ""}" }).joinToString(" · "),
                    TenueSport.pale, 12.sp, lignes = 1)
            }
        }
        BoutonFlottant("Options de la carte", onClick = {
            etat.feuille = if (etat.feuille == FeuilleSport.Options) FeuilleSport.Aucune else FeuilleSport.Options
        }) { PictoSport("dots-horizontal", TenueSport.texte, 20.dp, largeur = 3.3f) }
    }
}

@Composable
private fun BoutonsCarte(etat: EtatCarteSport, actions: ActionsCarteSport, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val o = etat.options
        BoutonFlottant(if (o.relief3d) "Passer en 2D" else "Passer en 3D", actif = o.relief3d, onClick = {
            val n = o.copy(relief3d = !o.relief3d); etat.changeOptions(n); actions.onOptions(n)
        }) { Chiffre(if (o.relief3d) "3D" else "2D", 14.sp, TenueSport.texte, poids = FontWeight.Medium) }
        BoutonFlottant("Recentrer sur la sortie", onClick = actions.onRecentrer) { PictoSport("crosshairs-gps", TenueSport.texte, 21.dp) }
        if (etat.survol != null) BoutonFlottant(if (etat.survolActif) "Arrêter le survol" else "Revoir la sortie", actif = etat.survolActif, onClick = {
            if (etat.survolActif) etat.arreteSurvol() else etat.lanceSurvol()
        }) { if (etat.survolActif) Carre() else PictoSport("jouer", TenueSport.texte, 20.dp) }
    }
}

// Partagés avec la carte d'Igor Sport (la relecture d'une séance, croquis 164) : le triangle de lecture et le carré d'arrêt, au trait du thème.
@Composable internal fun Triangle() { PictoSport("jouer", TenueSport.texte, 20.dp) }

@Composable internal fun Carre() { Box(Modifier.size(13.dp).clip(RoundedCornerShape(3.dp)).background(TenueSport.texte)) }

@Composable
private fun Bulle(texte: String, modifier: Modifier) {
    val l = texte.split('\n')
    // Le point touché (planche H) : en chiffres (Rubik), la mesure du tracé en tête.
    Column(modifier.widthIn(max = 280.dp).flottant(17.dp).padding(start = 15.dp, end = 15.dp, top = 10.dp, bottom = 11.dp)) {
        Chiffre(l.first().replace(" · ", " • "), 15.sp, TenueSport.texte, poids = FontWeight.Medium, interligne = 1.25f)
        l.drop(1).forEachIndexed { i, x -> Chiffre(x.replace(" · ", " • "), 12.sp, TenueSport.pale, if (i == 0) Modifier.padding(top = 4.dp) else Modifier, interligne = 1.3f) }
    }
}

/** Le panneau du bas d'une sortie : les chiffres, la couleur, la légende, le profil relié, les photos. */
@Composable
private fun PanneauSortie(etat: EtatCarteSport, actions: ActionsCarteSport) {
    Panneau {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            etat.chiffres.forEach { (v, u) -> Column { Chiffre(v, 23.sp, TenueSport.texte, aligne = true); Courant(u, TenueSport.pale, 12.sp, Modifier.padding(top = 2.dp)) } }
        }
        Spacer(Modifier.height(12.dp))
        if (etat.disponibles.size > 1) Segments(etat.disponibles.map { it.titre }, etat.disponibles.indexOf(etat.mesure)) { i ->
            etat.choisisMesure(etat.disponibles[i]); actions.onOptions(etat.options)
        }
        if (etat.arrets.size >= 2) Legende(etat.legende, Coloration.PALETTE.map(::argb))
        // La zone du profil de la planche H : 64 dp de haut, 3 sous la légende ; les kilomètres dessous (14).
        ProfilRelie(etat, Modifier.padding(top = 3.dp, bottom = 5.dp).fillMaxWidth().height(78.dp))
        val portions = etat.portions
        if (etat.options.portions && portions.isNotEmpty()) LienSport("Portions de cette sortie (${portions.size})", Modifier.remonte(8.dp), filet = false, hauteur = 34.dp) { etat.feuille = FeuilleSport.Portions }
        Vignettes(etat)
    }
}

/** [basSysteme] : le panneau touche le bas de l'écran (sa barre de gestes est évitée) ; faux au-dessus des onglets d'Igor Sport. */
@Composable
private fun Panneau(basSysteme: Boolean = true, contenu: @Composable () -> Unit) {
    val forme = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    Column(Modifier.fillMaxWidth().clip(forme).background(TenueSport.feuille)
        .drawBehind { drawLine(Color(0x33AAC3FF), Offset(24.dp.toPx(), 0.5f), Offset(size.width - 24.dp.toPx(), 0.5f), 1.dp.toPx()) }
        .let { if (basSysteme) it.navigationBarsPadding() else it }.padding(start = 20.dp, end = 20.dp, top = 11.dp, bottom = 23.dp)) {
        Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x38FFFFFF)))
        Spacer(Modifier.height(14.dp))
        contenu()
    }
}

/** Des choix côte à côte (« Allure · Pouls · Altitude · Pente »), neutres, le choisi plus clair (planche H). */
@Composable
internal fun Segments(noms: List<String>, choisi: Int, modifier: Modifier = Modifier, onChoix: (Int) -> Unit) =
    SegmentsSport(noms, choisi, modifier, onChoix = onChoix)

@Composable
private fun Legende(bouts: Pair<String, String>, couleurs: List<Color>) {
    if (couleurs.size < 2) return
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Chiffre(bouts.first, 12.sp, TenueSport.pale)
        Box(Modifier.weight(1f).padding(horizontal = 10.dp).height(5.dp).clip(RoundedCornerShape(3.dp))
            .background(Brush.horizontalGradient(couleurs)))
        Chiffre(bouts.second, 12.sp, TenueSport.pale)
    }
}

/**
 * Le profil relié (croquis 95) : l'altitude le long de la distance, peinte de la couleur du tracé ; le doigt (toucher
 * ou glisser) place le repère, qui se voit aussi sur la carte. Les kilomètres sont écrits dessous.
 */
/** [onTouche] : ce que fait le doigt (la fraction de la distance) ; par défaut, le repère seul. */
@Composable
internal fun ProfilRelie(etat: EtatCarteSport, modifier: Modifier, onTouche: (Double) -> Unit = etat::toucheProfil) {
    val t = LocalTeinte.current
    val p = etat.profil ?: return
    val arrets = etat.arrets
    val colonnes = remember(p, arrets) {
        val n = 160
        val bas = p.altMin; val haut = p.altMax
        (0 until n).map { c ->
            val q = p.aDistance(p.total * c / (n - 1))
            val h = if (bas != null && haut != null && haut > bas && q.alt != null) ((q.alt!! - bas) / (haut - bas)).toFloat() else 0.5f
            h to (if (arrets.isEmpty()) Couleurs.cyan else argb(Coloration.a(arrets, q.fraction)))
        }
    }
    val repere = if (etat.survolActif) etat.avanceSurvol else etat.repere?.let { it / p.total }
    val pas = when { p.total > 60_000 -> 10_000; p.total > 20_000 -> 5_000; p.total > 6_000 -> 2_000; else -> 1_000 }
    Canvas(modifier.semantics { contentDescription = "Profil de la sortie" }
        .pointerInput(p) { detectTapGestures { o -> if (!etat.survolActif) onTouche((o.x / size.width).toDouble()) } }
        .pointerInput(p) { detectHorizontalDragGestures { ch, _ -> if (!etat.survolActif) onTouche((ch.position.x / size.width).toDouble()) } }) {
        val w = size.width; val hTot = size.height - 14.dp.toPx()
        val l = w / colonnes.size
        val ligne = Path()
        var sommet = hTot
        colonnes.forEachIndexed { i, (h, _) ->
            val y = hTot * (1 - (0.12f + 0.76f * h))
            sommet = minOf(sommet, y)
            if (i == 0) ligne.moveTo(0f, y) else ligne.lineTo(if (i == colonnes.lastIndex) w else i * l + l / 2, y)
        }
        // La couleur du tracé sous la ligne, fondue d'un seul tenant (planche H) : un dégradé le long de la distance,
        // puis la nuit du panneau qui remonte par le bas. Aucune colonne : aucune rayure.
        val aire = Path().apply { addPath(ligne); lineTo(w, hTot); lineTo(0f, hTot); close() }
        clipPath(aire) {
            drawRect(Brush.horizontalGradient(colonnes.map { it.second.copy(alpha = 0.42f) }, 0f, w), Offset(0f, sommet), Size(w, hTot - sommet))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x9E0F1627)), sommet, hTot), Offset(0f, sommet), Size(w, hTot - sommet))
        }
        drawPath(ligne, t.texte, style = Stroke(1.5.dp.toPx()))
        var km = pas
        while (km < p.total) {
            val x = (km / p.total * w).toFloat()
            drawLine(t.sourd, Offset(x, hTot), Offset(x, hTot + 4.dp.toPx()), 1f)
            km += pas
        }
        repere?.let { f ->
            val x = (f * w).toFloat()
            // Le trait du repère : clair à 60 %, posé sur des pixels entiers.
            val xt = kotlin.math.round(x - 0.5f.dp.toPx()) + 0.5f.dp.toPx()
            drawLine(t.texte.copy(alpha = 0.6f), Offset(xt, 0f), Offset(xt, hTot), 1.dp.toPx())
            val i = (f * (colonnes.size - 1)).toInt().coerceIn(0, colonnes.size - 1)
            val y = hTot * (1 - (0.12f + 0.76f * colonnes[i].first))
            // Le point touché : clair, cerné de nuit (le rouge reste à l'œil d'Igor).
            drawCircle(TenueSport.nuit, 5.25.dp.toPx(), Offset(x, y))
            drawCircle(t.texte, 3.25.dp.toPx(), Offset(x, y))
        }
    }
}

@Composable
private fun Vignettes(etat: EtatCarteSport) {
    if (etat.photos.isEmpty()) return
    Etiquette("Photos de la sortie", Modifier.padding(top = 12.dp, bottom = 8.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        etat.photos.forEach { ph ->
            val v = etat.vignettes[ph.photo.id]
            Box(Modifier.size(64.dp).reliefSport(14.dp, doux = true)
                .clickable(role = Role.Button) { etat.photoOuverte = ph.photo.id; ph.d?.let { d -> etat.profil?.let { etat.toucheProfil(d / it.total) } } }
                .semantics { contentDescription = "Photo de la sortie" }) {
                if (v != null) Image(v, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}

@Composable
private fun PhotoOuverte(etat: EtatCarteSport, id: String) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)).clickable { etat.photoOuverte = null }, contentAlignment = Alignment.Center) {
        val v = etat.vignettes[id]
        if (v != null) Image(v, "Photo de la sortie", Modifier.fillMaxWidth().padding(16.dp), contentScale = ContentScale.Fit)
        else Texte("La photo n'a pas pu être lue.", Couleurs.pale)
        Texte("Fermer", Couleurs.texte, 15.sp, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(20.dp))
    }
}

/**
 * Le survol (planche 1, écran 3) : pause, l'avancée, les vitesses, le profil qui suit. Partagé avec la carte d'Igor
 * Sport (la relecture d'une séance, croquis 164) : [basSysteme] faux au-dessus des onglets, [onCurseur] quand le doigt
 * déplace l'avancée (la carte suit).
 */
@Composable
internal fun PanneauSurvol(etat: EtatCarteSport, basSysteme: Boolean = true, onCurseur: () -> Unit = {}) {
    val t = LocalTeinte.current
    val p = etat.profil ?: return
    Panneau(basSysteme) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).pleinSport(18.dp)
                .clickable(role = Role.Button) {
                    if (etat.avanceSurvol >= 1.0) { etat.avanceSurvol = 0.0; etat.survolPause = false } else etat.survolPause = !etat.survolPause
                }
                .semantics { contentDescription = if (etat.survolPause) "Reprendre" else "Pause" }, contentAlignment = Alignment.Center) {
                if (etat.survolPause) PictoSport("jouer", TenueSport.encre, 22.dp)
                else Canvas(Modifier.size(18.dp)) {
                    drawRoundRect(TenueSport.encre, Offset(size.width * 0.15f, 0f), Size(size.width * 0.22f, size.height), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                    drawRoundRect(TenueSport.encre, Offset(size.width * 0.63f, 0f), Size(size.width * 0.22f, size.height), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                GlissiereSport(etat.avanceSurvol.toFloat(), { etat.avanceSurvol = it.toDouble(); etat.survolPause = true; onCurseur() })
                Row(Modifier.fillMaxWidth()) {
                    Chiffre(Formats.heures(etat.tempsSurvolS), 12.sp, TenueSport.pale, Modifier.weight(1f))
                    Chiffre(Formats.heures((p.points.last().tS - p.points.first().tS).toInt()), 12.sp, TenueSport.pale)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Segments(Survol.VITESSES.map { "×$it" }, Survol.VITESSES.indexOf(etat.vitesseSurvol)) { etat.vitesseSurvol = Survol.VITESSES[it] }
        Spacer(Modifier.height(8.dp))
        ProfilRelie(etat, Modifier.fillMaxWidth().height(64.dp))
    }
}

/** « Tous mes passages » (planche 2, écran 6) : le sport, la période, la légende de rare à souvent. */
@Composable
private fun PanneauPassages(etat: EtatCarteSport, actions: ActionsCarteSport) {
    val p = etat.passages ?: return
    Panneau {
        val sports = EtatCarteSport.sportsPassages(etat.activite)
        Segments(sports.map(Formats::sport), sports.indexOf(p.sport)) { actions.onPassages(sports[it], p.periode) }
        Spacer(Modifier.height(8.dp))
        Segments(PeriodePassages.entries.map { it.titre }, p.periode.ordinal) { actions.onPassages(p.sport, PeriodePassages.entries[it]) }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Courant("rare", TenueSport.pale, 12.sp)
            Box(Modifier.weight(1f).padding(horizontal = 10.dp).height(5.dp).clip(RoundedCornerShape(3.dp))
                .background(Brush.horizontalGradient(GrilleChaleur.DEGRADE.map(::argb))))
            Courant("souvent", TenueSport.pale, 12.sp)
        }
        val texte = when {
            p.probleme != null -> p.probleme
            p.traces == null -> "Lecture de vos passages…"
            p.traces.isEmpty() -> "Aucune sortie de ce sport sur cette période."
            else -> "Vos tracés restent dans votre carnet ; seuls les fonds de carte sont téléchargés."
        }
        Courant(texte, if (p.probleme != null) TenueSport.ambre else TenueSport.sourd, 13.sp)
    }
}

/** Les options de la carte (planche 2, écran 4), dans une feuille. */
@Composable
internal fun FeuilleOptions(etat: EtatCarteSport, actions: ActionsCarteSport) {
    fun change(n: OptionsCarteSport) { etat.changeOptions(n); actions.onOptions(n) }
    val o = etat.options
    Feuille({ etat.feuille = FeuilleSport.Aucune }, 640.dp, fond = TenueSport.feuille, filet = TenueSport.filetFeuille, marge = 18.dp, rayon = 30.dp, surPoignee = 10.5.dp, sousPoignee = 9.5.dp, ombre = 0.55f, ombreHaut = 30.dp, ombreFlou = 60.dp) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 2.dp).padding(bottom = 2.dp)) {
            Row(Modifier.padding(top = 2.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                OeilSport(22.dp, pupille = 13f); Spacer(Modifier.width(10.dp)); Courant("Options de la carte", TenueSport.texte, 19.sp, poids = FontWeight.Medium)
            }
            Titre("Fond")
            Segments(FondSport.entries.map { it.titre }, o.fond.ordinal) { change(o.copy(fond = FondSport.entries[it])) }
            LigneOption("Relief en 3D", Modifier.padding(top = 3.dp)) { InterrupteurSport(o.relief3d, "Relief en 3D", { change(o.copy(relief3d = it)) }) }
            if (o.relief3d) {
                Row(Modifier.remonte(3.dp).fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Courant("Exagération du relief", TenueSport.texte, 16.sp, Modifier.weight(1f))
                    Chiffre("×" + String.format(java.util.Locale.FRANCE, "%.2f", o.exageration).trimEnd('0').trimEnd(','), 14.sp, TenueSport.pale)
                }
                GlissiereSport(o.exageration.toFloat(), { change(o.copy(exageration = (Math.round(it * 4) / 4.0))) }, Modifier.remonte(2.dp).padding(bottom = 2.dp),
                    OptionsCarteSport.EXAGERATION_MIN.toFloat()..OptionsCarteSport.EXAGERATION_MAX.toFloat(), 7)
            }
            if (etat.disponibles.isNotEmpty()) {
                Titre("Couleur du tracé", haut = 12.dp)
                Segments(etat.disponibles.map { it.titre }, etat.disponibles.indexOf(etat.mesure), Modifier.remonteApres(1.dp)) { change(o.avecMesure(etat.sport, etat.disponibles[it])) }
            }
            Titre("Bornes kilométriques")
            Segments(Bornes.PAS.map { if (it == 0) "Sans" else "$it km" }, Bornes.PAS.indexOf(o.bornesKm)) { change(o.copy(bornesKm = Bornes.PAS[it])) }
            LigneOption("Portions", Modifier.padding(top = 3.dp)) { InterrupteurSport(o.portions, "Portions", { change(o.copy(portions = it)) }) }
            LigneOption("Mes autres passages") { InterrupteurSport(o.passages, "Mes autres passages", { change(o.copy(passages = it)) }) }
            Spacer(Modifier.height(3.dp))
            LienSport("Tous mes passages", hauteur = 40.dp) { actions.onPassages(etat.activite, PeriodePassages.DouzeMois) }
            if (etat.survol != null) when (val v = etat.video) {
                is EtatVideo.EnCours -> Courant("Fabrication de la vidéo du survol… ${(v.avance * 100).toInt()} %", TenueSport.pale, 14.sp, Modifier.padding(vertical = 8.dp))
                is EtatVideo.Probleme -> { LienSport("Partager la vidéo du survol", filet = false, onClick = actions.onVideo); Courant(v.texte, TenueSport.ambre, 13.sp) }
                EtatVideo.Aucune -> {
                    LienSport("Partager la vidéo du survol", filet = false, onClick = actions.onVideo)
                    Courant("20 s, fabriquée sur le téléphone, jamais envoyée au site.", TenueSport.sourd, 12.sp, Modifier.remonte(2.dp))
                }
            }
        }
    }
}

@Composable
private fun Titre(t: String, haut: Dp = 11.dp) = Etiquette(t, Modifier.padding(top = haut, bottom = 9.dp))

@Composable
private fun LigneOption(nom: String, modifier: Modifier = Modifier, droite: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Courant(nom, TenueSport.texte, 16.sp, Modifier.weight(1f)); droite()
    }
}

/** Les portions de la sortie (planche 2, écran 5) : les montées d'abord, puis chaque kilomètre ; toucher la cadre. */
@Composable
internal fun FeuillePortions(etat: EtatCarteSport) {
    Feuille({ etat.feuille = FeuilleSport.Aucune }, 520.dp, fond = TenueSport.feuille, filet = TenueSport.filetFeuille, marge = 18.dp, rayon = 30.dp, surPoignee = 11.dp, sousPoignee = 11.dp, ombre = 0.55f, ombreHaut = 30.dp, ombreFlou = 60.dp) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 2.dp).padding(bottom = 16.dp)) {
            Courant("Portions de cette sortie", TenueSport.texte, 20.sp, poids = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            etat.portions.forEach { q -> LignePortion(q, q == etat.portionChoisie) { etat.choisisPortion(q) } }
        }
    }
}

/** [accent] : le liseré de la portion choisie (l'orange d'Igor Sport dans la fiche d'une séance). */
@Composable
internal fun LignePortion(q: PortionSport, choisie: Boolean, accent: Color? = null, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().clip(forme).background(if (choisie) Color(0x1CFFFFFF) else Color.Transparent)
        .let { if (choisie && accent != null) it.border(1.5.dp, accent, forme) else it }
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Courant(q.titre, TenueSport.texte, 16.sp)
            val d = listOfNotNull("${Formats.km(q.longueurM)} km",
                if (q.sorte == SortePortion.Montee) "+${q.deniveleM.toInt()} m · ${(q.pente * 100).toInt()} %" else q.deniveleM.takeIf { it >= 1 }?.let { "+${it.toInt()} m" })
            Courant(d.joinToString(" · "), TenueSport.pale, 13.sp)
        }
        Chiffre(Formats.duree(q.dureeS), 17.sp, TenueSport.texte)
    }
}

/** Le fond des captures et de la carte sans Mapbox : un fond uni, quelques lignes de relief, le tracé dessiné. */
@Composable
fun FondUniSport(etat: EtatCarteSport, modifier: Modifier) {
    val t = LocalTeinte.current
    val p = etat.profil
    val arrets = etat.arrets
    Canvas(modifier.background(TenueSport.nuit)) {
        if (p == null) return@Canvas
        val lat = p.points.map { it.lat }; val lon = p.points.map { it.lon }
        val m = Math.cos(Math.toRadians(lat.average()))
        val la0 = lat.min(); val la1 = lat.max(); val lo0 = lon.min(); val lo1 = lon.max()
        val ech = minOf(size.width * 0.8f / ((lo1 - lo0) * m).coerceAtLeast(1e-9).toFloat(), size.height * 0.6f / (la1 - la0).coerceAtLeast(1e-9).toFloat())
        val cx = size.width / 2; val cy = size.height * 0.42f
        fun xy(a: Double, o: Double) = Offset(cx + ((o - (lo0 + lo1) / 2) * m).toFloat() * ech, cy - (a - (la0 + la1) / 2).toFloat() * ech)
        val pts = p.points
        for (k in 1 until pts.size) {
            val c = if (arrets.isEmpty()) Couleurs.cyan else argb(Coloration.a(arrets, pts[k].fraction))
            drawLine(c, xy(pts[k - 1].lat, pts[k - 1].lon), xy(pts[k].lat, pts[k].lon), 4.dp.toPx())
        }
        drawCircle(Couleurs.vert, 6.dp.toPx(), xy(pts.first().lat, pts.first().lon))
        etat.pointRepere?.let { drawCircle(TenueSport.nuit, 7.dp.toPx(), xy(it.lat, it.lon)); drawCircle(t.texte, 5.dp.toPx(), xy(it.lat, it.lon)) }
        etat.casesVisibles.forEach { c ->
            val a = xy(c.nord, c.ouest); val b = xy(c.sud, c.est)
            drawRect(argb(c.couleur).copy(alpha = (0.25 + 0.6 * c.intensite).toFloat()), a, Size(b.x - a.x, b.y - a.y))
        }
    }
}
