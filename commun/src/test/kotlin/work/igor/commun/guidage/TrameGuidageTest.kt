package work.igor.commun.guidage

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.ActionError
import work.igor.commun.ActionName
import work.igor.commun.ActionOutcome
import work.igor.commun.Actions
import work.igor.commun.Answer
import work.igor.commun.Capability
import work.igor.commun.Delivery
import work.igor.commun.DeviceLink
import work.igor.commun.DeviceMessage
import work.igor.commun.DeviceOrder
import work.igor.commun.Event
import work.igor.commun.JcaSigner
import work.igor.commun.LinkHandler
import work.igor.commun.LinkSource
import work.igor.commun.PhoneAction
import work.igor.commun.SeenIds
import work.igor.commun.SiteAddress
import work.igor.commun.SiteClient
import work.igor.commun.SseParser
import work.igor.commun.Transport
import work.igor.commun.explorer.Etape
import work.igor.commun.explorer.guidage.Manoeuvres
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

private fun obj(texte: String): JsonObject = Json.parseToJsonElement(texte).jsonObject
private fun lire(texte: String): TrameGuidage? = TrameGuidageWire.lire(texte)

/** Le socle d'une trame, auquel on ajoute un champ à essayer. */
private fun avec(champ: String, guide: Boolean = true): String = """{"v":1,"seq":5,"a":1796480000000,"guide":$guide,$champ}"""

private val BATTEMENT = TrameGuidage(seq = 7, a = 1_796_480_000_000, guide = false)

/** La trame de l'inventaire (§ 5.1), avec les pictogrammes de la liste fermée. */
private val COMPLETE = TrameGuidage(
    seq = 412, a = 1_796_480_000_000, guide = true,
    destination = DestinationTrame("Maison", 48.9, 2.3, listOf(LieuTrame("Total", 48.8, 2.2))),
    virage = VirageTrame(
        picto = "arrow-right-top", m = 300, texte = "Tournez à droite", puis = "puis à gauche", puisM = 150, rue = "Rue de Paris",
        direction = "Pontoise", numeros = listOf("D 14"), sortie = "12", voies = "g,d|d", voiesM = 250, continuez = false,
    ),
    reste = ResteTrame(14_200, 1_320, 1_796_481_320_000, 6, EtapeReste("Total", 1_796_480_700_000)),
    route = RouteTrame("Rue de Paris", 50),
    radar = RadarTrame(420, "Radar fixe", 80, false),
    jonction = JonctionTrame(
        modele = "rond_point", m = 380, cote = "d", voies = 2, voiesSortie = 1, branches = 4, sortie = 2, angle = 90,
        bras = listOf(0, 90, 180, 270), ville = "Cergy", suivant = VirageSuivant("arrow-left-top", "Tournez à gauche", 220),
    ),
    devant = listOf(
        PointDevant(SortePoint.Radar, 2_300, "Radar fixe 80"),
        PointDevant(SortePoint.Station, 5_100, "Total", prix = 1.689, lat = 48.91, lon = 2.31),
        PointDevant(SortePoint.Bouchon, 7_400, "+6 min", long = 1_800, niveau = 2),
        PointDevant(SortePoint.Peage, 12_000, "péage"),
        PointDevant(SortePoint.Meteo, 9_000, "Forte pluie", long = 12_000, sorte = "rain", conseil = "distances doublées"),
        PointDevant(SortePoint.Etape, 6_000, "Total"),
    ),
    meteoArrivee = MeteoArriveeTrame(7, "pluie", "rainy"),
    itineraires = OffreItineraires(1_796_480_000_000, listOf(ChoixItineraire(38, 21.7, "Le plus rapide", 0, 3.4, 6.1, false, false, "pluie vers 18 h"))),
    dire = PhraseTrame(87, SortePhrase.Virage, "Dans 400 mètres, tournez à droite", 1_796_479_999_000),
)

class TrameGuidageAllerRetourTest {
    @Test fun `les caracteres invisibles et bidi sont retires des textes, comme sur le site`() {
        val invisibles = listOf('\u200B', '\u200C', '\u200D', '\u200E', '\u200F', '\u202A', '\u202B', '\u202C', '\u202D', '\u202E',
            '\u2060', '\u2061', '\u2062', '\u2063', '\u2064', '\u2066', '\u2067', '\u2068', '\u2069', '\uFEFF')
        for (c in invisibles) assertEquals("Rue de la Gare", TrameGuidageWire.propre("Rue ${c}de la$c Gare$c", 60))
        assertEquals("Saint-Imaginaire", TrameGuidageWire.nettoye("\u202ESaint-Imaginaire\u2069"))
    }

    @Test fun `toute la categorie format, les separateurs de ligne et les caracteres tag sont retires`() {
        // Trait d'union conditionnel, séparateur arabe (Cf), étiquettes « tag » (paires de substitution), début d'étiquette.
        for (x in listOf("\u00AD", "\u061C", "\uDB40\uDC41", "\uDB40\uDC01", "\uDB40\uDC7F", "\uDB40\uDC00"))
            assertEquals(x.map { "%04X".format(it.code) }.toString(), "Rue de la Gare", TrameGuidageWire.propre("Rue ${x}de la$x Gare$x", 60))
        // Séparateurs de ligne et de paragraphe : une espace, comme un saut de ligne.
        assertEquals("Rue de la Gare", TrameGuidageWire.nettoye("Rue\u2028de la\u2029Gare"))
        // Une substitution seule (texte abîmé) s'en va ; un vrai caractère hors du plan de base reste.
        assertEquals("Gare", TrameGuidageWire.nettoye("Ga\uD800re"))
        assertEquals("Gare \uD83D\uDE97", TrameGuidageWire.nettoye("Gare \uD83D\uDE97"))
    }

    @Test fun `le battement hors guidage ne porte que v, seq, a et guide`() {
        val corps = String(TrameGuidageWire.body(BATTEMENT)!!)
        assertEquals("""{"v":1,"seq":7,"a":1796480000000,"guide":false}""", corps)
        assertEquals(BATTEMENT, lire(corps))
        assertEquals(1, BATTEMENT.v)
        assertTrue(BATTEMENT.devant.isEmpty())
    }

    @Test fun `la trame complete revient telle quelle`() {
        val corps = TrameGuidageWire.body(COMPLETE)!!
        assertTrue(corps.size <= TrameGuidageWire.MAX_OCTETS)
        assertEquals(COMPLETE, lire(String(corps)))
        assertEquals(COMPLETE, TrameGuidageWire.read(obj(String(corps))))
    }

    @Test fun `l'exemple de l'inventaire se lit, cles dans l'ordre du site ou non`() {
        val t = lire(
            """{ "guide": true, "a": 1796480000000, "seq": 412, "v": 1,
              "destination": { "nom": "Maison", "lat": 48.9, "lon": 2.3, "etapes": [ { "nom": "Total", "lat": 48.8, "lon": 2.2 } ] },
              "virage": { "picto": "arrow-right-top", "m": 300, "texte": "Tournez à droite", "puis": "puis à gauche", "puisM": 150,
                          "rue": "Rue de Paris", "direction": "Pontoise", "numeros": ["D 14"], "sortie": "12", "voies": "g,d|d", "voiesM": 250, "continuez": false },
              "reste": { "m": 14200, "s": 1320, "arrivee": 1796481320000, "bouchonsMin": 6, "etape": { "nom": "Total", "arrivee": 1796480700000 } },
              "route": { "rue": "Rue de Paris", "limite": 50 },
              "radar": { "m": 420, "limite": 80, "quoi": "Radar fixe", "sansVitesse": false },
              "jonction": { "modele": "rond_point", "m": 380, "cote": "d", "voies": 2, "voiesSortie": 1, "branches": 4, "sortie": 2, "angle": 90,
                            "bras": [0, 90, 180, 270], "ville": "Cergy", "suivant": { "picto": "arrow-left-top", "texte": "Tournez à gauche", "m": 220 } },
              "devant": [ { "t": "c", "m": 2300, "nom": "Radar fixe 80" },
                          { "t": "f", "m": 5100, "nom": "Total", "prix": 1.689, "lat": 48.91, "lon": 2.31 },
                          { "t": "j", "m": 7400, "nom": "+6 min", "long": 1800, "niveau": 2 },
                          { "t": "p", "m": 12000, "nom": "péage" },
                          { "t": "w", "m": 9000, "nom": "Forte pluie", "long": 12000, "sorte": "rain", "conseil": "distances doublées" },
                          { "t": "e", "m": 6000, "nom": "Total" } ],
              "meteoArrivee": { "temp": 7, "texte": "pluie", "condition": "rainy" },
              "itineraires": { "a": 1796480000000, "choix": [ { "min": 38, "km": 21.7, "bouchonsMin": 0, "nom": "Le plus rapide", "peageEur": 3.4, "totalEur": 6.1, "estime": false, "zfe": false, "meteo": "pluie vers 18 h" } ] },
              "dire": { "id": 87, "sorte": "virage", "texte": "Dans 400 mètres, tournez à droite", "a": 1796479999000 } }""",
        )
        assertEquals(COMPLETE, t)
    }

