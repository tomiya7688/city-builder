// プロジェクト全体のモジュール構成と取得先の定義
// 責務: 含めるサブプロジェクトと依存解決のリポジトリを宣言する
// モジュール: shared-contracts / process / data / ui / desktop（docs/TECH_STACK.md の構成に対応）

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

rootProject.name = "city-builder"

include("shared-contracts", "process", "data", "ui", "desktop", "benchmark", "integration")
