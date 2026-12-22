#!/usr/bin/env python3
"""Fabrique IconesTrait.kt : les pictogrammes au trait de l'autoradio (croquis 172, planche J).

Usage : python3 outils/pictos_trait.py <dossier du croquis 172> [explorer|telephone]
Le croquis vit dans le dépôt privé de travail ; ce script en lit les symboles SVG (grille de 24) et écrit leurs tracés.
"""
import glob, re, sys
from xml.etree import ElementTree as ET

# Le pictogramme de l'application -> le symbole du croquis. Les autres gardent leur dessin plein.
TABLE = {
    "Meteo": "nuage", "Navigation": "c-nav", "Precedent": "c-prec", "Lecture": "lecture", "Pause": "pause", "Suivant": "suivant",
    "Telephone": "c-tel", "Musique": "note", "Radio": "c-radio", "Video": "film", "Son": "c-barres", "Plus": "grille",
    "Balai": "d-balai", "Relire": "d-relire", "Plein": "c-pompe", "Huile": "c-huile", "Filtre": "d-filtre", "FiltreAir": "d-air",
    "Controle": "d-controle", "Voiture": "c-voiture", "Vehicule": "c-voiture", "Gps": "d-cible", "Cloche": "cloche",
    "Demarrage": "d-demarrage", "Ecran": "ecran", "Liste": "d-liste", "Info": "d-info", "Horloge": "d-horloge", "Retour": "d-retour",
    "Navigateur": "d-globe", "Boutique": "d-sac", "Coche": "coche", "Fermer": "croix", "Developpeur": "d-android", "Liaison": "d-obd",
    # Les boutons de la Route guidée (TracesRoute) et les pictogrammes de la page Igor (TraceIgor).
    "Route.CHERCHER": "c-loupe", "Route.MAISON": "maison", "Route.POMPE": "c-pompe", "Route.ETAPE": "c-etape", "Route.ROUTE": "c-trajet",
    "Route.VOIX": "son", "Route.STOP": "c-stop", "Route.MICRO": "micro", "Route.EFFACER": "croix", "Route.PLUIE": "pluie",
    "Igor.Maison": "maison", "Igor.Pluie": "pluie", "Igor.Info": "d-info", "Igor.Conseil": "lampe", "Igor.Chevron": "chevron", "Igor.Lune": "lune",
    "Igor.Voix": "son", "Igor.Carburant": "c-pompe", "Igor.Trajet": "c-trajet", "Igor.Chrono": "d-horloge",
}

def n(v):
    v = round(float(v), 3)
    return str(int(v)) if v == int(v) else str(v)

def forme(e):
    t = e.tag.split('}')[-1]; a = e.attrib
    if t == "path": return a["d"]
    if t == "circle":
        cx, cy, r = float(a.get("cx", 0)), float(a.get("cy", 0)), float(a["r"])
        return f"M{n(cx - r)} {n(cy)}A{n(r)} {n(r)} 0 1 0 {n(cx + r)} {n(cy)}A{n(r)} {n(r)} 0 1 0 {n(cx - r)} {n(cy)}Z"
    if t == "rect":
        x, y, w, h = (float(a.get(k, 0)) for k in ("x", "y", "width", "height")); r = min(float(a.get("rx", a.get("ry", 0))), w / 2, h / 2)
        if r == 0: return f"M{n(x)} {n(y)}H{n(x + w)}V{n(y + h)}H{n(x)}Z"
        return (f"M{n(x + r)} {n(y)}H{n(x + w - r)}A{n(r)} {n(r)} 0 0 1 {n(x + w)} {n(y + r)}V{n(y + h - r)}A{n(r)} {n(r)} 0 0 1 {n(x + w - r)} {n(y + h)}"
                f"H{n(x + r)}A{n(r)} {n(r)} 0 0 1 {n(x)} {n(y + h - r)}V{n(y + r)}A{n(r)} {n(r)} 0 0 1 {n(x + r)} {n(y)}Z")
    if t == "line": return f"M{n(a['x1'])} {n(a['y1'])}L{n(a['x2'])} {n(a['y2'])}"
    if t in ("polyline", "polygon"):
        p = re.findall(r"-?\d*\.?\d+", a["points"]); d = "M" + "L".join(f"{n(p[i])} {n(p[i + 1])}" for i in range(0, len(p) - 1, 2))
        return d + ("Z" if t == "polygon" else "")
    raise SystemExit(f"forme inconnue : {t}")

def lis(dossier):
    sym = {}
    for f in sorted(glob.glob(dossier + "/icones.html") + glob.glob(dossier + "/sections/*.html")):
        for m in re.finditer(r'<symbol id="([a-z0-9-]+)"[^>]*>(.*?)</symbol>', open(f, encoding="utf-8").read(), re.S):
            sym.setdefault(m.group(1), m.group(2))
    return sym

