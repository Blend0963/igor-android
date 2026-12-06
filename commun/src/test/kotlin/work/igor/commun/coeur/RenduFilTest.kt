package work.igor.commun.coeur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.coeur.RenduFil.Bloc
import work.igor.commun.coeur.RenduFil.EnLigne

/** Le rendu riche d'une réponse d'Igor (croquis 77) : les blocs, les inlines, les graphiques et les sondages du contrat. */
class RenduFilTest {
    private fun un(t: String) = RenduFil.blocs(t).single()

    // ── Le texte ──────────────────────────────────────────────────────────────

    @Test fun `titres, paragraphes et regles`() {
        val b = RenduFil.blocs("## Ce que je peux faire\nUne ligne\nla suite\n\n---\nFin")
        assertEquals(Bloc.Titre(2, listOf(EnLigne.Texte("Ce que je peux faire"))), b[0])
        assertEquals(Bloc.Paragraphe(listOf(EnLigne.Texte("Une ligne"), EnLigne.Texte("\n"), EnLigne.Texte("la suite"))), b[1])
        assertEquals(Bloc.Regle, b[2])
        assertEquals(Bloc.Paragraphe(listOf(EnLigne.Texte("Fin"))), b[3])
    }

    @Test fun `gras, italique, code en ligne`() {
        val p = un("**Allumer** une *pièce* à `07:30`") as Bloc.Paragraphe
        assertEquals(listOf(EnLigne.Gras("Allumer"), EnLigne.Texte(" une "), EnLigne.Italique("pièce"), EnLigne.Texte(" à "), EnLigne.Code("07:30")), p.contenu)
    }

    @Test fun `liens et images - https ou api media seulement, sinon le texte seul`() {
        val uuid = "0123abcd-0123-4567-89ab-0123456789ab"
        val p = un("[site](https://exemple.invalid/x) [mauvais](http://x.invalid) ![vue](api/media/$uuid) ![x](javascript:alert) [📎 note.pdf](api/media/$uuid)") as Bloc.Paragraphe
        val c = p.contenu.filter { it != EnLigne.Texte(" ") }
        assertEquals(EnLigne.Lien("site", "https://exemple.invalid/x"), c[0])
        assertEquals(EnLigne.Texte("mauvais"), c[1])
        assertEquals(EnLigne.Image("vue", "api/media/$uuid"), c[2])
        assertEquals(EnLigne.Texte("x"), c[3])
        assertEquals(EnLigne.Lien("📎 note.pdf", "api/media/$uuid"), c[4])
        assertTrue((c[4] as EnLigne.Lien).media)
        assertFalse((c[0] as EnLigne.Lien).media)
        assertEquals(uuid, RenduFil.mediaId("api/media/$uuid"))
    }

    @Test fun `listes a puces et numerotees, avec la ligne qui continue`() {
        val b = RenduFil.blocs("- un\n- deux\n  suite\n\n1. a\n2) b")
        assertEquals(Bloc.Liste(false, listOf(listOf(EnLigne.Texte("un")), listOf(EnLigne.Texte("deux"), EnLigne.Texte("\n"), EnLigne.Texte("suite")))), b[0])
        assertEquals(Bloc.Liste(true, listOf(listOf(EnLigne.Texte("a")), listOf(EnLigne.Texte("b")))), b[1])
    }

    @Test fun `citation`() {
        val c = un("> **Note**\n> deux") as Bloc.Citation
        assertEquals(listOf(Bloc.Paragraphe(listOf(EnLigne.Gras("Note"), EnLigne.Texte("\n"), EnLigne.Texte("deux")))), c.blocs)
    }

