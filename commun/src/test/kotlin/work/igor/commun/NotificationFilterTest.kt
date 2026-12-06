package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ME = "work.igor.telephone"

private fun posted(
    pkg: String = "org.thoughtcrime.securesms",
    ongoing: Boolean = false,
    clearable: Boolean = true,
    groupSummary: Boolean = false,
    foregroundService: Boolean = false,
    category: String? = "msg",
    title: String = "Paul",
    text: String = "On mange à 20 h ?",
) = PostedNotification(pkg, ongoing, clearable, groupSummary, foregroundService, category, title, text)

class NotificationFilterTest {
    private val defaults = NotificationFilter.DEFAULT_IGNORED

    @Test fun `an ordinary message is kept`() {
        assertTrue(NotificationFilter.keeps(posted(), ME, defaults))
    }

    @Test fun `Home Assistant, full and minimal, is ignored by default`() {
        assertFalse(NotificationFilter.keeps(posted(pkg = "io.homeassistant.companion.android"), ME, defaults))
        assertFalse(NotificationFilter.keeps(posted(pkg = "io.homeassistant.companion.android.minimal"), ME, defaults))
    }

    @Test fun `Igor itself is always ignored, even if taken off the list`() {
        assertFalse(NotificationFilter.keeps(posted(pkg = ME), ME, emptySet()))
    }

    @Test fun `Android system, its status bar and the VPN dialogs are ignored by default`() {
        for (p in listOf("android", "com.android.systemui", "com.android.vpndialogs")) assertFalse(p, NotificationFilter.keeps(posted(pkg = p), ME, defaults))
    }

    @Test fun `permanent notifications are never kept`() {
        assertFalse(NotificationFilter.keeps(posted(ongoing = true), ME, emptySet()))
        assertFalse(NotificationFilter.keeps(posted(clearable = false), ME, emptySet()))
        assertFalse(NotificationFilter.keeps(posted(foregroundService = true), ME, emptySet()))
        assertFalse(NotificationFilter.keeps(posted(groupSummary = true), ME, emptySet()))
    }

    @Test fun `system categories are never kept, messages, mails and missed calls are`() {
        for (c in listOf("service", "sys", "status", "progress", "transport", "navigation", "stopwatch", "location_sharing"))
            assertFalse(c, NotificationFilter.keeps(posted(category = c), ME, emptySet()))
        for (c in listOf("msg", "email", "missed_call", "event", "reminder", "social", null))
            assertTrue("$c", NotificationFilter.keeps(posted(category = c), ME, emptySet()))
    }

    @Test fun `an empty notification is not kept`() {
        assertFalse(NotificationFilter.keeps(posted(title = " ", text = ""), ME, emptySet()))
    }

    @Test fun `an app added by the person is ignored, one taken off is kept again`() {
        val mine = IgnoredApps.of(null).add("com.whatsapp").remove("io.homeassistant.companion.android")
        assertFalse(NotificationFilter.keeps(posted(pkg = "com.whatsapp"), ME, mine.packages))
        assertTrue(NotificationFilter.keeps(posted(pkg = "io.homeassistant.companion.android"), ME, mine.packages))
    }

    @Test fun `every default has a name for the person`() {
        assertEquals(defaults, NotificationFilter.DEFAULT_NAMES.keys)
    }

    @Test fun `nothing saved means the defaults, an empty saved list means none`() {
        assertEquals(defaults, IgnoredApps.of(null).packages)
        assertEquals(emptySet<String>(), IgnoredApps.of("").packages)
    }

    @Test fun `the list goes through its saved form unchanged`() {
        val l = IgnoredApps.of(null).add("com.whatsapp").remove("android")
        assertEquals(l, IgnoredApps.of(l.encode()))
    }

    @Test fun `a saved form with junk keeps only package names`() {
        assertEquals(setOf("com.whatsapp", "android"), IgnoredApps.of(" com.whatsapp ,, android,pas un paquet!,").packages)
    }

    @Test fun `the reading side drops what is now ignored`() {
        val kept = listOf("io.homeassistant.companion.android", "com.whatsapp", "org.thoughtcrime.securesms")
        assertEquals(listOf("org.thoughtcrime.securesms"), NotificationFilter.visible(kept, ME, setOf("com.whatsapp") + defaults) { it })
    }

    @Test fun `the chooser shows the ignored first, then the others, each once, Igor never`() {
        val rows = IgnoredApps.of(null).add("com.whatsapp").choices(
            seen = listOf("org.thoughtcrime.securesms", "com.whatsapp", ME),
            installed = listOf("com.spotify.music", "org.thoughtcrime.securesms"),
            own = ME,
        )
        val ignored = rows.takeWhile { it.second }.map { it.first }
        assertEquals(defaults + "com.whatsapp", ignored.toSet())
        assertEquals(listOf("com.spotify.music", "org.thoughtcrime.securesms"), rows.drop(ignored.size).map { it.first }.sorted())
        assertFalse(rows.any { it.first == ME })
        assertEquals(rows.size, rows.map { it.first }.toSet().size)
    }
}

/** Retour de route n° 7 : un résumé de groupe seul (le message n'est que là) est gardé ; avec ses enfants, il ne l'est pas. */
class ResumeSeulTest {
    private val resume = PostedNotification("com.exemple.messagerie", false, true, true, false, "msg", "Paul", "On mange à 20 h ?", group = "g1")
    private val enfant = resume.copy(groupSummary = false)

    @Test fun `un resume seul dans son groupe est garde, accompagne il ne l'est pas`() {
        assertTrue(NotificationFilter.seulDeSonGroupe(resume, listOf(resume)))
        assertTrue(NotificationFilter.keeps(resume, ME, emptySet(), seulDeSonGroupe = true))
        assertFalse(NotificationFilter.seulDeSonGroupe(resume, listOf(resume, enfant)))
        assertFalse(NotificationFilter.keeps(resume, ME, emptySet()))
        // Un enfant d'une autre application ne compte pas.
        assertTrue(NotificationFilter.seulDeSonGroupe(resume, listOf(resume, enfant.copy(pkg = "autre"))))
        // Sans groupe : jamais « seul » (rien à quoi le rattacher).
        assertFalse(NotificationFilter.seulDeSonGroupe(resume.copy(group = null), listOf(resume.copy(group = null))))
    }
}
