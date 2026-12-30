package work.igor.telephone.page205

import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import java.time.Duration
import java.time.OffsetDateTime
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import java.time.Instant
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Aim
import work.igor.commun.EntityState
import work.igor.commun.MusicButton
import work.igor.commun.MusicCard
import work.igor.commun.NowPlaying
import work.igor.commun.ServiceCall
import work.igor.commun.View
import work.igor.commun.favoriteCall
import work.igor.commun.musicCall
import work.igor.commun.nowPlaying
import work.igor.commun.volumeCall
import work.igor.telephone.cards.CardEnv

/*
 * La musique (croquis 205) : une pochette et son disque, le titre, l'avancée, les cinq boutons, où elle joue. La pochette est le
 * dessin du croquis : la maison ne donne pas la vraie à l'application. L'avancée, l'aléatoire et la répétition ne sont là que si le
 * lecteur les dit ; « À suivre » n'y est pas : rien ne le donne. Gardés d'avant : le volume, les favoris, les musiques reconnues.
 */

/** Où en est le morceau : [position] et [duree] en secondes. */
internal data class Avancee(val position: Double, val duree: Double) {
    val part: Float get() = (position / duree).toFloat().coerceIn(0f, 1f)
    companion object {
        /** D'après ce que dit le lecteur ; null s'il ne donne pas les deux. Il joue : la position avance depuis qu'il l'a dite. */
        fun de(s: EntityState?, maintenant: Instant): Avancee? {
            val duree = s?.attribut("media_duration")?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: return null
            val dite = s.attribut("media_position")?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: return null
            val depuis = if (s.state != "playing") 0.0 else s.attribut("media_position_updated_at")?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }
                ?.let { Duration.between(it, maintenant).toMillis() / 1000.0 } ?: 0.0
            return Avancee((dite + depuis.coerceAtLeast(0.0)).coerceAtMost(duree), duree)
        }
        fun temps(s: Double): String { val t = s.toLong(); val h = t / 3600; return if (h > 0) "%d:%02d:%02d".format(h, t / 60 % 60, t % 60) else "%d:%02d".format(t / 60, t % 60) }
    }
}

@Composable
internal fun PageMusique(vue: View, env: CardEnv, visible: Boolean) {
    val carte = remember(vue) { vue.cartes().filterIsInstance<MusicCard>().first() }
    // Par le site d'Igor (croquis 238). Il ne la donne pas à cet appareil, ou pas encore : les entités, comme avant.
    env.musique?.let { m -> if (!m.absente) return PageMusiqueMaison(m, { env.now().toInstant().toEpochMilli() }, visible) { Reste(vue, carte, env, m.etat) } }
    var lecteur by rememberSaveable(carte.players) { mutableStateOf(carte.players.first()) }
    val etat = env.states[lecteur]
    val joue = nowPlaying(lecteur, etat)
    PageObjet(objet = {
        Pochette()
        Text(joue.title, style = mots(48, Tons.clair, FontWeight.Light), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(top = 26.u))
        Text(joue.detail.ifBlank { joue.who }, style = mots(25, Tons.pale), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(top = 4.u))
    }) {
        val passe = maintenantALaSeconde(env, visible && joue.playing)
        Avancee.de(etat, passe)?.let { a -> Avance(a) { p -> env.onCall(ServiceCall("media_player.media_seek", lecteur, JsonObject(mapOf("seek_position" to JsonPrimitive((p * a.duree).roundToInt()))))) } }
        Boutons(lecteur, etat, joue, env)
        Carte("Où") {
            Pilules { carte.players.forEach { id -> Pilule(env.states[id]?.name ?: id, ton = if (id == lecteur) TonPilule.CHOISI else TonPilule.ORDINAIRE) { lecteur = id } } }
            joue.volume?.let { v ->
                var tenu by remember(lecteur, v) { mutableStateOf<Float?>(null) }
                Row(Modifier.fillMaxWidth().padding(top = 32.u, bottom = 12.u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u)) {
                    Picto(Traits205.son, Tons.pale, 30.u)
                    Curseur(tenu ?: (v / 100f), Tons.violet, "Volume", Modifier.weight(1f), onChange = { tenu = it }) { tenu = it; env.onCall(volumeCall(lecteur, it * 100)) }
                    Text("${((tenu ?: (v / 100f)) * 100).roundToInt()}", style = chiffres(27, Tons.clair), textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 40.u))
                }
            }
        }
        if (carte.favorites.isNotEmpty()) Carte("Favoris") {
            Pilules { carte.favorites.forEach { f -> Pilule(f.name, actif = !joue.gone) { env.onCall(favoriteCall(lecteur, f)) } } }
        }
        env.sousLecteur?.let { f -> carte.players.firstOrNull()?.let { f(it) } }
        AutresCartes(vue, listOf(carte), env)
    }
}

/** L'instant, relu chaque seconde tant que [court]. */
@Composable
private fun maintenantALaSeconde(env: CardEnv, court: Boolean): Instant {
    var t by remember { mutableStateOf(env.now().toInstant()) }
    if (!LocalInspectionMode.current) LaunchedEffect(court) { while (court) { t = env.now().toInstant(); delay(1_000) } }
    return t
}

