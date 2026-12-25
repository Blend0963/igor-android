package work.igor.explorer.ecrans.sport.appli

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.explorer.*
import work.igor.commun.montre.*
import work.igor.commun.sport.*
import work.igor.commun.sport.montagne.*
import work.igor.explorer.ecrans.sport.*
import work.igor.explorer.ecrans.sport.montagne.PlacesMontagne
import work.igor.explorer.ecrans.etat.MoteurIgorSport
import java.time.Year
import java.time.ZoneId

/* ----- Accueil, Bilan, Collection : les pages du croquis 207 qui racontent l'année. ----- */

/** La teinte d'un parcours : celle de son sport, la même que sur la carte. */
internal fun teinteDe(f: FamilleSport) = Color(android.graphics.Color.parseColor(f.couleur))
internal fun teinteSeance(r: SeanceResume): Color = when {
    (r.activite ?: "").startsWith("ski") || (r.activite ?: "").startsWith("snowboard") -> teinteDe(FamilleSport.SKI)
    r.sport == "randonnee" || r.sport == "marche" -> teinteDe(FamilleSport.RANDO)
    r.sport == "velo" || r.sport == "vtt" -> teinteDe(FamilleSport.VELO)
    else -> TenueSport.orange
}
internal val FUSEAU: ZoneId get() = ZoneId.systemDefault()

/** « 1,2 km · D+ 340 m » ; la montée seulement si elle est connue. */
internal fun chiffresDe(d: DepartCourse, f: FicheCourse?): String = listOfNotNull(d.distanceKm.takeIf { it > 0 }?.let { "${LigneSeance.nombre(it)} km" },
    (d.monteeM ?: f?.monteeM)?.takeIf { it >= 1 }?.let { "D+ ${LigneSeance.milliers(it.toInt())} m" }).joinToString(" · ")

@Composable
internal fun TitreDePage(t: String, droite: @Composable () -> Unit = {}) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    TitreSport(t, TenueSport.texte, 34.sp, Modifier.weight(1f), lignes = 1, espace = 0.01.em); droite()
}

@Composable
internal fun TitreAvecRetour(t: String, orange: String? = null, taille: Int = 34, sous: String? = null, lignes: Int = 1, onRetour: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    BoutonMontagne("Retour", "chevron-left", onClick = onRetour)
    Column(Modifier.weight(1f)) {
        Row { TitreSport(t, TenueSport.texte, taille.sp, Modifier.weight(1f, fill = false), lignes = lignes, espace = 0.01.em); orange?.let { TitreSport(" $it", TenueSport.orange, taille.sp, lignes = 1) } }
        sous?.let { Courant(it, TenueSport.pale, 13.5.sp, lignes = 1) }
    }
}

/** Deux cartes côte à côte, de la même hauteur. */
@Composable
internal fun Deux(modifier: Modifier = Modifier, ecart: Int = 13, contenu: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(ecart.dp), content = contenu)

@Composable
internal fun Jauge(part: Float, couleur: Color = TenueSport.orange, modifier: Modifier = Modifier) = JaugeFine(part, modifier.padding(top = 9.dp, bottom = 7.dp), couleur)

