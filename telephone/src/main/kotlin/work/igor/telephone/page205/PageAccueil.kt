package work.igor.telephone.page205

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import work.igor.commun.Aim
import work.igor.commun.BankCard
import work.igor.commun.Chip
import work.igor.commun.EnergyCard
import work.igor.commun.EntityState
import work.igor.commun.HomeBlock
import work.igor.commun.ServiceCall
import work.igor.commun.View
import work.igor.commun.Welcome
import work.igor.commun.coeur.ClientAgenda
import work.igor.commun.coeur.ClientRappels
import work.igor.commun.coeur.EtatRappel
import work.igor.commun.dayLine
import work.igor.commun.ecran.RolePage
import work.igor.commun.energyDay
import work.igor.commun.energyNow
import work.igor.commun.explorer.BandeFavoris
import work.igor.commun.maquette.PageMaquette
import work.igor.commun.meteo.ClientMeteo
import work.igor.commun.meteo.LieuMeteo
import work.igor.commun.welcomeOf
import work.igor.telephone.Haptics
import work.igor.telephone.WidgetAgendaChoix
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.cards.SKY
import work.igor.telephone.cards.rememberRead
import work.igor.telephone.coeur.ChoixAgenda
import work.igor.telephone.coeur.appelCoeur
import work.igor.telephone.maison.CarteMaison
import work.igor.telephone.maison.MaisonTelephone
import work.igor.telephone.maquette.TrouMaquette
import work.igor.telephone.maquette.maquetteIci
import work.igor.telephone.meteo.PhraseMeteo
import work.igor.telephone.widgets.ProchesFavoris
import work.igor.theme.AppuiIgor
import work.igor.theme.verre

/*
 * L'accueil (croquis 205) : l'heure, le temps qu'il fait et la maquette ; puis tout éteindre, Explorer, Igor Sport, les prochains
 * passages, la journée et la maison. Une carte n'est là que si ses données existent. Gardé de l'accueil d'avant, à sa place la plus
 * discrète : « À regarder », le bonjour et la phrase de la maison, l'état de la maison, « à suivre », le mode invité et la sourdine.
 */

/** Une ligne d'« Aujourd'hui ». */
class LigneJour(val rappel: Boolean, val titre: String, val quand: String)

/** Ce que l'accueil lit hors du tableau ; donné tel quel dans une capture ([LocalAccueilLu]). */
class AccueilLu(val pluie: String? = null, val passages: BandeFavoris.Bande? = null, val jour: List<LigneJour> = emptyList())
internal val LocalAccueilLu = staticCompositionLocalOf<AccueilLu?> { null }

/** Les lectures de l'accueil, chacune à son rythme et par le client signé du site ; un refus ou une panne : rien, sans erreur. */
internal object LecturesAccueil {
    /** « pluie vers 23 h » : la première phrase de l'écran Météo, à la maison. */
    suspend fun pluie(ctx: Context): String? = appelCoeur(ctx, 12_000) { c -> ClientMeteo(c.porte()).meteo(LieuMeteo.MAISON, null, null) }.getOrNull()
        ?.let { m -> PhraseMeteo.de(m, System.currentTimeMillis(), ZoneId.systemDefault()).substringBefore(". ").removeSuffix(".").replaceFirstChar { it.lowercase() } }

