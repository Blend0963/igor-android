package work.igor.telephone.page205.homelab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import app.cash.paparazzi.Paparazzi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.homelab.ActionLab
import work.igor.commun.homelab.CibleLab
import work.igor.commun.homelab.ClientHomelab
import work.igor.commun.homelab.CompteDns
import work.igor.commun.homelab.DemandeLab
import work.igor.commun.homelab.DnsLab
import work.igor.commun.homelab.ElementLab
import work.igor.commun.homelab.EtatLab
import work.igor.commun.homelab.Homelab
import work.igor.commun.homelab.PointTrafic
import work.igor.commun.homelab.RefusLab
import work.igor.commun.homelab.RegleAutomatique
import work.igor.commun.homelab.ReglesLab
import work.igor.commun.homelab.ReponseLab
import work.igor.commun.homelab.RequeteDns
import work.igor.commun.homelab.ReseauDetail
import work.igor.commun.homelab.ServeurLab
import work.igor.commun.homelab.TraficLab
import work.igor.commun.homelab.TypeLab
import work.igor.commun.homelab.VueLab
import work.igor.telephone.Pliant
import work.igor.telephone.page205.EcranEssai
import work.igor.telephone.page205.SuiteEssai
import java.io.File
import kotlin.math.sin

/** Un homelab INVENTÉ : aucun nom ni adresse de la vraie maison (les adresses sont celles des exemples, 192.0.2.x). */
internal object LabEssai {
    private fun action(n: Int, nom: String, genre: String = "bouton", actif: Boolean? = null, coupe: Boolean = false) = """{"ref":"c_${"%012d".format(n)}","nom":"$nom","genre":"$genre","actif":$actif,"coupe":$coupe}"""
    private val vms = listOf("vm-web" to 41, "vm-fichiers" to 22, "vm-media" to 34, "vm-mesures" to 12, "vm-essais" to 5, "vm-sauvegarde" to 0)
    private val conteneurs = listOf("appli-web" to "h_web", "appli-notes" to "h_web", "base-notes" to "h_web", "bibliotheque" to "h_media", "lecteur" to "h_media", "mesures" to "h_mesures")
    private val zones = listOf(Triple("10", "Serveur", 6), Triple("20", "Postes", 4), Triple("30", "Objets", 21), Triple("40", "Vidéo", 2), Triple("50", "Invités", 0))
    private val REPONSE = """{"schema":{"internet":{"fibre":{"nom":"Internet","etat":"on","active":true,"debit":{"recu":36,"envoye":9.4},"delai":8,"perte":0},"mobile":{"nom":"4G","etat":"on","active":false,"debit":{"recu":0,"envoye":0}},"tunnel":{"nom":"Tunnel VPN","etat":"on","active":false,"debit":{"recu":0.4,"envoye":3.4}}},
      "routeur":{"nom":"OPNsense","debit":{"recu":36.4,"envoye":9.4},"refus":312,"cpu":18,"memoire":38},"equipements":[{"id":"r_commut","nom":"Commutateur","etat":"on"}],"wifi":{"n":24},
      "serveur":{"id":"h_un","nom":"serveur-1","etat":"on","cpu":34,"machines":7,"aVoir":1},"serveurs":[{"id":"h_un","nom":"serveur-1","etat":"on","cpu":34,"machines":7,"aVoir":1}],
      "reseaux":[${zones.mapIndexed { i, (id, n, k) -> """{"id":"$id","nom":"$n","appareils":$k,"debit":{"recu":${listOf(25, 6, 0.1, 0.2, 0)[i]},"envoye":${listOf(6, 0.2, 0.3, 8, 0)[i]}}}""" }.joinToString()}],
      "echanges":[{"de":"vm-web","vers":"Internet","sous":"Serveur","internet":true,"debit":24},{"de":"Caméra d'entrée","vers":"vm-media","sous":"Vidéo","internet":false,"debit":8.1},{"de":"Poste un","vers":"Internet","sous":"Postes","internet":true,"debit":6}]},
      "sources":{"reseau":"ok","proxmox":"ok","docker":"ok"},"resume":{"serveur":{"id":"h_un","cpu":34,"temperature":52},"bloques":312},
      "aVoir":[{"id":"h_calcul","titre":"vm-calcul travaille beaucoup","detail":"Processeur","valeur":"86 %","genre":"machine"},{"titre":"2 conteneurs à mettre à jour","detail":"appli-web, lecteur","genre":"maj","ids":["c0","c4"]},{"id":"h_essais","titre":"Machine ajoutée","detail":"vm-essais, Serveur","genre":"machine","ids":["h_essais"]}],
      "zones":[${zones.joinToString { (id, n, _) -> """{"id":"$id","nom":"$n","numero":"$id","passerelle":"192.0.2.${id}"}""" }}],
      "elements":[{"id":"h_un","nom":"serveur-1","type":"hote","zone":"10","etat":"on","cpu":34,"memoire":61,"infos":[],"actions":[${action(1, "Redémarrer", coupe = true)}]},{"id":"h_calcul","nom":"vm-calcul","type":"vm","zone":"10","hote":"h_un","etat":"alerte","cpu":86,"memoire":70,"infos":[],"actions":[${action(2, "Redémarrer", coupe = true)}]},
        ${vms.joinToString { (n, c) -> """{"id":"h_${n.drop(3)}","nom":"$n","type":"vm","zone":"10","hote":"h_un","etat":"${if (c == 0) "off" else "on"}","cpu":$c,"memoire":${if (c == 0) "null" else 40 + c / 2},"adresse":"192.0.2.${20 + c}","infos":[{"nom":"Disque","valeur":"41 %"}],"actions":[${if (c == 0) action(3, "Démarrer") else action(4, "Redémarrer", coupe = true) + "," + action(5, "Arrêter", coupe = true)}]}""" }},
        {"id":"r_commut","nom":"Commutateur","type":"reseau","zone":"10","etat":"on","infos":[],"actions":[]},{"id":"a_lampe","nom":"Lampe un","type":"appareil","zone":"30","etat":"on","infos":[],"actions":[]},{"id":"a_prise","nom":"Prise du salon","type":"appareil","zone":"30","etat":"on","infos":[],"actions":[]}],
      "parefeu":[{"ref":"c_00000000000b","nom":"DNS","groupe":"Services","actif":true},{"ref":"c_00000000000c","nom":"Objets vers Internet","groupe":"Règles","actif":false}],
      "conteneurs":[${conteneurs.mapIndexed { i, (n, hote) -> """{"id":"c$i","nom":"$n","hote":"$hote","pile":${if (i < 3) "\"applis\"" else "null"},"etat":"${if (i == 5) "alerte" else "on"}","cpu":${1.5 + i},"memoireMo":${120 * (i + 1)},"raison":${if (i == 5) "\"relances\"" else null},"redemarrages":${if (i == 5) 7 else 0},"image":"exemple/$n:1.$i","majDispo":${i == 0 || i == 4},"actions":[${action(20 + i, "Redémarrer", coupe = true)}]}""" }.joinToString()}],
      "piles":[{"nom":"applis","hote":"h_web","actions":[${action(30, "Redémarrer", coupe = true)}]}],
      "docker":[{"hote":"h_web","imagesOctets":12400000000,"volumesOctets":3100000000,"nettoyer":${action(6, "Nettoyer", coupe = true)}}],
      "proxmox":[{"hote":"h_un","stockages":[{"nom":"disque-1","utilise":412000000000,"total":1000000000000},{"nom":"sauvegardes","utilise":3700000000000,"total":4000000000000}],"sauvegarde":{"quand":1796270400000,"ok":true}}],
      "dnsReglages":{"protection":${action(7, "Protection", "bascule", true)},"reglages":[${action(8, "Navigation sûre", "bascule", true)},${action(9, "Contrôle parental", "bascule", false)}],"pause":{"possible":true,"jusqua":null}},
      "coupures":[{"zone":"30","action":${action(10, "Couper Internet", "bascule", false, true)}}],"nouveaux":["h_essais"]}"""
    val h get() = Homelab.lis(REPONSE)
    const val T = 1796302800000L
    val trafic = TraficLab((0..287).map { i -> val x = i / 288.0; PointTrafic(T - (287 - i) * 300_000L, 20 + 9 * sin(x * 11) + 8 * sin(x * 47) * sin(x * 5) + (if (i % 41 < 4) 45 else 0) + 6, 3 + 2 * sin(x * 23)) }, true)
    private val tous = zones.map { it.first to it.second }
    val regles: ReglesLab = ReglesLab.lis("""{"etat":"ok","zones":[${tous.joinToString { """{"id":"${it.first}","nom":"${it.second}"}""" }}],"cases":[${(tous.flatMap { (d, _) -> (tous.map { it.first } + "internet").filter { it != d }.map { v -> val k = (d.toInt() + v.hashCode()) % 4; """{"de":"$d","vers":"$v","etat":"${if (v == "internet") (if (d == "30") "bloque" else "tout") else listOf("bloque", "tout", "partie", "bloque")[Math.floorMod(k, 4)]}","detail":["Port 443 vers vm-web"],"refus":${if (d == "30" && v == "10") 212 else 0}}""" } }).joinToString()}]}""")
    val reseau = ReseauDetail("ok", listOf(RefusLab("Prise du salon", "Internet", 212, listOf("443", "8883"))), listOf(RegleAutomatique("Postes vers vidéo", "pass", "Postes", "Vidéo", "443", true)))
    val dns = DnsLab("ok", listOf("exemple.org" to "ok", "pub.exemple.net" to "bloquee", "mesure-d-audience.tres-long-domaine.exemple.net" to "bloquee", "exemple.com" to "ok").mapIndexed { i, (d, e) -> RequeteDns(T - i * 60_000L, "Poste ${i + 1}", d, e, "") }, 48210, 9120, T - 86_400_000, listOf(CompteDns("Poste un", 18200, 2100), CompteDns("Prise du salon", 9100, 6400)), listOf(CompteDns("pub.exemple.net", 5200, 5200)))

