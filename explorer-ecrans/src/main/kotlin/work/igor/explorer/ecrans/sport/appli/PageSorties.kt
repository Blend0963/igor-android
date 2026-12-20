package work.igor.explorer.ecrans.sport.appli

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

    fun init() { memoire?.lis()?.let { etat.recents.value = LieuxRecents.lis(it) } }

    /** Le lieu tapé : un seul trouvé, il est pris ; plusieurs, la liste s'affiche ; aucun, l'avis le dit. */
    suspend fun cherche() {
        val c = client ?: run { etat.avis.value = PAS_APPAIRE; return }
        etat.enCours.value = true
        val l = ou { c.lieux(etat.texte.value) }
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
        etat.enCours.value = true
        // igor-geo lit Overpass, qui peut dépasser le délai du site ; il finit et garde la réponse : on redemande.
        var r: ListeSorties? = null
        var raison = ""
        for (essai in 0..REESSAIS) {
            if (essai > 0) { etat.avis.value = CHERCHE_ENCORE; delay(attenteMs) }
            try { r = c.sorties(l.lat, l.lon, sport.cle, allure); break } catch (x: CancellationException) { throw x } catch (x: Exception) {
                raison = work.igor.commun.explorer.RaisonGeo.de(x)
                // Un refus durable (appairage, rôle, adresse) ne changera pas en redemandant.
                if (x is work.igor.commun.SiteException && x.status in 400..499 && x.status != 429) break
            }
        }
        etat.enCours.value = false
        if (r == null) etat.avis.value = "Les sentiers ne répondent pas : $raison"
        else { etat.liste.value = r; etat.avis.value = null }
    }


    suspend fun ouvre(s: Sortie) {
        val c = client ?: return
        etat.etapes.value = emptyList()
        val f = ou { c.fiche(s.id) }
        if (f == null) { etat.avis.value = "Cette sortie n'a pas pu se lire."; return }
        etat.fiche.value = f
        if (etat.sport.value == SportSortie.TREKKING && f.gpx) etapes(etat.jours.value)
    }

    suspend fun etapes(jours: Int) {
        val f = etat.fiche.value ?: return
        etat.jours.value = jours
        etat.etapes.value = ou { client?.etapes(f.sortie.id, jours, etat.allure.value) }.orEmpty()
    }

    fun fermeFiche() { etat.fiche.value = null; etat.etapes.value = emptyList() }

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
fun PageSorties(appli: EtatAppliSport, ctx: ContexteExplorer, ici: () -> PointGeo?, onFerme: () -> Unit) {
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
    if (f != null) FicheSortieVue(etat, moteur, ctx, f) else ListeSortiesVue(etat, moteur)
}

