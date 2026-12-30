package work.igor.telephone.page205

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import work.igor.voiture.musique.ArtisteVue
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.ResultatsMusique
import work.igor.voiture.musique.TypeMusique

/** Les artistes, titres et portraits inventés du croquis 240, dessinés ici : jamais de vrais. */
internal object ArtistesEssai {
    private fun image(f: (Canvas) -> Unit): ImageBitmap = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888).also { f(Canvas(it)) }.asImageBitmap()
    private fun fond(c: Canvas, a: Long, b: Long) = c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 360f, 360f, a.toInt(), b.toInt(), Shader.TileMode.CLAMP) })
    private fun portrait(seul: Boolean, a: Long, b: Long, lueur: Long) = image { c ->
        fond(c, a, b)
        c.drawPaint(Paint().apply { shader = android.graphics.RadialGradient(230f, 115f, 190f, lueur.toInt(), lueur.toInt() and 0xFFFFFF, Shader.TileMode.CLAMP) })
        fun tete(x: Float, y: Float, r: Float, k: Long) { val p = Paint().apply { isAntiAlias = true; color = k.toInt() }; c.drawOval(x - r * .8f, y - r, x + r * .8f, y + r, p); c.drawRect(x - r * .34f, y + r * .5f, x + r * .34f, y + r * 1.6f, p); c.drawOval(x - r * 2.2f, y + r * 1.3f, x + r * 2.2f, 560f, p) }
        if (!seul) { tete(95f, 165f, 43f, 0xCC2A2230); tete(275f, 170f, 41f, 0xCC2A2230) }
        tete(180f, 150f, 56f, 0xFF17131C); if (seul) c.drawOval(108f, 105f, 158f, 240f, Paint().apply { isAntiAlias = true; color = 0xFF17131C.toInt() })
    }
    private fun pochette(a: Long, b: Long, astre: Long, forme: Int) = image { c ->
        fond(c, a, b); val p = Paint().apply { isAntiAlias = true; color = astre.toInt() }
        when (forme) { 0 -> { c.drawCircle(180f, 180f, 46f, p); c.drawRect(0f, 200f, 360f, 360f, Paint().apply { color = 0xFF2B1A20.toInt() }) }; 1 -> for (i in 0..11) c.drawRect(i * 34f, 60f + 23 * (i % 4), i * 34f + 5, 200f + 30 * (i % 3), p)
            2 -> for (i in 0..8) c.drawRect(0f, 90f + i * 30, 360f, 94f + i * 30, p); else -> for (i in 0..8) c.drawArc(120f * (i % 3), 120f * (i / 3), 120f * (i % 3) + 120, 120f * (i / 3) + 120, 90f * i, 180f, true, p) }
    }
    val images = mapOf(
        "a0" to portrait(true, 0xFF46324F, 0xFF8C4538, 0xFFF2B27A), "a1" to portrait(false, 0xFF1F4A50, 0xFF3C8A86, 0xFFD6EFDF), "a2" to portrait(false, 0xFF2C2350, 0xFF7F6BB8, 0xFFFFC9A8), "a3" to portrait(false, 0xFF2F4A35, 0xFF7EA06F, 0xFFEEE6B8), "a4" to portrait(false, 0xFF5B2F2A, 0xFFC65B46, 0xFFFFE0A8),
        "m1" to pochette(0xFFF2B266, 0xFFB4483C, 0xFFFFF1C8, 0), "m2" to pochette(0xFF123A48, 0xFF5FA3AE, 0x88FFFFFF, 1), "m3" to pochette(0xFF2D0F2E, 0xFF5A1E50, 0xFFE0508C, 3), "m4" to pochette(0xFFDCE0A8, 0xFF1F4A32, 0xFF23402C, 1), "m5" to pochette(0xFFEEE1C4, 0xFFE8D7A8, 0xFFC98A2E, 3), "m6" to pochette(0xFFE8E4DA, 0xFF2E7F80, 0xFF4D9C98, 2), "m7" to pochette(0xFFC65B46, 0xFF2F4A50, 0xFFE6A54A, 3), "m0" to pochette(0xFF241A52, 0xFF8E6BC9, 0xFFFFF1C8, 0),
    )
    private fun artiste(n: Int, nom: String) = ElementMusique("x://artist/$n", TypeMusique.Artiste, nom, image = "a$n")
    val camille = artiste(0, "Camille Untel")
    val autres = listOf(artiste(3, "Les Peupliers"), artiste(2, "Groupe inventé"), artiste(1, "Les Phares Lointains"), artiste(4, "Nour et Basile"))
    private fun titre(n: Int, nom: String, s: Int, artiste: String = "Camille Untel", album: String = nom) = ElementMusique("x://track/$n", TypeMusique.Titre, nom, artiste, album, s, "m$n")
    val meilleurs = listOf(titre(1, "Nationale 12", 187), titre(2, "Pluie d'été", 199), titre(6, "Marée basse", 178), titre(7, "Kiosque", 206), titre(4, "Retour", 230))
    private fun album(n: Int, nom: String, annee: String? = null, artiste: String? = null) = ElementMusique("x://album/$n$nom", TypeMusique.Album, nom, artiste, image = "m$n", annee = annee)
    val albums = listOf(album(1, "Nationale 12", "2026"), album(2, "Pluie d'été", "2023"), album(5, "Les arcs", "2021"), album(4, "Retour", "2018"))
    private fun autre(t: TypeMusique, n: Int, nom: String, artiste: String? = null) = ElementMusique("x://${t.mot}/$n", t, nom, artiste, image = "m$n")
    private val listes = listOf(autre(TypeMusique.Playlist, 1, "Camille Untel, l'essentiel"), autre(TypeMusique.Playlist, 4, "Chansons de route"))
    private val radios = listOf(autre(TypeMusique.Radio, 5, "Onde inventée")); private val podcasts = listOf(autre(TypeMusique.Podcast, 7, "Voix de la route"))
    val chezCamille = ResultatsMusique(meilleurs, albums, listOf(camille, autres[1], autres[0]), listes, radios, podcasts, camille, meilleurs.take(4))
    val unTitre = ResultatsMusique(listOf(meilleurs[0], titre(4, "Retour", 230, "Les Peupliers"), titre(3, "Station-service", 251, "Groupe inventé")), albums.take(1), listOf(camille, autres[0]), listes.takeLast(1), radios, podcasts, meilleurs[0])
    val unPodcast = ResultatsMusique(listOf(titre(5, "Un très long titre qui n'en finit pas", 402, "Orchestre des Aulnaies"), titre(0, "Les phares dans la brume", 214, "Groupe inventé"), titre(7, "Kiosque", 206, "Nour et Basile")), emptyList(), listOf(autres[3], autres[2], autres[1]), emptyList(), radios, podcasts, autre(TypeMusique.Podcast, 5, "Le jazz en dix nuits"))
    val page = ArtisteVue("Camille Untel", "a0", meilleurs + titre(5, "Les arcs", 240), albums, listOf(album(6, "Marée basse", "2026"), album(7, "Kiosque", "2025"), album(3, "Station-service", "2024")),
        listOf(album(0, "Les phares dans la brume", artiste = "Groupe inventé"), album(7, "Kiosque", artiste = "Nour et Basile"), album(6, "Marée basse", artiste = "Les Phares Lointains")), autres)
    const val TEXTE = "Camille Untel est une artiste de chanson pop inventée pour ce croquis. Un premier album en 2018, puis une tournée de deux ans sur les petites routes, de salle des fêtes en salle des fêtes.\nSon deuxième album, plus dépouillé, paraît en 2021. Elle joue depuis avec trois musiciens, eux aussi inventés, et n'enregistre que l'hiver."
}
