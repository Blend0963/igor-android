package work.igor.commun

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Une fausse porte : répond d'après un script et retient ce qu'on lui a demandé. */
private class FaussePorte(vararg reponses: Pair<Int, String>) : Porte {
    val appels = mutableListOf<Triple<String, String, String?>>()
    private val file = ArrayDeque(reponses.toList())
    override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
        appels += Triple(method, path, body?.decodeToString())
        val (statut, texte) = file.removeFirst()
        return Answer(statut, texte)
    }
}

/** « Mises à jour » (plan 7, § 1.3) : le client, le décodage strict et les règles. Valeurs inventées. */
class MisesAJourTest {
    private val jeton = "0123456789abcdef0123456789abcdef"
    private val id = "0123456789abcdef"
    private val h = 1_765_000_000_000L

    private fun etat(phase: String = "repos", code: String = "ok", retour: String = "aucun", idEtat: String = id, de: String = "0.66.0", vers: String = "0.66.1", depuis: Long = h - 60_000) =
        """{"id":"$idEtat","phase":"$phase","code":"$code","de":"$de","vers":"$vers","depuis":$depuis,"retour":"$retour"}"""

    private fun igor(etat: String? = etat(), installee: String? = "0.66.1", disponible: String? = "0.67.0", service: String = "pret", journal: String = "[]") =
        """{"installee":${installee?.let { "\"$it\"" }},"disponible":${disponible?.let { "\"$it\"" }},"verifiee_a":${h - 240_000},"a_jour":false,"service":"$service","etat":$etat,"journal":$journal}"""

    private fun tout(igor: String = igor(), application: String = "null", maison: String = """{"joignable":true,"disponibles":4,"en_cours":0}""") =
        """{"ok":true,"at":$h,"igor":$igor,"application":$application,"maison":$maison}"""

    private fun ligne(idLigne: String = "update.essai_un", genre: String = "integration", plus: String = "") =
        """{"id":"$idLigne","nom":"Essai un","genre":"$genre","installee":"1.0.0","nouvelle":"1.1.0","en_cours":false,"progression":null,"resume":null,"lien":null,"installable":true,"sauvegarde":false,"redemarre":false,"notes":true,"ignoree":false$plus}"""

    private fun illisible(bloc: () -> Unit) {
        val e = runCatching(bloc).exceptionOrNull()
        assertTrue("attendu : une réponse refusée", e is SiteException)
        assertEquals(MajWire.ILLISIBLE, e!!.message)
    }

    // ── Le décodage ────────────────────────────────────────────────────────────

    @Test fun `the whole screen is read as the site gives it`() {
        val journal = """[{"at":${h - 1000},"code":"ok","de":"0.66.0","vers":"0.66.1","par":"Téléphone d'essai"},{"at":1,"code":"retour-fait","de":"0.65.0","vers":"0.66.0"}]"""
        val apk = """{"disponible":"1.0.8","publiee_a":${h - 5000},"lien":"https://github.com/Blend0963/igor-android/releases/tag/v1.0.8"}"""
        val t = MajWire.tout(tout(igor(journal = journal), apk))
        assertEquals(h, t.a)
        assertEquals("0.66.1", t.igor.installee)
        assertEquals("0.67.0", t.igor.disponible)
        assertEquals(h - 240_000, t.igor.verifieeA)
        assertFalse(t.igor.aJour)
        assertEquals("pret", t.igor.service)
        assertEquals(MajEtat(id, "repos", "ok", "0.66.0", "0.66.1", h - 60_000, "aucun"), t.igor.etat)
        assertEquals(listOf(MajLigneJournal(h - 1000, "ok", "0.66.0", "0.66.1", "Téléphone d'essai"), MajLigneJournal(1, "retour-fait", "0.65.0", "0.66.0", null)), t.igor.journal)
        assertEquals(MajApplication("1.0.8", h - 5000, "https://github.com/Blend0963/igor-android/releases/tag/v1.0.8"), t.application)
        assertEquals(MajMaisonResume(true, 4, 0), t.maison)
    }

    @Test fun `unknown values are null, never invented`() {
        val t = MajWire.tout(tout(igor(etat = null, installee = null, disponible = null, service = "absent"), maison = """{"joignable":false,"disponibles":0,"en_cours":0}"""))
        assertNull(t.igor.installee); assertNull(t.igor.disponible); assertNull(t.igor.etat); assertNull(t.application)
        assertEquals("absent", t.igor.service)
        assertFalse(t.maison.joignable)
        // « 0.0.0 » : ce que le service écrit quand il ne sait pas.
        val e = MajWire.etatIgor("""{"ok":true,"at":$h,"igor":${igor(etat(de = "0.0.0", idEtat = ""))}}""").etat!!
        assertNull(e.de); assertEquals("", e.id)
    }

