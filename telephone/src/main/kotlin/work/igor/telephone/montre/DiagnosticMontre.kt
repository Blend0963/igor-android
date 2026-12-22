package work.igor.telephone.montre

import work.igor.theme.defileSansCouper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.montre.EtapeSynchro
import work.igor.commun.montre.TexteDiagnostic
import work.igor.connect.contrat.Diagnostic
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.Section
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt

/**
 * « Diagnostic de la montre » (depuis les réglages de la montre), en lecture seule : ce que la montre annonce d'elle-
 * même à Igor Connect (protocole, capacités, répertoire, messages FIT inconnus, données satellites demandées), et
 * « Copier » le texte à coller après le premier essai sur la vraie montre. Rien de personnel n'y est.
 */
@Composable
fun DiagnosticMontreVue(
    d: Diagnostic?, e: EtatMontre, onCopier: (String) -> Unit, onRetour: () -> Unit,
    maintenant: Long = System.currentTimeMillis(), economie: Boolean = false, onExempter: () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth()) {
        TitrePage("Diagnostic de la montre", onRetour)
        Column(Modifier.fillMaxWidth().defileSansCouper().padding(bottom = 24.dp)) {
            EtapeSynchroVue(e.etape(maintenant), e, economie, onExempter)
            if (d == null) {
                Tuile(null, Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()) {
                    Text("Rien encore : le diagnostic arrive après la première synchronisation de la montre avec Igor Connect.",
                        style = txt.copy(fontSize = 15.sp))
                }
                return@Column
            }
            val b = TexteDiagnostic.borne(d)
            Text("Ce que la montre annonce d'elle-même. Après votre premier essai, touchez « Copier » et collez le texte dans la discussion : il ne contient rien de personnel.",
                style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
            Bouton("Copier", { onCopier(TexteDiagnostic.texte(d, e.micrologiciel)) },
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)

            Section("La montre")
            Tuile(null, Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()) {
                LigneDiag("Montre", e.nom?.let(TexteDiagnostic::propre) ?: "inconnue")
                LigneDiag("Protocole", b.protocole?.let { "V$it" } ?: "inconnu")
                LigneDiag("Micrologiciel", e.micrologiciel?.let(TexteDiagnostic::propre) ?: "inconnu")
            }

            Section("Capacités annoncées (${b.capacites.size})")
            TexteDiag(b.capacites.joinToString(", ").ifEmpty { "aucune" })

            Section("Fichiers de la montre (${b.fichiers.size})")
            if (b.fichiers.isEmpty()) TexteDiag("aucun")
            b.fichiers.forEach { TexteDiag(TexteDiagnostic.fichier(it), Modifier.padding(horizontal = 18.dp, vertical = 1.dp)) }

            Section("Messages FIT inconnus")
            TexteDiag(b.inconnus.joinToString(", ").ifEmpty { "aucun" })

            Section("Données satellites demandées")
            TexteDiag(b.agps.joinToString("\n").ifEmpty { "aucune" })
        }
    }
}

/** Croquis 145 : l'étape où attendent les données, de la montre au site, et ce qu'on peut y faire. */
@Composable
private fun EtapeSynchroVue(etape: EtapeSynchro, e: EtatMontre, economie: Boolean, onExempter: () -> Unit) {
    Section("Synchronisation")
    val bien = etape == EtapeSynchro.A_JOUR || etape == EtapeSynchro.ENVOI_EN_COURS
    Tuile(null, Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()) {
        Text(etape.titre, style = txt.copy(fontSize = 17.sp, color = if (bien) IgorColors.vert else IgorColors.ambre))
        Text(etape.conseil, style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 4.dp))
        val etapes = listOf(
            "Montre → Connect" to (etape != EtapeSynchro.MONTRE_ABSENTE && etape != EtapeSynchro.CONNECT_SANS_SYNCHRO && etape != EtapeSynchro.IGOR_NON_LIE),
            "Connect → Igor" to (etape == EtapeSynchro.A_JOUR || etape == EtapeSynchro.ENVOI_EN_COURS || etape == EtapeSynchro.ENVOI_AU_SITE_EN_ECHEC),
            "Igor → site" to (etape == EtapeSynchro.A_JOUR),
        )
        // Igor non relié : il ne peut rien savoir de ce que Connect a reçu de la montre.
        val inconnu = etape == EtapeSynchro.IGOR_NON_LIE || etape == EtapeSynchro.MONTRE_ABSENTE
        for ((nom, ok) in etapes) LigneDiag(nom, if (ok) "bon" else if (inconnu) "inconnu" else "en attente")
        e.fichiersConnect?.let { LigneDiag("Fichiers chez Connect", "$it") }
        LigneDiag("À envoyer au site", "${e.file.enAttente}")
    }
    if (economie) Bouton("Exempter Igor de l'économie de batterie", onExempter,
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
}

@Composable
private fun LigneDiag(nom: String, valeur: String) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(nom, style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
        Text(valeur, style = txt.copy(fontSize = 14.sp))
    }
}

@Composable
private fun TexteDiag(t: String, modifier: Modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp)) {
    Text(t, style = txt.copy(fontSize = 14.sp), modifier = modifier)
}
