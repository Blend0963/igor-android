package work.igor.explorer.ecrans.sport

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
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
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        carte(Modifier.fillMaxSize())
        // Le haut évite la barre d'état ; le bas, lui, est le panneau, dont le fond va jusqu'au bord de l'écran (sous la
        // barre de gestes d'Android) et dont le contenu reste au-dessus d'elle ([Panneau]).
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            BarreDuHaut(etat, actions)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (etat.passages == null) BoutonsCarte(etat, actions, Modifier.align(Alignment.TopEnd).padding(12.dp))
                val bulle = etat.bulle
                if (bulle != null) Bulle(bulle, Modifier.align(Alignment.TopStart).padding(12.dp))
                if (etat.sansFond) Texte("Pas de fond de carte (pas de réseau) : le tracé reste lisible.", Couleurs.pale, 13.sp,
                    Modifier.align(Alignment.BottomCenter).padding(12.dp).clip(RoundedCornerShape(10.dp)).background(Couleurs.carteVoile).padding(10.dp, 6.dp))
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

@Composable
private fun BarreDuHaut(etat: EtatCarteSport, actions: ActionsCarteSport) {
    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BoutonCarte("Retour", onClick = { if (!etat.retour()) actions.onFermer() }) { Texte("‹", taille = 24.sp) }
        val p = etat.passages
        Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Couleurs.carteVoile).border(1.dp, Couleurs.trait, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)) {
            if (p == null) {
                Texte(etat.titre, taille = 17.sp, poids = FontWeight.Medium, lignes = 1)
                Texte(etat.sousTitre, Couleurs.pale, 13.sp, lignes = 1)
            } else {
                Texte("Tous mes passages", taille = 17.sp, poids = FontWeight.Medium, lignes = 1)
                Texte(listOfNotNull(Formats.sport(p.sport), p.periode.titre, p.traces?.let { "${it.size} sortie${if (it.size > 1) "s" else ""}" }).joinToString(" · "),
                    Couleurs.pale, 13.sp, lignes = 1)
            }
        }
        BoutonCarte("Options de la carte", etat.feuille == FeuilleSport.Options, onClick = {
            etat.feuille = if (etat.feuille == FeuilleSport.Options) FeuilleSport.Aucune else FeuilleSport.Options
        }) { Texte("···", taille = 18.sp) }
    }
}

@Composable
private fun BoutonsCarte(etat: EtatCarteSport, actions: ActionsCarteSport, modifier: Modifier) {
    val t = LocalTeinte.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val o = etat.options
        BoutonCarte(if (o.relief3d) "Passer en 2D" else "Passer en 3D", o.relief3d, onClick = {
            val n = o.copy(relief3d = !o.relief3d); etat.changeOptions(n); actions.onOptions(n)
        }) { Texte(if (o.relief3d) "3D" else "2D", taille = 14.sp, poids = FontWeight.Medium) }
        BoutonCarte("Recentrer sur la sortie", onClick = actions.onRecentrer) {
            Canvas(Modifier.size(18.dp)) {
                drawCircle(t.texte, radius = size.minDimension / 2.4f, style = Stroke(1.6.dp.toPx()))
                drawCircle(t.texte, radius = size.minDimension / 9f)
            }
        }
        if (etat.survol != null) BoutonCarte(if (etat.survolActif) "Arrêter le survol" else "Revoir la sortie", etat.survolActif, onClick = {
            if (etat.survolActif) etat.arreteSurvol() else etat.lanceSurvol()
        }) { if (etat.survolActif) Carre() else Triangle() }
    }
}

@Composable internal fun Triangle() { val t = LocalTeinte.current; Canvas(Modifier.size(16.dp)) {
    drawPath(Path().apply { moveTo(size.width * 0.2f, 0f); lineTo(size.width, size.height / 2); lineTo(size.width * 0.2f, size.height); close() }, t.texte)
} }

@Composable internal fun Carre() { val t = LocalTeinte.current; Canvas(Modifier.size(14.dp)) { drawRect(t.texte) } }

@Composable
private fun Bulle(texte: String, modifier: Modifier) {
    val l = texte.split('\n')
    Column(modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(12.dp)).background(Couleurs.carteVoile).border(1.dp, Couleurs.texte.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
        .padding(horizontal = 12.dp, vertical = 8.dp)) {
        Texte(l.first(), taille = 17.sp, poids = FontWeight.Medium)
        l.drop(1).forEach { Texte(it, Couleurs.pale, 13.sp) }
    }
}

