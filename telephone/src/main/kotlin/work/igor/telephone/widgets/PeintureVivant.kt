package work.igor.telephone.widgets

import android.content.Context
import work.igor.commun.explorer.BandeFavoris
import work.igor.commun.meteo.CaseMoment
import work.igor.commun.meteo.MeteoMoment
import work.igor.commun.meteo.Moment
import work.igor.commun.meteo.NiveauMoment
import work.igor.commun.meteo.OuvreMoment
import work.igor.commun.theme.ThemeIgor
import work.igor.telephone.meteo.Ciel
import work.igor.telephone.meteo.SorteCiel
import work.igor.telephone.widgets.Toile.Graisse.FINE
import work.igor.telephone.widgets.Toile.Graisse.MOYENNE
import java.time.ZoneId
import kotlin.math.min
import kotlin.math.roundToInt

/** Ce que la peinture ajoute au plan : les couleurs, l'en-tête, et ce qu'ouvre chaque toucher. */
internal class DecorVivant(
    val ctx: Context, val ton: Int, val entete: String, val mot: String?, val casque: Boolean, val maintenant: Long, val zone: ZoneId,
    val jeton: String, val explorer: androidx.glance.action.Action, val bourse: androidx.glance.action.Action,
    val images: Map<String, android.graphics.Bitmap> = emptyMap(), val gestes: IntentionsMusique = IntentionsMusique.AUCUNE,
)

/** Le dessin du widget Igor (croquis 186 et 187), bloc par bloc, à la place que [CompositionVivant] a donnée. */
internal class PeintureVivant(private val t: Toile, private val e: EntreeVivant, private val d: DecorVivant) {
    private val m: MeteoMoment? = e.meteo

    private val musique get() = PeintureMusique(t, d.images, d.maintenant, d.gestes)
    /** Dans le 4 × 2, la musique a pris la place de la météo : elle tient alors en deux mots, en haut à droite. */
    private var meteoEnTete = false

    fun peins(p: PlanMoment) { meteoEnTete = p.poses.any { it.bloc is BlocVivant.MusiqueNue }; p.poses.forEach { q ->
        when (val b = q.bloc) {
            BlocVivant.EnTete -> entete(q)
            is BlocVivant.Phrase -> {
                t.phrase(e.phrase, q.x, q.y, q.l, b.taille, b.lignes, d.mot, d.ton)
                t.touche(q.x, q.y, q.l, q.h, e.phrase, OuvreWidget.conversation())
            }
            is BlocVivant.Urgence -> urgence(q, b)
            is BlocVivant.Alerte -> alerte(q, b.m)
            BlocVivant.MeteoGrande -> meteoGrande(q)
            BlocVivant.MeteoMince -> meteoMince(q)
            is BlocVivant.MeteoNue -> meteoNue(q, b)
            is BlocVivant.TransportsGrand -> grandDepart(q, b)
            is BlocVivant.Transports -> { t.carte(q.x, q.y, q.l, q.h); departs(b.lignes, q.x + 14f, q.y + 2f, q.l - 28f, q.h - 4f); toucheTransports(q) }
            is BlocVivant.Comptes -> comptes(q, b)
            is BlocVivant.Bourse -> bourse(q, b)
            is BlocVivant.Cases -> cases(q, b.cases)
            is BlocVivant.Musique -> musique.carte(q, b.m)
            is BlocVivant.MusiqueNue -> musique.nue(q, b.m)
        }
    } }

