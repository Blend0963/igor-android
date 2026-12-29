package work.igor.commun.homelab

import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Les mots et les nombres du homelab, et ce qu'on y trouve : tout est calculé ici, sans dessin. */
object DitsHomelab {
    /** En dessous (Mbit/s), un câble est au calme. */
    const val CALME = .05

    fun n(n: Int, quoi: String) = "${entier(n)} $quoi" + if (n > 1) "s" else ""
    /** « 4 410 » : les milliers séparés d'une espace fine insécable. */
    fun entier(n: Int): String = n.toString().reversed().chunked(3).joinToString("\u202f").reversed().replace("-\u202f", "-")
    private fun virgule(v: Double, chiffres: Int): String { val p = if (chiffres == 0) 1.0 else 10.0; val r = (v * p).roundToLong() / p; return if (r == Math.floor(r)) entier(r.toInt()) else r.toString().replace('.', ',') }
    /** « 0,4 », « 8,2 », « 31 ». */
    fun mbit(d: Double) = virgule(d, if (d < 100) 1 else 0)
    fun debit(d: Double) = mbit(d) + " Mbit/s"
    fun octets(o: Double): String { var v = o; var i = 0; while (v >= 1000 && i < 4) { v /= 1000; i++ }; return virgule(v, if (i > 0 && v < 10) 1 else 0) + " " + listOf("o", "Ko", "Mo", "Go", "To")[i] }
    fun memoire(mo: Double) = octets(mo * 1_000_000)
    fun pct(v: Double) = "${v.roundToInt()} %"

    /** Une sortie qui ne sert pas : coupée, ou la 4G tant que la fibre tient. */
    fun dort(s: SortieLab) = s.etat == "off" || (s.cle == "mobile" && !s.active && (s.debit?.total ?: 0.0) < CALME)
    fun sortie(s: SortieLab, debits: Boolean): String {
        val e = if (s.cle == "fibre") "e" else ""
        return when {
            s.etat == "off" -> if (s.cle == "tunnel") "Déconnecté" else "Coupé$e"
            dort(s) -> "En secours"
            (debits || s.cle != "tunnel") && s.debit != null -> debit(s.debit.total)
            s.etat == "lent" -> "Lent$e"
            s.etat == "on" -> "Connecté$e"
            else -> ""
        }
    }

    fun masculin(e: EtatLab) = when (e) { EtatLab.ARRET -> "Arrêté"; EtatLab.ABSENT -> "Absent"; else -> e.dit }
    /** Les serveurs entre lesquels choisir, et « Autres » s'il y a des machines dont on ne sait pas le serveur. */
    fun serveurs(h: Homelab): List<Pair<String, String>> {
        val vms = h.elements.filter { it.type == TypeLab.VM }; val hotes = h.elements.filter { it.type == TypeLab.HOTE }
        val l = (h.schema?.serveurs.orEmpty().map { it.id to it.nom } + hotes.filter { x -> vms.any { it.hote == x.id } }.map { it.id to it.nom }).distinctBy { it.first }
        return if (l.isNotEmpty() && vms.any { v -> l.none { it.first == v.hote } }) l + (AUTRES to "Autres") else l
    }
    const val AUTRES = "autres"
    /** Les machines d'un serveur (null : toutes) : celles à voir d'abord, puis celles qui travaillent le plus, les arrêtées à la fin. */
    fun machines(h: Homelab, serveur: String? = null): List<ElementLab> = h.elements.filter { e -> e.type == TypeLab.VM && (serveur == null || (if (serveur == AUTRES) serveurs(h).none { it.first == e.hote } else e.hote == serveur)) }
        .sortedWith(compareBy({ it.etat != EtatLab.ALERTE }, { it.etat != EtatLab.MARCHE && it.etat != EtatLab.ALERTE }, { -(it.cpu ?: 0.0) }, { it.nom }))

