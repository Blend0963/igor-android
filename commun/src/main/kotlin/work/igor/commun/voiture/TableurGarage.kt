package work.igor.commun.voiture

import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Les mesures du dossier en tableur : `.xlsx` (une feuille par sujet) ou CSV (une seule table). */
object TableurGarage {
    private fun t(s: String) = Cellule.Texte(s)
    private fun ouiOuVide(s: String?) = s?.takeIf { it.isNotEmpty() }?.let(::t)
    fun entete(m: MesureObd): String = m.nom + if (m.unite.isEmpty()) "" else " (${m.unite})"

    /** Les mesures connues de ces trajets, dans l'ordre du dossier ; une colonne sans une seule valeur n'y est pas. */
    private fun mesures(l: List<TrajetDossier>): List<MesureObd> = MesuresObd.TOUTES.filter { m -> l.any { t -> t.parts.any { p -> p.colonnes[m.pid]?.any { it != null } == true } } }

    fun excel(d: DossierGarage, sortie: OutputStream) = ClasseurExcel.ecrit(feuilles(d), d.zone, sortie)

    fun feuilles(d: DossierGarage): List<FeuilleExcel> = buildList {
        add(FeuilleExcel("Véhicule", listOf("Sujet", "Valeur"), listOfNotNull(
            listOf(t("Véhicule"), t(d.vehicule ?: "Voiture")), d.km?.let { listOf(t("Kilométrage (km)"), Cellule.Nombre(it)) }, d.serie?.let { listOf(t("Numéro de série"), t(it)) },
            listOf(t("Relevé du"), Cellule.Date(d.a)), listOf(t("Source"), t("Lecture OBD, calculateur moteur")), listOf(t("À savoir"), t(PagesDossier.PIED)),
        ).asSequence(), listOf(22, 48)))
        d.codes?.takeIf { it.isNotEmpty() }?.let { l ->
            val m = MesuresObd.TOUTES.filter { x -> l.any { c -> c.mesures.any { it.mesure == x } } }
            add(FeuilleExcel("Codes", listOf("Code", "Description", "État", "Vu le") + m.map(::entete) + "Origine des mesures", l.asSequence().map { c ->
                listOf(t(c.code), ouiOuVide(c.description), t(c.etat), Cellule.Date(c.a, true)) + m.map { x -> c.mesures.firstOrNull { it.mesure == x }?.let { Cellule.Nombre(it.valeur, x.decimales) } } + ouiOuVide(c.source)
            }, listOf(9, 48, 14, 20) + m.map { entete(it).length + 3 } + 48))
        }
        for (x in d.mesures) {
            val m = mesures(listOf(x))
            if (m.isEmpty()) continue
            add(FeuilleExcel("Trajet " + format("yyyy-MM-dd HH'h'mm", x.debut, d.zone), listOf("Heure") + m.map(::entete), lignes(x).mapNotNull { (a, p, i) ->
                val v = m.map { p.colonnes[it.pid]?.get(i)?.let { v -> Cellule.Nombre(v, it.decimales) } }
                if (v.all { it == null }) null else listOf<Cellule?>(Cellule.Date(a, true)) + v
            }, listOf(20) + m.map { entete(it).length + 3 }))
        }
        if (d.moments.isNotEmpty()) add(FeuilleExcel("Moments", listOf("Heure", "Signalé par le conducteur"), d.moments.asSequence().map { listOf(Cellule.Date(it.a, true), t(it.texte)) }, listOf(20, 60)))
        if (d.tendances.isNotEmpty()) add(FeuilleExcel("Santé", listOf("Mesure", "Unité", "Trajet du", "Valeur", "Comparaison"), d.tendances.asSequence().flatMap { x ->
            val s = MotsSante.sujet(x.cle); val mot = MotsSante.ecart(x, d.a, d.zone)
            x.valeurs.asSequence().mapIndexed { i, p -> listOf(t(s.nom), t(s.unite), Cellule.Date(p.a), Cellule.Nombre(p.v, s.decimales), if (i == x.valeurs.lastIndex) t(mot) else null) }
        }, listOf(24, 9, 18, 10, 34)))
        if (d.echeances.isNotEmpty()) add(FeuilleExcel("Entretiens", listOf("Entretien", "Reste (km)", "Reste (jours)", "Échéance"), d.echeances.asSequence().map {
            listOf(t(it.nom), it.resteKm?.let { v -> Cellule.Nombre(v) }, it.resteJours?.let { v -> Cellule.Nombre(v) }, ouiOuVide(MotsSante.reste(it)))
        }, listOf(30, 13, 15, 34)))
        if (d.controles.isNotEmpty()) add(FeuilleExcel("Contrôles", listOf("Contrôle antipollution", "État"), d.controles.asSequence().map { listOf(t(it.nom), t(if (it.pret) "prêt" else "incomplet")) }, listOf(36, 14)))
    }

