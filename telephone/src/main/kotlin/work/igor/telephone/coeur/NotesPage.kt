package work.igor.telephone.coeur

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import work.igor.commun.SiteException
import work.igor.commun.coeur.Attente
import work.igor.commun.coeur.SuiteVersions
import work.igor.commun.coeur.ClientFils
import work.igor.commun.coeur.ClientNotes
import work.igor.commun.coeur.ClientRappels
import work.igor.commun.coeur.NouveauRappel
import work.igor.commun.coeur.FileNotes
import work.igor.commun.coeur.Fusion
import work.igor.commun.coeur.LignesNote
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.NouvelleNote
import work.igor.commun.coeur.OpListe
import work.igor.commun.coeur.SorteNote
import java.io.File
import java.time.ZoneId

/*
 * Les notes, écran vivant. Le téléphone garde une copie (lue hors ligne) et la file des changements faits sans réseau,
 * dans son dossier privé (`notes/`). Chaque geste s'applique tout de suite à la copie, entre dans la file, et la file
 * est rejouée aussitôt : dans l'ordre, une panne garde le reste pour la fois suivante (l'ouverture de la page,
 * « Réessayer », le geste suivant).
 */

internal object CopieNotes {
    private fun dossier(ctx: Context) = File(ctx.filesDir, "notes").apply { mkdirs() }

    fun lis(ctx: Context): Pair<List<Note>?, FileNotes> {
        val d = dossier(ctx)
        val copie = File(d, "copie.json").takeIf { it.exists() }?.let { runCatching { ClientNotes.depuisCopie(it.readText()) }.getOrNull() }
        val file = File(d, "file.json").takeIf { it.exists() }?.let { runCatching { FileNotes.lis(it.readText()) }.getOrNull() } ?: FileNotes(emptyList())
        return copie to file
    }

    fun ecris(ctx: Context, notes: List<Note>?, file: FileNotes) {
        val d = dossier(ctx)
        runCatching {
            if (notes != null) remplace(File(d, "copie.json"), ClientNotes.versCopie(notes))
            remplace(File(d, "file.json"), file.texte())
        }
    }

    private fun remplace(f: File, texte: String) {
        val t = File(f.parentFile, f.name + ".tmp")
        t.writeText(texte)
        if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }
    }
}

// Une panne qui laisse le geste en attente (réseau, site pas prêt) : Throwable.passagere(), dans DicteeMicro.kt.

/**
 * [visible] : la page est celle qu'on regarde (page du tableau : le retour n'agit qu'alors). [ouvrir] : une note à
 * ouvrir (une notification, la note d'un rappel).
 */
