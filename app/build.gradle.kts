/*
 * Module application : assemble les modules "feature", porte l'activité unique,
 * le menu burger (tiroir de navigation) et l'implémentation de la navigation.
 */
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "fr.acrpal.app"

    defaultConfig {
        applicationId = "fr.acrpal.baguage"
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            // R8 : supprime le code mort et réduit les ressources => APK plus léger.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures { viewBinding = true }

    // Pas de ressources de langues inutiles : l'application est en français.
    androidResources { localeFilters += listOf("fr") }
}

dependencies {
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:location"))
    implementation(project(":feature:accueil"))
    implementation(project(":feature:saisie"))
    implementation(project(":feature:releves"))
    implementation(project(":feature:parametres"))
}
