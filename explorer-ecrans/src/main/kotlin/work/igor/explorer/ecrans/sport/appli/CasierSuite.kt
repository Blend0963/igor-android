package work.igor.explorer.ecrans.sport.appli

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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.EquipementSeance
import work.igor.commun.montre.Materiel
import work.igor.commun.montre.SeanceResume
import work.igor.commun.montre.SetMateriel
import work.igor.commun.montre.SourceEquipement
import work.igor.explorer.ecrans.ui.Barlow
import work.igor.explorer.ecrans.ui.ContexteExplorer
import kotlin.math.roundToInt

/*
 * Le casier, partie 2 (conception `architecture/2026-12-20-sport-dans-igor-sport.md`, demandes du 20 décembre) :
 * la fiche d'un objet (retirer, remettre, effacer pour de bon), les sets, l'équipement d'une séance et « Je prends ce
 * set » de Sorties. Le cœur fait les comptes ; ici, seulement les gestes.
 */

internal val SPORTS_SET = listOf(Categorie.Course, Categorie.Randonnee, Categorie.Velo, Categorie.Marche, Categorie.Natation, Categorie.Autre)

/** Un champ de saisie du casier (texte ou nombre). */
@Composable
internal fun ChampCasier(v: String, modifier: Modifier, nombre: Boolean = false, indice: String = "", onV: (String) -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Box(modifier.clip(forme).background(TeintesAppli.panneau).border(1.5.dp, if (v.isNotEmpty()) TeintesAppli.orange else TeintesAppli.trait, forme)
        .padding(horizontal = 14.dp, vertical = 12.dp)) {
        if (v.isEmpty() && indice.isNotEmpty()) TexteCourant(indice, TeintesAppli.sourd, 16.sp, lignes = 1)
        BasicTextField(v, onV, Modifier.fillMaxWidth(), singleLine = true, cursorBrush = SolidColor(TeintesAppli.orange),
            textStyle = TextStyle(fontFamily = Barlow, fontSize = 18.sp, color = TeintesAppli.texte),
            keyboardOptions = KeyboardOptions(keyboardType = if (nombre) KeyboardType.Decimal else KeyboardType.Text, imeAction = ImeAction.Next))
    }
}

/** Un nombre saisi (virgule ou point) ; vide ou faux : null. */
internal fun nombreSaisi(t: String): Double? = t.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

/** Deux appuis pour un geste qui ne se défait pas : le premier arme, le second fait. */
@Composable
private fun BoutonArme(t: String, arme: String, modifier: Modifier = Modifier, onFait: () -> Unit) {
    var a by remember { mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(14.dp)).border(1.5.dp, if (a) TeintesAppli.rose else TeintesAppli.trait, RoundedCornerShape(14.dp))
        .background(if (a) TeintesAppli.rose.copy(alpha = 0.16f) else Color.Transparent)
        .clickable(role = Role.Button) { if (!a) a = true else { a = false; onFait() } }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        TexteSport((if (a) arme else t).uppercase(), if (a) TeintesAppli.rose else TeintesAppli.pale, 15.sp)
    }
}

