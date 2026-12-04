package work.igor.voiture.ecrans

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import work.igor.voiture.EtatVoiture
import java.util.TimeZone

/** Ce qu'un écran reçoit : des copies d'états, l'heure, et où rendre ses gestes. Jamais le réseau. */
class Vue(
    val voiture: EtatVoiture, val lien: EtatLien, val carnet: CarnetVu?, val telephone: TelephoneVu?, val reglages: ReglagesAutoradio,
    val maintenant: Long, val zone: TimeZone, val etat: EtatEcrans,
    /** Un geste demandé : confirmé d'abord s'il le faut (voir [EtatEcrans.demande]). */
    val geste: (GesteAutoradio) -> Unit,
) {
    fun allume(i: Interrupteur): Boolean = i in reglages.allumes
    val ignores: Set<String> get() = reglages.ignores.map { it.code }.toSet()
}

/**
 * Les écrans de l'autoradio : le bandeau et ses onglets, les réglages à deux colonnes, « Plus », « Parler à Igor ».
 * [etat], [horloge] et [zone] ont leurs valeurs d'usage ; les captures les fixent.
 */
@Composable
fun HoteAutoradio(
    portes: PortesAutoradio,
    etat: EtatEcrans = remember { EtatEcrans() },
    horloge: () -> Long = System::currentTimeMillis,
    zone: TimeZone = TimeZone.getDefault(),
) {
    val voiture by portes.voiture.collectAsState()
    val lien by portes.lien.collectAsState()
    val carnet by portes.carnet.collectAsState()
    val telephone by portes.telephone.collectAsState()
    val meteo by portes.meteo.collectAsState()
    val reglages by portes.reglages.etat.collectAsState()

    var maintenant by remember { mutableLongStateOf(horloge()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            maintenant = horloge()
        }
    }
    LaunchedEffect(voiture, maintenant) { etat.recoit(voiture, reglages.moteur, maintenant) }
    LaunchedEffect(etat.refus) {
        if (etat.refus != null) {
            delay(6_000)
            etat.refus = null
        }
    }
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(enabled = etat.parler || etat.confirmation != null || etat.plus || etat.onglet != Onglet.Route) { etat.retour() }
    }

    val vue = Vue(voiture, lien, carnet, telephone, reglages, maintenant, zone, etat) { g -> etat.demande(g, voiture)?.let(portes::geste) }
    Planche {
        Column(Modifier.fillMaxSize()) {
            Bandeau(vue, meteo)
            Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when {
                    etat.plus -> EcranPlus(vue)
                    etat.onglet == Onglet.Route -> EcranRoute(vue)
                    etat.onglet == Onglet.Telemetrie -> EcranTelemetrie(vue)
                    etat.onglet == Onglet.Diagnostic -> EcranDiagnostic(vue)
                    etat.onglet == Onglet.Carnet -> EcranCarnet(vue)
                    else -> EcranReglages(vue)
                }
            }
        }
        etat.refus?.let { Refus(it) { etat.refus = null } }
        etat.confirmation?.let { c ->
            Confirme(c, onNon = { etat.annule() }, onOui = { etat.confirme(voiture, horloge())?.let(portes::geste) })
        }
        if (etat.parler) {
            Voile("Fermer la voix") { etat.parler = false }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.widthIn(max = 720.dp)) { portes.Parler { etat.parler = false } }
            }
        }
    }
}

