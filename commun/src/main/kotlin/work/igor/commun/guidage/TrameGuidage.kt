package work.igor.commun.guidage

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.commun.Delivery

/*
 * La trame de guidage : ce que le téléphone (le seul qui calcule) publie au site par
 * `POST /site/app/guidage`, et que le site relaie tel quel à l'autoradio par l'événement
 * `guidage` du flux. Pur Kotlin, rien d'Android.
 *
 * LE SCHÉMA (le site écrit le même en zod ; la copie de référence, en tableaux, est dans le
 * dépôt privé de travail : architecture/2026-12-05-guidage-trame.md — changer l'un, c'est changer l'autre).
 *
 * Règles générales
 *   - Le corps JSON (UTF-8) fait 8192 octets au plus ; au-delà, refusé en entier.
 *   - À chaque niveau, une clé inconnue fait refuser la trame entière. Une clé facultative est
 *     ABSENTE quand elle n'a rien à dire ; `null` est refusé partout.
 *   - Types stricts : un nombre n'est jamais une chaîne, un booléen n'est ni un nombre ni une chaîne.
 *   - entier : nombre JSON de valeur entière (300, et 300.0 comme en JavaScript) ; 300.5 refusé.
 *   - nombre : fini, dans ses bornes (bornes comprises).
 *   - texte(n) : chaîne nettoyée puis bornée : \r\n, \r, \n et tabulation deviennent une espace ;
 *     les autres caractères de contrôle (U+0000–001F, U+007F–009F) sont retirés ; espaces de début
 *     et de fin retirées ; COUPÉE à n caractères (jamais refusée pour sa longueur). Après nettoyage :
 *     texte obligatoire vide → trame refusée ; texte facultatif vide → comme absent ;
 *     élément vide d'une liste de textes → trame refusée.
 *   - ms : entier de 0 à 9 999 999 999 999.        - mètres : entier de 0 à 10 000 000.
 *   - lat : nombre de -90 à 90.                     - lon : nombre de -180 à 180.
 *   - Aucune règle croisée avec `guide` : hors guidage, les mêmes champs facultatifs sont permis
 *     (une offre d'itinéraires arrive avant le guidage). Le téléphone n'envoie ni virage, ni reste,
 *     ni jonction hors guidage ; l'autoradio les ignore si `guide` est faux.
 *
 * La trame ( ! = obligatoire, ? = facultatif )
 *   v !            entier, exactement 1
 *   seq !          entier, 0 à 9 007 199 254 740 991
 *   a !            ms (heure du téléphone)
 *   guide !        booléen
 *   destination ?  { nom ! texte(60), lat !, lon !, etapes ? liste de 8 au plus de { nom ! texte(60), lat !, lon ! } }
 *   virage ?       { picto ! liste fermée (PICTOS), m ! mètres, texte ! texte(160), puis ? texte(80), puisM ? mètres,
 *                    rue ? texte(60), direction ? texte(80), numeros ? liste de 4 au plus de texte(24),
 *                    sortie ? texte(12), voies ? texte(64), voiesM ? mètres, continuez ? booléen (absent = faux),
 *                    puisPicto ? liste fermée (PICTOS), rang ? entier 1 à 12, angle ? entier -360 à 360 }
 *   reste ?        { m ! mètres, s ! entier 0 à 864 000, arrivee ! ms, bouchonsMin ? entier 0 à 1440,
 *                    etape ? { nom ! texte(60), arrivee ! ms } }
 *   route ?        { rue ? texte(60), limite ? entier 5 à 150 }            (objet vide permis)
 *   radar ?        { m ! mètres, quoi ! texte(40), limite ? entier 5 à 150, sansVitesse ? booléen (absent = faux) }
 *   jonction ?     { modele ! chaîne ^[a-z0-9_]{1,32}$ (refusée sinon), m ! entier -200 à 10 000 000 (négatif : dedans),
 *                    cote ? "g" | "d", voies ? entier 1 à 12, voiesSortie ? entier 0 à 12, branches ? entier 0 à 12, sortie ? entier 0 à 12,
 *                    angle ? entier -360 à 360, bras ? liste de 12 au plus d'entiers -360 à 360, ville ? texte(40),
 *                    codeVoies ? texte(64) (le code des voies, même forme que virage.voies), sortieNumero ? texte(12),
 *                    numeros ? liste de 4 au plus de texte(24) (les écussons de la sortie), vers ? texte(80) (les lieux du panneau),
 *                    route ? liste de 2 au plus de texte(24) (les numéros de la route qui continue),
 *                    suivant ? { picto ! liste fermée, texte ! texte(160), m ! mètres } }
 *   devant ?       liste de 24 points au plus (absent = vide). Chaque point :
 *                    t ! "c" | "f" | "j" | "p" | "w" | "e" | "i" | "a",  m ! entier -10 000 000 à 10 000 000,  nom ! texte(40)
 *                    puis, selon t (une clé d'une autre sorte fait refuser la trame) :
 *                      "c" radar   : rien d'autre
 *                      "f" station : prix ? nombre 0 à 10 ; lat ? et lon ? (ensemble ou pas du tout)
 *                      "j" bouchon : long ? mètres ; niveau ? entier 1 ou 2
 *                      "p" péage   : prix ? nombre 0 à 1000 (la gare, HERE, ou l'estimation du téléphone) ; estime ? booléen
 *                                    (croquis 147 ; un site d'avant la 0.98 les refuse : TrameGuidageWire.sansPrixPeage)
 *                      "w" météo   : long ? mètres ; sorte ? "rain" | "snow" | "ice" | "fog" | "storm" | "wind" ; conseil ? texte(60)
 *                      "e" étape   : rien d'autre
                      "i" alerte  : id ! chaîne ^[a-z0-9]{1,24}$ ; sorte ! "accident" | "danger" | "panne" | "ferme" | "voie" | "travaux" ;
                                    long ? mètres ; detail ? texte(60) ; retardMin ? et autreMin ? entiers 0 à 1440 (le détour proposé) ;
                                    a ? ms (l'heure du signalement)
                      "a" aire    : lat ! et lon ! ; prix ? nombre 0 à 10 (le gazole) ; restos ? entier 0 à 50 ;
                                    cafe ? "place" | "h24" ; toilettes ? booléen ; autoroute ? booléen (sans la quitter)
                                    (croquis 247 ; un site d'avant la 0.141 refuse ces deux sortes : TrameGuidageWire.sansAlertes)
 *   meteoArrivee ? { temp ! entier -80 à 60, texte ! texte(40), condition ? chaîne ^[a-z0-9-]{1,24}$ (refusée sinon) }
 *   itineraires ?  { a ! ms (date de l'offre, que `trajet_choisir` renvoie), choix ! liste de 1 à 5 de
 *                    { min ! entier 0 à 14 400, km ! nombre 0 à 10 000, nom ! texte(40), bouchonsMin ? entier 0 à 1440,
 *                      peageEur ? nombre 0 à 1000, totalEur ? nombre 0 à 10 000, estime ? booléen, zfe ? booléen,
 *                      peage ? booléen (absent = faux : l'itinéraire passe par un péage), meteo ? texte(40) } }
 *   dire ?         { id ! entier 0 à 9 007 199 254 740 991, sorte ! "virage" | "alerte" | "info", texte ! texte(300),
 *                    a ! ms (l'heure de naissance de la phrase, horloge du téléphone, comme `a` de la trame) }
 *
 * Compléments du 6 décembre (croquis 78, flèches de manœuvre) : PICTOS gagne les noms de la famille d'Igor (`Pictos.NOUVEAUX` :
 * tout-droit, leger-gauche…, rond-point) ; les quinze noms d'avant restent acceptés et lus (`Pictos.ANCIENS`). virage.puisPicto
 * (le pictogramme du « puis … »), virage.rang (rond-point : le rang de la sortie ; étape : son numéro) et virage.angle (rond-point :
 * le cap de la sortie, 0 en face, 90 à droite) : facultatifs ; une trame qui ne les porte pas reste lue.
 *
 * Compléments du 5 décembre (jonction.m négatif, codeVoies, sortieNumero, numeros, vers, route, choix[].peage, 5 choix,
 * dire.a) : tous facultatifs sauf dire.a ; une trame qui ne les porte pas reste lue.
 *
 * La réponse du site : 200 { ok: true, recu: n } (n entier ≥ 0 : les autoradios du même propriétaire
 * dont le flux est ouvert). Tout le reste compte zéro autoradio : le téléphone garde la voix.
 *
 * Les gestes de l'autoradio (télécommande, `POST /site/app/telecommande`, arguments stricts) :
 *   trajet_aller   { lat !, lon !, nom ! chaîne de 1 à 60 caractères une fois nettoyée (trop longue : refusée) }
 *   trajet_etape   les mêmes
 *   trajet_choisir { a ! ms (la date de l'offre), n ! entier 0 à 4 }
 *   trajet_arreter {}
 *   trajet_ouvrir  {}   (croquis 144 : rouvrir la carte du téléphone ; un site plus ancien le refuse)
 *   trajet_contourner { id ! chaîne ^[a-z0-9]{1,24}$, garder ? true }   (croquis 247 : éviter cette alerte, ou garder la route)
 */

