package work.igor.explorer.ecrans

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.AnneauSport
import work.igor.commun.explorer.DepartCourse
import work.igor.commun.explorer.DonneesSport
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.FicheCourse
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.MotifTrace
import work.igor.commun.explorer.Piste
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.SeanceCarte
import work.igor.commun.explorer.SportCourse
import work.igor.commun.explorer.StationSki
import work.igor.commun.explorer.StationsSki
import work.igor.commun.explorer.StyleDepartsSport
import work.igor.commun.explorer.TraceChoisi
import work.igor.commun.explorer.TracesSport
import work.igor.commun.montre.CollectionSommets
import work.igor.connect.contrat.Flux
import work.igor.connect.contrat.Seance
import work.igor.connect.contrat.Temps
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.montre.SeanceResume
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ChoixSport
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.sport.Courant
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.EpinglesSport

/** Croquis 188 : choisir sa station, son domaine seul, trié par couleur, une piste touchée, les légendes. La carte est redessinée comme au croquis ; données inventées. */
class CapturesStationSki {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(
        screenWidth = 824, screenHeight = 1784, xdpi = 320, ydpi = 320, density = com.android.resources.Density.XHIGH, softButtons = false))
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    private object Actions : ActionsExplorer {
        override fun parlerAIgor() {}
        override fun maison() {}
        override fun montrePossible() = false
    }
    private val ici = PointGeo(45.2, 5.7)
    private fun st(id: String, nom: String, alpin: Int, fond: Int) = StationSki(id, nom, ici, alpin, fond, listOf(ici, PointGeo(45.3, 5.8)))
    private val liste = listOf(st("w1", "Val des Crêtes", 82, 0), st("w2", "Les Trois Combes", 31, 0), st("w3", "Col du Loup", 12, 3), st("w4", "Plateau Blanc", 0, 6))
    private val haut = PointGeo(45.1252, 6.0)
    private val couloir = Piste("w100", "Le Grand Couloir", Piste.Sorte.ALPIN, Piste.Niveau.ROUGE, "", listOf((0..20).map { PointGeo(45.1252 - it * 0.00126, 6.0) }))
    private val domaine = listOf(couloir, Piste("r0", "Télésiège des Crêtes", Piste.Sorte.REMONTEE, Piste.Niveau.AUCUN, "telesiege", listOf(listOf(PointGeo(45.1, 6.0), haut)))) +
        listOf(Piste.Niveau.VERT to 21, Piste.Niveau.BLEU to 34, Piste.Niveau.ROUGE to 18, Piste.Niveau.NOIR to 8).flatMap { (n, k) -> (1..k).map { Piste("$n$it", "", Piste.Sorte.ALPIN, n, "", listOf(listOf(haut, ici))) } } +
        (1..23).map { Piste("r$it", "", Piste.Sorte.REMONTEE, Piste.Niveau.AUCUN, "", listOf(listOf(ici, PointGeo(44.0, 6.0)))) }

    private fun etat(filtre: FamilleSport, station: Boolean): ExplorerEtat {
        val onze = java.time.ZonedDateTime.of(2026, 12, 19, 11, 0, 0, 0, java.time.ZoneId.of("Europe/Paris")).toInstant().toEpochMilli()
        val e = ExplorerEtat(ReglagesCarte(mode = ModeCarte.SPORT), horloge = { onze })
        e.carte.lumiereMontree(Eclairage.NUIT)
        e.carte.recoitPosition(work.igor.explorer.ecrans.carte.PositionCarte(ici, null, null, 5.0, onze))
        e.sport.donnees.value = DonneesSport(collection = CollectionSommets(emptyList(), 41, 23, 0, false, objectif = 50), territoire = null, casier = emptyList(), energie = 78,
            heures = (0..23).map { Temps(onze + it * 3_600_000L, 12.0, if (it in 3..5) 1 else 61, pluieProba = if (it in 3..5) 0 else 80) })
        e.sport.filtre(filtre)
        e.sport.ski.liste.value = liste; e.sport.ski.mienne.value = "w1"
        if (station) { e.sport.ski.choisis(liste[0]); e.sport.ski.domaine.value = domaine }
        return e
    }

    @Composable
    private fun Ecran(e: ExplorerEtat, regard: work.igor.explorer.ecrans.sport.appli.RegardSport = enGrand(), carte: DrawScope.() -> Unit) = CarteSportEnCadre(e, regard, Actions) { Canvas(Modifier.fillMaxSize()) { carte() } }

    @Test fun choisirLaStation() = paparazzi.snapshot {
        Ecran(etat(FamilleSport.SKI, false)) { fond(loin = true); listOf(165f to 272f, 111f to 376f, 229f to 556f, 135f to 726f).zip(liste).forEach { (p, s) -> station(p.first, p.second, s) } }
    }
    @Test fun domaineSeul() = paparazzi.snapshot { Ecran(etat(FamilleSport.SKI, true)) { fond(); pistes(emptySet()); departs(false) } }
    /** Croquis 189, planche B : un départ à trois pistes touché, puis la liste. */
    private val nommees = listOf(Triple("Les Myrtilles", Piste.Niveau.BLEU, 3100 to 420), Triple("Le Balcon", Piste.Niveau.BLEU, 2400 to 380), Triple("Le Grand Couloir", Piste.Niveau.ROUGE, 2800 to 640),
        Triple("La Grande Traversée", Piste.Niveau.BLEU, 5200 to 710), Triple("Le Retour village", Piste.Niveau.VERT, 4100 to 300), Triple("L'Aigle", Piste.Niveau.NOIR, 1500 to 560))
        .mapIndexed { i, (n, c, m) -> Piste("p$i", n, Piste.Sorte.ALPIN, c, "", listOf(listOf(haut, PointGeo(haut.lat - m.first / 111_195.0, 6.0)))) to (2140.0 to 2140.0 - m.second) }
    private fun nomme(): ExplorerEtat = etat(FamilleSport.SKI, true).also { e ->
        val reste = domaine.filter { it.id != "w100" && it.sorte == Piste.Sorte.ALPIN }.groupBy { it.niveau }.flatMap { (n, l) -> l.drop(nommees.count { it.first.niveau == n } - if (n == Piste.Niveau.ROUGE) 1 else 0) }
        e.sport.ski.domaine.value = nommees.map { it.first } + reste.mapIndexed { i, p -> p.copy(nom = "Zone $i", traces = listOf(listOf(PointGeo(44.0 + i * 0.01, 6.0), PointGeo(44.001 + i * 0.01, 6.0)))) } + domaine.filter { it.sorte == Piste.Sorte.REMONTEE }
        e.sport.ski.altitudes.value = nommees.associate { (p, z) -> p.id to z }
    }
    @Test fun departAPlusieurs() = paparazzi.snapshot {
        val e = nomme(); e.sport.ski.ouvreDepart(work.igor.commun.explorer.DepartPistes("p0", haut, nommees.take(3).map { it.first }))
        Ecran(e) { fond(); pistes(setOf(Piste.Niveau.BLEU, Piste.Niveau.ROUGE)); departs(true) }
    }
    @Test fun listeDesPistes() = paparazzi.snapshot { val e = nomme(); e.sport.ski.ouvreListe(); Ecran(e) { fond(); pistes(emptySet()); departs(false) } }

    private fun DrawScope.departs(touche: Boolean) {
        val (v, b, r, n) = listOf(Piste.Niveau.VERT, Piste.Niveau.BLEU, Piste.Niveau.ROUGE, Piste.Niveau.NOIR)
        for ((p, l) in listOf((206f to 214f) to listOf(b, b, r), (330f to 250f) to listOf(b, n), (96f to 372f) to listOf(v), (300f to 420f) to listOf(v), (96f to 262f) to listOf(r))) {
            val i = EpinglesSport.image(work.igor.commun.explorer.DepartsPistes.image(l, touche && l.size == 3), density)!!; val d = echelle()
            drawImage(i.asImageBitmap(), Offset(p.first * d - i.width / 2f, p.second * d - i.height / 2f))
        }
    }

    @Test fun trieParCouleur() = paparazzi.snapshot {
        val e = etat(FamilleSport.SKI, true); e.sport.ski.bascule(Piste.Niveau.ROUGE); e.sport.ski.bascule(Piste.Niveau.NOIR)
        Ecran(e) { fond(); pistes(setOf(Piste.Niveau.ROUGE, Piste.Niveau.NOIR)) }
    }
    @Test fun pisteTouchee() = paparazzi.snapshot {
        val e = etat(FamilleSport.SKI, true)
        e.sport.choisis(ChoixSport.UnePiste(couloir)); e.sport.ouvreFiche()
        e.sport.altitudesPiste.value = (0..40).map { 2000.0 - 640 * (it / 40.0) }
        Ecran(e, work.igor.explorer.ecrans.sport.appli.RegardSport(work.igor.explorer.ecrans.sport.appli.PlaceVolet.POSE)) { fond(); remontees(0.3f); trace(PISTES[5].second, TracesSport.piste(couloir), 206f, 214f) }
    }
    @Test fun legendeSki() = legende(FamilleSport.SKI)
    @Test fun legendeRando() = legende(FamilleSport.RANDO)
    @Test fun legendeTout() = paparazzi.snapshot { val e = etat(FamilleSport.RANDO, false); e.sport.filtre(null); Ecran(e, enGrand(work.igor.explorer.ecrans.sport.appli.DessusSport.LEGENDE)) { fond(loin = true) } }
    private fun legende(f: FamilleSport) = paparazzi.snapshot { val e = etat(f, false); Ecran(e, enGrand(work.igor.explorer.ecrans.sport.appli.DessusSport.LEGENDE)) { fond(loin = true) } }

    /* ----- le domaine du croquis, aux couleurs et largeurs de `commun` ----- */
    private val PISTES = listOf(Piste.Niveau.VERT to "M96 372c40 40 60 90 104 130s20 60 26 92", Piste.Niveau.VERT to "M300 420c-20 40-50 60-56 100s-10 50-14 74",
        Piste.Niveau.BLEU to "M206 214c-50 40-40 80-84 104s-30 40-26 54", Piste.Niveau.BLEU to "M206 214c40 50 20 90 60 130s40 50 34 76", Piste.Niveau.BLEU to "M330 250c20 60-10 110-30 170",
        Piste.Niveau.ROUGE to "M206 214c-6 60 24 100 0 160s10 150 24 220", Piste.Niveau.ROUGE to "M96 262c-20 50 20 70 0 110", Piste.Niveau.NOIR to "M330 250c-60 40-50 90-86 130s-10 90-14 130")
    private fun DrawScope.remontees(force: Float) = listOf("M226 600L206 214", "M96 372L206 214", "M300 420L330 250", "M232 596L300 420")
        .forEach { trait(it, Color(236 / 255f, 231 / 255f, 222 / 255f, force), 1.6f, tirets = floatArrayOf(2f, 5f)) }
    private fun DrawScope.pistes(filtre: Set<Piste.Niveau>) {
        remontees(if (filtre.isEmpty()) 0.5f else 0.32f)
        PISTES.filter { filtre.isNotEmpty() && it.first !in filtre }.forEach { trait(it.second, Color(0x4296A5C3), 2.5f) }
        PISTES.filter { filtre.isEmpty() || it.first in filtre }.forEach { (n, d) ->
            trace(d, TracesSport.piste(Piste("", "", Piste.Sorte.ALPIN, n, "", emptyList())).copy(largeur = if (filtre.isEmpty()) StationsSki.LARGEUR else StationsSki.LARGEUR_TRIEE), null, null)
        }
    }
    private fun DrawScope.station(x: Float, y: Float, s: StationSki) {
        val nom = kotlinx.serialization.json.Json.parseToJsonElement(StationsSki.epingles(listOf(s))).toString().substringAfter("\"image\":\"").substringBefore("\"").replace("\\n", "\n")
        val b = EpinglesSport.image(nom, density)!!; val d = echelle()
        drawImage(b.asImageBitmap(), Offset(x * d - StyleDepartsSport.SOL_STATION_DP.toFloat() * density, y * d - b.height + StyleDepartsSport.MARGE_SOL_DP.toFloat() * density))
    }

    /** Un chemin SVG du croquis (412 × 892), étiré à l'écran comme lui ; les traits gardent leur largeur. */
    private fun DrawScope.chemin(d: String, k: Float = echelle()): Path = PathParser().parsePathString(d).toPath().also {
        it.transform(androidx.compose.ui.graphics.Matrix().apply { scale(k, k) })
    }
    private fun DrawScope.echelle() = size.width / 412f

    private fun DrawScope.trait(d: String, c: Color, l: Float, bout: StrokeCap = StrokeCap.Round, tirets: FloatArray? = null, k: Float = echelle()) =
        drawPath(chemin(d, k), c, style = Stroke(l * k, cap = bout, join = StrokeJoin.Round, pathEffect = tirets?.let { t -> PathEffect.dashPathEffect(FloatArray(t.size) { t[it] * k }) }))

    private fun couleur(c: String): Color = if (c.startsWith("#")) Color(android.graphics.Color.parseColor(c))
        else c.removePrefix("rgba(").removeSuffix(")").split(",").map(String::toFloat).let { (r, g, b, a) -> Color(r / 255, g / 255, b / 255, a) }

    /** Le tracé choisi, trait par trait comme les calques « sport-choisi-… » de `commun`. */
    private fun DrawScope.trace(d: String, t: TraceChoisi, x: Float?, y: Float?, k: Float = echelle()) {
        val c = couleur(t.couleur); val l = t.largeur.toFloat()
        if (t.lueur) for (i in 1..6) trait(d, c.copy(alpha = 0.05f), l + 3f * i, k = k)
        trait(d, couleur(t.lisere), l + t.lisereDp.toFloat(), k = k)
        t.fond?.let { trait(d, couleur(it), l, k = k) }
        when (t.motif) {
            MotifTrace.PLEIN -> trait(d, c, l, k = k)
            MotifTrace.TIRETS -> trait(d, c, l, StrokeCap.Butt, floatArrayOf(1.5f * l, l), k)
            MotifTrace.POINTS -> trait(d, c, l, tirets = floatArrayOf(0.2f * l, 1.4f * l), k = k)
        }
        if (x != null && y != null) drawCircle(Color.White, 5f * k, Offset(x * k, y * k))
    }

    /** Le fond du croquis : la nuit, un fleuve, deux routes ([loin] : la planche A, vue de plus haut). */
    private fun DrawScope.fond(loin: Boolean = false) {
        drawRect(Color(0xFF0C1322))
        val route = Color(0x1AECE7DE); val eau = Color(0xFF182C52)
        if (loin) {
            trait("M-20 300c80-30 150 30 230 10s120-70 220-40", eau, 14f); trait("M120 -10c10 120 80 200 60 330s-90 220-70 380 60 150 50 210", eau, 7f)
            trait("M-10 560c140-50 280-20 430-90", route, 3f); trait("M300 -10c-40 190-20 380-90 560s-40 250-80 350", route, 3.5f)
            trait("M-10 210c120 40 250 20 430-30", route, 2f); trait("M40 892c40-120 150-180 380-200", route, 2f)
        } else {
            // L'ombrage doux du relief.
            fun tache(c: Color, x: Float, y: Float, r: Float) = scale(1f, size.height / size.width, Offset(size.width * x, size.height * y)) {
                val o = Offset(size.width * x, size.height * y)
                drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), o, size.width * r), size.width * r, o)
            }
            tache(Color(0x297896DC), 0.7f, 0.26f, 0.46f); tache(Color(0x6B000000), 0.18f, 0.58f, 0.4f)
            trait("M-20 505c90-40 170 20 260 10s130-50 190-40", eau, 12f)
            trait("M330 -10c-30 160-130 230-150 380s20 180-20 300", route, 5f); trait("M-10 150c120 20 260 0 430-50", route, 3f)
        }
    }
}