/** Le bandeau : l'œil, la voiture et son état, les onglets, ce qui attend, la météo, l'heure. */
@Composable
private fun Bandeau(v: Vue, meteo: String?) {
    Row(Modifier.fillMaxWidth().height(CIBLE).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
      // À gauche : l'œil, la voiture, les onglets ; l'état de la voiture prend la place qui reste, pas plus.
      Row(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
        Oeil(26.dp)
        Texte("Igor", 20, poids = FontWeight.Medium, modifier = Modifier.padding(start = 9.dp), lignes = 1)
        val mot = listOf(v.reglages.vehicule, Regles.phraseBandeau(v.voiture)).filter { it.isNotEmpty() }.joinToString(" · ")
        Texte(mot, 15, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 9.dp).weight(1f, fill = false))
        Row(Modifier.padding(start = 14.dp).fillMaxHeight()) {
            for (o in Onglet.entries) {
                val choisi = v.etat.onglet == o && !v.etat.plus
                val trait = Modifier.drawBehind {
                    // Le trait rouge sous l'onglet choisi.
                    if (choisi) drawRoundRect(
                        Couleurs.rouge, Offset(11.dp.toPx(), size.height - 11.dp.toPx()), Size(size.width - 22.dp.toPx(), 2.dp.toPx()), CornerRadius(1.dp.toPx()),
                    )
                }
                Box(Modifier.fillMaxHeight().cible(o.nom) { v.etat.va(o) }.then(trait).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                    Texte(o.nom, 16, if (choisi) Couleurs.texte else Couleurs.sourd, lignes = 1)
                }
            }
        }
      }
        // Hors ligne : dit, jamais bloquant. Ce qui attend part quand Igor répond.
        val horsLigne = v.lien != EtatLien.EnDirect || v.voiture.file.horsLigne
        if (horsLigne) {
            Picto(Icone.HorsLigne, Couleurs.ambre, 18.dp)
            Texte("hors ligne", 14, Couleurs.ambre, lignes = 1, modifier = Modifier.padding(start = 6.dp, end = 12.dp))
        } else if (v.voiture.file.enAttente > 0) {
            Picto(Icone.Envoi, Couleurs.pale, 18.dp)
            Texte("${v.voiture.file.enAttente}", 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 6.dp, end = 12.dp))
        }
        if (!meteo.isNullOrBlank()) {
            Picto(Icone.Meteo, Couleurs.pale, 20.dp)
            Texte(meteo, 15, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 7.dp).widthIn(max = 140.dp))
        }
        Texte(Textes.heure(v.maintenant, v.zone), 28, poids = FontWeight.Light, lignes = 1, modifier = Modifier.padding(start = 16.dp))
    }
}

/** Le voile sous un panneau : le toucher ferme. */
@Composable
private fun Voile(nom: String, onFerme: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Couleurs.voile)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = nom, role = Role.Button, onClick = onFerme),
    )
}

@Composable
private fun Confirme(c: Confirmation, onNon: () -> Unit, onOui: () -> Unit) {
    Voile("Annuler", onNon)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.width(540.dp).clip(RoundedCornerShape(22.dp)).background(Couleurs.carte).border(1.dp, Couleurs.trait, RoundedCornerShape(22.dp)).padding(24.dp)) {
            Texte(c.titre, 26, poids = FontWeight.Light)
            Texte(c.detail, 16, Couleurs.pale, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Bouton("Annuler", modifier = Modifier.weight(1f).height(CIBLE + 8.dp), onClick = onNon)
                val k: Color = if (c.geste is GesteAutoradio.Carnet) Couleurs.vert else Couleurs.rouge
                Bouton(c.bouton, k = k, modifier = Modifier.weight(1f).height(CIBLE + 8.dp), onClick = onOui)
            }
        }
    }
}

/** Pourquoi un geste n'est pas parti : une bande en bas, qui s'en va seule. */
@Composable
private fun Refus(message: String, onFerme: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(bottom = 18.dp), contentAlignment = Alignment.BottomCenter) {
        Row(
            Modifier.clip(RoundedCornerShape(16.dp)).background(Couleurs.teinte(Couleurs.ambre, 0.22f)).border(1.dp, Couleurs.ambre.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                .cible("Fermer le message", onClick = onFerme).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Picto(Icone.Alerte, Couleurs.ambre, 22.dp)
            Texte(message, 18, modifier = Modifier.padding(start = 10.dp), lignes = 2)
        }
    }
}

/** Le contenu du panneau de la voix tel que le croquis le dessine : pour les captures, et pour une application qui n'a pas le sien. */
@Composable
fun PanneauParler(titre: String, sousTitre: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(Couleurs.carte).padding(start = 26.dp, end = 26.dp, top = 22.dp, bottom = 26.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Oeil(64.dp)
        Column(Modifier.padding(start = 18.dp)) {
            Texte(titre, 24, poids = FontWeight.Light)
            if (sousTitre.isNotEmpty()) Texte(sousTitre, 16, Couleurs.pale)
        }
    }
}