    private fun entete(q: Pose<*>) {
        t.oeil(q.x, q.y, d.ton)
        var place = q.l - 28f - if (d.casque) 22f else 0f
        if (meteoEnTete && m != null) {
            val ciel = (m.condition ?: Ciel.texte(m.heures.firstOrNull()?.code, m.heures.firstOrNull()?.jour ?: true))?.lowercase()
            val droite = q.x + 28f + place
            val temps = listOfNotNull(BandeMeteo.temperature(m), ciel).joinToString(" · ").takeIf { it.isNotEmpty() && t.large(it, 13f) + t.large(d.entete, 13.5f, MOYENNE) + 16f <= place } ?: BandeMeteo.temperature(m).orEmpty()
            val l = t.texteAu(temps, droite, q.y + 10f, 13f, Toile.PALE, ancre = 1f)
            place -= l + 8f
            t.touche(droite - maxOf(l, 48f), q.y - 12f, maxOf(l, 48f), q.h + 20f, "Météo : $temps", OuvreWidget.meteo(m.lieu.cle, d.jeton))
        }
        t.texte(d.entete.uppercase(java.util.Locale.FRENCH), q.x + 28f, q.y + 14.4f, 12f, Toile.PALE, MOYENNE, place, ecart = 0.06f)
        if (d.casque) t.picto(d.ctx, work.igor.telephone.R.drawable.ic_casque, q.x + q.l - 14f, q.y + 3f, 14f, Toile.PALE)
        t.touche(q.x - 8f, q.y - 12f, min(180f, place + 28f), q.h + 20f, "Demander à Igor", OuvreWidget.demander(null))
    }

    private fun urgence(q: Pose<*>, b: BlocVivant.Urgence) {
        t.carte(q.x, q.y, q.l, q.h, URGENCE_HAUT, URGENCE_BAS, lisere = Toile.voile(Toile.ROUGE, 0.5f))
        val texte = CompositionVivant.hauteurTexte(b.lignes, b.taille)
        val boutons = b.avecBoutons && b.boutons.isNotEmpty()
        val haut = texte + (if (b.detail) 22f else 0f) + if (boutons) 45f else 0f
        var y = q.y + (q.h - haut) / 2
        t.touche(q.x, q.y, q.l, q.h, b.m.phrase, OuvreWidget.conversation())
        t.phrase(b.m.phrase, q.x + 16f, y, q.l - 32f, b.taille, b.lignes, g = MOYENNE)
        y += texte
        if (b.detail) {
            t.texte(listOfNotNull(b.m.depuis.takeIf { it > 0 }?.let { "Depuis " + EnTeteVivant.heure(it, d.zone) }, b.m.source.ifEmpty { null }).joinToString(" · "),
                q.x + 16f, y + 15f, 14f, 0xFFE0B9B6.toInt(), max = q.l - 32f)
            y += 22f
        }
        if (!boutons) return
        var x = q.x + 16f
        b.boutons.forEachIndexed { i, a ->
            val l = min(t.large(a.label, 14f, MOYENNE) + 32f, q.x + q.l - 16f - x)
            if (l < 60f) return@forEachIndexed
            t.pave(x, y + 9f, l, 36f, 14f, if (i == 0) Toile.ROUGE else 0x1CFFFFFF)
            t.texteAu(a.label, x + l / 2, y + 27f, 14f, 0xFFFFFFFF.toInt(), MOYENNE, l - 16f, 0.5f)
            t.touche(x, y + 9f, l, 36f, a.label, if (a.label == CompositionVivant.VOIR_MAISON) OuvreWidget.application() else OuvreWidget.de(a.ouvre, b.m.phrase, d.jeton))
            x += l + 10f
        }
    }