/** Un lieu nommé (une étape de la destination). */
data class LieuTrame(val nom: String, val lat: Double, val lon: Double)

/** Où l'on va, et par où l'on passe avant. */
data class DestinationTrame(val nom: String, val lat: Double, val lon: Double, val etapes: List<LieuTrame> = emptyList())

/** Le prochain virage : distances en mètres, c'est l'autoradio qui met en mots. */
data class VirageTrame(
    val picto: String,
    val m: Int,
    val texte: String,
    val puis: String? = null,
    val puisM: Int? = null,
    val rue: String? = null,
    val direction: String? = null,
    val numeros: List<String> = emptyList(),
    val sortie: String? = null,
    /** Le code des voies, tel que le téléphone l'écrit (opaque ici). */
    val voies: String? = null,
    val voiesM: Int? = null,
    val continuez: Boolean = false,
    /** Le pictogramme du « puis … » (liste fermée). */
    val puisPicto: String? = null,
    /** Rond-point : le rang de la sortie (1 à 12) ; étape : son numéro. */
    val rang: Int? = null,
    /** Rond-point : le cap de la sortie (degrés, 0 en face, 90 à droite, ±180 demi-tour). */
    val angle: Int? = null,
)

/** La prochaine étape et l'heure où l'on y passe. */
data class EtapeReste(val nom: String, val arrivee: Long)

/** Ce qui reste : mètres, secondes, heure d'arrivée (ms), minutes de bouchons. */
data class ResteTrame(val m: Int, val s: Int, val arrivee: Long, val bouchonsMin: Int? = null, val etape: EtapeReste? = null)

/** La route où l'on est : son nom, sa limite (km/h). */
data class RouteTrame(val rue: String? = null, val limite: Int? = null)

/** Le radar à portée. */
data class RadarTrame(val m: Int, val quoi: String, val limite: Int? = null, val sansVitesse: Boolean = false)

/** Le virage d'après la jonction. */
data class VirageSuivant(val picto: String, val texte: String, val m: Int)

/** La jonction qui vient (rond-point, sortie, échangeur, bifurcation) : de quoi la dessiner. */
data class JonctionTrame(
    val modele: String,
    val m: Int,
    /** « g » ou « d ». */
    val cote: String? = null,
    val voies: Int? = null,
    val voiesSortie: Int? = null,
    val branches: Int? = null,
    val sortie: Int? = null,
    val angle: Int? = null,
    val bras: List<Int> = emptyList(),
    val ville: String? = null,
    val suivant: VirageSuivant? = null,
    /** Le code des voies à la jonction (même forme que [VirageTrame.voies]) ; absent : celui du virage. */
    val codeVoies: String? = null,
    /** Le numéro de la sortie (« 17 », « 12a »). */
    val sortieNumero: String? = null,
    /** Les écussons de la sortie (« A 99 », « N 999 »). */
    val numeros: List<String> = emptyList(),
    /** Les lieux du panneau de la sortie (« Saint-Imaginaire, Valombre »). */
    val vers: String? = null,
    /** Les numéros de la route qui continue (2 au plus), sur le panneau « toutes directions ». */
    val route: List<String> = emptyList(),
)

/** Les sortes de points de la frise « devant vous », et leur lettre dans la trame. */
enum class SortePoint(val lettre: String) {
    Radar("c"), Station("f"), Bouchon("j"), Peage("p"), Meteo("w"), Etape("e"), Alerte("i"), Aire("a");

