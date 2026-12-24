package work.igor.telephone.page205

import work.igor.telephone.maquette.bordABord
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import work.igor.commun.DnsCard
import work.igor.commun.Level
import work.igor.commun.NetMapCard
import work.igor.commun.TileSpec
import work.igor.commun.View
import work.igor.commun.WifiCard
import work.igor.commun.WorldMapCard
import work.igor.commun.alertsOf
import work.igor.commun.maquette.MachineVue
import work.igor.commun.maquette.MaquetteMachines
import work.igor.commun.proxmoxLook
import work.igor.commun.wifiLook
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.cards.rememberRead
import work.igor.telephone.cards.rememberRegistry
import work.igor.telephone.maquette.LocalDessinMaquette
import work.igor.telephone.maquette.MaquetteGl
import work.igor.telephone.maquette.MaquettePrete
import work.igor.telephone.maquette.MaquetteVue

/*
 * Les machines (croquis 205) : leur maquette (la hauteur dit la charge, le filet passe à l'ambre quand l'une travaille trop), le
 * serveur, le réseau, ce qui est à voir, et les chemins vers le réseau, le DNS et le monde. Rien d'inventé : une machine que la maison
 * ne mesure pas n'y est pas, « Bloqués » n'apparaît pas (la maison ne donne pas ce nombre ici). Les cartes d'avant (Proxmox, Docker,
 * courbes) restent dessous, en entier.
 */
/** Proxmox rend les noms en minuscules : une majuscule, et « ia » en sigle. */
private fun nomDe(n: String) = if (n == "ia") "IA" else n.replaceFirstChar { it.uppercase() }
private val FORTE = setOf(Level.Warn, Level.Bad)

@Composable
internal fun PageMachines(vue: View, env: CardEnv, visible: Boolean) {
    val cartes = remember(vue) { vue.cartes() }
    val look = proxmoxLook(rememberRegistry(env), env.states, env.now().toInstant().toEpochMilli())
    val machines = look.rows.filter { it.known }.map { r -> MachineVue(nomDe(r.name), r.cpu.share / 100f, r.up, r.up && r.cpu.level in FORTE, r.node, if (r.up) r.cpu.text else "arrêtée") }
    val chemins = LocalChemins.current
    val prete = maquetteMachines(machines, visible)
    PageObjet(if (prete == null) null else ({ TrouMachines(prete, machines, visible) })) {
        val tuiles = buildList<@Composable (Modifier) -> Unit> {
            look.rows.firstOrNull { it.node && it.known }?.let { n -> add { m -> Tuile(Traits205.serveur, "Serveur", if (n.up) "${n.cpu.text} · mém. ${n.ram.text}" else "arrêté", m, couleur = if (n.up) Tons.vert else Tons.rouge, muette = true) { n.entity?.let { env.onLong(TileSpec(it, n.name, null)) } } } }
            val wifi = remember(chemins.board) { chemins.board?.views.orEmpty().flatMap { it.cartes() }.filterIsInstance<WifiCard>().firstOrNull() }
            if (wifi != null) add { m ->
                val lu = rememberRead("wifi", 60_000, env) { it.read("nives.wifi_clients") }.value
                val l = lu?.let { wifiLook(wifi, it) }?.takeIf { it.empty == null }
                Tuile(Traits205.boussole, "Réseau", l?.let { "${it.total} appareils" } ?: "ouvrir", m, couleur = Tons.bleu) { chemins.vue(vue.path) { it is WifiCard }?.invoke() }
            }
        }
        if (tuiles.isNotEmpty()) Grille(tuiles.size.coerceIn(2, 3), tuiles)
        val charge = look.rows.filter { it.up && it.cpu.level in FORTE }
        val alertes = alertsOf(env.states, env.watched)
        if (charge.isNotEmpty() || alertes.isNotEmpty()) Carte("À voir") {
            var i = 0
            charge.forEach { r -> Ligne(Traits205.alerte, "${nomDe(r.name)} travaille beaucoup", "mémoire ${r.ram.text}", r.cpu.text, Tons.ambre, i++ == 0) }
            alertes.forEach { t -> Ligne(Traits205.alerte, t, couleur = Tons.ambre, premiere = i++ == 0) }
        }
        val ailleurs = listOfNotNull(
            chemins.vue(vue.path) { it is NetMapCard || it is WifiCard }?.let { "Réseau" to it }, chemins.vue(vue.path) { it is DnsCard }?.let { "DNS" to it }, chemins.vue(vue.path) { it is WorldMapCard }?.let { "Monde" to it },
        )
        if (ailleurs.isNotEmpty()) Carte { Segments(listOf("Machines") + ailleurs.map { it.first }, 0) { n -> if (n > 0) ailleurs[n - 1].second() } }
        AutresCartes(vue, emptyList(), env)
    }
}

/** La maquette des machines, refaite hors de l'écran quand l'une change vraiment ; l'ancienne reste jusque-là. */
@Composable
private fun maquetteMachines(machines: List<MachineVue>, visible: Boolean): MachinesPretes? {
    val cle = machines.map { it.copy(charge = MaquetteMachines.arrondie(it.charge), dit = "") }
    if (LocalDessinMaquette.current != null) return remember(cle) { MaquetteMachines.de(cle)?.let(::MachinesPretes) }
    if (LocalInspectionMode.current || MaquetteGl.indisponible) return null
    var prete by remember { mutableStateOf<MachinesPretes?>(null) }
    LaunchedEffect(cle, visible) { if (visible && (prete == null || prete!!.m.places.map { it.first } != cle.take(prete!!.m.places.size) || cle.isEmpty())) prete = withContext(Dispatchers.Default) { MaquetteMachines.de(cle)?.let(::MachinesPretes) } }
    return prete
}
private class MachinesPretes(val m: MaquetteMachines) { val maquette = MaquettePrete(m.plan, MaquetteMachines.PORTEE) }

@Composable
private fun TrouMachines(p: MachinesPretes, machines: List<MachineVue>, visible: Boolean) = key(p) {
    val dits = machines.associateBy { it.nom }
    MaquetteVue(
        p.maquette, MaquetteMachines.REPOS, MaquetteMachines.LAMPES, MaquetteMachines.JOUR, 0f, visible, Modifier.bordABord(28.u).height(hauteurDuTrou(640)),
        vif = MaquetteMachines.VIF, vif2 = MaquetteMachines.VIF2,
    ) { projection ->
        p.m.places.forEach { (m, place) ->
            val vraie = dits[m.nom] ?: m
            val c = if (!m.marche) Tons.gris else if (m.alerte) Tons.ambre else Tons.vert
            Column(
                Modifier.align(Alignment.TopStart).offset { projection.ecran(place.x, place.y, place.z)?.let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } ?: IntOffset(-10_000, 0) }
                    .layout { me, k -> val x = me.measure(k); layout(0, 0) { x.place(-x.width / 2, -x.height) } }
                    .drawBehind { val k = size.height / 64f; drawCircle(Brush.radialGradient(listOf(c.copy(alpha = .7f), Color.Transparent), center = Offset(size.width / 2, size.height + 9 * k), radius = 14 * k), 14 * k, Offset(size.width / 2, size.height + 9 * k)); drawCircle(c, 4 * k, Offset(size.width / 2, size.height + 9 * k)) }
                    .flottant(20.u, listOf(Color(0xE0464646), Color(0xE81E1E1E)), .1f).padding(horizontal = 14.u, vertical = 7.u),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(m.nom, style = mots(19, Tons.clair), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 130.u))
                Text(vraie.dit, style = chiffres(22, c), maxLines = 1)
            }
        }
    }
}
