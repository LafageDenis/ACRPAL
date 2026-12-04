#!/usr/bin/env python3
"""
Génère les icônes Android d'ACRPAL Baguage à partir de docs/logo.webp
(phragmite des joncs baguée dans les roseaux, fiche de mesures et plume,
dans un cercle).

Produit, pour chaque densité (mdpi à xxxhdpi) :
  - mipmap-<d>/ic_launcher.webp : icône classique (Android 7), le logo seul ;
  - drawable-<d>/ic_launcher_foreground.webp : premier plan de l'icône
    adaptative (Android 8+), grille de 108 dp, logo réduit pour tenir dans le
    masque (cercle visible de 72 dp centré) ;
  - core/ui/.../drawable-<d>/acrpal_logo.webp : le logo seul, recadré au plus
    juste (112 dp), pour l'écran d'accueil et l'en-tête du menu.

Usage : python3 outils/logo.py   (nécessite Pillow)
"""
from pathlib import Path

from PIL import Image

RACINE = Path(__file__).resolve().parent.parent
RES = RACINE / "app/src/main/res"
RES_UI = RACINE / "core/ui/src/main/res"   # visible de tous les modules
DENSITES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
LOGO_ADAPTATIF_DP = 70   # largeur du logo dans la grille de 108 dp


def carre(logo: Image.Image, cote: int, largeur_logo: int) -> Image.Image:
    """Logo centré, de largeur largeur_logo, sur un fond transparent cote × cote."""
    l = logo.resize((largeur_logo, largeur_logo), Image.LANCZOS)
    fond = Image.new("RGBA", (cote, cote), (0, 0, 0, 0))
    fond.alpha_composite(l, ((cote - largeur_logo) // 2, (cote - largeur_logo) // 2))
    return fond


def main() -> None:
    logo = Image.open(RACINE / "docs/logo.webp").convert("RGBA")
    logo = logo.crop(logo.getbbox())
    c = max(logo.size)
    sq = Image.new("RGBA", (c, c), (0, 0, 0, 0))
    sq.alpha_composite(logo, ((c - logo.width) // 2, (c - logo.height) // 2))
    for nom, f in DENSITES.items():
        cote = round(48 * f)
        (RES / f"mipmap-{nom}").mkdir(exist_ok=True)
        carre(sq, cote, round(46 * f)).save(RES / f"mipmap-{nom}/ic_launcher.webp", quality=90, method=6)
        cote = round(108 * f)
        (RES / f"drawable-{nom}").mkdir(exist_ok=True)
        carre(sq, cote, round(LOGO_ADAPTATIF_DP * f)).save(
            RES / f"drawable-{nom}/ic_launcher_foreground.webp", quality=90, method=6)
        cote = round(112 * f)
        (RES_UI / f"drawable-{nom}").mkdir(exist_ok=True)
        carre(sq, cote, cote).save(RES_UI / f"drawable-{nom}/acrpal_logo.webp", quality=90, method=6)
    print("Icônes générées : mipmap-*/ic_launcher.webp, drawable-*/ic_launcher_foreground.webp, core/ui drawable-*/acrpal_logo.webp")


if __name__ == "__main__":
    main()
