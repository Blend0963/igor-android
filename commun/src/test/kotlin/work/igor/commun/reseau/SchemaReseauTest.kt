package work.igor.commun.reseau

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le schéma du réseau (nives.net_map), comme la carte du mur : décodage, mise en page, recherche, filtres, fiche. Adresses de documentation. */
class SchemaReseauTest {
    private val brut = """{"nodes":[
        {"id":"router","kind":"router","name":"OPNsense","net":""},
        {"id":"192.0.2.20","kind":"device","name":"nas","ip":"192.0.2.20","mac":"AA:BB:CC:00:00:01","net":"LAN","vlan":"LAN","vendor":"Synology","signal":null},
        {"id":"192.0.2.30","kind":"device","name":"192.0.2.30","ip":"192.0.2.30","mac":"","net":"LAN","vlan":"LAN"},
        {"id":"198.51.100.3","kind":"device","name":"prise","ip":"198.51.100.3","mac":"AA:BB:CC:00:00:03","net":"Objets","vlan":"IOT","signal":-71},
        {"id":"203.0.113.9","kind":"device","name":"téléphone","ip":"203.0.113.9","vlan":"VPN · wg0","vpn":{"name":"téléphone","endpoint":"192.0.2.200","cc":"ES","org":"Movistar","where":"internet","handshake_s":40,"online":true,"rx":2000000,"tx":500000}},
        {"id":"net:Orange","kind":"remote","name":"Orange","cc":"FR"},
        {"id":"net:internet","kind":"remote","name":"internet","cc":""},
        {"kind":"device","name":"sans identifiant"},
        "pas un objet"
      ],
      "edges":[
        {"a":"192.0.2.20","b":"net:Orange","count":12,"bytes":3000000,"ports":["https"]},
        {"a":"198.51.100.3","b":"192.0.2.20","count":2,"bytes":1000000,"ports":["mqtt"]},
        {"a":"192.0.2.30","b":"192.0.2.20","count":1,"bytes":20000,"ports":["smb"]},
        {"a":"203.0.113.9","b":"192.0.2.20","count":1,"bytes":50000,"ports":["https"]},
        {"a":"192.0.2.30","b":"net:internet","count":1,"bytes":"pas un nombre"},
        {"b":"192.0.2.20"}
      ],
      "blocked":[{"a":"198.51.100.3","b":"net:internet","count":7,"ports":["dns"],"rules":["Objets sans internet"],"last":""}],
      "rules":[{"enabled":true,"action":"block","iface":"IOT","src":"IOT net","dst":"any","port":"","proto":"any","descr":"Objets sans internet"},
               {"enabled":false,"action":"pass","iface":"LAN","src":"LAN net","dst":"any","port":"443","proto":"TCP","descr":"web"}],
      "notes":["firewall log: refused"],
      "states":42,
      "vlans":[{"name":"LAN","gateway":"192.0.2.1"},{"name":"IOT","gateway":"198.51.100.1"},{"name":"INVITES","gateway":"192.0.2.129"}],
      "error":""}"""

    private fun schema(s: String = brut) = SchemaReseau.of(Json.parseToJsonElement(s))!!
    private fun modele(noms: Map<String, String> = emptyMap()) = Modele(schema(), noms)

    // ── Décodage ───────────────────────────────────────────────────────────────

    @Test fun `le schema se lit avec tolerance, ce qui est mal forme est laisse de cote`() {
        val s = schema()
        assertEquals(7, s.noeuds.size)
        assertEquals(Sorte.Routeur, s.noeuds[0].sorte)
        assertEquals(5, s.flux.size)
        assertEquals(0.0, s.flux.first { it.b == "net:internet" }.octets, 0.0)
        assertEquals(listOf("mqtt"), s.flux[1].ports)
        assertEquals(7, s.refus.single().nombre)
        assertEquals(listOf("Objets sans internet"), s.refus.single().regles)
        assertEquals(2, s.regles.size)
        assertFalse(s.regles[1].active)
        assertEquals(42, s.etats)
        assertNull(s.erreur)
        val vpn = s.noeuds.first { it.id == "203.0.113.9" }.vpn!!
        assertTrue(vpn.enLigne); assertEquals("ES", vpn.cc); assertEquals(40.0, vpn.contactS)
        assertEquals(-71.0, s.noeuds.first { it.id == "198.51.100.3" }.signal)
    }

