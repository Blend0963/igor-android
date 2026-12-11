package work.igor.telephone.coeur

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import work.igor.commun.coeur.Attente
import work.igor.commun.coeur.ClientNotes
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.SuiteVersions
import java.util.concurrent.atomic.AtomicInteger

/**
 * La file des notes rejouée sans la page (application sans la maison, 11 décembre 2026) : au retour de la maison, ce
 * qui a été noté hors ligne part sans attendre qu'on rouvre les notes. Si la page est ouverte, c'est elle qui rejoue
 * (elle tient l'état) : rien n'est fait ici. Le verrou est partagé avec la page pour la lecture et l'écriture de la
 * copie : jamais deux rejeux de la même file.
 */
internal object RejeuNotes {
    val verrou = Mutex()
    val pagesOuvertes = AtomicInteger(0)

    suspend fun rejoue(ctx: Context) = withContext(Dispatchers.IO) {
        verrou.withLock {
            if (pagesOuvertes.get() > 0) return@withLock
            val (copie, file) = CopieNotes.lis(ctx)
            if (file.attente.isEmpty()) return@withLock
            var notes: List<Note>? = copie
            fun avec(n: Note) { notes = (notes ?: emptyList()).filter { it.id != n.id } + n }
            val suite = SuiteVersions()
            appelCoeur(ctx) { c ->
                val cl = ClientNotes(c.porte())
                file.rejoue { a ->
                    when (a) {
                        is Attente.Cree -> avec(cl.cree(a.note).first)
                        is Attente.Envoie -> {
                            val base = suite.base(a.id, a.base)
                            val env = cl.envoie(a.id, a.corps, base)
                            suite.recu(a.id, base, env.note.version)
                            avec(env.note)
                            env.copie?.let(::avec)
                        }
                        is Attente.Ops -> {
                            val n = cl.ops(a.id, a.ops).note
                            suite.recu(a.id, null, n.version)
                            avec(n)
                        }
                    }
                }
            }.onSuccess { r -> if (work.igor.telephone.Store(ctx).saved != null) CopieNotes.ecris(ctx, notes, r.reste) }
        }
    }
}
