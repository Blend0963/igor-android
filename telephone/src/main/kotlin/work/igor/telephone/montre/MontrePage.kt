package work.igor.telephone.montre

import android.content.Context
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.SiteException
import work.igor.commun.montre.ClientMontre
import work.igor.commun.montre.Coloration
import work.igor.commun.montre.LecturesSite
import work.igor.commun.montre.ModeCouleur
import work.igor.commun.montre.ReglagesSite
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.montre.ligneGeoJson
import work.igor.commun.montre.trace
import work.igor.telephone.IgorColors
import work.igor.telephone.Site
import work.igor.telephone.coeur.PageCoeur
import work.igor.telephone.coeur.txt
import java.time.LocalDate
import java.time.ZoneId

enum class OngletMontre(val titre: String) { Sante("Santé"), Sport("Sport"), Montre("Montre") }

/** La barre du bas : Santé, Sport, Montre. */
@Composable
internal fun BarreMontre(actif: OngletMontre, onChoix: (OngletMontre) -> Unit) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(IgorColors.trait))
    Row(Modifier.fillMaxWidth().background(IgorColors.fond)) {
        OngletMontre.entries.forEach { o ->
            Text(o.titre, style = txt.copy(fontSize = 14.sp, color = if (o == actif) IgorColors.texte else IgorColors.sourd, fontWeight = if (o == actif) FontWeight.Medium else FontWeight.Normal),
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f).clickable(role = Role.Tab) { onChoix(o) }.padding(vertical = 14.dp))
        }
    }
}

