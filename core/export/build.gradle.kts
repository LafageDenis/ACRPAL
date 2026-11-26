// Module Kotlin pur : transformation d'un relevé en tableau puis écriture CSV ou XLSX.
// Le XLSX est produit "à la main" (zip + XML) : on évite Apache POI (~10 Mo).
plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    implementation(project(":core:model"))
    testImplementation(libs.junit)
}