    companion object { fun de(lettre: String?): SortePoint? = entries.firstOrNull { it.lettre == lettre } }
}

/** Un point devant : [m] mètres d'ici (négatif : un bouchon ou une météo commencés derrière). */
data class PointDevant(
    val t: SortePoint,
    val m: Int,
    val nom: String,
    /** Bouchon, météo, alerte : la longueur en mètres. */
    val long: Int? = null,
    /** Bouchon : 1 ralenti, 2 bouchon. */
    val niveau: Int? = null,
    /** Météo : rain, snow, ice, fog, storm, wind. Alerte : [TrameGuidageWire.ALERTES]. */
    val sorte: String? = null,
    /** Météo : le conseil. */
    val conseil: String? = null,
    /** Station, aire : le prix du litre (l'aire : du gazole). Péage : le prix de la gare, en euros. */
    val prix: Double? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    /** Péage : le prix est l'estimation du téléphone (« ≈ »), pas celui de HERE. */
    val estime: Boolean? = null,
    /** Alerte : ce que « Contourner » renvoie ; le détail (« voie de droite fermée ») ; l'heure du signalement (ms). */
    val id: String? = null,
    val detail: String? = null,
    val a: Long? = null,
    /** Alerte : les minutes perdues, et celles de l'autre route quand un détour est proposé. */
    val retardMin: Int? = null,
    val autreMin: Int? = null,
    /** Aire : combien de restaurants ; le café (« place », « h24 ») ; les toilettes ; sans quitter l'autoroute. */
    val restos: Int? = null,
    val cafe: String? = null,
    val toilettes: Boolean? = null,
    val autoroute: Boolean? = null,
)

/** Le temps qu'il fera à l'arrivée. */
data class MeteoArriveeTrame(val temp: Int, val texte: String, val condition: String? = null)

/** Un itinéraire offert. */
data class ChoixItineraire(
    val min: Int,
    val km: Double,
    val nom: String,
    val bouchonsMin: Int? = null,
    val peageEur: Double? = null,
    val totalEur: Double? = null,
    val estime: Boolean = false,
    val zfe: Boolean = false,
    val meteo: String? = null,
    /** L'itinéraire passe par un péage (même sans prix connu). */
    val peage: Boolean = false,
)

/** L'offre d'itinéraires, datée ([a], ms) : c'est cette date que le choix de l'autoradio renvoie. */
data class OffreItineraires(val a: Long, val choix: List<ChoixItineraire>)

/** Les sortes de phrases (les crans de la voix : tout, alertes, muet). */
enum class SortePhrase(val mot: String) {
    Virage("virage"), Alerte("alerte"), Info("info");

    companion object { fun de(mot: String?): SortePhrase? = entries.firstOrNull { it.mot == mot } }
}

/**
 * La phrase à dire, une fois ([id] la distingue de la précédente). [a] : son heure de naissance (ms, horloge du téléphone).
 * Obligatoire dans la trame : à l'écriture, une phrase sans heure prend celle de la trame ; à la lecture, elle est toujours là.
 */
data class PhraseTrame(val id: Long, val sorte: SortePhrase, val texte: String, val a: Long? = null)

/** La trame entière. `guide` faux avec seulement `v`, `seq`, `a` : le battement hors guidage. */
data class TrameGuidage(
    val v: Int = TrameGuidageWire.VERSION,
    val seq: Long,
    /** L'heure du téléphone (ms) ; l'autoradio juge la fraîcheur à sa propre horloge de réception. */
    val a: Long,
    val guide: Boolean,
    val destination: DestinationTrame? = null,
    val virage: VirageTrame? = null,
    val reste: ResteTrame? = null,
    val route: RouteTrame? = null,
    val radar: RadarTrame? = null,
    val jonction: JonctionTrame? = null,
    val devant: List<PointDevant> = emptyList(),
    val meteoArrivee: MeteoArriveeTrame? = null,
    val itineraires: OffreItineraires? = null,
    val dire: PhraseTrame? = null,
)

/** Le site a refusé le prix des péages (avant la 0.98) : les trames partent sans, jusqu'à la fin du guidage. */
object GuidageAncienSite {
    @Volatile var sansPrixPeage: Boolean = false
    /** Les alertes et les aires (avant la 0.141) : l'autoradio ne les montre pas, et ne peut donc pas proposer de détour. */
    @Volatile var sansAlertes: Boolean = false
}

/** Ce que l'envoi d'une trame a donné : combien d'autoradios écoutent (0 : le téléphone garde la voix), et le sort de l'envoi. */
data class Recu(val autoradios: Int, val envoi: Delivery = Delivery.Done, /** Ceux qui montrent les alertes (0 : un site ou un autoradio d'avant). */ val alertes: Int = 0)

/** L'écriture et la lecture stricte de la trame (le schéma est en tête de ce fichier). */
object TrameGuidageWire {
    const val VERSION = 1
    const val MAX_OCTETS = 8192
    const val MAX_DEVANT = 24
    const val MAX_ETAPES = 8
    const val MAX_NUMEROS = 4
    const val MAX_BRAS = 12
    const val MAX_CHOIX = 5
    const val MAX_ROUTE = 2
    /** Une jonction se tient encore un peu une fois dedans (le rond-point jusqu'à sa sortie). */
    const val MIN_JONCTION_M = -200
    const val MAX_SEQ = 9_007_199_254_740_991L
    const val MAX_MS = 9_999_999_999_999L
    const val MAX_METRES = 10_000_000

    /**
     * La liste fermée des pictogrammes : ceux de la famille d'Igor (`Pictos.NOUVEAUX`, croquis 78), que `Manoeuvres`
     * produit, et les quinze d'avant (`Pictos.ANCIENS`), encore acceptés d'un téléphone pas à jour.
     */
    val PICTOS: Set<String> = (Pictos.NOUVEAUX + Pictos.ANCIENS.keys).toSet()

    /** Les sortes de météo d'un point devant. */
    val METEOS: Set<String> = setOf("rain", "snow", "ice", "fog", "storm", "wind")

