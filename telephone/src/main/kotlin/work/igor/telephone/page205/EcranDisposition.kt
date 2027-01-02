package work.igor.telephone.page205

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import work.igor.commun.TileSpec
import work.igor.commun.disposition.Brouillon
import work.igor.commun.disposition.CommandePlacee
import work.igor.commun.disposition.Disposition
import work.igor.commun.disposition.EcranModifiable
import work.igor.commun.disposition.GroupeCommandes
import work.igor.commun.disposition.SuiteDisposition
import work.igor.commun.ecran.MesuresCroquis
import work.igor.commun.tileLook
import work.igor.telephone.Haptics
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.margesBas
import work.igor.telephone.margesHaut
import work.igor.theme.animationsReduites
import work.igor.theme.clavier.auDessusDuClavier
import work.igor.theme.mouvementOuRien
import work.igor.theme.verre
import kotlin.math.roundToInt

/*
 * « Modifier » (croquis 249) : les commandes de la page Maison se déplacent, se retirent et s'ajoutent, pièce par pièce. Tout se
 * passe sur une copie : « Terminer » l'enregistre dans Igor, « Annuler les changements » la jette. L'écran de tous les jours ne change pas.
 */

/** Lire et enregistrer une disposition ; faux dans un essai. */
interface SourceDisposition {
    suspend fun lis(tableau: String, vue: String?): Disposition?
    suspend fun enregistre(tableau: String, b: Brouillon): SuiteDisposition
    /** La page de tous les jours se relit. */
    fun relis() {}
}

/** Où la page Maison se modifie : [tableau], et la vue montrée en ce moment ([ici]) ; [ouverte] : celle qu'on modifie. */
@Stable
class PlaceDisposition(val tableau: String, val source: SourceDisposition) {
    var ici by mutableStateOf<String?>(null)
    var ouverte by mutableStateOf<String?>(null)
}

/** Dans une capture : ce qui est déjà lu. */
internal val LocalDispositions = staticCompositionLocalOf<Map<String, Disposition>?> { null }

/** Les copies en cours, par écran : on passe du téléphone à la tablette sans rien perdre. */
@Stable
internal class EtatDisposition(val tableau: String, val vue: String, depart: Map<String, Disposition> = emptyMap()) {
    var copies by mutableStateOf(depart.mapValues { Brouillon(it.value) })
    var ecran by mutableStateOf(tableau)
    /** La pièce où l'on ajoute ; « » : aucune encore ; null : on n'ajoute pas. */
    var ajout by mutableStateOf<String?>(null)
    /** Le choix de la pièce est déroulé. */
    var choix by mutableStateOf(false)
    var mot by mutableStateOf("")
    var tenue by mutableStateOf<String?>(null)
    val b: Brouillon? get() = copies[ecran]
    /** Les écrans qu'on peut modifier, le téléphone d'abord. */
    val ecrans: List<EcranModifiable> get() = copies[tableau]?.source?.ecrans.orEmpty().sortedBy { it.tableau != tableau }
    val change: Boolean get() = copies.values.any { it.change }
    fun fais(f: Brouillon.() -> Brouillon) { val c = b ?: return; copies = copies + (ecran to c.f()) }
    fun finAjout() { ajout = null; mot = ""; choix = false }
    fun annule() { copies = copies.mapValues { Brouillon(it.value.source) }; tenue = null }
    /** Enregistrée : une autre disposition se relira avant d'être modifiée encore, sa version a changé. */
    fun enregistree(t: String) { copies = if (t == tableau) copies + (t to Brouillon(copies.getValue(t).source)) else copies - t }
    fun recoit(t: String, d: Disposition) { copies = copies + (t to Brouillon(d)) }
}