    @Test fun `une erreur se dit, rien ne se lit encore, une reponse illisible n'est rien`() {
        assertEquals("states: refused", schema("""{"nodes":[],"edges":[],"error":"states: refused"}""").erreur)
        assertNull(SchemaReseau.of(null))
        assertNull(SchemaReseau.of(JsonArray(emptyList())))
        assertTrue(schema("""{}""").noeuds.isEmpty())
    }

    // ── Le modèle ──────────────────────────────────────────────────────────────

    @Test fun `les reseaux sont tries, chacun avec sa couleur, ses appareils tries par nom`() {
        val m = modele(mapOf("192.0.2.30" to "imprimante"))
        assertEquals(listOf("INVITES", "IOT", "LAN", "VPN · wg0"), m.vlans)
        assertEquals(listOf(0, 1, 2, 3), m.vlans.map(m::couleur))
        assertEquals(listOf("imprimante", "nas"), m.appareils.getValue("LAN").map(m::nom))
        assertEquals(emptyList<Noeud>(), m.appareils.getValue("INVITES"))
        assertEquals("192.0.2.1", m.passerelles["LAN"])
        assertEquals(listOf("net:Orange", "net:internet"), m.distants.map { it.id })
        assertEquals("LAN", m.vlanDe("192.0.2.20"))
        assertEquals("internet", m.vlanDe("net:Orange"))
        assertEquals("router", m.vlanDe("router"))
        assertEquals("", m.vlanDe("inconnu"))
    }

    @Test fun `un nom donne l'emporte, par adresse ou par MAC , sinon le nom lu, sinon l'identifiant`() {
        val m = modele(mapOf("AA:BB:CC:00:00:03" to "prise du salon"))
        assertEquals("prise du salon", m.nom(m.parId["198.51.100.3"]))
        assertEquals("nas", m.nomDe("192.0.2.20"))
        assertEquals("inconnu", m.nomDe("inconnu"))
    }

    // ── La mise en page ────────────────────────────────────────────────────────

    @Test fun `par VLAN, OPNsense en haut, un bloc par reseau, chaque appareil dans le sien`() {
        val m = modele()
        val d = disposer(m, ModeSchema.Vlan, 900f, 560f, internet = false, caches = emptySet(), gardees = emptyMap())
        assertEquals(Pt(16f + (900f - 32f) / 2, 44f), d.pos["router"])
        assertEquals(m.vlans.toSet(), d.blocs.keys)
        for (v in m.vlans) for (n in m.appareils.getValue(v)) {
            val p = d.pos.getValue(n.id); val b = d.blocs.getValue(v)
            assertTrue("${n.id} dans $v", p.x > b.x && p.x < b.x + b.w && p.y > b.y && p.y < b.y + b.h)
        }
        // Sans internet, aucun opérateur n'a de place.
        assertNull(d.pos["net:Orange"]); assertNull(d.pos["net:hub"])
        // Les blocs d'une même ligne ne se chevauchent pas.
        val bs = d.blocs.values.sortedBy { it.x }.filter { it.y == d.blocs.getValue("INVITES").y }
        bs.zipWithNext().forEach { (a, b) -> assertTrue(a.x + a.w <= b.x) }
    }

    @Test fun `les positions sont stables , le meme reseau lu dans un autre ordre se dessine pareil`() {
        val o = Json.parseToJsonElement(brut) as JsonObject
        val retourne = JsonObject(o + ("nodes" to JsonArray((o["nodes"] as JsonArray).reversed())) + ("vlans" to JsonArray((o["vlans"] as JsonArray).reversed())))
        val a = disposer(modele(), ModeSchema.Vlan, 900f, 560f, true, emptySet(), emptyMap())
        val b = disposer(Modele(SchemaReseau.of(retourne)!!), ModeSchema.Vlan, 900f, 560f, true, emptySet(), emptyMap())
        assertEquals(a, b)
        assertEquals(a, disposer(modele(), ModeSchema.Vlan, 900f, 560f, true, emptySet(), emptyMap()))
    }

