package work.igor.voiture.ecrans.route

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import work.igor.commun.guidage.Pictos
import work.igor.fleches.DistanceTenue
import work.igor.voiture.ecrans.RouteVue
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.Milieu
import work.igor.voiture.guidage.PanneauJonction
import work.igor.voiture.guidage.PlanVirage
import work.igor.voiture.guidage.PlansVirage

/*
 * Quel virage la page Route dessine, d'après ce que le téléphone a dit : la jonction de la trame ; à défaut, un péage ou
 * l'arrivée, que le pictogramme de la manœuvre annonce déjà (rien n'est ajouté à ce que le téléphone envoie, un téléphone et un
 * autoradio de versions différentes s'entendent donc). Une manœuvre trop peu décrite ne se dessine pas : la flèche suffit.
 */

/** Le virage à l'écran : son dessin, préparé une fois, et comment lire la distance qui l'en sépare. */
class VirageVu internal constructor(val cle: String, val modele: String, val dessin: DessinVirage, val panneaux: List<PanneauJonction>, private val manoeuvre: String?, private val ecart: Double, private val secours: Double) {
    /** Les mètres avant le virage : ceux du décompte de la colonne tant qu'elle montre la même manœuvre, sinon ceux du pilote. */
    internal fun metres(tenue: DistanceTenue): Double {
        val m = if (manoeuvre != null && tenue.cle == manoeuvre) tenue.metresEtApres() + ecart else Double.NaN
        return if (m.isNaN()) secours else m
    }
}

/** Ce que [SuiviVirage] retient d'un virage. */
internal data class SujetVirage(val modele: String, val sujet: Any, val metres: Double, val plan: () -> PlanVirage?)

object VirageRoute {
    /** À quelle distance le péage et l'arrivée se dessinent (m) : celles du croquis 206. */
    const val PEAGE_M = 700
    const val ARRIVEE_M = 300

    internal fun sujet(r: RouteVue): SujetVirage? {
        val t = r.guidage.trame
        val m = r.milieu.milieu
        if (m is Milieu.Jonction) {
            val j = m.affichee.jonction
            // La même jonction d'une trame à l'autre : seule la distance a changé.
            return SujetVirage(j.modele, j.copy(m = 0, suivant = null), m.affichee.m) { PlansVirage.de(j, t?.virage) }
        }
        val v = r.guidage.virage
        if (!r.croquis || m != Milieu.TrajetEnCours || r.guidage.etat != EtatColonne.Guide || v == null || v.approx || v.continuez) return null
        val d = v.metres ?: return null
        return when {
            Pictos.normalise(v.picto) == Pictos.PEAGE && d <= PEAGE_M -> SujetVirage("peage", cleManoeuvre(v), d.toDouble()) { PlansVirage.peage() }
            Pictos.estArrivee(v.picto) && d <= ARRIVEE_M -> SujetVirage("arrivee", cleManoeuvre(v), d.toDouble()) { PlansVirage.arrivee() }
            else -> null
        }
    }
}

/** D'une seconde à l'autre, le même virage garde son dessin ; deux virages pareils de suite sont deux virages. */
class SuiviVirage {
    private var sujet: Any? = null
    private var metres = Double.MAX_VALUE
    private var rang = 0
    private var dessin: DessinVirage? = null

    fun vu(r: RouteVue): VirageVu? {
        val s = VirageRoute.sujet(r) ?: run { sujet = null; dessin = null; return null }
        // Le même sujet, mais bien plus loin que tout à l'heure : le suivant.
        if (s.sujet != sujet || s.metres > metres + NOUVEAU_M) { rang++; dessin = s.plan()?.let(::DessinVirage) }
        sujet = s.sujet; metres = s.metres
        val d = dessin ?: return null
        val v = r.guidage.virage
        val m = r.milieu.milieu as? Milieu.Jonction
        val t = r.guidage.trame
        // L'écart entre la jonction et la manœuvre, dit par une même trame : connu seulement si elle porte encore les deux.
        val ecart = if (m == null) 0.0 else t?.jonction?.let { j -> t.virage?.let { (j.m - it.m).toDouble() } }
        return VirageVu("$rang", s.modele, d, m?.vue?.panneaux.orEmpty(), if (ecart == null) null else v?.let(::cleManoeuvre), ecart ?: 0.0, s.metres)
    }

    private companion object { const val NOUVEAU_M = 150.0 }
}

/** Les couleurs du tracé, du violet au turquoise en 2 s au passage de la dernière étape, comme la tuile. */
@Composable
internal fun tracesEnFondu(versEtape: Boolean): TeintesTrace {
    val t = if (versEtape) TracesVirage.etape else TracesVirage.arrivee
    val vif = animateColorAsState(t.vif, tween(2000), label = "tracé").value
    val fonce = animateColorAsState(t.fonce, tween(2000), label = "bord du tracé").value
    return TeintesTrace(vif, fonce, vif)
}