@Composable
private fun Avance(a: Avancee, onPlace: (Float) -> Unit) {
    var tenue by remember { mutableStateOf<Float?>(null) }
    // La place choisie reste montrée jusqu'à ce que le lecteur redise où il en est.
    LaunchedEffect(tenue) { if (tenue != null) { delay(2_500); tenue = null } }
    Column(Modifier.padding(horizontal = 8.u)) {
        Curseur(tenue ?: a.part, Tons.violet, "Avancée du morceau", Modifier.padding(top = 14.u), onChange = { tenue = it }) { tenue = it; onPlace(it) }
        Row(Modifier.fillMaxWidth().padding(top = 12.u), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(Avancee.temps(tenue?.let { it * a.duree } ?: a.position), style = chiffres(22, Tons.pale))
            Text(Avancee.temps(a.duree), style = chiffres(22, Tons.pale))
        }
    }
}

@Composable
private fun Boutons(lecteur: String, etat: EntityState?, joue: NowPlaying, env: CardEnv) {
    val hasard = etat?.attribut("shuffle")?.toBooleanStrictOrNull(); val encore = etat?.attribut("repeat")?.takeIf { it in setOf("off", "all", "one") }
    val seuls = hasard == null && encore == null
    fun appelle(service: String, cle: String, v: JsonPrimitive) = env.onCall(ServiceCall("media_player.$service", lecteur, JsonObject(mapOf(cle to v)), Aim(attributes = mapOf((if (cle == "shuffle") "shuffle" else "repeat") to v))))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (seuls) Arrangement.spacedBy(38.u, Alignment.CenterHorizontally) else Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        val vif = !joue.gone
        if (hasard != null) Rond(Traits205.aleatoire, if (hasard) "Lecture aléatoire, oui" else "Lecture aléatoire, non", 92, couleur = if (hasard) Tons.violet else null, picto = 42, actif = vif) { appelle("shuffle_set", "shuffle", JsonPrimitive(!hasard)) }
        Rond(Traits205.precedent, "Précédent", 92, picto = 42, actif = vif) { env.onCall(musicCall(lecteur, MusicButton.Previous)) }
        Rond(if (joue.playing) Traits205.pause else Traits205.lecture, if (joue.playing) "Pause" else "Lecture", 124, fort = true, picto = 56, actif = vif) { env.onCall(musicCall(lecteur, MusicButton.PlayPause)) }
        Rond(Traits205.suivant, "Suivant", 92, picto = 42, actif = vif) { env.onCall(musicCall(lecteur, MusicButton.Next)) }
        if (encore != null) Rond(Traits205.repetition, when (encore) { "all" -> "Répéter tout"; "one" -> "Répéter ce morceau"; else -> "Répéter, non" }, 92, couleur = if (encore != "off") Tons.violet else null, picto = 42, actif = vif) {
            appelle("repeat_set", "repeat", JsonPrimitive(when (encore) { "off" -> "all"; "all" -> "one"; else -> "off" }))
        }
    }
}

/** La pochette et son disque, comme dessinés sur le croquis. */
@Composable
private fun Pochette() = Canvas(Modifier.fillMaxWidth().padding(horizontal = 20.u).height(430.u)) {
    val k = size.height / 430f
    // Le disque, à droite, derrière.
    val r = 175 * k; val c = Offset(size.width - r, 40 * k + r)
    drawCircle(Brush.radialGradient(.7f to Color.Black.copy(alpha = .5f), 1f to Color.Transparent, center = c + Offset(0f, 26 * k), radius = r * 1.2f), r * 1.2f, c + Offset(0f, 26 * k))
    drawCircle(Color(0xFF0F0F0F), r, c)
    var x = 7f; while (x < 174) { drawCircle(Color(0xFF262626), x * k, c, style = Stroke(2f * k)); x += 8f }
    drawCircle(Brush.sweepGradient(0f to Color(255, 255, 255, 30), .07f to Color.Transparent, .33f to Color.Transparent, .43f to Color(255, 255, 255, 33), .55f to Color.Transparent, .83f to Color.Transparent, 1f to Color(255, 255, 255, 30), center = c), r, c)
    drawCircle(Color(0xFF0C0C0C), r * .212f, c); drawCircle(Color(0xFFC2556E), r * .184f, c)
    // La pochette.
    val cote = Size(410 * k, 410 * k); val coin = CornerRadius(30 * k)
    val forme = Path().apply { addRoundRect(RoundRect(Rect(Offset(0f, 10 * k), cote), coin)) }
    drawIntoCanvas { t ->
        val p = android.graphics.Paint().apply { isAntiAlias = true; color = android.graphics.Color.BLACK; setShadowLayer(80 * k, 0f, 40 * k, android.graphics.Color.argb(150, 0, 0, 0)) }
        t.nativeCanvas.drawRoundRect(0f, 10 * k, cote.width, 10 * k + cote.height, coin.x, coin.y, p)
    }
    clipPath(forme) {
        val o = Offset(0f, 10 * k); val w = cote.width; val h = cote.height
        drawRect(Brush.linearGradient(listOf(Color(0xFFC2556E), Color(0xFF40275F)), o + Offset(w * .3f, -h * .05f), o + Offset(w * .7f, h * 1.05f)), o, cote)
        // Deux lueurs en ellipse : l'une violette en bas à gauche, l'autre dorée en haut à droite.
        fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, teinte: Color, fin: Float) = withTransform({ translate(o.x + w * cx, o.y + h * cy); scale(rx * w, ry * h, Offset.Zero) }) {
            drawCircle(Brush.radialGradient(0f to teinte, fin to teinte.copy(alpha = 0f), 1f to teinte.copy(alpha = 0f), center = Offset.Zero, radius = 1f), 1f, Offset.Zero)
        }
        ellipse(.18f, .84f, .7f, .7f, Color(0xFF4A2F8F), .7f); ellipse(.72f, .24f, .6f, .55f, Color(0xFFFFCF8A), .62f)
    }
}
