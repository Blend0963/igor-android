package work.igor.explorer.ecrans.sport.appli

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import work.igor.commun.explorer.*
import work.igor.commun.montre.*
import work.igor.commun.sport.*
import work.igor.commun.sport.montagne.*
import work.igor.explorer.ecrans.sport.*
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/* ----- Les séances et une séance (croquis 207) ----- */

private val MOIS = DateTimeFormatter.ofPattern("MMMM", Locale.FRANCE)

@Composable
internal fun pageSeances(k: OutilsSport): PageSport {
    val appli = k.appli; val g = k.regard
    val seances by appli.seances.collectAsState(); val suite by appli.suite.collectAsState(); val detections by appli.detections.collectAsState()
    val filtre by appli.filtre.collectAsState(); val avis by appli.avis.collectAsState()
    var lecture by remember { mutableStateOf(false) }
    val l = remember(seances, filtre) { seances?.let(filtre::de) }
    val vue = l?.firstOrNull { it.id == g.seance } ?: l?.firstOrNull()
    val scene = remember(vue?.id) { vue?.let { traceVue(it.id, it.apercu, teinteSeance(it)) }?.let { SceneSport(it) } }
    val pilules: @Composable () -> Unit = { Row(Modifier.debordeDuVolet().defilePilules(), Arrangement.spacedBy(9.dp)) { for (f in FiltreSeance.entries) Pilule(f.titre, choisie = f == filtre, onClick = { appli.filtre.value = f; g.seance = null }) } }
    return PageSport("seances", 400f, scene, liste = true, haut = {
        TitreDePage("Séances") { seances?.firstOrNull()?.let { r ->
            fun mois(x: SeanceResume) = Instant.ofEpochMilli(x.debut).atZone(FUSEAU).let { it.year to it.month }
            Box(Modifier.height(36.dp).reliefSport(18.dp, doux = true).padding(horizontal = 15.dp), contentAlignment = Alignment.Center) {
                TitreSport("${MOIS.format(Instant.ofEpochMilli(r.debut).atZone(FUSEAU))} · ${seances!!.count { mois(it) == mois(r) }}", TenueSport.texte, 15.sp, lignes = 1)
            }
        } }
    }, sur = vue?.let { r -> { TitreDeScene(LigneSeance.jour(r.debut, FUSEAU), r.titre()); BoutonDeScene("Voir la séance") { k.ouvre(r) } } }, corps = {
        // Une liste paresseuse : l'historique importé compte des centaines de séances, seules celles de l'écran se dessinent.
        work.igor.theme.ListeSansCouper(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item(key = "tete") { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                pilules()
                when {
                    l == null -> Courant(avis ?: "Les séances de la montre se lisent au cœur d'Igor…", TenueSport.pale, 15.sp)
                    l.isEmpty() -> Courant("Aucune séance ${if (filtre == FiltreSeance.TOUT) "de sport" else "de ce sport"} reçue de la montre.", TenueSport.pale, 15.sp)
                    else -> { val m = remember(seances) { System.currentTimeMillis() }; Semaine(remember(seances) { ChiffresSeance.semaine(seances.orEmpty(), m, FUSEAU) }) }
                }
            } }
            items(l.orEmpty(), key = { "s-" + it.id }) { r ->
                CarteParcours(r.apercu, teinteSeance(r), r.titre(), LigneSeance.sous(r, FUSEAU), choisie = r.id == vue?.id, picto = "course-pied", apres = {
                    // Le Training Effect de la montre, quand elle l'a donné.
                    LigneSeance.te(r.teAerobie)?.let { Column(horizontalAlignment = Alignment.End) { Chiffre(it, 17.sp); Courant("TE", TenueSport.sourd, 11.sp) } }
                    PictoSport("chevron-right", TenueSport.sourd, 20.dp)
                }) { if (r.id == vue?.id) k.ouvre(r) else g.seance = r.id }
            }
            item(key = "pied") { Column(Modifier.padding(bottom = 26.dp), Arrangement.spacedBy(14.dp)) {
                if (!l.isNullOrEmpty()) Courant("Touchez une séance : la montagne va à elle. Touchez-la encore pour l'ouvrir.", TenueSport.sourd, 13.5.sp)
                if (filtre == FiltreSeance.TOUT) DetecteParLaMontre(detections, FUSEAU)
                val plus = suite != null && seances != null; val gpx = k.ctx.actions.montrePossible()
                if (plus || gpx) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    if (plus) BoutonTenue(if (lecture) "Lecture…" else "Plus anciennes", Modifier.weight(1f), actif = !lecture) { lecture = true; k.portee.launch { k.moteur.plus(); lecture = false } }
                    if (gpx) BoutonTenue("GPX → montre", Modifier.weight(1f)) { k.ctx.actions.envoieGpx() }
                }
            } }
        }
    })
}

