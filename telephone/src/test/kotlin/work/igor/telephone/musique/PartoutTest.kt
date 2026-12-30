package work.igor.telephone.musique

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.musique.ArretMusique
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ClientPartout
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EnceintePartout
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.GenreEnceinte
import work.igor.voiture.musique.LigneParoles
import work.igor.voiture.musique.SelectionVue
import work.igor.voiture.musique.SuiteMusique
import work.igor.voiture.musique.TypeMusique
import work.igor.voiture.musique.VuePartout

/** La musique partout au téléphone (croquis 239) : ce qui se décide sans écran ni réseau, puis les gestes, Igor joué ici. */
class PartoutTest {
    private fun x(g: GenreEnceinte, etat: EtatLecture = EtatLecture.Arret, lecteur: String? = "l.${g.mot}", ici: Boolean = g == GenreEnceinte.Telephone, present: Boolean = true, groupe: List<String> = emptyList(), nom: String = g.mot) =
        EnceintePartout(g, nom, lecteur, etat, ici, present, titre = if (etat == EtatLecture.Arret) null else "Un titre", groupe = groupe)
    private val tel = x(GenreEnceinte.Telephone); private val auto = x(GenreEnceinte.Voiture); private val salon = x(GenreEnceinte.Maison)
    private fun vue(vararg l: EnceintePartout, joue: EnceintePartout? = null, proposer: EnceintePartout? = null, suite: SuiteMusique = SuiteMusique.Proposer) = VuePartout(l.toList(), joue, proposer, suite)

    // ── Les paroles ──

    private val paroles = listOf(LigneParoles(1_000, "a"), LigneParoles(5_000, "b"), LigneParoles(5_000, "b2"), LigneParoles(9_000, "c"))
    @Test fun `la ligne courante - la derniere commencee, aucune avant la premiere`() {
        assertEquals(-1, ReglesPartoutTel.ligne(paroles, 0)); assertEquals(0, ReglesPartoutTel.ligne(paroles, 1_000)); assertEquals(0, ReglesPartoutTel.ligne(paroles, 4_999))
        assertEquals(2, ReglesPartoutTel.ligne(paroles, 5_000)); assertEquals(3, ReglesPartoutTel.ligne(paroles, 500_000)); assertEquals(-1, ReglesPartoutTel.ligne(emptyList(), 10))
        assertEquals(-1, ReglesPartoutTel.ligne(listOf(LigneParoles(null, "sans heure")), 10)); assertEquals(1, ReglesPartoutTel.ligne(listOf(LigneParoles(1, "a"), LigneParoles(2, "b"), LigneParoles(null, "?")), 10))
    }

    @Test fun `l'horloge des paroles - une position arrondie ne fait pas reculer, un saut est suivi`() {
        val h = HorlogeParoles()
        // Le morceau a commencé à 10 000 ; Igor dit des secondes entières, donc jusqu'à une seconde de retard.
        h.recale("t", 12, 12_900, true); assertEquals(12_000, h.position(12_900)); h.recale("t", 15, 15_100, true); assertEquals(15_000, h.position(15_100))
        h.recale("t", 17, 17_950, true); assertEquals(17_850, h.position(17_950))
        h.recale("t", 90, 18_000, true); assertEquals(90_000, h.position(18_000))
        h.recale("t", 91, 19_000, false); assertEquals(91_000, h.position(25_000))
        h.recale("autre", 0, 30_000, true); assertEquals(1_000, h.position(31_000))
        // Une ligne touchée : la relecture partie juste avant n'y ramène pas.
        h.va(60_000, 32_000, true); h.recale("autre", 2, 32_500, true); assertEquals(60_500, h.position(32_500)); h.recale("autre", 63, 35_500, true); assertEquals(63_500, h.position(35_500))
    }

    // ── La file ──

