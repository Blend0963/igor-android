package work.igor.voiture.ecrans

import androidx.compose.foundation.layout.size
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import work.igor.commun.montre.Alerte
import work.igor.voiture.CodeDefaut
import work.igor.voiture.Defauts
import work.igor.voiture.Effacement
import work.igor.voiture.EtatFile
import work.igor.voiture.EtatLiaison
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Mesure
import work.igor.voiture.SourceGps
import work.igor.voiture.Trajet
import work.igor.voiture.derive.Derive
import work.igor.voiture.envoi.ArretFile

/*
 * Ce que les écrans disent d'un état : des fonctions pures, sans Compose ni Android, essayées dans ReglesTest.
 * Aucune ne lit le réseau ni l'heure : tout est donné.
 */

/** Les mesures que les écrans connaissent par leur numéro (ceux de l'ancienne application). */
object Pids {
    const val CHARGE = 0x04
    const val EAU = 0x05
    const val COLLECTEUR = 0x0B
    /** La pression de l'air du dehors (kPa). */
    const val BAROMETRE = 0x33
    const val REGIME = 0x0C
    const val VITESSE = 0x0D
    const val ADMISSION = 0x0F
    const val DEBIT_AIR = 0x10
    /** Le niveau du réservoir (%). */
    const val CARBURANT = 0x2F
    const val RAMPE = 0x23
    const val LAMBDA = 0x24
    const val LAMBDA_BIS = 0x34
    const val TENSION_CALCULATEUR = 0x42
    const val COUPLE_REEL = 0x62
    const val COUPLE_REFERENCE = 0x63
    /** La tension lue par l'adaptateur (ATRV). */
    const val TENSION = 0x100
}

/** Les nombres et les heures, à la française. */
object Textes {
    private const val INSECABLE = ' '
    const val VIDE = "—"

    /** 123456 → « 123 456 ». */
    fun entier(v: Long): String {
        val s = abs(v).toString().reversed().chunked(3).joinToString(INSECABLE.toString()).reversed()
        return if (v < 0) "-$s" else s
    }
    fun entier(v: Int): String = entier(v.toLong())

    /** 55.94, 1 → « 55,9 » ; null ou non fini → « — ». */
    fun nombre(v: Double?, decimales: Int = 0): String {
        if (v == null || v.isNaN() || v.isInfinite()) return VIDE
        if (decimales <= 0) return entier(v.roundToLong())
        var facteur = 1L
        repeat(decimales) { facteur *= 10 }
        val n = (abs(v) * facteur).roundToLong()
        val signe = if (v < 0 && n != 0L) "-" else ""
        return signe + entier(n / facteur) + "," + (n % facteur).toString().padStart(decimales, '0')
    }

