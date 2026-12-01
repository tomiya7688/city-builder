plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

dependencies {
    implementation(project(":shared-contracts"))
    implementation(project(":process"))
}

application {
    mainClass.set("com.tomiya.citybuilder.benchmark.Phase0BenchmarkKt")
    // 100万IDの計測に必要なヒープ（計測の条件として記録する）
    applicationDefaultJvmArgs = listOf("-Xmx6g")
}
