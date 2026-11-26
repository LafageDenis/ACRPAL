// Module Kotlin pur (sans Android) : modèles de données, référentiels de codes et règles
// métier. Testable en JVM simple, réutilisable, et sans aucune dépendance.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    testImplementation(libs.junit)
}