/** Les pages de la montre, écran vivant : le cache d'abord, puis le site ; le direct seulement page Santé ouverte. */
@Composable
fun MontrePage(onRetour: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    remember { Montre.branche(ctx); 0 }
    val etat by Montre.etat.collectAsState()
    val pouls by Montre.pouls.collectAsState()
    // Pas de montre appairée et rien de gardé (Connect à installer ou à appairer) : l'onglet Montre, qui dit quoi faire.
    var onglet by rememberSaveable { mutableStateOf(if (Montre.etat.value.nom == null && (Montre.installee(ctx) || !montreVisible(ctx))) OngletMontre.Montre else OngletMontre.Sante) }
    var ongletSante by rememberSaveable { mutableStateOf(OngletSante.Aujourdhui) }
    var coeur by rememberSaveable { mutableStateOf(false) }
    var seanceOuverte by rememberSaveable { mutableStateOf<String?>(null) }
    var courbes by rememberSaveable { mutableStateOf(false) }
    var mode by rememberSaveable { mutableStateOf(ModeCouleur.Effort) }
    var sante by remember { mutableStateOf(DonneesSante()) }
    var sport by remember { mutableStateOf(DonneesSport()) }
    var site by remember { mutableStateOf<ReglagesSite?>(null) }
    var detail by remember { mutableStateOf<SeanceDetail?>(null) }
    var detailProbleme by remember { mutableStateOf<String?>(null) }
    var reglages by remember { mutableStateOf(Montre.reglages(ctx)) }
    val cache = remember { Montre.cache(ctx) }
    val carte = remember { carteExplorer() ?: carteDessinee }

    LaunchedEffect(Unit) {
        // Le cache d'abord (sans réseau), puis le site.
        withContext(Dispatchers.IO) {
            val r = cache.lit("resume")?.let(LecturesSite::resume)
            val l = cache.lit("seances")?.let(LecturesSite::seances)
            site = cache.lit("reglages")?.let(LecturesSite::reglages)
            sante = sante.copy(resume = r, seuils = site?.seuils() ?: sante.seuils, zonesMax = site?.zonesMax)
            sport = sport.copy(liste = l)
        }
        val client = Site.client(ctx)?.porte()?.let(::ClientMontre)
        if (client == null) { sante = sante.copy(probleme = "Ce téléphone n'est pas appairé à Igor."); return@LaunchedEffect }
        val maintenant = System.currentTimeMillis()
        val auj = LocalDate.now(zone)
        try {
            val reg = client.reglages()
            site = reg; cache.garde("reglages", reg.json(), maintenant)
        } catch (_: Exception) { }
        try {
            val brut = Site.client(ctx)?.porte()?.appel("GET", "${ClientMontre.BASE}/resume?de=${auj.minusDays(29)}&a=$auj", null)
            val r = brut?.takeIf { it.status == 200 }?.body?.let { b -> LecturesSite.resume(b)?.also { cache.garde("resume", b, maintenant) } }
            if (brut != null && brut.status != 200) throw ClientMontre.refus(brut)
            sante = sante.copy(resume = r ?: sante.resume, probleme = null, seuils = site?.seuils() ?: sante.seuils, zonesMax = site?.zonesMax)
        } catch (e: Exception) {
            sante = sante.copy(probleme = probleme(e, sante.resume != null))
        }
        try {
            val brut = Site.client(ctx)?.porte()?.appel("GET", "${ClientMontre.BASE}/seances?n=30", null)
            val l = brut?.takeIf { it.status == 200 }?.body?.let { b -> LecturesSite.seances(b)?.also { cache.garde("seances", b, maintenant) } }
            if (brut != null && brut.status != 200) throw ClientMontre.refus(brut)
            sport = sport.copy(liste = l ?: sport.liste, probleme = null)
        } catch (e: Exception) {
            sport = sport.copy(probleme = probleme(e, sport.liste != null))
        }
        Montre.envoie()
    }
    LaunchedEffect(seanceOuverte) {
        val id = seanceOuverte?.takeIf { ClientMontre.ID.matches(it) } ?: run { detail = null; return@LaunchedEffect }
        val cle = "seance-$id"
        detail = withContext(Dispatchers.IO) { cache.lit(cle)?.let(LecturesSite::seance) }
        detailProbleme = null
        try {
            val brut = Site.client(ctx)?.porte()?.appel("GET", "${ClientMontre.BASE}/seance/$id", null) ?: return@LaunchedEffect
            if (brut.status != 200) throw ClientMontre.refus(brut)
            val d = LecturesSite.seance(brut.body) ?: throw SiteException(200, "La séance reçue est illisible.")
            detail = d
            cache.garde(cle, brut.body, d.seance.debut)
        } catch (e: Exception) {
            if (detail == null) detailProbleme = probleme(e, false)
        }
    }

    // Le pouls en direct : seulement l'onglet du jour ou le cœur ouverts (la batterie de la montre).
    val directVoulu = onglet == OngletMontre.Sante && (coeur || ongletSante == OngletSante.Aujourdhui) && etat.nom != null
    DisposableEffect(directVoulu) {
        if (directVoulu) Montre.direct(true)
        onDispose { if (directVoulu) Montre.direct(false) }
    }

    BackHandler {
        when {
            courbes -> courbes = false
            seanceOuverte != null -> seanceOuverte = null
            coeur -> coeur = false
            else -> onRetour()
        }
    }
    val maintenant = System.currentTimeMillis()
    val donneesSante = sante.copy(montre = etat, direct = pouls)
    PageCoeur {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                onglet == OngletMontre.Sante && coeur -> CoeurVue(donneesSante) { coeur = false }
                onglet == OngletMontre.Sante -> SanteVue(donneesSante, ongletSante, { ongletSante = it }, { coeur = true }, maintenant, zone)
                onglet == OngletMontre.Sport && seanceOuverte != null -> {
                    val d = detail
                    when {
                        d == null -> Column {
                            TitrePage("Séance", { seanceOuverte = null })
                            Text(detailProbleme ?: "Chargement…", style = txt.copy(fontSize = 15.sp, color = IgorColors.pale), modifier = Modifier.padding(18.dp))
                        }
                        courbes -> CourbesVue(d, site?.zonesMax, { courbes = false })
                        else -> SeanceVue(d, mode, { mode = it }, site?.zonesMax, maintenant, zone, { seanceOuverte = null }, { courbes = true }, carte,
                            onEffacer = {
                                val id = d.seance.id
                                scope.launch {
                                    val fait = runCatching { Site.client(ctx)?.porte()?.let(::ClientMontre)?.efface(id) != null }.getOrDefault(false)
                                    if (fait) {
                                        cache.efface("seance-$id")
                                        sport = sport.copy(liste = sport.liste?.let { l -> l.copy(seances = l.seances.filter { it.id != id }) })
                                        seanceOuverte = null
                                    } else detailProbleme = "L'effacement n'a pas pu se faire : le site ne répond pas."
                                }
                            })
                    }
                }
                onglet == OngletMontre.Sport -> SportVue(sport.copy(montre = etat), maintenant, zone) { seanceOuverte = it }
                else -> MontreReglagesVue(etat, reglages, site, maintenant, zone, ActionsMontre(
                    onReglages = { r -> reglages = r; Montre.reglages(ctx, r) },
                    onSite = { s ->
                        site = s
                        sante = sante.copy(seuils = s.seuils(), zonesMax = s.zonesMax)
                        scope.launch {
                            // Le site rend les réglages obtenus : ce sont eux qu'on garde.
                            val obtenus = runCatching { Site.client(ctx)?.porte()?.let(::ClientMontre)?.ecrisReglages(s) }.getOrNull()
                            if (obtenus != null) site = obtenus
                            cache.garde("reglages", (obtenus ?: s).json(), System.currentTimeMillis())
                        }
                    },
                    onAppairer = { Montre.appairer(ctx) },
                    onSynchroniser = { Montre.synchroniser() },
                    onInstaller = { Montre.installer(ctx) },
                    onOublier = { Montre.oublier(); sante = DonneesSante(); sport = DonneesSport() },
                    onEffacerTout = {
                        scope.launch {
                            val fait = runCatching { Site.client(ctx)?.porte()?.let(::ClientMontre)?.effaceTout() != null }.getOrDefault(false)
                            if (fait) { withContext(Dispatchers.IO) { cache.vide() }; sante = DonneesSante(); sport = DonneesSport() }
                        }
                    },
                ))
            }
        }
        BarreMontre(onglet) { onglet = it; coeur = false; courbes = false; seanceOuverte = null }
    }
}