    /** « 17:00 ». */
    fun heure(ms: Long, zone: TimeZone): String {
        val c = Calendar.getInstance(zone).apply { timeInMillis = ms }
        return "%02d:%02d".format(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    }

    /** « 25/11 ». */
    fun jour(ms: Long, zone: TimeZone): String {
        val c = Calendar.getInstance(zone).apply { timeInMillis = ms }
        return "%02d/%02d".format(c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1)
    }

    /** « 2026-11-25 » → « 25/11 » ; autre chose : rendu tel quel. */
    fun jourDe(date: String): String {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(date) ?: return date
        return "${m.groupValues[3]}/${m.groupValues[2]}"
    }

    private val MOIS_LONGS = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")

    /** « en novembre », « en avril » ; mois illisible : « ce mois ». */
    fun enMois(mois: String?): String = mois?.substringAfter('-', "")?.toIntOrNull()?.let { MOIS_LONGS.getOrNull(it - 1) }?.let { "en $it" } ?: "ce mois"

    private val MOIS = listOf("janv", "févr", "mars", "avr", "mai", "juin", "juil", "août", "sept", "oct", "nov", "déc")

    /** « 2026-11 » → « nov ». */
    fun mois(mois: String): String = mois.substringAfter('-', "").toIntOrNull()?.let { MOIS.getOrNull(it - 1) } ?: mois

    /** « à l'instant », « il y a 12 s », « il y a 3 min », « il y a 2 h », « il y a 4 j » ; une heure dans le futur (horloge fausse) : « à l'instant ». */
    fun ilYA(a: Long, maintenant: Long): String {
        val s = (maintenant - a) / 1000
        return when {
            s < 2 -> "à l'instant"
            s < 60 -> "il y a $s s"
            s < 3600 -> "il y a ${s / 60} min"
            s < 86_400 -> "il y a ${s / 3600} h"
            else -> "il y a ${s / 86_400} j"
        }
    }
}

enum class Niveau { Ok, Surveiller, Alerte, Inconnu }

data class PointBilan(val nom: String, val detail: String, val niveau: Niveau, val mot: String)

data class BilanVu(val points: List<PointBilan>, val titre: String, val sousTitre: String) {
    val bons: Int get() = points.count { it.niveau == Niveau.Ok }
    val total: Int get() = points.size
    val niveau: Niveau
        get() = when {
            points.any { it.niveau == Niveau.Alerte } -> Niveau.Alerte
            points.all { it.niveau == Niveau.Ok } -> Niveau.Ok
            else -> Niveau.Surveiller
        }
}

/** Ce que la carte « Dernier trajet » montre : le trajet en cours s'il y en a un, sinon le dernier. */
data class TrajetVu(
    val enCours: Boolean, val titre: String, val droite: String,
    val distanceKm: Double?, val dureeMin: Double?, val litres: Double?, val eur: Double?, /** Faux : calculés par Igor. */ val reelle: Boolean = true,
)

data class PhraseFile(val texte: String, val niveau: Niveau)

object Regles {
    /** Les valeurs ne sont « en direct » qu'en lecture : sinon les écrans de conduite montrent un tiret, jamais une vieille vitesse. */
    fun enLecture(e: EtatVoiture): Boolean = e.liaison == EtatLiaison.Lecture

    fun valeur(e: EtatVoiture, pid: Int): Double? = if (enLecture(e)) e.mesures[pid]?.valeur else null

    /** La tension de bord : celle de l'adaptateur, sinon celle du calculateur. */
    fun tension(e: EtatVoiture): Double? = valeur(e, Pids.TENSION) ?: valeur(e, Pids.TENSION_CALCULATEUR)

    fun lambda(e: EtatVoiture): Double? = valeur(e, Pids.LAMBDA) ?: valeur(e, Pids.LAMBDA_BIS)

    /**
     * Le turbo en bar relatifs (`Derive.turboBar` : le collecteur moins le baromètre, sinon 101,3 kPa), jamais sous 0 :
     * au ralenti, le collecteur est un peu sous l'air du dehors.
     */
    fun turboBar(e: EtatVoiture): Double? = turboBar(e.mesures).takeIf { enLecture(e) }

    /** Le même, d'après des mesures seules (les courbes de la télémétrie). */
    fun turboBar(mesures: Map<Int, Mesure>): Double? = Derive.turboBar(Derive.valeurs(mesures))?.coerceAtLeast(0.0)

    /** La rampe d'injection en bar (la formule de l'original). */
    fun rampeBar(e: EtatVoiture): Double? = valeur(e, Pids.RAMPE)?.let { it / 100 }

    /** L'échelle du turbo : 2 bar relatifs. */
    const val TURBO_MAX_BAR = 2.0
    /** L'échelle de la rampe, comme l'original : 1 800 bar. */
    const val RAMPE_MAX_BAR = 1800.0

    /** La part de la jauge du turbo (0 à 1). */
    fun partTurbo(bar: Double?): Float = ((bar ?: 0.0) / TURBO_MAX_BAR).coerceIn(0.0, 1.0).toFloat()

    /** La part de la jauge de la rampe (0 à 1). */
    fun partRampe(bar: Double?): Float = ((bar ?: 0.0) / RAMPE_MAX_BAR).coerceIn(0.0, 1.0).toFloat()

