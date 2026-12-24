package work.igor.explorer.ecrans.bloc

import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import work.igor.commun.explorer.bloc.CleTuile
import work.igor.commun.explorer.bloc.MaillageBatiments
import work.igor.commun.explorer.bloc.TuileBatiments

/**
 * Les bâtiments du bloc : chaque tuile est lue une fois (sur le téléphone, sinon en ligne), montée hors du fil principal,
 * puis donnée aux dessins qui la demandent. Le réseau est ménagé : deux demandes à la fois, un plafond par ouverture
 * d'Explorer, une tuile refusée n'est redemandée qu'après un moment, une tuile gardée sert trente jours.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MagasinBatiments(
    private val portee: CoroutineScope,
    /** Les octets d'une tuile ; vide : aucun bâtiment ici ; null : pas de réponse, à redemander plus tard. */
    private val enLigne: suspend (CleTuile) -> ByteArray?,
    private val dossier: File?,
    private val fil: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(2),
    private val horloge: () -> Long = System::currentTimeMillis,
) {
    private val montes = LinkedHashMap<CleTuile, ByteBuffer>(16, 0.75f, true)
    private var poids = 0L
    private val enRoute = HashSet<CleTuile>()
    private val attendre = HashMap<CleTuile, Long>()
    private val guichets = ArrayList<Guichet>()
    private var demandes = 0

    /** Un dessin et ce qu'il attend ; [prevenir] : une tuile est prête (appelé hors du fil principal). */
    inner class Guichet internal constructor(private val prevenir: () -> Unit) : DessinBloc.TuilesPretes {
        internal var voulues: List<CleTuile> = emptyList()
        internal val donnees = LinkedHashSet<CleTuile>()
        internal val pretes = ArrayDeque<CleTuile>()
        internal fun previens() = prevenir()

        override fun prochain(): Pair<CleTuile, ByteBuffer>? = synchronized(this@MagasinBatiments) {
            var r: Pair<CleTuile, ByteBuffer>? = null
            while (r == null) {
                val k = pretes.removeFirstOrNull() ?: break
                val o = montes[k]
                if (o == null || k !in voulues) donnees -= k else r = k to o.duplicate().order(o.order())
            }
            r
        }

        override fun utiles(cles: List<CleTuile>) {
            val neuves = synchronized(this@MagasinBatiments) {
                if (cles == voulues) return
                voulues = cles
                // Le dessin garde les dernières tuiles montées : passé ce nombre, une ancienne est à redonner.
                val aDonner = cles.filter { it !in donnees }
                for (k in aDonner) if (k in montes) { donnees += k; pretes += k }
                val n = donnees.size - DessinBloc.TUILES_MAX
                if (n > 0) donnees.filter { it !in cles }.take(n).forEach { donnees -= it }
                aDonner.filter { it !in montes }
            }
            neuves.forEach(::demande)
        }
        /** Le contexte graphique est reparti de zéro : tout est à redonner. */
        fun recommence() = synchronized(this@MagasinBatiments) { donnees.clear(); pretes.clear(); voulues = emptyList() }
        fun ferme() = synchronized(this@MagasinBatiments) { guichets -= this; Unit }
    }

    fun guichet(prevenir: () -> Unit): Guichet = Guichet(prevenir).also { synchronized(this) { guichets += it } }

    private fun demande(k: CleTuile) {
        synchronized(this) { if (k in enRoute || k in montes || (attendre[k] ?: 0) > horloge()) return; enRoute += k }
        portee.launch(fil) {
            // Le temps d'arriver ici, la vue est peut-être déjà ailleurs.
            val utile = synchronized(this@MagasinBatiments) { guichets.any { k in it.voulues } }
            val o = if (!utile) null else try { monte(k) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Throwable) { null }
            val qui = synchronized(this@MagasinBatiments) {
                enRoute -= k
                if (o == null) { if (utile) attendre[k] = horloge() + REPOS_MS; return@launch }
                montes[k] = o; poids += o.capacity()
                val g = guichets.filter { k in it.voulues && k !in it.donnees }
                g.forEach { it.donnees += k; it.pretes += k }
                val i = montes.entries.iterator()
                while (poids > OCTETS_MAX && i.hasNext()) { val e = i.next(); if (guichets.none { e.key in it.pretes }) { poids -= e.value.capacity(); i.remove() } }
                g
            }
            qui.forEach { it.previens() }
        }
    }

    private suspend fun monte(k: CleTuile): ByteBuffer? {
        val lue = garde(k)
        val m = lue?.let { runCatching { MaillageBatiments.fabrique(TuileBatiments.lis(it)) }.getOrNull() } ?: run {
            synchronized(this) { if (demandes >= DEMANDES_MAX) return null; demandes++ }
            val o = enLigne(k) ?: return null
            MaillageBatiments.fabrique(TuileBatiments.lis(o)).also { range(k, o) }
        }
        return Gl.octets(m.size * 2).also { it.asShortBuffer().put(m) }
    }

    private fun fichier(k: CleTuile) = dossier?.let { File(it, "${k.x}-${k.y}.mvt") }
    private fun garde(k: CleTuile): ByteArray? = runCatching { fichier(k)?.takeIf { it.isFile && horloge() - it.lastModified() in 0..GARDE_MS }?.readBytes() }.getOrNull()
    private fun range(k: CleTuile, o: ByteArray) { runCatching {
        val f = fichier(k) ?: return; dossier!!.mkdirs()
        val t = File(dossier, f.name + ".tmp"); t.writeBytes(o); if (!t.renameTo(f)) t.delete()
        if (demandes % 40 == 1) menage()
    } }
    /** Les plus vieilles tuiles partent quand le dossier est trop gros. */
    private fun menage() {
        val l = dossier?.listFiles()?.sortedByDescending { it.lastModified() } ?: return; var n = 0L
        for (f in l) { n += f.length(); if (n > DISQUE_MAX || horloge() - f.lastModified() > GARDE_MS) f.delete() }
    }

    companion object {
        const val DEMANDES_MAX = 2_000
        private const val REPOS_MS = 30_000L
        private const val GARDE_MS = 30L * 24 * 3600 * 1000
        private const val DISQUE_MAX = 60L * 1024 * 1024
        private const val OCTETS_MAX = 24L * 1024 * 1024
    }
}
