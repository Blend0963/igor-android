package work.igor.voiture.ecrans.telephone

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.theme.ListeSansCouper
import work.igor.theme.creux
import work.igor.theme.fonduBas
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Bouton
import work.igor.voiture.ecrans.BoutonPicto
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.ecrans.Confirmation
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.MusiqueVue
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.Voile
import work.igor.voiture.ecrans.cible
import work.igor.voiture.ecrans.musique.CoupleDePanneaux
import work.igor.voiture.ecrans.musique.EnTetePage
import work.igor.voiture.ecrans.relief
import work.igor.theme.clavier.ClavierIgor
import work.igor.voiture.ecrans.route.ReglesChercher
import java.time.ZoneId

/**
 * La page Téléphone de l'autoradio, sur la même grille que la page Musique : la recherche en haut, à gauche l'appel et la
 * musique du téléphone, à droite les derniers appels ou les contacts. [ligne] null dans les captures.
 */
@Composable
fun PageTelephone(e: EtatTelephone, ligne: LigneTelephone?, horsLigne: Boolean, zone: ZoneId, onFerme: () -> Unit) {
    val portee = rememberCoroutineScope()
    val vue = ligne?.vue?.collectAsState()?.value ?: LigneVue()
    fun fais(f: suspend (LigneTelephone) -> ReponseTelephone<Unit>) { if (ligne != null) portee.launch { e.prend(f(ligne)) } }
    val enAppel = vue.appel.let { it != null && it.etat != EtatAppel.Aucun }
    if (ligne != null && !horsLigne) {
        LaunchedEffect(ligne) { e.prend(ligne.relit()) }
        // L'état poussé par Igor peut manquer (réseau) : relu pendant un appel, « Raccrocher » ne reste pas affiché pour rien.
        LaunchedEffect(ligne, enAppel) { while (enAppel) { delay(RELIT_MS); ligne.relit() } }
        // Une question oubliée s'en va seule, comme celle du portail.
        LaunchedEffect(e.aConfirmer) { val c = e.aConfirmer; if (c != null) { delay(Confirmation.PASSAGERE_MS); if (e.aConfirmer === c) e.aConfirmer = null } }
        // Un appel fini s'ajoute à la liste.
        LaunchedEffect(ligne, vue.appel?.etat) { e.litDerniers(ligne) }
        LaunchedEffect(ligne, e.texte) { if (e.recherche != null) { delay(ReglesChercher.PAUSE_MS); e.litContacts(ligne) } }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
        EnTetePage("Fermer le téléphone", "Chercher un contact", "Un nom…", e.texte, e.clavierOuvert, onFerme) { e.clavierOuvert = true }
        if (horsLigne) {
            Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) { Texte("Le téléphone se commande par Igor, qui est hors ligne.", 20, Couleurs.ambre, centre = true) }
            return@Column
        }
        CoupleDePanneaux(
            Modifier.fillMaxWidth().weight(1f), seulDroite = e.clavierOuvert,
            gauche = {
                Appel(vue.appel, Modifier.fillMaxWidth().weight(1f), { fais { it.repond() } }) { fais { it.raccroche() } }
                Box(Modifier.fillMaxWidth().height(1.dp).drawBehind { drawRect(Couleurs.trait) })
                MusiqueTelephone(vue.musique) { c -> fais { it.musique(c) } }
            },
            droite = { Liste(e, zone, if (e.clavierOuvert) 2 else 1) },
        )
        if (e.clavierOuvert) ClavierIgor(e.clavier, "Chercher") { e.touche(it) }
    }
    e.aConfirmer?.let { c -> Question(c, { e.aConfirmer = null }) { e.aConfirmer = null; fais { it.appelle(c.numero) } } }
}

@Composable
private fun Appel(a: AppelVu?, modifier: Modifier, onRepond: () -> Unit, onRaccroche: () -> Unit) {
    val actif = a != null && a.etat != EtatAppel.Aucun
    Column(modifier, Arrangement.Center, Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).then(if (actif) Modifier.relief(42.dp, filet = Couleurs.vert.copy(alpha = .45f)) else Modifier.creux(42.dp)), Alignment.Center) {
            AuTrait(Trait.Tel, if (actif) Couleurs.vert else Couleurs.sourd, 36.dp)
        }
        Texte(
            when { a == null -> "Téléphone"; a.etat == EtatAppel.Aucun -> "Aucun appel"; else -> a.qui ?: if (a.etat == EtatAppel.Sonne) "Numéro masqué" else "Appel en cours" },
            25, lignes = 1, centre = true, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        Texte(
            when (a?.etat) { null -> "lecture…"; EtatAppel.Sonne -> "appel entrant"; EtatAppel.EnCours -> "en communication"; EtatAppel.Aucun -> "le son passe par le Bluetooth" },
            16, Couleurs.pale, lignes = 1, centre = true, modifier = Modifier.fillMaxWidth(),
        )
        if (actif) Row(Modifier.fillMaxWidth().padding(top = 18.dp).height(64.dp), Arrangement.spacedBy(12.dp)) {
            if (a?.etat == EtatAppel.Sonne) Bouton("Répondre", k = Couleurs.vert, modifier = Modifier.weight(1f).fillMaxHeight(), onClick = onRepond)
            Bouton("Raccrocher", k = Couleurs.rouge, modifier = Modifier.weight(1f).fillMaxHeight(), onClick = onRaccroche)
        }
    }
}

