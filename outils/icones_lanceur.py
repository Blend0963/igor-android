#!/usr/bin/env python3
"""Fabrique les icônes de lanceur (croquis 184, famille A « pleine ») : python3 outils/icones_lanceur.py

L'œil d'Igor est le même partout et il est le seul rouge ; une silhouette ivoire pleine dit quelle application c'est.
Tout tient dans le cercle de 66 dp qu'Android ne coupe jamais.
Chaque icône : un premier plan en couleurs, sa version à une couleur (icônes à thème), sur le fond gris du thème.
"""
import pathlib
RACINE = pathlib.Path(__file__).resolve().parent.parent
ROUGE, IVOIRE, BLANC = "#FFE5323B", "#FFECE7DE", "#FFFFFFFF"
TETE = '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'

# Le violet de la musique (croquis 239), en dégradé : seul un trait le porte.
VIOLET = "violet"
DEGRADE = '''        <aapt:attr name="android:strokeColor">
            <gradient android:type="linear" android:startX="48" android:startY="28" android:endX="76" android:endY="66"
                android:startColor="#FFCDB4F3" android:endColor="#FF9775D0" />
        </aapt:attr>
'''

def cercle(x, y, r): return f"M{x},{y - r:g}a{r:g},{r:g} 0 1,0 0.01,0z"
def trait(d, couleur, w):
    if couleur == VIOLET: return trait(d, "", w).replace(' android:strokeColor=""', '').replace(' />\n', f'>\n{DEGRADE}    </path>\n')
    return f'    <path android:strokeColor="{couleur}" android:strokeWidth="{w:g}" android:strokeLineCap="round" android:strokeLineJoin="round" android:fillColor="#00000000"\n        android:pathData="{d}" />\n'
def plein(d, couleur): return f'    <path android:fillColor="{couleur}" android:pathData="{d}" />\n'
def oeil(x, y, r, c, w=None): return trait(cercle(x, y, r), c, w or round(r * .34, 2)) + plein(cercle(x, y, round(r * .44, 2)), c)
def perce(d, x, y, r, c):
    """La forme [d] et l'œil en creux dedans (anneau et pupille), en une seule couleur : icônes à thème."""
    e = round(r * .17, 2)
    return f'    <path android:fillColor="{c}" android:fillType="evenOdd"\n        android:pathData="{d}{cercle(x, y, r + e)}{cercle(x, y, r - e)}{cercle(x, y, round(r * .44, 2))}" />\n'

BULLE = "M43,33h22a12,12 0 0,1 12,12v12a12,12 0 0,1 -12,12H52L42,77.5V69a12,12 0 0,1 -11,-12V45a12,12 0 0,1 12,-12z"
EPINGLE = "M54,82C47,72 35,61.5 35,47a19,19 0 1,1 38,0C73,61.5 61,72 54,82z"

def tete(app): return TETE.replace("<vector ", '<vector xmlns:aapt="http://schemas.android.com/aapt" ') if app == "musique" else TETE

def signe(app, t, o):
    """t : couleur de la silhouette ; o : couleur de l'œil (None pour l'icône à thème : l'œil est alors en creux)."""
    def sur(d, x, y): return perce(d, x, y, 9.5, t) if o is None else plein(d, t) + oeil(x, y, 9.5, o)
    if app == "igor": return oeil(54, 54, 19, o or t)
    if app == "discussions": return sur(BULLE, 54, 51)
    if app == "explorer": return sur(EPINGLE, 54, 47)
    if app == "sport":  # l'œil se lève au-dessus du sommet
        d = "M31,73L45.5,51.5L53.5,62L60.5,54L77,73z"
        return plein(d, t) + trait(d, t, 4) + oeil(54, 38.5, 9.5, o or t)
    if app == "connect":
        d = "M46,37L47.8,28.5h12.4L62,37zM46,71l1.8,8.5h12.4L62,71z"
        return plein(d, t) + trait(d, t, 2.5) + trait("M75.8,51v6", t, 3) + sur(cercle(54, 54, 20.5), 54, 54)
    if app == "liaison":  # un volant : elle ne sert qu'à la voiture
        return trait(cercle(54, 54, 20.5) + "M33.5,54H42M66,54H74.5M54,66V74.5", t, 6) + oeil(54, 54, 8.2, o or t)
    if app == "musique":  # une note : l'œil en est la tête ; la hampe prolonge l'anneau, même épaisseur, à x = centre + rayon
        return trait("M59.25,63V31C60.75,40.5 73.75,41.5 73.75,53", t, 5) + oeil(46.75, 64, 12.5, o or t, 5)
    raise ValueError(app)

