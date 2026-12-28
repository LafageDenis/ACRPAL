/*
 * Déclaration des dépôts et des modules du projet ACRPAL.
 * Chaque module a une responsabilité unique (cf. CHOIX_DEVELOPPEMENT.md).
 */
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // Interdit aux modules de déclarer leurs propres dépôts : tout est centralisé ici.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ACRPAL"

// Application (assemblage + navigation)
include(":app")
// Socle technique
include(":core:model")     // Kotlin pur : modèles, référentiels, règles métier
include(":core:export")    // Kotlin pur : écriture CSV / XLSX
include(":core:geonature") // Kotlin pur : envoi d'un relevé vers GeoNature (Occtax)
include(":core:meteo")     // Kotlin pur : météo actuelle (API OpenWeather)
include(":core:data")      // Android : SQLite, préférences, référentiel espèces
include(":core:location")  // Android : localisation GPS (sans Google Play Services)
include(":core:ui")        // Android : thème, widgets partagés, contrat de navigation
// Fonctionnalités (écrans)
include(":feature:accueil")
include(":feature:saisie")
include(":feature:releves")
include(":feature:parametres")
