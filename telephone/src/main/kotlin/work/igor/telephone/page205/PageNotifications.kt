package work.igor.telephone.page205

import work.igor.telephone.VueDuTableau
import work.igor.telephone.cards.AnyCard
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import work.igor.commun.JournalCard
import work.igor.commun.JournalRow
import work.igor.commun.NotificationsCard
import work.igor.commun.SentRow
import work.igor.commun.View
import work.igor.commun.journalLook
import work.igor.commun.notificationsLook
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.cards.MarkdownText
import work.igor.telephone.cards.dataOf
import work.igor.telephone.cards.rememberRead
import work.igor.telephone.coeur.Feuille
import work.igor.telephone.coeur.TitreFeuille
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * ===== Notifications (croquis 205) =====
 * Le dernier message d'Igor en grand, tant qu'on ne l'a pas vu ; à côté, les autres, par jour. Toucher un message l'ouvre en
 * entier (ses liens répondent). « C'est vu » se garde sur ce téléphone.
 */

internal fun jourDe(r: SentRow, zone: ZoneId): LocalDate? = r.at?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }

/** « À l'instant », « Il y a cinq minutes », « À 17:30 », « Hier à 22:10 ». */
internal fun ilYA(r: SentRow, maintenant: Long, zone: ZoneId): String {
    val t = r.at ?: return r.time
    val min = (maintenant - t) / 60_000
    val mots = listOf("", "une minute", "deux minutes", "trois minutes", "quatre minutes", "cinq minutes", "six minutes", "sept minutes", "huit minutes", "neuf minutes", "dix minutes")
    val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    return when {
        min in -1..0 -> "À l'instant"
        min in 1..10 -> "Il y a ${mots[min.toInt()]}"
        min in 11..59 -> "Il y a $min minutes"
        jourDe(r, zone) == auj -> "À ${r.time}"
        jourDe(r, zone) == auj.minusDays(1) -> "Hier à ${heure(t, zone)}"
        else -> "Le ${r.time}"
    }
}
private fun heure(t: Long, zone: ZoneId) = Instant.ofEpochMilli(t).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) }

/** Un message sans titre se nomme par sa première ligne. */
internal fun titreDe(r: SentRow): String = r.title.ifBlank { simple(r.message).lineSequence().firstOrNull()?.take(120).orEmpty().ifBlank { "Notification" } }
private fun simple(t: String) = motsSimples(t).replace("**", "")
private fun suiteDe(r: SentRow): String = if (r.title.isBlank()) simple(r.message).lineSequence().drop(1).joinToString(" ") else simple(r.message)

/** Le dernier message vu : son instant et rien d'autre (jamais son texte). */
private object NotifVues {
    private fun p(c: Context) = c.getSharedPreferences("igor-notifications", Context.MODE_PRIVATE)
    fun lis(c: Context) = p(c).getLong("vu", 0)
    fun garde(c: Context, t: Long) = p(c).edit().putLong("vu", t).apply()
}

@Composable
internal fun VueNotifications(vue: View, env: CardEnv) {
    val ctx = LocalContext.current
    val carte = vue.columns.flatten().filterIsInstance<NotificationsCard>().firstOrNull()
    // Une vue de ce nom sans la carte des messages : telle quelle.
    if (carte == null) { PageExistante { VueDuTableau(vue, env, false) }; return }
    val journal = vue.columns.flatten().filterIsInstance<JournalCard>().firstOrNull()
    val autres = vue.columns.flatten().filter { it !== carte && it !== journal }
    val r = rememberRead("notif:${carte.limit}", 60_000, env) { it.read("nives.notifications", dataOf("limit" to carte.limit)) }
    val now = env.now(); val maintenant = now.toInstant().toEpochMilli()
    val l = remember(r.value, maintenant / 60_000) { notificationsLook(r.value, maintenant, now.zone) }
    var vu by remember { mutableStateOf(NotifVues.lis(ctx)) }
    PageNotifications(if (r.value == null) null else l, vu, { vu = it; NotifVues.garde(ctx, it) }, env, maintenant, now.zone) {
        journal?.let { j ->
            val lu = rememberRead("journal:${j.limit}", 60_000, env) { it.read("nives.journal", dataOf("limit" to j.limit)) }
            JournalIgor(lu.value?.let { x -> journalLook(x, env.states, maintenant, now.zone).rows.take(j.limit) })
        }
        // Ce que la vue montre d'autre garde sa place, en dessous, dans son dessin.
        if (autres.isNotEmpty()) BoxWithConstraints(Modifier.fillMaxWidth()) {
            val large = maxWidth
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { autres.forEach { c -> AnyCard(c, env, large) } }
        }
    }
}

private const val AVANT_MONTRES = 12
private const val JOURNAL_MONTRES = 5