    @Test fun `a word outside the closed lists refuses the answer`() {
        illisible { MajWire.tout(tout(igor(service = "parfait"))) }
        illisible { MajWire.tout(tout(igor(etat(phase = "explosion")))) }
        illisible { MajWire.tout(tout(igor(etat(code = "<b>ok</b>")))) }
        illisible { MajWire.tout(tout(igor(etat(retour = "peut-etre")))) }
        illisible { MajWire.tout(tout(igor(etat(idEtat = "pas-un-identifiant")))) }
        illisible { MajWire.tout(tout(igor(installee = "0.66.1; rm -rf"))) }
        illisible { MajWire.tout(tout(igor(disponible = "v0.67"))) }
        illisible { MajWire.tout(tout(igor(etat(vers = "1.2")))) }
        illisible { MajWire.tout("""{"ok":false,"error":"x"}""") }
        illisible { MajWire.tout("pas du JSON") }
        illisible { MajWire.tout(tout(maison = """{"joignable":"oui","disponibles":4,"en_cours":0}""")) }
        illisible { MajWire.tout(tout(maison = """{"joignable":true,"disponibles":-1,"en_cours":0}""")) }
        illisible { MajWire.etatIgor("""{"ok":true}""") }
    }

    @Test fun `a bad journal line is left out, ten lines at most, the name is cleaned`() {
        val bonne = { n: Int -> """{"at":$n,"code":"ok","de":"0.1.0","vers":"0.1.$n"}""" }
        val journal = "[" + (listOf("""{"at":1,"code":"inventé","de":"0.1.0","vers":"0.1.1"}""", """{"at":2,"code":"ok","de":"x","vers":"0.1.1"}""", "7",
            """{"at":3,"code":"ok","de":"0.1.0","vers":"0.1.1","par":"Nom\u0007 \u202Eavec  des pièges ${"x".repeat(200)}"}""") + (4..14).map(bonne)).joinToString(",") + "]"
        val lu = MajWire.tout(tout(igor(journal = journal))).igor.journal
        // Les dix premières entrées seulement sont regardées ; trois d'entre elles sont mal formées.
        assertEquals(7, lu.size)
        assertEquals(80, lu[0].par!!.length)
        assertTrue(lu[0].par!!.startsWith("Nom avec des pièges x"))
    }

    @Test fun `the APK link is kept only if it is exactly the release page of that version`() {
        val apk = { lien: String, v: String -> MajWire.tout(tout(application = """{"disponible":"$v","publiee_a":1,"lien":"$lien"}""")).application }
        assertEquals("https://github.com/Blend0963/igor-android/releases/tag/v1.0.8", apk("https://github.com/Blend0963/igor-android/releases/tag/v1.0.8", "1.0.8")!!.lien)
        // Ailleurs, une autre version, du texte après, un autre protocole : la version est annoncée, le lien oublié.
        for (lien in listOf("https://exemple.invalid/igor.apk", "https://github.com/Blend0963/igor-android/releases/tag/v1.0.9",
            "https://github.com/Blend0963/igor-android/releases/tag/v1.0.8/../../autre", "http://github.com/Blend0963/igor-android/releases/tag/v1.0.8",
            "https://github.com.exemple.invalid/Blend0963/igor-android/releases/tag/v1.0.8", "")) {
            val a = apk(lien, "1.0.8")!!
            assertEquals("1.0.8", a.disponible); assertNull(lien, a.lien)
        }
        // Une version mal formée : pas d'annonce du tout.
        assertNull(apk("https://github.com/Blend0963/igor-android/releases/tag/v1.0", "1.0"))
        assertNull(MajWire.tout(tout(application = "\"texte\"")).application)
    }