    /** Une ligne : sa pastille « ! », ce qui se passe, et le vent à droite pour une vigilance. */
    private fun alerte(q: Pose<*>, a: Moment?) {
        t.carte(q.x, q.y, q.l, q.h)
        val milieu = q.y + q.h / 2
        val v = m?.vigilance
        val couleur = if (a == null && v != null) Toile.couleurVigilance(v.couleur) else if (a?.niveau == NiveauMoment.SAVOIR) Toile.AMBRE else Toile.ROUGE
        t.pave(q.x + 14f, milieu - 17f, 34f, 34f, 11f, couleur)
        t.texteAu("!", q.x + 31f, milieu, 19f, if (couleur == Toile.ROUGE) 0xFFFFFFFF.toInt() else ENCRE, MOYENNE, ancre = 0.5f)
        val x = q.x + 60f
        if (a == null) {
            val (titre, sous) = vigilance(m!!)
            val vent = m.vent?.let { "${it.roundToInt()} km/h" }.orEmpty()
            val lv = t.texteAu(vent, q.x + q.l - 14f, milieu, 13f, Toile.PALE, ancre = 1f)
            deux(titre, sous, x, milieu, q.x + q.l - 14f - x - lv - 8f)
            t.touche(q.x, q.y, q.l, q.h, "$titre, $sous", OuvreWidget.meteo(m.lieu.cle, d.jeton))
        } else {
            val l = q.x + q.l - 14f - x
            val n = t.lignes(a.phrase, l, 14.5f, MOYENNE)
            if (n == 1) deux(a.phrase, listOfNotNull(a.depuis.takeIf { it > 0 }?.let { "depuis " + EnTeteVivant.heure(it, d.zone) }, a.source.ifEmpty { null }).joinToString(" · "), x, milieu, l)
            else min(2, t.lignes(a.phrase, l, 14f)).let { k -> t.phrase(a.phrase, x, milieu - CompositionVivant.hauteurTexte(k, 14f) / 2, l, 14f, k, a.mot, couleur) }
            t.touche(q.x, q.y, q.l, q.h, a.phrase, a.actions.firstOrNull()?.let { OuvreWidget.de(it.ouvre, a.phrase, d.jeton) } ?: OuvreWidget.conversation())
        }
    }

    /** « Vigilance jaune » et ce qui la cause ; le site l'écrit parfois déjà en entier. */
    private fun vigilance(m: MeteoMoment): Pair<String, String> {
        val v = m.vigilance!!
        return "Vigilance ${v.couleur.name.lowercase()}" to v.texte.replace(Regex("^Vigilance ${v.couleur.name}\\s*·?\\s*", RegexOption.IGNORE_CASE), "").ifEmpty { "Météo-France" }
    }

    private fun deux(titre: String, sous: String, x: Float, milieu: Float, l: Float, couleur: Int = Toile.TEXTE, sousCouleur: Int = Toile.PALE, k: Float = 1f) {
        if (sous.isEmpty()) { t.texteAu(titre, x, milieu, 15.5f * k, couleur, MOYENNE, l); return }
        t.texte(titre, x, milieu - 2.5f * k, 15.5f * k, couleur, MOYENNE, l)
        // Un sous-titre à peine trop long rapetisse un peu avant d'être coupé.
        val s = 12.5f * k * (l / t.large(sous, 12.5f * k)).coerceIn(0.9f, 1f)
        t.texte(sous, x, milieu + 14f * k, s, sousCouleur, max = l)
    }

    // — La météo —

    private fun sorte(code: Int?, jour: Boolean) = Ciel.sorte(code, jour)
    /** Le ciel de maintenant ; un vent fort sans pluie se dessine. */
    private fun maintenant(m: MeteoMoment): SorteCiel {
        val h = m.heures.firstOrNull()
        if (m.condition?.contains("pluie", true) == true && m.condition?.contains("sans pluie", true) != true && !Ciel.pluvieux(h?.code)) return SorteCiel.PLUIE
        return if ((m.vent ?: 0.0) >= 50 && !Ciel.pluvieux(h?.code) && (h?.pluie ?: 0.0) < BandeMeteo.PLUIE_MM) SorteCiel.VENT else sorte(h?.code, h?.jour ?: true)
    }

