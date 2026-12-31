package work.igor.telephone.widgets

import android.app.PendingIntent
import android.graphics.Bitmap
import work.igor.telephone.widgets.Toile.Graisse.MOYENNE
import work.igor.voiture.ecrans.musique.ReglesMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.GenreEnceinte
import kotlin.math.min

/** Ce que fait chaque toucher : un geste ([GestesMusiqueAccueil]), la page Musique, sa recherche. Null : rien (les captures). */
internal class IntentionsMusique(val geste: (String, String?) -> PendingIntent?, val ouvre: PendingIntent?, val cherche: PendingIntent?) {
    companion object { val AUCUNE = IntentionsMusique({ _, _ -> null }, null, null) }
}

/** Le dessin de la musique (croquis 243) : le widget Musique en entier, et la carte du widget Igor. */
internal class PeintureMusique(private val t: Toile, private val images: Map<String, Bitmap>, private val maintenant: Long, private val i: IntentionsMusique) {

    fun widget(e: EtatMusiqueWidget) {
        val m = e.musique ?: return raccourcis(e)
        when (ReglesMusiqueWidget.format(t.largeur, t.hauteur)) {
            FormatMusique.LIGNE -> ligne(m, e.avis)
            FormatMusique.CARRE -> carre(m, e.avis)
            FormatMusique.MOYEN -> moyen(m, e.avis)
            FormatMusique.GRAND -> grand(m, e.avis)
        }
    }

    // — Les pièces —

    private fun pochette(cle: String?, x: Float, y: Float, l: Float, h: Float, r: Float, picto: String = NOTE) {
        val b = cle?.let(images::get)
        if (b != null) { t.image(b, x, y, l, h, r); return }
        t.degrade(x, y, l, h, r, VIDE_HAUT, VIDE_BAS)
        val c = min(l, h) * 0.42f
        t.trace(picto, x + (l - c) / 2, y + (h - c) / 2, c, Toile.VIOLET)
    }

    private fun ouvre(x: Float, y: Float, l: Float, h: Float, m: MusiqueAffichee) =
        t.touche(x, y, l, h, listOfNotNull("Ouvrir la musique", m.titre, m.artiste, m.lieu).joinToString(", "), i.ouvre)

    private fun lieu(m: MusiqueAffichee, x: Float, milieu: Float, max: Float) {
        t.trace(when (m.genre) { GenreEnceinte.Telephone -> TELEPHONE; GenreEnceinte.Voiture -> VOITURE; GenreEnceinte.Pc -> PC; GenreEnceinte.Maison -> ENCEINTE }, x, milieu - 7.5f, 15f, Toile.VIOLET)
        t.texteAu(m.lieu, x + 20f, milieu, 12.5f, Toile.VIOLET, MOYENNE, max - 20f)
    }

    private fun rond(m: MusiqueAffichee, cx: Float, cy: Float, r: Float = 24f) {
        t.carte(cx - r, cy - r, 2 * r, 2 * r, BOUTON_HAUT, BOUTON_BAS, r = r)
        if (m.joue) t.trace(PAUSE, cx - 12f, cy - 12f, 24f, ENCRE, trait = 3f) else t.trace(LECTURE, cx - 12f, cy - 12f, 24f, ENCRE, plein = true, trait = 2f)
        t.touche(cx - r, cy - r, 2 * r, 2 * r, if (m.joue) "Mettre en pause" else "Reprendre", i.geste(GestesMusiqueAccueil.BASCULER, null))
    }

    private fun saut(suivant: Boolean, cx: Float, cy: Float, l: Float = 48f) {
        t.trace(if (suivant) SUIVANT else PRECEDENT, cx - 11f, cy - 11f, 22f, Toile.TEXTE, plein = true)
        t.touche(cx - l / 2, cy - 24f, l, 48f, if (suivant) "Titre suivant" else "Titre précédent", i.geste(if (suivant) GestesMusiqueAccueil.SUIVANT else GestesMusiqueAccueil.PRECEDENT, null))
    }

    private fun barre(m: MusiqueAffichee, x: Float, y: Float, l: Float) { m.avancee(maintenant)?.let { t.barre(x, y, l, 4f, it, Toile.VIOLET, 0x1FFFFFFF) } }

