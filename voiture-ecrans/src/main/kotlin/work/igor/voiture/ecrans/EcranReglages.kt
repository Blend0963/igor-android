package work.igor.voiture.ecrans

import android.app.Application
import android.os.Message
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min
import work.igor.connect.contrat.Appairer
import work.igor.connect.contrat.Diagnostic
import work.igor.connect.contrat.Lire
import work.igor.connect.contrat.Oublier
import work.igor.theme.Retour
import work.igor.theme.Teintes
import work.igor.theme.defileSansCouper
import work.igor.voiture.Effacement
import work.igor.voiture.EtatLiaison
import work.igor.voiture.SourceGps
import work.igor.voiture.ecrans.igor.Segments
import work.igor.voiture.ecrans.igor.TraceIgor
import work.igor.voiture.ecrans.parler.ChoixMicro
import work.igor.voiture.ecrans.parler.DetectionMusique
import work.igor.voiture.ecrans.parler.EssaiMicro
import work.igor.voiture.ecrans.parler.PageEssaiMicro
import work.igor.voiture.ecrans.parler.PageMicro
import work.igor.voiture.envoi.Carnet
import work.igor.voiture.envoi.Plein

/** Croquis 57, planches 5 à 15 : l'accueil des réglages, puis chaque menu avec sa liste à gauche et son détail à droite. */
@Composable
internal fun EcranReglages(v: Vue, chercheur: work.igor.voiture.ecrans.route.ChercheurLieux? = null) {
    val page = v.etat.page
    if (page == PageReglages.Accueil) {
        Accueil(v)
        return
    }
    CotesAnciennes { Pages(v, page, chercheur) }
}

/** Les pages des réglages, que le croquis 201 ne montre pas : leurs cotes d'avant, sur toute la hauteur (la barre du bas s'y retire). */
@Composable
private fun Pages(v: Vue, page: PageReglages, chercheur: work.igor.voiture.ecrans.route.ChercheurLieux?) {
    Row(Modifier.fillMaxSize()) {
        Liste(v, page)
        // « .d-dt » du croquis 172 : 14 en haut, 20 à gauche, 16 à droite.
        Column(Modifier.weight(1f).fillMaxHeight().defileSansCouper().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 12.dp)) {
            when (page) {
                PageReglages.Obd -> Obd(v)
                PageReglages.Adaptateur -> Adaptateur(v)
                PageReglages.Protocole -> Protocole(v)
                PageReglages.Mesures -> Mesures(v)
                PageReglages.Defauts -> Defauts(v)
                PageReglages.Envoi -> Envoi(v)
                PageReglages.Moteur -> PageMoteur(v)
                PageReglages.Quand -> Quand(v)
                PageReglages.Journal -> Journal(v)
                PageReglages.Gps -> Gps(v)
                PageReglages.Igor -> Igor(v)
                PageReglages.Tunnel -> PageTunnel(v)
                PageReglages.Demarrage -> Demarrage(v)
                PageReglages.CetEcran -> CetEcran(v)
                PageReglages.APropos -> APropos(v)
                PageReglages.Boite -> PageBoite(v)
                PageReglages.Voix -> PageVoix(v)
                PageReglages.IgorRoute -> PageIgor(v)
                PageReglages.EssaiMicro -> PageEssaiMicro(v.reglages.essaiMicro) { v.geste(GesteAutoradio.EssayerMicro) }
                PageReglages.EssaiCan -> work.igor.voiture.ecrans.can.PageEssaiCan(v.reglages.essaiCan, { v.geste(GesteAutoradio.EssayerCan(true)) }) { v.geste(GesteAutoradio.EssayerCan(false)) }
                PageReglages.SondeCan -> work.igor.voiture.ecrans.can.PageSondeCan(v.reglages.sondeCan) { v.geste(GesteAutoradio.EssayerSonde(it)) }
                PageReglages.Volant -> work.igor.voiture.ecrans.can.PageVolant(v.allume(Interrupteur.BoutonsVolant), v.reglages.volantAutorise) { v.geste(GesteAutoradio.Regler(Interrupteur.BoutonsVolant, it)) }
                PageReglages.Micro -> PageMicro(v.reglages.micro, { v.geste(GesteAutoradio.ReglerMicro(it)) })
                PageReglages.Lanceurs -> PageLanceurs(v)
                PageReglages.Portails -> work.igor.voiture.ecrans.portails.ReglagePortails(v.reglages.portails, v.voiture.position, v.maintenant, chercheur = chercheur, onGeste = v.geste)
                PageReglages.Accueil -> Unit
            }
        }
    }
}