    private fun meteoGrande(q: Pose<*>) {
        val m = m ?: return
        val v = m.vigilance
        val couleur = v?.let { Toile.couleurVigilance(it.couleur) }
        if (couleur == null) t.carte(q.x, q.y, q.l, q.h)
        else t.carte(q.x, q.y, q.l, q.h, Toile.melange(couleur, Toile.BOSSE_HAUT, 0.07f), Toile.melange(couleur, Toile.BOSSE_BAS, 0.03f), lisere = Toile.voile(couleur, 0.45f))
        val pluie = m.heures.any { it.pluie >= BandeMeteo.PLUIE_MM }
        // Tout grandit d'un même pas avec la carte : rien n'est étiré.
        val k = ((q.h - 20f) / 128f).coerceIn(0.84f, 1.3f)
        val haut = 54f * k
        // Au-delà, la place en trop se répartit au-dessus, entre et au-dessous.
        val air = ((q.h - 20f - haut - 150f) / 3).coerceAtLeast(0f)
        val y = q.y + 10f + air
        val milieu = y + haut / 2
        val icone = 58f * k
        t.ciel(maintenant(m), q.x + 12f, milieu - icone / 2, icone)
        var x = q.x + 12f + icone + 6f
        BandeMeteo.temperature(m)?.let { x += t.texteAu(it, x, milieu, 54f * min(k, 1.08f), g = FINE) + 8f }
        val droite = q.x + q.l - 14f
        val titre = (m.condition ?: Ciel.texte(m.heures.firstOrNull()?.code, m.heures.firstOrNull()?.jour ?: true) ?: "Météo").replaceFirstChar { it.uppercase() }
        val description: String
        if (v != null) {
            val (niveau, cause) = vigilance(m)
            val complet = "$niveau · " + (if (cause == "Météo-France" || cause.equals("vent", true)) m.vent?.let { "vent ${it.roundToInt()} km/h" } ?: cause else cause.replaceFirstChar { it.lowercase() })
            deux(titre, complet, x, milieu, droite - x, sousCouleur = couleur!!)
            description = "$titre, $complet"
        } else {
            // « ↑ 11° » et « ↓ 9° » à droite, quand il reste de quoi lire le titre.
            val b = LigneMeteo.bornes(m)
            var place = droite - x
            if (b.isNotEmpty() && place > 110f) {
                val (h, bas) = b.split(" ↓").let { it[0] to "↓" + it[1] }
                t.texte(h, droite, milieu - 3f, 14f, ancre = 1f); t.texte(bas, droite, milieu + 15f, 14f, Toile.PALE, ancre = 1f)
                place -= 38f
            }
            val sous = BandeMeteo.lieu(m) + m.vent?.let { " · vent ${it.roundToInt()} km/h" }.orEmpty()
            deux(titre, if (t.large(sous, 12.5f) <= place) sous else BandeMeteo.lieu(m), x, milieu, place)
            description = "$titre, $sous"
        }
        if (m.heures.size >= 2) frise(m, q.x + 8f, y + haut + 4f + air, q.l - 16f, q.y + q.h - 10f - air - (y + haut + 4f + air), pluie, if (air > 0f) 1.5f else k)
        t.touche(q.x, q.y, q.l, q.h, "Météo : ${BandeMeteo.temperature(m).orEmpty()} $description", OuvreWidget.meteo(m.lieu.cle, d.jeton))
    }

    /** Les heures : l'heure, le ciel, la température, et la pluie en millimètres quand il pleut. */
    private fun frise(m: MeteoMoment, x: Float, y: Float, l: Float, h: Float, pluie: Boolean, k0: Float) {
        val n = (l / 46f).toInt().coerceIn(3, if (l > 420f) 8 else 6)
        val col = FriseMeteo.colonnes(m.heures, n)
        val base = if (pluie) 72f else 60f
        val k = min(k0, h / base).coerceIn(0.72f, 1.5f)
        // La place en trop va entre les lignes, jamais dans les lettres.
        val air = ((h - base * k) / 2).coerceIn(0f, 14f)
        val haut = y + (h - base * k - 2 * air) / 2
        val w = l / col.size
        col.forEachIndexed { i, e ->
            val cx = x + w * (i + 0.5f)
            t.texte(if (i == 0) "Maint." else "${e.h} h", cx, haut + 10.5f * k, 12f * k, if (i == 0) Toile.TEXTE else Toile.PALE, ancre = 0.5f)
            val ic = 27f * k
            val yi = haut + 14f * k + air
            if (e.code != null) t.ciel(sorte(e.code, e.jour), cx - ic / 2, yi, ic)
            val yt = yi + ic + air + 14f * k
            t.texte("${e.t.roundToInt()}°", cx, yt, 15f * k, g = MOYENNE, ancre = 0.5f)
            if (e.pluie >= BandeMeteo.PLUIE_MM) t.texte(String.format(java.util.Locale.FRENCH, if (e.pluie >= 10) "%.0f" else "%.1f", e.pluie), cx, yt + 13f * k, 11f * k, Toile.PLUIE, ancre = 0.5f)
        }
    }