@Composable
internal fun pageAccueil(k: OutilsSport, pays: PaysSport): PageSport {
    val s = k.explorer.sport; val appli = k.appli; val g = k.regard
    val donnees by s.donnees.collectAsState(); val seances by appli.seances.collectAsState()
    val collection by appli.collection.collectAsState(); val territoire by appli.territoire.collectAsState()
    val avis by appli.avis.collectAsState(); val reglages by k.explorer.carte.reglages.collectAsState()
    val maintenant = remember(donnees) { s.horloge() }
    val proches = pays.proches
    val invitation = remember(donnees, proches) { MoteurIgorSport.invitation(donnees, proches.firstOrNull(), maintenant) }
    val derniere = seances?.firstOrNull { it.apercu.size >= 2 } ?: seances?.firstOrNull()
    val vu = proches.firstOrNull { it.id == g.proche }
    LaunchedEffect(proches) { proches.forEach { pays.fiche(it.id) } }
    val fiche = vu?.let { pays.fiches[it.id] }
    val scene = remember(derniere?.id, vu?.id, fiche) {
        val t = if (vu != null) fiche?.let { traceVue(vu.id, it.points, teinteDe(FamilleSport.de(vu.sport))) } else derniere?.let { traceVue(it.id, it.apercu, teinteSeance(it)) }
        t?.let { SceneSport(it) } ?: vu?.let { SceneSport(centre = it.depart) }
    }
    if (derniere != null && vu == null) RelectureMontagne(k, bulleDe(derniere.distanceM, k))
    fun versCarte(d: DepartCourse) { k.va(OngletSport.CARTE); s.montre(work.igor.explorer.ecrans.etat.ChoixSport.Depart(d)) }
    return PageSport("accueil", 432f, scene, haut = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TitreSport("Igor ", TenueSport.texte, 34.sp, espace = 0.01.em); TitreSport("Sport", TenueSport.orange, 34.sp, Modifier.weight(1f), espace = 0.01.em)
            Box(Modifier.size(42.dp).reliefSport(21.dp, doux = true).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Parler à Igor", onClick = k.ctx.actions::parlerAIgor), contentAlignment = Alignment.Center) { OeilSport(24.dp) }
        }
    }, sur = when {
        vu != null -> ({ TitreDeScene("Près de vous", vu.nom, chiffresDe(vu, fiche)) { versCarte(vu) }; BoutonMontagne("Revenir à la dernière séance", "x") { g.proche = null } })
        derniere != null -> ({
            TitreDeScene("Dernière séance", derniere.titre(), LigneSeance.sous(derniere, FUSEAU)) { k.ouvre(derniere) }
            if (derniere.apercu.size >= 2) BoutonMontagne(if (g.jeu) "Arrêter la relecture" else "Revoir la séance", if (g.jeu) "x" else "jouer", actif = g.jeu, onClick = g::relis)
        })
        else -> null
    }, point = g.point, bulle = g.bulle, corps = {
        if (!k.appaire) Courant("Ouvrez d'abord Igor pour appairer ce téléphone.", TenueSport.pale, 14.sp)
        else avis?.let { Courant(it, TenueSport.pale, 14.sp) }
        if (k.appaire) CarteLien("Trouver une sortie", "Un lieu, un sport : les parcours d'OpenStreetMap, à votre rythme.", chaud = true) { g.change(); appli.sortiesOuvertes.value = true }
        if (k.appaire) CarteLien("Créer un parcours", "Une boucle à la bonne distance, depuis là où vous êtes.", chaud = true,
            avant = { Box(Modifier.size(44.dp).creuxDoux(13.dp), contentAlignment = Alignment.Center) { PictoSport("tour", TenueSport.orange, 20.dp) } }) { g.change(); appli.parcours.vue.value = VueParcours.CREER }
        invitation?.let { t -> CarteLien("Igor · on y va ?", t, avant = { OeilSport(34.dp) }) { proches.firstOrNull()?.let(::versCarte) } }
        val c = collection ?: donnees?.collection; val t = territoire ?: donnees?.territoire
        if (c != null || t != null) Deux {
            c?.let { CarteMontagne(Modifier.weight(1f).fillMaxHeight(), onClick = { appli.ongletCollection.value = OngletCollection.SOMMETS; k.va(OngletSport.COLLECTION) }) { Column {
                Surtitre("Saison ${Year.now().value}"); GrandNombre("${it.saison}", it.objectif?.let { o -> "/ $o" })
                it.objectif?.let { o -> Jauge(it.saison.toFloat() / o.coerceAtLeast(1)) }
                Courant("sommets cette saison", TenueSport.sourd, 13.5.sp)
            } } }
            t?.let { CarteMontagne(Modifier.weight(1f).fillMaxHeight(), onClick = { appli.ongletCollection.value = OngletCollection.TERRITOIRE; k.va(OngletSport.COLLECTION) }) { Column {
                Surtitre("Territoire"); GrandNombre(LigneSeance.nombre(it.pct, 0), "%"); Jauge((it.pct / 100).toFloat(), TenueSport.sarcelle)
                Courant(casesDe(it), TenueSport.sourd, 13.5.sp)
            } } }
        }
        if (proches.isNotEmpty()) {
            Surtitre("Près de vous")
            Deux { for (d in proches) CarteMontagne(Modifier.weight(1f).fillMaxHeight(), choisie = g.proche == d.id, onClick = { if (g.proche == d.id) versCarte(d) else { g.arrete(); g.proche = d.id } }) { Column {
                Courant(d.sport.nom + (d.eloignementKm?.let { " · ≈ ${accesMin(it)} min" } ?: ""), TenueSport.orange, 13.5.sp)
                TitreSport(d.nom, TenueSport.texte, 20.sp, lignes = 2); Courant(chiffresDe(d, pays.fiches[d.id]), TenueSport.pale, 13.5.sp)
            } }; if (proches.size == 1) Spacer(Modifier.weight(1f)) }
        }
        if (k.appaire) CarteLien("Bilan ${Year.now().value}", "Distance, montée, séances, records et défis de l'année") { g.change(); appli.bilanOuvert.value = true }
        CarteLien("Courbes de niveau", "Sur la montagne et la carte, une sur cinq plus marquée", apres = { InterrupteurSport(reglages.courbesSport, "Courbes de niveau", k.explorer.carte::courbesSport) }) { k.explorer.carte.courbesSport(!reglages.courbesSport) }
    })
}

