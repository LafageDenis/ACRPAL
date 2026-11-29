#!/usr/bin/env python3
"""
Ajoute (ou recalcule) la colonne LOC du référentiel des espèces de l'application.

    python3 outils/ajouter_loc.py
        [--france outils/oiseaux_fr.csv]
        [--especes core/data/src/main/assets/especes.csv]

LOC vaut « FRANCE » pour les espèces de la liste des oiseaux de France (toutes les
espèces valides présentes dans TAXREF, fichier `oiseaux_fr.csv`, colonnes LB_NOM et
NOM_VERN), « MONDE » pour les autres.

Les deux listes ne suivent pas la même taxonomie (ex. Tringa hypoleucos / Actitis
hypoleucos, Carduelis chloris / Chloris chloris). La correspondance se fait donc par
règles successives, de la plus sûre à la moins sûre :

  Espèces (nom à 2 mots, ou 3 mots avec un sous-genre entre parenthèses, ex.
  « Puffinus (yelkouan) mauretanicus », lu comme « Puffinus mauretanicus ») :
    1. nom latin identique ;
    2. même genre et même épithète au genre grammatical près
       (Regulus ignicapillus / Regulus ignicapilla) ;
    3. même nom vernaculaire, sans accents, ponctuation ni petits mots (« de », « à »…),
       en essayant chacun des noms de la liste France (« Combattant varié, Chevalier
       combattant »).

  Sous-espèces (nom à 3 mots) :
    4. nom identique ;
    5. nom traduit avec l'espèce correspondante (Carduelis flammea cabaret →
       Acanthis flammea cabaret) ;
    6. sous-espèce élevée au rang d'espèce (Larus cachinnans michahellis → Larus
       michahellis) ;
    7. à défaut, une sous-espèce d'une espèce française est française (la liste
       TAXREF ne cite pas toutes les sous-espèces).

  Hybrides (« A x B ») : même valeur que le premier parent.
  Autres lignes (« Tous les canards »…) : MONDE.

Le fichier des espèces est réécrit à l'identique, avec la colonne LOC en dernier.
"""
import argparse
import csv
import re
import unicodedata
from pathlib import Path

RACINE = Path(__file__).resolve().parent.parent
PETITS_MOTS = {"a", "de", "du", "des", "la", "le", "les", "d", "l", "et", "en", "au", "aux"}


def norm_vern(texte):
    """Nom vernaculaire comparable : minuscules, sans accents, ponctuation ni petits mots."""
    if not texte or texte == "NA":
        return None
    t = unicodedata.normalize("NFD", texte.lower())
    t = "".join(c for c in t if unicodedata.category(c) != "Mn")
    mots = [m for m in re.sub(r"[^a-z]+", " ", t).split() if m not in PETITS_MOTS]
    return " ".join(mots) or None


def radical(epithete):
    """Épithète sans sa terminaison de genre grammatical (ignicapillus → ignicapill)."""
    return re.sub(r"(us|um|a|is|e|os|on)$", "", epithete)


def sans_sous_genre(nom):
    """« Puffinus (yelkouan) mauretanicus » → « Puffinus mauretanicus »."""
    return re.sub(r"\s*\([^)]*\)\s*", " ", nom).strip()


def calculer(france_csv, especes_lignes):
    """Renvoie {code: "FRANCE" | "MONDE"} pour les lignes (dict) du référentiel."""
    with open(france_csv, encoding="utf-8") as f:
        fr = [(r["LB_NOM"].strip(), r["NOM_VERN"].strip()) for r in csv.DictReader(f)]
    fr_noms = {n for n, _ in fr}
    fr_binomes = {n for n in fr_noms if len(n.split()) == 2}
    par_radical = {}
    for n in fr_binomes:
        g, e = n.split()
        par_radical.setdefault((g, radical(e)), n)
    par_vern = {}
    for n, v in fr:
        if len(n.split()) == 2:
            for nom in v.split(","):
                cle = norm_vern(nom.strip())
                if cle:
                    par_vern.setdefault(cle, n)

    def binome_fr(nom, vern):
        """Espèce de la liste France correspondant à un binôme du référentiel, ou None."""
        if nom in fr_noms:
            return nom
        g, e = nom.split()
        if (g, radical(e)) in par_radical:
            return par_radical[(g, radical(e))]
        return par_vern.get(norm_vern(vern))

    # 1er passage : espèces.
    correspondance = {}  # binôme du référentiel → binôme France
    loc = {}
    for r in especes_lignes:
        nom = r["lb_nom"].strip()
        if " x " in nom.lower():
            continue
        nom_sp = sans_sous_genre(nom)
        if len(nom_sp.split()) == 2:
            m = binome_fr(nom_sp, r["nom_vern"])
            if m:
                correspondance[nom_sp] = m
            loc[r["code"]] = "FRANCE" if m else "MONDE"

    # 2e passage : sous-espèces, hybrides, autres.
    for r in especes_lignes:
        code, nom = r["code"], r["lb_nom"].strip()
        if code in loc:
            continue
        mots = nom.split()
        if " x " in nom.lower():
            parent = " ".join(mots[:2])
            loc[code] = "FRANCE" if parent in correspondance else "MONDE"
        elif len(mots) == 3:
            espece = " ".join(mots[:2])
            parent = correspondance.get(espece)
            francaise = (
                nom in fr_noms
                or (parent and f"{parent} {mots[2]}" in fr_noms)
                or f"{mots[0]} {mots[2]}" in fr_binomes
                or parent is not None
            )
            loc[code] = "FRANCE" if francaise else "MONDE"
        else:
            loc[code] = "MONDE"
    return loc


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--france", default=RACINE / "outils" / "oiseaux_fr.csv")
    p.add_argument("--especes", default=RACINE / "core" / "data" / "src" / "main" / "assets" / "especes.csv")
    a = p.parse_args()

    texte = Path(a.especes).read_text(encoding="utf-8")
    lignes = texte.rstrip("\n").split("\n")
    entete = lignes[0].split(",")
    # Recalcul : on retire une éventuelle colonne LOC existante.
    i_loc = next((i for i, c in enumerate(entete) if c.strip().upper() == "LOC"), None)
    def sans_loc(champs):
        return champs if i_loc is None else champs[:i_loc] + champs[i_loc + 1:]
    entete = sans_loc(entete)
    rangs = [sans_loc(l.split(",")) for l in lignes[1:] if l.strip()]
    dicts = [dict(zip(entete, c)) for c in rangs]

    loc = calculer(a.france, dicts)
    sortie = [",".join(entete + ["LOC"])] + [",".join(c + [loc[d["code"]]]) for c, d in zip(rangs, dicts)]
    Path(a.especes).write_text("\n".join(sortie) + "\n", encoding="utf-8")
    n = sum(v == "FRANCE" for v in loc.values())
    print(f"{len(loc)} lignes : {n} FRANCE, {len(loc) - n} MONDE")


if __name__ == "__main__":
    main()
