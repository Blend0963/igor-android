package work.igor.commun.voiture

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Le ton d'une ligne : [NEUTRE] ne juge pas. */
enum class Ton { BON, ATTENTION, NEUTRE }

/** Une ligne « Voiture » d'un trajet, ou de « Avant contrôle » ; [cle] choisit l'icône. */
data class LigneVoiture(val cle: String, val nom: String, val detail: String, val valeur: String, val ton: Ton)

/** Les mots de la santé de la voiture (croquis 245). Rien n'y est conclu que la voiture n'ait dit. */
object MotsSante {
    private val FR = Locale.FRENCH
    private const val FINE = '\u202f'

    fun nombre(v: Double, d: Int = 0): String {
        val s = String.format(FR, "%.${d}f", if (abs(v) < 0.5 / Math.pow(10.0, d.toDouble())) 0.0 else v)
        val entier = s.substringBefore(','); val signe = if (entier.startsWith("-")) "-" else ""
        val coupe = entier.removePrefix("-").reversed().chunked(3).joinToString(FINE.toString()).reversed()
        return signe + coupe + if (d > 0) "," + s.substringAfter(',') else ""
    }
    fun mesure(v: Double, unite: String, d: Int = 0): String = nombre(v, d) + if (unite.isEmpty()) "" else if (unite == "°") "°" else "\u00a0$unite"
    fun heure(a: Long, zone: ZoneId): String = DateTimeFormatter.ofPattern("HH:mm", FR).format(Instant.ofEpochMilli(a).atZone(zone))
    private fun date(a: Long, zone: ZoneId) = Instant.ofEpochMilli(a).atZone(zone).toLocalDate()
    /** « 28 déc. », avec l'année si ce n'est plus celle de [t]. */
    fun jour(a: Long, t: Long, zone: ZoneId): String = date(a, zone).let { d -> "${if (d.dayOfMonth == 1) "1er" else d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, FR)}" + if (d.year != date(t, zone).year) " ${d.year}" else "" }
    fun jourLong(a: Long, zone: ZoneId): String = date(a, zone).let { d -> "${if (d.dayOfMonth == 1) "1er" else d.dayOfMonth} ${d.month.getDisplayName(TextStyle.FULL, FR)} ${d.year}" }
    fun quand(a: Long, t: Long, zone: ZoneId): String = "${jour(a, t, zone)}, ${heure(a, zone)}"
    private fun min(v: Double): String = ResumeTrajet.duree((v * 60_000).roundToLong())
    private fun pluriel(n: Int, un: String, des: String) = if (n < 2) un else des

