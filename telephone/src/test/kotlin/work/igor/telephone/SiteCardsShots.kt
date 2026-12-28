package work.igor.telephone

import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import work.igor.commun.AlarmClockCard
import work.igor.commun.BankAccountRef
import work.igor.commun.BankCategory
import work.igor.commun.BankModeCard
import work.igor.commun.BankShow
import work.igor.commun.Card
import work.igor.commun.CameraCard
import work.igor.commun.CardSource
import work.igor.commun.ClockCard
import work.igor.commun.ControlButton
import work.igor.commun.ControlCard
import work.igor.commun.Dot
import work.igor.commun.DnsCard
import work.igor.commun.DockerCard
import work.igor.commun.EnergyCard
import work.igor.commun.EntitiesCard
import work.igor.commun.EntityRow
import work.igor.commun.EntityState
import work.igor.commun.Glance
import work.igor.commun.HaTileCard
import work.igor.commun.HistoryCard
import work.igor.commun.HistorySeries
import work.igor.commun.JournalCard
import work.igor.commun.MarkdownCard
import work.igor.commun.NetCard
import work.igor.commun.NetExtra
import work.igor.commun.NetStatus
import work.igor.commun.NewsCard
import work.igor.commun.NotificationsCard
import work.igor.commun.Phrase
import work.igor.commun.PlanCard
import work.igor.commun.PlanCover
import work.igor.commun.PlanRoom
import work.igor.commun.Point
import work.igor.commun.ProxmoxCard
import work.igor.commun.RegEntry
import work.igor.commun.Registry
import work.igor.commun.Stat
import work.igor.commun.StandbyCard
import work.igor.commun.TalkersCard
import work.igor.commun.WifiCard
import work.igor.commun.WifiScanCard
import work.igor.commun.dnsEntries
import work.igor.telephone.cards.AnyCard
import work.igor.telephone.cards.CardEnv
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.sin