# Explorer et Igor Sport : le nom du pictogramme (Pictos.kt) -> le symbole du croquis. Les épingles de la carte ne changent pas.
EXPLORER = {
    "gas-station": "e-pompe", "fuel": "e-pompe", "map-marker-outline": "e-lieu", "map-marker": "e-lieu", "layers-outline": "e-calques",
    "map-marker-path": "e-trajet", "compass-outline": "boussole", "crosshairs-gps": "e-cible", "magnify": "e-loupe", "home-outline": "maison",
    "hiking": "e-rando", "terrain": "e-mont", "close": "croix", "check": "coche", "car": "e-auto", "bike": "e-velo", "bus": "bus",
    "star": "e-etoile", "bookmark-outline": "e-signet", "share-variant": "e-partage", "phone": "e-appel", "web": "e-globe", "earth": "e-globe",
    "directions": "e-nav", "navigation-variant": "c-nav", "plus": "plus", "parking": "e-parking", "coffee": "e-cafe", "volume-high": "son",
    "chevron-down": "e-bas", "chevron-right": "chevron", "watch": "g-montre", "ski": "g-ski", "course-pied": "g-course", "medaille": "g-med",
    "refuge": "g-abri", "walk": "e-rando", "timer-sand": "sablier", "alert": "f-alerte", "alert-outline": "f-alerte", "cctv": "f-radar",
    "boom-gate": "f-peage", "weather-pouring": "pluie", "calendar-clock": "agenda",
    # Les calques, les douze catégories et les fiches (planche E), la frise et le guidage (planche F).
    "traffic-light": "e-feu", "image-multiple": "e-photo", "source-branch": "e-carref", "subway-variant": "bus",
    "silverware-fork-knife": "e-couverts", "ev-station": "e-borne", "pill": "e-pharma", "cart": "e-caddie", "human-male-female": "e-wc",
    "bed": "e-lit", "binoculars": "e-jumelles", "heart": "e-coeur", "heart-outline": "e-coeur", "briefcase": "e-mallette",
    "clock-outline": "e-horloge", "tree": "e-arbre", "baguette": "e-pain", "pillar": "e-musee", "home": "maison",
    "flag-checkered": "f-drapeau", "flag-variant": "f-drapeau", "arrow-right": "e-fleche",
}

# Le téléphone et la tablette : le nom de l'icône que donne le site (« mdi:… », sans le préfixe) -> le symbole du croquis.
TELEPHONE = {
    "lightbulb": "lampe", "lightbulb-outline": "lampe", "lightbulb-group": "lampe", "ceiling-light": "lampe", "lamp": "lampe", "floor-lamp": "lampe",
    "window-shutter": "volet", "window-shutter-open": "volet", "blinds": "volet", "roller-shade": "volet",
    "speaker": "enceinte", "speaker-wireless": "enceinte", "cast-audio": "enceinte", "fan": "ventilo",
    "television": "ecran", "television-play": "ecran", "monitor": "ecran", "projector": "ecran",
    "home": "maison", "home-outline": "maison", "thermometer": "thermo", "robot-vacuum": "aspi",
    "music": "note", "music-note": "note", "bell": "cloche", "bell-outline": "cloche", "movie-open": "film", "movie": "film",
    "pause": "pause", "play": "lecture", "skip-next": "suivant", "skip-previous": "c-prec", "stop": "c-stop", "radio": "c-radio",
    "magnify": "e-loupe", "calendar": "agenda", "microphone": "micro", "alarm": "reveil",
    "weather-sunny": "soleil", "weather-cloudy": "nuage", "weather-rainy": "pluie", "weather-pouring": "pluie", "weather-night": "lune",
    "bus": "bus", "walk": "marche", "close": "croix", "plus": "plus", "minus": "moins", "check": "coche", "chevron-right": "chevron",
    "apps": "grille", "volume-high": "son", "compass": "boussole", "compass-outline": "boussole", "map-marker": "e-lieu",
}

def traces(table, sym):
    lignes = []
    for nom, s in table.items():
        if s not in sym: raise SystemExit(f"symbole absent du croquis : {s}")
        trait, plein = [], []
        for e in ET.fromstring("<g>" + sym[s] + "</g>").iter():
            if e.tag == "g": continue
            if e.attrib.get("transform") or e.attrib.get("opacity"): raise SystemExit(f"{s} : attribut non géré")
            (plein if e.attrib.get("fill") == "currentColor" else trait).append(forme(e))
        lignes.append(f'        "{nom}" to Trace("{"".join(trait)}", "{"".join(plein)}"),')
    return "\n".join(lignes)

def main():
    sym = lis(sys.argv[1])
    if len(sys.argv) > 2 and sys.argv[2] == "explorer":
        print("""package work.igor.explorer.ecrans.ui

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
""" + traces(EXPLORER, sym) + """
    )
}""")
        return
    if len(sys.argv) > 2 and sys.argv[2] == "telephone":
        print("""package work.igor.telephone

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
""" + traces(TELEPHONE, sym) + """
    )

    /** Le dessin au trait de l'icône [nom] (« mdi:lightbulb » ou « lightbulb »), s'il existe. */
    fun de(nom: String?): Trace? = nom?.removePrefix("mdi:")?.let(TRACES::get)
}""")
        return
    lignes = [traces(TABLE, sym)]
    print("""package work.igor.voiture.ecrans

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
""" + "\n".join(lignes) + """
    )
}""")

main()
