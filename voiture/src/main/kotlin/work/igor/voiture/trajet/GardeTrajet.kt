package work.igor.voiture.trajet

import work.igor.voiture.Trajet

/**
 * La forme gardée du trajet en cours : il survit à l'arrêt de l'application (les autoradios qui arrêtent de force
 * toutes les applications à la coupure du contact le perdraient à chaque plein). Porté du `TripStore` d'obd2mqtt :
 * du texte « clé=valeur;… », sans bibliothèque.
 */
object GardeTrajet {
    fun encode(t: Trajet): String = listOf(
        "id" to t.id, "start" to t.startMs, "end" to t.endMs, "km" to t.distanceKm,
        "driving" to t.drivingSeconds, "idle" to t.idleSeconds,
        "maxKmh" to t.maxSpeedKmh, "maxRpm" to t.maxRpm, "maxCoolant" to t.maxCoolantC,
        "fuel" to t.fuelLitres, "accel" to t.harshAccelerations, "brake" to t.harshBrakings,
        "overRev" to t.overRevs, "coldOverRev" to t.coldOverRevs, "crank" to t.crankVoltage,
        "t0100" to t.zeroTo100Seconds, "t80120" to t.eightyTo120Seconds,
        "sharp" to t.sharpAccelSeconds, "firm" to t.firmBrakeSeconds, "highRpm" to t.highRpmSeconds, "fast" to t.fastSeconds,
    ).joinToString(";") { (k, v) -> "$k=${v ?: ""}" }

    /** Null quand le texte est abîmé : mieux vaut perdre un trajet que faire tomber le service. */
    fun decode(texte: String): Trajet? = runCatching {
        val m = texte.split(";").associate { it.substringBefore("=") to it.substringAfter("=") }
        fun d(k: String) = m.getValue(k).toDouble().also { require(it.isFinite()) }
        fun dn(k: String) = m[k]?.takeIf { it.isNotEmpty() }?.toDouble()?.also { require(it.isFinite()) }
        fun i(k: String) = m.getValue(k).toInt()
        val depart = m.getValue("start").toLong()
        Trajet(
            id = m["id"]?.toLongOrNull() ?: depart, active = true, startMs = depart, endMs = m.getValue("end").toLong(),
            distanceKm = d("km"), drivingSeconds = d("driving"), idleSeconds = d("idle"),
            maxSpeedKmh = d("maxKmh"), maxRpm = d("maxRpm"), maxCoolantC = dn("maxCoolant"),
            fuelLitres = d("fuel"), harshAccelerations = i("accel"), harshBrakings = i("brake"),
            overRevs = i("overRev"), coldOverRevs = i("coldOverRev"), crankVoltage = dn("crank"),
            zeroTo100Seconds = dn("t0100"), eightyTo120Seconds = dn("t80120"),
            fuelRateLh = null, fuelL100 = null,
            // Absents d'une garde écrite avant la note au temps : zéro
            sharpAccelSeconds = dn("sharp") ?: 0.0, firmBrakeSeconds = dn("firm") ?: 0.0,
            highRpmSeconds = dn("highRpm") ?: 0.0, fastSeconds = dn("fast") ?: 0.0,
        )
    }.getOrNull()
}