    @Test fun `les champs facultatifs absents valent rien, vide ou faux`() {
        val t = lire(avec(""""virage":{"picto":"arrow-up","m":0,"texte":"Continuez"},"route":{},"radar":{"m":10,"quoi":"Feu rouge"},"jonction":{"modele":"bifurcation","m":5},"reste":{"m":1,"s":2,"arrivee":3}"""))!!
        assertEquals(VirageTrame("arrow-up", 0, "Continuez"), t.virage)
        assertEquals(emptyList<String>(), t.virage!!.numeros)
        assertFalse(t.virage!!.continuez)
        assertEquals(RouteTrame(null, null), t.route)
        assertEquals(RadarTrame(10, "Feu rouge", null, false), t.radar)
        assertEquals(JonctionTrame("bifurcation", 5), t.jonction)
        assertEquals(ResteTrame(1, 2, 3), t.reste)
        assertNull(t.destination)
        assertNull(t.dire)
    }

    @Test fun `guide faux accepte une offre d'itineraires et une phrase`() {
        val t = lire(avec(""""itineraires":{"a":9,"choix":[{"min":1,"km":0.4,"nom":"Le seul"}]},"dire":{"id":1,"sorte":"alerte","texte":"Radar","a":1}""", guide = false))!!
        assertFalse(t.guide)
        assertEquals(ChoixItineraire(1, 0.4, "Le seul"), t.itineraires!!.choix.single())
        assertEquals(SortePhrase.Alerte, t.dire!!.sorte)
        assertEquals(SortePhrase.Info, lire(avec(""""dire":{"id":1,"sorte":"info","texte":"x","a":1}"""))!!.dire!!.sorte)
    }
}

class TrameGuidageStricteTest {
    private fun refuse(champ: String) = assertNull(champ, lire(avec(champ)))
    private fun accepte(champ: String) = assertNotNull(champ, lire(avec(champ)))

    @Test fun `v vaut 1, et l'en-tete est entier, type et borne`() {
        assertNotNull(lire("""{"v":1,"seq":0,"a":0,"guide":true}"""))
        assertNotNull(lire("""{"v":1.0,"seq":9007199254740991,"a":9999999999999,"guide":true}"""))
        for (mauvais in listOf(
            """{"v":2,"seq":0,"a":0,"guide":true}""", """{"v":"1","seq":0,"a":0,"guide":true}""", """{"seq":0,"a":0,"guide":true}""",
            """{"v":1,"a":0,"guide":true}""", """{"v":1,"seq":-1,"a":0,"guide":true}""", """{"v":1,"seq":1.5,"a":0,"guide":true}""",
            """{"v":1,"seq":9007199254740992,"a":0,"guide":true}""", """{"v":1,"seq":0,"guide":true}""", """{"v":1,"seq":0,"a":-1,"guide":true}""",
            """{"v":1,"seq":0,"a":10000000000000,"guide":true}""", """{"v":1,"seq":0,"a":0}""", """{"v":1,"seq":0,"a":0,"guide":"true"}""",
            """{"v":1,"seq":0,"a":0,"guide":1}""", """{"v":1,"seq":"0","a":0,"guide":true}""", """{"v":1,"seq":0,"a":0,"guide":null}""",
            "pas du json", "[]", "", """{"v":1,"seq":1e400,"a":0,"guide":true}""",
        )) assertNull(mauvais, lire(mauvais))
    }

    @Test fun `une cle inconnue fait refuser la trame, a chaque niveau`() {
        refuse(""""espion":1""")
        refuse(""""destination":{"nom":"A","lat":1,"lon":2,"x":1}""")
        refuse(""""destination":{"nom":"A","lat":1,"lon":2,"etapes":[{"nom":"B","lat":1,"lon":2,"x":1}]}""")
        refuse(""""virage":{"picto":"arrow-up","m":1,"texte":"A","x":1}""")
        refuse(""""reste":{"m":1,"s":1,"arrivee":1,"x":1}""")
        refuse(""""reste":{"m":1,"s":1,"arrivee":1,"etape":{"nom":"A","arrivee":1,"x":1}}""")
        refuse(""""route":{"x":1}""")
        refuse(""""radar":{"m":1,"quoi":"A","x":1}""")
        refuse(""""jonction":{"modele":"a","m":1,"x":1}""")
        refuse(""""jonction":{"modele":"a","m":1,"suivant":{"picto":"arrow-up","texte":"A","m":1,"x":1}}""")
        refuse(""""devant":[{"t":"c","m":1,"nom":"A","x":1}]""")
        refuse(""""meteoArrivee":{"temp":1,"texte":"A","x":1}""")
        refuse(""""itineraires":{"a":1,"choix":[{"min":1,"km":1,"nom":"A"}],"x":1}""")
        refuse(""""itineraires":{"a":1,"choix":[{"min":1,"km":1,"nom":"A","x":1}]}""")
        refuse(""""dire":{"id":1,"sorte":"virage","texte":"A","a":1,"x":1}""")
    }

    @Test fun `null et les mauvais types sont refuses`() {
        refuse(""""destination":null""")
        refuse(""""virage":null""")
        refuse(""""devant":null""")
        refuse(""""devant":{}""")
        refuse(""""destination":[]""")
        refuse(""""route":{"rue":null}""")
        refuse(""""route":{"rue":12}""")
        refuse(""""route":{"limite":"50"}""")
        refuse(""""virage":{"picto":"arrow-up","m":1,"texte":"A","continuez":"non"}""")
        refuse(""""virage":{"picto":"arrow-up","m":1,"texte":"A","continuez":0}""")
        refuse(""""virage":{"picto":"arrow-up","m":1,"texte":"A","numeros":"D 14"}""")
        refuse(""""virage":{"picto":"arrow-up","m":1,"texte":"A","numeros":[14]}""")
        refuse(""""devant":["c"]""")
    }

    @Test fun `la destination et ses etapes`() {
        accepte(""""destination":{"nom":"A","lat":-90,"lon":180}""")
        accepte(""""destination":{"nom":"A","lat":90,"lon":-180,"etapes":[]}""")
        refuse(""""destination":{"lat":1,"lon":2}""")
        refuse(""""destination":{"nom":"  ","lat":1,"lon":2}""")
        refuse(""""destination":{"nom":"A","lon":2}""")
        refuse(""""destination":{"nom":"A","lat":90.01,"lon":2}""")
        refuse(""""destination":{"nom":"A","lat":1,"lon":180.5}""")
        refuse(""""destination":{"nom":"A","lat":"1","lon":2}""")
        val etape = """{"nom":"B","lat":1,"lon":2}"""
        accepte(""""destination":{"nom":"A","lat":1,"lon":2,"etapes":[${List(8) { etape }.joinToString(",")}]}""")
        refuse(""""destination":{"nom":"A","lat":1,"lon":2,"etapes":[${List(9) { etape }.joinToString(",")}]}""")
        refuse(""""destination":{"nom":"A","lat":1,"lon":2,"etapes":[{"nom":"","lat":1,"lon":2}]}""")
        refuse(""""destination":{"nom":"A","lat":1,"lon":2,"etapes":[{"nom":"B","lat":91,"lon":2}]}""")
    }

    @Test fun `le virage`() {
        accepte(""""virage":{"picto":"rotate-left","m":10000000,"texte":"A","puisM":0,"voiesM":10000000,"continuez":true}""")
        refuse(""""virage":{"picto":"mdi:arrow-up","m":1,"texte":"A"}""")
        refuse(""""virage":{"picto":"droite","m":1,"texte":"A"}""")
        refuse(""""virage":{"m":1,"texte":"A"}""")
        refuse(""""virage":{"picto":"arrow-up","texte":"A"}""")
        refuse(""""virage":{"picto":"arrow-up","m":1}""")
        refuse(""""virage":{"picto":"arrow-up","m":1,"texte":""}""")
        refuse(""""virage":{"picto":"arrow-up","m":-1,"texte":"A"}""")
        refuse(""""virage":{"picto":"arrow-up","m":10000001,"texte":"A"}""")
        refuse(""""virage":{"picto":"arrow-up","m":1.5,"texte":"A"}""")
        refuse(""""virage":{"picto":"arrow-up","m":1,"texte":"A","puisM":-1}""")
        refuse(""""virage":{"picto":"arrow-up","m":1,"texte":"A","voiesM":10000001}""")
        accepte(""""virage":{"picto":"arrow-up","m":1,"texte":"A","numeros":["A 1","A 2","A 3","A 4"]}""")
        refuse(""""virage":{"picto":"arrow-up","m":1,"texte":"A","numeros":["A 1","A 2","A 3","A 4","A 5"]}""")
        refuse(""""virage":{"picto":"arrow-up","m":1,"texte":"A","numeros":["A 1",""]}""")
    }

    @Test fun `le reste`() {
        accepte(""""reste":{"m":0,"s":864000,"arrivee":0,"bouchonsMin":1440}""")
        refuse(""""reste":{"s":1,"arrivee":1}""")
        refuse(""""reste":{"m":1,"arrivee":1}""")
        refuse(""""reste":{"m":1,"s":1}""")
        refuse(""""reste":{"m":1,"s":864001,"arrivee":1}""")
        refuse(""""reste":{"m":1,"s":-1,"arrivee":1}""")
        refuse(""""reste":{"m":1,"s":1,"arrivee":-1}""")
        refuse(""""reste":{"m":1,"s":1,"arrivee":1,"bouchonsMin":1441}""")
        refuse(""""reste":{"m":1,"s":1,"arrivee":1,"bouchonsMin":-1}""")
        refuse(""""reste":{"m":1,"s":1,"arrivee":1,"etape":{"nom":"A"}}""")
        refuse(""""reste":{"m":1,"s":1,"arrivee":1,"etape":{"arrivee":1}}""")
    }