@Composable
internal fun EcranDisposition(e: EtatDisposition, place: PlaceDisposition, connues: Map<String, TileSpec>, env: CardEnv, onFini: () -> Unit) {
    val portee = rememberCoroutineScope()
    var refus by remember(e) { mutableStateOf<String?>(null) }
    var envoi by remember(e) { mutableStateOf(false) }
    LaunchedEffect(e, e.ecran) {
        if (e.b != null) return@LaunchedEffect
        val t = e.ecran; refus = null
        val d = runCatching { place.source.lis(t, if (t == e.tableau) e.vue else null) }.getOrNull()
        if (d != null) e.recoit(t, d) else refus = "Disposition indisponible pour le moment"
    }
    fun termine() {
        if (envoi) return
        if (!e.change) return onFini()
        envoi = true; refus = null
        portee.launch {
            val manques = mutableListOf<String>(); var fait = false
            // Les autres écrans d'abord : ce qui s'ajoute aussi sur la tablette se pose ensuite, sur sa disposition à jour.
            for ((t, b) in e.copies.entries.sortedBy { it.key == e.tableau }) {
                if (!b.change) continue
                val s = runCatching { place.source.enregistre(t, b) }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it; SuiteDisposition.Refus("Enregistrement impossible pour le moment") }
                when (s) {
                    is SuiteDisposition.Faite -> { fait = true; manques += s.manques; e.enregistree(t) }
                    SuiteDisposition.Changee -> refus = "Disposition modifiée ailleurs : version actuelle affichée"
                    is SuiteDisposition.Refus -> refus = s.dit
                }
                if (s !is SuiteDisposition.Faite) {
                    if (s == SuiteDisposition.Changee) runCatching { place.source.lis(t, if (t == e.tableau) e.vue else null) }.getOrNull()?.let { e.recoit(t, it) }
                    e.ecran = t; break
                }
            }
            if (fait) place.source.relis()
            envoi = false
            if (refus == null) { env.onDire(if (manques.isEmpty()) "Disposition enregistrée" else "Disposition enregistrée, sauf sur : ${manques.joinToString(", ")}"); onFini() }
        }
    }
    if (LocalOnBackPressedDispatcherOwner.current != null) BackHandler { if (e.ajout != null) e.finAjout() else if (!envoi) onFini() }

    val deplie = LocalForme.current.deplie; val marge = if (deplie) 44.u else 28.u
    val haut = maxOf(MesuresCroquis.ONGLETS_HAUT.u, margesHaut().asPaddingValues().calculateTopPadding() + 4.dp)
    val tete = haut + MesuresCroquis.ONGLETS_HAUTEUR.u
    val bas = margesBas().asPaddingValues().calculateBottomPadding() + 40.u
    val page = rememberScrollState(); val pageAjout = rememberScrollState()
    val ajoute = e.ajout != null; val defile = if (ajoute) pageAjout else page
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().effaceAuxBords(tete, bas) { defile.value.toFloat() }.auDessusDuClavier().verticalScroll(defile, enabled = e.tenue == null)
                .padding(start = marge, end = marge, top = tete + 8.u, bottom = bas),
            verticalArrangement = Arrangement.spacedBy(20.u),
        ) {
            refus?.let { Text(it, style = mots(23, Tons.ambre)) }
            val b = e.b
            if (ajoute && b != null) PageAjouter(e, b, env)
            else {
                if (e.ecrans.size > 1) Segments(e.ecrans.map { it.nom }, e.ecrans.indexOfFirst { it.tableau == e.ecran }, hauteur = 66) { if (!envoi) e.ecran = e.ecrans[it].tableau }
                Text(if (e.ecran == e.tableau) "Cette disposition vaut pour ce téléphone" else "Cette disposition vaut pour : ${e.ecrans.firstOrNull { it.tableau == e.ecran }?.nom}", style = mots(25, Tons.pale))
                if (b != null) Commandes(e, b, connues, env, if (deplie) 6 else 3, !envoi)
                else if (refus == null) Text("Lecture", style = mots(25, Tons.pale))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = marge, end = marge, top = haut), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).then(if (ajoute) Modifier.semantics { contentDescription = "Retour" }.clickable(role = Role.Button) { e.finAjout() } else Modifier), verticalAlignment = Alignment.CenterVertically) {
                if (ajoute) Text("‹", style = mots(50, Tons.pale, FontWeight.Light), modifier = Modifier.padding(end = 18.u))
                Text(if (ajoute) "Ajouter" else "Maison", style = mots(50, Tons.clair, FontWeight.Light), maxLines = 1)
            }
            if (ajoute) Pilule(e.ajout?.takeIf { it.isNotEmpty() } ?: "Pièces", hauteur = 80, ton = if (e.choix) TonPilule.CHOISI else TonPilule.ORDINAIRE) { e.choix = !e.choix }
            else Pilule("Terminer", ton = TonPilule.FORT, hauteur = 80, actif = !envoi, onClick = ::termine)
        }
    }
}