    /** [n] serveurs et trente machines. */
    fun serveurs(n: Int): Homelab { val h = h; val s = (1..n).map { ServeurLab("h_s$it", "serveur-$it", EtatLab.MARCHE, 20, 30 / n, 0) }
        return h.copy(schema = h.schema!!.copy(serveurs = s), elements = s.map { ElementLab(it.id, it.nom, TypeLab.HOTE, it.etat) } + (0 until 30).map { ElementLab("h_m$it", "vm-numero-${it + 1}", TypeLab.VM, EtatLab.MARCHE, hote = "h_s${it % n + 1}", cpu = 1.0 + it) }) }

    fun etat(source: SourceHomelab = MUETTE, fait: EtatHomelab.() -> Unit = {}) = EtatHomelab(source, CoroutineScope(Dispatchers.Unconfined)).also { it.h = h; it.trafic = trafic; it.regles = regles; it.reseau = reseau; it.dns = dns; it.resumeDns = dns; it.fait() }
    /** Ne répond jamais : une capture garde ce qu'on lui a donné. */
    val MUETTE = object : SourceHomelab { override suspend fun <T> appel(delaiMs: Int, bloc: suspend (ClientHomelab) -> T): Result<T> = kotlinx.coroutines.awaitCancellation() }
    val PORTE_FERMEE = object : SourceHomelab { override suspend fun <T> appel(delaiMs: Int, bloc: suspend (ClientHomelab) -> T): Result<T> = Result.failure(SiteException(0, "")) }
    @Composable fun Vue(fait: EtatHomelab.() -> Unit = {}) { val e = remember { etat(fait = fait) }; CompositionLocalProvider(LocalHomelab provides e) { SuiteEssai.Vue("machines") } }
    /** La page et sa fiche : une capture ne montre que la première image, la fiche y est donc posée à la main. */
    @Composable fun Fiche(fait: EtatHomelab.() -> Unit) { val e = remember { etat(fait = fait) }; CompositionLocalProvider(LocalHomelab provides e) { SuiteEssai.Vue("machines"); FicheHomelab(e) } }
}

