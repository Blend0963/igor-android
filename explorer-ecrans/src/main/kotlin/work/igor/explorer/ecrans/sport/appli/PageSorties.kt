package work.igor.explorer.ecrans.sport.appli

import work.igor.theme.ListeSansCouper
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import work.igor.commun.explorer.MagasinTexte
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.SeanceResume
import work.igor.commun.sorties.Allure
import work.igor.commun.sorties.ClientSorties
import work.igor.commun.sorties.DureeSortie
import work.igor.commun.sorties.Filtres
import work.igor.commun.sorties.LongueurSortie
import work.igor.commun.sorties.TriSorties
import work.igor.commun.sorties.TypeRando
import work.igor.commun.sorties.dureeSortie
import work.igor.commun.sorties.type
import work.igor.commun.sorties.typeEnClair
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.MarqueBalise
import work.igor.commun.explorer.StationSki
import work.igor.commun.explorer.StationsSki
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.choixDeSortie
import work.igor.explorer.ecrans.ui.Croix
import work.igor.explorer.ecrans.ui.FOND_FEUILLE
import work.igor.explorer.ecrans.ui.Feuille
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import work.igor.commun.sorties.LieuSortie
import work.igor.commun.sorties.LieuxRecents
import work.igor.commun.sorties.ListeSorties
import work.igor.commun.sorties.Sortie
import work.igor.commun.sorties.SportSortie
import work.igor.commun.sport.LigneSeance
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.sport.*
import androidx.compose.ui.unit.em
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable

/*
 * Les Sorties dans Igor Sport (croquis 145 D, rangées dans l'application Igor Sport par le croquis 149) : chercher un
 * lieu (ou autour de soi), choisir un sport, trier et filtrer (croquis 189). Une sortie touchée s'ouvre directement sur la
 * carte, zoomée sur son tracé, avec sa feuille (demande du 23 décembre) ; la fermer ramène à la liste, à la même place.
 */

/** L'état des Sorties : le lieu, le sport, le tri et les filtres, la liste et la place où l'on en était. */
class EtatSorties {
    val texte = MutableStateFlow("")
    val lieu = MutableStateFlow<LieuSortie?>(null)
    /** Plusieurs lieux portent ce nom : la liste à choisir (jamais le premier pris en silence). */
    val choix = MutableStateFlow<List<LieuSortie>>(emptyList())
    val recents = MutableStateFlow<List<LieuSortie>>(emptyList())
    val sport = MutableStateFlow(SportSortie.RANDONNEE)
    val filtres = MutableStateFlow(Filtres())
    val liste = MutableStateFlow<ListeSorties?>(null)
    val enCours = MutableStateFlow(false)
    val avis = MutableStateFlow<String?>(null)
    /** « Trier et filtrer » est ouvert. */
    val reglages = MutableStateFlow(false)
    /** Les stations de ski (« Ski en station ») : la plus grande d'abord, au lieu de la plus proche ; celles qui ont du fond. */
    val grandes = MutableStateFlow(false)
    val fond = MutableStateFlow(false)
    /** La place dans la liste : elle survit au passage par la carte. */
    val defile = LazyListState()
    /** L'allure (min/km) envoyée à igor-geo : vos séances, sinon null (l'allure par défaut). */
    val allure = MutableStateFlow<Double?>(null)
}