internal fun casesDe(t: Territoire) = if (t.enCours && t.sentiers == 0) "sentiers en lecture…" else "${LigneSeance.milliers(t.parcourues)} / ${LigneSeance.milliers(t.sentiers)} cases" + if (t.enCours) " · suite en lecture" else ""

/** Ouvre une séance de la montre, sur son onglet. */
internal fun OutilsSport.ouvre(r: SeanceResume) { va(OngletSport.SEANCES); regard.seance = r.id; portee.launch { moteur.ouvre(r) } }

/** « 5,7 km · 2 040 m » le long de la trace montrée ; l'altitude est celle du relief. */
internal fun bulleDe(distanceM: Double?, k: OutilsSport): (Float) -> String? = { u ->
    val alt = k.montagne.image?.let { PlacesMontagne(it, 1f, 1f).altitude(u) }
    listOfNotNull(distanceM?.takeIf { it > 0 }?.let { "${LigneSeance.nombre(it * u / 1000)} km" }, alt?.let { "${LigneSeance.milliers(it.toInt())} m" }).joinToString(" · ").ifEmpty { null }
}

/* ----- Bilan ----- */

@Composable
internal fun pageBilan(k: OutilsSport): PageSport {
    val cetteAnnee = remember { java.time.LocalDate.now().year }
    var annee by remember { mutableIntStateOf(cetteAnnee) }
    val lecture by produceState<LectureBilan>(LectureBilan.EnCours, annee) { value = LectureBilan.EnCours; value = k.moteur.bilan(annee)?.let { LectureBilan.Lu(it) } ?: LectureBilan.Rien }
    return pageBilan(k, annee, cetteAnnee, lecture) { annee = it }
}

