# ACRPAL Baguage — Choix de développement

Application Android (Kotlin) de saisie de données de baguage d'oiseaux sur le terrain
(protocoles STOC ROZO et VOIE), avec export CSV / Excel.

Ce document explique **ce qui a été fait et pourquoi**. Il sert de référence pour les
évolutions futures (STOC Capture, contrôle des valeurs extrêmes, etc.).

---

## 1. Objectifs techniques retenus

| Exigence                                   | Réponse apportée                                                                 |
|--------------------------------------------|----------------------------------------------------------------------------------|
| Bonnes pratiques Kotlin / Android          | Architecture en couches, ViewModel + StateFlow, coroutines, ViewBinding, `val` et classes de données immuables, aucune réflexion. |
| Modulariser au maximum                     | 12 modules Gradle (7 « socle » + 4 « écrans » + l'application), cf. §2.          |
| Limiter les bibliothèques tierces          | **Aucune bibliothèque tierce.** Uniquement AndroidX / Material (Google) et les coroutines Kotlin (JetBrains, éditeur du langage). |
| Application légère (moyenne gamme)         | APK release ≈ **1,5 Mo**. Pas de Compose, pas de Room, pas de Play Services, pas d'Apache POI. Icône : logo bitmap (`docs/logo.webp`), décliné en WebP par densité par `outils/logo.py` (quelques dizaines de Ko). |
| Fonctionnement terrain                     | Saisie 100 % hors ligne (Internet ne sert qu'à l'envoi vers GeoNature, à la demande, et à la météo OpenWeather, au mieux), enregistrement immédiat de chaque oiseau, thème sombre contrasté, gros boutons. |
| Code commenté                              | Chaque fichier, classe et règle métier est documenté (KDoc en français).        |

Compatibilité : **Android 7.0 (API 24) et plus** (≈ 99 % des téléphones en service).

---

## 2. Organisation des modules

```
ACRPAL/
├── app/                  Activité unique, menu burger, navigation, permissions
├── core/
│   ├── model/            Kotlin pur : modèles, listes de codes, règles métier
│   ├── export/           Kotlin pur : écriture CSV et XLSX
│   ├── geonature/        Kotlin pur : envoi d'un relevé vers GeoNature (Occtax)
│   ├── meteo/            Kotlin pur : météo actuelle (API OpenWeather)
│   ├── data/             SQLite, préférences, référentiel des espèces (CSV)
│   ├── location/         Position GPS (LocationManager natif)
│   └── ui/               Thème, widgets partagés, boîtes de dialogue, contrat de navigation
└── feature/
    ├── accueil/          Écran 1 : site, protocole, date, bagueurs, « Démarrer le relevé »
    ├── saisie/           Table 1 (oiseaux du relevé) + formulaire d'un oiseau
    ├── releves/          Table 2 « Mes relevés » + export + envoi GeoNature
    └── parametres/       Valeurs par défaut, gestion des sites et des bagueurs, GeoNature
```

Graphe de dépendances (une flèche = « dépend de ») :

```
app ──► feature:* ──► core:ui ──► core:model
              │  └──► core:data ──► core:model
              ├────► core:location
              ├────► core:export ──► core:model   (feature:releves seulement)
              ├────► core:geonature ──► core:model (feature:releves et parametres)
              └────► core:meteo ──► core:model     (core:data et feature:parametres)
```

Principes :

- **`core:model`, `core:export`, `core:geonature` et `core:meteo` sont des modules Kotlin purs** (sans Android) : ils
  se testent en JVM classique, très rapidement, et ne peuvent pas dépendre d'Android
  par erreur.
- **Les modules `feature` ne se connaissent pas entre eux.** Pour changer d'écran, ils
  appellent l'interface `Navigateur` (dans `core:ui`), implémentée par `MainActivity`.
  Ajouter un écran (ex. STOC Capture) ne touche donc qu'un nouveau module + `app`.
- La configuration Gradle commune (SDK, version Java) est factorisée dans le
  `build.gradle.kts` racine ; les versions sont centralisées dans
  `gradle/libs.versions.toml`.
- `android.nonTransitiveRClass=true` : chaque module ne voit que ses propres ressources
  (compilation plus rapide, APK plus petit).

---

## 3. Choix techniques détaillés

### 3.1 Interface : Vues XML + Material 3 (pas Jetpack Compose)
- Compose ajoute plusieurs Mo de bibliothèques et un temps de démarrage plus long sur les
  téléphones modestes ; les vues XML sont intégrées au système.
- Style inspiré de **GeoMys** : fond dégradé sombre (forêt → nuit), éléments cliquables
  en jaune clair, menu burger en haut à gauche. Bon contraste en extérieur et économie
  de batterie sur les écrans OLED.
- **ViewBinding** (accès typé aux vues, sans `findViewById` ni réflexion).
- **Une seule activité + fragments**, navigation gérée à la main (pas de bibliothèque
  Navigation : pas de graphe XML ni de code généré). L'accueil est toujours la base de
  la pile ; le bouton retour du téléphone fonctionne naturellement.
- **Formulaire de saisie modulable** : les champs (énumération `ChampSaisie` : ordre par
  défaut, largeur relative, obligatoire, masquable ou non) sont les enfants directs d'une vue
  `GrilleChamps` qui les pose ligne par ligne et répartit toute la largeur entre les champs
  d'une ligne : masquer ou déplacer un champ ne laisse pas de trou. Le glisser-déposer est
  codé dans cette vue (appui long, suivi du doigt, défilement automatique) plutôt qu'avec
  `RecyclerView`/`ItemTouchHelper`, qui imposerait un adaptateur pour des vues de
  formulaire déjà présentes. Ordre et champs masqués sont stockés dans les
  SharedPreferences (`Preferences.ordreChamps`, `champsMasques`). ACTION, CENTRE, BAGUE,
  ESPECE, SEXE et AGE ne sont pas masquables. Un champ masqué n'est pas
  pré-rempli pour un nouvel oiseau (on n'enregistre pas une observation non faite), sauf
  les valeurs automatiques (MANIPULATEUR, COND / CIRC REPR, ES = MORT d'une
  reprise R).

### 3.2 Données : SQLite natif (pas Room)
- `SQLiteOpenHelper` est fourni par Android. Room nécessiterait KSP (génération de
  code) et une bibliothèque d'exécution, pour un schéma de 5 tables seulement.
- Tables : `site`, `bagueur`, `releve` (avec heures de début et de fin),
  `releve_bagueur`, `oiseau`. Clés étrangères
  actives : supprimer un relevé supprime ses oiseaux.
- Le relevé **copie** le nom du site et l'équipe (nom/prénom) : il reste juste même si un
  site ou un bagueur est ensuite renommé ou supprimé.
- **Chaque oiseau est écrit en base dès « Valider »** : rien n'est perdu si le téléphone
  s'éteint. « Terminer » clôture le relevé (statut `TERMINE`) et note l'heure de fin.
- **Migrations versionnées** (`BaseDeDonnees.onUpgrade`) : une mise à jour de
  l'application ne perd jamais les relevés déjà saisis.
  - v2 : la colonne `bague` passe d'entier à texte (table recréée, données recopiées) ;
  - v3 : ajout de `releve.heure_debut` ;
  - v4 : ajout de `releve.heure_fin` ;
  - v5 : ajout du rôle (`role`, BG par défaut) dans `bagueur` et `releve_bagueur` ;
  - v6 : version de test (colonne `oiseau.role`, abandonnée : le rôle est porté par
    les bagueurs de la session ; une base déjà en v6 garde cette colonne, inutilisée) ;
  - v7 : ajout de `oiseau.memo` (commentaire libre) ;
  - v8 : ajout de `releve.lineaire_filets` ;
  - v9 : ajout de `oiseau.centre` (centre de baguage EURING) ; les oiseaux déjà saisis
    avec une bague reçoivent `FRP` ;
  - v10 : suivi de l'envoi vers GeoNature : `releve.gn_uuid` (identifiant stable du
    relevé, `unique_id_sinp_grp`), `releve.gn_id_releve` et `releve.gn_envoye_le` ;
  - v11 : météo de la session : `releve.meteo` (champ « Météo », JSON clé-valeur) et
    `releve.meteo_mesures` (mesures OpenWeather brutes, une par ligne, d'où il est recalculé) ;
  - v12 : table `brouillon` : oiseaux en cours de saisie (plusieurs oiseaux en parallèle),
    valeurs du formulaire en JSON (`champs`), heure / position de l'ouverture et bague
    réservée (`bague_proposee`). Supprimée avec le relevé ou l'oiseau modifié.
- Les paramètres (bagueur, site, protocole par défaut) sont dans les `SharedPreferences`.
- La base et les paramètres sont inclus dans la sauvegarde automatique Android. Les
  paramètres GeoNature sont dans un fichier distinct (`acrpal_geonature`), **exclu** des
  sauvegardes, et le mot de passe y est chiffré (AES-GCM, clé du Keystore Android). La clé
  OpenWeather est elle aussi dans un fichier à part (`acrpal_meteo`), hors sauvegardes.
- Toutes les requêtes s'exécutent hors du fil d'affichage (coroutines, `Dispatchers.IO`).

### 3.3 Injection de dépendances : manuelle
Un singleton `Donnees.de(context)` expose les dépôts. Pas de Hilt/Dagger/Koin
(génération de code ou réflexion, plusieurs centaines de Ko) : inutile à cette échelle.

### 3.4 Localisation : `LocationManager` natif (pas Google Play Services)
- Fonctionne aussi sur les téléphones sans services Google ; aucune dépendance.
- Permission demandée **au démarrage** (exigence : connaître la position pour proposer le
  site le plus proche). L'écoute (GPS + réseau) est active tant que l'application est au
  premier plan, coupée en arrière-plan pour économiser la batterie.
- Une position « réseau » imprécise n'écrase pas une bonne position GPS récente.

### 3.5 Référentiel des espèces
- Fichier `core/data/src/main/assets/especes.csv` (copie de `liste_especes.csv`), chargé
  **une seule fois** en mémoire (≈ 10 000 lignes) : la recherche est instantanée.
- **Pour mettre à jour la liste : remplacer ce fichier** (mêmes noms de colonnes).
- **Colonne `LOC`** (`FRANCE` / `MONDE`) : calculée par `outils/ajouter_loc.py` à partir
  de `outils/oiseaux_fr.csv` (toutes les espèces valides présentes dans TAXREF). Les deux
  listes n'ont pas la même taxonomie : correspondance par nom latin, puis au genre
  grammatical près (`ignicapillus` / `ignicapilla`), puis par nom vernaculaire normalisé
  (`Tringa hypoleucos` → `Actitis hypoleucos`). Sous-espèces : nom identique, traduit,
  élevé au rang d'espèce (`Larus cachinnans michahellis` → `Larus michahellis`), sinon
  française si son espèce l'est. Hybrides : comme leur premier parent. Résultat :
  1 957 codes FRANCE sur 9 895. Après remplacement d'un des deux fichiers, relancer
  `python3 outils/ajouter_loc.py`. Un fichier sans colonne `LOC` reste utilisable
  (toutes les espèces sont alors proposées, même en mode France).
- Limite connue : quelques noms mal orthographiés dans le référentiel (ex.
  `Phyloscopus collibita ibericus`) ne trouvent pas de correspondance et restent MONDE.
- Les colonnes sont repérées **par leur nom**. Le lecteur accepte encore des colonnes
  `LP_min … MA_max` dans `especes.csv`, mais les fourchettes biométriques sont désormais
  fournies par un fichier séparé, `biometrie.csv` (cf. §4) : il est tenu à jour par les
  bagueurs dans un tableur, indépendamment du référentiel taxonomique.
- **Colonne `CD_REF`** (identifiant TAXREF v18, pour GeoNature) : calculée par
  `outils/ajouter_cdref.py` à partir de l'archive TAXREF officielle (classe Aves). Règles :
  nom latin (valide ou synonyme), puis sans sous-genre, puis espèce pour une sous-espèce
  absente (souvent la nominale, ex. `Otus scops scops`) ; homonymes départagés par le nom
  vernaculaire, à défaut par le nom valide (les mentions « auct. non » sont ainsi écartées) ;
  hybrides jamais rapprochés. 1 948 codes rapprochés, dont toutes les espèces FRANCE sauf 42.
- Constats sur le fichier fourni : les codes font 3 à 9 lettres (sous-espèces sur 9
  lettres) et non toujours 6 ; 5 codes sont en double (même taxon, nom vernaculaire
  différent, ex. `CHAHIA`). **La première occurrence est conservée.**

### 3.6 Export CSV / Excel (sans bibliothèque)
- Un module unique construit un tableau neutre (une ligne par oiseau), puis l'écrit au
  format demandé.
- **CSV** « à la française » : séparateur `;`, décimales avec `,`, UTF-8 avec BOM (accents
  corrects dans Excel), fin de lignes CRLF. S'ouvre directement dans Excel / LibreOffice
  en français et se lit sous R avec `read.csv2()`.
- **Excel (.xlsx)** écrit directement (archive ZIP + XML Office Open), au lieu d'Apache
  POI (~10 Mo, trop lourd pour Android). Ligne d'en-tête en gras et figée ; les mesures
  sont de vrais nombres.
- Colonnes : `DATE, SITE, PROTOCOLE, BAGUEURS, HEURE DEBUT, HEURE FIN, LINEAIRE FILETS (m), HEURE, LAT, LON,
  ACTION, CENTRE, BAGUE, ESPECE, SEXE, AGE, LP, LT, MA, AD, BG, COND REPR, CIRC REPR, PC, PI,
  ES, MU, NF, MEMO`. La bague est écrite comme texte (lettres et zéros de tête conservés).
  Date, site, protocole, bagueurs (initiales **et rôle**, ex. `MP (BG), DL (SG)`) heures de début/fin et linéaire de filets de la session sont
  répétés sur chaque ligne pour que
  le fichier soit exploitable seul.
- **Baguage virtuel des oiseaux morts** (guide CRBPO 2024 § 2.27.2) : chaque reprise R sur
  bague virtuelle (`O…`) est précédée d'une ligne B générée (`ConstructeurTableau.avecBaguagesVirtuels`,
  testé) : identique, sauf HEURE = heure du R − 1 min, ES = 0, COND / CIRC REPR vides.
  L'observateur ne saisit que le R. Non fait si `Protocole.baguageVirtuelDesMorts` est faux
  (prévu pour PP et HORS THEME, qui n'existent pas encore dans l'application). Le B n'est
  pas stocké en base : il ne peut pas diverger du R.
- Nom de fichier : `baguage_AAAA-MM-JJ_Site.csv|xlsx`.
- Destination : **Partager** (feuille de partage Android : e-mail, messagerie, Drive…)
  via un `FileProvider` (accès temporaire en lecture seule), ou **Enregistrer sur le
  téléphone** via le sélecteur de fichiers système (aucune permission de stockage).

### 3.6 bis Synthèse PDF (sans bibliothèque)

- Bouton **« Synthèse PDF »** en haut de « Mes relevés ». Une fenêtre propose les
  **sites** et les **dates** existants sous forme de puces cochables (tout coché au départ,
  bouton « Tout / rien » pour chaque liste).
- Un **tableau par couple (site, date)** sélectionné ayant au moins un relevé : code
  espèce, **nom vernaculaire** (`nom_vern` du référentiel ; à défaut, `lb_nom`, ex. sous-espèce sans nom français), **nombre de baguages** (ACTION = B, et R
  sur bague virtuelle, puisque le B est généré à l'export) et
  **de contrôles** (ACTION = C, et R sur bague réelle), puis une ligne TOTAL. Espèces par ordre alphabétique des
  codes ; les oiseaux sans espèce sont regroupés en dernière ligne. Plusieurs relevés du
  même site le même jour (ex. STOC ROZO + VOIE) sont additionnés ; leurs protocoles sont
  rappelés à droite de l'intitulé. Tableaux triés par date puis par site.
- Calcul dans `core:export` (`ConstructeurSynthese`, Kotlin pur, testé) ; dessin avec
  `android.graphics.pdf.PdfDocument`, fourni par Android (`EcrivainPdfSynthese`, module
  `feature:releves`) : A4 portrait, saut de page automatique avec rappel « (suite) » de
  l'intitulé et de l'en-tête du tableau, numéro de page, noms latins trop longs tronqués.
- Même choix de destination que les autres exports (Partager / Enregistrer). Nom :
  `synthese_baguage_AAAA-MM-JJ.pdf` (date d'édition).

### 3.6 ter Envoi vers GeoNature (sans bibliothèque)

- Repris de **GeoMys** (ANA – CEN Ariège) : connexion (`POST /api/auth/login`, jeton +
  cookies, identifiants refusés détectés par la redirection 302 vers `/#/login`), jeux de
  données créables (`POST /api/meta/datasets` `{"create":"OCCTAX"}`, comme le formulaire
  web), nomenclatures du serveur, création du relevé
  (`POST /api/occtax/OCCTAX/only/releve`) puis d'une occurrence par taxon
  (`POST …/releve/{id}/occurrence`). Volontairement **non repris** : listes de taxons
  (les `CD_REF` sont dans le référentiel), protocoles de suivi (monitoring), OccHab,
  médias, file d'attente hors ligne.
- GeoMys utilise Ktor et kotlinx.serialization ; ACRPAL se contente de
  `HttpURLConnection` (JDK / Android) et d'un lecteur-écrivain JSON de ~150 lignes
  (`Json.kt`) : module Kotlin pur, testé en JVM avec un faux serveur (`Transport`).
- **Synthèse** (`ConstructeurSyntheseGeoNature`) : une occurrence par `CD_REF`, un
  dénombrement par (stade de vie, sexe). Correspondances : PUL/1A/1A? → Juvénile ;
  2A…9A, +nA, +n? → Adulte ; VOL → Indéterminé ; F/F? → Femelle, M/M? → Mâle, ? → Inconnu.
  Les codes SINP (`cd_nomenclature`) sont traduits en `id_nomenclature` du serveur à chaque
  envoi (ils diffèrent d'une instance à l'autre). Objet du dénombrement « Individu »,
  type « Compté », technique de collecte « Capture au filet japonais » (facultatifs : omis
  si le serveur ne les a pas).
- Un individu = une bague (centre + numéro) : un retrapé de la session n'est pas compté
  deux fois.
- **Oiseaux morts** (une saisie R ou ES = MORT) : occurrence distincte par taxon, état
  biologique (`ETA_BIO`) « 3 » Trouvé mort, les vivants recevant « 2 » Observé vivant ; leur
  dénombrement est donc séparé. L'état biologique est un champ de l'occurrence Occtax (pas
  du dénombrement), d'où ce choix. Un oiseau bagué puis repris mort n'est compté que mort. Le détail ACRPAL (baguages, contrôles, âges et sexes, y compris « probable »)
  est conservé dans le commentaire de l'occurrence.
- **Anti-doublon** (principe de GeoMys) : l'uuid du relevé est enregistré AVANT l'envoi ;
  avant de créer, on cherche un relevé de même `unique_id_sinp_grp` (envoi précédent dont
  la réponse s'est perdue). Un relevé déjà envoyé est signalé ; « Renvoyer » attribue un
  nouvel uuid (second relevé, à la demande de l'utilisateur). Si une occurrence est
  refusée par le serveur, seule cette espèce manque : les suivantes sont envoyées et les
  refus (espèce, effectif, motif) sont affichés. Si toutes sont refusées, le relevé vide
  est supprimé. Une coupure réseau arrête l'envoi (relevé signalé comme incomplet).
- Déterminateur de chaque occurrence (`determiner`) : les bagueurs de la session
  (« Prénom NOM »), séparés par des virgules ; l'observateur reste le compte connecté.
- Jeu de données : champ de recherche (filtre sur chaque mot tapé, sans casse ni
  accents, nom ou numéro) ; la liste du dernier chargement est gardée dans les
  préférences GeoNature pour chercher sans se reconnecter.
- Position du relevé : celle du site, à défaut la moyenne des positions des captures ;
  sans position, l'envoi est refusé avec un message.
- Seul **https** est accepté (politique réseau par défaut d'Android) : le mot de passe ne
  circule jamais en clair.

### 3.6 quater Météo (OpenWeather, sans bibliothèque)

- Source : API « Current weather data » d'OpenWeather (`/data/2.5/weather`, `units=metric`),
  accessible avec une **clé gratuite**. L'historique horaire (One Call 3.0) demanderait un
  abonnement : on se contente des conditions actuelles, **mesurées plusieurs fois** pendant
  la session puis résumées.
- `core:meteo` (Kotlin pur, testé en JVM avec un faux `LecteurHttp`) : `ClientOpenWeather`
  lit température, humidité, vent (m/s → km/h, direction ignorée par vent calme) et
  pluie + neige de la dernière heure. Le lecteur JSON (`Json.kt`) a été déplacé de
  `core:geonature` vers `core:model` pour servir aux deux.
- `core:model` : `MesureMeteo`, `Meteo` (JSON clé-valeur `temperature_c`,
  `precipitations_mm`, `vent_kmh`, `direction_vent`, `humidite_pct`, `nb_mesures`) et
  `AgregationMeteo` : moyennes simples des mesures ; direction dominante = direction de la
  rose à 8 la plus fréquente (à égalité, la plus ventée) ; cumul de pluie = pluie de
  l'heure écoulée de chaque mesure, prise comme intensité (mm/h) sur l'intervalle depuis la
  mesure précédente plafonné à 1 h (la pluie d'avant le début n'est pas comptée, les
  mesures rapprochées ne la comptent pas deux fois). Des trous de plus d'une heure entre
  mesures sous-estiment donc le cumul.
- `core:data` : `CollecteMeteo` déclenche les mesures (portée de coroutines propre, pour
  qu'une mesure lancée à « Terminer » aboutisse après le changement d'écran ; un `Mutex`
  évite deux mesures simultanées). Déclencheurs : affichage de la liste des oiseaux d'une
  session **du jour** en cours (au plus une mesure toutes les 30 min, donc une au
  démarrage) et « Terminer » (si la précédente date de plus de 5 min). Position : site
  géolocalisé, à défaut la position GPS. Toute erreur (pas de réseau, clé refusée, quota)
  est silencieuse pendant la saisie ; la dernière est rappelée dans Paramètres > Météo.
- Le JSON est ajouté tel quel au commentaire du relevé GeoNature (« Météo : {…} »).

### 3.6 quinquies Saisie de plusieurs oiseaux en parallèle
- Écran `SaisieOiseauxFragment` : un `ViewPager2` (fourni avec Material, aucune dépendance
  ajoutée) dont chaque page est le formulaire `SaisieOiseauFragment` d'un oiseau en cours,
  et une barre d'onglets (`TabLayout`). Le formulaire n'a presque pas changé : il est
  seulement identifié par son brouillon et prévient l'écran hôte (interface `HoteSaisie`).
- Tablette : plusieurs pages visibles à la fois grâce à une marge droite sur la liste
  interne du `ViewPager2` (`clipToPadding = false`) : chaque page occupe 1/n de la largeur
  (n = largeur en dp / 380, de 1 à 3, sans dépasser le nombre d'oiseaux).
- Brouillons en base (et non en mémoire) : un oiseau en cours survit à la fermeture de
  l'application. Enregistrement à la sortie d'un champ, 1 s après la dernière frappe et au
  passage en arrière-plan, par une file d'écritures indépendante des écrans (`Ecritures`).
- Bagues : la bague proposée est calculée et **figée** à l'ouverture de l'oiseau, en
  comptant les bagues réservées par les autres oiseaux en cours
  (`NumerotationBague.avecReservations`) ; avant d'ouvrir un oiseau, les formulaires
  ouverts sont enregistrés pour que leurs bagues tapées soient prises en compte. Un oiseau
  abandonné libère sa bague, mais les oiseaux déjà ouverts gardent la leur (numéro sauté).
- Coût : environ 500 lignes de Kotlin et XML, aucune bibliothèque ; avec un seul oiseau
  ouvert, l'écran est le même qu'avant (un onglet en plus).

### 3.7 Dates et heures
`java.time` n'existe qu'à partir d'Android 8 ; pour rester compatible Android 7 sans
« desugaring », `Calendar` / `SimpleDateFormat` sont utilisés (objet `Horloge`).

---

## 4. Interprétations du cahier des charges

Points où un choix a dû être fait ; tous sont faciles à modifier.

| Sujet | Choix retenu |
|---|---|
| **Site le plus proche vs site par défaut** | Au démarrage, le site par défaut est présélectionné ; dès qu'une position est connue, le **site géolocalisé le plus proche** le remplace et sa distance est affichée. Si l'utilisateur choisit lui-même un site, la position ne le modifie plus. Sans site géolocalisé ou sans autorisation de localisation, le site par défaut reste. |
| Coordonnées d'un site | Facultatives (un site sans coordonnées n'est simplement jamais « le plus proche »). Bouton « Utiliser ma position actuelle » dans la saisie du site. Validation : latitude −90…90, longitude −180…180. |
| **Initiales** | 1re lettre du **NOM** puis 1re lettre du **PRÉNOM**, en majuscules (ex. Martin Paul → `MP`), comme demandé. Affichées en direct lors de l'ajout. |
| Bagueurs | Mémorisés dès leur première saisie, reproposés ensuite (liste « Bagueur déjà enregistré »). Le bagueur par défaut est ajouté automatiquement à l'équipe. **Rôle BG ou SG** choisi à l'ajout (BG par défaut) ; il est mémorisé avec le bagueur et recopié dans chaque relevé. Un appui sur la puce du bagueur (accueil) ou sur sa ligne (Paramètres) bascule BG ↔ SG. Le rôle apparaît dans l'en-tête de la liste des oiseaux et dans la colonne BAGUEURS de l'export (`MP (BG), DL (SG)`). |
| Bouton « Démarrer le relevé » | N'apparaît que lorsque site, protocole (actif), date et au moins un bagueur sont renseignés. |
| Protocoles | **STOC ROZO** et **VOIE** sélectionnables, avec le même formulaire de saisie. **STOC Capture** visible mais grisé et non sélectionnable (accueil et paramètres). |
| **Heure de début** | Champ « Début » à côté de la date sur l'accueil : heure actuelle par défaut, modifiable (sélecteur d'heure 24 h). Si elle n'est pas modifiée, c'est l'heure de l'appui sur « Démarrer le relevé » qui est enregistrée. |
| **Heure de fin** | Enregistrée automatiquement à l'appui sur « Terminer » (heure affichée dans la confirmation). Un relevé rouvert puis terminé à nouveau voit son heure de fin mise à jour. |
| **Linéaire de filets (m)** | Champ numérique facultatif sur l'accueil, sous la date et l'heure de début (1 décimale maximum). Enregistré avec le relevé (colonne `releve.lineaire_filets`, base v8) et exporté dans la colonne `LINEAIRE FILETS (m)`, répétée sur chaque ligne. |
| **CENTRE** | Centre de baguage **émetteur de la bague**, code EURING à 3 lettres, placé avant BAGUE. **FRP** (France, Paris) par défaut pour chaque nouvel oiseau. Liste `Referentiels.CENTRES` : les 49 centres en activité membres d'EURING ([liste EURING](https://app.bto.org/euringcodes/schemes.jsp?check1=Y&check3=Y&orderBy=SCHEME_CODE), mise à jour du 24/11/2021), pays et ville traduits en français. Saisie libre avec menu de suggestions (code + « pays – centre ») : un appui affiche toute la liste, la frappe filtre sur le début du code puis, dès 2 lettres, sur le pays ou la ville (`bel` → BLB, RSB). Majuscules forcées, 3 caractères maximum. Un code de 3 lettres **hors liste** est accepté (centre disparu ou non membre, utile en contrôle) et signalé par « Hors liste » ; un code incomplet bloque la validation (« 3 lettres »). Le libellé n'est pas répété sous le champ (trop étroit : 4 lignes pour le Royaume-Uni). Enregistré seulement si une bague est saisie. Exporté dans la colonne `CENTRE`. |
| **BAGUE** | **Texte** (les codes contiennent souvent des lettres), enregistré en majuscules sans espaces. Si ACTION = B : code de la **dernière bague posée (ACTION = B) du relevé, « + 1 »** : le dernier groupe de chiffres est incrémenté en gardant lettres et zéros de tête (`FR0099` → `FR0100`, `12345X` → `12346X`). Les contrôles intercalés sont ignorés pour ne pas interrompre la série. Sans chiffre, rien n'est proposé. **Plusieurs séries** (tailles de bague selon les espèces) coexistent dans un relevé ; une série = même préfixe, même nombre de chiffres, même suffixe (`5D66699` et `5D66700` oui, `5D123` non). Si l'utilisateur **efface la bague proposée**, un menu déroulant propose, pendant la frappe, le **numéro suivant de chacune des autres séries posées dans le relevé** (dernière bague saisie dans la série « + 1 », comme la bague proposée par défaut ; série utilisée le plus récemment d'abord), filtré par le début de la saisie ; un début absent de ces séries (nouvelle série) → aucune suggestion. Règles dans `NumerotationBague.suitesDesSeries` (testé). Si ACTION = C : vide. Passer de B à C efface la bague proposée (mais pas une bague tapée à la main). Aucune suggestion de bague en contrôle, ni pour le 1er oiseau d'un relevé (essayé puis retiré à la demande des utilisateurs). |
| ACTION par défaut | `B` (cas le plus fréquent). |
| ACTION = R (oiseau mort) | Guide CRBPO 2024 § 2.27.2. Passer à R : BAGUE = bague proposée précédée de la lettre `O` (bague virtuelle, si la bague était vide ou proposée ; une bague tapée, cas d'un oiseau déjà bagué, est gardée), COND REPR = 8 (toujours 8 d'après le guide), CIRC REPR = 08 (si vide ou 20), ES = MORT. Quitter R remet ES = 0 (si MORT) et CIRC REPR = 20 en passant à C. Les R n'entrent pas dans la numérotation : le B suivant reçoit le même numéro (exemple du guide : `O7501046` puis `7501046`). |
| COND REPR / CIRC REPR par défaut | En contrôle (ACTION = C) : **8** « contrôlé lors d'une action de baguage par un bagueur » et **20** « capturé… y compris les captures faites par les bagueurs », cas du contrôle au filet. Remplis quand l'utilisateur passe de B à C (seulement si vides) ; un oiseau déjà enregistré garde ses valeurs. |
| ESPECE | Suggestions dès la 1re lettre, par début de code ; à partir de 3 lettres, recherche aussi dans les noms scientifiques et vernaculaires. **Ordre : les 10 espèces les plus capturées d'abord** (nombre d'oiseaux saisis, **tous relevés confondus**), avec leur nombre de captures (★ n), puis l'ordre alphabétique des codes ; sans capture, l'ordre reste alphabétique. Champ vide : un appui affiche directement ces 10 espèces favorites. Code valide → texte en gras + `lb_nom` en italique sous le champ. **Un code inconnu bloque la validation** (qualité des données) ; le champ peut rester vide. |
| **Liste des espèces** | Paramètres → « Liste des espèces » : **France** (espèces `LOC = FRANCE`) ou **Monde** (toutes, françaises comprises ; par défaut), et interrupteur « Proposer les sous-espèces » (oui par défaut ; sous-espèce = `lb_nom` de 3 mots, sous-genre entre parenthèses non compté). Ces réglages ne limitent que les **suggestions** : un code valide tapé en entier reste accepté (espèce rare hors liste, oiseau saisi avant le changement de réglage). |
| Menus déroulants | N'affichent que le code, sans aide à la saisie (l'infobulle qui expliquait le code choisi a été retirée). |
| AGE | Liste complète : `PUL`, `1A`…`9A`, `1A?`…`9A?`, `+1A`…`+9A`, `+1?`…`+9?`, `VOL`. Obligatoire, **`VOL` par défaut** pour un nouvel oiseau. **Ordre du menu : les 6 âges les plus saisis d'abord** (tous relevés confondus ; égalité → ordre du référentiel) ; sans saisie, `1A, 2A, +1A, +2A, PUL, VOL` en tête ; moins de 6 âges déjà saisis → tête complétée par ces valeurs. Tous les autres codes suivent. |
| LP, LT, MA | Clavier numérique, 1 décimale maximum (virgule ou point acceptés). |
| **Valeurs extrêmes** | Actif (`Fonctionnalites.CONTROLE_VALEURS_EXTREMES = true`). Fourchettes lues dans `assets/biometrie.csv` par `LecteurBiometrie` (`core/data`) : fichier tel qu'exporté du tableur (tabulation, virgule décimale, Windows-1252 détecté si l'UTF-8 est invalide), puis attachées aux espèces par code, ou par nom vernaculaire à défaut (`PTYRUP` → `HIRRUP`). Une espèce absente du fichier n'a pas de limites : contrôle désactivé pour elle. Bornes incluses (Min ≤ valeur ≤ Max). Alerte : popup « Valeur extrême » à la sortie du champ LP/LT/MA, rappelée à la validation si elle n'a pas été vue (espèce changée après coup, Valider sans quitter le champ) ; une même valeur n'est signalée qu'une fois. **Non bloquant** (« Corriger » / « Enregistrer ») : une mesure atypique peut être réelle. Le repère « Valeur extrême » reste aussi affiché sous le champ. |
| PC, PI | « Boutons radio » décochables par un second appui (un bouton radio standard ne se décoche pas). Coché = 1, sinon 0 (défaut). |
| BG | Champ intitulé « MANIPULATEUR » dans le formulaire (colonne BG dans l'export). Initiales des bagueurs du relevé. Par défaut : BG de l'oiseau précédent, sinon le 1er bagueur. |
| COND REPR / CIRC REPR | Visibles uniquement si ACTION = C ou R ; vidés si l'on repasse à B. |
| AD, ES, MU | **AD = 1** (pas de graisse), **ES = 0** (bonne santé) et **MU = 0** (pas de mue active) par défaut pour un nouvel oiseau ; modifiables. |
| SEXE, NF | **SEXE = ?** (inconnu) par défaut, NF vide ; une entrée « — » permet d'effacer tout champ facultatif (y compris SEXE, AD, ES et MU). NF : liste de 1 à 10. |
| **MEMO** | Commentaire libre, facultatif, en bas du formulaire (plusieurs lignes, 500 caractères maximum). Exporté dans la dernière colonne `MEMO` (entre guillemets dans le CSV s'il contient `;`, des guillemets ou un retour à la ligne). |
| Rôle par oiseau | **Non** : le rôle (BG/SG) est défini une fois pour la session, avec les bagueurs. Pour chaque oiseau, seul BG (initiales) est saisi. |
| **HEURE** | Heure locale (HH:mm) **figée à l'appui sur « + »**. Le fuseau horaire du téléphone est réglé automatiquement par le réseau/la position : c'est l'heure légale du lieu de capture. |
| LAT / LON | Dernière position connue au moment de l'appui sur « + » (vide si aucune position). Conservées si l'oiseau est modifié ensuite. |
| Après « Valider » | Retour à la table 1 (oiseau le plus récent en haut). |
| Table 1 | Appui court = modifier l'oiseau ; appui long = supprimer (avec confirmation). Quitter le formulaire sans valider demande confirmation. |
| « Terminer » | Confirmation, puis le relevé est clôturé et l'écran « Mes relevés » s'ouvre (prêt pour l'export). |
| Menu burger | « Nouveau relevé », « Mes relevés », « Paramètres ». Le cahier des charges cite aussi « Mes baguages » : c'est le même écran, nommé « Mes relevés ». |
| Relevé non terminé | Un bouton « Reprendre le relevé en cours » apparaît sur l'accueil. Les relevés en cours sont signalés dans « Mes relevés ». |
| Table 2 | Appui long sur une ligne = supprimer le relevé (avec confirmation). |

---

## 5. Construire et tester

Prérequis : Android Studio (JDK 17+ inclus) ou le SDK Android en ligne de commande.

```bash
./gradlew assembleDebug                       # APK de test : app/build/outputs/apk/debug/
./gradlew assembleRelease                     # APK optimisé R8 (à signer)
./gradlew :core:model:test :core:export:test :core:geonature:test :core:data:testDebugUnitTest   # tests unitaires
```

Le wrapper Gradle (`gradle/wrapper/gradle-wrapper.jar`) est versionné : après un
`git clone`, `./gradlew` fonctionne sans installer Gradle.

Tests unitaires fournis : initiales, incrément des codes de bague alphanumériques,
protocoles, séries de bagues d'un relevé, valeurs par défaut AD/ES/MU/COND REPR/CIRC REPR, bague virtuelle et heure − 1 min des
oiseaux morts, baguage B virtuel généré à l'export, occurrence GeoNature distincte des morts
(état biologique), classement des espèces les plus capturées, classement des âges, rôles des bagueurs, filtre France / Monde et sous-espèces, colonne LOC, heures,
liste des âges, valeurs extrêmes, site le plus proche, lecture du CSV des espèces et des fourchettes biométriques
(doublons, colonnes v2), format CSV, structure XLSX, nom de fichier ; GeoNature : JSON,
synthèse par espèce / âge / sexe, adresse de l'API, connexion (jeton, cookies, refus,
serveur injoignable), jeux de données, contenu du relevé et des occurrences, anti-doublon,
déterminateur, espèce refusée seule non importée, relevé vide supprimé si toutes sont
refusées (faux serveur).

---

## 6. Pistes pour les versions suivantes

1. **STOC Capture** : ajouter le protocole (passer `actif = true` dans `Protocole`) et,
   si les champs diffèrent, un formulaire dédié dans un nouveau module `feature`.
2. Valeurs extrêmes : étendre `biometrie.csv` aux espèces non couvertes.
3. Signature de l'APK release (fichier `keystore.properties` hors dépôt, comme GeoMys).
4. Contrôle de doublon de numéro de bague dans un même relevé (avertissement).
