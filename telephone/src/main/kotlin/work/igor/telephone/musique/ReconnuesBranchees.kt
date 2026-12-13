package work.igor.telephone.musique

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.SiteException
import work.igor.commun.entities
import work.igor.commun.musique.AppareilReconnu
import work.igor.commun.musique.ClientReconnues
import work.igor.commun.musique.Reconnue
import work.igor.commun.musique.VueReconnues
import work.igor.telephone.House
import work.igor.telephone.cards.LocalCardsShown
import work.igor.telephone.coeur.EntreeMenuIgor
import work.igor.telephone.coeur.MenuDeroulantIgor
import work.igor.telephone.coeur.appelCoeur
import work.igor.telephone.coeur.enMots
import work.igor.telephone.coeur.passagere
import java.time.ZoneId

/** L'heure du téléphone, relue chaque minute (« il y a 12 min » avance). */
@Composable
private fun maintenant(): Long {
    var t by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000L - System.currentTimeMillis() % 60_000L); t = System.currentTimeMillis() } }
    return t
}

/** Ouvre le morceau dans Deezer (l'application l'intercepte si elle est là, sinon le navigateur), d'un appui seulement. */
internal fun ouvreDeezer(ctx: Context, r: Reconnue) {
    val lien = VueReconnues.lienDeezer(r)
    if (!lien.startsWith("https://www.deezer.com/")) return
    runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lien)).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { ReconnuesTel.dit("Rien ne sait ouvrir Deezer ici.") }
}

/**
 * La carte « Reconnues » sous le lecteur, branchée : relue à l'ouverture de l'onglet (la page devient visible), à
 * l'événement `reconnues` et après une reconnaissance faite ici. Cachée si le site n'a pas la route ou refuse.
 */
@Composable
fun CarteReconnues(lecteur: String, onToutVoir: () -> Unit) {
    val ctx = LocalContext.current
    val visible = LocalCardsShown.current
    val e by ReconnuesTel.etat.collectAsState()
    val tick by ReconnuesTel.tick.collectAsState()
    val nouvelle by ReconnuesTel.nouvelle.collectAsState()
    val t = maintenant()
    LaunchedEffect(lecteur) { ReconnuesTel.lecteur = lecteur }
    LaunchedEffect(visible, tick) { if (visible) ReconnuesTel.rafraichis(ctx) else ReconnuesTel.charge(ctx) }
    if (e.indisponible) return
    val enAvant = nouvelle?.takeIf { t - it.second < ReconnuesTel.NOUVELLE_MS }?.first
    CarteReconnuesVue(
        e.liste?.let { e.visibles(it) }, t, ZoneId.systemDefault(), enAvant, e.horsLigne,
        onToutVoir = onToutVoir, onLigne = ReconnuesTel::ouvre, onDeezer = { ouvreDeezer(ctx, it) },
    )
}

/** La page « Tout voir » : la recherche et le filtre partent au site ; hors ligne, ils s'appliquent à la copie. */
@Composable
fun ReconnuesPage(onRetour: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val e by ReconnuesTel.etat.collectAsState()
    val tick by ReconnuesTel.tick.collectAsState()
    var recherche by remember { mutableStateOf<String?>(null) }
    var filtre by remember { mutableStateOf<AppareilReconnu?>(null) }
    var liste by remember { mutableStateOf<List<Reconnue>?>(null) }
    var suite by remember { mutableStateOf<Long?>(null) }
    var horsLigne by remember { mutableStateOf(false) }
    var probleme by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirme by remember { mutableStateOf(false) }
    var enSuite by remember { mutableStateOf(false) }
    val t = maintenant()
    val q = recherche.orEmpty()

    LaunchedEffect(q, filtre, tick) {
        if (q.isNotEmpty()) delay(300)
        ReconnuesTel.charge(ctx)
        appelCoeur(ctx) { ClientReconnues(it.porte()).liste(q = q, appareil = filtre) }.fold(
            { p -> liste = p.reconnues; suite = p.suite; horsLigne = false; probleme = null },
            { x ->
                if (x.passagere()) {
                    liste = VueReconnues.filtre(ReconnuesTel.etat.value.liste.orEmpty(), q, filtre); suite = null; horsLigne = true
                } else { probleme = x.enMots(); if (liste == null) liste = emptyList() }
            },
        )
    }

    fun chargeSuite() {
        val avant = suite ?: return
        if (enSuite) return
        enSuite = true
        val demande = q to filtre
        val deja = liste.orEmpty()
        scope.launch {
            val res = appelCoeur(ctx) { ClientReconnues(it.porte()).suivante(deja, avant = avant, q = demande.first, appareil = demande.second) }
            // La recherche ou le filtre a changé pendant la demande : cette page n'est plus la bonne.
            if (demande == (recherche.orEmpty() to filtre)) res.fold(
                { p -> liste = VueReconnues.ajoute(liste.orEmpty(), p.reconnues); suite = p.suite },
                { x -> probleme = x.enMots(); suite = null },
            )
            enSuite = false
        }
    }

    // Le retour ferme d'abord la confirmation, puis la recherche ; ensuite la page (MainActivity).
    BackHandler(enabled = confirme || recherche != null) { if (confirme) confirme = false else recherche = null }
    val vues = liste?.let { e.visibles(it) }
    Box(Modifier.fillMaxSize().background(work.igor.telephone.IgorColors.fond).statusBarsPadding().navigationBarsPadding()) {
        PageReconnuesVue(
            vues?.let { VueReconnues.jours(it, t, zone) }, zone,
            recherche, { recherche = it }, filtre, { filtre = it },
            horsLigne = horsLigne, probleme = probleme, suite = suite != null,
            onRetour = onRetour, onLigne = ReconnuesTel::ouvre, onSupprime = { ReconnuesTel.supprime(ctx, it) }, onSuite = ::chargeSuite,
            onMenu = { menu = true },
            menu = {
                MenuDeroulantIgor(menu, { menu = false }) {
                    EntreeMenuIgor("Gardées 2 ans, 2 000 au plus", null, actif = false) {}
                    EntreeMenuIgor("Tout effacer…", null, couleurTexte = work.igor.telephone.IgorColors.rouge) { menu = false; confirme = true }
                }
            },
        )
        Volet(confirme, { confirme = false }) {
            ConfirmeToutEffacer(if (suite == null && filtre == null && q.isEmpty()) vues?.size else null, { confirme = false }) {
                confirme = false
                scope.launch { if (ReconnuesTel.effaceTout(ctx)) { liste = emptyList(); suite = null } }
            }
        }
    }
}

