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

/**
 * La carte Igor Sport du croquis 178 (planches A, B et C), avec ses données et à sa taille (412 × 892). La carte elle-même
 * est redessinée ici (Mapbox ne tourne pas dans ces essais) : son fond, et par-dessus les vraies images d'épingles et les
 * vraies couleurs, largeurs et motifs de `commun`, posés aux places du croquis.
 */
class CapturesCarteSportChoisi {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(
        screenWidth = 824, screenHeight = 1784, xdpi = 320, ydpi = 320, density = com.android.resources.Density.XHIGH, softButtons = false))
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    private object Actions : ActionsExplorer {
        override fun parlerAIgor() {}
        override fun maison() {}
        override fun montrePossible() = true
    }

    private fun quand(jour: Int, h: Int) = java.time.ZonedDateTime.of(2026, 12, jour, h, 0, 0, 0, java.time.ZoneId.of("Europe/Paris")).toInstant().toEpochMilli()

    private fun etat(): ExplorerEtat {
        val onze = quand(19, 11)
        val e = ExplorerEtat(ReglagesCarte(mode = ModeCarte.SPORT), horloge = { onze })
        e.carte.lumiereMontree(Eclairage.NUIT)
        e.sport.donnees.value = DonneesSport(
            collection = CollectionSommets(emptyList(), 41, 23, 0, false, objectif = 50), territoire = null, casier = emptyList(), energie = 78,
            heures = (0..23).map { Temps(onze + it * 3_600_000L, 12.0, if (it in 3..5) 1 else 61, pluieProba = if (it in 3..5) 0 else 80) },
        )
        return e
    }

    @Composable
    private fun Ecran(e: ExplorerEtat, regard: work.igor.explorer.ecrans.sport.appli.RegardSport = work.igor.explorer.ecrans.sport.appli.RegardSport(work.igor.explorer.ecrans.sport.appli.PlaceVolet.RABATTU), carte: DrawScope.() -> Unit) = CarteSportEnCadre(e, regard, Actions) {
        Canvas(Modifier.fillMaxSize()) { carte() }
    }

    private class Groupe(val x: Float, val y: Float, val n: String, val parts: Map<FamilleSport, Int>)
    private val tous = listOf(
        Groupe(196f, 222f, "128", mapOf(FamilleSport.RANDO to 4, FamilleSport.VELO to 2, FamilleSport.COURSE to 1, FamilleSport.SKI to 1)),
        Groupe(92f, 250f, "46", mapOf(FamilleSport.VELO to 5, FamilleSport.RANDO to 2, FamilleSport.KAYAK to 1)),
        Groupe(300f, 330f, "212", mapOf(FamilleSport.RANDO to 3, FamilleSport.SKI to 3, FamilleSport.COURSE to 1, FamilleSport.VELO to 1)),
        Groupe(170f, 470f, "37", mapOf(FamilleSport.RANDO to 4, FamilleSport.COURSE to 2, FamilleSport.KAYAK to 2)),
        Groupe(320f, 560f, "89", mapOf(FamilleSport.RANDO to 5, FamilleSport.VELO to 2, FamilleSport.SKI to 1)),
        Groupe(110f, 700f, "18", mapOf(FamilleSport.KAYAK to 4, FamilleSport.RANDO to 4)),
        Groupe(262f, 760f, "64", mapOf(FamilleSport.RANDO to 6, FamilleSport.VELO to 2)),
    )

    /** Planche A : tout. */
    @Test fun carteTout() = paparazzi.snapshot { Ecran(etat()) { fond(loin = true); tous.forEach { groupe(it, null) } } }

    /** Planche A : la randonnée choisie ; les groupes ne comptent plus qu'elle. */
    @Test fun carteRando() = paparazzi.snapshot {
        val e = etat().also { it.sport.filtre(FamilleSport.RANDO) }
        Ecran(e) { fond(loin = true); tous.zip(listOf("64", "11", "80", "19", "56", "9", "48")).forEach { (g, n) -> groupe(Groupe(g.x, g.y, n, emptyMap()), FamilleSport.RANDO) } }
    }

    /** Planche B : une piste. */
    @Test fun pisteChoisie() = paparazzi.snapshot {
        // 2,8 km, du haut vers le bas ; la remontée la plus proche a son arrivée près du haut.
        val p = Piste("w1", "Le Grand Couloir", Piste.Sorte.ALPIN, Piste.Niveau.ROUGE, "", listOf((0..20).map { PointGeo(45.1252 - it * 0.00126, 6.0) }))
        val r = Piste("w2", "Télésiège des Crêtes", Piste.Sorte.REMONTEE, Piste.Niveau.AUCUN, "telesiege", listOf(listOf(PointGeo(45.1, 6.001), PointGeo(45.1255, 6.001))))
        val e = etat()
        e.sentiers.pistes.value = listOf(p, r)
        e.sport.choisis(ChoixSport.UnePiste(p)); e.sport.ouvreFiche()
        Ecran(e, work.igor.explorer.ecrans.sport.appli.RegardSport(work.igor.explorer.ecrans.sport.appli.PlaceVolet.MONTE)) {
            fond()
            trait("M318 220c-50 90-150 190-240 320", Color(0x57ECE7DE), 2f, StrokeCap.Butt, floatArrayOf(3f, 6f))
            trace("M300 230c-30 40-70 50-90 90s10 70-20 110-80 40-100 90", TracesSport.piste(p), 300f, 230f)
            epingle(300f, 230f, StyleDepartsSport.nomEpingleChoisie("ski", false))
        }
    }

    /** Planche B : un trail. */
    @Test fun trailChoisi() = trail(complete = false)

    /** La fiche se lit encore : le bouton le dit, sans orange sali. */
    @Test fun departEnLecture() = paparazzi.snapshot {
        val e = etat()
        e.sport.choisis(DepartCourse("osm-r7", "Boucle des Vals", SportCourse.VTT, 35.6, null, true, true, PointGeo(45.1, 5.8), 4.2, null, "", "osm", "vtt"))
        e.sport.ouvreFiche()
        Ecran(e, work.igor.explorer.ecrans.sport.appli.RegardSport(work.igor.explorer.ecrans.sport.appli.PlaceVolet.POSE)) { fond() }
    }

    /** Un GR : ses deux traits peints dans la feuille, son tracé blanc et rouge, loin d'ici. */
    @Test fun grChoisi() = rando("Tour des Puys", "gr")
    @Test fun prChoisi() = rando("Boucle des Moulins", "pr")
    private fun rando(nom: String, balise: String) = paparazzi.snapshot {
        val e = etat(); val pts = (0..40).map { PointGeo(45.1 + it * 0.001, 5.8) }
        e.sport.choisis(DepartCourse("osm-r8", nom, SportCourse.RANDONNEE, 49.6, 1072.0, true, true, pts[0], 308.6, null, "x", "osm", balise))
        e.sport.fiche.value = FicheCourse("osm-r8", nom, pts, profil(), 1072.0, 1072.0, 686, emptyList(), true, true, listOf("© OpenStreetMap"), "x", balise)
        e.sport.ouvreFiche()
        Ecran(e, work.igor.explorer.ecrans.sport.appli.RegardSport(work.igor.explorer.ecrans.sport.appli.PlaceVolet.MONTE)) {
            fond()
            trace("M110 440c-40-60-20-140 40-170s130-30 160 30 10 130-50 160-110 20-150-20z", TracesSport.course(FamilleSport.RANDO, pts, balise = balise), 110f, 440f)
            epingle(110f, 440f, StyleDepartsSport.nomEpingleChoisie("rando", false))
        }
    }

    /** « Carte » : le tracé reste sur la carte entière, avec sa petite carte. */
    @Test fun trailRange() = trail(complete = false, range = true)

    /** Le même, le volet tiré : les montées et la suite. */
    @Test fun trailFicheComplete() = trail(complete = true)

    private fun trail(complete: Boolean, range: Boolean = false) = paparazzi.snapshot {
        val e = etat()
        val pts = (0..40).map { PointGeo(45.1 + it * 0.001, 5.8) }
        e.sport.choisis(DepartCourse("osm-r12", "Les Crêtes", SportCourse.TRAIL, 14.2, 1120.0, true, true, PointGeo(45.1, 5.8), 4.2, 125, "jaune", "osm"))
        e.sport.fiche.value = FicheCourse("osm-r12", "Les Crêtes", pts, profil(), 1120.0, 1110.0, 1904, emptyList(), true, true, listOf("© OpenStreetMap", "IGN"), "jaune")
        e.sport.fantomeS.value = 6720
        e.sport.ouvreFiche()
        if (range) e.sport.reduis()
        Ecran(e, if (range) enGrand() else work.igor.explorer.ecrans.sport.appli.RegardSport(if (complete) work.igor.explorer.ecrans.sport.appli.PlaceVolet.MONTE else work.igor.explorer.ecrans.sport.appli.PlaceVolet.POSE)) {
            fond()
            trace("M110 440c-40-60-20-140 40-170s130-30 160 30 10 130-50 160-110 20-150-20z", TracesSport.course(FamilleSport.COURSE, pts), 110f, 440f)
            epingle(110f, 440f, StyleDepartsSport.nomEpingleChoisie("course", false))
        }
    }

    /** Planche B : une de mes séances, dans aucune base. */
    @Test fun seanceChoisie() = paparazzi.snapshot {
        val pts = (0..40).map { PointGeo(45.1 + it * 0.001, 5.8) }
        val e = etat()
        e.sport.choisis(ChoixSport.Seance(SeanceCarte("s1", FamilleSport.COURSE, quand(18, 10), pts[0], pts)))
        val r = SeanceResume("s1", "trail", quand(18, 10), 6531, distanceM = 14_200.0, dPlus = 1120.0, allureMoyS = 460, fitId = "f1", activite = "trail")
        e.sport.seanceLue.value = SeanceDetail(Seance("s1", "trail", quand(18, 10), 6531, flux = Flux(t = pts.indices.toList(), lat = pts.map { it.lat }, lon = pts.map { it.lon }, alt = profil())), r)
        e.sport.ouvreFiche()
        Ecran(e, work.igor.explorer.ecrans.sport.appli.RegardSport(work.igor.explorer.ecrans.sport.appli.PlaceVolet.POSE)) {
            fond()
            trace("M130 430c-50-40-60-120-10-170s120-60 170-20 60 110 20 160-130 70-180 30z", TracesSport.seance(pts), 130f, 430f)
            epingle(130f, 430f, StyleDepartsSport.nomEpingleChoisie("course", true))
        }
    }

    /** Planche C : la couleur de chaque sport (épingle, faite, choisie, neutre, groupe) et les tracés que le lot 1 sait dire. */
    @Test fun couleurs() = paparazzi.snapshot {
        fun piste(n: Piste.Niveau, s: Piste.Sorte = Piste.Sorte.ALPIN) = TracesSport.piste(Piste("p", "", s, n, "", listOf(emptyList())))
        val noms = FamilleSport.entries.map { it.nom to TracesSport.course(it, emptyList()) } + listOf(
            "Piste verte" to piste(Piste.Niveau.VERT), "Piste bleue" to piste(Piste.Niveau.BLEU), "Piste rouge" to piste(Piste.Niveau.ROUGE), "Piste noire" to piste(Piste.Niveau.NOIR),
            "GR" to TracesSport.course(FamilleSport.RANDO, emptyList(), balise = "gr"), "GR de Pays" to TracesSport.course(FamilleSport.RANDO, emptyList(), balise = "grp"),
            "PR" to TracesSport.course(FamilleSport.RANDO, emptyList(), balise = "pr"), "Balisage bleu" to TracesSport.course(FamilleSport.RANDO, emptyList(), balise = "bleu"),
            "Ski de fond" to piste(Piste.Niveau.BLEU, Piste.Sorte.FOND), "Ski de rando" to piste(Piste.Niveau.AUCUN, Piste.Sorte.RANDO), "Ma séance" to TracesSport.seance(emptyList()))
        Column(Modifier.fillMaxSize().background(Color(0xFF0A1020)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            FamilleSport.entries.forEach { f ->
                Canvas(Modifier.size(380.dp, 66.dp)) {
                    listOf(StyleDepartsSport.nomEpingle(f.cle, false), StyleDepartsSport.nomEpingle(f.cle, true), StyleDepartsSport.nomEpingleChoisie(f.cle, false),
                        StyleDepartsSport.nomEpingleNeutre(f.cle)).forEachIndexed { i, n -> epingle(40f + i * 70f, 60f, n, d = density) }
                    groupe(Groupe(330f, 25f, "64", emptyMap()), f, density)
                }
            }
            noms.forEach { (nom, t) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Canvas(Modifier.size(180.dp, 30.dp)) { trace("M8 22c30 -18 60 -18 90 -6s50 8 76 -8", t, null, null, density) }
                    Courant(nom, Color(0xFFECE7DE), 14.sp)
                }
            }
        }
    }

    private fun profil() = (0..40).map { i ->
        // La courbe du croquis : elle monte, redescend un peu, remonte et finit.
        val x = i / 40.0
        900.0 + 700 * (0.9 * kotlin.math.exp(-((x - 0.36) * (x - 0.36)) / 0.045) + 0.8 * kotlin.math.exp(-((x - 0.8) * (x - 0.8)) / 0.03))
    }

    /* ----- la carte du croquis ----- */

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

    /** L'image d'une épingle, sa pointe au sol en ([x], [y]). */
    private fun DrawScope.epingle(x: Float, y: Float, nom: String, alpha: Float = 1f, d: Float = echelle()) {
        val b = EpinglesSport.image(nom, density)!!
        val sol = b.height - StyleDepartsSport.MARGE_SOL_DP.toFloat() * density
        drawImage(b.asImageBitmap(), Offset(x * d - b.width / 2f, y * d - sol), alpha)
    }

    /** Un groupe, sa tête centrée en ([Groupe.x], [Groupe.y]), son nombre écrit comme par la carte. */
    private fun DrawScope.groupe(g: Groupe, filtre: FamilleSport?, d: Float = echelle()) {
        epingle(g.x, g.y + StyleDepartsSport.TETE_GROUPE_DP.toFloat(), StyleDepartsSport.nomGroupe(AnneauSport.cle(if (filtre == null) g.parts else mapOf(filtre to 1)), false), d = d)
        drawIntoCanvas {
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = -1; textSize = 14f * density; textAlign = android.graphics.Paint.Align.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD }
            it.nativeCanvas.drawText(g.n, g.x * d, g.y * d + 5f * density, p)
        }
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