    private fun meteoMince(q: Pose<*>) {
        val m = m ?: return
        t.carte(q.x, q.y, q.l, q.h)
        val milieu = q.y + q.h / 2
        val g = LigneMeteo.de(m, e.heure)
        val vent = g.titre != "Demain matin" && !g.titre.startsWith("Pluie") && (m.vent ?: 0.0) >= 50
        t.ciel(if (g.titre.startsWith("Pluie") && !Ciel.pluvieux(g.code)) SorteCiel.PLUIE else if (vent) SorteCiel.VENT else sorte(g.code, g.jour), q.x + 12f, milieu - 18f, 36f)
        var x = q.x + 56f
        g.t?.let { x += t.texteAu("${it.roundToInt()}°", x, milieu, 30f, g = FINE) + 10f }
        val droite = q.x + q.l - 14f
        val bornes = LigneMeteo.bornes(m)
        val lb = if (droite - x > 170f) t.texteAu(bornes, droite, milieu, 13.5f, Toile.PALE, ancre = 1f) + 8f else 0f
        deux(if (vent) "Vent fort" else g.titre, if (vent) "${m.vent!!.roundToInt()} km/h · ${m.condition.orEmpty().lowercase()}".removeSuffix(" · ") else g.sous, x, milieu, droite - x - lb)
        t.touche(q.x, q.y, q.l, q.h, "Météo : ${g.t?.roundToInt() ?: ""}° ${g.titre}, ${g.sous}", OuvreWidget.meteo(m.lieu.cle, d.jeton))
    }

    private fun meteoNue(q: Pose<*>, b: BlocVivant.MeteoNue) {
        val m = m ?: return
        val haut = if (b.heures) q.h - 62f else q.h
        val milieu = q.y + haut / 2
        t.ciel(maintenant(m), q.x - 2f, milieu - 24f, 48f)
        BandeMeteo.temperature(m)?.let { t.texteAu(it, q.x + 52f, milieu, 46f, g = FINE, max = CompositionVivant.ICONE_NUE - 56f) }
        val x = q.x + CompositionVivant.ICONE_NUE
        t.phrase(e.phrase, x, milieu - CompositionVivant.hauteurTexte(b.lignes, b.taille) / 2, q.x + q.l - x, b.taille, b.lignes, d.mot, d.ton)
        if (b.heures) frise(m, q.x, q.y + haut + 2f, q.l, 60f, false, 0.94f)
        t.touche(q.x, q.y, CompositionVivant.ICONE_NUE - 4f, haut, "Météo : ${BandeMeteo.temperature(m).orEmpty()} ${m.condition.orEmpty()}", OuvreWidget.meteo(m.lieu.cle, d.jeton))
        t.touche(x, q.y, q.l - CompositionVivant.ICONE_NUE, haut, e.phrase, OuvreWidget.conversation())
        if (b.heures) t.touche(q.x, q.y + haut, q.l, 62f, "Météo des prochaines heures", OuvreWidget.meteo(m.lieu.cle, d.jeton))
    }

    // — Les transports favoris (croquis 161 : en vert les heures du direct) —

    private fun toucheTransports(q: Pose<*>) = t.touche(q.x, q.y, q.l, q.h, e.transports?.let(::descriptionTransports).orEmpty(), d.explorer)

    private fun pastille(l: BandeFavoris.LigneFavori, x: Float, milieu: Float, taille: Float, h: Float, mini: Float, r: Float): Float {
        val w = maxOf(mini, t.large(l.pastille.texte, taille, MOYENNE) + h * 0.55f)
        t.pave(x, milieu - h / 2, w, h, if (l.pastille.carree) r else h / 2, couleurHex(l.pastille.couleur, 0xFF6E8494.toInt()))
        t.texteAu(l.pastille.texte, x + w / 2, milieu, taille, couleurHex(l.pastille.couleurTexte, 0xFFFFFFFF.toInt()), MOYENNE, ancre = 0.5f)
        return w
    }