    /** Une ligne de titre rapetisse un peu avant d'être raccourcie. */
    private fun ajuste(s: String, taille: Float, l: Float) = taille * (l / t.large(s, taille, MOYENNE)).coerceIn(0.86f, 1f)

    /** Le titre et ce qui est dessous, le haut en [y] ; rend la hauteur. */
    private fun titre(m: MusiqueAffichee, x: Float, y: Float, l: Float, taille: Float, lignes: Int = 1, dessous: String? = m.artiste): Float {
        val n = if (lignes > 1) min(lignes, t.lignes(m.titre, l, taille, MOYENNE)) else 1
        val h = if (n > 1) { t.phrase(m.titre, x, y, l, taille, n, g = MOYENNE); CompositionVivant.hauteurTexte(n, taille) }
            else { t.texteAu(m.titre, x, y + taille * .61f, ajuste(m.titre, taille, l), g = MOYENNE, max = l); taille * 1.22f }
        if (dessous == null) return h
        t.texteAu(dessous, x, y + h + 8f, 13f, PALE, max = l)
        return h + 16f
    }

    private fun dessous(m: MusiqueAffichee, avis: String?, pause: Boolean = false): String? =
        avis ?: if (pause && !m.joue) listOfNotNull("En pause", m.position(maintenant)?.let(ReglesMusique::duree)).joinToString(" · ") else m.artiste

    // — Le widget Musique —

    private fun ligne(m: MusiqueAffichee, avis: String?) {
        val marge = if (t.hauteur < 76f) 10f else 16f
        val milieu = t.hauteur / 2
        val c = min(t.hauteur - 2 * marge, 60f)
        // En 2 × 1, le titre passe avant la pochette.
        val etroit = t.largeur < 230f
        if (!etroit) pochette(m.pochette, marge, milieu - c / 2, c, c, 14f)
        var droite = t.largeur - marge
        val bouton = min(24f, t.hauteur / 2 - 4f)
        if (m.joue && t.largeur >= 260f) { saut(true, droite - 18f, milieu, 40f); droite -= 40f }
        rond(m, droite - bouton, milieu, bouton)
        val x = if (etroit) marge else marge + c + 14f
        val l = droite - 2 * bouton - 10f - x
        val d = dessous(m, avis, pause = true)
        if (etroit) {
            val n = min(2, t.lignes(m.titre, l, 14f, MOYENNE))
            val ht = CompositionVivant.hauteurTexte(n, 14f)
            val avecD = d != null && ht + 16f <= t.hauteur - 16f
            val y = milieu - (ht + if (avecD) 16f else 0f) / 2
            t.phrase(m.titre, x, y, l, 14f, n, g = MOYENNE)
            if (avecD) t.texteAu(d!!, x, y + ht + 8f, 13f, PALE, max = l)
            ouvre(0f, 0f, droite - 2 * bouton - 4f, t.hauteur, m)
            return
        }
        val avecLieu = t.hauteur - 2 * marge >= 52f
        val haut = 19.5f + (if (d != null) 16f else 0f) + if (avecLieu) 19f else 0f
        val y = milieu - haut / 2
        val h = titre(m, x, y, l, 16f, dessous = d)
        if (avecLieu) lieu(m, x, y + h + 11.5f, l)
        ouvre(0f, 0f, droite - 2 * bouton - 4f, t.hauteur, m)
    }

    private fun carre(m: MusiqueAffichee, avis: String?) {
        pochette(m.pochette, 0f, 0f, t.largeur, t.hauteur, 28f)
        val x = 14f; val l = t.largeur - x - 12f - 48f - 8f
        val n = min(2, t.lignes(m.titre, l, 15f, MOYENNE))
        val d = dessous(m, avis)
        val h = CompositionVivant.hauteurTexte(n, 15f) + if (d != null) 17f else 0f
        t.voileBas(0f, 0f, t.largeur, t.hauteur, 28f, (maxOf(h, 48f) + 56f) / t.hauteur)
        val y = t.hauteur - 12f - h
        t.phrase(m.titre, x, y, l, 15f, n, g = MOYENNE)
        if (d != null) t.texteAu(d, x, t.hauteur - 12f - 8f, 13f, 0xFFDDDDDD.toInt(), max = l)
        ouvre(0f, 0f, t.largeur, t.hauteur, m)
        rond(m, t.largeur - 36f, t.hauteur - 36f)
    }