/** Ce qui cherche (igor-geo par le cœur) ; [client] null : pas appairé, l'avis le dit. */
class MoteurSorties(
    private val etat: EtatSorties, private val client: ClientSorties?, private val seances: () -> List<SeanceResume>?,
    private val memoire: MagasinTexte?, private val ici: () -> PointGeo?,
    private val attenteMs: Long = REESSAI_MS,
) {
    private suspend fun <T> ou(f: suspend () -> T): T? = try { f() } catch (x: CancellationException) { throw x } catch (_: Exception) { null }

    /**
     * Le numéro de la dernière demande : une réponse qui arrive après une demande plus récente est jetée. Sans cela, changer
     * de sport pendant une lecture lente rendait l'ancienne liste par-dessus la nouvelle : le bouton semblait sans effet.
     */
    private var rang = 0

    fun init() { memoire?.lis()?.let { etat.recents.value = LieuxRecents.lis(it) } }

    /** Le lieu tapé : un seul trouvé, il est pris ; plusieurs, la liste s'affiche ; aucun, l'avis le dit. */
    suspend fun cherche() {
        val c = client ?: run { etat.avis.value = PAS_APPAIRE; return }
        val n = ++rang
        etat.enCours.value = true; etat.avis.value = null
        val l = ou { c.lieux(etat.texte.value) }
        if (n != rang) return
        etat.enCours.value = false
        when {
            l == null -> etat.avis.value = "La recherche de lieux ne répond pas."
            l.isEmpty() -> etat.avis.value = "Aucun lieu de ce nom."
            l.size == 1 -> choisis(l[0])
            else -> { etat.choix.value = l; etat.avis.value = null }
        }
    }

    suspend fun autourDeMoi() {
        val p = ici() ?: run { etat.avis.value = "Votre position n'est pas encore connue."; return }
        choisis(LieuSortie(AUTOUR, "", p.lat, p.lon), garder = false)
    }

    suspend fun choisis(l: LieuSortie, garder: Boolean = true) {
        etat.lieu.value = l; etat.choix.value = emptyList(); etat.texte.value = if (l.nom == AUTOUR) "" else l.nom
        if (garder) { etat.recents.value = LieuxRecents.ajoute(etat.recents.value, l); memoire?.ecris(LieuxRecents.ecris(etat.recents.value)) }
        charge()
    }

    suspend fun sport(s: SportSortie) {
        etat.sport.value = s
        // Le type de randonnée n'a de sens qu'à pied.
        if (!aDesTypes(s)) etat.filtres.value = etat.filtres.value.copy(type = null)
        charge()
    }

    /** Le tri et les filtres sont pour la liste déjà lue ; seul un autre rayon la redemande. */
    suspend fun filtre(f: Filtres) {
        val avant = etat.filtres.value
        etat.filtres.value = f
        etat.defile.requestScrollToItem(0)
        if (f.rayonKm != avant.rayonKm) charge()
    }

    suspend fun charge() {
        val l = etat.lieu.value ?: return
        etat.defile.requestScrollToItem(0)
        // Les stations de ski sont déjà sur le téléphone : rien à demander, et une lecture en cours ne compte plus.
        if (etat.sport.value == SportSortie.SKI_STATION) { rang++; etat.liste.value = null; etat.avis.value = null; etat.enCours.value = false; return }
        val c = client ?: run { etat.avis.value = PAS_APPAIRE; return }
        val sport = etat.sport.value
        val allure = seances()?.let { Allure.mediane(it, sport.cle) }
        etat.allure.value = allure
        // Tout de suite à l'écran : l'ancienne liste s'en va, « Recherche… » la remplace.
        val n = ++rang
        etat.liste.value = null; etat.avis.value = null; etat.enCours.value = true
        // igor-geo lit Overpass, qui peut dépasser le délai du site ; il finit et garde la réponse : on redemande.
        var r: ListeSorties? = null
        var raison = ""
        for (essai in 0..REESSAIS) {
            if (essai > 0) { etat.avis.value = CHERCHE_ENCORE; delay(attenteMs); if (n != rang) return }
            try { r = c.sorties(l.lat, l.lon, sport.cle, allure, etat.filtres.value.rayonKm); break } catch (x: CancellationException) { throw x } catch (x: Exception) {
                raison = work.igor.commun.explorer.RaisonGeo.de(x)
                // Un refus durable (appairage, rôle, adresse) ne changera pas en redemandant.
                if (x is work.igor.commun.SiteException && x.status in 400..499 && x.status != 429) break
            }
            if (n != rang) return
        }
        if (n != rang) return
        etat.enCours.value = false
        if (r == null) etat.avis.value = "Les sentiers ne répondent pas : $raison"
        else { etat.liste.value = r; etat.avis.value = null }
    }

    companion object {
        fun aDesTypes(s: SportSortie) = s == SportSortie.RANDONNEE || s == SportSortie.TREKKING || s == SportSortie.TRAIL
        const val AUTOUR = "Autour de moi"
        const val PAS_APPAIRE = "Ouvrez d'abord Igor pour appairer ce téléphone."
        /** Combien de fois redemander après un échec, et après combien (comme les départs de la carte Sport). */
        const val REESSAIS = 2
        const val REESSAI_MS = 15_000L
        const val CHERCHE_ENCORE = "Igor cherche encore les sentiers…"
    }
}