    private fun teinte(p: BandeFavoris.Passage) = if (p.direct) Toile.VERT else Toile.TEXTE

    private fun departs(l: List<BandeFavoris.LigneFavori>, x: Float, y: Float, w: Float, h: Float) {
        val pas = h / l.size
        l.forEachIndexed { i, f ->
            val milieu = y + pas * (i + 0.5f)
            if (i > 0) t.trait(x, y + pas * i, w)
            val lp = pastille(f, x, milieu, 13f, 22f, 34f, 7f)
            val droite = x + w
            f.suivant?.let { t.texteAu(it.texte, droite, milieu, 13f, if (it.direct) Toile.voile(Toile.VERT, 0.75f) else Toile.PALE, ancre = 1f) }
            val fin = droite - 54f
            val lh = t.texteAu(f.premier.texte, fin, milieu, 17f, teinte(f.premier), MOYENNE, ancre = 1f)
            t.texteAu(f.favori.direction, x + lp + 10f, milieu, 14.5f, max = fin - lh - 10f - (x + lp + 10f))
        }
    }

    private fun grandDepart(q: Pose<*>, b: BlocVivant.TransportsGrand) {
        t.carte(q.x, q.y, q.l, q.h)
        val suite = b.lignes.drop(1)
        val bas = if (suite.isEmpty()) 0f else suite.size * (38f + ((q.h - 70f - suite.size * 38f) / (suite.size + 1)).coerceIn(0f, 18f)) + 2f
        val haut = q.h - bas
        val f = b.lignes[0]
        val x = q.x + 14f
        val droite = q.x + q.l - 14f
        val puis = f.suivant?.let { "puis ${it.texte}" }
        val aussi = if (b.reste > 0) "+ ${b.reste} autre" + (if (b.reste > 1) "s" else "") else null
        val bande = e.transports!!
        val pied = listOfNotNull(puis, aussi).joinToString(" · ")
        val avecPied = pied.isNotEmpty() && haut >= 80f
        val milieu = q.y + haut / 2 - if (avecPied) 8f else 0f
        val lp = pastille(f, x, milieu, 17f, 32f, 32f, 9f)
        // « 9 min » : le chiffre en grand, l'unité en petit ; « à quai » ou « 14:32 » tel quel.
        val min = Regex("^(\\d+) min$").find(f.premier.texte)?.groupValues?.get(1)
        val lh = if (min != null) {
            val u = t.texte("min", droite, milieu + 15f, 16f, Toile.PALE, ancre = 1f) + 4f
            u + t.texte(min, droite - u, milieu + 15f, 44f, teinte(f.premier), FINE, ancre = 1f)
        } else t.texteAu(f.premier.texte, droite, milieu, 26f, teinte(f.premier), FINE, ancre = 1f)
        val etat = if (f.premier.direct) "en direct" else "horaire prévu"
        deux(f.favori.direction, listOfNotNull(bande.station, bande.distance.ifEmpty { null }, etat, if (avecPied) null else puis).joinToString(" · "), x + lp + 12f, milieu, droite - lh - 10f - (x + lp + 12f))
        if (avecPied) t.texte(pied, x, q.y + haut - 8f, 12.5f, Toile.PALE, max = droite - x)
        if (suite.isNotEmpty()) { t.trait(x, q.y + haut, droite - x); departs(suite, x, q.y + haut, droite - x, bas - 2f) }
        toucheTransports(q)
    }

    // — Les comptes courants (croquis 189 A) —