    @Test fun `the house list is bounded and cleaned`() {
        val longue = "é".repeat(700)
        val lignes = listOf(
            ligne(),
            ligne("update.essai_deux", "coeur", ""","redemarre":false""").replace(""""redemarre":false,"notes"""", """"redemarre":false,"notes""""),
            ligne("update.piege", "licorne"),
            ligne("switch.pas_une_mise_a_jour"),
            ligne("update.MAJUSCULES"),
            """{"id":"update.sans_drapeaux","nom":"x","genre":"autre"}""",
            ligne("update.essai_un"),
            """{"id":"update.textes","nom":"  Nom\n$longue","genre":"module","installee":"$longue","nouvelle":"2","en_cours":true,"progression":62.0,"resume":"$longue","lien":"javascript:alert(1)","installable":false,"sauvegarde":true,"redemarre":false,"notes":false,"ignoree":false}""",
            """{"id":"update.lien","nom":"","genre":"appareil","installee":null,"nouvelle":"2","en_cours":false,"progression":40,"resume":"","lien":"https://exemple.invalid/notes","installable":true,"sauvegarde":false,"redemarre":false,"notes":false,"ignoree":true}""",
        )
        val vue = MajWire.maison("""{"ok":true,"at":$h,"a_jour":31,"mises_a_jour":[${lignes.joinToString(",")}]}""")
        assertEquals(31, vue.aJour)
        assertEquals(listOf("update.essai_un", "update.essai_deux", "update.textes", "update.lien"), vue.lignes.map { it.id })
        // Le cœur redémarre la maison, quoi qu'en dise le drapeau.
        assertTrue(vue.lignes[1].redemarre)
        val t = vue.lignes[2]
        assertEquals(120, t.nom.length); assertTrue(t.nom.startsWith("Nom é"))
        assertEquals(60, t.installee!!.length); assertEquals(500, t.resume!!.length)
        assertNull(t.lien); assertEquals(62, t.progression)
        val l = vue.lignes[3]
        assertEquals("update.lien", l.nom); assertNull(l.installee); assertNull(l.resume)
        assertEquals("https://exemple.invalid/notes", l.lien)
        // Pas en cours : pas de progression.
        assertNull(l.progression)
        // 200 lignes au plus.
        val beaucoup = (1..250).joinToString(",") { ligne("update.n_$it") }
        assertEquals(200, MajWire.maison("""{"ok":true,"at":1,"a_jour":0,"mises_a_jour":[$beaucoup]}""").lignes.size)
        illisible { MajWire.maison("""{"ok":true,"at":1,"a_jour":0}""") }
    }

    @Test fun `links are https only`() {
        assertEquals("https://exemple.invalid/a?b=c", MajWire.lienHttps("https://exemple.invalid/a?b=c"))
        for (l in listOf("http://exemple.invalid", "https://", "https://moi:secret@exemple.invalid/", "https://exemple.invalid/a b", "intent://x", "HTTPS://exemple.invalid\n", "file:///etc/passwd", null))
            assertNull(l, MajWire.lienHttps(l))
    }

    @Test fun `notes are text, bounded, without control characters`() {
        val n = MajWire.notes("""{"ok":true,"notes":"# Titre\n\n- un\u0000\u001B[31m\n- <script>deux</script>\t${"a".repeat(30_000)}"}""")
        assertEquals(20_000, n.length)
        assertTrue(n.startsWith("# Titre\n\n- un[31m\n- <script>deux</script>\ta"))
        assertEquals("", MajWire.notes("""{"ok":true,"notes":""}"""))
        illisible { MajWire.notes("""{"ok":true}""") }
    }

    @Test fun `what would be installed is read strictly`() {
        assertEquals(PretIgor(jeton, "0.66.1", "0.67.0", 120), MajWire.pretIgor("""{"ok":true,"jeton":"$jeton","de":"0.66.1","vers":"0.67.0","expire_dans_s":120}"""))
        illisible { MajWire.pretIgor("""{"ok":true,"jeton":"court","de":"0.66.1","vers":"0.67.0","expire_dans_s":120}""") }
        illisible { MajWire.pretIgor("""{"ok":true,"jeton":"$jeton","de":"0.66.1","vers":"la dernière","expire_dans_s":120}""") }
        illisible { MajWire.pretIgor("""{"ok":true,"jeton":"$jeton","de":"0.66.1","vers":"0.67.0"}""") }
        illisible { MajWire.pretIgor("""{"ok":true,"jeton":"$jeton","de":"0.66.1","vers":"0.67.0","expire_dans_s":86400}""") }
        assertEquals(LanceIgor(id, "0.67.0"), MajWire.lanceIgor("""{"ok":true,"id":"$id","vers":"0.67.0"}"""))
        illisible { MajWire.lanceIgor("""{"ok":true,"id":"../../etc","vers":"0.67.0"}""") }
        illisible { MajWire.lanceIgor("""{"ok":true,"id":"$id"}""") }
    }

    @Test fun `the confirmation of the house shows only what was asked`() {
        val l = { i: String -> """{"id":"$i","nom":"Nom de $i","installee":"1","nouvelle":"2","sauvegarde":true,"redemarre":false}""" }
        val corps = { lignes: String, refus: String -> """{"ok":true,"jeton":"$jeton","expire_dans_s":120,"lignes":[$lignes],"refusees":[$refus]}""" }
        val demandes = listOf("update.a", "update.b", "update.c")
        val p = MajWire.pretMaison(corps(l("update.b") + "," + l("update.a"), """{"id":"update.c","raison":"non installable"},{"id":"update.c","raison":"<i>autre</i>"},{"id":"pas.ca","raison":"à jour"}"""), demandes)
        // L'ordre du site, pas celui de la demande.
        assertEquals(listOf("update.b", "update.a"), p.lignes.map { it.id })
        assertEquals(LigneMaison("update.b", "Nom de update.b", "1", "2", true, false), p.lignes[0])
        assertEquals(listOf(RefusMaison("update.c", "non installable"), RefusMaison("update.c", "refusée")), p.refusees)
        assertEquals(120, p.expireDansS)
        // Une ligne que personne n'a demandée, une ligne en double, aucune ligne : tout est refusé.
        illisible { MajWire.pretMaison(corps(l("update.a") + "," + l("update.home_assistant_core_update"), ""), demandes) }
        illisible { MajWire.pretMaison(corps(l("update.a") + "," + l("update.a"), ""), demandes) }
        illisible { MajWire.pretMaison(corps("", ""), demandes) }
        illisible { MajWire.pretMaison(corps(""""update.a"""", ""), demandes) }
        illisible { MajWire.pretMaison("""{"ok":true,"jeton":"x","expire_dans_s":120,"lignes":[${l("update.a")}],"refusees":[]}""", demandes) }

        val lance = MajWire.lanceMaison("""{"ok":true,"lancees":["update.a","pas une entité",7],"refusees":[{"id":"update.b","raison":"version changée"}]}""")
        assertEquals(LanceMaison(listOf("update.a"), listOf(RefusMaison("update.b", "version changée"))), lance)
        illisible { MajWire.lanceMaison("""{"ok":true}""") }
    }

    @Test fun `tokens never show in a toString`() {
        assertFalse(PretIgor(jeton, "0.66.1", "0.67.0", 120).toString().contains(jeton))
        assertFalse(PretMaison(jeton, 120, emptyList(), emptyList()).toString().contains(jeton))
    }

    // ── Le client, par une fausse porte ────────────────────────────────────────

    @Test fun `each call goes to its route, with its body`() = runTest {
        val p = FaussePorte(
            200 to tout(), 200 to """{"ok":true,"at":$h,"igor":${igor()}}""",
            200 to """{"ok":true,"jeton":"$jeton","de":"0.66.1","vers":"0.67.0","expire_dans_s":120}""",
            202 to """{"ok":true,"id":"$id","vers":"0.67.0"}""",
            200 to """{"ok":true,"at":$h,"a_jour":3,"mises_a_jour":[${ligne()}]}""",
            200 to """{"ok":true,"at":$h,"a_jour":3,"mises_a_jour":[${ligne()}]}""",
            200 to """{"ok":true,"notes":"Des notes."}""",
            200 to """{"ok":true,"jeton":"$jeton","expire_dans_s":120,"lignes":[{"id":"update.essai_un","nom":"Essai un","installee":"1.0.0","nouvelle":"1.1.0","sauvegarde":false,"redemarre":false}],"refusees":[]}""",
            202 to """{"ok":true,"lancees":["update.essai_un"],"refusees":[]}""",
        )
        val c = ClientMaj(p)
        assertEquals("0.67.0", c.tout().igor.disponible)
        assertEquals("pret", c.etatIgor().service)
        assertEquals("0.67.0", c.prepareIgor().vers)
        assertEquals(id, c.lanceIgor(jeton).id)
        assertEquals(listOf("update.essai_un"), c.maison().map { it.id })
        assertEquals(3, c.maisonVue().aJour)
        assertEquals("Des notes.", c.notes("update.essai_un"))
        assertEquals(1, c.prepareMaison(listOf("update.essai_un")).lignes.size)
        assertEquals(listOf("update.essai_un"), c.installeMaison(jeton, true).lancees)
        assertEquals(listOf(
            Triple("GET", "/site/app/maj", null),
            Triple("GET", "/site/app/maj/igor/etat", null),
            Triple("POST", "/site/app/maj/igor/preparer", """{"v":1}"""),
            Triple("POST", "/site/app/maj/igor/lancer", """{"v":1,"jeton":"$jeton"}"""),
            Triple("GET", "/site/app/maj/maison", null),
            Triple("GET", "/site/app/maj/maison", null),
            Triple("POST", "/site/app/maj/maison/notes", """{"v":1,"id":"update.essai_un"}"""),
            Triple("POST", "/site/app/maj/maison/preparer", """{"v":1,"ids":["update.essai_un"]}"""),
            Triple("POST", "/site/app/maj/maison/installer", """{"v":1,"jeton":"$jeton","sauvegarde":true}"""),
        ), p.appels)
        // Aucun identifiant dans une adresse : minuscules, « / » et « - » seulement.
        assertTrue(p.appels.all { Regex("^[a-z/-]+$").matches(it.second) })
    }

    @Test fun `every refusal of the site becomes a clear message, with its word`() = runTest {
        val cas = listOf(
            Triple(409, "à jour", "déjà à jour"), Triple(409, "en cours", "déjà en cours"), Triple(409, "intervention", "maj-tout.sh"),
            Triple(502, "version illisible", "illisible"), Triple(503, "service absent", "service de mise à jour"),
            Triple(429, "too soon", "Trop de demandes"), Triple(403, "not allowed", "administrateur"), Triple(403, "jeton refusé", "expiré"),
            Triple(400, "requête refusée", "refusé la demande"), Triple(502, "maison injoignable", "Home Assistant ne répond pas"),
            Triple(503, "non réglé", "pas branchées"), Triple(409, "rien à installer", "Rien à installer"), Triple(404, "inconnue", "n'existe plus"),
            Triple(401, "refused", "reconnu"),
        )
        for ((statut, mot, extrait) in cas) {
            val e = runCatching { ClientMaj(FaussePorte(statut to """{"ok":false,"error":"$mot"}""")).prepareIgor() }.exceptionOrNull() as SiteException
            assertEquals(statut, e.status); assertEquals(mot, e.error)
            assertTrue("$statut $mot : ${e.message}", e.message!!.contains(extrait))
        }
        // 404 sans mot : le site est trop ancien.
        val vieux = runCatching { ClientMaj(FaussePorte(404 to "<html>Not Found</html>")).tout() }.exceptionOrNull() as SiteException
        assertEquals(404, vieux.status); assertNull(vieux.error); assertTrue(vieux.message!!.contains("trop ancien"))
        // Un mot inconnu n'est ni gardé ni montré.
        val autre = runCatching { ClientMaj(FaussePorte(500 to """{"ok":false,"error":"<script>alert(1)</script>"}""")).tout() }.exceptionOrNull() as SiteException
        assertNull(autre.error); assertEquals("Le site a répondu 500.", autre.message)
        // Aucun message ne répète le corps du site ni un jeton.
        val j = runCatching { ClientMaj(FaussePorte(403 to """{"ok":false,"error":"jeton refusé","jeton":"$jeton"}""")).lanceIgor(jeton) }.exceptionOrNull() as SiteException
        assertFalse(j.message!!.contains(jeton))
    }

    @Test fun `the expected status only, 200 for a reading and 202 for a launch`() = runTest {
        val lance = """{"ok":true,"id":"$id","vers":"0.67.0"}"""
        assertEquals(MajWire.ILLISIBLE, runCatching { ClientMaj(FaussePorte(200 to lance)).lanceIgor(jeton) }.exceptionOrNull()!!.message)
        assertEquals(MajWire.ILLISIBLE, runCatching { ClientMaj(FaussePorte(202 to tout())).tout() }.exceptionOrNull()!!.message)
        assertEquals(MajWire.ILLISIBLE, runCatching { ClientMaj(FaussePorte(200 to """{"ok":true,"lancees":[],"refusees":[]}""")).installeMaison(jeton, false) }.exceptionOrNull()!!.message)
    }

    @Test fun `a malformed request never leaves the phone`() = runTest {
        val p = FaussePorte()
        val c = ClientMaj(p)
        assertTrue(runCatching { c.lanceIgor("pas-un-jeton") }.exceptionOrNull() is SiteException)
        assertTrue(runCatching { c.installeMaison("", true) }.exceptionOrNull() is SiteException)
        assertTrue(runCatching { c.notes("light.salon") }.exceptionOrNull() is SiteException)
        assertTrue(runCatching { c.prepareMaison(emptyList()) }.exceptionOrNull() is SiteException)
        assertTrue(runCatching { c.prepareMaison(listOf("update.a", "update.a")) }.exceptionOrNull() is SiteException)
        assertTrue(runCatching { c.prepareMaison(listOf("update.a", "script.b")) }.exceptionOrNull() is SiteException)
        assertTrue(runCatching { c.prepareMaison((1..31).map { "update.n_$it" }) }.exceptionOrNull() is SiteException)
        assertEquals(0, p.appels.size)
    }

    // ── Les règles ─────────────────────────────────────────────────────────────

    private fun vu(phase: String, code: String = "ok", retour: String = "aucun", idEtat: String = id, installee: String? = "0.66.1", depuis: Long = h) =
        MajIgor(installee, "0.67.0", h, false, "pret", MajEtat(idEtat, phase, code, "0.66.1", "0.67.0", depuis, retour), emptyList())

    @Test fun `the follow-up, phase by phase`() {
        assertEquals(SuiviIgor.EnCours("demandee"), MajRegles.suivi(vu("demandee"), id, 0))
        assertEquals(SuiviIgor.EnCours("telechargement"), MajRegles.suivi(vu("telechargement"), id, 0))
        assertEquals(SuiviIgor.EnCours("redemarrage"), MajRegles.suivi(vu("redemarrage"), id, 0))
        assertEquals(SuiviIgor.EnCours("verification"), MajRegles.suivi(vu("verification"), id, 0))
        assertEquals(SuiviIgor.RetourArriere, MajRegles.suivi(vu("retour", "sante"), id, 0))
        assertEquals(SuiviIgor.Fait("0.67.0"), MajRegles.suivi(vu("fait"), id, 0))
        assertEquals(SuiviIgor.Echec("retour-fait", "fait", "0.66.1"), MajRegles.suivi(vu("echec", "retour-fait", "fait"), id, 0))
        assertEquals(SuiviIgor.Echec("trop-tot", "aucun", null), MajRegles.suivi(vu("echec", "trop-tot"), id, 0))
        assertEquals(SuiviIgor.Panne("retour-echoue"), MajRegles.suivi(vu("panne", "retour-echoue", "echoue"), id, 0))
        assertEquals(SuiviIgor.Panne("sante"), MajRegles.suivi(vu("panne", "sante"), id, 0))
    }

    @Test fun `silent for three minutes then back, done`() {
        // Le site se tait : c'est le redémarrage, tant que cela ne dure pas dix minutes.
        assertEquals(SuiviIgor.Redemarre, MajRegles.suivi(null, id, 0))
        assertEquals(SuiviIgor.Redemarre, MajRegles.suivi(null, id, 3 * 60_000L))
        assertEquals(SuiviIgor.Redemarre, MajRegles.suivi(null, id, MajRegles.MUET_MAX_MS - 1))
        assertFalse(MajRegles.suivi(null, id, 3 * 60_000L).fini)
        // Il revient, avec l'état de cette demande.
        val revenu = MajRegles.suivi(vu("fait", installee = "0.67.0"), id, 0, "0.67.0")
        assertEquals(SuiviIgor.Fait("0.67.0"), revenu)
        assertTrue(revenu.fini)
    }

    @Test fun `silent for ten minutes, the rescue message`() {
        val s = MajRegles.suivi(null, id, MajRegles.MUET_MAX_MS)
        assertEquals(SuiviIgor.Secours, s)
        assertTrue(s.fini)
        assertTrue(MajRegles.explication(s).contains("maj-tout.sh"))
        assertEquals("Igor ne répond plus", MajRegles.titre(s))
    }

    @Test fun `a failure with the way back done says which version is back`() {
        val s = MajRegles.suivi(vu("echec", "retour-fait", "fait"), id, 0)
        assertTrue(s.fini)
        assertEquals("La mise à jour n'a pas pris. Igor est revenu en 0.66.1.", MajRegles.explication(s))
        val e = MajRegles.etapes(s)
        assertEquals(listOf(EtatEtape.Faite, EtatEtape.Faite, EtatEtape.Faite, EtatEtape.Ratee, EtatEtape.Faite), e.map { it.etat })
        assertEquals("Retour à l'ancienne version", e.last().titre)
        assertEquals("0.66.1 répond · rien n'a été perdu", e.last().detail)
    }

    @Test fun `the state of another request is not ours`() {
        val autre = "fedcba9876543210"
        // La demande n'est pas encore prise : l'état est encore celui d'avant.
        assertEquals(SuiviIgor.Demandee, MajRegles.suivi(vu("fait", idEtat = autre), id, 0, "0.67.0", 5_000))
        assertEquals(SuiviIgor.Demandee, MajRegles.suivi(vu("echec", "retour-fait", "fait", idEtat = autre), id, 0, "0.67.0", 5_000))
        // Jamais prise en dix minutes : sans nouvelles.
        assertEquals(SuiviIgor.SansNouvelles, MajRegles.suivi(vu("repos", idEtat = autre), id, 0, "0.67.0", MajRegles.MUET_MAX_MS))
        // L'état a été réécrit sans identifiant, mais la version voulue est en service : c'est fait.
        assertEquals(SuiviIgor.Fait("0.67.0"), MajRegles.suivi(vu("repos", idEtat = "", installee = "0.67.0"), id, 0, "0.67.0", 60_000))
        assertEquals(SuiviIgor.Fait("0.67.0"), MajRegles.suivi(MajIgor("0.67.0", "0.67.0", h, true, "absent", null, emptyList()), id, 0, "0.67.0"))
        assertEquals(SuiviIgor.Demandee, MajRegles.suivi(MajIgor("0.66.1", "0.67.0", h, false, "absent", null, emptyList()), id, 0, "0.67.0"))
    }

    @Test fun `a phase older than twenty minutes is without news`() {
        val vieille = vu("verification", depuis = h - MajRegles.PHASE_MAX_MS - 1)
        assertEquals(SuiviIgor.SansNouvelles, MajRegles.suivi(vieille, id, 0, maintenant = h))
        assertEquals(SuiviIgor.EnCours("verification"), MajRegles.suivi(vu("verification", depuis = h - 60_000), id, 0, maintenant = h))
        assertEquals(SuiviIgor.SansNouvelles, MajRegles.suivi(vu("retour", "sante", depuis = 0), id, 0, maintenant = h))
        // Une mise à jour finie, même ancienne, reste finie.
        assertEquals(SuiviIgor.Fait("0.67.0"), MajRegles.suivi(vu("fait", depuis = 0), id, 0, maintenant = h))
        assertTrue(MajRegles.explication(SuiviIgor.SansNouvelles).contains("maj-tout.sh"))
        assertTrue(MajRegles.etapes(SuiviIgor.SansNouvelles).isEmpty())
    }

    @Test fun `the steps follow the phases`() {
        val f = EtatEtape.Faite; val c = EtatEtape.EnCours; val v = EtatEtape.AVenir; val r = EtatEtape.Ratee
        fun etats(s: SuiviIgor) = MajRegles.etapes(s).map { it.etat }
        assertEquals(listOf(c, v, v, v), etats(SuiviIgor.Demandee))
        assertEquals(listOf(f, c, v, v), etats(SuiviIgor.EnCours("demandee")))
        assertEquals(listOf(f, c, v, v), etats(SuiviIgor.EnCours("telechargement")))
        assertEquals(listOf(f, f, c, v), etats(SuiviIgor.EnCours("redemarrage")))
        assertEquals(listOf(f, f, c, v), etats(SuiviIgor.Redemarre))
        assertEquals(listOf(f, f, f, c), etats(SuiviIgor.EnCours("verification")))
        assertEquals(listOf(f, f, f, r, c), etats(SuiviIgor.RetourArriere))
        assertEquals(listOf(f, f, f, f), etats(SuiviIgor.Fait("0.67.0")))
        assertEquals(listOf(f, f, f, r, r), etats(SuiviIgor.Panne("retour-echoue")))
        assertEquals(listOf(f, f, f, r, r), etats(SuiviIgor.Panne("sante")))
        // Un refus avant tout changement : pas de fausses étapes.
        val refus = MajRegles.etapes(SuiviIgor.Echec("image-absente", "aucun", null))
        assertEquals(listOf(f, r), refus.map { it.etat })
        assertEquals(MajRegles.phrase("image-absente"), refus[1].detail)
        assertEquals("Igor redémarre…", MajRegles.titre(SuiviIgor.Redemarre))
        assertTrue(MajRegles.explication(SuiviIgor.Redemarre).contains("c'est normal"))
        assertTrue(MajRegles.explication(SuiviIgor.EnCours("redemarrage")).contains("c'est normal"))
        assertTrue(MajRegles.explication(SuiviIgor.EnCours("verification")).contains("contrôle de santé"))
        assertTrue(MajRegles.explication(SuiviIgor.EnCours("telechargement")).contains("va redémarrer"))
        // Un refus avant tout changement : Igor n'a pas bougé ; une interruption : on ne l'affirme pas.
        assertTrue(MajRegles.explication(SuiviIgor.Echec("trop-tot", "aucun", null)).contains("n'a pas changé"))
        assertEquals(MajRegles.phrase("interrompue"), MajRegles.explication(SuiviIgor.Echec("interrompue", "aucun", null)))
        assertTrue(MajRegles.explication(SuiviIgor.Panne("retour-echoue")).contains("maj-tout.sh"))
        assertTrue(MajRegles.explication(SuiviIgor.Panne("sante")).contains("maj-tout.sh"))
        // Chaque état a un titre.
        for (s in listOf(SuiviIgor.Demandee, SuiviIgor.EnCours("demandee"), SuiviIgor.EnCours("verification"), SuiviIgor.RetourArriere, SuiviIgor.SansNouvelles,
            SuiviIgor.Fait(null), SuiviIgor.Echec("sante", "aucun", null), SuiviIgor.Panne("sante"), SuiviIgor.Secours)) assertTrue(MajRegles.titre(s).isNotBlank())
    }

    @Test fun `install all leaves the core and the system aside`() {
        fun l(i: String, genre: String, installable: Boolean = true, enCours: Boolean = false, ignoree: Boolean = false, redemarre: Boolean = false) =
            MajMaison("update.$i", i, genre, "1", "2", enCours, null, null, null, installable, false, redemarre, false, ignoree)
        val lignes = listOf(l("en_cours", "module", installable = false, enCours = true), l("coeur", "coeur", redemarre = true), l("systeme", "systeme", redemarre = true),
            l("superviseur", "superviseur"), l("module", "module"), l("integration", "integration"), l("prise", "appareil"), l("autre", "autre"),
            l("fige", "integration", installable = false), l("ignoree", "integration", ignoree = true), l("redemarre", "autre", redemarre = true))
        assertEquals(listOf("update.superviseur", "update.module", "update.integration", "update.prise", "update.autre"), MajRegles.toutInstaller(lignes))
        assertTrue(MajRegles.toutInstaller(listOf(l("coeur", "coeur"), l("systeme", "systeme"))).isEmpty())
        // 30 au plus : ce que le site accepte en une fois.
        assertEquals(30, MajRegles.toutInstaller((1..45).map { l("n_$it", "integration") }).size)
    }

    @Test fun `every closed word has its sentence`() {
        for (code in MajMots.CODES) {
            assertTrue(code, MajRegles.phrase(code) != "Raison inconnue." && MajRegles.phrase(code).endsWith("."))
            assertTrue(code, MajRegles.court(code) != "inconnue")
        }
        assertEquals("Raison inconnue.", MajRegles.phrase("<b>"))
        assertTrue(MajRegles.phrase("intervention").contains("maj-tout.sh"))
        for (r in MajWire.RAISONS) assertTrue(r, MajRegles.raison(r) != "refusée par le site")
        assertEquals("refusée par le site", MajRegles.raison("refusée"))
        // Chaque mot d'erreur du site a un message qui n'est pas le repli « Le site a répondu… ».
        for (mot in MajWire.MOTS - setOf("refused", "replayed", "clock", "no role", "not allowed", "too soon", "requête refusée"))
            assertFalse(mot, MajRegles.refus(409, mot).startsWith("Le site a répondu"))
        assertTrue(MajRegles.refus(403, "not allowed").contains("administrateur"))
        assertTrue(MajRegles.refus(404, null).contains("trop ancien"))
    }

    @Test fun `versions compare by numbers, not by letters`() {
        assertTrue(MajRegles.plusRecente("0.67.0", "0.66.1"))
        assertTrue(MajRegles.plusRecente("0.100.0", "0.99.9"))
        assertTrue(MajRegles.plusRecente("1.0.10", "1.0.9"))
        assertFalse(MajRegles.plusRecente("0.66.1", "0.66.1"))
        assertFalse(MajRegles.plusRecente("0.66.0", "0.66.1"))
        assertFalse(MajRegles.plusRecente("0.0.0-local", "0.66.1"))
        assertFalse(MajRegles.plusRecente("0.67.0", null))
        assertTrue(MajRegles.enCours(vu("retour", "sante")))
        assertFalse(MajRegles.enCours(vu("echec", "retour-fait", "fait")))
        assertFalse(MajRegles.enCours(null))
    }
}
