package work.igor.commun.homelab

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException
import java.time.ZoneId

class HomelabModelesTest {
    private val h = HomelabEssai.h
    @Test fun `la reponse complete est lue`() {
        assertEquals(listOf("fibre", "mobile", "tunnel"), h.schema!!.sorties.map { it.cle }); assertEquals(5, h.schema.reseaux.size)
        assertEquals(7, h.elements.size); assertEquals(3, h.conteneurs!!.size); assertEquals("c_000000000011", h.coupures["30"]!!.ref)
        assertEquals(EtatLab.ALERTE, h.element("h_calcul")!!.etat); assertEquals(2, h.element("h_exemple")!!.dormantes); assertEquals(52.0, h.temperature!!, 0.0)
        assertNull("jamais un zéro à la place", h.conteneur("c2")!!.memoireMo); assertNull(h.docker.single().volumes)
        assertTrue(h.dns!!.pausePossible); assertNull(h.dns.pauseJusqua); assertEquals(true, h.proxmox.single().sauvegarde!!.ok); assertEquals(1, h.schema.serveurs.size)
    }
    @Test fun `un coeur qui donne moins ne casse rien`() {
        val vide = Homelab.lis("{}")
        assertNull(vide.schema); assertNull(vide.conteneurs); assertNull(vide.dns); assertTrue(vide.elements.isEmpty())
        VueLab.entries.forEach { assertNull(VueBlocs.de(vide, it)) }
        val nuls = Homelab.lis("""{"schema":null,"tunnel":null,"proxmox":null,"dnsReglages":null,"conteneurs":null,"elements":[3,{"id":"x"},{"id":"a","nom":"A","type":"autre"},{"id":"b","nom":"B","type":"vm","etat":"mot neuf","cpu":"douze"}],"coupures":[{"zone":"1"}]}""")
        assertEquals(listOf("b"), nuls.elements.map { it.id }); assertEquals(EtatLab.INCONNU, nuls.elements[0].etat); assertNull(nuls.elements[0].cpu); assertTrue(nuls.coupures.isEmpty())
    }
    @Test fun `une sauvegarde se lit en millisecondes ou en date`() {
        assertEquals(1798513920000L, Homelab.lis("""{"proxmox":{"stockages":[],"sauvegarde":{"quand":"2026-12-29T03:12:00Z","ok":null}}}""").proxmox.single().sauvegarde!!.quand)
        assertTrue(Homelab.lis("""{"proxmox":[{"hote":"x","stockages":[],"sauvegarde":{"quand":null,"ok":null}}]}""").proxmox.isEmpty())
    }
    @Test fun `plusieurs serveurs, ou un seul comme avant`() {
        assertEquals(listOf("a", "b"), Homelab.lis("""{"schema":{"serveur":{"id":"a","nom":"A"},"serveurs":[{"id":"a","nom":"A"},{"id":"b","nom":"B"}]}}""").schema!!.serveurs.map { it.id })
        assertEquals(2, Homelab.lis("""{"proxmox":[{"hote":"a","stockages":[{"nom":"d","utilise":1,"total":2}],"sauvegarde":null},{"hote":"b","stockages":[],"sauvegarde":{"quand":1,"ok":false}}]}""").proxmox.size)
    }
    @Test fun `ce que le coeur ne sait pas rattacher se montre quand meme`() {
        val x = Homelab.lis("""{"proxmox":[{"hote":null,"stockages":[{"nom":"d","utilise":1,"total":2}],"sauvegarde":null}],"conteneurs":[{"id":"h_c","nom":"seul","hote":null,"pile":"applis","etat":"on","majDispo":false,"actions":[]}],"piles":[{"nom":"applis","hote":null,"actions":[{"ref":"c_1","nom":"Redémarrer","genre":"bouton","coupe":true}]}]}""")
        assertEquals(1, x.proxmox.size); assertEquals("Autres", DitsHomelab.conteneurs(x, DitsHomelab.Filtre.TOUS).single().first)
        val f = FicheLab.de(x, CibleLab.Pile("applis", ""))!!; assertEquals("Pile", f.sous); assertEquals("seul", f.sections[0].second.single().nom); assertEquals("Redémarrer", f.commandes.single().nom)
        assertTrue(Homelab.lis("""{"proxmox":[]}""").proxmox.isEmpty()); assertEquals("absente", ReglesLab.lis("""{"etat":"absente","zones":[],"cases":[]}""").etat)
    }
    @Test fun `un conteneur dit sa vraie raison, et n'en invente pas`() {
        fun c(r: String) = Homelab.lis("""{"conteneurs":[{"id":"h_c","nom":"seul","etat":"alerte","raison":$r,"majDispo":false,"actions":[]}]}""").conteneurs!!.single().let(DitsHomelab::etat)
        assertEquals(listOf("Mémoire épuisée", "En mauvaise santé", "Redémarre sans cesse", "À surveiller", "À surveiller"), listOf("\"memoire\"", "\"sante\"", "\"relances\"", "null", "\"autre\"").map(::c))
    }
    @Test fun `au-dela d'hier, la date se dit`() {
        val z = java.time.ZoneId.of("Europe/Paris"); fun t(s: String) = java.time.LocalDateTime.parse(s).atZone(z).toInstant().toEpochMilli()
        val m = t("2026-12-29T18:00")
        assertEquals(listOf("5 h 07", "hier 5 h 07", "le 27 décembre, 5 h 07"), listOf("29", "28", "27").map { DitsHomelab.heure(t("2026-12-${it}T05:07"), m, z) })
    }
    @Test fun `les regles gardent Internet en premier et ne devinent pas un mot inconnu`() {
        val r = ReglesLab.lis(HomelabEssai.REGLES)
        assertEquals(listOf("internet", "10", "30"), r.colonnes.map { it.first }); assertEquals("inconnu", r.la("10", "internet")!!.etat); assertEquals(212, r.la("30", "10")!!.refus)
    }
}