    private fun comptes(q: Pose<*>, b: BlocVivant.Comptes) {
        t.carte(q.x, q.y, q.l, q.h)
        val c = b.c.c
        val x = q.x + 14f; val droite = q.x + q.l - 14f
        fun euros(v: Double) = work.igor.commun.Money.euros(v)
        fun teinte(v: Double) = if (v < 0) Toile.ROUGE else Toile.TEXTE
        if (!b.detail) {
            val milieu = q.y + q.h / 2
            val lt = t.texteAu(if (b.c.masque) "• • • €" else euros(c.total), droite, milieu, 24f, if (b.c.masque) Toile.TEXTE else teinte(c.total), ancre = 1f)
            val sous = if (b.c.masque) "montants masqués" else c.comptes.joinToString(" · ") { (n, v) -> "$n ${euros(v)}" }
            deux(if (c.comptes.size > 1) "Comptes courants" else "Compte courant", sous, x, milieu, droite - lt - 10f - x)
        } else {
            // Les deux comptes, un trait entre eux ; dessous, l'écart et le total.
            val pied = 34f + ((q.h - 86f) / 3).coerceIn(0f, 6f)
            val haut = q.h - pied
            val moitie = q.x + q.l / 2
            val centre = q.y + 3f + haut / 2
            c.comptes.forEachIndexed { i, (n, v) ->
                val cx = if (i == 0) x else moitie + 14f
                val l = if (i == 0) moitie - 10f - x else droite - cx
                t.texte(n, cx, centre - 9f, 12.5f, Toile.PALE, max = l)
                t.texte(euros(v), cx, centre + 15f, 22f, teinte(v), max = l)
            }
            t.pave(moitie, q.y + 10f, 1f, haut - 18f, 0.5f, 0x10FFFFFF)
            t.trait(x, q.y + haut, droite - x)
            val m = q.y + haut + pied / 2 - 1f
            fun somme(mot: String, v: Double, a: Float) {
                val s = euros(v); val lm = t.large("$mot ", 13.5f); val ls = t.large(s, 13.5f, MOYENNE)
                val de = if (a == 0f) x else droite - lm - ls
                t.texteAu(mot, de, m, 13.5f, Toile.PALE); t.texteAu(s, de + lm, m, 13.5f, teinte(v), MOYENNE)
            }
            somme("Écart", c.ecart ?: 0.0, 0f); somme("Total", c.total, 1f)
        }
        val dit = if (b.c.masque) "montants masqués" else "total ${euros(c.total)}. " + c.comptes.joinToString(", ") { (n, v) -> "$n ${euros(v)}" }
        t.touche(q.x, q.y, q.l, q.h, "Comptes courants : $dit", OuvreWidget.application())
    }

    // — La Bourse en liste —

    private fun bourse(q: Pose<*>, b: BlocVivant.Bourse) {
        t.carte(q.x, q.y, q.l, q.h)
        val x = q.x + 14f; val w = q.l - 28f
        val pas = (q.h - 4f) / b.valeurs.size
        val lv = b.valeurs.maxOf { t.large(it.variation, 13f, MOYENNE) }
        val lp = b.valeurs.maxOf { t.large(it.prix, 14.5f, MOYENNE) }
        val droite = x + w
        val finPrix = droite - lv - 10f
        // La courbe seulement s'il reste au nom de quoi se lire.
        val courbe = if (finPrix - lp - 12f - 52f - 10f - x >= 78f) 52f else 0f
        val finNom = finPrix - lp - 12f - if (courbe > 0) courbe + 10f else 0f
        b.valeurs.forEachIndexed { i, v ->
            val milieu = q.y + 2f + pas * (i + 0.5f)
            if (i > 0) t.trait(x, q.y + 2f + pas * i, w)
            val c = when (v.hausse) { true -> Toile.VERT; false -> Toile.ROUGE; null -> Toile.PALE }
            t.texteAu(v.variation, droite, milieu, 13f, c, MOYENNE, ancre = 1f)
            t.texteAu(v.prix, finPrix, milieu, 14.5f, g = MOYENNE, ancre = 1f)
            if (courbe > 0) t.courbe(v.mini, finPrix - lp - 12f - courbe, milieu - 8f, courbe, 16f, c)
            // (Sans courbe à elle, une ligne laisse sa place à la petite ligne du dessous.)
            val l = (if (v.mini.size < 2 && courbe > 0) finNom + courbe + 10f else finNom) - x
            if (v.sous == null) t.texteAu(v.nom, x, milieu, 14.5f, max = l)
            else { t.texte(v.nom, x, milieu - 2f, 14f, max = l); t.texte(v.sous, x, milieu + 12f, 11f, Toile.PALE, max = l) }
        }
        t.touche(q.x, q.y, q.l, q.h, "Bourse. " + b.valeurs.joinToString(". ") { it.description }, d.bourse)
    }

