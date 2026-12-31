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
import androidx.compose.runtime.Stable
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
import work.igor.telephone.House
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.SiteException
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.ClientMontre
import work.igor.commun.montre.ClientSport
import work.igor.commun.montre.Sommeil
import work.igor.commun.montre.titre
import work.igor.telephone.Explorer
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

/**
 * Le carnet de la montre, partagé par les onglets Santé et Sport et la page Montre des options : le cache d'abord
 * (sans réseau), puis le site. Chargé une fois quand un onglet de la montre se montre ; [recharge] pour relire.
 */
@Stable
class CarnetMontre internal constructor(private val ctx: Context) {
    var sante by mutableStateOf(DonneesSante())
    var sport by mutableStateOf(DonneesSport())
    var site by mutableStateOf<ReglagesSite?>(null)
    var reglages by mutableStateOf(Montre.reglages(ctx))
    val cache = Montre.cache(ctx)
    private var charge = false

    /** Une seule lecture par vie de l'écran, même si les deux onglets la demandent. */
    suspend fun chargeUneFois() { if (!charge) { charge = true; recharge() } }

    suspend fun recharge() {
        val zone = ZoneId.systemDefault()
        withContext(Dispatchers.IO) {
            val r = cache.lit("resume")?.let(LecturesSite::resume)
            val l = cache.lit("seances")?.let(LecturesSite::seances)
            site = cache.lit("reglages")?.let(LecturesSite::reglages)
            sante = sante.copy(resume = r, seuils = site?.seuils() ?: sante.seuils, zonesMax = site?.zonesMax)
            sport = sport.copy(liste = l)
        }
        val client = Site.client(ctx)?.porte()?.let(::ClientMontre)
        if (client == null) { sante = sante.copy(probleme = "Ce téléphone n'est pas appairé à Igor."); return }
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
            val brut = Site.client(ctx)?.porte()?.appel("GET", "${ClientMontre.BASE}/seances?n=50", null)
            val l = brut?.takeIf { it.status == 200 }?.body?.let { b -> LecturesSite.seances(b)?.also { cache.garde("seances", b, maintenant) } }
            if (brut != null && brut.status != 200) throw ClientMontre.refus(brut)
            sport = sport.copy(liste = l ?: sport.liste, probleme = null)
        } catch (e: Exception) {
            sport = sport.copy(probleme = probleme(e, sport.liste != null))
        }
        // Le mot d'Igor du matin (croquis 145 B) ; un site d'avant ou une panne : pas de carte.
        try {
            sante = sante.copy(motMatin = Site.client(ctx)?.porte()?.let(::ClientSport)?.mot("matin"))
        } catch (_: Exception) { }
        // Les activités détectées seules par la montre (14 jours) : à part des séances ; un site d'avant n'en a pas.
        try {
            val det = client.detections(auj.minusDays(13), auj)
            sport = sport.copy(detections = det); sante = sante.copy(detections = det)
        } catch (_: Exception) { }
        Montre.envoie()
        PhotosMontre.envoie(ctx)
    }

    /** Les séances plus anciennes que la liste (la suite donnée par le site), ajoutées au bout ; rien sans réseau. */
    suspend fun plus() {
        val l = sport.liste ?: return
        val suite = l.suite ?: return
        val client = Site.client(ctx)?.porte()?.let(::ClientMontre) ?: return
        try {
            val r = client.seances(suite, 50)
            val deja = l.seances.map { it.id }.toSet()
            sport = sport.copy(liste = l.copy(seances = l.seances + r.seances.filter { it.id !in deja }, suite = r.suite), probleme = null)
        } catch (e: Exception) {
            sport = sport.copy(probleme = probleme(e, true))
        }
    }
}

/** Le carnet de la montre pour cet écran (branche aussi Igor Connect). */
@Composable
fun rememberCarnetMontre(): CarnetMontre {
    val ctx = LocalContext.current
    return remember { Montre.branche(ctx); CarnetMontre(ctx.applicationContext) }
}

