package work.igor.telephone.meteo

import work.igor.telephone.coeur.fondDePage
import work.igor.theme.defileSansCouper
import androidx.compose.ui.graphics.drawscope.withTransform
import work.igor.telephone.coeur.carteVigilance
import work.igor.theme.fondIgor
import work.igor.theme.verre
import work.igor.telephone.margeBas
import work.igor.telephone.margeHaut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.meteo.CouleurVigilance
import work.igor.commun.meteo.LieuMeteo
import work.igor.commun.meteo.LieuTrouve
import work.igor.commun.meteo.MeteoComplete
import work.igor.telephone.Eye
import work.igor.telephone.IgorColors
import work.igor.telephone.READING
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.Champ
import work.igor.telephone.coeur.DeuxBoutons
import work.igor.telephone.coeur.EnteteCoeur
import work.igor.telephone.coeur.Feuille
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.TitreFeuille
import work.igor.telephone.coeur.txt
import work.igor.telephone.coeur.CarteVerre
import work.igor.telephone.coeur.rail
import androidx.compose.foundation.layout.offset
import work.igor.telephone.coeur.ECART
import work.igor.telephone.coeur.EtiquetteCarte
import work.igor.telephone.coeur.MARGE
import work.igor.telephone.coeur.Puce
import work.igor.telephone.coeur.RAYON
import work.igor.telephone.coeur.chiffres
import work.igor.telephone.MdiIcon
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/*
 * L'écran Météo (croquis 97, § 3 ; conception « météo et widgets », § 5) : onglets Maison · Ici · lieux enregistrés
 * (« + Lieu » pour en chercher un, appui long pour le retirer) ; à moins de 300 m de la maison (le site le dit), une
 * seule page « Vous êtes à la maison ». Sections dans l'ordre du croquis : en tête (la phrase de PhraseMeteo),
 * vigilance, pluie à venir, heures, 10 jours, air, pollens, le reste, sources. Une fonction de son état seule (les
 * captures la dessinent telle quelle) ; MeteoPage la nourrit.
 */

data class OngletMeteo(val id: String, val titre: String)

object OngletsMeteo {
    fun de(lieux: List<LieuMeteo>, procheMaison: Boolean): List<OngletMeteo> =
        (if (procheMaison) listOf(OngletMeteo(LieuMeteo.ICI, "À la maison"))
        else listOf(OngletMeteo(LieuMeteo.MAISON, "Maison"), OngletMeteo(LieuMeteo.ICI, "Ici"))) + lieux.map { OngletMeteo(it.id, it.nom) }

    fun choisi(demande: String?, onglets: List<OngletMeteo>): String = when {
        demande != null && onglets.any { it.id == demande } -> demande
        demande == LieuMeteo.MAISON || onglets.none { it.id == LieuMeteo.MAISON } -> LieuMeteo.ICI
        else -> LieuMeteo.MAISON
    }
}

sealed interface PageMeteo {
    data object Chargement : PageMeteo
    data class Erreur(val raison: String) : PageMeteo
    /** Ici, la première fois : la position ne part qu'après l'accord de la personne. */
    data object Accord : PageMeteo
    /** [titre] : « Maison », « Ici · Levallois-Perret », « Vous êtes à la maison »… ; [lu] : quand le téléphone l'a lue. */
    data class Prete(val m: MeteoComplete, val titre: String, val lu: Long, val horsLigne: Boolean = false) : PageMeteo
}

sealed interface FeuilleMeteo {
    data class Recherche(val q: String = "", val trouves: List<LieuTrouve> = emptyList(), val enCours: Boolean = false, val erreur: String? = null) : FeuilleMeteo
    data class Retirer(val lieu: OngletMeteo) : FeuilleMeteo
}

data class EtatMeteoEcran(
    val onglets: List<OngletMeteo>,
    val choisi: String,
    val pages: Map<String, PageMeteo> = emptyMap(),
    val feuille: FeuilleMeteo? = null,
    val message: String? = null,
)

class ActionsMeteo(
    val onRetour: () -> Unit = {},
    val onOnglet: (String) -> Unit = {},
    val onAjouter: () -> Unit = {},
    val onRetirer: (OngletMeteo) -> Unit = {},
    val onSaisie: (String) -> Unit = {},
    val onChercher: () -> Unit = {},
    val onEpingler: (LieuTrouve) -> Unit = {},
    val onConfirmeRetrait: (String) -> Unit = {},
    val onFerme: () -> Unit = {},
    val onRelire: () -> Unit = {},
    val onAccepter: () -> Unit = {},
)