/** La page Sorties, ouverte depuis l'accueil d'Igor Sport ; [onFerme] revient à l'accueil. */
@Composable
fun PageSorties(appli: EtatAppliSport, ctx: ContexteExplorer, explorer: ExplorerEtat, onFerme: () -> Unit) {
    val etat = appli.sortiesEtat
    val apercu = LocalInspectionMode.current
    val android = LocalContext.current
    val memoire = remember(apercu) {
        if (apercu) null else object : MagasinTexte {
            private val p = android.applicationContext.getSharedPreferences("igor-sport-sorties", 0)
            override fun lis(): String? = p.getString("recents", null)
            override fun ecris(texte: String) { p.edit().putString("recents", texte).apply() }
        }
    }
    val moteur = remember(etat, ctx) { MoteurSorties(etat, ctx.igor?.appliSport?.sorties, { appli.seances.value }, memoire, { explorer.carte.position.value?.point }) }
    LaunchedEffect(moteur) { moteur.init() }
    val reglages by etat.reglages.collectAsState()
    BackHandler { if (etat.reglages.value) etat.reglages.value = false else onFerme() }
    fun carte(id: String) { appli.sortieVue.value = id; appli.onglet.value = work.igor.commun.sport.OngletSport.CARTE }
    val portee = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        ListeSortiesVue(etat, moteur, explorer,
            onSortie = { o ->
                val c = choixDeSortie(o, etat.sport.value)
                explorer.sport.allure.value = etat.allure.value
                explorer.sport.montre(c); carte(c.id)
            },
            onStation = { st -> explorer.sport.filtre(FamilleSport.SKI); explorer.sport.ferme(); explorer.sport.ski.choisis(st); carte(st.id) })
        val reduit = work.igor.theme.animationsReduites()
        val ms = work.igor.commun.theme.Mouvement.duree(work.igor.commun.theme.Mouvement.FEUILLE_MS, reduit)
        AnimatedVisibility(reglages, enter = fadeIn(tween(ms)), exit = fadeOut(tween(ms))) {
            Box(Modifier.fillMaxSize().background(Color(0xAA0B1020)).clickable(interactionSource = null, indication = null) { etat.reglages.value = false })
        }
        AnimatedVisibility(reglages, Modifier.align(Alignment.BottomStart),
            enter = if (reduit) fadeIn(tween(ms)) else slideInVertically(tween(ms, easing = work.igor.theme.CourbeIgor)) { it },
            exit = if (reduit) fadeOut(tween(ms)) else slideOutVertically(tween(ms, easing = work.igor.theme.CourbeIgor)) { it }) {
            FeuilleReglages(etat, this@BoxWithConstraints.maxHeight * 0.95f, { f -> portee.launch { moteur.filtre(f) } }) { etat.reglages.value = false }
        }
    }
}