    @Test fun `la route et le radar`() {
        accepte(""""route":{"limite":5}""")
        accepte(""""route":{"limite":150}""")
        refuse(""""route":{"limite":4}""")
        refuse(""""route":{"limite":151}""")
        refuse(""""route":{"limite":50.5}""")
        accepte(""""radar":{"m":0,"quoi":"A","limite":150,"sansVitesse":true}""")
        refuse(""""radar":{"quoi":"A"}""")
        refuse(""""radar":{"m":1}""")
        refuse(""""radar":{"m":-1,"quoi":"A"}""")
        refuse(""""radar":{"m":1,"quoi":"A","limite":0}""")
        refuse(""""radar":{"m":1,"quoi":"A","limite":200}""")
        refuse(""""radar":{"m":1,"quoi":"A","sansVitesse":"oui"}""")
    }

    @Test fun `la jonction`() {
        accepte(""""jonction":{"modele":"sortie_droite_2","m":0,"cote":"g","voies":12,"voiesSortie":0,"branches":12,"sortie":0,"angle":-360,"bras":[-360,360]}""")
        refuse(""""jonction":{"m":1}""")
        refuse(""""jonction":{"modele":"a"}""")
        refuse(""""jonction":{"modele":"Rond Point","m":1}""")
        refuse(""""jonction":{"modele":"","m":1}""")
        refuse(""""jonction":{"modele":"${"a".repeat(33)}","m":1}""")
        refuse(""""jonction":{"modele":"a","m":1,"cote":"x"}""")
        refuse(""""jonction":{"modele":"a","m":1,"voies":0}""")
        refuse(""""jonction":{"modele":"a","m":1,"voies":13}""")
        refuse(""""jonction":{"modele":"a","m":1,"voiesSortie":13}""")
        refuse(""""jonction":{"modele":"a","m":1,"branches":13}""")
        refuse(""""jonction":{"modele":"a","m":1,"sortie":13}""")
        refuse(""""jonction":{"modele":"a","m":1,"sortie":-1}""")
        refuse(""""jonction":{"modele":"a","m":1,"angle":361}""")
        refuse(""""jonction":{"modele":"a","m":1,"angle":12.5}""")
        refuse(""""jonction":{"modele":"a","m":1,"bras":[0,361]}""")
        refuse(""""jonction":{"modele":"a","m":1,"bras":[${List(13) { 0 }.joinToString(",")}]}""")
        refuse(""""jonction":{"modele":"a","m":1,"suivant":{"picto":"inconnu","texte":"A","m":1}}""")
        refuse(""""jonction":{"modele":"a","m":1,"suivant":{"picto":"arrow-up","m":1}}""")
        refuse(""""jonction":{"modele":"a","m":1,"suivant":{"picto":"arrow-up","texte":"A"}}""")
    }

    @Test fun `les points devant, 24 au plus, chaque sorte avec ses cles`() {
        val p = """{"t":"p","m":1,"nom":"péage"}"""
        assertEquals(24, lire(avec(""""devant":[${List(24) { p }.joinToString(",")}]"""))!!.devant.size)
        refuse(""""devant":[${List(25) { p }.joinToString(",")}]""")
        accepte(""""devant":[{"t":"j","m":-10000000,"nom":"A","long":10000000,"niveau":1}]""")
        accepte(""""devant":[{"t":"w","m":10000000,"nom":"A","long":0}]""")
        accepte(""""devant":[{"t":"f","m":1,"nom":"A","prix":0}]""")
        accepte(""""devant":[{"t":"f","m":1,"nom":"A","prix":10}]""")
        for (s in listOf("rain", "snow", "ice", "fog", "storm", "wind")) accepte(""""devant":[{"t":"w","m":1,"nom":"A","sorte":"$s"}]""")
        refuse(""""devant":[{"t":"x","m":1,"nom":"A"}]""")
        refuse(""""devant":[{"m":1,"nom":"A"}]""")
        refuse(""""devant":[{"t":"c","nom":"A"}]""")
        refuse(""""devant":[{"t":"c","m":1}]""")
        refuse(""""devant":[{"t":"c","m":1,"nom":" "}]""")
        refuse(""""devant":[{"t":"c","m":10000001,"nom":"A"}]""")
        refuse(""""devant":[{"t":"c","m":-10000001,"nom":"A"}]""")
        refuse(""""devant":[{"t":"c","m":1.5,"nom":"A"}]""")
        // Une clé d'une autre sorte.
        refuse(""""devant":[{"t":"c","m":1,"nom":"A","prix":1.5}]""")
        refuse(""""devant":[{"t":"p","m":1,"nom":"A","long":5}]""")
        refuse(""""devant":[{"t":"e","m":1,"nom":"A","lat":1,"lon":2}]""")
        refuse(""""devant":[{"t":"f","m":1,"nom":"A","niveau":1}]""")
        refuse(""""devant":[{"t":"j","m":1,"nom":"A","sorte":"rain"}]""")
        refuse(""""devant":[{"t":"w","m":1,"nom":"A","niveau":1}]""")
        // Les bornes de chaque clé.
        refuse(""""devant":[{"t":"f","m":1,"nom":"A","prix":-0.1}]""")
        refuse(""""devant":[{"t":"f","m":1,"nom":"A","prix":10.01}]""")
        refuse(""""devant":[{"t":"f","m":1,"nom":"A","lat":1}]""")
        refuse(""""devant":[{"t":"f","m":1,"nom":"A","lon":1}]""")
        refuse(""""devant":[{"t":"f","m":1,"nom":"A","lat":91,"lon":1}]""")
        refuse(""""devant":[{"t":"j","m":1,"nom":"A","niveau":0}]""")
        refuse(""""devant":[{"t":"j","m":1,"nom":"A","niveau":3}]""")
        refuse(""""devant":[{"t":"j","m":1,"nom":"A","long":-1}]""")
        refuse(""""devant":[{"t":"j","m":1,"nom":"A","long":10000001}]""")
        refuse(""""devant":[{"t":"w","m":1,"nom":"A","sorte":"grele"}]""")
    }

    @Test fun `le peage porte son prix (0 a 1000) et s'il est estime, croquis 147`() {
        val t = lire(avec(""""devant":[{"t":"p","m":1,"nom":"Gare de Fleury","prix":8.4,"estime":true}]"""))!!
        assertEquals(8.4, t.devant[0].prix!!, 0.0)
        assertEquals(true, t.devant[0].estime)
        accepte(""""devant":[{"t":"p","m":1,"nom":"A","prix":1000}]""")
        refuse(""""devant":[{"t":"p","m":1,"nom":"A","prix":1000.5}]""")
        refuse(""""devant":[{"t":"p","m":1,"nom":"A","estime":1}]""")
        refuse(""""devant":[{"t":"c","m":1,"nom":"A","estime":true}]""")
        refuse(""""devant":[{"t":"f","m":1,"nom":"A","estime":true}]""")
        // Écrite puis relue : la même.
        val trame = TrameGuidage(seq = 1, a = 1, guide = true, devant = listOf(PointDevant(SortePoint.Peage, 500, "Gare", prix = 24.6, estime = false)))
        assertEquals(trame.devant, TrameGuidageWire.lire(String(TrameGuidageWire.body(trame)!!))!!.devant)
    }

    @Test fun `un site d'avant la 0_98 - la trame sans prix ni estime de peage`() {
        val trame = TrameGuidage(seq = 1, a = 1, guide = true, devant = listOf(
            PointDevant(SortePoint.Peage, 500, "Gare", prix = 24.6, estime = true),
            PointDevant(SortePoint.Station, 900, "Total", prix = 1.8),
        ))
        assertTrue(TrameGuidageWire.aPrixPeage(trame))
        val sans = TrameGuidageWire.sansPrixPeage(trame)
        assertFalse(TrameGuidageWire.aPrixPeage(sans))
        assertEquals(null, sans.devant[0].prix)
        assertEquals(null, sans.devant[0].estime)
        assertEquals(1.8, sans.devant[1].prix!!, 0.0)
        assertFalse(TrameGuidageWire.aPrixPeage(TrameGuidage(seq = 1, a = 1, guide = true, devant = listOf(PointDevant(SortePoint.Peage, 5, "péage")))))
    }

