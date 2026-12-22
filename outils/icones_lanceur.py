#!/usr/bin/env python3
"""Fabrique les icônes de lanceur (croquis 173, famille A « verre fumé ») : python3 outils/icones_lanceur.py

L'œil d'Igor est le même partout et il est le seul rouge ; un signe ivoire au trait dit quelle application c'est.
Chaque icône : un premier plan en couleurs, sa version à une couleur (icônes à thème), sur le fond de verre fumé.
"""
import pathlib
RACINE = pathlib.Path(__file__).resolve().parent.parent
ROUGE, IVOIRE, BLANC = "#FFE5323B", "#FFECE7DE", "#FFFFFFFF"
TETE = '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'

def cercle(x, y, r): return f"M{x},{y - r:g}a{r:g},{r:g} 0 1,0 0.01,0z"
def trait(d, couleur, w): return f'    <path android:strokeColor="{couleur}" android:strokeWidth="{w:g}" android:strokeLineCap="round" android:strokeLineJoin="round" android:fillColor="#00000000"\n        android:pathData="{d}" />\n'
def plein(d, couleur): return f'    <path android:fillColor="{couleur}" android:pathData="{d}" />\n'
def oeil(x, y, r, c): return trait(cercle(x, y, r), c, round(r * .34, 2)) + plein(cercle(x, y, round(r * .44, 2)), c)

def signe(app, t, o):
    """t : couleur du signe ; o : couleur de l'œil (les deux blanches pour l'icône à thème)."""
    if app == "igor": return oeil(54, 54, 19.65, o)
    if app == "discussions":
        return trait("M35,29h38a10,10 0 0,1 10,10v22a10,10 0 0,1 -10,10H51L38,82V71h-3a10,10 0 0,1 -10,-10V39a10,10 0 0,1 10,-10z", t, 5) + oeil(54, 50, 10.5, o)
    if app == "explorer":
        return trait("M54,80C44,67 34.5,57 34.5,44a19.5,19.5 0 1,1 39,0c0,13 -9.5,23 -19.5,36z", o, 6.4) + plein(cercle(54, 44, 8.2), o) + trait("M41,87h26", t, 5)
    if app == "sport":  # l'œil se lève derrière le sommet : il est coupé un peu au-dessus de la ligne de crête
        return ('    <group>\n        <clip-path android:pathData="M0,0H108V74L86,74L61,43L52,56L43,45L22,74L0,74z" />\n' + oeil(54, 43, 17, o) + "    </group>\n"
                + trait("M22,82L43,54l9,11 9,-13 25,30", t, 5.4))
    if app == "connect":
        return trait("M44,30l2.5,-9h15l2.5,9M44,78l2.5,9h15l2.5,-9", t, 5) + oeil(54, 54, 19.65, o)
    if app == "liaison":
        return trait(cercle(68, 54, 16), t, 5) + oeil(43, 54, 16, o)
    raise ValueError(app)

FOND = '''<!-- Le fond des icônes (croquis 173, A) : le verre fumé du thème, un halo rouge discret en haut à gauche. Fabriqué par outils/icones_lanceur.py. -->
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item><shape><gradient android:angle="270" android:startColor="#FF2B2D31" android:endColor="#FF101112" /></shape></item>
    <item><shape><gradient android:type="radial" android:centerX="0.2" android:centerY="0.08" android:gradientRadius="70dp"
        android:startColor="#4DE5323B" android:endColor="#00E5323B" /></shape></item>
</layer-list>
'''
# module, nom du mipmap, premier plan, une couleur, application, commentaire
ICONES = [
    ("telephone", "ic_launcher", "ic_launcher_oeil", "ic_launcher_mono", "igor", "Igor : l'œil seul"),
    ("telephone", "ic_discussions", "ic_discussions_bulle", "ic_discussions_mono", "discussions", "Discussions : l'œil dans une bulle"),
    ("explorer", "ic_explorer", "ic_explorer_carte", "ic_explorer_mono", "explorer", "Explorer : l'œil est la tête d'une épingle posée"),
    ("explorer", "ic_igor_sport", "ic_igor_sport_flamme", "ic_igor_sport_mono", "sport", "Igor Sport : l'œil se lève derrière un sommet"),
    ("connect", "ic_launcher", "ic_launcher_oeil", "ic_launcher_mono", "connect", "Igor Connect : l'œil est le cadran d'une montre"),
    ("liaison", "ic_launcher", "ic_launcher_oeil", "ic_launcher_mono", "liaison", "Igor Liaison : l'œil et un anneau liés"),
]
def ecrire(chemin, texte): chemin.parent.mkdir(parents=True, exist_ok=True); chemin.write_text(texte, encoding="utf-8")
def fabriquer():
    for module, mipmap, plan, mono, app, note in ICONES:
        res = RACINE / module / "src/main/res"
        ecrire(res / "drawable/ic_fond_verre.xml", FOND)
        ecrire(res / f"drawable/{plan}.xml", f"<!-- {note} (croquis 173, A ; 108 dp, zone sûre de 66 dp). Fabriqué par outils/icones_lanceur.py. -->\n{TETE}{signe(app, IVOIRE, ROUGE)}</vector>\n")
        ecrire(res / f"drawable/{mono}.xml", f"<!-- {note}, en une couleur pour les icônes à thème. Fabriqué par outils/icones_lanceur.py. -->\n{TETE}{signe(app, BLANC, BLANC)}</vector>\n")
        adaptatif = f'<!-- {note}, sur le verre fumé (croquis 173, A). Fabriqué par outils/icones_lanceur.py. -->\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@drawable/ic_fond_verre" />\n    <foreground android:drawable="@drawable/{plan}" />\n    <monochrome android:drawable="@drawable/{mono}" />\n</adaptive-icon>\n'
        ecrire(res / f"mipmap-anydpi-v26/{mipmap}.xml", adaptatif)
        if module == "telephone" and mipmap == "ic_launcher": ecrire(res / "mipmap-anydpi-v26/ic_launcher_round.xml", adaptatif)
if __name__ == "__main__": fabriquer()