/** L'accueil des réglages (croquis 201) : quatre tuiles qui disent l'état, puis quatre portes. */
@Composable
private fun Accueil(v: Vue) {
    val e = v.voiture
    Column(Modifier.corps(), Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth().weight(1.25f), Arrangement.spacedBy(16.dp)) {
            val m = Modifier.weight(1f).fillMaxHeight()
            val lien = when (v.lien) { EtatLien.EnDirect -> Tons.vert; EtatLien.HorsLigne -> Tons.or; EtatLien.NonAppaire -> null }
            // Le point dit l'état : vert quand ça marche, ambre quand ça cherche, gris quand c'est arrêté.
            GrandeTuile("Voiture", "Voiture · OBD", m, Trait.Auto, detailAdaptateur(v), Tons.vert, couleurLiaison(e.liaison)) { v.etat.ouvre(PageReglages.Obd) }
            GrandeTuile("GPS", "GPS", m, Trait.Gps, sourceGps(v), Tons.bleu, if (e.position != null) Tons.vert else null) { v.etat.ouvre(PageReglages.Gps) }
            GrandeTuile("Igor", "Igor", m, Trait.Voix, detailIgor(v), Tons.rouge, lien) { v.etat.ouvre(PageReglages.Igor) }
            // Le téléphone n'a pas de page de réglages sur l'autoradio : la tuile dit seulement son état.
            val present = v.telephone?.present == true
            GrandeTuile("Téléphone", "", m, Trait.Tel, when { !present -> "non connecté"; v.telephone?.socle == true -> "connecté, sur le socle"; else -> "connecté" }, Tons.sarcelle, if (present) Tons.vert else null, null)
        }
        Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(16.dp)) {
            val m = Modifier.weight(1f).fillMaxHeight()
            Porte("Tunnel", Trait.Tunnel, m) { v.etat.ouvre(PageReglages.Tunnel) }
            Porte("Démarrage", Trait.Relire, m) { v.etat.ouvre(PageReglages.Demarrage) }
            Porte("Cet écran", Trait.Ecran, m) { v.etat.ouvre(PageReglages.CetEcran) }
            Porte("Journal", Trait.Liste, m) { v.etat.ouvre(PageReglages.Journal) }
            Porte("À propos", Trait.Info, m) { v.etat.ouvre(PageReglages.APropos) }
        }
    }
}

/** Une grande tuile teintée de [c] : son pictogramme, son nom, le point de l'état ([k] ; gris sans état) et le détail. */
@Composable
private fun GrandeTuile(nom: String, cible: String, modifier: Modifier, trait: Trait, detail: String, c: Color, k: Color?, onClick: (() -> Unit)?) {
    val m = modifier.teinte(c)
    Column((if (onClick != null) m.touche(cible, onClick = onClick) else m).padding(22.dp), Arrangement.SpaceBetween) {
        AuTrait(trait, c, 36.dp)
        Column {
            Mot(nom, 24f, poids = FontWeight.Medium)
            Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
                Voyant(k ?: Tons.gris, Modifier.padding(top = 6.dp), petit = true)
                Mot(detail, 17f, Tons.gris, lignes = 2)
            }
        }
    }
}

@Composable
private fun Porte(nom: String, trait: Trait, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.bosse().touche(nom, onClick = onClick).padding(22.dp), Arrangement.SpaceBetween) {
        AuTrait(trait, Tons.gris, 31.dp)
        Mot(nom, 21f, poids = FontWeight.Medium)
    }
}

private fun couleurLiaison(l: EtatLiaison): Color? = when (l) {
    EtatLiaison.Lecture, EtatLiaison.AttenteMoteur -> Tons.vert
    EtatLiaison.Arret -> null
    else -> Tons.or
}

private fun detailAdaptateur(v: Vue): String =
    listOfNotNull(v.voiture.adaptateur ?: v.reglages.adaptateurs.firstOrNull { it.choisi }?.nom ?: "aucun adaptateur choisi", Regles.phraseLiaison(v.voiture.liaison)).joinToString(" · ")

private fun sourceGps(v: Vue): String = when (v.voiture.position?.source) {
    SourceGps.Usb -> "GPS USB"
    SourceGps.Telephone -> "relais du téléphone"
    SourceGps.Autoradio -> "GPS de l'autoradio"
    else -> "aucune position"
}

private fun motLien(l: EtatLien): String = when (l) {
    EtatLien.EnDirect -> "connecté"
    EtatLien.HorsLigne -> "hors ligne"
    EtatLien.NonAppaire -> "non appairé"
}

private fun detailIgor(v: Vue): String = listOfNotNull(motLien(v.lien), v.reglages.site).joinToString(" · ")

private class Entree(val page: PageReglages, val icone: Icone?, val mot: String = "")