    @Test fun `tableau - entetes, lignes completees, nombres reperes`() {
        val t = un("| Pièce | kWh | Note |\n|---|---:|---|\n| Salon | 14,2 kWh | **haut** |\n| Cuisine | 58 % |") as Bloc.Tableau
        assertEquals(listOf("Pièce", "kWh", "Note"), t.entetes.map { it.brut })
        assertEquals(2, t.lignes.size)
        assertEquals(3, t.lignes[1].size)
        assertEquals("", t.lignes[1][2].brut)
        assertEquals(listOf(EnLigne.Gras("haut")), t.lignes[0][2].contenu)
        assertTrue(t.lignes[0][1].nombre)
        assertTrue(t.lignes[1][1].nombre)
        assertFalse(t.lignes[0][0].nombre)
        assertTrue(RenduFil.Cellule.estNombre("-3,5"))
        assertTrue(RenduFil.Cellule.estNombre("1 250 €"))
        assertFalse(RenduFil.Cellule.estNombre("2 lampes allumées"))
    }

    @Test fun `blocs de code, ferme ou non (pendant le flux)`() {
        val b = RenduFil.blocs("Voici :\n```yaml\nservice: light.turn_on\n  area_id: studio\n```\nFin")
        assertEquals(Bloc.Code("yaml", "service: light.turn_on\n  area_id: studio"), b[1])
        assertEquals(Bloc.Paragraphe(listOf(EnLigne.Texte("Fin"))), b[2])
        val flux = RenduFil.blocs("Voici :\n```bash\nls -l\n")
        assertEquals(Bloc.Code("bash", "ls -l"), flux[1])
    }

    @Test fun `les documents joints deviennent leur nom`() {
        val p = un("Lis <document name=\"devis.pdf\">beaucoup\nde texte</document> merci") as Bloc.Paragraphe
        assertEquals(listOf(EnLigne.Texte("Lis 📄 devis.pdf merci")), p.contenu)
    }

    // ── Les graphiques ────────────────────────────────────────────────────────

    @Test fun `graphique - lu, complete par null, coupe, type inconnu en barres`() {
        val g = un("```chart\n{\"type\":\"cercle\",\"title\":\"Par jour\",\"unit\":\"kWh\",\"labels\":[\"lun\",\"mar\",\"mer\"],\"series\":[{\"name\":\"A\",\"data\":[1,2]},{\"name\":\"B\",\"data\":[1,\"x\",3,4]}]}\n```") as Bloc.Graphique
        val s = g.spec
        assertEquals(TypeGraphique.BAR, s.type)
        assertEquals("Par jour", s.titre)
        assertEquals("kWh", s.unite)
        assertEquals(listOf(1.0, 2.0, null), s.series[0].valeurs)
        assertEquals(listOf(1.0, null, 3.0), s.series[1].valeurs)
    }

    @Test fun `graphique - au plus 6 series et 200 etiquettes`() {
        val labels = (1..250).joinToString(",") { "\"$it\"" }
        val series = (1..8).joinToString(",") { "{\"name\":\"s$it\",\"data\":[1]}" }
        val g = un("```chart\n{\"type\":\"line\",\"labels\":[$labels],\"series\":[$series]}\n```") as Bloc.Graphique
        assertEquals(TypeGraphique.LINE, g.spec.type)
        assertEquals(200, g.spec.etiquettes.size)
        assertEquals(6, g.spec.series.size)
        assertEquals(200, g.spec.series[0].valeurs.size)
    }

    @Test fun `graphique illisible, sans serie ou sans valeur - montre comme du code`() {
        for (corps in listOf("{pas du json", "{\"labels\":[\"a\"],\"series\":[]}", "{\"labels\":[\"a\"],\"series\":[{\"name\":\"x\",\"data\":[null]}]}", "[1,2]")) {
            assertEquals(corps, Bloc.Code("chart", corps), un("```chart\n$corps\n```"))
        }
    }

    @Test fun `camembert - premiere serie, valeurs positives, pourcentages arrondis`() {
        val g = un("```chart\n{\"type\":\"pie\",\"labels\":[\"Chauffage\",\"Eau\",\"Rien\",\"Moins\",\"Cuisine\"],\"series\":[{\"name\":\"kWh\",\"data\":[41,24,0,-3,35]},{\"name\":\"autre\",\"data\":[1,1,1,1,1]}]}\n```") as Bloc.Graphique
        val parts = g.spec.parts()
        assertEquals(listOf("Chauffage", "Eau", "Cuisine"), parts.map { it.etiquette })
        assertEquals(listOf(41, 24, 35), parts.map { it.pourcent })
        assertEquals(listOf(0, 1, 4), parts.map { it.index })
        // Un camembert sans valeur positive : du code.
        val vide = "{\"type\":\"pie\",\"labels\":[\"a\"],\"series\":[{\"name\":\"x\",\"data\":[-1]}]}"
        assertEquals(Bloc.Code("chart", vide), un("```chart\n$vide\n```"))
    }