    private fun moyen(m: MusiqueAffichee, avis: String?) {
        val c = min(t.hauteur - 32f, t.largeur - 190f)
        pochette(m.pochette, 16f, (t.hauteur - c) / 2, c, c, 18f)
        val x = 16f + c + 14f
        ouvre(0f, 0f, x - 6f, t.hauteur, m)
        colonne(m, x, 16f, t.largeur - 12f - x, t.hauteur - 32f, lieuAvant = true, dessous(m, avis))
    }

    /** Les mots, la barre et les trois boutons, à droite de la pochette : ce qui ne tient pas s'en va, la barre d'abord. */
    private fun colonne(m: MusiqueAffichee, x: Float, y0: Float, l: Float, h: Float, lieuAvant: Boolean, d: String?) {
        val deux = d != null
        val base = 20.7f + (if (deux) 16f else 0f) + 48f + 6f
        val avecLieu = h >= base + 20f
        val avecBarre = m.avancee(maintenant) != null && h >= base + 20f + 12f
        val lignes = if (h >= base + 20f + 12f + 24f) 2 else 1
        val ht = (if (lignes == 2 && t.lignes(m.titre, l, 17f, MOYENNE) > 1) CompositionVivant.hauteurTexte(2, 17f) else 20.7f) + if (deux) 16f else 0f
        val haut = ht + 48f + 6f + (if (avecLieu) 20f else 0f) + if (avecBarre) 12f else 0f
        var y = y0 + ((h - haut) / 2).coerceAtLeast(0f)
        if (avecLieu && lieuAvant) { lieu(m, x, y + 8f, l); y += 22f }
        titre(m, x, y, l, 17f, lignes, d); y += ht
        if (avecLieu && !lieuAvant) { lieu(m, x, y + 11f, l); y += 20f }
        if (avecBarre) { barre(m, x, y + 6f, l - 2f); y += 12f }
        y += if (avecLieu && lieuAvant) 4f else 6f
        val pas = min(56f, (l - 48f) / 2)
        ouvre(x, y0, l, (y - y0).coerceAtLeast(1f), m)
        val cy = min(y + 24f, y0 + h - 24f)
        saut(false, x + 24f, cy); rond(m, x + 24f + pas, cy); saut(true, x + 24f + 2 * pas, cy)
    }

