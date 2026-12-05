package work.igor.voiture.obd

/**
 * Les PID connus du mode 22 (propres au constructeur).
 *
 * On les trouve par un balayage complet puis l'étude des octets bruts ; on les ajoute ici quand
 * ils sont identifiés. Clé : le PID de deux octets. La formule reçoit les octets APRÈS l'en-tête 62 XXYY.
 * Vide tant que rien n'est identifié : le balayage du mode 22 est alors sauté.
 */
object Mode22Registry {

    val definitions: Map<Int, PidDefinition> = mapOf(
        // Exemple de forme :
        // 0x1234 to PidDefinition(0x1234, "Name", "unit", "classe") { b -> b.u(0) - 40.0 }
    )

    fun getOrUnknown(pid: Int): PidDefinition = definitions[pid] ?: PidDefinition(
        pid = pid,
        name = "M22 0x${pid.toString(16).padStart(4, '0').uppercase()}",
        unit = "",
        classe = null,
        formula = { b ->
            when {
                b.size >= 2 -> (b.u(0) * 256 + b.u(1)).toDouble()
                b.isNotEmpty() -> b.u(0).toDouble()
                else -> 0.0
            }
        }
    )
}
