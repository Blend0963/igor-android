package work.igor.telephone.meteo

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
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
    val marges = if (work.igor.telephone.coeur.LocalPageTableau.current) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()
    Box(Modifier.fillMaxSize().background(IgorColors.fond).then(marges)) {
        Column(Modifier.fillMaxSize()) {
            EnteteCoeur("Météo", a.onRetour)
            OngletsLieux(e, a)
            when (val p = e.pages[e.choisi] ?: PageMeteo.Chargement) {
                PageMeteo.Chargement -> Text("Lecture de la météo…", style = txt.copy(color = IgorColors.pale), modifier = Modifier.padding(18.dp))
                PageMeteo.Accord -> Column(Modifier.padding(18.dp)) {
                    Text(ConsentementIci.PHRASE, style = txt.copy(fontSize = 16.sp))
                    Text("Le site ne l'écrit jamais dans son journal. Vous pouvez toujours choisir Maison ou un lieu enregistré.", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 6.dp))
                    Bouton("Accepter", a.onAccepter, Modifier.padding(top = 14.dp), SorteBouton.PRINCIPAL)
                }
                is PageMeteo.Erreur -> Column(Modifier.padding(18.dp)) {
                    Text(p.raison, style = txt.copy(color = IgorColors.pale))
                    Bouton("Réessayer", a.onRelire, Modifier.padding(top = 12.dp))
                }
                is PageMeteo.Prete -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 30.dp)) {
                    PageLieu(p, maintenant, zone)
                }
            }
        }
        e.message?.let { Text(it, style = txt.copy(fontSize = 13.sp), modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).clip(RoundedCornerShape(12.dp)).background(IgorColors.carte2).padding(12.dp)) }
        when (val f = e.feuille) {
            is FeuilleMeteo.Recherche -> Feuille(a.onFerme) {
                TitreFeuille("Ajouter un lieu", "Douze lieux au plus ; la recherche passe par le site.")
                Spacer(Modifier.height(12.dp))
                Champ(f.q, a.onSaisie, "Une ville, un village…")
                Bouton(if (f.enCours) "Recherche…" else "Chercher", a.onChercher, Modifier.padding(top = 10.dp).fillMaxWidth(), SorteBouton.PRINCIPAL, actif = !f.enCours && f.q.trim().length >= 2)
                f.erreur?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.ambre), modifier = Modifier.padding(top = 8.dp)) }
                f.trouves.forEach { t ->
                    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte2)
                        .clickable(role = Role.Button) { a.onEpingler(t) }.padding(12.dp)) {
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
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        e.onglets.forEach { o ->
            val oui = o.id == e.choisi
            val enregistre = LieuMeteo.UUID.matches(o.id)
            Text(o.titre, style = txt.copy(fontSize = 13.sp, color = if (oui) IgorColors.fond else IgorColors.pale, fontWeight = if (oui) FontWeight.Medium else FontWeight.Normal),
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (oui) IgorColors.texte else IgorColors.carte)
                    .combinedClickable(role = Role.Tab, onClick = { a.onOnglet(o.id) }, onLongClick = if (enregistre) ({ a.onRetirer(o) }) else null)
                    .padding(horizontal = 14.dp, vertical = 7.dp))
        }
        Text("+ Lieu", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, IgorColors.trait, RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClick = a.onAjouter).padding(horizontal = 14.dp, vertical = 6.dp))
    }
}

@Composable
private fun Section(titre: String, droite: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.widthIn(max = READING).fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(IgorColors.carte)
        .border(1.dp, IgorColors.trait, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Text(titre.uppercase(FR), style = txt.copy(fontSize = 11.5.sp, color = IgorColors.pale, letterSpacing = 0.4.sp, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
            droite?.let { Text(it, style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd)) }
        }
        content()
    }
}

