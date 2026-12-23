package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Card
import work.igor.commun.CardSource
import work.igor.commun.NetMapCard
import work.igor.commun.Point
import work.igor.commun.Registry
import work.igor.commun.Stat
import work.igor.commun.WorldMapCard
import work.igor.telephone.cards.AnyCard
import work.igor.telephone.cards.CardEnv

/** Le réseau tel que le site le rendrait (inventé, adresses de documentation) : les captures ne lisent rien. */
private object Reseau {
    private fun j(s: String): JsonElement = Json.parseToJsonElement(s)

    val schema = j("""{"nodes":[
        {"id":"router","kind":"router","name":"OPNsense"},
        {"id":"192.0.2.20","kind":"device","name":"nas","ip":"192.0.2.20","mac":"AA:BB:CC:00:00:01","net":"LAN","vlan":"LAN","vendor":"Synology"},
        {"id":"192.0.2.21","kind":"device","name":"pc","ip":"192.0.2.21","vlan":"LAN"},
        {"id":"192.0.2.30","kind":"device","name":"192.0.2.30","ip":"192.0.2.30","vlan":"LAN"},
        {"id":"198.51.100.3","kind":"device","name":"prise","ip":"198.51.100.3","net":"Objets","vlan":"IOT","signal":-71},
        {"id":"198.51.100.4","kind":"device","name":"caméra","ip":"198.51.100.4","net":"Objets","vlan":"IOT","signal":-60},
        {"id":"192.0.2.140","kind":"device","name":"invité","ip":"192.0.2.140","vlan":"INVITES"},
        {"id":"203.0.113.9","kind":"device","name":"téléphone","ip":"203.0.113.9","vlan":"VPN · wg0","vpn":{"name":"téléphone","endpoint":"192.0.2.200","cc":"ES","org":"Exemple","where":"internet","handshake_s":40,"online":true,"rx":2000000,"tx":500000}},
        {"id":"net:Exemple Fibre","kind":"remote","name":"Exemple Fibre","cc":"FR"},
        {"id":"net:Nuage","kind":"remote","name":"Nuage","cc":"US"},
        {"id":"net:internet","kind":"remote","name":"internet","cc":""}],
      "edges":[
        {"a":"192.0.2.20","b":"net:Exemple Fibre","count":12,"bytes":30000000,"ports":["https"]},
        {"a":"192.0.2.21","b":"net:Nuage","count":40,"bytes":12000000,"ports":["https","quic"]},
        {"a":"198.51.100.3","b":"192.0.2.20","count":2,"bytes":1000000,"ports":["mqtt"]},
        {"a":"198.51.100.4","b":"192.0.2.20","count":2,"bytes":8000000,"ports":["rtsp"]},
        {"a":"192.0.2.21","b":"192.0.2.20","count":1,"bytes":400000,"ports":["smb"]},
        {"a":"203.0.113.9","b":"192.0.2.20","count":1,"bytes":50000,"ports":["https"]},
        {"a":"192.0.2.140","b":"net:internet","count":3,"bytes":900000,"ports":["https"]}],
      "blocked":[{"a":"198.51.100.4","b":"net:internet","count":7,"ports":["dns"],"rules":["Objets sans internet"]}],
      "rules":[{"enabled":true,"action":"block","iface":"IOT","src":"IOT net","dst":"any","port":"","proto":"any","descr":"Objets sans internet"}],
      "notes":[],"states":312,
      "vlans":[{"name":"LAN","gateway":"192.0.2.1"},{"name":"IOT","gateway":"198.51.100.1"},{"name":"INVITES","gateway":"192.0.2.129"}],"error":""}""")

    val monde = j("""{"status":"ok","minutes":15,"home":"FR","total":420,"located":380,"blocked":24,"blocked_by":{"192.0.2.21":20,"tv":4},
      "countries":[
        {"cc":"FR","count":210,"devices":{"192.0.2.21":120,"tv":90},"domains":["exemple.fr"],"orgs":["Exemple Fibre"]},
        {"cc":"US","count":96,"devices":{"tv":60,"192.0.2.21":36},"domains":["exemple.com","exemple.net"],"orgs":["Nuage","Exemple Cloud"]},
        {"cc":"DE","count":40,"devices":{"192.0.2.21":40},"domains":["exemple.de"],"orgs":["Rechenzentrum"]},
        {"cc":"IE","count":22,"devices":{"tv":22},"domains":["exemple.ie"],"orgs":["Nuage"]},
        {"cc":"JP","count":12,"devices":{"192.0.2.21":12},"domains":["exemple.jp"],"orgs":["Exemple KK"]}]}""")

