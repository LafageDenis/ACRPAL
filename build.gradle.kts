/*
 * Script racine.
 * Les plugins sont déclarés ici sans être appliqués (apply false) pour que tous les
 * modules partagent les mêmes versions. La configuration Android commune
 * (SDK, version Java) est factorisée plus bas pour éviter la duplication.
 */
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
}

/** Version minimale d'Android supportée : Android 7.0 (≈ 99 % du parc actif). */
val acrpalMinSdk = 24
/** SDK de compilation. */
val acrpalCompileSdk = 36

subprojects {
    // --- Modules bibliothèque Android : configuration commune ---------------------------
    pluginManager.withPlugin("com.android.library") {
        extensions.configure<com.android.build.api.dsl.LibraryExtension> {
            compileSdk = acrpalCompileSdk
            defaultConfig {
                minSdk = acrpalMinSdk
                consumerProguardFiles("consumer-rules.pro")
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
        }
    }
    // --- Module application : mêmes réglages de base -------------------------------------
    pluginManager.withPlugin("com.android.application") {
        extensions.configure<com.android.build.api.dsl.ApplicationExtension> {
            compileSdk = acrpalCompileSdk
            defaultConfig { minSdk = acrpalMinSdk }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
        }
    }
    // --- Modules Kotlin pur (JVM) : cible Java 17 ----------------------------------------
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        extensions.configure<org.gradle.api.plugins.JavaPluginExtension> {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
        extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
            compilerOptions {
                jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            }
        }
    }
}