@Composable
internal fun pageBilan(k: OutilsSport, annee: Int, cetteAnnee: Int, lecture: LectureBilan, onAnnee: (Int) -> Unit): PageSport {
    val seances by k.appli.seances.collectAsState()
    // Les séances lues de l'année, dans le pays où elles sont le plus nombreuses ; ailleurs, elles ne tiennent pas sur le bloc.
    val scene = remember(seances, annee) {
        val l = seances.orEmpty().filter { it.apercu.size >= 2 && java.time.Instant.ofEpochMilli(it.debut).atZone(FUSEAU).year == annee }.take(40)
        Paysages.massif(l.map { it.apercu })?.second?.map { l[it] }?.take(12)?.mapNotNull { traceVue(it.id, it.apercu, teinteSeance(it)) }?.takeIf { it.isNotEmpty() }?.let { t -> SceneSport(t.first(), autres = t.drop(1), part = .495f) }
    }
    return PageSport("bilan", 430f, scene, haut = { TitreAvecRetour("Bilan", "$annee") { k.regard.change(); k.appli.bilanOuvert.value = false } }, corps = {
        if (scene != null) Courant("Les séances de l'année, toutes ensemble sur la montagne.", TenueSport.pale, 13.5.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { for (a in listOf(annee - 1, annee) + if (annee < cetteAnnee) listOf(annee + 1) else emptyList()) Pilule("$a", choisie = a == annee, onClick = { onAnnee(a) }) }
        val b = when (lecture) {
            LectureBilan.EnCours -> { Courant("Lecture du bilan…", TenueSport.pale, 14.sp); null }
            LectureBilan.Rien -> { Courant("Le bilan n'a pas pu se lire : le cœur d'Igor ne répond pas, ou ne le connaît pas encore.", TenueSport.pale, 14.sp); null }
            is LectureBilan.Lu -> lecture.b
        }
        if (b != null && b.total.seances == 0) CarteMontagne(Modifier.fillMaxWidth()) { Column { TitreSport("Aucune séance en ${b.annee}", TenueSport.texte, 20.sp); Courant("Les séances de la montre de cette année arrivent ici.", TenueSport.pale, 13.5.sp) } }
        else if (b != null) {
            fun n(v: Int) = LigneSeance.milliers(v)
            for (l in listOf(Triple("Distance", n(b.total.km.toInt()), "km"), Triple("Montée", "+${n(b.total.montee)}", "m"), Triple("Séances", "${b.total.seances}", null), Triple("En mouvement", n((b.total.dureeS / 3600).toInt()), "h")).chunked(2))
                Deux { for ((t, v, u) in l) CarteMontagne(Modifier.weight(1f).fillMaxHeight()) { Column { Surtitre(t); GrandNombre(v, u, taille = 28) } } }
            if (b.defis.isNotEmpty()) {
                Surtitre("Défis")
                CarteMontagne(Modifier.fillMaxWidth()) { Column { b.defis.forEachIndexed { i, d ->
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        TitreSport(d.nom, TenueSport.texte, 15.sp, Modifier.weight(1f), lignes = 1); Chiffre("${n(d.fait.toInt())} / ${n(d.kmAn.toInt())} km", 13.5.sp, if (d.part >= 1) TenueSport.sarcelle else TenueSport.pale)
                    }
                    Jauge(d.part.toFloat(), if (i % 2 == 0) TenueSport.orange else teinteDe(FamilleSport.RANDO))
                } } }
            }
            Surtitre("Records de l'année")
            Deux {
                CaseMesure("Plus longue sortie", LigneSeance.nombre(b.plusLongueKm), Modifier.weight(1f), "km", TenueSport.ambre)
                CaseMesure("Plus grande montée", "+${n(b.plusGrandeMontee)}", Modifier.weight(1f), "m", TenueSport.ambre)
            }
            if (b.parSport.isNotEmpty()) {
                Surtitre("Par sport")
                CarteLignes { b.parSport.forEachIndexed { i, l -> LigneSimple(i == b.parSport.lastIndex) { Courant(l.sport.nom, TenueSport.texte, 15.sp, Modifier.weight(1f)); Chiffre("${l.seances} · ${n(l.km.toInt())} km", 13.5.sp, TenueSport.pale) } } }
            }
        }
    })
}

/** Une carte de lignes : ses marges sont celles des lignes. */
@Composable
internal fun CarteLignes(contenu: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().reliefSport(20.dp).padding(horizontal = 17.dp, vertical = 4.dp)) { Column { contenu() } }

/* ----- Collection ----- */

