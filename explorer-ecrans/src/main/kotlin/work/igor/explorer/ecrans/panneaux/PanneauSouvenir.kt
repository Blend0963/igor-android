package work.igor.explorer.ecrans.panneaux

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.Photos
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Texte

/**
 * Les souvenirs (inventaire § 18) : la photo (1024 px, souvenirs/thumb), on glisse vers les autres prises au même
 * endroit, sa date et son heure, « Y aller ». Sans photo choisie : ce que le calque a trouvé, ou « réglez Nextcloud ».
 */
@Composable
fun PanneauSouvenir(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val s = etat.souvenirs
    val visionneuse by s.visionneuse.collectAsState()
    val indice by s.indice.collectAsState()
    val image by s.image.collectAsState()
    val imageMot by s.imageMot.collectAsState()
    val message by s.message.collectAsState()
    val p = visionneuse.getOrNull(indice)
    if (p == null) {
        TitrePanneau("Souvenirs")
        Mot(message ?: "Allumez le calque « Souvenirs » : vos photos apparaissent là où elles ont été prises.")
        return
    }
    TitrePanneau(Photos.titre(p, s.zone))
    val bitmap = remember(image) { image?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() } }
    Box(
        Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(16.dp)).background(Couleurs.carte2)
            .pointerInput(p.id) {
                var dx = 0f
                detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
                    if (dx < -60) s.suivante() else if (dx > 60) s.precedente()
                }) { _, d -> dx += d }
            }
            .semantics { contentDescription = "Photo ${indice + 1} sur ${visionneuse.size}" },
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) Image(bitmap, p.nom, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Texte(imageMot ?: if (image != null) "Photo illisible" else "Chargement…", Couleurs.pale, 14.sp)
        if (indice > 0) Fleche("chevron-left", "Photo précédente", Modifier.align(Alignment.CenterStart)) { s.precedente() }
        if (indice < visionneuse.lastIndex) Fleche("chevron-right", "Photo suivante", Modifier.align(Alignment.CenterEnd)) { s.suivante() }
    }
    Texte(Photos.detail(p, indice, visionneuse.size, s.zone), Couleurs.pale, 13.5.sp, Modifier.padding(top = 8.dp))
    Boutons(
        Triple("Y aller", "directions") {
            etat.itineraires.destination.value = Destination(p.position, Photos.nomDestination(p.prise, s.zone), emptyList(), emptyList())
            etat.panneaux.ouvre(Panneau.ITINERAIRES)
        },
        Triple("Voir sur la carte", "map-marker") { ctx.carte.recentre(p.position, 17.0) },
    )
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun Fleche(picto: String, nom: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.padding(8.dp).size(40.dp).clip(CircleShape).background(Couleurs.carteVoile).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = nom }, contentAlignment = Alignment.Center) { Picto(picto, Couleurs.texte, 24.dp) }
}
