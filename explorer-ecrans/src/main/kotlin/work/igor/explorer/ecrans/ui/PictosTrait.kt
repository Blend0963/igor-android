package work.igor.explorer.ecrans.ui

/*
 * Les pictogrammes au trait d'Explorer et d'Igor Sport (croquis 172, planches E à H) : dessins d'Igor, grille de 24,
 * trait de 1,9 aux bouts ronds. FABRIQUÉ par outils/pictos_trait.py depuis le croquis : ne pas modifier à la main.
 * Un pictogramme absent d'ici garde son dessin plein (Pictos.kt) ; les épingles de la carte ne passent pas par ici.
 */
object PictosTrait {
    /** [trait] : ce qui se trace ; [plein] : les petits aplats, remplis. */
    class Trace(val trait: String, val plein: String)

    const val LARGEUR = 1.9f

    val TRACES: Map<String, Trace> = mapOf(
        "gas-station" to Trace("M6 3.5H12A2 2 0 0 1 14 5.5V18.5A2 2 0 0 1 12 20.5H6A2 2 0 0 1 4 18.5V5.5A2 2 0 0 1 6 3.5ZM4 10h10M14 13h2.500v4.500a1.750 1.750 0 0 0 3.500 0V8.500l-3-3", ""),
        "fuel" to Trace("M6 3.5H12A2 2 0 0 1 14 5.5V18.5A2 2 0 0 1 12 20.5H6A2 2 0 0 1 4 18.5V5.5A2 2 0 0 1 6 3.5ZM4 10h10M14 13h2.500v4.500a1.750 1.750 0 0 0 3.500 0V8.500l-3-3", ""),
        "map-marker-outline" to Trace("M12 21s-6.500-6-6.500-11a6.500 6.500 0 0 1 13 0c0 5-6.500 11-6.500 11zM9.7 10A2.3 2.3 0 1 0 14.3 10A2.3 2.3 0 1 0 9.7 10Z", ""),
        "map-marker" to Trace("M12 21s-6.500-6-6.500-11a6.500 6.500 0 0 1 13 0c0 5-6.500 11-6.500 11zM9.7 10A2.3 2.3 0 1 0 14.3 10A2.3 2.3 0 1 0 9.7 10Z", ""),
        "layers-outline" to Trace("M12 4l8.5 4.5L12 13 3.500 8.500zM3.500 12.500L12 17l8.500-4.500M3.500 16.500L12 21l8.500-4.500", ""),
        "map-marker-path" to Trace("M3.7 18A2.3 2.3 0 1 0 8.3 18A2.3 2.3 0 1 0 3.7 18ZM15.7 5A2.3 2.3 0 1 0 20.3 5A2.3 2.3 0 1 0 15.7 5ZM8.300 18H14a3.250 3.250 0 0 0 0-6.500h-4A3.250 3.250 0 0 1 10 5h5.700", ""),
        "compass-outline" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM15.500 8.500l-2 5-5 2 2-5z", ""),
        "crosshairs-gps" to Trace("M5.5 12A6.5 6.5 0 1 0 18.5 12A6.5 6.5 0 1 0 5.5 12ZM10 12A2 2 0 1 0 14 12A2 2 0 1 0 10 12ZM12 2.5v3M12 18.5v3M2.5 12h3M18.5 12h3", ""),
        "magnify" to Trace("M4 10.5A6.5 6.5 0 1 0 17 10.5A6.5 6.5 0 1 0 4 10.5ZM15.5 15.5L20 20", ""),
        "home-outline" to Trace("M4 11l8-7 8 7v8.500a1 1 0 0 1-1 1h-4.500v-6h-5v6H5a1 1 0 0 1-1-1z", ""),
        "hiking" to Trace("M11.2 4.5A1.8 1.8 0 1 0 14.8 4.5A1.8 1.8 0 1 0 11.2 4.5ZM8.500 21l2.500-6-1.500-3 1-4 3 1 2 3.500 2.500 1M10.500 8l-3 2v3M13.500 14.500l2 2 .500 4.500", ""),
        "terrain" to Trace("M3 19l6-10 4 6 2.500-3.500L21 19z", ""),
        "close" to Trace("M6 6l12 12M18 6L6 18", ""),
        "check" to Trace("M5 12.500l4.500 4.500L19 7.500", ""),
        "car" to Trace("M4 17v-4.500l2-5a2 2 0 0 1 1.900-1.300h8.200A2 2 0 0 1 18 7.500l2 5V17a1 1 0 0 1-1 1h-1.500a1 1 0 0 1-1-1v-.500h-9v.500a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1zM4.500 12.200h15M7.500 14.500h.01M16.500 14.500h.01", ""),
        "bike" to Trace("M2.5 16A3.5 3.5 0 1 0 9.5 16A3.5 3.5 0 1 0 2.5 16ZM14.5 16A3.5 3.5 0 1 0 21.5 16A3.5 3.5 0 1 0 14.5 16ZM6 16l4-7h5l3 7M10 9l3.500 7M8.500 6.500H11M15 9l-1-2.500h2", ""),
        "bus" to Trace("M8 3.5H16A3 3 0 0 1 19 6.5V14.5A3 3 0 0 1 16 17.5H8A3 3 0 0 1 5 14.5V6.5A3 3 0 0 1 8 3.5ZM5 11.500h14M8.500 14.600h.01M15.500 14.600h.01M8 17.500V20M16 17.500V20", ""),
        "star" to Trace("M12 3.500l2.600 5.400 5.900.800-4.300 4.100 1 5.900L12 16.900l-5.200 2.800 1-5.900-4.300-4.100 5.900-.800z", ""),
        "bookmark-outline" to Trace("M7 3.500h10v17l-5-4-5 4z", ""),
        "share-variant" to Trace("M3.7 12A2.3 2.3 0 1 0 8.3 12A2.3 2.3 0 1 0 3.7 12ZM15.2 6A2.3 2.3 0 1 0 19.8 6A2.3 2.3 0 1 0 15.2 6ZM15.2 18A2.3 2.3 0 1 0 19.8 18A2.3 2.3 0 1 0 15.2 18ZM8 11l7.500-4M8 13l7.500 4", ""),
        "phone" to Trace("M6 3.500h3l1.500 4.500-2 1.500a11 11 0 0 0 6 6l1.500-2 4.500 1.500v3a2 2 0 0 1-2 2A15.500 15.500 0 0 1 4 5.500a2 2 0 0 1 2-2z", ""),
        "web" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM3.500 12h17M12 3.500c3 3 3 14 0 17M12 3.500c-3 3-3 14 0 17", ""),
        "earth" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM3.500 12h17M12 3.500c3 3 3 14 0 17M12 3.500c-3 3-3 14 0 17", ""),
        "directions" to Trace("M20 4L4 10.500l7 2.500 2.500 7z", ""),
        "navigation-variant" to Trace("M20 4L4.500 10.500l6.500 2.500 2.500 6.500z", ""),
        "plus" to Trace("M12 5v14M5 12h14", ""),
        "parking" to Trace("M8 4H16A4 4 0 0 1 20 8V16A4 4 0 0 1 16 20H8A4 4 0 0 1 4 16V8A4 4 0 0 1 8 4ZM10 16.500v-9h3a2.750 2.750 0 0 1 0 5.500h-3", ""),
        "coffee" to Trace("M4.500 9h11v5a5 5 0 0 1-5 5h-1a5 5 0 0 1-5-5zM15.500 10.500h2a2.500 2.500 0 0 1 0 5h-2M8 3v2.500M12 3v2.500", ""),
        "volume-high" to Trace("M4 9.500h3l4.500-4v13l-4.500-4H4zM15 9a4 4 0 0 1 0 6M17.500 6.500a7.500 7.500 0 0 1 0 11", ""),
        "chevron-down" to Trace("M5.500 9l6.500 6.500L18.500 9", ""),
        "chevron-right" to Trace("M9 5.500l6.500 6.500L9 18.500", ""),
        "watch" to Trace("M7 12A5 5 0 1 0 17 12A5 5 0 1 0 7 12ZM9.300 7.800L10 3.500h4l.700 4.300M9.300 16.200l.700 4.300h4l.700-4.300M12 10v2l1.500 1", ""),
        "ski" to Trace("M12.8 4.5A1.7 1.7 0 1 0 16.2 4.5A1.7 1.7 0 1 0 12.8 4.5ZM14 8l-3.500 4.500 4 2-2 4M4 18l16 3M10.500 12.500l-4.500 1M14 8l4 3", ""),
        "course-pied" to Trace("M13.3 4.5A1.7 1.7 0 1 0 16.7 4.5A1.7 1.7 0 1 0 13.3 4.5ZM8.500 10l4-2 2.500 3 3 .800M12.500 8l-1.500 5 3.500 2.500V20M11 13l-2 3.500H5.500", ""),
        "medaille" to Trace("M6.5 15A5.5 5.5 0 1 0 17.5 15A5.5 5.5 0 1 0 6.5 15ZM8 3l2.300 6.700M16 3l-2.300 6.700M10.500 15l1.500-1.500V17", ""),
        "refuge" to Trace("M3.500 11.500L12 5l8.500 6.500M6 10v9h12v-9M10.500 19v-5h3v5", ""),
        "walk" to Trace("M12 3.500v8M7 6.300a7.500 7.500 0 1 0 10 0", ""),
        "timer-sand" to Trace("M7 3h10M7 21h10M8 3v3.5c0 2 4 3.5 4 5.5s-4 3.5-4 5.5V21M16 3v3.5c0 2-4 3.5-4 5.5s4 3.5 4 5.5V21", ""),
        "alert" to Trace("M12 4l9 15.500H3zM12 10v4.500M12 17h.01", ""),
        "alert-outline" to Trace("M12 4l9 15.500H3zM12 10v4.500M12 17h.01", ""),
        "cctv" to Trace("M4.5 7.5H13.5A1.5 1.5 0 0 1 15 9V14A1.5 1.5 0 0 1 13.5 15.5H4.5A1.5 1.5 0 0 1 3 14V9A1.5 1.5 0 0 1 4.5 7.5ZM15 10l5-2.500v8L15 13M8 15.500v5M5 20.500h6", ""),
        "boom-gate" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM15.200 8.800a4.300 4.300 0 1 0 0 6.400M7.500 11h5M7.500 13.300h5", ""),
        "weather-pouring" to Trace("M7 15.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.5a4 4 0 0 1-.5 8zM8.5 18.5l-1 2.5M12.5 18.5l-1 2.5M16.5 18.5l-1 2.5", ""),
        "calendar-clock" to Trace("M6.5 5H17.5A2.5 2.5 0 0 1 20 7.5V18A2.5 2.5 0 0 1 17.5 20.5H6.5A2.5 2.5 0 0 1 4 18V7.5A2.5 2.5 0 0 1 6.5 5ZM4 10h16M8.500 3v4M15.500 3v4", ""),
    )
}