/** What the site would answer (made up), kept as the cards find it: the captures read nothing. */
private object Lectures {
    val now: ZonedDateTime = ZonedDateTime.of(2026, 12, 3, 10, 0, 0, 0, ZoneId.of("Europe/Paris"))
    private val ms = now.toInstant().toEpochMilli()
    private fun j(s: String): JsonElement = Json.parseToJsonElement(s)
    fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)

    private fun curve(i: Int, hours: Int): List<Point> = (0..96).map { k ->
        val at = ms - hours * 3_600_000L + k * hours * 3_600_000L / 96
        val v = 20 + 6 * sin(k / 9.0 + i) + 2 * sin(k / 2.7) + i * 3
        Point(at, v, v.toString())
    }

    private fun picture(): ByteArray {
        val b = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        c.drawRect(0f, 0f, 320f, 180f, Paint().apply { shader = LinearGradient(0f, 0f, 320f, 180f, 0xFF2B3A55.toInt(), 0xFF8A6A3A.toInt(), Shader.TileMode.CLAMP) })
        c.drawRect(40f, 100f, 140f, 180f, Paint().apply { color = 0xFF1C2433.toInt() })
        c.drawCircle(250f, 50f, 22f, Paint().apply { color = 0xFFE8D9A8.toInt() })
        val out = java.io.ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    val registry = Registry(emptyMap(), mapOf(
        "sensor.web_cpu_usage_total" to RegEntry(null, null, null, "c1", "web"),
        "sensor.web_memory_usage_percentage" to RegEntry(null, null, null, "c1", "web"),
        "sensor.web_memory_usage" to RegEntry(null, null, null, "c1", "web"),
        "sensor.web_state" to RegEntry(null, null, null, "c1", "web"),
        "sensor.web_image" to RegEntry(null, null, null, "c1", "web"),
        "button.web_restart_container" to RegEntry(null, null, null, "c1", "web"),
        "button.web_stop_container" to RegEntry(null, null, null, "c1", "web"),
        "sensor.db_cpu_usage_total" to RegEntry(null, null, null, "c2", "db"),
        "sensor.db_state" to RegEntry(null, null, null, "c2", "db"),
        "button.db_start_container" to RegEntry(null, null, null, "c2", "db"),
        "sensor.local_containers_running" to RegEntry(null, null, null, "e", "local"),
        "sensor.local_containers_stopped" to RegEntry(null, null, null, "e", "local"),
        "button.local_prune_unused_images" to RegEntry(null, null, null, "e", "local"),
        "sensor.node_pve_cpu_used" to RegEntry(null, null, null, "n", "Node pve"),
        "binary_sensor.node_pve_status" to RegEntry(null, null, null, "n", "Node pve"),
        "sensor.node_pve_memory_used_percentage" to RegEntry(null, null, null, "n", "Node pve"),
        "sensor.vm_cpu_used" to RegEntry(null, null, null, "v", "QEMU Web (101)"),
        "binary_sensor.vm_status" to RegEntry(null, null, null, "v", "QEMU Web (101)"),
        "sensor.vm_memory_used" to RegEntry(null, null, null, "v", "QEMU Web (101)"),
        "sensor.vm_memory_free" to RegEntry(null, null, null, "v", "QEMU Web (101)"),
        "sensor.local_lvm_disk_used_percentage" to RegEntry(null, null, null, "s", "Storage pve/local-lvm"),
        "switch.reveil_enabled" to RegEntry(null, null, null, "a", "Réveil"),
        "sensor.reveil_next_alarm" to RegEntry(null, null, null, "a", "Réveil"),
        "sensor.reveil_state" to RegEntry(null, null, null, "a", "Réveil"),
        "time.reveil_alarm_time" to RegEntry(null, null, null, "a", "Réveil"),
        "switch.reveil_monday" to RegEntry(null, null, null, "a", "Réveil"),
        "switch.reveil_tuesday" to RegEntry(null, null, null, "a", "Réveil"),
        "switch.reveil_thursday" to RegEntry(null, null, null, "a", "Réveil"),
    ))

    val states = listOf(
        s("sensor.web_cpu_usage_total", "3.2", """{"unit_of_measurement":"%"}"""), s("sensor.web_memory_usage_percentage", "41", """{"unit_of_measurement":"%"}"""),
        s("sensor.web_memory_usage", "121", """{"unit_of_measurement":"MiB"}"""), s("sensor.web_state", "running"), s("sensor.web_image", "nginx:latest"),
        s("button.web_restart_container", "unknown"), s("button.web_stop_container", "unknown"),
        s("sensor.db_cpu_usage_total", "0", """{"unit_of_measurement":"%"}"""), s("sensor.db_state", "exited"), s("button.db_start_container", "unknown"),
        s("sensor.local_containers_running", "1"), s("sensor.local_containers_stopped", "1"), s("button.local_prune_unused_images", "unknown"),
        s("sensor.node_pve_cpu_used", "12.5", """{"unit_of_measurement":"%"}"""), s("binary_sensor.node_pve_status", "on"),
        s("sensor.node_pve_memory_used_percentage", "83", """{"unit_of_measurement":"%"}"""),
        s("sensor.vm_cpu_used", "4", """{"unit_of_measurement":"%"}"""), s("binary_sensor.vm_status", "on"),
        s("sensor.vm_memory_used", "1.5", """{"unit_of_measurement":"GiB"}"""), s("sensor.vm_memory_free", "2.5", """{"unit_of_measurement":"GiB"}"""),
        s("sensor.local_lvm_disk_used_percentage", "64", """{"unit_of_measurement":"%"}"""),
        s("switch.reveil_enabled", "on"), s("sensor.reveil_next_alarm", "2026-12-04T06:45:00+01:00"), s("sensor.reveil_state", "idle"),
        s("time.reveil_alarm_time", "06:45:00"), s("switch.reveil_monday", "on"), s("switch.reveil_tuesday", "on"), s("switch.reveil_thursday", "on"),
        s("sensor.opn_interface_wan_inbytes_kilobytes_per_second", "5000"), s("sensor.opn_interface_wan_outbytes_kilobytes_per_second", "1000"),
        s("sensor.opn_interface_lan_inbytes_kilobytes_per_second", "2000"), s("sensor.opn_interface_lan_outbytes_kilobytes_per_second", "500"),
        s("sensor.opn_interface_iot_inbytes_kilobytes_per_second", "10"), s("sensor.opn_interface_iot_outbytes_kilobytes_per_second", "4"),
        s("sensor.opn_gateway_wan_dhcp_status", "online"), s("script.relancer_tunnel", "off", """{"friendly_name":"Relancer le tunnel","last_triggered":"2026-12-02T08:12:00+00:00"}"""), s("sensor.leases", "34", """{"unit_of_measurement":"baux"}"""),
        s("sensor.salon_temperature", "21.4", """{"unit_of_measurement":"°C","friendly_name":"Salon"}"""),
        s("sensor.dehors", "6.2", """{"unit_of_measurement":"°C","friendly_name":"Dehors"}"""),
        s("sensor.puissance", "452", """{"unit_of_measurement":"W"}"""),
        s("light.salon", "on", """{"friendly_name":"Salon"}"""), s("light.cuisine", "off", """{"friendly_name":"Cuisine"}"""), s("light.chambre", "off"),
        s("cover.volet", "open", """{"friendly_name":"Volet"}"""), s("binary_sensor.porte", "off"),
        s("input_boolean.invites", "on", """{"friendly_name":"Invités"}"""),
        s("select.periode", "Mois", """{"friendly_name":"Période","options":["Semaine","Mois","Année"]}"""),
        s("text.recherche", "boulangerie", """{"friendly_name":"Recherche"}"""),
        s("sensor.courses", "312", """{"budget":400,"previous_month":280}"""), s("sensor.resto", "96"), s("sensor.transport", "58", """{"budget":50}"""),
        s("number.budget_courses", "400"), s("number.budget_resto", "0"),
        s("sensor.operations", "3", """{"total":3,"filter":"Courses","period":"ce mois","sum_out":-80.5,"sum_in":0,"recent_transactions":[
            {"date":"2026-12-02","merchant":"Boulangerie","amount":-4.2,"category_name":"Courses"},
            {"date":"2026-12-02","label":"Virement","amount":1200,"pending":true},{"date":"2026-12-01","merchant":"Marché","amount":-23.9,"category_name":"Courses"}]}"""),
        s("sensor.choisie", "Boulangerie", """{"amount":-4.2,"category_name":"Courses","account":"Courant","date":"2026-12-02","pending":false,"position":1,"total":3,"label":"CB BOULANG 02/12","detail":{"booking_date":"2026-12-03"}}"""),
        s("sensor.solde", "2431.12"),
        s("sensor.mouvements", "1", """{"month_spent":466,"month_received":2100,"by_category":{"Courses":312,"Restaurants":96,"Transport":58}}"""),
    ).associateBy { it.entityId }

    private val kept: Map<String, Any> = mapOf(
        "registre" to registry,
        "img:camera.entree" to picture(),
        "wifi" to j("""{"aps":[{"name":"salon","radios":[{"ssid":"Maison","band":"5 GHz","channel":36,"clients":[
            {"mac":"AA:BB:CC:DD:EE:01","name":"tablette","ip":"10.0.0.5","signal":-50,"rx":433.3,"tx":200,"connected":7200},
            {"mac":"AA:BB:CC:DD:EE:02","name":"pc","ip":"10.0.0.7","signal":-70,"rx":120,"tx":86,"connected":120}]},
            {"ssid":"Objets","band":"2,4 GHz","channel":6,"clients":[{"mac":"AA:BB:CC:DD:EE:03","name":"prise","ip":"10.0.1.3","signal":-80,"connected":86400}]}]}]}"""),
        "netmap" to j("""{"nodes":[{"id":"10.0.0.2","kind":"device","name":"nas","ip":"10.0.0.2","vlan":"LAN"},{"id":"10.0.1.3","kind":"device","name":"","ip":"10.0.1.3","vlan":"IOT"},
            {"id":"10.0.0.5","kind":"device","name":"tablette","ip":"10.0.0.5","vlan":"LAN"},{"id":"net:x","kind":"remote","name":"x"}],
            "edges":[{"a":"10.0.0.2","b":"net:x","bytes":3000000},{"a":"10.0.1.3","b":"10.0.0.2","bytes":1000000},{"a":"10.0.0.5","b":"net:x","bytes":2200000}],"vlans":[{"name":"LAN","gateway":"10.0.0.1"}]}"""),
        "scan" to j("""{"aps":[{"name":"salon","networks":[{"ssid":"Voisin","bssid":"AA:00:00:00:00:01","channel":6,"band":"2,4 GHz","signal":-60,"security":"WPA2"},
            {"ssid":"","bssid":"AA:00:00:00:00:02","channel":11,"band":"2,4 GHz","signal":-85,"security":"ouvert"},
            {"ssid":"Loin","bssid":"AA:00:00:00:00:03","channel":149,"band":"5 GHz","signal":-78,"security":"WPA3"}]}]}"""),
        "dns-lines" to dnsEntries(j("""{"entries":[{"time":"2026-12-03T09:59:50+01:00","client":"10.0.0.5","name":"","domain":"exemple.org","type":"A","status":"ok","ms":12.4},
            {"time":"2026-12-03T09:59:40+01:00","client":"10.0.0.6","name":"tv","domain":"pub.tv.example","type":"A","status":"blocked","why":"liste","rule":"||pub^","ms":0.2},
            {"time":"2026-12-03T09:59:31+01:00","client":"10.0.0.6","name":"tv","domain":"api.tv.example","type":"AAAA","status":"ok","cached":true}]}""")).entries,
        "journal:30" to j("""{"entries":[
            {"at":"2026-12-03T08:30:00Z","user":"moi","words":"allume le salon","answer":"C'est fait.","done":["light.salon"],"trace":[{"step":"local","where":"local","ms":900}]},
            {"at":"2026-12-03T08:45:00Z","user":"moi","words":"quel temps fera-t-il demain ?","answer":"Couvert, 7 degrés.","done":[],"trace":[{"step":"llm","where":"online","ms":2100}]}]}"""),
        "news:https://exemple.org/flux:15" to j("""{"source":"Exemple Info","items":[
            {"title":"Le marché de Noël ouvre ce week-end","at":"2026-12-03T08:12:00+01:00","link":"https://exemple.org/a"},
            {"title":"Météo : un hiver doux annoncé","at":"2026-12-02T17:40:00+01:00","link":"https://exemple.org/b"}]}"""),
        "notif:30" to j("""{"entries":[{"at":"2026-12-03T08:50:00+01:00","service":"notify.mobile_app_x","target":"mobile_app_x","title":"Machine à laver","message":"Le cycle est **terminé**."},
            {"at":"2026-12-02T22:10:00+01:00","service":"notify.persistent_notification","target":"","title":"Porte","message":"La porte est restée ouverte 5 min."}]}"""),
    )

    val source = object : CardSource {
        override suspend fun read(service: String, data: JsonObject): JsonElement? = null
        override suspend fun history(entities: List<String>, hours: Int): Map<String, List<Point>>? = null
        override suspend fun statistics(entities: List<String>, period: String, hours: Int): Map<String, List<Stat>>? = null
        override suspend fun image(entity: String): ByteArray? = null
        override suspend fun registry(): Registry? = null
        override fun kept(key: String): Any? = kept[key] ?: when {
            key.startsWith("mini:") -> curve(0, 24)
            key.startsWith("h:") -> key.split(':')[1].split(',').mapIndexed { i, id -> id to curve(i, key.split(':')[2].toInt()) }.toMap()
            key.startsWith("s:") -> (0..now.hour).map { h ->
                val at = now.toLocalDate().atStartOfDay(now.zone).plusHours(h.toLong()).toInstant().toEpochMilli()
                val v = 200.0 + 300 * sin(h / 3.0).let { it * it } + if (h in 7..9) 900 else 0
                Stat(at, v, v * 0.8, v * 1.3, null)
            }
            else -> null
        }
    }

    val env = CardEnv(states, data = source, now = { now })
}

