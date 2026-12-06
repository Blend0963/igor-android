package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.DeviceRules
import java.io.File
import java.lang.reflect.Modifier

/**
 * Les identifiants des notifications de l'application : tous dans [Notices], tous différents (un identifiant partagé
 * fait qu'une notification en remplace ou en efface une autre), en dessous des messages d'Igor ([DeviceRules]), et plus
 * aucun nombre en dur dans les `notify`/`cancel` du code.
 */
class NoticesIdsTest {
    private val ids: Map<String, Int> = Notices::class.java.declaredFields
        .filter { Modifier.isStatic(it.modifiers) && it.type == Int::class.javaPrimitiveType && it.name.endsWith("_ID") }
        .associate { it.isAccessible = true; it.name to it.getInt(null) }

    @Test fun lesIdentifiantsSontTousDifferents() {
        assertTrue("au moins les identifiants connus", ids.keys.containsAll(listOf("CONNECTION_ID", "GUIDAGE_ID", "MONTEE_ALLUMER_ID", "MONTEE_CONNEXION_ID", "SOCLE_ID")))
        // Les traces occupent une plage : TRACES_ID .. TRACES_ID + TRACES_NOMBRE - 1.
        val pris = ids.filterKeys { it != "TRACES_ID" }.values.toList() + (0 until Notices.TRACES_NOMBRE).map { Notices.TRACES_ID + it }
        assertEquals("identifiants en double : $ids", pris.size, pris.toSet().size)
    }

    @Test fun lesIdentifiantsRestentSousCeuxDesMessages() {
        val plancher = 1_000 // les messages d'Igor ([DeviceRules.notificationId]) commencent à 1000
        assertTrue(listOf("", "x", "un message").all { DeviceRules.notificationId(it) >= plancher })
        assertTrue("$ids", ids.values.all { it in 1 until plancher })
        assertTrue(Notices.TRACES_ID + Notices.TRACES_NOMBRE <= plancher)
    }

    @Test fun plusAucunNombreEnDurDansNotifyOuCancel() {
        val enDur = Regex("""\.(notify|cancel)\(\s*\d""")
        val fautifs = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }
            .flatMap { f -> f.readLines().mapIndexedNotNull { i, l -> if (enDur.containsMatchIn(l)) "${f.name}:${i + 1}" else null } }
            .toList()
        assertEquals(emptyList<String>(), fautifs)
    }
}