    private fun lignes(x: TrajetDossier): Sequence<Triple<Long, ReleveVoiture, Int>> = x.parts.asSequence().flatMap { p -> (0 until p.n).asSequence().map { Triple(p.debut + it * ReleveVoiture.PAS_MS, p, it) } }

    /** Une seule table, du plus ancien au plus récent : point-virgule, virgule décimale et BOM, pour qu'Excel en français l'ouvre tel quel. */
    fun csv(d: DossierGarage, sortie: OutputStream) {
        val m = mesures(d.mesures)
        // Un repère se pose sur sa seconde ; hors des trajets, il a sa propre ligne.
        val reperes = (d.codes.orEmpty().map { it.a to it.code } + d.moments.map { it.a to it.texte }).groupBy({ it.first / 1_000 }, { it.second }).mapValuesTo(java.util.TreeMap()) { it.value.joinToString(", ") }
        sortie.bufferedWriter().use { w ->
            fun ligne(l: List<String>) { w.write(l.joinToString(";")); w.write("\r\n") }
            fun repere(a: Long, texte: String, v: List<String> = m.map { "" }) = ligne(listOf(format("dd/MM/yyyy", a, d.zone), format("HH:mm:ss", a, d.zone)) + v + if (reperesPossibles(d)) listOf(texteCsv(texte)) else emptyList())
            w.write("\uFEFF")
            ligne((listOf("Date", "Heure") + m.map(::entete) + if (reperesPossibles(d)) listOf("Repère") else emptyList()).map(::texteCsv))
            for (x in d.mesures.sortedBy { it.debut }) for ((a, p, i) in lignes(x)) {
                while (reperes.isNotEmpty() && reperes.firstKey() < a / 1_000) reperes.pollFirstEntry().let { repere(it.key * 1_000, it.value) }
                val v = m.map { p.colonnes[it.pid]?.get(i)?.let { v -> String.format(Locale.FRENCH, "%.${it.decimales}f", v) }.orEmpty() }
                val r = reperes.remove(a / 1_000)
                if (r != null || v.any { it.isNotEmpty() }) repere(a, r.orEmpty(), v)
            }
            for ((s, r) in reperes) repere(s * 1_000, r)
        }
    }
    private fun reperesPossibles(d: DossierGarage) = !d.codes.isNullOrEmpty() || d.moments.isNotEmpty()

    /** Un texte sûr dans un CSV : ni formule (`=`, `+`, `-`, `@` en tête), ni séparateur, ni retour à la ligne qui débordent. */
    fun texteCsv(s: String): String {
        val net = s.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim()
        val sur = if (net.firstOrNull() in setOf('=', '+', '-', '@')) "'$net" else net
        return if (sur.any { it == ';' || it == '"' || it == ',' }) "\"${sur.replace("\"", "\"\"")}\"" else sur
    }
    private fun format(f: String, a: Long, zone: ZoneId) = FORMATS.getOrPut(f) { DateTimeFormatter.ofPattern(f, Locale.FRENCH) }.format(Instant.ofEpochMilli(a).atZone(zone))
    private val FORMATS = java.util.concurrent.ConcurrentHashMap<String, DateTimeFormatter>()
}
