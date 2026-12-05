package work.igor.telephone.coeur

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.launch
import work.igor.commun.coeur.ChampReglage
import work.igor.commun.coeur.ClientReglagesCoeur
import work.igor.commun.coeur.Enregistrement
import work.igor.commun.coeur.TypeReglage
import work.igor.telephone.IgorColors
import java.time.ZoneId

/*
 * Les réglages du cœur (contrat K2), version téléphone : les familles du site, dépliables ; chaque valeur s'écrit,
 * puis « Enregistrer » envoie tout d'un coup (après la confirmation, ou le verrou s'il est mis). Les secrets sont
 * écrits seulement : « réglée » ou « vide », Remplacer, Effacer ; l'écran de saisie interdit les captures.
 */

class ReglagesCoeurActions(
    val onRetour: () -> Unit = {},
    val onFamille: (String) -> Unit = {},
    val onChange: (String, String) -> Unit = { _, _ -> },
    val onAnnuler: () -> Unit = {},
    val onEnregistrer: () -> Unit = {},
    val onSecret: (String) -> Unit = {},
    val onTapeSecret: (String) -> Unit = {},
    val onFermeSecret: () -> Unit = {},
    val onEnvoieSecret: () -> Unit = {},
    val onEffaceSecret: (String) -> Unit = {},
    val onConfirmeEffaceSecret: () -> Unit = {},
    val onRedemarrer: () -> Unit = {},
    val onHistorique: (Boolean) -> Unit = {},
    val onRevenir: (Int) -> Unit = {},
    val onActualiser: () -> Unit = {},
)

@Composable
fun ReglagesCoeurVue(e: ReglagesCoeurEtat, a: ReglagesCoeurActions, zone: ZoneId) {
    Box(Modifier.fillMaxSize()) {
        PageCoeur {
            EnteteCoeur("Réglages du cœur", a.onRetour) {
                if (e.reglages?.historique?.isNotEmpty() == true) Text("Historique", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale),
                    modifier = Modifier.clickable(role = Role.Button) { a.onHistorique(true) }.padding(8.dp))
            }
            val r = e.reglages
            if (r?.redemarrageAttendu == true || e.redemarrer) Carte(bord = IgorColors.ambre) {
                Text("Un réglage changé ne prend effet qu'au redémarrage d'Igor.", style = txt.copy(fontSize = 14.sp))
                Bouton("Redémarrer Igor", a.onRedemarrer, Modifier.padding(top = 8.dp), actif = !e.occupe)
            }
            Dit(e.dit)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                when {
                    r == null && e.probleme != null -> Column(Modifier.padding(16.dp)) {
                        Text(e.probleme, style = txt.copy(color = IgorColors.ambre))
                        Bouton("Réessayer", a.onActualiser, Modifier.padding(top = 12.dp))
                    }
                    r == null -> Text("Lecture…", style = txt.copy(color = IgorColors.sourd), modifier = Modifier.padding(18.dp))
                    else -> {
                        r.familles().forEach { (famille, champs) ->
                            val ouverte = e.famille == famille
                            val modifies = champs.count { it.cle in e.brouillon }
                            Carte(onClick = { a.onFamille(famille) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(famille, style = txt.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
                                    if (modifies > 0) Text("$modifies modifié${if (modifies > 1) "s" else ""}  ", style = txt.copy(fontSize = 12.sp, color = IgorColors.ambre))
                                    Text(if (ouverte) "⌃" else "⌄", style = txt.copy(color = IgorColors.pale))
                                }
                            }
                            if (ouverte) Column(Modifier.padding(horizontal = 20.dp)) { champs.forEach { Editeur(it, e, a) } }
                        }
                        if (r.secrets.isNotEmpty()) {
                            Section("Clés")
                            r.secrets.forEach { (cle, reglee) ->
                                Carte {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(ReglagesCoeurEtat.SECRETS[cle] ?: cle, style = txt.copy(fontSize = 14.sp))
                                            Text(if (reglee) "réglée" else "vide", style = txt.copy(fontSize = 12.sp, color = if (reglee) vert else IgorColors.sourd))
                                        }
                                        Text(if (reglee) "Remplacer" else "Saisir", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale),
                                            modifier = Modifier.clickable(role = Role.Button) { a.onSecret(cle) }.padding(8.dp))
                                        if (reglee) Text("Effacer", style = txt.copy(fontSize = 13.sp, color = IgorColors.rouge),
                                            modifier = Modifier.clickable(role = Role.Button) { a.onEffaceSecret(cle) }.padding(8.dp))
                                    }
                                }
                            }
                            Text("Une clé ne se relit jamais, ni ici ni sur le site : on la remplace ou on l'efface.",
                                style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
            if (e.brouillon.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Bouton("Annuler", a.onAnnuler, Modifier.weight(1f))
                Bouton("Enregistrer", a.onEnregistrer, Modifier.weight(1f), SorteBouton.PRINCIPAL, actif = !e.occupe)
            }
        }
        e.secret?.let { cle ->
            Feuille(a.onFermeSecret) {
                TitreFeuille(ReglagesCoeurEtat.SECRETS[cle] ?: cle, "La nouvelle valeur part au site et ne se relit plus. " + GardeRegle.PHRASE)
                Spacer(Modifier.height(10.dp))
                Champ(e.secretTape, a.onTapeSecret, "Nouvelle valeur", masque = true)
                DeuxBoutons("Annuler", a.onFermeSecret, "Envoyer", a.onEnvoieSecret, droiteActif = e.secretTape.isNotBlank() && !e.occupe)
            }
        }
        e.secretEfface?.let { cle ->
            Feuille(a.onFermeSecret) {
                TitreFeuille("Effacer ${ReglagesCoeurEtat.SECRETS[cle] ?: cle} ?", "Igor ne pourra plus s'en servir tant qu'une autre n'est pas saisie.")
                DeuxBoutons("Garder", a.onFermeSecret, "Effacer", a.onConfirmeEffaceSecret, SorteBouton.DANGER, !e.occupe)
            }
        }
        if (e.historique) e.reglages?.historique?.let { h ->
            Feuille({ a.onHistorique(false) }) {
                TitreFeuille("Historique", "Les dix derniers états. Revenir à l'un d'eux ne touche pas aux clés.")
                h.forEachIndexed { i, p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Heures.long(p.a, zone), style = txt.copy(fontSize = 14.sp))
                            Text(listOfNotNull(p.par.ifBlank { null }, p.cles.joinToString(", ").ifBlank { null }).joinToString(" · "),
                                style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), maxLines = 2)
                        }
                        Text("Revenir", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.clickable(role = Role.Button) { a.onRevenir(i) }.padding(8.dp))
                    }
                }
                Bouton("Fermer", { a.onHistorique(false) }, Modifier.fillMaxWidth().padding(top = 10.dp))
            }
        }
    }
}

