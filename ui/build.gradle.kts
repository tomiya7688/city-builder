plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    implementation(project(":shared-contracts"))
    implementation(project(":process"))
    implementation(libs.gdx.core)
}