    /** Les sortes d'alertes sur la route (croquis 247). */
    val ALERTES: Set<String> = setOf("accident", "danger", "panne", "ferme", "voie", "travaux")
    val CAFES: Set<String> = setOf("place", "h24")
    internal val ID_ALERTE = Regex("^[a-z0-9]{1,24}$")

    private val MODELE = Regex("^[a-z0-9_]{1,32}$")
    private val CONDITION = Regex("^[a-z0-9-]{1,24}$")
    private val json = Json

    /** Un texte nettoyé (sauts de ligne et tabulations en espaces, plus de caractère de contrôle) et coupé à [max] caractères. */
    fun propre(s: String, max: Int): String {
        val t = nettoye(s)
        if (t.length <= max) return t
        var coupe = t.take(max)
        if (coupe.isNotEmpty() && coupe.last().isHighSurrogate()) coupe = coupe.dropLast(1)
        return coupe.trimEnd()
    }

    /**
     * Le texte nettoyé, par point de code (les paires de substitution entières) : sauts de ligne, tabulations et
     * séparateurs de ligne ou de paragraphe (U+2028, U+2029) en espaces ; retirés : les caractères de contrôle, toute
     * la catégorie « format » (invisibles, sens d'écriture, trait d'union conditionnel…), les caractères « tag »
     * U+E0000 à U+E007F et les substitutions seules.
     */
    fun nettoye(s: String): String {
        val t = s.replace("\r\n", "\n")
        val b = StringBuilder(t.length)
        var i = 0
        while (i < t.length) {
            val cp = t.codePointAt(i)
            i += Character.charCount(cp)
            when {
                cp == '\n'.code || cp == '\r'.code || cp == '\t'.code || cp == 0x2028 || cp == 0x2029 -> b.append(' ')
                Character.isISOControl(cp) || invisible(cp) -> {}
                else -> b.appendCodePoint(cp)
            }
        }
        return b.toString().trim()
    }

    /**
     * Les caractères qui ne se voient pas ou retournent l'écriture : la catégorie « format » d'Unicode (dont U+200B à
     * U+200F, U+202A à U+202E, U+2060 à U+2069, U+FEFF), les caractères « tag » U+E0000 à U+E007F, et une substitution
     * seule. Un texte ne peut donc pas se cacher ni se retourner à l'écran.
     */
    fun invisible(cp: Int): Boolean = Character.getType(cp) == Character.FORMAT.toInt() || cp in 0xE0000..0xE007F ||
        Character.getType(cp) == Character.SURROGATE.toInt() || cp in 0x200B..0x200F || cp in 0x202A..0x202E || cp in 0x2060..0x2069 || cp == 0xFEFF

    /**
     * Le corps à envoyer : textes nettoyés et coupés ; trop gros, il perd ses points devant les plus lointains
     * (jamais le virage ni la phrase). Null quand la trame sort du contrat (une borne passée, un nombre qui
     * n'en est pas un, encore trop grosse sans ses points) : ce qui part est toujours lisible par [read].
     */
    /** La trame porte un prix ou une estimation sur un péage (ce qu'un site d'avant la 0.98 refuse). */
    fun aPrixPeage(t: TrameGuidage): Boolean = t.devant.any { it.t == SortePoint.Peage && (it.prix != null || it.estime != null) }

    /** La même trame sans prix ni estimation de péage, pour un site d'avant la 0.98 (qui répond 400). */
    fun sansPrixPeage(t: TrameGuidage): TrameGuidage =
        t.copy(devant = t.devant.map { if (it.t == SortePoint.Peage) it.copy(prix = null, estime = null) else it })

    private fun nouvelle(p: PointDevant) = p.t == SortePoint.Alerte || p.t == SortePoint.Aire
    /** La trame porte une alerte ou une aire (ce qu'un site d'avant la 0.141 refuse). */
    fun aAlertes(t: TrameGuidage): Boolean = t.devant.any(::nouvelle)
    fun sansAlertes(t: TrameGuidage): TrameGuidage = t.copy(devant = t.devant.filterNot(::nouvelle))

    fun body(t: TrameGuidage): ByteArray? {
        if (t.devant.size > MAX_DEVANT) return null
        var devant = t.devant
        while (true) {
            val o = runCatching { ecrire(t.copy(devant = devant)) }.getOrNull() ?: return null
            val octets = o.toString().toByteArray()
            if (octets.size <= MAX_OCTETS) return if (decode(o) != null) octets else null
            if (devant.isEmpty()) return null
            val loin = devant.indices.maxByOrNull { devant[it].m }!!
            devant = devant.filterIndexed { i, _ -> i != loin }
        }
    }

    /** La trame d'un texte reçu (le flux, le corps d'une requête) : null quand elle n'est pas exactement du contrat. */
    fun lire(texte: String): TrameGuidage? {
        if (texte.toByteArray().size > MAX_OCTETS) return null
        val o = runCatching { json.parseToJsonElement(texte) as? JsonObject }.getOrNull() ?: return null
        return decode(o)
    }

    /** La trame d'un objet déjà lu ; sa taille est celle de sa réécriture. */
    fun read(o: JsonObject): TrameGuidage? {
        if (o.toString().toByteArray().size > MAX_OCTETS) return null
        return decode(o)
    }

    /** `{ ok: true, recu: n }` → n ; toute autre réponse vaut 0 (personne n'écoute). */
    fun recu(corps: String): Int = compte(corps, "recu")
    fun alertesLues(corps: String): Int = compte(corps, "alertes")

    private fun compte(corps: String, cle: String): Int {
        val o = runCatching { json.parseToJsonElement(corps) as? JsonObject }.getOrNull() ?: return 0
        return runCatching {
            val c = Champs(o.filterKeys { it == "ok" || it == cle }.let(::JsonObject), "ok", cle)
            if (c.bool("ok") != true) 0 else (c.entier(cle, 0, Int.MAX_VALUE.toLong()) ?: 0).toInt()
        }.getOrDefault(0)
    }

    /* ----- L'écriture. ----- */