/** Le panneau du bas d'une sortie : les chiffres, la couleur, la légende, le profil relié, les photos. */
@Composable
private fun PanneauSortie(etat: EtatCarteSport, actions: ActionsCarteSport) {
    Panneau {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            etat.chiffres.forEach { (v, u) -> Column { Texte(v, taille = 24.sp, poids = FontWeight.Medium); Texte(u, Couleurs.sourd, 12.sp) } }
        }
        Spacer(Modifier.height(10.dp))
        if (etat.disponibles.size > 1) Segments(etat.disponibles.map { it.titre }, etat.disponibles.indexOf(etat.mesure)) { i ->
            etat.choisisMesure(etat.disponibles[i]); actions.onOptions(etat.options)
        }
        if (etat.arrets.size >= 2) Legende(etat.legende, Coloration.PALETTE.map(::argb))
        ProfilRelie(etat, Modifier.fillMaxWidth().height(84.dp))
        val portions = etat.portions
        if (etat.options.portions && portions.isNotEmpty()) Texte("Portions de cette sortie (${portions.size}) ›", Couleurs.cyan, 14.sp,
            Modifier.padding(top = 8.dp).clickable(role = Role.Button) { etat.feuille = FeuilleSport.Portions }.padding(vertical = 4.dp))
        Vignettes(etat)
    }
}

/** [basSysteme] : le panneau touche le bas de l'écran (sa barre de gestes est évitée) ; faux au-dessus des onglets d'Igor Sport. */
@Composable
private fun Panneau(basSysteme: Boolean = true, contenu: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Couleurs.carte)
        .border(1.dp, Couleurs.trait, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).let { if (basSysteme) it.navigationBarsPadding() else it }
        .padding(horizontal = 16.dp, vertical = 10.dp)) {
        Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Couleurs.trait))
        Spacer(Modifier.height(8.dp))
        contenu()
    }
}

/** Des choix côte à côte (« Allure · Pouls · Altitude · Pente »), le choisi sur fond sombre. */
@Composable
internal fun Segments(noms: List<String>, choisi: Int, modifier: Modifier = Modifier, onChoix: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Couleurs.carte2).padding(3.dp).horizontalScroll(rememberScrollState())) {
        noms.forEachIndexed { i, n ->
            val oui = i == choisi
            Box(Modifier.widthIn(min = 64.dp).clip(RoundedCornerShape(11.dp)).background(if (oui) Couleurs.fond else Color.Transparent)
                .clickable(role = Role.Tab) { onChoix(i) }.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                Texte(n, if (oui) Couleurs.texte else Couleurs.pale, 14.sp)
            }
        }
    }
}

@Composable
private fun Legende(bouts: Pair<String, String>, couleurs: List<Color>) {
    if (couleurs.size < 2) return
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Texte(bouts.first, Couleurs.pale, 12.sp)
        Box(Modifier.weight(1f).padding(horizontal = 8.dp).height(6.dp).clip(RoundedCornerShape(3.dp))
            .background(Brush.horizontalGradient(couleurs)))
        Texte(bouts.second, Couleurs.pale, 12.sp)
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
        colonnes.forEachIndexed { i, (h, c) ->
            val y = hTot * (1 - (0.12f + 0.76f * h))
            drawRect(c.copy(alpha = 0.55f), Offset(i * l, y), Size(l + 0.5f, hTot - y))
            if (i == 0) ligne.moveTo(0f, y) else ligne.lineTo(i * l + l / 2, y)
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
            drawLine(t.texte, Offset(x, 0f), Offset(x, hTot), 1.dp.toPx())
            val i = (f * (colonnes.size - 1)).toInt().coerceIn(0, colonnes.size - 1)
            val y = hTot * (1 - (0.12f + 0.76f * colonnes[i].first))
            drawCircle(t.texte, 6.dp.toPx(), Offset(x, y))
            drawCircle(Couleurs.rouge, 4.dp.toPx(), Offset(x, y))
        }
    }
}

