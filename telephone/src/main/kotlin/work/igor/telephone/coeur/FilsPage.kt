package work.igor.telephone.coeur

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.SiteClient
import work.igor.commun.coeur.ChoixModele
import work.igor.commun.coeur.ClientFils
import work.igor.commun.coeur.EffortFil
import work.igor.commun.coeur.LibelleModele
import work.igor.commun.coeur.ModeFil
import java.time.ZoneId

private fun ClientFilsDe(c: SiteClient) = ClientFils(c.porte(), c.porteFlux())

/**
 * Les fils, écran vivant : la liste (relue à l'ouverture et toutes les 15 s tant qu'Igor écrit quelque part), puis un
 * fil ouvert. [onglets] : la barre Fils / Mémoire / Rappels / Coûts.
 */
@Composable
fun FilsPage(onRetour: () -> Unit, proprietaire: Boolean, onglets: @Composable () -> Unit = {}, ouvrir: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var e by remember { mutableStateOf(FilsEtat()) }
    var ouvert by remember { mutableStateOf(ouvrir) }
    val zone = remember { ZoneId.systemDefault() }

    fun relis() {
        scope.launch {
            appelCoeur(ctx) { ClientFilsDe(it).liste(q = e.recherche.takeIf { q -> q.trim().length >= 2 }) }
                .fold({ e = e.copy(fils = it, probleme = null) }, { e = e.copy(probleme = it.enMots()) })
        }
    }

    val id = ouvert
    if (id != null) {
        // Le téléphone (croquis 205) : le fil s'ouvre en entier par-dessus la page.
        if (work.igor.telephone.page205.dansLeSocle) work.igor.telephone.page205.ParDessus(plein = true) {
            work.igor.telephone.page205.EcranEntier { FilPage(id, proprietaire = proprietaire, onRetour = { ouvert = null; relis() }, onSupprime = { ouvert = null; relis() }) }
        } else {
            FilPage(id, proprietaire = proprietaire, onRetour = { ouvert = null; relis() }, onSupprime = { ouvert = null; relis() })
            return
        }
    }
    LaunchedEffect(e.recherche) { delay(if (e.recherche.isEmpty()) 0 else 350); relis() }
    LaunchedEffect(e.fils?.any { it.enCours } == true) {
        while (e.fils?.any { it.enCours } == true) { delay(15_000); relis() }
    }
    BackHandler(enabled = e.feuille != null) { e = e.copy(feuille = null) }
    // La dernière conversation, lue pour ses derniers mots (croquis 205).
    var dernier by remember { mutableStateOf<work.igor.commun.coeur.Fil?>(null) }
    val une = e.fils?.maxByOrNull { it.maj }?.takeIf { work.igor.telephone.page205.dansLeSocle && e.recherche.isBlank() }
    LaunchedEffect(une?.id, une?.maj, une?.enCours) { if (une != null && !une.enCours) appelCoeur(ctx) { ClientFilsDe(it).lit(une.id) }.onSuccess { dernier = it } }

    FilsListeVue(e, FilsActions(
        onRetour = onRetour,
        onRecherche = { e = e.copy(recherche = it.take(200)) },
        onFiltre = { e = e.copy(filtre = it) },
        onOuvre = { ouvert = it },
        onMenu = { e = e.copy(feuille = FeuilleFils.Menu(it), dit = null) },
        onCreer = { e = e.creer() },
        onFeuille = { e = e.copy(feuille = it) },
        onActualiser = { relis() },
        onRappeler = if (proprietaire) ({ f -> e = e.copy(feuille = FeuilleFils.Rappel(f.id), dit = null) }) else null,
        onRappel = { fil, quand ->
            val texte = "Reprendre « ${e.fil(fil)?.titre ?: "la conversation"} »".take(work.igor.commun.coeur.ClientRappels.TEXTE_MAX)
            e = e.copy(occupe = true, feuille = null)
            scope.launch {
                appelCoeur(ctx) { work.igor.commun.coeur.ClientRappels(it.porte()).cree(work.igor.commun.coeur.NouveauRappel(texte, quand)) }
                    .fold({ e = e.copy(occupe = false, dit = "Rappel créé.") }, { e = e.copy(occupe = false, dit = it.enMots()) })
            }
        },
        onCommencer = {
            val f = e.feuille as? FeuilleFils.Creer ?: return@FilsActions
            e = e.copy(occupe = true)
            scope.launch {
                appelCoeur(ctx) { ClientFilsDe(it).cree(f.titre.ifBlank { null }, if (f.code) ModeFil.CODE else null, f.memoire) }
                    .fold({ nouveau -> e = e.copy(occupe = false, feuille = null); ouvert = nouveau }, { e = e.copy(occupe = false, dit = it.enMots()) })
            }
        },
        onRenommer = {
            val f = e.feuille as? FeuilleFils.Renommer ?: return@FilsActions
            e = e.copy(occupe = true)
            scope.launch {
                // Un nom vide le rend à Igor : il le choisit tout de suite, ou au premier message d'un fil encore vide.
                val donne = f.texte.trim()
                appelCoeur(ctx) { c -> if (donne.isEmpty()) ClientFilsDe(c).rendNom(f.id) ?: "Nouveau fil" else { ClientFilsDe(c).modifie(f.id, titre = donne); donne } }
                    .fold({ nom -> e = e.copy(occupe = false, feuille = null, fils = e.fils?.map { x -> if (x.id == f.id) x.copy(titre = nom) else x }) },
                        { e = e.copy(occupe = false, dit = it.enMots()) })
            }
        },
        onSupprimer = {
            val f = e.feuille as? FeuilleFils.Supprimer ?: return@FilsActions
            e = e.copy(occupe = true)
            scope.launch {
                appelCoeur(ctx) { ClientFilsDe(it).supprime(f.id) }
                    .fold({ e = e.copy(occupe = false, feuille = null, fils = e.fils?.filterNot { x -> x.id == f.id }, dit = "Fil supprimé.") },
                        { e = e.copy(occupe = false, dit = it.enMots()) })
            }
        },
    ), System.currentTimeMillis(), zone, proprietaire, onglets)
}