# 145° comme les reliefs du thème, sur les 72 dp visibles des 108.
FOND = '''<!-- Le fond des icônes (croquis 184, A) : le gris neutre du thème, éclairé en haut à gauche. Fabriqué par outils/icones_lanceur.py. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0,0h108v108H0z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="25.24" android:startY="12.93" android:endX="82.76" android:endY="95.07"
                android:startColor="#FF3A3A3A" android:endColor="#FF242424" />
        </aapt:attr>
    </path>
</vector>
'''
# module, nom du mipmap, premier plan, une couleur, application, commentaire
ICONES = [
    ("telephone", "ic_launcher", "ic_launcher_oeil", "ic_launcher_mono", "igor", "Igor : l'œil seul"),
    ("telephone", "ic_discussions", "ic_discussions_bulle", "ic_discussions_mono", "discussions", "Discussions : l'œil dans une bulle"),
    ("telephone", "ic_musique", "ic_musique_note", "ic_musique_mono", "musique", "Musique : l'œil est la tête d'une note"),
    ("explorer", "ic_explorer", "ic_explorer_carte", "ic_explorer_mono", "explorer", "Explorer : l'œil est la tête d'une épingle"),
    ("explorer", "ic_igor_sport", "ic_igor_sport_sommet", "ic_igor_sport_mono", "sport", "Igor Sport : l'œil se lève au-dessus d'un sommet"),
    ("connect", "ic_launcher", "ic_launcher_oeil", "ic_launcher_mono", "connect", "Igor Connect : l'œil est le cadran d'une montre"),
    ("liaison", "ic_launcher", "ic_launcher_oeil", "ic_launcher_mono", "liaison", "Igor Liaison : l'œil est le moyeu d'un volant"),
]
def ecrire(chemin, texte): chemin.parent.mkdir(parents=True, exist_ok=True); chemin.write_text(texte, encoding="utf-8")
def fabriquer():
    for module, mipmap, plan, mono, app, note in ICONES:
        res = RACINE / module / "src/main/res"
        ecrire(res / "drawable/ic_fond_icone.xml", FOND)
        ecrire(res / f"drawable/{plan}.xml", f"<!-- {note} (croquis 184, A ; 108 dp, zone sûre de 66 dp). Fabriqué par outils/icones_lanceur.py. -->\n{tete(app)}{signe(app, VIOLET if app == "musique" else IVOIRE, ROUGE)}</vector>\n")
        ecrire(res / f"drawable/{mono}.xml", f"<!-- {note}, en une couleur pour les icônes à thème. Fabriqué par outils/icones_lanceur.py. -->\n{TETE}{signe(app, BLANC, None)}</vector>\n")
        adaptatif = f'<!-- {note}, sur le gris du thème (croquis 184, A). Fabriqué par outils/icones_lanceur.py. -->\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@drawable/ic_fond_icone" />\n    <foreground android:drawable="@drawable/{plan}" />\n    <monochrome android:drawable="@drawable/{mono}" />\n</adaptive-icon>\n'
        ecrire(res / f"mipmap-anydpi-v26/{mipmap}.xml", adaptatif)
        if module == "telephone" and mipmap == "ic_launcher": ecrire(res / "mipmap-anydpi-v26/ic_launcher_round.xml", adaptatif)
if __name__ == "__main__": fabriquer()