@Composable
private fun Vignettes(etat: EtatCarteSport) {
    if (etat.photos.isEmpty()) return
    Section("Photos de la sortie")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        etat.photos.forEach { ph ->
            val v = etat.vignettes[ph.photo.id]
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(Couleurs.carte2).border(1.dp, Couleurs.trait, RoundedCornerShape(12.dp))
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
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Couleurs.texte)
                .clickable(role = Role.Button) {
                    if (etat.avanceSurvol >= 1.0) { etat.avanceSurvol = 0.0; etat.survolPause = false } else etat.survolPause = !etat.survolPause
                }
                .semantics { contentDescription = if (etat.survolPause) "Reprendre" else "Pause" }, contentAlignment = Alignment.Center) {
                if (etat.survolPause) Canvas(Modifier.size(18.dp)) {
                    drawPath(Path().apply { moveTo(size.width * 0.2f, 0f); lineTo(size.width, size.height / 2); lineTo(size.width * 0.2f, size.height); close() }, t.fond)
                } else Canvas(Modifier.size(18.dp)) {
                    drawRect(t.fond, Offset(size.width * 0.15f, 0f), Size(size.width * 0.25f, size.height))
                    drawRect(t.fond, Offset(size.width * 0.6f, 0f), Size(size.width * 0.25f, size.height))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Slider(etat.avanceSurvol.toFloat(), { etat.avanceSurvol = it.toDouble(); etat.survolPause = true; onCurseur() },
                    colors = SliderDefaults.colors(thumbColor = Couleurs.texte, activeTrackColor = Couleurs.texte, inactiveTrackColor = Couleurs.trait, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent))
                Row(Modifier.fillMaxWidth()) {
                    Texte(Formats.heures(etat.tempsSurvolS), Couleurs.pale, 12.sp, Modifier.weight(1f))
                    Texte(Formats.heures((p.points.last().tS - p.points.first().tS).toInt()), Couleurs.pale, 12.sp)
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
            Texte("rare", Couleurs.pale, 12.sp)
            Box(Modifier.weight(1f).padding(horizontal = 8.dp).height(6.dp).clip(RoundedCornerShape(3.dp))
                .background(Brush.horizontalGradient(GrilleChaleur.DEGRADE.map(::argb))))
            Texte("souvent", Couleurs.pale, 12.sp)
        }
        val texte = when {
            p.probleme != null -> p.probleme
            p.traces == null -> "Lecture de vos passages…"
            p.traces.isEmpty() -> "Aucune sortie de ce sport sur cette période."
            else -> "Vos tracés restent dans votre carnet ; seuls les fonds de carte sont téléchargés."
        }
        Texte(texte, if (p.probleme != null) Couleurs.ambre else Couleurs.sourd, 13.sp)
    }
}

/** Les options de la carte (planche 2, écran 4), dans une feuille. */
@Composable
internal fun FeuilleOptions(etat: EtatCarteSport, actions: ActionsCarteSport) {
    fun change(n: OptionsCarteSport) { etat.changeOptions(n); actions.onOptions(n) }
    val o = etat.options
    Feuille({ etat.feuille = FeuilleSport.Aucune }, 560.dp) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Oeil(18.dp); Spacer(Modifier.width(8.dp)); Texte("Options de la carte", taille = 20.sp, poids = FontWeight.Medium)
            }
            Section("Fond")
            Segments(FondSport.entries.map { it.titre }, o.fond.ordinal) { change(o.copy(fond = FondSport.entries[it])) }
            LigneOption("Relief en 3D") { Interrupteur(o.relief3d, "Relief en 3D", { change(o.copy(relief3d = it)) }) }
            if (o.relief3d) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Texte("Exagération du relief", modifier = Modifier.weight(1f))
                    Texte("×" + String.format(java.util.Locale.FRANCE, "%.2f", o.exageration).trimEnd('0').trimEnd(','), Couleurs.pale)
                }
                Slider(o.exageration.toFloat(), { change(o.copy(exageration = (Math.round(it * 4) / 4.0))) },
                    valueRange = OptionsCarteSport.EXAGERATION_MIN.toFloat()..OptionsCarteSport.EXAGERATION_MAX.toFloat(), steps = 7,
                    colors = SliderDefaults.colors(thumbColor = Couleurs.texte, activeTrackColor = Couleurs.texte, inactiveTrackColor = Couleurs.trait, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent))
            }
            if (etat.disponibles.isNotEmpty()) {
                Section("Couleur du tracé")
                Segments(etat.disponibles.map { it.titre }, etat.disponibles.indexOf(etat.mesure)) { change(o.avecMesure(etat.sport, etat.disponibles[it])) }
            }
            Section("Bornes kilométriques")
            Segments(Bornes.PAS.map { if (it == 0) "Sans" else "$it km" }, Bornes.PAS.indexOf(o.bornesKm)) { change(o.copy(bornesKm = Bornes.PAS[it])) }
            LigneOption("Portions") { Interrupteur(o.portions, "Portions", { change(o.copy(portions = it)) }) }
            LigneOption("Mes autres passages") { Interrupteur(o.passages, "Mes autres passages", { change(o.copy(passages = it)) }) }
            Spacer(Modifier.height(12.dp))
            Lien("Tous mes passages ›") { actions.onPassages(etat.activite, PeriodePassages.DouzeMois) }
            if (etat.survol != null) when (val v = etat.video) {
                is EtatVideo.EnCours -> Texte("Fabrication de la vidéo du survol… ${(v.avance * 100).toInt()} %", Couleurs.pale, 14.sp, Modifier.padding(vertical = 8.dp))
                is EtatVideo.Probleme -> { Lien("Partager la vidéo du survol ›", actions.onVideo); Texte(v.texte, Couleurs.ambre, 13.sp) }
                EtatVideo.Aucune -> {
                    Lien("Partager la vidéo du survol ›", actions.onVideo)
                    Texte("20 s, fabriquée sur le téléphone, jamais envoyée au site.", Couleurs.sourd, 12.sp)
                }
            }
        }
    }
}