    private class Objet {
        val m = LinkedHashMap<String, JsonElement>()
        fun n(k: String, v: Number?) { if (v != null) m[k] = JsonPrimitive(v) }
        fun b(k: String, v: Boolean) { m[k] = JsonPrimitive(v) }
        /** Un texte obligatoire : écrit même vide (la relecture le refusera). */
        fun t(k: String, v: String, max: Int) { m[k] = JsonPrimitive(propre(v, max)) }
        /** Un texte facultatif : absent quand il est vide. */
        fun tf(k: String, v: String?, max: Int) { v?.let { propre(it, max) }?.takeIf { it.isNotEmpty() }?.let { m[k] = JsonPrimitive(it) } }
        fun brut(k: String, v: String?) { if (v != null) m[k] = JsonPrimitive(v) }
        fun o(k: String, v: JsonElement?) { if (v != null) m[k] = v }
        fun fin() = JsonObject(m)
    }

    private fun objet(remplir: Objet.() -> Unit): JsonObject = Objet().apply(remplir).fin()

    private fun ecrire(t: TrameGuidage): JsonObject = objet {
        n("v", t.v); n("seq", t.seq); n("a", t.a); b("guide", t.guide)
        o("destination", t.destination?.let { d ->
            objet {
                t("nom", d.nom, 60); n("lat", d.lat); n("lon", d.lon)
                if (d.etapes.isNotEmpty()) o("etapes", JsonArray(d.etapes.map { e -> objet { t("nom", e.nom, 60); n("lat", e.lat); n("lon", e.lon) } }))
            }
        })
        o("virage", t.virage?.let { v ->
            objet {
                brut("picto", v.picto); n("m", v.m); t("texte", v.texte, 160); tf("puis", v.puis, 80); n("puisM", v.puisM)
                tf("rue", v.rue, 60); tf("direction", v.direction, 80)
                if (v.numeros.isNotEmpty()) o("numeros", JsonArray(v.numeros.map { JsonPrimitive(propre(it, 24)) }))
                tf("sortie", v.sortie, 12); tf("voies", v.voies, 64); n("voiesM", v.voiesM); b("continuez", v.continuez)
                brut("puisPicto", v.puisPicto); n("rang", v.rang); n("angle", v.angle)
            }
        })
        o("reste", t.reste?.let { r ->
            objet {
                n("m", r.m); n("s", r.s); n("arrivee", r.arrivee); n("bouchonsMin", r.bouchonsMin)
                o("etape", r.etape?.let { e -> objet { t("nom", e.nom, 60); n("arrivee", e.arrivee) } })
            }
        })
        o("route", t.route?.let { r -> objet { tf("rue", r.rue, 60); n("limite", r.limite) } })
        o("radar", t.radar?.let { r -> objet { n("m", r.m); n("limite", r.limite); t("quoi", r.quoi, 40); b("sansVitesse", r.sansVitesse) } })
        o("jonction", t.jonction?.let { j ->
            objet {
                brut("modele", j.modele); n("m", j.m); brut("cote", j.cote); n("voies", j.voies); n("voiesSortie", j.voiesSortie)
                n("branches", j.branches); n("sortie", j.sortie); n("angle", j.angle)
                if (j.bras.isNotEmpty()) o("bras", JsonArray(j.bras.map { JsonPrimitive(it) }))
                tf("ville", j.ville, 40)
                tf("codeVoies", j.codeVoies, 64); tf("sortieNumero", j.sortieNumero, 12)
                if (j.numeros.isNotEmpty()) o("numeros", JsonArray(j.numeros.map { JsonPrimitive(propre(it, 24)) }))
                tf("vers", j.vers, 80)
                if (j.route.isNotEmpty()) o("route", JsonArray(j.route.map { JsonPrimitive(propre(it, 24)) }))
                o("suivant", j.suivant?.let { s -> objet { brut("picto", s.picto); t("texte", s.texte, 160); n("m", s.m) } })
            }
        })
        if (t.devant.isNotEmpty()) o("devant", JsonArray(t.devant.map { p ->
            objet {
                brut("t", p.t.lettre); n("m", p.m); t("nom", p.nom, 40); n("long", p.long); n("niveau", p.niveau); brut("sorte", p.sorte)
                tf("conseil", p.conseil, 60); n("prix", p.prix); n("lat", p.lat); n("lon", p.lon); p.estime?.let { b("estime", it) }
                brut("id", p.id); tf("detail", p.detail, 60); n("a", p.a); n("retardMin", p.retardMin); n("autreMin", p.autreMin)
                n("restos", p.restos); brut("cafe", p.cafe); p.toilettes?.let { b("toilettes", it) }; p.autoroute?.let { b("autoroute", it) }
            }
        }))
        o("meteoArrivee", t.meteoArrivee?.let { w -> objet { n("temp", w.temp); t("texte", w.texte, 40); brut("condition", w.condition) } })
        o("itineraires", t.itineraires?.let { i ->
            objet {
                n("a", i.a)
                o("choix", JsonArray(i.choix.map { c ->
                    objet {
                        n("min", c.min); n("km", c.km); n("bouchonsMin", c.bouchonsMin); t("nom", c.nom, 40); n("peageEur", c.peageEur)
                        n("totalEur", c.totalEur); b("estime", c.estime); b("zfe", c.zfe); if (c.peage) b("peage", true); tf("meteo", c.meteo, 40)
                    }
                }))
            }
        })
        o("dire", t.dire?.let { d -> objet { n("id", d.id); brut("sorte", d.sorte.mot); t("texte", d.texte, 300); n("a", d.a ?: t.a) } })
    }

    /* ----- La lecture stricte. ----- */

    private class Refus : Exception()
    private fun refus(): Nothing = throw Refus()
    private fun <T> T?.oblige(): T = this ?: refus()

    /** Les champs d'un objet : une clé hors de [permises] refuse tout ; chaque lecture rend null pour « absent » et refuse le reste. */
    private class Champs(val o: JsonObject, vararg permises: String) {
        init { if (!permises.toSet().containsAll(o.keys)) throw Refus() }

        private fun valeur(k: String): JsonPrimitive? = when (val e = o[k]) {
            null -> null
            is JsonNull -> throw Refus()
            is JsonPrimitive -> e
            else -> throw Refus()
        }

        fun entier(k: String, min: Long, max: Long): Long? {
            val p = valeur(k) ?: return null
            if (p.isString) throw Refus()
            val n = p.longOrNull ?: p.doubleOrNull?.takeIf { it.isFinite() && it == Math.floor(it) && Math.abs(it) <= 9.007199254740991e15 }?.toLong() ?: throw Refus()
            if (n < min || n > max) throw Refus()
            return n
        }

