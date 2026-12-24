package work.igor.telephone.page205

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import work.igor.commun.coeur.EtatRappel
import work.igor.commun.coeur.Frequence
import work.igor.commun.coeur.Ou
import work.igor.commun.coeur.Rappel
import work.igor.telephone.coeur.FeuilleRappel
import work.igor.telephone.coeur.Heures
import work.igor.telephone.coeur.RappelsActions
import work.igor.telephone.coeur.RappelsEtat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/*
 * ===== Rappels (croquis 205) =====
 * Le prochain rappel en grand, ce qu'on peut en faire tout de suite ; à côté, ceux qui suivent. Toucher un rappel ouvre son
 * menu (modifier, essayer, suspendre, supprimer), comme avant.
 */

private val FR = Locale.FRENCH
private fun hhmm(t: Long, zone: ZoneId) = Instant.ofEpochMilli(t).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) }
private fun heureDite(t: Long, zone: ZoneId) = Instant.ofEpochMilli(t).atZone(zone).let { if (it.minute == 0) "${it.hour} h" else "${it.hour} h %02d".format(it.minute) }

/** « demain », « vendredi », « le 8 janvier », « tous les samedis » : le jour d'un rappel, sans son heure. */
internal fun jourDeRappel(r: Rappel, maintenant: Long, zone: ZoneId): String {
    val z = Instant.ofEpochMilli(r.quand).atZone(zone)
    fun nom(j: Int) = java.time.DayOfWeek.of(j).getDisplayName(TextStyle.FULL, FR)
    r.repete?.let { rep ->
        return when (rep.tous) {
            Frequence.JOUR -> "tous les jours"
            Frequence.MOIS -> "chaque mois, le ${z.dayOfMonth}"
            Frequence.SEMAINE -> rep.jours.ifEmpty { listOf(z.dayOfWeek.value) }.sorted().let { j ->
                if (j == listOf(1, 2, 3, 4, 5)) "du lundi au vendredi" else if (j.size == 7) "tous les jours" else "tous les " + j.joinToString(", ") { nom(it) + "s" }
            }
        }
    }
    val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate(); val d = z.toLocalDate()
    return when {
        d == auj -> if (z.hour >= 18) "ce soir" else "aujourd'hui"
        d == auj.plusDays(1) -> "demain"
        d.isAfter(auj) && d.isBefore(auj.plusDays(7)) -> d.dayOfWeek.getDisplayName(TextStyle.FULL, FR)
        else -> "le " + d.format(DateTimeFormatter.ofPattern(if (d.year == auj.year) "d MMMM" else "d MMMM yyyy", FR))
    }
}

/** « Ce soir à 21 h, dans 1 h 28 ». */
internal fun quandSonne(r: Rappel, maintenant: Long, zone: ZoneId): String {
    val une = r.copy(repete = null)
    val min = (r.quand - maintenant + 59_999) / 60_000
    val dans = when { min <= 0 -> null; min < 60 -> "dans $min min"; min < 24 * 60 -> "dans ${min / 60} h" + if (min % 60 > 0) " %02d".format(min % 60) else ""; else -> null }
    return (listOfNotNull(jourDeRappel(une, maintenant, zone) + " à " + heureDite(r.quand, zone), dans).joinToString(", ")).replaceFirstChar { it.uppercase() }
}

/** Où il sonne, en une phrase. */
internal fun ouSonne(l: List<Ou>): String {
    val dit = listOfNotNull(if (Ou.MAISON in l) "Igor le dira à voix haute à la maison" else null, if (Ou.TELEPHONE in l) "vos téléphones sonneront" else null, if (Ou.AUTORADIO in l) "l'autoradio le dira en voiture" else null)
    return if (dit.isEmpty()) "" else (if (dit.size == 1) dit[0] else dit.dropLast(1).joinToString(", ") + " et " + dit.last()).replaceFirstChar { it.uppercase() } + "."
}

private const val MONTRES = 8

