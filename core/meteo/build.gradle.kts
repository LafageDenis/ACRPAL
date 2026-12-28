// Module Kotlin pur : lecture de la météo actuelle auprès d'OpenWeather.
// Réseau par HttpURLConnection (JDK / Android), JSON lu par core:model (Json.kt) :
// aucune bibliothèque tierce.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":core:model"))
    testImplementation(libs.junit)
}