    @Test fun `internet a droite , le tronc et ses operateurs , un ecran etroit est mis en page plus large`() {
        val d = disposer(modele(), ModeSchema.Vlan, 360f, 500f, internet = true, caches = emptySet(), gardees = emptyMap())
        val hub = d.pos.getValue("net:hub")
        assertEquals(640f - 16f - 190f + 12f, hub.x)
        assertEquals(Pt(hub.x + 24f, 92f), d.pos["net:Orange"])
        assertEquals(Pt(hub.x + 24f, 118f), d.pos["net:internet"])
        assertTrue(d.blocs.values.all { it.x + it.w <= hub.x })
    }

    @Test fun `en arbre , OPNsense a gauche, un moyeu par reseau, les appareils en colonnes`() {
        val m = modele()
        val d = disposer(m, ModeSchema.Arbre, 900f, 560f, false, emptySet(), emptyMap())
        assertEquals(Pt(42f, 44f), d.pos["router"])
        assertTrue(d.blocs.isEmpty())
        assertEquals(m.vlans.toSet(), d.moyeux.keys)
        assertEquals(Pt(86f, 112f), d.moyeux["INVITES"])
        val lan = m.appareils.getValue("LAN").map { d.pos.getValue(it.id) }
        assertEquals(lan[0].y, lan[1].y)
        assertEquals(175f, lan[1].x - lan[0].x)
        assertEquals(266f, d.busArbre)
    }

    @Test fun `libre , les positions gardees l'emportent, et le bloc suit ses appareils`() {
        val m = modele()
        val d = disposer(m, ModeSchema.Libre, 900f, 560f, false, emptySet(), mapOf("192.0.2.20" to Pt(500f, 400f)))
        assertEquals(Pt(500f, 400f), d.pos["192.0.2.20"])
        val b = d.blocs.getValue("LAN")
        assertTrue(b.x <= 500f - 24f && b.y <= 400f - 44f && b.x + b.w >= 500f && b.y + b.h >= 400f)
    }

    @Test fun `un reseau cache n'a plus ni bloc ni appareils`() {
        val d = disposer(modele(), ModeSchema.Vlan, 900f, 560f, false, setOf("LAN"), emptyMap())
        assertNull(d.blocs["LAN"]); assertNull(d.pos["192.0.2.20"])
        assertNotNull(d.pos["198.51.100.3"])
    }

    @Test fun `le geste fige ce qui est a l'ecran avant de passer en libre`() {
        val d = disposer(modele(), ModeSchema.Vlan, 900f, 560f, false, emptySet(), emptyMap())
        val f = figer(d)
        assertEquals(d.pos.keys, f.keys)
        assertEquals(disposer(modele(), ModeSchema.Libre, 900f, 560f, false, emptySet(), f).pos, d.pos.mapValues { (_, p) -> Pt(Math.round(p.x).toFloat(), Math.round(p.y).toFloat()) })
    }

    // ── Vue : zoom et ajustement ───────────────────────────────────────────────

    @Test fun `le zoom reste entre un quart et quatre, autour du point touche`() {
        val v = Vue().zoom(100f, 0f, 0f)
        assertEquals(4f, v.k)
        assertEquals(0.25f, Vue().zoom(0.001f, 0f, 0f).k)
        val z = Vue().zoom(2f, 100f, 50f)
        assertEquals(Vue(2f, -100f, -50f), z)
    }

    @Test fun `ajuster , tout tient a l'ecran , deja dedans, la vue ne bouge pas si on ne le demande pas`() {
        val d = disposer(modele(), ModeSchema.Vlan, 360f, 400f, true, emptySet(), emptyMap())
        val v = ajuster(d, 360f, 400f, seulementSiBesoin = false)
        assertTrue(v.k < 1f)
        val petit = disposer(Modele(schema("""{"nodes":[{"id":"router","kind":"router"},{"id":"192.0.2.2","kind":"device","name":"a","vlan":"LAN"}],"edges":[]}""")),
            ModeSchema.Vlan, 900f, 560f, false, emptySet(), emptyMap())
        assertEquals(Vue(), ajuster(petit, 900f, 560f, seulementSiBesoin = true))
    }

    // ── Les flux et les filtres ────────────────────────────────────────────────

