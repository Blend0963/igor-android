package work.igor.telephone.widgets

import androidx.glance.action.Action
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.telephone.AgendaB
import work.igor.telephone.EtatWidgetAgenda
import work.igor.telephone.FormeWidget
import work.igor.telephone.WidgetAgendaChoix
import work.igor.telephone.coeur.GrilleAgenda
import work.igor.telephone.widgets.Toile.Graisse.FINE
import work.igor.telephone.widgets.Toile.Graisse.MOYENNE
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.min

/** Ce qu'ouvre chaque toucher du widget Agenda. */
interface TouchersAgenda {
    fun agenda(): Action
    fun nouveau(): Action
    fun rendezVous(o: OccurrenceAgenda): Action
    fun jour(j: LocalDate): Action
}

/**
 * Le dessin du widget Agenda (croquis 186, planche B), une composition par taille : aujourd'hui en rouge plein, un point
 * par rendez-vous à la couleur de son calendrier, jamais une ligne coupée ni un vide en bas.
 */
internal class PeintureAgenda(private val t: Toile, private val d: EtatWidgetAgenda.Pret, private val maintenant: Long, choisi: LocalDate?, private val touche: TouchersAgenda) {
    private val zone = d.zone()
    private val l = d.visibles()
    private val aujourdhui = WidgetAgendaChoix.jour(maintenant, zone)
    private val forme = WidgetAgendaChoix.forme(t.largeur, t.hauteur)
    private val enCours = AgendaB.enCours(l, maintenant)
    private val prochain = WidgetAgendaChoix.prochain(l, maintenant, zone)
    private val oeil = AgendaB.oeil(l, maintenant, zone, d::couleur).toInt()
    /** Le jour touché, tant qu'il est dans la grille affichée. */
    private val choisi = choisi?.takeIf {
        when (forme) {
            FormeWidget.SEMAINE, FormeWidget.GRAND -> it in GrilleAgenda.semaine(aujourdhui)
            FormeWidget.TRES_GRAND -> it.month == aujourdhui.month && it.year == aujourdhui.year
            else -> false
        }
    }
    private val x = CompositionVivant.MARGE
    private val large = t.largeur - 2 * x
    private val bas = t.hauteur - CompositionVivant.MARGE

    fun peins() = when (forme) {
        FormeWidget.PETIT -> petit()
        FormeWidget.MOYEN -> moyen()
        FormeWidget.SEMAINE, FormeWidget.GRAND, FormeWidget.TRES_GRAND -> haut()
    }

    // — 2 × 2 : le prochain, puis le suivant —

