plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "fr.acrpal.core.location"

}

dependencies {
    implementation(project(":core:model"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
}
