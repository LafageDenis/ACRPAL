#!/usr/bin/env python3
"""
Génère le logo d'ACRPAL Baguage : une bague métal vue de face, légèrement
penchée vers l'avant (on voit l'ouverture et la fente de la bague à l'arrière),
gravée du numéro 5D66699, d'où sortent trois plumes.

Une seule description du dessin produit trois fichiers :
  - app/src/main/res/drawable/ic_launcher_foreground.xml : icône (vector drawable) ;
  - app/src/main/res/drawable/ic_launcher_monochrome.xml : icône à thème
    (Android 13+), en traits seuls ;
  - docs/logo.svg : le même logo sur son fond, pour le README.

Le numéro est dessiné en traits (pas de police : un vector drawable ne sait pas
afficher du texte). Coordonnées dans la grille 108 × 108 des icônes adaptatives,
le dessin reste dans le cercle « sûr » de 66 de diamètre centré en (54, 54).

Usage : python3 outils/logo.py
"""
import math
from pathlib import Path

RACINE = Path(__file__).resolve().parent.parent
FOND = "#14402E"           # même vert que @color/ic_launcher_background
NUMERO = "5D66699"

# --- Géométrie de la bague (cylindre vu un peu du dessus) --------------------
CX = 54.0
RX, RY = 22.0, 6.5          # ellipse du bord supérieur
EP = 1.6                    # épaisseur du métal vue sur le bord
Y_HAUT, Y_BAS = 63.5, 77.5  # centres des ellipses haute et basse


def f(v):
    """Nombre compact pour les pathData."""
    return f"{v:.2f}".rstrip("0").rstrip(".")


def ellipse(cx, cy, rx, ry):
    return (f"M{f(cx - rx)},{f(cy)} A{f(rx)},{f(ry)} 0 1,0 {f(cx + rx)},{f(cy)} "
            f"A{f(rx)},{f(ry)} 0 1,0 {f(cx - rx)},{f(cy)} Z")


def demi_avant(cy, rx, ry, depuis_gauche=True):
    """Arc avant (bas) d'une ellipse, de gauche à droite ou l'inverse."""
    if depuis_gauche:
        return f"A{f(rx)},{f(ry)} 0 0,0 {f(CX + rx)},{f(cy)}"
    return f"A{f(rx)},{f(ry)} 0 0,1 {f(CX - rx)},{f(cy)}"


# --- Chiffres en traits (boîte 4 × 7, origine en haut à gauche) --------------
GLYPHES = {
    "5": "M3.8,0 H0.7 L0.4,3.1 Q1.3,2.6 2.2,2.6 Q4,2.6 4,4.8 Q4,7 2,7 Q0.8,7 0.2,6.2",
    "D": "M0.4,0 V7 H1.7 Q4,7 4,3.5 Q4,0 1.7,0 Z",
    "6": "M3.6,0.7 Q3,0 2.1,0 Q0.3,0 0.3,3.8 Q0.3,7 2.1,7 Q3.9,7 3.9,5 Q3.9,3 2.1,3 Q0.8,3 0.3,4.2",
    "9": "M0.6,6.3 Q1.2,7 2.1,7 Q3.9,7 3.9,3.2 Q3.9,0 2.1,0 Q0.3,0 0.3,2 Q0.3,4 2.1,4 Q3.4,4 3.9,2.8",
}


def transformer(chemin, ech_x, ech_y, dx, dy):
    """Applique échelle + translation aux couples x,y d'un chemin (V/H gérés)."""
    sortie, cmd = [], ""
    for jeton in chemin.replace(",", " ").split():
        if jeton[0].isalpha():
            cmd = jeton[0]
            sortie.append(cmd)
            jeton = jeton[1:]
            if not jeton:
                continue
        sortie.append(jeton)
    # Reconstruction : on relit commande par commande.
    res, i = [], 0
    while i < len(sortie):
        c = sortie[i]; i += 1
        res.append(c)
        if c == "Z":
            continue
        if c in "VH":
            v = float(sortie[i]); i += 1
            res.append(f(v * ech_y + dy) if c == "V" else f(v * ech_x + dx))
            continue
        n = {"M": 1, "L": 1, "Q": 2, "C": 3}[c]
        pts = []
        for _ in range(n):
            x, y = float(sortie[i]), float(sortie[i + 1]); i += 2
            pts.append(f"{f(x * ech_x + dx)},{f(y * ech_y + dy)}")
        res.append(" ".join(pts))
    return " ".join(res)