@Composable
fun PageRappels(e: RappelsEtat, a: RappelsActions, maintenant: Long, zone: ZoneId) {
    val l = e.rappels
    val vivants = l.orEmpty().filter { it.etat != EtatRappel.PASSE }.sortedBy { it.quand }
    val prochain = vivants.firstOrNull { it.etat == EtatRappel.ACTIF }
    var tous by rememberSaveable { mutableStateOf(false) }
    var passes by rememberSaveable { mutableStateOf(false) }
    PageObjet(objet = {
        when {
            l == null && e.probleme != null -> CarteFeuille { Souci(e.probleme, a.onActualiser) }
            l == null -> CarteFeuille { Text("Lecture…", style = mots(26, Tons.pale)) }
            prochain == null -> PageVide("Aucun rappel à venir", "Dites-le à Igor : « rappelle-moi demain à 10 h d'appeler le plombier », ou créez-le ici.")
            else -> CarteFeuille {
                Phrase(quandSonne(prochain, maintenant, zone), prochain.texte, listOfNotNull(ouSonne(prochain.ou).ifEmpty { null }, prochain.repete?.let { "Il revient ${jourDeRappel(prochain, maintenant, zone)}." }).joinToString(" "))
                Pilules(Modifier.padding(top = 24.u)) {
                    // Un rappel qui revient ne se finit pas : il se règle, ou se suspend.
                    if (prochain.repete == null) {
                        Pilule("C'est fait", ton = TonPilule.FORT, actif = !e.occupe) { a.onFait(prochain.id) }
                        Pilule("Plus tard", actif = !e.occupe) { a.onFeuille(FeuilleRappel.PlusTard(prochain.id)) }
                    } else {
                        Pilule("Modifier", actif = !e.occupe) { a.onModifier(prochain.id) }
                        Pilule("Suspendre", actif = !e.occupe) { a.onSuspendre(prochain.id, true) }
                    }
                }
                e.noteDe(prochain)?.let { n -> Discret("Note : $n", Modifier.padding(top = 10.u)) { a.onNote(prochain.note!!) } }
            }
        }
    }) {
        e.dit?.let { Text(it, style = mots(24, Tons.ambre)) }
        if (l != null && e.probleme != null) Text(e.probleme, style = mots(24, Tons.ambre))
        val suite = vivants.filter { it != prochain }
        if (suite.isNotEmpty()) Carte("Ensuite") { (if (tous) suite else suite.take(MONTRES)).forEachIndexed { i, r -> LigneRappel205(r, e, a, maintenant, zone, i == 0) } }
        val finis = l.orEmpty().filter { it.etat == EtatRappel.PASSE }.sortedByDescending { it.passeA ?: it.quand }
        if (passes && finis.isNotEmpty()) Carte("Passés") { finis.take(50).forEachIndexed { i, r -> LigneRappel205(r, e, a, maintenant, zone, i == 0) } }
        Discrets {
            Discret("Nouveau rappel", onClick = a.onNouveau)
            // Le menu du prochain (modifier, essayer, suspendre, supprimer), hors de sa carte : elle reste celle du croquis.
            if (prochain != null) Discret("Régler le prochain") { a.onFeuille(FeuilleRappel.Menu(prochain.id)) }
            if (!tous && suite.size > MONTRES) Discret("Tous les rappels (${suite.size})") { tous = true }
            if (finis.isNotEmpty()) Discret(if (passes) "Cacher les passés" else "Passés") { passes = !passes }
        }
    }
}

@Composable
private fun LigneRappel205(r: Rappel, e: RappelsEtat, a: RappelsActions, maintenant: Long, zone: ZoneId, premiere: Boolean) {
    val passe = r.etat == EtatRappel.PASSE; val suspendu = r.etat == EtatRappel.SUSPENDU
    val sous = listOfNotNull(if (passe) "sonné " + Heures.court(r.passeA ?: r.quand, maintenant, zone) else jourDeRappel(r, maintenant, zone), if (suspendu) "suspendu" else null, if (r.commun) "commun" else null,
        e.noteDe(r)?.let { "note : $it" }).joinToString(" · ")
    val ouvre = { a.onFeuille(FeuilleRappel.Menu(r.id)) }
    LigneTouche(Traits205.cloche, r.texte, sous, if (passe) null else hhmm(r.quand, zone), if (passe || suspendu) Tons.gris else Tons.ambre, premiere, if (suspendu) Tons.ambre else Tons.pale, onLong = ouvre, onClick = ouvre)
}
