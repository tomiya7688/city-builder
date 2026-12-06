// ルートのビルド定義
// 責務: 全サブプロジェクトへ共通設定（Kotlin/JDK 21・JUnit 5）を適用し、モジュール間の依存方向を検査するタスクを提供する
// 実行: ./gradlew check（テスト・依存境界検査をまとめて実行）

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
}

// 許可するプロジェクト間依存（docs/JVM_COMPONENT_DESIGN.md §4 のUPD境界に対応）
// 注意: 直接依存のみを検査する。推移的依存の検査と、関数内の責務・継承・オーバーロードの検査は対象外
val allowedProjectDependencies: Map<String, Set<String>> = mapOf(
    ":shared-contracts" to emptySet(),
    ":process" to setOf(":shared-contracts"),
    ":data" to setOf(":shared-contracts"),
    ":ui" to setOf(":shared-contracts", ":process"),
    ":desktop" to setOf(":shared-contracts", ":process", ":data", ":ui"),
    ":benchmark" to setOf(":shared-contracts", ":process"),
    ":integration" to setOf(":shared-contracts", ":process", ":data"),
)

subprojects {
    // Kotlin プラグインを適用し、JDK 21 toolchain とJUnit 5 を共通設定する
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
            jvmToolchain(21)
        }
        dependencies {
            "testImplementation"(platform(rootProject.libs.junit.bom))
            "testImplementation"(rootProject.libs.junit.jupiter)
            "testRuntimeOnly"(rootProject.libs.junit.platform.launcher)
        }
        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
        }
    }
}

// モジュール間の直接依存が許可表に従うか検査する
// 処理: 各サブプロジェクトの compileClasspath の project 依存を集め、許可表に無い依存があれば失敗させる
val verifyModuleBoundaries = tasks.register("verifyModuleBoundaries") {
    group = "verification"
    description = "UI→Data などの禁止された直接依存が無いことを確認する"
    doLast {
        val violations = mutableListOf<String>()
        subprojects.forEach { module ->
            val allowed = allowedProjectDependencies[module.path]
            if (allowed == null) {
                violations.add("${module.path}: 許可表に登録されていないモジュールです")
                return@forEach
            }
            // 宣言された依存は compileClasspath ではなく各宣言構成に入る（compileClasspath は継承先のため空に見える）
            val actual = listOf("api", "implementation", "compileOnly", "runtimeOnly")
                .flatMap { name -> module.configurations.findByName(name)?.dependencies.orEmpty() }
                .filterIsInstance<ProjectDependency>()
                .map { it.path }
                .toSet()
            actual.filterNot { it in allowed }.forEach { forbidden ->
                violations.add("${module.path} -> $forbidden は禁止された依存です")
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException("モジュール境界違反:\n" + violations.joinToString("\n"))
        }
        logger.lifecycle("モジュール境界: 違反なし")
    }
}

// コーディング規約の字句検査（tools/check_rules.py）。R1・R2・R3・R8 と import の境界を見る
val checkCodingRules = tasks.register<Exec>("checkCodingRules") {
    group = "verification"
    description = "コーディング規約の字句検査（docs/CODING_RULES.md の R1・R2・R3・R8 と UPD の import）"
    // Windows の実行環境では python3 が無いことがあるため、OS に応じて呼び出し名を変える
    val pythonCommand = if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3"
    commandLine(pythonCommand, "tools/check_rules.py")
}

tasks.register("check") {
    group = "verification"
    description = "モジュール境界検査・規約検査・全モジュールのテストを実行する"
    dependsOn(verifyModuleBoundaries)
    dependsOn(checkCodingRules)
    dependsOn(subprojects.map { "${it.path}:check" })
}