@Composable
internal fun pageCollection(k: OutilsSport): PageSport {
    val onglet by k.appli.ongletCollection.collectAsState(); val c by k.appli.collection.collectAsState(); val territoire by k.appli.territoire.collectAsState()
    val records by k.appli.records.collectAsState(); val seances by k.appli.seances.collectAsState(); val lieux by k.explorer.sport.lieux.collectAsState()
    val g = k.regard
    // Les sommets gravis, puis ceux d'alentour encore à gravir (OpenStreetMap).
    val sommets = remember(c, lieux) {
        val atteints = c?.sommets.orEmpty().sortedByDescending { it.debut }; val ids = atteints.mapTo(HashSet()) { it.id }
        atteints.map { SommetVu(it.id, it.nom, it.alt, it.point, true) } + lieux.filter { it.sorte == SorteMontagne.SOMMET && it.id !in ids && !it.nom.isNullOrBlank() }.take(9).map { SommetVu(it.id, it.nom!!, it.alt, it.point, false) }
    }
    var vise by remember { mutableStateOf<String?>(null) }
    val scene = remember(onglet, sommets, vise, territoire, records, seances, c) {
        when (onglet) {
            OngletCollection.SOMMETS -> (sommets.firstOrNull { it.id == vise } ?: sommets.firstOrNull())?.let { SceneSport(centre = it.point, km = 24.0, cap = 1.2f, inclinaison = .9f, part = .475f) }
            OngletCollection.TERRITOIRE -> territoire?.takeIf { it.cellules.isNotEmpty() }?.let { t ->
                val p = t.cellules.map(t::centre); SceneSport(centre = PointGeo((p.minOf { it.lat } + p.maxOf { it.lat }) / 2, (p.minOf { it.lon } + p.maxOf { it.lon }) / 2), km = 24.0, cap = -.25f, part = .475f, territoire = t)
            }
            OngletCollection.RECORDS -> records.mapNotNull { it.distanceM ?: it.dPlus ?: it.dureeS }.firstNotNullOfOrNull { v -> seances?.firstOrNull { it.id == v.seance && it.apercu.size >= 2 } }?.let { SceneSport(traceVue(it.id, it.apercu, TenueSport.ambre)) }
            OngletCollection.PISTES -> c?.pistes?.firstNotNullOfOrNull { p -> seances?.firstOrNull { it.id == p.seance && it.apercu.size >= 2 }?.let { it to p } }?.let { (r, p) -> SceneSport(traceVue(r.id, r.apercu, teintePiste(p)), cap = 1.2f, inclinaison = .85f) }
        }
    }
    return PageSport("collection/${onglet.name}", 420f, scene, haut = { TitreSport("Collection", TenueSport.texte, 30.sp, espace = 0.01.em) },
        reperes = if (onglet == OngletCollection.SOMMETS) sommets.take(24).map { s -> val tige = if (s.nom.first() == 'R') 44 else 0; Repere(s.id, s.point, 76.dp, (60 + tige).dp) { SommetMontagne(s.nom, s.gravi, tige.dp) } } else emptyList(),
        corps = {
            Row(Modifier.debordeDuVolet().defilePilules(), Arrangement.spacedBy(9.dp)) { for (o in OngletCollection.entries) Pilule(o.titre, choisie = o == onglet, onClick = { g.arrete(); k.appli.ongletCollection.value = o }) }
            when (onglet) {
                OngletCollection.SOMMETS -> Sommets(k, c, sommets, vise) { vise = it }
                OngletCollection.TERRITOIRE -> territoire?.let { t ->
                    CarteMontagne(Modifier.fillMaxWidth()) { Column {
                        Surtitre("Territoire · ${t.rayonKm} km autour de la maison"); GrandNombreTeinte(LigneSeance.nombre(t.pct, 0), "%", TenueSport.sarcelle)
                        Jauge((t.pct / 100).toFloat(), TenueSport.sarcelle); Courant(casesDe(t), TenueSport.pale, 13.5.sp)
                    } }
                    Courant("Les cases parcourues s'allument sur la montagne. Seules celles qui ont un sentier comptent.", TenueSport.pale, 15.sp)
                    BoutonTenue("Voir sur la carte", Modifier.fillMaxWidth()) { k.va(OngletSport.CARTE) }
                } ?: Courant("Le territoire se compte autour de la maison : il faut sa position dans Igor.", TenueSport.pale, 15.sp)
                OngletCollection.RECORDS -> {
                    for (r in records) {
                        if (records.size > 1) Surtitre(nomSport(r.sport, null))
                        val l = listOfNotNull(r.distanceM?.let { Triple("Plus longue", LigneSeance.km(it.valeur), it) }, r.dPlus?.let { Triple("Plus grand D+", "${LigneSeance.milliers(it.valeur.toInt())} m", it) },
                            r.dureeS?.let { Triple("Durée max", LigneSeance.duree(it.valeur.toInt()), it) }) + r.temps.toSortedMap().map { (m, v) -> Triple(if (m % 1000 == 0) "${m / 1000} km" else "$m m", LigneSeance.duree(v.valeur.toInt()), v) }
                        CarteLignes { l.forEachIndexed { i, (t, v, x) -> LigneSimple(i == l.lastIndex) {
                            Column(Modifier.weight(1f)) { Courant(t, TenueSport.texte, 15.sp); seances?.firstOrNull { it.id == x.seance }?.let { jourEntier(it.debut) }?.let { Courant(it, TenueSport.pale, 13.5.sp) } }; Chiffre(v, 18.sp, TenueSport.ambre)
                        } } }
                    }
                    Courant(if (records.isEmpty()) "Les records sont ceux que la montre a enregistrés ; aucun pour l'instant." else "Les records sont ceux que la montre a enregistrés.", TenueSport.sourd, 13.5.sp)
                }
                OngletCollection.PISTES -> OngletPistes(c)
            }
        })
}

