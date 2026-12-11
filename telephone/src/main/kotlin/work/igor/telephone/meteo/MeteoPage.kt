package work.igor.telephone.meteo

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.meteo.ClientMeteo
import work.igor.commun.meteo.LieuMeteo
import work.igor.commun.meteo.MeteoComplete
import work.igor.telephone.coeur.appelCoeur
import work.igor.telephone.coeur.enMots
import work.igor.telephone.coeur.passagere
import java.time.ZoneId

/**
 * L'écran Météo nourri par le site (ClientMeteo, porte signée). Ici part avec la position gardée (arrondie au centième,
 * moins de 6 h : DernierePosition) ; quand le site répond `procheMaison`, Maison et Ici ne font plus qu'une page,
 * « Vous êtes à la maison », qui montre la météo de la maison. [depart] : le lieu demandé (un widget, la carte du tableau).
 */
@Composable
fun MeteoPage(depart: String?, onRetour: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var lieux by remember { mutableStateOf<List<LieuMeteo>>(emptyList()) }
    var proche by remember { mutableStateOf(false) }
    var choisi by remember { mutableStateOf(depart?.takeIf { LieuMeteo.idValide(it) } ?: LieuMeteo.MAISON) }
    var pages by remember { mutableStateOf<Map<String, PageMeteo>>(emptyMap()) }
    var feuille by remember { mutableStateOf<FeuilleMeteo?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val onglets = OngletsMeteo.de(lieux, proche)
    val actuel = OngletsMeteo.choisi(choisi, onglets)

    fun titre(id: String, m: MeteoComplete) = when (id) {
        LieuMeteo.MAISON -> "Maison"
        LieuMeteo.ICI -> when {
            m.procheMaison -> "Ici · à la maison"
            m.lieu.nom != "Ici" -> "Ici · ${m.lieu.nom}"
            else -> "Ici"
        }
        else -> m.lieu.nom
    }

    suspend fun charge(id: String, force: Boolean = false) {
        if (!force && pages[id] is PageMeteo.Prete) return
        // Ici ne part jamais sans choix explicite : la première fois, la page demande l'accord.
        if (id == LieuMeteo.ICI && !ConsentementIci.permis(ctx)) { pages = pages + (id to PageMeteo.Accord); return }
        if (pages[id] !is PageMeteo.Prete) pages = pages + (id to PageMeteo.Chargement)
        val pos = if (id == LieuMeteo.ICI) DernierePosition.lis(ctx) else null
        if (id == LieuMeteo.ICI && pos == null) {
            pages = pages + (id to PageMeteo.Erreur("La position du téléphone est inconnue : autorisez la position pour Igor, ou choisissez un autre lieu."))
            return
        }
        appelCoeur(ctx) { c ->
            val (m, corps) = ClientMeteo(c.porte()).meteoEtCorps(id, pos?.lat, pos?.lon)
            // Gardée comme le fait le widget (même lieu, même clé) : la page s'en sert sans le site.
            GardeMeteo.garde(ctx, id, corps)
            m
        }.fold({ m ->
            if (id == LieuMeteo.ICI && m.procheMaison) {
                proche = true
                val maison = appelCoeur(ctx) { c -> ClientMeteo(c.porte()).meteo(LieuMeteo.MAISON, null, null) }.getOrNull() ?: m
                pages = pages + (LieuMeteo.ICI to PageMeteo.Prete(maison, "Vous êtes à la maison", System.currentTimeMillis()))
            } else {
                if (id == LieuMeteo.ICI) proche = false
                pages = pages + (id to PageMeteo.Prete(m, titre(id, m), System.currentTimeMillis()))
            }
        }, { x ->
            // Sans le site : la dernière lecture gardée de ce lieu, avec une ligne discrète, plutôt que « Réessayer ».
            val garde = if (x.passagere()) GardeMeteo.lis(ctx, id) else null
            pages = pages + (id to (garde?.let { (m, lu) -> PageMeteo.Prete(m, titre(id, m), lu, horsLigne = true) } ?: PageMeteo.Erreur(x.enMots())))
        })
    }

    fun relisLieux() = scope.launch { appelCoeur(ctx) { c -> ClientMeteo(c.porte()).lieux() }.onSuccess { lieux = it } }

    fun dit(t: String) { message = t; scope.launch { delay(3_000); if (message == t) message = null } }

    LaunchedEffect(Unit) {
        relisLieux()
        // Ici d'abord en arrière-plan : il dit si le téléphone est à la maison (une seule page alors).
        // Seulement avec l'accord déjà donné (ou la position du téléphone envoyée) : sinon Ici attend qu'on le touche.
        if (actuel != LieuMeteo.ICI && ConsentementIci.permis(ctx)) launch { charge(LieuMeteo.ICI) }
    }
    LaunchedEffect(actuel) { charge(actuel) }
    // La maison revenue (application sans la maison) : les lieux et la page montrée se relisent.
    LaunchedEffect(Unit) { work.igor.telephone.House.retours.collect { relisLieux(); charge(actuel, force = true) } }
    BackHandler { if (feuille != null) feuille = null else onRetour() }

    MeteoVue(
        EtatMeteoEcran(onglets, actuel, pages, feuille, message),
        ActionsMeteo(
            onRetour = onRetour,
            onOnglet = { choisi = it },
            onAjouter = { feuille = FeuilleMeteo.Recherche() },
            onRetirer = { feuille = FeuilleMeteo.Retirer(it) },
            onSaisie = { q -> (feuille as? FeuilleMeteo.Recherche)?.let { feuille = it.copy(q = q.take(80), erreur = null) } },
            onChercher = {
                val f = feuille as? FeuilleMeteo.Recherche
                if (f != null) {
                    feuille = f.copy(enCours = true, erreur = null)
                    scope.launch {
                        appelCoeur(ctx) { c -> ClientMeteo(c.porte()).cherche(f.q) }.fold(
                            { r -> feuille = f.copy(trouves = r, enCours = false, erreur = if (r.isEmpty()) "Rien trouvé." else null) },
                            { feuille = f.copy(enCours = false, erreur = it.enMots()) },
                        )
                    }
                }
            },
            onEpingler = { t ->
                scope.launch {
                    appelCoeur(ctx) { c -> ClientMeteo(c.porte()).ajoute(t.nom, t.lat, t.lon) }.fold({ id ->
                        feuille = null
                        appelCoeur(ctx) { c -> ClientMeteo(c.porte()).lieux() }.onSuccess { lieux = it }
                        choisi = id
                    }, { e -> (feuille as? FeuilleMeteo.Recherche)?.let { feuille = it.copy(erreur = e.enMots()) } })
                }
            },
            onConfirmeRetrait = { id ->
                feuille = null
                scope.launch {
                    appelCoeur(ctx) { c -> ClientMeteo(c.porte()).retire(id) }.fold({
                        lieux = lieux.filter { it.id != id }
                        pages = pages - id
                        if (choisi == id) choisi = LieuMeteo.MAISON
                    }, { dit(it.enMots()) })
                }
            },
            onFerme = { feuille = null },
            onRelire = { scope.launch { charge(actuel, force = true) } },
            onAccepter = { ConsentementIci.accepter(ctx); scope.launch { charge(LieuMeteo.ICI, force = true) } },
        ),
        System.currentTimeMillis(), ZoneId.systemDefault(),
    )
}

/**
 * La dernière lecture de la météo d'un lieu, gardée avec la position de la météo (préférences privées « igor-meteo »,
 * effacées à l'oubli de l'appairage par DernierePosition.oublie) : l'écran Météo la montre sans le site.
 */
internal object GardeMeteo {
    private fun p(ctx: android.content.Context) = ctx.applicationContext.getSharedPreferences("igor-meteo", android.content.Context.MODE_PRIVATE)

    fun garde(ctx: android.content.Context, lieu: String, corps: String) {
        if (work.igor.telephone.Store(ctx).saved == null) return
        p(ctx).edit().putString("m:$lieu", corps).putLong("lu:$lieu", System.currentTimeMillis()).apply()
    }

    fun lis(ctx: android.content.Context, lieu: String): Pair<MeteoComplete, Long>? {
        val m = p(ctx).getString("m:$lieu", null)?.let(work.igor.commun.meteo.LectureMeteo::lis) ?: return null
        return m to p(ctx).getLong("lu:$lieu", 0)
    }
}