    @Test fun `les filtres , un reseau cache, internet coupe, leurs flux s'en vont`() {
        val m = modele()
        val tout = disposer(m, ModeSchema.Vlan, 900f, 560f, true, emptySet(), emptyMap())
        assertEquals(5, fluxMontres(m, tout, emptySet(), internet = true).size)
        val sansNet = disposer(m, ModeSchema.Vlan, 900f, 560f, false, emptySet(), emptyMap())
        assertEquals(3, fluxMontres(m, sansNet, emptySet(), internet = false).size)
        val sansLan = disposer(m, ModeSchema.Vlan, 900f, 560f, true, setOf("LAN"), emptyMap())
        assertEquals(0, fluxMontres(m, sansLan, setOf("LAN"), internet = true).size)
        assertEquals(1, refusMontres(m, tout, emptySet(), internet = true).size)
        assertEquals(0, refusMontres(m, sansNet, emptySet(), internet = false).size)
        assertEquals(mapOf("IOT" to 7), refusParBloc(m, refusMontres(m, tout, emptySet(), true), tout))
    }

    @Test fun `un flux passe par OPNsense , dans un meme reseau, une courbe`() {
        val m = modele()
        val d = disposer(m, ModeSchema.Vlan, 900f, 560f, true, emptySet(), emptyMap())
        val dedans = trace("192.0.2.30", "192.0.2.20", m, d) as Trace.Courbe
        assertEquals(d.pos["192.0.2.30"], dedans.a)
        val dehors = trace("198.51.100.3", "192.0.2.20", m, d) as Trace.Ligne
        assertTrue(dehors.points.contains(d.pos.getValue("router")))
        assertEquals(d.pos["198.51.100.3"], dehors.points.first())
        assertEquals(d.pos["192.0.2.20"], dehors.points.last())
        assertNull(trace("192.0.2.20", "absent", m, d))
        assertEquals(0.8f + 2.4f, epaisseur(3_000_000.0, 3_000_000.0), 0.001f)
    }

    @Test fun `une selection pale ce qui ne la concerne pas`() {
        val m = modele()
        assertTrue(implique("192.0.2.20", "net:Orange", "", m))
        assertTrue(implique("192.0.2.20", "net:Orange", "vlan:LAN", m))
        assertFalse(implique("198.51.100.3", "net:internet", "vlan:LAN", m))
        assertTrue(implique("198.51.100.3", "net:internet", "net:hub", m))
        assertTrue(implique("a", "b", "router", m))
        assertFalse(estPale("192.0.2.20", "", m))
        assertFalse(estPale("net:Orange", "192.0.2.20", m))
        assertTrue(estPale("net:internet", "192.0.2.20", m))
        assertFalse(estPale("192.0.2.30", "vlan:LAN", m))
    }

    // ── La recherche ───────────────────────────────────────────────────────────

    @Test fun `la recherche trouve par nom (le donne compris) ou par adresse, jamais OPNsense`() {
        val m = modele(mapOf("192.0.2.30" to "Imprimante"))
        val d = disposer(m, ModeSchema.Vlan, 900f, 560f, true, emptySet(), emptyMap())
        assertTrue(correspond(m, m.parId.getValue("192.0.2.30"), "impri"))
        assertTrue(correspond(m, m.parId.getValue("198.51.100.3"), "198.51"))
        assertFalse(correspond(m, m.parId.getValue("router"), "opn"))
        assertFalse(correspond(m, m.parId.getValue("192.0.2.20"), ""))
        assertEquals("192.0.2.30", premier(m, " IMPRI ", d))
        assertEquals("net:Orange", premier(m, "orange", d))
        assertNull(premier(m, "orange", disposer(m, ModeSchema.Vlan, 900f, 560f, false, emptySet(), emptyMap())))
        assertNull(premier(m, "rien de tel", d))
    }

    // ── La fiche ───────────────────────────────────────────────────────────────