/** Ce qu'Igor a entendu et fait : la phrase, sa réponse, l'heure ; toucher une ligne montre le détail. null : pas encore lu. */
@Composable
fun JournalIgor(l: List<JournalRow>?) {
    var ouvert by remember { mutableStateOf<JournalRow?>(null) }
    var tout by rememberSaveable { mutableStateOf(false) }
    if (l.isNullOrEmpty()) return
    Carte("Demandes à Igor") {
        (if (tout) l else l.take(JOURNAL_MONTRES)).forEachIndexed { i, j ->
            val echec = j.failures.isNotEmpty()
            LigneTouche(Traits205.bulle, j.words, (j.answer ?: j.chips.joinToString(", ")).replace("\n", " ").ifBlank { if (echec) "Échec" else null }, j.time, if (echec) Tons.rouge else Tons.gris, i == 0) { ouvert = j }
        }
    }
    if (!tout && l.size > JOURNAL_MONTRES) Discrets { Discret("Toutes (${l.size})") { tout = true } }
    ouvert?.let { j ->
        Feuille({ ouvert = null }) {
            TitreFeuille(j.words, listOf(j.time, j.badge).filter { it.isNotBlank() }.joinToString(" · "))
            j.answer?.let { Text(it, style = mots(26, Tons.clair)) }
            j.chips.forEach { Text(it, style = mots(23, Tons.pale), modifier = Modifier.padding(top = 10.u)) }
            j.failures.forEach { Text(it, style = mots(23, Tons.rouge), modifier = Modifier.padding(top = 10.u)) }
        }
    }
}

@Composable
fun PageNotifications(l: List<SentRow>?, vu: Long, onVu: (Long) -> Unit, env: CardEnv, maintenant: Long, zone: ZoneId, suite: @Composable () -> Unit = {}) {
    var ouvert by remember { mutableStateOf<SentRow?>(null) }
    var toutes by rememberSaveable { mutableStateOf(false) }
    val une = l?.firstOrNull()?.takeIf { (it.at ?: Long.MAX_VALUE) > vu }
    PageObjet(objet = {
        when {
            l == null -> CarteFeuille { Text("Lecture…", style = mots(26, Tons.pale)) }
            l.isEmpty() -> PageVide("Aucune notification", "Ce qu'Igor vous envoie s'inscrit ici.")
            une != null -> CarteFeuille(onClick = { ouvert = une }) {
                Phrase(ilYA(une, maintenant, zone), titreDe(une), suiteDe(une).replace("\n", " "))
                Pilules(Modifier.padding(top = 24.u)) { Pilule("C'est vu", ton = TonPilule.FORT) { onVu(une.at ?: maintenant) }; Pilule("Revoir") { ouvert = une } }
            }
            else -> {
                val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate(); val n = l.count { jourDe(it, zone) == auj }
                CarteFeuille { Phrase("Notifications", "Tout est vu", if (n == 0) "Rien aujourd'hui." else if (n == 1) "Une seule aujourd'hui." else "$n aujourd'hui.") }
            }
        }
    }) {
        val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val autres = l.orEmpty().filter { it !== une }
        val jour = autres.filter { jourDe(it, zone) == auj }; val hier = autres.filter { jourDe(it, zone) == auj.minusDays(1) }
        val avant = autres.filter { it !in jour && it !in hier }
        @Composable fun paquet(nom: String, p: List<SentRow>, quand: (SentRow) -> String) { if (p.isNotEmpty()) Carte(nom) { p.forEachIndexed { i, x -> LigneNotif(x, quand(x), i == 0) { ouvert = x } } } }
        paquet("Aujourd'hui", jour) { it.time }
        paquet("Hier", hier) { it.at?.let { t -> heure(t, zone) } ?: it.time }
        paquet("Avant", if (toutes) avant else avant.take(AVANT_MONTRES)) { it.at?.let { t -> Instant.ofEpochMilli(t).atZone(zone).toLocalDate().let { d -> "${d.dayOfMonth}/${"%02d".format(d.monthValue)}" } } ?: "" }
        if (!toutes && avant.size > AVANT_MONTRES) Discrets { Discret("Toutes (${l.orEmpty().size})") { toutes = true } }
        suite()
    }
    ouvert?.let { x -> Feuille({ ouvert = null }) { TitreFeuille(titreDe(x), listOf(ilYA(x, maintenant, zone), x.channel).filter { it.isNotBlank() }.joinToString(" · ")); MarkdownText(x.message, env, 15) } }
}

@Composable
private fun LigneNotif(r: SentRow, quand: String, premiere: Boolean, onClick: () -> Unit) {
    val (t, c) = traitDeNotif(r)
    LigneTouche(t, titreDe(r), suiteDe(r).replace("\n", " "), quand, c, premiere, onClick = onClick)
}

/** Le dessin d'un message, d'après ses propres mots : rien d'autre ne dit de quoi il parle. */
internal fun traitDeNotif(r: SentRow): Pair<Trait205, Color> {
    val t = (r.title + " " + r.message).lowercase()
    return when {
        listOf("mise à jour", "à jour", "version").any { it in t } -> Traits205.arrivee to Tons.gris
        listOf("alarme", "intrusion", "porte", "fenêtre", "serrure").any { it in t } -> Traits205.bouclier to Tons.ambre
        listOf("pluie", "vigilance", "orage", "météo").any { it in t } -> Traits205.pluie to Tons.bleu
        listOf("appareil", "maison", "batterie", "pile").any { it in t } -> Traits205.maison to Tons.sarcelle
        else -> Traits205.cloche to Tons.ambre
    }
}