    // --- à voir
    /** Une ligne de « À voir », ce qu'elle ouvre et ce qu'elle propose. */
    data class LigneAVoir(val titre: String, val detail: String, val valeur: String?, val cible: CibleLab?, val commande: CommandeFiche?)
    fun aVoir(h: Homelab): List<LigneAVoir> {
        fun cible(id: String?) = if (h.element(id) != null) CibleLab.Element(id!!) else if (h.conteneur(id) != null) CibleLab.Conteneur(id!!) else null
        val l = h.aVoir.map { a ->
            val ids = a.ids.ifEmpty { listOfNotNull(a.id) }; val neufs = ids.filter { it in h.nouveaux }
            LigneAVoir(a.titre, a.detail, a.valeur, cible(a.id ?: ids.singleOrNull()), if (a.genre == "maj" && a.ids.isNotEmpty()) CommandeFiche("Mettre à jour", DemandeLab.maj(a.ids)) else if (neufs.isNotEmpty()) CommandeFiche("Enregistrer", DemandeLab.enregistrer(neufs), clair = true) else null)
        }
        // Ce que « À voir » ne cite pas n'est pas caché pour autant.
        val dits = h.aVoir.flatMap { it.ids + listOfNotNull(it.id) }.toSet(); val reste = h.nouveaux.filter { it !in dits }
        fun nom(id: String) = h.element(id)?.nom ?: h.conteneur(id)?.nom
        return if (reste.isEmpty()) l else l + LigneAVoir(if (reste.size == 1) "Élément ajouté" else "${reste.size} éléments ajoutés", reste.mapNotNull(::nom).take(4).joinToString(", "), null, cible(reste.singleOrNull()), CommandeFiche("Enregistrer", DemandeLab.enregistrer(reste), clair = true))
    }