/** La fiche d'un objet : ses chiffres, d'où ils viennent, et le retirer (avec confirmation) ou l'effacer pour de bon. */
@Composable
internal fun FicheObjet(appli: EtatAppliSport, moteur: MoteurAppliSport, ctx: ContexteExplorer, id: String, onFerme: () -> Unit) {
    val casier by appli.casier.collectAsState()
    val sets by appli.sets.collectAsState()
    val portee = rememberCoroutineScope()
    var avis by remember { mutableStateOf<String?>(null) }
    val o = casier?.firstOrNull { it.id == id } ?: run { LaunchedEffect(id) { onFerme() }; return }
    val col = Modifier.padding(horizontal = 20.dp)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TitrePage(o.nom) { TexteSport("✕", TeintesAppli.pale, 24.sp, Modifier.clickable(role = Role.Button, onClick = onFerme).padding(6.dp)) }
        LogoMarque(ctx, o.marque, col.padding(bottom = 8.dp).size(width = 160.dp, height = 48.dp))
        TexteCourant(listOfNotNull(o.marque, o.place.nom, o.sport.nom, if (o.retire) "retiré" else null).joinToString(" · "), TeintesAppli.pale, 14.sp, col)
        Row(col.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TuileChiffre("Km", "${o.km.roundToInt()}", Modifier.weight(1f))
            TuileChiffre("Séances", "${o.seances}", Modifier.weight(1f))
            TuileChiffre("Heures", "${o.heures.roundToInt()}", Modifier.weight(1f), TeintesAppli.or)
        }
        val avant = listOfNotNull(o.departKm?.let { "${it.roundToInt()} km" }, o.departSeances?.let { "$it séances" }, o.departHeures?.let { "${it.roundToInt()} h" })
        if (avant.isNotEmpty()) TexteCourant("Dont, avant Igor : ${avant.joinToString(", ")}.", TeintesAppli.pale, 13.sp, col.padding(top = 8.dp))
        o.usurePct?.let { u -> BarreSport((u / 100).toFloat(), col.padding(top = 10.dp)); TexteCourant("Usure : ${u.roundToInt()} %", TeintesAppli.pale, 13.sp, col) }
        val dans = sets.filter { id in it.objets }.map { it.nom }
        if (dans.isNotEmpty()) TexteCourant("Dans : ${dans.joinToString(", ")}", TeintesAppli.texte, 14.sp, col.padding(top = 10.dp))
        avis?.let { TexteCourant(it, TeintesAppli.rose, 14.sp, col.padding(top = 10.dp)) }
        Column(col.padding(top = 18.dp, bottom = 20.dp)) {
            if (!o.retire) BoutonArme("Retirer du casier", "Le retirer ? (il reste dans l'historique)", Modifier.fillMaxWidth()) {
                portee.launch { avis = moteur.retire(id); if (avis == null) onFerme() }
            } else {
                BoutonSport("Le remettre dans le casier", Modifier.fillMaxWidth(), principal = true) { portee.launch { avis = moteur.remet(id) } }
                BoutonArme("Effacer pour de bon", "Effacer pour de bon ? (ses comptes partent avec lui)", Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    portee.launch { avis = moteur.effaceObjet(id); if (avis == null) onFerme() }
                }
            }
        }
    }
}

/** Les sets du casier, sous les cases ; un appui ouvre le set, « + Set » en fait un. */
@Composable
internal fun SetsDuCasier(appli: EtatAppliSport, onOuvre: (SetMateriel?) -> Unit) {
    val sets by appli.sets.collectAsState()
    val materiel by appli.materiel.collectAsState()
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        work.igor.explorer.ecrans.sport.Etiquette("SETS", Modifier.weight(1f))
        if (sets.size < SetMateriel.MAX && materiel.any { !it.retire }) TexteSport("+ SET", TeintesAppli.orange, 15.sp, Modifier.clickable(role = Role.Button) { onOuvre(null) }.padding(6.dp))
    }
    if (sets.isEmpty()) TexteCourant("Un set réunit ce que vous portez ensemble (« Trail long » : chaussures, sac, bâtons). Sans set, Igor compte un objet par place, le plus récent du sport.", TeintesAppli.pale, 13.sp)
    for (s in sets) Panneau(Modifier.fillMaxWidth().padding(bottom = 6.dp), bord = if (s.parDefaut) TeintesAppli.menthe else TeintesAppli.trait, onClick = { onOuvre(s) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TexteSport(s.nom.uppercase(), TeintesAppli.texte, 16.sp, Modifier.weight(1f), lignes = 1)
            TexteCourant(listOfNotNull(s.sport.nom, "${s.objets.size} objet${if (s.objets.size > 1) "s" else ""}", if (s.parDefaut) "par défaut" else null).joinToString(" · "),
                if (s.parDefaut) TeintesAppli.menthe else TeintesAppli.pale, 13.sp, lignes = 1)
        }
    }
}

/** Les objets retirés, en bas : ils restent dans l'historique ; un appui ouvre leur fiche. */
@Composable
internal fun RetiresDuCasier(appli: EtatAppliSport, onOuvre: (String) -> Unit) {
    val casier by appli.casier.collectAsState()
    val retires = casier.orEmpty().filter { it.retire }
    if (retires.isEmpty()) return
    Section("Retirés")
    for (o in retires) Row(Modifier.fillMaxWidth().clickable { onOuvre(o.id) }.padding(vertical = 8.dp)) {
        TexteCourant(o.nom, TeintesAppli.texte, 15.sp, Modifier.weight(1f), lignes = 1)
        TexteCourant(o.compteur(), TeintesAppli.pale, 13.sp)
    }
}