@Composable
fun ListeSortiesVue(etat: EtatSorties, moteur: MoteurSorties, explorer: ExplorerEtat, onSortie: (Sortie) -> Unit = {}, onStation: (StationSki) -> Unit = {}) {
    val texte by etat.texte.collectAsState()
    val choix by etat.choix.collectAsState()
    val recents by etat.recents.collectAsState()
    val sport by etat.sport.collectAsState()
    val filtres by etat.filtres.collectAsState()
    val liste by etat.liste.collectAsState()
    val lieu by etat.lieu.collectAsState()
    val avis by etat.avis.collectAsState()
    val enCours by etat.enCours.collectAsState()
    val allure by etat.allure.collectAsState()
    val portee = rememberCoroutineScope()
    val foyer = LocalFocusManager.current
    var ecritIci by remember { mutableStateOf(false) }
    val col = Modifier.padding(horizontal = 20.dp)
    val l = liste
    val gardees = remember(l, filtres) { filtres.applique(l?.sorties.orEmpty()) }
    // « Ski en station » : la liste des stations de la carte, autour du lieu choisi (ou de vous).
    val enStations = sport == SportSortie.SKI_STATION
    val ski = explorer.sport.ski
    val toutes by ski.liste.collectAsState(); val prepare by ski.attend.collectAsState(); val mienne by ski.mienne.collectAsState()
    val grandes by etat.grandes.collectAsState(); val fond by etat.fond.collectAsState()
    val position by explorer.carte.position.collectAsState()
    val autour = lieu?.let { PointGeo(it.lat, it.lon) } ?: position?.point
    val stations = remember(enStations, toutes, grandes, fond, autour) { if (enStations) StationsSki.autourDe(toutes, autour, grandes, fond) else emptyList() }
    // Une liste paresseuse : seules les cartes à l'écran sont dessinées. Quarante cartes et leurs ombres d'un coup
    // chargeaient tant la puce graphique que des carrés de l'image s'abîmaient au défilement (retour du 23 décembre).
    ListeSansCouper(Modifier.fillMaxSize(), etat.defile) {
      item(key = "tete") { Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        TitrePage("Sorties")
        // Le champ du lieu : une pilule en creux de 52 dp et sa loupe.
        BasicTextField(texte, { etat.texte.value = it.take(80) }, Modifier.offset(y = (-2).dp).padding(horizontal = 20.dp).fillMaxWidth().height(52.dp).creuxSport(26.dp)
            .onFocusChanged { ecritIci = it.isFocused }.padding(horizontal = 20.dp),
            singleLine = true, cursorBrush = SolidColor(TeintesAppli.orange),
            textStyle = TextStyle(fontFamily = work.igor.explorer.ecrans.ui.Barlow, fontSize = 16.sp, color = TeintesAppli.texte),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { foyer.clearFocus(); portee.launch { moteur.cherche() } }),
            decorationBox = { champ ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PictoSport("magnify", TenueSport.sourd, 18.dp, Modifier.padding(end = 12.dp))
                    Box(Modifier.weight(1f)) { if (texte.isEmpty()) Courant("Ville, pays, massif, parc…", TenueSport.sourd, 16.sp, lignes = 1); champ() }
                }
            })
        // « Autour de moi » et les lieux récents : tant qu'aucun lieu n'est écrit, ou pendant que l'on écrit.
        if (texte.isEmpty() || ecritIci || choix.isNotEmpty()) Row(Modifier.padding(top = 12.dp).coupe().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            PuceSport(MoteurSorties.AUTOUR, lieu?.nom == MoteurSorties.AUTOUR) { foyer.clearFocus(); portee.launch { moteur.autourDeMoi() } }
            for (r in recents) PuceSport(r.nom, lieu == r) { foyer.clearFocus(); portee.launch { moteur.choisis(r) } }
        }
        if (choix.isNotEmpty()) {
            Section("Quel lieu ?", col)
            for (c in choix) Panneau(col.fillMaxWidth().padding(bottom = 8.dp), onClick = { portee.launch { moteur.choisis(c) } }) {
                Column { TexteSport(c.nom.uppercase(), TeintesAppli.texte, 18.sp); if (c.detail.isNotEmpty()) TexteCourant(c.detail) }
            }
        }
        Row(Modifier.padding(top = 14.dp).coupe().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 12.dp)) {
            for (s in SportSortie.entries) PuceSport(s.nom, s == sport) { portee.launch { moteur.sport(s) } }
        }
        if (enStations) {
            Row(Modifier.padding(top = 14.dp).coupe().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 12.dp)) {
                PuceSport("Plus proche", !grandes) { etat.grandes.value = false }
                PuceSport("Plus de pistes", grandes) { etat.grandes.value = true }
                PuceSport("Fond", fond) { etat.fond.value = !fond }
            }
            TexteCourant(when {
                stations.isNotEmpty() -> "${stations.size} station${if (stations.size > 1) "s" else ""} · " + if (grandes || autour == null) "de la plus grande à la plus petite" else "de la plus proche à la plus lointaine"
                prepare -> StationsSki.CHARGEMENT
                toutes.isEmpty() -> "Igor n'a pas pu lire les stations de ski."
                else -> "Aucune station avec ce filtre."
            }, TeintesAppli.pale, 13.5.sp, col.padding(top = 14.dp))
            return@Column
        }
        // Le tri et les filtres, dits en mots entiers ; les deux ouvrent la même feuille.
        val actifs = filtres.actifs()
        Row(col.padding(top = 14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BoutonBarre(Modifier.weight(1.5f), { etat.reglages.value = true }) {
                Courant("Trier :", TenueSport.pale, 15.sp, lignes = 1, poids = FontWeight.Medium)
                Courant(filtres.tri.nom.lowercase(), TenueSport.texte, 15.sp, lignes = 1, poids = FontWeight.Medium)
            }
            BoutonBarre(Modifier.weight(1f), { etat.reglages.value = true }) {
                Courant("Filtres", TenueSport.texte, 15.sp, lignes = 1, poids = FontWeight.Medium)
                if (actifs.isNotEmpty()) Box(Modifier.size(20.dp).clip(CircleShape).background(TenueSport.orange), contentAlignment = Alignment.Center) { Chiffre("${actifs.size}", 12.sp, TenueSport.encre, poids = FontWeight.Medium) }
            }
        }
        if (actifs.isNotEmpty()) Row(Modifier.padding(top = 14.dp).coupe().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 12.dp)) {
            for ((nom, sans) in actifs) PuceSport("$nom ✕", true) { portee.launch { moteur.filtre(sans) } }
        }
        avis?.let { TexteCourant(it, TeintesAppli.or, 14.sp, col.padding(top = 12.dp)) }
        if (enCours) TexteCourant("Recherche…", TeintesAppli.pale, 14.sp, col.padding(top = 12.dp))
        if (lieu == null && l == null && choix.isEmpty()) TexteCourant("Cherchez un lieu, ou touchez « Autour de moi ».", TeintesAppli.pale, 14.sp, col.padding(top = 14.dp))
        if (l != null) TexteCourant(when {
            l.sorties.isEmpty() -> "Aucun parcours de ce sport par ici."
            gardees.isEmpty() -> "Aucune des ${l.sorties.size} sorties avec ces filtres."
            else -> nombre(gardees.size) + (if (gardees.size < l.sorties.size) " sur ${l.sorties.size}" else "") + if (gardees.size > 1) " · ${filtres.tri.phrase}" else ""
        }, TeintesAppli.pale, 13.5.sp, col.padding(top = 14.dp))
      } }
      if (enStations) items(stations, key = { it.id }) { st -> Box(col) { LigneStation(st, autour, st.id == mienne) { onStation(st) } } }
      else {
        items(gardees, key = { it.id }) { s -> Box(col) { LigneSortie(s) { onSortie(s) } } }
        if (l != null) item(key = "credits") { Column(col.padding(top = 4.dp, bottom = 16.dp)) {
            TexteCourant(allure?.let { "Temps à votre rythme : ${LigneSeance.nombre(it)} min/km, d'après vos séances." } ?: "Temps à une allure moyenne : pas encore de séance de ce sport.", TeintesAppli.sourd, 12.sp)
            TexteCourant(l.credits.joinToString(" · "), TeintesAppli.sourd, 12.sp, Modifier.padding(top = 4.dp))
        } }
      }
    }
}

