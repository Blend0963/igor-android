package work.igor.voiture.igor

import work.igor.voiture.Trajet
import work.igor.commun.guidage.frise.Mots
import work.igor.voiture.obd.DtcDescriptions
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Ce qu'Igor garde d'un démarrage de l'application à l'autre : les derniers creux au démarreur, les jours des
 * démarrages faibles, l'entretien déjà dit, les codes déjà dits. Rien d'autre (ni position ni heure précise).
 */
data class MemoireIgor(
    /** Du plus ancien au plus récent, [Declencheurs.CREUX_GARDES] au plus. */
    val creux: List<Double> = emptyList(),
    val joursFaibles: List<Long> = emptyList(),
    val jourEntretien: Long? = null,
    val entretienReporteJusqua: Long? = null,
    val codesDits: List<String> = emptyList(),
) {
    fun ecrit(): String = listOf(
        "creux=" + creux.joinToString(",") { "%.2f".format(Locale.ROOT, it) },
        "faibles=" + joursFaibles.joinToString(","),
        "entretien=" + (jourEntretien?.toString() ?: ""),
        "report=" + (entretienReporteJusqua?.toString() ?: ""),
        "codes=" + codesDits.joinToString(","),
    ).joinToString(";")

    companion object {
        private val CODE = Regex("^[PCBU][0-9A-F]{4}$")

        /** Le texte de [ecrit] ; ce qui est illisible est oublié. */
        fun lit(texte: String?): MemoireIgor {
            if (texte.isNullOrBlank()) return MemoireIgor()
            val c = texte.split(';').mapNotNull { x -> x.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            fun liste(n: String) = c[n].orEmpty().split(',').filter { it.isNotBlank() }
            return MemoireIgor(
                creux = liste("creux").mapNotNull { it.toDoubleOrNull() }.filter { it in 3.0..16.0 }.takeLast(Declencheurs.CREUX_GARDES),
                joursFaibles = liste("faibles").mapNotNull { it.toLongOrNull() }.takeLast(20),
                jourEntretien = c["entretien"]?.toLongOrNull(),
                entretienReporteJusqua = c["report"]?.toLongOrNull(),
                codesDits = liste("codes").filter { CODE.matches(it) }.takeLast(Declencheurs.CODES_GARDES),
            )
        }
    }
}

/**
 * Les déclencheurs locaux du croquis 69 (ceux que l'autoradio décide seul, sans réseau ni modèle) : défaut moteur
 * apparu, eau qui chauffe, tension de charge, bilan du matin (batterie au démarrage, entretien, pluie), pause,
 * carburant bas et station la moins chère sur la route, pluie en roulant, 0-100, bilan d'arrivée.
 *
 * Les autres lignes du tableau (consommation anormale, rendez-vous et heure de départ, messages de la maison) viennent
 * du site par l'événement `igor` ([MessagesSite]). Les seuils sont ceux proposés par le croquis : à valider sur la
 * vraie voiture.
 */
class Declencheurs(memoire: MemoireIgor = MemoireIgor()) {
    var memoire: MemoireIgor = memoire
        private set

    /** Tout ce qui était gardé s'en va (l'appareil est oublié). */
    fun oublie() { memoire = MemoireIgor() }

    private var codesBase: Set<String>? = null
    private val eau = ArrayDeque<Pair<Long, Double>>()
    private var eauDite: Double? = null
    private var basseDepuis: Long? = null
    private var hauteDepuis: Long? = null
    private var chargeDite = false
    private val matinsVus = HashSet<Long>()
    private val trajetsActifs = HashSet<Long>()
    private val arrivees = HashSet<Long>()
    private val zero100 = HashMap<Long, Double>()
    private var debutConduite: Long? = null
    private var arretDepuis: Long? = null
    private var pauses = 0
    private var dernierePause: Long? = null
    private var carburantDit = false
    private val pluiesDites = HashSet<String>()

    /** « Plus tard » sur l'entretien : redit dans une semaine. */
    fun reporteEntretien(jour: Long) {
        memoire = memoire.copy(entretienReporteJusqua = jour + ENTRETIEN_REPORT_JOURS)
    }

    /** Les messages nés de cette entrée (souvent aucun). La discrétion est l'affaire d'[IgorRoute]. */
    fun observe(e: EntreeIgor, r: ReglagesIgor): List<MessageIgor> {
        val sortie = ArrayList<MessageIgor>()
        defauts(e, sortie)
        eau(e, sortie)
        charge(e, sortie)
        matin(e, r, sortie)
        zeroCent(e, sortie)
        arrivee(e, sortie)
        pauseEtCarburant(e, r, sortie)
        pluie(e, sortie)
        return sortie
    }

    // ── Défaut moteur apparu ──
    private fun defauts(e: EntreeIgor, s: MutableList<MessageIgor>) {
        val lus = e.codes ?: return
        val codes = lus.map { it.code }.toSet()
        val base = codesBase
        codesBase = (base ?: emptySet()) + codes
        if (base == null) return
        for (c in lus.distinctBy { it.code }) {
            if (c.code in base || c.code in memoire.codesDits) continue
            memoire = memoire.copy(codesDits = (memoire.codesDits + c.code).takeLast(CODES_GARDES))
            val desc = c.description.ifBlank { DtcDescriptions.describe(c.code) }
            val grave = estGrave(c.code)
            s += MessageIgor(
                cle = "defaut:${c.code}", urgence = Urgence.Alerte, sorte = SorteIgor.Alerte,
                // Sans gravité connue : la carte du bas montre le code (croquis 245), Igor le dit et ne prend pas le milieu.
                forme = if (grave) Forme.Alerte else Forme.Bulle,
                titre = coupe("Défaut moteur ${c.code}" + if (grave) " · arrêtez-vous dès que possible" else ""),
                lignes = listOf(
                    LigneIgor(PictoIgor.Moteur, Ton.Alerte, "${c.code} : $desc"),
                    LigneIgor(PictoIgor.Info, Ton.Neutre, if (grave) "Arrêtez-vous dès que possible, puis faites contrôler la voiture." else "À faire voir par un garage."),
                ),
                phrase = if (grave) "Attention, défaut moteur grave : ${Mots.minuscule(desc)}. Arrêtez-vous dès que possible."
                else "Défaut moteur : ${Mots.minuscule(desc)}. À faire voir par un garage.",
                actions = listOf(ActionIgor.JaiCompris), cree = e.maintenant, expire = e.maintenant + ALERTE_VIE_MS, grave = grave,
                pied = "voyant moteur",
            )
        }
    }

    // ── Température d'eau ──
    private fun eau(e: EntreeIgor, s: MutableList<MessageIgor>) {
        val t = e.eauC ?: return
        val a = e.maintenant
        eau.addLast(a to t)
        while (eau.isNotEmpty() && eau.first().first < a - EAU_FENETRE_MS) eau.removeFirst()
        val avant = eau.lastOrNull { it.first <= a - EAU_HAUSSE_MS }?.second
        val hausse = avant != null && t - avant >= EAU_HAUSSE_C
        if (t < EAU_REARME_C) eauDite = null
        val chaude = (t > EAU_ALERTE_C && hausse) || t >= EAU_ALERTE_FORTE_C
        val dite = eauDite
        if (!chaude || (dite != null && t < dite + EAU_REDIT_C)) return
        eauDite = t
        val d = t.roundToInt()
        val maintenant = t >= EAU_ARRET_C
        s += MessageIgor(
            cle = "eau:$d", urgence = Urgence.Alerte, sorte = SorteIgor.Alerte, forme = Forme.Alerte,
            titre = if (maintenant) "Le moteur chauffe. Arrêtez-vous maintenant." else "Le moteur chauffe. Arrêtez-vous dès que possible.",
            lignes = listOf(
                LigneIgor(PictoIgor.Thermometre, Ton.Alerte, "Eau $d °C" + if (hausse) " et en hausse" else ""),
                LigneIgor(PictoIgor.Info, Ton.Neutre, "À l'arrêt : laisser tourner 1 min, puis couper. Ne pas ouvrir le bouchon chaud."),
            ),
            phrase = "Attention, le moteur chauffe : $d degrés" + (if (hausse) ", en hausse. " else ". ") +
                if (maintenant) "Arrêtez-vous maintenant." else "Arrêtez-vous dès que possible.",
            actions = listOf(ActionIgor.JaiCompris), cree = a, expire = a + ALERTE_VIE_MS, grave = true, pied = "reste affiché",
        )
    }

    // ── Tension de charge ──
    private fun charge(e: EntreeIgor, s: MutableList<MessageIgor>) {
        val v = e.tensionV
        if (!e.moteurTourne || v == null) { basseDepuis = null; hauteDepuis = null; return }
        val a = e.maintenant
        basseDepuis = if (v < CHARGE_BASSE_V) basseDepuis ?: a else null
        hauteDepuis = if (v > CHARGE_HAUTE_V) hauteDepuis ?: a else null
        if (chargeDite) return
        val basse = basseDepuis?.let { a - it >= CHARGE_DUREE_MS } == true
        val haute = hauteDepuis?.let { a - it >= CHARGE_DUREE_MS } == true
        if (!basse && !haute) return
        chargeDite = true
        val volts = Mots.virgule(v, 1)
        s += MessageIgor(
            cle = "charge:${if (basse) "basse" else "haute"}:$a", urgence = Urgence.Alerte, sorte = SorteIgor.Alerte, forme = Forme.Alerte,
            titre = if (basse) "La batterie ne se charge plus." else "Tension de charge trop haute.",
            lignes = listOf(
                LigneIgor(PictoIgor.Batterie, Ton.Alerte, "$volts V moteur tournant"),
                LigneIgor(PictoIgor.Info, Ton.Neutre, "À faire voir rapidement (alternateur, courroie)."),
            ),
            phrase = if (basse) "Attention, la batterie ne se charge plus : $volts volts moteur tournant. À faire voir rapidement."
            else "Attention, tension de charge trop haute : $volts volts. À faire voir rapidement.",
            actions = listOf(ActionIgor.JaiCompris), cree = a, expire = a + ALERTE_VIE_MS,
        )
    }

    // ── Bilan du matin : batterie au démarrage, entretien, pluie ; seulement s'il y a quelque chose à dire ──
    private fun matin(e: EntreeIgor, r: ReglagesIgor, s: MutableList<MessageIgor>) {
        val tr = e.trajet ?: return
        if (!tr.active || tr.paused || tr.id in matinsVus) return
        if (tr.crankVoltage == null && e.maintenant - tr.startMs < ATTENTE_CREUX_MS) return
        matinsVus += tr.id
        val dire = ArrayList<LigneIgor>()
        val phrases = ArrayList<String>()
        var titre = "Bonjour. Tout est prêt pour partir."
        var urgence = Urgence.Info
        var batterieOk: LigneIgor? = null

        val creux = tr.crankVoltage
        if (creux != null) {
            val hist = memoire.creux
            val med = if (hist.size >= CREUX_MIN_HISTOIRE) mediane(hist) else null
            val faible = creux < CREUX_ABSOLU_V || (med != null && creux < med - CREUX_ECART_V)
            if (faible) {
                val jours = memoire.joursFaibles.filter { it > e.jour - SEMAINE_JOURS } + e.jour
                memoire = memoire.copy(joursFaibles = jours.takeLast(20))
                if (jours.size == 1 || jours.size == FAIBLES_REDIT) {
                    dire += LigneIgor(PictoIgor.Batterie, Ton.Conseil, "${Mots.virgule(creux, 1)} V au démarrage" + (med?.let { " · d'habitude ${Mots.virgule(it, 1)} V" } ?: " : batterie faible"))
                    if (jours.size == FAIBLES_REDIT) dire += LigneIgor(PictoIgor.Historique, Ton.Neutre, "Troisième démarrage faible cette semaine")
                    phrases += "La batterie faiblit : ${Mots.virgule(creux, 1)} volts au démarrage. À faire tester."
                    titre = "La batterie faiblit : à faire tester."
                    urgence = Urgence.Conseil
                }
            } else if (med != null) {
                batterieOk = LigneIgor(PictoIgor.Batterie, Ton.Bon, "Batterie : ${Mots.virgule(creux, 1)} V au démarrage, comme d'habitude")
            }
            memoire = memoire.copy(creux = (hist + creux).takeLast(CREUX_GARDES))
        }

        val report = memoire.entretienReporteJusqua
        val dues = e.echeances.filter { (it.resteKm != null && it.resteKm < ENTRETIEN_KM) || (it.resteJours != null && it.resteJours < ENTRETIEN_JOURS) }
        if (dues.isNotEmpty() && memoire.jourEntretien != e.jour && (report == null || e.jour >= report)) {
            memoire = memoire.copy(jourEntretien = e.jour)
            for (d in dues.take(2)) {
                val (ecrit, dit) = echeance(d)
                dire += LigneIgor(PictoIgor.Entretien, Ton.Conseil, ecrit)
                phrases += dit
            }
        }

        val p = e.pluie
        if (p != null && p.cle !in pluiesDites) {
            pluiesDites += p.cle
            dire += LigneIgor(PictoIgor.Pluie, Ton.Info, "Pluie vers ${p.heure} sur le trajet")
            phrases += "Pluie vers ${p.heure} sur le trajet."
        }

        val a = e.maintenant
        if (dire.isEmpty()) {
            if (r.niveau == NiveauIgor.Bavard) s += MessageIgor(
                cle = "matin:${tr.id}", urgence = Urgence.Info, sorte = SorteIgor.Bilan, forme = Forme.Bulle, titre = "Tout est prêt.",
                cree = a, expire = a + MATIN_VIE_MS, aLArret = true, quand = "au démarrage",
            )
            return
        }
        val lignes = listOfNotNull(batterieOk) + dire
        val debut = if (urgence == Urgence.Conseil) "" else "Bonjour. " + if (batterieOk != null) "Batterie normale. " else ""
        s += MessageIgor(
            cle = "matin:${tr.id}", urgence = urgence, sorte = if (urgence == Urgence.Conseil) SorteIgor.Conseil else SorteIgor.Bilan,
            forme = Forme.Encart, titre = titre, lignes = lignes.take(4), phrase = debut + phrases.joinToString(" "),
            actions = if (dues.isNotEmpty()) listOf(ActionIgor.PlusTard, ActionIgor.Compris) else listOf(ActionIgor.Compris),
            cree = a, expire = a + MATIN_VIE_MS, aLArret = true, quand = "au démarrage",
        )
    }

    private fun echeance(d: EcheanceIgor): Pair<String, String> {
        val km = d.resteKm; val j = d.resteJours
        return when {
            (km != null && km <= 0) || (j != null && j <= 0) -> "${d.nom} : échéance dépassée" to "${d.nom} : l'échéance est dépassée."
            km != null && km < ENTRETIEN_KM -> "${d.nom} dans ${km.roundToInt()} km" to "${d.nom} dans ${km.roundToInt()} kilomètres."
            else -> "${d.nom} dans ${j!!.roundToInt()} jours" to "${d.nom} dans ${j.roundToInt()} jours."
        }
    }

    // ── 0-100 fait ──
    private fun zeroCent(e: EntreeIgor, s: MutableList<MessageIgor>) {
        val tr = e.trajet ?: return
        if (!tr.active || tr.paused) return
        trajetsActifs += tr.id
        val t = tr.zeroTo100Seconds ?: return
        if (zero100[tr.id] == t) return
        zero100[tr.id] = t
        val record = tr.best0to100Seconds?.let { t <= it } == true
        s += MessageIgor(
            cle = "zero100:${tr.id}:$t", urgence = Urgence.Info, sorte = SorteIgor.Bilan, forme = Forme.Bulle,
            titre = "0-100 en ${Mots.virgule(t, 1)} s", pied = if (record) "votre meilleur" else "",
            cree = e.maintenant, expire = e.maintenant + ZERO100_VIE_MS,
        )
    }

    // ── Bilan d'arrivée ──
    private fun arrivee(e: EntreeIgor, s: MutableList<MessageIgor>) {
        val tr = e.trajet ?: return
        if ((tr.active && !tr.paused) || tr.id !in trajetsActifs || tr.id in arrivees) return
        arrivees += tr.id
        if (tr.distanceKm < BILAN_KM_MIN) return
        s += bilan(tr, e.maintenant)
    }

    private fun bilan(tr: Trajet, a: Long): MessageIgor {
        val souple = tr.ecoScore >= SOUPLE_SCORE
        val l100 = tr.litresPer100Km
        val lignes = ArrayList<LigneIgor>()
        if (l100 != null) lignes += LigneIgor(PictoIgor.Carburant, Ton.Bon, "${Mots.virgule(l100, 1)} L/100 · ${Mots.virgule(tr.fuelLitres, 1)} L")
        val z = tr.zeroTo100Seconds
        if (z != null) lignes += LigneIgor(PictoIgor.Chrono, Ton.Conduite, "0-100 : ${Mots.virgule(z, 1)} s" + (tr.best0to100Seconds?.let { " · votre meilleur : ${Mots.virgule(it, 1)} s" } ?: ""))
        val freins = when (tr.harshBrakings) { 0 -> ""; 1 -> " · 1 freinage fort"; else -> " · ${tr.harshBrakings} freinages forts" }
        lignes += LigneIgor(PictoIgor.Trajet, Ton.Neutre, "${Mots.virgule(tr.distanceKm, 1)} km · ${Mots.duree(Mots.minutes(tr.durationSeconds))} · éco ${tr.ecoScore}/100$freins")
        val debut = if (souple) "Trajet souple" else "Trajet terminé"
        val phrase = buildString {
            append(debut)
            if (l100 != null) append(", ${Mots.virgule(l100, 1)} litres aux cent")
            append(".")
            if (z != null) append(" 0 à 100 en ${Mots.virgule(z, 1)} secondes.")
        }
        return MessageIgor(
            cle = "arrivee:${tr.id}", urgence = Urgence.Info, sorte = SorteIgor.Bilan, forme = Forme.Encart, titre = "$debut.",
            lignes = lignes, phrase = phrase, actions = listOf(ActionIgor.VoirCarnet, ActionIgor.Fermer),
            cree = a, expire = a + BILAN_VIE_MS, toutDeSuite = true, arrivee = true, quand = "à l'arrivée", pied = "détail au carnet",
        )
    }

    // ── Pause et carburant (réunis quand une aire convient) ──
    private fun pauseEtCarburant(e: EntreeIgor, r: ReglagesIgor, s: MutableList<MessageIgor>) {
        val a = e.maintenant
        val roule = e.moteurTourne && (e.vitesseKmh ?: 0.0) > ROULE_KMH
        if (roule) {
            val arret = arretDepuis
            if (arret != null && a - arret >= PAUSE_ARRET_MS) { debutConduite = null; pauses = 0; dernierePause = null }
            arretDepuis = null
            if (debutConduite == null) debutConduite = a
        } else if (arretDepuis == null) arretDepuis = a

        val debut = debutConduite
        val pauseDue = roule && debut != null && a - debut >= PAUSE_CONDUITE_MS && pauses < PAUSES_MAX &&
            dernierePause.let { it == null || a - it >= PAUSE_ECART_MS }
        val auto = e.autonomieKm
        if (auto != null && auto > CARBURANT_BAS_KM + CARBURANT_REARME_KM) carburantDit = false
        val carburantDu = auto != null && auto < CARBURANT_BAS_KM && !carburantDit
        val station = if (auto != null) choisit(e.stations, r.detourStationMin, auto) else null

        if (pauseDue) {
            pauses++
            dernierePause = a
            val depuis = Mots.duree(((a - debut!!) / 60_000L).toInt())
            val conduite = LigneIgor(PictoIgor.Cafe, Ton.Conseil, "Vous roulez depuis $depuis sans pause")
            if (carburantDu && station != null) {
                carburantDit = true
                s += MessageIgor(
                    cle = "pause:$pauses:$a", urgence = Urgence.Conseil, sorte = SorteIgor.Conseil, forme = Forme.Encart,
                    titre = "${heures(a - debut)} de route : pause et plein au même endroit",
                    lignes = listOf(conduite, ligneStation(station)),
                    phrase = "${heuresDites(a - debut)} de route. ${station.nom}, dans ${km(station.distanceKm)} kilomètres, a le ${station.carburant} le moins cher : je vous y guide ?",
                    actions = listOf(ActionIgor.GuiderAire, ActionIgor.PlusTard), cree = a, expire = a + CONSEIL_VIE_MS,
                    pied = "autonomie ${auto!!.roundToInt()} km", station = station,
                )
                return
            }
            s += MessageIgor(
                cle = "pause:$pauses:$a", urgence = Urgence.Conseil, sorte = SorteIgor.Conseil, forme = Forme.Encart,
                titre = "${heures(a - debut)} de route : une pause ?", lignes = listOf(conduite),
                phrase = "${heuresDites(a - debut)} de route. Une pause vous ferait du bien.",
                actions = listOf(ActionIgor.PlusTard, ActionIgor.Compris), cree = a, expire = a + CONSEIL_VIE_MS,
            )
        }
        if (!carburantDu) return
        carburantDit = true
        val reste = auto!!.roundToInt()
        s += if (station != null) MessageIgor(
            cle = "carburant:$a", urgence = Urgence.Conseil, sorte = SorteIgor.Conseil, forme = Forme.Encart,
            titre = "${station.carburant.replaceFirstChar { it.uppercase() }} bas : " + if (station.detourMin <= 0.5) "la station la moins chère est sur votre route" else "la moins chère à ${station.detourMin.roundToInt()} min de détour",
            lignes = listOf(ligneStation(station)),
            phrase = "Carburant bas. ${station.nom}, dans ${km(station.distanceKm)} kilomètres, a le ${station.carburant} le moins cher : je vous y guide ?",
            actions = listOf(ActionIgor.GuiderStation, ActionIgor.PlusTard), cree = a, expire = a + CONSEIL_VIE_MS,
            pied = "autonomie $reste km", station = station,
        ) else MessageIgor(
            cle = "carburant:$a", urgence = Urgence.Conseil, sorte = SorteIgor.Conseil, forme = Forme.Encart,
            titre = "Autonomie $reste km : pensez au plein.", lignes = listOf(LigneIgor(PictoIgor.Carburant, Ton.Conseil, "Il reste environ $reste km")),
            phrase = "Autonomie $reste kilomètres. Pensez au plein.", actions = listOf(ActionIgor.Compris), cree = a, expire = a + CONSEIL_VIE_MS,
        )
    }

    private fun ligneStation(st: StationRoute) = LigneIgor(
        PictoIgor.Carburant, Ton.Bon,
        "${st.nom} · dans ${km(st.distanceKm)} km" + (if (st.detourMin > 0.5) " · +${st.detourMin.roundToInt()} min" else "") + " · ${Mots.virgule(st.prixEur, 3)} €",
    )

    // ── Pluie en roulant ──
    private fun pluie(e: EntreeIgor, s: MutableList<MessageIgor>) {
        val p = e.pluie ?: return
        if (p.cle in pluiesDites || !e.moteurTourne) return
        pluiesDites += p.cle
        s += MessageIgor(
            cle = "pluie:${p.cle}", urgence = Urgence.Info, sorte = SorteIgor.Conseil, forme = Forme.Bulle,
            titre = "Pluie sur votre trajet vers ${p.heure}", pied = p.dansKm?.let { "dans ${km(it)} km" } ?: "",
            cree = e.maintenant, expire = e.maintenant + PLUIE_VIE_MS,
        )
    }

    companion object {
        const val EAU_ALERTE_C = 105.0
        const val EAU_ALERTE_FORTE_C = 115.0
        const val EAU_ARRET_C = 118.0
        const val EAU_REDIT_C = 5.0
        const val EAU_REARME_C = 100.0
        /** « En hausse » : un degré de plus qu'il y a une minute (50 s au moins). */
        const val EAU_HAUSSE_C = 1.0
        const val EAU_HAUSSE_MS = 50_000L
        const val EAU_FENETRE_MS = 180_000L

        const val CHARGE_BASSE_V = 12.8
        const val CHARGE_HAUTE_V = 15.2
        const val CHARGE_DUREE_MS = 60_000L

        const val CREUX_ABSOLU_V = 9.6
        const val CREUX_ECART_V = 0.6
        const val CREUX_MIN_HISTOIRE = 3
        const val CREUX_GARDES = 10
        const val FAIBLES_REDIT = 3
        const val SEMAINE_JOURS = 7
        const val ATTENTE_CREUX_MS = 20_000L

        const val ENTRETIEN_KM = 1_000.0
        const val ENTRETIEN_JOURS = 30.0
        const val ENTRETIEN_REPORT_JOURS = 7

        const val PAUSE_CONDUITE_MS = 2 * 3_600_000L
        const val PAUSE_ARRET_MS = 15 * 60_000L
        const val PAUSE_ECART_MS = 30 * 60_000L
        const val PAUSES_MAX = 2
        const val ROULE_KMH = 3.0

        const val CARBURANT_BAS_KM = 100.0
        const val CARBURANT_REARME_KM = 50.0

        const val BILAN_KM_MIN = 3.0
        const val SOUPLE_SCORE = 80
        const val CODES_GARDES = 50

        const val ALERTE_VIE_MS = 15 * 60_000L
        const val CONSEIL_VIE_MS = 15 * 60_000L
        const val MATIN_VIE_MS = 10 * 60_000L
        const val BILAN_VIE_MS = 10 * 60_000L
        const val PLUIE_VIE_MS = 30 * 60_000L
        const val ZERO100_VIE_MS = 2 * 60_000L

        /** Les défauts qui disent « arrêtez-vous » : surchauffe, ratés d'allumage, pression d'huile, fuite de carburant. */
        private val GRAVES = setOf("P0217", "P0218", "P0093") + (300..312).map { "P0%03d".format(it) } + (520..524).map { "P0%03d".format(it) }
        fun estGrave(code: String) = code in GRAVES

        /** La moins chère des stations atteignables dont le détour est accepté ; null s'il n'y en a pas. */
        fun choisit(stations: List<StationRoute>?, detourMin: Int, autonomieKm: Double): StationRoute? =
            stations?.filter { it.detourMin <= detourMin + 0.01 && it.distanceKm < autonomieKm }?.minByOrNull { it.prixEur }

        private fun mediane(l: List<Double>): Double = l.sorted().let { if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2 }
        private fun km(d: Double): String = if (d < 10) Mots.virgule(d, 1).removeSuffix(",0") else d.roundToInt().toString()
        private fun heures(ms: Long): String = "${(ms / 3_600_000L)} h"
        private fun heuresDites(ms: Long): String = when (val h = (ms / 3_600_000L).toInt()) { 2 -> "Deux heures"; 3 -> "Trois heures"; 4 -> "Quatre heures"; else -> "$h heures" }
        private fun coupe(t: String) = if (t.length <= MessagesSite.TITRE_MAX) t else t.take(MessagesSite.TITRE_MAX - 1) + "…"
    }
}