    private fun grand(m: MusiqueAffichee, avis: String?) {
        val l = t.largeur - 32f
        val place = t.hauteur - 32f
        val barre = m.avancee(maintenant) != null
        fun fixe(art: Float) = art + 12f + (if (barre) 36f else 0f) + 58f
        var art = min(if (place >= fixe(100f)) 100f else 84f, l * .45f)
        val boutons = place >= fixe(art) + 60f
        val apres = place - fixe(art) - if (boutons) 60f else 0f
        val n = min(m.suite.size, ((apres - ENTETE_SUITE) / 44f).toInt()).coerceAtLeast(0)
        var reste = apres - if (n > 0) ENTETE_SUITE + n * 44f else 0f
        val rangee = if (n > 0) 44f + min(12f, reste / n) else 0f
        if (n > 0) reste -= (rangee - 44f) * n
        val plus = min(reste, (l * .45f - art).coerceAtLeast(0f)); art += plus; reste -= plus
        val air = reste / (2 + (if (n > 0) 1 else 0) + if (boutons) 1 else 0)

        var y = 16f
        pochette(m.pochette, 16f, y, art, art, 18f)
        val x = 16f + art + 14f
        val lt = 16f + l - x
        val coeur = m.aimable
        ouvre(0f, 0f, t.largeur - if (coeur) 60f else 0f, y + art, m)
        // Les mots, au milieu de la pochette ; le cœur en face de l'appareil.
        val d = dessous(m, avis)
        val nt = min(2, t.lignes(m.titre, lt, 19f, MOYENNE))
        val ht = (if (nt > 1) CompositionVivant.hauteurTexte(2, 19f) else 23.2f) + if (d != null) 16f else 0f
        val yt = y + ((art - 24f - 8f - ht) / 2).coerceAtLeast(0f)
        lieu(m, x, yt + 12f, lt - if (coeur) 40f else 0f)
        if (coeur) {
            val aime = m.courant?.favori == true
            val cx = 16f + l - 16f
            t.trace(COEUR, cx - 10.5f, yt + 1.5f, 21f, Toile.VIOLET, plein = aime)
            t.touche(cx - 24f, (yt - 12f).coerceAtLeast(0f), 48f, 48f, if (aime) "Dans les favoris" else "Ajouter aux favoris", if (aime) i.ouvre else i.geste(GestesMusiqueAccueil.AIMER, null))
        }
        titre(m, x, yt + 32f, lt, 19f, nt, d)
        y += art + 12f + air
        if (barre) {
            barre(m, 16f, y, l)
            t.texteAu(ReglesMusique.duree(m.position(maintenant) ?: 0), 16f, y + 15f, 13f, PALE)
            t.texteAu(ReglesMusique.duree(m.dureeS ?: 0), 16f + l, y + 15f, 13f, PALE, ancre = 1f)
            y += 36f
        }
        val cx = t.largeur / 2
        val cy = y + 29f
        saut(false, cx - 79f, cy); rond(m, cx, cy, 29f); saut(true, cx + 79f, cy)
        y += 58f + 12f + air
        if (n > 0) {
            t.texte("À SUIVRE", 20f, y + 10f, 12f, PALE, MOYENNE, ecart = .08f)
            y += 23f
            t.carte(16f, y, l, n * rangee + 4f, CARTE_HAUT, CARTE_BAS)
            m.suite.take(n).forEachIndexed { k, s -> suivant(s, 26f, y + 2f + k * rangee, l - 20f, rangee, k > 0) }
            t.touche(16f, y, l, n * rangee + 4f, "À suivre : " + m.suite.take(n).joinToString(", ") { it.nom }, i.ouvre)
        }
        if (!boutons) return
        y = t.hauteur - 16f - 48f
        if (m.mixable) {
            val b = (l - 12f) / 2
            bouton("Lancer un mix", MIX, 16f, y, b, i.geste(GestesMusiqueAccueil.MIX, null)); bouton("Rechercher", LOUPE, 28f + b, y, b, i.cherche)
        } else bouton("Rechercher", LOUPE, 16f, y, l, i.cherche)
    }

    private fun suivant(s: ElementMusique, x: Float, y: Float, l: Float, h: Float, trait: Boolean) {
        if (trait) t.trait(x, y, l)
        val milieu = y + h / 2
        pochette(s.image, x, milieu - 18f, 36f, 36f, 9f)
        val a = s.artiste
        if (a == null) t.texteAu(s.nom, x + 48f, milieu, 15f, g = MOYENNE, max = l - 48f)
        else { t.texteAu(s.nom, x + 48f, milieu - 8f, 15f, g = MOYENNE, max = l - 48f); t.texteAu(a, x + 48f, milieu + 9f, 13f, PALE, max = l - 48f) }
    }

    private fun bouton(mot: String, picto: String, x: Float, y: Float, l: Float, action: PendingIntent?, gris: Boolean = false) {
        if (gris) t.carte(x, y, l, 48f) else t.carte(x, y, l, 48f, CARTE_HAUT, CARTE_BAS)
        // Sur un petit téléphone, le mot rapetisse : jamais coupé.
        val taille = min(15f, 15f * (l - 24f - 27f) / t.large(mot, 15f, MOYENNE))
        val w = 27f + t.large(mot, taille, MOYENNE)
        val g = x + (l - w) / 2
        t.trace(picto, g, y + 14.5f, 19f, Toile.TEXTE)
        t.texteAu(mot, g + 27f, y + 24f, taille, g = MOYENNE)
        t.touche(x, y, l, 48f, mot, action)
    }

    // — Sans musique —