private val COUCHE = Pliant.EXTERIEUR.copy(screenWidth = 2364, screenHeight = 1000, orientation = com.android.resources.ScreenOrientation.LANDSCAPE)
private val LONG = Pliant.EXTERIEUR.copy(screenHeight = 5200)

class HomelabShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.EXTERIEUR))
    @Test fun echanges() = paparazzi.snapshot { LabEssai.Vue() }
    @Test fun equipements() = paparazzi.snapshot { LabEssai.Vue { vue = VueLab.EQUIPEMENTS } }
    @Test fun serveur() = paparazzi.snapshot { LabEssai.Vue { vue = VueLab.SERVEUR } }
    @Test fun ficheMachine() = paparazzi.snapshot { LabEssai.Fiche { vue = VueLab.SERVEUR; cible = CibleLab.Element("h_web") } }
    @Test fun ficheReseau() = paparazzi.snapshot { LabEssai.Fiche { cible = CibleLab.Zone("30") } }
    @Test fun confirmation() = paparazzi.snapshot { LabEssai.Fiche { question = DemandeLab.activer("h_web") to ReponseLab.Question("Redémarrer vm-web ? Ses 3 conteneurs s'arrêtent pendant ce temps.", "x") } }
    @Test fun resultat() = paparazzi.snapshot { LabEssai.Fiche { message = "2 mises à jour lancées. Instantané demandé, non vérifié : vm-web. Mise à jour refusée : lecteur" to true } }
    @Test fun recherche() = paparazzi.snapshot { LabEssai.Vue { q = "web" } }
    @Test fun deuxServeurs() = paparazzi.snapshot { LabEssai.Vue { h = LabEssai.serveurs(2); vue = VueLab.EQUIPEMENTS } }
    @Test fun quatreServeurs() = paparazzi.snapshot { LabEssai.Vue { h = LabEssai.serveurs(4); vue = VueLab.SERVEUR; serveur = "h_s2" } }
}

class HomelabLongShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = LONG)
    @Test fun reseau() = paparazzi.snapshot { LabEssai.Vue() }
    @Test fun machines() = paparazzi.snapshot { LabEssai.Vue { onglet = OngletLab.MACHINES } }
    @Test fun conteneurs() = paparazzi.snapshot { LabEssai.Vue { onglet = OngletLab.CONTENEURS } }
    @Test fun dns() = paparazzi.snapshot { LabEssai.Vue { onglet = OngletLab.DNS } }
    @Test fun regles() = paparazzi.snapshot { LabEssai.Vue { onglet = OngletLab.REGLES } }
    @Test fun trenteMachines() = paparazzi.snapshot { LabEssai.Vue { h = LabEssai.serveurs(1); vue = VueLab.SERVEUR } }
    /** Sans carte graphique : les mêmes blocs, en liste. */
    @Test fun sansCarteGraphique() = paparazzi.snapshot { val e = remember { LabEssai.etat() }; CompositionLocalProvider(LocalHomelab provides e, androidx.compose.ui.platform.LocalInspectionMode provides true) { EcranEssai.Vue("machines", SuiteEssai.env, board = SuiteEssai.board) } }
}

/** Un écran bas : beaucoup de commandes, et une longue question. */
class HomelabCoucheShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = COUCHE)
    @Test fun ficheCouchee() = paparazzi.snapshot { LabEssai.Fiche { h = LabEssai.h.let { h -> h.copy(elements = h.elements.map { e -> if (e.id == "h_web") e.copy(actions = (1..14).map { ActionLab("c_$it", "Commande numéro $it", false) }) else e }) }; cible = CibleLab.Element("h_web") } }
    @Test fun questionCouchee() = paparazzi.snapshot { LabEssai.Fiche { question = DemandeLab.pause(5) to ReponseLab.Question("Mettre à jour les conteneurs suivants ? " + (1..24).joinToString(", ") { "conteneur-exemple-$it" }, "x") } }
}

class HomelabDeplieShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.DEPLIE))
    @Test fun echangesDeplie() = paparazzi.snapshot { LabEssai.Vue() }
    @Test fun ficheDeplie() = paparazzi.snapshot { LabEssai.Fiche { vue = VueLab.SERVEUR; cible = CibleLab.Element("h_calcul") } }
    @Test fun trenteDeplie() = paparazzi.snapshot { LabEssai.Vue { h = LabEssai.serveurs(1); vue = VueLab.SERVEUR } }
    @Test fun reglesDeplie() = paparazzi.snapshot { LabEssai.Vue { onglet = OngletLab.REGLES } }
    @Test fun conteneursDeplie() = paparazzi.snapshot { LabEssai.Vue { onglet = OngletLab.CONTENEURS } }
}

class HomelabEtatTest {
    /** Un cœur inventé : il répond [reponses], dans l'ordre, et retient ce qu'il a reçu. */
    private class Coeur(vararg r: Pair<Int, String>) : SourceHomelab {
        val reponses = r.toMutableList(); val recus = mutableListOf<Pair<String, String?>>()
        override suspend fun <T> appel(delaiMs: Int, bloc: suspend (ClientHomelab) -> T): Result<T> = runCatching { bloc(ClientHomelab(Porte { _, chemin, corps -> recus += chemin to corps?.decodeToString(); val (s, t) = reponses.removeAt(0); work.igor.commun.Answer(s, t) })) }
    }
    private var temps = 0L
    private fun etat(c: SourceHomelab) = EtatHomelab(c, CoroutineScope(Dispatchers.Unconfined)) { temps }