    @Test fun `les alertes et les aires - croquis 247`() {
        accepte(""""devant":[{"t":"i","m":1800,"nom":"Accident","id":"a1b2","sorte":"accident"}]""")
        accepte(""""devant":[{"t":"i","m":1800,"nom":"Accident","id":"a1b2","sorte":"accident","long":900,"detail":"voie de droite fermée","retardMin":14,"autreMin":5,"a":1796480000000}]""")
        accepte(""""devant":[{"t":"a","m":12000,"nom":"Aire des Tilleuls","lat":48.1,"lon":2.1}]""")
        accepte(""""devant":[{"t":"a","m":12000,"nom":"Aire des Tilleuls","prix":1.789,"restos":2,"cafe":"h24","toilettes":true,"autoroute":true,"lat":48.1,"lon":2.1}]""")
        for (faux in listOf(
            """{"t":"i","m":1,"nom":"A","sorte":"accident"}""", """{"t":"i","m":1,"nom":"A","id":"a"}""", """{"t":"i","m":1,"nom":"A","id":"A!","sorte":"accident"}""",
            """{"t":"i","m":1,"nom":"A","id":"a","sorte":"rain"}""", """{"t":"i","m":1,"nom":"A","id":"a","sorte":"accident","retardMin":1441}""",
            """{"t":"i","m":1,"nom":"A","id":"a","sorte":"accident","prix":1}""", """{"t":"w","m":1,"nom":"A","sorte":"accident"}""",
            """{"t":"a","m":1,"nom":"A"}""", """{"t":"a","m":1,"nom":"A","lat":1,"lon":1,"cafe":"oui"}""", """{"t":"a","m":1,"nom":"A","lat":1,"lon":1,"restos":51}""", """{"t":"a","m":1,"nom":"A","lat":1,"lon":1,"id":"a"}""",
        )) refuse(""""devant":[$faux]""")
        val t = TrameGuidage(seq = 1, a = 1, guide = true, devant = listOf(
            PointDevant(SortePoint.Alerte, 1800, "Accident", long = 900, sorte = "accident", id = "a1b2", detail = "voie de droite fermée", a = 1796480000000, retardMin = 14, autreMin = 5),
            PointDevant(SortePoint.Aire, 12000, "Aire des Tilleuls", prix = 1.789, lat = 48.1, lon = 2.1, restos = 2, cafe = "h24", toilettes = true, autoroute = true),
            PointDevant(SortePoint.Peage, 31000, "Gare"),
        ))
        assertEquals(t.devant, TrameGuidageWire.lire(String(TrameGuidageWire.body(t)!!))!!.devant)
        assertEquals(listOf(SortePoint.Peage), TrameGuidageWire.sansAlertes(t).devant.map { it.t })
    }

    @Test fun `la meteo a l'arrivee`() {
        accepte(""""meteoArrivee":{"temp":-80,"texte":"A","condition":"clear-night"}""")
        accepte(""""meteoArrivee":{"temp":60,"texte":"A"}""")
        refuse(""""meteoArrivee":{"texte":"A"}""")
        refuse(""""meteoArrivee":{"temp":1}""")
        refuse(""""meteoArrivee":{"temp":-81,"texte":"A"}""")
        refuse(""""meteoArrivee":{"temp":61,"texte":"A"}""")
        refuse(""""meteoArrivee":{"temp":7.5,"texte":"A"}""")
        refuse(""""meteoArrivee":{"temp":1,"texte":"A","condition":"Pluie forte"}""")
        refuse(""""meteoArrivee":{"temp":1,"texte":"A","condition":"${"a".repeat(25)}"}""")
    }

    @Test fun `l'offre d'itineraires, de 1 a 5`() {
        val c = """{"min":14400,"km":10000,"nom":"A","bouchonsMin":1440,"peageEur":1000,"totalEur":10000,"estime":true,"zfe":true,"peage":true,"meteo":"B"}"""
        assertEquals(5, lire(avec(""""itineraires":{"a":1,"choix":[${List(5) { c }.joinToString(",")}]}"""))!!.itineraires!!.choix.size)
        refuse(""""itineraires":{"a":1,"choix":[${List(6) { c }.joinToString(",")}]}""")
        refuse(""""itineraires":{"a":1,"choix":[]}""")
        refuse(""""itineraires":{"a":1}""")
        refuse(""""itineraires":{"choix":[$c]}""")
        refuse(""""itineraires":{"a":-1,"choix":[$c]}""")
        fun choix(x: String) = """"itineraires":{"a":1,"choix":[$x]}"""
        refuse(choix("""{"km":1,"nom":"A"}"""))
        refuse(choix("""{"min":1,"nom":"A"}"""))
        refuse(choix("""{"min":1,"km":1}"""))
        refuse(choix("""{"min":-1,"km":1,"nom":"A"}"""))
        refuse(choix("""{"min":14401,"km":1,"nom":"A"}"""))
        refuse(choix("""{"min":1,"km":-0.1,"nom":"A"}"""))
        refuse(choix("""{"min":1,"km":10000.1,"nom":"A"}"""))
        refuse(choix("""{"min":1,"km":1,"nom":"A","bouchonsMin":1441}"""))
        refuse(choix("""{"min":1,"km":1,"nom":"A","peageEur":-1}"""))
        refuse(choix("""{"min":1,"km":1,"nom":"A","peageEur":1000.5}"""))
        refuse(choix("""{"min":1,"km":1,"nom":"A","totalEur":10001}"""))
        refuse(choix("""{"min":1,"km":1,"nom":"A","estime":1}"""))
        refuse(choix("""{"min":1,"km":1,"nom":"A","zfe":"non"}"""))
    }

    @Test fun `la phrase a dire`() {
        accepte(""""dire":{"id":0,"sorte":"virage","texte":"A","a":0}""")
        refuse(""""dire":{"sorte":"virage","texte":"A","a":1}""")
        refuse(""""dire":{"id":-1,"sorte":"virage","texte":"A","a":1}""")
        refuse(""""dire":{"id":1.5,"sorte":"virage","texte":"A","a":1}""")
        refuse(""""dire":{"id":1,"texte":"A","a":1}""")
        refuse(""""dire":{"id":1,"sorte":"chanson","texte":"A","a":1}""")
        refuse(""""dire":{"id":1,"sorte":"virage","a":1}""")
        refuse(""""dire":{"id":1,"sorte":"virage","texte":" \n ","a":1}""")
    }

    @Test fun `les textes sont nettoyes et coupes a leur borne`() {
        val t = lire(avec(""""destination":{"nom":"  Mai\u0007son\tbleue\r\nici ","lat":1,"lon":2},"virage":{"picto":"arrow-up","m":1,"texte":"${"t".repeat(500)}","puis":"${"p".repeat(200)}","rue":"   ","direction":"${"d".repeat(200)}","numeros":["${"n".repeat(60)}"],"sortie":"${"s".repeat(40)}","voies":"${"v".repeat(100)}"},"dire":{"id":1,"sorte":"virage","texte":"${"x".repeat(900)}","a":1},"radar":{"m":1,"quoi":"${"q".repeat(90)}"},"devant":[{"t":"w","m":1,"nom":"${"n".repeat(90)}","conseil":"${"c".repeat(90)}"}],"meteoArrivee":{"temp":1,"texte":"${"m".repeat(90)}"},"route":{"rue":"${"r".repeat(90)}"},"jonction":{"modele":"a","m":1,"ville":"${"v".repeat(90)}"}"""))!!
        assertEquals("Maison bleue ici", t.destination!!.nom)
        assertEquals(160, t.virage!!.texte.length)
        assertEquals(80, t.virage!!.puis!!.length)
        // Un texte facultatif vide une fois nettoyé vaut absent.
        assertNull(t.virage!!.rue)
        assertEquals(80, t.virage!!.direction!!.length)
        assertEquals(24, t.virage!!.numeros.single().length)
        assertEquals(12, t.virage!!.sortie!!.length)
        assertEquals(64, t.virage!!.voies!!.length)
        assertEquals(300, t.dire!!.texte.length)
        assertEquals(40, t.radar!!.quoi.length)
        assertEquals(40, t.devant.single().nom.length)
        assertEquals(60, t.devant.single().conseil!!.length)
        assertEquals(40, t.meteoArrivee!!.texte.length)
        assertEquals(60, t.route!!.rue!!.length)
        assertEquals(40, t.jonction!!.ville!!.length)
        val long = lire(avec(""""destination":{"nom":"${"n".repeat(200)}","lat":1,"lon":2,"etapes":[{"nom":"${"e".repeat(200)}","lat":1,"lon":2}]},"reste":{"m":1,"s":1,"arrivee":1,"etape":{"nom":"${"e".repeat(200)}","arrivee":1}},"itineraires":{"a":1,"choix":[{"min":1,"km":1,"nom":"${"n".repeat(200)}","meteo":"${"m".repeat(200)}"}]}"""))!!
        assertEquals(60, long.destination!!.nom.length)
        assertEquals(60, long.destination!!.etapes.single().nom.length)
        assertEquals(60, long.reste!!.etape!!.nom.length)
        assertEquals(40, long.itineraires!!.choix.single().nom.length)
        assertEquals(40, long.itineraires!!.choix.single().meteo!!.length)
    }

    @Test fun `une trame de plus de 8 Ko est refusee, a la lecture`() {
        val juste = """{"v":1,"seq":1,"a":1,"guide":true,"dire":{"id":1,"sorte":"info","texte":"A","a":1}}"""
        assertNotNull(lire(juste))
        // Les mêmes champs, valides un à un, mais 8 Ko passés (des espaces suffisent : c'est le corps qui compte).
        val grosse = juste.dropLast(1) + " ".repeat(TrameGuidageWire.MAX_OCTETS) + "}"
        assertNull(lire(grosse))
        val pile = juste.dropLast(1) + " ".repeat(TrameGuidageWire.MAX_OCTETS - juste.toByteArray().size) + "}"
        assertEquals(TrameGuidageWire.MAX_OCTETS, pile.toByteArray().size)
        assertNotNull(lire(pile))
        // Par l'objet déjà lu : la taille de sa réécriture.
        val noms = (0 until 24).joinToString(",") { """{"t":"w","m":$it,"nom":"${"é".repeat(400)}","conseil":"${"è".repeat(400)}"}""" }
        assertNull(TrameGuidageWire.read(obj(avec(""""devant":[$noms]"""))))
    }
}

