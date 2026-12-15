package work.igor.commun.coeur

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.SiteException

/** Les fils (contrat K3) : réponses écrites à la main d'après le contrat, données inventées. */
class ClientFilsTest {
    private val h = 1_765_000_000_000L

    private val liste = """{"fils":[
        {"id":"f-1","titre":"Menu de Noël pour huit","maj":$h,"mode":"fil","memoire":"partagee","enCours":false,"extrait":"Entrée : velouté…"},
        {"id":"f-2","titre":"Script de sauvegarde","maj":${h - 1000},"mode":"code","memoire":"seule","projet":{"id":"p-1","nom":"Travaux"},"enCours":true,"extrait":""},
        {"id":"../x","titre":"Mauvais","maj":1,"mode":"fil","memoire":"seule","enCours":false,"extrait":""},
        {"id":"f-3","titre":"Mode inconnu","maj":1,"mode":"autre","memoire":"chiffree","enCours":"oui"},
        "pas un fil"
    ]}"""

    @Test fun `the list is read tolerantly, a bad id is left out, an unknown word falls back`() = runTest {
        val p = FaussePorte(200 to liste)
        val fils = ClientFils(p).liste(q = "noël et 19 °C", n = 50)
        assertEquals(listOf("f-1", "f-2", "f-3"), fils.map { it.id })
        assertEquals(FilResume("f-1", "Menu de Noël pour huit", h, ModeFil.FIL, MemoireFil.PARTAGEE, null, false, "Entrée : velouté…"), fils[0])
        assertEquals(ProjetRef("p-1", "Travaux"), fils[1].projet)
        assertTrue(fils[1].enCours)
        assertEquals(ModeFil.CODE, fils[1].mode)
        // Un mot inconnu : le plus prudent (fil, mémoire du fil seul, pas en cours).
        assertEquals(ModeFil.FIL, fils[2].mode)
        assertEquals(MemoireFil.SEULE, fils[2].memoire)
        assertFalse(fils[2].enCours)
        assertEquals("GET", p.appels[0].first)
        assertEquals("/site/app/fils?q=no%C3%ABl%20et%2019%20%C2%B0C&n=50", p.appels[0].second)
    }

    @Test fun `an answer that is not a list is refused whole`() = runTest {
        val e = runCatching { ClientFils(FaussePorte(200 to """{"rien":1}""")).liste() }.exceptionOrNull()
        assertTrue(e is SiteException)
        assertEquals(CoeurWire.ILLISIBLE, e!!.message)
    }

    @Test fun `a site without the threads says to update Igor`() = runTest {
        val e = runCatching { ClientFils(FaussePorte(404 to "{}")).liste() }.exceptionOrNull() as SiteException
        assertEquals(404, e.status)
        assertEquals("Le site n'a pas encore cette page : mettez Igor à jour.", e.message)
    }

    @Test fun `creating sends only what is chosen, and reads the id`() = runTest {
        val p = FaussePorte(200 to """{"id":"f-9"}""", 200 to """{"id":"f-10"}""")
        val c = ClientFils(p)
        assertEquals("f-9", c.cree())
        assertEquals("POST", p.appels[0].first)
        assertEquals("/site/app/fils", p.appels[0].second)
        assertEquals("{}", p.appels[0].third)
        assertEquals("f-10", c.cree("Devis de la toiture", ModeFil.CODE, MemoireFil.PARTAGEE))
        val o = Json.parseToJsonElement(p.appels[1].third!!).jsonObject
        assertEquals("Devis de la toiture", o["titre"]!!.jsonPrimitive.content)
        assertEquals("code", o["mode"]!!.jsonPrimitive.content)
        assertEquals("partagee", o["memoire"]!!.jsonPrimitive.content)
    }

    @Test fun `code mode refused for someone else is said plainly`() = runTest {
        val e = runCatching { ClientFils(FaussePorte(403 to """{"error":"refusé"}""")).cree(mode = ModeFil.CODE) }.exceptionOrNull() as SiteException
        assertEquals(403, e.status)
        assertEquals("Réservé au propriétaire d'Igor.", e.message)
    }

