package work.igor.telephone.musique

import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import work.igor.commun.musique.MusiqueParIgor
import work.igor.telephone.Store
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.TypeMusique

/**
 * « Ouvrir avec Igor » : un morceau reconnu se joue par Music Assistant, dans la page Musique, au lieu de l'application
 * Deezer. Par son numéro Deezer (revalidé), sinon cherché par son artiste et son titre.
 */
object OuvrirAvecIgor {
    /** Le titre à jouer ; null : ni numéro ni nom. */
    fun titre(numero: String?, titre: String?, artiste: String?): ElementMusique? {
        val nom = titre?.trim()?.take(160).orEmpty(); val n = MusiqueParIgor.numeroDeezer(numero)
        if (n == null && nom.isEmpty()) return null
        return ElementMusique(if (n != null) "deezer://track/$n" else "", TypeMusique.Titre, nom.ifEmpty { "Morceau reconnu" }, artiste?.trim()?.take(160)?.ifEmpty { null })
    }
    fun recherche(x: ElementMusique): String = listOfNotNull(x.artiste, x.nom).joinToString(" ").take(80)

    /** Ce que la page Musique doit jouer en s'ouvrant. Gardé ici, jamais dans l'intention : une autre application ne peut rien y mettre. */
    val demande = MutableStateFlow<Demande?>(null)

    /** [a] : l'heure du toucher (horloge du téléphone allumé). Le verrou refusé, un morceau d'il y a une heure ne part plus. */
    class Demande(val titre: ElementMusique, val a: Long) { fun fraiche(maintenant: Long): Boolean = maintenant - a in 0..FRAICHE_MS }
    const val FRAICHE_MS = 60_000L

    /** Joue [x] là où est la musique ; ce qui l'empêche est dit dans [EtatMusique.avis]. */
    suspend fun joue(m: MusiqueTelephone, x: ElementMusique) {
        val c = m.client ?: return; val e = m.etat; val p = m.partout
        if (p != null) { if (p.vue == null) p.litVue(e); if (!p.ancien && !p.avantDeJouer(e)) return }
        joue(c, e, x)
    }

    private suspend fun joue(c: ClientMusique, e: EtatMusique, x: ElementMusique) {
        val t = if (x.uri.isNotEmpty()) x else when (val r = c.cherche(recherche(x), TypeMusique.Titre)) {
            is ReponseMusique.Refus -> { e.avis = r.phrase; return }
            is ReponseMusique.Ok -> r.valeur.titres.firstOrNull() ?: run { e.avis = "Morceau introuvable : ${x.nom}"; return }
        }
        e.joue(c, t)
    }

    /** Sur l'autoradio, qui ne commande que lui-même : [c] est son client à lui. Rend ce qui a empêché le morceau de partir. */
    suspend fun joueIci(c: ClientMusique, x: ElementMusique): String? { val e = EtatMusique(); joue(c, e, x); return e.avis }

    fun ouvreIci(ctx: Context, c: ClientMusique, numero: String?) { titre(numero, null, null)?.let { x -> portee.launch { joueIci(c, x)?.let { dit(ctx, it) } } } }
    private fun dit(ctx: Context, mot: String) = Toast.makeText(ctx.applicationContext, mot, Toast.LENGTH_LONG).show()

    /** Ouvre la page Musique et y joue le morceau ; sur un appareil sans elle, le morceau part seul. */
    fun ouvre(ctx: Context, numero: String?, titre: String? = null, artiste: String? = null): Boolean {
        val x = titre(numero, titre, artiste) ?: return false; val s = Store(ctx.applicationContext)
        if (!ReglesAppMusique.ici(s.saved != null, s.role, s.vues)) { portee.launch { val m = MusiqueTelephone.duSite(ctx); joue(m, x); m.etat.avis?.let { dit(ctx, it) } }; return true }
        demande.value = Demande(x, SystemClock.elapsedRealtime())
        return runCatching { ctx.startActivity(MusiqueActivity.intention(ctx)) }.isSuccess
    }
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main)
}