class TrameGuidageEcritureTest {
    @Test fun `l'ecriture nettoie et coupe les textes comme la lecture`() {
        val t = BATTEMENT.copy(guide = true, destination = DestinationTrame(" Mai\u0000son\n" + "x".repeat(100), 1.0, 2.0), route = RouteTrame("  ", null))
        val lu = lire(String(TrameGuidageWire.body(t)!!))!!
        assertEquals(60, lu.destination!!.nom.length)
        assertTrue(lu.destination!!.nom.startsWith("Maison x"))
        assertEquals(RouteTrame(null, null), lu.route)
    }

    @Test fun `une trame hors du contrat n'est pas ecrite`() {
        assertNull(TrameGuidageWire.body(BATTEMENT.copy(v = 2)))
        assertNull(TrameGuidageWire.body(BATTEMENT.copy(seq = -1)))
        assertNull(TrameGuidageWire.body(BATTEMENT.copy(destination = DestinationTrame("", 1.0, 2.0))))
        assertNull(TrameGuidageWire.body(BATTEMENT.copy(destination = DestinationTrame("A", Double.NaN, 2.0))))
        assertNull(TrameGuidageWire.body(BATTEMENT.copy(destination = DestinationTrame("A", 1.0, Double.POSITIVE_INFINITY))))
        assertNull(TrameGuidageWire.body(BATTEMENT.copy(virage = VirageTrame("mdi:arrow-up", 1, "A"))))
        assertNull(TrameGuidageWire.body(BATTEMENT.copy(route = RouteTrame(null, 300))))
        assertNull(TrameGuidageWire.body(BATTEMENT.copy(devant = listOf(PointDevant(SortePoint.Radar, 1, "A", prix = 1.2)))))
        assertNull(TrameGuidageWire.body(BATTEMENT.copy(devant = List(25) { PointDevant(SortePoint.Peage, it, "péage") })))
        assertNull(TrameGuidageWire.body(BATTEMENT.copy(itineraires = OffreItineraires(1, emptyList()))))
    }

    @Test fun `trop grosse, la trame perd ses points les plus lointains, jamais le virage`() {
        val points = List(24) { PointDevant(SortePoint.Meteo, 1_000 * (it + 1), "é".repeat(40), long = 5_000, sorte = "rain", conseil = "\"".repeat(60)) }
        val t = COMPLETE.copy(devant = points, dire = PhraseTrame(1, SortePhrase.Info, "€".repeat(300), 5), virage = COMPLETE.virage!!.copy(texte = "€".repeat(160), direction = "€".repeat(80)))
        val corps = TrameGuidageWire.body(t)!!
        assertTrue(corps.size <= TrameGuidageWire.MAX_OCTETS)
        val lu = lire(String(corps))!!
        assertTrue(lu.devant.size in 1..23)
        assertEquals(points.take(lu.devant.size), lu.devant)
        assertEquals(t.virage, lu.virage)
        assertEquals(t.dire, lu.dire)
    }

    @Test fun `les pictogrammes sont ceux que Manoeuvres produit, et les anciens restent acceptes`() {
        assertEquals(37, TrameGuidageWire.PICTOS.size) // 23 noms d'aujourd'hui et 15 d'avant, « ferry » commun aux deux
        assertTrue(TrameGuidageWire.PICTOS.containsAll(Pictos.ANCIENS.keys))
        val tomtom = listOf(
            "TURN_LEFT", "TURN_RIGHT", "KEEP_LEFT", "KEEP_RIGHT", "BEAR_LEFT", "BEAR_RIGHT", "SHARP_LEFT", "SHARP_RIGHT", "MAKE_UTURN", "TRY_MAKE_UTURN",
            "STRAIGHT", "DEPART", "TRANSIT", "ARRIVE", "ARRIVE_LEFT", "ARRIVE_RIGHT", "WAYPOINT_REACHED", "MOTORWAY_EXIT_LEFT", "MOTORWAY_EXIT_RIGHT",
            "TAKE_EXIT", "SWITCH_PARALLEL_ROAD", "SWITCH_MAIN_ROAD", "ENTRANCE_RAMP", "ENTER_MOTORWAY", "ENTER_FREEWAY", "ENTER_HIGHWAY", "TAKE_FERRY",
            "ROUNDABOUT_CROSS", "ROUNDABOUT_LEFT", "FOLLOW", "WAYPOINT_LEFT", "TOLLGATE", "INCONNUE", "",
        )
        val produits = tomtom.map { Manoeuvres.deTomTom(Etape(0.0, null, it, "", "", emptyList(), "", "")).picto }.toMutableSet()
        val types = listOf("depart", "arrive", "turn", "roundabout", "rotary", "roundabout turn", "exit roundabout", "exit rotary", "merge", "on ramp", "off ramp", "fork", "end of road", "continue", "new name")
        val cotes = listOf(null, "left", "right", "slight left", "slight right", "sharp left", "sharp right", "straight", "uturn")
        for (ty in types) for (c in cotes) produits += Manoeuvres.dOsrm(ty, c, "Rue").picto
        // Tout ce qui est produit est de la famille d'aujourd'hui ; seule la fin de voie ne vient d'aucune manœuvre (vue de jonction).
        assertTrue(Pictos.NOUVEAUX.containsAll(produits))
        assertEquals(setOf(Pictos.FIN_DE_VOIE), Pictos.NOUVEAUX.toSet() - produits)
    }

    @Test fun `le puis, le rang et l'angle du virage, facultatifs et bornes`() {
        fun accepte(champ: String) = assertNotNull(champ, lire(avec(champ)))
        fun refuse(champ: String) = assertNull(champ, lire(avec(champ)))
        accepte(""""virage":{"picto":"rond-point","m":1,"texte":"A","rang":12,"angle":-360,"puisPicto":"tourner-gauche"}""")
        accepte(""""virage":{"picto":"arrow-up","m":1,"texte":"A","puisPicto":"call-split","rang":1,"angle":360}""")
        refuse(""""virage":{"picto":"rond-point","m":1,"texte":"A","rang":0}""")
        refuse(""""virage":{"picto":"rond-point","m":1,"texte":"A","rang":13}""")
        refuse(""""virage":{"picto":"rond-point","m":1,"texte":"A","rang":"2"}""")
        refuse(""""virage":{"picto":"rond-point","m":1,"texte":"A","angle":361}""")
        refuse(""""virage":{"picto":"rond-point","m":1,"texte":"A","angle":1.5}""")
        refuse(""""virage":{"picto":"rond-point","m":1,"texte":"A","puisPicto":"<svg>"}""")
        refuse(""""virage":{"picto":"rond-point","m":1,"texte":"A","puisPicto":null}""")
        refuse(""""virage":{"picto":"tout-droit ","m":1,"texte":"A"}""")
        val t = TrameGuidage(seq = 1, a = 1, guide = true, virage = VirageTrame(Pictos.ROND_POINT, 120, "Au rond-point", puisPicto = Pictos.SORTIE_GAUCHE, rang = 3, angle = -80))
        assertEquals(t.virage, lire(String(TrameGuidageWire.body(t)!!))!!.virage)
        // Une borne passée n'est pas écrite telle quelle.
        assertNull(TrameGuidageWire.body(t.copy(virage = t.virage!!.copy(rang = 40))))
    }

    @Test fun `les consignes de rond-point portent leur rang et le cap de leur sortie`() {
        val e = Etape(0.0, null, "ROUNDABOUT_LEFT", "", "", emptyList(), "3", "")
        val c = Manoeuvres.deTomTom(e)
        assertEquals(Pictos.ROND_POINT, c.picto); assertEquals(3, c.rang); assertEquals(-90, c.angle)
        assertEquals(42, Manoeuvres.deTomTom(e.copy(angle = 41.6)).angle)
        assertEquals(Pictos.ETAPE, Manoeuvres.deTomTom(e.copy(manoeuvre = "WAYPOINT_REACHED")).picto)
        assertEquals(Pictos.ARRIVEE_GAUCHE, Manoeuvres.deTomTom(e.copy(manoeuvre = "ARRIVE_LEFT")).picto)
        assertEquals(Pictos.SORTIE_GAUCHE, Manoeuvres.deTomTom(e.copy(manoeuvre = "MOTORWAY_EXIT_LEFT")).picto)
        assertEquals(Pictos.FOURCHE_DROITE, Manoeuvres.deTomTom(e.copy(manoeuvre = "KEEP_RIGHT")).picto)
        assertNull(Manoeuvres.deTomTom(e.copy(manoeuvre = "TURN_LEFT")).rang)
        val o = Manoeuvres.dOsrm("roundabout", "slight right", "Rue", 2)
        assertEquals(Pictos.ROND_POINT, o.picto); assertEquals(2, o.rang); assertEquals(45, o.angle)
    }
}

class GesteTrajetTest {
    private fun args(texte: String) = obj(texte)