    // — Les cases d'Igor —

    private fun cases(q: Pose<*>, l: List<CaseMoment>) {
        val w = (q.l - (l.size - 1) * CompositionVivant.ECART) / l.size
        l.forEachIndexed { i, c -> case(c, q.x + i * (w + CompositionVivant.ECART), q.y, w, q.h) }
    }

    private fun case(c: CaseMoment, x: Float, y: Float, l: Float, h: Float) {
        val ton = argb(TonCouleur.de(c))
        t.carte(x, y, l, h, pointille = if (CasesVivant.nouvelle(c, d.maintenant)) ton else null)
        val milieu = y + h / 2
        val j = c.jauge
        val droite = x + l - 14f
        var debut = x + 14f
        if (j != null && l > 200f) { t.jauge(j, debut - 2f, milieu - 21f, 42f, ton); debut += 50f }
        else { t.pave(debut, milieu - 15f, 3f, 30f, 1.5f, ton); debut += 13f }
        var place = droite - debut
        if (j != null && j.courbe.size >= 2 && l > 240f) { t.courbe(j.courbe, droite - 58f, milieu - 12f, 58f, 24f, ton); place -= 68f }
        val a = c.avancement
        val centre = if (a != null) milieu - 4f else milieu
        deux(c.titre, c.texte, debut, centre, place, ton)
        if (a != null) t.barre(debut, y + h - 11f, place, 3f, a.toFloat(), ton)
        t.touche(x, y, l, h, "${c.titre}, ${c.texte}", c.ouvre?.let { OuvreWidget.de(it, "", d.jeton) } ?: OuvreWidget.application())
    }

    companion object {
        private const val URGENCE_HAUT = 0xFF4D2628.toInt()
        private const val URGENCE_BAS = 0xFF331D1F.toInt()
        private const val ENCRE = 0xFF17130C.toInt()

        fun argb(t: TonCouleur): Int = when (t) {
            TonCouleur.TEXTE -> Toile.TEXTE; TonCouleur.VERT -> Toile.VERT; TonCouleur.VIOLET -> Toile.VIOLET
            TonCouleur.CYAN -> ThemeIgor.SARCELLE.toInt(); TonCouleur.AMBRE -> Toile.AMBRE; TonCouleur.ORANGE -> ThemeIgor.ORANGE.toInt()
        }

        fun argb(t: TonOeil): Int = when (t) {
            TonOeil.ROUGE -> Toile.ROUGE; TonOeil.AMBRE -> Toile.AMBRE; TonOeil.VERT -> Toile.VERT
            TonOeil.CYAN -> ThemeIgor.SARCELLE.toInt(); TonOeil.VIOLET -> Toile.VIOLET
        }

        fun couleurHex(s: String, defaut: Int): Int {
            val h = s.trim().removePrefix("#")
            return if (h.length != 6 || !h.all { it in "0123456789abcdefABCDEF" }) defaut else (0xFF000000 or h.toLong(16)).toInt()
        }

        /** Ce que lit TalkBack : la station, puis chaque ligne avec ses heures et si elles sont en direct. */
        fun descriptionTransports(b: BandeFavoris.Bande): String = buildString {
            append("Transports favoris, ${listOf(b.station, b.distance).filter { it.isNotEmpty() }.joinToString(", ")}. ")
            b.lignes.forEach { l ->
                fun dit(p: BandeFavoris.Passage) = p.texte + if (p.direct) " en direct" else " prévu"
                append("${l.favori.ligne} vers ${l.favori.direction}, ${dit(l.premier)}")
                l.suivant?.let { append(", puis ${dit(it)}") }
                append(". ")
            }
            b.autre?.let { append(it) }
        }.trim()
    }
}