        fun petit(k: String, min: Int, max: Int): Int? = entier(k, min.toLong(), max.toLong())?.toInt()
        fun metres(k: String): Int? = petit(k, 0, MAX_METRES)
        fun ms(k: String): Long? = entier(k, 0, MAX_MS)

        fun nombre(k: String, min: Double, max: Double): Double? {
            val p = valeur(k) ?: return null
            if (p.isString) throw Refus()
            val d = p.doubleOrNull ?: throw Refus()
            if (!d.isFinite() || d < min || d > max) throw Refus()
            return d
        }

        fun lat(k: String = "lat"): Double? = nombre(k, -90.0, 90.0)
        fun lon(k: String = "lon"): Double? = nombre(k, -180.0, 180.0)

        fun bool(k: String): Boolean? {
            val p = valeur(k) ?: return null
            if (p.isString) throw Refus()
            return p.booleanOrNull ?: throw Refus()
        }

        /** La chaîne telle quelle (un mot d'une liste, un motif). */
        fun chaine(k: String): String? {
            val p = valeur(k) ?: return null
            if (!p.isString) throw Refus()
            return p.content
        }

        /** Le texte nettoyé et coupé ; vide, il vaut absent. */
        fun texte(k: String, max: Int): String? = chaine(k)?.let { propre(it, max) }?.takeIf { it.isNotEmpty() }

        fun objet(k: String): JsonObject? = when (val e = o[k]) {
            null -> null
            is JsonObject -> e
            else -> throw Refus()
        }

        fun liste(k: String, max: Int): List<JsonElement>? = when (val e = o[k]) {
            null -> null
            is JsonArray -> if (e.size > max) throw Refus() else e
            else -> throw Refus()
        }

        fun objets(k: String, max: Int): List<JsonObject>? = liste(k, max)?.map { it as? JsonObject ?: throw Refus() }

        /** Une liste de textes : chaque élément est une chaîne, nettoyée et coupée ; un élément vide refuse tout. */
        fun textes(k: String, max: Int, n: Int): List<String>? = liste(k, max)?.map { e ->
            val p = e as? JsonPrimitive ?: throw Refus()
            if (!p.isString) throw Refus()
            propre(p.content, n).ifEmpty { throw Refus() }
        }
    }

    private fun decode(o: JsonObject): TrameGuidage? = try { trame(o) } catch (_: Refus) { null }

    private fun picto(c: Champs): String = c.chaine("picto")?.takeIf { it in PICTOS }.oblige()

    private fun trame(o: JsonObject): TrameGuidage {
        val c = Champs(o, "v", "seq", "a", "guide", "destination", "virage", "reste", "route", "radar", "jonction", "devant", "meteoArrivee", "itineraires", "dire")
        return TrameGuidage(
            v = c.petit("v", VERSION, VERSION).oblige(),
            seq = c.entier("seq", 0, MAX_SEQ).oblige(),
            a = c.ms("a").oblige(),
            guide = c.bool("guide").oblige(),
            destination = c.objet("destination")?.let(::destination),
            virage = c.objet("virage")?.let(::virage),
            reste = c.objet("reste")?.let(::reste),
            route = c.objet("route")?.let { Champs(it, "rue", "limite").run { RouteTrame(texte("rue", 60), petit("limite", 5, 150)) } },
            radar = c.objet("radar")?.let {
                Champs(it, "m", "limite", "quoi", "sansVitesse").run { RadarTrame(metres("m").oblige(), texte("quoi", 40).oblige(), petit("limite", 5, 150), bool("sansVitesse") ?: false) }
            },
            jonction = c.objet("jonction")?.let(::jonction),
            devant = c.objets("devant", MAX_DEVANT)?.map(::point) ?: emptyList(),
            meteoArrivee = c.objet("meteoArrivee")?.let {
                Champs(it, "temp", "texte", "condition").run {
                    MeteoArriveeTrame(petit("temp", -80, 60).oblige(), texte("texte", 40).oblige(), chaine("condition")?.also { w -> if (!CONDITION.matches(w)) refus() })
                }
            },
            itineraires = c.objet("itineraires")?.let(::offre),
            dire = c.objet("dire")?.let {
                Champs(it, "id", "sorte", "texte", "a").run {
                    PhraseTrame(entier("id", 0, MAX_SEQ).oblige(), SortePhrase.de(chaine("sorte")).oblige(), texte("texte", 300).oblige(), ms("a").oblige())
                }
            },
        )
    }

    private fun lieu(o: JsonObject): LieuTrame = Champs(o, "nom", "lat", "lon").run { LieuTrame(texte("nom", 60).oblige(), lat().oblige(), lon().oblige()) }

    private fun destination(o: JsonObject): DestinationTrame = Champs(o, "nom", "lat", "lon", "etapes").run {
        DestinationTrame(texte("nom", 60).oblige(), lat().oblige(), lon().oblige(), objets("etapes", MAX_ETAPES)?.map(::lieu) ?: emptyList())
    }

    private fun virage(o: JsonObject): VirageTrame =
        Champs(o, "picto", "m", "texte", "puis", "puisM", "rue", "direction", "numeros", "sortie", "voies", "voiesM", "continuez", "puisPicto", "rang", "angle").run {
            VirageTrame(
                picto = picto(this), m = metres("m").oblige(), texte = texte("texte", 160).oblige(), puis = texte("puis", 80), puisM = metres("puisM"),
                rue = texte("rue", 60), direction = texte("direction", 80),
                numeros = textes("numeros", MAX_NUMEROS, 24) ?: emptyList(),
                sortie = texte("sortie", 12), voies = texte("voies", 64), voiesM = metres("voiesM"), continuez = bool("continuez") ?: false,
                puisPicto = chaine("puisPicto")?.also { if (it !in PICTOS) refus() }, rang = petit("rang", 1, 12), angle = petit("angle", -360, 360),
            )
        }

    private fun reste(o: JsonObject): ResteTrame = Champs(o, "m", "s", "arrivee", "bouchonsMin", "etape").run {
        ResteTrame(
            metres("m").oblige(), petit("s", 0, 864_000).oblige(), ms("arrivee").oblige(), petit("bouchonsMin", 0, 1440),
            objet("etape")?.let { Champs(it, "nom", "arrivee").run { EtapeReste(texte("nom", 60).oblige(), ms("arrivee").oblige()) } },
        )
    }