    @Test fun `contourner une alerte`() {
        val g = GesteTrajet.Contourner("a1b2c3")
        assertEquals("trajet_contourner" to args("""{"id":"a1b2c3"}"""), GesteTrajetWire.ecrire(g))
        assertEquals(g, GesteTrajetWire.lire("trajet_contourner", args("""{"id":"a1b2c3"}""")))
        val garde = GesteTrajet.Contourner("a1b2c3", garder = true)
        assertEquals("trajet_contourner" to args("""{"id":"a1b2c3","garder":true}"""), GesteTrajetWire.ecrire(garde))
        assertEquals(garde, GesteTrajetWire.lire("trajet_contourner", args("""{"id":"a1b2c3","garder":true}""")))
        assertEquals(listOf(2, 1, 0), listOf(TrameGuidageWire.recu("""{"ok":true,"recu":2,"alertes":1}"""), TrameGuidageWire.alertesLues("""{"ok":true,"recu":2,"alertes":1}"""), TrameGuidageWire.alertesLues("""{"ok":true,"recu":2}""")))
        for (faux in listOf("{}", """{"id":"a","garder":false}""", """{"id":""}""", """{"id":"A"}""", """{"id":3}""", """{"id":"a","x":1}""")) assertEquals(faux, null, GesteTrajetWire.lire("trajet_contourner", args(faux)))
    }

    @Test fun `the steps order is written and read strictly (sketch 152)`() {
        val ordre = GesteTrajet.Etapes(3, listOf(2, 0))
        assertEquals("trajet_etapes", GesteTrajetWire.ecrire(ordre).first)
        assertEquals(args("""{"n":3,"ordre":[2,0]}"""), GesteTrajetWire.ecrire(ordre).second)
        assertEquals(ordre, GesteTrajetWire.lire("trajet_etapes", GesteTrajetWire.ecrire(ordre).second))
        val auto = GesteTrajet.Etapes(2, null)
        assertEquals(args("""{"n":2,"auto":true}"""), GesteTrajetWire.ecrire(auto).second)
        assertEquals(auto, GesteTrajetWire.lire("trajet_etapes", GesteTrajetWire.ecrire(auto).second))
        // Toutes retirées : une liste vide passe.
        assertEquals(GesteTrajet.Etapes(1, emptyList()), GesteTrajetWire.lire("trajet_etapes", args("""{"n":1,"ordre":[]}""")))
        // Un rang en double, hors de la liste, trop d'étapes, les deux à la fois, ou rien : refusé.
        for (faux in listOf("""{"n":3,"ordre":[1,1]}""", """{"n":2,"ordre":[2]}""", """{"n":4,"ordre":[0]}""", """{"n":2,"ordre":[0],"auto":true}""",
            """{"n":2}""", """{"n":2,"auto":false}""", """{"n":2,"ordre":["0"]}""", """{"n":2,"ordre":[0],"x":1}""")) {
            assertEquals(faux, null, GesteTrajetWire.lire("trajet_etapes", args(faux)))
        }
    }

    @Test fun `les quatre gestes s'ecrivent pour la telecommande et se relisent`() {
        val gestes = listOf(
            GesteTrajet.Aller(48.85341, 2.3488, "Maison"), GesteTrajet.Etape(-12.5, 170.25, "Station du coin"),
            GesteTrajet.Choisir(1_796_480_000_000, 2), GesteTrajet.Arreter, GesteTrajet.Ouvrir, GesteTrajet.Carte(true), GesteTrajet.Carte(false),
        )
        assertEquals(listOf("trajet_aller", "trajet_etape", "trajet_choisir", "trajet_arreter", "trajet_ouvrir", "trajet_carte", "trajet_carte"), gestes.map { GesteTrajetWire.ecrire(it).first })
        for (g in gestes) {
            val (nom, a) = GesteTrajetWire.ecrire(g)
            assertEquals(g, GesteTrajetWire.lire(nom, a))
        }
        assertEquals(args("""{"lat":48.85341,"lon":2.3488,"nom":"Maison"}"""), GesteTrajetWire.ecrire(gestes[0]).second)
        assertEquals(args("""{"a":1796480000000,"n":2}"""), GesteTrajetWire.ecrire(gestes[2]).second)
        assertEquals(JsonObject(emptyMap()), GesteTrajetWire.ecrire(GesteTrajet.Arreter).second)
        // Croquis 144 : rouvrir la carte, sans argument ; une clé de trop est refusée.
        assertEquals(JsonObject(emptyMap()), GesteTrajetWire.ecrire(GesteTrajet.Ouvrir).second)
        assertEquals(null, GesteTrajetWire.lire("trajet_ouvrir", args("""{"plein":true}""")))
        assertEquals(args("""{"theme":"noir"}"""), GesteTrajetWire.ecrire(GesteTrajet.Carte(true)).second)
        assertEquals(args("""{"theme":"heure"}"""), GesteTrajetWire.ecrire(GesteTrajet.Carte(false)).second)
    }

    @Test fun `la lecture des arguments est stricte`() {
        fun lu(nom: String, a: String) = GesteTrajetWire.lire(nom, args(a))
        assertEquals(GesteTrajet.Aller(90.0, -180.0, "A"), lu("trajet_aller", """{"lat":90,"lon":-180,"nom":" A\u0007 "}"""))
        assertEquals(GesteTrajet.Choisir(0, 3), lu("trajet_choisir", """{"a":0,"n":3}"""))
        // Cinq itinéraires au plus : le cinquième se choisit.
        assertEquals(GesteTrajet.Choisir(0, 4), lu("trajet_choisir", """{"a":0,"n":4}"""))
        for ((nom, a) in listOf(
            "trajet_aller" to """{"lat":1,"lon":2}""", "trajet_aller" to """{"lat":1,"nom":"A"}""", "trajet_aller" to """{"lon":1,"nom":"A"}""",
            "trajet_aller" to """{"lat":90.5,"lon":2,"nom":"A"}""", "trajet_aller" to """{"lat":1,"lon":-181,"nom":"A"}""",
            "trajet_aller" to """{"lat":"1","lon":2,"nom":"A"}""", "trajet_aller" to """{"lat":1,"lon":2,"nom":""}""",
            "trajet_aller" to """{"lat":1,"lon":2,"nom":"${"n".repeat(61)}"}""", "trajet_aller" to """{"lat":1,"lon":2,"nom":12}""",
            "trajet_aller" to """{"lat":1,"lon":2,"nom":"A","x":1}""", "trajet_aller" to """{"lat":null,"lon":2,"nom":"A"}""",
            "trajet_etape" to """{"lat":1,"lon":2}""", "trajet_etape" to """{"lat":1,"lon":2,"nom":"A","via":true}""",
            "trajet_choisir" to """{"a":1}""", "trajet_choisir" to """{"n":1}""", "trajet_choisir" to """{"a":1,"n":5}""",
            "trajet_choisir" to """{"a":1,"n":-1}""", "trajet_choisir" to """{"a":-1,"n":0}""", "trajet_choisir" to """{"a":1,"n":0.5}""",
            "trajet_choisir" to """{"a":"1","n":0}""", "trajet_choisir" to """{"a":1,"n":0,"x":1}""", "trajet_choisir" to """{"a":10000000000000,"n":0}""",
            "trajet_arreter" to """{"tout":true}""", "trajet_carte" to "{}", "trajet_carte" to """{"theme":"rose"}""",
            "trajet_carte" to """{"theme":"noir","x":1}""", "trajet_carte" to """{"theme":true}""", "trajet_detruire" to "{}", "appeler" to """{"numero":"0612345678"}""",
        )) assertNull("$nom $a", lu(nom, a))
        assertEquals(GesteTrajet.Arreter, lu("trajet_arreter", "{}"))
    }

    @Test fun `un geste hors des bornes n'est pas ecrit tel quel pour etre accepte`() {
        val (nom, a) = GesteTrajetWire.ecrire(GesteTrajet.Aller(120.0, 2.0, "A"))
        assertNull(GesteTrajetWire.lire(nom, a))
    }

    @Test fun `les actions de la telecommande connaissent les quatre gestes`() {
        for (n in listOf("trajet_aller", "trajet_etape", "trajet_choisir", "trajet_arreter", "trajet_carte")) {
            val nom = ActionName.of(n)!!
            assertTrue(nom.remote)
            assertEquals(Capability.Remote, nom.capability)
        }
        val aller = PhoneAction.Trajet(GesteTrajet.Aller(48.9, 2.3, "Maison"))
        assertEquals(ActionName.TrajetAller, aller.name)
        assertEquals(ActionName.TrajetEtape, PhoneAction.Trajet(GesteTrajet.Etape(1.0, 2.0, "A")).name)
        assertEquals(ActionName.TrajetChoisir, PhoneAction.Trajet(GesteTrajet.Choisir(1, 0)).name)
        assertEquals(ActionName.TrajetArreter, PhoneAction.Trajet(GesteTrajet.Arreter).name)
        assertEquals(ActionName.TrajetCarte, PhoneAction.Trajet(GesteTrajet.Carte(true)).name)
        assertEquals(PhoneAction.Trajet(GesteTrajet.Carte(true)), Actions.decode("trajet_carte", args("""{"theme":"noir"}""")))
        val (nom, a) = Actions.encode(aller)
        assertEquals("trajet_aller", nom)
        assertEquals(aller, Actions.decode(nom, a))
        assertEquals(PhoneAction.Trajet(GesteTrajet.Arreter), Actions.decode("trajet_arreter", JsonObject(emptyMap())))
        assertNull(Actions.decode("trajet_choisir", args("""{"a":1,"n":9}""")))
        assertNull(Actions.decode("trajet_aller", args("""{"lat":1,"lon":2,"nom":"A","x":1}""")))
    }