    /**
     * Un chrono (0-100, 80-120) du trajet et le meilleur de la voiture : « 9,8 s · meilleur 8,9 » ; « 8,9 s · meilleur »
     * quand le trajet a fait le meilleur ; « meilleur 8,9 s » quand le trajet n'en a pas encore.
     */
    fun chrono(courant: Double?, meilleur: Double?): String {
        val c = courant?.let { Textes.nombre(it, 1) }
        val m = meilleur?.let { Textes.nombre(it, 1) }
        return when {
            c == null && m == null -> Textes.VIDE
            c == null -> "meilleur $m s"
            m == null -> "$c s"
            c == m -> "$c s · meilleur"
            else -> "$c s · meilleur $m"
        }
    }

    /** La musique montrée : celle qui joue sur l'autoradio, sinon celle qui joue sur le téléphone, sinon ce qu'il y a. */
    fun musique(locale: MusiqueVue?, telephone: MusiqueVue?): MusiqueVue? = when {
        locale?.joue == true -> locale
        telephone?.joue == true -> telephone
        else -> locale ?: telephone
    }

    /** Régime nul ou absent : le moteur est arrêté (la condition de l'effacement). */
    fun moteurTourne(e: EtatVoiture): Boolean = enLecture(e) && (e.mesures[Pids.REGIME]?.valeur ?: 0.0) > 0

    /** L'état de la liaison, en quelques mots. */
    fun phraseLiaison(l: EtatLiaison): String = when (l) {
        EtatLiaison.Arret -> "lecture arrêtée"
        EtatLiaison.Recherche -> "recherche de l'adaptateur"
        EtatLiaison.Connexion -> "connexion à l'adaptateur"
        EtatLiaison.Scan -> "découverte des mesures"
        EtatLiaison.Lecture -> "en lecture"
        EtatLiaison.AttenteMoteur -> "moteur coupé"
        EtatLiaison.Coupee -> "liaison coupée"
    }

    /** Le mot du bandeau, après le nom de la voiture : court (la place est comptée) : « prête », « en route », « recherche »… */
    fun phraseBandeau(e: EtatVoiture): String = when (e.liaison) {
        EtatLiaison.Lecture -> when {
            (e.mesures[Pids.VITESSE]?.valeur ?: 0.0) >= 1 -> "en route"
            moteurTourne(e) -> "moteur tournant"
            else -> "prête"
        }
        EtatLiaison.Arret -> "à l'arrêt"
        EtatLiaison.Recherche -> "recherche"
        EtatLiaison.Connexion -> "connexion"
        EtatLiaison.Scan -> "découverte"
        else -> phraseLiaison(e.liaison)
    }

    /**
     * Les coupes propres de la météo du bandeau, de la plus courte à la plus longue : « 12 °C », « 12 °C · couvert »,
     * « 12 °C · couvert · pluie vers 15 h ». Le bandeau montre la plus longue qui tient ([coupeMeteo]).
     */
    fun coupesMeteo(t: String?): List<String> {
        val morceaux = t.orEmpty().split(SEPARATEUR).map { it.trim() }.filter { it.isNotEmpty() }
        return morceaux.indices.map { morceaux.take(it + 1).joinToString(SEPARATEUR) }
    }

    /** Laquelle des coupes montrer, d'après leurs [largeurs] et la [place] : la plus longue qui tient, sinon la plus courte ; -1 sans météo. */
    fun coupeMeteo(largeurs: List<Int>, place: Int): Int =
        if (largeurs.isEmpty()) -1 else largeurs.indexOfLast { it <= place }.coerceAtLeast(0)

    const val SEPARATEUR = " · "

    /** Combien des 16 pavés du régime sont allumés (350 tr/min par pavé). */
    fun pavesRegime(regime: Double?): Int = if (regime == null || regime <= 0) 0 else (regime / 350).roundToInt().coerceIn(1, 16)