@Composable
fun ListeSortiesVue(etat: EtatSorties, moteur: MoteurSorties) {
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        TitrePage("Sorties")
        val forme = RoundedCornerShape(14.dp)
        BasicTextField(texte, { etat.texte.value = it.take(80) }, col.fillMaxWidth().clip(forme).background(TeintesAppli.panneau)
            .border(1.5.dp, if (texte.isNotEmpty()) TeintesAppli.orange else TeintesAppli.trait, forme).padding(horizontal = 16.dp, vertical = 13.dp),
            singleLine = true, cursorBrush = SolidColor(TeintesAppli.orange),
            textStyle = TextStyle(fontFamily = work.igor.explorer.ecrans.ui.Barlow, fontSize = 18.sp, color = TeintesAppli.texte),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { portee.launch { moteur.cherche() } }),
            decorationBox = { champ -> Box { if (texte.isEmpty()) TexteCourant("Ville, pays, massif, parc…", TeintesAppli.sourd, 17.sp); champ() } })
        Row(col.padding(top = 8.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            PuceSport(MoteurSorties.AUTOUR, lieu?.nom == MoteurSorties.AUTOUR) { portee.launch { moteur.autourDeMoi() } }
            for (r in recents) PuceSport(r.nom, lieu == r) { portee.launch { moteur.choisis(r) } }
        }
        if (choix.isNotEmpty()) {
            Section("Quel lieu ?", col)
            for (l in choix) Panneau(col.fillMaxWidth().padding(bottom = 8.dp), onClick = { portee.launch { moteur.choisis(l) } }) {
                Column { TexteSport(l.nom.uppercase(), TeintesAppli.texte, 18.sp); if (l.detail.isNotEmpty()) TexteCourant(l.detail) }
            }
        }
        Row(col.padding(top = 10.dp).horizontalScroll(rememberScrollState())) {
            for (s in SportSortie.entries) PuceSport(s.nom, s == sport) { portee.launch { moteur.sport(s) } }
        }
        Row(col.padding(top = 6.dp).horizontalScroll(rememberScrollState())) {
            PuceSport("2–5 h", filtres.dureeMin == DEUX_CINQ) { etat.filtres.value = filtres.copy(dureeMin = if (filtres.dureeMin == DEUX_CINQ) null else DEUX_CINQ) }
            PuceSport("↗ < 800 m", filtres.monteeMax == 800) { etat.filtres.value = filtres.copy(monteeMax = if (filtres.monteeMax == 800) null else 800) }
            PuceSport("boucle", filtres.boucle == true) { etat.filtres.value = filtres.copy(boucle = if (filtres.boucle == true) null else true) }
            PuceSport("< 10 km", filtres.loinMaxKm == 10.0) { etat.filtres.value = filtres.copy(loinMaxKm = if (filtres.loinMaxKm == 10.0) null else 10.0) }
        }
        avis?.let { TexteCourant(it, TeintesAppli.or, 14.sp, col.padding(top = 10.dp)) }
        if (enCours) TexteCourant("Recherche…", TeintesAppli.pale, 14.sp, col.padding(top = 10.dp))
        val l = liste
        if (lieu == null && l == null && choix.isEmpty()) TexteCourant("Cherchez un lieu, ou touchez « Autour de moi ».", TeintesAppli.pale, 14.sp, col.padding(top = 14.dp))
        if (l != null) {
            val gardees = l.sorties.filter(filtres::garde)
            TexteCourant(when {
                allure != null -> "Temps à votre rythme : ${LigneSeance.nombre(allure!!)} min/km, d'après vos séances."
                else -> "Temps à une allure moyenne : pas encore de séance de ce sport."
            }, TeintesAppli.sourd, 13.sp, col.padding(top = 12.dp))
            if (gardees.isEmpty()) TexteCourant(if (l.sorties.isEmpty()) "Aucun parcours de ce sport par ici." else "Aucun parcours avec ces filtres.", TeintesAppli.pale, 14.sp, col.padding(top = 10.dp))
            Column(col.padding(top = 8.dp)) { for (s in gardees) LigneSortie(s) { portee.launch { moteur.ouvre(s) } } }
            if (l.credits.isNotEmpty()) TexteCourant(l.credits.joinToString(" · "), TeintesAppli.sourd, 12.sp, col.padding(top = 10.dp))
        }
    }
}

private val DEUX_CINQ = 120..300

@Composable
private fun LigneSortie(s: Sortie, onClick: () -> Unit) {
    Panneau(Modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TexteSport(s.nom.uppercase(), TeintesAppli.texte, 18.sp, lignes = 2)
                TexteCourant(listOfNotNull(s.reseau.uppercase().takeIf { it.isNotEmpty() }, "${LigneSeance.nombre(s.distanceKm)} km",
                    s.monteeM?.let { "↗ ${LigneSeance.milliers(it)} m" }, if (s.boucle) "boucle" else null,
                    if (!s.complet) "tracé incomplet" else null).joinToString(" · "), TeintesAppli.pale, 13.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                s.tempsMin?.let { TexteSport(heures(it).uppercase(), TeintesAppli.or, 20.sp) }
                s.eloignementKm?.let { TexteCourant("à ${LigneSeance.nombre(it)} km", TeintesAppli.pale, 13.sp) }
            }
        }
    }
}

