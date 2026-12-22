package work.igor.telephone.coeur.pieces

import work.igor.telephone.coeur.plein
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import work.igor.commun.coeur.BoutonPiece
import work.igor.commun.coeur.Composition
import work.igor.commun.coeur.ContenuPiece
import work.igor.commun.coeur.PieceIgor
import work.igor.commun.coeur.PiecesIgor
import work.igor.commun.coeur.ResultatAgir
import work.igor.commun.coeur.Sorte
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.txt
import work.igor.telephone.coeur.cible48
import work.igor.theme.Teintes
import work.igor.theme.verre
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height

/** Les couleurs des étiquettes (comme le mur, `pieces-style.js`) : native verte, composée turquoise, question ambre. */
object CouleursPieces {
    val native = Color(0xFF7FC79A)
    val composee = Color(0xFF4CC4B4)
    val question = IgorColors.ambre

    fun de(s: Sorte): Color = when (s) { Sorte.NATIVE -> native; Sorte.COMPOSEE -> composee; Sorte.QUESTION -> question }
}

/**
 * Les pièces d'Igor sous une réponse (la conversation, un fil, le volet de la voix, la tablette) : chaque pièce dans son
 * cadre (étiquette, titre, contenu, boutons), puis les boutons de suite. [actif] : la dernière réponse (les ✦, la
 * question et le formulaire n'y répondent que là). Les pièces que l'application ne dessine pas disent « À voir sur le
 * mur ou sur le site ». Tout texte du serveur est posé en `Text`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompositionIgor(
    c: Composition, actif: Boolean, actions: ActionsPieces, modifier: Modifier = Modifier, largeurMax: androidx.compose.ui.unit.Dp = 560.dp,
    /** La tablette (croquis 172, planche B) : la phrase, la question et les suites à gauche, les pièces à droite. */
    large: Boolean = false,
    /** En [large], la phrase d'Igor, posée en tête de la colonne de gauche. */
    phrase: String? = null,
    /** En [large], la bulle de la demande, posée à droite au-dessus de la phrase (croquis 175, planche B). */
    tete: (@Composable () -> Unit)? = null,
) {
    if (c.vide) return
    var etat by remember(c) { mutableStateOf(EtatComposition(c)) }
    val portee = rememberCoroutineScope()

    fun agir(cle: String, jeton: String, confirme: Boolean) {
        val a = actions.agir ?: run { etat = etat.mot(cle, GestesPieces.SANS_ACTION); return }
        etat = etat.enCours(cle)
        portee.launch {
            val r = try { a(jeton, confirme) } catch (e: CancellationException) { throw e } catch (_: Exception) { ResultatAgir.Refus("Le site ne répond pas.") }
            etat = etat.apres(cle, jeton, r)
        }
    }

    fun meteo(p: PieceIgor, lieu: String) {
        val m = actions.meteo ?: return
        etat = etat.enCours(p.id)
        portee.launch {
            val corps = try { m(lieu) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            val neuve = corps?.let { PiecesIgor.avecMeteo(p, it) }
            etat = if (neuve != null) etat.remplace(neuve) else etat.mot(p.id, "La météo ne répond pas.")
        }
    }

    fun envoie(t: String) { actions.envoyer?.invoke(t) }

    fun touche(b: BoutonPiece, p: PieceIgor?) {
        val cle = p?.id ?: GestesPieces.SUITE
        when (val g = GestesPieces.geste(b, p, actif, actions.maintenant())) {
            is GestePiece.Agir -> agir(cle, g.jeton, false)
            is GestePiece.Envoyer -> envoie(g.texte)
            is GestePiece.Local -> {
                val lieu = g.cible["lieu"]
                if (p != null && lieu != null && p.contenu is ContenuPiece.Meteo) meteo(p, lieu)
            }
            is GestePiece.Ouvrir -> if (actions.ouvrir?.invoke(g.cible, p) != true) etat = etat.mot(cle, "Pas encore dans l'application.")
            is GestePiece.Refus -> etat = etat.mot(cle, g.texte)
        }
    }

    val gestes = GestesEcran(
        actif = actif, maintenant = actions.maintenant,
        agir = ::agir, meteo = ::meteo,
        choisit = { id, i, multiple ->
            etat = etat.choisit(id, i, multiple)
            if (!multiple) etat.reponseQuestion(id)?.let { (e, t) -> etat = e; envoie(t) }
        },
        envoieQuestion = { id -> etat.reponseQuestion(id)?.let { (e, t) -> etat = e; envoie(t) } },
        valeur = { id, champ, v -> etat = etat.valeur(id, champ, v) },
        envoieFormulaire = { id -> etat.reponseFormulaire(id)?.let { (e, t) -> etat = e; envoie(t) } },
        ouvrir = { cible, p -> actions.ouvrir?.invoke(cible, p) == true },
    )
    @Composable fun piece(p: PieceIgor) = CadrePiece(p) {
        ContenuDessine(p, etat, gestes)
        RangeeBoutons(p.boutons, etat, p.id, actif = actif && p.vivante(actions.maintenant()), onTouche = { touche(it, p) }, onConfirme = { agir(p.id, it, true) }, onAnnule = { etat = etat.annuleConfirmation() })
    }
    @Composable fun suite() = RangeeBoutons(c.suite, etat, GestesPieces.SUITE, actif = actif, onTouche = { touche(it, null) }, onConfirme = { agir(GestesPieces.SUITE, it, true) }, onAnnule = { etat = etat.annuleConfirmation() })
    val (questions, autres) = etat.pieces.partition { it.sorte == Sorte.QUESTION }
    if (large && autres.isNotEmpty()) Row(modifier.widthIn(max = largeurMax).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        // (Croquis 175 : 24 sous la bulle, 22 sous la phrase, 16 avant les suites.)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            tete?.let { Box(Modifier.fillMaxWidth().padding(bottom = 9.5.dp), contentAlignment = Alignment.CenterEnd) { it() } }
            if (!phrase.isNullOrBlank()) Text(phrase, style = txt.copy(fontSize = 26.sp, lineHeight = 35.sp, fontWeight = FontWeight.Light), modifier = Modifier.padding(bottom = if (questions.isNotEmpty()) 7.dp else 0.dp))
            questions.forEach { piece(it) }
            suite()
        }
        Column(Modifier.weight(0.84f), verticalArrangement = Arrangement.spacedBy(12.dp)) { autres.forEach { piece(it) } }
    } else Column(modifier.widthIn(max = largeurMax).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tete?.let { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { it() } }
        if (large && !phrase.isNullOrBlank()) Text(phrase, style = txt.copy(fontSize = 26.sp, lineHeight = 35.sp, fontWeight = FontWeight.Light))
        etat.pieces.forEach { piece(it) }
        suite()
    }
}