    /** Pourquoi on ne peut pas effacer les défauts maintenant ; null : on peut (contact mis, moteur arrêté). */
    fun blocageEffacement(e: EtatVoiture): String? = when (e.liaison) {
        EtatLiaison.Arret -> "La lecture de la voiture est arrêtée."
        EtatLiaison.Recherche, EtatLiaison.Connexion, EtatLiaison.Coupee -> "L'adaptateur ne répond pas."
        EtatLiaison.Scan -> "La découverte des mesures est en cours."
        EtatLiaison.Lecture -> if (moteurTourne(e)) "Le moteur tourne : arrêtez-le, contact mis." else null
        EtatLiaison.AttenteMoteur -> null
    }

    /** Les défauts à voir (jamais les ignorés), les enregistrés d'abord ; vrai : enregistré, faux : en attente. */
    fun nouveauxDefauts(d: Defauts?, ignores: Set<String>): List<Pair<CodeDefaut, Boolean>> {
        val enregistres = d?.codes.orEmpty().filter { it.code !in ignores }
        return enregistres.map { it to true } + d?.enAttente.orEmpty().filter { it.code !in ignores && enregistres.none { c -> c.code == it.code } }.map { it to false }
    }

    /**
     * L'endroit de la voiture qu'un code désigne, d'après sa famille (la norme des codes) : le catalyseur, les sondes à
     * oxygène et le filtre à particules à l'échappement, les vapeurs et la jauge au réservoir, les codes de caisse, de
     * châssis et de réseau à la prise ; tout le reste au moteur.
     */
    fun zoneDuCode(code: String): ZoneVoiture = when {
        !code.startsWith("P", ignoreCase = true) -> ZoneVoiture.Planche
        Regex("P(01[3-6]|04[23]|24[56]|200|22[0-3])", RegexOption.IGNORE_CASE).matchesAt(code, 0) -> ZoneVoiture.Echappement
        Regex("P04[4-6]", RegexOption.IGNORE_CASE).matchesAt(code, 0) -> ZoneVoiture.Reservoir
        else -> ZoneVoiture.Moteur
    }

    /** Le bilan du diagnostic : quatre points, comptés. Les codes [ignores] ne comptent pas comme nouveaux. */
    fun bilan(e: EtatVoiture, ignores: Set<String>, maintenant: Long): BilanVu {
        val d = e.defauts
        val points = listOf(voyant(d), codes(d, ignores), antipollution(d), liaison(e.liaison))
        val alertes = points.count { it.niveau == Niveau.Alerte }
        val aSurveiller = points.count { it.niveau == Niveau.Surveiller || it.niveau == Niveau.Inconnu }
        val titre = when {
            d == null -> "Pas encore de lecture des défauts"
            alertes > 0 -> if (alertes == 1) "1 point à voir" else "$alertes points à voir"
            aSurveiller == 0 -> "Moteur sain"
            aSurveiller == 1 -> "Moteur sain · 1 point à surveiller"
            else -> "Moteur sain · $aSurveiller points à surveiller"
        }
        val sous = buildString {
            append("liaison OBD : ").append(phraseLiaison(e.liaison))
            if (d != null) {
                if (!enLecture(e)) append(" · dernières valeurs")
                append(" · lu ").append(Textes.ilYA(d.a, maintenant))
            }
        }
        return BilanVu(points, titre, sous)
    }

    private fun voyant(d: Defauts?): PointBilan = when (d?.voyant) {
        null -> PointBilan("Voyant moteur", "non lu", Niveau.Inconnu, Textes.VIDE)
        true -> PointBilan("Voyant moteur", "allumé", Niveau.Alerte, "Allumé")
        false -> PointBilan("Voyant moteur", "éteint", Niveau.Ok, "OK")
    }