/** « Cette semaine » : ses kilomètres, son temps, sa montée, et une barre par jour. */
@Composable
private fun Semaine(s: SemaineSport) = CarteMontagne(Modifier.fillMaxWidth()) { Column {
    Surtitre("Cette semaine")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TitreSport("${LigneSeance.nombre(s.km)} km", TenueSport.ambre, 30.sp, Modifier.alignByBaseline()); TitreSport(LigneSeance.duree(s.dureeS), TenueSport.texte, 22.sp, Modifier.alignByBaseline())
        if (s.dPlus >= 1) TitreSport("+${LigneSeance.milliers(s.dPlus.toInt())} m", TenueSport.sarcelle, 18.sp, Modifier.alignByBaseline())
    }
    Row(Modifier.padding(top = 8.dp).fillMaxWidth().height(74.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
        val max = s.kmParJour.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        s.kmParJour.forEachIndexed { i, v -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            val h = if (v > 0) (46.5 * v / max).coerceAtLeast(5.0).dp else 4.dp; val f = RoundedCornerShape(5.dp, 5.dp, 2.dp, 2.dp)
            Box(Modifier.fillMaxWidth().height(h).then(if (v > 0) Modifier.drawBehind { ombreBoite(Color(0x44FF6B2C), 0f, 0f, 14.dp.toPx(), 0f, 4.dp.toPx()) }.clip(f).background(Brush.verticalGradient(listOf(Color(0xFFFF7A40), Color(0xFFF25A1C)))) else Modifier.clip(f).background(Color(0xFF0F1625))))
            TitreSport("LMMJVSD"[i].toString(), if (v > 0) TenueSport.orangeClair else TenueSport.sourd, 12.5.sp, Modifier.padding(top = 5.dp))
        } }
    }
} }

/** La trace d'une séance et sa mesure, point pour point. */
internal fun traceMesuree(o: SeanceOuverte, e: EtatCarteSport?): SceneSport? {
    val c = teinteSeance(o.resume)
    if (e == null) return traceVue(o.resume.id, o.points, c)?.let { SceneSport(it) }
    val f = e.seance.flux; val v = MesuresSport.valeurs(f, e.mesure, e.zones); val l = trace(f)
    val t = traceVue(o.resume.id, l.map { PointGeo(it.lat, it.lon) }, c) ?: return null
    return SceneSport(t, e.mesure.titre, l.map { v.getOrNull(it.index) })
}

/** Les couleurs des zones de cardio, de Z1 à Z5. */
private val ZONES = listOf(0xFF5A6680, 0xFF62B6EA, 0xFF4FC8BD, 0xFFE2A94A, 0xFFFF6B2C).map { Color(it) }

