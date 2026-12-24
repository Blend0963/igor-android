package work.igor.telephone.coeur

import work.igor.theme.ListeSansCouper
import work.igor.theme.defileSansCouper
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.coeur.Categories
import work.igor.commun.coeur.ClientMemoire
import work.igor.commun.coeur.Effacement
import work.igor.commun.coeur.Fait
import work.igor.commun.coeur.Portes
import work.igor.commun.coeur.RaisonOubli
import work.igor.telephone.IgorColors
import java.time.ZoneId

/* La mémoire, version téléphone (croquis 71, écrans 16 à 21). */

class MemoireActions(
    val onRetour: () -> Unit = {},
    val onRecherche: (String) -> Unit = {},
    val onCategorie: (String?) -> Unit = {},
    val onOuvre: (String?) -> Unit = {},
    val onFeuille: (FeuilleMemoire?) -> Unit = {},
    val onAjouter: () -> Unit = {},
    val onCorriger: (String) -> Unit = {},
    val onEffacer: (String) -> Unit = {},
    val onEnregistrer: () -> Unit = {},
    val onConfirmerEffacer: () -> Unit = {},
    val onToutEffacer: () -> Unit = {},
    val onEtape2: () -> Unit = {},
    val onConfirmerTout: () -> Unit = {},
    val onRendre: (String) -> Unit = {},
    val onExporter: () -> Unit = {},
    val onActualiser: () -> Unit = {},
    /** « C'est vrai » (croquis 205) : le fait confirmé quitte la grande carte ; gardé sur ce téléphone. */
    val onVrai: (String) -> Unit = {},
)

@Composable
fun MemoireVueEcran(e: MemoireEtat, a: MemoireActions, maintenant: Long, zone: ZoneId, vus: Set<String> = emptySet(), onglets: @Composable () -> Unit = {}) {
    // Le téléphone (croquis 205) : la page du socle, le fait ouvert en entier par-dessus, les mêmes feuilles.
    if (work.igor.telephone.page205.dansLeSocle) {
        work.igor.telephone.page205.PageMemoire(e, vus, a.onVrai, a, maintenant, zone)
        e.ouvert?.let(e::fait)?.let { f -> work.igor.telephone.page205.ParDessus(plein = true) { work.igor.telephone.page205.EcranEntier { FaitOuvert(f, a, zone) } } }
        e.feuille?.let { FeuilleDeMemoire(it, e, a, zone) }
        return
    }
    Box(Modifier.fillMaxSize()) {
        val ouvert = e.ouvert?.let(e::fait)
        if (ouvert != null) FaitOuvert(ouvert, a, zone) else PageCoeur {
            EnteteCoeur("Mémoire", a.onRetour) {
                if (e.vue?.faits?.isNotEmpty() == true) Text("Exporter", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale),
                    modifier = Modifier.clickable(role = Role.Button, onClick = a.onExporter).padding(8.dp))
            }
            onglets()
            val vue = e.vue
            when {
                vue == null && e.probleme != null -> Column(Modifier.padding(16.dp).weight(1f)) {
                    Text(e.probleme, style = txt.copy(color = IgorColors.ambre))
                    Bouton("Réessayer", a.onActualiser, Modifier.padding(top = 12.dp))
                }
                vue == null -> Text("Lecture…", style = txt.copy(color = IgorColors.sourd), modifier = Modifier.padding(18.dp).weight(1f))
                vue.faits.isEmpty() -> Column(Modifier.weight(1f)) {
                    Dit(e.dit)
                    Vide("Igor ne sait encore rien de vous",
                        "Il retient ce que vous lui demandez : « retiens que je préfère 19 °C la nuit », à la voix, au téléphone, dans la voiture ou dans un fil.")
                    LiensBas(e, a)
                }
                else -> {
                    Champ(e.recherche, a.onRecherche, "Chercher…", Modifier.padding(horizontal = 16.dp).padding(top = 10.dp))
                    val n = e.comptes()
                    Pastilles(listOf("Tous ${vue.faits.size}" to (e.categorie == null)) + Categories.TOUTES.filter { (n[it] ?: 0) > 0 }.map { "${Categories.nom(it)} ${n[it]}" to (e.categorie == it) }) { i ->
                        a.onCategorie(if (i == 0) null else Categories.TOUTES.filter { (n[it] ?: 0) > 0 }[i - 1])
                    }
                    Dit(e.dit)
                    ListeSansCouper(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        e.groupes().forEach { (c, l) ->
                            item(key = "c-$c") { Section("${Categories.nom(c)} · ${l.size}") }
                            items(l, key = { it.id }) { f -> LigneFait(f, maintenant, zone) { a.onOuvre(f.id) } }
                        }
                        item { LiensBas(e, a) }
                    }
                }
            }
            BoutonPouce("Ajouter un fait", a.onAjouter)
        }
        e.feuille?.let { FeuilleDeMemoire(it, e, a, zone) }
    }
}