    private fun codes(d: Defauts?, ignores: Set<String>): PointBilan {
        if (d == null) return PointBilan("Codes défaut", "non lus", Niveau.Inconnu, Textes.VIDE)
        val enregistres = d.codes.filter { it.code !in ignores }
        val enAttente = d.enAttente.filter { it.code !in ignores && enregistres.none { c -> c.code == it.code } }
        val nIgnores = (d.codes + d.enAttente).map { it.code }.toSet().count { it in ignores }
        val suite = if (nIgnores > 0) " · $nIgnores ignoré" + (if (nIgnores > 1) "s" else "") else ""
        return when {
            enregistres.isNotEmpty() -> {
                val n = enregistres.size + enAttente.size
                PointBilan("Codes défaut", (if (n == 1) "1 nouveau" else "$n nouveaux") + suite, Niveau.Alerte, "À voir")
            }
            enAttente.isNotEmpty() ->
                PointBilan("Codes défaut", "${enAttente.size} en attente$suite", Niveau.Surveiller, "En attente")
            else -> PointBilan("Codes défaut", (if (nIgnores > 0) "aucun nouveau" else "aucun") + suite, Niveau.Ok, "OK")
        }
    }

    private fun antipollution(d: Defauts?): PointBilan {
        val m = d?.moniteurs.orEmpty()
        if (m.isEmpty()) return PointBilan("Antipollution", "non lue", Niveau.Inconnu, Textes.VIDE)
        val prets = m.count { it.complet }
        return if (prets == m.size) PointBilan("Antipollution", "$prets prêt${if (prets > 1) "s" else ""} sur ${m.size}", Niveau.Ok, "OK")
        else PointBilan("Antipollution", "$prets prêt${if (prets > 1) "s" else ""} sur ${m.size}", Niveau.Surveiller, "En cours")
    }

    private fun liaison(l: EtatLiaison): PointBilan = when (l) {
        EtatLiaison.Lecture -> PointBilan("Prise de diagnostic", phraseLiaison(l), Niveau.Ok, "OK")
        EtatLiaison.AttenteMoteur -> PointBilan("Prise de diagnostic", phraseLiaison(l), Niveau.Ok, "En veille")
        EtatLiaison.Arret -> PointBilan("Prise de diagnostic", phraseLiaison(l), Niveau.Surveiller, "Arrêtée")
        EtatLiaison.Coupee -> PointBilan("Prise de diagnostic", phraseLiaison(l), Niveau.Surveiller, "Coupée")
        else -> PointBilan("Prise de diagnostic", phraseLiaison(l), Niveau.Surveiller, "En cours")
    }

    /** Le trajet en cours (mémoire de l'application), sinon le dernier : celui de l'application, complété par le coût du carnet. [correction] : celle de la consommation, le carnet a déjà la sienne. */
    fun trajet(e: EtatVoiture, carnet: CarnetVu?, zone: TimeZone, correction: Double = 1.0, litres: Double? = null, reels: Boolean = true): TrajetVu? {
        val t = e.trajet
        if (t != null && t.active) {
            return TrajetVu(
                true, "Trajet en cours", if (t.paused) "en pause" else "parti à ${Textes.heure(t.startMs, zone)}",
                t.distanceKm, t.durationSeconds / 60, litres ?: (t.fuelLitres * correction), null, reels,
            )
        }
        val d = e.dernierTrajet
        val c = carnet?.dernierTrajet
        if (d != null) {
            // Le coût vient du carnet, seulement s'il parle du même trajet (fin à moins de 10 min).
            val cout = c?.takeIf { abs(it.fin - d.endMs) < 600_000 }?.eur
            return TrajetVu(false, "Dernier trajet", "arrivé à ${Textes.heure(d.endMs, zone)}", d.distanceKm, d.durationSeconds / 60, litres ?: (d.fuelLitres * correction), cout, reels)
        }
        if (c != null) {
            return TrajetVu(false, "Dernier trajet", "arrivé à ${Textes.heure(c.fin, zone)}", c.distanceKm, c.dureeMin?.toDouble(), c.litres, c.eur)
        }
        return null
    }