def numero():
    """Le numéro, centré sur la face avant et suivant sa courbure."""
    h = 6.4                   # hauteur d'un caractère
    pas = 5.0                 # avance entre deux caractères
    largeur = pas * (len(NUMERO) - 1) + 4 * h / 7
    morceaux = []
    for k, car in enumerate(NUMERO):
        x0 = CX - largeur / 2 + k * pas
        xc = x0 + 2 * h / 7 - CX
        courbe = RY * math.sqrt(max(0.0, 1 - (xc / RX) ** 2))   # descente de la face avant
        compression = 0.55 + 0.45 * math.sqrt(max(0.0, 1 - (xc / RX) ** 2))  # raccourci sur les côtés
        ex = h / 7 * compression
        y0 = (Y_HAUT + Y_BAS) / 2 + courbe - h / 2
        x0c = CX + xc - 2 * ex
        morceaux.append(transformer(GLYPHES[car], ex, h / 7, x0c, y0))
    return " ".join(morceaux)


# --- Plumes -------------------------------------------------------------------
def plume(base, angle_deg, longueur, largeur, encoches):
    """Contour d'une plume (vexille asymétrique avec encoches) + rachis + barbes.

    base : point d'insertion (caché dans la bague), angle : inclinaison depuis la
    verticale (positif = vers la droite).
    """
    a = math.radians(angle_deg)
    ux, uy = math.sin(a), -math.cos(a)       # vers la pointe
    nx, ny = -uy, ux                          # vers la droite de la plume

    def pt(t, d):
        """t : position le long de la plume (0 = base, 1 = pointe), d : décalage latéral."""
        return (base[0] + ux * t * longueur + nx * d, base[1] + uy * t * longueur + ny * d)

    debut = 0.24

    def demi_largeur(t, cote):
        if t <= debut:
            return 0.0
        s = (t - debut) / (1 - debut)
        w = math.sin(math.pi * s ** 0.85) ** 0.75 * (1 - 0.25 * s)
        return largeur * w * (0.78 if cote < 0 else 1.0)

    def bord(cote):
        pts, n = [], 36
        for i in range(n + 1):
            t = debut + (1 - debut) * i / n
            d = demi_largeur(t, cote)
            for (te, prof, c) in encoches:
                if c == cote and abs(t - te) < 0.035:
                    d *= 1 - prof * (1 - abs(t - te) / 0.035)
            pts.append(pt(t, cote * d))
        return pts

    droite, gauche = bord(+1), bord(-1)
    contour = droite + gauche[::-1]
    vexille = "M" + " L".join(f"{f(x)},{f(y)}" for x, y in contour) + " Z"

    p0, p1 = pt(0, 0), pt(0.97, 0)
    pc = pt(0.5, -0.6)
    rachis = f"M{f(p0[0])},{f(p0[1])} Q{f(pc[0])},{f(pc[1])} {f(p1[0])},{f(p1[1])}"

    barbes = []
    for t in (0.42, 0.56, 0.7, 0.83):
        for cote in (-1, 1):
            d = demi_largeur(t + 0.05, cote) * 0.8
            a0 = pt(t, 0.25 * cote)
            a1 = pt(t + 0.07, cote * d)
            barbes.append(f"M{f(a0[0])},{f(a0[1])} L{f(a1[0])},{f(a1[1])}")
    return vexille, rachis, " ".join(barbes)


BASE = (CX, Y_HAUT + 9)
PLUMES = [
    # (angle, longueur, largeur, encoches (t, profondeur, côté), couleurs)
    (-30, 42, 6.6, [(0.62, 0.55, -1)], ("#D9C9A3", "#F2E6C9")),
    (30, 42, 6.6, [(0.55, 0.5, 1), (0.74, 0.45, -1)], ("#D9C9A3", "#F2E6C9")),
    (-3, 50, 7.4, [(0.66, 0.5, 1)], ("#FFF8E7", "#FFFFFF")),
]

# --- Description du dessin ----------------------------------------------------
# Chaque élément : dict(d, fill | gradient, stroke, sw, mono) ; dessinés dans l'ordre.


