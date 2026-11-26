plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "fr.acrpal.core.ui"
    buildFeatures { viewBinding = true }
}

dependencies {
    api(project(":core:model"))
    api(libs.androidx.core.ktx)
    api(libs.androidx.appcompat)
    api(libs.material)
    api(libs.androidx.fragment.ktx)
    api(libs.androidx.lifecycle.runtime.ktx)
    api(libs.androidx.lifecycle.viewmodel.ktx)
    api(libs.androidx.recyclerview)
    api(libs.kotlinx.coroutines.android)
}