    /** L'échéance à dire en premier : une dépassée, sinon une proche, sinon celle qui a le moins de kilomètres devant elle. */
    fun prochaineEcheance(c: CarnetVu?): EcheanceVue? {
        val e = c?.echeances.orEmpty()
        return e.firstOrNull { it.etat == EtatEcheance.Depasse } ?: e.firstOrNull { it.etat == EtatEcheance.Bientot }
            ?: e.filter { it.resteKm != null }.minByOrNull { it.resteKm!! } ?: e.firstOrNull()
    }

    /** « 8 800 km », « dans 593 j », « dépassée de 200 km ». */
    fun resteEcheance(e: EcheanceVue): String {
        val km = e.resteKm
        val j = e.resteJours
        return when {
            km != null && km < 0 -> "dépassée de ${Textes.entier(-km)} km"
            j != null && j < 0 -> "dépassée de ${Textes.entier(-j)} j"
            km != null -> "${Textes.entier(km)} km"
            j != null -> "dans ${Textes.entier(j)} j"
            e.etat == EtatEcheance.Depasse -> "dépassée"
            else -> Textes.VIDE
        }
    }

    /** Le nom d'une échéance en toutes lettres (le site abrège : « CT », « Filtre gasoil »). */
    fun nomEcheance(nom: String): String = when (nom.trim().lowercase()) {
        "ct" -> "Contrôle technique"
        "filtre gasoil", "filtre gazole", "filtre à gasoil" -> "Filtre à gazole"
        else -> nom
    }

    /** Le geste du carnet qui remet une échéance à neuf, d'après son nom ; null : aucun ne correspond. */
    fun gesteEcheance(nom: String): GesteCarnet? {
        val n = nom.lowercase()
        return when {
            "vidange" in n || "huile" in n -> GesteCarnet.Vidange
            n.trim() == "ct" || "contrôle" in n || "controle" in n -> GesteCarnet.Controle
            "filtre" in n && Regex("\\bair\\b").containsMatchIn(n) -> GesteCarnet.FiltreAir
            "filtre" in n && Regex("gas?oil|gazole").containsMatchIn(n) -> GesteCarnet.FiltreGasoil
            "distribution" in n -> GesteCarnet.Distribution
            else -> null
        }
    }

    fun niveau(e: EtatEcheance): Niveau = when (e) {
        EtatEcheance.Ok -> Niveau.Ok
        EtatEcheance.Bientot -> Niveau.Surveiller
        EtatEcheance.Depasse -> Niveau.Alerte
    }

    /** L'état d'une échéance en deux mots, à droite de son nom (croquis 172, planche C). */
    fun motEcheance(e: EtatEcheance): String = when (e) {
        EtatEcheance.Ok -> "rien d'urgent"
        EtatEcheance.Bientot -> "bientôt"
        EtatEcheance.Depasse -> "dépassée"
    }

    /** Le site a refusé le dernier envoi (autre chose que « hors ligne ») : la raison, en clair ; null sinon. */
    private fun refus(f: EtatFile): String? = f.arret?.takeIf { it != ArretFile.HorsLigne }?.let { "refusé : ${it.phrase}" }

    /** La file vers Igor, en une phrase. Hors ligne n'est jamais une erreur : ce qui attend partira. */
    fun phraseFile(f: EtatFile, lien: EtatLien): PhraseFile {
        val attente = when (f.enAttente) {
            0 -> null
            1 -> "1 envoi en attente"
            else -> "${f.enAttente} envois en attente"
        }
        return when {
            lien == EtatLien.NonAppaire -> PhraseFile(listOfNotNull("appareil non appairé", attente).joinToString(" · "), Niveau.Surveiller)
            refus(f) != null -> PhraseFile(listOfNotNull(refus(f), attente).joinToString(" · "), Niveau.Surveiller)
            lien == EtatLien.HorsLigne || f.horsLigne -> PhraseFile(listOfNotNull("hors ligne", attente).joinToString(" · "), Niveau.Surveiller)
            attente != null -> PhraseFile(attente, Niveau.Surveiller)
            else -> PhraseFile("tout est envoyé", Niveau.Ok)
        }
    }

