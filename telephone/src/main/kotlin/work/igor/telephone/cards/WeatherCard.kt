package work.igor.telephone.cards

import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.Card
import work.igor.telephone.IgorColors
import kotlin.math.roundToInt

internal val SKY = mapOf(
    "clear-night" to "nuit claire", "cloudy" to "couvert", "fog" to "brouillard", "hail" to "grêle", "lightning" to "orage",
    "lightning-rainy" to "orage et pluie", "partlycloudy" to "éclaircies", "pouring" to "averses", "rainy" to "pluie",
    "snowy" to "neige", "snowy-rainy" to "neige et pluie", "sunny" to "ensoleillé", "windy" to "venteux", "windy-variant" to "venteux", "exceptional" to "exceptionnel",
)

@Composable
fun WeatherCard(card: Card.Weather, env: CardEnv) {
    val s = env.states[card.entity]
    val t = (s?.attributes?.get("temperature") as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
    val hum = (s?.attributes?.get("humidity") as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
    val wind = (s?.attributes?.get("wind_speed") as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
    // The integration's own name (« Météo-France forecast for city… ») says nothing: « météo ».
    // Touchée : l'écran Météo (prévisions, pluie, vigilance, air, pollens), sur le téléphone.
    val ouvre = env.onMeteo
    Frame("météo", if (ouvre != null) androidx.compose.ui.Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = ouvre) else androidx.compose.ui.Modifier) {
        Text(t?.let { "${it.roundToInt()}°" } ?: "—", style = text.copy(fontSize = 40.sp, fontWeight = FontWeight.Light))
        Text(
            listOfNotNull(s?.state?.let { SKY[it] ?: it }, hum?.let { "humidité ${it.roundToInt()} %" }, wind?.let { "vent ${it.roundToInt()} km/h" }).joinToString(" · "),
            style = text.copy(color = IgorColors.pale, fontSize = 13.sp),
        )
    }
}
