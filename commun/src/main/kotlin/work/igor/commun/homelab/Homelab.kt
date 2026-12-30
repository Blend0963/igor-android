package work.igor.commun.homelab

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import work.igor.commun.coeur.CoeurWire
import work.igor.commun.coeur.long
import work.igor.commun.coeur.nombre
import work.igor.commun.coeur.objets
import work.igor.commun.coeur.oui
import work.igor.commun.coeur.texte
import work.igor.commun.coeur.textes

/*
 * Le homelab de la maison, tel que le cœur le donne au téléphone du propriétaire (`GET /site/app/homelab…`). Lecture tolérante :
 * une donnée absente reste absente (jamais un zéro à sa place), une ligne illisible est laissée de côté. Ces données décrivent
 * la maison : elles vivent en mémoire, le temps de la page ; rien ici ne les écrit ni ne les journalise.
 */

/** Une commande : sa référence opaque, son nom. [actif] : l'état d'une bascule (null : inconnu). [coupe] : elle coupe quelque chose. */
data class ActionLab(val ref: String, val nom: String, val bascule: Boolean, val actif: Boolean? = null, val coupe: Boolean = false)

enum class TypeLab(val mot: String) { HOTE("hote"), VM("vm"), CT("ct"), RESEAU("reseau"), APPAREIL("appareil") }
enum class EtatLab(val mot: String, val dit: String) { MARCHE("on", "En marche"), ARRET("off", "Arrêtée"), ALERTE("alerte", "À surveiller"), ABSENT("absent", "Absente"), INCONNU("inconnu", "État inconnu") }

/** Un débit du côté de la maison, en Mbit/s. */
data class DebitLab(val recu: Double, val envoye: Double) { val total get() = recu + envoye }

data class ZoneLab(val id: String, val nom: String, val numero: String? = null, val passerelle: String? = null, val distant: Boolean = false)
data class ElementLab(
    val id: String, val nom: String, val type: TypeLab, val etat: EtatLab, val zone: String? = null, val hote: String? = null, val cpu: Double? = null, val memoire: Double? = null,
    val adresse: String? = null, val mac: String? = null, val fabricant: String? = null, val wifi: String? = null, val signal: Int? = null, val enLigne: Boolean? = null,
    val infos: List<Pair<String, String>> = emptyList(), val actions: List<ActionLab> = emptyList(), val dormantes: Int = 0,
)
data class AVoirLab(val titre: String, val detail: String = "", val valeur: String? = null, val id: String? = null, val genre: String? = null, val ids: List<String> = emptyList())

/** Une sortie vers Internet. [cle] : fibre, mobile ou tunnel. [etat] : on, lent, off ou inconnu. */
data class SortieLab(val cle: String, val nom: String, val etat: String, val active: Boolean, val debit: DebitLab? = null, val delai: Double? = null, val perte: Double? = null)
data class RouteurLab(val nom: String, val debit: DebitLab? = null, val refus: Int? = null, val cpu: Int? = null, val memoire: Int? = null)
data class ServeurLab(val id: String, val nom: String, val etat: EtatLab, val cpu: Int? = null, val machines: Int = 0, val aVoir: Int = 0)
data class ReseauLab(val id: String, val nom: String, val appareils: Int, val debit: DebitLab? = null)
data class EchangeLab(val de: String, val vers: String, val sous: String?, val debit: Double)
data class SchemaLab(
    val sorties: List<SortieLab>, val routeur: RouteurLab?, val equipements: List<Triple<String, String, EtatLab>>, val wifi: Int?, val serveurs: List<ServeurLab>,
    val reseaux: List<ReseauLab>, val echanges: List<EchangeLab>,
)

