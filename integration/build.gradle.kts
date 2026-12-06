plugins {
    alias(libs.plugins.kotlin.jvm)
}

// 統合試験のモジュール。Process（正規状態）と Data（保存）を、それぞれの公開の口だけで組み合わせて確かめる
dependencies {
    implementation(project(":shared-contracts"))
    implementation(project(":process"))
    implementation(project(":data"))
}