    /** Les rendez-vous d'aujourd'hui qui ne sont pas finis, puis les rappels du jour ; chacun seulement pour qui y a droit. */
    suspend fun jour(ctx: Context, agenda: Boolean, rappels: Boolean): List<LigneJour> {
        val t = System.currentTimeMillis()
        val rdv = if (!agenda) emptyList() else appelCoeur(ctx, 12_000) { c ->
            val cl = ClientAgenda(c.porte())
            val zone = ClientAgenda.lisAgenda(cl.calendriersBruts()).fuseau?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
            val d = LocalDate.now(zone)
            val caches = ChoixAgenda.masques(ctx.getSharedPreferences("igor-agenda", Context.MODE_PRIVATE).getString("masques", null))
            WidgetAgendaChoix.duJour(cl.evenements(d, d.plusDays(1)), d, zone).filter { it.calendrier !in caches && (it.journee || it.fin > t) }
                .map { LigneJour(false, it.titre, if (it.journee) "toute la journée" else heure(it.debut, zone)) }
        }.getOrDefault(emptyList())
        val dits = if (!rappels) emptyList() else appelCoeur(ctx, 12_000) { c ->
            val zone = ZoneId.systemDefault(); val fin = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            ClientRappels(c.porte()).liste().filter { it.etat == EtatRappel.ACTIF && it.quand in t until fin }.sortedBy { it.quand }.map { LigneJour(true, it.texte, heure(it.quand, zone)) }
        }.getOrDefault(emptyList())
        return (rdv.take(3) + dits.take(2))
    }
    private fun heure(t: Long, z: ZoneId) = Instant.ofEpochMilli(t).atZone(z).let { "%02d:%02d".format(it.hour, it.minute) }
}

@Composable
internal fun PageAccueil(vue: View, env: CardEnv, visible: Boolean) {
    val ctx = LocalContext.current; val chemins = LocalChemins.current
    val temps = maintenant(env); val a = remember(temps) { temps.toLocalDateTime() }
    val w = remember(vue, env.states, env.watched, a) { welcomeOf(vue, env.states, env.watched, a) }
    val donne = LocalAccueilLu.current
    val agenda = chemins.va(RolePage.AGENDA)
    val pluie = if (donne != null) donne.pluie else tantQueVue<String?>(visible, null, 15 * 60_000L) { LecturesAccueil.pluie(ctx) }
    val passages = if (donne != null) donne.passages else tantQueVue<BandeFavoris.Bande?>(visible, null, 60_000L) { ProchesFavoris.bande(ctx) }
    val jour = if (donne != null) donne.jour else tantQueVue(visible, emptyList(), 5 * 60_000L) { LecturesAccueil.jour(ctx, agenda != null, chemins.sorties.rappels != null) }
    val maquette = maquetteIci(visible)
    val maison = if (LocalInspectionMode.current) null else MaisonTelephone.etat.collectAsState().value
    val prevenir = maison != null && (maison.invite || maison.sourdine != null)

    PageObjet(objet = {
        EnTete(a, w.weather?.let(env.states::get), pluie, env.onMeteo)
        if (maquette != null) TrouMaquette(maquette, PageMaquette.ACCUEIL, env, 500, visible, tuiles = tuilesDuTableau())
    }) {
        if (prevenir) CarteMaison()
        if (w.alerts.isNotEmpty()) Carte("À regarder") { w.alerts.forEachIndexed { i, t -> Ligne(Traits205.alerte, t, couleur = Tons.ambre, premiere = i == 0) } }
        Raccourcis(env, chemins.sorties)
        if (passages != null) Carte("Prochains passages", onClick = env.onExplorer) {
            passages.lignes.forEach { Passage(it) }
            passages.autre?.let { Text(it, style = mots(21, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (jour.isNotEmpty()) Carte("Aujourd'hui") {
            jour.forEachIndexed { i, l -> Ligne(if (l.rappel) Traits205.cloche else Traits205.agenda, l.titre, l.quand, couleur = if (l.rappel) Tons.ambre else Tons.bleu, premiere = i == 0, onClick = if (l.rappel) chemins.sorties.rappels else agenda) }
        }
        LaMaison(vue, w, env)
        // L'état de la maison : avec la maquette, seulement ce qu'elle ne montre pas déjà ; sans elle, tout.
        val places = maquette?.geometrie?.plan?.places.orEmpty()
        val puces = w.chips.filter { it.tile?.entity !in places && !(maquette != null && it.tile == null) }
        if (puces.isNotEmpty()) Carte("L'état de la maison") { Puces(puces, env) }
        val redessines = vue.cartes().filter { it is EnergyCard || it is BankCard }
        w.blocks.forEach { b ->
            when (b) {
                is HomeBlock.Agenda -> Carte(b.title ?: "À suivre") { b.lines.forEach { Text(it, style = mots(25, Tons.doux), modifier = Modifier.padding(vertical = 8.u)) } }
                is HomeBlock.Of -> if (redessines.none { it === b.card }) AutresCartes(View("", "", null, listOf(listOf(b.card))), redessines, env)
            }
        }
        if (!prevenir && !LocalInspectionMode.current) CarteMaison()
    }
}

/** L'heure en grand, la date ; à droite, le temps qu'il fait (touché : l'écran Météo). */
@Composable
private fun EnTete(a: LocalDateTime, ciel: EntityState?, pluie: String?, onMeteo: (() -> Unit)?) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Column {
        Text("%02d:%02d".format(a.hour, a.minute), style = chiffres(136, Tons.clair, serre = -.045f, ligne = 1f), maxLines = 1, softWrap = false, modifier = Modifier.offset(x = (-6).u).hauteurDeLettres(136.u))
        Text(dayLine(a).substringBefore(" ·"), style = mots(27, Tons.clair), modifier = Modifier.padding(top = 8.u), maxLines = 1)
    }
    if (ciel != null && ciel.state !in setOf("unavailable", "unknown")) {
        val t = ciel.attribut("temperature")?.toDoubleOrNull()?.takeIf { it.isFinite() }
        Column(Modifier.padding(top = 14.u).then(if (onMeteo != null) Modifier.clickable(role = Role.Button, onClick = onMeteo) else Modifier), horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.u)) {
                Picto(traitDuCiel(ciel.state), if (ciel.state == "sunny") Tons.ambre else Tons.bleu, 52.u)
                if (t != null) Text("${t.roundToInt()}°", style = chiffres(62, Tons.clair), maxLines = 1)
            }
            Text(pluie ?: SKY[ciel.state] ?: ciel.state, style = mots(22, Tons.pale), textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.u).widthIn(max = 250.u))
        }
    }
}

