package work.igor.voiture.ecrans

/*
 * Les pictogrammes au trait de l'autoradio (croquis 172, planche J) : dessins d'Igor, grille de 24, trait de 1,9 aux
 * bouts ronds. FABRIQUÉ par outils/pictos_trait.py depuis le croquis : ne pas modifier à la main.
 * Un pictogramme absent d'ici garde son dessin plein (Icones.kt).
 */
object IconesTrait {
    /** [trait] : ce qui se trace ; [plein] : les petits aplats (un point, un bouton), remplis. */
    class Trace(val trait: String, val plein: String)

    const val LARGEUR = 1.9f

    val TRACES: Map<String, Trace> = mapOf(
        "Meteo" to Trace("M7 18.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 10.5a4 4 0 0 1-.5 8z", ""),
        "Navigation" to Trace("M20 4L4.500 10.500l6.500 2.500 2.500 6.500z", ""),
        "Precedent" to Trace("M18 6v12l-9-6zM6 6v12", ""),
        "Lecture" to Trace("M8 5.500v13l10.500-6.500z", ""),
        "Pause" to Trace("M8.500 5.500v13M15.500 5.500v13", ""),
        "Suivant" to Trace("M6 6v12l9-6zM18 6v12", ""),
        "Telephone" to Trace("M6.5 3.5h3l1.5 4-2 1.500a11 11 0 0 0 6 6l1.500-2 4 1.500v3a2 2 0 0 1-2 2A15.500 15.500 0 0 1 4.500 5.500a2 2 0 0 1 2-2z", ""),
        "Musique" to Trace("M9 18V5.500l10-2V16M4 18A2.5 2.5 0 1 0 9 18A2.5 2.5 0 1 0 4 18ZM14 16A2.5 2.5 0 1 0 19 16A2.5 2.5 0 1 0 14 16Z", ""),
        "Radio" to Trace("M5.5 8H18.5A2.5 2.5 0 0 1 21 10.5V17.5A2.5 2.5 0 0 1 18.5 20H5.5A2.5 2.5 0 0 1 3 17.5V10.5A2.5 2.5 0 0 1 5.5 8ZM7 8l9-4.500M14 12.500h4M14 15.500h4M6 14A2.5 2.5 0 1 0 11 14A2.5 2.5 0 1 0 6 14Z", ""),
        "Video" to Trace("M5.5 5H18.5A2 2 0 0 1 20.5 7V17A2 2 0 0 1 18.5 19H5.5A2 2 0 0 1 3.5 17V7A2 2 0 0 1 5.5 5ZM10 9.500v5l4.500-2.500z", ""),
        "Son" to Trace("M6 19v-6M12 19V5M18 19v-9", ""),
        "Plus" to Trace("M5.5 4H9A1.5 1.5 0 0 1 10.5 5.5V9A1.5 1.5 0 0 1 9 10.5H5.5A1.5 1.5 0 0 1 4 9V5.5A1.5 1.5 0 0 1 5.5 4ZM15 4H18.5A1.5 1.5 0 0 1 20 5.5V9A1.5 1.5 0 0 1 18.5 10.5H15A1.5 1.5 0 0 1 13.5 9V5.5A1.5 1.5 0 0 1 15 4ZM5.5 13.5H9A1.5 1.5 0 0 1 10.5 15V18.5A1.5 1.5 0 0 1 9 20H5.5A1.5 1.5 0 0 1 4 18.5V15A1.5 1.5 0 0 1 5.5 13.5ZM15 13.5H18.5A1.5 1.5 0 0 1 20 15V18.5A1.5 1.5 0 0 1 18.5 20H15A1.5 1.5 0 0 1 13.5 18.5V15A1.5 1.5 0 0 1 15 13.5Z", ""),
        "Balai" to Trace("M19.500 4.500l-7 7M9.500 10.500l4 4-3 5.500H5l-1.500-3zM7 15l2 2", ""),
        "Relire" to Trace("M19.500 12a7.500 7.500 0 1 1-2.200-5.300L19.500 9M19.500 4.500V9H15", ""),
        "Plein" to Trace("M5 20V6a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2v14M3.500 20h12M7.500 8h4v3h-4zM14 11h1.500a1.500 1.500 0 0 1 1.500 1.500V16a1.500 1.500 0 0 0 3 0V8.500L18 6", ""),
        "Huile" to Trace("M3.500 12.500h3.500l2-2h6l5.500-2.500-3 7H7.500l-4-1zM9 10.500V8h4M20.500 15.500c.700 1 1 1.600 1 2.200a1 1 0 0 1-2 0c0-.600.300-1.200 1-2.200z", ""),
        "Filtre" to Trace("M4 5h16l-6 7.500V19l-4-2v-4.500z", ""),
        "FiltreAir" to Trace("M4 8h11a2.500 2.500 0 1 0-2.500-2.500M4 12h15a2.500 2.500 0 1 1-2.500 2.500M4 16h8a2.500 2.500 0 1 1-2.500 2.500", ""),
        "Controle" to Trace("M7 4.5H17A2 2 0 0 1 19 6.5V18.5A2 2 0 0 1 17 20.5H7A2 2 0 0 1 5 18.5V6.5A2 2 0 0 1 7 4.5ZM9 4.500V3h6v1.500M9 13l2.200 2.200L15 11.500", ""),
        "Voiture" to Trace("M5 17v-4l1.500-4h11L19 13v4M5 17h14M6.500 17v2M17.500 17v2M8 13.500h.01M16 13.500h.01", ""),
        "Vehicule" to Trace("M5 17v-4l1.500-4h11L19 13v4M5 17h14M6.500 17v2M17.500 17v2M8 13.500h.01M16 13.500h.01", ""),
        "Gps" to Trace("M5.5 12A6.5 6.5 0 1 0 18.5 12A6.5 6.5 0 1 0 5.5 12ZM9.8 12A2.2 2.2 0 1 0 14.2 12A2.2 2.2 0 1 0 9.8 12ZM12 2.500v3M12 18.500v3M2.500 12h3M18.500 12h3", ""),
        "Cloche" to Trace("M6 16.500V11a6 6 0 0 1 12 0v5.500l1.500 2h-15zM10 21h4", ""),
        "Demarrage" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM10 8.500v7l5.500-3.500z", ""),
        "Ecran" to Trace("M5 4.5H19A2 2 0 0 1 21 6.5V14.5A2 2 0 0 1 19 16.5H5A2 2 0 0 1 3 14.5V6.5A2 2 0 0 1 5 4.5ZM8.5 20h7", ""),
        "Liste" to Trace("M9 6.500h11M9 12h11M9 17.500h11M4.500 6.500h.01M4.500 12h.01M4.500 17.500h.01", ""),
        "Info" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM12 11v5.500M12 7.800h.01", ""),
        "Horloge" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM12 7.500V12l3 2", ""),
        "Retour" to Trace("M19 12H5M11 6l-6 6 6 6", ""),
        "Navigateur" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM3.500 12h17M12 3.500c3 3 3 14 0 17M12 3.500c-3 3-3 14 0 17", ""),
        "Boutique" to Trace("M5.500 8h13l1 12h-15zM9 8V6.500a3 3 0 0 1 6 0V8", ""),
        "Coche" to Trace("M5 12.500l4.500 4.500L19 7.500", ""),
        "Fermer" to Trace("M6 6l12 12M18 6L6 18", ""),
        "Developpeur" to Trace("M9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12ZM12 3l1.500 2.600 3-.300.900 2.900 2.600 1.500-1.200 2.300 1.200 2.300-2.600 1.500-.900 2.900-3-.300L12 21l-1.500-2.600-3 .300-.900-2.900L4 14.300 5.200 12 4 9.700l2.600-1.500.900-2.900 3 .300z", ""),
        "Liaison" to Trace("M5 19v-4l1.500-4h11L19 15v4M5 19h14M8 15.500h.01M16 15.500h.01M9 7.500a4.500 4.500 0 0 1 6 0M6.500 5a8 8 0 0 1 11 0", ""),
        "Reglages" to Trace("M9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12ZM5 12A7 7 0 1 0 19 12A7 7 0 1 0 5 12ZM12 2.500V5M12 19v2.500M2.500 12H5M19 12h2.500M5.300 5.300l1.700 1.700M17 17l1.700 1.700M5.300 18.700L7 17M17 7l1.700-1.700", ""),
        "Distribution" to Trace("M9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12ZM5 12A7 7 0 1 0 19 12A7 7 0 1 0 5 12ZM12 2.500V5M12 19v2.500M2.500 12H5M19 12h2.500M5.300 5.300l1.700 1.700M17 17l1.700 1.700M5.300 18.700L7 17M17 7l1.700-1.700", ""),
        "Boussole" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM15.500 8.500l-2 5-5 2 2-5z", ""),
        "Route.CHERCHER" to Trace("M4.5 10.5A6 6 0 1 0 16.5 10.5A6 6 0 1 0 4.5 10.5ZM15 15l5 5", ""),
        "Route.MAISON" to Trace("M4 11l8-7 8 7v8.500a1 1 0 0 1-1 1h-4.500v-6h-5v6H5a1 1 0 0 1-1-1z", ""),
        "Route.POMPE" to Trace("M5 20V6a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2v14M3.500 20h12M7.500 8h4v3h-4zM14 11h1.500a1.500 1.500 0 0 1 1.500 1.500V16a1.500 1.500 0 0 0 3 0V8.500L18 6", ""),
        "Route.ETAPE" to Trace("M12 21s-6-5.500-6-10.500a6 6 0 0 1 12 0c0 5-6 10.500-6 10.500zM12 8v5M9.500 10.500h5", ""),
        "Route.ROUTE" to Trace("M8 4L5 20M16 4l3 16M12 5v2.500M12 10.500v3M12 16.500v3", ""),
        "Route.VOIX" to Trace("M4 9.500h3l4.500-4v13l-4.500-4H4zM15 9a4 4 0 0 1 0 6M17.500 6.500a7.500 7.500 0 0 1 0 11", ""),
        "Route.STOP" to Trace("M8.5 6.5H15.5A2 2 0 0 1 17.5 8.5V15.5A2 2 0 0 1 15.5 17.5H8.5A2 2 0 0 1 6.5 15.5V8.5A2 2 0 0 1 8.5 6.5Z", ""),
        "Route.MICRO" to Trace("M12 3H12A3 3 0 0 1 15 6V11A3 3 0 0 1 12 14H12A3 3 0 0 1 9 11V6A3 3 0 0 1 12 3ZM5.500 11.500a6.500 6.500 0 0 0 13 0M12 18v3", ""),
        "Route.EFFACER" to Trace("M6 6l12 12M18 6L6 18", ""),
        "Route.PLUIE" to Trace("M7 15.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.5a4 4 0 0 1-.5 8zM8.5 18.5l-1 2.5M12.5 18.5l-1 2.5M16.5 18.5l-1 2.5", ""),
        "Igor.Maison" to Trace("M4 11l8-7 8 7v8.500a1 1 0 0 1-1 1h-4.500v-6h-5v6H5a1 1 0 0 1-1-1z", ""),
        "Igor.Pluie" to Trace("M7 15.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.5a4 4 0 0 1-.5 8zM8.5 18.5l-1 2.5M12.5 18.5l-1 2.5M16.5 18.5l-1 2.5", ""),
        "Igor.Info" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM12 11v5.500M12 7.800h.01", ""),
        "Igor.Conseil" to Trace("M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.7.6 1.1 1.3 1.1 2.2h5c0-.9.4-1.6 1.1-2.2A6 6 0 0 0 12 3z", ""),
        "Igor.Chevron" to Trace("M9 5.500l6.500 6.500L9 18.500", ""),
        "Igor.Lune" to Trace("M20 14.2A8 8 0 0 1 9.8 4a8 8 0 1 0 10.2 10.2z", ""),
        "Igor.Voix" to Trace("M4 9.500h3l4.500-4v13l-4.500-4H4zM15 9a4 4 0 0 1 0 6M17.500 6.500a7.500 7.500 0 0 1 0 11", ""),
        "Igor.Carburant" to Trace("M5 20V6a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2v14M3.500 20h12M7.500 8h4v3h-4zM14 11h1.500a1.500 1.500 0 0 1 1.500 1.500V16a1.500 1.500 0 0 0 3 0V8.500L18 6", ""),
        "Igor.Trajet" to Trace("M8 4L5 20M16 4l3 16M12 5v2.500M12 10.500v3M12 16.500v3", ""),
        "Igor.Chrono" to Trace("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM12 7.500V12l3 2", ""),
    )
}
