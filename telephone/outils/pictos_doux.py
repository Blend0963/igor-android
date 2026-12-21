#!/usr/bin/env python3
"""Les pictogrammes du ciel, famille « Doux » (croquis 166, choix du 21 décembre 2026), en données Kotlin.

Android ne lit pas le SVG : ce script lit les fichiers riches et mini du croquis (`svg/doux/*.svg` et
`svg/doux/mini/*.svg`, 64 × 64) et écrit `PictosDouxDonnees.kt` : des cercles et des chemins, leurs dégradés (en
fractions de la boîte de la forme, comme `objectBoundingBox`), leurs traits et opacités. Les animations ne sont pas
reprises (le téléphone et le widget restent immobiles).

Usage : python3 -I pictos_doux.py <dossier svg/doux du croquis 166> <fichier Kotlin à écrire>
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

NS = "{http://www.w3.org/2000/svg}"

# Le fichier du croquis → la sorte de ciel du téléphone (SorteCiel).
SORTES = {
    "soleil": "SOLEIL", "lune": "LUNE", "peu": "PEU_NUAGEUX", "peu-nuit": "PEU_NUAGEUX_NUIT", "nuage": "NUAGE",
    "brouillard": "BROUILLARD", "bruine": "BRUINE", "pluie": "PLUIE", "forte": "FORTE_PLUIE", "pluie-neige": "PLUIE_NEIGE",
    "neige": "NEIGE", "grele": "GRELE", "orage": "ORAGE", "vent": "VENT",
}


def couleur(v):
    """`var(--ciel-x, #ABCDEF)` ou `#ABCDEF` → 0xRRGGBB ; None pour `none`."""
    v = v.strip()
    m = re.search(r"#([0-9A-Fa-f]{6})", v)
    if m:
        return int(m.group(1), 16)
    if v == "none":
        return None
    raise ValueError(f"couleur inconnue : {v}")


def style(el):
    s = {}
    for k in ("fill", "stroke", "stroke-width", "stroke-opacity", "fill-opacity", "opacity", "transform"):
        if el.get(k) is not None:
            s[k] = el.get(k)
    for decl in (el.get("style") or "").split(";"):
        if ":" in decl:
            k, v = decl.split(":", 1)
            s[k.strip()] = v.strip()
    return s


def transfo(t, base):
    """translate(x,y) et scale(k) seulement, composés à [base] (tx, ty, k)."""
    tx, ty, k = base
    for nom, args in re.findall(r"(translate|scale)\(([^)]*)\)", t or ""):
        n = [float(a) for a in re.split(r"[ ,]+", args.strip()) if a]
        if nom == "translate":
            tx, ty = tx + k * n[0], ty + k * (n[1] if len(n) > 1 else 0)
        else:
            k = k * n[0]
    return tx, ty, k


def degrades(defs):
    d = {}
    for g in defs:
        tag = g.tag.replace(NS, "")
        arrets = []
        for st in g:
            s = style(st)
            c = couleur(s["stop-color"])
            a = float(s.get("stop-opacity", "1"))
            arrets.append((float(st.get("offset")), c, a))
        if tag == "linearGradient":
            d[g.get("id")] = ("Lineaire", [float(g.get(k, dv)) for k, dv in (("x1", 0), ("y1", 0), ("x2", 1), ("y2", 0))], arrets)
        else:
            d[g.get("id")] = ("Radiale", [float(g.get(k, dv)) for k, dv in (("cx", .5), ("cy", .5), ("r", .5))], arrets)
    return d


def f(x):
    s = f"{x:.4f}".rstrip("0").rstrip(".")
    return (s if s not in ("-0", "") else "0") + "f"


def argb(c, a):
    return f"0x{round(a * 255):02X}{c:06X}L"


def peinture(v, alpha, grads):
    if v is None or v == "none":
        return None
    m = re.match(r"url\(#([^)]+)\)", v)
    if m:
        sorte, geo, arrets = grads[m.group(1)]
        a = ", ".join(f"ArretDoux({f(o)}, {argb(c, al * alpha)})" for o, c, al in arrets)
        return f"PeintureDoux.{sorte}({', '.join(f(x) for x in geo)}, listOf({a}))"
    c = couleur(v)
    return None if c is None else f"PeintureDoux.Uni({argb(c, alpha)})"


def formes(racine, grads):
    sortie = []

    def visite(el, base, opacite):
        tag = el.tag.replace(NS, "")
        s = style(el)
        t = transfo(s.get("transform"), base)
        op = opacite * float(s.get("opacity", "1"))
        if tag == "g":
            for e in el:
                visite(e, t, op)
            return
        if tag == "circle":
            trace = f"TraceDoux.Cercle({f(float(el.get('cx')))}, {f(float(el.get('cy')))}, {f(float(el.get('r')))})"
        elif tag == "path":
            trace = f'TraceDoux.Chemin("{el.get("d")}")'
        elif tag in ("style", "defs", "title"):
            return
        else:
            raise ValueError(f"élément non repris : {tag}")
        rem = peinture(s.get("fill", "#000000" if "fill" not in s else s["fill"]), float(s.get("fill-opacity", "1")), grads)
        tr = peinture(s.get("stroke"), float(s.get("stroke-opacity", "1")), grads)
        ep = float(s.get("stroke-width", "1")) if tr else 0.0
        champs = [trace]
        champs.append(f"remplissage = {rem}" if rem else "remplissage = null")
        if tr:
            champs += [f"trait = {tr}", f"epaisseur = {f(ep)}"]
        if op != 1:
            champs.append(f"opacite = {f(op)}")
        if t != (0.0, 0.0, 1.0):
            champs.append(f"tx = {f(t[0])}, ty = {f(t[1])}, echelle = {f(t[2])}")
        sortie.append(f"FormeDoux({', '.join(champs)})")

    for el in racine:
        visite(el, (0.0, 0.0, 1.0), 1.0)
    return sortie


def lis(fichier):
    racine = ET.parse(fichier).getroot()
    defs = racine.find(NS + "defs")
    grads = degrades(defs)
    return formes([e for e in racine if e.tag not in (NS + "defs", NS + "style")], grads)


def main():
    dossier, cible = Path(sys.argv[1]), Path(sys.argv[2])
    lignes = [
        "package work.igor.telephone.meteo",
        "",
        "// Fabriqué par telephone/outils/pictos_doux.py depuis le croquis 166 (famille « Doux », svg/doux et svg/doux/mini) :",
        "// ne pas modifier à la main. Repère 64 × 64, couleurs du fond sombre.",
        "internal object PictosDouxDonnees {",
    ]
    for nom, variante in (("riches", dossier), ("minis", dossier / "mini")):
        lignes.append(f"    val {nom}: Map<SorteCiel, List<FormeDoux>> = mapOf(")
        for fichier, sorte in SORTES.items():
            fs = lis(variante / f"{fichier}.svg")
            lignes.append(f"        SorteCiel.{sorte} to listOf(")
            lignes += [f"            {x}," for x in fs]
            lignes.append("        ),")
        lignes.append("    )")
    lignes.append("}")
    cible.write_text("\n".join(lignes) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
