package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.DemandePhrase
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.GeoException
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.Sentiers
import work.igor.commun.explorer.TrajetEnCoursInfo
import work.igor.commun.explorer.TrajetLocal
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.basculeModeTransport
import work.igor.explorer.ecrans.etat.LiaisonCarte
import work.igor.explorer.ecrans.etat.LiaisonTrajets
import work.igor.explorer.ecrans.etat.MemoireEnRam
import work.igor.explorer.ecrans.etat.MoteurChercher
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.explorer.ecrans.etat.ModeExplorer
import work.igor.explorer.ecrans.etat.Panneau

/** igor-geo, joué : une réponse par chemin (le premier qui commence pareil), chaque demande notée. */
class GeoTrajets(val reponses: MutableMap<String, String> = mutableMapOf()) : Geo {
    override val base = "https://igor.exemple/site/app/geo/"
    val demandes = mutableListOf<String>()
    val corps = mutableListOf<JsonElement>()
    var octets: ByteArray? = byteArrayOf(1, 2, 3)
    /** Le refus du site pour tout (un rôle sans l'accès « tout »…). */
    var refus: GeoException? = null

    private fun reponse(chemin: String, p: Map<String, String>): JsonElement {
        val cle = chemin + if (p.isEmpty()) "" else "?" + p.entries.joinToString("&") { "${it.key}=${it.value}" }
        demandes += cle
        refus?.let { throw it }
        val r = reponses.entries.firstOrNull { cle.startsWith(it.key) }?.value ?: throw GeoException(404, "pas de réponse pour $cle")
        return Json.parseToJsonElement(r)
    }
    override suspend fun get(chemin: String, parametres: Map<String, String>) = reponse(chemin, parametres)
    override suspend fun post(chemin: String, corps: JsonElement): JsonElement { this.corps += corps; return reponse(chemin, emptyMap()) }
    override suspend fun appel(service: String, donnees: JsonObject) = reponse("call/$service", emptyMap()) as JsonObject
    override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? { demandes += "$chemin?${parametres["id"]}"; return octets }
    override fun entetes(methode: String, url: String): Map<String, String>? = null
}

@OptIn(ExperimentalCoroutinesApi::class)
class TrajetsEtatTest {
    private val defense = PointGeo(48.892, 2.238)
    private val cam = CameraCarte(defense, 14.0, 0.0, 0.0)

    private val LIGNES = """{"ok":true,"data":{"lines":[{"type":"Feature","geometry":{"type":"LineString","coordinates":[[2.2,48.89],[2.3,48.88]]},"properties":{"id":"r1","mode":"rer","ref":"A","colour":"#E2231A"}}],
        "stations":[{"type":"Feature","geometry":{"type":"Point","coordinates":[2.238,48.892]},"properties":{"mode":"rer","colour":"#E2231A","badge":"A","refs":"A 1","lines":"[[\"rer\",\"A\",\"#E2231A\"],[\"subway\",\"1\",\"#FFCD00\"]]"}}]}}"""
    private val PASSAGES = """{"ok":true,"enabled":true,"stop":{"id":"stop_area:IDFM:71517","name":"La Défense"},"source":"prim",
        "departures":[{"mode":"RER","line":"A","color":"#E2231A","text_color":"#FFFFFF","direction":"Cergy-le-Haut","time":"17:45","min":3,"realtime":true,"delay":0}],"disruptions":[]}"""

    private fun TestScope.lance(e: ExplorerEtat, c: CarteFactice, g: Geo?, enCours: MutableStateFlow<TrajetEnCoursInfo?> = MutableStateFlow(null),
                                locaux: () -> List<TrajetLocal> = { emptyList() }, demande: (suspend (DemandePhrase) -> String?)? = null, maintenant: () -> Long = { 1_764_780_000_000 }) {
        backgroundScope.launch { LiaisonCarte(e, c, maintenant, { 12 }).suis() }
        backgroundScope.launch { LiaisonTrajets(e, g, c, maintenant, { 400 to 800 }, demande, locaux, enCours).suis() }
        runCurrent()
    }