/** La liste de gauche : celle du menu « Voiture · OBD », ou celle des réglages. */
@Composable
private fun Liste(v: Vue, page: PageReglages) {
    val e = v.voiture
    val entrees = if (page.dansObd) listOf(
        Entree(PageReglages.Adaptateur, Icone.Bluetooth, (e.adaptateur ?: v.reglages.adaptateurs.firstOrNull { it.choisi }?.nom).orEmpty().substringBefore(' ').take(10)),
        Entree(PageReglages.Protocole, Icone.Protocole, if (v.reglages.protocole == null) "auto" else "forcé"),
        Entree(PageReglages.Mesures, Icone.Jauge, "${v.reglages.mesures.size}"),
        Entree(PageReglages.Defauts, Icone.Moteur, e.defauts?.let { d -> "${(d.codes + d.enAttente).map { it.code }.toSet().count { it !in v.ignores }}" } ?: ""),
        Entree(PageReglages.Moteur, Icone.Chrono, if (v.reglages.moteur == null) "à régler" else ""),
        Entree(PageReglages.Envoi, Icone.Envoi, Regles.motFile(e.file, v.lien)),
        Entree(PageReglages.Quand, Icone.Horloge),
        Entree(PageReglages.Boite, Icone.Moteur, if (v.reglages.rapportsManuels != null) "saisis" else if (v.reglages.rapportsAppris.isNotEmpty()) "appris" else ""),
        Entree(PageReglages.Journal, Icone.Journal),
    ) else listOf(
        Entree(PageReglages.Obd, Icone.Liaison), Entree(PageReglages.Gps, Icone.Gps), Entree(PageReglages.Igor, null),
        Entree(PageReglages.Tunnel, Icone.Verrou, v.reglages.tunnel.etat.let { if (it == work.igor.voiture.tunnel.EtatTunnel.Connecte) "relié" else "" }),
        Entree(PageReglages.Demarrage, Icone.Demarrage), Entree(PageReglages.CetEcran, Icone.Ecran), Entree(PageReglages.APropos, Icone.Info),
    )
    val parent = page.parent ?: PageReglages.Accueil
    // « .d-la » du croquis 172 : 256 de large sur un fond un peu plus sombre ; le retour (60 et non 52 : la cible de 48 dp), puis des entrées de 64
    // (60 quand la liste est longue, pour tout garder à l'écran) ; celle de la page ouverte est une tuile de verre.
    Column(
        // Le filet de droite est pris sur les 256 de la liste. Les deux naissent en fondu sous la tête : aucune bande coupée net.
        Modifier.width(256.dp).fillMaxHeight().drawBehind {
            val fin = 64.dp.toPx()
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f)), endY = fin))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Teintes.lisere), endY = fin), Offset(size.width - 1.dp.toPx(), 0f), Size(1.dp.toPx(), size.height))
        }
            .defileSansCouper().padding(start = 8.dp, end = 9.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // « .re » : 52 de haut au dessin ; sa zone tactile (60, invisible) déborde de 4 dessus et dessous.
        Box(Modifier.fillMaxWidth().height(52.dp)) {
            Box(Modifier.matchParentSize().wrapContentHeight(unbounded = true).height(CIBLE).cible("Retour : ${parent.nom}") { v.etat.retour() })
            Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                PictoDeTrace(work.igor.voiture.ecrans.igor.TraceIgor.Chevron.trace, Couleurs.pale, 18.dp, Modifier.graphicsLayer { rotationZ = 180f }, trait = 2.1f)
                Texte(parent.nom, 15, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 8.dp))
            }
        }
        val forme = RoundedCornerShape(16.dp)
        val hauteur = if (entrees.size <= 7) 64.dp else CIBLE
        for (x in entrees) {
            val choisi = x.page == page
            val fond = if (choisi) Modifier.clip(forme).background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.1f), Color.White.copy(alpha = 0.05f)))).border(1.dp, Color.White.copy(alpha = 0.09f), forme)
                else Modifier.clip(forme)
            Row(
                Modifier.fillMaxWidth().height(hauteur).then(fond).cible(x.page.nom) { v.etat.ouvre(x.page) }.padding(horizontal = if (choisi) 15.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (x.icone != null) Picto(x.icone, if (choisi) Couleurs.texte else Couleurs.pale, 24.dp) else Oeil(24.dp, anneau = 3.dp, pupille = 8.dp)
                Texte(x.page.nom, 17, if (choisi) Couleurs.texte else Couleurs.pale, FontWeight.Medium, lignes = 1, modifier = Modifier.padding(start = 14.dp).weight(1f))
                if (x.mot.isNotEmpty()) Texte(x.mot, 13, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

@Composable
internal fun Entete(titre: String, aide: String, suite: String = "") {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(titre, maxLines = 1, style = styleTexte(28, poids = FontWeight.Light).copy(lineHeight = 34.sp))
        if (suite.isNotEmpty()) Texte(suite, 15, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 8.dp, bottom = 4.dp))
    }
    Texte(aide, 14, Couleurs.pale, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp), lignes = 2)
}

@Composable
internal fun Boutons(contenu: @Composable () -> Unit) {
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { contenu() }
}

