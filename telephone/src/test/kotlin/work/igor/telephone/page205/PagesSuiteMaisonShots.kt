package work.igor.telephone.page205

import androidx.compose.runtime.Composable
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.CardSource
import work.igor.commun.EntityState
import work.igor.commun.FactRow
import work.igor.commun.Card
import work.igor.commun.Favorite
import work.igor.commun.MusicCard
import work.igor.commun.ProxmoxCard
import work.igor.commun.RegEntry
import work.igor.commun.Registry
import work.igor.commun.SecurityCard
import work.igor.commun.TileSpec
import work.igor.commun.View
import work.igor.commun.coeur.Reveil
import work.igor.telephone.Maquette
import work.igor.telephone.Pliant
import work.igor.telephone.Sound
import work.igor.telephone.coeur.ReveilActions
import work.igor.telephone.coeur.ReveilSuivi
import java.time.Instant

/** Son, Musique, Réveil, Sécurité, Machines et la fiche d'une lampe, sur une maison inventée. */
internal object SuiteEssai {
    private val s = Sound::s
    private val machines = listOf("Igor" to 34, "Son" to 12, "Hub" to 22, "IA" to 86, "Cartes" to 30, "Essais" to -1)
    private val registre = Registry(emptyMap(), buildMap {
        put("sensor.node_un_cpu_used", RegEntry(null, null, null, "n1", "Node un")); put("binary_sensor.node_un_status", RegEntry(null, null, null, "n1", "Node un")); put("sensor.node_un_memory_used_percentage", RegEntry(null, null, null, "n1", "Node un"))
        machines.forEachIndexed { i, (n, _) -> val d = "QEMU $n (${101 + i})"; val c = n.lowercase(); listOf("sensor.${c}_cpu_used", "binary_sensor.${c}_status", "sensor.${c}_memory_used_percentage").forEach { put(it, RegEntry(null, null, null, "m$i", d)) } }
    })
    private val etats = (listOf(
        s("alarm_control_panel.a", "disarmed", "{}"), s("switch.camera_privee", "on", "{}"), s("binary_sensor.cle", "on", """{"friendly_name":"Clé"}"""), s("binary_sensor.porte", "off", "{}"),
        s("media_player.player_1", "playing", """{"friendly_name":"Séjour","media_title":"So What","media_artist":"Miles Davis","media_album_name":"Kind of Blue","volume_level":0.38,"media_position":121,"media_duration":545,"shuffle":false,"repeat":"off"}"""),
        s("media_player.player_2", "off", """{"friendly_name":"Télé"}"""),
        s("sensor.node_un_cpu_used", "18", "{}"), s("binary_sensor.node_un_status", "on", "{}"), s("sensor.node_un_memory_used_percentage", "61", "{}"),
        s("light.light_1", "on", """{"brightness":204,"rgb_color":[255,176,92],"hs_color":[31,64],"color_mode":"hs","supported_color_modes":["color_temp","hs"],"friendly_name":"Séjour"}"""),
    ) + machines.flatMap { (n, c) -> val i = n.lowercase(); listOf(s("sensor.${i}_cpu_used", "${maxOf(c, 0)}", "{}"), s("binary_sensor.${i}_status", if (c < 0) "off" else "on", "{}"), s("sensor.${i}_memory_used_percentage", "48", "{}")) } + Sound.all.values)
        .associateBy { it.entityId }
    val board = Maquette.board.copy(views = Maquette.board.views.map { v ->
        when (v.path) {
            else -> v
        }
    }.filter { v -> v.cartes().none { it is SecurityCard || it is ProxmoxCard || it is MusicCard } } + listOf(
        View("securite", "Sécurité", null, listOf(listOf(SecurityCard(null, "alarm_control_panel.a", null, "switch.camera_privee"), Card.Facts("état", listOf(FactRow("clé", "binary_sensor.cle", text = mapOf("on" to "à la maison"), ok = listOf("on")), FactRow("porte", "binary_sensor.porte", text = mapOf("off" to "fermée"), ok = listOf("off"))))))),
        View("musique", "Musique", null, listOf(listOf(MusicCard(null, listOf("media_player.player_1", "media_player.player_2"), listOf(Favorite("FIP", "fip", "music", null), Favorite("Jazz", "jazz", "music", null)))))),
        View("machines", "Machines", null, listOf(listOf(ProxmoxCard("proxmox")))),
    ))
    val env = MaisonEssai.env.copy(states = MaisonEssai.env.states + etats, data = object : CardSource by CardSource.NONE { override fun kept(key: String): Any? = if (key == "registre") registre else null })
    fun avec(vararg e: EntityState) = env.copy(states = env.states + e.associateBy { it.entityId })
    @Composable fun Vue(page: String, env: work.igor.telephone.cards.CardEnv = this.env, sorties: SortiesTelephone = EcranEssai.sorties) = MaquetteEssai.Avec { EcranEssai.Vue(page, env, board = board, sorties = sorties) }

    /** Le son par le site, comme s'il venait de répondre. */
    @Composable fun VueSon() {
        val etat = work.igor.commun.son.EtatSon(45, false, work.igor.commun.son.SortieSon.Enceintes, 22, true, "Casque du salon")
        work.igor.telephone.cards.SonGarde.chemin = work.igor.commun.son.CheminSon.Site; work.igor.telephone.cards.SonGarde.etat = etat
        val source = object : work.igor.commun.son.SourceSon {
            override suspend fun lis() = work.igor.commun.son.LectureSonSite.Etat(etat)
            override suspend fun agis(g: work.igor.commun.son.GesteSon) = lis()
        }
        Vue(PAGE_SON, env.copy(son = source))
    }