    /** Le mot court de la file, pour la liste des réglages. */
    fun motFile(f: EtatFile, lien: EtatLien): String = when {
        f.enAttente > 0 -> "${f.enAttente} en attente"
        refus(f) != null -> "refusé"
        lien != EtatLien.EnDirect || f.horsLigne -> "hors ligne"
        else -> "à jour"
    }

    /** La ligne « Igor » de « Envoi à Igor » : le refus du site (en rouge) passe avant « hors ligne ». */
    fun etatIgor(f: EtatFile, lien: EtatLien): PhraseFile = when {
        lien == EtatLien.NonAppaire -> PhraseFile("● appareil non appairé", Niveau.Surveiller)
        refus(f) != null -> PhraseFile("● ${refus(f)}", Niveau.Alerte)
        lien == EtatLien.HorsLigne || f.horsLigne -> PhraseFile("● hors ligne", Niveau.Surveiller)
        else -> PhraseFile("● en direct", Niveau.Ok)
    }

    /** À la place de la prochaine échéance quand le carnet n'a jamais été reçu : pourquoi, si le site l'a dit. */
    fun phraseCarnet(refus: ArretFile?): String = if (refus == null) "carnet pas encore reçu d'Igor" else "carnet : ${refus.phrase}"

    /** D'où vient la position, en une ligne. */
    fun phrasePosition(e: EtatVoiture, maintenant: Long): String {
        val p = e.position ?: return "aucune position reçue"
        val source = when (p.source) {
            SourceGps.Usb -> "GPS USB"
            SourceGps.Telephone -> "relais du téléphone"
            SourceGps.Autoradio -> "GPS de l'autoradio"
            SourceGps.Aucune -> return "aucune position reçue"
        }
        val sat = p.satellites?.let { " · $it satellites" } ?: ""
        return "$source · ${Textes.ilYA(p.a, maintenant)}$sat"
    }

    /** « 48,8566° N · 2,3522° E ». */
    fun coordonnees(lat: Double, lon: Double): String =
        "${Textes.nombre(abs(lat), 4)}° ${if (lat >= 0) "N" else "S"} · ${Textes.nombre(abs(lon), 4)}° ${if (lon >= 0) "E" else "O"}"

    /**
     * Le couple d'usine à un régime, pied au plancher : il monte jusqu'au régime du couple maximal, y reste, puis
     * redescend pour passer par la puissance maximale. Une forme simple, pour un ordre de grandeur.
     */
    fun coupleUsine(m: MoteurUsine, regime: Double): Double {
        val coupleAPuissance = m.chevaux * 7023.0 / m.regimePuissance
        // Le plateau du couple maximal : du régime de couple à sa fin (réglable), toujours avant la puissance maximale
        // (la courbe passe par elle).
        val finPlateau = maxOf(m.regimeCouple, minOf(m.finPlateau ?: ChiffresMoteur.FIN_PLATEAU_DEFAUT, m.regimePuissance - 1))
        return when {
            regime <= 0 -> 0.0
            regime < m.regimeCouple -> m.coupleNm * (0.45 + 0.55 * regime / m.regimeCouple)
            regime <= finPlateau -> m.coupleNm.toDouble()
            regime <= m.regimePuissance ->
                m.coupleNm + (coupleAPuissance - m.coupleNm) * (regime - finPlateau) / (m.regimePuissance - finPlateau).coerceAtLeast(1)
            else -> coupleAPuissance * (1 - (regime - m.regimePuissance) / m.regimePuissance).coerceAtLeast(0.0)
        }
    }

    /** Le couple du moment (N·m) : celui que le calculateur donne, sinon une estimation (charge × couple d'usine). */
    fun couple(e: EtatVoiture, m: MoteurUsine?): Double? {
        val reel = valeur(e, Pids.COUPLE_REEL)
        val reference = valeur(e, Pids.COUPLE_REFERENCE)
        if (reel != null && reference != null) return reel / 100 * reference
        val regime = valeur(e, Pids.REGIME) ?: return null
        val charge = valeur(e, Pids.CHARGE) ?: return null
        return if (m == null) null else coupleUsine(m, regime) * charge / 100
    }