    private fun jonction(o: JsonObject): JonctionTrame =
        Champs(o, "modele", "m", "cote", "voies", "voiesSortie", "branches", "sortie", "angle", "bras", "ville", "suivant",
            "codeVoies", "sortieNumero", "numeros", "vers", "route").run {
            JonctionTrame(
                modele = chaine("modele")?.takeIf(MODELE::matches).oblige(), m = petit("m", MIN_JONCTION_M, MAX_METRES).oblige(),
                cote = chaine("cote")?.also { if (it != "g" && it != "d") refus() },
                voies = petit("voies", 1, 12), voiesSortie = petit("voiesSortie", 0, 12), branches = petit("branches", 0, 12), sortie = petit("sortie", 0, 12),
                angle = petit("angle", -360, 360),
                bras = liste("bras", MAX_BRAS)?.map { e -> Champs(JsonObject(mapOf("x" to e)), "x").petit("x", -360, 360).oblige() } ?: emptyList(),
                ville = texte("ville", 40),
                suivant = objet("suivant")?.let { Champs(it, "picto", "texte", "m").run { VirageSuivant(picto(this), texte("texte", 160).oblige(), metres("m").oblige()) } },
                codeVoies = texte("codeVoies", 64), sortieNumero = texte("sortieNumero", 12), numeros = textes("numeros", MAX_NUMEROS, 24) ?: emptyList(),
                vers = texte("vers", 80), route = textes("route", MAX_ROUTE, 24) ?: emptyList(),
            )
        }

    private fun point(o: JsonObject): PointDevant {
        val sorte = SortePoint.de((o["t"] as? JsonPrimitive)?.takeIf { it.isString }?.content).oblige()
        val c = when (sorte) {
            SortePoint.Radar, SortePoint.Etape -> Champs(o, "t", "m", "nom")
            SortePoint.Peage -> Champs(o, "t", "m", "nom", "prix", "estime")
            SortePoint.Station -> Champs(o, "t", "m", "nom", "prix", "lat", "lon")
            SortePoint.Bouchon -> Champs(o, "t", "m", "nom", "long", "niveau")
            SortePoint.Meteo -> Champs(o, "t", "m", "nom", "long", "sorte", "conseil")
            SortePoint.Alerte -> Champs(o, "t", "m", "nom", "id", "sorte", "long", "detail", "retardMin", "autreMin", "a")
            SortePoint.Aire -> Champs(o, "t", "m", "nom", "prix", "restos", "cafe", "toilettes", "autoroute", "lat", "lon")
        }
        val lat = c.lat()
        val lon = c.lon()
        if ((lat == null) != (lon == null) || (sorte == SortePoint.Aire && lat == null)) refus()
        val mot = c.chaine("sorte"); val id = c.chaine("id")
        if (mot != null && mot !in (if (sorte == SortePoint.Alerte) ALERTES else METEOS)) refus()
        if (id != null && !ID_ALERTE.matches(id)) refus()
        if (sorte == SortePoint.Alerte && (mot == null || id == null)) refus()
        return PointDevant(
            t = sorte, m = c.petit("m", -MAX_METRES, MAX_METRES).oblige(), nom = c.texte("nom", 40).oblige(), long = c.metres("long"),
            niveau = c.petit("niveau", 1, 2), sorte = mot, conseil = c.texte("conseil", 60),
            prix = c.nombre("prix", 0.0, if (sorte == SortePoint.Peage) 1_000.0 else 10.0), lat = lat, lon = lon,
            estime = if (sorte == SortePoint.Peage) c.bool("estime") else null,
            id = id, detail = c.texte("detail", 60), a = c.ms("a"), retardMin = c.petit("retardMin", 0, 1440), autreMin = c.petit("autreMin", 0, 1440),
            restos = c.petit("restos", 0, 50), cafe = c.chaine("cafe")?.also { if (it !in CAFES) refus() }, toilettes = c.bool("toilettes"), autoroute = c.bool("autoroute"),
        )
    }

    private fun offre(o: JsonObject): OffreItineraires = Champs(o, "a", "choix").run {
        val choix = objets("choix", MAX_CHOIX).oblige().map {
            Champs(it, "min", "km", "bouchonsMin", "nom", "peageEur", "totalEur", "estime", "zfe", "peage", "meteo").run {
                ChoixItineraire(
                    petit("min", 0, 14_400).oblige(), nombre("km", 0.0, 10_000.0).oblige(), texte("nom", 40).oblige(), petit("bouchonsMin", 0, 1440),
                    nombre("peageEur", 0.0, 1_000.0), nombre("totalEur", 0.0, 10_000.0), bool("estime") ?: false, bool("zfe") ?: false, texte("meteo", 40),
                    bool("peage") ?: false,
                )
            }
        }
        if (choix.isEmpty()) refus()
        OffreItineraires(ms("a").oblige(), choix)
    }

    /* ----- Les arguments des gestes (télécommande) : même rigueur, mais un nom trop long est refusé, pas coupé. ----- */

