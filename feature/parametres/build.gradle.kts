plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "fr.acrpal.feature.parametres"
    buildFeatures { viewBinding = true }
}

dependencies {
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:location"))
    implementation(project(":core:geonature"))
    implementation(project(":core:meteo"))
}