private fun probleme(e: Exception, cache: Boolean): String {
    val raison = if (e is SiteException && e.status != 0) e.message ?: "Le site ne répond pas." else "Pas de réseau."
    return if (cache) "$raison Voici ce qui est gardé sur le téléphone." else raison
}

/** La montre est-elle déjà là : Igor Connect installée, ou des données gardées sur le téléphone (sinon, l'onglet Montre d'abord). */
fun montreVisible(ctx: Context): Boolean =
    Montre.installee(ctx) || Montre.aDesDonnees(ctx)

/**
 * La carte d'Explorer (Mapbox), quand le module `explorer` est dans l'application : on l'appelle par son nom
 * (`work.igor.explorer.SeanceCarte`), comme l'activité d'Explorer, sinon null (le tracé dessiné prend sa place).
 */
private fun carteExplorer(): CarteSeance? {
    val c = runCatching { Class.forName("work.igor.explorer.SeanceCarte") }.getOrNull() ?: return null
    val vue = runCatching { c.getMethod("vue", Context::class.java, String::class.java, String::class.java) }.getOrNull() ?: return null
    val colore = runCatching { c.getMethod("colore", View::class.java, String::class.java) }.getOrNull() ?: return null
    val pret = runCatching { c.getMethod("pret") }.getOrNull() ?: return null
    return carte@{ m, s, arrets ->
        // Sans jeton Mapbox en mémoire (Explorer pas encore ouvert) : le tracé dessiné par le téléphone.
        if (runCatching { pret.invoke(null) as Boolean }.getOrDefault(false) != true) { carteDessinee(m, s, arrets); return@carte }
        val expression = if (arrets.isEmpty()) "" else Coloration.expression(arrets)
        AndroidView(
            factory = { ctx -> runCatching { vue.invoke(null, ctx, ligneGeoJson(trace(s.flux)), expression) as View }.getOrElse { View(ctx) } },
            update = { v -> runCatching { colore.invoke(null, v, expression) } },
            modifier = m,
        )
    }
}