enum class EtatConteneur(val mot: String, val dit: String) { MARCHE("on", "En marche"), ARRET("off", "Arrêté"), PAUSE("pause", "Suspendu"), ALERTE("alerte", "À surveiller"), INCONNU("inconnu", "État inconnu") }
data class ConteneurLab(
    val id: String, val nom: String, val hote: String, val pile: String?, val etat: EtatConteneur, val cpu: Double?, val memoireMo: Double?, val redemarrages: Int?, val image: String?,
    val majDispo: Boolean, val actions: List<ActionLab>, val raison: String? = null,
)
data class DockerLab(val hote: String, val images: Double?, val volumes: Double?, val nettoyer: ActionLab?)
data class StockageLab(val nom: String, val utilise: Double, val total: Double)
/** [quand] : en millisecondes, null si inconnu ; [ok] null : on ne sait pas. */
data class SauvegardeLab(val quand: Long?, val ok: Boolean?)
/** Un serveur Proxmox. [hote] vide : le cœur ne dit pas lequel. */
data class ProxmoxLab(val hote: String, val stockages: List<StockageLab>, val sauvegarde: SauvegardeLab?)
data class DnsReglagesLab(val protection: ActionLab?, val reglages: List<ActionLab>, val pausePossible: Boolean, val pauseJusqua: Long?)
data class TunnelLab(val action: ActionLab, val encours: Boolean, val quand: Long?)
/** Une pile de conteneurs (Portainer) et ses commandes. */
data class PileLab(val nom: String, val hote: String, val actions: List<ActionLab>)
data class ReglageParefeu(val groupe: String, val action: ActionLab)