@Composable
private fun ColumnScope.Commandes(e: EtatDisposition, b: Brouillon, connues: Map<String, TileSpec>, env: CardEnv, colonnes: Int, actif: Boolean) {
    b.groupes.forEach { g -> key(g.titre) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.u)) {
            Etiquette(g.titre, Modifier.padding(top = 8.u))
            GrilleVivante(e, g, connues, env, colonnes, actif)
        }
    } }
    Row(Modifier.fillMaxWidth().padding(top = 16.u), horizontalArrangement = Arrangement.spacedBy(14.u, Alignment.CenterHorizontally)) {
        if (b.groupes.none { it.piece != null }) Pilule("Ajouter", trait = Traits205.plus, actif = actif) { e.ajout = "" }
        Pilule("Annuler les changements", actif = actif && e.change) { e.annule() }
    }
}

/** Les commandes d'une pièce : tenue, l'une suit le doigt et les autres lui font de la place ; la dernière case ajoute. */
@Composable
private fun GrilleVivante(e: EtatDisposition, g: GroupeCommandes, connues: Map<String, TileSpec>, env: CardEnv, colonnes: Int, actif: Boolean) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val ecart = 16.u; val haut = 142.u; val large = (maxWidth - ecart * (colonnes - 1)) / colonnes
    val d = LocalDensity.current; val pasX = with(d) { (large + ecart).toPx() }; val pasY = with(d) { (haut + ecart).toPx() }
    val cases = g.commandes.size + if (g.piece != null) 1 else 0
    fun place(i: Int) = Offset((i % colonnes) * pasX, (i / colonnes) * pasY)
    val rangs = (cases + colonnes - 1) / colonnes
    Box(Modifier.fillMaxWidth().height(haut * rangs + ecart * (rangs - 1).coerceAtLeast(0))) {
        g.commandes.forEachIndexed { i, c -> key(c.id) { CaseVivante(e, c, i, g.commandes.size, ::place, { o -> ((o.y / pasY).roundToInt() * colonnes + (o.x / pasX).roundToInt().coerceIn(0, colonnes - 1)).coerceIn(0, g.commandes.size - 1) }, connues, env, actif, Modifier.width(large)) } }
        if (g.piece != null) {
            val o = place(g.commandes.size)
            Box(
                Modifier.offset { IntOffset(o.x.roundToInt(), o.y.roundToInt()) }.width(large).height(haut).border(1.5.dp, Color.White.copy(alpha = .14f), RoundedCornerShape(30.u)).clip(RoundedCornerShape(30.u))
                    .semantics(mergeDescendants = true) { contentDescription = "Ajouter dans ${g.titre}" }.clickable(enabled = actif, role = Role.Button) { e.ajout = g.piece },
            ) {
                Box(Modifier.padding(20.u)) { Picto(Traits205.plus, Tons.pale, 32.u) }
                Text("Ajouter", style = mots(25, Tons.pale, FontWeight.Medium), maxLines = 1, modifier = Modifier.align(Alignment.BottomStart).padding(start = 20.u, bottom = 20.u))
            }
        }
    }
}