@Composable
private fun Obd(v: Vue) {
    val e = v.voiture
    val r = v.reglages
    Entete("Voiture · OBD", "Les capteurs de la voiture, lus par l'adaptateur et envoyés à Igor.")
    val rapides = r.mesures.count { it.rapide }
    val codes = e.defauts?.let { d -> (d.codes + d.enAttente).map { it.code }.toSet() }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val m = Modifier.weight(1f).height(84.dp)
        Tuile("Adaptateur", m, Icone.BluetoothLie, detailAdaptateur(v), couleurLiaison(e.liaison)) { v.etat.ouvre(PageReglages.Adaptateur) }
        Tuile("Protocole", m, Icone.Protocole, e.protocole ?: if (r.protocole == null) "automatique" else "forcé (${r.protocole})") { v.etat.ouvre(PageReglages.Protocole) }
        Tuile("Cycle", m, Icone.Chrono, listOfNotNull(e.cycleMs?.let { "$it ms" }, "$rapides rapides").joinToString(" · "))
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val m = Modifier.weight(1f).height(84.dp)
        Tuile("Mesures", m, Icone.Jauge, "$rapides rapides · ${r.mesures.size - rapides} lentes") { v.etat.ouvre(PageReglages.Mesures) }
        val nouveaux = codes?.count { it !in v.ignores }
        val ignores = codes?.count { it in v.ignores } ?: 0
        val detail = when (nouveaux) {
            null -> "pas encore lus"
            0 -> "aucun"
            else -> "$nouveaux à voir"
        } + if (ignores > 0) " · $ignores ignoré" + (if (ignores > 1) "s" else "") else ""
        Tuile("Défauts", m, Icone.Moteur, detail, if ((nouveaux ?: 0) > 0) Couleurs.rouge else null) { v.etat.ouvre(PageReglages.Defauts) }
        val file = Regles.phraseFile(e.file, v.lien)
        Tuile("Envoi à Igor", m, Icone.Envoi, file.texte, Couleurs.de(file.niveau)) { v.etat.ouvre(PageReglages.Envoi) }
    }
    Groupe(Modifier.padding(top = 10.dp)) {
        Ligne("Batterie (adaptateur)", Regles.tension(e)?.let { "${Textes.nombre(it, 1)} V" } ?: Textes.VIDE, hauteur = 46.dp)
        Filet()
        Ligne("État", listOfNotNull(Regles.phraseLiaison(e.liaison), e.message?.takeIf { it.isNotBlank() }).joinToString(" · "), hauteur = 46.dp)
        Filet()
        Ligne("Tester le boîtier CAN", "›", detail = "l'ordinateur de bord, lu par Igor", onClick = { v.etat.ouvre(PageReglages.EssaiCan) })
        Filet()
        Ligne("Test complet du boîtier CAN", "›", detail = "tout ce qu'Igor peut lire de la voiture", onClick = { v.etat.ouvre(PageReglages.SondeCan) })
        Filet()
        Ligne("Boutons du volant", if (v.allume(Interrupteur.BoutonsVolant)) "allumés ›" else "éteints ›", detail = "Igor écoute · ordinateur de bord", onClick = { v.etat.ouvre(PageReglages.Volant) })
    }
    Boutons {
        if (e.liaison == EtatLiaison.Arret) Bouton("Démarrer la lecture", Icone.Demarrage, Couleurs.ambre) { v.geste(GesteAutoradio.DemarrerLecture) }
        else Bouton("Arrêter la lecture", Icone.Fermer) { v.geste(GesteAutoradio.ArreterLecture) }
    }
}

@Composable
private fun Adaptateur(v: Vue) {
    Entete("Adaptateur", "Choisi parmi les appareils Bluetooth associés à l'autoradio. Pour en ajouter un : l'associer d'abord dans le Bluetooth d'Android.")
    Groupe {
        if (v.reglages.adaptateurs.isEmpty()) Ligne("Aucun appareil Bluetooth associé", hauteur = 46.dp)
        v.reglages.adaptateurs.forEachIndexed { i, a ->
            if (i > 0) Filet()
            Ligne(
                a.nom, if (a.choisi) "● choisi" else "choisir", a.detail, if (a.choisi) Couleurs.vert else Couleurs.sourd,
                icone = Icone.Bluetooth, couleurIcone = if (a.choisi) Couleurs.vert else Couleurs.pale,
                onClick = { v.geste(GesteAutoradio.ChoisirAdaptateur(a.id)) },
            )
        }
    }
    Boutons {
        Bouton("Rechercher", Icone.Relire) { v.geste(GesteAutoradio.RechercherAdaptateurs) }
        Bouton("Bluetooth d'Android", Icone.BluetoothReglages) { v.geste(GesteAutoradio.Systeme(EcranSysteme.Bluetooth)) }
        Bouton("Essayer la liaison", Icone.Liaison, Couleurs.ambre) { v.geste(GesteAutoradio.EssayerLiaison) }
    }
    v.reglages.essaiLiaison?.let { Texte(it, 15, Couleurs.pale, modifier = Modifier.padding(top = 10.dp), lignes = 2) }
}

private val PROTOCOLES = listOf<Pair<Int?, String>>(
    null to "Automatique", 6 to "CAN 11 bits 500 kb/s (6)", 5 to "KWP2000 rapide (5)", 4 to "KWP2000 lent (4)", 3 to "ISO 9141 (3)",
)