data class Homelab(
    val schema: SchemaLab? = null, val sources: Map<String, String> = emptyMap(), val temperature: Double? = null, val bloques: Int? = null, val aVoir: List<AVoirLab> = emptyList(),
    val zones: List<ZoneLab> = emptyList(), val elements: List<ElementLab> = emptyList(), val tunnel: TunnelLab? = null, val parefeu: List<ReglageParefeu> = emptyList(),
    /** null : le cœur ne les donne pas. */
    val conteneurs: List<ConteneurLab>? = null, val docker: List<DockerLab> = emptyList(), val proxmox: List<ProxmoxLab> = emptyList(),
    val dns: DnsReglagesLab? = null, val coupures: Map<String, ActionLab> = emptyMap(), val nouveaux: List<String> = emptyList(), val piles: List<PileLab> = emptyList(),
) {
    fun element(id: String?) = id?.let { x -> elements.firstOrNull { it.id == x } }
    fun zone(id: String?) = id?.let { x -> zones.firstOrNull { it.id == x } }
    fun conteneur(id: String?) = id?.let { x -> conteneurs?.firstOrNull { it.id == x } }
    /** Le nom d'un hôte, que le cœur le désigne par son identifiant ou par son nom. */
    fun nomHote(h: String) = element(h)?.nom ?: h
    fun conteneursDe(e: ElementLab) = conteneurs.orEmpty().filter { it.hote == e.id || it.hote == e.nom }

    companion object {
        fun lis(corps: String): Homelab {
            val o = CoeurWire.objet(corps)
            val resume = o.objet("resume")
            return Homelab(
                schema = o.objet("schema")?.let(::schema),
                sources = o.objet("sources")?.let { s -> s.keys.mapNotNull { k -> s.court(k)?.let { k to it } }.toMap() }.orEmpty(),
                temperature = resume?.objet("serveur")?.nombre("temperature"), bloques = resume?.entier("bloques"),
                aVoir = o.objets("aVoir").mapNotNull { x -> x.court("titre", 120)?.let { AVoirLab(it, x.court("detail", 200).orEmpty(), x.court("valeur", 20), x.court("id"), x.court("genre", 20), x.textes("ids", 80).take(100)) } },
                zones = o.objets("zones").mapNotNull { z -> val id = z.court("id"); val nom = z.court("nom"); if (id == null || nom == null) null else ZoneLab(id, nom, z.court("numero", 8), z.court("passerelle"), z.oui("distant")) },
                elements = o.objets("elements").mapNotNull(::element),
                tunnel = o.objet("tunnel")?.let { t -> t.court("ref")?.let { TunnelLab(ActionLab(it, "Relancer le tunnel", false, coupe = true), t.oui("encours"), t.long("quand")) } },
                parefeu = o.objets("parefeu").mapNotNull { x -> val r = x.court("ref"); val n = x.court("nom", 100); if (r == null || n == null) null else ReglageParefeu(x.court("groupe") ?: "Autres réglages", ActionLab(r, n, true, x.bool("actif"))) },
                conteneurs = (o["conteneurs"] as? JsonArray)?.let { o.objets("conteneurs").mapNotNull(::conteneur) },
                docker = o.objets("docker").mapNotNull { d -> d.court("hote")?.let { DockerLab(it, d.positif("imagesOctets"), d.positif("volumesOctets"), d.objet("nettoyer")?.let(::action)) } },
                // Une liste, un serveur par ligne ; un seul objet se lit aussi.
                proxmox = (o.objet("proxmox")?.let(::listOf) ?: o.objets("proxmox")).map(::proxmox).filter { it.stockages.isNotEmpty() || it.sauvegarde != null },
                dns = o.objet("dnsReglages")?.let { d -> val p = d.objet("pause"); DnsReglagesLab(d.objet("protection")?.let(::action), d.objets("reglages").mapNotNull(::action), p?.oui("possible") == true, p?.moment("jusqua")) },
                coupures = o.objets("coupures").mapNotNull { c -> val z = c.court("zone"); val a = c.objet("action")?.let(::action); if (z == null || a == null) null else z to a }.toMap(),
                nouveaux = o.textes("nouveaux", 80).distinct().take(500),
                piles = o.objets("piles").mapNotNull { p -> p.court("nom")?.let { n -> PileLab(n, p.court("hote").orEmpty(), p.objets("actions").mapNotNull(::action)) } },
            )
        }

        private fun proxmox(p: JsonObject) = ProxmoxLab(
            p.court("hote").orEmpty(), p.objets("stockages").mapNotNull { s -> val n = s.court("nom"); val u = s.positif("utilise"); val t = s.positif("total"); if (n == null || u == null || t == null || t <= 0) null else StockageLab(n, u, t) },
            p.objet("sauvegarde")?.let { s -> SauvegardeLab(s.moment("quand"), s.bool("ok")).takeIf { it.quand != null || it.ok != null } },
        )

        private fun action(a: JsonObject): ActionLab? {
            val ref = a.court("ref") ?: return null
            val bascule = when (a.court("genre")) { "bascule" -> true; "bouton" -> false; else -> return null }
            return ActionLab(ref, a.court("nom") ?: return null, bascule, if (bascule) a.bool("actif") else null, a.oui("coupe"))
        }

        private fun element(e: JsonObject): ElementLab? {
            val type = TypeLab.entries.firstOrNull { it.mot == e.court("type") } ?: return null
            val wifi = e.objet("wifi")
            return ElementLab(
                e.court("id") ?: return null, e.court("nom") ?: return null, type, etat(e), e.court("zone"), e.court("hote"), e.pourcent("cpu"), e.pourcent("memoire"), e.court("adresse"), e.court("mac"), e.court("fabricant"),
                wifi?.court("nom"), wifi?.entier("signal"), e.objet("vpn")?.bool("enLigne"),
                e.objets("infos").mapNotNull { i -> val n = i.court("nom"); val v = i.court("valeur"); if (n == null || v == null) null else n to v },
                e.objets("actions").mapNotNull(::action), e.entier("dormantes") ?: 0,
            )
        }

        private fun conteneur(c: JsonObject): ConteneurLab? = ConteneurLab(
            c.court("id") ?: return null, c.court("nom") ?: return null, c.court("hote").orEmpty(), c.court("pile"), EtatConteneur.entries.firstOrNull { it.mot == c.court("etat") } ?: EtatConteneur.INCONNU,
            c.positif("cpu"), c.positif("memoireMo"), c.entier("redemarrages"), c.court("image", 200), c.oui("majDispo"), c.objets("actions").mapNotNull(::action), c.court("raison", 20),
        )

        private fun etat(o: JsonObject) = EtatLab.entries.firstOrNull { it.mot == o.court("etat") } ?: EtatLab.INCONNU
        private fun debit(o: JsonObject): DebitLab? = o.objet("debit")?.let { d -> val r = d.positif("recu"); val e = d.positif("envoye"); if (r == null || e == null) null else DebitLab(r, e) }

        private fun schema(s: JsonObject): SchemaLab {
            val internet = s.objet("internet")
            return SchemaLab(
                listOf("fibre", "mobile", "tunnel").mapNotNull { k -> internet?.objet(k)?.let { x -> SortieLab(k, if (k == "fibre") "Fibre" else x.court("nom") ?: if (k == "mobile") "4G" else "Tunnel VPN", x.court("etat") ?: "inconnu", x.oui("active"), debit(x), x.positif("delai"), x.positif("perte")) } },
                s.objet("routeur")?.let { r -> RouteurLab(r.court("nom") ?: "OPNsense", debit(r), r.entier("refus"), r.entier("cpu"), r.entier("memoire")) },
                s.objets("equipements").mapNotNull { e -> val id = e.court("id"); val n = e.court("nom"); if (id == null || n == null) null else Triple(id, n, etat(e)) },
                s.objet("wifi")?.entier("n"),
                s.objets("serveurs").ifEmpty { listOfNotNull(s.objet("serveur")) }.mapNotNull { x -> x.court("id")?.let { ServeurLab(it, x.court("nom") ?: "Serveur", etat(x), x.entier("cpu"), x.entier("machines") ?: 0, x.entier("aVoir") ?: 0) } }.distinctBy { it.id },
                s.objets("reseaux").mapNotNull { r -> val id = r.court("id"); val n = r.court("nom"); if (id == null || n == null) null else ReseauLab(id, n, r.entier("appareils") ?: 0, debit(r)) },
                s.objets("echanges").mapNotNull { e -> val a = e.court("de"); val b = e.court("vers"); val d = e.positif("debit"); if (a == null || b == null || d == null) null else EchangeLab(a, b, e.court("sous"), d) },
            )
        }
    }
}