/** Faire ou changer un set : son nom, son sport, ses objets cochés, « par défaut pour ce sport ». */
@Composable
internal fun FicheSet(appli: EtatAppliSport, moteur: MoteurAppliSport, set: SetMateriel?, onFerme: () -> Unit) {
    val materiel by appli.materiel.collectAsState()
    val sets by appli.sets.collectAsState()
    val portee = rememberCoroutineScope()
    var nom by remember { mutableStateOf(set?.nom ?: "") }
    var sport by remember { mutableStateOf(set?.sport ?: Categorie.Course) }
    var objets by remember { mutableStateOf(set?.objets?.toSet() ?: emptySet()) }
    var parDefaut by remember { mutableStateOf(set?.parDefaut ?: false) }
    var avis by remember { mutableStateOf<String?>(null) }
    val col = Modifier.padding(horizontal = 20.dp)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TitrePage(if (set == null) "Nouveau set" else "Set") { TexteSport("✕", TeintesAppli.pale, 24.sp, Modifier.clickable(role = Role.Button, onClick = onFerme).padding(6.dp)) }
        Section("Nom", col)
        ChampCasier(nom, col.fillMaxWidth(), indice = "Trail long, Bivouac…") { nom = it.take(40) }
        Section("Pour", col)
        Row(col.horizontalScroll(rememberScrollState())) { for (c in SPORTS_SET) PuceSport(c.nom, c == sport) { sport = c } }
        Section("Ce qu'il réunit (${objets.size}/${SetMateriel.OBJETS_MAX})", col)
        // Les objets du sport d'abord, puis les autres (un sac sert à plusieurs sports).
        val proposes = materiel.filter { !it.retire || it.id in objets }.sortedBy { if (it.sport == sport) 0 else 1 }
        for (m in proposes) {
            val coche = m.id in objets
            Row(col.fillMaxWidth().clickable {
                objets = if (coche) objets - m.id else if (objets.size < SetMateriel.OBJETS_MAX) objets + m.id else objets
            }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                TexteSport(if (coche) "☑" else "☐", if (coche) TeintesAppli.orange else TeintesAppli.pale, 20.sp)
                TexteCourant(m.nom, TeintesAppli.texte, 16.sp, Modifier.weight(1f).padding(start = 10.dp), lignes = 1)
                TexteCourant(listOfNotNull(m.place.nom, m.sport.nom.takeIf { m.sport != sport }).joinToString(" · "), TeintesAppli.pale, 12.sp)
            }
        }
        Row(col.fillMaxWidth().clickable { parDefaut = !parDefaut }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TexteSport(if (parDefaut) "☑" else "☐", if (parDefaut) TeintesAppli.menthe else TeintesAppli.pale, 20.sp)
            TexteCourant("Par défaut pour ${sport.nom.lowercase()} : chaque séance de ce sport le porte, sauf choix contraire.", TeintesAppli.texte, 14.sp, Modifier.padding(start = 10.dp))
        }
        avis?.let { TexteCourant(it, TeintesAppli.rose, 14.sp, col.padding(top = 6.dp)) }
        Row(col.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BoutonSport("Garder", Modifier.weight(1f), principal = true, actif = nom.isNotBlank() && objets.isNotEmpty()) {
                portee.launch {
                    val s = SetMateriel(set?.id ?: SetMateriel.nouvelId(sets.map { it.id }.toSet()), nom.trim(), sport, objets.toList(), parDefaut)
                    avis = moteur.gardeSet(s)
                    if (avis == null) onFerme()
                }
            }
        }
        if (set != null) BoutonArme("Effacer ce set", "Effacer ce set ? (les objets restent)", col.fillMaxWidth().padding(top = 10.dp, bottom = 20.dp)) {
            portee.launch { avis = moteur.effaceSet(set.id); if (avis == null) onFerme() }
        }
    }
}

/**
 * La fiche d'une séance : l'équipement porté (le cœur dit d'où il vient), changer de set ou cocher les objets un par
 * un, ou revenir au choix par défaut.
 */
