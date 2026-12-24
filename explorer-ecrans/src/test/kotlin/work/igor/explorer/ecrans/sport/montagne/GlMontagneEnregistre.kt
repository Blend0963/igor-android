package work.igor.explorer.ecrans.sport.montagne

import work.igor.explorer.ecrans.bloc.Gl
import java.nio.ByteBuffer
import java.util.Base64

/** Note chaque ordre du dessin de la montagne, pour le vérifier ici ou le rejouer dans un navigateur (WebGL 2). */
class GlMontagneEnregistre(private val refuse: Boolean = false) : GlMontagne {
    val ordres = ArrayList<String>()
    private var n = 0
    private fun note(nom: String, vararg a: Any) { ordres += "[\"$nom\"" + a.joinToString("") { "," + when (it) { is String -> kotlinx.serialization.json.JsonPrimitive(it).toString(); is FloatArray -> it.joinToString(",", "[", "]"); is ByteBuffer -> "\"${b64(it)}\""; else -> it.toString() } } + "]" }
    private fun b64(b: ByteBuffer) = ByteArray(b.remaining()).also { b.duplicate().get(it) }.let { Base64.getEncoder().encodeToString(it) }
    fun noms() = ordres.map { it.substring(2).substringBefore('"') }
    override fun programme(sommets: String, couleurs: String): Int { if (refuse) error("shader refusé"); n++; note("programme", n, sommets, couleurs); return n }
    override fun uniforme(programme: Int, nom: String): Int { n++; note("uniforme", n, programme, nom); return n }
    override fun attribut(programme: Int, nom: String) = error("inutile ici")
    override fun utilise(programme: Int) = note("utilise", programme)
    private class Brut(val t: String) { override fun toString() = t }
    override fun sommets(octets: ByteBuffer, pas: Int, attributs: List<Gl.Attribut>): Gl.Sommets { n++; note("sommets", n, octets, pas, Brut(attributs.joinToString(",", "[", "]") { "[${it.place},${it.nombre},${it.ou}]" })); return Gl.Sommets(n, n) }
    override fun oublie(s: Gl.Sommets) = note("oublie", s.tableau)
    override fun oublieProgramme(programme: Int) = note("oublieProgramme")
    override fun entier(u: Int, v: Int) = note("entier", u, v)
    override fun reels(u: Int, vararg v: Float) = note("reels", u, v)
    override fun points(u: Int, xy: FloatArray) = error("inutile ici")
    override fun matrice(u: Int, m: FloatArray) = note("matrice", u, m)
    override fun active(quoi: Int, oui: Boolean) = note("active", quoi, oui)
    override fun melange(source: Int, dest: Int) = note("melange", source, dest)
    override fun profondeur(compare: Int, ecrit: Boolean) = Unit
    override fun question() = 0
    override fun demande(question: Int, dessine: () -> Unit) = dessine()
    override fun reponse(question: Int): Boolean? = null
    override fun oublieQuestion(question: Int) = Unit
    override fun ecritCouleur(oui: Boolean) = error("inutile ici")
    override fun faces(avant: Int, cachees: Int) = error("inutile ici")
    override fun dessine(s: Gl.Sommets, nombre: Int) = note("dessine", s.tableau, nombre)
    override fun rends() = note("rends")
    override fun image(l: Int, h: Int, octets: ByteBuffer, proche: Boolean): Int { check(octets.remaining() == l * h * 4); n++; note("image", n, l, h, octets, proche); return n }
    override fun oublieImage(i: Int) = note("oublieImage", i)
    override fun lie(place: Int, image: Int) = note("lie", place, image)
    override fun maillage(sommets: ByteBuffer, triangles: ByteBuffer): GlMontagne.Maillage { n++; note("maillage", n, sommets, triangles); return GlMontagne.Maillage(n, n, n, triangles.remaining() / 4) }
    override fun dessine(m: GlMontagne.Maillage) = note("dessineMaillage", m.tableau, m.nombre)
    override fun oublie(m: GlMontagne.Maillage) = note("oublieMaillage", m.tableau)
    override fun bande(s: Gl.Sommets, octets: ByteBuffer, nombre: Int) { check(octets.remaining() == nombre * 12); note("bande", s.tableau, octets, nombre) }
    override fun ecritProfondeur(oui: Boolean) = note("ecritProfondeur", oui)
    override fun efface(l: Int, h: Int) = note("efface", l, h)
}
