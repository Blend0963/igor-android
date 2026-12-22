#!/usr/bin/env python3
"""Fabrique IconesTrait.kt : les pictogrammes au trait de l'autoradio (croquis 172, planche J).

Usage : python3 outils/pictos_trait.py <dossier du croquis 172>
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

def main():
    sym = lis(sys.argv[1]); lignes = []
    for nom, s in TABLE.items():
        if s not in sym: raise SystemExit(f"symbole absent du croquis : {s}")
        trait, plein = [], []
        for e in ET.fromstring("<g>" + sym[s] + "</g>").iter():
            if e.tag == "g": continue
            if e.attrib.get("transform") or e.attrib.get("opacity"): raise SystemExit(f"{s} : attribut non géré")
            (plein if e.attrib.get("fill") == "currentColor" else trait).append(forme(e))
        lignes.append(f'        "{nom}" to Trace("{"".join(trait)}", "{"".join(plein)}"),')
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
