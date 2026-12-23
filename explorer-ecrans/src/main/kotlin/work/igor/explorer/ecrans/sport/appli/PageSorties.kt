package work.igor.explorer.ecrans.sport.appli

import work.igor.theme.defileSansCouper
import work.igor.theme.ListeSansCouper
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.layout.layout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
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
import work.igor.commun.explorer.TraceGpx
import work.igor.commun.montre.SeanceResume
import work.igor.commun.sorties.Allure
import work.igor.commun.sorties.ClientSorties
import work.igor.commun.sorties.EtapeSortie
import work.igor.commun.sorties.FicheSortie
import work.igor.commun.sorties.Filtres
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
import androidx.compose.foundation.layout.heightIn

/*
 * Les Sorties dans Igor Sport (croquis 145 D, rangées dans l'application Igor Sport par le croquis 149) : chercher un
 * lieu (ou autour de soi), choisir un sport, filtrer, ouvrir la fiche, et envoyer le tracé à la montre ou à Explorer.
 * Les filtres sont ceux que la liste d'igor-geo permet vraiment : durée à votre rythme, montée, boucle, éloignement.
 */

/** L'état des Sorties : le lieu, le sport, les filtres, la liste, la fiche ouverte. */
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
    val fiche = MutableStateFlow<FicheSortie?>(null)
    val jours = MutableStateFlow(3)
    val etapes = MutableStateFlow<List<EtapeSortie>>(emptyList())
    /** La fiche ouverte se lit encore ; et ce qui n'a pas pu se lire, dit dans la fiche. */
    val ficheEnCours = MutableStateFlow(false)
    val avisFiche = MutableStateFlow<String?>(null)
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
    private var rangFiche = 0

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

    suspend fun sport(s: SportSortie) { etat.sport.value = s; charge() }

    suspend fun charge() {
        val l = etat.lieu.value ?: return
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
            try { r = c.sorties(l.lat, l.lon, sport.cle, allure); break } catch (x: CancellationException) { throw x } catch (x: Exception) {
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


    suspend fun ouvre(s: Sortie) {
        val c = client ?: return
        // La fiche s'ouvre dès l'appui avec ce que la liste sait ; le tracé et le profil la complètent.
        val n = ++rangFiche
        etat.etapes.value = emptyList(); etat.avisFiche.value = null; etat.ficheEnCours.value = true
        etat.fiche.value = FicheSortie(s, emptyList(), emptyList(), s.monteeM, null, null, emptyList(), false, emptyList())
        val f = ou { c.fiche(s.id) }
        if (n != rangFiche) return
        etat.ficheEnCours.value = false
        if (f == null) { etat.avisFiche.value = "Cette sortie n'a pas pu se lire : revenez, puis touchez-la de nouveau."; return }
        etat.fiche.value = f
        if (etat.sport.value == SportSortie.TREKKING && f.gpx) etapes(etat.jours.value)
    }

    suspend fun etapes(jours: Int) {
        val f = etat.fiche.value ?: return
        etat.jours.value = jours
        etat.etapes.value = ou { client?.etapes(f.sortie.id, jours, etat.allure.value) }.orEmpty()
    }

    fun fermeFiche() { rangFiche++; etat.ficheEnCours.value = false; etat.avisFiche.value = null; etat.fiche.value = null; etat.etapes.value = emptyList() }

    companion object {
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
fun PageSorties(appli: EtatAppliSport, ctx: ContexteExplorer, ici: () -> PointGeo?, surLaCarte: (FicheSortie, SportSortie) -> Unit = { _, _ -> }, onFerme: () -> Unit) {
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
    val moteur = remember(etat, ctx) { MoteurSorties(etat, ctx.igor?.appliSport?.sorties, { appli.seances.value }, memoire, ici) }
    LaunchedEffect(moteur) { moteur.init() }
    val fiche by etat.fiche.collectAsState()
    BackHandler { if (etat.fiche.value != null) moteur.fermeFiche() else onFerme() }
    val f = fiche
    // La place dans la liste survit à la fiche : on revient où l'on était.
    val defile = rememberLazyListState()
    if (f != null) FicheSortieVue(etat, moteur, ctx, f, surLaCarte) else ListeSortiesVue(etat, moteur, defile)
}

@Composable
fun ListeSortiesVue(etat: EtatSorties, moteur: MoteurSorties, defile: LazyListState = rememberLazyListState()) {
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
    val col = Modifier.padding(horizontal = 20.dp)
    val l = liste
    val gardees = remember(l, filtres) { l?.sorties.orEmpty().filter(filtres::garde) }
    // Une liste paresseuse : seules les cartes à l'écran sont dessinées. Quarante cartes et leurs ombres d'un coup
    // chargeaient tant la puce graphique que des carrés de l'image s'abîmaient au défilement (retour du 23 décembre).
    ListeSansCouper(Modifier.fillMaxSize(), defile) {
      item(key = "tete") { Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        TitrePage("Sorties")
        // Le champ du lieu (planche H) : une pilule de 52 dp, la loupe ; le filet et un halo orange quand un lieu est écrit.
        val forme = RoundedCornerShape(26.dp)
        val ecrit = texte.isNotEmpty()
        // Le champ remonte de 6 sous le titre (planche H) ; les filtres suivent, au pas de 44.
        BasicTextField(texte, { etat.texte.value = it.take(80) }, Modifier.offset(y = (-6).dp).padding(horizontal = 16.dp).fillMaxWidth().height(60.dp)
            .then(if (ecrit) Modifier.border(4.dp, TenueSport.orange.copy(alpha = 0.08f), RoundedCornerShape(30.dp)) else Modifier).padding(4.dp)
            .clip(forme).background(Color(0x38000000))
            .border(1.dp, if (ecrit) TenueSport.orange.copy(alpha = 0.6f) else TenueSport.filet, forme).padding(horizontal = 19.dp),
            singleLine = true, cursorBrush = SolidColor(TeintesAppli.orange),
            textStyle = TextStyle(fontFamily = work.igor.explorer.ecrans.ui.Barlow, fontSize = 16.sp, color = TeintesAppli.texte),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { portee.launch { moteur.cherche() } }),
            decorationBox = { champ ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PictoSport("magnify", TenueSport.sourd, 19.dp, Modifier.padding(end = 10.dp))
                    Box(Modifier.weight(1f)) { if (texte.isEmpty()) Courant("Ville, pays, massif, parc…", TenueSport.sourd, 16.sp, lignes = 1); champ() }
                }
            })
        Row(Modifier.padding(top = 4.dp).coupe().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            PuceSport(MoteurSorties.AUTOUR, lieu?.nom == MoteurSorties.AUTOUR) { portee.launch { moteur.autourDeMoi() } }
            for (r in recents) PuceSport(r.nom, lieu == r) { portee.launch { moteur.choisis(r) } }
        }
        if (choix.isNotEmpty()) {
            Section("Quel lieu ?", col)
            for (l in choix) Panneau(col.fillMaxWidth().padding(bottom = 8.dp), onClick = { portee.launch { moteur.choisis(l) } }) {
                Column { TexteSport(l.nom.uppercase(), TeintesAppli.texte, 18.sp); if (l.detail.isNotEmpty()) TexteCourant(l.detail) }
            }
        }
        Row(Modifier.padding(top = 10.dp).coupe().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 12.dp)) {
            for (s in SportSortie.entries) PuceSport(s.nom, s == sport) { portee.launch { moteur.sport(s) } }
        }
        Row(Modifier.padding(top = 10.dp).coupe().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 12.dp)) {
            PuceSport("2–5 h", filtres.dureeMin == DEUX_CINQ) { etat.filtres.value = filtres.copy(dureeMin = if (filtres.dureeMin == DEUX_CINQ) null else DEUX_CINQ) }
            Pilule("< 800 m", Modifier.padding(end = 8.dp), filtres.monteeMax == 800, picto = "monte", onClick = { etat.filtres.value = filtres.copy(monteeMax = if (filtres.monteeMax == 800) null else 800) })
            PuceSport("boucle", filtres.boucle == true) { etat.filtres.value = filtres.copy(boucle = if (filtres.boucle == true) null else true) }
            PuceSport("< 10 km", filtres.loinMaxKm == 10.0) { etat.filtres.value = filtres.copy(loinMaxKm = if (filtres.loinMaxKm == 10.0) null else 10.0) }
        }
        avis?.let { TexteCourant(it, TeintesAppli.or, 14.sp, col.padding(top = 10.dp)) }
        if (enCours) TexteCourant("Recherche…", TeintesAppli.pale, 14.sp, col.padding(top = 10.dp))
        if (lieu == null && l == null && choix.isEmpty()) TexteCourant("Cherchez un lieu, ou touchez « Autour de moi ».", TeintesAppli.pale, 14.sp, col.padding(top = 14.dp))
        if (l != null) {
            TexteCourant(when {
                allure != null -> "Temps à votre rythme : ${LigneSeance.nombre(allure!!)} min/km, d'après vos séances."
                else -> "Temps à une allure moyenne : pas encore de séance de ce sport."
            }, TeintesAppli.sourd, 12.sp, col.padding(top = 14.dp, bottom = 2.dp))
            if (gardees.isEmpty()) TexteCourant(if (l.sorties.isEmpty()) "Aucun parcours de ce sport par ici." else "Aucun parcours avec ces filtres.", TeintesAppli.pale, 14.sp, col.padding(top = 10.dp))
        }
      } }
      items(gardees, key = { it.id }) { s -> Box(col) { LigneSortie(s) { portee.launch { moteur.ouvre(s) } } } }
      item(key = "credits") { TexteCourant(l?.credits.orEmpty().joinToString(" · "), TeintesAppli.sourd, 12.sp, col.padding(top = 4.dp, bottom = 16.dp)) }
    }
}