@Composable
private fun CaseVivante(
    e: EtatDisposition, c: CommandePlacee, rang: Int, nombre: Int, place: (Int) -> Offset, sous: (Offset) -> Int, connues: Map<String, TileSpec>, env: CardEnv, actif: Boolean, modifier: Modifier,
) {
    val vue = LocalView.current; val portee = rememberCoroutineScope()
    val fige = LocalInspectionMode.current || animationsReduites()
    val cible = place(rang); val tenue = e.tenue == c.id
    val pos = remember { Animatable(cible, Offset.VectorConverter) }
    LaunchedEffect(cible, tenue) { if (!tenue && pos.value != cible) pos.animateTo(cible, mouvementOuRien(220, fige)) }
    val leve = work.igor.theme.partGlissante(if (tenue) 1f else 0f)
    val rangCourant by rememberUpdatedState(rang); val ou by rememberUpdatedState(sous)
    val spec = remember(c, connues) { Brouillon.dessin(c, connues) }
    val nom = spec.name ?: c.entite?.let(env.states::get)?.name ?: if (c.entite == null) "Réveil" else c.entite!!
    Box(
        modifier.zIndex(if (tenue) 2f else 0f).offset { IntOffset(pos.value.x.roundToInt(), pos.value.y.roundToInt()) }
            .graphicsLayer { val p = leve.value; scaleX = 1 + .07f * p; scaleY = scaleX; rotationZ = -2f * p; clip = false }
            .semantics(mergeDescendants = false) {
                if (actif) customActions = listOfNotNull(
                    if (rang > 0) CustomAccessibilityAction("Avancer $nom") { e.fais { deplace(c.id, rang - 1) }; true } else null,
                    if (rang < nombre - 1) CustomAccessibilityAction("Reculer $nom") { e.fais { deplace(c.id, rang + 1) }; true } else null,
                )
            }
            .pointerInput(c.id, actif) {
                if (!actif) return@pointerInput
                fun lache() { if (e.tenue == c.id) e.tenue = null }
                detectDragGesturesAfterLongPress(onDragStart = { Haptics.long(vue); e.tenue = c.id }, onDragEnd = ::lache, onDragCancel = ::lache) { change, pas ->
                    change.consume()
                    val n = pos.value + pas; portee.launch { pos.snapTo(n) }
                    val r = ou(n); if (r != rangCourant) { Haptics.touch(vue); e.fais { deplace(c.id, r) } }
                }
            },
    ) {
        // La commande telle qu'elle est tous les jours ; ici, elle ne commande rien.
        TuileMaison(spec.copy(name = nom), env.copy(onTap = {}, onLong = {}, pending = emptySet()), Modifier.fillMaxWidth(), sansGeste = true)
        if (leve.value > 0f) Box(Modifier.fillMaxWidth().height(142.u).border(2.dp, Tons.ambre.copy(alpha = leve.value), RoundedCornerShape(30.u)))
        Box(
            Modifier.align(Alignment.TopEnd).offset(x = 18.u, y = (-20).u).size(76.u).clip(CircleShape).semantics { contentDescription = "Retirer $nom" }
                .clickable(enabled = actif, role = Role.Button) { e.fais { retire(c.id) } }, contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(46.u).verre(23.u), contentAlignment = Alignment.Center) { Picto(Traits205.moins, Tons.clair, 26.u) } }
    }
}

