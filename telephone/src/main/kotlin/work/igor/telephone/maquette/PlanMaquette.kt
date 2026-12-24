package work.igor.telephone.maquette

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import work.igor.commun.maquette.Placable
import work.igor.commun.maquette.Placer
import work.igor.commun.maquette.PlanMaison
import work.igor.commun.maquette.SuitePlan
import work.igor.telephone.House
import work.igor.telephone.Store
import java.io.File

/**
 * Le plan de la maison sur le téléphone : lu au site par la porte signée ([SuitePlan]), gardé dans le dossier privé de
 * l'application (celui de la copie de la maison, hors des sauvegardes d'Android, effacé par « Oublier cet appareil »), pour que
 * la maquette soit là tout de suite, même sans le site. Sans plan, [prete] reste null : les pages montrent leurs tuiles.
 */
object PlanMaquette {
    /** La maquette, construite et sa lumière du jour calculée. */
    var prete by mutableStateOf<MaquettePrete?>(null)
        private set
    /** Le site laisse cet appareil placer les lampes et les meubles (« Placer », croquis 208). */
    var modifiable by mutableStateOf(false)
        private set
    /** La révision du plan montré : le site refuse d'écraser un plan plus récent. */
    var rev = ""
        private set
    private var plan: PlanMaison? = null
    private var luA = 0L
    private var copieLue = false
    /** Un oubli passé pendant une lecture l'annule. */
    private var tour = 0
    private val verrou = Mutex()

    private fun fichier(ctx: Context) = File(File(ctx.filesDir, "maison"), "plan.json")

    /** Une page qui montre la maquette est regardée : la copie d'abord, puis le site (au plus toutes les 10 minutes, ou [toutDeSuite]). */
    suspend fun relis(ctx: Context, toutDeSuite: Boolean = false) = verrou.withLock {
        val app = ctx.applicationContext; val t = tour
        if (!copieLue) {
            copieLue = true
            withContext(Dispatchers.IO) { runCatching { fichier(app).takeIf { it.length() in 1..PlanMaison.TAILLE_MAX }?.readText() }.getOrNull()?.let(PlanMaison::lis) }?.let { l -> l.plan?.let { pose(it, t); if (t == tour) { rev = l.rev; modifiable = l.modifiable } } }
        }
        if (!toutDeSuite && System.currentTimeMillis() - luA < SuitePlan.RELIRE_MS) return@withLock
        val c = runCatching { House.client(app) }.getOrNull() ?: return@withLock
        val r = try { c.porte().appel("GET", SuitePlan.CHEMIN, null) } catch (e: CancellationException) { throw e } catch (_: Exception) { return@withLock }
        if (t != tour) return@withLock
        when (val s = SuitePlan.de(r.status, r.body)) {
            is SuitePlan.Voici -> { luA = System.currentTimeMillis(); pose(s.plan, t); if (t == tour) { rev = s.rev; modifiable = s.modifiable }; garde(app, s.texte) }
            SuitePlan.Aucun -> { luA = System.currentTimeMillis(); plan = null; prete = null; rev = ""; modifiable = false; garde(app, null) }
            SuitePlan.Garde -> {}
        }
    }

    private suspend fun pose(p: PlanMaison, t: Int) {
        if (p == plan) return
        // Une lampe déplacée ne refait pas les murs ; le plus simple reste de tout refaire, hors du fil de l'écran.
        val m = withContext(Dispatchers.Default) { MaquettePrete(p) }
        if (t == tour) { plan = p; prete = m }
    }

    /** Ce qui se pose sur la maquette, tel que le mur le nomme ; null : le site ne le dit pas. */
    suspend fun appareils(ctx: Context): List<Placable>? = appelle(ctx, "GET", Placer.APPAREILS, null)?.takeIf { it.status == 200 }?.let { Placer.lisAppareils(it.body) }

    /**
     * « Terminé » : [neuf] (déjà à l'écran dans [m], partie de [source] à la révision [depart]) devient le plan de la maison. Rend
     * null quand c'est fait, sinon ce qu'il faut dire ; rien n'a alors changé.
     */
    suspend fun enregistre(ctx: Context, m: MaquettePrete, neuf: PlanMaison, source: MaquettePrete, depart: String): String? = verrou.withLock {
        val t = tour
        // Relu entre-temps, et c'est le même plan : sa révision est la bonne.
        val r = appelle(ctx, "PUT", SuitePlan.CHEMIN, Placer.corps(neuf, if (prete === source) rev else depart).toByteArray())
        if (r?.status != 200) return@withLock Placer.refus(r?.status ?: 0)
        if (t == tour) { plan = neuf; prete = m; rev = Placer.revision(r.status, r.body) ?: ""; luA = 0L }
        null
    }

    private suspend fun appelle(ctx: Context, methode: String, chemin: String, corps: ByteArray?): work.igor.commun.Answer? =
        try { House.client(ctx.applicationContext)?.porte()?.appel(methode, chemin, corps) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    private suspend fun garde(app: Context, texte: String?) = withContext(Dispatchers.IO) {
        runCatching {
            val f = fichier(app)
            if (texte == null) f.delete()
            else if (Store(app).saved != null) {
                f.parentFile?.mkdirs()
                val t = File(f.parentFile, f.name + ".tmp")
                t.writeText(texte)
                if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }
            }
        }
    }

    /** « Oublier cet appareil » : rien n'en reste en mémoire ; le dossier de la copie est effacé avec celle de la maison. */
    fun oublie(ctx: Context) {
        tour++; plan = null; prete = null; rev = ""; modifiable = false; luA = 0L; copieLue = false
        runCatching { fichier(ctx.applicationContext).delete() }
    }
}

/** Dans une capture : la maquette à montrer (le plan inventé des essais). */
val LocalMaquettePrete = staticCompositionLocalOf<MaquettePrete?> { null }
/** Dans une capture : ce qui se place ; null : le plan ne se modifie pas. */
val LocalPlacables = staticCompositionLocalOf<List<Placable>?> { null }