private fun nombre(n: Int) = "$n sortie" + if (n > 1) "s" else ""

@Composable
private fun BoutonBarre(modifier: Modifier, onClick: () -> Unit, contenu: @Composable () -> Unit) =
    Row(modifier.height(46.dp).reliefSport(23.dp, doux = true).clickable(role = Role.Button, onClick = onClick), horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) { contenu() }

/** Une carte de la liste : à gauche [avant] (la marque du balisage), le nom et son détail, à droite le grand nombre et sa distance. */
@Composable
private fun CarteSortie(nom: String, grand: String, unite: String, sous: String?, onClick: () -> Unit, avant: (@Composable () -> Unit)?, detail: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.padding(bottom = 12.dp).fillMaxWidth().reliefSport(22.dp, doux = true).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        avant?.invoke()
        Column(Modifier.weight(1f)) {
            TitreSport(nom, TenueSport.texte, 17.5.sp, lignes = 2)
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) { detail() }
        }
        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.Bottom) { Chiffre(grand, 24.sp, TenueSport.texte); Courant(unite, TenueSport.pale, 13.sp, Modifier.padding(start = 4.dp, bottom = 3.dp), lignes = 1) }
            sous?.let { Courant(it, TenueSport.pale, 13.sp, Modifier.padding(top = 1.dp), lignes = 1) }
        }
    }
}