    @Test fun `ce qui coupe attend la confirmation, et repart avec le jeton du coeur`() {
        val c = Coeur(409 to """{"question":"Redémarrer vm-web ?","confirme":"jeton-1"}""", 409 to """{"question":"Toujours redémarrer vm-web ?","confirme":"jeton-2"}""", 200 to """{"ok":true}"""); val e = etat(c)
        val d = DemandeLab.action(LabEssai.h.element("h_web")!!.actions[0]); e.envoie(d)
        assertEquals("Redémarrer vm-web ?", e.question!!.second.question); assertEquals(1, c.recus.size); assertFalse("jeton" in c.recus[0].second!!)
        temps += 1000; e.confirme(); assertTrue("jeton-1" in c.recus[1].second!!); assertEquals("Toujours redémarrer vm-web ?", e.question!!.second.question)
        temps += 200; e.confirme(); assertEquals("un double appui ne confirme pas la nouvelle question", 2, c.recus.size)
        temps += 1000; e.confirme(); assertTrue("jeton-2" in c.recus[2].second!!); assertNull(e.question); assertNull(e.enCours); assertEquals("Redémarrer : commande envoyée" to false, e.message)
    }
    @Test fun `annuler n'envoie aucune commande`() { val c = Coeur(409 to """{"question":"Couper ?","confirme":"j"}"""); val e = etat(c); e.envoie(DemandeLab.pause(5)); e.question = null; e.confirme(); assertEquals(1, c.recus.size) }
    @Test fun `un coeur d'avant laisse la page Machines`() = runBlocking { val e = etat(Coeur(404 to "")); e.lis(); assertTrue(e.ancien); assertNull(e.h) }
    @Test fun `hors ligne, ce qui etait lu reste, avec le mot`() = runBlocking { val e = LabEssai.etat(LabEssai.PORTE_FERMEE); e.lis(); assertNotNull(e.h); assertFalse(e.ancien); assertEquals("Igor est hors ligne.", e.souci) }
    @Test fun `une mise a jour est dite lancee, jamais terminee, et une seule a la fois`() {
        val e = etat(Coeur(200 to """{"ok":true,"faites":2,"instantanes":["vm-web"],"nonVerifies":["vm-media"],"refusees":["lecteur","appli-web"]}""", 429 to """{"error":"en_cours"}""")); e.envoie(DemandeLab.maj(listOf("c0")))
        assertEquals("2 mises à jour lancées. Instantané créé : vm-web. Instantané demandé, non vérifié : vm-media. Mise à jour refusée : lecteur, appli-web" to true, e.message); e.envoie(DemandeLab.maj(listOf("c0"))); assertEquals("Une mise à jour est déjà en cours.", e.message!!.first)
    }
    @Test fun `la question se ferme des la confirmation, la commande est en cours`() {
        val attente = kotlinx.coroutines.CompletableDeferred<Unit>(); var n = 0
        val c = object : SourceHomelab { override suspend fun <T> appel(delaiMs: Int, bloc: suspend (ClientHomelab) -> T): Result<T> { if (n++ == 1) attente.await(); return runCatching { bloc(ClientHomelab(Porte { _, _, _ -> if (n == 1) work.igor.commun.Answer(409, """{"question":"Couper ?","confirme":"j"}""") else work.igor.commun.Answer(200, "{}") })) } } }
        val e = etat(c); e.envoie(DemandeLab.pause(5)); temps += 1000; e.confirme()
        assertNull("plus rien à annuler", e.question); assertNotNull(e.enCours); attente.complete(Unit); assertNull(e.enCours); assertEquals("Suspendre : commande envoyée", e.message!!.first)
    }
    @Test fun `une mise a jour trop longue n'est pas dite hors ligne`() {
        fun essai(duree: Long): String { val e = etat(object : SourceHomelab { override suspend fun <T> appel(delaiMs: Int, bloc: suspend (ClientHomelab) -> T): Result<T> { temps += duree; return Result.failure(SiteException(0, "")) } }); e.envoie(DemandeLab.maj(listOf("c0"))); return e.message!!.first }
        assertEquals("La mise à jour se poursuit peut-être, à vérifier dans Conteneurs.", essai(300_000)); assertEquals("Igor est hors ligne.", essai(100))
    }
    @Test fun `les totaux du DNS sont ceux de la lecture sans filtre`() = runBlocking {
        fun r(t: Int, b: Int) = 200 to """{"etat":"ok","requetes":[],"resume":{"total":$t,"bloquees":$b,"clients":[],"domaines":[]}}"""
        val e = etat(Coeur(r(100, 19), r(19, 19), r(5, 1), r(120, 20))); e.onglet = OngletLab.DNS
        e.lisOnglet(); assertEquals(100, e.resumeDns?.total); e.bloquees = true; e.lisOnglet(); assertEquals(100, e.resumeDns?.total); assertEquals(19, e.dns?.total)
        e.bloquees = false; e.q = "pub"; e.lisOnglet(); assertEquals(100, e.resumeDns?.total); e.q = ""; e.lisOnglet(); assertEquals(120, e.resumeDns?.total)
    }
    @Test fun `un refus se dit, sans question`() { val e = etat(Coeur(429 to "")); e.envoie(DemandeLab.pause(5)); assertNull(e.question); assertTrue(e.message!!.second) }
}