    @Test fun `a thread is read with its steps and pieces`() = runTest {
        val fil = """{"id":"f-1","titre":"Porte du garage","mode":"fil","memoire":"seule","messages":[
            {"role":"user","texte":"Est-ce que la porte est restée ouverte ?","a":${h - 5000},"pieces":[{"nom":"photo.jpg","type":"image/jpeg"}]},
            {"role":"assistant","texte":"Non, fermée depuis 21 h.","a":$h,"etapes":[{"outil":"Historique","resume":"porte du garage"}]},
            {"role":"system","texte":"ignoré","a":1}
        ]}"""
        val p = FaussePorte(200 to fil)
        val f = ClientFils(p).lit("f-1")
        assertEquals("/site/app/fils/f-1", p.appels[0].second)
        assertEquals(2, f.messages.size)
        assertTrue(f.messages[0].deMoi)
        assertEquals(listOf(Piece("photo.jpg", "image/jpeg")), f.messages[0].pieces)
        assertEquals(listOf(Etape("Historique", "porte du garage")), f.messages[1].etapes)
        assertEquals(MemoireFil.SEULE, f.memoire)
    }

    @Test fun `another person's thread is a plain 404, an unreadable id is never sent`() = runTest {
        val e = runCatching { ClientFils(FaussePorte(404 to "{}")).lit("f-autre") }.exceptionOrNull() as SiteException
        assertEquals("Ce fil n'existe plus.", e.message)
        val p = FaussePorte()
        val e2 = runCatching { ClientFils(p).lit("../../memoire") }.exceptionOrNull() as SiteException
        assertEquals(0, e2.status)
        assertTrue(p.appels.isEmpty())
    }

    @Test fun `renaming, moving, the model, deleting, stopping`() = runTest {
        val p = FaussePorte(200 to "{}", 200 to "{}", 204 to "", 204 to "")
        val c = ClientFils(p)
        c.modifie("f-1", titre = "Lettre au syndic — fuite du toit")
        c.modifie("f-1", projet = "", modele = "mistral-medium", effort = "haut")
        c.supprime("f-1")
        c.arrete("f-1")
        assertEquals("PATCH", p.appels[0].first)
        assertEquals("""{"titre":"Lettre au syndic — fuite du toit"}""", p.appels[0].third)
        val o = Json.parseToJsonElement(p.appels[1].third!!).jsonObject
        // Un projet vide : le fil sort du projet (null envoyé).
        assertEquals("null", o["projet"].toString())
        assertEquals("mistral-medium", o["modele"]!!.jsonPrimitive.content)
        assertEquals("DELETE", p.appels[2].first)
        assertEquals("/site/app/fils/f-1", p.appels[2].second)
        assertEquals("POST", p.appels[3].first)
        assertEquals("/site/app/fils/f-1/arreter", p.appels[3].second)
    }

    @Test fun `giving the name back to Igor sends null and reads his title`() = runTest {
        val p = FaussePorte(200 to """{"ok":true,"titre":"Panne du portail"}""", 200 to """{"ok":true}""")
        val c = ClientFils(p)
        assertEquals("Panne du portail", c.rendNom("f-1"))
        assertEquals("PATCH", p.appels[0].first)
        assertEquals("/site/app/fils/f-1", p.appels[0].second)
        assertEquals("""{"titre":null}""", p.appels[0].third)
        // Un fil encore vide : pas de nom tout de suite, Igor le choisira au premier message.
        assertEquals(null, c.rendNom("f-1"))
    }

    @Test fun `a title is cut at 120 characters, never empty`() = runTest {
        val p = FaussePorte(200 to "{}")
        ClientFils(p).modifie("f-1", titre = "x".repeat(300))
        assertEquals(120, Json.parseToJsonElement(p.appels[0].third!!).jsonObject["titre"]!!.jsonPrimitive.content.length)
        val e = runCatching { ClientFils(FaussePorte()).modifie("f-1", titre = "   ") }.exceptionOrNull() as SiteException
        assertEquals("Donnez un nom au fil.", e.message)
    }

    // ── Le flux d'une réponse ────────────────────────────────────────────────────

