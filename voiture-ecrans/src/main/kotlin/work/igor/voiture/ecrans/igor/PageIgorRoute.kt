package work.igor.voiture.ecrans.igor

import work.igor.theme.couleurVivante
import androidx.compose.runtime.remember
import work.igor.theme.placeDeChoix
import work.igor.theme.PlacesChoix
import work.igor.theme.MatiereGlissante
import work.igor.voiture.ecrans.relief
import work.igor.theme.creux
import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.Bascule
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Filet
import work.igor.voiture.ecrans.Groupe
import work.igor.voiture.ecrans.Section
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.igor.IgorRoute
import work.igor.voiture.igor.NiveauIgor
import work.igor.voiture.igor.ReglagesIgor
import work.igor.voiture.igor.Rendu
import work.igor.voiture.igor.SorteIgor

/**
 * Réglages → « Igor sur la route » (croquis 69, planche 4, avec le choix de l'utilisateur : voix haute ou écrit
 * seulement, par sorte). Le contenu du détail, à droite de la liste des réglages ; [onChange] rend les nouveaux
 * réglages, à garder ([ReglagesIgor.ecrit]) et à donner à [IgorRoute.reglages].
 */
@Composable
fun PageIgorRoute(r: ReglagesIgor, modifier: Modifier = Modifier, onChange: (ReglagesIgor) -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Texte("Igor sur la route", 22, lignes = 1)
            Texte("quand Igor prend la parole de lui-même", 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 12.dp, bottom = 2.dp))
        }
        Groupe {
            Row(Modifier.fillMaxWidth().height(CIBLE), verticalAlignment = Alignment.CenterVertically) {
                Texte("Niveau", 16, lignes = 1, modifier = Modifier.padding(end = 12.dp))
                Segments(NiveauIgor.entries.map { it.nom }, r.niveau.ordinal) { onChange(r.copy(niveau = NiveauIgor.entries[it])) }
                Texte(explication(r.niveau), 13, Couleurs.pale, lignes = 2, modifier = Modifier.padding(start = 12.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Section("Sorte de message", Modifier.weight(1f))
            Section("Rendu")
        }
        Groupe {
            for ((i, s) in SorteIgor.entries.withIndex()) {
                if (i > 0) Filet()
                Row(Modifier.fillMaxWidth().height(CIBLE), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Texte(s.nom, 16, lignes = 1)
                        Texte(if (s == SorteIgor.Alerte) "${s.detail} · passent toujours" else s.detail, 13, Couleurs.pale, lignes = 1)
                    }
                    Segments(Rendu.entries.map { it.nom }, r.rendu(s).ordinal) { onChange(r.avec(s, Rendu.entries[it])) }
                }
            }
        }
        Groupe {
            Row(Modifier.fillMaxWidth().height(CIBLE), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Texte("Station la moins chère", 16, lignes = 1)
                    Texte("le détour accepté", 13, Couleurs.pale, lignes = 1)
                }
                Segments(ReglagesIgor.DETOURS.map { if (it == 0) "Sur la route" else "$it min" }, ReglagesIgor.DETOURS.indexOf(r.detourStationMin).coerceAtLeast(0)) {
                    onChange(r.avecDetour(ReglagesIgor.DETOURS[it]))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Interrupteur("Silence de nuit", "23:00 – 6:00 · les alertes passent", r.nuit, Modifier.weight(1f)) { onChange(r.copy(nuit = !r.nuit)) }
            Interrupteur("Sous-titres de la voix", "dans le bandeau", r.sousTitres, Modifier.weight(1f)) { onChange(r.copy(sousTitres = !r.sousTitres)) }
        }
    }
}

private fun explication(n: NiveauIgor): String = when (n) {
    NiveauIgor.Discret -> "Les alertes et le bilan d'arrivée seulement."
    NiveauIgor.Normal -> "Un message toutes les 5 min au plus ; les alertes passent toujours."
    NiveauIgor.Bavard -> "Un message par minute au plus, et « tout est prêt » au démarrage."
}

/** Un choix en segments : chaque segment est une cible de toute la hauteur de la ligne ; le choisi est éclairé. */
@Composable
internal fun Segments(noms: List<String>, choisi: Int, onChoix: (Int) -> Unit) {
    // Croquis 175 : la gorge du sélecteur est un creux (46 de haut, au milieu de la cible), le choix une pastille en relief.
    Box(Modifier.height(CIBLE), contentAlignment = Alignment.Center) {
      Box(Modifier.matchParentSize().padding(vertical = 7.dp).creux(11.dp))
      val places = remember { PlacesChoix() }
      Box(Modifier.fillMaxHeight().padding(horizontal = 3.dp)) {
       Box(Modifier.matchParentSize().padding(vertical = 10.dp)) { MatiereGlissante(places, choisi, noms.size, Modifier.relief(9.dp)) }
       Row(Modifier.fillMaxHeight()) {
        for ((i, n) in noms.withIndex()) {
            val on = i == choisi
            Box(Modifier.placeDeChoix(places, i).fillMaxHeight().cible(n) { onChoix(i) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.fillMaxHeight().padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Texte(n, 14, couleurVivante(if (on) Couleurs.texte else Couleurs.pale), if (on) FontWeight.Medium else FontWeight.Normal, lignes = 1) }
            }
        }
       }
      }
    }
}

@Composable
private fun Interrupteur(nom: String, detail: String, allume: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.relief(16.dp).height(CIBLE).cible(nom, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Texte(nom, 16, lignes = 1)
            Texte(detail, 13, Couleurs.pale, lignes = 1)
        }
        Bascule(allume)
    }
}