internal class SommetVu(val id: String, val nom: String, val alt: Int?, val point: PointGeo, val gravi: Boolean)
private val JOUR_ENTIER = java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.FRENCH)
internal fun jourEntier(t: Long): String? = t.takeIf { it > 0 }?.let { JOUR_ENTIER.format(java.time.Instant.ofEpochMilli(it).atZone(FUSEAU)) }

@Composable
private fun GrandNombreTeinte(v: String, u: String, c: Color) = Row { Chiffre(v, 34.sp, c, Modifier.alignByBaseline(), poids = androidx.compose.ui.text.font.FontWeight.Light, serre = true, interligne = 1.12f, aligne = true); Courant(u, TenueSport.pale, 15.sp, Modifier.alignByBaseline().padding(start = 5.dp)) }

@Composable
private fun Sommets(k: OutilsSport, c: CollectionSommets?, l: List<SommetVu>, vise: String?, onVise: (String) -> Unit) {
    if (c == null) { Courant("La collection se lit au cœur d'Igor…", TenueSport.pale, 15.sp); return }
    CarteMontagne(Modifier.fillMaxWidth()) { Column {
        Surtitre("Saison ${Year.now().value}" + (c.objectif?.let { " · objectif $it" } ?: "")); GrandNombre("${c.saison}", "sommets · ${c.total} en tout")
        c.objectif?.let { Jauge(c.saison.toFloat() / it.coerceAtLeast(1)) }
        // Par 5, de 5 à 1 000 ; « − » à 5 le retire.
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Surtitre("Objectif", Modifier.weight(1f))
            BoutonMontagne("Baisser l'objectif", "minus") { k.portee.launch { k.moteur.objectif(c.objectif?.let { if (it <= 5) null else it - 5 }) } }
            Chiffre(c.objectif?.toString() ?: "aucun", 20.sp)
            BoutonMontagne("Monter l'objectif", "plus") { k.portee.launch { k.moteur.objectif(((c.objectif ?: 0) + 5).coerceAtMost(1000)) } }
        }
    } }
    if (l.isEmpty()) Courant("Aucun sommet pour l'instant : une séance qui passe à moins de 60 m d'un sommet le gagne.", TenueSport.pale, 14.sp)
    for (p in l.chunked(2)) Deux {
        for (s in p) Box(Modifier.weight(1f).fillMaxHeight().reliefSport(20.dp).clickable(role = Role.Button) { onVise(s.id) }.padding(12.dp)) {
            Row(Modifier.then(if (s.gravi) Modifier else Modifier.graphicsLayerAlpha(.6f)), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                MedaillonSommet(s.gravi, 34.dp)
                Column(Modifier.weight(1f)) { TitreSport(s.nom, if (s.id == vise) TenueSport.orangeClair else TenueSport.texte, 15.sp, lignes = 2); Courant((if (s.gravi) "gravi" else "à faire") + (s.alt?.let { " · ${LigneSeance.milliers(it)} m" } ?: ""), TenueSport.pale, 13.5.sp) }
            }
        }
        if (p.size == 1) Spacer(Modifier.weight(1f))
    }
}