    @Test fun `the stream gives steps, pieces of text and the end`() = runTest {
        val lignes = listOf(
            ": tenu ouvert", "",
            """data: {"type":"etape","outil":"Recherche","resume":"2 entités"}""", "",
            """data: {"type":"texte","morceau":"La porte "}""", "",
            """data: {"type":"texte","morceau":"est fermée."}""", "",
            """data: {"type":"inconnu"}""", "",
            """data: pas du json""", "",
            """data: {"type":"fin","texte":"La porte est fermée."}""", "",
        )
        val f = FauxFlux(200, lignes)
        val ev = ClientFils(FaussePorte(), f).envoie("f-1", "Et la porte ?").toList()
        assertEquals(listOf(
            EvenementFil.Etape("Recherche", "2 entités"),
            EvenementFil.Texte("La porte "),
            EvenementFil.Texte("est fermée."),
            EvenementFil.Fin("La porte est fermée."),
        ), ev)
        assertEquals("POST", f.appels[0].first)
        assertEquals("/site/app/fils/f-1/message", f.appels[0].second)
        assertEquals("""{"texte":"Et la porte ?"}""", f.appels[0].third)
        assertEquals(1, f.ferme)
    }

    @Test fun `a refused stream becomes an error event, in words`() = runTest {
        val ev = ClientFils(FaussePorte(), FauxFlux(413, emptyList(), """{"error":"trop gros"}""")).envoie("f-1", "x").toList()
        assertEquals(listOf(EvenementFil.Erreur("Les images sont trop lourdes (8 Mo en tout au plus).")), ev)
    }

    @Test fun `without a stream, the whole answer is read at the end`() = runTest {
        val corps = "data: {\"type\":\"texte\",\"morceau\":\"Oui.\"}\n\ndata: {\"type\":\"fin\",\"texte\":\"Oui.\"}\n\n"
        val p = FaussePorte(200 to corps)
        val ev = ClientFils(p).envoie("f-1", "Ça va ?").toList()
        assertEquals(listOf(EvenementFil.Texte("Oui."), EvenementFil.Fin("Oui.")), ev)
        assertEquals("/site/app/fils/f-1/message", p.appels[0].second)
    }

    @Test fun `images are checked before anything is sent`() = runTest {
        val jpeg = ImageJointe("image/jpeg", ByteArray(10) { 1 })
        val p = FaussePorte()
        val trop = List(5) { jpeg }
        assertEquals(listOf(EvenementFil.Erreur("4 images au plus.")), ClientFils(p).envoie("f-1", "x", trop).toList())
        val lourde = ImageJointe("image/png", ByteArray(Images.MAX_OCTETS + 1))
        assertEquals(listOf(EvenementFil.Erreur("Les images sont trop lourdes (8 Mo en tout au plus).")), ClientFils(p).envoie("f-1", "x", listOf(lourde)).toList())
        val gif = ImageJointe("image/gif", ByteArray(3))
        assertEquals(listOf(EvenementFil.Erreur("Seules les photos JPEG, PNG ou WebP passent.")), ClientFils(p).envoie("f-1", "x", listOf(gif)).toList())
        assertTrue(p.appels.isEmpty())
        assertEquals(listOf(EvenementFil.Erreur("Écrivez quelque chose ou joignez un fichier.")), ClientFils(p).envoie("f-1", "  ").toList())
    }

    @Test fun `images go as base64 with their type, and never show in a toString`() = runTest {
        val f = FauxFlux(200, listOf("""data: {"type":"fin","texte":"Une facture."}""", ""))
        val img = ImageJointe("image/webp", byteArrayOf(1, 2, 3))
        ClientFils(FaussePorte(), f).envoie("f-1", "", listOf(img)).toList()
        val o = Json.parseToJsonElement(f.appels[0].third!!).jsonObject
        val i = o["images"]!!.jsonArray[0].jsonObject
        assertEquals("image/webp", i["type"]!!.jsonPrimitive.content)
        assertEquals("AQID", i["donnees"]!!.jsonPrimitive.content)
        // Une image seule : la question par défaut.
        assertEquals("Qu'est-ce que c'est ?", o["texte"]!!.jsonPrimitive.content)
        assertFalse(img.toString().contains("AQID"))
    }