    fun env(gardes: Map<String, Any>) = CardEnv(emptyMap(), data = object : CardSource {
        override suspend fun read(service: String, data: JsonObject): JsonElement? = null
        override suspend fun history(entities: List<String>, hours: Int): Map<String, List<Point>>? = null
        override suspend fun statistics(entities: List<String>, period: String, hours: Int): Map<String, List<Stat>>? = null
        override suspend fun image(entity: String): ByteArray? = null
        override suspend fun registry(): Registry? = null
        override fun kept(key: String): Any? = gardes[key]
    })
    val lu = env(mapOf("netmap" to schema, "dnsmap:15" to monde))
    val vide = env(emptyMap())
    val panne = env(mapOf("netmap" to j("""{"nodes":[],"edges":[],"error":"no opnsense: in the nives: block"}"""), "dnsmap:15" to j("""{"status":"downloading","countries":[]}""")))

    val schemaCarte = NetMapCard(null, 10, mapOf("192.0.2.30" to "imprimante"), false)
    val mondeCarte = WorldMapCard(null, 15, 30, mapOf("192.0.2.21" to "pc"), false)
}

@Composable
private fun Cartes(env: CardEnv, vararg cartes: Card) {
    Column(Modifier.fillMaxSize().background(IgorColors.fond).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        cartes.forEach { AnyCard(it, env, 360.dp) }
    }
}

/** Un téléphone (Pixel Fold plié), assez haut pour la carte et sa fiche. */
private val TELEPHONE = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 3000, xdpi = 420, ydpi = 420, density = Density.create(420))
/** Le Pixel Fold ouvert. */
private val FOLD_OUVERT = DeviceConfig.PIXEL_5.copy(screenWidth = 2208, screenHeight = 2600, xdpi = 420, ydpi = 420, density = Density.create(420))
/** Une tablette, en paysage. */
private val TABLETTE = DeviceConfig.NEXUS_10.copy(screenWidth = 2560, screenHeight = 1600, xdpi = 320, ydpi = 320, density = Density.XHIGH, orientation = ScreenOrientation.LANDSCAPE)

class ReseauShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(TELEPHONE))

    @Test fun schemaTelephone() = paparazzi.snapshot { Cartes(Reseau.lu, Reseau.schemaCarte) }
    @Test fun mondeTelephone() = paparazzi.snapshot { Cartes(Reseau.lu, Reseau.mondeCarte) }
    @Test fun lecture() = paparazzi.snapshot { Cartes(Reseau.vide, Reseau.schemaCarte, Reseau.mondeCarte) }
    /** Un lecteur injoignable : la rangée des favoris pâlit sans que l'ombre des pastilles soit coupée (retour du 23 décembre 2026). */
    @Test fun musiqueInjoignable() = paparazzi.snapshot {
        Cartes(Reseau.vide, work.igor.commun.MusicCard("musique", listOf("media_player.salon"),
            listOf("Deezer · Top France", "Deezer · Top Monde", "FIP", "France Inter").map { work.igor.commun.Favorite(it, it, "playlist", null) }), Reseau.schemaCarte)
    }
    @Test fun panne() = paparazzi.snapshot { Cartes(Reseau.panne, Reseau.schemaCarte, Reseau.mondeCarte) }
}

class ReseauFoldShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(FOLD_OUVERT))

    @Test fun schemaFoldOuvert() = paparazzi.snapshot { Cartes(Reseau.lu, Reseau.schemaCarte) }
}

class ReseauTabletteShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(TABLETTE))

    @Test fun schemaEtMondeTablette() = paparazzi.snapshot {
        Row(Modifier.fillMaxSize().background(IgorColors.fond), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1.4f)) { Cartes(Reseau.lu, Reseau.schemaCarte) }
            Column(Modifier.weight(1f).widthIn(max = 700.dp)) { Cartes(Reseau.lu, Reseau.mondeCarte) }
        }
    }
}
