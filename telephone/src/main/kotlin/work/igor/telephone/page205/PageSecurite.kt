package work.igor.telephone.page205

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import work.igor.commun.AlarmLevel
import work.igor.commun.Card
import work.igor.commun.SecurityCard
import work.igor.commun.SecurityLook
import work.igor.commun.View
import work.igor.commun.factText
import work.igor.commun.maquette.PageMaquette
import work.igor.commun.securityLook
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.maquette.TrouMaquette
import work.igor.telephone.maquette.maquetteIci

/*
 * La sécurité (croquis 205) : l'alarme, la maquette vue de l'entrée, la caméra et la clé. L'alarme se lit seulement : le site refuse
 * qu'un appareil l'arme, donc pas de bouton « Armer ». Quand elle est armée et que ce téléphone y a droit, « Désarmer » ouvre l'écran
 * du code, comme avant dans les réglages. « Aujourd'hui » n'est pas là : la maison ne garde pas ce journal pour l'application.
 */
@Composable
internal fun PageSecurite(vue: View, env: CardEnv, visible: Boolean) {
    val carte = remember(vue) { vue.cartes().filterIsInstance<SecurityCard>().first() }
    val faits = remember(vue) { vue.cartes().filterIsInstance<Card.Facts>() }
    val look = securityLook(carte, env.states)
    val desarme = LocalChemins.current.sorties.desarmer
    val maquette = maquetteIci(visible)
    val cle = remember(faits) { faits.flatMap { it.rows }.firstOrNull { CLE.containsMatchIn(it.name) } }
    PageObjet(objet = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.u)) {
            val danger = look.level == AlarmLevel.Armed || look.level == AlarmLevel.Alert
            Box(if (danger) Modifier.drawBehind { val g = size.width; drawCircle(Brush.radialGradient(.45f to Color(0x66FF5A62), 1f to Color.Transparent, radius = g), g) } else Modifier) {
                Rond(Traits205.cadenas, look.word, 118, couleur = when (look.level) { AlarmLevel.Off -> Tons.vert; AlarmLevel.Unknown -> Tons.pale; else -> Color(0xFFFF7A80) }, picto = 58, onClick = null)
            }
            Column(Modifier.weight(1f)) {
                Text(look.word.lowercase().replaceFirstChar { it.uppercase() }, style = mots(50, Tons.clair, FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (danger && desarme != null) "touchez Désarmer, puis le code" else look.detail, style = mots(25, Tons.pale), modifier = Modifier.padding(top = 4.u), maxLines = 2)
            }
        }
        if (maquette != null) TrouMaquette(maquette, PageMaquette.SECURITE, env, 450, visible)
    }) {
        if ((look.level == AlarmLevel.Armed || look.level == AlarmLevel.Alert) && desarme != null) GrandBouton("Désarmer l'alarme", onClick = desarme)
        val deux = buildList<@Composable (Modifier) -> Unit> {
            look.camera?.let { add { m -> Camera(look, env, m) } }
            cle?.let { r ->
                val (dit, alerte) = factText(r, env.states)
                add { m -> Tuile(Traits205.cadenas, "Clé", dit, m, couleur = if (alerte) Tons.ambre else Tons.vert.takeIf { dit != "—" }, muette = true) {} }
            }
        }
        if (deux.isNotEmpty()) Grille(2, deux)
        // Le reste de l'état de la maison (portes, fenêtres…), sans la clé déjà montrée.
        faits.forEach { f ->
            val lignes = f.rows.filter { it !== cle }
            if (lignes.isNotEmpty()) Carte(f.title) {
                lignes.forEachIndexed { i, r -> val (dit, alerte) = factText(r, env.states); LigneFait(r.name, dit, alerte, i == 0) }
            }
        }
        AutresCartes(vue, faits + carte, env)
    }
}

private val CLE = Regex("(?<!\\p{L})cl[ée]s?(?!\\p{L})", RegexOption.IGNORE_CASE)

/** Un état de la maison, sur une ligne. */
@Composable
internal fun LigneFait(nom: String, valeur: String, alerte: Boolean, premiere: Boolean) = Row(
    Modifier.fillMaxWidth().then(if (premiere) Modifier else Modifier.drawBehind { drawRect(Color.White.copy(alpha = .06f), size = Size(size.width, 1.dp.toPx())) }).padding(vertical = 14.u),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(nom, style = mots(25, Tons.clair), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    Text(valeur, style = mots(25, if (alerte) Tons.ambre else Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.u))
}

/** La caméra : la rendre privée arrête la surveillance, donc se confirme d'un second toucher (comme avant). */
@Composable
private fun Camera(look: SecurityLook, env: CardEnv, m: Modifier) {
    val appel = look.cameraCall.takeIf { !env.tablet }
    var demande by remember { mutableStateOf(false) }
    LaunchedEffect(demande) { if (demande) { delay(5_000); demande = false } }
    val privee = look.camera == "caméra privée"; val injoignable = look.camera == "caméra injoignable"
    Tuile(
        Traits205.oeil, "Caméra", if (demande) "touchez encore pour couper" else look.camera!!.removePrefix("caméra "), m,
        couleur = when { demande -> Tons.ambre; privee || injoignable -> null; else -> Tons.vert }, pale = injoignable,
    ) { if (appel != null) { if (look.cameraConfirm && !demande) demande = true else { demande = false; env.onCall(appel) } } }
}