@Composable
private fun PageLieu(p: PageMeteo.Prete, maintenant: Long, zone: ZoneId) {
    val m = p.m
    val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    val jour = m.jours.firstOrNull { it.date == auj }
    // En tête.
    Text(p.titre, style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 6.dp))
    // Sans le site : la dernière lecture gardée, dite d'une ligne discrète (le bandeau de l'application dit pourquoi).
    if (p.horsLigne) Text("Hors ligne · dernière lecture " + work.igor.telephone.coeur.Heures.court(p.lu, maintenant, zone).let { if (it.contains(":")) "à $it" else it },
        style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(deg(m.maintenant.temp), style = txt.copy(fontSize = 72.sp, fontWeight = FontWeight.Light, lineHeight = 72.sp))
            Text(listOfNotNull(Ciel.texte(m.maintenant.code, m.maintenant.jour), m.maintenant.ressentie?.let { "ressenti ${deg(it)}" },
                jour?.let { "${deg(it.max)} / ${deg(it.min)}" }).joinToString(" · "), style = txt.copy(fontSize = 14.sp, color = IgorColors.pale))
        }
        IconeCiel(Ciel.sorte(m.maintenant.code, m.maintenant.jour), 76.dp)
    }
    Row(Modifier.widthIn(max = READING).fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(IgorColors.carte)
        .border(1.dp, IgorColors.trait, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Eye(22.dp)
        Spacer(Modifier.width(10.dp))
        Text(PhraseMeteo.de(m, maintenant, zone), style = txt.copy(fontSize = 14.sp))
    }
    // Vigilance : absente quand tout est vert.
    m.vigilance?.takeIf { it.couleur != CouleurVigilance.VERTE }?.let { v ->
        val c = when (v.couleur) { CouleurVigilance.JAUNE -> IgorColors.ambre; CouleurVigilance.ORANGE -> IgorColors.orange; else -> IgorColors.rouge }
        val principal = v.risques.maxByOrNull { it.couleur.rang }
        Column(Modifier.widthIn(max = READING).fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(c.copy(alpha = 0.14f))
            .border(1.dp, c.copy(alpha = 0.55f), RoundedCornerShape(16.dp)).padding(12.dp)) {
            Text(listOfNotNull("Vigilance ${v.couleur.cle}", principal?.nom?.lowercase(FR)).joinToString(" · ") +
                (v.fin?.takeIf { it > maintenant }?.let { " jusqu'à " + quand(it, maintenant, zone) } ?: ""),
                style = txt.copy(fontSize = 15.sp, color = c, fontWeight = FontWeight.Medium))
            val autres = v.risques.filter { it != principal }
            if (autres.isNotEmpty()) Text("Aussi : " + autres.joinToString(", ") { "${it.nom.lowercase(FR)} (${it.couleur.cle})" }, style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 3.dp))
            Text(if (v.source == "ha") "Météo-France, par Home Assistant" else "Météo-France, département ${m.departement ?: "—"}", style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 4.dp))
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
        Section("Pluie, deux heures", dit) {
            Row(Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                m.pluie15.forEach { q ->
                    val h = (q.mm / 2.0).coerceIn(0.0, 1.0).toFloat()
                    Box(Modifier.weight(1f).fillMaxHeight(maxOf(h, 0.04f)).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(if (q.mm >= 0.1) IgorColors.cyan.copy(alpha = 0.85f) else IgorColors.trait))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                listOf("maint.", "+30", "+1 h", "+1 h 30", "+2 h").forEachIndexed { i, t ->
                    Text(t, style = txt.copy(fontSize = 10.5.sp, color = IgorColors.sourd), modifier = Modifier.weight(1f),
                        textAlign = when (i) { 0 -> TextAlign.Start; 4 -> TextAlign.End; else -> TextAlign.Center })
                }
            }
        }
    }
    // Heures.
    val heures = m.heures.filter { it.t > maintenant - 3_600_000L }
    if (heures.isNotEmpty()) Section("Prochaines heures") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            heures.forEach { h ->
                Column(Modifier.width(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${Instant.ofEpochMilli(h.t).atZone(zone).hour}h", style = txt.copy(fontSize = 11.sp, color = IgorColors.pale))
                    IconeCiel(Ciel.sorte(h.code, h.jour), 22.dp, Modifier.padding(vertical = 2.dp))
                    Text(deg(h.temp), style = txt.copy(fontSize = 14.sp))
                    Text(h.pluieProba?.takeIf { it >= 20 }?.let { "$it %" } ?: " ", style = txt.copy(fontSize = 10.5.sp, color = IgorColors.cyan))
                }
            }
        }
    }
    // 10 jours, sur une même échelle.
    if (m.jours.isNotEmpty()) Section("${m.jours.size} jours") {
        val bas = m.jours.mapNotNull { it.min }.minOrNull() ?: 0.0
        val haut = m.jours.mapNotNull { it.max }.maxOrNull() ?: 1.0
        val etendue = (haut - bas).takeIf { it > 0 } ?: 1.0
        m.jours.forEachIndexed { i, j ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(IgorColors.trait))
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(nomJour(j.date, auj), style = txt.copy(fontSize = 13.sp), modifier = Modifier.width(52.dp))
                IconeCiel(Ciel.sorte(j.code), 22.dp)
                Text(j.pluieProba?.takeIf { it >= 40 }?.let { "$it %" } ?: "", style = txt.copy(fontSize = 10.5.sp, color = IgorColors.cyan), modifier = Modifier.width(38.dp).padding(start = 4.dp))
                Text(deg(j.min), style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.width(30.dp), textAlign = TextAlign.End)
                Box(Modifier.weight(1f).padding(horizontal = 8.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(IgorColors.trait)) {
                    val de = (((j.min ?: bas) - bas) / etendue).toFloat()
                    val a = (((j.max ?: haut) - bas) / etendue).toFloat()
                    Row(Modifier.fillMaxSize()) {
                        if (de > 0f) Spacer(Modifier.weight(de))
                        Box(Modifier.weight(maxOf(a - de, 0.02f)).fillMaxHeight().clip(RoundedCornerShape(3.dp))
                            .background(Brush.horizontalGradient(listOf(IgorColors.cyan, IgorColors.ambre))))
                        if (a < 1f) Spacer(Modifier.weight(1f - a))
                    }
                }
                Text(deg(j.max), style = txt.copy(fontSize = 13.sp), modifier = Modifier.width(30.dp))
            }
        }
    }
    // Qualité de l'air.
    m.air?.let { air ->
        Section("Qualité de l'air", "indice ${air.indice} / 6") {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..6).forEach { n -> Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(if (n <= air.indice) couleurAir(air.indice) else IgorColors.trait)) }
            }
            val pourquoi = Ciel.aCauseDe(air.dominant)?.takeIf { air.indice >= 3 }?.let { ", à cause $it" } ?: ""
            Text(Ciel.air(air.indice) + pourquoi + if (air.indice >= 4) ". Limitez l'effort dehors." else " : rien à signaler.", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale))
        }
    }
    // Pollens : ceux à zéro repliés.
    m.pollens?.takeIf { it.isNotEmpty() }?.let { pollens ->
        Section("Pollens") {
            pollens.filter { it.niveau > 0 }.sortedByDescending { it.niveau }.forEach { p ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Ciel.pollen(p.nom), style = txt.copy(fontSize = 13.sp), modifier = Modifier.weight(1f))
                    Text(Ciel.niveauPollen(p.niveau), style = txt.copy(fontSize = 11.sp, color = IgorColors.pale), modifier = Modifier.padding(end = 8.dp))
                    (1..4).forEach { n -> Box(Modifier.padding(start = 3.dp).size(14.dp, 7.dp).clip(RoundedCornerShape(3.dp)).background(if (n <= p.niveau) IgorColors.ambre else IgorColors.trait)) }
                }
            }
            val zero = pollens.filter { it.niveau == 0 }.map { Ciel.pollen(it.nom) }
            if (zero.isNotEmpty()) Text(zero.joinToString(", ") + " : rien aujourd'hui", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 4.dp))
        }
    }
    // Le reste.
    val n = m.maintenant
    val minis = listOfNotNull(
        (n.uv ?: jour?.uvMax)?.let { Triple("UV", "${it.roundToInt()}", Ciel.uv(it)) },
        n.ventKmh?.let { Triple("Vent", "${it.roundToInt()} km/h", n.rafalesKmh?.let { r -> "rafales ${r.roundToInt()}" } ?: "") },
        n.humidite?.let { Triple("Humidité", "${it.roundToInt()} %", "") },
        n.pression?.let { Triple("Pression", "${it.roundToInt()} hPa", "") },
        jour?.takeIf { it.lever != null && it.coucher != null }?.let { Triple("Soleil", "${Ciel.horaire(it.lever!!, zone)} · ${Ciel.horaire(it.coucher!!, zone)}", "") },
        n.visibiliteM?.let { Triple("Visibilité", if (it >= 1000) "${(it / 1000).roundToInt()} km" else "${it.roundToInt()} m", "") },
    )
    if (minis.isNotEmpty()) Column(Modifier.widthIn(max = READING).fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        minis.chunked(2).forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                r.forEach { (t, v, d) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte2).border(1.dp, IgorColors.trait, RoundedCornerShape(14.dp)).padding(horizontal = 11.dp, vertical = 9.dp)) {
                        Text(t, style = txt.copy(fontSize = 11.sp, color = IgorColors.pale))
                        Text(v, style = txt.copy(fontSize = 19.sp))
                        if (d.isNotEmpty()) Text(d, style = txt.copy(fontSize = 11.sp, color = IgorColors.pale))
                    }
                }
                if (r.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    // Sources, toujours.
    val il = ((maintenant - p.lu) / 60_000).coerceAtLeast(0)
    Text((m.sources + listOfNotNull(m.vigilance?.let { if (it.source == "ha") "Vigilance : Météo-France par Home Assistant" else "Vigilance : Météo-France" }))
        .joinToString(" · ") + " · lu ${if (il < 1) "à l'instant" else "il y a $il min"}",
        style = txt.copy(fontSize = 10.5.sp, color = IgorColors.sourd, lineHeight = 15.sp), modifier = Modifier.padding(top = 12.dp))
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