    /** Une ligne par sujet que la voiture a donné, dans l'ordre du croquis. */
    fun lignes(r: ReleveTrajet): List<LigneVoiture> = buildList {
        val conduite = listOfNotNull(
            r.freinages?.let { if (it == 0) "aucun freinage brusque" else "$it ${pluriel(it, "freinage brusque", "freinages brusques")}" },
            r.ralentiMin?.takeIf { it >= 1 }?.let { "${min(it)} au ralenti" },
        )
        if (r.eco != null || conduite.isNotEmpty()) add(LigneVoiture("conduite", "Conduite", conduite.joinToString(" · "), r.eco?.let { "éco ${it.roundToInt()}" }.orEmpty(), if ((r.eco ?: 0.0) >= 70) Ton.BON else Ton.NEUTRE))
        val s = r.resume
        if (s?.eauMax != null || s?.montee != null) {
            val m = s.eauMax
            add(LigneVoiture("eau", "Eau", listOfNotNull(s.montee?.let { "80° en ${min(it)}" }, m?.let { "au plus haut ${it.roundToInt()}°" }).joinToString(" · "),
                when { m == null || m < 75 -> ""; m <= 105 -> "normale"; else -> "élevée" }, when { m == null || m < 75 -> Ton.NEUTRE; m <= 105 -> Ton.BON; else -> Ton.ATTENTION }))
        }
        if (r.creux != null || s?.charge != null) {
            val basse = (r.creux ?: 12.0) < 9.6 || (s?.charge ?: 14.0) < 13.3; val haute = (s?.charge ?: 14.0) > 15.0
            add(LigneVoiture("batterie", "Batterie", listOfNotNull(r.creux?.let { "${mesure(it, "V", 1)} au démarrage" }, s?.charge?.let { "${mesure(it, "V", 1)} en charge" }).joinToString(" · "),
                if (basse) "basse" else if (haute) "élevée" else "normale", if (basse || haute) Ton.ATTENTION else Ton.BON))
        }
        s?.turboMax?.let { add(LigneVoiture("turbo", "Turbo", "au plus haut" + (s.turboRegime?.let { t -> ", vers ${nombre((t / 100).roundToInt() * 100.0)} tr/min" }.orEmpty()), mesure(it, "bar", 2), Ton.NEUTRE)) }
        s?.fap?.let { add(LigneVoiture("filtre", "Filtre à particules", "${if (it < 1) "moins d'une minute" else min(it)} à plus de 60 km/h, moteur chaud", if (it >= 20) "favorable" else "", if (it >= 20) Ton.BON else Ton.NEUTRE)) }
    }

    /** [etendue] : la hauteur minimale de sa petite courbe, pour qu'une mesure stable s'y dessine plate. */
    class SujetTendance(val nom: String, val unite: String, val decimales: Int, val sujet: String, val etendue: Double)
    private val SUJETS = mapOf(
        "demarrage" to SujetTendance("Démarrage", "V", 1, "Batterie, plus %s au démarrage", 2.0),
        "charge" to SujetTendance("Charge", "V", 1, "Charge de la batterie, plus %s", 2.0),
        "montee" to SujetTendance("Montée en température", "min", 0, "Montée en température, plus %s", 12.0),
        "turbo" to SujetTendance("Turbo maximal", "bar", 2, "Turbo maximal, plus %s", 1.0),
        "air" to SujetTendance("Débit d'air maximal", "g/s", 0, "Débit d'air maximal, plus %s", 60.0),
    )
    fun sujet(cle: String): SujetTendance = SUJETS.getValue(cle)

    /** « 0,8 V de moins qu'en octobre », « stable », « encore peu de trajets ». */
    fun ecart(t: Tendance, maintenant: Long, zone: ZoneId): String = when (t.etat) {
        EtatTendance.PEU -> "encore peu de trajets"
        EtatTendance.STABLE -> "stable"
        EtatTendance.SURVEILLER -> {
            val s = sujet(t.cle); val e = t.ecart
            if (niveau(t) != null) niveau(t)!!
            else if (e == null) "à surveiller"
            else "${mesure(abs(e), s.unite, s.decimales)} de ${if (e < 0) "moins" else "plus"}" + t.reference?.let { r ->
                val d = date(r, zone); " qu'en ${d.month.getDisplayName(TextStyle.FULL, FR)}" + if (ChronoUnit.MONTHS.between(d, date(maintenant, zone)) >= 11) " ${d.year}" else ""
            }.orEmpty()
        }
    }

    /** Une tension trop basse ou trop haute sans avoir bougé : c'est son niveau qui est à dire, pas un écart nul. */
    private fun niveau(t: Tendance): String? {
        val v = t.valeurs.last().v; val e = t.ecart ?: 0.0
        return when {
            (t.cle == "demarrage" || t.cle == "charge" && v < 14) && e > -0.1 -> "basse"
            t.cle == "charge" && v >= 14 && e < 0.1 && e > -0.4 -> "élevée"
            else -> null
        }
    }

    private fun point(t: Tendance): String {
        niveau(t)?.let { return if (t.cle == "demarrage") "Tension $it au démarrage" else "Tension de charge $it" }
        val bas = (t.ecart ?: -1.0) < 0
        return sujet(t.cle).sujet.format(when (t.cle) { "demarrage", "charge" -> if (bas) "faible" else "forte"; "montee" -> if (bas) "courte" else "longue"; else -> if (bas) "bas" else "haut" })
    }

    /** Ce qui est à surveiller : les codes présents (ou le voyant seul), puis les mesures qui dérivent. */
    fun points(s: SanteVoiture): List<String> = buildList {
        s.diag?.codes?.forEach { add(listOf(it.code, it.description).filter(String::isNotEmpty).joinToString(" · ")) }
        if (s.diag?.voyant == true && s.diag.codes.isEmpty()) add("Voyant moteur allumé")
        s.tendances.filter { it.etat == EtatTendance.SURVEILLER }.forEach { add(point(it)) }
    }

    /** « 1 point à surveiller · batterie » ; « 2 points à surveiller » ; null : pas de quoi surveiller. */
    fun enBref(s: SanteVoiture): String? {
        val n = points(s).size
        if (n == 0) return null
        val quoi = s.diag?.codes?.firstOrNull()?.let { "code ${it.code}" } ?: if (s.diag?.voyant == true) "voyant moteur" else when (s.tendances.first { it.etat == EtatTendance.SURVEILLER }.cle) {
            "demarrage", "charge" -> "batterie"; "montee" -> "montée en température"; "air" -> "débit d'air"; else -> "turbo"
        }
        return "$n ${pluriel(n, "point", "points")} à surveiller" + if (n == 1) " · $quoi" else ""
    }

    /** La tête de la page. « Tout est stable » seulement si une mesure au moins a pu être comparée. */
    fun tete(s: SanteVoiture): LigneVoiture {
        val p = points(s)
        return when {
            p.isNotEmpty() -> LigneVoiture("alerte", "${p.size} ${pluriel(p.size, "point", "points")} à surveiller", p.first() + if (p.size > 1) " · et ${p.size - 1} ${pluriel(p.size - 1, "autre", "autres")}" else "", "", Ton.ATTENTION)
            s.tendances.any { it.etat == EtatTendance.STABLE } -> LigneVoiture("coche", "Tout est stable", if (s.diag == null) "" else "aucun code présent", "", Ton.BON)
            else -> LigneVoiture("courbe", "Encore peu de trajets", "La comparaison commence à dix trajets", "", Ton.NEUTRE)
        }
    }

    /** « 47 trajets · 3 mois ». */
    fun etendue(s: SanteVoiture, zone: ZoneId): String = listOfNotNull("${s.trajets} ${pluriel(s.trajets, "trajet", "trajets")}", periode(s, zone)).joinToString(" · ")
    fun periode(s: SanteVoiture, zone: ZoneId): String? = s.depuis?.let { d ->
        val m = ChronoUnit.MONTHS.between(date(d, zone), date(s.a, zone)); val j = ChronoUnit.DAYS.between(date(d, zone), date(s.a, zone))
        if (m >= 1) "$m mois" else "${j.coerceAtLeast(1)} ${pluriel(j.toInt(), "jour", "jours")}"
    }

    fun vehicule(s: SanteVoiture): String = listOfNotNull(s.vehicule ?: "Voiture", s.km?.let { "${nombre(it)}\u00a0km" }).joinToString(" · ")

    /** « dans 4 200 km ou 45 jours », « dépassé de 12 jours ». */
    fun reste(e: EcheanceVoiture): String {
        fun l(v: Double, u: String) = "${nombre(abs(v))} ${if (u == "jours" && abs(v) < 1.5) "jour" else u}"
        val passe = listOfNotNull(e.resteKm?.takeIf { it < 0 }?.let { l(it, "km") }, e.resteJours?.takeIf { it < 0 }?.let { l(it, "jours") })
        if (passe.isNotEmpty()) return "dépassé de ${passe.joinToString(" et ")}"
        val reste = listOfNotNull(e.resteKm?.let { l(it, "km") }, e.resteJours?.let { l(it, "jours") })
        return if (reste.isEmpty()) "" else "dans ${reste.joinToString(" ou ")}"
    }

    /** « 5 prêts sur 6 » et « Incomplet : filtre à particules ». */
    fun controles(l: List<ControleAntipollution>): Pair<String, String> {
        val manque = l.filterNot { it.pret }
        val n = l.size - manque.size
        return "$n ${pluriel(n, "prêt", "prêts")} sur ${l.size}" to if (manque.isEmpty()) "" else "${pluriel(manque.size, "Incomplet", "Incomplets")} : ${manque.joinToString(", ") { nomCourant(it.nom) }}"
    }
    /** « Filtre à particules » → « filtre à particules » ; « EGR » reste tel quel. */
    private fun nomCourant(n: String) = if (n.length > 1 && n[1].isLowerCase()) n.replaceFirstChar { it.lowercase() } else n

    /** L'effacement récent des codes explique des contrôles incomplets ; il ne dit rien d'un vieil effacement. */
    fun effacement(s: SanteVoiture, zone: ZoneId): String? {
        val d = s.diag ?: return null; val e = s.efface ?: return null
        if (d.controles.all { it.pret } || e > d.a || d.a - e > EFFACEMENT_MS) return null
        return "Codes effacés le ${jour(e, d.a, zone)}"
    }
    private const val EFFACEMENT_MS = 60 * 86_400_000L

    const val HORS_DE_VUE = "Non vus par cette page : freins, pneus, éclairage, direction, châssis, fumées"

    /** « Avant contrôle » : ce que la voiture a dit à sa dernière lecture, et l'échéance du carnet. */
    fun avantControle(s: SanteVoiture, zone: ZoneId): List<LigneVoiture> = buildList {
        s.diag?.let { d ->
            d.voyant?.let { add(LigneVoiture("alerte", "Voyant moteur", "", if (it) "allumé" else "éteint", if (it) Ton.ATTENTION else Ton.BON)) }
            for ((nom, attente) in listOf("Codes enregistrés" to false, "Codes en attente" to true)) {
                val l = d.codes.filter { it.attente == attente }
                add(LigneVoiture("codes", nom, l.joinToString("\n") { listOf(it.code, it.description).filter(String::isNotEmpty).joinToString(" · ") }, if (l.isEmpty()) "aucun" else "${l.size}", if (l.isEmpty()) Ton.BON else Ton.ATTENTION))
            }
            if (d.controles.isNotEmpty()) {
                val (combien, manque) = controles(d.controles)
                add(LigneVoiture("filtre", "Contrôles antipollution", listOfNotNull(manque.ifEmpty { null }, effacement(s, zone)).joinToString("\n"), combien, if (manque.isEmpty()) Ton.BON else Ton.ATTENTION))
            }
        }
        s.echeances.firstOrNull { it.nom.contains("contr", true) && it.nom.contains("techn", true) }?.let { e ->
            val r = reste(e)
            if (r.isNotEmpty()) add(LigneVoiture("calendrier", "Contrôle technique", r, "", when { r.startsWith("dépassé") || e.etat == "depasse" || e.etat == "bientot" -> Ton.ATTENTION; else -> Ton.NEUTRE }))
        }
    }
}
