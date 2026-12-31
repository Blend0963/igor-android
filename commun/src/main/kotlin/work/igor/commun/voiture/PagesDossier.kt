package work.igor.commun.voiture

/** Ce qu'une page porte, en points (1/72 de pouce) ; `y` d'un texte : sa ligne de base. Couleurs en 0xAARRGGBB. */
sealed interface TracePdf {
    data class Texte(val x: Float, val y: Float, val t: String, val taille: Float, val gras: Boolean, val couleur: Int, val aDroite: Boolean = false) : TracePdf
    data class Trait(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val couleur: Int, val epaisseur: Float, val pointille: Boolean = false) : TracePdf
    data class Courbe(val points: List<Pair<Float, Float>>, val couleur: Int, val epaisseur: Float) : TracePdf
}

/**
 * La mise en page du dossier garage (croquis 245, C) : A4, fond blanc, imprimable. Pure : [largeur] mesure un texte
 * (texte, taille, gras), le dessin lui-même est fait ailleurs (`PdfGarage`, téléphone).
 */
class PagesDossier private constructor(private val d: DossierGarage, private val largeur: (String, Float, Boolean) -> Float) {
    companion object {
        const val LARGEUR = 595f
        const val HAUTEUR = 842f
        const val PIED = "Mesures standard OBD, sans valeur de diagnostic. Puissance, couple et consommation non inclus : estimés."
        private const val G = 42f
        private const val D = LARGEUR - 42f
        private const val HAUT = 108f
        private const val BAS = 786f
        private const val NOIR = 0xFF1A1A1A.toInt()
        private const val GRIS = 0xFF666666.toInt()
        private const val FILET = 0xFFD8D8D8.toInt()
        private const val AXE = 0xFFB4B4B4.toInt()
        private const val BLEU = 0xFF1F5F8F.toInt()
        private const val ROUGE = 0xFFCC3333.toInt()

        fun compose(d: DossierGarage, largeur: (String, Float, Boolean) -> Float): List<List<TracePdf>> = PagesDossier(d, largeur).tout()
    }

    private val pages = ArrayList<ArrayList<TracePdf>>()
    private var y = BAS + 1
    private val zone = d.zone

    private fun place(h: Float) { if (y + h > BAS || pages.isEmpty()) { pages.add(ArrayList()); y = HAUT } }
    private fun met(e: TracePdf) { pages.last().add(e) }
    private fun texte(x: Float, t: String, taille: Float = 9.5f, gras: Boolean = false, couleur: Int = NOIR, aDroite: Boolean = false, dy: Float = 0f) = met(TracePdf.Texte(x, y + dy, t, taille, gras, couleur, aDroite))

    private fun tout(): List<List<TracePdf>> {
        d.codes?.let(::codes)
        if (d.moments.isNotEmpty()) {
            titre("Signalé par le conducteur", 16f)
            d.moments.forEach { paragraphe("${MotsSante.quand(it.a, d.a, zone)} · « ${it.texte} »") }
        }
        if (d.controles.isNotEmpty()) {
            titre("Contrôles antipollution", 16f)
            val (combien, manque) = MotsSante.controles(d.controles)
            paragraphe(listOfNotNull(combien, manque.ifEmpty { null }, d.effacement, d.luLe?.let { "Lecture du ${MotsSante.quand(it, d.a, zone)}" }).joinToString(" · "))
        }
        d.courbes.forEach(::trajet)
        if (d.tendances.isNotEmpty()) sante()
        if (d.echeances.isNotEmpty()) {
            titre("Entretiens", 40f)
            table(listOf("Entretien" to 0f, "Échéance" to 0.5f), d.echeances.map { listOf(it.nom, MotsSante.reste(it)) })
        }
        if (pages.isEmpty()) { place(20f); paragraphe("Aucune mesure dans ce dossier") }
        return pages.mapIndexed { i, p -> entete(i + 1, pages.size) + p + TracePdf.Texte(G, 812f, PIED, 7.5f, false, GRIS) }
    }

    private fun entete(n: Int, sur: Int): List<TracePdf> = listOf(
        TracePdf.Texte(G, 58f, coupe(d.vehicule ?: "Voiture", D - G - 180, 17f, true), 17f, true, NOIR),
        TracePdf.Texte(G, 75f, listOfNotNull(d.km?.let { MotsSante.mesure(it, "km") }, "relevé du ${MotsSante.jourLong(d.a, zone)}").joinToString(" · "), 9.5f, false, NOIR),
        TracePdf.Texte(D, 55f, "Lecture OBD, calculateur moteur", 9f, false, GRIS, true), TracePdf.Texte(D, 68f, "Page $n / $sur", 9f, false, GRIS, true),
        TracePdf.Trait(G, 88f, D, 88f, NOIR, 1.2f),
    ) + listOfNotNull(d.serie?.let { TracePdf.Texte(D, 81f, "N° de série $it", 9f, false, GRIS, true) })