    /** Un texte pour comparer : sans casse ni accent. */
    fun nu(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
    fun contient(q: String, vararg textes: String?): Boolean { val x = nu(q.trim()); return x.isEmpty() || textes.any { it != null && nu(it).contains(x) } }

    // --- les conteneurs
    enum class Filtre(val titre: String) { TOUS("Tous"), MAJ("À mettre à jour"), SURVEILLER("À surveiller") }
    fun conteneurs(h: Homelab, f: Filtre, q: String = ""): List<Pair<String, List<ConteneurLab>>> = h.conteneurs.orEmpty()
        .filter { c -> when (f) { Filtre.TOUS -> true; Filtre.MAJ -> c.majDispo; Filtre.SURVEILLER -> c.etat == EtatConteneur.ALERTE } && contient(q, c.nom, c.pile, c.image) }
        .groupBy { h.nomHote(it.hote).ifEmpty { "Autres" } }.toList().sortedBy { it.first }.map { (n, l) -> n to l.sortedWith(compareBy({ it.etat != EtatConteneur.ALERTE }, { !it.majDispo }, { it.etat == EtatConteneur.ARRET }, { it.nom })) }
    fun compteConteneurs(h: Homelab): String { val l = h.conteneurs.orEmpty(); return "${l.count { it.etat == EtatConteneur.MARCHE || it.etat == EtatConteneur.ALERTE }} en marche sur ${l.size}" }
    /** Le mot d'un conteneur : ce qui demande quelque chose l'emporte. */
    fun etat(c: ConteneurLab) = when {
        c.etat == EtatConteneur.MARCHE && c.majDispo -> "À mettre à jour"
        c.etat == EtatConteneur.ALERTE -> when (c.raison) { "memoire" -> "Mémoire épuisée"; "sante" -> "En mauvaise santé"; "relances" -> "Redémarre sans cesse"; else -> c.etat.dit }
        else -> c.etat.dit
    }

    // --- la recherche
    data class Trouve(val cible: CibleLab, val nom: String, val detail: String)
    fun cherche(h: Homelab, q: String): List<Trouve> {
        if (q.isBlank()) return emptyList()
        val z = h.zones.filter { contient(q, it.nom, it.numero) }.map { Trouve(CibleLab.Zone(it.id), it.nom, it.numero?.let { n -> "VLAN $n" } ?: "Réseau") }
        val e = h.elements.filter { contient(q, it.nom, it.adresse, it.mac, it.fabricant) }.map { Trouve(CibleLab.Element(it.id), it.nom, listOfNotNull(it.etat.dit, h.zone(it.zone)?.nom).joinToString(", ")) }
        val c = h.conteneurs.orEmpty().filter { contient(q, it.nom, it.pile, it.image) }.map { Trouve(CibleLab.Conteneur(it.id), it.nom, listOf("Conteneur", h.nomHote(it.hote)).filter { x -> x.isNotEmpty() }.joinToString(", ")) }
        return (z + e + c).sortedBy { if (nu(it.nom).startsWith(nu(q.trim()))) 0 else 1 }.take(60)
    }

    // --- la frise
    /** « 20 h 45 », « hier 20 h 45 », « le 27 décembre, 20 h 45 ». */
    fun heure(t: Long, maintenant: Long, zone: ZoneId): String { val z = Instant.ofEpochMilli(t).atZone(zone); val h = "${z.hour} h %02d".format(z.minute); return when (jours(z, maintenant)) { in Long.MIN_VALUE..0 -> h; 1L -> "hier $h"; else -> "le ${z.format(JOUR)}, $h" } }
    private fun jours(z: java.time.ZonedDateTime, maintenant: Long) = java.time.temporal.ChronoUnit.DAYS.between(z.toLocalDate(), Instant.ofEpochMilli(maintenant).atZone(z.zone).toLocalDate())
    private val JOUR = java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.FRENCH)
    /** Le point le plus proche de la place [part] (0 à 1) dans le temps. */
    fun point(t: TraficLab, part: Float): Int { if (t.points.isEmpty()) return 0; val a = t.points.first().t; val v = a + ((t.points.last().t - a) * part.coerceIn(0f, 1f)).toLong(); return t.points.indices.minBy { kotlin.math.abs(t.points[it].t - v) } }
    /** Les repères sous la frise : quatre heures, puis « maintenant ». */
    fun reperes(t: TraficLab, zone: ZoneId): List<String> {
        val a = t.points.first().t; val b = t.points.last().t
        return (0..3).map { i -> heure(a + (b - a) * i / 4, b, zone).let { if (i == 0) it else it.removePrefix("hier ") } } + "maintenant"
    }
    /** Un moment passé ou à venir, en court. */
    fun quand(t: Long, maintenant: Long, zone: ZoneId): String {
        val z = Instant.ofEpochMilli(t).atZone(zone)
        val h = "${z.hour} h %02d".format(z.minute)
        return when (jours(z, maintenant)) { 0L -> "Aujourd'hui, $h"; 1L -> "Hier, $h"; else -> z.format(JOUR) + ", $h" }
    }
}

/** Ce qu'une fiche montre : un bloc ou une ligne touchés. */
sealed interface CibleLab {
    data class Element(val id: String) : CibleLab
    data class Conteneur(val id: String) : CibleLab
    data class Zone(val id: String) : CibleLab
    data class Sortie(val cle: String) : CibleLab
    data object Routeur : CibleLab
    data object Wifi : CibleLab
    data class Pile(val nom: String, val hote: String) : CibleLab
    data class Case(val de: String, val vers: String) : CibleLab

    /** Le bloc à éclairer pendant que la fiche est ouverte. */
    val bloc: String? get() = when (this) { is Element -> id; is Zone -> "z:$id"; is Sortie -> "s:$cle"; Routeur -> BlocsReseau.OPN; Wifi -> BlocsReseau.WIFI; else -> null }
    companion object {
        fun duBloc(id: String): CibleLab = when { id == BlocsReseau.OPN -> Routeur; id == BlocsReseau.WIFI -> Wifi; id.startsWith("z:") -> Zone(id.drop(2)); id.startsWith("s:") -> Sortie(id.drop(2)); else -> Element(id) }
    }
}
typealias BlocsReseau = VueBlocs.Companion