    @Test fun `bornes des axes - zero toujours, empile en sommes positives`() {
        val g = un("```chart\n{\"type\":\"stacked\",\"labels\":[\"a\",\"b\"],\"series\":[{\"name\":\"x\",\"data\":[3,-5]},{\"name\":\"y\",\"data\":[4,2]}]}\n```") as Bloc.Graphique
        assertEquals(0.0 to 7.0, g.spec.bornes())
        val l = un("```chart\n{\"type\":\"line\",\"labels\":[\"a\",\"b\"],\"series\":[{\"name\":\"x\",\"data\":[4,20]}]}\n```") as Bloc.Graphique
        assertEquals(0.0 to 20.0, l.spec.bornes())
        val plat = un("```chart\n{\"type\":\"bar\",\"labels\":[\"a\"],\"series\":[{\"name\":\"x\",\"data\":[0]}]}\n```") as Bloc.Graphique
        assertEquals(0.0 to 1.0, plat.spec.bornes())
    }

    @Test fun `la bulle du toucher`() {
        val g = un("```chart\n{\"type\":\"bar\",\"unit\":\"kWh\",\"labels\":[\"mar\"],\"series\":[{\"name\":\"Cette semaine\",\"data\":[14.237]}]}\n```") as Bloc.Graphique
        assertEquals("mar · Cette semaine : 14,24 kWh", g.spec.bulle(0, 0))
        assertEquals("1 250", RenduFil.nombre(1249.6).replace(' ', ' ').replace(' ', ' '))
        assertEquals("—", RenduFil.nombre(null))
    }

    // ── Les sondages ──────────────────────────────────────────────────────────

    private fun sondage(json: String) = un("```sondage\n$json\n```")

    @Test fun `sondage - lu, choix nettoyes, doublons retires, 8 au plus`() {
        val s = (sondage("{\"question\":\" Le chauffage ? \",\"choix\":[\"Hors-gel\",\" Éco \",\"hors-gel\",\"\",\"a\",\"b\",\"c\",\"d\",\"e\",\"f\",\"g\"],\"multiple\":true,\"autre\":true}") as Bloc.Sondage).spec
        assertEquals("Le chauffage ?", s.question)
        assertEquals(listOf("Hors-gel", "Éco", "a", "b", "c", "d", "e", "f"), s.choix)
        assertTrue(s.multiple)
        assertTrue(s.autre)
        val d = (sondage("{\"question\":\"Q\",\"choix\":[\"a\",\"b\"]}") as Bloc.Sondage).spec
        assertFalse(d.multiple)
        assertFalse(d.autre)
    }

    @Test fun `sondage - bornes de longueur`() {
        val s = (sondage("{\"question\":\"${"q".repeat(300)}\",\"choix\":[\"${"c".repeat(100)}\",\"b\"]}") as Bloc.Sondage).spec
        assertEquals(200, s.question.length)
        assertEquals(80, s.choix[0].length)
    }

    @Test fun `sondage invalide - montre comme du code`() {
        for (corps in listOf("{oups", "{\"question\":\"\",\"choix\":[\"a\",\"b\"]}", "{\"question\":\"Q\",\"choix\":[\"a\",\"A\"]}", "{\"question\":\"Q\"}")) {
            assertEquals(corps, Bloc.Code("sondage", corps), sondage(corps))
        }
    }