/** La marque d'un balisage, telle qu'elle est peinte sur le terrain. */
@Composable
private fun Marque(m: MarqueBalise, l: Dp = 26.dp, h: Dp = 7.dp) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    for (b in m.bandes) Box(Modifier.size(l, h).clip(RoundedCornerShape(2.dp)).background(work.igor.explorer.ecrans.ui.teinteDe(b)))
}

@Composable
private fun LigneSortie(s: Sortie, onClick: () -> Unit) {
    val type = s.type
    CarteSortie(s.nom, LigneSeance.nombre(s.distanceKm), "km", s.eloignementKm?.let { "à ${LigneSeance.nombre(it)} km" }, onClick, type.marque?.let { m -> { Marque(m) } }) {
        // Le type en clair, la montée (sa flèche au trait), le temps à votre rythme.
        val m = s.monteeM
        val apres = listOfNotNull(s.tempsMin?.let(::dureeSortie), if (!s.complet) "tracé incomplet" else null).joinToString(" · ")
        s.typeEnClair?.let { Courant(it + if (m != null || apres.isNotEmpty()) " · " else "", TenueSport.pale, 13.sp, Modifier.weight(1f, fill = false), lignes = 1) }
        if (m != null) { PictoSport("monte", TenueSport.pale, 12.dp, Modifier.padding(end = 2.dp)); Courant("${LigneSeance.milliers(m)} m" + if (apres.isNotEmpty()) " · " else "", TenueSport.pale, 13.sp, lignes = 1) }
        if (apres.isNotEmpty()) Courant(apres, TenueSport.pale, 13.sp, lignes = 1)
    }
}

@Composable
private fun LigneStation(s: StationSki, ici: PointGeo?, mienne: Boolean, onClick: () -> Unit) {
    val n = if (s.alpin > 0) s.alpin else s.fond
    CarteSortie(s.nom, "$n", if (n > 1) "pistes" else "piste", ici?.let { "à ${LigneSeance.nombre(work.igor.commun.explorer.Sentiers.distanceM(it, s.point) / 1000)} km" }, onClick,
        if (mienne) ({ PictoSport("star", TenueSport.ambre, 21.dp) }) else null) {
        Courant(when { s.alpin == 0 -> "Ski de fond"; s.fond > 0 -> "Ski alpin · ${s.fond} de fond"; else -> "Ski alpin" }, TenueSport.pale, 13.sp, lignes = 1)
    }
}