@Composable
fun FicheSortieVue(etat: EtatSorties, moteur: MoteurSorties, ctx: ContexteExplorer, f: FicheSortie) {
    val etapes by etat.etapes.collectAsState()
    val jours by etat.jours.collectAsState()
    val sport by etat.sport.collectAsState()
    val portee = rememberCoroutineScope()
    val col = Modifier.padding(horizontal = 20.dp)
    val s = f.sortie
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.Top) {
            TexteSport(s.nom.uppercase(), androidx.compose.ui.graphics.Color.White, 30.sp, Modifier.weight(1f), lignes = 3)
            PuceSport("‹ Retour", false) { moteur.fermeFiche() }
        }
        if (f.points.size >= 2) Panneau(col.fillMaxWidth().height(190.dp)) { TraceFiche(f.points, Modifier.fillMaxSize()) }
        Row(col.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TuileChiffre("Distance", "${LigneSeance.nombre(s.distanceKm)} km", Modifier.weight(1f))
            TuileChiffre("Montée", f.monteeM?.let { "${LigneSeance.milliers(it)} m" } ?: "—", Modifier.weight(1f))
            TuileChiffre("À votre rythme", s.tempsMin?.let { heures(it) } ?: "—", Modifier.weight(1f), TeintesAppli.or)
        }
        if (f.profil.count { it != null } >= 2) {
            Section("Profil" + (f.pointHautM?.let { " · ▲ ${LigneSeance.milliers(it)} m" } ?: ""), col)
            Panneau(col.fillMaxWidth().height(110.dp)) { Profil(f.profil, Modifier.fillMaxSize()) }
        }
        if (sport == SportSortie.TREKKING && f.gpx) {
            Section("Étapes", col)
            Row(col.horizontalScroll(rememberScrollState())) { for (n in 2..6) PuceSport("$n jours", n == jours) { portee.launch { moteur.etapes(n) } } }
            for (e in etapes) Row(col.fillMaxWidth().padding(top = 8.dp)) {
                TexteSport("JOUR ${e.jour}", TeintesAppli.texte, 17.sp, Modifier.weight(1f))
                TexteCourant("${LigneSeance.nombre(e.km)} km · ${heures(e.minutes)}", TeintesAppli.pale, 14.sp)
            }
        }
        if (f.abris.isNotEmpty()) {
            Section("Eau et abris · refuges.info", col)
            for (a in f.abris.take(8)) Row(col.fillMaxWidth().padding(top = 6.dp)) {
                TexteCourant(a.nom, TeintesAppli.texte, 15.sp, Modifier.weight(1f), lignes = 1)
                TexteCourant("${nomAbri(a.sorte)} · ${a.distanceM} m", TeintesAppli.pale, 13.sp)
            }
        }
        if (!f.gpx) TexteCourant("Tracé incomplet dans OpenStreetMap : il ne part pas vers la montre.", TeintesAppli.or, 14.sp, col.padding(top = 12.dp))
        Row(col.padding(top = 14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (f.gpx && f.points.size >= 2 && ctx.actions.montrePossible()) BoutonSport("→ Montre", Modifier.weight(1f), principal = true) {
                ctx.actions.envoieMontre(TraceGpx(s.nom, listOf(f.points), emptyList(), s.distanceKm, (f.monteeM ?: 0).toDouble()))
            }
            BoutonSport("→ Explorer", Modifier.weight(1f)) { ctx.actions.yAller(s.depart, s.nom) }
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
        drawPath(p, TeintesAppli.menthe, style = Stroke(4.dp.toPx()))
        drawCircle(androidx.compose.ui.graphics.Color.White, 5.dp.toPx(), o(0))
    }
}

private fun nomAbri(s: String) = when (s) { "pt_eau" -> "eau"; "gite" -> "gîte"; "" -> "abri"; else -> s }

@Composable
private fun Profil(z: List<Double?>, modifier: Modifier) {
    Canvas(modifier.padding(6.dp)) {
        val v = z.filterNotNull()
        val bas = v.min(); val haut = (v.max() - bas).coerceAtLeast(1.0)
        val p = Path()
        var premier = true
        z.forEachIndexed { i, a ->
            a ?: return@forEachIndexed
            val o = Offset(size.width * i / (z.size - 1).coerceAtLeast(1), size.height * (1 - ((a - bas) / haut).toFloat()))
            if (premier) { p.moveTo(o.x, o.y); premier = false } else p.lineTo(o.x, o.y)
        }
        drawPath(p, TeintesAppli.menthe, style = Stroke(3.dp.toPx()))
    }
}

/** L'entrée des Sorties sur l'accueil : « Trouver une sortie ». */
@Composable
fun EntreeSorties(modifier: Modifier, onClick: () -> Unit) {
    Panneau(modifier, bord = TeintesAppli.menthe, onClick = onClick) {
        Column {
            TexteSport("TROUVER UNE SORTIE", TeintesAppli.menthe, 20.sp)
            TexteCourant("Un lieu, un sport : les parcours d'OpenStreetMap, à votre rythme.", TeintesAppli.pale, 14.sp)
        }
    }
}