def elements():
    els = []
    yi = Y_HAUT + 0.0
    rxi, ryi = RX - EP, RY - EP * RY / RX * 1.2

    # 1. Bord supérieur entier (moitié arrière visible), puis intérieur sombre.
    els.append(dict(d=ellipse(CX, Y_HAUT, RX, RY),
                    gradient=("v", Y_HAUT - RY, Y_HAUT + RY, ["#F5F7F8", "#B0BEC5"])))
    els.append(dict(d=ellipse(CX, yi, rxi, ryi),
                    gradient=("v", yi - ryi, yi + ryi, ["#4F5B62", "#90A4AE"]),
                    mono_stroke=True))
    # Fente de fermeture de la bague, sur la paroi arrière.
    els.append(dict(d=f"M{f(CX + 2)},{f(yi - ryi)} L{f(CX + 2.4)},{f(yi - ryi + 3.2)}",
                    stroke="#263238", sw=0.8))

    # 2. Plumes (entre la paroi arrière et la face avant).
    for angle, lg, lr, enc, (c_ombre, c_clair) in PLUMES:
        vex, rachis, barbes = plume(BASE, angle, lg, lr, enc)
        a = math.radians(angle)
        els.append(dict(d=vex, gradient=("dir", BASE, (BASE[0] + math.sin(a) * lg, BASE[1] - math.cos(a) * lg),
                                          [c_ombre, c_clair]), mono_stroke=True))
        els.append(dict(d=barbes, stroke="#B8A57A", sw=0.45, mono=False))
        els.append(dict(d=rachis, stroke="#8D6E3F", sw=0.9))

    # 3. Face avant de la bague.
    face = (f"M{f(CX - RX)},{f(Y_HAUT)} L{f(CX - RX)},{f(Y_BAS)} "
            f"{demi_avant(Y_BAS, RX, RY)} L{f(CX + RX)},{f(Y_HAUT)} "
            f"{demi_avant(Y_HAUT, RX, RY, depuis_gauche=False)} Z")
    els.append(dict(d=face, gradient=("h", CX - RX, CX + RX,
                                       ["#78909C", "#CFD8DC", "#FFFFFF", "#B0BEC5", "#607D8B"]),
                    mono_stroke=True))
    # Lèvre avant du bord supérieur (entre ellipse extérieure et intérieure).
    levre = (f"M{f(CX - RX)},{f(Y_HAUT)} {demi_avant(Y_HAUT, RX, RY)} "
             f"L{f(CX + rxi)},{f(yi)} {demi_avant(yi, rxi, ryi, depuis_gauche=False)} Z")
    els.append(dict(d=levre, gradient=("h", CX - RX, CX + RX, ["#90A4AE", "#FFFFFF", "#90A4AE"])))
    # Liseré du bord inférieur.
    els.append(dict(d=f"M{f(CX - RX)},{f(Y_BAS)} {demi_avant(Y_BAS, RX, RY)}",
                    stroke="#546E7A", sw=0.7, mono=False))

    # 4. Numéro gravé.
    els.append(dict(d=numero(), stroke="#1C2A30", sw=0.95, mono_num=True))
    return els


# --- Sorties ------------------------------------------------------------------
def gradient_coords(g):
    kind = g[0]
    if kind == "v":
        return (CX, g[1], CX, g[2], g[3])
    if kind == "h":
        return (g[1], Y_HAUT, g[2], Y_HAUT, g[3])
    (x1, y1), (x2, y2) = g[1], g[2]
    return (x1, y1, x2, y2, g[3])


def vers_svg(fond=True):
    defs, corps = [], []
    if fond:
        corps.append(f'<circle cx="54" cy="54" r="54" fill="{FOND}"/>')
    for i, e in enumerate(elements()):
        attrs = []
        if "gradient" in e:
            x1, y1, x2, y2, couleurs = gradient_coords(e["gradient"])
            stops = "".join(f'<stop offset="{f(k / (len(couleurs) - 1))}" stop-color="{c}"/>'
                            for k, c in enumerate(couleurs))
            defs.append(f'<linearGradient id="g{i}" gradientUnits="userSpaceOnUse" '
                        f'x1="{f(x1)}" y1="{f(y1)}" x2="{f(x2)}" y2="{f(y2)}">{stops}</linearGradient>')
            attrs.append(f'fill="url(#g{i})"')
        elif "fill" in e:
            attrs.append(f'fill="{e["fill"]}"')
        else:
            attrs.append('fill="none"')
        if "stroke" in e:
            attrs.append(f'stroke="{e["stroke"]}" stroke-width="{e["sw"]}" '
                         f'stroke-linecap="round" stroke-linejoin="round"')
        corps.append(f'<path d="{e["d"]}" {" ".join(attrs)}/>')
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="512" height="512">\n'
            f'<defs>{"".join(defs)}</defs>\n' + "\n".join(corps) + "\n</svg>\n")