/** « Ajouter » : les appareils de la pièce, les nouveaux de la maison, et les autres écrans où les montrer. */
@Composable
private fun ColumnScope.PageAjouter(e: EtatDisposition, b: Brouillon, env: CardEnv) {
    val piece = b.source.pieces.firstOrNull { it.nom == e.ajout }
    if (e.choix || piece == null) Pilules {
        b.source.pieces.forEach { p -> key(p.nom) { Pilule(p.nom, ton = if (p === piece) TonPilule.CHOISI else TonPilule.ORDINAIRE) { e.ajout = p.nom; e.choix = false } } }
    }
    ChampCreux(e.mot, "Rechercher un appareil") { e.mot = it.take(60) }
    if (e.mot.isNotBlank()) {
        val l = b.recherche(e.mot)
        Carte("Dans la maison") {
            if (l.isEmpty()) Text("Aucun appareil trouvé", style = mots(25, Tons.pale))
            l.forEachIndexed { i, (p, a) -> key(a.entite) { LigneAjout(e, b, env, a.entite, a.nom, p.nom, "${p.nom} · ${Brouillon.sorte(a.entite)}", i == 0) } }
        }
        return
    }
    if (piece != null) Carte("Dans cette pièce") {
        val l = piece.appareils.filter { !it.discret }
        if (l.isEmpty()) Text("Aucun appareil", style = mots(25, Tons.pale))
        l.forEachIndexed { i, a -> key(a.entite) { LigneAjout(e, b, env, a.entite, a.nom, piece.nom, Brouillon.sorte(a.entite), i == 0) } }
    }
    if (b.source.nouveaux.isNotEmpty()) Carte("Nouveaux dans la maison") {
        val m = env.now()
        b.source.nouveaux.forEachIndexed { i, n -> key(n.entite) { LigneAjout(e, b, env, n.entite, n.nom, n.piece, "vu ${Brouillon.quand(n.vu, m)} · ${n.piece ?: "sans pièce"}", i == 0) } }
    }
    val autres = b.source.ecrans.filter { it.tableau != e.ecran }
    if (e.ecran == e.tableau && autres.isNotEmpty()) Carte("Afficher aussi sur") {
        autres.forEachIndexed { i, x ->
            val mis = x.tableau in b.aussi; val possibles = b.recevables(x).size
            Ligne(Traits205.ecran, x.nom, "${x.commandes} commandes", premiere = i == 0) {
                // Un écran ne commande que ce qu'il montre : l'y ajouter lui en donne le droit, donc jamais sans le demander.
                Pilule(if (mis) "Retirer" else "Ajouter", hauteur = 66, actif = possibles > 0) { e.fais { copy(aussi = if (mis) aussi - x.tableau else aussi + x.tableau) } }
            }
        }
        val n = b.ajouts.size
        Text(
            if (n == 0) "Disponible après un ajout" else b.aussi.mapNotNull { t -> autres.firstOrNull { it.tableau == t }?.nom }.let { if (it.isEmpty()) "Ajouts sur ce téléphone seulement" else "Ajouts affichés aussi sur : ${it.joinToString(", ")}" },
            style = mots(21, if (b.aussi.isEmpty() || n == 0) Tons.pale else Tons.vert), modifier = Modifier.padding(top = 10.u),
        )
    }
}

@Composable
private fun LigneAjout(e: EtatDisposition, b: Brouillon, env: CardEnv, entite: String, nom: String, piece: String?, detail: String, premiere: Boolean) =
    Ligne(traitAppareil(entite), nom, detail + (env.states[entite]?.let { s -> tileLook(TileSpec(entite, null, null), s).detail }?.takeIf { it.isNotBlank() && it != detail }?.let { " · $it" } ?: ""), premiere = premiere) {
        if (b.affiche(entite)) Text("Affiché", style = mots(25, Tons.vert, FontWeight.Medium), maxLines = 1)
        else Pilule("Ajouter", hauteur = 66) { e.fais { ajoute(entite, nom, piece) } }
    }

private fun traitAppareil(entite: String): Trait205 = when (entite.substringBefore('.')) {
    "light" -> Traits205.lampe; "cover" -> Traits205.volet; "fan", "humidifier" -> Traits205.ventilo; "media_player" -> Traits205.enceinte
    "climate" -> Traits205.thermo; "vacuum" -> Traits205.aspi; "scene", "script" -> Traits205.film; else -> Traits205.prise
}