internal fun traitDuCiel(etat: String): Trait205 = when (etat) {
    "clear-night" -> Traits205.lune
    "sunny" -> Traits205.soleil
    "partlycloudy" -> Traits205.peu
    "fog" -> Traits205.brouillard
    "hail" -> Traits205.grele
    "lightning", "lightning-rainy" -> Traits205.orage
    "rainy", "pouring" -> Traits205.pluie
    "snowy", "snowy-rainy" -> Traits205.neige
    "windy", "windy-variant" -> Traits205.vent
    else -> Traits205.nuage
}

/** Tout éteindre (les lampes allumées que le tableau commande), Explorer, Igor Sport ; ce que cet appareil n'a pas ne se montre pas. */
@Composable
private fun Raccourcis(env: CardEnv, sorties: SortiesTelephone) {
    val lampes = env.watched.filter { it.startsWith("light.") }
    val allumees = lampes.filter { env.states[it]?.state == "on" }
    val tuiles = buildList<@Composable (Modifier) -> Unit> {
        if (lampes.isNotEmpty()) add { m ->
            Tuile(Traits205.marche, "Tout éteindre", when (allumees.size) { 0 -> "tout est éteint"; 1 -> "1 lampe"; else -> "${allumees.size} lampes" }, m, attente = allumees.any { it in env.pending }) {
                allumees.forEach { env.onCall(ServiceCall("light.turn_off", it, aim = Aim("off"))) }
            }
        }
        env.onExplorer?.let { f -> add { m -> Tuile(Traits205.boussole, "Explorer", "la carte", m, onClick = f) } }
        sorties.sport?.let { f -> add { m -> Tuile(Traits205.chrono, "Igor Sport", "l'autre appli", m, onClick = f) } }
    }
    if (tuiles.isNotEmpty()) Grille(3, tuiles)
}