ENTETE_VD = ('<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
             '    xmlns:aapt="http://schemas.android.com/aapt"\n'
             '    android:width="108dp" android:height="108dp"\n'
             '    android:viewportWidth="108" android:viewportHeight="108">\n')


def vers_vector_drawable():
    lignes = ['<?xml version="1.0" encoding="utf-8"?>',
              '<!-- Fichier généré par outils/logo.py : modifier le script, pas ce fichier.',
              f'     Bague métal penchée vers l\'avant, numéro {NUMERO}, trois plumes. -->',
              ENTETE_VD.rstrip("\n")]
    for e in elements():
        attrs = [f'android:pathData="{e["d"]}"']
        if "fill" in e:
            attrs.append(f'android:fillColor="{e["fill"]}"')
        if "stroke" in e:
            attrs += [f'android:strokeColor="{e["stroke"]}"', f'android:strokeWidth="{e["sw"]}"',
                      'android:strokeLineCap="round"', 'android:strokeLineJoin="round"']
        a = "\n        ".join(attrs)
        if "gradient" in e:
            x1, y1, x2, y2, couleurs = gradient_coords(e["gradient"])
            items = "\n".join(f'                <item android:offset="{f(k / (len(couleurs) - 1))}" '
                              f'android:color="{c}" />' for k, c in enumerate(couleurs))
            lignes.append(f'    <path\n        {a}>\n'
                          '        <aapt:attr name="android:fillColor">\n'
                          f'            <gradient android:type="linear"\n'
                          f'                android:startX="{f(x1)}" android:startY="{f(y1)}"\n'
                          f'                android:endX="{f(x2)}" android:endY="{f(y2)}">\n'
                          f'{items}\n'
                          '            </gradient>\n'
                          '        </aapt:attr>\n'
                          '    </path>')
        else:
            lignes.append(f'    <path\n        {a} />')
    lignes.append('</vector>')
    return "\n".join(lignes) + "\n"


def vers_monochrome():
    """Icône à thème : Android n'en garde que l'opacité. On dessine donc le logo
    en traits pleins (contours des plumes, de la bague, numéro) pour qu'il reste
    lisible une fois recoloré par le système."""
    lignes = ['<?xml version="1.0" encoding="utf-8"?>',
              '<!-- Fichier généré par outils/logo.py : modifier le script, pas ce fichier.',
              '     Version monochrome (icônes à thème, Android 13+) : traits seuls. -->',
              ENTETE_VD.replace('    xmlns:aapt="http://schemas.android.com/aapt"\n', "").rstrip("\n")]
    for e in elements():
        if e.get("mono") is False:
            continue
        if e.get("mono_num"):
            sw = 1.1
        elif e.get("mono_stroke") or "stroke" in e:
            sw = 1.4 if "stroke" not in e else 1.1
        else:
            continue
        lignes.append(f'    <path\n        android:pathData="{e["d"]}"\n'
                      '        android:strokeColor="#FFFFFFFF"\n'
                      f'        android:strokeWidth="{sw}"\n'
                      '        android:strokeLineCap="round"\n'
                      '        android:strokeLineJoin="round" />')
    lignes.append('</vector>')
    return "\n".join(lignes) + "\n"


if __name__ == "__main__":
    res = RACINE / "app/src/main/res/drawable"
    (res / "ic_launcher_foreground.xml").write_text(vers_vector_drawable(), encoding="utf-8")
    (res / "ic_launcher_monochrome.xml").write_text(vers_monochrome(), encoding="utf-8")
    (RACINE / "docs").mkdir(exist_ok=True)
    (RACINE / "docs/logo.svg").write_text(vers_svg(), encoding="utf-8")
    print("Logo généré : ic_launcher_foreground.xml, ic_launcher_monochrome.xml, docs/logo.svg")