@Composable
private fun LiensBas(e: MemoireEtat, a: MemoireActions) {
    val vue = e.vue ?: return
    Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
        if (vue.filsSeuls > 0) Text("${vue.filsSeuls} souvenir${if (vue.filsSeuls > 1) "s" else ""} dans des fils seuls : visibles depuis leur fil.", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
        if (vue.oublies.isNotEmpty()) Text("${vue.oublies.size} fait${if (vue.oublies.size > 1) "s" else ""} oublié${if (vue.oublies.size > 1) "s" else ""} ces 30 jours · voir",
            style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.clickable(role = Role.Button) { a.onFeuille(FeuilleMemoire.Oublies) }.padding(vertical = 8.dp))
        if (vue.faits.isNotEmpty()) Text("Tout effacer…", style = txt.copy(fontSize = 13.sp, color = IgorColors.rouge),
            modifier = Modifier.clickable(role = Role.Button, onClick = a.onToutEffacer).padding(vertical = 8.dp))
    }
}

@Composable
private fun LigneFait(f: Fait, maintenant: Long, zone: ZoneId, onClick: () -> Unit) {
    Carte(onClick) {
        Text(f.texte, style = txt.copy(fontSize = 14.sp, lineHeight = 19.sp))
        val o = f.origine
        Text(listOfNotNull(o?.let { Portes.nom(it.porte) } ?: "à la main", Heures.court(o?.a ?: f.cree, maintenant, zone).takeIf { it.isNotEmpty() }).joinToString(" · "),
            style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun FaitOuvert(f: Fait, a: MemoireActions, zone: ZoneId) {
    PageCoeur {
        BarreRetour("Un fait", { a.onOuvre(null) })
        Column(Modifier.weight(1f).defileSansCouper().padding(horizontal = 18.dp, vertical = 12.dp)) {
            Pastille(Categories.nom(f.categorie), false, IgorColors.pale)
            Text(f.texte, style = txt.copy(fontSize = 21.sp, lineHeight = 28.sp), modifier = Modifier.padding(top = 10.dp))
            Etiquette("D'où il vient")
            val o = f.origine
            if (o == null) Ligne("Porte", "à la main, ou d'avant l'origine gardée")
            else {
                Ligne("Porte", Portes.nom(o.porte))
                o.filId?.let { Ligne("Fil", "un fil (ouvrir depuis Fils)") }
                if (o.a > 0) Ligne("Quand", Heures.long(o.a, zone))
                o.phrase?.let { Text("« $it »", style = txt.copy(fontSize = 14.sp, fontStyle = FontStyle.Italic, color = IgorColors.pale), modifier = Modifier.padding(top = 10.dp)) }
            }
            Etiquette("Depuis")
            if (f.cree > 0) Ligne("Appris", Heures.long(f.cree, zone))
            f.vu?.let { Ligne("Utilisé", Heures.long(it, zone)) }
            Ligne("Confiance", "${(f.confiance * 100).toInt().coerceIn(0, 100)} %")
        }
        Row(Modifier.padding(16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Bouton("Corriger", { a.onCorriger(f.id) }, Modifier.weight(1f), SorteBouton.PRINCIPAL)
            Bouton("Effacer", { a.onEffacer(f.id) }, Modifier.weight(1f), SorteBouton.DANGER)
        }
    }
}

@Composable
internal fun Ligne(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.width(96.dp))
        Text(v, style = txt.copy(fontSize = 13.sp))
    }
}

@Composable
private fun ChoixCategorie(choisie: String, onChoix: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Categories.TOUTES.chunked(2).forEach { paire ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                paire.forEach { c -> Bouton(Categories.nom(c), { onChoix(c) }, Modifier.weight(1f), if (c == choisie) SorteBouton.PRINCIPAL else SorteBouton.NORMAL) }
            }
        }
    }
}