@Composable
private fun Protocole(v: Vue) {
    Entete("Protocole", "Automatique : le dernier qui a marché, puis la recherche de l'adaptateur, puis chacun à tour de rôle.")
    Groupe {
        PROTOCOLES.forEachIndexed { i, (numero, nom) ->
            if (i > 0) Filet()
            val choisi = v.reglages.protocole == numero
            val detail = if (numero == null && v.voiture.protocole != null) "dernier trouvé : ${v.voiture.protocole}" else ""
            Ligne(nom, detail = detail, onClick = { v.geste(GesteAutoradio.ChoisirProtocole(numero)) }) {
                Box(
                    Modifier.padding(start = 12.dp).size(20.dp).clip(CircleShape).background(if (choisi) Couleurs.ambre else Color.Transparent)
                        .border(2.dp, if (choisi) Couleurs.ambre else Couleurs.sourd, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun Mesures(v: Vue) {
    val mesures = v.reglages.mesures.sortedByDescending { it.rapide }
    Entete("Mesures", "Rapide : lue en continu (≈ 80 ms). Lente : une fois toutes les 10 s. Toucher une mesure pour changer.", "${mesures.size} trouvées")
    if (mesures.isEmpty()) {
        Groupe { Ligne("Aucune mesure trouvée pour l'instant", hauteur = 46.dp) }
    } else {
        val moitie = (mesures.size + 1) / 2
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (colonne in listOf(mesures.take(moitie), mesures.drop(moitie))) {
                Groupe(Modifier.weight(1f)) {
                    colonne.forEachIndexed { i, m ->
                        if (i > 0) Filet()
                        val lue = v.voiture.mesures[m.pid]?.valeur
                        val detail = if (lue == null) Textes.VIDE else "${Textes.nombre(lue, if (lue < 100 && lue % 1 != 0.0) 1 else 0)} ${m.unite}"
                        Ligne(m.nom, detail = detail, onClick = { v.geste(GesteAutoradio.MesureRapide(m.pid, !m.rapide)) }) {
                            Puce(if (m.rapide) "rapide" else "lente", if (m.rapide) Couleurs.cyan else null, Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        }
    }
    Boutons { Bouton("Relire toutes les mesures (nouveau scan)", Icone.Scan) { v.geste(GesteAutoradio.Rescanner) } }
}

@Composable
private fun Defauts(v: Vue) {
    val d = v.voiture.defauts
    Entete("Défauts", "Lus toutes les 60 s avec les mesures. Les mêmes que l'onglet Diagnostic ; ici, la lecture et l'effacement à la main.")
    fun liste(codes: List<String>) = if (codes.isEmpty()) "aucun" else codes.joinToString(" · ")
    Groupe {
        Ligne("Voyant moteur", when (d?.voyant) { null -> "non lu"; true -> "allumé"; false -> "éteint" }, couleurValeur = if (d?.voyant == true) Couleurs.rouge else Couleurs.pale, hauteur = 46.dp)
        Filet()
        Ligne("Codes enregistrés", if (d == null) "non lus" else liste(d.codes.map { it.code }.filter { it !in v.ignores }), hauteur = 46.dp)
        Filet()
        Ligne("Codes en attente", if (d == null) "non lus" else liste(d.enAttente.map { it.code }.filter { it !in v.ignores }), hauteur = 46.dp)
        Filet()
        Ligne("Ignorés", liste(v.reglages.ignores.map { it.code }), hauteur = 46.dp)
        Filet()
        Ligne("Dernière lecture", d?.let { Textes.ilYA(it.a, v.maintenant) } ?: "jamais", hauteur = 46.dp)
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Bouton("Lire maintenant", Icone.Relire) { v.geste(GesteAutoradio.RelireDefauts) }
        TuileEffacer(v, Modifier.height(CIBLE).weight(1f, fill = false))
    }
    val suite = when (val e = v.etat.effacement) {
        EtatEffacement.Repos -> Regles.blocageEffacement(v.voiture)?.let { "Effacement impossible : $it" to Couleurs.pale } ?: ("Effacer : contact mis, moteur arrêté." to Couleurs.pale)
        is EtatEffacement.EnCours -> "Effacement demandé à la voiture : ne coupez pas le contact." to Couleurs.ambre
        is EtatEffacement.Reussi -> e.message to Couleurs.vert
        is EtatEffacement.Rate -> e.message to Couleurs.rouge
    }
    Texte(suite.first, 15, suite.second, modifier = Modifier.padding(top = 10.dp), lignes = 2)
}

/** L'écran 11, redessiné (décision du 4 décembre) : plus d'adresse ni de jeton, la file vers Igor et rien d'autre. */
@Composable
private fun Envoi(v: Vue) {
    val f = v.voiture.file
    Entete("Envoi à Igor", "Les mesures partent au site d'Igor quand il répond. Ce qui ne doit pas se perdre (trajets, défauts, gestes du carnet) attend ici, même sans réseau.")
    val etat = Regles.etatIgor(f, v.lien)
    val k = when (etat.niveau) { Niveau.Ok -> Couleurs.vert; Niveau.Alerte -> Couleurs.rouge; else -> Couleurs.ambre }
    Groupe {
        Ligne("Igor", etat.texte, couleurValeur = k, hauteur = 50.dp)
        Filet()
        Ligne(
            "Carnet", v.reglages.refusCarnet?.let { "refusé : ${it.phrase}" } ?: v.carnet?.let { "reçu ${Textes.ilYA(it.a, v.maintenant)}" } ?: "pas encore reçu",
            couleurValeur = if (v.reglages.refusCarnet != null) Couleurs.ambre else Couleurs.pale, hauteur = 50.dp,
        )
        Filet()
        Ligne(
            "En attente", when (f.enAttente) { 0 -> "rien"; 1 -> "1 envoi"; else -> "${f.enAttente} envois" },
            detail = if (f.enAttente > 0) "partiront dès qu'Igor répond" else "", couleurValeur = if (f.enAttente > 0) Couleurs.ambre else Couleurs.pale, hauteur = 50.dp,
        )
        Filet()
        Ligne("Dernier envoi réussi", f.dernierEnvoi?.let { "${Textes.ilYA(it, v.maintenant)} · ${Textes.heure(it, v.zone)}" } ?: "jamais", hauteur = 50.dp)
        if (f.refuses > 0) {
            Filet()
            Ligne("Mis de côté", "${f.refuses}", detail = "refusés par Igor pour leur forme : gardés, pas renvoyés", hauteur = 50.dp)
        }
    }
    Boutons {
        Bouton("Envoyer maintenant", Icone.Envoyer, Couleurs.ambre, actif = v.lien != EtatLien.NonAppaire && f.enAttente > 0) { v.geste(GesteAutoradio.EnvoyerMaintenant) }
        if (v.lien == EtatLien.NonAppaire) Bouton("Appairer : Igor", onClick = { v.etat.ouvre(PageReglages.Igor) })
    }
    val note = when {
        v.lien == EtatLien.NonAppaire -> "L'autoradio n'est pas relié à Igor : la voiture est lue quand même, et ce qui doit partir attend."
        etat.niveau == Niveau.Alerte -> "Igor refuse pour l'instant : rien n'est perdu, la file attend et repartira quand le site sera réglé."
        v.lien == EtatLien.HorsLigne || f.horsLigne -> "Sans réseau, rien n'est perdu : les écrans lisent la voiture, et la file part au retour d'Igor."
        f.enAttente == 0 -> "Tout est envoyé."
        else -> ""
    }
    if (note.isNotEmpty()) Texte(note, 15, Couleurs.pale, modifier = Modifier.padding(top = 10.dp), lignes = 2)
}

@Composable
private fun ColumnScope.Interrupteurs(v: Vue, vararg lignes: Pair<Interrupteur, String>) {
    lignes.forEachIndexed { i, (inter, nom) ->
        if (i > 0) Filet()
        LigneInterrupteur(nom, v.allume(inter)) { v.geste(GesteAutoradio.Regler(inter, it)) }
    }
}

@Composable
private fun Quand(v: Vue) {
    Entete("Quand lire", "L'autoradio s'allume avec le contact : la lecture démarre seule.")
    Groupe {
        Interrupteurs(
            v, Interrupteur.DemarrerAvecAutoradio to "Démarrer avec l'autoradio", Interrupteur.MoteurAllumeSeulement to "Seulement moteur allumé (≥ 13,3 V)",
            Interrupteur.Trajets to "Les trajets (début à 300 tr/min, fin après 3 min)", Interrupteur.ProposerReprendre to "Proposer « Reprendre le trajet »",
        )
    }
}

@Composable
private fun Journal(v: Vue) {
    Entete("Journal", "Les dernières lignes de la lecture de la voiture, gardées sur l'autoradio.")
    Groupe(Modifier.padding(bottom = 4.dp)) {
        Column(Modifier.padding(vertical = 10.dp)) {
            if (v.reglages.journal.isEmpty()) Texte("Rien pour l'instant", 15, Couleurs.pale)
            for (ligne in v.reglages.journal.takeLast(200)) Texte(ligne, 14, Couleurs.pale, modifier = Modifier.padding(vertical = 2.dp))
        }
    }
}

@Composable
private fun Gps(v: Vue) {
    val p = v.voiture.position
    val r = v.reglages
    Entete("GPS", "D'où vient la position de l'autoradio. Une seule application peut donner la position à Android : celle-ci.")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val m = Modifier.weight(1f).height(84.dp)
        fun recue(s: SourceGps, sinon: String) = if (p?.source == s) "position reçue ${Textes.ilYA(p.a, v.maintenant)}" else sinon
        Tuile("Relais du téléphone", m, Icone.TelephonePosition, recue(SourceGps.Telephone, "en attente"), if (p?.source == SourceGps.Telephone) Couleurs.bleu else null)
        Tuile("GPS USB", m, Icone.Usb, recue(SourceGps.Usb, r.gpsUsb ?: "lecture éteinte"), if (p?.source == SourceGps.Usb) Couleurs.bleu else null)
        Tuile("GPS de l'autoradio", m, Icone.Satellite, recue(SourceGps.Autoradio, "s'il en a un"), if (p?.source == SourceGps.Autoradio) Couleurs.bleu else null)
    }
    Groupe(Modifier.padding(top = 10.dp)) {
        if (r.positionFictive) Ligne("Application de position fictive", "Igor ✓", couleurValeur = Couleurs.vert)
        else Ligne("Application de position fictive", "à choisir ›", couleurValeur = Couleurs.ambre, onClick = { v.geste(GesteAutoradio.Systeme(EcranSysteme.OptionsDeveloppeurs)) })
        Filet()
        Ligne("Rendre la main au GPS de l'autoradio après", "30 s sans position", hauteur = 46.dp)
        Filet()
        LigneInterrupteur("Lire un GPS branché en USB", v.allume(Interrupteur.GpsUsb), "vitesse automatique (4800…115200)") { v.geste(GesteAutoradio.Regler(Interrupteur.GpsUsb, it)) }
    }
    Boutons { Bouton("Options pour les développeurs", Icone.Developpeur) { v.geste(GesteAutoradio.Systeme(EcranSysteme.OptionsDeveloppeurs)) } }
    ReglageVoixGuidage(v)
}

@Composable
private fun Igor(v: Vue) {
    val r = v.reglages
    Entete("Igor", "Le lien avec le site d'Igor (appairage, connexion permanente).")
    Groupe {
        Ligne("Site", r.site ?: "non appairé", hauteur = 46.dp)
        Filet()
        Ligne("Cet appareil", listOfNotNull(r.appareil, r.role?.let { "rôle $it" }).joinToString(" · ").ifEmpty { Textes.VIDE }, hauteur = 46.dp)
        Filet()
        LigneInterrupteur("Connexion permanente", v.allume(Interrupteur.ConnexionPermanente)) { v.geste(GesteAutoradio.Regler(Interrupteur.ConnexionPermanente, it)) }
        Filet()
        val (mot, k) = when (v.lien) {
            EtatLien.EnDirect -> "● Igor connecté" to Couleurs.vert
            EtatLien.HorsLigne -> "● hors ligne" to Couleurs.ambre
            EtatLien.NonAppaire -> "● non appairé" to Couleurs.ambre
        }
        Ligne("État", mot, couleurValeur = k, hauteur = 46.dp)
        Filet()
        // Les deux lignes du micro, assez haut pour se voir sans défiler (le réglage à essayer sur place).
        Ligne("Micro de Parler à Igor", motMicro(r.micro.source.nom), detail = ChoixMicro.AIDE, onClick = { v.etat.ouvre(PageReglages.Micro) })
        Filet()
        Ligne("Méthode", motMicro(r.micro.methode.nom), detail = r.micro.methode.detail,
            onClick = { v.etat.ouvre(PageReglages.Micro) })
        Filet()
        // Touchée : essai → allumée → éteinte → essai.
        Ligne(work.igor.voiture.ecrans.parler.DetectionMusique.TITRE, r.musique.nom + " ›", detail = r.musique.detail,
            onClick = { v.geste(GesteAutoradio.ReglerMusique(r.musique.suivant())) })
        Filet()
        LigneInterrupteur("Notifications d'Igor", v.allume(Interrupteur.Notifications)) { v.geste(GesteAutoradio.Regler(Interrupteur.Notifications, it)) }
        Filet()
        LigneInterrupteur("Lire les messages à leur arrivée", v.allume(Interrupteur.LectureAutoMessages), "« Message de… je le lis ? » ; à la voix seulement") {
            v.geste(GesteAutoradio.Regler(Interrupteur.LectureAutoMessages, it))
        }
        Filet()
        // L'essai de pilotage de Deezer (lecture, pause, suivant, précédent, recherche), demandé par Igor.
        LigneInterrupteur("Piloter Deezer (à essayer)", v.allume(Interrupteur.PiloterDeezer), "Igor commande Deezer ; par l'accès aux notifications") {
            v.geste(GesteAutoradio.Regler(Interrupteur.PiloterDeezer, it))
        }
        Filet()
        Ligne("Accès aux notifications", "Android ›", detail = "pour voir la musique des autres applications", onClick = { v.geste(GesteAutoradio.Systeme(EcranSysteme.AccesNotifications)) })
        Filet()
        Ligne("Voix d'Igor", v.reglages.sensibilite.nom.lowercase() + " ›", onClick = { v.etat.ouvre(PageReglages.Voix) })
        Filet()
        Ligne("Tester le micro", "›", detail = "chaque source du micro, mesurée", onClick = { v.etat.ouvre(PageReglages.EssaiMicro) })
        Filet()
        Ligne("Igor sur la route", v.reglages.igor.niveau.nom.lowercase() + " ›", onClick = { v.etat.ouvre(PageReglages.IgorRoute) })
    }
    Boutons {
        Bouton("Verrou des réglages", Icone.Verrou) { v.geste(GesteAutoradio.Systeme(EcranSysteme.VerrouReglages)) }
        Bouton("Oublier cet appareil", Icone.Oublier, Couleurs.rouge) { v.geste(GesteAutoradio.OublierAppareil) }
    }
}

/** La valeur d'une ligne du micro : « automatique › », ou le choix tel quel (« Micro des appels (VC) › »). */
private fun motMicro(nom: String): String = (if (nom == "Automatique") "automatique" else nom) + " ›"

@Composable
private fun Demarrage(v: Vue) {
    Entete("Démarrage", "Les autoradios coupent parfois tout au contact : ces chemins relancent Igor sans qu'on le voie.")
    Groupe {
        Interrupteurs(
            v, Interrupteur.DemarrerSeul to "Démarrer seul (démarrage, mise à jour)", Interrupteur.FiletDeSecurite to "Filet de sécurité toutes les 15 min",
            Interrupteur.EcranAccueil to "Igor en écran d'accueil de l'autoradio",
        )
        Filet()
        LigneInterrupteur("Son au démarrage", v.allume(Interrupteur.SonDemarrage), "une courte montée ; jamais par-dessus la musique en cours") {
            v.geste(GesteAutoradio.Regler(Interrupteur.SonDemarrage, it))
        }
        Filet()
        if (v.reglages.batterieIgnoree) Ligne("Ignorer l'économie de batterie", "autorisé ✓", couleurValeur = Couleurs.vert)
        else Ligne("Ignorer l'économie de batterie", "à autoriser ›", couleurValeur = Couleurs.ambre, onClick = { v.geste(GesteAutoradio.Systeme(EcranSysteme.EconomieBatterie)) })
    }
    Groupe(Modifier.padding(top = 10.dp)) {
        Ligne("Tasker / MacroDroid : démarrer", "work.igor.action.DEMARRER", hauteur = 44.dp)
        Filet()
        Ligne("Tasker / MacroDroid : arrêter", "work.igor.action.ARRETER", hauteur = 44.dp)
    }
}

@Composable
private fun CetEcran(v: Vue) {
    Entete("Cet écran", "L'écran de l'autoradio : plein écran, sans les barres d'Android.")
    Groupe {
        LigneInterrupteur("Garder l'écran allumé", v.allume(Interrupteur.EcranAllume)) { v.geste(GesteAutoradio.Regler(Interrupteur.EcranAllume, it)) }
        Filet()
        Ligne("Plein écran", "toujours", hauteur = 46.dp)
        Filet()
        Ligne("Gabarits prévus", "1024 × 600 · 1280 × 720", hauteur = 46.dp)
        Filet()
        Ligne("Lanceurs du bas de Route", "›", onClick = { v.etat.ouvre(PageReglages.Lanceurs) })
        Filet()
        Ligne("Portails", "›", onClick = { v.etat.ouvre(PageReglages.Portails) })
    }
    Section("Le guidage", Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp))
    Groupe {
        val sans = v.allume(Interrupteur.SansCroquisCarrefours)
        Ligne("Croquis des carrefours", detail = "Ronds-points et sorties, au milieu de Route") {
            Segments(listOf("Oui", "Non"), if (sans) 1 else 0) { v.geste(GesteAutoradio.Regler(Interrupteur.SansCroquisCarrefours, it == 1)) }
        }
    }
}

@Composable
private fun APropos(v: Vue) {
    val r = v.reglages
    Entete("À propos", "Igor sur l'autoradio : les écrans lisent la mémoire de l'application et marchent sans réseau.")
    Groupe {
        Ligne("Version", r.version ?: Textes.VIDE, hauteur = 46.dp)
        Filet()
        Ligne("Voiture", r.vehicule.ifEmpty { Textes.VIDE }, hauteur = 46.dp)
        Filet()
        Ligne("Cet appareil", r.appareil ?: Textes.VIDE, hauteur = 46.dp)
        Filet()
        // Ce que l'appareil sait vraiment faire : il peut annoncer « Android 13 » sans l'être (croquis 183).
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val dessin = work.igor.theme.LocalPalierDessin.current
        Ligne("Android réel", androidx.compose.runtime.remember(dessin) { work.igor.commun.theme.ReglePalier.ligne(android.os.Build.VERSION.SDK_INT, dessin, work.igor.theme.CapaciteFlou.fenetres(ctx)) }, hauteur = 46.dp)
        Filet()
        Ligne("Pictogrammes", "Material Design Icons · Apache 2.0", hauteur = 46.dp)
        Filet()
        // Le crédit que la licence du modèle demande.
        Ligne("Modèle de la 407", "CC BY 4.0, szymonpasterczyk734", "« Peugeot 407 Sedan 2004-2011 » de szymonpasterczyk734, sur Sketchfab, matières modifiées")
    }
}
