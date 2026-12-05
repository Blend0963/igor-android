package work.igor.voiture.ecrans

/**
 * Les chiffres d'usine du moteur, champ par champ, avec leurs bornes. Réglés sur l'autoradio (gardés sur l'appareil),
 * ils passent avant ceux du carnet d'Igor : le carnet ne remplit que les champs vides. Fonctions pures (ChiffresMoteurTest).
 */
enum class ChampMoteur(val nom: String, val unite: String, val min: Int, val max: Int, val facultatif: Boolean = false) {
    Chevaux("Puissance maximale", "ch", 1, 2000),
    RegimePuissance("Régime de puissance maximale", "tr/min", 100, 20000),
    Couple("Couple maximal", "N·m", 1, 5000),
    RegimeCouple("Régime du couple maximal", "tr/min", 100, 20000),
    /** La fin du plateau de couple (2 750 tr/min s'il n'est pas réglé). */
    FinPlateau("Couple maximal jusqu'à", "tr/min", 100, 20000, facultatif = true),
    ;

    /** Le chiffre tapé (les espaces sont permises : « 20 000 »), s'il est entier et dans ses bornes ; sinon null. */
    fun lit(texte: String): Int? {
        val t = texte.replace(" ", "").replace(" ", "").trim()
        if (t.isEmpty() || t.length > 6 || !t.all { it.isDigit() }) return null
        return t.toInt().takeIf { it in min..max }
    }

    fun valide(v: Int): Boolean = v in min..max

    /** « entre 1 et 2 000 ». */
    val bornes: String get() = "entre ${Textes.entier(min)} et ${Textes.entier(max)}"
}

object ChiffresMoteur {
    /** Le plateau du couple finit là s'il n'est pas réglé. */
    const val FIN_PLATEAU_DEFAUT = 2750

    /**
     * Les chiffres utilisés : pour chaque champ, celui réglé ici, sinon celui d'Igor. Sans les quatre premiers (dans leurs
     * bornes), rien n'est estimé : null.
     */
    fun fusion(locaux: Map<ChampMoteur, Int>, igor: Map<ChampMoteur, Int>): MoteurUsine? {
        fun champ(c: ChampMoteur): Int? = (locaux[c] ?: igor[c])?.takeIf(c::valide)
        return MoteurUsine(
            champ(ChampMoteur.Chevaux) ?: return null, champ(ChampMoteur.RegimePuissance) ?: return null,
            champ(ChampMoteur.Couple) ?: return null, champ(ChampMoteur.RegimeCouple) ?: return null,
            finPlateau = champ(ChampMoteur.FinPlateau),
        )
    }
}