private val FR = Locale.FRENCH
private fun deg(v: Double?) = v?.let { "${it.roundToInt()}°" } ?: "—"

@Composable
fun MeteoVue(e: EtatMeteoEcran, a: ActionsMeteo, maintenant: Long, zone: ZoneId) {
    // Les marges du système, comme la Bourse (18 décembre : l'en-tête et les onglets passaient sous la barre d'Android).
    val socle = work.igor.telephone.page205.dansLeSocle
    val marges = if (socle || work.igor.telephone.coeur.LocalPageTableau.current) Modifier else Modifier.margeHaut().margeBas()
    Box(Modifier.fillMaxSize().then(if (socle) Modifier else Modifier.fondDePage()).then(marges)) {
        // Le téléphone (croquis 205) : la page du socle, les mêmes feuilles.
        if (socle) work.igor.telephone.page205.PageMeteo205(e, a, maintenant, zone) else Column(Modifier.fillMaxSize()) {
            EnteteCoeur("Météo", a.onRetour)
            OngletsLieux(e, a)
            when (val p = e.pages[e.choisi] ?: PageMeteo.Chargement) {
                PageMeteo.Chargement -> Text("Lecture de la météo…", style = txt.copy(color = IgorColors.pale), modifier = Modifier.padding(MARGE))
                PageMeteo.Accord -> Column(Modifier.padding(MARGE)) {
                    Text(ConsentementIci.PHRASE, style = txt.copy(fontSize = 16.sp))
                    Text("Le site ne l'écrit jamais dans son journal. Vous pouvez toujours choisir Maison ou un lieu enregistré.", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 6.dp))
                    Bouton("Accepter", a.onAccepter, Modifier.padding(top = 14.dp), SorteBouton.PRINCIPAL)
                }
                is PageMeteo.Erreur -> Column(Modifier.padding(MARGE)) {
                    Text(p.raison, style = txt.copy(color = IgorColors.pale))
                    Bouton("Réessayer", a.onRelire, Modifier.padding(top = 12.dp))
                }
                is PageMeteo.Prete -> Column(Modifier.fillMaxSize().defileSansCouper().padding(horizontal = MARGE).padding(bottom = 30.dp)) {
                    PageLieu(p, maintenant, zone, e.onglets.firstOrNull { it.id == e.choisi }?.titre)
                }
            }
        }
        if (!socle) e.message?.let { Text(it, style = txt.copy(fontSize = 13.sp), modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).verre(12.dp).padding(12.dp)) }
        when (val f = e.feuille) {
            is FeuilleMeteo.Recherche -> Feuille(a.onFerme) {
                TitreFeuille("Ajouter un lieu", "Douze lieux au plus ; la recherche passe par le site.")
                Spacer(Modifier.height(12.dp))
                Champ(f.q, a.onSaisie, "Une ville, un village…")
                Bouton(if (f.enCours) "Recherche…" else "Chercher", a.onChercher, Modifier.padding(top = 10.dp).fillMaxWidth(), SorteBouton.PRINCIPAL, actif = !f.enCours && f.q.trim().length >= 2)
                f.erreur?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.ambre), modifier = Modifier.padding(top = 8.dp)) }
                f.trouves.forEach { t ->
                    Column(Modifier.fillMaxWidth().padding(top = ECART).verre(RAYON)
                        .clickable(role = Role.Button) { a.onEpingler(t) }.padding(horizontal = 18.dp, vertical = 12.dp)) {
                        Text(t.nom, style = txt.copy(fontSize = 16.sp))
                        if (t.detail.isNotEmpty()) Text(t.detail, style = txt.copy(fontSize = 12.sp, color = IgorColors.pale))
                    }
                }
            }
            is FeuilleMeteo.Retirer -> Feuille(a.onFerme) {
                TitreFeuille("Retirer « ${f.lieu.titre} » ?", "Il disparaît aussi des widgets qui le montrent.")
                DeuxBoutons("Annuler", a.onFerme, "Retirer", { a.onConfirmeRetrait(f.lieu.id) }, SorteBouton.DANGER)
            }
            null -> {}
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OngletsLieux(e: EtatMeteoEcran, a: ActionsMeteo) {
    // Croquis 172 : des puces de 34, à 8 l'une de l'autre ; la choisie en clair.
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = MARGE), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        e.onglets.forEach { o ->
            val enregistre = LieuMeteo.UUID.matches(o.id)
            Puce(o.titre, o.id == e.choisi, Modifier.clip(RoundedCornerShape(17.dp))
                .combinedClickable(role = Role.Tab, onClick = { a.onOnglet(o.id) }, onLongClick = if (enregistre) ({ a.onRetirer(o) }) else null))
        }
        Puce("+ Lieu", false, Modifier.clip(RoundedCornerShape(17.dp)).clickable(role = Role.Button, onClick = a.onAjouter))
    }
}