/** A Pixel Fold, folded, tall enough for a few cards. */
private val LONG = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2600, xdpi = 420, ydpi = 420, density = Density.create(420))

class SiteCardsShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(LONG))

    private fun shot(vararg cards: Card) = paparazzi.snapshot { Cards(cards.toList()) }

    @Composable private fun Cards(cards: List<Card>) {
        CompositionLocalProvider(LocalIcons provides Maquette.icons) {
            Column(Modifier.fillMaxSize().background(IgorColors.fond).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                cards.forEach { AnyCard(it, Lectures.env, 360.dp) }
            }
        }
    }

    @Test fun reseau() = shot(
        WifiCard(null, emptyMap(), null, null, 15),
        TalkersCard(null, 8, null, false, mapOf("10.0.1.3" to "caméra")),
        NetCard(null, "sensor.opn_interface_wan_inbytes_kilobytes_per_second", "sensor.opn_interface_wan_outbytes_kilobytes_per_second", 0.008, "Mb/s", 6,
            NetStatus("sensor.opn_gateway_wan_dhcp_status", "passerelle", listOf("online")), listOf(NetExtra("sensor.leases", "dhcp")), true, true, listOf("loopback", "wan")),
    )
    @Test fun dnsEtDocker() = shot(
        DnsCard(null, 60, null, emptyList(), mapOf("10.0.0.5" to "pc"), false),
        DockerCard("docker", emptyList(), true, false),
    )
    @Test fun proxmoxEtVoisins() = shot(ProxmoxCard(null), WifiScanCard(null))
    @Test fun mur() = shot(
        CameraCard("camera.entree", "Entrée", 10), ClockCard, AlarmClockCard("a", "Réveil"),
        ControlCard("cover.volet", "Volet", null, listOf(ControlButton(null, "cover.open_cover", emptyList(), null), ControlButton(null, "cover.close_cover", emptyList(), null))),
    )
    @Test fun lectures() = shot(JournalCard(null, 30), NewsCard(null, "https://exemple.org/flux", 15), NotificationsCard(null, 30))
    @Test fun veilleEtPlan() = shot(
        StandbyCard(listOf(Glance("sensor.dehors", "dehors", null, null), Glance("sensor.salon_temperature", "salon", null, null), Glance("sensor.puissance", "maison", null, null)),
            listOf(Dot("light.salon", "salon"), Dot("light.cuisine", "cuisine")), emptyList(), listOf(Phrase("sensor.dehors", "Il fait {} dehors.")), null),
        PlanCard(listOf(
            PlanRoom("Salon", "light.salon", listOf(0.0 to 0.0, 5.0 to 0.0, 5.0 to 4.0, 0.0 to 4.0), null, null),
            PlanRoom("Cuisine", "light.cuisine", listOf(5.0 to 0.0, 8.0 to 0.0, 8.0 to 4.0, 5.0 to 4.0), null, null),
            PlanRoom("Chambre", "light.chambre", listOf(0.0 to 4.0, 8.0 to 4.0, 8.0 to 7.0, 0.0 to 7.0), null, null),
        ), PlanCover("cover.volet", 1.0 to 0.0, 3.0 to 0.0), 1.2),
    )
    @Test fun banqueModes() = shot(
        BankModeCard(BankShow.Categories, null, categories = listOf(BankCategory("Courses", "sensor.courses", null, null, null),
            BankCategory("Restaurants", "sensor.resto", null, null, null), BankCategory("Transport", "sensor.transport", null, null, null))),
        BankModeCard(BankShow.Budgets, null, categories = listOf(BankCategory("Courses", "sensor.courses", null, null, "number.budget_courses"),
            BankCategory("Restaurants", "sensor.resto", null, null, "number.budget_resto"))),
        BankModeCard(BankShow.Operations, null, entity = "sensor.operations", limit = 10),
    )
    @Test fun banqueDetail() = shot(
        BankModeCard(BankShow.Selected, null, entity = "sensor.choisie"),
        BankModeCard(BankShow.Accounts, null, accounts = listOf(BankAccountRef("Courant", "sensor.solde", "sensor.mouvements"))),
    )
    @Test fun homeAssistant() = shot(
        EntitiesCard("Salon", listOf(EntityRow("light.salon", null, null), EntityRow("input_boolean.invites", null, null), EntityRow("select.periode", null, null),
            EntityRow("text.recherche", null, null), EntityRow("sensor.salon_temperature", null, null))),
        HaTileCard("select.periode", null, null, true),
        MarkdownCard("Note", "## Cette semaine\nLes **poubelles** sortent mardi.\n- recyclage\n- verre\nVoir [le calendrier](https://exemple.org/c)."),
        Card.Mini("sensor.salon_temperature", null, null),
        EnergyCard("sensor.puissance", "énergie"),
        HistoryCard("températures", listOf(HistorySeries("sensor.salon_temperature", "salon", null), HistorySeries("sensor.dehors", "dehors", null)), 24),
    )
}