/** « Trier et filtrer » (croquis 189, écran 5) : tout au même endroit, et le bouton dit combien de sorties restent. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeuilleReglages(etat: EtatSorties, hauteur: Dp, onFiltre: (Filtres) -> Unit, onFerme: () -> Unit) {
    val f by etat.filtres.collectAsState(); val liste by etat.liste.collectAsState(); val sport by etat.sport.collectAsState(); val enCours by etat.enCours.collectAsState()
    val n = remember(f, liste) { liste?.sorties?.count(f::garde) }
    @Composable fun Groupe(titre: String, puces: @Composable () -> Unit) {
        Courant(titre.uppercase(), TenueSport.pale, 11.5.sp, Modifier.padding(top = 15.dp, bottom = 8.dp), lignes = 1, poids = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { puces() }
    }
    @Composable fun Puce(t: String, oui: Boolean, vers: Filtres, marque: MarqueBalise? = null) =
        Pilule(t, choisie = oui, onClick = { onFiltre(vers) }, avant = marque?.let { m -> { Box(Modifier.padding(end = 8.dp)) { Marque(m, 17.dp, 5.dp) } } })
    Feuille(onFerme = onFerme, hauteurMax = hauteur, hauteurMin = hauteur, fond = FOND_FEUILLE, filet = Color.Transparent,
        marge = 20.dp, surPoignee = 10.dp, sousPoignee = 12.dp, rayon = 30.dp, ombre = 0.5f, ombreHaut = 24.dp, ombreFlou = 50.dp,
        pied = {
            Row(Modifier.padding(top = 8.dp, bottom = 8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BoutonTenue(when { n == null && enCours -> "Recherche…"; n == null -> "Fermer"; n == 0 -> "Aucune sortie"; else -> "Voir ${nombre(n)}" }, Modifier.weight(1.2f), principal = true, actif = !(n == null && enCours), onClick = onFerme)
                BoutonTenue("Effacer", Modifier.weight(1f)) { onFiltre(f.efface()) }
            }
        }) {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                TitreSport("Trier et filtrer", TenueSport.texte, 30.sp, lignes = 1, espace = 0.012.em)
                Groupe("Trier") { for (t in TriSorties.entries) Puce(t.nom, f.tri == t, f.copy(tri = t)) }
                Groupe("Longueur du parcours") { Puce("Toutes", f.longueur == null, f.copy(longueur = null)); for (x in LongueurSortie.entries) Puce(x.nom, f.longueur == x, f.copy(longueur = x)) }
                Groupe("Forme") { Puce("Toutes", f.boucle == null, f.copy(boucle = null)); Puce("Boucle", f.boucle == true, f.copy(boucle = true)); Puce("Aller simple", f.boucle == false, f.copy(boucle = false)) }
                if (MoteurSorties.aDesTypes(sport)) Groupe("Type de randonnée") { Puce("Tous", f.type == null, f.copy(type = null)); for (x in TypeRando.entries) Puce(x.nom, f.type == x, f.copy(type = x), x.marque) }
                Groupe("Durée") { Puce("Toutes", f.duree == null, f.copy(duree = null)); for (x in DureeSortie.entries) Puce(x.nom, f.duree == x, f.copy(duree = x)) }
                Groupe("Départ à moins de") { for (k in Filtres.RAYONS) Puce("$k km", f.rayonKm == k, f.copy(rayonKm = k)) }
            }
            Croix(Modifier.align(Alignment.TopEnd).offset(x = 11.dp, y = (-14).dp), onFerme)
        }
    }
}

/** L'entrée des Sorties sur l'accueil : « Trouver une sortie », la seule carte qui porte l'orange. */
@Composable
fun EntreeSorties(modifier: Modifier, onClick: () -> Unit) {
    // Le relief d'une carte (ses deux ombres), un fond plus sombre, l'orange qui part du coin haut gauche (20 %, puis 3 % partout), son liseré.
    Row(modifier.verreSport(22.dp).background(Color(0xFF101829)).drawBehind {
            scale(1f, (1.5f * size.height) / (1.3f * size.width), Offset.Zero) {
                drawCircle(Brush.radialGradient(0f to TenueSport.orange.copy(alpha = 0.20f), 0.6f to TenueSport.orange.copy(alpha = 0.03f), 1f to TenueSport.orange.copy(alpha = 0.03f),
                    center = Offset.Zero, radius = 1.3f * size.width), 4f * size.width, Offset.Zero)
            }
        }.border(1.dp, TenueSport.orange.copy(alpha = 0.42f), RoundedCornerShape(22.dp))
        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(start = 19.dp, end = 19.dp, top = 16.dp, bottom = 19.5.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            TitreSport("Trouver une sortie", TenueSport.texte, 21.sp)
            androidx.compose.material3.Text("Un lieu, un sport : les parcours d'OpenStreetMap, à votre rythme.", Modifier.padding(top = 4.dp),
                style = TextStyle(fontFamily = work.igor.explorer.ecrans.ui.Barlow, fontSize = 13.sp, color = TenueSport.pale, lineHeight = 17.sp))
        }
        PictoSport("chevron-right", TenueSport.orange, 22.dp, Modifier.padding(start = 14.dp).offset(y = 1.dp))
    }
}