@Composable
private fun FeuilleDeMemoire(f: FeuilleMemoire, e: MemoireEtat, a: MemoireActions, zone: ZoneId) {
    val ferme = { a.onFeuille(null) }
    Feuille(ferme) {
        when (f) {
            is FeuilleMemoire.Ajouter -> {
                TitreFeuille("Ajouter un fait", "Igor s'en servira partout : à la voix, au téléphone, dans la voiture.")
                Spacer(Modifier.height(10.dp))
                Champ(f.texte, { a.onFeuille(f.copy(texte = it.take(ClientMemoire.TEXTE_MAX))) }, "Vous préférez…", lignes = 3)
                Etiquette("Catégorie")
                ChoixCategorie(f.categorie) { a.onFeuille(f.copy(categorie = it)) }
                DeuxBoutons("Annuler", ferme, "Ajouter", a.onEnregistrer, droiteActif = f.texte.isNotBlank() && !e.occupe)
            }
            is FeuilleMemoire.Corriger -> {
                TitreFeuille("Corriger le fait", "L'origine reste ; le fait sera marqué « corrigé par vous ».")
                Spacer(Modifier.height(10.dp))
                Champ(f.texte, { a.onFeuille(f.copy(texte = it.take(ClientMemoire.TEXTE_MAX))) }, "Le fait", lignes = 3)
                Etiquette("Catégorie")
                ChoixCategorie(f.categorie) { a.onFeuille(f.copy(categorie = it)) }
                DeuxBoutons("Annuler", ferme, "Enregistrer", a.onEnregistrer, droiteActif = f.texte.isNotBlank() && !e.occupe)
            }
            is FeuilleMemoire.Effacer -> {
                TitreFeuille("Effacer ce fait ?", "Igor ne s'en servira plus, nulle part.")
                Spacer(Modifier.height(10.dp))
                Case("Effacer aussi le message d'origine", f.message, e.fait(f.id)?.origine?.let { "dans « ${Portes.nom(it.porte)} »" }) { a.onFeuille(f.copy(message = !f.message)) }
                DeuxBoutons("Garder", ferme, "Effacer", a.onConfirmerEffacer, SorteBouton.DANGER, !e.occupe)
            }
            is FeuilleMemoire.ToutEffacer -> if (f.jeton == null) {
                Text("ÉTAPE 1 SUR 2", style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd))
                TitreFeuille("Tout effacer ?", "Les ${f.nombre} faits partent. Vos fils, les mémoires des fils seuls et les rappels restent. Exportez d'abord si vous voulez les garder.")
                Text("Exporter d'abord", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.clickable(role = Role.Button, onClick = a.onExporter).padding(vertical = 10.dp))
                DeuxBoutons("Annuler", ferme, "Continuer", a.onEtape2, SorteBouton.DANGER, !e.occupe)
            } else {
                Text("ÉTAPE 2 SUR 2", style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd))
                TitreFeuille("Tout effacer : dernière confirmation", "Les ${f.nombre} faits partent. Tapez ${ClientMemoire.MOT}.")
                Spacer(Modifier.height(10.dp))
                Champ(f.mot, { a.onFeuille(f.copy(mot = it.take(20))) }, ClientMemoire.MOT)
                DeuxBoutons("Annuler", ferme, "Tout effacer", a.onConfirmerTout, SorteBouton.DANGER, f.pret && !e.occupe)
            }
            FeuilleMemoire.Oublies -> {
                TitreFeuille("Oubliés ces 30 jours", "Un fait oublié peut revenir.")
                Spacer(Modifier.height(6.dp))
                e.vue?.oublies?.forEach { o ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(o.texte, style = txt.copy(fontSize = 14.sp))
                            Text((if (o.raison == RaisonOubli.VOUS) "effacé par vous" else "nettoyage") + " · " + Heures.long(o.oublieA, zone),
                                style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd))
                        }
                        Text("Rendre", style = txt.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                            modifier = Modifier.clickable(role = Role.Button) { a.onRendre(o.id) }.padding(start = 10.dp, top = 4.dp))
                    }
                }
            }
        }
    }
}