class ClientHomelabTest {
    private class Faux(val rend: (String, String) -> Answer) : Porte {
        val vus = mutableListOf<Triple<String, String, String?>>()
        override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { vus += Triple(method, path, body?.decodeToString()); return rend(method, path) }
    }
    @Test fun `un coeur d'avant ou ferme garde la page d'avant`() = runBlocking {
        for (s in listOf(404, 403)) assertNull(ClientHomelab(Faux { _, _ -> Answer(s, """{"error":"not found"}""") }).lis())
        assertNotNull(ClientHomelab(Faux { _, _ -> Answer(200, HomelabEssai.REPONSE) }).lis())
        val e = runCatching { ClientHomelab(Faux { _, _ -> Answer(503, "{}") }).lis() }.exceptionOrNull() as SiteException
        assertEquals("Home Assistant est hors ligne.", e.message)
    }
    @Test fun `la question vient du coeur et la meme commande repart avec le jeton`() = runBlocking {
        var n = 0
        val f = Faux { _, _ -> if (n++ == 0) Answer(409, """{"question":"Redémarrer « vm-exemple » ?","confirme":"jeton-1"}""") else Answer(200, """{"ok":true}""") }
        val c = ClientHomelab(f); val d = DemandeLab.action(HomelabEssai.h.element("h_exemple")!!.actions[0])
        val q = c.envoie(d) as ReponseLab.Question
        assertEquals("Redémarrer « vm-exemple » ?", q.question)
        assertEquals(ReponseLab.Faite(), c.envoie(d, q.jeton))
        assertEquals("""{"ref":"c_000000000001"}""", f.vus[0].third); assertEquals("""{"ref":"c_000000000001","confirme":"jeton-1"}""", f.vus[1].third)
        assertEquals("/site/app/homelab/action", f.vus[1].second)
    }
    @Test fun `un 409 sans question est un refus, jamais une question vide`() = runBlocking {
        for (b in listOf("""{"error":"corrections"}""", """{"question":"Sûr ?"}""", """{"question":"","confirme":"x"}""", "<html>")) assertTrue(b, ClientHomelab(Faux { _, _ -> Answer(409, b) }).envoie(DemandeLab.pause(5)) is ReponseLab.Refus)
    }
    @Test fun `une bascule dit son sens, un bouton non`() {
        val a = HomelabEssai.h.element("h_exemple")!!.actions
        assertEquals("\"off\"", DemandeLab.action(a[2], false).corps["sens"].toString()); assertNull(DemandeLab.action(a[0], true).corps["sens"])
    }
    @Test fun `le journal DNS encode la recherche`() = runBlocking {
        val f = Faux { _, _ -> Answer(200, """{"etat":"ok","requetes":[{"a":1,"client":"Télé","domaine":"pub.exemple.net","etat":"bloquee","regle":"r"}],"resume":null}""") }
        val d = ClientHomelab(f).dns(" pub & co ", true)
        assertEquals("/site/app/homelab/dns?q=pub%20%26%20co&bloquees=1", f.vus[0].second); assertTrue(d.requetes[0].bloquee); assertNull(d.total)
        ClientHomelab(f).dns(); assertEquals("/site/app/homelab/dns", f.vus[1].second)
    }
    @Test fun `deux refus 429 ne se confondent pas, un delai depasse n'est pas un echec`() = runBlocking {
        suspend fun dit(s: Int, corps: String, d: DemandeLab = DemandeLab.maj(listOf("c1"))) = (ClientHomelab(Faux { _, _ -> Answer(s, corps) }).envoie(d) as ReponseLab.Refus).dit
        assertEquals("Une mise à jour est déjà en cours.", dit(429, """{"error":"en_cours"}""")); assertEquals("Trop de demandes en une minute.", dit(429, """{"error":"too many requests"}"""))
        assertEquals("La mise à jour se poursuit peut-être, à vérifier dans Conteneurs.", dit(504, "")); assertEquals("Home Assistant est hors ligne.", dit(504, "", DemandeLab.pause(5)))
    }
    @Test fun `les instantanes non verifies se lisent, et peuvent manquer`() = runBlocking {
        val r = ClientHomelab(Faux { _, _ -> Answer(200, """{"ok":true,"faites":1,"instantanes":[],"nonVerifies":["vm-exemple"],"refusees":[]}""") }).envoie(DemandeLab.maj(listOf("c1")))
        assertEquals(ReponseLab.Faite(lancees = 1, nonVerifies = listOf("vm-exemple")), r)
    }
    @Test fun `la mise a jour dit ses instantanes`() = runBlocking {
        val f = Faux { _, _ -> Answer(200, """{"ok":true,"faites":2,"instantanes":["vm-exemple"],"refusees":["appli-deux"]}""") }
        assertEquals(ReponseLab.Faite(listOf("vm-exemple"), listOf("appli-deux"), 2), ClientHomelab(f).envoie(DemandeLab.maj(listOf("c1", "c2")), "j")); assertEquals("""{"ids":["c1","c2"],"confirme":"j"}""", f.vus[0].third)
    }
}