    private fun petit() {
        t.touche(0f, 0f, t.largeur, t.hauteur, prochain?.let(::description) ?: "Agenda, rien de prévu", prochain?.let(touche::rendezVous) ?: touche.agenda())
        val o = prochain
        val basse = t.hauteur < 120f
        // (Une cellule de haut : tout doit tenir dans 50 dp.)
        val y0 = if (basse) (t.hauteur - 42f) / 2 else x
        t.oeil(x, y0, oeil)
        if (o == null) {
            t.texteAu("Rien de prévu", x + 28f, y0 + 10f, 16f, g = MOYENNE, max = large - 28f)
            t.texte(jourLong(aujourdhui), x, y0 + 40f, 13f, Toile.PALE, max = large)
            return
        }
        val quand = if (o.journee) "Journée" else if (o == enCours) "En cours" else heure(o.debut)
        val lh = t.texteAu(quand, x + 28f, y0 + 10f, 20f, g = MOYENNE, max = large - 28f)
        val relatif = AgendaB.relatif(o, maintenant, AgendaB.recent(d.nouveaux, o.id, maintenant), zone)
        if (basse) {
            t.texteAu(relatif, x + large, y0 + 10f, 13f, Toile.AMBRE, max = large - 28f - lh - 10f, ancre = 1f)
            t.texte(o.titre, x, y0 + 37f, 16f, g = MOYENNE, max = large)
            return
        }
        val n = min(2, t.lignes(o.titre, large, 17f, MOYENNE))
        t.phrase(o.titre, x, y0 + 27f, large, 17f, n, g = MOYENNE)
        var y = y0 + 27f + CompositionVivant.hauteurTexte(n, 17f)
        t.texte(relatif, x, y + 14f, 13f, Toile.AMBRE, max = large)
        y += 24f
        AgendaB.avancement(o, maintenant)?.let { t.barre(x, y, large, 4f, it, d.couleur(o).toInt()); y += 12f }
        // Puis les suivants, autant qu'il en tient, posés en bas.
        val suivants = l.filter { it !== o && it.fin > maintenant && !it.journee && it.debut >= o.debut }.sortedBy { it.debut }.take(((bas - y - 6f) / 18f).toInt().coerceIn(0, 24))
            // En 2 × 2, la suite de la journée seulement ; sinon le premier d'un autre jour.
            .let { s -> if (t.hauteur >= 240f) s else s.filter { WidgetAgendaChoix.jour(it.debut, zone) == aujourdhui }.ifEmpty { s.take(1) } }
        if (suivants.isEmpty()) return
        var ys = bas - suivants.size * 18f
        t.trait(x, ys - 5f, large)
        suivants.forEachIndexed { i, s ->
            val j = WidgetAgendaChoix.jour(s.debut, zone)
            val jour = if (j == aujourdhui) "" else j.format(DateTimeFormatter.ofPattern("EEE d ", FR)).replace(".", "")
            t.texte((if (i == 0) "Puis " else "") + "$jour${heure(s.debut)} · ${s.titre}", x, ys + 14f, 13f, Toile.PALE, max = large)
            ys += 18f
        }
    }

    // — 4 × 2 : le jour en grand et les prochains —

    private fun moyen() {
        val milieu = t.hauteur / 2
        val k = ((t.hauteur - 32f) / 144f).coerceIn(0.75f, 1.15f)
        t.texte(aujourdhui.format(DateTimeFormatter.ofPattern("EEEE", FR)).uppercase(FR), x + 4f, milieu - 36f * k, 12.5f, Toile.ROUGE, MOYENNE, 84f, ecart = 0.08f)
        t.texte("${aujourdhui.dayOfMonth}", x + 2f, milieu + 13f * k, 58f * k, g = FINE)
        t.texte(aujourdhui.format(DateTimeFormatter.ofPattern("MMMM", FR)), x + 4f, milieu + 31f * k, 12.5f, Toile.PALE, max = 84f)
        val reste = WidgetAgendaChoix.duJour(l, aujourdhui, zone).count { it.fin > maintenant }
        t.texte(when (reste) { 0 -> "journée libre".takeIf { WidgetAgendaChoix.duJour(l, aujourdhui, zone).isEmpty() } ?: "fini"; else -> "$reste rendez-vous" }, x + 4f, milieu + 53f * k, 12.5f, max = 90f)
        t.touche(x, x, 86f, t.hauteur - 2 * x, jourLong(aujourdhui) + ", $reste rendez-vous", touche.agenda())
        val cx = x + 100f
        // Les prochains, quel que soit leur jour (dit sous le titre).
        val place = t.hauteur - 2 * x
        val n = ((place - WidgetAgendaChoix.BORDS) / WidgetAgendaChoix.LIGNE_MIN).toInt().coerceAtLeast(1)
        val suite = l.filter { it.fin > maintenant }.sortedWith(compareBy({ maxOf(WidgetAgendaChoix.jour(it.debut, zone), aujourdhui) }, { if (it.journee) 0 else 1 }, { it.debut })).take(n)
        carte(suite, cx, x, x + large - cx, place)
    }

    // — 4 × 3 et plus —

