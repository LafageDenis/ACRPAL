<p align="center"><img src="docs/logo.webp" width="220" alt="Logo ACRPAL Baguage"></p>

# ACRPAL Baguage

Application Android de **saisie de données de baguage d'oiseaux sur le terrain**,
pensée pour les bagueurs : rapide, utilisable hors ligne, et dont les données
s'exportent directement en CSV, Excel ou synthèse PDF.

Protocoles pris en charge actuellement : **STOC ROZO** et **VOIE**

L'application est développée par D. Lafage en collaboration avec R. Batard. 
Elle s'inspire très largement de [GeoMys](https://github.com/ANA-CEN-Ariege/GeoMys-android)

---

## Fonctionnalités

- **Démarrage d'un relevé** : site (le site géolocalisé le plus proche est proposé
  automatiquement), protocole, date, heure de début, linéaire de filets (m) et équipe de bagueurs avec leur
  rôle (**BG** ou **SG**).
- **Saisie d'un oiseau** en quelques gestes :
  - **CENTRE** de baguage émetteur de la bague (code EURING, **FRP** par défaut), avec
    la liste des centres EURING en suggestion ;
  - numéro de bague proposé automatiquement (dernière bague posée + 1, codes
    alphanumériques gérés : `FR0099` → `FR0100`) ;
  - plusieurs séries (tailles de bague) dans un même relevé : effacer la bague proposée
    affiche le numéro suivant de chacune des autres séries déjà posées ;
  - espèces et âges les plus fréquents proposés en tête de liste ;
  - code espèce vérifié dans le référentiel (≈ 10 000 taxons), avec le nom latin affiché ;
  - alerte **« Valeur extrême »** (popup) si LP, LT ou MA sort de la fourchette Min – Max
    de l'espèce (145 espèces couvertes ; contrôle désactivé pour les autres) ;
  - heure et position GPS enregistrées automatiquement ;
  - valeurs par défaut utiles (ACTION = B, SEXE = ?, AGE = VOL, AD = 1, ES = 0, MU = 0, BG de l'oiseau précédent…) ;
  - champ MEMO pour un commentaire libre.
- **Enregistrement immédiat** de chaque oiseau validé : rien n'est perdu si la batterie
  lâche ou si l'application se ferme.
- **Mes relevés** : liste des sessions, reprise d'un relevé en cours, suppression.
- **Exports** (partage ou enregistrement sur le téléphone) :
  - **CSV** ou **Excel (.xlsx)** : une ligne par oiseau ;
  - **Synthèse PDF** : pour les sites et dates choisis, un tableau par site et par date
    avec les espèces (code + nom vernaculaire), le nombre de baguages et de contrôles.
- **Paramètres** : valeurs par défaut, gestion des sites (avec coordonnées) et des bagueurs,
  liste des espèces proposées : **France** (oiseaux de France) ou **Monde** (toutes les
  espèces, françaises comprises), avec ou sans les **sous-espèces**.
- Thème sombre contrasté et gros boutons, pour une utilisation en extérieur.

## Points techniques

- **100 % hors ligne** : l'application ne demande pas l'accès à Internet. Seule la
  localisation est demandée, pour proposer le site le plus proche et dater/localiser
  les captures.
- **Légère** : APK release d'environ 1,5 Mo, aucune bibliothèque tierce (uniquement
  AndroidX, Material et les coroutines Kotlin). CSV, XLSX et PDF sont écrits sans
  bibliothèque.
- **Compatible Android 7.0 (API 24) et plus.**
- Kotlin, vues XML + Material 3, SQLite natif, architecture modulaire (10 modules Gradle).

Les choix d'architecture et l'interprétation du cahier des charges sont détaillés dans
[CHOIX_DEVELOPPEMENT.md](CHOIX_DEVELOPPEMENT.md).

## Organisation du code