class BlocsReseauTest {
    private val h = HomelabEssai.h
    private val e = VueBlocs.de(h, VueLab.ECHANGES)!!
    private fun seChevauchent(a: BlocLab, b: BlocLab) = kotlin.math.abs(a.x - b.x) < (a.large + b.large) / 2 && kotlin.math.abs(a.y - b.y) < (a.profond + b.profond) / 2
    private fun saine(v: VueBlocs) {
        for (i in v.blocs.indices) for (j in 0 until i) assertFalse("${v.blocs[i].id} sur ${v.blocs[j].id}", seChevauchent(v.blocs[i], v.blocs[j]))
        v.blocs.forEach { assertTrue(it.id, it.x - it.large / 2 >= 0 && it.x + it.large / 2 <= v.large && it.y - it.profond / 2 >= 0 && it.y + it.profond / 2 <= v.profond) }
        assertEquals(v.blocs.size, v.blocs.map { it.id }.toSet().size)
        assertTrue(v.volumes().all { it.isFinite() })
    }
    private fun avec(n: Int) = h.copy(schema = h.schema!!.copy(reseaux = (1..n).map { ReseauLab("$it", "Réseau numéro $it", it % 3, DebitLab(it * 1.0, 0.0)) }, equipements = (1..minOf(n, 6)).map { Triple("e$it", "Équipement $it", EtatLab.MARCHE) }))