    private fun haut() {
        t.oeil(x, x, oeil)
        val vu = choisi ?: aujourdhui
        t.texte(jourLong(vu).uppercase(FR), x + 28f, x + 14.4f, 12f, Toile.PALE, MOYENNE, large - 72f, ecart = 0.06f)
        t.touche(0f, 4f, t.largeur - 60f, 40f, "Agenda, ${jourLong(vu)}", touche.agenda())
        t.carte(x + large - 28f, x - 4f, 28f, 28f, r = 14f)
        t.texteAu("+", x + large - 14f, x + 10.4f, 19f, ancre = 0.5f)
        t.touche(x + large - 38f, 0f, 48f, 46f, "Nouveau rendez-vous", touche.nouveau())
        var y = x + CompositionVivant.ENTETE + CompositionVivant.ECART
        val montreEnCours = enCours != null && choisi == null && forme != FormeWidget.TRES_GRAND
        when {
            forme == FormeWidget.TRES_GRAND -> y = mois(y) + CompositionVivant.ECART
            forme == FormeWidget.SEMAINE && montreEnCours -> Unit
            else -> y = semaine(y) + CompositionVivant.ECART
        }
        if (montreEnCours) {
            // En 4 × 3, le rendez-vous en cours prend la grande place (croquis) ; en 4 × 4, celle qu'il lui faut.
            val h = if (forme == FormeWidget.SEMAINE) ((bas - y) - 12f) * 0.64f else 112f
            enCours(enCours!!, y, h)
            y += h + CompositionVivant.ECART
        }
        cartes(WidgetAgendaChoix.cartes(l, maintenant, zone, bas - y, choisi, sans = if (montreEnCours) enCours?.id else null), y, montreEnCours)
    }

    private fun cartes(c: List<WidgetAgendaChoix.Carte>, y0: Float, apresEnCours: Boolean) {
        val titres = c.count { it.jour != null } * WidgetAgendaChoix.TITRE
        val lignes = c.sumOf { it.rdv.size.coerceAtLeast(1) }
        val pas = ((bas - y0 - titres - c.size * WidgetAgendaChoix.BORDS) / lignes)
        var y = y0
        c.forEachIndexed { i, k ->
            if (k.jour != null) {
                y += CompositionVivant.ECART
                val nom = if (k.jour == aujourdhui.plusDays(1)) "DEMAIN" else jourLong(k.jour).uppercase(FR)
                t.texte(nom, x + 4f, y + 10f, 12f, Toile.PALE, MOYENNE, large - 8f, ecart = 0.08f)
                y += WidgetAgendaChoix.TITRE - CompositionVivant.ECART
            }
            val h = if (i == c.lastIndex) bas - y else pas * k.rdv.size.coerceAtLeast(1) + WidgetAgendaChoix.BORDS
            val vide = when {
                choisi != null && choisi != aujourdhui -> "Rien de prévu"
                apresEnCours -> "Rien d'autre aujourd'hui"
                WidgetAgendaChoix.duJour(l, aujourdhui, zone).isEmpty() -> "Journée libre"
                else -> "Plus rien aujourd'hui"
            }
            carte(k.rdv, x, y, large, h, vide, titre = k.jour != null)
            y += h
        }
    }

    /** Une carte de rendez-vous, ses lignes à parts égales ; au-delà d'une belle hauteur de ligne, elles restent en haut. */
    private fun carte(l: List<OccurrenceAgenda>, x: Float, y: Float, w: Float, h: Float, vide: String = "Rien de prévu", titre: Boolean = false) {
        t.carte(x, y, w, h)
        if (l.isEmpty()) {
            t.texteAu(vide, x + 16f, y + h / 2, 15f, Toile.PALE, max = w - 32f)
            t.touche(x, y, w, h, vide, touche.agenda())
            return
        }
        val pas = min((h - WidgetAgendaChoix.BORDS) / l.size, LIGNE_MAX)
        val y0 = y + WidgetAgendaChoix.BORDS / 2
        l.forEachIndexed { i, o ->
            if (i > 0) t.trait(x + 14f, y0 + pas * i, w - 28f)
            ligne(o, x + 14f, y0 + pas * i, w - 28f, pas, titre)
        }
        val libre = h - WidgetAgendaChoix.BORDS - pas * l.size
        if (libre >= 34f) t.texteAu("Rien d'autre de prévu", x + 14f, y0 + pas * l.size + libre / 2, 13f, Toile.SOURD, max = w - 28f)
    }

