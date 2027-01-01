plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

dependencies {
    implementation(project(":shared-contracts"))
    implementation(project(":process"))
    implementation(project(":data"))
    implementation(project(":ui"))
    implementation(libs.gdx.backend.lwjgl3)
    // デスクトップ向けネイティブライブラリ（Linux/Windows/macOS の各OS用を含む）
    runtimeOnly("com.badlogicgames.gdx:gdx-platform:${libs.versions.gdx.get()}:natives-desktop")
    // FreeType のデスクトップ向けネイティブライブラリ
    runtimeOnly("com.badlogicgames.gdx:gdx-freetype-platform:${libs.versions.gdx.get()}:natives-desktop")
}

application {
    mainClass.set("com.tomiya.citybuilder.desktop.MainKt")
}

// 設定ファイルが無い初回起動のために、見本のバランス設定を同梱する（正本は config の1か所）
tasks.processResources {
    from(rootProject.file("config/city-builder.balance.example"))
}
