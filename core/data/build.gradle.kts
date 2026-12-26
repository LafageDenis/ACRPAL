plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "fr.acrpal.core.data"

}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:meteo"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
}
