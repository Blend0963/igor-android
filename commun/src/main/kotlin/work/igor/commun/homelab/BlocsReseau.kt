package work.igor.commun.homelab

import work.igor.commun.maquette.Boite
import work.igor.commun.maquette.Geometrie
import work.igor.commun.maquette.LampeMaquette
import work.igor.commun.maquette.PlanMaison
import work.igor.commun.maquette.Rectangle
import work.igor.commun.maquette.Volumes
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Le réseau en blocs (croquis 235) : des blocs tous de la même forme sur un socle. La place dit le rôle (Internet en haut, la
 * maison en bas), la taille dit l'importance, le nom est écrit dessus. La jauge sur la tranche dit la charge ou le débit, l'épaisseur
 * d'un câble aussi ; de petits paquets y circulent. Ambre : à voir. Sombre : arrêté. Tout est calculé ici, sans dessin.
 */
enum class VueLab(val titre: String) { ECHANGES("Échanges"), EQUIPEMENTS("Équipements"), SERVEUR("Serveur") }

/** Un bloc, par son milieu. [jauge] : la part allumée de sa tranche (null : pas de jauge). [pourcent] : écrit après son nom. */
data class BlocLab(
    val id: String, val nom: String, val sous: String, val x: Float, val y: Float, val large: Float, val profond: Float, val haut: Float,
    val eteint: Boolean = false, val fort: Boolean = false, val alerte: Boolean = false, val jauge: Float? = null, val pourcent: Int? = null,
)

/** Un câble, d'un angle droit à l'autre, vers le bloc [bloc]. [demi] : la moitié de son épaisseur ; [paquets] : combien y circulent. */
data class CableLab(val bloc: String, val points: List<Pair<Float, Float>>, val demi: Float = 3f, val paquets: Int = 0) {
    private val longs = points.zipWithNext { a, b -> abs(b.first - a.first) + abs(b.second - a.second) }
    val long = longs.sum()
    /** Le point à la distance [d] du départ ; le troisième dit si le câble y est couché. */
    fun a(d0: Float): Triple<Float, Float, Boolean> {
        var d = d0; var k = 0
        while (k < longs.lastIndex && d > longs[k]) d -= longs[k++]
        val a = points[k]; val b = points[k + 1]; val e = if (longs[k] > 0) (d / longs[k]).coerceIn(0f, 1f) else 0f
        return Triple(a.first + (b.first - a.first) * e, a.second + (b.second - a.second) * e, a.second == b.second)
    }
}

class VueBlocs(val cadre: Rectangle, val zoom: Float, val blocs: List<BlocLab>, val cables: List<CableLab>, private val sortie: String?) {
    val large get() = cadre.x1; val profond get() = cadre.y1
    fun bloc(id: String) = blocs.firstOrNull { it.id == id }

    /** Ce qui reste éclairé quand [choix] est choisi : ses câbles et ses voisins ; null : tout. */
    private fun eclaires(choix: String?): Set<String>? = when {
        choix == null || choix == OPN || bloc(choix) == null -> null
        cables.isEmpty() -> setOf(choix)
        // Un réseau sort par la sortie du moment : son chemin entier reste allumé.
        choix.startsWith("z:") -> setOfNotNull(choix, OPN, sortie)
        else -> setOf(choix, OPN)
    }
    fun loin(id: String, choix: String?) = eclaires(choix)?.let { id !in it } ?: false
    /** La hauteur du dessus d'un bloc : le choisi monte. */
    fun dessus(b: BlocLab, choix: String?) = SOCLE + b.haut + if (b.id == choix) MONTE else 0f