@Composable
private fun MusiqueTelephone(m: MusiqueVue?, onCommande: (CommandeMusique) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Texte(m?.titre ?: "Pas de musique sur le téléphone", 17, lignes = 1, centre = true, modifier = Modifier.fillMaxWidth())
        if (m?.titre != null) Texte(listOfNotNull(m.artiste, m.source).joinToString(" · ").ifEmpty { "sur le téléphone" }, 14, Couleurs.pale, lignes = 1, centre = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(18.dp)) {
            for ((t, nom, c) in listOf(
                Triple(Trait.Prec, "Morceau précédent", CommandeMusique.Precedent),
                Triple(if (m?.joue == true) Trait.Pause else Trait.Lecture, if (m?.joue == true) "Pause" else "Lecture", CommandeMusique.LecturePause),
                Triple(Trait.Suiv, "Morceau suivant", CommandeMusique.Suivant),
            )) Box(Modifier.size(CIBLE).relief(CIBLE / 2).cible(nom) { onCommande(c) }, Alignment.Center) { AuTrait(t, Couleurs.texte, 22.dp) }
        }
    }
}

private const val RELIT_MS = 5_000L

private class Rang(val nom: String, val detail: String, val manque: Boolean, val contact: NumeroContact)

@Composable
private fun Liste(e: EtatTelephone, zone: ZoneId, colonnes: Int) {
    val cherche = e.recherche != null
    val rangs = if (cherche) e.contacts?.map { Rang(it.nom, "${it.type} · ${it.numero}", false, it) }
    else e.derniers?.map { Rang(it.nom ?: it.numero, "${it.sorte.mot} · ${EtatTelephone.heure(it.quand, zone)}", it.sorte == SorteAppel.Manque, NumeroContact(it.nom ?: it.numero, it.numero, "")) }
    Texte(if (cherche) "Contacts" else "Derniers appels", 15, Couleurs.pale, lignes = 1)
    e.refus?.let { Texte(it.phrase, 16, if (it.discret) Couleurs.pale else Couleurs.ambre, lignes = 2, modifier = Modifier.padding(top = 6.dp)) }
    if (rangs.isNullOrEmpty()) {
        Texte(if (rangs == null) "Un instant…" else if (cherche) "Aucun contact." else "Aucun appel.", 18, Couleurs.pale, modifier = Modifier.padding(top = 12.dp))
        return
    }
    key(cherche) {
        val etat = rememberLazyListState()
        ListeSansCouper(Modifier.fillMaxSize().padding(top = 4.dp).fonduBas(40.dp) { etat.canScrollForward }, etat) {
            val lignes = rangs.chunked(colonnes)
            items(lignes.size) { i ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                    for (r in lignes[i]) Row(
                        Modifier.weight(1f).height(68.dp).drawBehind { drawRect(Couleurs.trait, size = Size(size.width, 1.dp.toPx())) }.cible("Appeler ${r.nom}") { e.aConfirmer = r.contact },
                        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(44.dp).creux(22.dp), Alignment.Center) { AuTrait(Trait.Tel, if (r.manque) Couleurs.ambre else Couleurs.pale, 20.dp) }
                        Column(Modifier.weight(1f)) {
                            Texte(r.nom, 18, if (r.manque) Couleurs.ambre else Couleurs.texte, lignes = 1)
                            Texte(r.detail, 14, Couleurs.pale, lignes = 1)
                        }
                    }
                    if (lignes[i].size < colonnes) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Question(c: NumeroContact, onNon: () -> Unit, onOui: () -> Unit) {
    Voile("Annuler", onNon)
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Column(Modifier.width(540.dp).relief(22.dp).cible("", actif = false) {}.padding(24.dp)) {
            Texte("Appeler ${c.nom} ?", 26, lignes = 2)
            Texte(if (c.nom == c.numero) "" else c.numero, 16, Couleurs.pale, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Bouton("Annuler", modifier = Modifier.weight(1f).height(CIBLE + 8.dp), onClick = onNon)
                Bouton("Appeler", k = Couleurs.vert, modifier = Modifier.weight(1f).height(CIBLE + 8.dp), onClick = onOui)
            }
        }
    }
}