    private fun ligne(o: OccurrenceAgenda, x: Float, y: Float, w: Float, h: Float, titre: Boolean) {
        val milieu = y + h / 2
        val couleur = d.couleur(o).toInt()
        val nouveau = AgendaB.recent(d.nouveaux, o.id, maintenant)
        t.pave(x, milieu - 16f, 3f, 32f, 1.5f, couleur)
        if (nouveau) t.contour(x - 8f, y + 3f, w + 16f, h - 6f, 12f, couleur)
        val hx = x + 15f
        if (o.journee) t.texteAu("Jour", hx, milieu, 14.5f, Toile.PALE, MOYENNE)
        else { t.texte(heure(o.debut), hx, milieu - 2.5f, 15.5f, g = MOYENNE); t.texte(heure(o.fin), hx, milieu + 14f, 12.5f, Toile.PALE) }
        val tx = hx + 50f
        val l = x + w - tx
        val cal = d.nomCalendrier(o)
        // Le délai seulement là où il sert : le prochain, un ajout, ou un autre jour quand la carte ne le dit pas.
        val autreJour = !titre && WidgetAgendaChoix.jour(o.debut, zone) > aujourdhui
        val proche = nouveau || (WidgetAgendaChoix.jour(o.debut, zone) <= aujourdhui && (o == prochain || o == enCours))
        val relatif = AgendaB.relatif(o, maintenant, nouveau, zone)
        val dit = when {
            choisi != null && choisi != aujourdhui -> ""
            o.journee -> if (autreJour) AgendaB.relatif(o.copy(journee = false), maintenant, false, zone) else "toute la journée"
            proche || autreJour -> relatif
            else -> ""
        }
        val a = AgendaB.avancement(o, maintenant)
        val m = if (a != null && h >= 50f) milieu - 3f else milieu
        if (cal.isEmpty() && dit.isEmpty()) t.texteAu(o.titre, tx, m, 15.5f, g = MOYENNE, max = l)
        else {
            t.texte(o.titre, tx, m - 2.5f, 15.5f, g = MOYENNE, max = l)
            val lc = if (cal.isEmpty()) 0f else t.texte(cal + if (dit.isEmpty()) "" else " · ", tx, m + 14f, 12.5f, Toile.PALE, max = l)
            t.texte(dit, tx + lc, m + 14f, 12.5f, if (proche && !o.journee) Toile.AMBRE else Toile.PALE, max = l - lc)
        }
        if (a != null && h >= 50f) t.barre(tx, y + h - 9f, l, 3f, a, couleur)
        t.touche(x - 14f, y, w + 28f, h, description(o), touche.rendezVous(o))
    }

    private fun enCours(o: OccurrenceAgenda, y: Float, h: Float) {
        val couleur = d.couleur(o).toInt()
        t.carte(x, y, large, h, Toile.melange(couleur, Toile.BOSSE_HAUT, 0.17f), Toile.melange(couleur, Toile.BOSSE_BAS, 0.07f), lisere = Toile.voile(couleur, 0.36f))
        val haut = 96f
        val y0 = y + (h - haut) / 2
        val w = large - 32f
        t.texte("EN COURS", x + 16f, y0 + 11f, 12.5f, couleur, MOYENNE, ecart = 0.08f)
        t.texte(o.titre, x + 16f, y0 + 34f, 20f, g = MOYENNE, max = w)
        t.texte(listOf(d.nomCalendrier(o), "${heure(o.debut)} – ${heure(o.fin)}").filter { it.isNotEmpty() }.joinToString(" · "), x + 16f, y0 + 54f, 14f, Toile.melange(Toile.TEXTE, couleur, 0.7f), max = w)
        t.barre(x + 16f, y0 + 66f, w, 5f, AgendaB.avancement(o, maintenant) ?: 0f, couleur)
        t.texte(AgendaB.relatif(o, maintenant, false, zone), x + 16f, y0 + 89f, 13f, couleur, max = w)
        t.touche(x, y, large, h, "En cours : " + description(o), touche.rendezVous(o))
    }

    // — Les grilles —