/** La mémoire, écran vivant (propriétaire seulement : un autre appareil lit « Réservé au propriétaire d'Igor. »). */
@Composable
fun MemoirePage(onRetour: () -> Unit, onExporter: (String) -> Unit, onglets: @Composable () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var e by remember { mutableStateOf(MemoireEtat()) }
    var effacement by remember { mutableStateOf<Effacement?>(null) }
    val zone = remember { ZoneId.systemDefault() }
    // Effacer est un geste sensible : la feuille vient de demander la confirmation ; si un verrou est mis, il est redemandé.
    val activity = remember(ctx) { ctx.activiteFragment() }
    val gardien = rememberGardien()
    val refus: (String) -> Unit = { e = e.copy(dit = it) }
    fun garde(question: String, action: () -> Unit) {
        if (activity == null) refus(GardeRegle.SANS_ECRAN) else gardien.protege(activity, question, refus, dejaConfirme = true, action = action)
    }

    fun relis() {
        scope.launch { appelCoeur(ctx) { ClientMemoire(it.porte()).vue() }.fold({ e = e.copy(vue = it, probleme = null) }, { e = e.copy(probleme = it.enMots()) }) }
    }
    fun geste(fait: String, bloc: suspend (ClientMemoire) -> Unit, apres: (MemoireEtat) -> MemoireEtat) {
        e = e.copy(occupe = true)
        scope.launch {
            appelCoeur(ctx) { bloc(ClientMemoire(it.porte())) }.fold({ e = apres(e.copy(occupe = false, dit = fait)) }, { e = e.copy(occupe = false, dit = it.enMots()) })
        }
    }
    LaunchedEffect(Unit) { relis() }
    // Les faits confirmés : leurs identifiants seulement, cent au plus.
    val prefs = remember { ctx.applicationContext.getSharedPreferences("igor-memoire", android.content.Context.MODE_PRIVATE) }
    var vus by remember { mutableStateOf(prefs.getString("vrais", "").orEmpty().split('\n').filter { it.isNotBlank() }) }
    BackHandler(enabled = e.feuille != null || e.ouvert != null) { e = if (e.feuille != null) e.copy(feuille = null) else e.copy(ouvert = null) }

    MemoireVueEcran(e, MemoireActions(
        onRetour = onRetour,
        onRecherche = { e = e.copy(recherche = it.take(200)) },
        onCategorie = { e = e.copy(categorie = it) },
        onOuvre = { e = e.copy(ouvert = it) },
        onFeuille = { e = e.copy(feuille = it) },
        onAjouter = { e = e.ajouter() },
        onCorriger = { e = e.corriger(it) },
        onEffacer = { e = e.effacer(it) },
        onActualiser = { relis() },
        onVrai = { id -> vus = (vus + id).takeLast(100); prefs.edit().putString("vrais", vus.joinToString("\n")).apply() },
        onEnregistrer = {
            when (val f = e.feuille) {
                is FeuilleMemoire.Ajouter -> geste("Fait ajouté.", { it.ajoute(f.texte, f.categorie) }) { s -> relis(); s.copy(feuille = null) }
                is FeuilleMemoire.Corriger -> {
                    var nouvel = f.id
                    geste("Fait corrigé.", { nouvel = it.modifie(f.id, f.texte, f.categorie) }) { s -> s.corrige(f.id, nouvel, f.texte, f.categorie) }
                }
                else -> {}
            }
        },
        onConfirmerEffacer = {
            val f = e.feuille as? FeuilleMemoire.Effacer ?: return@MemoireActions
            garde("Effacer ce fait ?") { geste("Fait effacé.", { it.efface(f.id, f.message) }) { s -> s.sans(f.id) } }
        },
        onToutEffacer = { e = e.toutEffacer(e.vue?.faits?.size ?: 0) },
        onEtape2 = {
            e = e.copy(occupe = true)
            scope.launch {
                appelCoeur(ctx) { ClientMemoire(it.porte()).prepareEffacement() }.fold({
                    effacement = it
                    // Le jeton reste ici ; l'état ne garde qu'une marque (l'étape 2).
                    e = e.copy(occupe = false, feuille = FeuilleMemoire.ToutEffacer(it.nombre, "etape2", ""))
                }, { e = e.copy(occupe = false, dit = it.enMots(), feuille = null) })
            }
        },
        onConfirmerTout = {
            val f = e.feuille as? FeuilleMemoire.ToutEffacer ?: return@MemoireActions
            val ef = effacement ?: return@MemoireActions
            garde("Tout effacer ?") { geste("Mémoire effacée.", { c -> c.confirmeEffacement(ef, f.mot) }) { s -> effacement = null; relis(); s.copy(feuille = null) } }
        },
        onRendre = { id -> geste("Le fait est revenu.", { it.rend(id) }) { s -> relis(); s.copy(feuille = null) } },
        onExporter = {
            scope.launch { appelCoeur(ctx) { ClientMemoire(it.porte()).exporte() }.fold({ onExporter(ExportMemoire.borne(it)) }, { e = e.copy(dit = it.enMots()) }) }
        },
    ), System.currentTimeMillis(), zone, vus.toSet(), onglets)
    GardienHote(gardien, activity, refus)
}