    @Test fun `la vue Echanges est celle du croquis`() {
        saine(e)
        val fibre = e.bloc("s:fibre")!!; assertEquals(215f, fibre.x, .1f); assertEquals("42 Mbit/s", fibre.sous); assertEquals("45,8 Mbit/s, 312 refus", e.bloc("opn")!!.sous)
        assertTrue("la 4G dort", e.bloc("s:mobile")!!.eteint); assertEquals("En secours", e.bloc("s:mobile")!!.sous); assertEquals("3,8 Mbit/s", e.bloc("s:tunnel")!!.sous)
        assertTrue(e.bloc("z:50")!!.eteint); assertEquals("Aucun", e.bloc("z:50")!!.sous); assertEquals("0,4 Mbit/s", e.bloc("z:30")!!.sous)
        assertEquals("les cinq réseaux tiennent sur une rangée", 1, e.blocs.filter { it.id.startsWith("z:") }.map { it.y }.toSet().size)
    }
    @Test fun `l'epaisseur et les paquets disent le debit`() {
        fun c(id: String) = e.cables.first { it.bloc == id }
        assertTrue(c("s:fibre").demi > c("z:20").demi); assertTrue(c("z:20").demi > c("z:50").demi); assertEquals(0, c("z:50").paquets); assertEquals(5, c("s:fibre").paquets)
        assertTrue("une grosse copie reste bornée", VueBlocs.demi(5000.0) <= 17f)
        assertEquals("la vidéo envoie : elle part du réseau", e.bloc("z:40")!!.x, c("z:40").points.first().first, 0f)
    }
    @Test fun `d'un a douze reseaux, aucun bloc n'en couvre un autre`() { for (n in 0..12) for (v in listOf(VueLab.ECHANGES, VueLab.EQUIPEMENTS)) saine(VueBlocs.de(avec(n), v)!!) }
    @Test fun `aucun cable ne passe sous un reseau qui n'est pas le sien`() {
        for (n in 1..12) { val v = VueBlocs.de(avec(n), VueLab.ECHANGES)!!
            v.cables.filter { it.bloc.startsWith("z:") }.forEach { c -> for (i in 0..200) { val (x, y, _) = c.a(c.long * i / 200); v.blocs.filter { it.id.startsWith("z:") && it.id != c.bloc }.forEach { b -> assertFalse("$n : ${c.bloc} sous ${b.id}", kotlin.math.abs(x - b.x) < b.large / 2 && kotlin.math.abs(y - b.y) < b.profond / 2) } } } }
    }
    @Test fun `choisir un reseau eclaire son chemin jusqu'a Internet et assombrit le reste`() {
        assertFalse(e.loin("z:30", "z:30")); assertFalse(e.loin("s:fibre", "z:30")); assertTrue(e.loin("z:20", "z:30")); assertTrue(e.loin("s:tunnel", "z:30")); assertFalse(e.loin("z:20", null)); assertFalse("un bloc parti n'assombrit rien", e.loin("z:20", "z:99"))
        assertTrue(e.dessus(e.bloc("z:30")!!, "z:30") > e.dessus(e.bloc("z:30")!!, null))
        assertTrue("seuls les paquets du chemin circulent", e.paquets(1200, "z:30").size < e.paquets(1200).size)
    }
    @Test fun `les paquets avancent et restent sur le socle`() {
        val a = e.paquets(1000); val b = e.paquets(1100)
        assertTrue(a.isNotEmpty()); assertFalse(a.contentEquals(b)); for (i in a.indices step 10) assertTrue(a[i] in 0f..e.large && a[i + 1] in 0f..e.profond)
        assertTrue(VueBlocs.de(h, VueLab.SERVEUR)!!.paquets(5).isEmpty())
    }
    @Test fun `la vue Serveur range les machines, celle a voir d'abord et l'arretee a la fin`() {
        val s = VueBlocs.de(h, VueLab.SERVEUR)!!; saine(s)
        assertEquals(listOf("h_calcul", "h_exemple", "h_atelier"), s.blocs.map { it.id }); assertEquals(86, s.blocs[0].pourcent); assertEquals("3 conteneurs", s.blocs[1].sous); assertEquals("Arrêtée", s.blocs[2].sous); assertNull(s.blocs[2].pourcent)
    }
    @Test fun `un, deux, quatre ou six serveurs et trente machines, aucune cachee`() {
        for (n in listOf(1, 2, 4, 6)) {
            val x = HomelabEssai.avecServeurs(n, 30); val q = VueBlocs.de(x, VueLab.EQUIPEMENTS)!!; saine(q)
            assertEquals(n, q.blocs.count { it.id.startsWith("h_s") }); assertEquals(n, DitsHomelab.serveurs(x).size)
            val tous = DitsHomelab.serveurs(x).flatMap { (id, _) -> VueBlocs.de(x, VueLab.SERVEUR, id)!!.also(::saine).blocs }
            assertEquals(30, tous.map { it.id }.toSet().size)
            VueBlocs.de(x.copy(schema = x.schema!!.copy(equipements = (1..6).map { Triple("e$it", "Équipement $it", EtatLab.MARCHE) })), VueLab.EQUIPEMENTS)!!.also(::saine)
        }
        assertTrue("le socle s'allonge", VueBlocs.de(HomelabEssai.avecServeurs(1, 30), VueLab.SERVEUR, "h_s1")!!.profond > VueBlocs.de(h, VueLab.SERVEUR)!!.profond * 3)
    }
    @Test fun `une machine sans serveur connu se trouve sous Autres`() {
        val x = h.copy(elements = h.elements + ElementLab("h_seule", "vm-seule", TypeLab.VM, EtatLab.MARCHE))
        assertEquals(listOf("serveur-1", "Autres"), DitsHomelab.serveurs(x).map { it.second }); assertEquals(listOf("h_seule"), VueBlocs.de(x, VueLab.SERVEUR, DitsHomelab.AUTRES)!!.blocs.map { it.id })
    }
    @Test fun `la vue Equipements dit ce qui est a voir`() {
        val q = VueBlocs.de(h, VueLab.EQUIPEMENTS)!!; saine(q)
        assertEquals("3 machines, 1 à voir", q.bloc("h_serveur")!!.sous); assertTrue(q.bloc("h_serveur")!!.alerte); assertEquals("11 appareils", q.bloc("wifi")!!.sous); assertTrue("un appareil nouveau", q.bloc("z:30")!!.alerte); assertEquals("Aucun appareil", q.bloc("z:50")!!.sous)
    }
}