    @Test fun `au-dela de 4 sondages, les suivants comme du code`() {
        val un = "```sondage\n{\"question\":\"Q\",\"choix\":[\"a\",\"b\"]}\n```\n"
        val b = RenduFil.blocs(un.repeat(5))
        assertEquals(4, b.count { it is Bloc.Sondage })
        assertEquals(listOf(0, 1, 2, 3), b.filterIsInstance<Bloc.Sondage>().map { it.index })
        assertTrue(b.last() is Bloc.Code)
        assertEquals(4, RenduFil.sondages(b).size)
    }

    private val chauffage = SpecSondage("Le chauffage pendant l'absence ?", listOf("Hors-gel (7 °C)", "Éco (16 °C)", "Ne rien changer"), multiple = false, autre = true)
    private val simuler = SpecSondage("Que dois-je simuler ?", listOf("Lumières le soir", "Volets matin et soir", "La télé du salon"), multiple = true, autre = false)

    @Test fun `la reponse - une ligne par sondage, choix dans l'ordre du sondage`() {
        val r = RenduFil.reponseSondages(listOf(chauffage, simuler), listOf(setOf("Hors-gel (7 °C)"), setOf("La télé du salon", "Lumières le soir")))
        assertEquals("Le chauffage pendant l'absence ? : Hors-gel (7 °C)\nQue dois-je simuler ? : Lumières le soir, La télé du salon", r)
        assertEquals("Le chauffage pendant l'absence ? : ", RenduFil.preRempli(chauffage))
    }

    @Test fun `envoi direct - un seul sondage a choix unique`() {
        assertTrue(RenduFil.envoiDirect(listOf(chauffage)))
        assertFalse(RenduFil.envoiDirect(listOf(simuler)))
        assertFalse(RenduFil.envoiDirect(listOf(chauffage, chauffage.copy(question = "Autre ?"))))
        assertFalse(RenduFil.pret(listOf(chauffage, simuler), listOf(setOf("Éco (16 °C)"), emptySet())))
        assertTrue(RenduFil.pret(listOf(chauffage, simuler), listOf(setOf("Éco (16 °C)"), setOf("Lumières le soir"))))
    }

    @Test fun `fige - les choix lus dans le message suivant`() {
        val suivant = "le chauffage pendant l'absence ?  :  hors-gel (7 °c) , inconnu\nQue dois-je simuler ? : Lumières le soir, La télé du salon"
        assertEquals(setOf("Hors-gel (7 °C)"), RenduFil.choixLus(chauffage, suivant))
        assertEquals(setOf("Lumières le soir", "La télé du salon"), RenduFil.choixLus(simuler, suivant))
        assertNull(RenduFil.choixLus(chauffage, "Je ne sais pas"))
        assertNull(RenduFil.choixLus(chauffage, null))
        assertEquals(emptySet<String>(), RenduFil.choixLus(chauffage, "Le chauffage pendant l'absence ? : 12 °C"))
    }

    @Test fun `fige - un choix qui contient une virgule se retrouve seul`() {
        val s = SpecSondage("Mode ?", listOf("Hors-gel, 7 °C", "Éco"), multiple = false, autre = false)
        assertEquals(setOf("Hors-gel, 7 °C"), RenduFil.choixLus(s, "MODE ? : Hors-gel, 7 °C"))
        assertEquals(setOf("Éco"), RenduFil.choixLus(s, "Mode ?: éco"))
    }

    private fun m(moi: Boolean, t: String = "x") = MessageFil(moi, t, 0)

    @Test fun `actif seulement dans le dernier message d'Igor, sans reponse, Igor au repos`() {
        val fil = listOf(m(true), m(false), m(true, "ma réponse"), m(false))
        assertTrue(RenduFil.sondageActif(fil, 3, enCours = false))
        assertFalse(RenduFil.sondageActif(fil, 3, enCours = true))
        assertFalse(RenduFil.sondageActif(fil, 1, enCours = false))
        assertFalse(RenduFil.sondageActif(fil, 2, enCours = false))
        assertEquals("ma réponse", RenduFil.reponseApres(fil, 1))
        assertNull(RenduFil.reponseApres(fil, 3))
    }

    // ── La voix ───────────────────────────────────────────────────────────────