@Composable
fun NotesPage(onRetour: () -> Unit, onglets: @Composable () -> Unit = {}, visible: Boolean = true, ouvrir: work.igor.telephone.OuvertureDemandee? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var e by remember { mutableStateOf(NotesEtat()) }
    var rejeuEnCours by remember { mutableStateOf(false) }
    val suite = remember { SuiteVersions() }
    val zone = remember { ZoneId.systemDefault() }
    val lecture by LectureVoix.texte.collectAsState()

    // La dictée (demande 13), la même que celle du fil : le texte va dans la saisie de la liste ouverte.
    val dictee = remember { DicteeMicro(ctx.applicationContext) }
    val vueDictee = rememberVueDictee(dictee)
    fun dicte() {
        val id = e.courante?.id
        if (e.dictee) return
        e = e.copy(dictee = true, dit = null)
        scope.launch {
            try {
                when (val r = dictee.dicte()) {
                    is IssueDictee.Texte -> e = e.dicte(r.texte, id)
                    IssueDictee.Rien -> e = e.copy(dictee = false, dit = "Je n'ai rien entendu.")
                    is IssueDictee.Erreur -> e = e.copy(dictee = false, dit = if (r.passagere) "La dictée a besoin du réseau : écrivez plutôt." else r.message)
                    IssueDictee.Annulee -> e = e.copy(dictee = false)
                }
            } finally {
                if (e.dictee) e = e.copy(dictee = false)
            }
        }
    }
    AnnuleDicteeAuStop(dictee)
    val permissionMicro = rememberPermissionMicro(onAccorde = ::dicte, onRefuse = { e = e.copy(dit = "Le micro n'est pas autorisé pour Igor.") })

    // Sous le verrou du rejeu sans la page (RejeuNotes) : jamais deux écritures de la file en même temps.
    fun sauve() { val n = e.notes; val f = e.file; scope.launch(Dispatchers.IO) { RejeuNotes.verrou.withLock { CopieNotes.ecris(ctx.applicationContext, n, f) } } }

    fun relis() {
        scope.launch {
            appelCoeur(ctx) { ClientNotes(it.porte()).liste() }.fold(
                { l -> if (e.file.attente.isEmpty()) { e = e.copy(notes = l.notes, probleme = null, horsLigne = false); sauve() } },
                { x -> e = e.copy(probleme = if (e.notes == null) x.enMots() else null, horsLigne = x.passagere() || e.horsLigne) },
            )
        }
    }

    /** Rejoue la file ; ce que le cœur rend remplace la copie ; une fois vide, relit tout. */
    fun vide() {
        if (rejeuEnCours) return
        if (e.file.attente.isEmpty()) { relis(); return }
        rejeuEnCours = true
        val lot = e.file.attente
        scope.launch {
            var dit: String? = null
            val r = appelCoeur(ctx) { c ->
                val cl = ClientNotes(c.porte())
                FileNotes(lot).rejoue { a ->
                    when (a) {
                        is Attente.Cree -> e = e.avec(cl.cree(a.note).first)
                        is Attente.Envoie -> {
                            val base = suite.base(a.id, a.base)
                            val env = cl.envoie(a.id, a.corps, base)
                            suite.recu(a.id, base, env.note.version)
                            e = e.avec(env.note)
                            env.copie?.let { e = e.avec(it) }
                            if (env.fusion == Fusion.COPIE) dit = "La note avait changé ailleurs : votre version est gardée à part, en copie."
                        }
                        is Attente.Ops -> {
                            val n = cl.ops(a.id, a.ops).note
                            suite.recu(a.id, null, n.version)
                            e = e.avec(n)
                        }
                    }
                }
            }
            rejeuEnCours = false
            r.fold({ rejeu ->
                // Ce qui a été ajouté à la file pendant le rejeu reste derrière ce qui n'est pas passé.
                val nouveaux = e.file.attente.drop(lot.size)
                e = e.copy(file = FileNotes(rejeu.reste.attente + nouveaux), horsLigne = rejeu.reste.attente.isNotEmpty(),
                    dit = rejeu.refus.firstOrNull()?.let { "Un changement n'a pas été accepté : $it" } ?: dit ?: e.dit)
                sauve()
                if (e.file.attente.isEmpty()) relis()
            }, { x -> e = e.copy(horsLigne = true, dit = x.enMots()) })
        }
    }

    /** Un geste : appliqué à la copie tout de suite, puis mis dans la file et envoyé. */
    fun geste(a: Attente, local: (NotesEtat) -> NotesEtat) {
        e = local(e).copy(file = e.file.ajoute(a), dit = null)
        sauve()
        vide()
    }

    fun ops(id: String, vararg o: OpListe) {
        geste(Attente.Ops(id, o.toList())) { s -> s.note(id)?.let { n -> s.avec(n.copy(corps = o.fold(n.corps) { c, op -> LignesNote.applique(c, op) })) } ?: s }
    }

    /** Coche ou décoche la case de la [ligne] : une opération dans une liste, le texte entier dans une note. */
    fun coche(n: Note, ligne: Int) {
        if (n.sorte == SorteNote.LISTE) {
            val c = LignesNote.decoupe(n.corps).getOrNull(ligne) as? work.igor.commun.coeur.LigneNote.Case ?: return
            ops(n.id, if (c.cochee) OpListe.Decoche(c.texte) else OpListe.Coche(c.texte))
        } else {
            val corps = LignesNote.bascule(n.corps, ligne)
            geste(Attente.Envoie(n.id, corps, n.version)) { it.avec(n.copy(corps = corps)) }
        }
    }

    /** Une note toute neuve : écrite dans la copie tout de suite, puis envoyée. */
    fun cree(n: NouvelleNote, suite: NotesEtat.(Note) -> NotesEtat) {
        val titre = TitreNote.provisoire(n.corps) ?: if (n.sorte == SorteNote.LISTE) "Courses" else "Nouvelle note"
        val maintenant = System.currentTimeMillis()
        val locale = Note(n.id, "", n.commune, n.sorte, titre, n.corps, emptyList(), false, n.igor, n.local, 1, maintenant, maintenant, "telephone", false)
        geste(Attente.Cree(n)) { s -> s.avec(locale).suite(locale) }
    }

    fun reglage(bloc: suspend (ClientNotes) -> Note) {
        e = e.copy(occupe = true)
        scope.launch {
            appelCoeur(ctx) { bloc(ClientNotes(it.porte())) }.fold(
                { n -> e = e.avec(n).copy(occupe = false); sauve() },
                { x -> e = e.copy(occupe = false, dit = if (x.passagere()) "Hors ligne : ce réglage se fera au retour du réseau." else x.enMots()) },
            )
        }
    }

    // La page ouverte rejoue elle-même sa file : le rejeu sans la page attend (RejeuNotes).
    androidx.compose.runtime.DisposableEffect(Unit) {
        RejeuNotes.pagesOuvertes.incrementAndGet()
        onDispose { RejeuNotes.pagesOuvertes.decrementAndGet() }
    }
    LaunchedEffect(Unit) {
        val (copie, file) = withContext(Dispatchers.IO) { RejeuNotes.verrou.withLock { CopieNotes.lis(ctx.applicationContext) } }
        e = e.copy(notes = copie ?: e.notes, file = file)
        vide()
        // La maison revenue (application sans la maison) : la file part, la liste est relue.
        work.igor.telephone.House.retours.collect { vide() }
    }
    LaunchedEffect(ouvrir) {
        val id = (ouvrir?.ouverture?.ouvre as? work.igor.commun.Ouvre.Note)?.id ?: return@LaunchedEffect
        e = e.copy(ouverte = id, edition = null, feuille = null, saisie = "", dit = null)
    }
    BackHandler(enabled = visible && (e.feuille != null || e.ouverte != null)) {
        e = when {
            e.feuille != null -> e.copy(feuille = null)
            e.edition != null -> e.copy(edition = null)
            else -> e.copy(ouverte = null, saisie = "")
        }
    }
    // Pendant la dictée, le retour l'annule d'abord (le micro se ferme) ; la note reste ouverte. Posé après : il passe devant.
    BackHandler(enabled = visible && e.dictee) { dictee.annule() }

    NotesVue(e, NotesActions(
        onRetour = { LectureVoix.arrete(); onRetour() },
        onRecherche = { e = e.copy(recherche = it.take(100)) },
        onOuvrir = { e = e.copy(ouverte = it, edition = null, saisie = "", dit = null); if (it == null) LectureVoix.arrete() },
        onFeuille = { e = e.copy(feuille = it) },
        onCreer = {
            val f = e.feuille as? FeuilleNote.Nouvelle ?: return@NotesActions
            // Sans titre, le texte reste vide : le cœur choisira le titre (Igor si la note lui est ouverte, sinon sa
            // première ligne). « Nouvelle note » ou « Courses » ne s'affiche qu'en attendant sa réponse.
            val n = NouvelleNote(ClientNotes.nouvelId(), TitreNote.creation(f.titre), f.sorte, commune = f.sorte == SorteNote.LISTE && f.commune)
            cree(n) { locale -> copy(feuille = null, ouverte = n.id).let { if (n.sorte == SorteNote.NOTE) it.modifie(locale) else it.copy(edition = null) } }
        },
        onCase = { ligne -> e.courante?.let { coche(it, ligne) } },
        onCaseDe = { id, ligne -> e.note(id)?.let { coche(it, ligne) } },
        onSaisie = { e = e.copy(saisie = it.take(2000)) },
        onAjouter = {
            // Sans note ouverte, « Dicter ou écrire » du téléphone : ce qui est écrit devient une note.
            val n = e.courante ?: run {
                e.saisie.trim().takeIf { it.isNotEmpty() }?.let { t -> cree(NouvelleNote(ClientNotes.nouvelId(), t, SorteNote.NOTE)) { copy(saisie = "", dit = "Note gardée.") } }
                return@NotesActions
            }
            val phrase = e.saisie.trim().takeIf { it.isNotEmpty() } ?: return@NotesActions
            e = e.copy(saisie = "")
            // Coupée ici comme le cœur la couperait (« lait, pain et œufs »), ou une liste collée, une ligne par article.
            val elements = SaisieListe.elements(phrase)
            ops(n.id, *elements.map { OpListe.Ajoute(it) }.toTypedArray())
        },
        onDicter = { permissionMicro() },
        onFiniDictee = dictee::fini,
        onAnnulerDictee = dictee::annule,
        onViderPanier = { e.courante?.let { ops(it.id, OpListe.VidePanier) } },
        onEcouter = { e.courante?.let { n -> LectureVoix.bascule(ctx, ResumeNote.parole(n)) { why -> e = e.copy(dit = why) } } },
        // Depuis le menu d'une ligne, la note s'ouvre d'abord.
        onModifier = { (e.courante ?: e.note((e.feuille as? FeuilleNote.Menu)?.id))?.let { n -> e = e.modifie(n).copy(ouverte = n.id) } },
        onCopier = { id ->
            e.note(id)?.let { n ->
                runCatching {
                    (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                        .setPrimaryClip(android.content.ClipData.newPlainText(n.titre.take(40), n.corps))
                }
            }
            e = e.copy(feuille = null, dit = "Texte copié.")
        },
        onEdition = { e = e.copy(edition = it.take(ClientNotes.CORPS_MAX)) },
        onTitreEdition = { e = e.copy(titreEdition = it.take(80)) },
        onEnregistrer = {
            val n = e.courante ?: return@NotesActions
            val texte = e.edition ?: return@NotesActions
            // Titre rempli : la ligne « # titre » est remise en tête ; vide : rien, le titre redevient automatique.
            val corps = TitreNote.enregistre(n.corps, e.titreEdition, texte).take(ClientNotes.CORPS_MAX)
            if (corps == n.corps) { e = e.copy(edition = null); return@NotesActions }
            val titre = TitreNote.provisoire(corps) ?: n.titre
            geste(Attente.Envoie(n.id, corps, n.version)) { it.avec(n.copy(corps = corps, titre = titre)).copy(edition = null) }
        },
        onAnnulerEdition = { e = e.copy(edition = null) },
        onIgor = { niveau -> (e.feuille as? FeuilleNote.Igor)?.id?.let { id -> reglage { it.regle(id, igor = niveau, local = false) } } },
        onLocal = { oui -> (e.feuille as? FeuilleNote.Igor)?.id?.let { id -> reglage { it.regle(id, local = oui) } } },
        onEpingler = { id -> val ep = e.note(id)?.epinglee ?: false; e = e.copy(feuille = null); reglage { it.regle(id, epinglee = !ep) } },
        onSupprimer = {
            val id = (e.feuille as? FeuilleNote.Supprimer)?.id ?: return@NotesActions
            e = e.copy(occupe = true)
            scope.launch {
                appelCoeur(ctx) { ClientNotes(it.porte()).supprime(id) }.fold(
                    { e = e.sans(id).copy(occupe = false, feuille = null, dit = "Note mise à la corbeille (30 jours)."); sauve() },
                    { x -> e = e.copy(occupe = false, dit = if (x.passagere()) "Hors ligne : la suppression demande le réseau." else x.enMots()) },
                )
            }
        },
        onActualiser = { vide() },
        onRappeler = {
            val f = e.feuille as? FeuilleNote.Rappel ?: return@NotesActions
            val n = e.note(f.id) ?: return@NotesActions
            RappelDeNote.empechement(n, e.file)?.let { e = e.copy(feuille = null, dit = it); return@NotesActions }
            val quand = RappelDeNote.quand(f.quand, System.currentTimeMillis(), zone, f.jour, f.heure) ?: return@NotesActions
            e = e.copy(occupe = true)
            scope.launch {
                appelCoeur(ctx) { ClientRappels(it.porte()).cree(NouveauRappel(RappelDeNote.texte(n), quand, note = n.id)) }.fold(
                    { e = e.copy(occupe = false, feuille = null, dit = "Rappel prévu : " + Quand.texte(work.igor.commun.coeur.Rappel("", "", quand, null, emptyList(), work.igor.commun.coeur.EtatRappel.ACTIF, null, false), System.currentTimeMillis(), zone) + ".") },
                    { x -> e = e.copy(occupe = false, feuille = null, dit = if (x.passagere()) "Hors ligne : le rappel demande le réseau." else x.enMots()) },
                )
            }
        },
    ), System.currentTimeMillis(), zone, lecture != null, onglets, vueDictee)
}