    internal fun geste(nom: String, a: JsonObject): GesteTrajet? = try {
        when (nom) {
            GesteTrajetWire.ALLER, GesteTrajetWire.ETAPE -> Champs(a, "lat", "lon", "nom").run {
                val lat = lat().oblige()
                val lon = lon().oblige()
                val lieu = nettoye(chaine("nom").oblige()).takeIf { it.isNotEmpty() && it.length <= GesteTrajetWire.MAX_NOM }.oblige()
                if (nom == GesteTrajetWire.ALLER) GesteTrajet.Aller(lat, lon, lieu) else GesteTrajet.Etape(lat, lon, lieu)
            }
            GesteTrajetWire.CHOISIR -> Champs(a, "a", "n").run { GesteTrajet.Choisir(ms("a").oblige(), petit("n", 0, MAX_CHOIX - 1).oblige()) }
            GesteTrajetWire.ARRETER -> Champs(a).run { GesteTrajet.Arreter }
            GesteTrajetWire.OUVRIR -> Champs(a).run { GesteTrajet.Ouvrir }
            GesteTrajetWire.CONTOURNER -> Champs(a, "id", "garder").run { GesteTrajet.Contourner(chaine("id")?.takeIf(ID_ALERTE::matches).oblige(), bool("garder")?.also { if (!it) throw Refus() } ?: false) }
            GesteTrajetWire.ETAPES -> Champs(a, "n", "ordre", "auto").run {
                val n = petit("n", 0, GesteTrajetWire.MAX_ETAPES).oblige()
                val auto = o["auto"]
                val ordre = liste("ordre", GesteTrajetWire.MAX_ETAPES)
                when {
                    auto != null && ordre == null -> { if (bool("auto") != true) refus(); GesteTrajet.Etapes(n, null) }
                    auto == null && ordre != null -> {
                        val rangs = ordre.map { e -> (e as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toIntOrNull() ?: refus() }
                        if (rangs.any { it !in 0 until n } || rangs.toSet().size != rangs.size) refus()
                        GesteTrajet.Etapes(n, rangs)
                    }
                    else -> refus()
                }
            }
            GesteTrajetWire.CARTE -> Champs(a, "theme").run {
                when (chaine("theme").oblige()) { GesteTrajetWire.NOIR -> GesteTrajet.Carte(true); GesteTrajetWire.HEURE -> GesteTrajet.Carte(false); else -> refus() }
            }
            else -> null
        }
    } catch (_: Refus) {
        null
    }
}

/** Ce que l'autoradio demande au téléphone pour le trajet (par la télécommande). */
sealed interface GesteTrajet {
    /** Y aller : pose la destination, calcule, publie l'offre d'itinéraires. */
    data class Aller(val lat: Double, val lon: Double, val nom: String) : GesteTrajet
    /** Un arrêt sur le chemin (refusé hors guidage). */
    data class Etape(val lat: Double, val lon: Double, val nom: String) : GesteTrajet
    /** Prendre l'itinéraire de rang [n] (0 le premier) de l'offre datée [a]. */
    data class Choisir(val a: Long, val n: Int) : GesteTrajet
    /** Arrêter le guidage. */
    data object Arreter : GesteTrajet
    /** Rouvrir la carte du téléphone (Explorer fermé pendant un guidage) : croquis 144. */
    data object Ouvrir : GesteTrajet
    /**
     * L'ancien choix de la carte de l'écran déporté, retiré le 24 décembre 2026 : la carte est celle d'Explorer. Encore lu
     * pour qu'un autoradio pas à jour reçoive une réponse, sans effet.
     */
    data class Carte(val noire: Boolean) : GesteTrajet
    /**
     * L'ordre des étapes (croquis 152), vu sur une liste de [n] étapes : [ordre] donne les rangs gardés, dans l'ordre voulu
     * (une étape absente est retirée) ; null : l'ordre automatique, au moins de chemin. Refusé si le téléphone n'a plus
     * [n] étapes (la liste a changé entre-temps).
     */
    data class Etapes(val n: Int, val ordre: List<Int>?) : GesteTrajet
    /** Prendre une autre route que celle de l'alerte [id] de la trame (croquis 247). */
    /** [garder] : « Continuer », la route reste malgré cette alerte. */
    data class Contourner(val id: String, val garder: Boolean = false) : GesteTrajet
}

/** Les gestes comme la télécommande les porte : le nom de l'action et ses arguments. */
object GesteTrajetWire {
    const val ALLER = "trajet_aller"
    const val ETAPE = "trajet_etape"
    const val CHOISIR = "trajet_choisir"
    const val ARRETER = "trajet_arreter"
    const val OUVRIR = "trajet_ouvrir"
    const val CARTE = "trajet_carte"
    const val ETAPES = "trajet_etapes"
    const val CONTOURNER = "trajet_contourner"
    /** Les étapes d'un trajet : 3 au plus (le service route). */
    const val MAX_ETAPES = 3
    const val NOIR = "noir"
    const val HEURE = "heure"
    const val MAX_NOM = 60
    val NOMS: List<String> = listOf(ALLER, ETAPE, CHOISIR, ARRETER, OUVRIR, CARTE, ETAPES, CONTOURNER)

    fun nom(g: GesteTrajet): String = when (g) {
        is GesteTrajet.Aller -> ALLER
        is GesteTrajet.Etape -> ETAPE
        is GesteTrajet.Choisir -> CHOISIR
        GesteTrajet.Arreter -> ARRETER
        GesteTrajet.Ouvrir -> OUVRIR
        is GesteTrajet.Carte -> CARTE
        is GesteTrajet.Etapes -> ETAPES
        is GesteTrajet.Contourner -> CONTOURNER
    }

    /** Côté autoradio : ce qui part par `POST /site/app/telecommande`. */
    fun ecrire(g: GesteTrajet): Pair<String, JsonObject> {
        fun lieu(lat: Double, lon: Double, nom: String) = JsonObject(linkedMapOf("lat" to JsonPrimitive(lat), "lon" to JsonPrimitive(lon), "nom" to JsonPrimitive(nom)))
        val args = when (g) {
            is GesteTrajet.Aller -> lieu(g.lat, g.lon, g.nom)
            is GesteTrajet.Etape -> lieu(g.lat, g.lon, g.nom)
            is GesteTrajet.Choisir -> JsonObject(linkedMapOf("a" to JsonPrimitive(g.a), "n" to JsonPrimitive(g.n)))
            GesteTrajet.Arreter, GesteTrajet.Ouvrir -> JsonObject(emptyMap())
            is GesteTrajet.Contourner -> JsonObject(mapOf("id" to JsonPrimitive(g.id)) + if (g.garder) mapOf("garder" to JsonPrimitive(true)) else emptyMap())
            is GesteTrajet.Carte -> JsonObject(mapOf("theme" to JsonPrimitive(if (g.noire) NOIR else HEURE)))
            is GesteTrajet.Etapes -> JsonObject(linkedMapOf("n" to JsonPrimitive(g.n),
                if (g.ordre == null) "auto" to JsonPrimitive(true) else "ordre" to kotlinx.serialization.json.JsonArray(g.ordre.map { JsonPrimitive(it) })))
        }
        return nom(g) to args
    }

    /** Côté téléphone : la lecture stricte ; null pour un nom inconnu, une clé de trop, un type faux, une borne passée. */
    fun lire(nom: String, arguments: JsonObject): GesteTrajet? = TrameGuidageWire.geste(nom, arguments)
}