    private fun jour(j: LocalDate, cx: Float, y: Float, w: Float, h: Float, chiffre: Float, base: Float, points: Float, attenue: Boolean, hors: Boolean) {
        val auj = j == aujourdhui
        if (auj) t.pave(cx - w / 2, y, w, h, min(14f, h / 3), Toile.ROUGE)
        else if (j == choisi) t.pave(cx - w / 2, y, w, h, min(14f, h / 3), 0x24FFFFFF)
        t.texte("${j.dayOfMonth}", cx, y + base, chiffre, if (auj) BLANC else if (hors) HORS else if (attenue) Toile.PALE else Toile.TEXTE, if (chiffre > 16f || auj) MOYENNE else Toile.Graisse.NORMALE, ancre = 0.5f)
        // Un point par rendez-vous, trois au plus.
        val p = if (hors) emptyList() else WidgetAgendaChoix.duJour(l, j, zone).take(3)
        p.forEachIndexed { i, o -> t.rond(cx + (i - (p.size - 1) / 2f) * 7f, y + points, 2f, if (auj) BLANC else d.couleur(o).toInt()) }
    }

    private fun toucheJour(j: LocalDate, cx: Float, y: Float, w: Float, h: Float) =
        t.touche(cx - w / 2, y, w, h, jourLong(j) + ", ${WidgetAgendaChoix.duJour(l, j, zone).size} rendez-vous", touche.jour(j))

    private fun semaine(y: Float): Float {
        val w = large / 7
        GrilleAgenda.semaine(aujourdhui).forEachIndexed { i, j ->
            val cx = x + w * (i + 0.5f)
            jour(j, cx, y, min(w, 56f), 56f, 17f, 37f, 46.5f, attenue = false, hors = false)
            t.texte(LETTRES[i], cx, y + 17.5f, 12.5f, if (j == aujourdhui) BLANC else Toile.PALE, ancre = 0.5f)
            toucheJour(j, cx, y, w, 56f)
        }
        return y + 56f
    }

    private fun mois(y0: Float): Float {
        val w = large / 7
        LETTRES.forEachIndexed { i, s -> t.texte(s, x + w * (i + 0.5f), y0 + 10f, 11.5f, Toile.PALE, ancre = 0.5f) }
        val semaines = GrilleAgenda.mois(aujourdhui)
        // Les semaines prennent un peu d'air sur un très grand widget, jamais au point d'y laisser la liste.
        val pas = ((t.hauteur - 540f) / 40f + 39f).coerceIn(if (semaines.size > 5) 34f else 37f, 46f)
        val y = y0 + 17f
        semaines.forEachIndexed { r, s ->
            s.forEachIndexed { i, j ->
                val cx = x + w * (i + 0.5f)
                val hors = j.month != aujourdhui.month
                val c = min(pas - 3f, 38f)
                jour(j, cx, y + r * pas, c, c, 15f, c * 0.55f, c * 0.78f, attenue = j < aujourdhui, hors = hors)
                if (!hors) toucheJour(j, cx, y + r * pas, w, pas)
            }
        }
        return y + semaines.size * pas - 3f
    }

    // — Les mots —

    private fun heure(ms: Long) = EnTeteVivant.heure(ms, zone)
    private fun jourLong(j: LocalDate) = j.format(DateTimeFormatter.ofPattern("EEEE d MMMM", FR)).replaceFirstChar { it.uppercase() }
    private fun description(o: OccurrenceAgenda) = listOf(o.titre, if (o.journee) "toute la journée" else "de ${heure(o.debut)} à ${heure(o.fin)}",
        d.nomCalendrier(o), AgendaB.relatif(o, maintenant, false, zone)).filter { it.isNotEmpty() }.distinct().joinToString(", ")

    private companion object {
        val FR: Locale = Locale.FRENCH
        val LETTRES = listOf("L", "M", "M", "J", "V", "S", "D")
        const val LIGNE_MAX = 72f
        const val BLANC = 0xFFFFFFFF.toInt()
        const val HORS = 0xFF55514B.toInt()
    }
}