@Composable
private fun Passage(l: BandeFavoris.LigneFavori) = Row(Modifier.fillMaxWidth().height(66.u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.u)) {
    fun couleur(s: String, sinon: Color) = runCatching { Color(android.graphics.Color.parseColor(s)) }.getOrDefault(sinon)
    Box(Modifier.widthIn(min = 48.u).height(42.u).clip(RoundedCornerShape(12.u)).background(couleur(l.pastille.couleur, Tons.bleu)).padding(horizontal = 10.u), contentAlignment = Alignment.Center) {
        Text(l.pastille.texte, style = chiffres(22, couleur(l.pastille.couleurTexte, Color.White)).copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
    }
    Text(l.favori.direction, style = mots(26, Tons.clair), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    // En temps réel : le chiffre du croquis ; à l'horaire : plus pâle.
    val encre = if (l.premier.direct) Tons.clair else Tons.pale
    val minutes = l.premier.texte.removeSuffix(" min")
    Row {
        Text(minutes, style = chiffres(32, encre), maxLines = 1, modifier = Modifier.alignByBaseline())
        if (minutes != l.premier.texte) Text(" min", style = mots(20, Tons.pale), modifier = Modifier.alignByBaseline())
    }
}

/** L'énergie, dedans, les comptes (le montant ne s'affiche pas ici : touchez pour voir), et la phrase de la maison. */
@Composable
private fun LaMaison(vue: View, w: Welcome, env: CardEnv) {
    val cartes = remember(vue) { vue.cartes() }
    val energie = cartes.filterIsInstance<EnergyCard>().firstOrNull(); val banque = cartes.filterIsInstance<BankCard>().firstOrNull()
    val lignes = buildList<@Composable (Boolean) -> Unit> {
        if (energie != null) add { p -> LigneEnergie(energie, env, p) }
        if (w.inside != null) add { p -> Ligne(Traits205.thermo, "Dedans", w.insideMore?.let { "$it d'humidité" }, w.inside, Tons.ambre, p) }
        banque?.links?.firstOrNull()?.let { l -> add { p -> Ligne(Traits205.depenses, "Mes comptes", "touchez pour voir", "›", Tons.vert, p, onClick = { env.onGo(l.go) }) } }
    }
    if (lignes.isEmpty() && w.sentence.isBlank()) return
    Carte("La maison") {
        lignes.forEachIndexed { i, l -> l(i == 0) }
        Text((w.greeting + " " + w.sentence).trim(), style = mots(21, Tons.pale, ligne = 1.35f), modifier = Modifier.padding(top = 10.u, bottom = 4.u))
    }
}

@Composable
private fun LigneEnergie(c: EnergyCard, env: CardEnv, premiere: Boolean) {
    val t = env.now(); val heures = t.hour + 1
    val stats = rememberRead("s:${c.entity}:hour:$heures", 300_000, env) { it.statistics(listOf(c.entity), "hour", heures)?.get(c.entity) }.value
    val jour = stats?.let { energyDay(it, env.states[c.entity]?.unit ?: "W", t.toInstant().toEpochMilli(), t.zone) }?.takeIf { j -> j.hours.any { it != null } }
    Ligne(Traits205.eclair, "En ce moment", jour?.total?.removePrefix("aujourd'hui ")?.let { "$it aujourd'hui" }, energyNow(c, env.states), Tons.sarcelle, premiere)
}

/** L'état de la maison en petites pilules : touchée, sa commande ; tenue, ses options (comme avant). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Puces(puces: List<Chip>, env: CardEnv) {
    val doigt = LocalView.current
    Pilules(Modifier.padding(vertical = 6.u)) {
        puces.forEach { c ->
            val t = c.tile; val allume = c.on && !c.gone
            Row(
                Modifier.heightIn(min = 60.u).then(if (allume) Modifier.choisi(30.u, Tons.ambre) else Modifier.verre(30.u)).alpha(if (c.gone) .45f else if (t?.entity in env.pending) .8f else 1f)
                    .semantics(mergeDescendants = true) { contentDescription = "${c.label}, ${c.value}" }
                    .then(if (t == null) Modifier else Modifier.combinedClickable(
                        interactionSource = null, indication = AppuiIgor.Muet, role = Role.Button, onClick = { env.onTap(t) }, hapticFeedbackEnabled = false, onLongClick = { Haptics.long(doigt); env.onLong(t) },
                    )).padding(horizontal = 24.u),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.u),
            ) {
                Text(c.label, style = mots(23, Tons.clair), maxLines = 1)
                Text(c.value, style = mots(23, if (allume) Tons.ambre else Tons.pale), maxLines = 1)
            }
        }
    }
}