@Composable
internal fun EquipementDeLaSeance(appli: EtatAppliSport, moteur: MoteurAppliSport, r: SeanceResume) {
    val materiel by appli.materiel.collectAsState()
    val sets by appli.sets.collectAsState()
    val portee = rememberCoroutineScope()
    var e by remember(r.id) { mutableStateOf<EquipementSeance?>(null) }
    var ouvert by remember(r.id) { mutableStateOf(false) }
    var coches by remember(r.id) { mutableStateOf<Set<String>?>(null) }
    var avis by remember(r.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(r.id) { e = try { moteur.equipement(r.id) } catch (x: CancellationException) { throw x } catch (_: Exception) { null } }
    val lu = e ?: return
    if (materiel.isEmpty()) return
    fun pose(set: String?, objets: List<String>?) = portee.launch {
        val n = moteur.choisisEquipement(r.id, set, objets)
        if (n == null) avis = "Le cœur d'Igor ne répond pas : rien n'est changé." else { e = n; avis = null; coches = null; ouvert = false }
    }
    Panneau(Modifier.fillMaxWidth().padding(top = 12.dp), onClick = { ouvert = !ouvert }) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                work.igor.explorer.ecrans.sport.Etiquette("ÉQUIPEMENT", Modifier.weight(1f))
                TexteSport(if (ouvert) "‹" else "›", TeintesAppli.pale, 18.sp)
            }
            val nomSet = lu.set?.let { id -> sets.firstOrNull { it.id == id }?.nom }
            TexteCourant(listOfNotNull(nomSet, lu.source.dit).joinToString(" · "), TeintesAppli.pale, 13.sp)
            val noms = lu.objets.mapNotNull { id -> materiel.firstOrNull { it.id == id }?.nom }
            TexteCourant(if (noms.isEmpty()) "Aucun objet compté." else noms.joinToString(", "), TeintesAppli.texte, 15.sp)
        }
    }
    if (!ouvert) return
    val col = Modifier.padding(top = 8.dp)
    val duSport = sets.filter { it.sport == r.categorie } + sets.filter { it.sport != r.categorie }
    if (duSport.isNotEmpty()) Row(col.horizontalScroll(rememberScrollState())) {
        for (s in duSport) PuceSport(s.nom, lu.source == SourceEquipement.SET && lu.set == s.id) { pose(s.id, null) }
    }
    val c = coches ?: lu.objets.toSet()
    for (m in materiel.filter { !it.retire || it.id in c }) {
        val coche = m.id in c
        Row(Modifier.fillMaxWidth().clickable { coches = if (coche) c - m.id else c + m.id }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TexteSport(if (coche) "☑" else "☐", if (coche) TeintesAppli.orange else TeintesAppli.pale, 20.sp)
            TexteCourant(m.nom, TeintesAppli.texte, 15.sp, Modifier.weight(1f).padding(start = 10.dp), lignes = 1)
            TexteCourant(m.place.nom, TeintesAppli.pale, 12.sp)
        }
    }
    avis?.let { TexteCourant(it, TeintesAppli.rose, 13.sp, Modifier.padding(top = 4.dp)) }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BoutonSport("Par défaut", Modifier.weight(1f)) { pose(null, null) }
        BoutonSport("Garder ces objets", Modifier.weight(1.4f), principal = true, actif = coches != null) { pose(null, c.toList().take(SetMateriel.OBJETS_MAX)) }
    }
}

/**
 * Sorties : « Je prends ce set » pour aujourd'hui. La première séance du sport du set, ce jour-là, le portera.
 * Lu et écrit directement par la porte d'Igor Sport ; rien sans sets.
 */
@Composable
internal fun PrendreUnSet(ctx: ContexteExplorer, modifier: Modifier) {
    val sport = ctx.igor?.appliSport ?: return
    val portee = rememberCoroutineScope()
    var sets by remember { mutableStateOf<List<SetMateriel>>(emptyList()) }
    var pris by remember { mutableStateOf<String?>(null) }
    var avis by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { sets = try { sport.sets() } catch (x: CancellationException) { throw x } catch (_: Exception) { emptyList() } }
    if (sets.isEmpty()) return
    Column(modifier) {
        Section("Je prends ce set")
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            for (s in sets) PuceSport(s.nom, pris == s.id) {
                portee.launch {
                    avis = try { sport.prendsSet(java.time.LocalDate.now(), s.sport, s.id); pris = s.id; "Votre prochaine séance de ${s.sport.nom.lowercase()} aujourd'hui portera « ${s.nom} »." }
                    catch (x: CancellationException) { throw x } catch (_: Exception) { "Le cœur d'Igor ne répond pas : rien n'est gardé." }
                }
            }
        }
        avis?.let { TexteCourant(it, if (pris != null) TeintesAppli.menthe else TeintesAppli.rose, 13.sp, Modifier.padding(top = 6.dp)) }
    }
}

/** Le départ d'un objet déjà utilisé : km, séances, heures (vides : rien). */
internal data class DepartSaisi(val km: String = "", val seances: String = "", val heures: String = "") {
    fun applique(m: Materiel): Materiel = m.copy(
        departKm = nombreSaisi(km)?.coerceAtMost(1_000_000.0),
        departSeances = nombreSaisi(seances)?.roundToInt()?.coerceAtMost(100_000),
        departHeures = nombreSaisi(heures)?.coerceAtMost(100_000.0),
    )
}