    private val reveil = Reveil("r", "Réveil", "switch.r", "time.r", "sensor.p", "sensor.e", (1..7).associateWith { "switch.j$it" }, "button.rep", "button.arr")
    private fun reveils(sonne: Boolean) = ReveilSuivi(listOf(reveil), { id ->
        when {
            id == "time.r" -> s(id, "07:00:00", "{}"); id == "switch.r" -> s(id, "on", "{}"); id == "sensor.p" -> s(id, "2026-12-03T07:00:00+01:00", "{}"); id == "sensor.e" -> s(id, if (sonne) "ringing" else "idle", "{}")
            else -> s(id, if (id.last() in "12345") "on" else "off", "{}")
        }
    }, emptyMap(), null, null, ReveilActions(), { _, _ -> })
    @Composable fun VueReveil(sonne: Boolean = false) = MaquetteEssai.Avec {
        EcranEssai.Vue(PAGE_REVEIL, env, board = board, aPart = listOf(PageSocle(PAGE_REVEIL, "Réveil", Traits205.reveil, androidx.compose.ui.graphics.Color(185, 110, 60), horsOnglets = true) { v -> PageReveil(reveils(sonne), env, v) {} }))
    }
    @Composable fun VueFiche() = MaquetteEssai.Avec { EcranEssai.Vue("commandes", env, board = board, dessus = { FicheLampe(TileSpec("light.light_1", "Séjour", null), env.states["light.light_1"], {}, {}, {}) }) }
}

class PagesSuiteMaisonShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.EXTERIEUR))
    @Test fun sonPlie() = paparazzi.snapshot { SuiteEssai.VueSon() }
    @Test fun musiquePlie() = paparazzi.snapshot { SuiteEssai.Vue("musique") }
    @Test fun reveilPlie() = paparazzi.snapshot { SuiteEssai.VueReveil() }
    @Test fun reveilSonne() = paparazzi.snapshot { SuiteEssai.VueReveil(true) }
    @Test fun securitePlie() = paparazzi.snapshot { SuiteEssai.Vue("securite") }
    @Test fun securiteArmee() = paparazzi.snapshot { SuiteEssai.Vue("securite", SuiteEssai.avec(Sound.s("alarm_control_panel.a", "armed_away")), SortiesTelephone(desarmer = {})) }
    @Test fun machinesPlie() = paparazzi.snapshot { SuiteEssai.Vue("machines") }
    @Test fun lampePlie() = paparazzi.snapshot { SuiteEssai.VueFiche() }
}

class PagesSuiteMaisonDeplieShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.DEPLIE))
    @Test fun sonDeplie() = paparazzi.snapshot { SuiteEssai.VueSon() }
    @Test fun musiqueDeplie() = paparazzi.snapshot { SuiteEssai.Vue("musique") }
    @Test fun reveilDeplie() = paparazzi.snapshot { SuiteEssai.VueReveil() }
    @Test fun securiteDeplie() = paparazzi.snapshot { SuiteEssai.Vue("securite") }
    @Test fun machinesDeplie() = paparazzi.snapshot { SuiteEssai.Vue("machines") }
    @Test fun lampeDeplie() = paparazzi.snapshot { SuiteEssai.VueFiche() }
}

class ReglesPagesTest {
    @Test fun `la reglette du reveil va de cinq a dix heures, de cinq en cinq minutes`() {
        assertEquals("05:00", HeureReglette.heure(0f)); assertEquals("10:00", HeureReglette.heure(1f)); assertEquals("07:00", HeureReglette.heure(HeureReglette.part("07:00")))
        assertEquals(1f, HeureReglette.part("23:15"), 0f); assertEquals("07:35", HeureReglette.heure(.517f))
    }
    @Test fun `le morceau avance tant qu'il joue, jamais plus loin que sa fin`() {
        fun e(etat: String) = Sound.s("media_player.x", etat, """{"media_position":100,"media_duration":130,"media_position_updated_at":"2026-12-02T18:00:00+00:00"}""")
        val t = Instant.parse("2026-12-02T18:00:10Z")
        assertEquals(110.0, Avancee.de(e("playing"), t)!!.position, .01); assertEquals(100.0, Avancee.de(e("paused"), t)!!.position, .01)
        assertEquals(130.0, Avancee.de(e("playing"), t.plusSeconds(900))!!.position, .01)
        assertNull(Avancee.de(Sound.s("media_player.x", "playing"), t))
        assertEquals("2:01", Avancee.temps(121.4)); assertEquals("1:00:05", Avancee.temps(3605.0))
    }
    @Test fun `les teintes de la fiche se reconnaissent, une lampe sans eclat garde la feuille d'avant`() {
        TEINTES_LAMPE.forEachIndexed { i, a -> TEINTES_LAMPE.forEachIndexed { j, b -> assertEquals(i == j, memeTeinte(a, b)) } }
        assertTrue(aSaFiche(Sound.s("light.a", "on", """{"brightness":100,"supported_color_modes":["brightness"]}""")))
        assertFalse(aSaFiche(Sound.s("light.a", "on", """{"supported_color_modes":["onoff"]}"""))); assertFalse(aSaFiche(Sound.s("fan.a", "on"))); assertFalse(aSaFiche(null))
    }
    @Test fun `sans rien pour le son, pas de page Son`() {
        assertFalse(aDuSon(null, Maquette.env)); assertTrue(aDuSon(SuiteEssai.board, Maquette.env))
    }
}