    /** Les câbles, et ce qui fait l'ombre au pied des blocs. */
    fun plan(choix: String? = null): PlanMaison {
        val b = mutableListOf<Boite>(); val e = eclaires(choix)
        cables.forEach { c ->
            val vif = e == null || c.bloc in e
            c.points.zipWithNext { p, q -> b += Boite(min(p.first, q.first) - c.demi, min(p.second, q.second) - c.demi, max(p.first, q.first) + c.demi, max(p.second, q.second) + c.demi, SOCLE, SOCLE + 5 + if (vif) .5f else 0f, if (!vif) .14f else if (e == null) .42f else .6f, Geometrie.VIF) }
        }
        b += Boite(6f, 6f, large - 6, profond - 6, 0f, 18f, 1f)
        blocs.forEach { b += Boite(it.x - it.large / 2 + 6, it.y - it.profond / 2 + 6, it.x + it.large / 2 - 6, it.y + it.profond / 2 - 6, 0f, min(38f, SOCLE + it.haut - 6), 1f) }
        return PlanMaison(cadre, 118f, emptyList(), meubles = b)
    }

    /** Le socle et les blocs, aux arêtes cassées, avec leur jauge. */
    fun volumes(choix: String? = null): FloatArray {
        val v = Volumes()
        v.volume(Volumes.rect(0f, 0f, large, profond, 14f), Volumes.Axe.Z, 0f, SOCLE, 3f, .24f)
        blocs.forEach { b ->
            val choisi = b.id == choix; val loin = loin(b.id, choix)
            val haut = dessus(b, choix); val x0 = b.x - b.large / 2; val x1 = b.x + b.large / 2; val y1 = b.y + b.profond / 2
            v.volume(Volumes.rect(x0, b.y - b.profond / 2, x1, y1, 14f), Volumes.Axe.Z, SOCLE, haut, 4f, (if (b.eteint) .34f else if (b.fort) .86f else .66f) * (if (loin) .5f else 1f) + if (choisi) .3f else 0f)
            val part = b.jauge ?: return@forEach
            if (b.eteint || loin) return@forEach
            val u0 = x0 + 22; val u1 = x1 - 22; val z = (SOCLE + haut) / 2; val r = 3.4f
            v.volume(Volumes.rect(u0, z - r, u1, z + r, r - .1f, 2), Volumes.Axe.Y, y1 - 1, y1 + .6f, .3f, .16f)
            v.volume(Volumes.rect(u0, z - r, u0 + (u1 - u0) * part.coerceIn(.03f, 1f), z + r, r - .1f, 2), Volumes.Axe.Y, y1 - .5f, y1 + 1.4f, .3f, 1f, if (b.alerte) Geometrie.VIF2 else Geometrie.VIF)
        }
        return v.sommets
    }

    val circule = cables.any { it.paquets > 0 }
    /** Les paquets à l'instant [ms]. */
    fun paquets(ms: Long, choix: String? = null): FloatArray {
        val v = Volumes(); val e = eclaires(choix)
        cables.forEachIndexed { j, c ->
            if (c.long <= 0 || (e != null && c.bloc !in e)) return@forEachIndexed
            for (i in 0 until c.paquets) {
                val (x, y, couche) = c.a((((ms * .07 + j * 97 + i * c.long / c.paquets) % c.long)).toFloat()); val g = c.demi + 1
                v.boite(x - if (couche) 14f else g, y - if (couche) g else 14f, x + if (couche) 14f else g, y + if (couche) g else 14f, SOCLE, SOCLE + 7, 1.35f, Geometrie.VIF)
            }
        }
        return v.sommets
    }

