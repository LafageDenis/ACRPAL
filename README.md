# ACRPAL Baguage

Application Android de **saisie de données de baguage d'oiseaux sur le terrain**,
pensée pour les bagueurs : rapide, utilisable hors ligne, et dont les données
s'exportent directement en CSV, Excel ou synthèse PDF.

Protocoles pris en charge : **STOC ROZO** et **VOIE** (STOC Capture prévu).

---

## Fonctionnalités

- **Démarrage d'un relevé** : site (le site géolocalisé le plus proche est proposé
  automatiquement), protocole, date, heure de début et équipe de bagueurs avec leur
  rôle (**BG** ou **SG**).
- **Saisie d'un oiseau** en quelques gestes :
  - numéro de bague proposé automatiquement (dernière bague posée + 1, codes
    alphanumériques gérés : `FR0099` → `FR0100`) ;
  - espèces et âges les plus fréquents proposés en tête de liste ;
  - code espèce vérifié dans le référentiel (≈ 10 000 taxons), avec le nom latin affiché ;
  - heure et position GPS enregistrées automatiquement ;
  - valeurs par défaut utiles (ACTION = B, AD = 1, ES = 0, MU = 0, BG de l'oiseau précédent…) ;
  - champ MEMO pour un commentaire libre.
- **Enregistrement immédiat** de chaque oiseau validé : rien n'est perdu si la batterie
  lâche ou si l'application se ferme.
- **Mes relevés** : liste des sessions, reprise d'un relevé en cours, suppression.
- **Exports** (partage ou enregistrement sur le téléphone) :
  - **CSV** ou **Excel (.xlsx)** : une ligne par oiseau ;
  - **Synthèse PDF** : pour les sites et dates choisis, un tableau par site et par date
    avec les espèces (code + nom latin), le nombre de baguages et de contrôles.
- **Paramètres** : valeurs par défaut, gestion des sites (avec coordonnées) et des bagueurs.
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
    └── parametres/       Valeurs par défaut, sites, bagueurs
```

## Construire l'application

Prérequis : [Android Studio](https://developer.android.com/studio) (JDK 17 inclus),
ou le SDK Android et un JDK 17 en ligne de commande.

```bash
git clone <adresse-du-dépôt>
cd ACRPAL
./gradlew assembleDebug
```

L'APK est produit dans `app/build/outputs/apk/debug/`. On peut aussi simplement ouvrir
le dossier dans Android Studio et lancer l'application sur un téléphone ou un émulateur.

Tests unitaires :

```bash
./gradlew :core:model:test :core:export:test :core:data:testDebugUnitTest
```

## Mettre à jour la liste des espèces

Remplacer le fichier `core/data/src/main/assets/especes.csv` en gardant les mêmes noms
de colonnes, puis reconstruire l'application.

## Feuille de route

- Protocole **STOC Capture**.
- Contrôle des valeurs extrêmes (LP, LT, MA) par espèce : le code est prêt, il manque
  les colonnes `LP_min … MA_max` dans le référentiel.
- Avertissement en cas de numéro de bague en double dans un relevé.
- APK release signé.
