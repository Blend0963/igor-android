package work.igor.voiture.ecrans.musique

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.theme.ListeSansCouper
import work.igor.theme.defileEnLigne
import work.igor.theme.fonduBas
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Jauge
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.cible
import work.igor.theme.creux
import work.igor.voiture.ecrans.degradeCss
import work.igor.voiture.ecrans.pleine
import work.igor.voiture.ecrans.relief
import work.igor.theme.clavier.ClavierIgor
import work.igor.voiture.ecrans.route.ReglesChercher
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.LectureVue
import work.igor.voiture.musique.ModeJouer
import work.igor.voiture.musique.Repetition
import work.igor.voiture.musique.TypeMusique

private val VIOLET = degradeCss(150f, listOf(Color(0xFFC4A8EE), Color(0xFF9A78D2)))

/**
 * La page Musique de l'autoradio : la musique de la maison (Music Assistant), jouée ici même. À gauche ce qui joue et ses
 * commandes, à droite la bibliothèque ou la recherche. [client] null dans les captures : rien n'est demandé.
 */
@Composable
fun PageMusique(e: EtatMusique, client: ClientMusique?, horsLigne: Boolean, onFerme: () -> Unit, horloge: () -> Long = System::currentTimeMillis) {
    val portee = rememberCoroutineScope()
    fun fais(f: suspend (ClientMusique) -> Unit) { if (client != null) portee.launch { f(client); delay(500); e.litLecture(client, horloge) } }
    var maintenant by remember { mutableLongStateOf(horloge()) }
    if (client != null && !horsLigne) {
        LaunchedEffect(client) { while (true) { e.litLecture(client, horloge); delay(RELECTURE_MS) } }
        LaunchedEffect(client) { while (true) { delay(1_000); maintenant = horloge() } }
        LaunchedEffect(client, e.texte, e.rayon, e.relance) {
            if (e.clavierOuvert) delay(ReglesChercher.PAUSE_MS)
            e.litListe(client)
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
        EnTetePage("Fermer la musique", "Chercher une musique", "Titre, artiste, album, radio…", e.texte, e.clavierOuvert, onFerme) { e.clavierOuvert = true }
        if (horsLigne) {
            Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) { Texte("La musique de la maison passe par Igor, qui est hors ligne.", 20, Couleurs.ambre, centre = true) }
            return@Column
        }
        // Le clavier prend la moitié de l'écran : la recherche a alors toute la largeur.
        CoupleDePanneaux(
            Modifier.fillMaxWidth().weight(1f), seulDroite = e.clavierOuvert,
            gauche = { Lecteur(e, maintenant, Modifier.fillMaxSize(), { k -> fais { e.commande(it, k) } }, { s -> fais { e.va(it, s, horloge) } }) { fais { e.favori(it) } } },
            droite = {
                if (!e.clavierOuvert) Rayons(e)
                Liste(e, client, if (e.clavierOuvert) 2 else 1, Modifier.fillMaxWidth().weight(1f)) { x, m -> fais { e.joue(it, x, m) } }
            },
        )
        if (e.clavierOuvert) ClavierIgor(e.clavier, "Chercher") { e.touche(it) }
    }
}

private const val RELECTURE_MS = 3_000L

@Composable
private fun Rayons(e: EtatMusique) {
    Row(Modifier.fillMaxWidth().defileEnLigne().padding(bottom = 6.dp), Arrangement.spacedBy(7.dp)) {
        for (r in Rayon.entries) {
            val choisi = r == e.rayon && e.texte.isEmpty()
            Box(Modifier.height(CIBLE).then(if (choisi) Modifier.creux(16.dp) else Modifier.relief(16.dp)).cible(r.nom) { e.choisit(r) }.padding(horizontal = 12.dp), Alignment.Center) {
                Texte(r.nom, 17, if (choisi) Couleurs.violet else Couleurs.texte, lignes = 1)
            }
        }
    }
}

// ── À gauche : ce qui joue ──

