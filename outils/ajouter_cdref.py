#!/usr/bin/env python3
"""
Ajoute la colonne CD_REF (identifiant du taxon de référence TAXREF) au référentiel des
espèces (core/data/src/main/assets/especes.csv). Le CD_REF est l'identifiant attendu par
GeoNature (cd_nom de l'occurrence Occtax).

Usage :
    python3 outils/ajouter_cdref.py TAXREF_v18_2025.zip [especes.csv]

Le fichier TAXREF se télécharge sur https://assets.patrinat.fr/files/referentiel/
(archive TAXREF_vNN_AAAA.zip, MNHN / PatriNat). Seules les lignes de la classe Aves sont lues.

Rapprochement, dans l'ordre :
  1. le nom latin (lb_nom) est un nom TAXREF (valide ou synonyme) → son CD_REF ;
  2. à défaut, le nom latin sans le sous-genre éventuel « (xxx) » ;
  3. à défaut, pour une sous-espèce absente de TAXREF (souvent la sous-espèce nominale,
     ex. « Otus scops scops »), l'espèce (deux premiers mots) : moins précis, mais juste.
Les hybrides (« x » dans le nom) ne sont jamais rapprochés.
Homonymes (un même nom pour plusieurs CD_REF, ex. « Certhia familiaris Linnaeus » et
« Certhia familiaris auct. non Linnaeus ») : on garde le taxon dont le nom vernaculaire
TAXREF est celui du référentiel (ex. PHORUB « Phoenicopterus ruber », Flamant rose →
Phoenicopterus roseus et non le Flamant des Caraïbes) ; à défaut, le nom valide
(CD_NOM = CD_REF) s'il est seul dans ce cas ; sinon le nom n'est pas rapproché.
Les espèces non rapprochées gardent une colonne CD_REF vide : elles ne sont pas envoyées
à GeoNature (l'application le signale).
"""
import csv
import io
import re
import sys
import zipfile


def lire_taxref(chemin_zip):
    """({nom latin: {cd_ref: nom valide ?}}, {cd_ref: noms vernaculaires}) pour la classe
    Aves (rangs espèce et inférieurs)."""
    noms, vern = {}, {}
    with zipfile.ZipFile(chemin_zip) as z:
        nom_fichier = next(n for n in z.namelist() if re.fullmatch(r"TAXREFv\d+\.txt", n))
        with z.open(nom_fichier) as f:
            lecteur = csv.reader(io.TextIOWrapper(f, encoding="utf-8"), delimiter="\t")
            entete = next(lecteur)
            i = {c: entete.index(c) for c in ("CLASSE", "CD_NOM", "CD_REF", "RANG", "LB_NOM", "NOM_VERN")}
            for ligne in lecteur:
                if len(ligne) <= i["LB_NOM"] or ligne[i["CLASSE"]] != "Aves":
                    continue
                if ligne[i["RANG"]] not in ("ES", "SSES", "VAR", "SVAR", "FO", "SSFO", "RACE"):
                    continue
                ref = int(ligne[i["CD_REF"]])
                valide = ligne[i["CD_NOM"]] == ligne[i["CD_REF"]]
                refs = noms.setdefault(normaliser(ligne[i["LB_NOM"]]), {})
                refs[ref] = refs.get(ref, False) or valide
                if valide:
                    vern[ref] = {normaliser(v) for v in ligne[i["NOM_VERN"]].split(",") if v.strip()}
    return noms, vern


def normaliser(nom):
    return " ".join(nom.split()).lower()


def sans_sous_genre(nom):
    return " ".join(m for m in nom.split() if not m.startswith("("))


def choisir(refs, vern, nom_vern):
    if not refs:
        return None
    if len(refs) == 1:
        return next(iter(refs))
    par_vern = [r for r in refs if normaliser(nom_vern) in vern.get(r, ())]
    if len(par_vern) == 1:
        return par_vern[0]
    valides = [r for r, v in refs.items() if v]
    return valides[0] if len(valides) == 1 else None


def cd_ref(taxref, lb_nom, nom_vern=""):
    noms, vern = taxref
    nom = sans_sous_genre(lb_nom)
    if " x " in f" {nom.lower()} ":
        return None
    essais = [normaliser(lb_nom), normaliser(nom)]
    mots = nom.split()
    if len(mots) == 3:
        essais.append(normaliser(" ".join(mots[:2])))
    for essai in essais:
        ref = choisir(noms.get(essai), vern, nom_vern)
        if ref:
            return ref
    return None


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    chemin_csv = sys.argv[2] if len(sys.argv) > 2 else "core/data/src/main/assets/especes.csv"
    noms = lire_taxref(sys.argv[1])
    with open(chemin_csv, encoding="utf-8", newline="") as f:
        lignes = list(csv.reader(f))
    entete = lignes[0]
    if "CD_REF" in entete:
        i_ref = entete.index("CD_REF")
    else:
        entete.append("CD_REF")
        i_ref = len(entete) - 1
    i_nom = entete.index("lb_nom")
    i_vern = entete.index("nom_vern") if "nom_vern" in entete else None
    i_loc = entete.index("LOC") if "LOC" in entete else None
    trouves, france_manquants = 0, []
    for ligne in lignes[1:]:
        while len(ligne) <= i_ref:
            ligne.append("")
        ref = cd_ref(noms, ligne[i_nom], ligne[i_vern] if i_vern is not None else "")
        ligne[i_ref] = str(ref) if ref else ""
        if ref:
            trouves += 1
        elif i_loc is not None and ligne[i_loc] == "FRANCE":
            france_manquants.append(f"{ligne[0]} {ligne[i_nom]}")
    with open(chemin_csv, "w", encoding="utf-8", newline="") as f:
        csv.writer(f, lineterminator="\n").writerows(lignes)
    print(f"{trouves} / {len(lignes) - 1} espèces rapprochées de TAXREF")
    print(f"{len(france_manquants)} espèces LOC=FRANCE sans CD_REF :")
    for m in france_manquants:
        print("  ", m)


if __name__ == "__main__":
    main()
