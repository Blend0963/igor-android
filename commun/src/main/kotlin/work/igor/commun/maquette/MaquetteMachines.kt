package work.igor.commun.maquette

import kotlin.math.roundToInt

/*
 * Les machines de la maison en maquette (croquis 205) : le même moteur, sans murs. Un grand socle porte les machines virtuelles, deux
 * petits portent les hôtes ; chaque bloc est d'autant plus haut que sa machine travaille, et son filet passe à l'ambre quand elle
 * travaille trop. Seulement les machines que la maison mesure : un socle vide n'est pas posé.
 */

/** Une machine : [charge] de 0 à 1 ; [marche] : elle tourne ; [alerte] : elle travaille trop ; [hote] : un vrai boîtier. */
data class MachineVue(val nom: String, val charge: Float, val marche: Boolean, val alerte: Boolean, val hote: Boolean, val dit: String)

class MaquetteMachines private constructor(val plan: PlanMaison, val places: List<Pair<MachineVue, Place3>>) {
    companion object {
        val CADRE = Rectangle(198f, 172f, 1047f, 1570f)
        val REPOS = Angle(-.3f, .98f, 1.02f)
        const val PORTEE = 170f
        const val JOUR = .22f
        val VIF = floatArrayOf(.45f, .85f, .6f)
        val VIF2 = floatArrayOf(.95f, .7f, .3f)
        val LAMPES = listOf(
            LampeMaquette("a", 330f, 760f, 250f, true, .9f, Triple(255, 176, 92)), LampeMaquette("b", 800f, 300f, 300f, true, .8f, Triple(110, 220, 160)),
            LampeMaquette("c", 600f, 1180f, 250f, true, .8f, Triple(110, 220, 160)),
        )
        private val GRAND = listOf(330f to 380f, 560f to 380f, 790f to 380f, 330f to 640f, 560f to 640f, 790f to 640f)
        private val PETITS = listOf(420f to 1150f, 760f to 1150f)
        /** Au plus : six machines sur le grand socle, deux sur les petits. */
        const val MAX = 8

        /** La charge arrondie : la maquette n'est refaite que quand une machine change vraiment. */
        fun arrondie(charge: Float): Float = (charge.coerceIn(0f, 1f) * 10).roundToInt() / 10f

        /** null : aucune machine à montrer. */
        fun de(machines: List<MachineVue>): MaquetteMachines? {
            if (machines.isEmpty()) return null
            val hotes = machines.filter { it.hote }; val autres = machines.filter { !it.hote }
            val petits = (hotes + autres.drop(GRAND.size)).take(PETITS.size)
            val poses = autres.take(GRAND.size).zip(GRAND) + petits.zip(PETITS)
            val boites = mutableListOf<Boite>()
            if (autres.isNotEmpty()) boites += Boite(222f, 250f, 1022f, 780f, 0f, 40f, 1.2f)
            petits.forEachIndexed { i, _ -> boites += if (i == 0) Boite(260f, 1010f, 590f, 1300f, 0f, 40f, 1.2f) else Boite(650f, 1010f, 950f, 1300f, 0f, 40f, 1.2f) }
            // Les câbles : du grand socle aux petits, et entre les petits.
            if (autres.isNotEmpty() && petits.isNotEmpty()) boites += Boite(600f, 780f, 612f, 1100f, 0f, 5f, .9f, Geometrie.VIF)
            if (petits.size > 1) boites += Boite(560f, 1140f, 680f, 1152f, 0f, 5f, .9f, Geometrie.VIF)
            val places = poses.map { (m, p) ->
                val (x, y) = p; val c = if (m.marche) arrondie(m.charge) else 0f; val haut = 40 + 60 + c * 210
                boites += Boite(x - 82, y - 92, x + 82, y + 92, 40f, haut, if (m.marche) 1.15f else .7f)
                if (m.marche) {
                    val g = if (m.alerte) Geometrie.VIF2 else Geometrie.VIF; val b = haut - 16; val h = haut - 8
                    boites += Boite(x - 85, y - 95, x + 85, y - 92, b, h, 1f, g); boites += Boite(x - 85, y + 92, x + 85, y + 95, b, h, 1f, g)
                    boites += Boite(x - 85, y - 92, x - 82, y + 92, b, h, 1f, g); boites += Boite(x + 82, y - 92, x + 85, y + 92, b, h, 1f, g)
                }
                m to Place3(x, y, haut + 12)
            }
            return MaquetteMachines(PlanMaison(CADRE, 100f, emptyList(), meubles = boites), places)
        }
    }
}
