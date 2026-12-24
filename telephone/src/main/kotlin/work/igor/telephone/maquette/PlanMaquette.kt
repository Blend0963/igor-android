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
    private var plan: PlanMaison? = null
    private var luA = 0L
    private var copieLue = false
    /** Un oubli passé pendant une lecture l'annule. */
    private var tour = 0
    private val verrou = Mutex()

    private fun fichier(ctx: Context) = File(File(ctx.filesDir, "maison"), "plan.json")

    /** Une page qui montre la maquette est regardée : la copie d'abord, puis le site (au plus toutes les 10 minutes). */
    suspend fun relis(ctx: Context) = verrou.withLock {
        val app = ctx.applicationContext; val t = tour
        if (!copieLue) {
            copieLue = true
            withContext(Dispatchers.IO) { runCatching { fichier(app).takeIf { it.length() in 1..PlanMaison.TAILLE_MAX }?.readText() }.getOrNull()?.let(PlanMaison::lis)?.plan }?.let { pose(it, t) }
        }
        if (System.currentTimeMillis() - luA < SuitePlan.RELIRE_MS) return@withLock
        val c = runCatching { House.client(app) }.getOrNull() ?: return@withLock
        val r = try { c.porte().appel("GET", SuitePlan.CHEMIN, null) } catch (e: CancellationException) { throw e } catch (_: Exception) { return@withLock }
        if (t != tour) return@withLock
        when (val s = SuitePlan.de(r.status, r.body)) {
            is SuitePlan.Voici -> { luA = System.currentTimeMillis(); pose(s.plan, t); garde(app, s.texte) }
            SuitePlan.Aucun -> { luA = System.currentTimeMillis(); plan = null; prete = null; garde(app, null) }
            SuitePlan.Garde -> {}
        }
    }

    private suspend fun pose(p: PlanMaison, t: Int) {
        if (p == plan) return
        // Une lampe déplacée ne refait pas les murs ; le plus simple reste de tout refaire, hors du fil de l'écran.
        val m = withContext(Dispatchers.Default) { MaquettePrete(p) }
        if (t == tour) { plan = p; prete = m }
    }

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
        tour++; plan = null; prete = null; luA = 0L; copieLue = false
        runCatching { fichier(ctx.applicationContext).delete() }
    }
}

/** Dans une capture : la maquette à montrer (le plan inventé des essais). */
val LocalMaquettePrete = staticCompositionLocalOf<MaquettePrete?> { null }