    /** La puissance du moment (ch) : couple × régime. */
    fun puissance(e: EtatVoiture, m: MoteurUsine?): Double? {
        val c = couple(e, m) ?: return null
        val regime = valeur(e, Pids.REGIME) ?: return null
        return c * regime / 7023
    }
}

/** L'effacement des défauts, vu de l'écran. */
sealed interface EtatEffacement {
    data object Repos : EtatEffacement
    /** Demandé à [depuis] ; [avant] est l'heure du compte rendu précédent (on attend le suivant). */
    data class EnCours(val depuis: Long, val avant: Long?) : EtatEffacement
    data class Reussi(val message: String, val depuis: Long) : EtatEffacement
    data class Rate(val message: String, val depuis: Long) : EtatEffacement
}

object ReglesEffacement {
    const val ATTENTE_MS = 45_000L
    const val AFFICHAGE_MS = 30_000L

    /**
     * Le compte rendu de la dernière tentative : celui que la voiture publie à part (il existe même quand les défauts
     * n'ont jamais été lus), sinon celui que porte le relevé ; le plus récent des deux.
     */
    fun compteRendu(e: EtatVoiture): Effacement? = listOfNotNull(e.effacement, e.defauts?.effacement).maxByOrNull { it.a }

    /** Fait avancer l'effacement : le [compte] rendu de la voiture, le délai sans réponse, puis le retour au repos. */
    fun suit(etat: EtatEffacement, compte: Effacement?, maintenant: Long): EtatEffacement = when (etat) {
        EtatEffacement.Repos -> etat
        is EtatEffacement.EnCours -> {
            when {
                compte != null && compte.a != etat.avant ->
                    if (compte.reussi) EtatEffacement.Reussi(compte.message.ifBlank { "Défauts effacés." }, maintenant)
                    else EtatEffacement.Rate(compte.message.ifBlank { "La voiture a refusé l'effacement." }, maintenant)
                maintenant - etat.depuis > ATTENTE_MS -> EtatEffacement.Rate("La voiture n'a pas répondu.", maintenant)
                else -> etat
            }
        }
        is EtatEffacement.Reussi -> if (maintenant - etat.depuis > AFFICHAGE_MS) EtatEffacement.Repos else etat
        is EtatEffacement.Rate -> if (maintenant - etat.depuis > AFFICHAGE_MS) EtatEffacement.Repos else etat
    }
}

/** Les dernières secondes de chaque mesure, pour les courbes : gardées par les écrans, en mémoire seulement. */
class HistoriqueMesures(private val secondes: Int = 60) {
    private val series = HashMap<Int, ArrayDeque<Pair<Long, Double>>>()

    /** Ajoute une lecture ; la même (même heure) n'est comptée qu'une fois, une plus vieille que la dernière est ignorée. */
    fun ajoute(m: Mesure): Boolean {
        val s = series.getOrPut(m.pid) { ArrayDeque() }
        val derniere = s.lastOrNull()
        if (derniere != null && m.a <= derniere.first) return false
        s.addLast(m.a to m.valeur)
        while (s.isNotEmpty() && s.first().first < m.a - secondes * 1000L) s.removeFirst()
        return true
    }

    /** Ajoute une valeur calculée (puissance, turbo en bar) sous un numéro à soi. */
    fun ajoute(cle: Int, a: Long, valeur: Double): Boolean = ajoute(Mesure(cle, valeur, a))

    fun serie(pid: Int): List<Pair<Long, Double>> = series[pid]?.toList().orEmpty()

    fun max(pid: Int): Double? = series[pid]?.maxOfOrNull { it.second }

    companion object {
        /** Les séries calculées par les écrans. */
        const val PUISSANCE = 0x10001
        const val TURBO_BAR = 0x10002
    }
}