/**
 * L'onglet Santé, page du tableau qu'on fait glisser comme les autres. [visible] : la page est celle qu'on regarde
 * (le direct ne tourne qu'alors, pour la batterie de la montre ; le retour ne ferme le cœur qu'alors).
 */
@Composable
fun SanteOnglet(c: CarnetMontre, visible: Boolean) {
    val zone = remember { ZoneId.systemDefault() }
    val etat by Montre.etat.collectAsState()
    val pouls by Montre.pouls.collectAsState()
    var ongletSante by rememberSaveable { mutableStateOf(OngletSante.Aujourdhui) }
    var coeur by rememberSaveable { mutableStateOf(false) }
    // Le sommeil (demande 8) : la nuit choisie (null : la dernière) et son détail ouvert.
    var nuitId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailNuit by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { c.chargeUneFois() }
    // Le pouls en direct : seulement l'onglet regardé, sur le jour ou le cœur ouvert.
    val directVoulu = visible && (coeur || ongletSante == OngletSante.Aujourdhui) && etat.nom != null
    DisposableEffect(directVoulu) {
        if (directVoulu) Montre.direct(true)
        onDispose { if (directVoulu) Montre.direct(false) }
    }
    BackHandler(enabled = visible && (coeur || detailNuit)) { if (coeur) coeur = false else detailNuit = false }
    // Le mot du matin lu à voix haute : seulement si la personne l'a allumé, une fois par jour, onglet regardé.
    val ctx = LocalContext.current
    val avecIgorSport = remember { work.igor.telephone.IgorSport.presente(ctx) }
    val portee = rememberCoroutineScope()
    val voix = remember { work.igor.telephone.VoixReponse(ctx.applicationContext, portee) }
    DisposableEffect(Unit) { onDispose { voix.ferme() } }
    LaunchedEffect(visible, c.sante.motMatin, c.site?.motMatinVoix) {
        val m = c.sante.motMatin
        val prefs = ctx.getSharedPreferences("igor_mot_matin", android.content.Context.MODE_PRIVATE)
        val auj = LocalDate.now(zone).toString()
        if (visible && work.igor.commun.montre.MotDuMatin.aDire(c.site?.motMatinVoix == true, m, prefs.getString("dit", null), auj)) {
            prefs.edit().putString("dit", auj).apply()
            voix.dit(work.igor.commun.coeur.LireAVoixHaute.morceaux(m!!.texte))
        }
    }
    val d = c.sante.copy(montre = etat, direct = pouls)
    val nuit = if (detailNuit) Sommeil.choisie(d.resume?.nuits.orEmpty(), nuitId) else null
    // Le téléphone (croquis 205) : la page du socle, et le cœur ou la nuit en entier par-dessus.
    if (work.igor.telephone.page205.dansLeSocle) {
        work.igor.telephone.page205.PageSante(d, ongletSante, work.igor.telephone.page205.GestesSante({ ongletSante = it }, { coeur = true }, { nuitId = it }, { detailNuit = true }), System.currentTimeMillis(), zone, nuitId)
        // Ce qui est ouvert est retenu ici : l'écran qui s'efface se redessine encore, quand [coeur] est déjà faux.
        val leCoeur = coeur
        if (leCoeur || nuit != null) work.igor.telephone.page205.ParDessus(plein = true) {
            work.igor.telephone.page205.EcranEntier {
                if (leCoeur || nuit == null) CoeurVue(d, enPlus = { work.igor.telephone.page205.CoeurEnPlus(d, System.currentTimeMillis()) }) { coeur = false }
                else NuitVue(nuit, d.resume?.jours.orEmpty().flatMap { it.points }, zone, { detailNuit = false })
            }
        }
        return
    }
    when {
        coeur -> CoeurVue(d) { coeur = false }
        nuit != null -> NuitVue(nuit, d.resume?.jours.orEmpty().flatMap { it.points }, zone, { detailNuit = false })
        else -> SanteVue(d, ongletSante, { ongletSante = it }, { coeur = true }, System.currentTimeMillis(), zone,
            nuitId = nuitId, onNuit = { nuitId = it }, onDetailNuit = { detailNuit = true },
            enTete = if (avecIgorSport) ({ CarteOuvrirIgorSport { work.igor.telephone.IgorSport.ouvre(ctx) } }) else null)
    }
}