@Composable
internal fun pageSeance(k: OutilsSport, o: SeanceOuverte): PageSport {
    val appli = k.appli; val g = k.regard; val r = o.resume; val d = o.detail
    val e by appli.carteSeance.collectAsState(); val collection by appli.collection.collectAsState()
    val materiel by appli.materiel.collectAsState(); val sets by appli.sets.collectAsState()
    val reglages by k.explorer.carte.reglages.collectAsState(); val en3d by k.explorer.carte.en3d.collectAsState()
    // L'écart avec le meilleur passage sur ce tracé (le fantôme) : lu au cœur, jamais estimé.
    var ecart by remember(r.id) { mutableStateOf<Int?>(null) }; var record by remember(r.id) { mutableStateOf(false) }
    LaunchedEffect(r.id, o.points.size) {
        if (o.points.size < 2) return@LaunchedEffect
        val f = try { k.ctx.igor?.fantome(o.points) } catch (x: CancellationException) { throw x } catch (_: Exception) { null } ?: return@LaunchedEffect
        if (f.seance == r.id) record = true else ecart = r.dureeS - f.dureeS
    }
    val c = e; val mesure = c?.mesure
    val seances by appli.seances.collectAsState(); val passages = c?.options?.passages == true
    val scene = remember(r.id, o.points.size, c, mesure, passages, seances) {
        val s = traceMesuree(o, c); val l = if (passages) DessinSeance.passages(r.id, o.points, seances.orEmpty()) else emptyList()
        if (s == null || l.isEmpty()) s else SceneSport(s.parcours, s.mesure, s.valeurs, l.mapNotNull { traceVue(it.id, it.apercu, Color(0xFF8FA3C8)) })
    }
    // Les photos qui savent où elles ont été prises, à leur place.
    val photos by androidx.compose.runtime.produceState(emptyList<work.igor.commun.montre.PhotoSite>(), r.id) { value = k.moteur.photos(r.id).orEmpty() }
    val rabattu = g.place == PlaceVolet.RABATTU; val vue by appli.vueSeance.collectAsState()
    RelectureMontagne(k, { u -> c?.profil?.let { p -> val q = p.aDistance(p.total * u); listOfNotNull("${LigneSeance.nombre(q.d / 1000)} km", q.alt?.let { "${LigneSeance.milliers(it.toInt())} m" }).joinToString(" · ") } ?: bulleDe(r.distanceM, k)(u) })
    // Le point de la montagne : la relecture, la portion choisie (son milieu et son temps), ou le doigt sur le profil.
    val total = c?.profil?.total?.takeIf { it > 0 }; val q = c?.portionChoisie
    val point = g.point ?: total?.let { t -> c.repere?.let { (it / t).toFloat() } ?: q?.let { ((it.debutM + it.finM) / 2 / t).toFloat() } }
    val bulle = if (g.point != null) g.bulle else c?.repere?.let { c.bulle?.replace('\n', ' ') } ?: q?.let { LigneSeance.duree(it.dureeS) }
    // Sur la vraie carte, la relecture d'avant (sa caméra, ses vitesses) ; sur la montagne, celle du croquis.
    val surLaCarte = rabattu || k.montagne.impossible
    fun joue() { if (surLaCarte) { if (c?.survolActif == true) k.moteur.arreteRelecture() else k.moteur.lanceRelecture() } else { c?.toucheAilleurs(); g.relis() } }
    val chiffres = listOfNotNull(
        Quatre("Durée", LigneSeance.duree(r.dureeS)), r.distanceM?.takeIf { it > 0 }?.let { Quatre("Distance", LigneSeance.nombre(it / 1000), "km") },
        r.dPlus?.takeIf { it >= 1 }?.let { Quatre("D+", LigneSeance.milliers(it.toInt()), "m") }, r.poulsMoy?.let { Quatre("Cardio", "$it", "bpm") })
    val suite = listOfNotNull(
        (d?.seance?.recuperationH)?.let { Quatre("Récup.", "$it", "h") }, LigneSeance.te(r.teAerobie ?: d?.seance?.teAerobie)?.let { Quatre("TE aérobie", it) },
        LigneSeance.te(d?.seance?.teAnaerobie)?.let { Quatre("TE anaér.", it) },
        if (record) Quatre("Fantôme", "Record", c = TenueSport.sarcelle) else ecart?.let { Quatre("Fantôme", (if (it > 0) "+" else "−") + LigneSeance.duree(kotlin.math.abs(it)), c = if (it > 0) TenueSport.ambre else TenueSport.sarcelle) })
    return PageSport("seance/${r.id}", 440f, scene, rabattu = 690f, surCarte = true, coteHaut = 92.dp, point = point, bulle = bulle, haut = {
        TitreAvecRetour(r.titre() + (r.distanceM?.takeIf { it > 0 }?.let { " · ${LigneSeance.km(it)}" } ?: ""), taille = 20, sous = "Toute la séance, départ compris") { g.change(); k.moteur.efface() }
    }, cote = if (o.points.size < 2) null else ({
        val joue = g.jeu || c?.survolActif == true
        BoutonMontagne(if (joue) "Arrêter la relecture" else "Revoir la séance", if (joue) "x" else "jouer", actif = joue) { joue() }
        // Le satellite est un fond de la vraie carte : il la montre.
        BoutonMontagne(if (reglages.satellite) "Revenir au fond Mapbox" else "Vue satellite", "terre", actif = reglages.satellite && rabattu) {
            if (reglages.satellite && rabattu) k.explorer.carte.satellite(false) else { k.explorer.carte.satellite(true); g.arrete(); g.place = PlaceVolet.RABATTU }
        }
        BoutonMontagne(if (en3d) "Passer en 2D" else "Passer en 3D", mot = if (en3d) "3D" else "2D", onClick = k.explorer.carte::basculeVue3d)
        BoutonMontagne("Recadrer sur le tracé", "cible") { c?.toucheAilleurs(); g.arrete(); k.moteur.recentreTrace(); k.portee.launch { k.montagne.revient(false) } }
        if (c != null) BoutonMontagne("Options de la carte", "points") { g.dessus = DessusSport.OPTIONS }
    }), pleine = when (vue) {
        VueSeance.FICHE -> null
        VueSeance.COURBES -> ({ PageCourbes(appli, o) })
        VueSeance.RENOMMER -> ({ PageRenommer(appli, k.moteur, o) })
    }, reperes = if (!g.photos) emptyList() else photos.mapNotNull { p -> val la = p.lat; val lo = p.lon; if (la == null || lo == null) null else Repere("photo/${p.id}", PointGeo(la, lo), 50.dp, HAUT_EPINGLE) {
        Epingle("image-multiple", TenueSport.texte, "Photo de la sortie", false) { g.place = PlaceVolet.MONTE }
    } }, aLaPlaceDuVolet = c?.takeIf { it.survolActif }?.let { { PanneauSurvol(it, basSysteme = false) { k.moteur.imageRelecture(it) } } }, corps = {
        Column {
            TitreSport(r.titre(), TenueSport.texte, 30.sp, lignes = 2, espace = androidx.compose.ui.unit.TextUnit(0.01f, androidx.compose.ui.unit.TextUnitType.Em))
            Courant(LigneSeance.sous(r, FUSEAU) + (ChiffresSeance.meteo(r)?.let { " · Météo de la sortie : $it" } ?: ""), TenueSport.pale, 13.5.sp)
            ChiffresSeance.meilleurs(r)?.let { Courant("Meilleurs temps : $it", TenueSport.pale, 13.5.sp) }
        }
        Cases(chiffres, 4)
        if (c != null) {
            if (c.disponibles.size > 1) SegmentsSport(c.disponibles.map { it.titre }, c.disponibles.indexOf(c.mesure), etendu = c.disponibles.size <= 5) { i -> c.choisisMesure(c.disponibles[i]) }
            Column {
                CourbeDeMesure(c, scene?.valeurs, point) { f -> g.arrete(); k.moteur.toucheProfil(f) }
                val (a, b) = c.legende
                Row(Modifier.padding(top = 6.dp).fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Courant(a, TenueSport.sourd, 13.5.sp)
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF62B6EA), Color(0xFF4FC8BD), Color(0xFFE2A94A), Color(0xFFFF6B2C)))))
                    Courant(b, TenueSport.sourd, 13.5.sp)
                }
            }
        }
        o.mot?.let { MotDIgor207(it) }
        val sommets = Debloque.sommets(collection, r.id); val gain = o.gain?.takeIf { it.nouvelles > 0 }
        if (sommets.isNotEmpty() || gain != null) {
            Surtitre("Débloqué")
            val l = listOfNotNull(gain?.let { Triple("Territoire +${LigneSeance.nombre(it.pct)} %", if (it.nouvelles == 1) "1 bout de sentier" else "${it.nouvelles} bouts de sentier", TenueSport.sarcelle) }) +
                sommets.map { Triple(it.nom, "sommet ${LigneSeance.milliers(it.alt)} m", TenueSport.ambre) }
            for (p in l.chunked(2)) Deux { for ((t, s, x) in p) CarteMontagne(Modifier.weight(1f).fillMaxHeight()) { Column { TitreSport(t, x, 17.sp); Courant(s, TenueSport.pale, 13.5.sp) } }; if (p.size == 1) Spacer(Modifier.weight(1f)) }
        }
        if (c != null && c.options.portions && c.portions.isNotEmpty()) {
            Surtitre("Portions")
            CarteLignes { c.portions.forEachIndexed { i, x -> LigneSimple(i == c.portions.lastIndex, onClick = { g.arrete(); k.moteur.choisisPortion(if (x == q) null else x) }) {
                Column(Modifier.weight(1f)) {
                    Courant(x.titre, if (x == q) TenueSport.orangeClair else TenueSport.texte, 15.sp)
                    val m = x.deniveleM.toInt()
                    Courant(listOfNotNull("${LigneSeance.nombre(x.longueurM / 1000)} km", if (x.sorte == SortePortion.Montee) "+$m m · ${(x.pente * 100).toInt()} %" else m.takeIf { it >= 1 }?.let { "+$it m" }).joinToString(" · "), TenueSport.pale, 13.5.sp)
                }
                Chiffre(LigneSeance.duree(x.dureeS), 15.sp)
            } } }
        }
        d?.portions?.takeIf { it.isNotEmpty() }?.let { l -> Surtitre("Mes portions"); CarteLignes { l.forEachIndexed { i, p -> LigneSimple(i == l.lastIndex) {
            val ici = p.passage(r.id); val m = p.meilleur; val bat = ici != null && m != null && ici.tempsS <= m.tempsS
            Column(Modifier.weight(1f)) { Courant(p.longueurM?.let { LigneSeance.km(it) } ?: "Portion", TenueSport.texte, 15.sp); Courant("${p.passages.size} passage${if (p.passages.size > 1) "s" else ""}" + if (bat) " · record" else m?.let { " · meilleur ${LigneSeance.duree(it.tempsS)}" } ?: "", if (bat) TenueSport.sarcelle else TenueSport.pale, 13.5.sp) }
            ici?.let { Chiffre(LigneSeance.duree(it.tempsS), 15.sp) }
        } } } }
        if (materiel.isNotEmpty()) { Surtitre("Matériel"); EquipementDeLaSeance(appli, k.moteur, r) }
        val zones = r.zonesS.takeIf { it.size == 5 && it.sum() > 0 }
        if (suite.isNotEmpty() || zones != null || d != null) Surtitre("Tous les chiffres")
        if (suite.isNotEmpty()) Cases(suite, 3)
        zones?.let { z -> CarteMontagne(Modifier.fillMaxWidth()) { Column {
            Surtitre("Temps par zone", Modifier.padding(bottom = 8.dp)); val t = z.sum().toFloat(); val m = z.max()
            for (i in 4 downTo 0) Row(Modifier.fillMaxWidth().height(22.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Courant("Z${i + 1}", TenueSport.pale, 13.5.sp, Modifier.width(20.dp)); JaugeFine(z[i] / m.toFloat() * .91f, Modifier.weight(1f), ZONES[i])
                Box(Modifier.width(40.dp), contentAlignment = Alignment.CenterEnd) { Chiffre("${(z[i] / t * 100).toInt()} %", 13.5.sp) }
            }
        } } }
        if (d != null) TousLesChiffres(ChiffresSeance.tous(d.seance, r, FUSEAU))
        if (g.photos) PhotosSeance(k.moteur, k.ctx, o)
        val trace = o.points.size >= 2
        if (trace) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (k.ctx.actions.montrePossible()) BoutonTenue("Fantôme → montre", Modifier.weight(1f)) { k.ctx.actions.envoieMontre(TraceGpx(r.titre(), listOf(o.points), emptyList(), (r.distanceM ?: 0.0) / 1000, r.dPlus ?: 0.0)) }
            if (k.ctx.actions.videoSurvolPossible()) BoutonTenue("Vidéo du survol", Modifier.weight(1f)) { k.ctx.actions.videoDuSurvol(r.id) }
        }
        // La course contre votre meilleur passage sur ce tracé, sur la carte.
        if (trace) BoutonTenue("Contre ce fantôme", Modifier.fillMaxWidth()) {
            val p = o.points; k.moteur.efface(); k.va(OngletSport.CARTE); g.place = PlaceVolet.RABATTU
            k.portee.launch { k.explorer.course.lance(p, k.ctx.carte) { k.ctx.igor?.fantome(it) } }
        }
        if (d != null && d.seance.flux.t.size >= 2) BoutonTenue("Courbes et rejouer", Modifier.fillMaxWidth()) { appli.vueSeance.value = VueSeance.COURBES }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { BoutonTenue("Renommer", Modifier.weight(1f)) { appli.vueSeance.value = VueSeance.RENOMMER }; Box(Modifier.weight(1f)) { Effacer(k.moteur, appli) } }
    })
}