    @Test fun `sans choix, OPNsense , le trafic par reseau, entre reseaux, le refuse, ce qui est a verifier`() {
        val m = modele()
        val f = fiche(m, "", m.schema.flux)
        assertEquals("OPNsense", f.titre)
        val parReseau = f.sections.first { it.titre == "par réseau · trafic vers les autres" }
        assertEquals(listOf("INVITES  192.0.2.129 · 0", "IOT  198.51.100.1 · 1", "LAN  192.0.2.1 · 2", "VPN · wg0 · 1", "internet"), parReseau.lignes.map { it.gauche })
        assertEquals("↑1,0 Mo ↓0 o", parReseau.lignes[1].droite)
        assertEquals("vlan:IOT", parReseau.lignes[1].va)
        assertEquals("IOT", parReseau.lignes[1].vlan)
        assertEquals("net:hub", parReseau.lignes.last().va)
        assertEquals("↑0 o ↓3,0 Mo", parReseau.lignes.last().droite)
        val entre = f.sections.first { it.titre == "entre réseaux" }
        assertEquals("LAN → internet · https", entre.lignes[0].gauche)
        assertEquals("3,0 Mo", entre.lignes[0].droite)
        assertEquals("prise → internet · dns · Objets sans internet", f.sections.first { it.titre == "refusé par le pare-feu (journal)" }.lignes.single().gauche)
        assertEquals(listOf("firewall log: refused", "1 appareil sans nom"), f.sections.first { it.titre == "à vérifier" }.alertes)
    }

    @Test fun `un reseau choisi , sa passerelle, ses appareils par trafic, ce qui sort, le refuse, ses regles`() {
        val m = modele()
        val f = fiche(m, "vlan:IOT", m.schema.flux)
        assertEquals("IOT", f.titre)
        assertEquals(listOf("passerelle 198.51.100.1 · 1 appareils"), f.sous)
        assertEquals("prise  198.51.100.3", f.sections.first { it.titre == "appareils" }.lignes.single().gauche)
        assertEquals("198.51.100.3", f.sections.first { it.titre == "appareils" }.lignes.single().va)
        assertEquals("prise → nas · mqtt", f.sections.first { it.titre == "vers les autres réseaux" }.lignes.single().gauche)
        assertEquals(1, f.sections.first { it.titre == "refusé par le pare-feu" }.lignes.size)
        assertEquals("bloque · Objets sans internet · IOT net → any", f.sections.first { it.titre == "règles" }.lignes.single().gauche)
    }

    @Test fun `un appareil choisi , son adresse, son reseau, son wi-fi, son VPN, ses connexions`() {
        val m = modele()
        val prise = fiche(m, "198.51.100.3", m.schema.flux)
        assertEquals("prise", prise.titre)
        assertEquals(listOf("198.51.100.3", "AA:BB:CC:00:00:03", "réseau IOT", "wi-fi Objets · -71 dBm"), prise.sous)
        assertEquals("→ nas · mqtt", prise.sections.first { it.titre == "connexions" }.lignes.single().gauche)
        assertEquals("192.0.2.20", prise.sections.first { it.titre == "connexions" }.lignes.single().va)
        val tel = fiche(m, "203.0.113.9", m.schema.flux)
        assertTrue(tel.sous.contains("connecté au VPN, hors de la maison"))
        assertTrue(tel.sous.contains("depuis 192.0.2.200 · Espagne · Movistar"))
        assertTrue(tel.sous.contains("reçu 2,0 Mo · envoyé 500 ko"))
        val orange = fiche(m, "net:Orange", m.schema.flux)
        assertEquals(listOf("France"), orange.sous)
        val seul = fiche(m, "192.0.2.30", m.schema.flux.filter { it.a != "192.0.2.30" })
        assertEquals("aucune à travers le routeur", seul.sections.first { it.titre == "connexions" }.vide)
    }

    @Test fun `internet choisi , ses operateurs par trafic , un choix disparu revient a OPNsense`() {
        val m = modele()
        val f = fiche(m, "net:hub", m.schema.flux)
        assertEquals("internet", f.titre)
        assertEquals(listOf("Orange", "internet"), f.sections.single().lignes.map { it.gauche })
        assertEquals("OPNsense", fiche(m, "disparu", m.schema.flux).titre)
    }

    @Test fun `le resume , appareils, reseaux, connexions`() {
        val m = modele()
        assertEquals("4 appareils · 4 réseaux · 42 connexions", resume(m, emptySet()))
        assertEquals("2 appareils · 3 réseaux · 42 connexions", resume(m, setOf("LAN")))
    }
}
