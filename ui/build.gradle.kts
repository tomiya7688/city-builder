plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    implementation(project(":shared-contracts"))
    implementation(project(":process"))
    implementation(libs.gdx.core)
    // 日本語の文字を描く（FreeType でフォントから文字の画像を作る）
    implementation(libs.gdx.freetype)
    // 試験で libGDX のネイティブ（gdx64 など）を読むため、試験の実行時だけ入れる
    testRuntimeOnly("com.badlogicgames.gdx:gdx-platform:${libs.versions.gdx.get()}:natives-desktop")
}