/** L'onglet Sport : les séances ; une séance s'ouvre dans l'onglet même (le retour la referme). */
@Composable
fun SportOnglet(c: CarnetMontre, visible: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val etat by Montre.etat.collectAsState()
    var seanceOuverte by rememberSaveable { mutableStateOf<String?>(null) }
    var pageSport by rememberSaveable { mutableStateOf<PageSport?>(null) }
    var courbes by rememberSaveable { mutableStateOf(false) }
    var mode by rememberSaveable { mutableStateOf(ModeCouleur.Effort) }
    var detail by remember { mutableStateOf<SeanceDetail?>(null) }
    var detailProbleme by remember { mutableStateOf<String?>(null) }
    // Les demandes 9 et 10 : le filtre par catégorie, la page « Renommer » ; « voir sur la carte » (carte Sport, croquis 95).
    var filtre by rememberSaveable { mutableStateOf<Categorie?>(null) }
    var renommer by rememberSaveable { mutableStateOf(false) }
    var renommerProbleme by remember { mutableStateOf<String?>(null) }
    var envoi by remember { mutableStateOf(false) }
    var listeProbleme by remember { mutableStateOf<String?>(null) }
    val avecCarte = remember { work.igor.telephone.CarteSport.presente(ctx) }
    val avecIgorSport = remember { work.igor.telephone.IgorSport.presente(ctx) }
    val carte = remember { carteExplorer() ?: carteDessinee }
    LaunchedEffect(Unit) { c.chargeUneFois() }
    LaunchedEffect(seanceOuverte) {
        val id = seanceOuverte?.takeIf { ClientMontre.ID.matches(it) } ?: run { detail = null; return@LaunchedEffect }
        val cle = "seance-$id"
        detail = withContext(Dispatchers.IO) { c.cache.lit(cle)?.let(LecturesSite::seance) }
        detailProbleme = null
        try {
            val brut = Site.client(ctx)?.porte()?.appel("GET", "${ClientMontre.BASE}/seance/$id", null) ?: return@LaunchedEffect
            if (brut.status != 200) throw ClientMontre.refus(brut)
            val d = LecturesSite.seance(brut.body) ?: throw SiteException(200, "La séance reçue est illisible.")
            detail = d
            c.cache.garde(cle, brut.body, d.seance.debut)
        } catch (e: Exception) {
            if (detail == null) detailProbleme = probleme(e, false)
        }
    }
    BackHandler(enabled = visible && (pageSport != null || courbes || renommer || seanceOuverte != null)) {
        when { pageSport != null -> pageSport = null; courbes -> courbes = false; renommer -> renommer = false; else -> seanceOuverte = null }
    }
    /** Le détail d'une séance : celui ouvert, sinon le cache, sinon le site. */
    suspend fun detailDe(id: String): SeanceDetail? {
        detail?.takeIf { it.seance.id == id }?.let { return it }
        withContext(Dispatchers.IO) { c.cache.lit("seance-$id")?.let(LecturesSite::seance) }?.let { return it }
        val brut = runCatching { Site.client(ctx)?.porte()?.appel("GET", "${ClientMontre.BASE}/seance/$id", null) }.getOrNull() ?: return null
        if (brut.status != 200) return null
        return LecturesSite.seance(brut.body)?.also { c.cache.garde("seance-$id", brut.body, it.seance.debut) }
    }
    /** La séance sur la carte Sport (croquis 95) : Explorer ne reçoit plus de tracé de séance. */
    fun versCarte(id: String) {
        scope.launch {
            listeProbleme = null
            val d = ClientMontre.ID.matches(id).let { if (it) detailDe(id) else null }
            listeProbleme = when {
                d == null -> "La séance n'a pas pu être lue : le site ne répond pas."
                trace(d.seance.flux).size < 2 -> "Cette séance n'a pas de tracé GPS."
                work.igor.telephone.CarteSport.ouvre(ctx, d, c.site?.zonesMax) -> null
                else -> "La carte Sport n'est pas dans cette application."
            }
        }
    }
    val maintenant = System.currentTimeMillis()
    val ctxEnvoi = androidx.compose.ui.platform.LocalContext.current
    val envoyerGpx: (() -> Unit)? = if (etat.installee) {
        { runCatching { ctxEnvoi.startActivity(android.content.Intent(ctxEnvoi, EnvoiParcoursActivity::class.java)) } }
    } else null
    pageSport?.let { p -> return Column { PageIgorSport(p) { pageSport = null } } }
    if (seanceOuverte == null) return Column {
        if (avecIgorSport) CarteOuvrirIgorSport { work.igor.telephone.IgorSport.ouvre(ctx) }
        listeProbleme?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.ambre), modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) }
        SportVue(c.sport.copy(montre = etat), maintenant, zone, filtre, { filtre = it }, if (avecCarte) ::versCarte else null, envoyerGpx,
            onPlus = { scope.launch { c.plus() } }, onIgorSport = { pageSport = it }) { seanceOuverte = it }
    }
    val d = detail
    when {
        d == null -> Column {
            TitrePage("Séance", { seanceOuverte = null })
            Text(detailProbleme ?: "Chargement…", style = txt.copy(fontSize = 15.sp, color = IgorColors.pale), modifier = Modifier.padding(18.dp))
        }
        courbes -> CourbesVue(d, c.site?.zonesMax, { courbes = false })
        renommer -> RenommerVue(d.resume, { nom, cat ->
            val id = d.seance.id
            envoi = true; renommerProbleme = null
            scope.launch {
                val obtenu = runCatching { Site.client(ctx)?.porte()?.let(::ClientMontre)?.renomme(id, nom, cat) }.getOrNull()
                envoi = false
                if (obtenu == null) { renommerProbleme = "Le nom n'a pas pu être gardé : le site ne répond pas."; return@launch }
                val (n, k) = obtenu
                // La liste, la séance ouverte et le cache suivent ce que le site a gardé.
                c.sport = c.sport.copy(liste = c.sport.liste?.let { l -> l.copy(seances = l.seances.map { if (it.id == id) it.copy(nom = n, categorie = k) else it }) })
                detail = d.copy(resume = d.resume.copy(nom = n, categorie = k))
                withContext(Dispatchers.IO) { c.cache.efface("seance-$id") }
                renommer = false
            }
        }, { renommer = false }, renommerProbleme, envoi)
        else -> SeanceVue(d, mode, { mode = it }, c.site?.zonesMax, maintenant, zone, { seanceOuverte = null }, { courbes = true }, carte,
            onRenommer = { renommerProbleme = null; renommer = true },
            onCarte = if (avecCarte) ({ versCarte(d.seance.id) }) else null,
            photos = { TuilePhotosSeance(d.seance.id, d.seance.debut, d.seance.dureeS) },
            onEffacer = {
                val id = d.seance.id
                scope.launch {
                    val fait = runCatching { Site.client(ctx)?.porte()?.let(::ClientMontre)?.efface(id) != null }.getOrDefault(false)
                    if (fait) {
                        c.cache.efface("seance-$id")
                        PhotosMontre.oublieSeance(ctx, id)
                        c.sport = c.sport.copy(liste = c.sport.liste?.let { l -> l.copy(seances = l.seances.filter { it.id != id }) })
                        seanceOuverte = null
                    } else detailProbleme = "L'effacement n'a pas pu se faire : le site ne répond pas."
                }
            })
    }
}

