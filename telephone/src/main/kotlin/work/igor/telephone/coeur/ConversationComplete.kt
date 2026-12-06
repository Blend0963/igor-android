package work.igor.telephone.coeur

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import work.igor.telephone.ExtrasConversation

/**
 * Les images et la lecture à voix haute de la conversation, prêtes à passer à `ConversationView(extras = …)`.
 * [dit] : une phrase à montrer (un refus d'image, une voix qui ne répond pas). Les images partent avec
 * `House.talk.say(q, PiecesConversation.prends())`.
 */
@Composable
fun rememberExtrasConversation(dit: (String) -> Unit): ExtrasConversation {
    val ctx = LocalContext.current
    val images by PiecesConversation.images.collectAsState()
    val lecture by LectureVoix.texte.collectAsState()
    val (joindre, photo) = rememberPieces(onImage = { img -> PiecesConversation.ajoute(img)?.let(dit) }, onRefus = dit)
    return ExtrasConversation(images, joindre, photo, PiecesConversation::retire, { t -> LectureVoix.bascule(ctx, t, dit) }, lecture)
}