    /** Un titre, jamais seul en bas de page : [suite] est la hauteur de ce qui doit le suivre. */
    private fun titre(t: String, suite: Float, sous: String? = null) {
        place(26f + suite)
        if (y > HAUT) y += 12f
        y += 8f; texte(G, t, 11f, true)
        sous?.let { y += 13f; texte(G, it, 8.5f, couleur = GRIS) }
        y += 7f
    }

    private fun paragraphe(t: String) = lignes(t, D - G, 9.5f, false).forEach { place(14f); y += 11f; texte(G, it); y += 3f }

    private fun codes(l: List<CodeDossier>) {
        titre("Codes défaut", 34f)
        d.voyant?.let { paragraphe("Voyant moteur ${if (it) "allumé" else "éteint"}") }
        if (l.isEmpty()) { paragraphe("Aucun code"); return }
        table(listOf("Code" to 0f, "Description" to 0.11f, "État" to 0.64f, "Vu le" to 0.80f), l.map { listOf(it.code, it.description, it.etat, MotsSante.quand(it.a, d.a, zone)) }, gras = true)
        for (c in l) {
            val nom = if (l.count { it.mesures.isNotEmpty() || it.autour != null } > 1) "code ${c.code}" else "code"
            if (c.mesures.isNotEmpty()) {
                titre("Mesures au moment du $nom", 40f, c.source)
                c.mesures.chunked(7).forEach { r -> table(r.mapIndexed { i, m -> m.mesure.nom to i / 7f }, listOf(r.map { MotsSante.mesure(it.valeur, it.mesure.unite, it.mesure.decimales) })) }
            }
            c.autour?.let { minute(it, c.a, nom) }
        }
    }

    private fun minute(r: ReleveVoiture, a: Long, nom: String) {
        val l = listOf("0B", "0C", "0D").mapNotNull { p -> MesuresObd.de(p)?.takeIf { m -> r.colonnes[m.pid]?.any { it != null } == true } }.take(2)
        if (l.isEmpty()) return
        titre("La minute autour du $nom", l.size * 58f + 16)
        val debut = a - 30_000; val fin = a + 30_000
        for (m in l) {
            val v = r.colonnes.getValue(m.pid); val lus = v.filterNotNull(); val marge = ((lus.max() - lus.min()) * 0.15).coerceAtLeast(1.0)
            graphe("${m.nom}, ${m.unite}", serie(m, listOf(r), (lus.min() - marge).coerceAtLeast(0.0.coerceAtMost(lus.min())), lus.max() + marge), debut, fin, 48f, listOf(a to true))
        }
        y += 11f
        met(TracePdf.Texte(COURBE, y, "− 30 s", 8f, false, GRIS)); met(TracePdf.Texte((COURBE + D) / 2 - largeur("code", 8f, false) / 2, y, "code", 8f, false, GRIS)); met(TracePdf.Texte(D, y, "+ 30 s", 8f, false, GRIS, true))
        y += 4f
    }

    private fun serie(m: MesureObd, parts: List<ReleveVoiture>, bas: Double, haut: Double): SerieTrajet {
        val a = ArrayList<Long>(); val v = ArrayList<Double>()
        for (p in parts) p.colonnes[m.pid]?.forEachIndexed { i, x -> if (x != null) { a.add(p.debut + i * ReleveVoiture.PAS_MS); v.add(x) } }
        return SerieTrajet(m.pid, m.nom, m.unite, m.decimales, bas, haut, a.toLongArray(), v.toDoubleArray())
    }

    private val COURBE = G + 96f

    /** Un petit graphe : son nom à gauche, ses deux bornes, son trait, et les instants marqués. */
    private fun graphe(nom: String, s: SerieTrajet, debut: Long, fin: Long, h: Float, marques: List<Pair<Long, Boolean>>) {
        place(h + 10); y += 6f
        val haut = y; val bas = y + h
        texte(G, nom, 8.5f, couleur = GRIS, dy = h / 2 + 3)
        met(TracePdf.Texte(COURBE - 5, haut + 6, MotsSante.nombre(s.haut, s.decimales), 7f, false, GRIS, true)); met(TracePdf.Texte(COURBE - 5, bas, MotsSante.nombre(s.bas, s.decimales), 7f, false, GRIS, true))
        met(TracePdf.Trait(COURBE, bas, D, bas, AXE, 0.7f))
        for ((a, code) in marques) if (a in debut..fin) { val x = COURBE + (D - COURBE) * ((a - debut).toFloat() / (fin - debut)); met(TracePdf.Trait(x, haut, x, bas, if (code) ROUGE else GRIS, 0.9f, true)) }
        for (t in s.traits(debut, fin)) met(TracePdf.Courbe((if (t.size == 1) listOf(t[0], t[0]) else t).map { (px, py) -> COURBE + (D - COURBE) * px to bas - h * py }, BLEU, 1.1f))
        y = bas + 4
    }

