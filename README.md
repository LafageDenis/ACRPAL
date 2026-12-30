<p align="center"><img src="docs/logo.webp" width="220" alt="Logo ACRPAL Baguage"></p>

# ACRPAL Baguage

Application Android de **saisie de données de baguage d'oiseaux sur le terrain**,
pensée pour les bagueurs : rapide, utilisable hors ligne, et dont les données
s'exportent directement en CSV, Excel ou synthèse PDF, ou s'envoient vers une base
**GeoNature**.

Protocoles pris en charge actuellement : **STOC ROZO** et **VOIE**

L'application est développée par D. Lafage en collaboration avec R. Batard. 
Elle s'inspire très largement de [GeoMys](https://github.com/ANA-CEN-Ariege/GeoMys-android)

---

## Fonctionnalités

- **Démarrage d'un relevé** : site (le site géolocalisé le plus proche est proposé
  automatiquement), protocole, date, heure de début, linéaire de filets (m) et équipe de bagueurs avec leur
  rôle (**BG** ou **SG**).
- **Saisie d'un oiseau** en quelques gestes :
  - **ACTION** : **B** (baguage), **C** (contrôle) ou **R** (reprise d'un oiseau **mort**,
    cf. [Oiseaux morts](#oiseaux-morts-action-r)) ;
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
  - valeurs par défaut utiles (ACTION = B, SEXE = ?, AGE = VOL, AD = 1, ES = 0, MU = 0, et pour un contrôle COND REPR = 8 et CIRC REPR = 20, BG de l'oiseau précédent…) ;
  - champ MEMO pour un commentaire libre.
  - **disposition personnalisable** : bouton **Personnaliser** (en haut à droite) puis
    appui long + glisser pour déplacer un champ ; le bouton devient un menu
    **Enregistrer** (ordre conservé pour les sessions suivantes) / **Annuler** /
    **Défaut** (ordre d'origine).
- **Plusieurs oiseaux en parallèle** (plusieurs bagueurs, une seule personne qui saisit) :
  **+ Oiseau** dans le formulaire ouvre un oiseau de plus, avec son onglet
  (ACTION · BAGUE · ESPECE). Sur téléphone, on change d'oiseau en **glissant latéralement**
  ou en touchant l'onglet ; sur **tablette** (ou téléphone en paysage), 2 ou 3 formulaires
  s'affichent **côte à côte** selon la largeur de l'écran. Chaque oiseau a son heure et sa
  position (celles de l'appui sur « + ») et sa **bague réservée** : deux oiseaux ouverts en
  même temps ne reçoivent jamais le même numéro. Chaque formulaire a ses boutons
  **Valider** et **✕ Abandonner**. Les oiseaux en cours sont enregistrés au fil de la
  saisie : en quittant l'écran, on peut les **garder** (bouton **Reprendre** dans la liste
  des oiseaux) ; ils survivent à une fermeture de l'application. Ils ne sont pas exportés
  tant qu'ils ne sont pas validés.
- **Météo de la session** relevée automatiquement auprès d'OpenWeather (avec une clé
  gratuite, cf. [Météo](#météo)) : température et humidité moyennes, cumul de pluie, vent
  moyen et direction dominante, jointes au relevé GeoNature.
- **Enregistrement immédiat** de chaque oiseau validé, et des oiseaux en cours de saisie
  au fil de la frappe : rien n'est perdu si la batterie lâche ou si l'application se ferme.
- **Mes relevés** : liste des sessions, reprise d'un relevé en cours, suppression.
- **Exports** (partage ou enregistrement sur le téléphone) :
  - **CSV** ou **Excel (.xlsx)** : une ligne par oiseau ;
  - **Synthèse PDF** : pour les sites et dates choisis, un tableau par site et par date
    avec les espèces (code + nom vernaculaire), le nombre de baguages et de contrôles ;
  - **GeoNature** : envoi direct du relevé dans le module Occtax d'une instance GeoNature
    (cf. [Envoi vers GeoNature](#envoi-vers-geonature)).
- **Paramètres** : valeurs par défaut, gestion des sites (avec coordonnées) et des bagueurs,
  liste des espèces proposées : **France** (oiseaux de France) ou **Monde** (toutes les
  espèces, françaises comprises), avec ou sans les **sous-espèces** ; connexion à
  **GeoNature** (adresse, identifiant, mot de passe, jeu de données) ; clé **OpenWeather**
  (météo) ; **Choix des champs**
  (accordéon) : cases à cocher pour afficher ou masquer les champs du formulaire de saisie
  (ACTION, CENTRE, BAGUE, ESPECE, SEXE et AGE restent toujours affichés ; pour un nouvel oiseau, un champ masqué
  reste vide).
- Thème sombre contrasté et gros boutons, pour une utilisation en extérieur.

## Points techniques

- **Hors ligne** : toute la saisie fonctionne sans réseau. L'accès à Internet ne sert
  qu'à l'envoi vers GeoNature, à la demande de l'utilisateur, et à la météo (si une clé
  OpenWeather est renseignée ; sans réseau, aucune mesure n'est prise). La localisation est
  demandée pour proposer le site le plus proche et dater/localiser les captures.
- **Légère** : APK release d'environ 1,5 Mo, aucune bibliothèque tierce (uniquement
  AndroidX, Material et les coroutines Kotlin). CSV, XLSX et PDF sont écrits sans
  bibliothèque.
- **Compatible Android 7.0 (API 24) et plus.**
- Kotlin, vues XML + Material 3, SQLite natif, architecture modulaire (12 modules Gradle).

Les choix d'architecture et l'interprétation du cahier des charges sont détaillés dans
[CHOIX_DEVELOPPEMENT.md](CHOIX_DEVELOPPEMENT.md).

## Organisation du code

```
ACRPAL/
├── app/                  Activité unique, menu, navigation, permissions
├── core/
│   ├── model/            Kotlin pur : modèles, listes de codes, règles métier
│   ├── export/           Kotlin pur : CSV, XLSX, calcul de la synthèse
│   ├── geonature/        Kotlin pur : envoi d'un relevé vers GeoNature (Occtax)
│   ├── meteo/            Kotlin pur : météo actuelle (API OpenWeather)
│   ├── data/             SQLite, préférences, référentiel des espèces, collecte météo
│   ├── location/         Position GPS (LocationManager natif)
│   └── ui/               Thème, widgets et boîtes de dialogue partagés
└── feature/
    ├── accueil/          Démarrage d'un relevé
    ├── saisie/           Liste des oiseaux du relevé + formulaire
    ├── releves/          « Mes relevés », exports CSV / Excel / PDF, envoi GeoNature
    └── parametres/       Valeurs par défaut, liste des espèces, sites, bagueurs, GeoNature, météo
outils/                   Scripts : colonnes LOC et CD_REF des espèces (+ liste des oiseaux de France), logo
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
./gradlew :core:model:test :core:export:test :core:geonature:test :core:data:testDebugUnitTest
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

### Colonne CD_REF (TAXREF)

La colonne `CD_REF` donne l'identifiant du taxon de référence **TAXREF v18** (MNHN), attendu
par GeoNature. Elle est calculée par [`outils/ajouter_cdref.py`](outils/ajouter_cdref.py) à
partir de l'archive TAXREF officielle (`TAXREF_v18_2025.zip`, PatriNat) : nom latin
(valide ou synonyme), puis sans sous-genre, puis, pour une sous-espèce absente de TAXREF,
l'espèce. Les homonymes sont départagés par le nom vernaculaire (ex. `PHORUB`
« *Phoenicopterus ruber* », Flamant rose → *Phoenicopterus roseus*), à défaut par le nom
valide. Les hybrides ne sont pas rapprochés.

Résultat : 1 948 codes sur 9 900 ont un `CD_REF`, dont toutes les espèces `FRANCE` sauf
42 (hybrides et quelques espèces exotiques absentes de TAXREF). Les oiseaux d'une espèce
sans `CD_REF` ne sont pas envoyés à GeoNature (l'application les liste avant l'envoi).

```bash
python3 outils/ajouter_cdref.py TAXREF_v18_2025.zip
```

## Oiseaux morts (ACTION R)

Saisie conforme au guide de saisie CRBPO 2024 (§ 2.27.2, « Saisie d'une donnée de
mortalité ») :

- choisir **ACTION = R** remplit : **BAGUE** = bague qui aurait été posée (dernière bague
  du relevé + 1) précédée de la **lettre O** (`7515215` → `O7515215`), **COND REPR = 8**,
  **CIRC REPR = 08** (tué lors de la capture ou de la manipulation ; à changer selon le cas,
  ex. `64` tué par un épervier) et **ES = MORT** ;
- pour un oiseau **déjà bagué** trouvé mort, taper simplement son numéro de bague ;
- la bague physique n'est pas utilisée : l'oiseau bagué suivant reçoit ce même numéro ;
- **pas de baguage à saisir** : à l'export CSV / Excel, chaque R sur bague virtuelle (O…)
  est précédé d'une ligne **B identique**, à l'**heure du R moins une minute** et avec
  **ES = 0** (COND / CIRC REPR vides). Seulement pour les programmes autres que PP et
  HORS THEME (aucun des trois protocoles actuels n'est concerné par cette exception) ;
- synthèse PDF : un R sur bague virtuelle compte comme un baguage, un R sur bague réelle
  comme un contrôle.

## Envoi vers GeoNature

Fonction reprise de [GeoMys](https://github.com/ANA-CEN-Ariege/GeoMys) (connexion et envoi
Occtax), réduite au besoin du baguage : ni chargement des listes de taxons (les `CD_REF`
sont dans le référentiel), ni protocoles de suivi, ni OccHab.

1. **Paramètres > GeoNature** : adresse de l'instance (celle du navigateur, ex.
   `https://geonature.mon-organisme.fr/geonature`, en **https**), identifiant et mot de
   passe, puis **Se connecter et charger les jeux de données** et choisir le jeu de
   données : taper une partie de son nom (ou son numéro) filtre la liste (seuls ceux où
   l'on peut créer des relevés Occtax sont proposés). Le mot de
   passe est chiffré sur le téléphone (Keystore Android) et exclu des sauvegardes.
2. **Mes relevés > Exporter > GeoNature** : un aperçu donne le nombre d'individus par
   espèce et les oiseaux non envoyés ; **Envoyer** crée le relevé.

Ce qui est créé dans GeoNature pour un relevé ACRPAL :

- **un relevé Occtax** : date, heures de début et de fin, position du site (à défaut,
  moyenne des positions des captures), nom du site, observateur = utilisateur connecté,
  technique de collecte « Capture au filet japonais », commentaire (protocole, bagueurs,
  linéaire de filets, puis le champ **Météo** de la session en JSON, cf. [Météo](#météo)) ;
- **une occurrence par espèce** (`cd_nom` = `CD_REF`, nom cité = nom latin,
  **déterminateur** = les bagueurs de la session séparés par des virgules), avec en
  commentaire le détail ACRPAL (baguages, contrôles, âges et sexes saisis) ;
- **un dénombrement par stade de vie et sexe** (individus, comptés) :

| ACRPAL | GeoNature |
|---|---|
| AGE `PUL`, `1A`, `1A?` | Stade de vie *Juvénile* |
| AGE `2A`…`9A`, `+1A`…`+9A` (et « probable ») | *Adulte* |
| AGE `VOL` | *Indéterminé* |
| SEXE `F`, `F?` / `M`, `M?` | *Femelle* / *Mâle* (le « probable » reste dans le commentaire) |
| SEXE `?` | *Inconnu* |

Un individu = une bague : un oiseau bagué puis contrôlé dans la même session n'est compté
qu'une fois. Les **oiseaux morts** (ACTION = R ou ES = MORT) forment, pour chaque espèce, une
occurrence à part, à l'état biologique « Trouvé mort », avec leur propre dénombrement : dans
Occtax l'état biologique est porté par l'occurrence et non par le dénombrement. Un oiseau
mort n'est compté qu'une fois (pas de second individu pour sa bague virtuelle). Un relevé envoyé est marqué « GeoNature ✓ » dans Mes relevés ; le renvoyer
crée un second relevé (l'application prévient). Un envoi interrompu (coupure réseau) est
reconnu au suivant : le relevé n'est pas créé deux fois. Si GeoNature refuse une espèce
(ex. taxon hors de la liste du jeu de données), **seule cette espèce n'est pas importée** :
les autres le sont et l'application liste les espèces refusées avec le motif.

## Météo

Pendant la capture, l'application relève la météo auprès d'[OpenWeather](https://openweathermap.org/current)
(API « Current weather data », clé gratuite à créer sur openweathermap.org) :

1. **Paramètres > Météo** : coller la clé d'API, puis **Tester la clé** (une clé neuve
   peut demander quelques heures d'activation chez OpenWeather).
2. Pendant une session du jour, une mesure est prise au démarrage, puis au plus une
   toutes les 30 min au fil de la saisie (au retour sur la liste des oiseaux), et une
   dernière à l'appui sur **Terminer**. Position : celle du site, à défaut celle du téléphone.
   Sans réseau ou sans clé, aucune mesure n'est prise et la saisie n'est pas gênée.

La météo s'affiche sous l'en-tête de la liste des oiseaux. Elle est stockée dans le champ
**Météo** de la session, en JSON clé-valeur :

```json
{"temperature_c":12.4,"precipitations_mm":0.3,"vent_kmh":11.2,"direction_vent":"SO","humidite_pct":81,"nb_mesures":4}
```

| Clé | Contenu |
|---|---|
| `temperature_c` | température moyenne des mesures (°C) |
| `precipitations_mm` | cumul des précipitations (pluie + neige) pendant la session (mm) |
| `vent_kmh` | vitesse moyenne du vent (km/h) |
| `direction_vent` | direction dominante (N, NE, E, SE, S, SO, O, NO) |
| `humidite_pct` | humidité relative moyenne (%) |
| `nb_mesures` | nombre de mesures OpenWeather résumées |

À l'envoi vers GeoNature, ce JSON est ajouté au commentaire du relevé (« Météo : {…} »).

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