/** Une carte de la page : son étiquette (pictogramme, détail à droite), puis son contenu. */
@Composable
private fun Section(titre: String, droite: String? = null, picto: String? = null, ciel: Boolean = false, haut: Dp = 17.dp, bas: Dp = 17.dp, content: @Composable ColumnScope.() -> Unit) {
    CarteVerre(Modifier.widthIn(max = READING).padding(top = ECART).then(if (!ciel) Modifier else Modifier.drawWithContent {
        drawContent()
        // Le ciel de la carte de pluie : une lueur bleue qui part du coin haut droit.
        // (`.ciel` : une ellipse de 120 % × 90 % de la carte, 20 % au coin, éteinte à 60 % du rayon.)
        val rx = size.width * 1.2f; val ry = size.height * 0.9f
        // (Seul le voile est rogné à l'arrondi de la carte : les ombres du relief, elles, débordent.)
        val arrondi = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, androidx.compose.ui.geometry.CornerRadius(RAYON.toPx()))) }
        withTransform({ clipPath(arrondi); scale(1f, ry / rx, Offset(size.width, 0f)) }) {
            drawRect(Brush.radialGradient(0f to IgorColors.bleu.copy(alpha = 0.20f), 0.6f to Color.Transparent, center = Offset(size.width, 0f), radius = rx),
                size = androidx.compose.ui.geometry.Size(size.width, size.height * rx / ry))
        }
    }), haut = haut, bas = bas) {
        EtiquetteCarte(titre, picto = picto, droite = droite)
        content()
    }
}

private fun couleurCiel(s: SorteCiel, repos: Color) = if (s.mouille()) IgorColors.bleu else repos