/** Les mots du homelab : ceux que l'utilisateur a refusés (la liste du bureau) n'y sont pas ; rien n'est écrit sur le téléphone. */
class HomelabMotsTest {
    private val refuses = listOf("""\bfils?\b""", """\bmaquette\b""", """\bportes?\b(?! d'entrée)""", """\btuiles?\b""", """\bpanneau\b""", "rendez-vous", """\b(?:ce|cet|le|votre) (?:pc|portable)\b""", "cette machine", """\boui\b""", """\bnon\b(?! (?:armée|autorisée?|appairée?|affichés?|enregistrée?|comprise|vérifiée?))""",
        """\breli[ée]e?s?\b""", """\bjeter\b""", """\boublier\b""", """\bvider\b""", """\bgarder\b""", """\bgardez?\b""", """\brelire\b""", """\brégler\b""", """\brendre\b""", """\bécrire à\b""", "^chercher\\b", "injoignable", "ne répond pas", """\bun instant\b""", "n'a pas marché", """\brien\b""", "toute la journée",
        """\bdemandez\b""", """\bchoisissez\b""", """\bcliquez\b""", """\bappuyez\b""", """\bglisse[rz]\b""", "pour (?:ouvrir|fermer|tourner|zoomer)", """\b(?:tu|ton|tes)\b""").map { Regex("(?U)$it", RegexOption.IGNORE_CASE) }
    private val sources = listOf("src/main/kotlin/work/igor/telephone/page205/homelab", "../commun/src/main/kotlin/work/igor/commun/homelab").flatMap { File(it).listFiles()!!.toList() }
    private fun textes(f: File) = f.readLines().filter { !it.trim().startsWith("*") && !it.trim().startsWith("/*") && !it.trim().startsWith("import") }.map { it.replace(Regex("""(^|\s)//.*$"""), "").replace(Regex("""/\*\*.*?\*/"""), "") }
        .flatMap { l -> Regex(""""((?:[^"\\]|\\.)*)"""").findAll(l).map { it.groupValues[1] } }.filter { Regex("^[A-ZÀ-Ý]|[ à-ÿ]").containsMatchIn(it) && !Regex("^M[\\d. ]").containsMatchIn(it) }

    @Test fun `aucun mot abandonne`() {
        assertTrue(sources.size >= 8)
        assertEquals(emptyList<String>(), sources.flatMap { f -> textes(f).filter { t -> refuses.any { it.containsMatchIn(t.trim()) } }.map { "${f.name} : $it" } })
    }
    @Test fun `les noms et les adresses ne sont ni gardes ni journalises`() {
        sources.forEach { f -> val s = f.readLines().filter { !it.trim().startsWith("*") && !it.trim().startsWith("//") }.joinToString("\n"); listOf("Log.", "println", "SharedPreferences", "rememberSaveable(", "rememberSaveable {", "openFileOutput", "File(").forEach { assertFalse("${f.name} : $it", it in s) } }
    }
}