    private fun raccourcis(e: EtatMusiqueWidget) {
        val f = ReglesMusiqueWidget.format(t.largeur, t.hauteur)
        val l = t.largeur - 32f
        if (f == FormatMusique.LIGNE) return raccourcisLigne(e)
        t.oeil(16f, 16f, Toile.ROUGE)
        t.texte((e.avis ?: "Musique").let { if (e.avis == null) it.uppercase(java.util.Locale.FRENCH) else it }, 44f, 30.4f, 12f, Toile.PALE, MOYENNE, l - 28f, ecart = if (e.avis == null) .06f else 0f)
        t.touche(0f, 0f, t.largeur, 44f, "Ouvrir la musique", i.ouvre)
        val bouton = f == FormatMusique.GRAND && t.hauteur >= 300f
        val y0 = 48f; val h = t.hauteur - 16f - y0 - if (bouton) 60f else 0f
        if (bouton) bouton("Rechercher", LOUPE, 16f, t.hauteur - 64f, l, i.cherche, gris = true)
        if (e.raccourcis.isEmpty()) {
            t.phrase("Aucune écoute récente", 16f, y0 + h / 2 - 12f, l, 16f, 2)
            t.touche(16f, y0, l, h, "Ouvrir la musique", i.ouvre)
            return
        }
        val mots = f != FormatMusique.CARRE
        val col = if (!mots) 2 else (l / 72f).toInt().coerceIn(3, 6)
        val rangs = min((e.raccourcis.size + col - 1) / col, (h / if (mots) 104f else 44f).toInt().coerceIn(1, if (mots) 2 else 3))
        val large = (l - (col - 1) * 8f) / col
        val haut = h / rangs
        val tailleMot = 12f
        e.raccourcis.take(col * rangs).chunked(col).forEachIndexed { r, liste ->
            val deux = if (mots) liste.maxOf { min(2, t.lignes(it.nom, large, tailleMot)) } else 0
            val texte = if (mots) 7f + CompositionVivant.hauteurTexte(deux, tailleMot) else 0f
            val c = minOf(large, haut - texte - if (mots) 0f else 8f, 88f)
            val y = y0 + r * haut + (haut - c - texte) / 2
            liste.forEachIndexed { k, x ->
                val x0 = 16f + k * (large + 8f)
                image(x, x0 + (large - c) / 2, y, c)
                if (mots) motCentre(x.nom, x0, y + c + 7f, large, tailleMot, deux)
                t.touche(x0, y, large, c + texte, "Écouter : ${x.nom}", i.geste(GestesMusiqueAccueil.JOUER, x.id))
            }
        }
    }

    private fun image(x: RaccourciMusique, gx: Float, y: Float, c: Float) = pochette(x.image, gx, y, c, c, min(14f, c * .22f), if (x.cle != null) MIX else NOTE)

    private fun motCentre(mot: String, x: Float, y: Float, l: Float, taille: Float, lignes: Int) {
        if (t.large(mot, taille) <= l) { t.texteAu(mot, x + l / 2, y + taille * .64f, taille, ancre = .5f); return }
        t.phrase(mot, x, y, l, taille, lignes, centre = true)
    }

    /** Une seule rangée : des pochettes, leur nom à côté. */
    private fun raccourcisLigne(e: EtatMusiqueWidget) {
        val marge = if (t.hauteur < 76f) 10f else 16f
        val l = t.largeur - 2 * marge; val c = min(60f, t.hauteur - 2 * marge); val milieu = t.hauteur / 2
        if (e.raccourcis.isEmpty() || e.avis != null) {
            t.oeil(marge, milieu - 10f, Toile.ROUGE)
            t.texteAu(e.avis ?: "Aucune écoute récente", marge + 28f, milieu, 15f, max = l - 28f)
            t.touche(0f, 0f, t.largeur, t.hauteur, "Ouvrir la musique", i.ouvre)
            return
        }
        val n = min(e.raccourcis.size, (l / 150f).toInt().coerceAtLeast(1))
        val large = (l - (n - 1) * 12f) / n
        e.raccourcis.take(n).forEachIndexed { k, x ->
            val x0 = marge + k * (large + 12f)
            image(x, x0, milieu - c / 2, c)
            val lt = large - c - 10f
            val lignes = min(if (c >= 40f) 3 else 1, t.lignes(x.nom, lt, 14f))
            t.phrase(x.nom, x0 + c + 10f, milieu - CompositionVivant.hauteurTexte(lignes, 14f) / 2, lt, 14f, lignes)
            t.touche(x0, marge, large, t.hauteur - 2 * marge, "Écouter : ${x.nom}", i.geste(GestesMusiqueAccueil.JOUER, x.id))
        }
    }