/** Un volet du bas, sur un voile ; toucher le voile le ferme. */
@Composable
private fun BoxScope.Volet(ouvert: Boolean, onFerme: () -> Unit, contenu: @Composable () -> Unit) {
    AnimatedVisibility(ouvert, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color(0x990C0B0A)).clickable(interactionSource = null, indication = null, onClick = onFerme))
    }
    AnimatedVisibility(ouvert, modifier = Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it }, exit = slideOutVertically { it }) {
        Box(Modifier.clickable(interactionSource = null, indication = null) {}) { contenu() }
    }
}

/**
 * Par-dessus le tableau et la page : la fiche d'un morceau, et le bandeau (« Morceau supprimé · Annuler », un mot).
 * Posé une fois par MainActivity, le téléphone seulement.
 */
@Composable
fun BoxScope.HoteReconnues() {
    val ctx = LocalContext.current
    val fiche by ReconnuesTel.fiche.collectAsState()
    val board by House.board.collectAsState()
    val autres by House.others.collectAsState()
    val etats by House.store.states.collectAsState()
    val bandeau by ReconnuesTel.bandeau.collectAsState()
    val t = maintenant()
    var montree by remember { mutableStateOf<Reconnue?>(null) }
    LaunchedEffect(fiche) { if (fiche != null) montree = fiche }
    BackHandler(enabled = fiche != null) { ReconnuesTel.ferme() }
    Volet(fiche != null, ReconnuesTel::ferme) {
        val r = montree ?: return@Volet
        // Seulement les lecteurs que l'application montre déjà (les vues du rôle) ; aucun : rien n'est proposé.
        val montres = (listOfNotNull(board) + autres.values).flatMap { it.entities() }
        val lecteurs = VueReconnues.lecteurs(montres, ReconnuesTel.lecteur) { etats[it]?.name }
        Box(Modifier.navigationBarsPadding()) {
            FicheReconnueVue(
                r, t, ZoneId.systemDefault(), lecteurs,
                onDeezer = { ouvreDeezer(ctx, r) },
                onJouer = { l -> ReconnuesTel.ferme(); ReconnuesTel.joue(ctx, r, l) },
                onNote = { ReconnuesTel.ferme(); ReconnuesTel.ajouteALaNote(ctx, r) },
                onFavori = { ReconnuesTel.ferme(); ReconnuesTel.demandeAIgor(r, work.igor.commun.musique.DemandeReconnue.FAVORI) },
                onFile = { ReconnuesTel.ferme(); ReconnuesTel.demandeAIgor(r, work.igor.commun.musique.DemandeReconnue.FILE) },
                onSupprimer = { ReconnuesTel.supprime(ctx, r) },
            )
        }
    }
    val b = bandeau
    if (b != null && fiche == null) Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp)) {
        BandeauReconnues(b, ReconnuesTel::annule)
    }
}