    companion object {
        const val OPN = "opn"; const val WIFI = "wifi"
        const val SOCLE = 24f; const val MONTE = 22f
        const val INCLINE = 1.08f; const val PORTEE = 620f; const val JOUR = .07f
        val VIF = floatArrayOf(.36f, .74f, .52f); val VIF2 = floatArrayOf(.97f, .68f, .27f)
        private const val L = 1200f; private const val M = 600f

        fun lampes(c: Rectangle) = listOf(
            LampeMaquette("a", c.x1 * .16f, c.y1 * .75f, 620f, true, .2f, Triple(255, 216, 178)), LampeMaquette("b", c.x1 * .85f, c.y1 * .7f, 640f, true, .17f, Triple(196, 216, 240)),
            LampeMaquette("c", c.x1 * .5f, c.y1 * .3f, 600f, true, .17f, Triple(226, 226, 226)),
        )

        /** null : la maison ne donne pas de quoi faire cette vue. [serveur] : celui dont on veut les machines ; null : toutes. */
        fun de(h: Homelab, vue: VueLab, serveur: String? = null): VueBlocs? = when (vue) {
            VueLab.ECHANGES -> h.schema?.takeIf { it.routeur != null }?.let(::echanges)
            VueLab.EQUIPEMENTS -> h.schema?.takeIf { it.routeur != null || it.equipements.isNotEmpty() }?.let { equipements(it, h) }
            VueLab.SERVEUR -> serveur(h, serveur)
        }

        /** L'épaisseur et les paquets d'un débit : bornés, une grosse copie ne couvre pas la vue. */
        internal fun demi(d: Double?) = 3f + min(14.0, (d ?: 0.0) * .34).toFloat()
        internal fun combien(d: Double?) = if (d == null || d < DitsHomelab.CALME) 0 else (d / 8).roundToInt().coerceIn(1, 5)
        private fun sens(p: List<Pair<Float, Float>>, inverse: Boolean) = if (inverse) p.reversed() else p

        /** Les blocs du haut : une à trois sorties, réparties. */
        private fun placesHaut(n: Int) = when (n) { 1 -> listOf(M); 2 -> listOf(M - 230, M + 230); else -> listOf(M - 385, M, M + 385) }

        /** Les réseaux : une rangée tant que leurs noms tiennent, sinon trois par rangée. Rend leurs places et la fin du socle. */
        private class Rangees(noms: List<String>, private val y0: Float) {
            private val n = noms.size
            private val ligne = n <= 3 || (n <= 5 && noms.all { it.length <= 9 })
            private val par = if (ligne) max(1, n) else 3
            private val pas = if (ligne) min(380f, (L - 40) / par) else 380f
            val large = min(330f, pas - 20 - if (par <= 3) 30 else 0); val profond = if (ligne) 140f else 130f
            fun x(i: Int) = M + (i % par - (par - 1) / 2f) * pas
            fun y(i: Int) = y0 + i / par * RANG
            val fin = y0 + (ceil(n / par.toFloat()) - 1).coerceAtLeast(0f) * RANG + 170
            /** Du bus ([bus]) au réseau [i] : droit dessus au premier rang, par l'allée entre deux colonnes ensuite. */
            fun chemin(i: Int, bus: Float): List<Pair<Float, Float>> {
                val x = x(i); val y = y(i)
                if (i < par) return listOf(M to bus, x to bus, x to y)
                val allee = if (par == 1) x else if (i % par <= 1) (x(0) + x(1)) / 2 else (x(par - 2) + x(par - 1)) / 2
                val avant = y - profond / 2 - 30
                return listOf(M to bus, allee to bus, allee to avant, x to avant, x to y)
            }
        }
        private const val RANG = 200f
        private fun net(p: List<Pair<Float, Float>>) = p.filterIndexed { i, q -> i == 0 || q != p[i - 1] }

        private fun echanges(s: SchemaLab): VueBlocs {
            val r = s.routeur!!; val y = floatArrayOf(140f, 520f, 1010f); val y0 = (y[0] + y[1]) / 2; val y1 = (y[1] + y[2]) / 2 + 20
            val rang = Rangees(s.reseaux.map { it.nom }, y[2])
            val total = max(r.debit?.total ?: 0.0, s.reseaux.maxOfOrNull { it.debit?.total ?: 0.0 } ?: 0.0)
            fun part(d: DebitLab?) = if (d == null || total <= 0) null else (d.total / total).toFloat().coerceIn(0f, 1f)
            val xs = placesHaut(s.sorties.size)
            val blocs = s.sorties.mapIndexed { i, o -> BlocLab("s:" + o.cle, o.nom, DitsHomelab.sortie(o, true), xs[i], y[0], 300f, 130f, if (DitsHomelab.dort(o)) 30f else 34f, eteint = DitsHomelab.dort(o), alerte = o.etat == "lent", jauge = part(o.debit)) } +
                BlocLab(OPN, r.nom, listOfNotNull(r.debit?.let { DitsHomelab.debit(it.total) }, r.refus?.let { "${DitsHomelab.entier(it)} refus" }).joinToString(", "), M, y[1], 440f, 170f, 56f, fort = true, jauge = 1f) +
                s.reseaux.mapIndexed { i, z -> BlocLab("z:" + z.id, z.nom, z.debit?.let { if (it.total < DitsHomelab.CALME) "Aucun" else DitsHomelab.debit(it.total) }.orEmpty(), rang.x(i), rang.y(i), rang.large, rang.profond, 34f, eteint = z.debit != null && z.debit.total < DitsHomelab.CALME, jauge = part(z.debit)) }
            val cables = s.sorties.mapIndexed { i, o -> CableLab("s:" + o.cle, sens(net(listOf(xs[i] to y[0], xs[i] to y0, M to y0, M to y[1])), o.debit?.let { it.envoye > it.recu } == true), demi(o.debit?.total), if (DitsHomelab.dort(o)) 0 else combien(o.debit?.total)) } +
                s.reseaux.mapIndexed { i, z -> CableLab("z:" + z.id, sens(net(listOf(M to y[1]) + rang.chemin(i, y1)), z.debit?.let { it.envoye > it.recu } == true), demi(z.debit?.total), combien(z.debit?.total)) }
            return VueBlocs(Rectangle(0f, 0f, L, rang.fin), .88f, blocs, cables, active(s))
        }
        private fun active(s: SchemaLab) = (s.sorties.firstOrNull { it.active && it.cle != "tunnel" } ?: s.sorties.firstOrNull { it.active })?.let { "s:" + it.cle }

        private val TROIS = floatArrayOf(190f, 600f, 1010f)

        private fun equipements(s: SchemaLab, h: Homelab): VueBlocs {
            val xs = placesHaut(s.sorties.size); val yo = 440f; var y = 770f
            val blocs = mutableListOf<BlocLab>(); val cables = mutableListOf<CableLab>()
            s.sorties.forEachIndexed { i, o ->
                blocs += BlocLab("s:" + o.cle, o.nom, DitsHomelab.sortie(o, false), xs[i], 130f, 300f, 140f, 30f, eteint = DitsHomelab.dort(o), alerte = o.etat == "lent", jauge = 1f)
                cables += CableLab("s:" + o.cle, net(listOf(xs[i] to 130f, xs[i] to 285f, M to 285f, M to yo)), paquets = if (DitsHomelab.dort(o) || o.etat != "on") 0 else 1)
            }
            if (s.routeur != null) blocs += BlocLab(OPN, s.routeur.nom, "Routeur et pare-feu", M, yo, 420f, 170f, 56f, fort = true, jauge = 1f)
            // Un serveur : au milieu. Plusieurs : deux par rangée, le tronc passe entre eux.
            val seul = s.serveurs.size <= 1
            s.serveurs.forEachIndexed { i, v ->
                val x = if (seul) M else if (i % 2 == 0) 330f else 870f; val yy = 770f + if (seul) 0f else i / 2 * RANG_FORT
                y = max(y, yy)
                blocs += BlocLab(v.id, v.nom, listOfNotNull(DitsHomelab.n(v.machines, "machine"), if (v.aVoir > 0) "${v.aVoir} à voir" else null).joinToString(", "), x, yy, 420f, 170f, 56f, fort = true, alerte = v.aVoir > 0 || v.etat == EtatLab.ALERTE, eteint = v.etat == EtatLab.ARRET || v.etat == EtatLab.ABSENT, jauge = if (v.etat == EtatLab.INCONNU) null else 1f)
                cables += CableLab(v.id, net(listOf(M to yo, M to yy, x to yy)), paquets = if (v.etat == EtatLab.MARCHE || v.etat == EtatLab.ALERTE) 2 else 0)
            }
            // Les équipements de part et d'autre du serveur seul ; les autres dessous, trois par rangée.
            val autres = s.equipements.map { (id, nom, e) -> BlocLab(id, nom, DitsHomelab.masculin(e), 0f, 0f, 280f, 150f, 38f, eteint = e == EtatLab.ARRET || e == EtatLab.ABSENT, alerte = e == EtatLab.ALERTE, jauge = if (e == EtatLab.INCONNU) null else 1f) } +
                listOfNotNull(s.wifi?.let { BlocLab(WIFI, "Wi-Fi", DitsHomelab.n(it, "appareil"), 0f, 0f, 280f, 150f, 38f, jauge = 1f) })
            val cotes = if (s.serveurs.isEmpty()) TROIS else if (seul) floatArrayOf(190f, 1010f) else FloatArray(0)
            val dessous = y + 220
            autres.forEachIndexed { i, b ->
                val k = i - cotes.size
                val x = if (k < 0) cotes[i] else TROIS[k % 3]; val yy = if (k < 0) 770f else dessous + k / 3 * 220
                y = max(y, yy); blocs += b.copy(x = x, y = yy)
                val a = if (x > M) 840f else 360f
                val p = when {
                    k < 0 -> listOf(M to yo, x to yo, x to yy)
                    seul -> listOf(M to yo, a to yo, a to yy - 110, x to yy - 110, x to yy)
                    else -> listOf(M to yo, M to dessous - 110, a to dessous - 110, a to yy - 110, x to yy - 110, x to yy)
                }
                cables += CableLab(b.id, net(p), paquets = if (b.eteint) 0 else 1)
            }
            val y2 = y + 350; val bus = y2 - 165; val rang = Rangees(s.reseaux.map { it.nom }, y2)
            s.reseaux.forEachIndexed { i, z ->
                val nouveau = h.elements.any { it.zone == z.id && it.id in h.nouveaux }
                blocs += BlocLab("z:" + z.id, z.nom, if (z.appareils == 0) "Aucun appareil" else DitsHomelab.n(z.appareils, "appareil"), rang.x(i), rang.y(i), rang.large, rang.profond, 30f, eteint = z.appareils == 0 && !nouveau, alerte = nouveau, jauge = 1f)
                cables += CableLab("z:" + z.id, net(listOf(M to yo) + rang.chemin(i, bus)), paquets = if (z.appareils > 0) 1 else 0)
            }
            return VueBlocs(Rectangle(0f, 0f, L, if (s.reseaux.isEmpty()) y + 180 else rang.fin), .9f, blocs, cables, active(s))
        }
        private const val RANG_FORT = 240f

        /** Les machines d'un serveur, trois par rangée ; le socle s'allonge autant qu'il en faut. */
        private fun serveur(h: Homelab, id: String?): VueBlocs? {
            val m = DitsHomelab.machines(h, id); if (m.isEmpty()) return null
            val w = (L - 80) / 3; val haut = 265f
            val blocs = m.mapIndexed { i, e ->
                val dort = e.etat != EtatLab.MARCHE && e.etat != EtatLab.ALERTE; val c = h.conteneursDe(e).size
                val sous = if (dort) e.etat.dit else if (c > 0) DitsHomelab.n(c, "conteneur") else e.memoire?.let { "Mémoire ${it.roundToInt()} %" }.orEmpty()
                BlocLab(e.id, e.nom, sous, 40 + w * (i % 3 + .5f), 40 + haut * (i / 3 + .5f), w - 50, haut - 95, 44f, eteint = dort, alerte = e.etat == EtatLab.ALERTE, jauge = e.cpu?.let { (it / 100).toFloat() }, pourcent = if (dort) null else e.cpu?.roundToInt())
            }
            return VueBlocs(Rectangle(0f, 0f, L, ceil(m.size / 3f) * haut + 80), .86f, blocs, emptyList(), null)
        }
    }
}