    @Test fun `a voix haute - le graphique se tait, le sondage dit sa question puis ses choix`() {
        val t = "Deux questions.\n```chart\n{\"type\":\"bar\",\"labels\":[\"a\"],\"series\":[{\"name\":\"x\",\"data\":[1]}]}\n```\n" +
            "```sondage\n{\"question\":\"Le chauffage ?\",\"choix\":[\"Hors-gel\",\"Éco\"]}\n```"
        // (la voix retire l'espace avant la ponctuation finale, comme pour toute ligne)
        assertEquals(listOf("Deux questions. Le chauffage? Hors-gel, Éco."), LireAVoixHaute.morceaux(t))
    }

    // ── Relecture de sécurité ─────────────────────────────────────────────────

    @Test fun `des valeurs demesurees ne font jamais planter le dessin`() {
        val bar = un("```chart\n{\"type\":\"bar\",\"labels\":[\"a\",\"b\",\"c\"],\"series\":[{\"name\":\"x\",\"data\":[1e308,-1e308,2]}]}\n```") as Bloc.Graphique
        assertEquals(listOf(null, null, 2.0), bar.spec.series[0].valeurs)
        assertEquals(0.0 to 2.0, bar.spec.bornes())
        // Toutes démesurées : plus de valeur, montré comme du code.
        assertTrue(un("```chart\n{\"type\":\"bar\",\"labels\":[\"a\",\"b\"],\"series\":[{\"name\":\"x\",\"data\":[1e308,-1e308]}]}\n```") is Bloc.Code)
        assertTrue(un("```chart\n{\"type\":\"stacked\",\"labels\":[\"a\"],\"series\":[{\"name\":\"x\",\"data\":[1e308]},{\"name\":\"y\",\"data\":[1e308]}]}\n```") is Bloc.Code)
        val pile = SpecGraphique(TypeGraphique.STACKED, null, null, listOf("a"), listOf(SerieGraphique("x", listOf(1e308)), SerieGraphique("y", listOf(1e308))))
        val (bas, haut) = pile.bornes()
        assertTrue(bas.isFinite() && haut.isFinite() && haut > bas)
        assertEquals(0.0 to 1.0, SpecGraphique(TypeGraphique.BAR, null, null, listOf("a", "b"), listOf(SerieGraphique("x", listOf(1e308, -1e308)))).bornes())
        for (v in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1e300, -1e300, Double.MAX_VALUE, Double.MIN_VALUE)) RenduFil.nombre(v)
        assertEquals("—", RenduFil.nombre(Double.NaN))
        pile.bulle(0, 0)
    }

    @Test fun `les caracteres invisibles sont retires des sondages et des graphiques`() {
        val tags = String(Character.toChars(0xE0041)) + String(Character.toChars(0xE0042))
        val q = "Le chauffage\u202E ?$tags\u200B\uFE0F\u2028suite"
        val corps = "{\"question\":\"${q.replace("\u2028", "\\u2028")}\",\"choix\":[\"Éco\u0007$tags\",\"Hors-gel\uE000\"]}"
        val s = (un("```sondage\n$corps\n```") as Bloc.Sondage).spec
        assertEquals("Le chauffage ? suite", s.question)
        assertEquals(listOf("Éco", "Hors-gel"), s.choix)
        val envoye = RenduFil.reponseSondages(listOf(s), listOf(setOf("Éco")))
        assertEquals("${s.question} : ${s.choix[0]}", envoye)
        assertTrue(envoye.codePoints().noneMatch { it in 0xE0000..0xE007F || it == 0x202E || it == 0x200B })
        val g = un("```chart\n{\"title\":\"T\u202Eitre\",\"labels\":[\"a$tags\"],\"series\":[{\"name\":\"s\u200Fx\",\"data\":[1]}]}\n```") as Bloc.Graphique
        assertEquals("Titre", g.spec.titre)
        assertEquals(listOf("a"), g.spec.etiquettes)
        assertEquals("sx", g.spec.series[0].nom)
    }

    @Test fun `couper ne casse jamais une paire de substitution`() {
        val emoji = "😀".repeat(5)
        assertEquals("😀😀😀", RenduFil.net(emoji, 3))
    }
}