@Composable
private fun Lecteur(e: EtatMusique, maintenant: Long, modifier: Modifier, onCommande: (CommandeLecteur) -> Unit, onVa: (Int) -> Unit, onFavori: () -> Unit) {
    val l = e.lecture
    val joue = l?.etat == EtatLecture.Lecture
    Column(modifier, Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Vignette(e.pochette, Trait.Note, 184.dp, 20.dp)
            Texte(l?.titre ?: if (l == null && e.refus == null) "…" else "Rien ne joue", 23, lignes = 1, centre = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            Texte(e.refus ?: listOfNotNull(l?.artiste, l?.album).joinToString(" · "), 16, if (e.refus != null) Couleurs.ambre else Couleurs.pale, lignes = if (e.refus != null) 2 else 1, centre = true, modifier = Modifier.fillMaxWidth())
        }
        Avance(l, if (l == null) 0L else e.recueA, maintenant, onVa)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Commande("Lecture aléatoire", Trait.Aleatoire, l?.aleatoire == true) { onCommande(CommandeLecteur.Aleatoire) }
            Commande("Morceau précédent", Trait.Prec) { onCommande(CommandeLecteur.Precedent) }
            Box(Modifier.size(76.dp).then(if (joue) Modifier.pleine(38.dp, VIOLET, Color(0x559A78D2), flou = 20.dp) else Modifier.relief(38.dp)).cible(if (joue) "Pause" else "Lecture") { onCommande(CommandeLecteur.Basculer) }, Alignment.Center) {
                AuTrait(if (joue) Trait.Pause else Trait.Lecture, if (joue) Color(0xFF1C1230) else Couleurs.texte, 30.dp)
            }
            Commande("Morceau suivant", Trait.Suiv) { onCommande(CommandeLecteur.Suivant) }
            val rep = l?.repetition ?: Repetition.Non
            Commande(when (rep) { Repetition.Non -> "Répéter la file"; Repetition.Tout -> "Répéter ce titre"; Repetition.Un -> "Ne plus répéter" }, if (rep == Repetition.Un) Trait.RepeteUn else Trait.Repete, rep != Repetition.Non) { onCommande(CommandeLecteur.Repetition) }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Commande("Baisser le son", Trait.Moins) { onCommande(CommandeLecteur.Moins) }
            Jauge((l?.volume ?: 0) / 100f, Couleurs.violet, Modifier.weight(1f).semantics { contentDescription = "Volume ${l?.volume ?: 0} %" })
            Commande("Monter le son", Trait.Ajoute) { onCommande(CommandeLecteur.Plus) }
            Commande("Ajouter aux favoris", Trait.Coeur, onClick = onFavori)
        }
    }
}

/** Où en est le morceau ; le toucher y va, sur toute la hauteur d'une cible. Une radio n'a pas de durée : rien à toucher. */
@Composable
private fun Avance(l: LectureVue?, recueA: Long, maintenant: Long, onVa: (Int) -> Unit) {
    val duree = l?.dureeS?.takeIf { it > 0 }
    val p = l?.let { ReglesMusique.position(it, recueA, maintenant) }
    val va by rememberUpdatedState(onVa)
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(34.dp).pointerInput(duree) { if (duree != null) detectTapGestures { va((it.x / size.width * duree).toInt().coerceIn(0, duree)) } }, Alignment.Center) {
            Jauge(if (duree != null && p != null) p.toFloat() / duree else 0f, Couleurs.violet, Modifier.fillMaxWidth())
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Texte(if (p != null) ReglesMusique.duree(p) else "", 14, Couleurs.pale)
            Texte(if (duree != null) ReglesMusique.duree(duree) else if (l?.etat == EtatLecture.Lecture) "en direct" else "", 14, Couleurs.pale)
        }
    }
}

@Composable
private fun Commande(nom: String, t: Trait, allume: Boolean = false, onClick: () -> Unit) =
    Box(Modifier.size(58.dp).then(if (allume) Modifier.creux(29.dp) else Modifier.relief(29.dp)).cible(nom, onClick = onClick), Alignment.Center) { AuTrait(t, if (allume) Couleurs.violet else Couleurs.texte, 24.dp) }