enum class TonLab { ORDINAIRE, BON, ALERTE, PALE }
data class LigneFiche(val nom: String, val valeur: String = "", val ton: TonLab = TonLab.ORDINAIRE, val cible: CibleLab? = null)
/** Une commande de la fiche : [allumer] : une bascule, et le sens qu'elle prendrait. */
data class CommandeFiche(val nom: String, val demande: DemandeLab, val clair: Boolean = false)
data class FicheLab(
    val titre: String, val sous: String = "", val jauges: List<Pair<String, Double>> = emptyList(), val lignes: List<LigneFiche> = emptyList(), val sections: List<Pair<String, List<LigneFiche>>> = emptyList(),
    val bascules: List<ActionLab> = emptyList(), val commandes: List<CommandeFiche> = emptyList(),
) {
    companion object {
        private const val LONGUE = 60
        private fun ton(e: EtatLab) = when (e) { EtatLab.MARCHE -> TonLab.BON; EtatLab.ALERTE -> TonLab.ALERTE; else -> TonLab.PALE }
        private fun ton(c: ConteneurLab) = when { c.etat == EtatConteneur.ALERTE || (c.majDispo && c.etat == EtatConteneur.MARCHE) -> TonLab.ALERTE; c.etat == EtatConteneur.MARCHE -> TonLab.BON; else -> TonLab.PALE }
        fun ligne(c: ConteneurLab) = LigneFiche(c.nom, DitsHomelab.etat(c), ton(c), CibleLab.Conteneur(c.id))
        /** Une longue liste s'arrête, et le dit. */
        private fun <T> bornee(l: List<T>, ligne: (T) -> LigneFiche) = l.take(LONGUE).map(ligne) + if (l.size > LONGUE) listOf(LigneFiche("Et ${l.size - LONGUE} autres", ton = TonLab.PALE)) else emptyList()
        /** Un appareil d'un réseau : « Nouveau » tant qu'il n'est pas enregistré. */
        fun ligne(h: Homelab, e: ElementLab) = if (e.id in h.nouveaux) LigneFiche(e.nom, "Nouveau", TonLab.ALERTE, CibleLab.Element(e.id)) else LigneFiche(e.nom, e.etat.dit, ton(e.etat), CibleLab.Element(e.id))
        private fun boutons(l: List<ActionLab>) = l.filter { !it.bascule }.map { CommandeFiche(it.nom, DemandeLab.action(it), clair = false) }
        private fun debits(d: DebitLab?) = d?.let { listOf(LigneFiche("Reçu", DitsHomelab.debit(it.recu)), LigneFiche("Envoyé", DitsHomelab.debit(it.envoye))) }.orEmpty()

        /** null : la chose n'est plus là. */
        fun de(h: Homelab, c: CibleLab, regles: ReglesLab? = null): FicheLab? = when (c) {
            is CibleLab.Element -> h.element(c.id)?.let { element(h, it) }
            is CibleLab.Conteneur -> h.conteneur(c.id)?.let { conteneur(h, it) }
            is CibleLab.Zone -> zone(h, c.id)
            is CibleLab.Pile -> h.piles.firstOrNull { it.nom == c.nom && it.hote == c.hote }?.let { p ->
                val l = h.conteneurs.orEmpty().filter { it.pile == p.nom && (p.hote.isEmpty() || it.hote == p.hote) }
                FicheLab(p.nom, listOfNotNull("Pile", h.nomHote(p.hote).ifEmpty { null }).joinToString(", "), sections = if (l.isEmpty()) emptyList() else listOf("Conteneurs" to bornee(l, ::ligne)), bascules = p.actions.filter { it.bascule }, commandes = boutons(p.actions))
            }
            is CibleLab.Sortie -> h.schema?.sorties?.firstOrNull { it.cle == c.cle }?.let { s ->
                FicheLab(s.nom, DitsHomelab.sortie(s, false).ifEmpty { "État inconnu" }.let { if (s.active && s.cle != "tunnel") "$it, sortie du moment" else it }, lignes = debits(s.debit) + listOfNotNull(s.delai?.let { LigneFiche("Délai", "${it.roundToInt()} ms") }, s.perte?.let { LigneFiche("Perte", DitsHomelab.pct(it), if (it >= 2) TonLab.ALERTE else TonLab.ORDINAIRE) }),
                    commandes = if (s.cle == "tunnel") h.tunnel?.takeIf { !it.encours }?.let { listOf(CommandeFiche(it.action.nom, DemandeLab.action(it.action))) }.orEmpty() else emptyList())
            }
            CibleLab.Routeur -> h.schema?.routeur?.let { r ->
                FicheLab(r.nom, "Routeur et pare-feu", listOfNotNull(r.cpu?.let { "Processeur" to it.toDouble() }, r.memoire?.let { "Mémoire" to it.toDouble() }),
                    debits(r.debit) + listOfNotNull(r.refus?.let { LigneFiche("Connexions refusées", DitsHomelab.entier(it)) }), h.parefeu.filter { it.groupe == "Services" }.map { LigneFiche(it.action.nom, when (it.action.actif) { true -> "En marche"; false -> "Arrêté"; null -> "" }, if (it.action.actif == true) TonLab.BON else TonLab.PALE) }.let { if (it.isEmpty()) emptyList() else listOf("Services" to it) })
            }
            CibleLab.Wifi -> h.elements.filter { it.signal != null && (it.etat == EtatLab.MARCHE || it.etat == EtatLab.ALERTE) }.sortedByDescending { it.signal }.let { l ->
                FicheLab("Wi-Fi", DitsHomelab.n(l.size, "appareil"), sections = l.groupBy { it.wifi ?: "Appareils" }.map { (n, x) -> n to bornee(x) { LigneFiche(it.nom, "${it.signal} dBm", cible = CibleLab.Element(it.id)) } })
            }
            is CibleLab.Case -> regles?.la(c.de, c.vers)?.let { x ->
                FicheLab("${regles.nom(c.de)} vers ${regles.nom(c.vers)}", when (x.etat) { "tout" -> "Autorisé, tous les ports"; "partie" -> "Autorisé en partie"; "bloque" -> "Bloqué"; else -> "Règle inconnue" },
                    lignes = x.detail.map { LigneFiche(it) } + if (x.refus > 0) listOf(LigneFiche("Connexions refusées", DitsHomelab.entier(x.refus), TonLab.ALERTE)) else emptyList())
            }
        }

        private fun element(h: Homelab, e: ElementLab): FicheLab {
            val dedans = h.conteneursDe(e); val dort = e.etat == EtatLab.ARRET
            val vms = if (e.type == TypeLab.HOTE) h.elements.filter { it.hote == e.id && it.type == TypeLab.VM } else emptyList()
            return FicheLab(
                e.nom, listOfNotNull(if (e.id in h.nouveaux) "Nouveau" else null, e.etat.dit, h.zone(e.zone)?.nom).joinToString(", "),
                listOfNotNull(e.cpu?.takeIf { !dort }?.let { "Processeur" to it }, e.memoire?.takeIf { !dort }?.let { "Mémoire" to it }),
                listOfNotNull(
                    h.element(e.hote)?.let { LigneFiche("Serveur", it.nom, cible = CibleLab.Element(it.id)) }, e.adresse?.let { LigneFiche("Adresse", it) }, e.wifi?.let { LigneFiche("Wi-Fi", it + (e.signal?.let { s -> ", $s dBm" } ?: "")) },
                    e.enLigne?.let { LigneFiche("Tunnel", if (it) "Connecté" else "Déconnecté", if (it) TonLab.BON else TonLab.PALE) }, e.fabricant?.let { LigneFiche("Fabricant", it) }, e.mac?.let { LigneFiche("Adresse MAC", it) },
                ) + e.infos.map { LigneFiche(it.first, it.second) },
                listOfNotNull(("Machines" to bornee(vms) { ligne(h, it) }).takeIf { vms.isNotEmpty() }, ("Conteneurs" to bornee(dedans, ::ligne)).takeIf { dedans.isNotEmpty() }),
                e.actions.filter { it.bascule },
                listOfNotNull(if (e.id in h.nouveaux) CommandeFiche("Enregistrer", DemandeLab.enregistrer(listOf(e.id)), clair = true) else null) + boutons(e.actions) +
                    listOfNotNull(if (e.dormantes > 0) CommandeFiche(if (e.dormantes > 1) "Activer ${e.dormantes} commandes" else "Activer une commande", DemandeLab.activer(e.id)) else null),
            )
        }

        private fun conteneur(h: Homelab, c: ConteneurLab) = FicheLab(
            c.nom, listOfNotNull(DitsHomelab.etat(c), h.nomHote(c.hote).takeIf { it.isNotEmpty() }).joinToString(", "), listOfNotNull(c.cpu?.let { "Processeur" to it }),
            listOfNotNull(
                c.memoireMo?.let { LigneFiche("Mémoire", DitsHomelab.memoire(it)) }, c.pile?.let { LigneFiche("Pile", it) }, c.image?.let { LigneFiche("Image", it) }, c.redemarrages?.takeIf { it > 0 }?.let { LigneFiche("Redémarrages", DitsHomelab.entier(it), if (c.etat == EtatConteneur.ALERTE) TonLab.ALERTE else TonLab.ORDINAIRE) },
                h.elements.firstOrNull { it.id == c.hote || it.nom == c.hote }?.let { LigneFiche("Machine", it.nom, cible = CibleLab.Element(it.id)) },
            ),
            bascules = c.actions.filter { it.bascule }, commandes = (if (c.id in h.nouveaux) listOf(CommandeFiche("Enregistrer", DemandeLab.enregistrer(listOf(c.id)), clair = true)) else emptyList()) + (if (c.majDispo) listOf(CommandeFiche("Mettre à jour", DemandeLab.maj(listOf(c.id)))) else emptyList()) + boutons(c.actions),
        )

        private fun zone(h: Homelab, id: String): FicheLab? {
            val z = h.zone(id); val r = h.schema?.reseaux?.firstOrNull { it.id == id }; val nom = z?.nom ?: r?.nom ?: return null
            val dedans = h.elements.filter { it.zone == id && it.type != TypeLab.CT }.sortedWith(compareBy({ it.id !in h.nouveaux }, { it.etat != EtatLab.ALERTE }, { it.etat != EtatLab.MARCHE }, { it.nom.lowercase() }))
            val neufs = dedans.filter { it.id in h.nouveaux }.map { it.id }
            // Actif : Internet est coupé pour ce réseau.
            val coupure = h.coupures[id]
            return FicheLab(
                nom, listOfNotNull(z?.numero?.let { "VLAN $it" }, if (dedans.isEmpty()) "aucun appareil" else DitsHomelab.n(dedans.size, "appareil")).joinToString(", ").replaceFirstChar { it.uppercase() },
                lignes = debits(r?.debit) + listOfNotNull(if (coupure?.actif == true) LigneFiche("Internet", "Coupé", TonLab.ALERTE) else null),
                sections = if (dedans.isEmpty()) emptyList() else listOf("Appareils" to bornee(dedans) { ligne(h, it) }),
                commandes = listOfNotNull(
                    if (neufs.isEmpty()) null else CommandeFiche(if (neufs.size == 1) "Enregistrer l'appareil" else "Enregistrer ${neufs.size} appareils", DemandeLab.enregistrer(neufs), clair = true),
                    coupure?.let { val coupee = it.actif == true; CommandeFiche(if (coupee) "Rétablir Internet" else "Couper Internet", if (it.bascule) DemandeLab.action(it, !coupee) else DemandeLab.action(it), clair = coupee) },
                ),
            )
        }
    }
}