/** Un fil ouvert : lu, puis chaque envoi suivi évènement par évènement ; rien n'est perdu sur une panne. */
@Composable
fun FilPage(id: String, proprietaire: Boolean = false, onRetour: () -> Unit, onSupprime: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var e by remember(id) { mutableStateOf(FilEtat(id)) }
    var envoi by remember { mutableStateOf<Job?>(null) }
    var menu by remember { mutableStateOf(false) }
    var supprimer by remember { mutableStateOf(false) }
    var modeleOuvert by remember { mutableStateOf(false) }
    var choixModele by remember { mutableStateOf<ChoixModele?>(null) }
    var problemeModele by remember { mutableStateOf<String?>(null) }
    val lecture by LectureVoix.texte.collectAsState()
    val zone = remember { ZoneId.systemDefault() }
    val (_, photo, choisirFichier) = rememberPieces(
        onImage = { e = e.ajoute(it) },
        onFichier = { e = e.ajouteFichier(it) },
        onRefus = { e = e.copy(dit = it) },
    )
    var mediaOuvert by remember { mutableStateOf<String?>(null) }
    // La dictée (demande 13) : le micro reste ouvert tant qu'on parle ; le texte va dans la saisie.
    val dictee = remember { DicteeMicro(ctx.applicationContext) }
    val vueDictee = rememberVueDictee(dictee)
    var enregistrement by remember { mutableStateOf<Job?>(null) }
    fun dicte() {
        if (enregistrement != null) return
        e = e.copy(dicteeEnCours = true, dit = null)
        enregistrement = scope.launch {
            try {
                when (val r = dictee.dicte()) {
                    is IssueDictee.Texte -> e = e.dicte(r.texte)
                    IssueDictee.Rien -> e = e.dicte("").copy(dit = "Je n'ai rien entendu.")
                    is IssueDictee.Erreur -> e = e.dicte("").copy(dit = r.message)
                    IssueDictee.Annulee -> e = e.dicte("")
                }
            } finally {
                enregistrement = null
                if (e.dicteeEnCours) e = e.copy(dicteeEnCours = false)
            }
        }
    }
    AnnuleDicteeAuStop(dictee)
    val permissionMicro = rememberPermissionMicro(onAccorde = ::dicte, onRefuse = { e = e.copy(dit = "Le micro n'est pas autorisé pour Igor.") })

    LaunchedEffect(id) {
        appelCoeur(ctx) { ClientFilsDe(it).lit(id) }.fold({ e = e.copy(fil = it, probleme = null) }, { e = e.copy(probleme = it.enMots()) })
    }
    BackHandler { if (menu || supprimer || modeleOuvert) { menu = false; supprimer = false; modeleOuvert = false } else if (enregistrement != null) dictee.annule() else { LectureVoix.arrete(); onRetour() } }

    fun envoie(envoi0: Pair<FilEtat, EnvoiFil?> = e.envoi(System.currentTimeMillis())) {
        val (suite, quoi) = envoi0
        quoi ?: return
        e = suite
        envoi = scope.launch {
            // Igor peut chercher longtemps : la lecture du flux attend jusqu'à 120 s entre deux évènements.
            val r = appelCoeur(ctx, 120_000) { c ->
                ClientFilsDe(c).envoie(id, quoi.texte, quoi.images, quoi.fichiers, quoi.voix).collect { ev -> e = e.recoit(ev, System.currentTimeMillis()) }
            }
            var panne = false
            r.onFailure {
                if (it !is CancellationException) { panne = true; e = e.panne(it.enMots(), System.currentTimeMillis()) }
            }
            if (e.enCours) { panne = true; e = e.panne("La réponse s'est arrêtée.", System.currentTimeMillis()) }
            // Le tour est fini sans panne : le premier message posé pendant la réponse part à son tour.
            if (!panne) {
                val (ensuite, prochain) = e.suivant(System.currentTimeMillis())
                if (prochain != null) envoie(ensuite to prochain)
            }
        }
    }

    FilVue(e, FilActions(
        onRetour = { LectureVoix.arrete(); onRetour() },
        onTape = { e = e.tape(it) },
        onEnvoyer = { envoie() },
        onRepondreSondage = { t -> envoie(e.repond(t, System.currentTimeMillis())) },
        // Les pièces d'Igor : ✦, question et formulaire partent comme un sondage répondu.
        pieces = remember { work.igor.telephone.coeur.pieces.PiecesTelephone.actions(ctx) { t -> envoie(e.repond(t, System.currentTimeMillis())) } },
        onPreRemplir = { e = e.preRemplit(it) },
        onArreter = {
            envoi?.cancel()
            e = e.arrete(System.currentTimeMillis())
            scope.launch { appelCoeur(ctx) { ClientFilsDe(it).arrete(id) } }
            // Igor a été arrêté : les messages posés pendant sa réponse partent tout de même.
            val (suite, prochain) = e.suivant(System.currentTimeMillis())
            if (prochain != null) envoie(suite to prochain)
        },
        onPhoto = photo,
        onFichier = choisirFichier,
        onDicter = { permissionMicro() },
        onFiniDictee = dictee::fini,
        onAnnulerDictee = dictee::annule,
        onOuvreMedia = { mediaOuvert = it },
        onRetireImage = { e = e.retire(it) },
        onRetireFichier = { e = e.retireFichier(it) },
        onRetireFile = { i -> e = e.retireFile(i) },
        onCopier = { copie(ctx, it); e = e.copy(dit = "Copié.") },
        onLire = { t -> LectureVoix.bascule(ctx, t) { why -> e = e.copy(dit = why) } },
        onReprendre = { e = e.tape("Continuez, s'il vous plaît.") },
        onMenu = { menu = true },
    ), System.currentTimeMillis(), zone, lecture, vueDictee)
    mediaOuvert?.let { mid -> VisionneuseMedia(mid, onFerme = { mediaOuvert = null }, onTelecharge = { m ->
        scope.launch {
            appelCoeur(ctx) { c -> ClientFilsDe(c).media(id, m) }.fold(
                { octets -> Telechargeur.enregistre(ctx, m, octets); e = e.copy(dit = "Téléchargé.") },
                { e = e.copy(dit = it.enMots()) },
            )
        }
    }) }

    if (menu) Feuille({ menu = false }) {
        TitreFeuille(e.fil?.titre ?: "Ce fil")
        if (proprietaire) LigneMenu("Modèle et réflexion", sous = e.fil?.modele?.let(LibelleModele::de)) {
            menu = false; modeleOuvert = true; problemeModele = null
            scope.launch {
                appelCoeur(ctx) { ClientFilsDe(it).modeles() }.fold(
                    { choixModele = ChoixModele(it.modeles, it.principal) },
                    { problemeModele = it.enMots() },
                )
            }
        }
        LigneMenu("Supprimer le fil…", danger = true) { menu = false; supprimer = true }
    }
    if (modeleOuvert) {
        // Chaque choix part tout de suite ; la page ne change que si le cœur a dit oui.
        fun choisit(modele: String?, effort: EffortFil?) {
            scope.launch {
                appelCoeur(ctx) { ClientFilsDe(it).choisit(id, modele, effort) }.fold(
                    { e = e.copy(fil = e.fil?.copy(modele = modele, effort = effort), dit = null) },
                    { problemeModele = it.enMots() },
                )
            }
        }
        FeuilleModele(e.fil?.titre ?: "Ce fil", choixModele, problemeModele, e.fil?.modele, e.fil?.effort,
            onModele = { choisit(it, e.fil?.effort) }, onEffort = { choisit(e.fil?.modele, it) }, onFerme = { modeleOuvert = false })
    }
    if (supprimer) Feuille({ supprimer = false }) {
        TitreFeuille("Supprimer « ${e.fil?.titre ?: "ce fil"} » ?", "Ses messages seront effacés. Cela ne se défait pas.")
        DeuxBoutons("Garder", { supprimer = false }, "Supprimer", {
            supprimer = false
            scope.launch { appelCoeur(ctx) { ClientFilsDe(it).supprime(id) }.fold({ onSupprime() }, { e = e.copy(dit = it.enMots()) }) }
        }, SorteBouton.DANGER)
    }
}

internal fun copie(ctx: Context, t: String) {
    runCatching { (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Igor", t)) }
}
