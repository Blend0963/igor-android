package work.igor.commun.musique

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.SiteException
import work.igor.commun.coeur.FaussePorte
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Les musiques reconnues (conception du 11 décembre 2026, contrat) : la lecture stricte des routes
 * `/site/app/musique/reconnues`, la copie hors ligne, les jours, « il y a 12 min · voiture », la recherche et le filtre.
 * Réponses écrites à la main ; titres et artistes inventés.
 */
class ReconnuesTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun ms(t: String) = LocalDateTime.parse(t).atZone(zone).toInstant().toEpochMilli()

    private val id1 = "0b6a3c1e-1f2d-4c3b-9a8e-7d6c5b4a3f21"
    private val id2 = "1c7b4d2f-2a3e-4d4c-8b9f-8e7d6c5b4a32"

    private fun ligne(id: String = id1, a: Long = 1_765_400_000_000, extra: String = "") =
        """{"id":"$id","a":$a,"titre":"Les Néons de minuit","artiste":"Clara Vesper","album":"Lumières lentes","dureeS":222,"deezer":"3135556","appareil":"voiture","fois":1$extra}"""

    // ----- Lecture -----

    @Test fun `une ligne bien formee est lue entiere`() {
        val r = LectureReconnues.reconnue(Json.parseToJsonElement(ligne()).jsonObject)!!
        assertEquals(Reconnue(id1, 1_765_400_000_000, "Les Néons de minuit", "Clara Vesper", "Lumières lentes", 222, "3135556", AppareilReconnu.VOITURE, 1), r)
    }

    @Test fun `un champ inconnu est ignore, album duree et deezer peuvent manquer ou etre nuls`() {
        val r = LectureReconnues.reconnue(Json.parseToJsonElement(ligne(extra = ""","pochette":"https://x","nouveau":{"a":1}""")).jsonObject)
        assertEquals(id1, r?.id)
        val nus = """{"id":"$id1","a":5,"titre":"T","artiste":"A","album":null,"dureeS":null,"deezer":null,"appareil":"maison","fois":3}"""
        val n = LectureReconnues.reconnue(Json.parseToJsonElement(nus).jsonObject)!!
        assertNull(n.album); assertNull(n.dureeS); assertNull(n.deezer)
        assertEquals(AppareilReconnu.MAISON, n.appareil); assertEquals(3, n.fois)
        val sans = """{"id":"$id1","a":5,"titre":"T","artiste":"A","appareil":"telephone","fois":1}"""
        assertEquals(AppareilReconnu.TELEPHONE, LectureReconnues.reconnue(Json.parseToJsonElement(sans).jsonObject)?.appareil)
    }

    @Test fun `une ligne mal formee est oubliee`() {
        val mauvaises = listOf(
            ligne(id = "../notes"), ligne(id = "abc"), ligne(a = -1),
            ligne().replace("\"a\":1765400000000", "\"a\":\"1765400000000\""),
            ligne().replace("\"titre\":\"Les Néons de minuit\"", "\"titre\":\"   \""),
            ligne().replace("\"titre\":\"Les Néons de minuit\"", "\"titre\":\"${"x".repeat(121)}\""),
            ligne().replace("\"artiste\":\"Clara Vesper\"", "\"artiste\":\"${"x".repeat(81)}\""),
            ligne().replace("\"artiste\":\"Clara Vesper\"", "\"artiste\":3"),
            ligne().replace("\"album\":\"Lumières lentes\"", "\"album\":\"${"x".repeat(121)}\""),
            ligne().replace("\"album\":\"Lumières lentes\"", "\"album\":12"),
            ligne().replace("\"dureeS\":222", "\"dureeS\":-4"),
            ligne().replace("\"dureeS\":222", "\"dureeS\":\"222\""),
            ligne().replace("\"dureeS\":222", "\"dureeS\":2.5"),
            ligne().replace("\"deezer\":\"3135556\"", "\"deezer\":\"12a\""),
            ligne().replace("\"deezer\":\"3135556\"", "\"deezer\":3135556"),
            ligne().replace("\"deezer\":\"3135556\"", "\"deezer\":\"${"1".repeat(21)}\""),
            ligne().replace("\"appareil\":\"voiture\"", "\"appareil\":\"tablette\""),
            ligne().replace("\"fois\":1", "\"fois\":0"),
            ligne().replace("\"fois\":1", "\"fois\":true"),
            ligne().replace(",\"fois\":1", ""),
        )
        for (m in mauvaises) assertNull(m, LectureReconnues.reconnue(Json.parseToJsonElement(m).jsonObject))
    }

    @Test fun `les caracteres caches sont retires et les retours a la ligne aplatis`() {
        val l = ligne().replace("Les Néons de minuit", "Les Néons\\nde\\u202E minuit")
        assertEquals("Les Néons de minuit", LectureReconnues.reconnue(Json.parseToJsonElement(l).jsonObject)?.titre)
    }

    // ----- Client -----

    @Test fun `la liste part au bon chemin, avec avant, n, q et appareil encodes`() = runTest {
        val p = FaussePorte(200 to """{"reconnues":[${ligne()},${ligne(id2, 1_765_300_000_000)}],"suite":1765300000000}""")
        val page = ClientReconnues(p).liste(avant = 1_765_500_000_000, n = 30, q = "  néons & co ", appareil = AppareilReconnu.VOITURE)
        assertEquals(listOf(id1, id2), page.reconnues.map { it.id })
        assertEquals(1_765_300_000_000, page.suite)
        val (m, chemin, corps) = p.appels.single()
        assertEquals("GET", m)
        assertEquals("/site/app/musique/reconnues?avant=1765500000000&n=30&q=n%C3%A9ons%20%26%20co&appareil=voiture", chemin)
        assertNull(corps)
    }

    @Test fun `sans rien, la liste demande n par defaut, n est borne a 1 100`() = runTest {
        val p = FaussePorte(200 to """{"reconnues":[],"suite":null}""", 200 to """{"reconnues":[]}""", 200 to """{"reconnues":[]}""")
        val c = ClientReconnues(p)
        val vide = c.liste()
        assertTrue(vide.reconnues.isEmpty()); assertNull(vide.suite)
        c.liste(n = 500); c.liste(n = 0, q = "   ")
        assertEquals(listOf(
            "/site/app/musique/reconnues?n=${ClientReconnues.N_DEFAUT}",
            "/site/app/musique/reconnues?n=100",
            "/site/app/musique/reconnues?n=1",
        ), p.appels.map { it.second })
    }

    @Test fun `une ligne mal formee est oubliee, le reste lu, une suite mal formee vaut null`() = runTest {
        val p = FaussePorte(200 to """{"reconnues":[${ligne()},{"id":"x"},12,${ligne(id2)}],"suite":"demain"}""")
        val page = ClientReconnues(p).liste()
        assertEquals(listOf(id1, id2), page.reconnues.map { it.id })
        assertNull(page.suite)
    }

    @Test fun `une reponse sans la liste est illisible`() = runTest {
        for (corps in listOf("<html>", """{"ok":true}""", """{"reconnues":{}}""")) {
            try { ClientReconnues(FaussePorte(200 to corps)).liste(); fail(corps) } catch (e: SiteException) { assertEquals("Réponse du site illisible.", e.message) }
        }
    }

    @Test fun `les refus deviennent des mots`() = runTest {
        try { ClientReconnues(FaussePorte(404 to """{"error":"not found"}""")).liste(); fail() } catch (e: SiteException) {
            assertEquals(404, e.status); assertEquals(ClientReconnues.PAS_ENCORE, e.message)
        }
        try { ClientReconnues(FaussePorte(403 to "{}")).liste(); fail() } catch (e: SiteException) { assertEquals(ClientReconnues.REFUSE, e.message) }
    }

    @Test fun `supprimer une ligne`() = runTest {
        val p = FaussePorte(200 to """{"ok":true}""", 404 to """{"error":"inconnue"}""")
        val c = ClientReconnues(p)
        c.supprime(id1)
        assertEquals(Triple("DELETE", "/site/app/musique/reconnues/$id1", null), p.appels.single())
        try { c.supprime(id2); fail() } catch (e: SiteException) { assertEquals(ClientReconnues.DEJA_PARTIE, e.message) }
    }

    @Test fun `un identifiant mal forme ne part jamais`() = runTest {
        val p = FaussePorte()
        for (mauvais in listOf("../x", "", "abc", "$id1/x", "$id1?q=1")) {
            try { ClientReconnues(p).supprime(mauvais); fail(mauvais) } catch (e: SiteException) { assertEquals(0, e.status) }
        }
        assertTrue(p.appels.isEmpty())
    }

    @Test fun `tout effacer envoie confirmer et rend le nombre efface`() = runTest {
        val p = FaussePorte(200 to """{"ok":true,"effaces":9}""", 200 to """{"ok":true}""")
        val c = ClientReconnues(p)
        assertEquals(9, c.effaceTout())
        val (m, chemin, corps) = p.appels.first()
        assertEquals("POST", m)
        assertEquals("/site/app/musique/reconnues/effacer-tout", chemin)
        val o = Json.parseToJsonElement(corps!!).jsonObject
        assertEquals(setOf("confirmer"), o.keys)
        assertEquals("true", o["confirmer"]!!.jsonPrimitive.content)
        assertFalse(o["confirmer"]!!.jsonPrimitive.isString)
        assertEquals(0, c.effaceTout())
    }

    // ----- Copie hors ligne -----

    @Test fun `la copie hors ligne se relit telle quelle, et une copie abimee ne rend rien`() {
        val l = listOf(
            Reconnue(id1, 1_765_400_000_000, "Les Néons de minuit", "Clara Vesper", "Lumières lentes", 222, "3135556", AppareilReconnu.VOITURE, 1),
            Reconnue(id2, 1_765_300_000_000, "Marée basse", "Les Phares Lointains", null, null, null, AppareilReconnu.MAISON, 2),
        )
        assertEquals(l, LectureReconnues.depuisCopie(LectureReconnues.versCopie(l)))
        assertTrue(LectureReconnues.depuisCopie("pas du json").isEmpty())
        assertTrue(LectureReconnues.depuisCopie("{}").isEmpty())
    }

    // ----- Vue -----

    private fun r(id: String, a: Long, titre: String = "Titre", artiste: String = "Artiste", appareil: AppareilReconnu = AppareilReconnu.TELEPHONE, fois: Int = 1, album: String? = null) =
        Reconnue(id, a, titre, artiste, album, null, null, appareil, fois)

    @Test fun `regroupement par jour, plus recent d'abord`() {
        val maintenant = ms("2026-12-11T18:50")
        val l = listOf(
            r("a", ms("2026-12-11T18:38")), r("b", ms("2026-12-11T08:40")),
            r("c", ms("2026-12-10T18:22")),
            r("d", ms("2026-12-09T21:47")), r("e", ms("2026-12-09T17:05")), r("f", ms("2026-12-09T09:00")),
            r("g", ms("2025-11-03T12:00")),
        )
        val j = VueReconnues.jours(l, maintenant, zone)
        assertEquals(listOf("Aujourd'hui", "Hier", "Mercredi 9 décembre", "Lundi 3 novembre 2025"), j.map { it.titre })
        assertEquals(listOf("2 morceaux", "1 morceau", "3 morceaux", "1 morceau"), j.map { it.compte })
        assertEquals(listOf("d", "e", "f"), j[2].reconnues.map { it.id })
    }

    @Test fun `quand, pour la carte`() {
        val maintenant = ms("2026-12-11T18:50")
        assertEquals("à l'instant", VueReconnues.quand(maintenant - 20_000, maintenant, zone))
        assertEquals("il y a 12 min", VueReconnues.quand(ms("2026-12-11T18:38"), maintenant, zone))
        assertEquals("ce matin, 10:05", VueReconnues.quand(ms("2026-12-11T10:05"), maintenant, zone))
        assertEquals("cet après-midi, 14:30", VueReconnues.quand(ms("2026-12-11T14:30"), maintenant, zone))
        assertEquals("cet après-midi, 17:40", VueReconnues.quand(ms("2026-12-11T17:40"), ms("2026-12-11T19:30"), zone))
        assertEquals("ce soir, 18:05", VueReconnues.quand(ms("2026-12-11T18:05"), ms("2026-12-11T20:30"), zone))
        assertEquals("hier, 18:22", VueReconnues.quand(ms("2026-12-10T18:22"), maintenant, zone))
        assertEquals("mercredi, 21:47", VueReconnues.quand(ms("2026-12-09T21:47"), maintenant, zone))
        assertEquals("3 nov.", VueReconnues.quand(ms("2026-11-03T12:00"), maintenant, zone))
        assertEquals("3 nov. 2025", VueReconnues.quand(ms("2025-11-03T12:00"), maintenant, zone))
        // Une heure du site un peu en avance sur le téléphone : « à l'instant », jamais « il y a -1 min ».
        assertEquals("à l'instant", VueReconnues.quand(maintenant + 30_000, maintenant, zone))
    }

    @Test fun `la ligne de la carte dit quand, ou, et combien de fois`() {
        val maintenant = ms("2026-12-11T18:50")
        assertEquals("il y a 12 min · voiture", VueReconnues.meta(r("a", ms("2026-12-11T18:38"), appareil = AppareilReconnu.VOITURE), maintenant, zone))
        assertEquals("ce matin, 08:40 · téléphone · ×2", VueReconnues.meta(r("b", ms("2026-12-11T08:40"), fois = 2), maintenant, zone))
        assertEquals("Téléphone · reconnue 2 fois", VueReconnues.metaPage(r("b", 0, fois = 2)))
        assertEquals("Maison", VueReconnues.metaPage(r("b", 0, appareil = AppareilReconnu.MAISON)))
        assertEquals("18:38", VueReconnues.heure(ms("2026-12-11T18:38"), zone))
    }

    @Test fun `la fiche dit l'album, la duree et ou`() {
        val maintenant = ms("2026-12-11T18:50")
        val x = Reconnue("a", ms("2026-12-11T18:38"), "T", "A", "Lumières lentes", 222, null, AppareilReconnu.VOITURE, 1)
        assertEquals("Lumières lentes · 3:42", VueReconnues.details(x))
        assertEquals("3:42", VueReconnues.details(x.copy(album = null)))
        assertEquals("", VueReconnues.details(x.copy(album = null, dureeS = null)))
        assertEquals("1:02:05", VueReconnues.details(x.copy(album = null, dureeS = 3725)))
        assertEquals("Reconnue aujourd'hui à 18:38, dans la voiture", VueReconnues.reconnueLe(x, maintenant, zone))
        assertEquals("Reconnue hier à 18:38, au téléphone", VueReconnues.reconnueLe(x.copy(a = ms("2026-12-10T18:38"), appareil = AppareilReconnu.TELEPHONE), maintenant, zone))
        assertEquals("Reconnue le mercredi 9 décembre à 21:47, à la maison", VueReconnues.reconnueLe(x.copy(a = ms("2026-12-09T21:47"), appareil = AppareilReconnu.MAISON), maintenant, zone))
        assertEquals("Reconnue 2 fois, aujourd'hui à 18:38, dans la voiture", VueReconnues.reconnueLe(x.copy(fois = 2), maintenant, zone))
    }

    @Test fun `initiales, sans les articles`() {
        assertEquals("CV", VueReconnues.initiales(r("a", 0, artiste = "Clara Vesper")))
        assertEquals("PL", VueReconnues.initiales(r("a", 0, artiste = "Les Phares Lointains")))
        assertEquals("NB", VueReconnues.initiales(r("a", 0, artiste = "Nour & Basile")))
        assertEquals("ÉA", VueReconnues.initiales(r("a", 0, artiste = "élise l'ardente")))
        assertEquals("ST", VueReconnues.initiales(r("a", 0, artiste = "Stromae")))
        assertEquals("AO", VueReconnues.initiales(r("a", 0, artiste = "Les", titre = "Après l'orage")))
        assertEquals("AN", VueReconnues.initiales(r("a", 0, artiste = "Un artiste au nom")))
        assertEquals("?", VueReconnues.initiales(r("a", 0, artiste = "!!", titre = "…")))
    }

    @Test fun `la teinte est stable pour un artiste et dans les bornes`() {
        val a = VueReconnues.teinte(r("a", 0, artiste = "Clara Vesper"), 6)
        assertEquals(a, VueReconnues.teinte(r("b", 5, artiste = "Clara Vesper", titre = "Autre"), 6))
        for (n in listOf("A", "Zz", "Les Phares Lointains", "Orchestre Saturne", "")) assertTrue(VueReconnues.teinte(r("a", 0, artiste = n), 6) in 0 until 6)
    }

    @Test fun `recherche sans accents ni casse, et filtre par appareil`() {
        val l = listOf(
            r("a", 3, "Les Néons de minuit", "Clara Vesper", AppareilReconnu.VOITURE),
            r("b", 2, "Marée basse", "Les Phares Lointains", AppareilReconnu.MAISON),
            r("c", 1, "Sur la ligne 7", "Nour & Basile", AppareilReconnu.TELEPHONE, album = "Néant doux"),
        )
        assertEquals(listOf("a", "b", "c"), VueReconnues.filtre(l, "", null).map { it.id })
        assertEquals(listOf("a"), VueReconnues.filtre(l, "NEON", null).map { it.id })
        assertEquals(listOf("c"), VueReconnues.filtre(l, "néant", null).map { it.id })
        assertEquals(listOf("b"), VueReconnues.filtre(l, "  maree ", null).map { it.id })
        assertEquals(listOf("b"), VueReconnues.filtre(l, "phares", null).map { it.id })
        assertEquals(listOf("a"), VueReconnues.filtre(l, "", AppareilReconnu.VOITURE).map { it.id })
        assertEquals(emptyList<String>(), VueReconnues.filtre(l, "marée", AppareilReconnu.VOITURE).map { it.id })
        assertEquals(listOf("a", "b"), VueReconnues.filtre(l, "les", null).map { it.id })
    }

    @Test fun `la suite d'une page est ajoutee sans doublon`() {
        val p1 = listOf(r("a", 3), r("b", 2))
        val p2 = listOf(r("b", 2), r("c", 1))
        assertEquals(listOf("a", "b", "c"), VueReconnues.ajoute(p1, p2).map { it.id })
    }

    // ----- La note « Musiques à écouter » -----

    private val noteListe = """{"id":"n0000001","corps":"# Musiques à écouter\n- [ ] X — Y","sorte":"liste","titre":"Musiques à écouter","version":2}"""
    private val autreNote = """{"id":"n0000002","corps":"# Courses","sorte":"liste","titre":"Courses","version":1}"""
    private fun resultat(ajoutes: String, deja: String) =
        """{"note":$noteListe,"ajoutes":[$ajoutes],"deja":[$deja],"inconnus":[],"refuses":[]}"""

    @Test fun `la note existe, une seule operation d ajout`() = runTest {
        val p = FaussePorte(200 to """{"notes":[$autreNote,$noteListe],"maintenant":1}""", 200 to resultat("\"Les Néons de minuit — Clara Vesper\"", ""))
        val x = r("a", 0, "Les Néons de minuit", "Clara Vesper")
        assertEquals(AjoutNote.Ajoutee, MusiquesAEcouter.ajoute(work.igor.commun.coeur.ClientNotes(p), x))
        assertEquals(listOf("GET" to "/site/app/notes", "POST" to "/site/app/notes/n0000001/ops"), p.appels.map { it.first to it.second })
        val ops = Json.parseToJsonElement(p.appels[1].third!!).jsonObject["ops"].toString()
        assertEquals("""[{"op":"ajoute","texte":"Les Néons de minuit — Clara Vesper"}]""", ops)
    }

    @Test fun `la note n existe pas, creee en liste la premiere fois, puis l ajout`() = runTest {
        val p = FaussePorte(
            200 to """{"notes":[$autreNote],"maintenant":1}""",
            200 to """{"note":$noteListe,"deja":false}""",
            200 to resultat("", "\"X — Y\""),
        )
        assertEquals(AjoutNote.DejaLa, MusiquesAEcouter.ajoute(work.igor.commun.coeur.ClientNotes(p), r("a", 0, "X", "Y")))
        assertEquals(listOf("GET", "POST", "POST"), p.appels.map { it.first })
        val cree = Json.parseToJsonElement(p.appels[1].third!!).jsonObject
        assertEquals("liste", cree["sorte"]!!.jsonPrimitive.content)
        assertEquals("# Musiques à écouter\n", cree["corps"]!!.jsonPrimitive.content)
        assertEquals("fermee", cree["igor"]!!.jsonPrimitive.content)
        assertEquals("/site/app/notes/n0000001/ops", p.appels[2].second)
    }

    @Test fun `une note supprimee ou une simple note du meme nom ne compte pas`() {
        val notes = work.igor.commun.coeur.ClientNotes.depuisCopie("""[
            {"id":"n0000003","corps":"# Musiques à écouter","sorte":"note","version":1},
            {"id":"n0000004","corps":"# Musiques a ecouter","sorte":"liste","version":1,"supprimee":5},
            {"id":"n0000005","corps":"# musiques À écouter","sorte":"liste","version":1}
        ]""")
        assertEquals("n0000005", MusiquesAEcouter.trouve(notes)?.id)
    }

    // ----- Deezer et l'Enceinte du salon -----

    @Test fun `Deezer par le numero, sinon une recherche titre artiste`() {
        assertEquals("https://www.deezer.com/track/3135556", MusiqueParIgor.lienDeezer("3135556"))
        assertEquals("https://www.deezer.com/search/Les%20N%C3%A9ons%20de%20minuit%20Clara%20Vesper", VueReconnues.rechercheDeezer(r("a", 0, "Les Néons de minuit", "Clara Vesper")))
        assertEquals("https://www.deezer.com/search/A%2FB%20%3F%20C%26D", VueReconnues.rechercheDeezer(r("a", 0, "A/B ?", "C&D")))
    }

    // ----- Jouer sur un lecteur : la route dédiée du site (0.81.0) -----

    @Test fun `jouer part au chemin du morceau, le corps exactement le lecteur, jamais titre ni artiste`() = runTest {
        val p = FaussePorte(200 to """{"ok":true}""")
        ClientReconnues(p).joue(id1, "media_player.enceinte_du_salon")
        val (m, chemin, corps) = p.appels.single()
        assertEquals("POST", m)
        assertEquals("/site/app/musique/reconnues/$id1/jouer", chemin)
        assertEquals("""{"lecteur":"media_player.enceinte_du_salon"}""", corps)
    }

    @Test fun `un lecteur ou un identifiant mal forme ne part jamais`() = runTest {
        val p = FaussePorte()
        val c = ClientReconnues(p)
        for (l in listOf("light.salon", "media_player.", "media_player.Salon", "media_player.salon/x", "media_player.salon ", "media_player.sa-lon", "")) {
            try { c.joue(id1, l); fail(l) } catch (e: SiteException) { assertEquals(0, e.status) }
        }
        try { c.joue("../x", "media_player.salon"); fail() } catch (e: SiteException) { assertEquals(0, e.status) }
        assertTrue(p.appels.isEmpty())
    }

    @Test fun `une reponse 200 sans ok vrai est illisible`() = runTest {
        for (corps in listOf("<html>", "{}", """{"ok":false}""", """{"ok":"true"}""")) {
            try { ClientReconnues(FaussePorte(200 to corps)).joue(id1, "media_player.salon"); fail(corps) } catch (e: SiteException) {
                assertEquals(corps, "Réponse du site illisible.", e.message)
            }
        }
    }

    private suspend fun refusJouer(statut: Int, corps: String): SiteException =
        try { ClientReconnues(FaussePorte(statut to corps)).joue(id1, "media_player.salon"); throw AssertionError("pas de refus") } catch (e: SiteException) { e }

    @Test fun `chaque refus de jouer devient un mot en francais`() = runTest {
        refusJouer(400, """{"error":"bad request"}""").let { assertEquals(400, it.status); assertEquals("Le site a refusé la demande.", it.message) }
        refusJouer(403, """{"error":"not allowed"}""").let { assertEquals(403, it.status); assertEquals(ClientReconnues.LECTEUR_REFUSE, it.message) }
        refusJouer(429, """{"error":"trop de gestes"}""").let { assertEquals(429, it.status); assertEquals("Trop de demandes : réessayez dans une minute.", it.message) }
        refusJouer(502, """{"error":"maison injoignable"}""").let { assertEquals(502, it.status); assertEquals(ClientReconnues.MAISON_INJOIGNABLE, it.message) }
        refusJouer(503, """{"error":"magasin absent"}""").let { assertEquals(503, it.status); assertEquals("Igor n'est pas prêt : réessayez dans un instant.", it.message) }
    }

    @Test fun `un 404 musique inconnue dit que le morceau est parti, un autre 404 demande de mettre Igor a jour`() = runTest {
        refusJouer(404, """{"error":"musique inconnue"}""").let {
            assertEquals(404, it.status); assertEquals(ClientReconnues.DEJA_PARTIE, it.message)
            assertTrue(ClientReconnues.musiqueInconnue(it))
        }
        for (corps in listOf("""{"error":"not found"}""", "Not Found", "")) {
            refusJouer(404, corps).let {
                assertEquals(404, it.status); assertEquals(ClientReconnues.JOUER_PAS_ENCORE, it.message)
                assertFalse(ClientReconnues.musiqueInconnue(it))
            }
        }
        assertFalse(ClientReconnues.musiqueInconnue(SiteException(403, "x", "musique inconnue")))
    }

    @Test fun `les lecteurs proposes sont les media_player montres, celui de la carte musique d'abord, sans doublon`() {
        val montres = linkedSetOf("light.salon", "media_player.cuisine", "media_player.salon", "sensor.x", "media_player.Mauvais", "media_player.cuisine")
        val noms = mapOf("media_player.salon" to "Enceinte du salon")
        val l = VueReconnues.lecteurs(montres, "media_player.salon") { noms[it] }
        assertEquals(listOf("media_player.salon", "media_player.cuisine"), l.map { it.id })
        assertEquals(listOf("Enceinte du salon", "media_player.cuisine"), l.map { it.nom })
        // Le lecteur de la carte musique n'est proposé que s'il est montré ; rien de montré : rien de proposé.
        assertEquals(listOf("media_player.cuisine"), VueReconnues.lecteurs(setOf("media_player.cuisine"), "media_player.salon") { null }.map { it.id })
        assertTrue(VueReconnues.lecteurs(setOf("light.salon"), null) { null }.isEmpty())
    }

    // ----- Relecture de sécurité : artiste vide, bornes en points de code, pagination -----

    @Test fun `un artiste vide est accepte, comme le site, et ne laisse pas de trace dans les textes`() {
        val vide = ligne().replace("\"artiste\":\"Clara Vesper\"", "\"artiste\":\"\"")
        val r = LectureReconnues.reconnue(Json.parseToJsonElement(vide).jsonObject)!!
        assertEquals("", r.artiste)
        assertEquals("", LectureReconnues.reconnue(Json.parseToJsonElement(ligne().replace("\"artiste\":\"Clara Vesper\"", "\"artiste\":\"   \"")).jsonObject)!!.artiste)
        // Le champ reste obligatoire.
        assertNull(LectureReconnues.reconnue(Json.parseToJsonElement(ligne().replace("\"artiste\":\"Clara Vesper\",", "")).jsonObject))
        assertEquals("NM", VueReconnues.initiales(r))
        assertEquals("Artiste inconnu", VueReconnues.artiste(r))
        assertEquals("Clara Vesper", VueReconnues.artiste(r.copy(artiste = "Clara Vesper")))
        assertEquals("Les Néons de minuit", MusiquesAEcouter.element(r))
        assertEquals("https://www.deezer.com/search/Les%20N%C3%A9ons%20de%20minuit", VueReconnues.rechercheDeezer(r))
        assertEquals(1, VueReconnues.filtre(listOf(r), "néons", null).size)
        // La copie relit la même ligne.
        assertEquals(listOf(r), LectureReconnues.depuisCopie(LectureReconnues.versCopie(listOf(r))))
    }

    @Test fun `les bornes se comptent en points de code, comme le site`() {
        val emoji = "\uD83C\uDFB5" // une note de musique : 1 point de code, 2 caractères
        val juste = emoji.repeat(LectureReconnues.TITRE_MAX)
        val r = LectureReconnues.reconnue(Json.parseToJsonElement(ligne().replace("Les Néons de minuit", juste)).jsonObject)
        assertEquals(juste, r?.titre)
        assertNull(LectureReconnues.reconnue(Json.parseToJsonElement(ligne().replace("Les Néons de minuit", juste + emoji)).jsonObject))
        val artiste = emoji.repeat(LectureReconnues.ARTISTE_MAX)
        assertEquals(artiste, LectureReconnues.reconnue(Json.parseToJsonElement(ligne().replace("Clara Vesper", artiste)).jsonObject)?.artiste)
    }

    @Test fun `une suite qui ne recule pas est rejetee`() = runTest {
        val p = FaussePorte(
            200 to """{"reconnues":[${ligne()}],"suite":1765400000000}""",
            200 to """{"reconnues":[${ligne()}],"suite":1765500000001}""",
            200 to """{"reconnues":[${ligne()}],"suite":1765399999999}""",
        )
        val c = ClientReconnues(p)
        assertNull(c.liste(avant = 1_765_400_000_000).suite)
        assertNull(c.liste(avant = 1_765_400_000_000).suite)
        assertEquals(1_765_399_999_999, c.liste(avant = 1_765_400_000_000).suite)
    }

    @Test fun `une page sans rien de nouveau fait demander la suivante, en nombre borne`() = runTest {
        val deja = listOf(r(id1, 10))
        val p = FaussePorte(
            200 to """{"reconnues":[${ligne(id1)}],"suite":900}""",
            200 to """{"reconnues":[${ligne(id1)},${ligne(id2)}],"suite":800}""",
        )
        val page = ClientReconnues(p).suivante(deja, avant = 1000)
        assertEquals(listOf(id2), page.reconnues.map { it.id })
        assertEquals(800L, page.suite)
        assertEquals(listOf("/site/app/musique/reconnues?avant=1000&n=50", "/site/app/musique/reconnues?avant=900&n=50"), p.appels.map { it.second })
        // Rien de neuf, page après page : on s'arrête au bout de SUITES_MAX demandes, la suite rendue.
        val q = FaussePorte(*Array(10) { i -> 200 to """{"reconnues":[${ligne(id1)}],"suite":${900 - i}}""" })
        val vide = ClientReconnues(q).suivante(deja, avant = 1000)
        assertTrue(vide.reconnues.isEmpty())
        assertEquals(ClientReconnues.SUITES_MAX, q.appels.size)
        // La fin de la liste : on s'arrête aussi.
        val fin = FaussePorte(200 to """{"reconnues":[${ligne(id1)}],"suite":null}""")
        assertNull(ClientReconnues(fin).suivante(deja, avant = 1000).suite)
        assertEquals(1, fin.appels.size)
    }
}