```
ACRPAL/
├── app/                  Activité unique, menu, navigation, permissions
├── core/
│   ├── model/            Kotlin pur : modèles, listes de codes, règles métier
│   ├── export/           Kotlin pur : CSV, XLSX, calcul de la synthèse
│   ├── data/             SQLite, préférences, référentiel des espèces
│   ├── location/         Position GPS (LocationManager natif)
│   └── ui/               Thème, widgets et boîtes de dialogue partagés
└── feature/
    ├── accueil/          Démarrage d'un relevé
    ├── saisie/           Liste des oiseaux du relevé + formulaire
    ├── releves/          « Mes relevés », exports CSV / Excel / PDF
    └── parametres/       Valeurs par défaut, liste des espèces, sites, bagueurs
outils/                   Scripts : colonne LOC des espèces (+ liste des oiseaux de France), logo
docs/                     Logo (WebP)
```

## Installer l'application

Télécharger [`apk/ACRPAL.apk`](apk/ACRPAL.apk) (version de test, signée en debug) et
l'ouvrir sur le téléphone en autorisant l'installation d'applications de sources inconnues.

## Construire l'application

Prérequis : [Android Studio](https://developer.android.com/studio) (JDK 17 inclus),
ou le SDK Android et un JDK 17 en ligne de commande.

```bash
git clone https://github.com/LafageDenis/ACRPAL.git
cd ACRPAL
./gradlew assembleDebug
```

L'APK est produit dans `app/build/outputs/apk/debug/`. On peut aussi simplement ouvrir
le dossier dans Android Studio et lancer l'application sur un téléphone ou un émulateur.

Tests unitaires :

```bash
./gradlew :core:model:test :core:export:test :core:data:testDebugUnitTest
```

## Liste des espèces

Le référentiel est le fichier `core/data/src/main/assets/especes.csv` (≈ 9 900 codes).
Sa colonne `LOC` vaut `FRANCE` ou `MONDE`.

**La liste « France » (y compris DOMTOM, et TAAF) correspond à toutes les espèces valides présentes dans TAXREF**
(fichier [`outils/oiseaux_fr.csv`](outils/oiseaux_fr.csv)). Comme les deux listes ne
suivent pas la même taxonomie (ex. *Tringa hypoleucos* / *Actitis hypoleucos*), la
correspondance se fait sur le nom latin, puis au genre grammatical près, puis sur le nom
vernaculaire ; les règles sont décrites en tête du script
[`outils/ajouter_loc.py`](outils/ajouter_loc.py).

Une sous-espèce est un nom latin de 3 mots (un mot entre parenthèses est un sous-genre :
« *Puffinus (yelkouan) mauretanicus* » est une espèce).

Pour mettre à jour la liste : remplacer `especes.csv` (mêmes noms de colonnes) et/ou
`outils/oiseaux_fr.csv`, recalculer la colonne `LOC`, puis reconstruire l'application :

```bash
python3 outils/ajouter_loc.py
```

## Fourchettes biométriques

Les valeurs Min et Max de LP, LT et MA par espèce sont dans
`core/data/src/main/assets/biometrie.csv` (export tableur : colonnes `CODE_CRBPO`,
`ESPECE_FR`, `MinLP`, `MaxLP`, `MinLT`, `MaxLT`, `MinMA`, `MaxMA` ; séparateur tabulation
ou `;`, virgule décimale, UTF-8 ou Latin-1 acceptés). Une espèce absente du fichier, ou
une cellule vide, n'est pas contrôlée. Si un code n'existe pas dans le référentiel, la
correspondance se fait sur le nom français (ex. `PTYRUP` du fichier = `HIRRUP`).

Une valeur hors fourchette affiche un popup « Valeur extrême » à la sortie du champ (ou à
la validation) ; la saisie n'est pas bloquée : on peut corriger ou enregistrer quand même.
Pour mettre à jour les fourchettes : remplacer `biometrie.csv` et reconstruire l'application.

## Feuille de route

- Protocole **STOC Capture**.
- Avertissement en cas de numéro de bague en double dans un relevé.
- APK release signé.

## Licence

Ce projet est distribué sous licence **GNU GPL v3** : voir le fichier [LICENSE](LICENSE).
