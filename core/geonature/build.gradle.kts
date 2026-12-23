// Module Kotlin pur : envoi d'un relevé vers une base GeoNature (module Occtax).
// Réseau par HttpURLConnection (JDK / Android), JSON lu et écrit à la main (cf. Json.kt) :
// aucune bibliothèque tierce (ni Ktor, ni OkHttp, ni kotlinx.serialization).
plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":core:model"))
    testImplementation(libs.junit)
}