class DitsHomelabTest {
    private val h = HomelabEssai.h
    @Test fun `les nombres`() {
        assertEquals("0,4 Mbit/s", DitsHomelab.debit(.44)); assertEquals("8 Mbit/s", DitsHomelab.debit(8.0)); assertEquals("45,8 Mbit/s", DitsHomelab.debit(45.8)); assertEquals("913 Mbit/s", DitsHomelab.debit(912.6)); assertEquals("12 Go", DitsHomelab.octets(12.4e9)); assertEquals("1,2 To", DitsHomelab.octets(1.21e12)); assertEquals("4\u202f410", DitsHomelab.entier(4410)); assertEquals("412", DitsHomelab.entier(412))
    }
    @Test fun `la fiche d'un reseau`() {
        val f = FicheLab.de(h, CibleLab.Zone("30"))!!
        assertEquals("VLAN 30, 2 appareils", f.sous); assertEquals("Appareil inconnu" to "Nouveau", f.sections[0].second[0].let { it.nom to it.valeur })
        assertEquals(listOf("Enregistrer l'appareil", "Couper Internet"), f.commandes.map { it.nom }); assertEquals("\"on\"", f.commandes[1].demande.corps["sens"].toString())
        assertTrue("sans interrupteur, pas de commande", FicheLab.de(h, CibleLab.Zone("20"))!!.commandes.isEmpty())
        val coupee = h.copy(coupures = mapOf("30" to h.coupures["30"]!!.copy(actif = true)))
        assertEquals("Rétablir Internet", FicheLab.de(coupee, CibleLab.Zone("30"))!!.commandes[1].nom); assertEquals("\"off\"", FicheLab.de(coupee, CibleLab.Zone("30"))!!.commandes[1].demande.corps["sens"].toString())
    }
    @Test fun `A voir propose d'enregistrer tout ce qui est neuf, machine et conteneur compris`() {
        val l = DitsHomelab.aVoir(h); assertEquals(listOf(null, "Mettre à jour", "Enregistrer"), l.map { it.commande?.nom }); assertEquals(CibleLab.Element("h_calcul"), l[0].cible); assertEquals(CibleLab.Element("a_neuf"), l[2].cible)
        val x = h.copy(aVoir = listOf(AVoirLab("Machine ajoutée", "vm-atelier", id = "h_atelier", genre = "machine", ids = listOf("h_atelier"))), nouveaux = listOf("h_atelier", "c3"))
        assertEquals(listOf("[\"h_atelier\"]", "[\"c3\"]"), DitsHomelab.aVoir(x).map { it.commande!!.demande.corps["ids"].toString() }); assertEquals("appli-trois", DitsHomelab.aVoir(x)[1].detail)
        assertEquals("Enregistrer", FicheLab.de(x, CibleLab.Element("h_atelier"))!!.commandes[0].nom); assertEquals("Enregistrer", FicheLab.de(x, CibleLab.Conteneur("c3"))!!.commandes[0].nom)
        assertTrue("une alerte n'est pas un ajout", DitsHomelab.aVoir(h)[0].commande == null)
    }
    @Test fun `la fiche d'une machine et d'un conteneur`() {
        val f = FicheLab.de(h, CibleLab.Element("h_exemple"))!!
        assertEquals(listOf("Redémarrer", "Éteindre", "Activer 2 commandes"), f.commandes.map { it.nom }); assertEquals(1, f.bascules.size); assertEquals(listOf("Processeur", "Mémoire"), f.jauges.map { it.first }); assertEquals(3, f.sections[0].second.size)
        assertTrue("arrêtée : pas de jauge à zéro", FicheLab.de(h, CibleLab.Element("h_atelier"))!!.jauges.isEmpty())
        val c = FicheLab.de(h, CibleLab.Conteneur("c2"))!!
        assertEquals("À surveiller, vm-exemple", c.sous); assertEquals(listOf("Mettre à jour"), c.commandes.map { it.nom }); assertTrue(c.lignes.none { it.nom == "Mémoire" })
        assertNull("partie entre-temps", FicheLab.de(h, CibleLab.Element("parti")))
    }
    @Test fun `la fiche du tunnel n'offre la relance que si elle existe et n'est pas en cours`() {
        assertEquals("Relancer le tunnel", FicheLab.de(h, CibleLab.Sortie("tunnel"))!!.commandes.single().nom)
        assertTrue(FicheLab.de(h.copy(tunnel = null), CibleLab.Sortie("tunnel"))!!.commandes.isEmpty()); assertTrue(FicheLab.de(h.copy(tunnel = h.tunnel!!.copy(encours = true)), CibleLab.Sortie("tunnel"))!!.commandes.isEmpty()); assertTrue(FicheLab.de(h, CibleLab.Sortie("fibre"))!!.commandes.isEmpty())
    }
    @Test fun `chaque bloc touche ouvre une fiche`() { VueLab.entries.forEach { v -> VueBlocs.de(h, v)!!.blocs.forEach { b -> assertNotNull(b.id, FicheLab.de(h, CibleLab.duBloc(b.id))); assertEquals(b.id, CibleLab.duBloc(b.id).bloc) } } }
    @Test fun `les conteneurs se filtrent et se comptent`() {
        assertEquals("2 en marche sur 3", DitsHomelab.compteConteneurs(h)); assertEquals(listOf("vm-exemple"), DitsHomelab.conteneurs(h, DitsHomelab.Filtre.TOUS).map { it.first })
        assertEquals(listOf("appli-deux", "appli-une"), DitsHomelab.conteneurs(h, DitsHomelab.Filtre.MAJ)[0].second.map { it.nom }); assertEquals(listOf("appli-deux"), DitsHomelab.conteneurs(h, DitsHomelab.Filtre.SURVEILLER)[0].second.map { it.nom })
    }
    @Test fun `la recherche ignore les accents et trouve par adresse`() {
        assertEquals(CibleLab.Zone("40"), DitsHomelab.cherche(h, "video")[0].cible); assertEquals(CibleLab.Element("h_exemple"), DitsHomelab.cherche(h, "192.0.2.20").single().cible); assertTrue(DitsHomelab.cherche(h, " ").isEmpty())
    }
    @Test fun `la frise se lit a rebours`() {
        val fin = 1798570000000L; val t = TraficLab.lis("""{"etat":"ok","points":[${(0..288).joinToString(",") { """{"t":${fin - (288 - it) * 300_000L},"recu":$it,"envoye":1}""" }}]}""")
        assertTrue(t.ok); assertEquals(288, DitsHomelab.point(t, 1f)); assertEquals(144, DitsHomelab.point(t, .5f)); val r = DitsHomelab.reperes(t, ZoneId.of("UTC")); assertEquals(5, r.size); assertTrue(r[0], r[0].startsWith("hier ")); assertEquals("maintenant", r[4])
        assertFalse(TraficLab.lis("""{"etat":"absent","points":[]}""").ok)
    }
}