private val DEUX_CINQ = 120..300

@Composable
private fun LigneSortie(s: Sortie, onClick: () -> Unit) {
    Panneau(Modifier.fillMaxWidth().padding(bottom = 11.dp), onClick = onClick) {
        // Le contenu est un rien au-dessus du milieu (planche H).
        Row(Modifier.offset(y = (-2.5).dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                // Un titre sur deux lignes prend 3 dp de trop (les deux lignes de la planche font 39,6) : il les rend.
                TitreSport(s.nom, TenueSport.texte, 18.sp, Modifier.layout { m, c ->
                    val p = m.measure(c); val trop = if (p.height > 30.dp.roundToPx()) 3.dp.roundToPx() else 0
                    layout(p.width, p.height - trop) { p.place(0, 0) }
                }, lignes = 2)
                // Le réseau (un sigle d'OpenStreetMap en capitales, un nom tel quel), la distance, la montée (sa flèche au trait), puis le reste.
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val avant = listOfNotNull(s.reseau.let { r -> if (r.length <= 4 && ' ' !in r) r.uppercase() else r }.takeIf { it.isNotEmpty() }, "${LigneSeance.nombre(s.distanceKm)} km").joinToString(" · ")
                    val apres = listOfNotNull(if (s.boucle) "boucle" else null, if (!s.complet) "tracé incomplet" else null).joinToString(" · ")
                    val m = s.monteeM
                    Courant(avant + if (m != null) " · " else "", TenueSport.pale, 13.sp, lignes = 1)
                    if (m != null) { PictoSport("monte", TenueSport.pale, 12.dp, Modifier.padding(end = 2.dp)); Courant("${LigneSeance.milliers(m)} m", TenueSport.pale, 13.sp, lignes = 1) }
                    if (apres.isNotEmpty()) Courant(" · $apres", TenueSport.pale, 13.sp, Modifier.weight(1f, fill = false), lignes = 1)
                }
            }
            Column(Modifier.padding(start = 14.dp).offset(y = 2.5.dp), horizontalAlignment = Alignment.End) {
                s.tempsMin?.let { Chiffre(heures(it), 21.sp, TenueSport.texte) }
                s.eloignementKm?.let { Courant("à ${LigneSeance.nombre(it)} km", TenueSport.pale, 12.5.sp, Modifier.padding(top = 2.dp), lignes = 1) }
            }
        }
    }
}