@Composable
private fun Editeur(c: ChampReglage, e: ReglagesCoeurEtat, a: ReglagesCoeurActions) {
    val t = e.texte(c.cle)
    val err = e.erreurs[c.cle]
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.titre, style = txt.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
            if (c.redemarrage) Text("au redémarrage", style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd))
        }
        if (c.aide.isNotBlank()) Text(c.aide, style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(bottom = 4.dp))
        when (c.type) {
            TypeReglage.INTERRUPTEUR -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pastille("Oui", t == "true") { a.onChange(c.cle, "true") }
                Pastille("Non", t == "false") { a.onChange(c.cle, "false") }
            }
            TypeReglage.CHOIX -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                c.choix.forEach { ch -> Pastille(ch, t == ch) { a.onChange(c.cle, ch) } }
            }
            TypeReglage.NOMBRE -> Champ(t, { a.onChange(c.cle, it) }, "", clavier = KeyboardType.Decimal, erreur = err != null)
            TypeReglage.HEURE -> Champ(t, { a.onChange(c.cle, it.take(5)) }, "07:30", clavier = KeyboardType.Number, erreur = err != null)
            TypeReglage.LONG -> Champ(t, { a.onChange(c.cle, it) }, "", lignes = 4, erreur = err != null)
            TypeReglage.LISTE -> Champ(t, { a.onChange(c.cle, it) }, "une valeur par ligne", lignes = 3, erreur = err != null)
            TypeReglage.TEXTE -> Champ(t, { a.onChange(c.cle, it.replace("\n", "")) }, "", erreur = err != null)
        }
        err?.let { Text(it, style = txt.copy(fontSize = 12.sp, color = IgorColors.ambre), modifier = Modifier.padding(top = 3.dp)) }
    }
}