/**
 * La montre dans les options d'Igor : installer et appairer Igor Connect, synchroniser, les réglages (seuils, zones,
 * objectifs, notifications), « Tout effacer » et « Oublier la montre ». Une page à part, avec son retour.
 */
@Composable
fun MontrePage(onRetour: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val c = rememberCarnetMontre()
    val etat by Montre.etat.collectAsState()
    LaunchedEffect(Unit) { c.chargeUneFois() }
    // Les tuiles du tableau du téléphone qu'on peut mettre au poignet (lues une fois, quand le réglage est allumé).
    var tuilesMaison by remember { mutableStateOf<List<TuileChoix>>(emptyList()) }
    LaunchedEffect(c.reglages.maisonPoignet) {
        if (c.reglages.maisonPoignet && tuilesMaison.isEmpty())
            tuilesMaison = withContext(Dispatchers.IO) { MaisonMontre.choisissables(ctx) }.map { TuileChoix(it.entity!!, it.name ?: House.store.states.value[it.entity]?.name ?: it.entity!!) }
    }
    var diagnosticOuvert by remember { mutableStateOf(false) }
    val diagnostic by Montre.diagnostic.collectAsState()
    var fonctionsOuvert by remember { mutableStateOf(false) }
    BackHandler { if (fonctionsOuvert) fonctionsOuvert = false else if (diagnosticOuvert) diagnosticOuvert = false else onRetour() }
    PageCoeur {
        if (fonctionsOuvert) Box(Modifier.weight(1f).fillMaxWidth()) {
            FonctionsMontrePage(etat, diagnostic?.capacites) { fonctionsOuvert = false }
        } else if (diagnosticOuvert) Box(Modifier.weight(1f).fillMaxWidth()) {
            DiagnosticMontreVue(diagnostic, etat, { texte ->
                val presse = ctx.getSystemService(android.content.ClipboardManager::class.java)
                val copie = runCatching { presse?.setPrimaryClip(android.content.ClipData.newPlainText("Diagnostic de la montre", texte)) }.isSuccess
                // Android 13 et plus montre lui-même que c'est copié.
                if (copie && android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(ctx, "Diagnostic copié", android.widget.Toast.LENGTH_SHORT).show()
            }, { diagnosticOuvert = false }, economie = !BatterieIgor.exemptee(ctx), onExempter = { BatterieIgor.demander(ctx) })
        } else Box(Modifier.weight(1f).fillMaxWidth()) {
            MontreReglagesVue(etat, c.reglages, c.site, System.currentTimeMillis(), zone, ActionsMontre(
                onReglages = { r -> c.reglages = r; Montre.reglages(ctx, r) },
                onSite = { s ->
                    c.site = s
                    c.sante = c.sante.copy(seuils = s.seuils(), zonesMax = s.zonesMax)
                    scope.launch {
                        // Le site rend les réglages obtenus : ce sont eux qu'on garde.
                        val obtenus = runCatching { Site.client(ctx)?.porte()?.let(::ClientMontre)?.ecrisReglages(s) }.getOrNull()
                        if (obtenus != null) c.site = obtenus
                        c.cache.garde("reglages", (obtenus ?: s).json(), System.currentTimeMillis())
                    }
                },
                onAppairer = { Montre.appairer(ctx) },
                onSynchroniser = { Montre.synchroniser() },
                onInstaller = { Montre.installer(ctx) },
                onOublier = { Montre.oublier(); c.sante = DonneesSante(); c.sport = DonneesSport() },
                onEffacerTout = {
                    scope.launch {
                        ImportMontre.annuleEtAttends() // avant d'effacer : un import en cours renverrait l'historique
                        val fait = runCatching { Site.client(ctx)?.porte()?.let(::ClientMontre)?.effaceTout() != null }.getOrDefault(false)
                        if (fait) { withContext(Dispatchers.IO) { c.cache.vide(); ImportMontre.oublie(ctx); PhotosMontre.oublie(ctx) }; c.sante = DonneesSante(); c.sport = DonneesSport() }
                    }
                },
                onImporter = { runCatching { ctx.startActivity(android.content.Intent(ctx, ImportGadgetbridgeActivity::class.java)) } },
                onToutRenvoyer = {
                    ImportMontre.toutRenvoyer(ctx.applicationContext.filesDir)
                    runCatching { ctx.startActivity(android.content.Intent(ctx, ImportGadgetbridgeActivity::class.java)) }
                },
                onDiagnostic = { diagnosticOuvert = true },
                onFonctions = { fonctionsOuvert = true },
                onAgps = { runCatching { ctx.startActivity(android.content.Intent(ctx, AgpsActivity::class.java)) } },
            ), onRetour, tuilesMaison)
        }
    }
}

private fun probleme(e: Exception, cache: Boolean): String {
    val raison = if (e is SiteException && e.status != 0) e.message ?: "Le site ne répond pas." else "Pas de réseau."
    return if (cache) "$raison Voici ce qui est gardé sur le téléphone." else raison
}

/**
 * La carte d'Explorer (Mapbox), quand le module `explorer` est dans l'application : on l'appelle par son nom
 * (`work.igor.explorer.SeanceCarte`), comme l'activité d'Explorer, sinon null (le tracé dessiné prend sa place).
 */
private fun carteExplorer(): CarteSeance? {
    val c = runCatching { Class.forName("work.igor.explorer.SeanceCarte") }.getOrNull() ?: return null
    val vue = runCatching { c.getMethod("vue", Context::class.java, String::class.java, String::class.java) }.getOrNull() ?: return null
    val colore = runCatching { c.getMethod("colore", View::class.java, String::class.java) }.getOrNull() ?: return null
    val pret = runCatching { c.getMethod("pret") }.getOrNull() ?: return null
    val prepare = runCatching { c.getMethod("prepare", String::class.java) }.getOrNull()
    fun estPret() = runCatching { pret.invoke(null) as Boolean }.getOrDefault(false)
    return carte@{ m, s, arrets ->
        // Sans jeton Mapbox en mémoire (Explorer pas encore ouvert dans ce processus) : le jeton public est demandé au
        // site, comme Explorer le fait (gardé en mémoire seulement) ; en attendant, ou sans réponse, le tracé dessiné.
        var prete by remember { mutableStateOf(estPret()) }
        if (!prete) {
            LaunchedEffect(Unit) {
                val jeton = runCatching { work.igor.commun.SourceCarte.demande?.invoke()?.jeton }.getOrNull()
                if (jeton != null && prepare != null) runCatching { prepare.invoke(null, jeton) }
                prete = estPret()
            }
            carteDessinee(m, s, arrets)
            return@carte
        }
        val expression = if (arrets.isEmpty()) "" else Coloration.expression(arrets)
        AndroidView(
            factory = { ctx -> runCatching { vue.invoke(null, ctx, ligneGeoJson(trace(s.flux)), expression) as View }.getOrElse { View(ctx) } },
            update = { v -> runCatching { colore.invoke(null, v, expression) } },
            modifier = m,
        )
    }
}


/** Croquis 149 : le sport a son application ; l'entrée y mène, en haut de Santé (demande du 20 décembre 2026). */
@Composable
private fun CarteOuvrirIgorSport(ouvre: () -> Unit) {
    val feu = androidx.compose.ui.graphics.Color(0xFFFF5A1F)
    val or = androidx.compose.ui.graphics.Color(0xFFFFC83D)
    val nuit = androidx.compose.ui.graphics.Color(0xFF0B1020)
    Row(
        Modifier.padding(horizontal = 18.dp, vertical = 8.dp).fillMaxWidth()
            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(feu, or)), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClickLabel = "Ouvrir Igor Sport", onClick = ouvre)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("IGOR SPORT", style = txt.copy(fontFamily = BarlowSport, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = nuit))
            Text("Séances, carte, casier et collection", style = txt.copy(fontSize = 13.sp, color = nuit))
        }
        Text("Ouvrir ↗", style = txt.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = nuit))
    }
}