    @Test fun `le telephone recoit un geste par le flux, comme une action`() {
        val p = SseParser()
        p.feed("event: action")
        p.feed("""data: {"id":"3f2b8c1e-5a7d-4e2f-9b1c-0d4e6f8a2b3c","nom":"trajet_etape","arguments":{"lat":48.8,"lon":2.2,"nom":"Total"},"at":1000,"expire":16000}""")
        val e = p.feed("") as Event.Action
        assertEquals(PhoneAction.Trajet(GesteTrajet.Etape(48.8, 2.2, "Total")), e.request.action)
        p.feed("event: action")
        p.feed("""data: {"id":"3f2b8c1e-5a7d-4e2f-9b1c-0d4e6f8a2b3c","nom":"trajet_choisir","arguments":{"a":1,"n":7},"at":1000,"expire":16000}""")
        val mauvais = p.feed("") as Event.Action
        assertNull(mauvais.request.action)
        assertEquals("trajet_choisir", mauvais.request.wireName)
    }
}

class GuidageFluxTest {
    private fun flux(event: String, data: String): Event? {
        val p = SseParser()
        p.feed("event: $event")
        p.feed("data: $data")
        return p.feed("")
    }

    @Test fun `l'evenement guidage du flux donne la trame`() {
        assertEquals(Event.Guidage(BATTEMENT), flux("guidage", """{"v":1,"seq":7,"a":1796480000000,"guide":false}"""))
        assertEquals(Event.Guidage(COMPLETE), flux("guidage", String(TrameGuidageWire.body(COMPLETE)!!)))
    }

    @Test fun `une trame illisible est ignoree, et le flux continue`() {
        val p = SseParser()
        fun evenement(event: String, data: String): Event? { p.feed("event: $event"); p.feed("data: $data"); return p.feed("") }
        assertNull(evenement("guidage", "pas du json"))
        assertNull(evenement("guidage", """{"v":2,"seq":7,"a":1,"guide":false}"""))
        assertNull(evenement("guidage", """{"v":1,"seq":7,"a":1,"guide":false,"espion":true}"""))
        assertNull(evenement("guidage", """{"v":1,"seq":7,"a":1,"guide":true,"dire":{"id":1,"sorte":"info","texte":"${"x".repeat(9000)}","a":1}}"""))
        assertEquals(Event.Guidage(BATTEMENT.copy(seq = 8)), evenement("guidage", """{"v":1,"seq":8,"a":1796480000000,"guide":false}"""))
    }

    private class Source(val evenements: Flow<Event>) : LinkSource {
        val acquittes = mutableListOf<List<String>>()
        private var ouvert = false
        override fun events(): Flow<Event> = if (!ouvert) { ouvert = true; evenements } else kotlinx.coroutines.flow.flow { kotlinx.coroutines.awaitCancellation() }
        override suspend fun received(ids: List<String>) { acquittes += ids }
        override fun siteNow() = 0L
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun `l'ecouteur recoit la trame, sans rien acquitter, et une panne de l'ecouteur ne casse pas le flux`() = runTest {
        val source = Source(flowOf(Event.Opened, Event.Guidage(BATTEMENT), Event.Guidage(COMPLETE)))
        val recues = mutableListOf<TrameGuidage>()
        val autres = mutableListOf<Event>()
        val ecouteur = object : LinkHandler {
            override suspend fun message(m: DeviceMessage) {}
            override suspend fun order(o: DeviceOrder) {}
            override fun guidage(t: TrameGuidage) { if (!t.guide) error("écran absent"); recues += t }
            override fun other(e: Event) { autres += e }
        }
        backgroundScope.launch { DeviceLink(source, ecouteur, SeenIds(), pause = { kotlinx.coroutines.delay(it) }).run() }
        runCurrent()
        assertEquals(listOf(COMPLETE), recues)
        assertEquals(listOf<Event>(Event.Opened), autres)
        assertTrue(source.acquittes.isEmpty())
    }

    @Test fun `un ecouteur qui n'en veut pas n'a rien a ecrire`() {
        val muet = object : LinkHandler {
            override suspend fun message(m: DeviceMessage) {}
            override suspend fun order(o: DeviceOrder) {}
        }
        muet.guidage(BATTEMENT)
    }
}

class GuidageEnvoiTest {
    private class Scripte(vararg reponses: Pair<Int, String>) : Transport {
        val urls = mutableListOf<String>()
        val corps = mutableListOf<String?>()
        private val file = ArrayDeque(reponses.toList())
        override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
            urls += "$method $url"; corps += body?.let { String(it) }
            val (s, t) = file.removeFirst()
            return Answer(s, t)
        }
    }

    private val cles = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private fun client(t: Transport) = SiteClient(SiteAddress("igor.example", "https://igor.example"), JcaSigner(cles.private, cles.public), t, "0123456789abcdef01234567", clock = { 1_000_000L })

    @Test fun `la trame part signee vers sa route, et le site dit combien d'autoradios ecoutent`() = runTest {
        val t = Scripte(200 to """{"ok":true,"recu":1}""", 200 to """{"ok":true,"recu":0}""")
        val c = client(t)
        assertEquals(Recu(1, Delivery.Done), c.sendGuidage(COMPLETE))
        assertEquals("POST https://igor.example/site/app/guidage", t.urls[0])
        assertEquals(COMPLETE, lire(t.corps[0]!!))
        assertEquals(Recu(0, Delivery.Done), c.sendGuidage(BATTEMENT))
        assertEquals("""{"v":1,"seq":7,"a":1796480000000,"guide":false}""", t.corps[1])
    }

    @Test fun `un site d'avant la 0_98 refuse le prix des peages - la trame repart sans, jusqu'a la fin du guidage`() = runTest {
        GuidageAncienSite.sansPrixPeage = false
        val avecPrix = TrameGuidage(seq = 7, a = 1796480000000, guide = true, devant = listOf(PointDevant(SortePoint.Peage, 500, "Gare", prix = 8.4)))
        val t = Scripte(400 to """{"ok":false,"error":"bad request"}""", 200 to """{"ok":true,"recu":1}""", 200 to """{"ok":true,"recu":1}""", 200 to """{"ok":true,"recu":0}""", 200 to """{"ok":true,"recu":1}""")
        val c = client(t)
        assertEquals(Recu(1, Delivery.Done), c.sendGuidage(avecPrix))
        assertTrue(t.corps[0]!!.contains("\"prix\":8.4"))
        assertFalse(t.corps[1]!!.contains("prix"))
        // La suivante part tout de suite sans (un seul envoi).
        c.sendGuidage(avecPrix)
        assertFalse(t.corps[2]!!.contains("prix"))
        // Fin du guidage : la prochaine trame guidée retente avec le prix.
        c.sendGuidage(BATTEMENT)
        c.sendGuidage(avecPrix)
        assertTrue(t.corps[4]!!.contains("\"prix\":8.4"))
        GuidageAncienSite.sansPrixPeage = false
    }

    @Test fun `un site d'avant la 0_141 refuse les alertes - la trame repart sans, et garde le prix du peage`() = runTest {
        GuidageAncienSite.sansPrixPeage = false; GuidageAncienSite.sansAlertes = false
        val t0 = TrameGuidage(seq = 7, a = 1796480000000, guide = true, devant = listOf(
            PointDevant(SortePoint.Alerte, 900, "Accident", sorte = "accident", id = "a1"), PointDevant(SortePoint.Peage, 1500, "Gare", prix = 8.4)))
        val ok = 200 to """{"ok":true,"recu":1}"""
        val t = Scripte(400 to """{"ok":false}""", ok, ok, ok, ok)
        val c = client(t)
        assertEquals(Recu(1, Delivery.Done), c.sendGuidage(t0))
        assertFalse(t.corps[1]!!.contains("Accident")); assertTrue(t.corps[1]!!.contains("8.4"))
        c.sendGuidage(t0); assertFalse(t.corps[2]!!.contains("Accident"))
        c.sendGuidage(BATTEMENT); c.sendGuidage(t0); assertTrue(t.corps[4]!!.contains("Accident"))
        GuidageAncienSite.sansAlertes = false
    }

    @Test fun `tout refus ou reponse illisible compte zero autoradio`() = runTest {
        val t = Scripte(
            429 to """{"error":"too soon"}""", 403 to """{"error":"forbidden"}""", 401 to """{"error":"refused"}""", 409 to """{"error":"busy"}""",
            500 to "", 200 to "pas du json", 200 to """{"ok":true}""", 200 to """{"ok":true,"recu":"2"}""", 200 to """{"ok":true,"recu":-3}""",
            200 to """{"ok":false,"recu":2}""", 200 to """{"ok":true,"recu":2.5}""",
        )
        val c = client(t)
        assertEquals(Recu(0, Delivery.TooSoon), c.sendGuidage(BATTEMENT))
        assertEquals(Recu(0, Delivery.NotAllowed), c.sendGuidage(BATTEMENT))
        assertTrue(c.sendGuidage(BATTEMENT).envoi is Delivery.Failed)
        val autre = c.sendGuidage(BATTEMENT)
        assertEquals(0, autre.autoradios)
        assertEquals(Delivery.Failed("Un autre téléphone guide déjà."), autre.envoi)
        assertEquals(Recu(0, Delivery.Failed("Le site a répondu 500.")), c.sendGuidage(BATTEMENT))
        repeat(6) { n -> assertEquals("réponse $n", Recu(0, Delivery.Done).autoradios, c.sendGuidage(BATTEMENT).autoradios) }
    }