/** La mesure le long du parcours (croquis 207), dans ses couleurs, du froid au chaud ; le doigt y promène le point de la montagne. */
@Composable
private fun CourbeDeMesure(e: EtatCarteSport, valeurs: List<Double?>?, point: Float?, onTouche: (Double) -> Unit) {
    val v = valeurs?.let { l -> remember(l) { val pas = (l.size / 120f).coerceAtLeast(1f); (0 until (l.size / pas).toInt()).mapNotNull { i -> l[(i * pas).toInt()]?.toFloat()?.let { i * pas / (l.size - 1).coerceAtLeast(1) to it } } } }.orEmpty()
    if (v.size < 2) { ProfilRelie(e, Modifier.fillMaxWidth().height(96.dp), onTouche = onTouche); return }
    val touche by androidx.compose.runtime.rememberUpdatedState(onTouche)
    Canvas(Modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = "La courbe de la séance" }
        .pointerInput(e) { detectTapGestures { o -> touche((o.x / size.width).toDouble().coerceIn(0.0, 1.0)) } }
        .pointerInput(e) { detectHorizontalDragGestures { ch, _ -> ch.consume(); touche((ch.position.x / size.width).toDouble().coerceIn(0.0, 1.0)) } }) {
        fun y(a: Float) = (90f - a * 80f).dp.toPx()
        val ligne = Path(); v.forEachIndexed { i, (x, a) -> if (i == 0) ligne.moveTo(x * size.width, y(a)) else ligne.lineTo(x * size.width, y(a)) }
        val teintes = v.map { (x, a) -> x to TEINTES_MESURE.let { t -> val q = (a.coerceIn(0f, 1f) * 3f).coerceAtMost(2.999f); androidx.compose.ui.graphics.lerp(t[q.toInt()], t[q.toInt() + 1], q - q.toInt()) } }.toTypedArray()
        val aire = Path().apply { addPath(ligne); lineTo(v.last().first * size.width, size.height); lineTo(v.first().first * size.width, size.height); close() }
        // Le fond suit les mêmes couleurs, et s'éteint vers le bas.
        drawIntoCanvas { it.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), androidx.compose.ui.graphics.Paint()) }
        drawPath(aire, Brush.horizontalGradient(*teintes))
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .5f), Color.Transparent)), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        drawIntoCanvas { it.restore() }
        drawPath(ligne, Brush.horizontalGradient(*teintes), style = androidx.compose.ui.graphics.drawscope.Stroke(2.2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        point?.let { u -> val x = u * size.width; drawLine(TenueSport.texte.copy(alpha = .6f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()) }
    }
}
private val TEINTES_MESURE = listOf(Color(0xFF62B6EA), Color(0xFF4FC8BD), Color(0xFFE2A94A), Color(0xFFFF6B2C))

internal class Quatre(val titre: String, val valeur: String, val unite: String? = null, val c: Color = TenueSport.texte)

/** Des mesures côte à côte, [n] par ligne (deux par ligne pour quatre sur un écran déplié). */
@Composable
internal fun Cases(l: List<Quatre>, n: Int) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    // Quatre durées ne tiennent pas sur une moitié d'écran déplié, ni sur un téléphone étroit : deux par deux.
    val par = if (n == 4 && (LocalDeplie.current || maxWidth < 330.dp)) 2 else n
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) { for (p in l.chunked(par)) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(9.dp)) {
        for (x in p) CaseMesure(x.titre, x.valeur, Modifier.weight(1f).fillMaxHeight(), x.unite, x.c); repeat(if (n == 4) par - p.size else if (l.size > par) par - p.size else 0) { Spacer(Modifier.weight(1f)) }
    } }
}

@Composable
private fun MotDIgor207(m: MotIgor) {
    val f = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().drawBehind { ombreBoite(Color(0xAA0C1220), 5.dp.toPx(), 6.dp.toPx(), 14.dp.toPx(), 0f, 18.dp.toPx()) }.clip(f)
        .background(work.igor.theme.degradeEnBiais(145f, Color(0xFF1B2A40), Color(0xFF131A2A))).drawBehind { drawRect(TenueSport.sarcelle, size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)) }.padding(horizontal = 17.dp, vertical = 15.dp)) {
        TitreSport("Le mot d'Igor", TenueSport.sarcelle, 16.sp); Courant(m.texte, TenueSport.texte, 15.sp)
        if ("montre" in m.sources) Courant("D'après les mesures de votre montre", TenueSport.sourd, 13.5.sp)
    }
}