    private fun trajet(x: TrajetDossier) {
        val c = CourbesTrajet.de(x.parts) ?: return
        val marques = d.codes.orEmpty().map { it.a to true } + d.moments.map { it.a to false }
        titre("Trajet du ${MotsSante.jour(c.debut, d.a, zone)}, ${MotsSante.heure(c.debut, zone)} à ${MotsSante.heure(c.fin, zone)}", c.series.size * 50f + 16)
        for (s in c.series) graphe("${s.nom.replace("Température d'eau", "Eau")}, ${s.unite}", s, c.debut, c.fin, 40f, marques)
        y += 11f
        met(TracePdf.Texte(COURBE, y, MotsSante.heure(c.debut, zone), 8f, false, GRIS))
        MotsSante.heure((c.debut + c.fin) / 2, zone).let { m -> met(TracePdf.Texte((COURBE + D) / 2 - largeur(m, 8f, false) / 2, y, m, 8f, false, GRIS)) }
        met(TracePdf.Texte(D, y, MotsSante.heure(c.fin, zone), 8f, false, GRIS, true)); y += 4f
    }

    private fun sante() {
        titre("Santé de la voiture", 60f)
        table(listOf("Mesure" to 0f, "Dernière valeur" to 0.32f, "Comparaison" to 0.50f, "Évolution" to 0.80f), d.tendances.map { t ->
            val s = MotsSante.sujet(t.cle)
            listOf(s.nom, MotsSante.mesure(t.valeurs.last().v, s.unite, s.decimales), MotsSante.ecart(t, d.a, zone), "")
        }) { i, haut, h ->
            val v = d.tendances[i].valeurs.takeLast(60).map { it.v }; val e = (v.max() - v.min()).coerceAtLeast(MotsSante.sujet(d.tendances[i].cle).etendue); val milieu = (v.max() + v.min()) / 2
            val x0 = G + (D - G) * 0.80f
            if (v.size > 1) met(TracePdf.Courbe(v.mapIndexed { k, q -> x0 + (D - x0) * k / (v.size - 1) to haut + h / 2 - ((q - milieu) / e).toFloat() * (h - 6) }, BLEU, 1f))
        }
    }

    /** Une table : colonnes (titre, part de la largeur où elle commence) ; les textes longs passent à la ligne. */
    private fun table(col: List<Pair<String, Float>>, l: List<List<String>>, gras: Boolean = false, plus: (Int, Float, Float) -> Unit = { _, _, _ -> }) {
        fun x(i: Int) = G + (D - G) * col[i].second
        fun large(i: Int) = (if (i < col.lastIndex) x(i + 1) else D) - x(i) - 6
        fun tete() {
            y += 10f; col.forEachIndexed { i, c -> met(TracePdf.Texte(x(i), y, coupe(c.first, large(i), 8.5f, false), 8.5f, false, GRIS)) }
            y += 5f; met(TracePdf.Trait(G, y, D, y, FILET, 0.7f))
        }
        place(34f); tete()
        l.forEachIndexed { n, r ->
            val cases = r.mapIndexed { i, t -> lignes(t, large(i), 9.5f, gras && i == 0) }
            val h = cases.maxOf { it.size }.coerceAtLeast(1) * 12f + 6
            val page = pages.size; place(h); if (pages.size != page) tete()
            cases.forEachIndexed { i, t -> t.forEachIndexed { k, s -> met(TracePdf.Texte(x(i), y + 12 + k * 12, s, 9.5f, gras && i == 0, NOIR)) } }
            plus(n, y, h)
            y += h; met(TracePdf.Trait(G, y, D, y, FILET, 0.7f))
        }
        y += 4f
    }

    private fun lignes(t: String, l: Float, taille: Float, gras: Boolean): List<String> {
        val r = ArrayList<String>(); var ici = ""
        for (mot in t.split(' ')) {
            val essai = if (ici.isEmpty()) mot else "$ici $mot"
            if (largeur(essai, taille, gras) <= l) { ici = essai; continue }
            if (ici.isNotEmpty()) r.add(ici)
            // Un mot plus long que la ligne se coupe.
            var m = mot
            while (m.length > 1 && largeur(m, taille, gras) > l) { var k = m.length - 1; while (k > 1 && largeur(m.take(k), taille, gras) > l) k--; r.add(m.take(k)); m = m.drop(k) }
            ici = m
        }
        if (ici.isNotEmpty()) r.add(ici)
        return r
    }

    private fun coupe(t: String, l: Float, taille: Float, gras: Boolean): String {
        if (largeur(t, taille, gras) <= l) return t
        var k = t.length
        while (k > 1 && largeur(t.take(k) + "…", taille, gras) > l) k--
        return t.take(k).trim() + "…"
    }
}