/** Les échanges avec Internet sur 24 heures : un point toutes les cinq minutes, en Mbit/s. */
data class PointTrafic(val t: Long, val recu: Double, val envoye: Double)
data class TraficLab(val points: List<PointTrafic>, val ok: Boolean) {
    companion object {
        fun lis(corps: String): TraficLab {
            val o = CoeurWire.objet(corps)
            val p = o.objets("points").take(2000).mapNotNull { x -> val t = x.moment("t"); val r = x.positif("recu"); val e = x.positif("envoye"); if (t == null || r == null || e == null) null else PointTrafic(t, r, e) }
            return TraficLab(p.sortedBy { it.t }, o.court("etat") == "ok" && p.size > 1)
        }
    }
}

/** Ce qu'un réseau peut joindre. [etat] : tout, partie, bloque ou inconnu. */
data class CaseRegle(val de: String, val vers: String, val etat: String, val detail: List<String>, val refus: Int)
data class ReglesLab(val etat: String, val zones: List<Pair<String, String>>, val cases: List<CaseRegle>) {
    /** Les colonnes : Internet d'abord, s'il est donné, puis les réseaux. */
    val colonnes: List<Pair<String, String>> get() = (if (cases.any { it.vers == INTERNET }) listOf(INTERNET to "Internet") else emptyList()) + zones
    fun la(de: String, vers: String) = cases.firstOrNull { it.de == de && it.vers == vers }
    fun nom(id: String) = if (id == INTERNET) "Internet" else zones.firstOrNull { it.first == id }?.second ?: id