    @Test fun `deplacer un titre dans la file, et rester dedans`() {
        val l = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), ReglesPartoutTel.deplace(l, 0, 2)); assertEquals(listOf("d", "a", "b", "c"), ReglesPartoutTel.deplace(l, 3, 0)); assertEquals(l, ReglesPartoutTel.deplace(l, 1, 1))
        assertEquals(listOf("b", "c", "d", "a"), ReglesPartoutTel.deplace(l, 0, 99)); assertEquals(l, ReglesPartoutTel.deplace(l, 7, 0))
    }
    @Test fun `le meme titre deux fois dans la file garde deux places`() = assertEquals(listOf("u#0", "v#0", "u#1"), ReglesPartoutTel.rangs(listOf("u", "v", "u").map(::titre)).map { it.cle })
    private fun titre(u: String) = ElementMusique(u, TypeMusique.Titre, u)

    // ── Quelle enceinte ──

    @Test fun `le lecteur commande suit la musique, sinon le choix, sinon ce telephone`() {
        val a = auto.copy(etat = EtatLecture.Lecture)
        assertEquals("l.voiture", ReglesPartoutTel.aCommander(vue(tel, a, salon, joue = a), null, "l.maison"))
        assertEquals("l.maison", ReglesPartoutTel.aCommander(vue(tel, a, salon.copy(etat = EtatLecture.Pause), joue = a), "l.maison", null))
        assertEquals("une enceinte arrêtée ne se commande plus à part", "l.voiture", ReglesPartoutTel.aCommander(vue(tel, a, salon, joue = a), "l.maison", null))
        assertEquals("l.maison", ReglesPartoutTel.aCommander(vue(tel, auto, salon), null, "l.maison")); assertEquals("l.telephone", ReglesPartoutTel.aCommander(vue(tel, auto, salon), null, null))
        assertNull("un téléphone qui n'est pas encore une enceinte", ReglesPartoutTel.aCommander(vue(tel.copy(present = false), salon), null, null))
        assertNull("le téléphone d'un autre", ReglesPartoutTel.aCommander(vue(tel.copy(ici = false), salon), null, null)); assertNull(ReglesPartoutTel.aCommander(null, null, null))
    }

    @Test fun `la grande carte - ce qui est propose, sinon la pause en cours, jamais ce qui joue ici`() {
        val a = auto.copy(etat = EtatLecture.Lecture, titre = "T"); val p = tel.copy(etat = EtatLecture.Pause, titre = "T")
        assertEquals(a, ReglesPartoutTel.carte(vue(tel, a, joue = a, proposer = a))); assertEquals(p, ReglesPartoutTel.carte(vue(p, auto, joue = p)))
        assertNull(ReglesPartoutTel.carte(vue(tel, a, joue = a, proposer = a, suite = SuiteMusique.Jamais))); assertNull(ReglesPartoutTel.carte(vue(tel.copy(etat = EtatLecture.Lecture), joue = tel.copy(etat = EtatLecture.Lecture)))); assertNull(ReglesPartoutTel.carte(null))
        assertEquals("Reprendre, depuis l'autoradio", ReglesPartoutTel.reprendre(a)); assertEquals("Reprendre", ReglesPartoutTel.reprendre(p)); assertEquals("Reprendre, depuis le PC", ReglesPartoutTel.reprendre(x(GenreEnceinte.Pc)))
        assertEquals("Reprendre, depuis l'enceinte Séjour", ReglesPartoutTel.reprendre(salon.copy(nom = "Séjour")))
    }

    @Test fun `la page qui s'ouvre - la lecture si elle est ici, sinon Ecouter`() {
        val j = tel.copy(etat = EtatLecture.Lecture); val a = auto.copy(etat = EtatLecture.Lecture)
        assertEquals(PageMusiqueTel.Lecture, ReglesPartoutTel.premiere(vue(j, joue = j))); assertEquals(PageMusiqueTel.Ecouter, ReglesPartoutTel.premiere(vue(tel, a, joue = a, proposer = a))); assertEquals(PageMusiqueTel.Ecouter, ReglesPartoutTel.premiere(vue(tel)))
    }

    @Test fun `jouer ensemble - les membres, le nom, le possible`() {
        val s = salon.copy(etat = EtatLecture.Lecture, groupe = listOf("l.maison", "l.pc")); val pc = x(GenreEnceinte.Pc, EtatLecture.Lecture); val v = vue(tel, auto, s, pc, joue = s)
        assertEquals(listOf(s, pc), ReglesPartoutTel.ensemble(v)); assertEquals("maison + 1", ReglesPartoutTel.nom(v)); assertTrue(ReglesPartoutTel.groupable(v)); assertFalse(ReglesPartoutTel.groupable(vue(tel.copy(lecteur = null), s, joue = s)))
        assertFalse("sans musique, aucun groupe", ReglesPartoutTel.groupable(vue(tel, salon)))
    }

    @Test fun `les places autour de la pochette - quatre en croix, huit au plus, aucune l'une sur l'autre`() {
        assertEquals(listOf(.5f to 0f, .165f to 188f, .835f to 188f, .5f to 374f), ReglesPartoutTel.places(4))
        for (n in 1..8) { val p = ReglesPartoutTel.places(n); assertEquals(n, p.size); assertEquals("$n", n, p.toSet().size)
            for (i in p.indices) for (j in 0 until i) assertTrue("$n : $i $j", Math.abs(p[i].first - p[j].first) * 412 >= 96 || Math.abs(p[i].second - p[j].second) >= 120) }
        assertEquals(8, ReglesPartoutTel.places(20).size)
    }
    @Test fun `la pochette lachee vise l'appareil le plus proche, assez pres`() {
        val c = listOf(100f to 0f, 200f to 0f)
        assertEquals(1, ReglesPartoutTel.vise(160f, 10f, c, 92f)); assertEquals(0, ReglesPartoutTel.vise(140f, 0f, c, 92f)); assertNull(ReglesPartoutTel.vise(150f, 300f, c, 92f))
    }
    @Test fun `l'arret programme en clair`() {
        assertEquals("Aucun", ReglesPartoutTel.arret(null, 0)); assertEquals("Fin du titre", ReglesPartoutTel.arret(ArretMusique.FinDuTitre, 0)); assertEquals("Dans 28 min", ReglesPartoutTel.arret(ArretMusique.A(28 * 60_000), 0))
        assertEquals("Dans 1 min", ReglesPartoutTel.arret(ArretMusique.A(20_000), 0)); assertEquals("Aucun", ReglesPartoutTel.arret(ArretMusique.A(20_000), 30_000))
    }

    // ── Les gestes ──

    private class Site(var repond: (String, String) -> Answer) { val vu = mutableListOf<String>(); val porte = Porte { m, p, b -> val c = b?.decodeToString().orEmpty(); vu += "$m ${p.substringAfter("/musique/")} $c".trim(); repond(p, c) } }
    private fun json(joue: Int?, tel: String = "arret", auto: String = "arret", present: Boolean = true) =
        """{"enceintes":[{"genre":"telephone","nom":"Téléphone","lecteur":"l.telephone","etat":"$tel","ici":true,"present":$present,"titre":"T"},{"genre":"voiture","nom":"Autoradio","lecteur":"l.voiture","etat":"$auto","ici":false,"present":true,"titre":"T"}]${joue?.let { ",\"joue\":$it" } ?: ""},"suite":"proposer","paroles":true}"""
    private fun etat(s: Site, allume: () -> Unit = {}) = EtatPartout(ClientPartout { s.porte }, ClientMusique { s.porte }, object : EnceinteDuTelephone { override fun allume(prendre: Boolean) = allume() }, attenteMs = 1)

    @Test fun `un Igor plus ancien - la page d'avant, puis la nouvelle quand il est a jour`() = runBlocking {
        val s = Site { _, _ -> Answer(404, "{}") }; val p = etat(s); val e = EtatMusique()
        p.litVue(e); assertTrue(p.ancien); s.repond = { _, _ -> Answer(502, "{}") }; p.litVue(e); assertTrue(p.ancien)
        s.repond = { _, _ -> Answer(200, json(0, tel = "lecture")) }; p.litVue(e); assertFalse(p.ancien); assertEquals("l.telephone", e.enceinte); assertEquals(PageMusiqueTel.Lecture, p.page)
    }

    @Test fun `deplacer vers le telephone - il s'allume, la musique suit, elle repart si elle etait en pause`() = runBlocking {
        var allume = 0; val s = Site { p, _ -> if ("deplacer" in p) Answer(200, """{"ok":true,"lecteur":"l.telephone"}""") else Answer(200, json(1, auto = "pause")) }
        val p = etat(s) { allume++ }; val e = EtatMusique(); p.litVue(e); assertEquals("l.voiture", e.enceinte)
        s.repond = { c, _ -> if ("deplacer" in c) Answer(200, """{"ok":true,"lecteur":"l.telephone"}""") else Answer(200, json(0, tel = "lecture")) }
        assertTrue(p.deplace(e, p.vue!!.enceintes[0], lecture = true)); assertEquals(1, allume); assertEquals("l.telephone", e.enceinte); assertNull(p.enRoute)
        assertTrue(s.vu.toString(), s.vu.any { "deplacer" in it && "\"vers\":\"l.telephone\"" in it && "\"de\":\"l.voiture\"" in it }); assertTrue(s.vu.any { "deplacer" in it && "\"lecture\":true" in it }); assertFalse("rien à redire ensuite", s.vu.any { "commande" in it })
    }

    @Test fun `deplacer une musique en pause la laisse en pause, une musique qui joue continue`() = runBlocking {
        for ((mot, attendu) in listOf("pause" to false, "lecture" to true)) {
            val s = Site { c, _ -> if ("deplacer" in c) Answer(200, """{"ok":true,"lecteur":"l.telephone"}""") else Answer(200, json(1, auto = mot)) }
            val p = etat(s); val e = EtatMusique(); p.litVue(e); assertTrue(p.deplace(e, p.vue!!.enceintes[0]))
            assertTrue(s.vu.toString(), s.vu.any { "deplacer" in it && "\"lecture\":$attendu" in it }); assertFalse(s.vu.any { "commande" in it })
            assertEquals(if (attendu) EtatLecture.Lecture else EtatLecture.Pause, p.vue!!.joue!!.etat)
        }
    }

    @Test fun `page ouverte - l'enceinte s'allume a chaque retour, et se ferme a chaque sortie`() = runBlocking {
        val vu = mutableListOf<String>()
        val p = EtatPartout(null, null, object : EnceinteDuTelephone { override fun allume(prendre: Boolean) { vu += "allume" }; override fun pageFermee() { vu += "ferme" } })
        repeat(2) { val page = launch { p.pageOuverte() }; yield(); assertEquals("allume", vu.last()); page.cancelAndJoin(); assertEquals("ferme", vu.last()) }
        assertEquals(listOf("allume", "ferme", "allume", "ferme"), vu)
    }

    @Test fun `la position de ce telephone ne sert qu'a ce qu'il joue lui-meme`() {
        val t = tel.copy(etat = EtatLecture.Lecture); val v = vue(t, salon.copy(etat = EtatLecture.Lecture), joue = t)
        assertTrue(ReglesPartoutTel.joueIci(v, "l.telephone")); assertFalse("une enceinte commandée à part", ReglesPartoutTel.joueIci(v, "l.maison"))
        assertFalse(ReglesPartoutTel.joueIci(v, null)); assertFalse(ReglesPartoutTel.joueIci(null, "l.telephone")); assertFalse("le téléphone d'un autre", ReglesPartoutTel.joueIci(vue(t.copy(ici = false)), "l.telephone"))
    }

    @Test fun `le dernier titre a suivre reste - une suite vide ne part pas`() = runBlocking {
        val s = Site { _, _ -> Answer(200, """{"courant":{"uri":"c","type":"track","nom":"C"},"elements":[{"uri":"a","type":"track","nom":"A"}],"total":1,"modifiable":true}""") }
        val p = etat(s); val e = EtatMusique(); p.litFile("l.x"); p.range(e, "l.x", emptyList())
        assertEquals(listOf("a"), p.file!!.elements.map { it.uri }); assertEquals(1, s.vu.size); assertNull(e.avis)
        assertFalse(ReglesPartoutTel.retirable(1)); assertTrue(ReglesPartoutTel.retirable(2))
    }

    @Test fun `un appareil qui ne se reveille pas - le refus est dit, la musique reste ou elle est`() = runBlocking {
        val s = Site { p, _ -> if ("deplacer" in p) Answer(409, """{"ok":false,"error":"absente"}""") else Answer(200, json(1, auto = "lecture", present = false)) }
        val p = etat(s); val e = EtatMusique(); p.litVue(e); assertFalse(p.deplace(e, p.vue!!.enceintes[0])); assertEquals("L'appareil est éteint ou hors ligne.", e.avis); assertEquals("l.voiture", e.enceinte); assertNull(p.enRoute)
    }

    @Test fun `sans musique, toucher un appareil le choisit, et jouer part de ce telephone sinon`() = runBlocking {
        val s = Site { _, _ -> Answer(200, json(null)) }; val p = etat(s); val e = EtatMusique(); p.litVue(e); assertEquals("l.telephone", e.enceinte)
        assertTrue(p.avantDeJouer(e)); assertEquals("l.telephone", e.enceinte)
        p.deplace(e, p.vue!!.enceintes[1]); assertEquals("l.voiture", e.enceinte); assertTrue(s.vu.none { "deplacer" in it }); p.litVue(e); assertEquals("l.voiture", e.enceinte); assertTrue(p.avantDeJouer(e)); assertEquals("l.voiture", e.enceinte)
    }

    @Test fun `jouer sur un telephone endormi - il s'allume, puis est attendu`() = runBlocking {
        var n = 0; var allume = false; val s = Site { _, _ -> if (allume) n++; Answer(200, json(null, present = n > 2)) }; val p = etat(s) { allume = true }; val e = EtatMusique()
        p.litVue(e); assertNull(e.enceinte); assertTrue(p.avantDeJouer(e)); assertEquals("l.telephone", e.enceinte)
        val t = Site { _, _ -> Answer(200, json(null, present = false)) }; val q = etat(t); val f = EtatMusique(); q.litVue(f); assertFalse(q.avantDeJouer(f)); assertTrue(f.avis!!.isNotEmpty())
    }

    @Test fun `ecouter ensemble - le chef du groupe recoit le geste, un appareil sans lecteur est dit`() = runBlocking {
        val s = Site { _, _ -> Answer(200, json(1, auto = "lecture")) }; val p = etat(s); val e = EtatMusique(); p.litVue(e)
        p.groupe(e, p.vue!!.enceintes[0]); assertTrue(s.vu.toString(), s.vu.any { "lecteur/groupe" in it && "\"lecteur\":\"l.voiture\"" in it && "l.telephone" in it && "joindre" in it })
        val n = s.vu.size; p.groupe(e, p.vue!!.enceintes[0].copy(lecteur = null)); assertEquals(n, s.vu.size); assertTrue(e.avis!!.startsWith("Écoute ensemble impossible"))
    }

    @Test fun `la pause d'ici - le son s'arrete aussitot, Igor recoit une pause et non une bascule`() = runBlocking {
        var pauses = 0; val s = Site { _, _ -> Answer(200, json(0, tel = "lecture")) }
        val p = EtatPartout(ClientPartout { s.porte }, ClientMusique { s.porte }, object : EnceinteDuTelephone { override fun pause() { pauses++ } }); val e = EtatMusique(); p.litVue(e)
        assertTrue(p.bascule(e)); assertEquals(1, pauses); assertEquals(EtatLecture.Pause, e.lecture!!.etat); assertTrue("\"commande\":\"pause\"" in s.vu.last())
        s.repond = { _, _ -> Answer(200, json(1, auto = "lecture")) }; p.litVue(e); assertFalse("ailleurs, la commande ordinaire", p.bascule(e))
    }

    @Test fun `la file reordonnee part entiere, et revient si le titre a change`() = runBlocking {
        val file = """{"courant":{"uri":"c","type":"track","nom":"C"},"elements":[{"uri":"a","type":"track","nom":"A"},{"uri":"b","type":"track","nom":"B"}],"total":2,"modifiable":true}"""
        val s = Site { _, c -> if (c.isEmpty()) Answer(200, file) else Answer(200, """{"ok":true}""") }; val p = etat(s); val e = EtatMusique(); p.litFile("l.x"); assertEquals(2, p.file!!.elements.size)
        p.range(e, "l.x", p.file!!.elements.reversed()); assertTrue(s.vu.toString(), s.vu.any { "\"courant\":\"c\"" in it && "\"ordre\":[\"b\",\"a\"]" in it })
        s.repond = { _, c -> if (c.isEmpty()) Answer(200, file) else Answer(409, """{"error":"change"}""") }; p.range(e, "l.x", p.file!!.elements.take(1)); assertEquals("La file a changé entre-temps.", e.avis); assertEquals(listOf("a", "b"), p.file!!.elements.map { it.uri })
    }

    @Test fun `apres le rangement, l'ordre reel est relu et montre`() = runBlocking {
        val debut = listOf("a", "b"); var vraie = debut
        val s = Site { _, c -> if (c.isEmpty()) Answer(200, """{"courant":{"uri":"c","type":"track","nom":"C"},"elements":[${vraie.joinToString { "{\"uri\":\"$it\",\"type\":\"track\",\"nom\":\"$it\"}" }}],"total":2,"modifiable":true}""") else Answer(200, """{"ok":true,"encours":true}""") }
        val p = etat(s); val e = EtatMusique(); p.litFile("l.x"); vraie = listOf("a", "z")
        p.range(e, "l.x", p.file!!.elements.reversed()); assertNull(e.avis); assertEquals(listOf("a", "z"), p.file!!.elements.map { it.uri }); assertEquals(3, s.vu.count { it.startsWith("GET") })
    }

    @Test fun `un geste plus recent l'emporte - aucun refus montre, la liste en preparation se dit`() = runBlocking {
        var mot = "remplace"; val s = Site { m, c -> if (c.isEmpty()) Answer(200, json(1, auto = "lecture")) else Answer(409, """{"ok":false,"error":"$mot"}""") }
        val p = etat(s); val e = EtatMusique(); p.litVue(e); assertFalse(p.deplace(e, p.vue!!.enceintes[0])); assertNull(e.avis)
        p.joueSelection(e, SelectionVue("s", "S", null, 3)); assertNull(e.avis)
        mot = "encours"; p.joueSelection(e, SelectionVue("s", "S", null, 3)); assertEquals("Music Assistant prépare encore la liste.", e.avis)
    }

    @Test fun `les paroles absentes se disent, et ne sont pas redemandees`() = runBlocking {
        val s = Site { _, _ -> Answer(404, """{"error":"sans_paroles"}""") }; val p = etat(s); p.litParoles("l", "T"); assertEquals("Paroles introuvables pour ce titre.", p.paroles.phrase); assertFalse(p.paroles.aRedire)
        s.repond = { _, _ -> Answer(502, "{}") }; p.litParoles("l", "U"); assertTrue(p.paroles.aRedire)
        s.repond = { _, _ -> Answer(200, """{"titre":"U","lignes":[{"ms":10,"texte":"la"}],"synchro":true}""") }; p.litParoles("l", "U"); assertEquals(1, p.paroles.vue!!.lignes.size)
    }

    @Test fun `le reglage et l'arret se voient tout de suite, et reviennent si Igor refuse`() = runBlocking {
        val s = Site { _, _ -> Answer(200, json(0, tel = "lecture")) }; val p = etat(s); val e = EtatMusique(); p.litVue(e)
        p.poseSuite(e, SuiteMusique.Jamais); assertEquals(SuiteMusique.Jamais, p.vue!!.suite); assertTrue("\"suite\":\"jamais\"" in s.vu.last())
        p.programme(e, 30, 0); assertEquals(ArretMusique.A(1_800_000), p.vue!!.arret); assertTrue("\"minutes\":30" in s.vu.last())
        s.repond = { _, _ -> Answer(502, "{}") }; p.programmeFin(e); assertEquals(ArretMusique.A(1_800_000), p.vue!!.arret); p.poseSuite(e, SuiteMusique.Auto); assertEquals(SuiteMusique.Jamais, p.vue!!.suite)
    }
}