    @Test fun `une trame hors du contrat ne part pas`() = runTest {
        val t = Scripte()
        val r = client(t).sendGuidage(BATTEMENT.copy(seq = -5))
        assertEquals(0, r.autoradios)
        assertTrue(r.envoi is Delivery.Failed)
        assertTrue(t.urls.isEmpty())
    }

    @Test fun `la telecommande envoie un geste de trajet et lit la reponse du telephone`() = runTest {
        val t = Scripte(200 to """{"ok":true,"resultat":{}}""", 200 to """{"ok":false,"erreur":"hors_ligne"}""")
        val c = client(t)
        assertTrue(c.remote(PhoneAction.Trajet(GesteTrajet.Aller(48.9, 2.3, "Maison"))) is ActionOutcome.Ok)
        assertEquals("POST https://igor.example/site/app/telecommande", t.urls[0])
        val envoye = obj(t.corps[0]!!)
        assertEquals("trajet_aller", envoye["nom"]!!.jsonPrimitive.content)
        assertEquals(JsonObject(mapOf("lat" to JsonPrimitive(48.9), "lon" to JsonPrimitive(2.3), "nom" to JsonPrimitive("Maison"))), envoye["arguments"])
        assertEquals(ActionError.Offline, (c.remote(PhoneAction.Trajet(GesteTrajet.Arreter)) as ActionOutcome.Err).error)
    }
}

/** Les compléments du 5 décembre (inventaire § 9) : mêmes noms et mêmes bornes que le site (lot S2). */
class TrameGuidageComplementsTest {
    private fun refuse(champ: String) = assertNull(champ, lire(avec(champ)))
    private fun jx(plus: String) = lire(avec(""""jonction":{"modele":"sortie_droite","m":600$plus}"""))?.jonction

    @Test fun `une trame d'avant les complements reste lue`() {
        val t = lire(avec(""""jonction":{"modele":"rond_point","m":5,"sortie":2},"itineraires":{"a":1,"choix":[{"min":1,"km":1,"nom":"A"}]}"""))!!
        assertEquals(JonctionTrame("rond_point", 5, sortie = 2), t.jonction)
        assertNull(t.jonction!!.codeVoies); assertNull(t.jonction!!.sortieNumero); assertNull(t.jonction!!.vers)
        assertTrue(t.jonction!!.numeros.isEmpty()); assertTrue(t.jonction!!.route.isEmpty())
        assertFalse(t.itineraires!!.choix.single().peage)
    }

    @Test fun `la distance de la jonction descend jusqu'a -200 m, une fois dedans`() {
        assertEquals(-200, lire(avec(""""jonction":{"modele":"rond_point","m":-200}"""))!!.jonction!!.m)
        assertEquals(-1, lire(avec(""""jonction":{"modele":"rond_point","m":-1}"""))!!.jonction!!.m)
        assertEquals(10_000_000, lire(avec(""""jonction":{"modele":"rond_point","m":10000000}"""))!!.jonction!!.m)
        refuse(""""jonction":{"modele":"rond_point","m":-201}""")
        refuse(""""jonction":{"modele":"rond_point","m":10000001}""")
        refuse(""""jonction":{"modele":"rond_point","m":-1.5}""")
        // Les autres distances restent positives.
        refuse(""""virage":{"picto":"arrow-up","m":-1,"texte":"A"}""")
        refuse(""""jonction":{"modele":"a","m":1,"suivant":{"picto":"arrow-up","texte":"A","m":-1}}""")
    }

    @Test fun `le panneau de la sortie - voies, numero, ecussons, lieux, route qui continue`() {
        val j = jx(""","codeVoies":"s,s,sb*b,r*r","sortieNumero":"17","numeros":["N 999","A 99"],"vers":"Saint-Imaginaire, Valombre","route":["A 99","E 5"]""")!!
        assertEquals("s,s,sb*b,r*r", j.codeVoies); assertEquals("17", j.sortieNumero); assertEquals(listOf("N 999", "A 99"), j.numeros)
        assertEquals("Saint-Imaginaire, Valombre", j.vers); assertEquals(listOf("A 99", "E 5"), j.route)
        // Textes nettoyés et coupés à leur borne ; vides : absents.
        val c = jx(""","codeVoies":"${"v".repeat(100)}","sortieNumero":"${"s".repeat(40)}","numeros":["${"n".repeat(60)}"],"vers":"${"d".repeat(200)}","route":["${"r".repeat(60)}"]""")!!
        assertEquals(64, c.codeVoies!!.length); assertEquals(12, c.sortieNumero!!.length); assertEquals(24, c.numeros.single().length)
        assertEquals(80, c.vers!!.length); assertEquals(24, c.route.single().length)
        val vide = jx(""","codeVoies":" ","sortieNumero":"\t","vers":"  """")!!
        assertNull(vide.codeVoies); assertNull(vide.sortieNumero); assertNull(vide.vers)
        // Les listes : 4 écussons, 2 numéros de route, aucun élément vide, que des chaînes.
        assertEquals(4, jx(""","numeros":["A","B","C","D"]""")!!.numeros.size)
        refuse(""""jonction":{"modele":"a","m":1,"numeros":["A","B","C","D","E"]}""")
        refuse(""""jonction":{"modele":"a","m":1,"numeros":["A",""]}""")
        refuse(""""jonction":{"modele":"a","m":1,"numeros":[13]}""")
        refuse(""""jonction":{"modele":"a","m":1,"numeros":"A 99"}""")
        refuse(""""jonction":{"modele":"a","m":1,"route":["A","B","C"]}""")
        refuse(""""jonction":{"modele":"a","m":1,"route":"A 99"}""")
        refuse(""""jonction":{"modele":"a","m":1,"route":[" "]}""")
        refuse(""""jonction":{"modele":"a","m":1,"route":null}""")
        refuse(""""jonction":{"modele":"a","m":1,"codeVoies":12}""")
        refuse(""""jonction":{"modele":"a","m":1,"sortieNumero":17}""")
        refuse(""""jonction":{"modele":"a","m":1,"vers":["A"]}""")
    }

    @Test fun `un itineraire dit s'il passe par un peage`() {
        fun choix(x: String) = lire(avec(""""itineraires":{"a":1,"choix":[{"min":1,"km":1,"nom":"A"$x}]}"""))?.itineraires?.choix?.single()
        assertTrue(choix(""","peage":true""")!!.peage)
        assertFalse(choix(""","peage":false""")!!.peage)
        assertNull(choix(""","peage":"oui""""))
        assertNull(choix(""","peage":1"""))
        assertNull(choix(""","peage":null"""))
    }

    @Test fun `la phrase porte son heure de naissance, obligatoire`() {
        assertEquals(1_796_479_999_000, lire(avec(""""dire":{"id":1,"sorte":"virage","texte":"A","a":1796479999000}"""))!!.dire!!.a)
        refuse(""""dire":{"id":1,"sorte":"virage","texte":"A"}""")
        refuse(""""dire":{"id":1,"sorte":"virage","texte":"A","a":-1}""")
        refuse(""""dire":{"id":1,"sorte":"virage","texte":"A","a":10000000000000}""")
        refuse(""""dire":{"id":1,"sorte":"virage","texte":"A","a":"1"}""")
        refuse(""""dire":{"id":1,"sorte":"virage","texte":"A","a":1.5}""")
        // Écrite sans heure, la phrase prend celle de la trame : ce qui part est toujours lisible.
        val t = BATTEMENT.copy(guide = true, dire = PhraseTrame(3, SortePhrase.Alerte, "Radar"))
        assertEquals(PhraseTrame(3, SortePhrase.Alerte, "Radar", BATTEMENT.a), lire(String(TrameGuidageWire.body(t)!!))!!.dire)
    }

    @Test fun `les complements font l'aller et retour`() {
        val t = COMPLETE.copy(
            jonction = COMPLETE.jonction!!.copy(m = -80, codeVoies = "s,s,r*r", sortieNumero = "17", numeros = listOf("N 999"), vers = "Saint-Imaginaire", route = listOf("A 99")),
            itineraires = OffreItineraires(9, List(5) { ChoixItineraire(20 + it, 10.0, "Choix $it", peage = it % 2 == 0) }),
        )
        assertEquals(t, lire(String(TrameGuidageWire.body(t)!!)))
        // Un choix sans péage n'écrit pas la clé (le site d'avant la lit encore).
        assertFalse(String(TrameGuidageWire.body(COMPLETE)!!).contains("peage\""))
        assertNull(TrameGuidageWire.body(COMPLETE.copy(jonction = COMPLETE.jonction!!.copy(m = -201))))
        assertNull(TrameGuidageWire.body(COMPLETE.copy(itineraires = OffreItineraires(9, List(6) { ChoixItineraire(1, 1.0, "A") }))))
        assertNull(TrameGuidageWire.body(COMPLETE.copy(jonction = COMPLETE.jonction!!.copy(route = listOf("A", "B", "C")))))
    }
}
