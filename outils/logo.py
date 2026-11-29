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
def plume(base, angle_deg, longueur, largeur, courbure, fentes):
    """Plume stylisée : calamus nu en bas, rachis
    courbe, vexille asymétrique (côté extérieur étroit) entaillé de fentes
    obliques qui suivent le sens des barbes.

    base : point d'insertion (caché dans la bague) ; angle : inclinaison depuis la
    verticale (positif = vers la droite) ; courbure : flèche latérale du rachis,
    en fraction de la longueur ; fentes : (position 0..1, côté -1|+1, profondeur 0..1).
    Renvoie (demi-vexille gauche, demi-vexille droit, contour, rachis, duvet).
    """
    a = math.radians(angle_deg)
    ux, uy = math.sin(a), -math.cos(a)        # axe base → pointe
    nx, ny = -uy, ux                           # vers la droite de la plume
    flèche = courbure * longueur

    def axe(t):
        """Point du rachis (arc parabolique) et normale unitaire en ce point."""
        lat = 4 * flèche * t * (1 - t)
        x = base[0] + ux * t * longueur + nx * lat
        y = base[1] + uy * t * longueur + ny * lat
        dlat = 4 * flèche * (1 - 2 * t)
        tx, ty = ux * longueur + nx * dlat, uy * longueur + ny * dlat
        n = math.hypot(tx, ty)
        return x, y, -ty / n, tx / n

    debut = 0.26                               # fin du calamus nu (juste au-dessus du bord)

    def demi_largeur(t, cote):
        if t <= debut:
            return 0.0
        s = min(1.0, (t - debut) / (1 - debut))   # borné : (1 - s) ** 0.5 doit rester réel
        w = s ** 0.8 * (1 - s) ** 0.4 / 0.466   # max = 1 aux 2/3 : plume effilée vers la base   # max ≈ 1 vers s = 0.47
        return largeur * w * (0.55 if cote < 0 else 1.0)

    def pt(t, d):
        x, y, mx, my = axe(t)
        return x + mx * d, y + my * d

    def bord(cote):
        """Bord du vexille de la base vers la pointe, fentes comprises."""
        pts, n = [], 48
        mes_fentes = sorted((p, prof) for p, c, prof in fentes if c == cote)
        for i in range(n + 1):
            t = debut + (1 - debut) * i / n
            for p, prof in mes_fentes:
                t_prec = debut + (1 - debut) * (i - 1) / n
                if t_prec < p <= t:
                    # Entaille : du bord, on plonge vers le rachis en direction de
                    # la base (sens des barbes), puis on ressort juste au-dessus.
                    pts.append(pt(p, cote * demi_largeur(p, cote)))
                    pts.append(pt(p - 0.1, cote * demi_largeur(p, cote) * (1 - prof)))
                    pts.append(pt(p + 0.012, cote * demi_largeur(p + 0.012, cote) * 0.93))
            pts.append(pt(t, cote * demi_largeur(t, cote)))
        return pts

    def chemin(pts):
        return "M" + " L".join(f"{f(x)},{f(y)}" for x, y in pts) + " Z"

    rachis_pts = [pt(debut + (1 - debut) * i / 48, 0) for i in range(49)]
    gauche, droite = bord(-1), bord(+1)
    demi_g = chemin(gauche + rachis_pts[::-1])
    demi_d = chemin(droite + rachis_pts[::-1])
    contour = chemin(droite + gauche[::-1])

    tige = [pt(i / 40, 0) for i in range(0, 39)]   # calamus + rachis jusqu'à la pointe
    rachis = "M" + " L".join(f"{f(x)},{f(y)}" for x, y in tige)

    # Duvet : quelques barbes libres, courbes, à la base du vexille.
    duvet = []
    for k, t in enumerate((0.15, 0.19, 0.23)):
        for cote in (-1, 1):
            x0, y0 = pt(t, 0)
            lg = largeur * (0.9 + 0.25 * k) * (0.8 if cote < 0 else 1)
            xc, yc = pt(t + 0.02, cote * lg * 0.6)
            x1, y1 = pt(t - 0.05, cote * lg)
            duvet.append(f"M{f(x0)},{f(y0)} Q{f(xc)},{f(yc)} {f(x1)},{f(y1)}")
    return demi_g, demi_d, contour, rachis, " ".join(duvet)


BASE = (CX, Y_HAUT + 6)   # le calamus nu reste caché dans la bague
PLUMES = [
    # (angle, longueur, largeur, courbure, fentes (t, côté, profondeur), (ombre, clair))
    (-22, 45, 6.6, -0.1, [(0.5, 1, 0.75), (0.62, -1, 0.7), (0.72, 1, 0.7), (0.86, 1, 0.55)],
     ("#CDB88C", "#EFE2C2")),
    (22, 45, 6.6, 0.1, [(0.48, -1, 0.7), (0.58, 1, 0.75), (0.74, 1, 0.7), (0.8, -1, 0.6)],
     ("#CDB88C", "#EFE2C2")),
    (-2, 50, 7.2, 0.09, [(0.5, 1, 0.75), (0.6, -1, 0.7), (0.7, 1, 0.7), (0.85, 1, 0.55)],
     ("#E3D8BF", "#FFFFFF")),
]

# --- Description du dessin ----------------------------------------------------
# Chaque élément : dict(d, fill | gradient, stroke, sw, mono…) ; dessinés dans l'ordre.
# mono=False : absent de l'icône monochrome ; mono_seul : uniquement dans celle-ci.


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
    # Chaque demi-vexille a sa teinte (côté gauche dans l'ombre) : effet de volume.
    for angle, lg, lr, courb, fentes, (c_ombre, c_clair) in PLUMES:
        demi_g, demi_d, contour, rachis, duvet = plume(BASE, angle, lg, lr, courb, fentes)
        els.append(dict(d=demi_g, fill=c_ombre, mono=False))
        els.append(dict(d=demi_d, fill=c_clair, mono=False))
        els.append(dict(d=contour, mono_seul=True))
        els.append(dict(d=rachis, stroke="#8D6E3F", sw=0.75))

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
        if e.get("mono_seul"):
            continue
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
        if e.get("mono_seul"):
            continue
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
        elif e.get("mono_seul") or e.get("mono_stroke") or "stroke" in e:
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
