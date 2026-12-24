package work.igor.explorer.ecrans.bloc

import java.nio.ByteBuffer
import java.util.Base64

/** Note chaque ordre, pour le vérifier ici ou le rejouer dans un navigateur (WebGL 2, les mêmes ordres et les mêmes nombres). */
class GlEnregistre(private val refuse: Boolean = false, private val vers: java.io.Writer? = null) : Gl {
    val ordres = ArrayList<String>()
    /** Le rejeu : pendant que les tuiles se montent, seules les créations sont écrites. */
    var monte = false
    private var n = 0
    private fun note(nom: String, vararg a: Any) { if (monte && nom !in listOf("programme", "uniforme", "sommets")) return
        val o = "[\"$nom\"" + a.joinToString("") { "," + when (it) { is String -> kotlinx.serialization.json.JsonPrimitive(it).toString(); is FloatArray -> it.joinToString(",", "[", "]"); else -> it.toString() } } + "]"
        if (vers == null) ordres += o else { if (n0++ > 0) vers.write(",\n"); vers.write(o) } }
    private var n0 = 0
    fun noms() = ordres.map { it.substring(2).substringBefore('"') }
    override fun programme(sommets: String, couleurs: String): Int { if (refuse) error("shader refusé"); note("programme", sommets, couleurs); return 1 }
    val uniformes = ArrayList<String>()
    override fun uniforme(programme: Int, nom: String): Int { uniformes += nom; note("uniforme", nom); return uniformes.size - 1 }
    override fun attribut(programme: Int, nom: String) = listOf("p", "n").indexOf(nom)
    override fun utilise(programme: Int) = note("utilise")
    override fun sommets(octets: ByteBuffer, pas: Int, attributs: List<Gl.Attribut>): Gl.Sommets { val o = ByteArray(octets.remaining()); octets.duplicate().get(o); n++
        note("sommets", n, Base64.getEncoder().encodeToString(o), pas, attributs.joinToString(",", "[", "]") { "[${it.place},${it.nombre},${it.type},${it.norme},${it.ou}]" }.let { Brut(it) }); return Gl.Sommets(n, n) }
    private class Brut(val t: String) { override fun toString() = t }
    override fun oublie(s: Gl.Sommets) = note("oublie", s.tableau)
    override fun oublieProgramme(programme: Int) = note("oublieProgramme")
    override fun entier(u: Int, v: Int) = note("entier", u, v)
    override fun reels(u: Int, vararg v: Float) = note("reels", u, v)
    override fun points(u: Int, xy: FloatArray) = note("points", u, xy)
    override fun matrice(u: Int, m: FloatArray) = note("matrice", u, m)
    override fun active(quoi: Int, oui: Boolean) = note("active", quoi, oui)
    override fun melange(source: Int, dest: Int) = note("melange", source, dest)
    override fun profondeur(compare: Int, ecrit: Boolean) = note("profondeur", compare, ecrit)
    /** Ce que la carte graphique répondra à chaque question, dans l'ordre où elles sont créées ; null : pas encore. */
    var reponses: List<Boolean?> = listOf(null, null)
    private var questions = 0
    override fun question() = questions++
    override fun demande(question: Int, dessine: () -> Unit) { note("demande", question); dessine() }
    override fun reponse(question: Int) = reponses[question % 2]
    override fun oublieQuestion(question: Int) = note("oublieQuestion", question)
    override fun ecritCouleur(oui: Boolean) = note("ecritCouleur", oui)
    override fun faces(avant: Int, cachees: Int) = note("faces", avant, cachees)
    override fun dessine(s: Gl.Sommets, nombre: Int) = note("dessine", s.tableau, nombre)
    override fun rends() = note("rends")
}
