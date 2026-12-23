package work.igor.explorer.ecrans.sport

/*
 * Les pictogrammes au trait d'Igor Sport (croquis 172, planches G et H) : dessins d'Igor, grille de 24, trait de 1,9
 * aux bouts ronds. FABRIQUÉ par outils/pictos_trait.py (mode « sport ») depuis le croquis : ne pas modifier à la main.
 * Un pictogramme absent d'ici garde le dessin d'Explorer (Picto).
 */
internal object PictosSportTrait {
    const val LARGEUR = 1.9f

    /** Le nom du pictogramme -> ce qui se trace. */
    val TRACES: Map<String, String> = mapOf(
        "home-outline" to "M4 11l8-7 8 7v8.500a1 1 0 0 1 -1 1h-4.500v-6h-5v6H5a1 1 0 0 1 -1 -1z",
        "terrain" to "M2.500 19L9 8l4 6.500 2.500-3.500L21.500 19z",
        "history" to "M4 12a8 8 0 1 0 2.500 -5.800L4 8.500M4 4.500v4h4M12 8v4.300l2.800 1.700",
        "tshirt-crew" to "M8 4L3 7l2 4 2-1v10h10V10l2 1 2-4-5-3a4 4 0 0 1 -8 0z",
        "tshirt-crew-outline" to "M8 4L3 7l2 4 2-1v10h10V10l2 1 2-4-5-3a4 4 0 0 1 -8 0z",
        "medaille" to "M6.5 15A5.5 5.5 0 1 0 17.5 15A5.5 5.5 0 1 0 6.5 15ZM8 3l2.300 6.700M16 3l-2.300 6.700M10.500 15l1.500-1.500V17",
        "course-pied" to "M13.3 4.5A1.7 1.7 0 1 0 16.7 4.5A1.7 1.7 0 1 0 13.3 4.5ZM8.500 10l4-2 2.500 3 3 .800M12.500 8l-1.500 5 3.500 2.500V20M11 13l-2 3.500H5.500",
        "hiking" to "M9.3 4.5A1.7 1.7 0 1 0 12.7 4.5A1.7 1.7 0 1 0 9.3 4.5ZM11 8v6l-2.500 6M11 14l3 2.500V20M11 9.500l3.500 2.500M18 9v11M8 9.500v4",
        "bike" to "M2.5 16A3.5 3.5 0 1 0 9.5 16A3.5 3.5 0 1 0 2.5 16ZM14.5 16A3.5 3.5 0 1 0 21.5 16A3.5 3.5 0 1 0 14.5 16ZM6 16l4-7h5l3 7M10 9l2.500 7M8.500 6.500h2.500M14 6.500h2.500L15 9",
        "ski" to "M12.8 4.5A1.7 1.7 0 1 0 16.2 4.5A1.7 1.7 0 1 0 12.8 4.5ZM14 8l-3.500 4.500 4 2-2 4M4 18l16 3M10.500 12.500l-4.500 1M14 8l4 3",
        "ski-cross-country" to "M10.3 4.5A1.7 1.7 0 1 0 13.7 4.5A1.7 1.7 0 1 0 10.3 4.5ZM12 8v6l-3 5M12 14l3.500 5M3 20h18M12 10l5 1.500M18.500 8v11M6.500 11v8M12 10l-5.500 2",
        "walk" to "M10.8 4.5A1.7 1.7 0 1 0 14.2 4.5A1.7 1.7 0 1 0 10.8 4.5ZM12.500 8l-1 6 3 2.500 1 3.500M11.500 14l-2.500 6M12.500 9l-3.500 2v3M12.500 9l3.500 3h2",
        "shoe-sneaker" to "M3 17v-6l3.500 1.500L9.500 8l3 4.500 5.500 2c2 .700 3 1.500 3 2.500H3zM3 20h18",
        "watch" to "M7 12A5 5 0 1 0 17 12A5 5 0 1 0 7 12ZM9.300 7.800L10 3.500h4l.700 4.300M9.300 16.200l.700 4.300h4l.700-4.300M12 10v2l1.500 1",
        "bag-personal-outline" to "M7 9.500a5 5 0 0 1 10 0V18a2 2 0 0 1 -2 2H9a2 2 0 0 1 -2 -2zM9.500 5.500V5a2.500 2.500 0 0 1 5 0v.500M9.500 14h5v3h-5z",
        "magnify" to "M5 11A6 6 0 1 0 17 11A6 6 0 1 0 5 11ZM20 20l-4.500-4.500",
        "crosshairs-gps" to "M6 12A6 6 0 1 0 18 12A6 6 0 1 0 6 12ZM10.5 12A1.5 1.5 0 1 0 13.5 12A1.5 1.5 0 1 0 10.5 12ZM12 3v3M12 18v3M3 12h3M18 12h3",
        "star" to "M12 3.500l2.600 5.300 5.900.900-4.300 4.100 1 5.800-5.200-2.800-5.200 2.800 1-5.800-4.300-4.100 5.900-.900z",
        "alerte" to "M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM12 7.500v5.500M12 16.300v.200",
        "coeur" to "M12 20s-7.500-4.600-7.500-10A4.300 4.300 0 0 1 12 7.500 4.300 4.300 0 0 1 19.500 10c0 5.400-7.500 10-7.500 10z",
        "dots-horizontal" to "M6 12h.100M12 12h.100M18 12h.100",
        // Le kayak : la coque, le pagayeur et sa pagaie, au trait comme les autres disciplines.
        "kayak" to "M2.5 16.5c3.200 1.700 6.300 2.500 9.500 2.500s6.300-.800 9.500-2.500M10.300 7A1.700 1.700 0 1 0 13.700 7A1.700 1.700 0 1 0 10.300 7ZM12 10.500v5M5.500 7.500l13 8",
        "monte" to "M6 18L18 6M9.500 6H18v8.500",
        "refuge" to "M3.500 11.500L12 5l8.500 6.500M6 10v9h12v-9M10.500 19v-5h3v5",
        "goutte" to "M12 3.500s6 6.200 6 10.500a6 6 0 0 1 -12 0c0-4.300 6-10.500 6-10.500z",
        "jouer" to "M8 5.500v13l10.500-6.500z",
        "chevron-right" to "M9 5l7 7-7 7",
        "chevron-left" to "M15 5l-7 7 7 7",
        "fleche" to "M4 12h15M13 6l6 6-6 6",
        "soleil" to "M8 12A4 4 0 1 0 16 12A4 4 0 1 0 8 12ZM12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4",
        "compass-outline" to "M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM15.500 8.500l-2 5-5 2 2-5z",
        "check" to "M5 12.500l4.500 4.500L19 7.500",
        "x" to "M6 6l12 12M18 6L6 18",
        "boucle" to "M19.500 12a7.500 7.500 0 1 1 -2.200 -5.300M19.500 3.500v4.200h-4.200",
        "plus" to "M12 5v14M5 12h14",
        "minus" to "M5 12h14",
        "col" to "M2.500 19L9 8l4 6.500 2.500-3.500L21.500 19z",
    )
}
