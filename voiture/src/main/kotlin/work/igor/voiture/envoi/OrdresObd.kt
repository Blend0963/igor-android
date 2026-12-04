package work.igor.voiture.envoi

import work.igor.voiture.Effacement
import work.igor.voiture.OrdreObd

/** L'ordre `obd` du site (plan 7, § 1.2) : « effacer » ou « relire » les défauts, et rien d'autre. */
object OrdresObd {
    fun lit(kind: String, value: String?): OrdreObd? = if (kind != "obd") null else when (value) {
        "effacer" -> OrdreObd.Effacer
        "relire" -> OrdreObd.Relire
        else -> null
    }

    /** On n'efface que moteur arrêté : régime nul ou non lu. */
    fun moteurArrete(regime: Double?): Boolean = regime == null || !regime.isFinite() || regime <= 0.0

    /** Le compte rendu d'un effacement refusé parce que le moteur tourne : il part dans la file ([Elements.effacement]). */
    fun refus(a: Long): Effacement = Effacement(reussi = false, message = "Moteur en marche : les défauts n'ont pas été effacés.", a = a)
}