@Composable
fun FicheSortieVue(etat: EtatSorties, moteur: MoteurSorties, ctx: ContexteExplorer, f: FicheSortie, surLaCarte: (FicheSortie, SportSortie) -> Unit = { _, _ -> }) {
    val etapes by etat.etapes.collectAsState()
    val jours by etat.jours.collectAsState()
    val sport by etat.sport.collectAsState()
    val lit by etat.ficheEnCours.collectAsState()
    val avisFiche by etat.avisFiche.collectAsState()
    val portee = rememberCoroutineScope()
    val col = Modifier.padding(horizontal = 20.dp)
    val s = f.sortie
    Column(Modifier.fillMaxSize().defileSansCouper().padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 13.dp, bottom = 9.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TitreSport(s.nom, TenueSport.texte, 25.sp, Modifier.weight(1f), lignes = 3, espace = 0.012.em)
            BoutonTenue("Retour", Modifier.padding(top = 3.5.dp), hauteur = 40.dp, picto = "chevron-left") { moteur.fermeFiche() }
        }
        if (f.points.size >= 2) Box(col.fillMaxWidth().height(126.dp).verreSport(22.dp)) { TraceFiche(f.points, Modifier.fillMaxSize()) }
        Row(col.padding(top = 11.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TuileChiffre("Distance", "${LigneSeance.nombre(s.distanceKm)} km", Modifier.weight(1f))
            TuileChiffre("Montée", f.monteeM?.let { "${LigneSeance.milliers(it)} m" } ?: "—", Modifier.weight(1f))
            TuileChiffre("À votre rythme", s.tempsMin?.let { heures(it) } ?: "—", Modifier.weight(1f))
        }
        if (f.profil.count { it != null } >= 2) {
            Etiquette("Profil" + (f.pointHautM?.let { " · point haut ${LigneSeance.milliers(it)} m" } ?: ""), col.padding(top = 13.dp, bottom = 9.dp), picto = "terrain")
            Box(col.fillMaxWidth().height(75.dp).verreSport(22.dp).padding(top = 10.dp)) { Profil(f.profil, Modifier.fillMaxSize()) }
        }
        if (sport == SportSortie.TREKKING && f.gpx) {
            Etiquette("Étapes", col.padding(top = 13.5.dp, bottom = 9.dp))
            Row(Modifier.coupe().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 12.dp)) { for (n in 2..6) PuceSport("$n jours", n == jours) { portee.launch { moteur.etapes(n) } } }
            androidx.compose.foundation.layout.Spacer(Modifier.height(8.5.dp))
            etapes.forEachIndexed { i, e ->
                if (i > 0) Box(col.fillMaxWidth().height(1.dp).background(TenueSport.filet))
                Row(col.fillMaxWidth().heightIn(min = if (i > 0) 31.dp else 32.dp), verticalAlignment = Alignment.CenterVertically) {
                    TitreSport("Jour ${e.jour}", TenueSport.texte, 16.sp, Modifier.weight(1f), espace = 0.03.em)
                    Chiffre("${LigneSeance.nombre(e.km)} km · ${heures(e.minutes)}", 13.sp, TenueSport.pale)
                }
            }
        }
        if (f.abris.isNotEmpty()) {
            Etiquette("Eau et abris · refuges.info", col.padding(top = 13.dp, bottom = 9.dp))
            f.abris.take(8).forEachIndexed { i, a ->
                if (i > 0) Box(col.fillMaxWidth().height(1.dp).background(TenueSport.filet))
                Row(col.fillMaxWidth().heightIn(min = if (i > 0) 31.dp else 32.dp), verticalAlignment = Alignment.CenterVertically) {
                    PictoSport(if (a.sorte == "pt_eau") "goutte" else "refuge", TenueSport.sourd, 16.dp)
                    Courant(a.nom, TenueSport.texte, 14.5.sp, Modifier.weight(1f).padding(start = 9.dp), lignes = 1)
                    Courant("${nomAbri(a.sorte)} · ${a.distanceM} m", TenueSport.pale, 13.sp, lignes = 1)
                }
            }
        }
        if (lit) TexteCourant("Igor lit le tracé…", TeintesAppli.pale, 14.sp, col.padding(top = 12.dp))
        else if (avisFiche != null) TexteCourant(avisFiche!!, TeintesAppli.or, 14.sp, col.padding(top = 12.dp))
        else if (!f.gpx) TexteCourant("Tracé incomplet dans OpenStreetMap : il ne part pas vers la montre.", TeintesAppli.or, 14.sp, col.padding(top = 12.dp))
        Row(col.padding(top = 13.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (f.gpx && f.points.size >= 2 && ctx.actions.montrePossible()) BoutonTenue("Montre", Modifier.weight(1f), principal = true, hauteur = 48.dp, picto = "watch") {
                ctx.actions.envoieMontre(TraceGpx(s.nom, listOf(f.points), emptyList(), s.distanceKm, (f.monteeM ?: 0).toDouble()))
            }
            BoutonTenue("Voir sur la carte", Modifier.weight(1.3f), actif = !lit && avisFiche == null, hauteur = 48.dp) { surLaCarte(f, sport) }
        }
        PrendreUnSet(ctx, col.padding(top = 4.dp))
        if (f.credits.isNotEmpty()) TexteCourant(f.credits.joinToString(" · "), TeintesAppli.sourd, 12.sp, col.padding(top = 12.dp))
    }
}