/** Les réglages du cœur, écran vivant (appareil administrateur). */
@Composable
fun ReglagesCoeurPage(activity: FragmentActivity?, onRetour: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    var e by remember { mutableStateOf(ReglagesCoeurEtat()) }
    val gardien = rememberGardien()
    val refus: (String) -> Unit = { e = e.copy(dit = it) }

    fun lis() {
        scope.launch { appelCoeur(ctx) { ClientReglagesCoeur(it.porte()).lit() }.fold({ e = e.copy(reglages = it, probleme = null) }, { e = e.copy(probleme = it.enMots()) }) }
    }
    LaunchedEffect(Unit) { lis() }
    // Ni capture ni miniature des tâches tant qu'une clé se tape.
    if (e.secret != null && activity != null) DisposableEffect(Unit) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    BackHandler(enabled = e.secret != null || e.secretEfface != null || e.historique) { e = e.fermeSecret().copy(historique = false) }

    fun garde(question: String, action: () -> Unit) {
        if (activity == null) action() else gardien.protege(activity, question, refus, action = action)
    }

    fun applique(f: Enregistrement.Fait, dit: String) {
        val r = e.reglages ?: return
        e = e.copy(occupe = false, brouillon = emptyMap(), erreurs = emptyMap(), historique = false, dit = dit,
            reglages = r.copy(valeurs = f.valeurs, redemarrageAttendu = f.redemarrageAttendu))
        lis()
    }

    ReglagesCoeurVue(e, ReglagesCoeurActions(
        onRetour = onRetour,
        onFamille = { e = e.copy(famille = if (e.famille == it) null else it) },
        onChange = { k, v -> e = e.change(k, v) },
        onAnnuler = { e = e.annule().copy(dit = null) },
        onActualiser = { lis() },
        onEnregistrer = {
            val (pret, err) = e.envoi()
            when {
                err.isNotEmpty() -> e = e.copy(erreurs = err, dit = "Une valeur ne va pas : voyez en orange.")
                pret.isEmpty() -> e = e.annule().copy(dit = "Rien n'a changé.")
                else -> garde("Enregistrer ${pret.size} réglage${if (pret.size > 1) "s" else ""} ?") {
                    e = e.copy(occupe = true)
                    scope.launch {
                        appelCoeur(ctx) { ClientReglagesCoeur(it.porte()).enregistre(pret) }.fold({ r ->
                            when (r) {
                                is Enregistrement.Fait -> applique(r, "Enregistré.")
                                is Enregistrement.Refuse -> e = e.copy(occupe = false, erreurs = r.erreurs, dit = "Le site a refusé : rien n'a été écrit.")
                            }
                        }, { e = e.copy(occupe = false, dit = it.enMots()) })
                    }
                }
            }
        },
        onSecret = { e = e.saisitSecret(it) },
        onTapeSecret = { e = e.tapeSecret(it) },
        onFermeSecret = { e = e.fermeSecret() },
        onEnvoieSecret = {
            val (suite, envoi) = e.envoieSecret()
            e = suite
            if (envoi != null) garde("Envoyer la nouvelle valeur ?") {
                e = e.copy(occupe = true)
                scope.launch {
                    appelCoeur(ctx) { ClientReglagesCoeur(it.porte()).secret(envoi.cle, envoi.valeur) }
                        .fold({ e = e.copy(occupe = false, dit = "Clé enregistrée."); lis() }, { e = e.copy(occupe = false, dit = it.enMots()) })
                }
            }
        },
        onEffaceSecret = { e = e.fermeSecret().copy(secretEfface = it) },
        onConfirmeEffaceSecret = {
            val cle = e.secretEfface ?: return@ReglagesCoeurActions
            e = e.fermeSecret()
            garde("Effacer cette clé ?") {
                e = e.copy(occupe = true)
                scope.launch {
                    appelCoeur(ctx) { ClientReglagesCoeur(it.porte()).effaceSecret(cle) }
                        .fold({ e = e.copy(occupe = false, dit = "Clé effacée."); lis() }, { e = e.copy(occupe = false, dit = it.enMots()) })
                }
            }
        },
        onRedemarrer = {
            garde("Redémarrer Igor ? Il revient en une minute environ.") {
                e = e.copy(occupe = true)
                scope.launch {
                    appelCoeur(ctx) { ClientReglagesCoeur(it.porte()).redemarre() }
                        .fold({ e = e.copy(occupe = false, redemarrer = false, dit = "Igor redémarre.") }, { e = e.copy(occupe = false, dit = it.enMots()) })
                }
            }
        },
        onHistorique = { e = e.copy(historique = it) },
        onRevenir = { i ->
            garde("Revenir à cet état ?") {
                e = e.copy(occupe = true)
                scope.launch {
                    appelCoeur(ctx) { ClientReglagesCoeur(it.porte()).revient(i) }.fold({ applique(it, "État rétabli.") }, { e = e.copy(occupe = false, dit = it.enMots()) })
                }
            }
        },
    ), zone)
    GardienHote(gardien, activity, refus)
}