@Composable
private fun LigneOption(nom: String, droite: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Texte(nom, modifier = Modifier.weight(1f)); droite()
    }
}

@Composable
private fun Lien(t: String, onClick: () -> Unit) =
    Texte(t, Couleurs.cyan, 15.sp, Modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp))

/** Les portions de la sortie (planche 2, écran 5) : les montées d'abord, puis chaque kilomètre ; toucher la cadre. */
@Composable
internal fun FeuillePortions(etat: EtatCarteSport) {
    Feuille({ etat.feuille = FeuilleSport.Aucune }, 520.dp) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Texte("Portions de cette sortie", taille = 20.sp, poids = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            etat.portions.forEach { q -> LignePortion(q, q == etat.portionChoisie) { etat.choisisPortion(q) } }
        }
    }
}

/** [accent] : le liseré de la portion choisie (l'orange d'Igor Sport dans la fiche d'une séance). */
@Composable
internal fun LignePortion(q: PortionSport, choisie: Boolean, accent: Color? = null, onClick: () -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().clip(forme).background(if (choisie) Couleurs.carte2 else Color.Transparent)
        .let { if (choisie && accent != null) it.border(1.5.dp, accent, forme) else it }
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Texte(q.titre, taille = 16.sp)
            val d = listOfNotNull("${Formats.km(q.longueurM)} km",
                if (q.sorte == SortePortion.Montee) "+${q.deniveleM.toInt()} m · ${(q.pente * 100).toInt()} %" else q.deniveleM.takeIf { it >= 1 }?.let { "+${it.toInt()} m" })
            Texte(d.joinToString(" · "), Couleurs.pale, 13.sp)
        }
        Texte(Formats.duree(q.dureeS), taille = 17.sp, poids = FontWeight.Medium)
    }
}

/** Le fond des captures et de la carte sans Mapbox : un fond uni, quelques lignes de relief, le tracé dessiné. */
@Composable
fun FondUniSport(etat: EtatCarteSport, modifier: Modifier) {
    val t = LocalTeinte.current
    val p = etat.profil
    val arrets = etat.arrets
    Canvas(modifier.background(Couleurs.fond)) {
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
        etat.pointRepere?.let { drawCircle(t.texte, 7.dp.toPx(), xy(it.lat, it.lon)); drawCircle(Couleurs.rouge, 5.dp.toPx(), xy(it.lat, it.lon)) }
        etat.casesVisibles.forEach { c ->
            val a = xy(c.nord, c.ouest); val b = xy(c.sud, c.est)
            drawRect(argb(c.couleur).copy(alpha = (0.25 + 0.6 * c.intensite).toFloat()), a, Size(b.x - a.x, b.y - a.y))
        }
    }
}
