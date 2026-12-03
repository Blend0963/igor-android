package work.igor.commun

/** Une notification reçue par l'écouteur, réduite à ce qui décide si Igor la garde. */
data class PostedNotification(
    val pkg: String,
    val ongoing: Boolean,
    val clearable: Boolean,
    val groupSummary: Boolean,
    val foregroundService: Boolean,
    /** La catégorie d'Android (`Notification.category`), ou null. */
    val category: String?,
    val title: String,
    val text: String,
)

/**
 * Ce qu'Igor répertorie quand on lui demande « quelles sont mes notifications ? » :
 * les messages des applications, pas Home Assistant (ses notifications
 * doublent celles d'Igor), pas Igor lui-même, pas les notifications permanentes
 * du système (services, chargement, VPN, musique, navigation…).
 */
object NotificationFilter {
    /** Ignorées au départ ; la personne peut en retirer ou en ajouter (« Applications ignorées »). */
    val DEFAULT_IGNORED: Set<String> = setOf(
        "io.homeassistant.companion.android",
        "io.homeassistant.companion.android.minimal",
        // « Système Android » (chargement, USB, mises à jour), la barre d'état, la boîte de dialogue du VPN.
        "android",
        "com.android.systemui",
        "com.android.vpndialogs",
    )

    /** Leur nom pour la personne, quand l'application n'est pas installée (Android ne le donne alors pas). */
    val DEFAULT_NAMES: Map<String, String> = mapOf(
        "io.homeassistant.companion.android" to "Home Assistant",
        "io.homeassistant.companion.android.minimal" to "Home Assistant (minimal)",
        "android" to "Système Android",
        "com.android.systemui" to "Interface du système",
        "com.android.vpndialogs" to "VPN (Android)",
    )

    /** Les catégories d'Android qui ne sont jamais un message : services, état du système, progression, musique, guidage… */
    private val SYSTEM_CATEGORIES = setOf("service", "sys", "status", "progress", "transport", "navigation", "stopwatch", "location_sharing", "call")

    fun keeps(n: PostedNotification, own: String, ignored: Set<String>): Boolean = when {
        n.pkg == own || n.pkg in ignored -> false
        n.ongoing || !n.clearable || n.foregroundService || n.groupSummary -> false
        n.category in SYSTEM_CATEGORIES -> false
        else -> n.title.isNotBlank() || n.text.isNotBlank()
    }

    /** À la lecture : ce qui a été gardé avant que la liste change n'est plus montré non plus. */
    fun <T> visible(kept: List<T>, own: String, ignored: Set<String>, pkg: (T) -> String): List<T> =
        kept.filter { val p = pkg(it); p != own && p !in ignored }
}

/** La liste réglable des applications ignorées : rien d'enregistré, celle de départ. */
data class IgnoredApps(val packages: Set<String>) {
    fun add(pkg: String) = if (PACKAGE.matches(pkg)) IgnoredApps(packages + pkg) else this
    fun remove(pkg: String) = IgnoredApps(packages - pkg)
    fun encode(): String = packages.sorted().joinToString(",")

    /**
     * Les lignes du choix (paquet, ignorée ?) : les ignorées d'abord, puis les
     * applications vues dans les notifications et celles installées, chacune une
     * fois ; Igor jamais (toujours ignoré).
     */
    fun choices(seen: List<String>, installed: List<String>, own: String): List<Pair<String, Boolean>> {
        val first = packages.filter { it != own }.sorted().map { it to true }
        val rest = (seen + installed).filter { it != own && it !in packages }.distinct().map { it to false }
        return first + rest
    }

    companion object {
        private val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)*")
        fun of(saved: String?): IgnoredApps =
            if (saved == null) IgnoredApps(NotificationFilter.DEFAULT_IGNORED)
            else IgnoredApps(saved.split(',').map { it.trim() }.filter { PACKAGE.matches(it) }.toSet())
    }
}