    // — Dans le widget Igor (croquis 243, A) —

    fun carte(q: Pose<*>, m: MusiqueAffichee) {
        t.carte(q.x, q.y, q.l, q.h, 0xFF4A4163.toInt(), CARTE_BAS)
        // Dans une colonne étroite, la pochette laisse de la place au titre.
        val c = min(q.h - 20f, if (q.l < 310f) 52f else 76f)
        val milieu = q.y + q.h / 2
        pochette(m.pochette, q.x + 10f, milieu - c / 2, c, c, 14f)
        val x = q.x + 22f + c
        val l = q.x + q.l - 10f - 48f - 12f - x
        val b = m.avancee(maintenant) != null
        val d = dessous(m, null, pause = true)
        val haut = 19.5f + (if (d != null) 16f else 0f) + 19f + if (b) 8f else 0f
        var y = milieu - haut / 2
        y += titre(m, x, y, l, 16f, dessous = d)
        lieu(m, x, y + 11f, l); y += 19f
        if (b) barre(m, x, y + 4f, l)
        ouvre(q.x, q.y, q.l - 64f, q.h, m)
        rond(m, q.x + q.l - 34f, milieu)
    }

    fun nue(q: Pose<*>, m: MusiqueAffichee) {
        val c = min(q.h - 14f, 110f)
        pochette(m.pochette, q.x, q.y + (q.h - c) / 2, c.coerceAtMost(q.l - 160f), c.coerceAtMost(q.l - 160f), 14f)
        ouvre(q.x, q.y, c, q.h, m)
        colonne(m, q.x + c + 14f, q.y, q.l - c - 14f, q.h, lieuAvant = false, dessous(m, null))
    }

    companion object {
        private const val ENTETE_SUITE = 39f
        private const val PALE = 0xFFA39DA6.toInt()
        private const val ENCRE = 0xFF241D38.toInt()
        private const val BOUTON_HAUT = 0xFFCDB8F7.toInt()
        private const val BOUTON_BAS = 0xFFA589E6.toInt()
        private const val CARTE_HAUT = 0xFF453D5C.toInt()
        private const val CARTE_BAS = 0xFF332E42.toInt()
        private const val VIDE_HAUT = 0xFF4A3D70.toInt()
        private const val VIDE_BAS = 0xFF2A2440.toInt()

        private const val PRECEDENT = "M18 6v12L9 12zM6.5 6v12"
        private const val SUIVANT = "M6 6v12l9 -6zM17.5 6v12"
        private const val PAUSE = "M8.5 6v12M15.5 6v12"
        private const val LECTURE = "M8.5 6v12l9 -6z"
        private const val COEUR = "M12 20C5 15.5 3.5 12 3.5 9A4.5 4.5 0 0 1 12 7a4.5 4.5 0 0 1 8.5 2c0 3 -1.5 6.5 -8.5 11z"
        private const val NOTE = "M9 18V6l10 -2v11.5M9 18a2.5 2.5 0 1 1 -5 0 2.5 2.5 0 0 1 5 0zM19 15.5a2.5 2.5 0 1 1 -5 0 2.5 2.5 0 0 1 5 0z"
        private const val VOITURE = "M5 9h14l-1.5 -4h-11zM4 9v8h16V9M7 17v2M17 17v2M7.5 13h1M15.5 13h1"
        private const val TELEPHONE = "M8 3h8a1.5 1.5 0 0 1 1.5 1.5v15A1.5 1.5 0 0 1 16 21H8a1.5 1.5 0 0 1 -1.5 -1.5v-15A1.5 1.5 0 0 1 8 3zM11 18h2"
        private const val ENCEINTE = "M7 3h10v18H7zM12 17.5a3 3 0 1 0 0 -6 3 3 0 0 0 0 6zM12 7h0.1"
        private const val PC = "M4 5h16v11H4zM8.5 20h7M12 16v4"
        private const val MIX = "M4 7h3l10 10h3M4 17h3l3 -3M14 10l3 -3h3M18 5l2 2 -2 2M18 15l2 2 -2 2"
        private const val LOUPE = "M10.5 4a6.5 6.5 0 1 0 0 13 6.5 6.5 0 0 0 0 -13zM15.5 15.5L20 20"
    }
}