    companion object {
        const val INTERNET = "internet"
        fun lis(corps: String): ReglesLab {
            val o = CoeurWire.objet(corps)
            return ReglesLab(
                o.court("etat") ?: "inconnu", o.objets("zones").mapNotNull { z -> val i = z.court("id"); val n = z.court("nom"); if (i == null || n == null) null else i to n }.take(24),
                o.objets("cases").take(700).mapNotNull { c -> val a = c.court("de"); val b = c.court("vers"); if (a == null || b == null) null else CaseRegle(a, b, c.court("etat")?.takeIf { it in setOf("tout", "partie", "bloque") } ?: "inconnu", c.textes("detail", 160).take(6), c.entier("refus") ?: 0) },
            )
        }
    }
}

data class RefusLab(val de: String, val vers: String, val fois: Int, val ports: List<String>)
data class RegleAutomatique(val nom: String, val action: String, val de: String, val vers: String, val port: String, val active: Boolean) { val bloque get() = action.contains("block") || action.contains("reject") }
data class ReseauDetail(val etat: String, val refuses: List<RefusLab>, val regles: List<RegleAutomatique>) {
    companion object {
        fun lis(corps: String): ReseauDetail {
            val o = CoeurWire.objet(corps)
            return ReseauDetail(
                o.court("etat") ?: "inconnu",
                o.objets("refuses").mapNotNull { x -> val a = x.court("de"); val b = x.court("vers"); if (a == null || b == null) null else RefusLab(a, b, x.entier("fois") ?: 0, x.textes("ports", 40).take(6)) },
                o.objets("regles").mapNotNull { x -> x.court("nom", 120)?.let { RegleAutomatique(it, x.court("action").orEmpty().lowercase(), x.court("de").orEmpty(), x.court("vers").orEmpty(), x.court("port").orEmpty(), x.oui("active")) } },
            )
        }
    }
}

data class RequeteDns(val a: Long?, val client: String, val domaine: String, val etat: String, val regle: String) { val bloquee get() = etat == "bloquee" }
data class CompteDns(val nom: String, val total: Int, val bloquees: Int)
data class DnsLab(val etat: String, val requetes: List<RequeteDns>, val total: Int?, val bloquees: Int?, val depuis: Long?, val clients: List<CompteDns>, val domaines: List<CompteDns>) {
    companion object {
        fun lis(corps: String): DnsLab {
            val o = CoeurWire.objet(corps); val r = o.objet("resume")
            fun comptes(k: String) = r?.objets(k).orEmpty().mapNotNull { x -> val n = x.court("nom", 120); val t = x.entier("total"); if (n == null || t == null) null else CompteDns(n, t, x.entier("bloquees") ?: 0) }
            return DnsLab(
                o.court("etat") ?: "inconnu", o.objets("requetes").take(400).mapNotNull { x -> x.court("domaine", 255)?.let { RequeteDns(x.long("a"), x.court("client").orEmpty(), it, x.court("etat").orEmpty(), x.court("regle", 160).orEmpty()) } },
                r?.entier("total"), r?.entier("bloquees"), r?.long("depuis"), comptes("clients"), comptes("domaines"),
            )
        }
    }
}

private fun JsonObject.objet(k: String): JsonObject? = this[k] as? JsonObject
/** Un texte court et non vide, sur une ligne. */
private fun JsonObject.court(k: String, max: Int = 80): String? = texte(k, max)?.replace('\n', ' ')?.trim()?.takeIf { it.isNotEmpty() }
private fun JsonObject.positif(k: String): Double? = nombre(k)?.takeIf { it >= 0 }
private fun JsonObject.pourcent(k: String): Double? = nombre(k)?.takeIf { it in 0.0..100.0 }
private fun JsonObject.entier(k: String): Int? = nombre(k)?.takeIf { it in -1e9..1e9 }?.toInt()
private fun JsonObject.bool(k: String): Boolean? = when (this[k]?.toString()) { "true" -> true; "false" -> false; else -> null }
/** Un moment : des millisecondes, ou une date écrite. */
private fun JsonObject.moment(k: String): Long? = long(k)?.takeIf { it > 0 } ?: court(k, 40)?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.recoverCatching { _ -> java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