@Composable
private fun Vignette(image: ImageBitmap?, sinon: Trait, cote: Dp, rayon: Dp) {
    if (image == null) Box(Modifier.size(cote).creux(rayon), Alignment.Center) { AuTrait(sinon, Couleurs.sourd, cote * .42f) }
    else Image(image, null, Modifier.size(cote).clip(RoundedCornerShape(rayon)), contentScale = ContentScale.Crop)
}

// ── À droite : la bibliothèque, la file ou la recherche ──

@Composable
private fun Liste(e: EtatMusique, client: ClientMusique?, colonnes: Int, modifier: Modifier, onJoue: (ElementMusique, ModeJouer) -> Unit) {
    val file = e.rayon == Rayon.Suite && ReglesChercher.aChercher(e.texte) == null
    val liste = if (file) ListeMusique.Groupes(e.lecture?.suivants.orEmpty().let { if (it.isEmpty()) emptyList() else listOf("" to it) }) else e.liste
    val groupes = (liste as? ListeMusique.Groupes)?.groupes
    if (groupes.isNullOrEmpty()) {
        Box(modifier.padding(top = 18.dp, start = 6.dp)) {
            when {
                liste is ListeMusique.Refus -> Texte(liste.phrase, 18, Couleurs.ambre)
                liste == ListeMusique.EnCours -> Texte("Un instant…", 18, Couleurs.pale)
                file -> Texte("Rien après ce morceau.", 18, Couleurs.pale)
                e.texte.isNotEmpty() -> Texte("Rien trouvé.", 18, Couleurs.pale)
                else -> Texte("Ce rayon est vide.", 18, Couleurs.pale)
            }
        }
        return
    }
    key(e.rayon, e.texte) {
        val etat = rememberLazyListState()
        ListeSansCouper(modifier.fonduBas(40.dp) { etat.canScrollForward }, etat) {
            for ((nom, elements) in groupes) {
                if (nom.isNotEmpty()) item { Texte(nom, 15, Couleurs.pale, FontWeight.Medium, modifier = Modifier.padding(top = 12.dp, start = 4.dp, bottom = 2.dp)) }
                val rangs = elements.chunked(colonnes)
                items(rangs.size) { i ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                        for (x in rangs[i]) Element(e, client, x, file, Modifier.weight(1f), onJoue)
                        if (rangs[i].size < colonnes) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Element(e: EtatMusique, client: ClientMusique?, x: ElementMusique, file: Boolean, modifier: Modifier, onJoue: (ElementMusique, ModeJouer) -> Unit) {
    val id = x.image
    if (client != null && id != null) LaunchedEffect(id) { e.litImage(client, id) }
    Row(modifier.height(68.dp).drawBehind { drawRect(Couleurs.trait, size = Size(size.width, 1.dp.toPx())) }, verticalAlignment = Alignment.CenterVertically) {
        val ligne = Modifier.weight(1f).height(CIBLE)
        Row(if (file) ligne else ligne.cible("Écouter : ${x.nom}") { onJoue(x, ReglesMusique.mode(x)) }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Vignette(id?.let { e.images[it] }, if (x.type == TypeMusique.Radio) Trait.Radio else Trait.Note, 52.dp, if (x.type == TypeMusique.Artiste) 26.dp else 10.dp)
            Column(Modifier.weight(1f)) {
                Texte(x.nom, 18, lignes = 1)
                val detail = listOfNotNull(x.artiste, x.album).joinToString(" · ")
                if (detail.isNotEmpty()) Texte(detail, 14, Couleurs.pale, lignes = 1)
            }
            x.dureeS?.takeIf { it > 0 }?.let { Texte(ReglesMusique.duree(it), 14, Couleurs.pale, lignes = 1) }
        }
        if (!file && x.type != TypeMusique.Radio) Box(Modifier.padding(start = 6.dp).size(CIBLE).cible("Écouter ensuite : ${x.nom}") { onJoue(x, ModeJouer.Ensuite) }, Alignment.Center) { AuTrait(Trait.Ensuite, Couleurs.pale, 24.dp) }
    }
}
