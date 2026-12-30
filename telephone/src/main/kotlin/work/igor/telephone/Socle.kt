package work.igor.telephone

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import work.igor.theme.SocleIgor

/**
 * Le contenu d'une activité d'Igor, posé dans le socle commun ([SocleIgor] : l'appui d'Igor au lieu du voile noir par
 * défaut de Compose). Toute activité l'emploie à la place de `setContent` (un essai le vérifie : SocleTest).
 */
internal fun ComponentActivity.poseIgor(contenu: @Composable () -> Unit) = setContent { SocleIgor(contenu = contenu) }
