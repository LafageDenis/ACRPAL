plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "fr.acrpal.feature.releves"
    buildFeatures { viewBinding = true }
}

dependencies {
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:export"))
    implementation(project(":core:geonature"))
}
