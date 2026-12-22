package work.igor.explorer.ecrans.sport.appli

import work.igor.theme.Matiere
import work.igor.theme.verre
import work.igor.explorer.ecrans.sport.*

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.montre.Formats
import work.igor.commun.montre.PhotoSite
import work.igor.commun.montre.PhotosSortie
import work.igor.commun.sport.ChiffresSeance
import work.igor.explorer.ecrans.ui.ContexteExplorer
import java.time.ZoneId

/*
 * La suite de la fiche d'une séance : ce que montrait l'onglet Sport du téléphone (demande du 20 décembre 2026 : tout
 * passe dans Igor Sport). Météo, meilleurs temps, portions, tous les chiffres, photos, puis courbes, renommer, effacer.
 * Rien n'est estimé ici : tout vient du cœur ou de la montre.
 */

@Composable
internal fun SuiteFiche(appli: EtatAppliSport, moteur: MoteurAppliSport, ctx: ContexteExplorer?, o: SeanceOuverte) {
    val r = o.resume
    val d = o.detail
    ChiffresSeance.meteo(r)?.let { LignePicto("earth", TeintesAppli.glace, "Météo de la sortie : $it") }
    ChiffresSeance.meilleurs(r)?.let { LignePicto("flag-checkered", TeintesAppli.or, "Meilleurs temps : $it") }
    if (d != null && d.portions.isNotEmpty()) {
        Section("Mes portions")
        for (p in d.portions) {
            val ici = p.passage(r.id)
            val record = ici != null && p.meilleur != null && ici.tempsS <= p.meilleur!!.tempsS
            Panneau(Modifier.fillMaxWidth().padding(bottom = 6.dp), bord = if (record) TeintesAppli.menthe else TeintesAppli.trait) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TexteSport(p.longueurM?.let { "${Formats.km(it)} KM" } ?: "PORTION", TeintesAppli.texte, 16.sp, Modifier.weight(1f), lignes = 1)
                    TexteCourant(listOfNotNull(ici?.let { Formats.duree(it.tempsS) }, if (record) "record" else p.meilleur?.let { "meilleur ${Formats.duree(it.tempsS)}" },
                        "${p.passages.size} passage${if (p.passages.size > 1) "s" else ""}").joinToString(" · "), if (record) TeintesAppli.menthe else TeintesAppli.pale, 13.sp, lignes = 1)
                }
            }
        }
    }
    if (d != null) TousLesChiffres(ChiffresSeance.tous(d.seance, r, ZoneId.systemDefault()))
    EquipementDeLaSeance(appli, moteur, r)
    PhotosSeance(moteur, ctx, o)
    // Les gestes de la séance : ses courbes, son nom, l'effacer.
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (d != null && d.seance.flux.t.size >= 2) BoutonSport("Courbes et rejouer", Modifier.weight(1.4f)) { appli.vueSeance.value = VueSeance.COURBES }
        BoutonSport("Renommer", Modifier.weight(1f)) { appli.vueSeance.value = VueSeance.RENOMMER }
    }
    Effacer(moteur, appli)
}

/** « Tous les chiffres », repliés d'abord : la fiche reste courte. */
@Composable
private fun TousLesChiffres(l: List<Pair<String, String>>) {
    var ouvert by remember { mutableStateOf(false) }
    Panneau(Modifier.fillMaxWidth().padding(top = 12.dp), onClick = { ouvert = !ouvert }) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                work.igor.explorer.ecrans.sport.Etiquette("TOUS LES CHIFFRES", Modifier.weight(1f))
                TexteSport(if (ouvert) "‹" else "›", TeintesAppli.pale, 18.sp)
            }
            if (ouvert) for ((t, v) in l) Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                TexteCourant(t, TeintesAppli.pale, 14.sp, Modifier.weight(1f), lignes = 1)
                TexteCourant(v, TeintesAppli.texte, 14.sp, lignes = 1)
            }
        }
    }
}

/** Effacer pour de bon : un premier appui arme, le second efface. */
@Composable
private fun Effacer(moteur: MoteurAppliSport, appli: EtatAppliSport) {
    var arme by remember { mutableStateOf(false) }
    var probleme by remember { mutableStateOf<String?>(null) }
    val portee = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth().padding(top = 10.dp)
        .then(if (arme) Modifier.verre(14.dp, allume = TeintesAppli.rose, matiere = Matiere.Sport) else Modifier.verre(14.dp, matiere = Matiere.Sport))
        .clickable(role = Role.Button) {
            if (!arme) { arme = true; return@clickable }
            arme = false
            portee.launch { probleme = moteur.supprime(); if (probleme != null) appli.avis.value = probleme }
        }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        TexteSport(if (arme) "EFFACER POUR DE BON ?" else "EFFACER CETTE SÉANCE", if (arme) TeintesAppli.rose else TeintesAppli.pale, 15.sp)
    }
    probleme?.let { TexteCourant(it, TeintesAppli.rose, 13.sp, Modifier.padding(top = 6.dp)) }
}

/**
 * Les photos de la sortie, gardées au cœur : les vignettes ; en toucher une propose de la retirer. L'ajout ouvre l'écran du téléphone
 * qui sait lire la galerie ; au retour, la liste se relit.
 */
@Composable
private fun PhotosSeance(moteur: MoteurAppliSport, ctx: ContexteExplorer?, o: SeanceOuverte) {
    val id = o.resume.id
    var relire by remember(id) { mutableIntStateOf(0) }
    val cycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(cycle, id) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) relire++ }
        cycle.addObserver(obs)
        onDispose { cycle.removeObserver(obs) }
    }
    val photos by produceState<List<PhotoSite>?>(null, id, relire) { value = moteur.photos(id) ?: value }
    var aRetirer by remember(id) { mutableStateOf<String?>(null) }
    val portee = rememberCoroutineScope()
    val l = photos.orEmpty()
    val ajout = ctx != null && l.size < PhotosSortie.PAR_SEANCE_MAX
    if (l.isEmpty() && !ajout) return
    Section("Photos" + if (l.isNotEmpty()) " · ${l.size}" else "")
    if (l.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in l) Vignette(moteur, id, p, choisie = aRetirer == p.id) { aRetirer = if (aRetirer == p.id) null else p.id }
    }
    aRetirer?.let { pid ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BoutonSport("Garder", Modifier.weight(1f)) { aRetirer = null }
            BoutonSport("Retirer la photo", Modifier.weight(1f), principal = true) {
                portee.launch { if (moteur.retirePhoto(id, pid)) relire++; aRetirer = null }
            }
        }
    }
    if (ajout && ctx != null) BoutonSport("Ajouter les photos de la sortie", Modifier.fillMaxWidth().padding(top = 8.dp)) {
        ctx.actions.ajoutePhotos(id, o.resume.debut, o.resume.dureeS, l.map { it.id })
    }
}

@Composable
private fun Vignette(moteur: MoteurAppliSport, seance: String, p: PhotoSite, choisie: Boolean, onClick: () -> Unit) {
    val image by produceState<ImageBitmap?>(null, seance, p.id) {
        val o = moteur.photo(seance, p.id) ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val opt = BitmapFactory.Options().apply { inSampleSize = 4 }
            BitmapFactory.decodeByteArray(o, 0, o.size, opt)?.asImageBitmap()
        }
    }
    Box(Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).background(TeintesAppli.panneau2)
        .border(2.dp, if (choisie) TeintesAppli.rose else Color.Transparent, RoundedCornerShape(12.dp))
        .clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        val i = image
        if (i != null) Image(i, "Photo de la sortie", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else TexteCourant("…", TeintesAppli.sourd, 14.sp)
    }
}
