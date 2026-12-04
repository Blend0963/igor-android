package work.igor.voiture.obd

import kotlinx.coroutines.CancellationException
import work.igor.voiture.CodeDefaut
import work.igor.voiture.Defauts
import work.igor.voiture.Effacement
import work.igor.voiture.Horloge
import work.igor.voiture.Moniteur

/** Les codes défaut d'une réponse aux modes 03, 07 ou 0A (sans en-têtes). Porté d'obd2mqtt. */
object DtcParser {

    private val RANG_DE_TRAME = Regex("^([0-9A-F]):\\s*(.*)$")
    private val LIGNE_HEXA = Regex("^[0-9A-F ]+$")

    /**
     * - CAN (ISO 15765) : `43 02 01 33 04 20` — un octet de compte suit l'octet du mode ; les longues listes
     *   arrivent en plusieurs trames, lignes `0: …` / `1: …`, après une ligne qui donne le nombre d'octets.
     * - KWP2000 / ISO 9141 : `43 01 33 04 20 00 00` — trois codes par ligne, complétée de zéros, une ligne par message.
     *
     * [isCan] vient du protocole trouvé ; inconnu, c'est la parité du nombre d'octets qui tranche.
     */
    fun parse(response: String, mode: Int, isCan: Boolean?): List<String> {
        val messages = mutableListOf<MutableList<Int>>()
        response.uppercase().split('\r', '\n').map { it.trim() }.forEach { ligne ->
            val trame = RANG_DE_TRAME.find(ligne)
            when {
                trame != null -> {
                    val octets = hexa(trame.groupValues[2]) ?: return@forEach
                    if (trame.groupValues[1] == "0" || messages.isEmpty()) messages.add(octets.toMutableList())
                    else messages.last().addAll(octets)
                }
                !LIGNE_HEXA.matches(ligne) -> Unit                      // NO DATA, SEARCHING..., BUS INIT
                ligne.replace(" ", "").length == 3 -> Unit              // le nombre d'octets en plusieurs trames, « 00A »
                else -> hexa(ligne)?.let { messages.add(it.toMutableList()) }
            }
        }

        val modeRepondu = 0x40 + mode
        return messages
            .filter { it.firstOrNull() == modeRepondu }
            .flatMap { message ->
                val reste = message.drop(1)
                val compte = isCan ?: (reste.size % 2 == 1)
                val paires = if (compte) reste.drop(1).take(2 * (reste.firstOrNull() ?: 0)) else reste
                paires.chunked(2).filter { it.size == 2 && (it[0] != 0 || it[1] != 0) }.map { decode(it[0], it[1]) }
            }
            .distinct()
    }

    /** `01 33` → « P0133 », `C1 23` → « U0123 ». */
    fun decode(b1: Int, b2: Int): String {
        val lettre = "PCBU"[(b1 shr 6) and 0x3]
        return "%c%d%X%02X".format(lettre, (b1 shr 4) and 0x3, b1 and 0xF, b2)
    }

    private fun hexa(texte: String): List<Int>? {
        val serre = texte.replace(" ", "")
        if (serre.isEmpty() || serre.length % 2 != 0) return null
        return serre.chunked(2).map { it.toIntOrNull(16) ?: return null }
    }
}

/** Le voyant et les moniteurs antipollution (PID 01 01, octets A à D). Porté d'obd2mqtt. */
object ReadinessParser {

    private val ESSENCE = listOf(
        "Catalyseur", "Catalyseur chauffé", "Système d'évaporation", "Air secondaire",
        null, "Sonde lambda", "Chauffage sonde lambda", "EGR / distribution variable"
    )
    private val DIESEL = listOf(
        "Catalyseur NMHC", "Réduction des NOx", null, "Pression de suralimentation",
        null, "Capteur gaz d'échappement", "Filtre à particules", "EGR / distribution variable"
    )

    /** Le voyant moteur et les moniteurs que le calculateur connaît ; null si la réponse est trop courte. */
    fun parse(bytes: ByteArray): Pair<Boolean, List<Moniteur>>? {
        if (bytes.size < 4) return null
        val a = bytes.u(0); val b = bytes.u(1); val c = bytes.u(2); val d = bytes.u(3)
        val moniteurs = mutableListOf<Moniteur>()
        listOf("Ratés d'allumage", "Système carburant", "Composants").forEachIndexed { i, nom ->
            if (b and (1 shl i) != 0) moniteurs += Moniteur(nom, complet = b and (1 shl (i + 4)) == 0)
        }
        val noms = if (b and 0x08 != 0) DIESEL else ESSENCE
        noms.forEachIndexed { i, nom ->
            if (nom != null && c and (1 shl i) != 0) moniteurs += Moniteur(nom, complet = d and (1 shl i) == 0)
        }
        return (a and 0x80 != 0) to moniteurs
    }
}

/**
 * Lit les défauts du calculateur du moteur (voyant et moniteurs par 01 01, codes enregistrés par le mode 03, codes
 * en attente par le mode 07) et les efface (mode 04). Porté du `DtcReader` d'obd2mqtt ; le dernier effacement
 * accompagne les lectures suivantes.
 */
class LecteurDefauts(private val elm: Elm327, private val horloge: Horloge) {

    @Volatile private var dernierEffacement: Effacement? = null

    suspend fun lit(): Defauts {
        val can = elm.protocole?.estCan
        val etat = ObdResponseParser.extractDataBytes(elm.commande("0101"), 0x01)?.let { ReadinessParser.parse(it) }
        val codes = DtcParser.parse(elm.commande("03"), 0x03, can)
        val enAttente = DtcParser.parse(elm.commande("07"), 0x07, can)
        return Defauts(
            voyant = etat?.first,
            codes = codes.map(::decrit),
            enAttente = enAttente.map(::decrit),
            moniteurs = etat?.second.orEmpty(),
            a = horloge.maintenant(),
            effacement = dernierEffacement,
        )
    }

    /**
     * Mode 04 : efface les codes enregistrés, les données figées et les moniteurs. **Refusé moteur tournant**
     * ([regime] au-dessus de [REGIME_TOURNANT]) sans rien envoyer à la voiture ; [regime] null (pas encore lu) laisse
     * le calculateur juger. Une panne de liaison rend un effacement raté, pas une exception.
     */
    suspend fun efface(regime: Double?): Effacement {
        val resultat = if (regime != null && regime >= REGIME_TOURNANT) {
            Effacement(false, "Moteur tournant : coupez le moteur en laissant le contact", horloge.maintenant())
        } else try {
            val reponse = elm.commande("04", delaiMs = 10_000).uppercase().replace(Regex("\\s+"), "")
            val (reussi, message) = when {
                reponse.contains("7F0422") -> false to "Refusé par le calculateur : coupez le moteur en laissant le contact"
                reponse.contains("7F04") -> false to "Refusé par le calculateur (${reponse.take(12)})"
                reponse.contains("44") -> true to "Défauts effacés"
                else -> false to "Pas de réponse du calculateur (contact mis ?)"
            }
            Effacement(reussi, message, horloge.maintenant())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Effacement(false, "Erreur : ${e.message}", horloge.maintenant())
        }
        dernierEffacement = resultat
        return resultat
    }

    private fun decrit(code: String) = CodeDefaut(code, DtcDescriptions.describe(code))

    companion object {
        /** Au-dessus, le moteur tourne (le même seuil que le départ d'un trajet). */
        const val REGIME_TOURNANT = 300.0
    }
}
