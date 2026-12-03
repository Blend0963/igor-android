package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SystemLooksTest {
    private fun j(s: String): JsonElement = Json.parseToJsonElement(s)
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    private val paris = ZoneId.of("Europe/Paris")
    private val now = ZonedDateTime.of(2026, 12, 3, 10, 0, 0, 0, paris)

    @Test fun `bytes as Igor writes them`() {
        assertEquals("0 o", human(0.0))
        assertEquals("950 o", human(950.0))
        assertEquals("1,2 ko", human(1200.0))
        assertEquals("34 Mo", human(34_000_000.0))
    }

    @Test fun `who is on which wifi, names from the card first`() {
        val card = WifiCard(null, mapOf("AA:BB:CC:DD:EE:01" to "tablette"), null, null, 15)
        val r = j("""{"aps":[{"name":"salon","radios":[{"ssid":"Maison","band":"5 GHz","channel":36,"clients":[
            {"mac":"AA:BB:CC:DD:EE:01","name":"","ip":"10.0.0.5","signal":-50,"rx":433.3,"tx":200,"connected":7200},
            {"mac":"AA:BB:CC:DD:EE:02","name":"pc","ip":"","signal":-80,"rx":null,"tx":null,"connected":120}]},
            {"ssid":"Objets","band":"2,4 GHz","channel":6,"clients":[]}]},{"name":"bureau","error":"timeout"}]}""")
        val look = wifiLook(card, r)
        assertEquals(2, look.total)
        val lines = look.lines
        assertEquals(WifiLine.Ap("salon"), lines[0])
        assertEquals(WifiLine.Network("Maison", "5 GHz · canal 36 · 2 appareils"), lines[1])
        assertEquals(WifiLine.Device("tablette", "10.0.0.5", 4, "↓433 ↑200 Mb/s", "2 h"), lines[2])
        assertEquals(WifiLine.Device("pc", "", 1, "", "2 min"), lines[3])
        assertEquals(WifiLine.Note("Personne."), lines[5])
        assertEquals(WifiLine.Note("Injoignable : timeout"), lines.last())
        assertEquals("Indisponible : pas de borne", wifiLook(card, j("""{"aps":[],"error":"pas de borne"}""")).empty)
        assertEquals(0, wifiLook(card, j("null")).total)
    }

    @Test fun `the networks around, channels in use by band, the strongest first`() {
        val r = j("""{"aps":[{"name":"a","networks":[{"ssid":"Voisin","bssid":"AA:00:00:00:00:01","channel":6,"band":"2,4 GHz","signal":-60,"security":"WPA2"},
            {"ssid":"","bssid":"AA:00:00:00:00:02","channel":6,"band":"2,4 GHz","signal":-85,"security":"ouvert"},
            {"ssid":"Loin","bssid":"AA:00:00:00:00:03","channel":149,"band":"5 GHz","signal":null,"security":"WPA3"}]},{"name":"b","networks":[],"error":"refusé"}]}""")
        val look = scanLook(r)
        assertEquals(3, look.count)
        assertEquals(listOf("b : refusé"), look.errors)
        assertEquals(13, look.bands[0].channels.size)
        assertEquals(2, look.bands[0].channels.first { it.first == 6 }.second)
        assertEquals(listOf(149 to 1), look.bands[1].channels)
        assertEquals(ScanRow("‹ caché ›", "AA:00:00:00:00:02", "2,4 GHz · canal 6", 1, "ouvert", true), look.rows[1])
    }

    @Test fun `the busiest devices through the router, and by network`() {
        val r = j("""{"nodes":[{"id":"10.0.0.2","kind":"device","name":"nas","ip":"10.0.0.2","vlan":"LAN"},{"id":"10.0.1.3","kind":"device","name":"","ip":"10.0.1.3","vlan":"IOT"},
            {"id":"net:Orange","kind":"remote","name":"Orange"},{"id":"router","kind":"router"}],
            "edges":[{"a":"10.0.0.2","b":"net:Orange","bytes":3000000},{"a":"10.0.1.3","b":"10.0.0.2","bytes":1000000}],"vlans":[{"name":"LAN","gateway":"10.0.0.1"}]}""")
        val rows = talkersLook(TalkersCard(null, 8, null, false, mapOf("10.0.1.3" to "caméra")), r)
        assertEquals(listOf("nas", "caméra"), rows.rows.map { it.name })
        assertEquals("4,0 Mo", rows.rows[0].value)
        assertEquals(0.25f, rows.rows[1].share, 0.001f)
        val byNet = talkersLook(TalkersCard(null, 8, null, true, emptyMap()), r)
        assertEquals("IOT · 1", byNet.rows[0].name)
        assertEquals("LAN  10.0.0.1 · 1", byNet.rows[1].name)
        assertEquals("↑3,0 Mo ↓1,0 Mo", byNet.rows[1].value)
        assertEquals("Indisponible : non", talkersLook(TalkersCard(null, 8, null, false, emptyMap()), j("""{"nodes":[],"error":"non"}""")).empty)
    }

    @Test fun `the dns log, merged without repeats, hidden domains left out, a device chosen`() {
        val a = dnsEntries(j("""{"entries":[{"time":"2026-12-03T09:59:50+01:00","client":"10.0.0.5","name":"","domain":"exemple.org","type":"A","status":"ok","ms":12.4,"cached":false},
            {"time":"2026-12-03T09:59:40+01:00","client":"10.0.0.6","name":"tv","domain":"pub.tv.example","type":"A","status":"blocked","why":"liste","rule":"||pub^","ms":0.2},
            {"time":"2026-12-03T09:58:00+01:00","client":"10.0.0.6","name":"tv","domain":"1.0.0.10.in-addr.arpa","type":"PTR","status":"ok"},{"domain":""}]}"""))
        assertEquals(3, a.entries.size)
        val merged = dnsMerge(a.entries, dnsMerge(emptyList(), a.entries, 100), 100)
        assertEquals(3, merged.size)
        val card = DnsCard(null, 60, null, listOf("in-addr.arpa"), mapOf("10.0.0.5" to "pc"), false)
        val look = dnsLook(card, merged, null, now.toInstant().toEpochMilli(), paris)
        assertEquals("2 req/min · 50 % bloquées", look.summary)
        assertEquals(listOf("pc" to 1, "tv" to 1), look.chips.sortedBy { it.first })
        assertEquals(2, look.rows.size)
        assertEquals(DnsRow("09:59:50", "pc", "exemple.org", "12 ms", null, false), look.rows[0])
        assertEquals("liste · ||pub^", look.rows[1].why)
        assertTrue(look.rows[1].blocked)
        assertEquals(1, dnsLook(card, merged, "tv", now.toInstant().toEpochMilli(), paris).rows.size)
        assertEquals("AdGuard : hors ligne", dnsLook(card, emptyList(), null, 0, paris, error = "hors ligne").empty)
    }

    @Test fun `a router's traffic and its parts, from the states alone`() {
        val p = "sensor.opn_"
        val states = listOf(
            s("${p}interface_wan_inbytes_kilobytes_per_second", "5000"), s("${p}interface_wan_outbytes_kilobytes_per_second", "1000"),
            s("${p}interface_lan_inbytes_kilobytes_per_second", "2000"), s("${p}interface_lan_outbytes_kilobytes_per_second", "500"),
            s("${p}interface_iot_inbytes_kilobytes_per_second", "10"), s("${p}interface_iot_outbytes_kilobytes_per_second", "unavailable"),
            s("${p}gateway_wan_dhcp_status", "online"), s("${p}gateway_vpn_status", "offline"),
            s("sensor.leases", "34", """{"unit_of_measurement":"baux"}"""),
        ).associateBy { it.entityId }
        val card = NetCard(null, "${p}interface_wan_inbytes_kilobytes_per_second", "${p}interface_wan_outbytes_kilobytes_per_second", 0.008, "Mb/s", 1,
            NetStatus("${p}gateway_wan_dhcp_status", "passerelle", listOf("online")), listOf(NetExtra("sensor.leases", "dhcp")), true, true, listOf("loopback", "wan"))
        val look = netLook(card, states)
        assertEquals("↓ 40,0", look.down)
        assertEquals("↑ 8,0 Mb/s", look.up)
        assertEquals("passerelle online" to Level.Ok, look.status)
        assertEquals(listOf("dhcp 34 baux"), look.extras.map { it.first })
        assertEquals(listOf(Gateway("● wan en ligne", true, false), Gateway("○ vpn hors ligne", false, true)), look.gateways)
        assertEquals(listOf("lan", "iot"), look.interfaces.map { it.name })
        assertEquals("16,0", look.interfaces[0].down)
        assertEquals(1f, look.interfaces[0].share, 0.001f)
    }

    private val reg = Registry(emptyMap(), mapOf(
        "sensor.web_cpu_usage_total" to RegEntry(null, null, null, "c1", "web"),
        "sensor.web_memory_usage_percentage" to RegEntry(null, null, null, "c1", "web"),
        "sensor.web_memory_usage" to RegEntry(null, null, null, "c1", "web"),
        "sensor.web_state" to RegEntry(null, null, null, "c1", "web"),
        "sensor.web_image" to RegEntry(null, null, null, "c1", "web"),
        "button.web_restart_container" to RegEntry(null, null, null, "c1", "web"),
        "button.web_stop_container" to RegEntry(null, null, null, "c1", "web"),
        "update.web" to RegEntry(null, null, null, "c1", "web"),
        "sensor.db_cpu_usage_total" to RegEntry(null, null, null, "c2", "db"),
        "sensor.db_state" to RegEntry(null, null, null, "c2", "db"),
        "button.db_start_container" to RegEntry(null, null, null, "c2", "db"),
        "sensor.old_cpu_usage_total" to RegEntry(null, null, null, "c3", "old"),
        "sensor.old_state" to RegEntry(null, null, null, "c3", "old"),
        "sensor.local_containers_running" to RegEntry(null, null, null, "e", "local"),
        "sensor.local_containers_stopped" to RegEntry(null, null, null, "e", "local"),
        "sensor.local_image_disk_usage_total_size" to RegEntry(null, null, null, "e", "local"),
        "button.local_prune_unused_images" to RegEntry(null, null, null, "e", "local"),
        "sensor.node_pve_cpu_used" to RegEntry(null, null, null, "n", "Node pve"),
        "binary_sensor.node_pve_status" to RegEntry(null, null, null, "n", "Node pve"),
        "sensor.node_pve_memory_used_percentage" to RegEntry(null, null, null, "n", "Node pve"),
        "sensor.vm_cpu_used" to RegEntry(null, null, null, "v", "QEMU Web (101)"),
        "binary_sensor.vm_status" to RegEntry(null, null, null, "v", "QEMU Web (101)"),
        "sensor.vm_memory_used" to RegEntry(null, null, null, "v", "QEMU Web (101)"),
        "sensor.vm_memory_free" to RegEntry(null, null, null, "v", "QEMU Web (101)"),
        "sensor.local_lvm_disk_used_percentage" to RegEntry(null, null, null, "s", "Storage pve/local-lvm"),
        "sensor.ssd_temperature" to RegEntry(null, null, null, "d", "Disk pve: Samsung SSD 870 500GB"),
    ))

    @Test fun `docker containers found by their device, their buttons, the old ones hidden`() {
        val states = listOf(
            s("sensor.web_cpu_usage_total", "1.25"), s("sensor.web_memory_usage_percentage", "40"), s("sensor.web_memory_usage", "120.5", """{"unit_of_measurement":"MiB"}"""),
            s("sensor.web_state", "running"), s("sensor.web_image", "ghcr.io/x/web:1"), s("update.web", "on"),
            s("sensor.db_cpu_usage_total", "0"), s("sensor.db_state", "exited"), s("sensor.old_state", "unavailable"),
            s("sensor.local_containers_running", "1"), s("sensor.local_containers_stopped", "1"), s("sensor.local_image_disk_usage_total_size", "2.4", """{"unit_of_measurement":"GB"}"""),
        ).associateBy { it.entityId }
        val look = dockerLook(DockerCard(null, emptyList(), true, false), reg, states, now.toInstant().toEpochMilli())
        assertEquals(listOf("db", "web"), look.rows.map { it.name })
        val web = look.rows[1]
        assertTrue(web.up); assertTrue(web.update)
        assertEquals("1,3 %", web.cpu)
        assertEquals("121 M", web.memory)
        assertEquals("web:1", web.info)
        assertEquals(listOf(DockerAction("redémarrer", "mdi:restart", "button.web_restart_container", false), DockerAction("arrêter", "mdi:stop-circle-outline", "button.web_stop_container", true)), web.actions)
        assertEquals(listOf(DockerAction("démarrer", "mdi:play", "button.db_start_container", false)), look.rows[0].actions)
        assertEquals("arrêté", look.rows[0].word)
        assertEquals("1 ancien conteneur masqué", look.hidden)
        assertEquals("1/2 · cpu 1,3 %", look.summary)
        assertEquals(listOf("1" to "en marche", "1" to "arrêtés", "2,4 G" to "images"), look.totals)
        assertEquals(listOf(DockerAction("nettoyer les images", "mdi:broom", "button.local_prune_unused_images", true)), look.tools)
    }

    @Test fun `proxmox, the host first, its machines, the storage and the disks`() {
        val states = listOf(
            s("sensor.node_pve_cpu_used", "12.5"), s("binary_sensor.node_pve_status", "on"), s("sensor.node_pve_memory_used_percentage", "61"),
            s("sensor.vm_cpu_used", "3"), s("binary_sensor.vm_status", "off"), s("sensor.vm_memory_used", "1.5"), s("sensor.vm_memory_free", "2.5"),
            s("sensor.local_lvm_disk_used_percentage", "85"), s("sensor.ssd_temperature", "38"),
        ).associateBy { it.entityId }
        val look = proxmoxLook(reg, states, now.toInstant().toEpochMilli())
        assertEquals(listOf("pve", "web"), look.rows.map { it.name })
        assertEquals("hôte", look.rows[0].tag)
        assertEquals("101", look.rows[1].tag)
        assertEquals(false, look.rows[1].up)
        assertEquals("arrêtée", look.rows[1].since)
        assertEquals("1,5/4,0 G", look.rows[1].ram.text)
        assertEquals(Gauge("13 %", 12.5f, Level.Ok), look.rows[0].cpu)
        assertEquals(listOf("local-lvm" to Gauge("85 %", 85f, Level.Warn)), look.storages)
        assertEquals("870 38°", look.foot)
        assertNull(proxmoxLook(Registry.EMPTY, states, 0).rows.firstOrNull())
    }
}