    // --- transports ---
    @Test fun `the transport layer asks the view's squares, draws lines and stations, asks a pending square again`() = runTest {
        val g = GeoTrajets(mutableMapOf("transit/lines" to LIGNES.replace("\"ok\":true,", "\"ok\":true,\"pending\":true,")))
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.TRANSPORTS)))
        val c = CarteFactice()
        lance(e, c, g, maintenant = { testScheduler.currentTime })
        c.glisse(cam); advanceTimeBy(400); runCurrent()
        val n = g.demandes.count { it.startsWith("transit/lines?t=11/") }
        assertTrue(n >= 1)
        // Comme le site : la ligne dans sa couleur sur son liseré blanc, son numéro le long.
        c.lignes[Couche.TRANSPORTS_LIGNES]!!.single().let {
            assertEquals("#E2231A", it.couleur); assertEquals(Gares.LISERE, it.lisere); assertEquals("A", it.texte)
        }
        // La station : une épingle des transports (croquis 108 : la forme et la couleur de son mode), le pictogramme de son mode, pas
        // de bulle ni d'insigne, rien d'écrit dessous ; la gare dessinée devant les autres.
        c.points[Couche.TRANSPORTS_ARRETS]!!.single().let {
            // Croquis 159 B : la plaque (la lettre RER, sa ligne A ; de loin, une ligne), plus l'épingle.
            assertNull(it.forme); assertEquals("RER", it.plaque!!.lettre); assertEquals("A", it.plaque!!.pastilles.first().texte)
            assertNull(it.insigne); assertNull(it.rayonDp); assertNull(it.titre); assertEquals(Gares.ZOOM_GARES, it.zoomMin!!, 0.0)
            assertEquals(Gares.priorite("rer"), it.priorite!!, 0.0)
        }
        // Un carré qu'igor-geo relit encore (21 décembre : ses données gardées n'avaient que les bus) ne cache pas les
        // arrêts de Mapbox : ils restent tant qu'il n'est pas complet.
        assertTrue(e.transports.couverts.value.isEmpty())
        g.reponses["transit/lines"] = LIGNES
        advanceTimeBy(27_000); runCurrent()
        // Complet : les arrêts de Mapbox ne laissent la place que sous le carré d'igor-geo qui a ses stations.
        assertEquals(1, e.transports.couverts.value.size)
        assertEquals(e.transports.couverts.value, c.lieuxDuFond!!.third)
        assertTrue(g.demandes.count { it.startsWith("transit/lines") } > n)
        val m = g.demandes.size
        advanceTimeBy(60_000); runCurrent()
        assertEquals(m, g.demandes.size) // plus rien en attente : plus rien demandé
        e.carte.bascule(Calque.TRANSPORTS, false); runCurrent()
        assertTrue(c.lignes[Couche.TRANSPORTS_LIGNES]!!.isEmpty())
    }

    @Test fun `21 decembre - a gesture on the map no longer sends the transport lines and stops again at every frame`() = runTest {
        // La carte ramait : à chaque image d'un geste, toutes les lignes (leur largeur suit le zoom) et tous les arrêts
        // repartaient vers Mapbox. Pendant le geste, rien ne repart tant que le palier et la largeur arrondie ne changent pas ;
        // à la fin du geste, les arrêts de la vue s'ils ont changé, les lignes seulement si elles ont changé.
        val g = GeoTrajets(mutableMapOf("transit/lines" to LIGNES))
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.TRANSPORTS)))
        val c = CarteFactice()
        lance(e, c, g)
        c.glisse(cam); advanceTimeBy(400); runCurrent()
        assertEquals(1, c.lignes[Couche.TRANSPORTS_LIGNES]!!.size)
        val avant = c.journal.size
        // Un geste : vingt images, la carte glisse et zoome un peu (14,0 → 14,19).
        for (i in 1..20) { c.glisse(cam.copy(centre = PointGeo(defense.lat + i * 1e-5, defense.lon), zoom = 14.0 + i * 0.01)); advanceTimeBy(16); runCurrent() }
        val pendant = c.journal.drop(avant)
        assertEquals(0, pendant.count { it.startsWith("lignes TRANSPORTS_LIGNES") })
        assertEquals(0, pendant.count { it.startsWith("points TRANSPORTS_ARRETS") })
        advanceTimeBy(400); runCurrent()
        val apres = c.journal.drop(avant)
        assertEquals(0, apres.count { it.startsWith("lignes TRANSPORTS_LIGNES") })
        assertEquals(0, apres.count { it.startsWith("points TRANSPORTS_ARRETS") }) // les mêmes arrêts dans la vue : rien ne repart
        assertEquals(1, c.points[Couche.TRANSPORTS_ARRETS]!!.size)
        // Un vrai changement de zoom (une demi-unité) : les lignes repartent, plus larges.
        val l0 = c.lignes[Couche.TRANSPORTS_LIGNES]!!.single().largeurDp
        c.glisse(cam.copy(zoom = 15.0)); runCurrent()
        assertTrue(c.lignes[Couche.TRANSPORTS_LIGNES]!!.single().largeurDp > l0)
    }

    @Test fun `croquis 162 - hiding a transport mode hides its stations and lines, and the last mode cannot be hidden`() = runTest {
        val g = GeoTrajets(mutableMapOf("transit/lines" to LIGNES))
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.TRANSPORTS)))
        val c = CarteFactice()
        lance(e, c, g)
        c.glisse(cam); advanceTimeBy(400); runCurrent()
        assertEquals(1, c.lignes[Couche.TRANSPORTS_LIGNES]!!.size)
        assertEquals(1, c.points[Couche.TRANSPORTS_ARRETS]!!.size)
        // Seulement le bus : la ligne A du RER et sa gare s'en vont, sans relire igor-geo.
        val n = g.demandes.size
        e.chercher.couche.modesTransport.value = setOf(work.igor.commun.explorer.ModeTransport.BUS); runCurrent()
        assertTrue(c.lignes[Couche.TRANSPORTS_LIGNES]!!.isEmpty())
        assertTrue(c.points[Couche.TRANSPORTS_ARRETS]!!.isEmpty())
        assertEquals(n, g.demandes.size)
        // Le RER rallumé par sa puce : la gare et la ligne reviennent ; le bus éteint, le RER reste seul et ne s'éteint pas.
        e.basculeModeTransport(work.igor.commun.explorer.ModeTransport.RER_TRAIN); runCurrent()
        e.basculeModeTransport(work.igor.commun.explorer.ModeTransport.BUS); runCurrent()
        e.basculeModeTransport(work.igor.commun.explorer.ModeTransport.RER_TRAIN); runCurrent()
        assertEquals(setOf(work.igor.commun.explorer.ModeTransport.RER_TRAIN), e.chercher.couche.modesTransport.value)
        assertEquals(1, c.lignes[Couche.TRANSPORTS_LIGNES]!!.size)
        assertEquals(1, c.points[Couche.TRANSPORTS_ARRETS]!!.size)
        // Seul le métro montré : la gare (RER A + métro 1) devient une épingle de métro ; touchée, la fiche est celle du
        // métro montré (relecture : pas les passages du mode caché).
        e.basculeModeTransport(work.igor.commun.explorer.ModeTransport.METRO); runCurrent()
        e.basculeModeTransport(work.igor.commun.explorer.ModeTransport.RER_TRAIN); runCurrent()
        val p = c.points[Couche.TRANSPORTS_ARRETS]!!.single()
        c.touche(Couche.TRANSPORTS_ARRETS, p.id); runCurrent()
        assertEquals("subway", e.transports.station.value!!.mode)
        assertEquals(listOf("1"), e.transports.station.value!!.lignes.map { it.ref })
        // Les arrêts de Mapbox restent cachés sous le carré d'igor-geo, même filtré.
        assertTrue(e.transports.couverts.value.isNotEmpty())
    }

    @Test fun `stations go with the places (the Transports family), lines with the layer, nothing written under them`() = runTest {
        val g = GeoTrajets(mutableMapOf("transit/lines" to LIGNES))
        val e = ExplorerEtat(ReglagesCarte(calques = emptySet()))
        val c = CarteFactice()
        lance(e, c, g)
        // Le calque éteint : pas de lignes, mais les stations (famille « Transports » allumée) ; rien d'écrit dessous, de près
        // comme de loin (13 décembre : l'épingle du mode seule).
        for (z in listOf(12.0, 15.2, 15.5, 18.0)) {
            c.glisse(cam.copy(zoom = z)); advanceTimeBy(400); runCurrent()
            assertTrue(c.lignes[Couche.TRANSPORTS_LIGNES]!!.isEmpty())
            assertNull("zoom $z", c.points[Couche.TRANSPORTS_ARRETS]!!.single().titre)
        }
        // Plus haut que 12 (les gares au zoom des autres lieux) : plus de stations.
        c.glisse(cam.copy(zoom = 10.5)); advanceTimeBy(400); runCurrent()
        assertTrue(c.points[Couche.TRANSPORTS_ARRETS]!!.isEmpty())
        assertTrue(e.transports.couverts.value.isEmpty())
        // La famille éteinte, le calque allumé : les lignes seules.
        e.chercher.couche.eteintes.value = setOf(Famille.TRANSPORT)
        e.carte.bascule(Calque.TRANSPORTS, true)
        c.glisse(cam); advanceTimeBy(400); runCurrent()
        assertEquals(1, c.lignes[Couche.TRANSPORTS_LIGNES]!!.size)
        assertTrue(c.points[Couche.TRANSPORTS_ARRETS]!!.isEmpty())
        // Tout éteint : plus rien n'est demandé.
        e.carte.bascule(Calque.TRANSPORTS, false); runCurrent()
        val n = g.demandes.size
        c.glisse(cam.copy(zoom = 13.0)); advanceTimeBy(400); runCurrent()
        assertEquals(n, g.demandes.size)
    }

    /**
     * Petite couronne (13 décembre) : une station de métro au milieu de 800 arrêts de bus d'un même carreau. Elle reste
     * dessinée au zoom 15, et devant les bus ; aucun texte sous aucune épingle.
     */
    @Test fun `a metro among hundreds of buses stays drawn and on top`() = runTest {
        val rnd = java.util.Random(7)
        val bus = (0 until 800).joinToString(",") {
            // Tous dans l'écran (zoom 15, à plat : ± 310 m sur ± 630 m) : plus que le plafond, le métro parmi eux.
            val lon = defense.lon - 0.004 + rnd.nextDouble() * 0.008; val lat = defense.lat - 0.0055 + rnd.nextDouble() * 0.011
            """{"type":"Feature","geometry":{"type":"Point","coordinates":[$lon,$lat]},"properties":{"mode":"bus","colour":"#5a7d9a","badge":"${100 + it % 90}","refs":"${100 + it % 90} · 258","lines":"[[\"bus\",\"${100 + it % 90}\",\"#5a7d9a\"]]"}}"""
        }
        val metro = """{"type":"Feature","geometry":{"type":"Point","coordinates":[${defense.lon},${defense.lat + 0.004}]},"properties":{"mode":"subway","colour":"#FFCE00","badge":"M","refs":"1","lines":"[[\"subway\",\"1\",\"#FFCE00\"]]"}}"""
        // L'ordre d'igor-geo : le ferré d'abord ; ici, le métro au milieu des bus (deux carreaux mis bout à bout).
        val tuile = """{"ok":true,"data":{"lines":[],"stations":[${bus.substringBeforeLast("},{")}},$metro,{${bus.substringAfterLast("},{")}]}}"""
        val g = GeoTrajets(mutableMapOf("transit/lines" to tuile))
        val e = ExplorerEtat(ReglagesCarte(calques = emptySet()))
        val c = CarteFactice()
        lance(e, c, g)
        c.glisse(cam.copy(zoom = 15.0)); advanceTimeBy(400); runCurrent()
        val points = c.points[Couche.TRANSPORTS_ARRETS]!!
        assertEquals(Gares.MAX_STATIONS, points.size)
        val m = points.single { it.picto == "subway-variant" }
        assertTrue(points.filter { it.picto == "bus" }.all { it.priorite!! < m.priorite!! })
        assertTrue(points.all { it.titre == null })
    }

    @Test fun `a station at the top of a map pitched at 60 degrees is drawn (the pitched view, not the flat one)`() = runTest {
        // 650 m au nord du centre, au zoom 17 : en haut de l'écran penché à 60°, hors de la vue à plat même élargie (470 m).
        val haut = """{"type":"Feature","geometry":{"type":"Point","coordinates":[${defense.lon},${defense.lat + 650 / 111_320.0}]},"properties":{"mode":"rer","colour":"#E2231A","badge":"A","refs":"A","lines":"[[\"rer\",\"A\",\"#E2231A\"]]"}}"""
        val g = GeoTrajets(mutableMapOf("transit/lines" to """{"ok":true,"data":{"lines":[],"stations":[$haut]}}"""))
        val e = ExplorerEtat(ReglagesCarte(calques = emptySet()))
        val c = CarteFactice()
        lance(e, c, g)
        c.glisse(cam.copy(zoom = 17.0, inclinaison = 60.0)); advanceTimeBy(400); runCurrent()
        assertEquals(1, c.points[Couche.TRANSPORTS_ARRETS]!!.size)
        // Tournée vers l'est, la station est hors de l'écran : plus dessinée.
        c.glisse(cam.copy(zoom = 17.0, cap = 90.0, inclinaison = 60.0)); advanceTimeBy(400); runCurrent()
        assertTrue(c.points[Couche.TRANSPORTS_ARRETS]!!.isEmpty())
    }

    @Test fun `a station touched opens its sheet, its departures read every 30 s while open`() = runTest {
        val g = GeoTrajets(mutableMapOf("transit/lines" to LIGNES, "transit?" to PASSAGES))
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.TRANSPORTS)))
        val c = CarteFactice()
        lance(e, c, g)
        c.glisse(cam); advanceTimeBy(400); runCurrent()
        c.touche(Couche.TRANSPORTS_ARRETS, c.points[Couche.TRANSPORTS_ARRETS]!!.single().id); runCurrent()
        assertEquals(Panneau.TRANSPORT, e.panneaux.ouvert.value)
        assertEquals("La Défense", e.transports.titre())
        assertEquals(1, g.demandes.count { it.startsWith("transit?") })
        assertTrue(g.demandes.first { it.startsWith("transit?") }.contains("lat=48.892000"))
        advanceTimeBy(30_001); runCurrent()
        assertEquals(2, g.demandes.count { it.startsWith("transit?") })
        e.panneaux.fermeTout(); runCurrent()
        advanceTimeBy(90_000); runCurrent()
        assertEquals(2, g.demandes.count { it.startsWith("transit?") })
    }

    @Test fun `departures unavailable say so, never a crash`() = runTest {
        val e = ExplorerEtat()
        e.transports.choisis(defense, "La Défense")
        e.transports.lisPassages(GeoTrajets())
        assertFalse(e.transports.departs.value!!.ok)
    }

    // --- sentiers ---
    private val SENTIERS = """{"ok":true,"geojson":{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"LineString","coordinates":[[6.0,45.0],[6.01,45.0]]},
        "properties":{"id":"r9","name":"Tour du lac","ref":"GR 96","net":"nwn","colour":""}}]}}"""

    @Test fun `in Sport a touch near a trail underlines it, its facts and profile read, no Explorer sheet, Igor prepares`() = runTest {
        val g = GeoTrajets(mutableMapOf("trails?" to SENTIERS, "trails/info" to """{"ok":true,"trail":{"id":"r9","distance":"42","ascent":"820"}}""",
            "elevation" to """{"ok":true,"z":[500,520,560,540],"up":60,"down":20}""", "places/near" to """{"ok":true,"places":[]}"""))
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.SENTIERS), mode = ModeCarte.SPORT))
        val c = CarteFactice()
        val questions = mutableListOf<DemandePhrase>()
        lance(e, c, g, demande = { questions += it; "Facile. Partez avant 14 h." })
        backgroundScope.launch { work.igor.explorer.ecrans.etat.MoteurIgorSport(e, null, null, c).suis() }; runCurrent()
        c.glisse(CameraCarte(PointGeo(45.0, 6.005), 14.0, 0.0, 0.0)); advanceTimeBy(400); runCurrent()
        assertEquals(1, e.sentiers.visibles.value.size)
        assertEquals("#E5323B", c.lignes[Couche.SENTIERS]!!.single().couleur)
        c.toucheCarte(PointGeo(45.0001, 6.004)); runCurrent()
        assertNull(e.panneaux.ouvert.value)
        assertEquals("GR 96 · Tour du lac", e.sentiers.titre())
        assertEquals("42", e.sentiers.sentier.value!!.infos["distance"])
        assertEquals(4, e.sentiers.profil.value!!.altitudes.size)
        assertTrue(c.lignes[Couche.SENTIERS]!!.single().halo)
        LiaisonTrajets(e, g, c, { 1_764_780_000_000 }, demande = { questions += it; "Facile." }).prepare()
        assertEquals("Facile.", e.sentiers.igor.value)
        // Un bouton, pas de mots de l'utilisateur : tout (le nom du sentier, les lieux d'igor-geo) va dans le contexte.
        assertNull(questions.single().question)
        assertTrue(questions.single().contexte.contains("42,0 km"))
        // Un site plus ancien que la route des phrases : on le dit, rien d'autre n'est demandé.
        LiaisonTrajets(e, g, c, { 1_764_780_000_000 }, demande = { questions += it; null }).prepare()
        assertEquals(DemandePhrase.SITE_ANCIEN, e.sentiers.igor.value)
    }

    @Test fun `trails are drawn like the site, and the screen says while they are downloaded, refused or too far up`() = runTest {
        val g = GeoTrajets(mutableMapOf("trails?" to SENTIERS.replace("\"ok\":true,", "\"ok\":true,\"pending\":true,")))
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.SENTIERS), mode = ModeCarte.SPORT))
        val c = CarteFactice()
        lance(e, c, g, maintenant = { testScheduler.currentTime })
        val vue = CameraCarte(PointGeo(45.0, 6.005), 14.0, 0.0, 0.0)
        c.glisse(vue); advanceTimeBy(400); runCurrent()
        assertTrue(g.demandes.any { it.startsWith("trails?t=10/") })
        // igor-geo télécharge encore : l'écran le dit, et ce qui est déjà su est dessiné.
        assertEquals(Sentiers.CHARGEMENT, e.sentiers.avis.value)
        c.lignes[Couche.SENTIERS]!!.single().let {
            assertEquals("#E5323B", it.couleur); assertEquals("#FFFFFF", it.lisere); assertEquals("GR 96", it.texte)
            assertEquals(Sentiers.largeur(14.0), it.largeurDp)
        }
        // Le carré arrive : redemandé après 31 s, le mot s'en va.
        g.reponses["trails?"] = SENTIERS
        val n = g.demandes.size
        advanceTimeBy(32_000); runCurrent()
        assertTrue(g.demandes.size > n)
        assertNull(e.sentiers.avis.value)
        // Vu de haut (avant le zoom 12) : plus de nom le long ; sous 9,5 : plus de sentiers, et un mot un instant.
        c.glisse(vue.copy(zoom = 11.0)); advanceTimeBy(400); runCurrent()
        assertTrue(c.lignes[Couche.SENTIERS]!!.isNotEmpty() && c.lignes[Couche.SENTIERS]!!.all { it.texte == null })
        c.glisse(vue.copy(zoom = 8.0)); runCurrent()
        assertTrue(c.lignes[Couche.SENTIERS]!!.isEmpty())
        assertEquals(Sentiers.TROP_HAUT, e.sentiers.avis.value)
        advanceTimeBy(5_000); runCurrent()
        assertNull(e.sentiers.avis.value)
        // En Ville (calque gardé allumé) : plus de sentiers, plus de mot.
        e.carte.basculeMode(ModeCarte.VILLE); runCurrent()
        assertNull(e.sentiers.avis.value)
    }

    @Test fun `trails refused by the site are said, not shown as still loading`() = runTest {
        val g = GeoTrajets()
        g.refus = GeoException(403, "cet accès ne permet pas les sentiers.")
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.SENTIERS), mode = ModeCarte.SPORT))
        val c = CarteFactice()
        lance(e, c, g, maintenant = { testScheduler.currentTime })
        c.glisse(CameraCarte(PointGeo(45.0, 6.005), 14.0, 0.0, 0.0)); advanceTimeBy(400); runCurrent()
        assertEquals("Sentiers balisés : cet accès ne permet pas les sentiers.", e.sentiers.avis.value)
    }

    @Test fun `in Sport a touch opens nothing of the city, on a trail or beside it, the search engine running too`() = runTest {
        val g = GeoTrajets(mutableMapOf("trails?" to SENTIERS, "places/near" to """{"ok":true,"places":[]}"""))
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.SENTIERS), mode = ModeCarte.SPORT))
        val c = CarteFactice()
        // La recherche écoute la première : sans précaution, elle ouvrirait « Ce point » avant le sentier.
        backgroundScope.launch { MoteurChercher(e, g, c, null, MemoireEnRam()).suis() }
        runCurrent()
        lance(e, c, g)
        backgroundScope.launch { work.igor.explorer.ecrans.etat.MoteurIgorSport(e, null, null, c).suis() }; runCurrent()
        c.glisse(CameraCarte(PointGeo(45.0, 6.005), 14.0, 0.0, 0.0)); advanceTimeBy(400); runCurrent()
        c.toucheCarte(PointGeo(45.0001, 6.004)); runCurrent()
        assertEquals("r9", e.sentiers.choisi.value?.id)
        assertNull(e.panneaux.ouvert.value); assertNull(e.lieu.lieu.value)
        // Loin du sentier (croquis 178 : tout reste dans le Sport) : le sentier n'est plus souligné, « Ce point » ne s'ouvre pas.
        c.toucheCarte(PointGeo(45.02, 6.004)); runCurrent()
        assertNull(e.sentiers.choisi.value)
        assertNull(e.panneaux.ouvert.value); assertNull(e.lieu.lieu.value)
        // En Ville, la même touche ouvre « Ce point », comme avant.
        e.carte.basculeMode(ModeCarte.VILLE); runCurrent()
        c.toucheCarte(PointGeo(45.02, 6.004)); runCurrent()
        assertEquals(Panneau.LIEU, e.panneaux.ouvert.value)
        assertEquals("Ce point", e.lieu.lieu.value!!.nom)
    }

    @Test fun `Ville asks igor-geo neither trails nor pistes, even kept in old settings, Sport asks the pistes only for ski`() = runTest {
        val g = GeoTrajets()
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.SENTIERS, Calque.PISTES)))
        val c = CarteFactice()
        lance(e, c, g, maintenant = { testScheduler.currentTime })
        for (z in listOf(13.0, 15.0)) { c.glisse(CameraCarte(PointGeo(45.0, 6.005), z, 0.0, 0.0)); advanceTimeBy(40_000); runCurrent() }
        fun sport() = g.demandes.filter { it.startsWith("trails") || it.startsWith("pistes") }
        assertEquals(emptyList<String>(), sport())
        e.carte.basculeMode(ModeCarte.SPORT); advanceTimeBy(400); runCurrent()
        assertTrue(sport().any { it.startsWith("trails?t=10/") })
        // Les pistes : seulement avec le filtre Ski ; sinon la carte ne montre que des départs.
        assertTrue(sport().none { it.startsWith("pistes") })
        e.sport.filtre(work.igor.commun.explorer.FamilleSport.SKI); advanceTimeBy(400); runCurrent()
        assertTrue(sport().any { it.startsWith("pistes?t=10/") })
    }

    @Test fun `on foot from a station asks the routes on foot`() {
        val e = ExplorerEtat()
        e.itineraires.allerVers(defense, "La Défense", ModeTrajet.A_PIED)
        assertEquals(ModeTrajet.A_PIED, e.itineraires.mode.value)
        assertEquals("La Défense", e.itineraires.destination.value!!.nom)
        // Sans mode imposé, celui déjà choisi reste.
        e.itineraires.allerVers(defense, "Ailleurs")
        assertEquals(ModeTrajet.A_PIED, e.itineraires.mode.value)
    }

    @Test fun `a GPX opened is kept, drawn in orange, a broken one says so`() = runTest {
        val e = ExplorerEtat()
        val c = CarteFactice()
        val ranges = mutableListOf<List<work.igor.commun.explorer.TraceGpx>>()
        e.sentiers.range = { ranges += it }
        lance(e, c, null)
        val gpx = "<gpx><trk><name>Boucle</name><trkseg><trkpt lat=\"45\" lon=\"6\"/><trkpt lat=\"45.01\" lon=\"6\"/></trkseg></trk></gpx>"
        // Lu hors du fil de l'écran (ici celui de l'essai, pour rester déterministe).
        assertTrue(e.sentiers.importe(gpx, "b.gpx", coroutineContext)); runCurrent()
        assertEquals("Boucle", e.sentiers.gardees.value.single().nom)
        assertEquals(listOf("Boucle"), ranges.single().map { it.nom })
        // Sur sa couche, à part des sentiers balisés.
        assertEquals("#FF8A1F", c.lignes[Couche.TRACES_GPX]!!.single().couleur)
        assertTrue(c.lignes[Couche.SENTIERS].isNullOrEmpty())
        assertFalse(e.sentiers.importe("rien", "x.gpx", coroutineContext))
        assertEquals("Ce fichier n'est pas un tracé GPX lisible.", e.sentiers.message.value)
        e.sentiers.supprime(e.sentiers.gardees.value.single()); runCurrent()
        assertTrue(c.lignes[Couche.TRACES_GPX]!!.isEmpty())
    }

    @Test fun `mes traces - renommes, colores, masques, et le trace choisi suit`() = runTest {
        val e = ExplorerEtat()
        val c = CarteFactice()
        val ranges = mutableListOf<List<work.igor.commun.explorer.TraceGpx>>()
        e.sentiers.range = { ranges += it }
        lance(e, c, null)
        fun gpx(n: String, lat: Double) = "<gpx><trk><name>$n</name><trkseg><trkpt lat=\"$lat\" lon=\"6\"/><trkpt lat=\"${lat + 0.01}\" lon=\"6\"/></trkseg></trk></gpx>"
        assertTrue(e.sentiers.importe(gpx("Boucle", 45.0), "a.gpx", coroutineContext))
        assertTrue(e.sentiers.importe(gpx("Crête", 45.1), "b.gpx", coroutineContext)); runCurrent()
        // La première couleur libre pour le second ; chacun dans la sienne sur la carte.
        assertEquals(listOf("#FF8A1F", work.igor.commun.explorer.TracesGardees.COULEURS[1]), c.lignes[Couche.TRACES_GPX]!!.map { it.couleur })
        val crete = e.sentiers.gardees.value[1]
        assertEquals(crete, e.sentiers.trace.value)

        e.sentiers.renomme(crete, "Tour des crêtes"); runCurrent()
        assertEquals("Tour des crêtes", e.sentiers.trace.value?.nom)
        assertEquals("Tour des crêtes", ranges.last()[1].nom)

        e.sentiers.colore(e.sentiers.gardees.value[0], work.igor.commun.explorer.PaletteExplorer.VIOLET); runCurrent()
        assertEquals(work.igor.commun.explorer.PaletteExplorer.VIOLET, c.lignes[Couche.TRACES_GPX]!!.first().couleur)

        // Masqué : plus dessiné, plus touchable, sa fiche fermée ; choisi à nouveau, il revient.
        e.sentiers.montre(e.sentiers.gardees.value[1], false); runCurrent()
        assertEquals(1, c.lignes[Couche.TRACES_GPX]!!.size)
        assertNull(e.sentiers.trace.value)
        assertFalse(ranges.last()[1].visible)
        e.sentiers.choisisTrace(e.sentiers.gardees.value[1]); runCurrent()
        assertEquals(2, c.lignes[Couche.TRACES_GPX]!!.size)
        assertTrue(e.sentiers.trace.value!!.visible)
    }

    @Test fun `a GPX is read on the background dispatcher by default, the screen's thread stays free`() = runTest {
        val e = ExplorerEtat()
        var fil = ""
        val gpx = "<gpx><trkseg><trkpt lat=\"45\" lon=\"6\"/><trkpt lat=\"45.01\" lon=\"6\"/></trkseg></gpx>"
        e.sentiers.lecteur = { t, f -> fil = Thread.currentThread().name; work.igor.commun.explorer.Gpx.lis(t, f) }
        assertTrue(e.sentiers.importe(gpx, "b.gpx"))
        assertTrue(fil, fil.contains("DefaultDispatcher"))
    }

    // --- souvenirs ---
    @Test fun `without Nextcloud the souvenirs panel says so`() = runTest {
        val g = GeoTrajets(mutableMapOf("souvenirs" to """{"ok":true,"enabled":false,"photos":[]}"""))
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.SOUVENIRS)))
        val c = CarteFactice()
        lance(e, c, g)
        c.glisse(cam); advanceTimeBy(400); runCurrent()
        assertEquals(Panneau.SOUVENIR, e.panneaux.ouvert.value)
        assertEquals("Souvenirs : réglez Nextcloud dans les options d'Igor.", e.souvenirs.message.value)
    }

    @Test fun `photos grouped on the map, a group zooms in, a photo opens the viewer and its image`() = runTest {
        val g = GeoTrajets(mutableMapOf("souvenirs" to """{"ok":true,"enabled":true,"total":3,"placed":3,"to_read":0,"photos":[
            {"id":1,"lat":48.892,"lon":2.238,"taken":1764000000,"name":"a.jpg"},{"id":2,"lat":48.8921,"lon":2.2381,"taken":1764000100,"name":"b.jpg"},
            {"id":3,"lat":48.95,"lon":2.4,"taken":1764000200,"name":"c.jpg"}]}"""))
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.SOUVENIRS)))
        val c = CarteFactice()
        lance(e, c, g)
        c.glisse(CameraCarte(defense, 12.0, 0.0, 0.0)); advanceTimeBy(400); runCurrent()
        assertTrue(g.demandes.any { it.startsWith("souvenirs?bbox=") })
        val pts = c.points[Couche.SOUVENIRS]!!
        assertEquals(2, pts.size)
        val grappe = pts.first { it.titre == "2" }
        c.touche(Couche.SOUVENIRS, grappe.id); runCurrent()
        assertTrue("recentre" in c.journal)
        c.touche(Couche.SOUVENIRS, pts.first { it.titre == null }.id); runCurrent()
        assertEquals(Panneau.SOUVENIR, e.panneaux.ouvert.value)
        assertEquals(3L, e.souvenirs.photo()!!.id)
        assertTrue(g.demandes.contains("souvenirs/thumb?3"))
        assertTrue(e.souvenirs.image.value != null)
    }

    @Test fun `the viewer swipes between the photos taken around`() {
        val e = ExplorerEtat()
        val s = work.igor.commun.explorer.Souvenirs(true, listOf(
            work.igor.commun.explorer.Souvenir(1, defense, 10, "a"), work.igor.commun.explorer.Souvenir(2, defense, 20, "b")), 2, 2, 0)
        e.souvenirs.souvenirs.value = s
        e.souvenirs.ouvre(s.photos[1])
        assertEquals(1, e.souvenirs.indice.value)
        assertFalse(e.souvenirs.suivante())
        assertTrue(e.souvenirs.precedente()); assertEquals(1L, e.souvenirs.photo()!!.id)
    }

    // --- mes trajets ---
    @Test fun `my trips - igor-geo's and the phone's waiting ones, their traces, the chosen one drawn`() = runTest {
        val cle = "0123456789abcdef0123"
        val g = GeoTrajets(mutableMapOf("trips?" to """{"trips":[{"key":"$cle","source":"autoradio","started_at":1764770000000,"ended_at":1764771440000,"distance_m":13100,"duration_s":1440,"start":[2.2,48.8],"end":[2.3,48.9],"obd":{"fuel_l":1.1}}]}""",
            "trips/$cle" to """{"key":"$cle","source":"autoradio","started_at":1764770000000,"ended_at":1764771440000,"distance_m":13100,"duration_s":1440,"start":[2.2,48.8],"end":[2.3,48.9],"geometry":{"type":"LineString","coordinates":[[2.2,48.8],[2.25,48.85],[2.3,48.9]]}}"""))
        val e = ExplorerEtat()
        val c = CarteFactice()
        lance(e, c, g, locaux = { listOf(TrajetLocal("t1", 1_764_779_000_000, 1_764_780_000_000, 12_400.0, listOf(defense, PointGeo(48.9, 2.3)))) })
        e.panneaux.ouvre(Panneau.TRAJETS); runCurrent()
        val tous = e.trajets.tous()
        assertEquals(2, tous.size)
        assertTrue(e.trajets.estEnAttente(tous[0]))
        assertEquals(3, e.trajets.trace(tous[1]).size)
        e.trajets.choisis(g, tous[1]); runCurrent()
        assertEquals(3, c.lignes[Couche.TRAJETS]!!.single().points.size)
    }

    @Test fun `my trips refused by the site (role without full map access) say what to change`() = runTest {
        // igor-geo répond 403 aux trajets pour un rôle au niveau « carte » (essayé en local) ; le site le relaie.
        val g = GeoTrajets().also { it.refus = GeoException(403, "Ce téléphone n'a pas le droit d'ouvrir la carte.") }
        val e = ExplorerEtat()
        e.trajets.lis(g, { emptyList() })
        assertEquals(work.igor.explorer.ecrans.etat.EtatTrajets.SANS_DROIT, e.trajets.mot.value)
        g.refus = GeoException(502, "La carte (igor-geo) ne répond pas.")
        e.trajets.lis(g, { emptyList() })
        assertEquals("Trajets indisponibles : La carte (igor-geo) ne répond pas.", e.trajets.mot.value)
    }

    // --- le mode trajet ---
    @Test fun `a trip in the car turns Explorer to the trip mode, without the red trace, back to exploring when it ends`() = runTest {
        val enCours = MutableStateFlow<TrajetEnCoursInfo?>(null)
        val e = ExplorerEtat()
        val c = CarteFactice()
        lance(e, c, null, enCours)
        assertEquals(ModeExplorer.EXPLORATION, e.mode.value)
        enCours.value = TrajetEnCoursInfo(1_000, 12_400.0, listOf(defense, PointGeo(48.9, 2.3)), horsLigne = true); runCurrent()
        assertEquals(ModeExplorer.TRAJET, e.mode.value)
        assertTrue(e.trajetEnCours.horsLigne.value)
        assertEquals(12_400.0, e.trajetEnCours.distanceM.value, 0.0)
        // Demande du 20 décembre 2026 : le tracé parcouru n'est plus dessiné (il cachait la route) ; il s'enregistre toujours.
        assertEquals(2, e.trajetEnCours.trace.value.size)
        assertTrue(c.lignes[Couche.TRACE].orEmpty().isEmpty())
        e.guidage.autoradioEcoute.value = true; runCurrent()
        assertTrue(c.lignes[Couche.TRACE].orEmpty().isEmpty())
        enCours.value = null; runCurrent()
        assertEquals(ModeExplorer.EXPLORATION, e.mode.value)
        assertTrue(c.lignes[Couche.TRACE].orEmpty().isEmpty())
        assertNull(e.trajetEnCours.debut.value)
    }

    // --- 21 décembre 2026 : « les transports apparaissent sur la carte Sport, on a dit que NON » ---
    @Test fun `the Sport map shows no transport stop nor line, and Ville gets them back`() = runTest {
        val g = GeoTrajets(mutableMapOf("transit/lines" to LIGNES))
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.TRANSPORTS)))
        val c = CarteFactice()
        lance(e, c, g)
        c.glisse(cam); advanceTimeBy(400); runCurrent()
        assertEquals(1, c.points[Couche.TRANSPORTS_ARRETS]!!.size)
        e.carte.basculeMode(ModeCarte.SPORT); runCurrent()
        assertTrue(c.points[Couche.TRANSPORTS_ARRETS]!!.isEmpty())
        assertTrue(c.lignes[Couche.TRANSPORTS_LIGNES]!!.isEmpty())
        assertTrue(e.transports.couverts.value.isEmpty())
        // On se promène en Sport : toujours rien, et igor-geo n'est plus interrogé pour les transports.
        val n = g.demandes.count { it.startsWith("transit/lines") }
        c.glisse(cam.copy(zoom = 16.0)); advanceTimeBy(30_000); runCurrent()
        assertTrue(c.points[Couche.TRANSPORTS_ARRETS]!!.isEmpty())
        assertEquals(n, g.demandes.count { it.startsWith("transit/lines") })
        e.carte.basculeMode(ModeCarte.VILLE); runCurrent()
        c.glisse(cam); advanceTimeBy(400); runCurrent()
        assertEquals(1, c.points[Couche.TRANSPORTS_ARRETS]!!.size)
        assertEquals(1, c.lignes[Couche.TRANSPORTS_LIGNES]!!.size)
    }

    @Test fun `Igor Sport, opened straight in Sport, never draws a transport stop`() = runTest {
        val g = GeoTrajets(mutableMapOf("transit/lines" to LIGNES))
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.TRANSPORTS), mode = ModeCarte.SPORT))
        val c = CarteFactice()
        lance(e, c, g)
        for (z in listOf(12.0, 15.0, 17.0)) { c.glisse(cam.copy(zoom = z)); advanceTimeBy(400); runCurrent() }
        assertTrue(c.points[Couche.TRANSPORTS_ARRETS].orEmpty().isEmpty())
        assertTrue(c.lignes[Couche.TRANSPORTS_LIGNES].orEmpty().isEmpty())
        assertTrue(g.demandes.none { it.startsWith("transit/lines") })
    }

    /** Place de l'Étoile : le métro 1, 2, 6 et le RER A au milieu des bus, tous dessinés avec leur lettre. */
    @Test fun `metro, RER, tram, train and bus all get their plate`() = runTest {
        fun st(dLat: Double, mode: String, ref: String) = """{"type":"Feature","geometry":{"type":"Point","coordinates":[${defense.lon},${defense.lat + dLat}]},"properties":{"mode":"$mode","colour":"#5a7d9a","badge":"$ref","refs":"$ref","lines":"[[\"$mode\",\"$ref\",\"#5a7d9a\"]]"}}"""
        val tuile = """{"ok":true,"data":{"lines":[],"stations":[${listOf(st(0.0, "subway", "1"), st(0.0005, "rer", "A"), st(0.001, "tram", "T2"), st(0.0015, "train", "L"), st(-0.0005, "bus", "73")).joinToString(",")}]}}"""
        val g = GeoTrajets(mutableMapOf("transit/lines" to tuile))
        val e = ExplorerEtat(ReglagesCarte(calques = emptySet()))
        val c = CarteFactice()
        lance(e, c, g)
        c.glisse(cam.copy(zoom = 16.0)); advanceTimeBy(400); runCurrent()
        val lettres = c.points[Couche.TRANSPORTS_ARRETS]!!.map { it.plaque!!.lettre }.toSet()
        assertEquals(setOf("M", "RER", "T", null, "B"), lettres)   // null : le pictogramme du train
    }
}
