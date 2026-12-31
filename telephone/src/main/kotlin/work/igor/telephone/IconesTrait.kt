package work.igor.telephone

/*
 * Les icônes au trait du téléphone et de la tablette (croquis 172, planches A et B) : dessins d'Igor, grille de 24,
 * trait de 1,9 aux bouts ronds. FABRIQUÉ par outils/pictos_trait.py depuis le croquis : ne pas modifier à la main.
 * La clé est le nom que donne le site, sans « mdi: » ; une icône absente d'ici garde le dessin envoyé par le site.
 */
object IconesTrait {
    /** [trait] : ce qui se trace ; [plein] : les petits aplats, remplis. */
    class Trace(val trait: String, val plein: String)

    const val LARGEUR = 1.9f

    val TRACES: Map<String, Trace> = mapOf(
        "lightbulb" to Trace("M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.7.6 1.1 1.3 1.1 2.2h5c0-.9.4-1.6 1.1-2.2A6 6 0 0 0 12 3z", ""),
        "lightbulb-outline" to Trace("M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.7.6 1.1 1.3 1.1 2.2h5c0-.9.4-1.6 1.1-2.2A6 6 0 0 0 12 3z", ""),
        "lightbulb-group" to Trace("M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.7.6 1.1 1.3 1.1 2.2h5c0-.9.4-1.6 1.1-2.2A6 6 0 0 0 12 3z", ""),
        "ceiling-light" to Trace("M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.7.6 1.1 1.3 1.1 2.2h5c0-.9.4-1.6 1.1-2.2A6 6 0 0 0 12 3z", ""),
        "lamp" to Trace("M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.7.6 1.1 1.3 1.1 2.2h5c0-.9.4-1.6 1.1-2.2A6 6 0 0 0 12 3z", ""),
        "floor-lamp" to Trace("M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.7.6 1.1 1.3 1.1 2.2h5c0-.9.4-1.6 1.1-2.2A6 6 0 0 0 12 3z", ""),
        "window-shutter" to Trace("M6 3.5H18A2 2 0 0 1 20 5.5V18.5A2 2 0 0 1 18 20.5H6A2 2 0 0 1 4 18.5V5.5A2 2 0 0 1 6 3.5ZM4 8h16M4 12h16M4 16h16", ""),
        "window-shutter-open" to Trace("M6 3.5H18A2 2 0 0 1 20 5.5V18.5A2 2 0 0 1 18 20.5H6A2 2 0 0 1 4 18.5V5.5A2 2 0 0 1 6 3.5ZM4 8h16M4 12h16M4 16h16", ""),
        "blinds" to Trace("M6 3.5H18A2 2 0 0 1 20 5.5V18.5A2 2 0 0 1 18 20.5H6A2 2 0 0 1 4 18.5V5.5A2 2 0 0 1 6 3.5ZM4 8h16M4 12h16M4 16h16", ""),
        "roller-shade" to Trace("M6 3.5H18A2 2 0 0 1 20 5.5V18.5A2 2 0 0 1 18 20.5H6A2 2 0 0 1 4 18.5V5.5A2 2 0 0 1 6 3.5ZM4 8h16M4 12h16M4 16h16", ""),
        "speaker" to Trace("M9 2.5H15A3 3 0 0 1 18 5.5V18.5A3 3 0 0 1 15 21.5H9A3 3 0 0 1 6 18.5V5.5A3 3 0 0 1 9 2.5ZM8.8 14.5A3.2 3.2 0 1 0 15.2 14.5A3.2 3.2 0 1 0 8.8 14.5ZM12 6.8h.01", ""),
        "speaker-wireless" to Trace("M9 2.5H15A3 3 0 0 1 18 5.5V18.5A3 3 0 0 1 15 21.5H9A3 3 0 0 1 6 18.5V5.5A3 3 0 0 1 9 2.5ZM8.8 14.5A3.2 3.2 0 1 0 15.2 14.5A3.2 3.2 0 1 0 8.8 14.5ZM12 6.8h.01", ""),
        "cast-audio" to Trace("M9 2.5H15A3 3 0 0 1 18 5.5V18.5A3 3 0 0 1 15 21.5H9A3 3 0 0 1 6 18.5V5.5A3 3 0 0 1 9 2.5ZM8.8 14.5A3.2 3.2 0 1 0 15.2 14.5A3.2 3.2 0 1 0 8.8 14.5ZM12 6.8h.01", ""),
        "fan" to Trace("M10.4 12A1.6 1.6 0 1 0 13.6 12A1.6 1.6 0 1 0 10.4 12ZM12 10.4c-2-3-1.5-6.9 1.2-6.9 2.6 0 2.4 4.300-1.200 6.900zM13.6 12c3-2 6.900-1.500 6.900 1.200 0 2.600-4.300 2.400-6.900-1.200zM12 13.600c2 3 1.500 6.900-1.200 6.900-2.600 0-2.400-4.300 1.200-6.900zM10.400 12c-3 2-6.900 1.500-6.900-1.200 0-2.600 4.300-2.400 6.900 1.200z", ""),
        "television" to Trace("M5 4.5H19A2 2 0 0 1 21 6.5V14.5A2 2 0 0 1 19 16.5H5A2 2 0 0 1 3 14.5V6.5A2 2 0 0 1 5 4.5ZM8.5 20h7", ""),
        "television-play" to Trace("M5 4.5H19A2 2 0 0 1 21 6.5V14.5A2 2 0 0 1 19 16.5H5A2 2 0 0 1 3 14.5V6.5A2 2 0 0 1 5 4.5ZM8.5 20h7", ""),
        "monitor" to Trace("M5 4.5H19A2 2 0 0 1 21 6.5V14.5A2 2 0 0 1 19 16.5H5A2 2 0 0 1 3 14.5V6.5A2 2 0 0 1 5 4.5ZM8.5 20h7", ""),
        "projector" to Trace("M5 4.5H19A2 2 0 0 1 21 6.5V14.5A2 2 0 0 1 19 16.5H5A2 2 0 0 1 3 14.5V6.5A2 2 0 0 1 5 4.5ZM8.5 20h7", ""),
        "home" to Trace("M4 11l8-7 8 7v8.500a1 1 0 0 1-1 1h-4.500v-6h-5v6H5a1 1 0 0 1-1-1z", ""),
        "home-outline" to Trace("M4 11l8-7 8 7v8.500a1 1 0 0 1-1 1h-4.500v-6h-5v6H5a1 1 0 0 1-1-1z", ""),
        "thermometer" to Trace("M10 14.500V5a2 2 0 0 1 4 0v9.500a4 4 0 1 1-4 0z", ""),
        "robot-vacuum" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM9.5 12A2.5 2.5 0 1 0 14.5 12A2.5 2.5 0 1 0 9.5 12ZM12 3.500v2", ""),
        "music" to Trace("M9 18V5.500l10-2V16M4 18A2.5 2.5 0 1 0 9 18A2.5 2.5 0 1 0 4 18ZM14 16A2.5 2.5 0 1 0 19 16A2.5 2.5 0 1 0 14 16Z", ""),
        "music-note" to Trace("M9 18V5.500l10-2V16M4 18A2.5 2.5 0 1 0 9 18A2.5 2.5 0 1 0 4 18ZM14 16A2.5 2.5 0 1 0 19 16A2.5 2.5 0 1 0 14 16Z", ""),
        "bell" to Trace("M6 16.500V11a6 6 0 0 1 12 0v5.500l1.500 2h-15zM10 21h4", ""),
        "bell-outline" to Trace("M6 16.500V11a6 6 0 0 1 12 0v5.500l1.500 2h-15zM10 21h4", ""),
        "movie-open" to Trace("M5.5 5H18.5A2 2 0 0 1 20.5 7V17A2 2 0 0 1 18.5 19H5.5A2 2 0 0 1 3.5 17V7A2 2 0 0 1 5.5 5ZM10 9.500v5l4.500-2.500z", ""),
        "movie" to Trace("M5.5 5H18.5A2 2 0 0 1 20.5 7V17A2 2 0 0 1 18.5 19H5.5A2 2 0 0 1 3.5 17V7A2 2 0 0 1 5.5 5ZM10 9.500v5l4.500-2.500z", ""),
        "pause" to Trace("M8.500 5.500v13M15.500 5.500v13", ""),
        "play" to Trace("M8 5.500v13l10.500-6.500z", ""),
        "skip-next" to Trace("M6 6v12l9-6zM18 6v12", ""),
        "skip-previous" to Trace("M18 6v12l-9-6zM6 6v12", ""),
        "stop" to Trace("M8.5 6.5H15.5A2 2 0 0 1 17.5 8.5V15.5A2 2 0 0 1 15.5 17.5H8.5A2 2 0 0 1 6.5 15.5V8.5A2 2 0 0 1 8.5 6.5Z", ""),
        "radio" to Trace("M5.5 8H18.5A2.5 2.5 0 0 1 21 10.5V17.5A2.5 2.5 0 0 1 18.5 20H5.5A2.5 2.5 0 0 1 3 17.5V10.5A2.5 2.5 0 0 1 5.5 8ZM7 8l9-4.500M14 12.500h4M14 15.500h4M6 14A2.5 2.5 0 1 0 11 14A2.5 2.5 0 1 0 6 14Z", ""),
        "magnify" to Trace("M4 10.5A6.5 6.5 0 1 0 17 10.5A6.5 6.5 0 1 0 4 10.5ZM15.5 15.5L20 20", ""),
        "calendar" to Trace("M6.5 5H17.5A2.5 2.5 0 0 1 20 7.5V18A2.5 2.5 0 0 1 17.5 20.5H6.5A2.5 2.5 0 0 1 4 18V7.5A2.5 2.5 0 0 1 6.5 5ZM4 10h16M8.500 3v4M15.500 3v4", ""),
        "microphone" to Trace("M12 3H12A3 3 0 0 1 15 6V11A3 3 0 0 1 12 14H12A3 3 0 0 1 9 11V6A3 3 0 0 1 12 3ZM5.500 11.500a6.500 6.500 0 0 0 13 0M12 18v3", ""),
        "alarm" to Trace("M4.5 13A7.5 7.5 0 1 0 19.5 13A7.5 7.5 0 1 0 4.5 13ZM12 9v4.2l2.6 1.6M4.5 4.5L2.8 6.2M19.5 4.5l1.7 1.7", ""),
        "weather-sunny" to Trace("M8 12A4 4 0 1 0 16 12A4 4 0 1 0 8 12ZM12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4", ""),
        "weather-cloudy" to Trace("M7 18.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 10.5a4 4 0 0 1-.5 8z", ""),
        "weather-rainy" to Trace("M7 15.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.5a4 4 0 0 1-.5 8zM8.5 18.5l-1 2.5M12.5 18.5l-1 2.5M16.5 18.5l-1 2.5", ""),
        "weather-pouring" to Trace("M7 15.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.5a4 4 0 0 1-.5 8zM8.5 18.5l-1 2.5M12.5 18.5l-1 2.5M16.5 18.5l-1 2.5", ""),
        // (Croquis 175, `#lune2` : la lune et son étoile, comme le dessin d'origine de ce nom.)
        "weather-night" to Trace("M20 14.2A8 8 0 0 1 9.8 4a8 8 0 1 0 10.2 10.2zM16 4.5v3M14.5 6h3", ""),
        "bus" to Trace("M8 3.5H16A3 3 0 0 1 19 6.5V14.5A3 3 0 0 1 16 17.5H8A3 3 0 0 1 5 14.5V6.5A3 3 0 0 1 8 3.5ZM5 11.500h14M8.500 14.600h.01M15.500 14.600h.01M8 17.500V20M16 17.500V20", ""),
        "walk" to Trace("M12 3.500v8M7 6.300a7.500 7.500 0 1 0 10 0", ""),
        "close" to Trace("M6 6l12 12M18 6L6 18", ""),
        "plus" to Trace("M12 5v14M5 12h14", ""),
        "minus" to Trace("M5 12h14", ""),
        // La voiture, sa santé et le dossier garage (croquis 245).
        "pdf" to Trace("M6 3h8l4 4v14H6zM14 3v4h4M9 12h6M9 16h6", ""),
        "tableur" to Trace("M4 5h16v14H4zM4 10h16M4 14.500h16M10 5v14", ""),
        "partage" to Trace("M12 15V4M8 8l4-4 4 4M5 12v7h14v-7", ""),
        "batterie" to Trace("M3 8h18v11H3zM6 8V5h3v3M15 8V5h3v3M7 13h3M14 13h3M15.500 11.500v3", ""),
        "eau" to Trace("M12 4a2 2 0 0 0-2 2v8a4 4 0 1 0 4 0V6a2 2 0 0 0-2-2zM12 10v7", ""),
        "turbo" to Trace("M5 12a7 7 0 1 0 14 0a7 7 0 1 0-14 0M12 12l4-3M12 5h8v4", ""),
        "moteur" to Trace("M7 8h7l3 3h3v6h-3l-2 2H8l-3-3H3v-5h2zM9 8V5M7 5h5", ""),
        "alerte" to Trace("M12 4l9 16H3zM12 10v5M12 17.500v.1", ""),
        "filtre" to Trace("M4 6h16v12H4zM8 6v12M12 6v12M16 6v12", ""),
        "bulle" to Trace("M4 5h16v11H10l-4 4v-4H4z", ""),
        "courbe" to Trace("M4 4v16h16M7 15l4-5 3 3 5-6", ""),
        "corbeille" to Trace("M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13M10.500 11v5M13.500 11v5", ""),
        // Le plein à la station (croquis 242).
        "peage" to Trace("M4 20V9h6v11M10 12h10M3 20h18", ""),
        "pompe" to Trace("M5 20V6a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2v14M4 20h11M7.5 8h4M14 11h2a1.5 1.5 0 0 1 1.5 1.5V16a1.5 1.5 0 0 0 3 0V9l-3-3", ""),
        "ticket-photo" to Trace("M4 8.500a1.500 1.500 0 0 1 1.500-1.500H8l1.500-2h5L16 7h2.500A1.500 1.500 0 0 1 20 8.500v9a1.500 1.500 0 0 1-1.500 1.500h-13A1.500 1.500 0 0 1 4 17.500zM9 13a3 3 0 1 0 6 0a3 3 0 1 0-6 0z", ""),
        "check" to Trace("M5 12.500l4.500 4.500L19 7.500", ""),
        "chevron-right" to Trace("M9 5.500l6.500 6.500L9 18.500", ""),
        "apps" to Trace("M5.5 4H9A1.5 1.5 0 0 1 10.5 5.5V9A1.5 1.5 0 0 1 9 10.5H5.5A1.5 1.5 0 0 1 4 9V5.5A1.5 1.5 0 0 1 5.5 4ZM15 4H18.5A1.5 1.5 0 0 1 20 5.5V9A1.5 1.5 0 0 1 18.5 10.5H15A1.5 1.5 0 0 1 13.5 9V5.5A1.5 1.5 0 0 1 15 4ZM5.5 13.5H9A1.5 1.5 0 0 1 10.5 15V18.5A1.5 1.5 0 0 1 9 20H5.5A1.5 1.5 0 0 1 4 18.5V15A1.5 1.5 0 0 1 5.5 13.5ZM15 13.5H18.5A1.5 1.5 0 0 1 20 15V18.5A1.5 1.5 0 0 1 18.5 20H15A1.5 1.5 0 0 1 13.5 18.5V15A1.5 1.5 0 0 1 15 13.5Z", ""),
        "volume-high" to Trace("M4 9.500h3l4.500-4v13l-4.500-4H4zM15 9a4 4 0 0 1 0 6M17.500 6.500a7.500 7.500 0 0 1 0 11", ""),
        "timer-sand" to Trace("M7 3h10M7 21h10M8 3v3.5c0 2 4 3.5 4 5.5s-4 3.5-4 5.5V21M16 3v3.5c0 2-4 3.5-4 5.5s4 3.5 4 5.5V21", ""),
        "compass" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM15.500 8.500l-2 5-5 2 2-5z", ""),
        "compass-outline" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM15.500 8.500l-2 5-5 2 2-5z", ""),
        "map-marker" to Trace("M12 21s-6.500-6-6.500-11a6.500 6.500 0 0 1 13 0c0 5-6.500 11-6.500 11zM9.7 10A2.3 2.3 0 1 0 14.3 10A2.3 2.3 0 1 0 9.7 10Z", ""),
    )

    /** Le dessin au trait de l'icône [nom] (« mdi:lightbulb » ou « lightbulb »), s'il existe. */
    fun de(nom: String?): Trace? = nom?.removePrefix("mdi:")?.let(TRACES::get)
}