/** Une durée en minutes, lisible d'un coup d'œil : « 45 min », « 4 h 50 ». */
internal fun heures(min: Int): String = if (min < 60) "$min min" else "${min / 60} h %02d".format(min % 60)

/** Le tracé de la fiche, à la taille de son panneau, départ en point blanc. */
@Composable
private fun TraceFiche(points: List<PointGeo>, modifier: Modifier) {
    val m = remember(points) { work.igor.commun.sport.MiniTrace.de(points) }
    Canvas(modifier.padding(10.dp)) {
        if (m.size < 2) return@Canvas
        val c = minOf(size.width, size.height)
        val ox = (size.width - c) / 2; val oy = (size.height - c) / 2
        fun o(i: Int) = Offset(ox + m[i].first * c, oy + m[i].second * c)
        val p = Path().apply { moveTo(o(0).x, o(0).y); for (i in 1 until m.size) lineTo(o(i).x, o(i).y) }
        drawPath(p, TenueSport.sarcelle, style = Stroke(3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawCircle(TenueSport.texte, 4.5.dp.toPx(), o(0))
    }
}

private fun nomAbri(s: String) = when (s) { "pt_eau" -> "eau"; "gite" -> "gîte"; "" -> "abri"; else -> s }

@Composable
private fun Profil(z: List<Double?>, modifier: Modifier) {
    Canvas(modifier) {
        val v = z.filterNotNull()
        val bas = v.min(); val haut = (v.max() - bas).coerceAtLeast(1.0)
        // La courbe en sarcelle, un fondu dessous ; la hauteur garde 10 dp de marge en haut et en bas.
        val h = size.height - 12.dp.toPx()
        val pts = z.mapIndexedNotNull { i, a -> a?.let { Offset(size.width * i / (z.size - 1).coerceAtLeast(1), 2.dp.toPx() + h * (1 - ((it - bas) / haut).toFloat())) } }
        if (pts.size < 2) return@Canvas
        val p = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
        val plein = Path().apply { addPath(p); lineTo(pts.last().x, size.height); lineTo(pts[0].x, size.height); close() }
        drawPath(plein, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(TenueSport.sarcelle.copy(alpha = 0.25f), Color.Transparent)))
        drawPath(p, TenueSport.sarcelle, style = Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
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