    @Test fun `the 8 MB limit counts all images together`() {
        val moitie = ImageJointe("image/jpeg", ByteArray(Images.MAX_OCTETS / 2 + 1))
        assertNull(Images.probleme(listOf(moitie)))
        assertEquals("Les images sont trop lourdes (8 Mo en tout au plus).", Images.probleme(listOf(moitie, moitie)))
        assertTrue(Images.accepte(emptyList(), moitie))
        assertFalse(Images.accepte(listOf(moitie), moitie))
    }

    @Test fun `a stream line too long or a broken event is ignored`() {
        val l = LecteurFlux()
        assertNull(l.lis("data: {\"type\":\"texte\""))
        assertNull(l.lis(""))
        assertEquals(EvenementFil.Erreur("Igor ne répond pas."), LecteurFlux().let { it.lis("data: {\"type\":\"erreur\",\"message\":\"Igor ne répond pas.\"}"); it.lis("") })
    }

    // ── Les ajouts du serveur (lot F) : épingle, réponse en cours, titre et état dans le flux ──────────────

    @Test fun `the pin, a running answer and its partial text are read, and missing means no`() = runTest {
        val liste = """{"fils":[{"id":"f-1","titre":"A","maj":1,"mode":"fil","memoire":"seule","enCours":false,"extrait":"","epingle":true},
            {"id":"f-2","titre":"B","maj":1,"mode":"fil","memoire":"seule","enCours":false,"extrait":""}]}"""
        val fils = ClientFils(FaussePorte(200 to liste)).liste()
        assertTrue(fils[0].epingle)
        assertFalse(fils[1].epingle)
        val enCours = """{"id":"f-1","titre":"A","mode":"fil","memoire":"seule","epingle":true,"enCours":true,"partiel":"Je regarde","messages":[]}"""
        val f = ClientFils(FaussePorte(200 to enCours)).lit("f-1")
        assertTrue(f.epingle)
        assertTrue(f.enCours)
        assertEquals("Je regarde", f.partiel)
        val ancien = ClientFils(FaussePorte(200 to """{"id":"f-1","titre":"A","mode":"fil","memoire":"seule","messages":[]}""")).lit("f-1")
        assertFalse(ancien.epingle)
        assertFalse(ancien.enCours)
        assertEquals("", ancien.partiel)
    }

    @Test fun `pinning goes in the PATCH`() = runTest {
        val p = FaussePorte(200 to "{}")
        ClientFils(p).modifie("f-1", epingle = true)
        assertEquals("""{"epingle":true}""", p.appels[0].third)
    }

    @Test fun `the stream also says the new title and what Igor is doing`() {
        fun lu(d: String) = LecteurFlux().let { it.lis("data: $d"); it.lis("") }
        assertEquals(EvenementFil.Titre("Porte du garage"), lu("""{"type":"titre","titre":"Porte du garage"}"""))
        assertEquals(EvenementFil.Etat("Je cherche dans l'historique"), lu("""{"type":"etat","texte":"Je cherche dans l'historique"}"""))
        assertNull(lu("""{"type":"titre","titre":"   "}"""))
        assertEquals(EvenementFil.Fin("Fini."), lu("""{"type":"fin","texte":"Fini.","interrompu":true}"""))
    }
    @Test fun `fichiers are checked and sent like images`() = runTest {
        val p = FaussePorte(200 to """data: {\"type\":\"fin\",\"texte\":\"ok\"}\n\n""")
        val pdf = work.igor.commun.coeur.FichierJoint("doc.pdf", "application/pdf", ByteArray(10) { 2 })
        ClientFils(p).envoie("f-1", "regarde ce pdf", fichiers = listOf(pdf), voix = true).toList()
        assertEquals(1, p.appels.size)
        val corps = p.appels[0].third ?: ""
        assertTrue(corps.contains("\"fichiers\""))
        assertTrue(corps.contains("\"voix\":true"))
        val gif = work.igor.commun.coeur.FichierJoint("a.gif", "image/gif", ByteArray(3))
        assertEquals(listOf(EvenementFil.Erreur("Type de fichier non accepté.")), ClientFils(p).envoie("f-1", "x", fichiers = listOf(gif)).toList())
    }