@Composable
private fun PageLieu(p: PageMeteo.Prete, maintenant: Long, zone: ZoneId, onglet: String?) {
    val m = p.m
    val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    val jour = m.jours.firstOrNull { it.date == auj }
    // En tête : le grand chiffre, le ciel en mots, le ressenti et les extrêmes du jour ; le dessin du ciel à droite.
    val sorte = Ciel.sorte(m.maintenant.code, m.maintenant.jour)
    Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 10.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(Modifier.height(83.dp), verticalAlignment = Alignment.Top) {
                Text(m.maintenant.temp?.let { "${it.roundToInt()}" } ?: "—", style = chiffres.copy(fontSize = 92.sp, lineHeight = 83.sp, letterSpacing = (-1.84).sp,
                    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)),
                    // L'interligne (83) est plus court que le chiffre (92) : il déborde de sa ligne, comme sur le croquis, sans être coupé.
                    softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible)
                if (m.maintenant.temp != null) Text("°", style = chiffres.copy(fontSize = 38.6.sp, lineHeight = 44.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 11.dp).offset(x = (-2.3).dp))
            }
            Text(Ciel.texte(m.maintenant.code, m.maintenant.jour) ?: "", style = txt.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(top = 24.7.dp))
            val sous = listOfNotNull(m.maintenant.ressentie?.let { "ressenti ${deg(it)}" }, jour?.let { "de ${deg(it.min)} à ${deg(it.max)}" }).joinToString(" · ")
            if (sous.isNotEmpty()) Text(sous, style = txt.copy(fontSize = 13.5.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 2.dp))
            // Le lieu, quand l'onglet ne le dit pas déjà (« Ici · … », « Vous êtes à la maison »).
            if (p.titre != onglet) Text(p.titre, style = txt.copy(fontSize = 13.5.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 2.dp))
            // Sans le site : la dernière lecture gardée, dite d'une ligne discrète (le bandeau de l'application dit pourquoi).
            if (p.horsLigne) Text("Hors ligne · dernière lecture " + work.igor.telephone.coeur.Heures.court(p.lu, maintenant, zone).let { if (it.contains(":")) "à $it" else it },
                style = txt.copy(fontSize = 12.5.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 2.dp))
        }
        IconeCielTrait(sorte, 84.dp, couleurCiel(sorte, IgorColors.texte), Modifier.padding(top = 14.dp), trait = 1.2f)
    }
    // Le mot d'Igor, comme sur le mur : un trait rouge, la phrase au deuxième niveau.
    val mot = PhraseMeteo.de(m, maintenant, zone)
    val alerte = m.vigilance?.takeIf { it.couleur != CouleurVigilance.VERTE }
    // Quand ce mot ne ferait que répéter la vigilance, la carte de vigilance juste dessous suffit (croquis 175, planche A).
    if (alerte == null || !mot.startsWith("Vigilance ")) Row(Modifier.widthIn(max = READING).fillMaxWidth().padding(start = 2.dp, bottom = 14.dp).height(IntrinsicSize.Min)) {
        Box(Modifier.width(3.dp).fillMaxHeight().padding(vertical = 3.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.rouge))
        Spacer(Modifier.width(10.dp))
        Text(mot, style = txt.copy(fontSize = 14.sp, lineHeight = 19.sp, color = IgorColors.pale))
    }
    // Vigilance : absente quand tout est vert. En ambre (c'est un état) ; le rouge reste à la vigilance rouge.
    alerte?.let { v ->
        val c = if (v.couleur == CouleurVigilance.ROUGE) IgorColors.rouge else IgorColors.ambre
        val principal = v.risques.maxByOrNull { it.couleur.rang }
        val autres = v.risques.filter { it != principal }
        Row(Modifier.widthIn(max = READING).fillMaxWidth().carteVigilance(RAYON, c).padding(horizontal = 19.dp, vertical = 17.dp), verticalAlignment = Alignment.CenterVertically) {
            MdiIcon("bell", c, 22.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(listOfNotNull("Vigilance ${v.couleur.cle}", principal?.nom?.lowercase(FR)).joinToString(" · "), style = txt.copy(fontSize = 15.sp, lineHeight = 18.sp, color = if (c == IgorColors.rouge) work.igor.theme.Teintes.rougeClair else c, fontWeight = FontWeight.Medium))
                val sous = listOfNotNull(v.fin?.takeIf { it > maintenant }?.let { "jusqu'à " + quand(it, maintenant, zone) },
                    autres.takeIf { it.isNotEmpty() }?.let { "aussi " + it.joinToString(", ") { r -> "${r.nom.lowercase(FR)} (${r.couleur.cle})" } }).joinToString(" · ")
                if (sous.isNotEmpty()) Text(sous, style = txt.copy(fontSize = 12.5.sp, lineHeight = 16.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
    // Pluie à venir : les quarts d'heure des deux prochaines heures.
    if (m.pluie15.isNotEmpty()) {
        val prochaine = m.pluie15.firstOrNull { it.t > maintenant - 15 * 60_000L && it.mm >= 0.1 }
        val dit = when {
            prochaine == null -> "pas de pluie"
            prochaine.t <= maintenant -> "il pleut"
            else -> "pluie dans ${(((prochaine.t - maintenant) / 60_000.0 / 5).roundToInt() * 5).coerceAtLeast(5)} min"
        }
        Section("Pluie, deux heures", dit, picto = "weather-rainy", ciel = true) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(44.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                m.pluie15.forEach { q ->
                    val h = (q.mm / 2.0).coerceIn(0.0, 1.0).toFloat()
                    Box(Modifier.weight(1f).then(if (q.mm >= 0.1) Modifier.fillMaxHeight(maxOf(h, 0.04f)) else Modifier.height(1.dp)).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(Brush.verticalGradient(listOf(IgorColors.bleu, IgorColors.bleu.copy(alpha = 0.35f)))))
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(work.igor.theme.Teintes.lisere))
            Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("maintenant", "+1 h", "+2 h").forEach { Text(it, style = txt.copy(fontSize = 11.5.sp, color = IgorColors.sourd)) }
            }
        }
    }
    // Heures : six par largeur de carte, les suivantes en faisant défiler ; le petit trait bleu dit le risque de pluie.
    val heures = m.heures.filter { it.t > maintenant - 3_600_000L }
    if (heures.isNotEmpty()) Section("Prochaines heures", picto = "weather-cloudy") {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            val colonne = maxWidth / 6
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                heures.forEach { h ->
                    val s = Ciel.sorte(h.code, h.jour)
                    Column(Modifier.width(colonne), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("${Instant.ofEpochMilli(h.t).atZone(zone).hour} h", style = txt.copy(fontSize = 12.sp, lineHeight = 14.sp, color = IgorColors.pale))
                        IconeCielTrait(s, 20.dp, couleurCiel(s, IgorColors.texte))
                        Text(deg(h.temp), style = chiffres.copy(fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal))
                        Box(Modifier.size(28.dp, 3.dp).rail(3.dp)
                            .semantics { h.pluieProba?.let { contentDescription = "pluie $it %" } }) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(((h.pluieProba ?: 0) / 100f).coerceIn(0f, 1f)).clip(RoundedCornerShape(3.dp)).background(IgorColors.bleu))
                        }
                    }
                }
            }
        }
    }
    // 10 jours, sur une même échelle.
    if (m.jours.isNotEmpty()) Section(if (m.jours.size == 10) "Dix jours" else "${m.jours.size} jours", picto = "calendar", haut = 12.dp, bas = 8.dp) {
        val bas = m.jours.mapNotNull { it.min }.minOrNull() ?: 0.0
        val haut = m.jours.mapNotNull { it.max }.maxOrNull() ?: 1.0
        val etendue = (haut - bas).takeIf { it > 0 } ?: 1.0
        m.jours.forEachIndexed { i, j ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(work.igor.theme.Teintes.lisere))
            Row(Modifier.fillMaxWidth().height(if (i > 0) 35.dp else 36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val s = Ciel.sorte(j.code)
                Text(nomJour(j.date, auj), style = txt.copy(fontSize = 14.sp), modifier = Modifier.width(40.dp), maxLines = 1)
                IconeCielTrait(s, 19.dp, couleurCiel(s, IgorColors.pale))
                Text(j.pluieProba?.takeIf { it >= 40 }?.let { "$it %" } ?: "", style = txt.copy(fontSize = 11.5.sp, color = IgorColors.bleu), modifier = Modifier.width(34.dp), maxLines = 1)
                Text(deg(j.min), style = chiffres.copy(fontSize = 14.sp, fontWeight = FontWeight.Normal, color = IgorColors.pale, fontFeatureSettings = null), modifier = Modifier.width(24.dp), textAlign = TextAlign.End, maxLines = 1)
                Box(Modifier.weight(1f).height(4.dp).rail(2.dp)) {
                    val de = (((j.min ?: bas) - bas) / etendue).toFloat()
                    val a = (((j.max ?: haut) - bas) / etendue).toFloat()
                    Row(Modifier.fillMaxSize()) {
                        if (de > 0f) Spacer(Modifier.weight(de))
                        Box(Modifier.weight(maxOf(a - de, 0.02f)).fillMaxHeight().clip(RoundedCornerShape(2.dp))
                            .background(Brush.horizontalGradient(listOf(IgorColors.bleu, IgorColors.ambre))))
                        if (a < 1f) Spacer(Modifier.weight(1f - a))
                    }
                }
                Text(deg(j.max), style = chiffres.copy(fontSize = 14.sp, fontWeight = FontWeight.Normal), modifier = Modifier.width(24.dp), textAlign = TextAlign.End, maxLines = 1)
            }
        }
    }
    // Qualité de l'air.
    m.air?.let { air ->
        Section("Qualité de l'air", "indice ${air.indice} / 6") {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..6).forEach { n -> Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (n <= air.indice) couleurAir(air.indice) else work.igor.theme.Matiere.Igor.creux)) }
            }
            val pourquoi = Ciel.aCauseDe(air.dominant)?.takeIf { air.indice >= 3 }?.let { ", à cause $it" } ?: ""
            Text(Ciel.air(air.indice) + pourquoi + if (air.indice >= 4) ". Limitez l'effort dehors." else " : rien à signaler.", style = txt.copy(fontSize = 13.5.sp, color = IgorColors.pale))
        }
    }
    // Pollens : ceux à zéro repliés.
    m.pollens?.takeIf { it.isNotEmpty() }?.let { pollens ->
        Section("Pollens") {
            Spacer(Modifier.height(6.dp))
            pollens.filter { it.niveau > 0 }.sortedByDescending { it.niveau }.forEach { p ->
                Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Ciel.pollen(p.nom), style = txt.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
                    Text(Ciel.niveauPollen(p.niveau), style = txt.copy(fontSize = 12.5.sp, color = IgorColors.pale), modifier = Modifier.padding(end = 8.dp))
                    (1..4).forEach { n -> Box(Modifier.padding(start = 3.dp).size(14.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(if (n <= p.niveau) IgorColors.ambre else work.igor.theme.Matiere.Igor.creux)) }
                }
            }
            val zero = pollens.filter { it.niveau == 0 }.map { Ciel.pollen(it.nom) }
            if (zero.isNotEmpty()) Text(zero.joinToString(", ") + " : rien aujourd'hui", style = txt.copy(fontSize = 12.5.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 4.dp))
        }
    }
    // Le reste : deux cartes par rang, l'étiquette puis le chiffre en Rubik léger.
    val n = m.maintenant
    val minis = listOfNotNull(
        (n.uv ?: jour?.uvMax)?.let { Triple("UV", "${it.roundToInt()}", Ciel.uv(it)) },
        n.ventKmh?.let { Triple("Vent", "${it.roundToInt()} km/h", n.rafalesKmh?.let { r -> "rafales ${r.roundToInt()}" } ?: "") },
        n.humidite?.let { Triple("Humidité", "${it.roundToInt()} %", "") },
        n.pression?.let { Triple("Pression", "${it.roundToInt()} hPa", "") },
        jour?.takeIf { it.lever != null && it.coucher != null }?.let { Triple("Soleil", "${Ciel.horaire(it.lever!!, zone)} · ${Ciel.horaire(it.coucher!!, zone)}", "") },
        n.visibiliteM?.let { Triple("Visibilité", if (it >= 1000) "${(it / 1000).roundToInt()} km" else "${it.roundToInt()} m", "") },
    )
    if (minis.isNotEmpty()) Column(Modifier.widthIn(max = READING).fillMaxWidth().padding(top = ECART), verticalArrangement = Arrangement.spacedBy(ECART)) {
        minis.chunked(2).forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(ECART)) {
                r.forEach { (t, v, d) ->
                    CarteVerre(Modifier.weight(1f)) {
                        EtiquetteCarte(t)
                        Text(v, style = chiffres.copy(fontSize = 24.sp, lineHeight = 30.sp), modifier = Modifier.padding(top = 6.dp), maxLines = 1)
                        if (d.isNotEmpty()) Text(d, style = txt.copy(fontSize = 12.sp, color = IgorColors.pale))
                    }
                }
                if (r.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    // Sources, toujours.
    val il = ((maintenant - p.lu) / 60_000).coerceAtLeast(0)
    Text((m.sources + listOfNotNull(m.vigilance?.let { if (it.source == "ha") "Vigilance : Météo-France par Home Assistant" else "Vigilance : Météo-France, département ${m.departement ?: "—"}" }))
        .joinToString(" · ") + " · lu ${if (il < 1) "à l'instant" else "il y a $il min"}",
        style = txt.copy(fontSize = 11.5.sp, color = IgorColors.sourd, lineHeight = 15.sp), modifier = Modifier.padding(top = 12.dp))
}

private fun couleurAir(i: Int): Color = when (i) {
    1, 2 -> IgorColors.vert; 3 -> IgorColors.ambre; 4 -> IgorColors.orange; 5 -> IgorColors.rouge; else -> Color(0xFFB48CE0)
}

private fun nomJour(d: LocalDate, auj: LocalDate) = when (d) {
    auj -> "Auj."
    auj.plusDays(1) -> "Dem."
    else -> d.dayOfWeek.getDisplayName(TextStyle.SHORT, FR).replaceFirstChar { it.uppercase(FR) }
}

private fun quand(t: Long, maintenant: Long, zone: ZoneId): String {
    val j = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
    val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    return (if (j == auj) "" else if (j == auj.plusDays(1)) "demain " else j.dayOfWeek.getDisplayName(TextStyle.FULL, FR) + " ") + Ciel.heure(t, zone)
}