/** Ce que les dessins peuvent demander à la composition. */
class GestesEcran(
    val actif: Boolean,
    val maintenant: () -> Long,
    val agir: (cle: String, jeton: String, confirme: Boolean) -> Unit,
    val meteo: (PieceIgor, String) -> Unit,
    val choisit: (id: String, i: Int, multiple: Boolean) -> Unit,
    val envoieQuestion: (String) -> Unit,
    val valeur: (id: String, champ: String, v: String) -> Unit,
    val envoieFormulaire: (String) -> Unit,
    val ouvrir: (Map<String, String>, PieceIgor?) -> Boolean,
)

/**
 * Le cadre d'une pièce (croquis 172, planche B) : une carte de verre, son étiquette en petites capitales (son dessin
 * devant, un détail à droite), puis son contenu. La question d'Igor est cerclée d'ambre : il attend.
 */
@Composable
fun CadrePiece(p: PieceIgor, contenu: @Composable () -> Unit) {
    val question = p.sorte == Sorte.QUESTION
    val titre = if (question) "Igor demande" else p.titre ?: titreParDefaut(p)
    val forme = RoundedCornerShape(22.dp)
    // Croquis 175 (`.carte.meteo .ciel`) : la carte de météo a son voile bleu, parti du coin haut droit (120 % × 90 %, 20 % à 0 % à 60 %).
    val ciel = if (p.type != "meteo") Modifier else Modifier.drawBehind {
        val rx = size.width * 1.2f; val ry = size.height * 0.9f
        scale(1f, ry / rx, pivot = androidx.compose.ui.geometry.Offset(size.width, 0f)) {
            drawRect(androidx.compose.ui.graphics.Brush.radialGradient(0f to IgorColors.bleu.copy(alpha = 0.20f), 0.6f to androidx.compose.ui.graphics.Color.Transparent,
                center = androidx.compose.ui.geometry.Offset(size.width, 0f), radius = rx), size = androidx.compose.ui.geometry.Size(size.width, size.height * rx / ry))
        }
    }
    Column(Modifier.fillMaxWidth().verre(22.dp).then(ciel).then(if (question) Modifier.border(1.dp, IgorColors.ambre.copy(alpha = 0.4f), forme) else Modifier).padding(horizontal = 18.dp, vertical = 16.dp)) {
        if (titre != null) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val k = if (question) IgorColors.ambre else IgorColors.pale
            pictoPiece(p)?.let { work.igor.telephone.MdiIcon(it, if (question) IgorColors.ambre else IgorColors.sourd, 15.dp); androidx.compose.foundation.layout.Spacer(Modifier.padding(start = 7.dp)) }
            Text(titre.uppercase(java.util.Locale.FRENCH), style = txt.copy(fontSize = 11.sp, lineHeight = 14.sp, color = k, fontWeight = FontWeight.Medium, letterSpacing = 1.98.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            detailPiece(p)?.let { Text(it, style = txt.copy(fontSize = 12.5.sp, lineHeight = 14.sp, color = IgorColors.pale), maxLines = 1, modifier = Modifier.padding(start = 8.dp)) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { contenu() }
    }
}

/** Le dessin devant l'étiquette d'une pièce. */
private fun pictoPiece(p: PieceIgor): String? = when {
    p.sorte == Sorte.QUESTION -> "lightbulb-outline"
    p.contenu is ContenuPiece.Meteo -> "weather-cloudy"
    p.contenu is ContenuPiece.Appareils -> "apps"
    else -> null
}

/** À droite de l'étiquette : les extrêmes et la pluie du jour pour la météo ; « composée » pour ce qu'Igor a composé. */
private fun detailPiece(p: PieceIgor): String? {
    val m = p.contenu as? ContenuPiece.Meteo
    if (m != null) return m.takeIf { it.ok }?.jours?.firstOrNull()?.let { j ->
        listOfNotNull("${degres(j.min)} / ${degres(j.max)}", j.pluieProba?.let { "pluie $it %" }).joinToString(" · ")
    }
    return if (p.sorte == Sorte.COMPOSEE) "composée" else null
}

private fun titreParDefaut(p: PieceIgor): String? = when (val c = p.contenu) {
    is ContenuPiece.Recette -> c.titre
    is ContenuPiece.Formulaire -> c.titre
    is ContenuPiece.Texte -> c.titre
    is ContenuPiece.Tableau -> c.titre
    is ContenuPiece.Musique -> "Musique"
    is ContenuPiece.Morceau -> "Morceau"
    is ContenuPiece.Passages -> "Passages"
    else -> null
}

/** Le contenu d'une pièce, par type. */
@Composable
fun ContenuDessine(p: PieceIgor, etat: EtatComposition, g: GestesEcran) {
    when (val c = p.contenu) {
        is ContenuPiece.Meteo -> PieceMeteo(p, c, g, etat.mots[p.id])
        is ContenuPiece.Question -> PieceQuestion(p, c, etat, g)
        is ContenuPiece.Formulaire -> PieceFormulaire(p, c, etat, g)
        is ContenuPiece.Graphique -> PieceGraphique(c)
        is ContenuPiece.Texte -> PieceTexte(c)
        is ContenuPiece.Tableau -> PieceTableau(c)
        is ContenuPiece.Recette -> PieceRecette(c)
        is ContenuPiece.Appareils -> PieceAppareils(p, c, g)
        is ContenuPiece.Commandes -> PieceCommandes(c)
        is ContenuPiece.Musique -> PieceMusique(c)
        is ContenuPiece.Morceau -> PieceMorceau(p, c, g)
        is ContenuPiece.Passages -> PiecePassages(c)
        is ContenuPiece.Ailleurs -> Text(c.texte, style = txt.copy(fontSize = 14.sp, color = IgorColors.pale))
    }
}

/** Une rangée de boutons (d'une pièce ou de la suite), avec son mot et la confirmation d'une action lourde. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RangeeBoutons(
    boutons: List<BoutonPiece>, etat: EtatComposition, cle: String, actif: Boolean,
    onTouche: (BoutonPiece) -> Unit, onConfirme: (String) -> Unit, onAnnule: () -> Unit,
) {
    val conf = etat.aConfirmer?.takeIf { it.cle == cle }
    val mot = etat.mots[cle]
    if (boutons.isEmpty() && conf == null && mot == null) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (boutons.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            boutons.forEach { b ->
                // Les ⚡ restent touchables dans une vieille réponse tant que le jeton vit ; les ✦ seulement dans la dernière.
                BoutonPieceVue(b, permis = b.genre != work.igor.commun.coeur.GenreBouton.DEMANDE || actif) { onTouche(b) }
            }
        }
        if (conf != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(conf.question, style = txt.copy(fontSize = 14.sp), modifier = Modifier.weight(1f, fill = false))
            Pilule("Confirmer", IgorColors.rouge, IgorColors.texte) { onConfirme(conf.jeton) }
            Pilule("Annuler", IgorColors.carte2, IgorColors.texte, onClick = onAnnule)
        }
        if (mot != null) Text(mot.texte, style = txt.copy(fontSize = 13.sp, color = if (mot.erreur) IgorColors.ambre else IgorColors.pale))
    }
}

/** Un bouton d'une pièce ou d'une suite : une puce (croquis 172). Le ⚡ reste devant ce qui agit tout de suite. */
@Composable
fun BoutonPieceVue(b: BoutonPiece, permis: Boolean, onClick: () -> Unit) {
    val forme = RoundedCornerShape(18.dp)
    // La cible de 48 porte le geste ; la puce dessinée fait 36.
    Box(Modifier.cible48(36.dp).clip(forme).clickable(enabled = permis, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) { Row(
        Modifier.height(36.dp).border(1.dp, Teintes.lisere, forme).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val a = if (permis) 1f else 0.45f
        if (GestesPieces.signe(b) == "⚡") Text("⚡ ", style = txt.copy(fontSize = 14.sp, color = IgorColors.ambre.copy(alpha = a)))
        Text(b.libelle, style = txt.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = IgorColors.pale.copy(alpha = a)), maxLines = 1, overflow = TextOverflow.Ellipsis)
    } }
}

/** Un bouton pilule de 40 (cible de 48) : [fond] `carte2` = le bouton en relief ; l'ambre = le bouton plein, en dégradé ; une autre couleur = un aplat. */
@Composable
internal fun Pilule(t: String, fond: Color, encre: Color, actif: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val forme = RoundedCornerShape(20.dp)
    val verre = fond == IgorColors.carte2
    Box(modifier.cible48(40.dp).clip(forme).clickable(enabled = actif, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.height(40.dp)
            .then(when {
                verre -> Modifier.verre(20.dp)
                fond == IgorColors.ambre -> Modifier.plein(20.dp).then(if (actif) Modifier else Modifier.background(work.igor.theme.Matiere.Igor.fond.copy(alpha = 0.5f)))
                else -> Modifier.clip(forme).background(if (actif) fond else fond.copy(alpha = 0.5f))
            })
            .padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(t, style = txt.copy(fontSize = 14.sp, color = if (actif) encre else encre.copy(alpha = 0.45f), fontWeight = FontWeight.Medium), maxLines = 1)
        }
    }
}