    @Test fun `the models are read from the core, a bad entry is left out, the main one is kept`() = runTest {
        val p = FaussePorte(200 to """{"modeles":["mistral-medium-latest","modele-local",42,"a b","mistral-large-latest"],"principal":"mistral-medium-latest"}""")
        val m = ClientFils(p).modeles()
        assertEquals("GET", p.appels[0].first)
        assertEquals("/site/app/fils/modeles", p.appels[0].second)
        assertEquals(listOf("mistral-medium-latest", "modele-local", "mistral-large-latest"), m.modeles)
        assertEquals("mistral-medium-latest", m.principal)
    }

    @Test fun `the choice list is read first when present (lot 2 contract)`() = runTest {
        val p = FaussePorte(200 to """{"modeles":["mistral-large-latest","igor-local","ignoré"],"choix":[{"id":"mistral-large-latest","nom":"Mistral Large"},{"id":"igor-local","nom":"Igor local"},{"id":"a b","nom":"x"},{"nom":"sans id"}],"principal":"mistral-large-latest"}""")
        val m = ClientFils(p).modeles()
        assertEquals(listOf("mistral-large-latest", "igor-local"), m.modeles)
        assertEquals("Igor local", ChoixModele(m.modeles, m.principal).options.last().libelle)
    }

    @Test fun `an answer without a list of models is refused whole, and someone else is told it is reserved`() = runTest {
        val e = runCatching { ClientFils(FaussePorte(200 to """{"modeles":"x"}""")).modeles() }.exceptionOrNull() as SiteException
        assertEquals(CoeurWire.ILLISIBLE, e.message)
        val e2 = runCatching { ClientFils(FaussePorte(403 to """{"error":"réservé au propriétaire"}""")).modeles() }.exceptionOrNull()
        assertTrue(e2 is SiteException)
    }

    @Test fun `a thread tells its model and its effort, an unknown effort is none`() = runTest {
        val avec = ClientFils(FaussePorte(200 to """{"id":"f-1","titre":"T","mode":"fil","memoire":"seule","modele":"modele-local","effort":"high","messages":[]}""")).lit("f-1")
        assertEquals("modele-local", avec.modele)
        assertEquals(EffortFil.HAUT, avec.effort)
        val sans = ClientFils(FaussePorte(200 to """{"id":"f-1","titre":"T","mode":"fil","memoire":"seule","effort":"enorme","messages":[]}""")).lit("f-1")
        assertNull(sans.modele)
        assertNull(sans.effort)
    }

    @Test fun `choosing sends the model and the effort, going back to the default sends empty words`() = runTest {
        val p = FaussePorte(200 to "{}", 200 to "{}")
        val c = ClientFils(p)
        c.choisit("f-1", "mistral-large-latest", EffortFil.BAS)
        c.choisit("f-1", null, null)
        val a = Json.parseToJsonElement(p.appels[0].third!!).jsonObject
        assertEquals("mistral-large-latest", a["modele"]!!.jsonPrimitive.content)
        assertEquals("low", a["effort"]!!.jsonPrimitive.content)
        val b = Json.parseToJsonElement(p.appels[1].third!!).jsonObject
        assertEquals("", b["modele"]!!.jsonPrimitive.content)
        assertEquals("", b["effort"]!!.jsonPrimitive.content)
    }

    @Test fun `the local model is called Igor local, the others keep their name, the default says which it is`() {
        assertEquals("Igor local", LibelleModele.de("modele-local"))
        assertEquals("Igor local", LibelleModele.de("igor-local"))
        assertEquals("mistral-large-latest", LibelleModele.de("mistral-large-latest"))
        val choix = ChoixModele(listOf("mistral-medium-latest", "modele-local"), "mistral-medium-latest")
        assertEquals(listOf(null, "mistral-medium-latest", "modele-local"), choix.options.map { it.id })
        assertEquals("Par défaut (mistral-medium-latest)", choix.options[0].libelle)
        assertEquals("Igor local", choix.options[2].libelle)
        assertEquals("Par défaut", ChoixModele(emptyList(), null).options[0].libelle)
        // Un modèle choisi autrefois et disparu de la liste reste visible, pour pouvoir le quitter.
        assertEquals(listOf(null, "mistral-medium-latest", "modele-local", "ancien-modele"), choix.avec("ancien-modele").options.map { it.id })
    }
}
